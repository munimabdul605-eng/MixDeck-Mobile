package id.mixdeck.app.model

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin

enum class ChannelId(val index: Int, val shortLabel: String, val fullName: String) {
    MIC(0, "MIC", "Microphone"),
    PADS(1, "PADS", "Sample Pads"),
    BGM(2, "BGM", "BGM Player"),
    APP(3, "APP", "App Capture"),
    FX_BUS(4, "FX", "FX Bus"),
    MASTER(5, "MASTER", "Master Out");

    companion object {
        fun fromIndex(idx: Int): ChannelId = entries.firstOrNull { it.index == idx } ?: MASTER
    }
}

enum class DockTab(val label: String) {
    MIXER("Mixer"),
    PADS("Pads"),
    EASY("Easy"),
    WEB("Web"),
    METER("Meter"),
    AUDIO("Audio")
}

enum class FxTab(val label: String) {
    INPUT("Input"),
    EQ("EQ"),
    DYN("Dyn"),
    FX("FX")
}

enum class PadPlayMode(val code: Int, val shortLabel: String, val fullLabel: String) {
    ONE_SHOT(0, "1x", "One-Shot"),
    LOOP(1, "LOOP", "Loop"),
    HOLD(2, "HOLD", "Hold");

    companion object {
        fun fromCode(code: Int): PadPlayMode = entries.firstOrNull { it.code == code } ?: ONE_SHOT
    }
}

enum class ReverbType(val code: Int, val label: String) {
    ROOM(0, "Room"),
    PLATE(1, "Plate"),
    HALL(2, "Hall"),
    CATHEDRAL(3, "Cathedral");

    companion object {
        fun fromCode(code: Int): ReverbType = entries.firstOrNull { it.code == code } ?: HALL
    }
}

enum class BufferProfile(val code: Int, val shortLabel: String, val fullLabel: String) {
    AUTO(0, "Auto", "Auto"),
    ULTRA(1, "1x", "Ultra 1x"),
    LOW(2, "2x", "Low 2x"),
    BALANCED(3, "3x", "Balanced 3x"),
    SAFE(4, "4x", "Safe 4x");

    companion object {
        fun fromCode(code: Int): BufferProfile = entries.firstOrNull { it.code == code } ?: AUTO
    }
}

/**
 * WCAG AA verified pad colors (all pairings >= 6.47:1 contrast).
 */
enum class PadColorPreset(
    val id: String,
    val label: String,
    val bgHex: Long,
    val fgHex: Long
) {
    SLATE("slate", "Slate", 0xFF334155, 0xFFFFFFFF),
    AMBER("amber", "Amber", 0xFFF59E0B, 0xFF0D1014),
    TEAL("teal", "Teal", 0xFF2DD4BF, 0xFF0D1014),
    CRIMSON("crimson", "Crimson", 0xFFB91C1C, 0xFFFFFFFF),
    ROYAL("royal", "Royal", 0xFF1D4ED8, 0xFFFFFFFF),
    LIME("lime", "Lime", 0xFF84CC16, 0xFF0D1014),
    PLUM("plum", "Plum", 0xFF7E22CE, 0xFFFFFFFF),
    ORANGE("orange", "Orange", 0xFFFB923C, 0xFF0D1014);

    companion object {
        fun fromId(id: String): PadColorPreset = entries.firstOrNull { it.id == id } ?: SLATE
    }
}

