package id.mixdeck.app.audio

interface AudioEngineGateway {
    fun startEngine(): Boolean
    fun stopEngine()
    fun isRunning(): Boolean

    fun setMicPermissionGranted(granted: Boolean)
    fun setMicMonitorEnabled(enabled: Boolean)
    fun setDefaultAudioValues(sampleRate: Int, framesPerBurst: Int)
    fun setBufferProfile(profile: Int)
    fun setInputDevice(deviceId: Int)
    fun setOutputDevice(deviceId: Int)
    fun setOutputBluetoothMode(isBluetooth: Boolean)
    fun setOutputRoute(deviceId: Int, isBluetooth: Boolean)

    fun setChannelGain(ch: Int, db: Float)
    fun setChannelFader(ch: Int, db: Float)
    fun setChannelPan(ch: Int, pan: Float)
    fun setChannelMute(ch: Int, mute: Boolean)
    fun setChannelSolo(ch: Int, solo: Boolean)
    fun setChannelPhase(ch: Int, invert: Boolean)
    fun setChannelSend(ch: Int, level: Float, preFader: Boolean, sendMute: Boolean)
    fun setChannelFilter(ch: Int, hpfOn: Boolean, hpfHz: Float, lpfOn: Boolean, lpfHz: Float)
    fun setChannelEq(ch: Int, eqOn: Boolean, lowDb: Float, midDb: Float, highDb: Float)
    fun setChannelDenoise(ch: Int, enabled: Boolean, amount: Float, rangeDb: Float)
    fun startChannelDenoiseLearn(ch: Int)
    fun setChannelGate(ch: Int, gateOn: Boolean, thresholdDb: Float)
    fun setChannelCompressor(ch: Int, compOn: Boolean, thresholdDb: Float, ratio: Float, makeupDb: Float)
    fun setChannelReverb(ch: Int, revOn: Boolean, mode: Int, room: Float, damp: Float, wet: Float)
    fun setChannelDelay(ch: Int, dlyOn: Boolean, timeMs: Float, feedback: Float, pingPong: Boolean, wet: Float)
    fun resetClips()

    fun loadPadPcm(idx: Int, pcmArray: FloatArray)
    fun clearPad(idx: Int)
    fun setPadParams(idx: Int, volume: Float, mode: Int, chokeGroup: Int)
    fun triggerPad(idx: Int)
    fun releasePad(idx: Int)
    fun stopAllPads()
    fun restoreStarterKit()

    fun loadBgmPcm(pcmArray: FloatArray)
    fun clearBgm()
    fun setBgmPlaying(playing: Boolean)
    fun setBgmLoop(loop: Boolean)
    fun seekBgm(norm: Float)

    fun pushAppCapturePcm(pcmArray: FloatArray, floatCount: Int)
    fun clearAppCapture()

    fun getTelemetry(outArray: FloatArray)
    fun getActivePadsMask(): Long
}

object NativeAudioBridge {
    init {
        System.loadLibrary("mixdeck_audio")
    }

    external fun startEngine(): Boolean
    external fun stopEngine()
    external fun isRunning(): Boolean

    external fun setMicPermissionGranted(granted: Boolean)
    external fun setMicMonitorEnabled(enabled: Boolean)
    external fun setDefaultAudioValues(sampleRate: Int, framesPerBurst: Int)
    external fun setBufferProfile(profile: Int)
    external fun setInputDevice(deviceId: Int)
    external fun setOutputDevice(deviceId: Int)
    external fun setOutputBluetoothMode(isBluetooth: Boolean)
    external fun setOutputRoute(deviceId: Int, isBluetooth: Boolean)

