#include "AudioEngine.h"

#include <algorithm>
#include <cmath>
#include <cstring>

namespace mixdeck {

AudioEngine::AudioEngine() {
    prepareDsp(48000);
}

AudioEngine::~AudioEngine() {
    stop();
}

void AudioEngine::prepareDsp(int sampleRate) {
    int clampedSr = std::max(8000, sampleRate);
    if (clampedSr == lastPreparedSampleRate_) return;
    lastPreparedSampleRate_ = clampedSr;
    float sr = static_cast<float>(clampedSr);
    paramSmoothCoeff_ = std::exp(-1.0f / (0.005f * sr));
    masterLimiter_.prepare(sr);
    for (int c = 0; c < kNumChannels; ++c) {
        auto& ch = channels_[c];
        ch.eq.prepare(sr);
        ch.denoiser.prepare(sr);
        ch.gate.prepare(sr);
        ch.comp.prepare(sr);
        ch.reverb.prepare(sr);
        ch.delay.prepare(sr);
        ch.meter.prepare(sr);
        bool wetOnly = (c == kChFxBus);
        ch.reverb.setWetOnly(wetOnly);
        ch.delay.setWetOnly(wetOnly);
    }
    sampleEngine_.prepare(clampedSr);
}

bool AudioEngine::start() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    if (running_.load()) return true;
    return openStreamsLocked();
}

void AudioEngine::stop() {
    std::lock_guard<std::mutex> lock(streamMutex_);
    closeStreamsLocked();
}

void AudioEngine::setDefaultAudioValues(int32_t sampleRate, int32_t framesPerBurst) {
    oboe::DefaultStreamValues::SampleRate = std::max(8000, std::min(192000, sampleRate));
    oboe::DefaultStreamValues::FramesPerBurst = std::max(32, std::min(4096, framesPerBurst));
}

void AudioEngine::setBufferProfile(int32_t profile) {
    int32_t clamped = std::max(0, std::min(4, profile));
    bufferProfile_.store(clamped);
    std::lock_guard<std::mutex> lock(streamMutex_);
    if (running_.load() && outStream_) {
        applyBufferProfileLocked();
    }
}

void AudioEngine::setMicPermissionGranted(bool granted) {
    bool prev = micPermissionGranted_.exchange(granted);
    if (prev != granted && running_.load()) {
        std::lock_guard<std::mutex> lock(streamMutex_);
        reopenStreamsLocked();
    }
}

void AudioEngine::setInputDeviceId(int32_t deviceId) {
    int32_t prev = inputDeviceId_.exchange(deviceId);
    if (prev != deviceId && running_.load() && micPermissionGranted_.load()) {
        std::lock_guard<std::mutex> lock(streamMutex_);
        reopenStreamsLocked();
    }
}

void AudioEngine::setOutputDeviceId(int32_t deviceId) {
    int32_t prev = outputDeviceId_.exchange(deviceId);
    if (prev != deviceId && running_.load()) {
        std::lock_guard<std::mutex> lock(streamMutex_);
        reopenStreamsLocked();
    }
}

void AudioEngine::setOutputBluetoothMode(bool isBluetooth) {
    bool prev = outputBluetoothMode_.exchange(isBluetooth);
    if (prev != isBluetooth && running_.load()) {
        std::lock_guard<std::mutex> lock(streamMutex_);
        reopenStreamsLocked();
    }
}

void AudioEngine::setOutputRoute(int32_t deviceId, bool isBluetooth) {
    int32_t prevDev = outputDeviceId_.exchange(deviceId);
    bool prevBt = outputBluetoothMode_.exchange(isBluetooth);
    if ((prevDev != deviceId || prevBt != isBluetooth) && running_.load()) {
        std::lock_guard<std::mutex> lock(streamMutex_);
        reopenStreamsLocked();
    }
}

void AudioEngine::reopenStreamsLocked() {
    restarting_.store(true);
    closeStreamsLocked();
    if (!openStreamsLocked()) {
        running_.store(false);
    }
    restarting_.store(false);
}