data class ChannelState(
    val id: ChannelId,
    val gainDb: Float = 0f,
    val faderDb: Float = if (id == ChannelId.APP) -12f else 0f,
    val pan: Float = 0f,
    val mute: Boolean = false,
    val solo: Boolean = false,
    val phaseInvert: Boolean = false,
    val sendLevel: Float = if (id == ChannelId.MIC) 0.25f else 0f,
    val sendPreFader: Boolean = false,
    val sendMute: Boolean = false,
    val hpfEnabled: Boolean = id == ChannelId.MIC,
    val hpfFreqHz: Float = 85f,
    val lpfEnabled: Boolean = false,
    val lpfFreqHz: Float = 16000f,
    val eqEnabled: Boolean = true,
    val eqLowDb: Float = 0f,
    val eqMidDb: Float = 0f,
    val eqHighDb: Float = 0f,
    val denoiseEnabled: Boolean = false,
    val denoiseAmount: Float = 0.65f,
    val denoiseRangeDb: Float = -24f,
    val gateEnabled: Boolean = false,
    val gateThresholdDb: Float = -42f,
    val compEnabled: Boolean = id == ChannelId.MIC,
    val compThresholdDb: Float = -18f,
    val compRatio: Float = 3f,
    val compMakeupDb: Float = 2f,
    val reverbEnabled: Boolean = id == ChannelId.FX_BUS,
    val reverbType: ReverbType = if (id == ChannelId.FX_BUS) ReverbType.HALL else ReverbType.PLATE,
    val reverbRoom: Float = 0.68f,
    val reverbDamp: Float = 0.35f,
    val reverbWet: Float = if (id == ChannelId.FX_BUS) 0.72f else 0.36f,
    val delayEnabled: Boolean = false,
    val delayTimeMs: Float = 260f,
    val delayFeedback: Float = 0.32f,
    val delayPingPong: Boolean = true,
    val delayWet: Float = 0.22f
)

data class PadState(
    val index: Int,
    val label: String = "",
    val colorId: String = PadColorPreset.SLATE.id,
    val volume: Float = 1.0f,
    val mode: PadPlayMode = PadPlayMode.ONE_SHOT,
    val chokeGroup: Int = 0,
    val hasAudio: Boolean = false,
    val isBuiltInStarter: Boolean = false,
    val localFileName: String? = null,
    val durationSec: Float = 0f
)

data class BgmState(
    val trackName: String = "",
    val localFileName: String? = null,
    val hasTrack: Boolean = false,
    val isPlaying: Boolean = false,
    val isLooping: Boolean = false,
    val positionSec: Float = 0f,
    val durationSec: Float = 0f,
    val ducked: Boolean = false,
    val preDuckFaderDb: Float = 0f
)

data class WebBookmark(
    val title: String,
    val url: String
)

data class ControlKeyConfig(
    val id: String,
    val label: String,
    val colorId: String
)

data class AudioDeviceItem(
    val id: Int,
    val name: String,
    val typeLabel: String,
    val isUsb: Boolean
)

data class ChannelMeterData(
    val peakL: Float = 0f,
    val peakR: Float = 0f,
    val rmsL: Float = 0f,
    val rmsR: Float = 0f,
    val holdL: Float = 0f,
    val holdR: Float = 0f,
    val clipped: Boolean = false,
    val compGrDb: Float = 0f,
    val denoiseLearnProgress: Float = -1f
)

data class EngineTelemetry(
    val isRunning: Boolean = false,
    val sampleRate: Int = 48000,
    val framesPerBurst: Int = 192,
    val estimatedLatencyMs: Float = 0f,
    val xrunCount: Int = 0,
    val channels: List<ChannelMeterData> = List(6) { ChannelMeterData() },
    val activePadsMask: Long = 0L,
    val appCaptureActive: Boolean = false,
    val bufferSizeFrames: Int = 0,
    val bufferCapacityFrames: Int = 0,
    val inputLatencyMs: Float = 0f,
    val inputBufferFrames: Int = 0,
    val audioApiCode: Int = 0,
    val performanceModeCode: Int = 0,
    val sharingModeCode: Int = 1
) {
    val audioApiLabel: String
        get() = when (audioApiCode) {
            2 -> "AAudio"
            1 -> "OpenSL"
            else -> "Auto"
        }
    val performanceLabel: String
        get() = when (performanceModeCode) {
            12 -> "LowLat"
            11 -> "PowerSave"
            10 -> "Normal"
            else -> "--"
        }
    val sharingLabel: String
        get() = when (sharingModeCode) {
            0 -> "Exclusive"
            1 -> "Shared"
            else -> "--"
        }
    val isLowLatencyPath: Boolean get() = performanceModeCode == 12
    val isExclusivePath: Boolean get() = sharingModeCode == 0
    val roundTripLatencyMs: Float
        get() = if (inputLatencyMs > 0f) estimatedLatencyMs + inputLatencyMs else estimatedLatencyMs
}

