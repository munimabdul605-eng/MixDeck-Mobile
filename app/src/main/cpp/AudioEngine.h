#pragma once

#include "BgmPlayer.h"
#include "DspProcessors.h"
#include "SampleEngine.h"

#include <array>
#include <atomic>
#include <cstdint>
#include <memory>
#include <mutex>
#include <oboe/Oboe.h>

namespace mixdeck {

/**
 * 6-Channel real-time full-duplex Oboe Audio Engine:
 *   0 = MIC, 1 = PADS, 2 = BGM, 3 = APP, 4 = FX_BUS, 5 = MASTER
 */
class AudioEngine : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
public:
    static constexpr int kNumChannels = 6;
    static constexpr int kChMic = 0;
    static constexpr int kChPads = 1;
    static constexpr int kChBgm = 2;
    static constexpr int kChApp = 3;
    static constexpr int kChFxBus = 4;
    static constexpr int kChMaster = 5;
    static constexpr int32_t kMaxChunkFrames = 2048;

    struct ChannelStrip {
        std::atomic<float> gainDb{0.0f};
        std::atomic<float> faderDb{0.0f};
        std::atomic<float> pan{0.0f};
        std::atomic<bool> mute{false};
        std::atomic<bool> solo{false};
        std::atomic<bool> phaseInvert{false};
        std::atomic<float> sendLevel{0.0f}; // linear 0..1
        std::atomic<bool> sendPreFader{false};
        std::atomic<bool> sendMute{false};

        ChannelEq eq;
        VoiceDenoiser denoiser;
        NoiseGate gate;
        Compressor comp;
        StereoReverb reverb;
        StereoDelay delay;
        ChannelMeter meter;

        // Audio-thread smoothed scalar parameters (anti-zipper)
        float smPreScale = 1.0f;
        float smPanL = 1.0f;
        float smPanR = 1.0f;
        float smSend = 0.0f;
    };

    AudioEngine();
    ~AudioEngine() override;

    bool start();
    void stop();
    bool isRunning() const { return running_.load(); }

    void setMicPermissionGranted(bool granted);
    void setMicMonitorEnabled(bool enabled) { micMonitorEnabled_.store(enabled); }
    void setDefaultAudioValues(int32_t sampleRate, int32_t framesPerBurst);
    void setBufferProfile(int32_t profile);
    void setInputDeviceId(int32_t deviceId);
    void setOutputDeviceId(int32_t deviceId);
    void setOutputBluetoothMode(bool isBluetooth);
    void setOutputRoute(int32_t deviceId, bool isBluetooth);

    // Channel DSP & Strip setters
    void setChannelGain(int ch, float db);
    void setChannelFader(int ch, float db);
    void setChannelPan(int ch, float pan);
    void setChannelMute(int ch, bool mute);
    void setChannelSolo(int ch, bool solo);
    void setChannelPhase(int ch, bool invert);
    void setChannelSend(int ch, float level, bool preFader, bool sendMute);
    void setChannelFilter(int ch, bool hpfOn, float hpfHz, bool lpfOn, float lpfHz);
    void setChannelEq(int ch, bool eqOn, float lowDb, float midDb, float highDb);
    void setChannelDenoise(int ch, bool enabled, float amount, float rangeDb);
    void startChannelDenoiseLearn(int ch);
    void setChannelGate(int ch, bool gateOn, float thresholdDb);
    void setChannelCompressor(int ch, bool compOn, float thresholdDb, float ratio, float makeupDb);
    void setChannelReverb(int ch, bool revOn, int mode, float room, float damp, float wet);
    void setChannelDelay(int ch, bool dlyOn, float timeMs, float feedback, bool pingPong, float wet);
    void resetAllClips();

    // Pad & BGM controls
    void loadPadPcm(int idx, const float* pcm, size_t count);
    void clearPad(int idx);
    void setPadParams(int idx, float volume, int mode, int chokeGroup);
    void triggerPad(int idx);
    void releasePad(int idx);
    void stopAllPads();
    void restoreStarterKit();

    void loadBgmPcm(const float* pcm, size_t count);
    void clearBgm();
    void setBgmPlaying(bool playing);
    void setBgmLoop(bool loop);
    void seekBgm(float norm);

    // App Capture PCM feed (CH 3)
    void pushAppCapturePcm(const float* pcm, size_t count);
    void clearAppCapture();

    // Telemetry snapshot (packs 70 floats into caller array; 0..62 core + 63..69 diagnostics)
    void fillTelemetry(float* out, int length);
    uint64_t getActivePadsMask() const { return sampleEngine_.getActivePadsMask(); }

    // Oboe callbacks
    oboe::DataCallbackResult onAudioReady(
        oboe::AudioStream* oboeStream, void* audioData, int32_t numFrames) override;
    void onErrorAfterClose(oboe::AudioStream* oboeStream, oboe::Result error) override;

private:
    bool openStreamsLocked();
    void closeStreamsLocked();
    void reopenStreamsLocked();
    void applyBufferProfileLocked();
    void prepareDsp(int sampleRate);
    void processChunk(float* outInterleaved, int32_t numFrames);

    std::mutex streamMutex_;
    std::shared_ptr<oboe::AudioStream> outStream_;
    std::shared_ptr<oboe::AudioStream> inStream_;

    std::atomic<bool> running_{false};
    std::atomic<bool> restarting_{false};
    std::atomic<bool> micPermissionGranted_{false};
    std::atomic<bool> micMonitorEnabled_{false};
    std::atomic<int32_t> inputDeviceId_{0};
    std::atomic<int32_t> outputDeviceId_{0};
    std::atomic<bool> outputBluetoothMode_{false};
    std::atomic<int32_t> bufferProfile_{0};

    std::atomic<int32_t> sampleRate_{48000};
    std::atomic<int32_t> framesPerBurst_{192};
    std::atomic<int32_t> inFramesPerBurst_{192};
    std::atomic<int32_t> bufferSizeFrames_{0};
    std::atomic<int32_t> bufferCapacityFrames_{0};
    std::atomic<int32_t> inputBufferFrames_{0};
    std::atomic<int32_t> xrunCount_{0};
    std::atomic<float> measuredLatencyMs_{0.0f};
    std::atomic<float> inputLatencyMs_{0.0f};
    std::atomic<int32_t> audioApiCode_{0};
    std::atomic<int32_t> perfModeCode_{0};
    std::atomic<int32_t> sharingModeCode_{1};
    std::atomic<int32_t> inputPrimeCallbacksLeft_{0};
    int32_t latencyPollCounter_ = 0;
    float lastMicSample_ = 0.0f;
    bool needMicSplice_ = false;
    float paramSmoothCoeff_ = 0.996f;
    float smMasterGain_ = 1.0f;
    int lastPreparedSampleRate_ = 0;

    std::array<ChannelStrip, kNumChannels> channels_;
    SoftLimiter masterLimiter_;
    SampleEngine sampleEngine_;
    BgmPlayer bgmPlayer_;
    AppCaptureRingBuffer appCaptureRing_;

    // Pre-allocated audio callback scratch buffers (never reallocated in callback)
    std::array<float, kMaxChunkFrames> micMonoBuf_{};
    std::array<float, kMaxChunkFrames> micDrainBuf_{};
    std::array<std::array<float, kMaxChunkFrames * 2>, 5> chBufs_{};
    std::array<float, kMaxChunkFrames * 2> fxDelayBuf_{};
    std::array<float, kMaxChunkFrames * 2> masterBuf_{};
};

} // namespace mixdeck