void AudioEngine::applyBufferProfileLocked() {
    int32_t sr = std::max(8000, sampleRate_.load());
    if (outStream_) {
        int32_t outBurst = std::max(32, outStream_->getFramesPerBurst());
        int32_t outCap = std::max(outBurst, outStream_->getBufferCapacityInFrames());
        int32_t targetBuf = computeTargetBufferFrames(
            outBurst, outCap, bufferProfile_.load(), outputBluetoothMode_.load());
        outStream_->setBufferSizeInFrames(targetBuf);
        int32_t actualOutBuf = std::max(1, outStream_->getBufferSizeInFrames());
        bufferSizeFrames_.store(actualOutBuf);
        bufferCapacityFrames_.store(outCap);
        auto lat = outStream_->calculateLatencyMillis();
        if (lat && lat.value() > 0.0) {
            measuredLatencyMs_.store(static_cast<float>(lat.value()));
        } else {
            measuredLatencyMs_.store(
                (static_cast<float>(actualOutBuf) / static_cast<float>(sr)) * 1000.0f);
        }
    }
}

bool AudioEngine::openStreamsLocked() {
    const bool btMode = outputBluetoothMode_.load();
    const int32_t outId = outputDeviceId_.load();

    auto openOutputWith = [&](oboe::SharingMode sharing) -> oboe::Result {
        oboe::AudioStreamBuilder outBuilder;
        outBuilder.setDirection(oboe::Direction::Output)
            ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
            ->setSharingMode(sharing)
            ->setUsage(btMode ? oboe::Usage::Media : oboe::Usage::Game)
            ->setFormat(oboe::AudioFormat::Float)
            ->setFormatConversionAllowed(true)
            ->setChannelCount(oboe::ChannelCount::Stereo)
            ->setChannelConversionAllowed(true)
            ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
            ->setDataCallback(this)
            ->setErrorCallback(this);
        if (outId > 0) outBuilder.setDeviceId(outId);
        return outBuilder.openStream(outStream_);
    };

    oboe::Result res = openOutputWith(btMode ? oboe::SharingMode::Shared : oboe::SharingMode::Exclusive);
    if ((res != oboe::Result::OK || !outStream_) && !btMode) {
        outStream_.reset();
        res = openOutputWith(oboe::SharingMode::Shared);
    }
    if (res != oboe::Result::OK || !outStream_) {
        outStream_.reset();
        return false;
    }

    int32_t actualSr = outStream_->getSampleRate();
    int32_t burst = std::max(32, outStream_->getFramesPerBurst());
    int32_t cap = std::max(burst, outStream_->getBufferCapacityInFrames());
    sampleRate_.store(actualSr);
    framesPerBurst_.store(burst);
    bufferCapacityFrames_.store(cap);
    audioApiCode_.store(static_cast<int32_t>(outStream_->getAudioApi()));
    perfModeCode_.store(static_cast<int32_t>(outStream_->getPerformanceMode()));
    sharingModeCode_.store(static_cast<int32_t>(outStream_->getSharingMode()));
    applyBufferProfileLocked();
    prepareDsp(actualSr);

    inputPrimeCallbacksLeft_.store(6);
    latencyPollCounter_ = 0;
    lastMicSample_ = 0.0f;
    needMicSplice_ = false;

    if (micPermissionGranted_.load()) {
        const int32_t inId = inputDeviceId_.load();
        auto openInputWith = [&](oboe::InputPreset preset, oboe::SharingMode sharing) -> oboe::Result {
            oboe::AudioStreamBuilder inBuilder;
            inBuilder.setDirection(oboe::Direction::Input)
                ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
                ->setSharingMode(sharing)
                ->setFormat(oboe::AudioFormat::Float)
                ->setFormatConversionAllowed(true)
                ->setChannelCount(oboe::ChannelCount::Mono)
                ->setChannelConversionAllowed(true)
                ->setSampleRate(actualSr)
                ->setSampleRateConversionQuality(oboe::SampleRateConversionQuality::Medium)
                ->setInputPreset(preset);
            if (inId > 0) inBuilder.setDeviceId(inId);
            return inBuilder.openStream(inStream_);
        };

        oboe::Result inRes = openInputWith(oboe::InputPreset::VoicePerformance, oboe::SharingMode::Exclusive);
        if (inRes != oboe::Result::OK || !inStream_) {
            inStream_.reset();
            inRes = openInputWith(oboe::InputPreset::Unprocessed, oboe::SharingMode::Exclusive);
        }
        if (inRes != oboe::Result::OK || !inStream_) {
            inStream_.reset();
            inRes = openInputWith(oboe::InputPreset::VoicePerformance, oboe::SharingMode::Shared);
        }
        if (inRes != oboe::Result::OK || !inStream_) {
            inStream_.reset();
            inFramesPerBurst_.store(192);
            inputBufferFrames_.store(0);
            inputLatencyMs_.store(0.0f);
        } else {
            int32_t inBurst = std::max(32, inStream_->getFramesPerBurst());
            int32_t inCap = std::max(inBurst, inStream_->getBufferCapacityInFrames());
            // Keep full capacity on input so large output callbacks (Bluetooth/USB) never overrun mic ring.
            inStream_->setBufferSizeInFrames(inCap);
            inFramesPerBurst_.store(inBurst);
            inputBufferFrames_.store(std::max(0, inStream_->getBufferSizeInFrames()));
            inputLatencyMs_.store(
                (static_cast<float>(inBurst * 2) / static_cast<float>(actualSr)) * 1000.0f);
        }
    } else {
        inFramesPerBurst_.store(192);
        inputBufferFrames_.store(0);
        inputLatencyMs_.store(0.0f);
    }

    // Start output BEFORE input so the input ring never fills a stale backlog before playback runs.
    if (outStream_->requestStart() != oboe::Result::OK) {
        closeStreamsLocked();
        return false;
    }

    if (inStream_) {
        if (inStream_->requestStart() != oboe::Result::OK) {
            inStream_->close();
            inStream_.reset();
            inputBufferFrames_.store(0);
            inputLatencyMs_.store(0.0f);
        }
    }

    running_.store(true);
    return true;
}