sealed interface ImportStatus {
    data object Idle : ImportStatus
    data class Loading(val targetLabel: String) : ImportStatus
    data class Error(val message: String) : ImportStatus
}

data class SavedKitSummary(
    val name: String,
    val fileName: String,
    val assignedPads: Int,
    val updatedAtMillis: Long
)

data class MixerPreset(
    val id: String,
    val name: String,
    val summary: String,
    val isBuiltIn: Boolean,
    val channels: List<ChannelState>,
    val fileName: String? = null
)

enum class UpdateStatus {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    ERROR
}

data class UpdateState(
    val status: UpdateStatus = UpdateStatus.IDLE,
    val availableVersion: String? = null,
    val downloadUrl: String? = null,
    val apkSizeBytes: Long = 0L,
    val expectedSha256: String? = null,
    val releaseNotes: String = "",
    val downloadProgress: Int = 0,
    val downloadedApkPath: String? = null,
    val errorMessage: String? = null
)

data class MixerUiState(
    val activeTab: DockTab = DockTab.MIXER,
    val selectedPadBank: Int = 0,
    val padEditMode: Boolean = false,
    val channels: List<ChannelState> = defaultChannels(),
    val pads: List<PadState> = defaultPads(),
    val bgm: BgmState = BgmState(),
    val telemetry: EngineTelemetry = EngineTelemetry(),
    val micPermissionGranted: Boolean = false,
    val micMonitorEnabled: Boolean = false,
    val inputDevices: List<AudioDeviceItem> = emptyList(),
    val outputDevices: List<AudioDeviceItem> = emptyList(),
    val selectedInputDeviceId: Int = 0,
    val selectedOutputDeviceId: Int = 0,
    val bufferProfile: BufferProfile = BufferProfile.AUTO,
    val importStatus: ImportStatus = ImportStatus.Idle,
    val savedKits: List<SavedKitSummary> = emptyList(),
    val activeKitName: String = "Starter Kit",
    val activePresetName: String = "Default",
    val customPresets: List<MixerPreset> = emptyList(),
    val showPresetSheet: Boolean = false,
    val controlKeys: List<ControlKeyConfig> = defaultControlKeys(),
    val webUrl: String = "https://m.youtube.com",
    val webNavSeq: Long = 0L,
    val webDesktopMode: Boolean = false,
    val bookmarks: List<WebBookmark> = defaultBookmarks(),
    val installedMusicAppIds: Set<String> = emptySet(),
    val easyShowWebPlayer: Boolean = false,
    val appCaptureRunning: Boolean = false,
    val appCaptureError: String? = null,
    val editingChannelFx: Pair<ChannelId, FxTab>? = null,
    val editingPadIndex: Int? = null,
    val showKitManager: Boolean = false,
    val statusNotice: String? = null,
    val appUpdate: UpdateState = UpdateState()
)

fun defaultChannels(): List<ChannelState> = listOf(
    ChannelState(id = ChannelId.MIC, faderDb = 0f, hpfEnabled = true, compEnabled = true, sendLevel = 0.35f),
    ChannelState(id = ChannelId.PADS, faderDb = 0f, compEnabled = false),
    ChannelState(id = ChannelId.BGM, faderDb = -6f, compEnabled = false),
    ChannelState(id = ChannelId.APP, faderDb = -12f, compEnabled = false),
    ChannelState(
        id = ChannelId.FX_BUS,
        faderDb = -3f,
        reverbEnabled = true,
        reverbRoom = 0.74f,
        reverbDamp = 0.30f,
        reverbWet = 0.75f,
        compEnabled = false
    ),
    ChannelState(id = ChannelId.MASTER, faderDb = 0f, compEnabled = false)
)