    external fun setChannelGain(ch: Int, db: Float)
    external fun setChannelFader(ch: Int, db: Float)
    external fun setChannelPan(ch: Int, pan: Float)
    external fun setChannelMute(ch: Int, mute: Boolean)
    external fun setChannelSolo(ch: Int, solo: Boolean)
    external fun setChannelPhase(ch: Int, invert: Boolean)
    external fun setChannelSend(ch: Int, level: Float, preFader: Boolean, sendMute: Boolean)
    external fun setChannelFilter(ch: Int, hpfOn: Boolean, hpfHz: Float, lpfOn: Boolean, lpfHz: Float)
    external fun setChannelEq(ch: Int, eqOn: Boolean, lowDb: Float, midDb: Float, highDb: Float)
    external fun setChannelDenoise(ch: Int, enabled: Boolean, amount: Float, rangeDb: Float)
    external fun startChannelDenoiseLearn(ch: Int)
    external fun setChannelGate(ch: Int, gateOn: Boolean, thresholdDb: Float)
    external fun setChannelCompressor(ch: Int, compOn: Boolean, thresholdDb: Float, ratio: Float, makeupDb: Float)
    external fun setChannelReverb(ch: Int, revOn: Boolean, mode: Int, room: Float, damp: Float, wet: Float)
    external fun setChannelDelay(ch: Int, dlyOn: Boolean, timeMs: Float, feedback: Float, pingPong: Boolean, wet: Float)
    external fun resetClips()

    external fun loadPadPcm(idx: Int, pcmArray: FloatArray)
    external fun clearPad(idx: Int)
    external fun setPadParams(idx: Int, volume: Float, mode: Int, chokeGroup: Int)
    external fun triggerPad(idx: Int)
    external fun releasePad(idx: Int)
    external fun stopAllPads()
    external fun restoreStarterKit()

    external fun loadBgmPcm(pcmArray: FloatArray)
    external fun clearBgm()
    external fun setBgmPlaying(playing: Boolean)
    external fun setBgmLoop(loop: Boolean)
    external fun seekBgm(norm: Float)

    external fun pushAppCapturePcm(pcmArray: FloatArray, floatCount: Int)
    external fun clearAppCapture()

    external fun getTelemetry(outArray: FloatArray)
    external fun getActivePadsMask(): Long
}

object NativeAudioEngineGateway : AudioEngineGateway {
    override fun startEngine(): Boolean = NativeAudioBridge.startEngine()
    override fun stopEngine() = NativeAudioBridge.stopEngine()
    override fun isRunning(): Boolean = NativeAudioBridge.isRunning()

    override fun setMicPermissionGranted(granted: Boolean) = NativeAudioBridge.setMicPermissionGranted(granted)
    override fun setMicMonitorEnabled(enabled: Boolean) = NativeAudioBridge.setMicMonitorEnabled(enabled)
    override fun setDefaultAudioValues(sampleRate: Int, framesPerBurst: Int) =
        NativeAudioBridge.setDefaultAudioValues(sampleRate, framesPerBurst)
    override fun setBufferProfile(profile: Int) = NativeAudioBridge.setBufferProfile(profile)
    override fun setInputDevice(deviceId: Int) = NativeAudioBridge.setInputDevice(deviceId)
    override fun setOutputDevice(deviceId: Int) = NativeAudioBridge.setOutputDevice(deviceId)
    override fun setOutputBluetoothMode(isBluetooth: Boolean) = NativeAudioBridge.setOutputBluetoothMode(isBluetooth)
    override fun setOutputRoute(deviceId: Int, isBluetooth: Boolean) =
        NativeAudioBridge.setOutputRoute(deviceId, isBluetooth)