void AudioEngine::closeStreamsLocked() {
    running_.store(false);
    if (outStream_) {
        outStream_->stop();
        outStream_->close();
        outStream_.reset();
    }
    if (inStream_) {
        inStream_->stop();
        inStream_->close();
        inStream_.reset();
    }
    for (auto& ch : channels_) {
        ch.meter.reset();
    }
    lastMicSample_ = 0.0f;
    needMicSplice_ = false;
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream* oboeStream, oboe::Result error) {
    (void)oboeStream;
    if (error == oboe::Result::ErrorDisconnected && running_.load()) {
        std::lock_guard<std::mutex> lock(streamMutex_);
        reopenStreamsLocked();
    } else {
        running_.store(false);
    }
}

oboe::DataCallbackResult AudioEngine::onAudioReady(
    oboe::AudioStream* oboeStream, void* audioData, int32_t numFrames) {
    auto* out = static_cast<float*>(audioData);
    int32_t offset = 0;
    while (offset < numFrames) {
        int32_t chunk = std::min(numFrames - offset, kMaxChunkFrames);
        processChunk(out + offset * 2, chunk);
        offset += chunk;
    }
    if (oboeStream) {
        auto xruns = oboeStream->getXRunCount();
        if (xruns) xrunCount_.store(xruns.value());
        if ((++latencyPollCounter_ & 15) == 0) {
            bufferSizeFrames_.store(std::max(0, oboeStream->getBufferSizeInFrames()));
            auto lat = oboeStream->calculateLatencyMillis();
            if (lat && lat.value() > 0.0) {
                measuredLatencyMs_.store(static_cast<float>(lat.value()));
            }
            if (inStream_) {
                auto inLat = inStream_->calculateLatencyMillis();
                if (inLat && inLat.value() > 0.0) {
                    inputLatencyMs_.store(static_cast<float>(inLat.value()));
                }
            } else {
                inputLatencyMs_.store(0.0f);
            }
        }
    }
    return oboe::DataCallbackResult::Continue;
}

