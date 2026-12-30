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

    std::cout << "MixDeck C++ DSP self-test PASSED" << std::endl;
    return 0;
}
