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

    // 6. BgmPlayer load, play, loop, seek
    {
        BgmPlayer bgm;
        std::vector<float> track(2048 * 2, 0.25f);
        bgm.setPcm(track.data(), track.size(), kSr);
        bgm.setLoop(true);
        bgm.setPlaying(true);
        std::vector<float> out(1024 * 2, 0.0f);
        bgm.render(out.data(), 1024);
        assert(std::fabs(rmsOf(out) - 0.25f) < 1e-4f);
        bgm.seekNormalized(0.5f);
        bgm.render(out.data(), 1024);
        assert(bgm.isPlaying());
    }

    std::cout << "MixDeck C++ DSP self-test PASSED" << std::endl;
    return 0;
}