void AudioEngine::processChunk(float* outInterleaved, int32_t numFrames) {
    // 1. Capture Microphone (Channel 0) and drain excess stale backlog if accumulated
    std::fill(micMonoBuf_.begin(), micMonoBuf_.begin() + numFrames, 0.0f);
    if (inStream_ && micPermissionGranted_.load()) {
        const int32_t inBurst = std::max(32, inFramesPerBurst_.load(std::memory_order_relaxed));
        const int32_t cushion = std::max(inBurst, std::min(numFrames / 2, 256));
        auto avail = inStream_->getAvailableFrames();
        bool didDrain = false;
        if (avail && avail.value() > 0) {
            int32_t primeLeft = inputPrimeCallbacksLeft_.load(std::memory_order_relaxed);
            bool priming = false;
            if (primeLeft > 0) {
                inputPrimeCallbacksLeft_.store(primeLeft - 1, std::memory_order_relaxed);
                priming = true;
            }
            const int32_t trigger = priming
                ? (numFrames + cushion)
                : (numFrames + cushion + std::max(numFrames, inBurst * 2));
            if (avail.value() > trigger) {
                int32_t excess = avail.value() - (numFrames + cushion);
                int drains = 0;
                while (excess > 0 && drains < 8) {
                    int32_t chunk = std::min(excess, kMaxChunkFrames);
                    auto d = inStream_->read(micDrainBuf_.data(), chunk, 0);
                    if (!d || d.value() <= 0) break;
                    excess -= d.value();
                    didDrain = true;
                    ++drains;
                }
            }
        }
        auto res = inStream_->read(micMonoBuf_.data(), numFrames, 0);
        int32_t framesRead = (res && res.value() > 0) ? std::min(res.value(), numFrames) : 0;
        applyMicContinuity(
            micMonoBuf_.data(), numFrames, framesRead, didDrain || needMicSplice_, lastMicSample_);
        needMicSplice_ = (framesRead < numFrames);
    }
    for (int32_t i = 0; i < numFrames; ++i) {
        float s = sanitizeSample(micMonoBuf_[i]);
        chBufs_[kChMic][i * 2] = s;
        chBufs_[kChMic][i * 2 + 1] = s;
    }

    // 2. Render Sample Pads (CH 1), BGM Player (CH 2), and App Capture Ring (CH 3)
    sampleEngine_.render(chBufs_[kChPads].data(), numFrames);
    bgmPlayer_.render(chBufs_[kChBgm].data(), numFrames);
    appCaptureRing_.pop(chBufs_[kChApp].data(), static_cast<size_t>(numFrames) * 2);

    // 3. Clear FX Bus (CH 4) and Master (CH 5)
    std::fill(chBufs_[kChFxBus].begin(), chBufs_[kChFxBus].begin() + numFrames * 2, 0.0f);
    std::fill(masterBuf_.begin(), masterBuf_.begin() + numFrames * 2, 0.0f);

    bool anySolo = channels_[kChMic].solo.load()
                || channels_[kChPads].solo.load()
                || channels_[kChBgm].solo.load()
                || channels_[kChApp].solo.load()
                || channels_[kChFxBus].solo.load();

    // 4. Process Channels 0..3 with 5ms anti-zipper gain/fader/pan/send smoothing
    const float sc = paramSmoothCoeff_;
    const float oneMinusSc = 1.0f - sc;
    for (int c = 0; c <= kChApp; ++c) {
        auto& ch = channels_[c];
        float* buf = chBufs_[c].data();

        float targetPre = dbToLinear(ch.gainDb.load()) * (ch.phaseInvert.load() ? -1.0f : 1.0f);
        for (int32_t i = 0; i < numFrames; ++i) {
            ch.smPreScale = sc * ch.smPreScale + oneMinusSc * targetPre;
            buf[i * 2] = sanitizeSample(buf[i * 2] * ch.smPreScale);
            buf[i * 2 + 1] = sanitizeSample(buf[i * 2 + 1] * ch.smPreScale);
        }

        ch.eq.processStereo(buf, numFrames);
        ch.denoiser.processStereo(buf, numFrames);
        ch.gate.processStereo(buf, numFrames);
        ch.comp.processStereo(buf, numFrames);
        ch.reverb.processStereo(buf, numFrames);
        ch.delay.processStereo(buf, numFrames);

        // Pre-fader send to FX Bus (suppress mic send when direct monitor is off to prevent feedback howl)
        bool suppressMicOutput = (c == kChMic && !micMonitorEnabled_.load());
        float targetSend = (ch.sendMute.load() || suppressMicOutput) ? 0.0f : ch.sendLevel.load();
        bool preFader = ch.sendPreFader.load();
        if (preFader && (targetSend > 0.001f || ch.smSend > 0.001f)) {
            for (int32_t i = 0; i < numFrames; ++i) {
                ch.smSend = sc * ch.smSend + oneMinusSc * targetSend;
                chBufs_[kChFxBus][i * 2] += buf[i * 2] * ch.smSend;
                chBufs_[kChFxBus][i * 2 + 1] += buf[i * 2 + 1] * ch.smSend;
            }
        }

        bool effMute = ch.mute.load() || (anySolo && !ch.solo.load());
        float faderLin = effMute ? 0.0f : dbToLinear(ch.faderDb.load());
        float pan = clampFloat(ch.pan.load(), -1.0f, 1.0f);
        float angle = (pan + 1.0f) * 0.25f * kPi;
        float targetPanL = std::cos(angle) * 1.41421356f * faderLin;
        float targetPanR = std::sin(angle) * 1.41421356f * faderLin;

        for (int32_t i = 0; i < numFrames; ++i) {
            ch.smPanL = sc * ch.smPanL + oneMinusSc * targetPanL;
            ch.smPanR = sc * ch.smPanR + oneMinusSc * targetPanR;
            buf[i * 2] = sanitizeSample(buf[i * 2] * ch.smPanL);
            buf[i * 2 + 1] = sanitizeSample(buf[i * 2 + 1] * ch.smPanR);
        }

        if (!preFader && (targetSend > 0.001f || ch.smSend > 0.001f)) {
            for (int32_t i = 0; i < numFrames; ++i) {
                ch.smSend = sc * ch.smSend + oneMinusSc * targetSend;
                chBufs_[kChFxBus][i * 2] += buf[i * 2] * ch.smSend;
                chBufs_[kChFxBus][i * 2 + 1] += buf[i * 2 + 1] * ch.smSend;
            }
        }

        ch.meter.processStereo(buf, numFrames);

        if (!suppressMicOutput) {
            for (int32_t i = 0; i < numFrames * 2; ++i) {
                masterBuf_[i] += buf[i];
            }
        }
    }

    // 5. Process FX Bus (Channel 4)
    {
        auto& fx = channels_[kChFxBus];
        float* buf = chBufs_[kChFxBus].data();
        float targetPre = dbToLinear(fx.gainDb.load()) * (fx.phaseInvert.load() ? -1.0f : 1.0f);
        for (int32_t i = 0; i < numFrames; ++i) {
            fx.smPreScale = sc * fx.smPreScale + oneMinusSc * targetPre;
            buf[i * 2] = sanitizeSample(buf[i * 2] * fx.smPreScale);
            buf[i * 2 + 1] = sanitizeSample(buf[i * 2 + 1] * fx.smPreScale);
        }
        fx.eq.processStereo(buf, numFrames);
        fx.denoiser.processStereo(buf, numFrames);
        fx.gate.processStereo(buf, numFrames);
        fx.comp.processStereo(buf, numFrames);
        bool revOn = fx.reverb.isEnabled();
        bool dlyOn = fx.delay.isEnabled();
        if (revOn && dlyOn) {
            std::memcpy(fxDelayBuf_.data(), buf, static_cast<size_t>(numFrames) * 2 * sizeof(float));
            fx.reverb.processStereo(buf, numFrames);
            fx.delay.processStereo(fxDelayBuf_.data(), numFrames);
            for (int32_t i = 0; i < numFrames * 2; ++i) {
                buf[i] = sanitizeSample(buf[i] + fxDelayBuf_[i]);
            }
        } else if (revOn) {
            fx.reverb.processStereo(buf, numFrames);
        } else if (dlyOn) {
            fx.delay.processStereo(buf, numFrames);
        } else {
            std::fill(buf, buf + numFrames * 2, 0.0f);
        }

        bool effMute = fx.mute.load() || (anySolo && !fx.solo.load());
        float faderLin = effMute ? 0.0f : dbToLinear(fx.faderDb.load());
        float pan = clampFloat(fx.pan.load(), -1.0f, 1.0f);
        float angle = (pan + 1.0f) * 0.25f * kPi;
        float targetPanL = std::cos(angle) * 1.41421356f * faderLin;
        float targetPanR = std::sin(angle) * 1.41421356f * faderLin;

        for (int32_t i = 0; i < numFrames; ++i) {
            fx.smPanL = sc * fx.smPanL + oneMinusSc * targetPanL;
            fx.smPanR = sc * fx.smPanR + oneMinusSc * targetPanR;
            buf[i * 2] = sanitizeSample(buf[i * 2] * fx.smPanL);
            buf[i * 2 + 1] = sanitizeSample(buf[i * 2 + 1] * fx.smPanR);
            masterBuf_[i * 2] += buf[i * 2];
            masterBuf_[i * 2 + 1] += buf[i * 2 + 1];
        }
        fx.meter.processStereo(buf, numFrames);
    }

    // 6. Process Master (Channel 5)
    {
        auto& m = channels_[kChMaster];
        float* buf = masterBuf_.data();
        float gainLin = dbToLinear(m.gainDb.load());
        float faderLin = m.mute.load() ? 0.0f : dbToLinear(m.faderDb.load());
        float phase = m.phaseInvert.load() ? -1.0f : 1.0f;
        float targetMaster = gainLin * faderLin * phase;

        m.eq.processStereo(buf, numFrames);
        m.denoiser.processStereo(buf, numFrames);
        m.gate.processStereo(buf, numFrames);
        m.comp.processStereo(buf, numFrames);
        m.reverb.processStereo(buf, numFrames);
        m.delay.processStereo(buf, numFrames);

        for (int32_t i = 0; i < numFrames; ++i) {
            smMasterGain_ = sc * smMasterGain_ + oneMinusSc * targetMaster;
            buf[i * 2] = sanitizeSample(buf[i * 2] * smMasterGain_);
            buf[i * 2 + 1] = sanitizeSample(buf[i * 2 + 1] * smMasterGain_);
        }
        masterLimiter_.processStereo(buf, numFrames);
        m.meter.processStereo(buf, numFrames);

        std::memcpy(outInterleaved, buf, static_cast<size_t>(numFrames) * 2 * sizeof(float));
    }
}

