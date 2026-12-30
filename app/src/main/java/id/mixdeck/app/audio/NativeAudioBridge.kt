package id.mixdeck.app.audio

object NativeAudioBridge {
    init {
        System.loadLibrary("mixdeck_audio")
    }

    external fun startEngine(): Boolean
    external fun stopEngine()
    external fun isRunning(): Boolean

    external fun setMicPermissionGranted(granted: Boolean)
    external fun setMicMonitorEnabled(enabled: Boolean)
    external fun setInputDevice(deviceId: Int)
    external fun setOutputDevice(deviceId: Int)

    external fun setChannelGain(ch: Int, db: Float)
    external fun setChannelFader(ch: Int, db: Float)
    external fun setChannelPan(ch: Int, pan: Float)
    external fun setChannelMute(ch: Int, mute: Boolean)
    external fun setChannelSolo(ch: Int, solo: Boolean)
    external fun setChannelPhase(ch: Int, invert: Boolean)
    external fun setChannelSend(ch: Int, level: Float, preFader: Boolean, sendMute: Boolean)
    external fun setChannelFilter(ch: Int, hpfOn: Boolean, hpfHz: Float, lpfOn: Boolean, lpfHz: Float)
    external fun setChannelEq(ch: Int, eqOn: Boolean, lowDb: Float, midDb: Float, highDb: Float)
    external fun setChannelGate(ch: Int, gateOn: Boolean, thresholdDb: Float)
    external fun setChannelCompressor(ch: Int, compOn: Boolean, thresholdDb: Float, ratio: Float, makeupDb: Float)
    external fun setChannelReverb(ch: Int, revOn: Boolean, room: Float, damp: Float, wet: Float)
    external fun setChannelDelay(ch: Int, dlyOn: Boolean, timeMs: Float, feedback: Float, pingPong: Boolean, wet: Float)
    external fun resetClips()

    external fun loadPadPcm(idx: Int, pcmArray: FloatArray)
    external fun clearPad(idx: Int)
    external fun setPadParams(idx: Int, volume: Float, mode: Int, chokeGroup: Int)
    external fun triggerPad(idx: Int)
    external fun releasePad(idx: Int)
    external fun stopAllPads()

    external fun loadBgmPcm(pcmArray: FloatArray)
    external fun clearBgm()
    external fun setBgmPlaying(playing: Boolean)
    external fun setBgmLoop(loop: Boolean)
    external fun seekBgm(norm: Float)

    external fun getTelemetry(outArray: FloatArray)
    external fun getActivePadsMask(): Long
}