fun builtInMixerPresets(): List<MixerPreset> = listOf(
    MixerPreset(
        id = "live_talk",
        name = "Live Talk / Podcast",
        summary = "Vokal jernih, denoise & gate aktif, gema tipis",
        isBuiltIn = true,
        channels = listOf(
            ChannelState(
                id = ChannelId.MIC,
                gainDb = 3f,
                faderDb = 0f,
                hpfEnabled = true,
                hpfFreqHz = 95f,
                eqLowDb = -1.5f,
                eqMidDb = 2.0f,
                eqHighDb = 2.5f,
                denoiseEnabled = true,
                denoiseAmount = 0.65f,
                denoiseRangeDb = -20f,
                gateEnabled = true,
                gateThresholdDb = -46f,
                compEnabled = true,
                compThresholdDb = -18f,
                compRatio = 3.2f,
                compMakeupDb = 3f,
                sendLevel = 0.14f
            ),
            ChannelState(id = ChannelId.PADS, faderDb = -2f, compEnabled = false),
            ChannelState(id = ChannelId.BGM, faderDb = -10f, compEnabled = false),
            ChannelState(id = ChannelId.APP, faderDb = -12f, compEnabled = false),
            ChannelState(id = ChannelId.FX_BUS, faderDb = -6f, reverbEnabled = true, reverbType = ReverbType.ROOM, reverbRoom = 0.45f, reverbDamp = 0.48f, reverbWet = 0.65f, compEnabled = false),
            ChannelState(id = ChannelId.MASTER, faderDb = 0f, compEnabled = false)
        )
    ),
    MixerPreset(
        id = "karaoke_hall",
        name = "Karaoke / Vokal Hall",
        summary = "Gema hall luas, delay halus, musik lebih maju",
        isBuiltIn = true,
        channels = listOf(
            ChannelState(
                id = ChannelId.MIC,
                gainDb = 2f,
                faderDb = 0f,
                hpfEnabled = true,
                hpfFreqHz = 85f,
                eqLowDb = 1.5f,
                eqMidDb = 1.5f,
                eqHighDb = 3.5f,
                compEnabled = true,
                compThresholdDb = -16f,
                compRatio = 3.5f,
                compMakeupDb = 3.5f,
                reverbEnabled = true,
                reverbType = ReverbType.PLATE,
                reverbRoom = 0.68f,
                reverbDamp = 0.30f,
                reverbWet = 0.28f,
                sendLevel = 0.62f
            ),
            ChannelState(id = ChannelId.PADS, faderDb = -2f, compEnabled = false),
            ChannelState(id = ChannelId.BGM, faderDb = -3f, compEnabled = false),
            ChannelState(id = ChannelId.APP, faderDb = -5f, compEnabled = false),
            ChannelState(
                id = ChannelId.FX_BUS,
                faderDb = -1.5f,
                reverbEnabled = true,
                reverbType = ReverbType.HALL,
                reverbRoom = 0.82f,
                reverbDamp = 0.26f,
                reverbWet = 0.86f,
                delayEnabled = true,
                delayTimeMs = 190f,
                delayFeedback = 0.22f,
                delayPingPong = true,
                delayWet = 0.28f,
                compEnabled = false
            ),
            ChannelState(id = ChannelId.MASTER, faderDb = 0f, compEnabled = false)
        )
    ),
    MixerPreset(
        id = "mc_host",
        name = "MC / Host Live",
        summary = "Vokal lantang, reverb ruang sedang, kompresor aktif",
        isBuiltIn = true,
        channels = listOf(
            ChannelState(
                id = ChannelId.MIC,
                gainDb = 4f,
                faderDb = 1f,
                hpfEnabled = true,
                hpfFreqHz = 100f,
                eqLowDb = 0.5f,
                eqMidDb = 3.0f,
                eqHighDb = 2.0f,
                gateEnabled = true,
                gateThresholdDb = -44f,
                compEnabled = true,
                compThresholdDb = -15f,
                compRatio = 4.0f,
                compMakeupDb = 4f,
                sendLevel = 0.32f
            ),
            ChannelState(id = ChannelId.PADS, faderDb = 0f, compEnabled = false),
            ChannelState(id = ChannelId.BGM, faderDb = -8f, compEnabled = false),
            ChannelState(id = ChannelId.APP, faderDb = -12f, compEnabled = false),
            ChannelState(id = ChannelId.FX_BUS, faderDb = -3f, reverbEnabled = true, reverbType = ReverbType.PLATE, reverbRoom = 0.62f, reverbDamp = 0.36f, reverbWet = 0.72f, compEnabled = false),
            ChannelState(id = ChannelId.MASTER, faderDb = 0f, compEnabled = false)
        )
    ),
    MixerPreset(
        id = "noisy_room",
        name = "Ruangan Berisik (Kipas/AC)",
        summary = "HPF 120Hz, denoise kuat & gate rapat, tanpa gema",
        isBuiltIn = true,
        channels = listOf(
            ChannelState(
                id = ChannelId.MIC,
                gainDb = 2f,
                faderDb = 0f,
                hpfEnabled = true,
                hpfFreqHz = 120f,
                lpfEnabled = true,
                lpfFreqHz = 12000f,
                eqLowDb = -2.5f,
                eqMidDb = 2.5f,
                eqHighDb = 1.0f,
                denoiseEnabled = true,
                denoiseAmount = 0.90f,
                denoiseRangeDb = -30f,
                gateEnabled = true,
                gateThresholdDb = -38f,
                compEnabled = true,
                compThresholdDb = -18f,
                compRatio = 3.5f,
                compMakeupDb = 3f,
                sendLevel = 0.0f,
                reverbEnabled = false,
                delayEnabled = false
            ),
            ChannelState(id = ChannelId.PADS, faderDb = 0f, compEnabled = false),
            ChannelState(id = ChannelId.BGM, faderDb = -8f, compEnabled = false),
            ChannelState(id = ChannelId.APP, faderDb = -12f, compEnabled = false),
            ChannelState(id = ChannelId.FX_BUS, faderDb = -6f, reverbEnabled = false, compEnabled = false),
            ChannelState(id = ChannelId.MASTER, faderDb = 0f, compEnabled = false)
        )
    ),
    MixerPreset(
        id = "radio_warm",
        name = "Radio / Bass Hangat",
        summary = "Bass vokal tebal, kompresor mantap, gema dekat",
        isBuiltIn = true,
        channels = listOf(
            ChannelState(
                id = ChannelId.MIC,
                gainDb = 2f,
                faderDb = 0f,
                hpfEnabled = true,
                hpfFreqHz = 65f,
                eqLowDb = 4.0f,
                eqMidDb = -1.0f,
                eqHighDb = 2.0f,
                compEnabled = true,
                compThresholdDb = -20f,
                compRatio = 4.5f,
                compMakeupDb = 4f,
                sendLevel = 0.22f
            ),
            ChannelState(id = ChannelId.PADS, faderDb = 0f, compEnabled = false),
            ChannelState(id = ChannelId.BGM, faderDb = -9f, compEnabled = false),
            ChannelState(id = ChannelId.APP, faderDb = -12f, compEnabled = false),
            ChannelState(id = ChannelId.FX_BUS, faderDb = -5f, reverbEnabled = true, reverbType = ReverbType.ROOM, reverbRoom = 0.42f, reverbDamp = 0.55f, reverbWet = 0.65f, compEnabled = false),
            ChannelState(id = ChannelId.MASTER, faderDb = 0f, compEnabled = false)
        )
    ),
    MixerPreset(
        id = "studio_flat",
        name = "Studio Flat (Reset Bersih)",
        summary = "Semua EQ & efek rata tanpa warna tambahan",
        isBuiltIn = true,
        channels = listOf(
            ChannelState(id = ChannelId.MIC, faderDb = 0f, hpfEnabled = false, compEnabled = false, sendLevel = 0f),
            ChannelState(id = ChannelId.PADS, faderDb = 0f, compEnabled = false),
            ChannelState(id = ChannelId.BGM, faderDb = 0f, compEnabled = false),
            ChannelState(id = ChannelId.APP, faderDb = -6f, compEnabled = false),
            ChannelState(id = ChannelId.FX_BUS, faderDb = 0f, reverbEnabled = false, compEnabled = false),
            ChannelState(id = ChannelId.MASTER, faderDb = 0f, compEnabled = false)
        )
    )
)