void AudioEngine::setChannelGain(int ch, float db) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].gainDb.store(clampFloat(db, -18.0f, 24.0f));
}
void AudioEngine::setChannelFader(int ch, float db) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].faderDb.store(clampFloat(db, -60.0f, 6.0f));
}
void AudioEngine::setChannelPan(int ch, float pan) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].pan.store(clampFloat(pan, -1.0f, 1.0f));
}
void AudioEngine::setChannelMute(int ch, bool mute) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].mute.store(mute);
}
void AudioEngine::setChannelSolo(int ch, bool solo) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].solo.store(solo);
}
void AudioEngine::setChannelPhase(int ch, bool invert) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].phaseInvert.store(invert);
}
void AudioEngine::setChannelSend(int ch, float level, bool preFader, bool sendMute) {
    if (ch >= 0 && ch < kNumChannels) {
        channels_[ch].sendLevel.store(clampFloat(level, 0.0f, 1.0f));
        channels_[ch].sendPreFader.store(preFader);
        channels_[ch].sendMute.store(sendMute);
    }
}
void AudioEngine::setChannelFilter(int ch, bool hpfOn, float hpfHz, bool lpfOn, float lpfHz) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].eq.setFilter(hpfOn, hpfHz, lpfOn, lpfHz);
}
void AudioEngine::setChannelEq(int ch, bool eqOn, float lowDb, float midDb, float highDb) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].eq.setEq(eqOn, lowDb, midDb, highDb);
}
void AudioEngine::setChannelDenoise(int ch, bool enabled, float amount, float rangeDb) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].denoiser.setParams(enabled, amount, rangeDb);
}
void AudioEngine::startChannelDenoiseLearn(int ch) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].denoiser.startLearn();
}
void AudioEngine::setChannelGate(int ch, bool gateOn, float thresholdDb) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].gate.setParams(gateOn, thresholdDb);
}
void AudioEngine::setChannelCompressor(int ch, bool compOn, float thresholdDb, float ratio, float makeupDb) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].comp.setParams(compOn, thresholdDb, ratio, makeupDb);
}
void AudioEngine::setChannelReverb(int ch, bool revOn, int mode, float room, float damp, float wet) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].reverb.setParams(revOn, mode, room, damp, wet);
}
void AudioEngine::setChannelDelay(int ch, bool dlyOn, float timeMs, float feedback, bool pingPong, float wet) {
    if (ch >= 0 && ch < kNumChannels) channels_[ch].delay.setParams(dlyOn, timeMs, feedback, pingPong, wet);
}
void AudioEngine::resetAllClips() {
    for (auto& ch : channels_) ch.meter.resetClipAndHold();
}

