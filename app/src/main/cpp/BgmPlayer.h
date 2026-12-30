#pragma once

#include "DspProcessors.h"

#include <algorithm>
#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <vector>

namespace mixdeck {

/**
 * Stereo Backing Track / BGM player with atomic play/pause, loop, and seek.
 */
class BgmPlayer {
public:
    void setPcm(const float* interleavedStereo, size_t floatCount, int sampleRate) {
        std::lock_guard<std::mutex> lock(mutex_);
        sampleRate_ = std::max(8000, sampleRate);
        if (interleavedStereo && floatCount >= 2) {
            pcm_ = std::make_shared<std::vector<float>>(
                interleavedStereo, interleavedStereo + (floatCount & ~size_t(1)));
            totalFrames_ = pcm_->size() / 2;
        } else {
            pcm_.reset();
            totalFrames_ = 0;
        }
        cursorFrame_ = 0;
        playing_.store(false);
        positionSec_.store(0.0f);
        durationSec_.store(totalFrames_ > 0 ? static_cast<float>(totalFrames_) / sampleRate_ : 0.0f);
    }

    void clear() {
        std::lock_guard<std::mutex> lock(mutex_);
        pcm_.reset();
        totalFrames_ = 0;
        cursorFrame_ = 0;
        playing_.store(false);
        positionSec_.store(0.0f);
        durationSec_.store(0.0f);
    }

    void setPlaying(bool playing) {
        if (totalFrames_ == 0) {
            playing_.store(false);
            return;
        }
        playing_.store(playing);
    }

    void setLoop(bool loop) { loop_.store(loop); }

    void seekNormalized(float norm) {
        float clamped = clampFloat(norm, 0.0f, 1.0f);
        pendingSeekNorm_.store(clamped);
        seekRequested_.store(true);
        positionSec_.store(clamped * durationSec_.load());
    }

    bool isPlaying() const { return playing_.load(); }
    float getPositionSec() const { return positionSec_.load(); }
    float getDurationSec() const { return durationSec_.load(); }

    void render(float* outInterleaved, int32_t numFrames) {
        std::fill(outInterleaved, outInterleaved + numFrames * 2, 0.0f);
        if (!playing_.load() && !seekRequested_.load()) return;

        if (!mutex_.try_lock()) return;

        if (seekRequested_.exchange(false) && totalFrames_ > 0) {
            float norm = pendingSeekNorm_.load();
            cursorFrame_ = std::min(totalFrames_ - 1, static_cast<size_t>(norm * totalFrames_));
            positionSec_.store(static_cast<float>(cursorFrame_) / sampleRate_);
        }

        if (!playing_.load() || !pcm_ || totalFrames_ == 0) {
            mutex_.unlock();
            return;
        }

        const auto& data = *pcm_;
        for (int32_t i = 0; i < numFrames; ++i) {
            if (cursorFrame_ >= totalFrames_) {
                if (loop_.load()) {
                    cursorFrame_ = 0;
                } else {
                    playing_.store(false);
                    cursorFrame_ = 0;
                    break;
                }
            }
            outInterleaved[i * 2] = data[cursorFrame_ * 2];
            outInterleaved[i * 2 + 1] = data[cursorFrame_ * 2 + 1];
            ++cursorFrame_;
        }
        positionSec_.store(static_cast<float>(cursorFrame_) / sampleRate_);
        mutex_.unlock();
    }

private:
    std::mutex mutex_;
    std::shared_ptr<const std::vector<float>> pcm_;
    size_t totalFrames_ = 0;
    size_t cursorFrame_ = 0;
    int sampleRate_ = 48000;

    std::atomic<bool> playing_{false};
    std::atomic<bool> loop_{false};
    std::atomic<bool> seekRequested_{false};
    std::atomic<float> pendingSeekNorm_{0.0f};
    std::atomic<float> positionSec_{0.0f};
    std::atomic<float> durationSec_{0.0f};
};

} // namespace mixdeck