fun defaultControlKeys(): List<ControlKeyConfig> = listOf(
    ControlKeyConfig("mic_reverb", "Mic Rev", PadColorPreset.AMBER.id),
    ControlKeyConfig("mic_gate", "Mic Gate", PadColorPreset.TEAL.id),
    ControlKeyConfig("duck_bgm", "Duck -12", PadColorPreset.ROYAL.id),
    ControlKeyConfig("mute_mic", "Mute Mic", PadColorPreset.CRIMSON.id)
)

fun defaultBookmarks(): List<WebBookmark> = listOf(
    WebBookmark("YouTube", "https://m.youtube.com"),
    WebBookmark("YT Music", "https://music.youtube.com"),
    WebBookmark("Saweria", "https://saweria.co"),
    WebBookmark("Sociabuzz", "https://sociabuzz.com")
)

fun defaultPads(): List<PadState> {
    val starters = listOf(
        Triple("Air Horn", PadColorPreset.AMBER.id, 1),
        Triple("Rimshot", PadColorPreset.TEAL.id, 0),
        Triple("Applause", PadColorPreset.ROYAL.id, 0),
        Triple("Bell Ding", PadColorPreset.LIME.id, 0),
        Triple("Buzzer", PadColorPreset.CRIMSON.id, 1),
        Triple("Whoosh", PadColorPreset.PLUM.id, 0),
        Triple("Sub Drop", PadColorPreset.ORANGE.id, 2),
        Triple("Click Cue", PadColorPreset.SLATE.id, 0)
    )
    return List(64) { idx ->
        if (idx < starters.size) {
            val (label, colorId, choke) = starters[idx]
            PadState(
                index = idx,
                label = label,
                colorId = colorId,
                hasAudio = true,
                isBuiltInStarter = true,
                chokeGroup = choke
            )
        } else {
            PadState(index = idx)
        }
    }
}