void AudioEngine::loadPadPcm(int idx, const float* pcm, size_t count) {
    sampleEngine_.setPadPcm(idx, pcm, count);
}
void AudioEngine::clearPad(int idx) {
    sampleEngine_.clearPad(idx);
}
void AudioEngine::setPadParams(int idx, float volume, int mode, int chokeGroup) {
    sampleEngine_.setPadParams(idx, volume, mode, chokeGroup);
}
void AudioEngine::triggerPad(int idx) {
    sampleEngine_.triggerPad(idx);
}
void AudioEngine::releasePad(int idx) {
    sampleEngine_.releasePad(idx);
}
void AudioEngine::stopAllPads() {
    sampleEngine_.stopAll();
}
void AudioEngine::restoreStarterKit() {
    sampleEngine_.restoreStarterKit();
}

void AudioEngine::loadBgmPcm(const float* pcm, size_t count) {
    bgmPlayer_.setPcm(pcm, count, sampleRate_.load());
}
void AudioEngine::clearBgm() {
    bgmPlayer_.clear();
}
void AudioEngine::setBgmPlaying(bool playing) {
    bgmPlayer_.setPlaying(playing);
}
void AudioEngine::setBgmLoop(bool loop) {
    bgmPlayer_.setLoop(loop);
}
void AudioEngine::seekBgm(float norm) {
    bgmPlayer_.seekNormalized(norm);
}

