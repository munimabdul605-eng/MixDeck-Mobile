#include "BgmPlayer.h"
#include "DspProcessors.h"
#include "SampleEngine.h"

#include <cassert>
#include <cmath>
#include <iostream>
#include <vector>

using namespace mixdeck;

static float rmsOf(const std::vector<float>& buf) {
    double sum = 0.0;
    for (float v : buf) {
        assert(std::isfinite(v));
        sum += static_cast<double>(v) * v;
    }
    return static_cast<float>(std::sqrt(sum / std::max<size_t>(1, buf.size())));
}

int main() {
    constexpr int kSr = 48000;
    constexpr int kFrames = 2048;

    // 1. HPF attenuates 40 Hz more than 5000 Hz
    {
        ChannelEq eqLow, eqHigh;
        eqLow.prepare(kSr);
        eqHigh.prepare(kSr);
        eqLow.setFilter(true, 250.0f, false, 16000.0f);
        eqHigh.setFilter(true, 250.0f, false, 16000.0f);

        std::vector<float> buf40(kFrames * 2), buf5k(kFrames * 2);
        for (int i = 0; i < kFrames; ++i) {
            float t = static_cast<float>(i) / kSr;
            float s40 = 0.5f * std::sin(2.0f * kPi * 40.0f * t);
            float s5k = 0.5f * std::sin(2.0f * kPi * 5000.0f * t);
            buf40[i * 2] = buf40[i * 2 + 1] = s40;
            buf5k[i * 2] = buf5k[i * 2 + 1] = s5k;
        }
        eqLow.processStereo(buf40.data(), kFrames);
        eqHigh.processStereo(buf5k.data(), kFrames);
        assert(rmsOf(buf40) < rmsOf(buf5k) * 0.25f);
    }

    // 2. NoiseGate attenuates quiet signal below threshold
    {
        NoiseGate gate;
        gate.prepare(kSr);
        gate.setParams(true, -20.0f); // threshold ~0.1
        std::vector<float> quiet(kFrames * 2, 0.01f); // -40 dBFS
        for (int pass = 0; pass < 4; ++pass) {
            gate.processStereo(quiet.data(), kFrames);
        }
        assert(rmsOf(quiet) < 0.002f);
    }

    // 3. Compressor reduces gain above threshold
    {
        Compressor comp;
        comp.prepare(kSr);
        comp.setParams(true, -24.0f, 6.0f, 0.0f);
        std::vector<float> loud(kFrames * 2);
        for (int i = 0; i < kFrames; ++i) {
            float s = 0.8f * std::sin(2.0f * kPi * 440.0f * i / kSr);
            loud[i * 2] = loud[i * 2 + 1] = s;
        }
        float inRms = rmsOf(loud);
        comp.processStereo(loud.data(), kFrames);
        assert(rmsOf(loud) < inRms * 0.7f);
        assert(comp.getLastGainReductionDb() > 3.0f);
    }

    // 4. Reverb and Delay produce non-silent wet tail
    {
        StereoReverb rev;
        rev.prepare(kSr);
        rev.setParams(true, 0.7f, 0.4f, 0.8f);
        StereoDelay dly;
        dly.prepare(kSr);
        dly.setParams(true, 40.0f, 0.5f, true, 0.8f);

        std::vector<float> impulse(4096 * 2, 0.0f);
        impulse[0] = impulse[1] = 0.8f;
        rev.processStereo(impulse.data(), 4096);
        dly.processStereo(impulse.data(), 4096);

        float tailSum = 0.0f;
        for (size_t i = 2000; i < impulse.size(); ++i) {
            assert(std::isfinite(impulse[i]));
            tailSum += std::fabs(impulse[i]);
        }
        assert(tailSum > 0.05f);
    }

    // 5. SampleEngine starter kit, Choke Group, and Stop All
    {
        SampleEngine se;
        se.prepare(kSr);
        for (int p = 0; p < 8; ++p) {
            se.setPadParams(p, 1.0f, SampleEngine::ModeOneShot, 1);
            se.triggerPad(p);
            std::vector<float> out(512 * 2, 0.0f);
            se.render(out.data(), 512);
            assert(rmsOf(out) > 0.005f);
        }
        se.stopAll();
        std::vector<float> tail(1024 * 2, 0.0f);
        se.render(tail.data(), 1024); // completes 5ms fade-out
        se.render(tail.data(), 1024);
        assert(rmsOf(tail) < 1e-5f);
        assert(se.getActivePadsMask() == 0ULL);
    }

    // 6. BgmPlayer load, play, loop, seek (including seek while paused)
    {
        BgmPlayer bgm;
        std::vector<float> track(kSr * 2, 0.25f); // 1.0 sec
        bgm.setPcm(track.data(), track.size(), kSr);
        bgm.seekNormalized(0.5f);
        assert(!bgm.isPlaying());
        assert(std::fabs(bgm.getPositionSec() - 0.5f) < 0.02f);

        bgm.setLoop(true);
        bgm.setPlaying(true);
        std::vector<float> out(1024 * 2, 0.0f);
        bgm.render(out.data(), 1024);
        assert(std::fabs(rmsOf(out) - 0.25f) < 1e-4f);
        assert(bgm.isPlaying());
    }

    // 7. SampleEngine restoreStarterKit replaces cleared pads and resets custom slots
    {
        SampleEngine se;
        se.prepare(kSr);
        se.clearPad(0);
        std::vector<float> custom(512 * 2, 0.3f);
        se.setPadPcm(12, custom.data(), custom.size());
        se.restoreStarterKit();

        se.triggerPad(0);
        std::vector<float> out0(512 * 2, 0.0f);
        se.render(out0.data(), 512);
        assert(rmsOf(out0) > 0.005f);

        se.stopAll();
        std::vector<float> clearOut(1024 * 2, 0.0f);
        se.render(clearOut.data(), 1024);
        se.render(clearOut.data(), 1024);

        se.triggerPad(12);
        std::vector<float> out12(512 * 2, 0.0f);
        se.render(out12.data(), 512);
        assert(rmsOf(out12) < 1e-5f);
    }

    // 8. NoiseGate passes loud signal above threshold while attenuating low noise
    {
        NoiseGate masterGate;
        masterGate.prepare(kSr);
        masterGate.setParams(true, -24.0f);
        std::vector<float> loud(kFrames * 2, 0.5f);
        masterGate.processStereo(loud.data(), kFrames);
        assert(rmsOf(loud) > 0.4f);
    }

    // 9. VoiceDenoiser Learn profiler + steady-noise reduction + vocal pass-through
    {
        VoiceDenoiser vd;
        vd.prepare(kSr);
        vd.setParams(true, 0.9f, -24.0f);
        assert(vd.getLearnProgress() < 0.0f);
        vd.startLearn();

        // Feed 1.6s of steady broadband room noise (0.04 amplitude)
        const int learnFrames = static_cast<int>(kSr * 1.6f);
        std::vector<float> noise(learnFrames * 2);
        for (int i = 0; i < learnFrames; ++i) {
            float n = ((static_cast<uint32_t>(i * 1103515245U + 12345U) >> 16) / 32768.0f - 1.0f) * 0.04f;
            noise[i * 2] = noise[i * 2 + 1] = n;
        }
        vd.processStereo(noise.data(), learnFrames);
        assert(vd.getLearnProgress() >= 1.5f);

        // Process steady noise after learning -> should attenuate significantly
        std::vector<float> testNoise(4096 * 2);
        for (int i = 0; i < 4096; ++i) {
            float n = ((static_cast<uint32_t>((i + 50000) * 1103515245U + 12345U) >> 16) / 32768.0f - 1.0f) * 0.03f;
            testNoise[i * 2] = testNoise[i * 2 + 1] = n;
        }
        float inNoiseRms = rmsOf(testNoise);
        vd.processStereo(testNoise.data(), 4096);
        // Check last half after 65ms release settles
        std::vector<float> tailNoise(testNoise.begin() + 4096, testNoise.end());
        assert(rmsOf(tailNoise) < inNoiseRms * 0.30f);

        // Process loud 650 Hz vocal tone -> unity partition preserves near-unity level
        std::vector<float> vocal(4096 * 2);
        for (int i = 0; i < 4096; ++i) {
            float v = 0.5f * std::sin(2.0f * kPi * 650.0f * i / kSr);
            vocal[i * 2] = vocal[i * 2 + 1] = v;
        }
        float inVocalRms = rmsOf(vocal);
        vd.processStereo(vocal.data(), 4096);
        std::vector<float> tailVocal(vocal.begin() + 4096, vocal.end());
        assert(rmsOf(tailVocal) > inVocalRms * 0.88f);
    }

    // 10. AppCaptureRingBuffer push/pop/active/clear
    {
        AppCaptureRingBuffer ring;
        ring.clear();
        assert(!ring.isActive());
        std::vector<float> src(512, 0.33f);
        ring.push(src.data(), src.size());
        assert(ring.isActive());
        std::vector<float> dst(512, 0.0f);
        ring.pop(dst.data(), dst.size());
        assert(std::fabs(dst[0] - 0.33f) < 1e-5f);
        assert(std::fabs(dst[511] - 0.33f) < 1e-5f);
        ring.clear();
        assert(!ring.isActive());
        ring.pop(dst.data(), dst.size());
        assert(rmsOf(dst) < 1e-6f);
    }

    // 11. Studio StereoReverb: immediate early reflections + lush tail + max-room stability
    {
        StereoReverb rev;
        rev.prepare(kSr);
        rev.setParams(true, 0.72f, 0.32f, 0.45f);
        std::vector<float> impulse(24000 * 2, 0.0f);
        impulse[0] = impulse[1] = 0.85f;
        rev.processStereo(impulse.data(), 24000);

        float earlyEnergy = 0.0f;
        for (int f = 140; f <= 300; ++f) {
            earlyEnergy += std::fabs(impulse[f * 2]) + std::fabs(impulse[f * 2 + 1]);
        }
        float lateEnergy = 0.0f;
        for (int f = 1500; f < 24000; ++f) {
            lateEnergy += std::fabs(impulse[f * 2]) + std::fabs(impulse[f * 2 + 1]);
        }
        assert(earlyEnergy > 0.02f);
        assert(lateEnergy > 20.0f);
        assert(rmsOf(impulse) > 0.004f);

        // Realistic 50ms vocal syllable must sustain strong lush wet tail
        rev.prepare(kSr);
        rev.setWetOnly(true);
        rev.setParams(true, 0.74f, 0.30f, 0.75f);
        std::vector<float> syllable(24000 * 2, 0.0f);
        for (int f = 0; f < 2400; ++f) {
            float v = 0.6f * std::sin(2.0f * kPi * 300.0f * f / kSr);
            syllable[f * 2] = syllable[f * 2 + 1] = v;
        }
        rev.processStereo(syllable.data(), 24000);
        std::vector<float> afterSyllable(syllable.begin() + 3000 * 2, syllable.end());
        assert(rmsOf(afterSyllable) > 0.08f);

        rev.setWetOnly(false);
        rev.setParams(true, 0.96f, 0.05f, 1.0f);
        std::vector<float> burst(48000 * 2, 0.0f);
        for (int f = 0; f < 4000; ++f) {
            float v = 0.75f * std::sin(2.0f * kPi * 320.0f * f / kSr);
            burst[f * 2] = burst[f * 2 + 1] = v;
        }
        rev.processStereo(burst.data(), 48000);
        for (float v : burst) {
            assert(std::isfinite(v));
            assert(std::fabs(v) < 3.0f);
        }
    }

    // 12. FX Bus wetOnly mode: zero dry bleed at frame 0, silent when disabled, rich wet tail when enabled
    {
        StereoReverb busRev;
        busRev.prepare(kSr);
        busRev.setWetOnly(true);
        busRev.setParams(true, 0.74f, 0.30f, 0.75f);

        std::vector<float> imp(4096 * 2, 0.0f);
        imp[0] = imp[1] = 0.9f;
        busRev.processStereo(imp.data(), 4096);
        assert(std::fabs(imp[0]) < 1e-6f);
        assert(std::fabs(imp[1]) < 1e-6f);
        assert(rmsOf(imp) > 0.008f);

        busRev.setParams(false, 0.74f, 0.30f, 0.75f);
        std::vector<float> offBuf(512 * 2, 0.5f);
        busRev.processStereo(offBuf.data(), 512);
        assert(rmsOf(offBuf) < 1e-6f);

        StereoDelay busDly;
        busDly.prepare(kSr);
        busDly.setWetOnly(true);
        busDly.setParams(true, 100.0f, 0.35f, true, 0.5f);
        std::vector<float> dlyImp(9600 * 2, 0.0f);
        dlyImp[0] = dlyImp[1] = 0.8f;
        busDly.processStereo(dlyImp.data(), 9600);
        assert(std::fabs(dlyImp[0]) < 1e-6f);
        assert(std::fabs(dlyImp[4800 * 2]) > 0.2f);
    }

    // 13. StereoReverb multi-sample-rate stability (44.1 kHz & 48 kHz)
    for (int sr : {44100, 48000}) {
        StereoReverb revSr;
        revSr.prepare(static_cast<float>(sr));
        revSr.setParams(true, 2, 0.80f, 0.25f, 0.60f);
        std::vector<float> tone(sr * 2, 0.0f);
        for (int i = 0; i < sr / 4; ++i) {
            float v = 0.6f * std::sin(2.0f * kPi * 523.25f * i / sr);
            tone[i * 2] = tone[i * 2 + 1] = v;
        }
        revSr.processStereo(tone.data(), sr);
        assert(rmsOf(tone) > 0.04f);
    }

    // 14. All 4 Reverb modes (Room, Plate, Hall, Cathedral) finite + Cathedral tail > Room tail
    {
        float roomTailRms = 0.0f;
        float cathedralTailRms = 0.0f;
        for (int mode = 0; mode < 4; ++mode) {
            StereoReverb revMode;
            revMode.prepare(kSr);
            revMode.setWetOnly(true);
            revMode.setParams(true, mode, 0.72f, 0.30f, 0.80f);
            std::vector<float> buf(kSr * 2, 0.0f);
            for (int f = 0; f < 2400; ++f) {
                float v = 0.5f * std::sin(2.0f * kPi * 440.0f * f / kSr);
                buf[f * 2] = buf[f * 2 + 1] = v;
            }
            revMode.processStereo(buf.data(), kSr);
            std::vector<float> lateTail(buf.begin() + (kSr / 2) * 2, buf.end());
            float r = rmsOf(lateTail);
            assert(std::isfinite(r) && r > 0.002f);
            if (mode == 0) roomTailRms = r;
            if (mode == 3) cathedralTailRms = r;
        }
        assert(cathedralTailRms > roomTailRms * 10.0f);
    }

    // 15. NoiseGate 4dB hysteresis: opens at thresh+2dB, stays open at thresh-2dB, closes at thresh-8dB
    {
        NoiseGate gate;
        gate.prepare(kSr);
        gate.setParams(true, -20.0f); // open thresh ~0.1, close thresh -24dB ~0.0631

        std::vector<float> openBuf(4096 * 2, 0.126f); // -18 dBFS (above -20 dB)
        gate.processStereo(openBuf.data(), 4096);
        assert(std::fabs(openBuf[4095 * 2]) > 0.11f);

        std::vector<float> hystBuf(4096 * 2, 0.0794f); // -22 dBFS (between -24 and -20)
        gate.processStereo(hystBuf.data(), 4096);
        assert(std::fabs(hystBuf[4095 * 2]) > 0.07f); // hysteresis holds open

        std::vector<float> lowBuf(16384 * 2, 0.0398f); // -28 dBFS (below -24 dB)
        gate.processStereo(lowBuf.data(), 16384);
        assert(std::fabs(lowBuf[16383 * 2]) < 0.002f); // closes smoothly to soft floor
    }

    // 16. Compressor 6dB soft-knee gently compresses right at threshold (over = 0 dB)
    {
        Compressor comp;
        comp.prepare(kSr);
        comp.setParams(true, -18.0f, 6.0f, 0.0f);
        float threshAmp = dbToLinear(-18.0f);
        std::vector<float> atThresh(4096 * 2, threshAmp);
        comp.processStereo(atThresh.data(), 4096);
        assert(comp.getLastGainReductionDb() > 0.45f);
    }

    // 17. StereoDelay warm feedback shapes highs (10kHz repeat softer than 1kHz repeat) + live time sweep finite
    {
        auto measureSecondRepeat = [&](float freqHz) -> float {
            StereoDelay dly;
            dly.prepare(kSr);
            dly.setWetOnly(true);
            dly.setParams(true, 40.0f, 0.70f, false, 1.0f);
            std::vector<float> buf(9600 * 2, 0.0f);
            for (int f = 0; f < 480; ++f) {
                float s = 0.6f * std::sin(2.0f * kPi * freqHz * f / kSr);
                buf[f * 2] = buf[f * 2 + 1] = s;
            }
            dly.processStereo(buf.data(), 9600);
            // Check second repeat (~80ms = frame 3840..4800) where feedback filter has acted
            std::vector<float> rep2(buf.begin() + 3840 * 2, buf.begin() + 4800 * 2);
            return rmsOf(rep2);
        };
        float r1k = measureSecondRepeat(1000.0f);
        float r10k = measureSecondRepeat(10000.0f);
        assert(r1k > r10k * 1.4f);

        // Sweeping DelayTime live stays finite and click-safe
        StereoDelay sweepDly;
        sweepDly.prepare(kSr);
        sweepDly.setParams(true, 60.0f, 0.4f, true, 0.5f);
        std::vector<float> chunk(512 * 2, 0.3f);
        for (int step = 0; step < 10; ++step) {
            sweepDly.setParams(true, 60.0f + step * 35.0f, 0.4f, true, 0.5f);
            sweepDly.processStereo(chunk.data(), 512);
            assert(std::isfinite(rmsOf(chunk)));
        }
    }

    // 18. AppCaptureRingBuffer active lag clamp + VoiceDenoiser auto-adapt noise floor before Learn
    {
        AppCaptureRingBuffer ring;
        ring.clear();
        std::vector<float> oldData(8192, 0.1f);
        for (int i = 4096; i < 8192; ++i) oldData[i] = 0.77f;
        ring.push(oldData.data(), oldData.size());
        std::vector<float> out(512, 0.0f);
        ring.pop(out.data(), out.size());
        // Must drop stale 0.1f backlog and jump into fresh ~21ms tail (0.77f)
        assert(std::fabs(out[0] - 0.77f) < 1e-5f);

        VoiceDenoiser vdAuto;
        vdAuto.prepare(kSr);
        vdAuto.setParams(true, 0.90f, -24.0f); // No Learn called!
        const int adaptFrames = static_cast<int>(kSr * 2.5f);
        std::vector<float> steadyFan(adaptFrames * 2);
        for (int i = 0; i < adaptFrames; ++i) {
            float n = ((static_cast<uint32_t>(i * 1103515245U + 12345U) >> 16) / 32768.0f - 1.0f) * 0.03f;
            steadyFan[i * 2] = steadyFan[i * 2 + 1] = n;
        }
        vdAuto.processStereo(steadyFan.data(), adaptFrames);
        std::vector<float> lateFan(steadyFan.begin() + (adaptFrames - 4096) * 2, steadyFan.end());
        assert(rmsOf(lateFan) < 0.012f); // auto-adapted down from 0.0173 RMS without Learn
    }

    // 19. computeTargetBufferFrames profiles + large-chunk AppCaptureRingBuffer non-starving clamp
    {
        // Auto (0) on low wired burst -> 2x burst; on high USB burst (>=256) -> 1x burst
        assert(computeTargetBufferFrames(96, 1024, 0, false) == 192);
        assert(computeTargetBufferFrames(192, 1024, 0, false) == 384);
        assert(computeTargetBufferFrames(480, 2048, 0, false) == 480);
        assert(computeTargetBufferFrames(960, 3840, 0, false) == 960);
        // Auto (0) on Bluetooth -> 3x on <960 bursts (e.g. 480 -> 1440), 2x on >=960 bursts
        assert(computeTargetBufferFrames(480, 3840, 0, true) == 1440);
        assert(computeTargetBufferFrames(960, 3840, 0, true) == 1920);
        assert(computeTargetBufferFrames(192, 1920, 0, true) == 576);
        // Explicit profiles 1..4 & clamping to [burst, cap]
        assert(computeTargetBufferFrames(192, 1024, 1, false) == 192);
        assert(computeTargetBufferFrames(192, 1024, 2, false) == 384);
        assert(computeTargetBufferFrames(192, 1024, 3, false) == 576);
        assert(computeTargetBufferFrames(192, 1024, 4, false) == 768);
        assert(computeTargetBufferFrames(480, 768, 4, false) == 768);

        // Large-chunk AppCaptureRingBuffer pop never starves when count = 2048
        AppCaptureRingBuffer largeRing;
        largeRing.clear();
        std::vector<float> feed(6144, 0.25f);
        for (size_t i = 4096; i < feed.size(); ++i) feed[i] = 0.88f;
        largeRing.push(feed.data(), feed.size());
        std::vector<float> popOut(2048, 0.0f);
        largeRing.pop(popOut.data(), popOut.size());
        assert(std::fabs(popOut[0] - 0.88f) < 1e-5f);
        assert(std::fabs(popOut[2047] - 0.88f) < 1e-5f);
    }

    // 20. applyMicContinuity smooths partial reads & post-drain splices without hard clicks
    {
        float lastSample = 0.0f;
        std::vector<float> partial(128, 0.0f);
        for (int i = 0; i < 64; ++i) partial[i] = 0.8f;
        applyMicContinuity(partial.data(), 128, 64, false, lastSample);
        assert(std::fabs(partial[64] - partial[63]) < 0.12f);
        assert(std::fabs(partial[127]) < 0.01f);

        lastSample = 0.8f;
        std::vector<float> spliced(64, -0.8f);
        applyMicContinuity(spliced.data(), 64, 64, true, lastSample);
        assert(std::fabs(spliced[0] - 0.8f) < 0.10f);
        assert(std::fabs(spliced[31] - (-0.8f)) < 1e-4f);
        assert(std::fabs(lastSample - (-0.8f)) < 1e-4f);
    }

    std::cout << "MixDeck C++ DSP self-test PASSED" << std::endl;
    return 0;
}