object MixerMath {
    const val MIN_DB = -60f
    const val MAX_FADER_DB = 6f

    fun dbToLinear(db: Float): Float {
        if (db <= MIN_DB) return 0f
        return 10f.pow(db / 20f)
    }

    fun linearToDb(linear: Float): Float {
        val abs = kotlin.math.abs(linear)
        if (abs < 1e-6f) return MIN_DB
        return maxOf(MIN_DB, 20f * log10(abs))
    }

    fun faderPosToDb(pos: Float): Float {
        val p = pos.coerceIn(0f, 1f)
        if (p <= 0.001f) return MIN_DB
        return if (p <= 0.78f) {
            val norm = p / 0.78f
            MIN_DB * (1f - norm.pow(1.45f))
        } else {
            ((p - 0.78f) / 0.22f) * MAX_FADER_DB
        }
    }

    fun dbToFaderPos(db: Float): Float {
        val clamped = db.coerceIn(MIN_DB, MAX_FADER_DB)
        if (clamped <= MIN_DB + 0.01f) return 0f
        return if (clamped <= 0f) {
            val norm = (1f - clamped / MIN_DB).coerceIn(0f, 1f).pow(1f / 1.45f)
            norm * 0.78f
        } else {
            0.78f + (clamped / MAX_FADER_DB) * 0.22f
        }
    }

    fun equalPowerPanL(pan: Float): Float {
        val angle = ((pan.coerceIn(-1f, 1f) + 1f) * 0.25f * PI).toFloat()
        return cos(angle) * 1.41421356f
    }

    fun equalPowerPanR(pan: Float): Float {
        val angle = ((pan.coerceIn(-1f, 1f) + 1f) * 0.25f * PI).toFloat()
        return sin(angle) * 1.41421356f
    }

    fun resolveEffectiveMute(channel: ChannelState, anySoloActive: Boolean): Boolean {
        if (channel.id == ChannelId.MASTER) return channel.mute
        return channel.mute || (anySoloActive && !channel.solo)
    }

    fun formatDb(db: Float): String {
        if (db <= MIN_DB + 0.2f) return "-inf"
        val rounded = (db * 10f).toInt() / 10f
        return if (rounded > 0f) "+${"%.1f".format(rounded)}" else "%.1f".format(rounded)
    }

    fun formatTimeSec(sec: Float): String {
        val total = sec.coerceAtLeast(0f).toInt()
        val m = total / 60
        val s = total % 60
        return "%02d:%02d".format(m, s)
    }
}