void AudioEngine::pushAppCapturePcm(const float* pcm, size_t count) {
    appCaptureRing_.push(pcm, count);
}
void AudioEngine::clearAppCapture() {
    appCaptureRing_.clear();
}

void AudioEngine::fillTelemetry(float* out, int length) {
    // Expected layout: 6 channels * 9 floats = 54 floats, 9 core globals (54..62), 7 diagnostics (63..69)
    if (!out || length < 63) return;
    for (int c = 0; c < kNumChannels; ++c) {
        int base = c * 9;
        const auto& m = channels_[c].meter;
        out[base + 0] = m.getPeakL();
        out[base + 1] = m.getPeakR();
        out[base + 2] = m.getRmsL();
        out[base + 3] = m.getRmsR();
        out[base + 4] = m.getHoldL();
        out[base + 5] = m.getHoldR();
        out[base + 6] = m.isClipped() ? 1.0f : 0.0f;
        out[base + 7] = channels_[c].comp.getLastGainReductionDb();
        out[base + 8] = channels_[c].denoiser.getLearnProgress();
    }
    int sr = std::max(8000, sampleRate_.load());
    int burst = framesPerBurst_.load();
    float estLat = measuredLatencyMs_.load();
    if (estLat <= 0.01f) {
        estLat = (static_cast<float>(burst) / static_cast<float>(sr)) * 1000.0f;
    }
    out[54] = (running_.load() || restarting_.load()) ? 1.0f : 0.0f;
    out[55] = static_cast<float>(sr);
    out[56] = static_cast<float>(burst);
    out[57] = estLat;
    out[58] = static_cast<float>(xrunCount_.load());
    out[59] = bgmPlayer_.getPositionSec();
    out[60] = bgmPlayer_.getDurationSec();
    out[61] = bgmPlayer_.isPlaying() ? 1.0f : 0.0f;
    out[62] = appCaptureRing_.isActive() ? 1.0f : 0.0f;
    if (length >= 70) {
        out[63] = static_cast<float>(bufferSizeFrames_.load());
        out[64] = static_cast<float>(bufferCapacityFrames_.load());
        out[65] = inputLatencyMs_.load();
        out[66] = static_cast<float>(audioApiCode_.load());
        out[67] = static_cast<float>(perfModeCode_.load());
        out[68] = static_cast<float>(sharingModeCode_.load());
        out[69] = static_cast<float>(inputBufferFrames_.load());
    }
}

} // namespace mixdeck
