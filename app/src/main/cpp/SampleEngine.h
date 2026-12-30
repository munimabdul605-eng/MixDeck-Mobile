#pragma once

#include "DspProcessors.h"

#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace mixdeck {

/**
 * 64-slot Sample Pad engine (4 banks x 16 pads), up to 16 polyphonic voices.
 * Supports ONE_SHOT (0), LOOP (1), HOLD (2), per-pad volume, and Choke Groups (1..4).
 */
class SampleEngine {
public:
    static constexpr int kNumPads = 64;
    static constexpr int kMaxVoices = 16;

    enum PlayMode : int {
        ModeOneShot = 0,
        ModeLoop = 1,
        ModeHold = 2
    };

    struct PadSlot {
        std::shared_ptr<const std::vector<float>> pcm; // interleaved stereo
        float volume = 1.0f;
        int mode = ModeOneShot;
        int chokeGroup = 0; // 0 = off, 1..4
    };

    struct Voice {
        bool active = false;
        int padIndex = -1;
        size_t cursorFrame = 0;
        bool fadingOut = false;
        int fadeSamplesLeft = 0;
        int totalFadeSamples = 240;
        std::shared_ptr<const std::vector<float>> pcm;
        float volume = 1.0f;
        int mode = ModeOneShot;
        int chokeGroup = 0;
    };

    void prepare(int sampleRate) {
        sampleRate_ = std::max(8000, sampleRate);
        fadeLength_ = std::max(32, static_cast<int>(0.005f * sampleRate_));
        if (!starterInitialized_) {
            initStarterKit(sampleRate_);
            starterInitialized_ = true;
        }
    }

    void setPadPcm(int index, const float* interleavedStereo, size_t floatCount) {
        if (index < 0 || index >= kNumPads || !interleavedStereo || floatCount < 2) return;
        auto buf = std::make_shared<std::vector<float>>(interleavedStereo, interleavedStereo + (floatCount & ~size_t(1)));
        std::lock_guard<std::mutex> lock(slotMutex_);
        slots_[index].pcm = std::move(buf);
    }

    void clearPad(int index) {
        if (index < 0 || index >= kNumPads) return;
        std::lock_guard<std::mutex> lock(slotMutex_);
        slots_[index].pcm.reset();
        pendingReleaseMask_.fetch_or(uint64_t(1) << index);
    }

    void setPadParams(int index, float volume, int mode, int chokeGroup) {
        if (index < 0 || index >= kNumPads) return;
        std::lock_guard<std::mutex> lock(slotMutex_);
        slots_[index].volume = clampFloat(volume, 0.0f, 1.5f);
        slots_[index].mode = std::max(0, std::min(2, mode));
        slots_[index].chokeGroup = std::max(0, std::min(4, chokeGroup));
    }

    void triggerPad(int index) {
        if (index < 0 || index >= kNumPads) return;
        std::lock_guard<std::mutex> lock(queueMutex_);
        pendingTriggers_.push_back(index);
    }

    void releasePad(int index) {
        if (index < 0 || index >= kNumPads) return;
        pendingReleaseMask_.fetch_or(uint64_t(1) << index);
    }

    void stopAll() {
        stopAllRequested_.store(true);
    }

    void restoreStarterKit() {
        {
            std::lock_guard<std::mutex> lock(queueMutex_);
            pendingTriggers_.clear();
        }
        {
            std::lock_guard<std::mutex> lock(slotMutex_);
            for (auto& slot : slots_) {
                slot.pcm.reset();
                slot.volume = 1.0f;
                slot.mode = ModeOneShot;
                slot.chokeGroup = 0;
            }
        }
        stopAllRequested_.store(true);
        activePadsMask_.store(0);
        starterInitialized_ = false;
        initStarterKit(sampleRate_);
        starterInitialized_ = true;
    }

    uint64_t getActivePadsMask() const {
        return activePadsMask_.load();
    }