    override fun setChannelGain(ch: Int, db: Float) = NativeAudioBridge.setChannelGain(ch, db)
    override fun setChannelFader(ch: Int, db: Float) = NativeAudioBridge.setChannelFader(ch, db)
    override fun setChannelPan(ch: Int, pan: Float) = NativeAudioBridge.setChannelPan(ch, pan)
    override fun setChannelMute(ch: Int, mute: Boolean) = NativeAudioBridge.setChannelMute(ch, mute)
    override fun setChannelSolo(ch: Int, solo: Boolean) = NativeAudioBridge.setChannelSolo(ch, solo)
    override fun setChannelPhase(ch: Int, invert: Boolean) = NativeAudioBridge.setChannelPhase(ch, invert)
    override fun setChannelSend(ch: Int, level: Float, preFader: Boolean, sendMute: Boolean) =
        NativeAudioBridge.setChannelSend(ch, level, preFader, sendMute)
    override fun setChannelFilter(ch: Int, hpfOn: Boolean, hpfHz: Float, lpfOn: Boolean, lpfHz: Float) =
        NativeAudioBridge.setChannelFilter(ch, hpfOn, hpfHz, lpfOn, lpfHz)
    override fun setChannelEq(ch: Int, eqOn: Boolean, lowDb: Float, midDb: Float, highDb: Float) =
        NativeAudioBridge.setChannelEq(ch, eqOn, lowDb, midDb, highDb)
    override fun setChannelDenoise(ch: Int, enabled: Boolean, amount: Float, rangeDb: Float) =
        NativeAudioBridge.setChannelDenoise(ch, enabled, amount, rangeDb)
    override fun startChannelDenoiseLearn(ch: Int) = NativeAudioBridge.startChannelDenoiseLearn(ch)
    override fun setChannelGate(ch: Int, gateOn: Boolean, thresholdDb: Float) =
        NativeAudioBridge.setChannelGate(ch, gateOn, thresholdDb)
    override fun setChannelCompressor(ch: Int, compOn: Boolean, thresholdDb: Float, ratio: Float, makeupDb: Float) =
        NativeAudioBridge.setChannelCompressor(ch, compOn, thresholdDb, ratio, makeupDb)
    override fun setChannelReverb(ch: Int, revOn: Boolean, mode: Int, room: Float, damp: Float, wet: Float) =
        NativeAudioBridge.setChannelReverb(ch, revOn, mode, room, damp, wet)
    override fun setChannelDelay(ch: Int, dlyOn: Boolean, timeMs: Float, feedback: Float, pingPong: Boolean, wet: Float) =
        NativeAudioBridge.setChannelDelay(ch, dlyOn, timeMs, feedback, pingPong, wet)
    override fun resetClips() = NativeAudioBridge.resetClips()

    override fun loadPadPcm(idx: Int, pcmArray: FloatArray) = NativeAudioBridge.loadPadPcm(idx, pcmArray)
    override fun clearPad(idx: Int) = NativeAudioBridge.clearPad(idx)
    override fun setPadParams(idx: Int, volume: Float, mode: Int, chokeGroup: Int) =
        NativeAudioBridge.setPadParams(idx, volume, mode, chokeGroup)
    override fun triggerPad(idx: Int) = NativeAudioBridge.triggerPad(idx)
    override fun releasePad(idx: Int) = NativeAudioBridge.releasePad(idx)
    override fun stopAllPads() = NativeAudioBridge.stopAllPads()
    override fun restoreStarterKit() = NativeAudioBridge.restoreStarterKit()

    override fun loadBgmPcm(pcmArray: FloatArray) = NativeAudioBridge.loadBgmPcm(pcmArray)
    override fun clearBgm() = NativeAudioBridge.clearBgm()
    override fun setBgmPlaying(playing: Boolean) = NativeAudioBridge.setBgmPlaying(playing)
    override fun setBgmLoop(loop: Boolean) = NativeAudioBridge.setBgmLoop(loop)
    override fun seekBgm(norm: Float) = NativeAudioBridge.seekBgm(norm)

    override fun pushAppCapturePcm(pcmArray: FloatArray, floatCount: Int) =
        NativeAudioBridge.pushAppCapturePcm(pcmArray, floatCount)
    override fun clearAppCapture() = NativeAudioBridge.clearAppCapture()

    override fun getTelemetry(outArray: FloatArray) = NativeAudioBridge.getTelemetry(outArray)
    override fun getActivePadsMask(): Long = NativeAudioBridge.getActivePadsMask()
}