    /**
     * Synthesizes 8 crisp starter sounds into Bank A (pads 0..7) so Phase 1 is
     * immediately playable without external files.
     */
    void initStarterKit(int sampleRate) {
        int sr = std::max(8000, sampleRate);
        // 0: Air Horn (brass dual saw chord with quick pitch drop)
        storeSynthPad(0, sr, 0.55f, [sr](size_t i, size_t total) -> std::pair<float, float> {
            float t = static_cast<float>(i) / sr;
            float env = std::min(1.0f, t / 0.01f) * std::exp(-t * 2.2f);
            float f1 = 440.0f * (1.0f + 0.04f * std::exp(-t * 25.0f));
            float f2 = 554.37f * (1.0f + 0.04f * std::exp(-t * 25.0f));
            float s1 = 2.0f * std::fmod(t * f1, 1.0f) - 1.0f;
            float s2 = 2.0f * std::fmod(t * f2, 1.0f) - 1.0f;
            float v = (s1 * 0.5f + s2 * 0.45f) * env * 0.45f;
            return {v, v};
        });
        // 1: Rimshot (sharp transient + woody click)
        storeSynthPad(1, sr, 0.18f, [sr](size_t i, size_t) -> std::pair<float, float> {
            float t = static_cast<float>(i) / sr;
            float tone = std::sin(2.0f * kPi * 1650.0f * t) * std::exp(-t * 48.0f);
            float body = std::sin(2.0f * kPi * 420.0f * t) * std::exp(-t * 32.0f);
            float noise = hashNoise(i) * std::exp(-t * 60.0f);
            float v = (tone * 0.5f + body * 0.45f + noise * 0.35f) * 0.7f;
            return {v, v};
        });
        // 2: Applause (filtered multi-burst crowd texture)
        storeSynthPad(2, sr, 1.40f, [sr](size_t i, size_t total) -> std::pair<float, float> {
            float t = static_cast<float>(i) / sr;
            float dur = static_cast<float>(total) / sr;
            float env = std::min(1.0f, t / 0.08f) * std::min(1.0f, (dur - t) / 0.35f);
            float clapsL = 0.0f, clapsR = 0.0f;
            for (int k = 0; k < 5; ++k) {
                float rate = 7.0f + k * 2.3f;
                float phase = std::fmod(t * rate + k * 0.19f, 1.0f);
                float burst = std::exp(-phase * 14.0f);
                clapsL += hashNoise(i * 3 + k) * burst;
                clapsR += hashNoise(i * 5 + k + 17) * burst;
            }
            return {clapsL * env * 0.16f, clapsR * env * 0.16f};
        });
        // 3: Bell Ding (bright harmonic chime)
        storeSynthPad(3, sr, 0.90f, [sr](size_t i, size_t) -> std::pair<float, float> {
            float t = static_cast<float>(i) / sr;
            float s = std::sin(2.0f * kPi * 1318.5f * t) * std::exp(-t * 4.5f)
                    + 0.4f * std::sin(2.0f * kPi * 2637.0f * t) * std::exp(-t * 7.5f)
                    + 0.2f * std::sin(2.0f * kPi * 3951.0f * t) * std::exp(-t * 10.0f);
            float v = s * 0.45f;
            return {v, v};
        });
        // 4: Wrong Buzzer (low detuned square buzz)
        storeSynthPad(4, sr, 0.45f, [sr](size_t i, size_t total) -> std::pair<float, float> {
            float t = static_cast<float>(i) / sr;
            float dur = static_cast<float>(total) / sr;
            float env = std::min(1.0f, t / 0.01f) * std::min(1.0f, (dur - t) / 0.04f);
            float sq1 = std::sin(2.0f * kPi * 145.0f * t) >= 0.0f ? 1.0f : -1.0f;
            float sq2 = std::sin(2.0f * kPi * 151.0f * t) >= 0.0f ? 1.0f : -1.0f;
            float v = (sq1 + sq2) * 0.22f * env;
            return {v, v};
        });
        // 5: Whoosh Riser (swept band noise)
        storeSynthPad(5, sr, 0.70f, [sr](size_t i, size_t total) -> std::pair<float, float> {
            float p = static_cast<float>(i) / std::max<size_t>(1, total);
            float env = std::sin(kPi * p);
            float tone = std::sin(2.0f * kPi * (180.0f + 950.0f * p * p) * (static_cast<float>(i) / sr));
            float n = hashNoise(i) * 0.55f + tone * 0.35f;
            float v = n * env * 0.42f;
            return {v * (0.8f + 0.2f * p), v * (1.0f - 0.2f * p)};
        });
        // 6: Sub Drop (808 punch downward sweep)
        storeSynthPad(6, sr, 0.75f, [sr](size_t i, size_t) -> std::pair<float, float> {
            float t = static_cast<float>(i) / sr;
            float freq = 42.0f + 135.0f * std::exp(-t * 11.0f);
            float phase = 2.0f * kPi * (42.0f * t - (135.0f / 11.0f) * std::exp(-t * 11.0f));
            float env = std::min(1.0f, t / 0.004f) * std::exp(-t * 3.8f);
            float v = std::sin(phase) * env * 0.75f;
            (void)freq;
            return {v, v};
        });
        // 7: Click Cue (metronome woodblock tick)
        storeSynthPad(7, sr, 0.08f, [sr](size_t i, size_t) -> std::pair<float, float> {
            float t = static_cast<float>(i) / sr;
            float v = std::sin(2.0f * kPi * 1000.0f * t) * std::exp(-t * 75.0f) * 0.65f;
            return {v, v};
        });
    }

    /**
     * Renders active sample voices into output interleaved stereo buffer (adds to or overwrites).
     * Real-time safe: uses try_lock() only.
     */
    void render(float* outInterleaved, int32_t numFrames) {
        std::fill(outInterleaved, outInterleaved + numFrames * 2, 0.0f);

        if (stopAllRequested_.exchange(false)) {
            for (auto& v : voices_) {
                if (v.active && !v.fadingOut) {
                    v.fadingOut = true;
                    v.fadeSamplesLeft = fadeLength_;
                    v.totalFadeSamples = fadeLength_;
                }
            }
        }

        uint64_t releaseMask = pendingReleaseMask_.exchange(0);
        if (releaseMask != 0) {
            for (auto& v : voices_) {
                if (v.active && !v.fadingOut && v.padIndex >= 0 && ((releaseMask >> v.padIndex) & 1ULL)) {
                    v.fadingOut = true;
                    v.fadeSamplesLeft = fadeLength_;
                    v.totalFadeSamples = fadeLength_;
                }
            }
        }

        // Process queued triggers without blocking
        if (queueMutex_.try_lock()) {
            std::vector<int> triggers;
            triggers.swap(pendingTriggers_);
            queueMutex_.unlock();

            if (!triggers.empty() && slotMutex_.try_lock()) {
                for (int idx : triggers) {
                    if (idx < 0 || idx >= kNumPads) continue;
                    const auto& slot = slots_[idx];
                    if (!slot.pcm || slot.pcm->size() < 2) continue;

                    // Toggle behavior for LOOP pads already playing
                    if (slot.mode == ModeLoop) {
                        bool alreadyLooping = false;
                        for (auto& v : voices_) {
                            if (v.active && !v.fadingOut && v.padIndex == idx) {
                                v.fadingOut = true;
                                v.fadeSamplesLeft = fadeLength_;
                                v.totalFadeSamples = fadeLength_;
                                alreadyLooping = true;
                            }
                        }
                        if (alreadyLooping) continue;
                    }

                    // Apply choke group or single-instance retrigger for same pad
                    for (auto& v : voices_) {
                        if (!v.active || v.fadingOut) continue;
                        if (v.padIndex == idx || (slot.chokeGroup > 0 && v.chokeGroup == slot.chokeGroup)) {
                            v.fadingOut = true;
                            v.fadeSamplesLeft = fadeLength_;
                            v.totalFadeSamples = fadeLength_;
                        }
                    }

                    // Allocate free voice (or steal oldest active voice)
                    Voice* target = nullptr;
                    for (auto& v : voices_) {
                        if (!v.active) {
                            target = &v;
                            break;
                        }
                    }
                    if (!target) target = &voices_[0];

                    target->active = true;
                    target->padIndex = idx;
                    target->cursorFrame = 0;
                    target->fadingOut = false;
                    target->fadeSamplesLeft = 0;
                    target->totalFadeSamples = fadeLength_;
                    target->pcm = slot.pcm;
                    target->volume = slot.volume;
                    target->mode = slot.mode;
                    target->chokeGroup = slot.chokeGroup;
                }
                slotMutex_.unlock();
            }
        }

        uint64_t mask = 0;
        for (auto& v : voices_) {
            if (!v.active || !v.pcm || v.pcm->size() < 2) {
                v.active = false;
                continue;
            }
            const auto& data = *v.pcm;
            size_t totalFrames = data.size() / 2;

            for (int32_t i = 0; i < numFrames; ++i) {
                if (v.cursorFrame >= totalFrames) {
                    if (v.mode == ModeLoop && !v.fadingOut) {
                        v.cursorFrame = 0;
                    } else {
                        v.active = false;
                        v.pcm.reset();
                        break;
                    }
                }

                float gain = v.volume;
                if (v.fadingOut) {
                    if (v.fadeSamplesLeft <= 0) {
                        v.active = false;
                        v.pcm.reset();
                        break;
                    }
                    gain *= static_cast<float>(v.fadeSamplesLeft) / std::max(1, v.totalFadeSamples);
                    --v.fadeSamplesLeft;
                }

                outInterleaved[i * 2] += data[v.cursorFrame * 2] * gain;
                outInterleaved[i * 2 + 1] += data[v.cursorFrame * 2 + 1] * gain;
                ++v.cursorFrame;
            }

            if (v.active && v.padIndex >= 0 && v.padIndex < kNumPads) {
                mask |= (uint64_t(1) << v.padIndex);
            }
        }
        activePadsMask_.store(mask);
    }

private:
    static float hashNoise(size_t n) {
        uint32_t x = static_cast<uint32_t>(n * 747796405U + 2891336453U);
        x = ((x >> ((x >> 28U) + 4U)) ^ x) * 277803737U;
        x = (x >> 22U) ^ x;
        return (static_cast<float>(x) / 2147483648.0f) - 1.0f;
    }

    template <typename Fn>
    void storeSynthPad(int index, int sr, float durationSec, Fn fn) {
        size_t totalFrames = std::max<size_t>(64, static_cast<size_t>(sr * durationSec));
        auto buf = std::make_shared<std::vector<float>>(totalFrames * 2);
        for (size_t i = 0; i < totalFrames; ++i) {
            auto [l, r] = fn(i, totalFrames);
            (*buf)[i * 2] = clampFloat(l, -1.0f, 1.0f);
            (*buf)[i * 2 + 1] = clampFloat(r, -1.0f, 1.0f);
        }
        std::lock_guard<std::mutex> lock(slotMutex_);
        slots_[index].pcm = std::move(buf);
    }

    int sampleRate_ = 48000;
    int fadeLength_ = 240;
    bool starterInitialized_ = false;

    std::mutex slotMutex_;
    std::array<PadSlot, kNumPads> slots_;
    std::array<Voice, kMaxVoices> voices_;

    std::mutex queueMutex_;
    std::vector<int> pendingTriggers_;
    std::atomic<uint64_t> pendingReleaseMask_{0};
    std::atomic<bool> stopAllRequested_{false};
    std::atomic<uint64_t> activePadsMask_{0};
};

} // namespace mixdeck
