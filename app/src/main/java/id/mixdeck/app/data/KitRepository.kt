package id.mixdeck.app.data

import id.mixdeck.app.model.BufferProfile
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.ChannelState
import id.mixdeck.app.model.ControlKeyConfig
import id.mixdeck.app.model.MixerPreset
import id.mixdeck.app.model.PadColorPreset
import id.mixdeck.app.model.PadPlayMode
import id.mixdeck.app.model.PadState
import id.mixdeck.app.model.ReverbType
import id.mixdeck.app.model.SavedKitSummary
import id.mixdeck.app.model.WebBookmark
import id.mixdeck.app.model.defaultBookmarks
import id.mixdeck.app.model.defaultChannels
import id.mixdeck.app.model.defaultControlKeys
import id.mixdeck.app.model.defaultPads
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class KitSnapshot(
    val kitName: String,
    val channels: List<ChannelState>,
    val pads: List<PadState>,
    val controlKeys: List<ControlKeyConfig>,
    val bookmarks: List<WebBookmark> = defaultBookmarks(),
    val activePresetName: String = "Default",
    val bufferProfile: BufferProfile = BufferProfile.AUTO
)

class KitRepository(private val rootDir: File) {

    private val kitsDir = File(rootDir, "kits")
    private val presetsDir = File(rootDir, "presets")
    val samplesDir = File(rootDir, "samples")
    private val lastSessionFile = File(rootDir, "last_session.json")

    init {
        kitsDir.mkdirs()
        presetsDir.mkdirs()
        samplesDir.mkdirs()
    }

    fun saveLastSession(snapshot: KitSnapshot) {
        runCatching {
            lastSessionFile.writeText(encodeSnapshot(snapshot).toString())
        }
    }

    fun loadLastSession(): KitSnapshot? {
        if (!lastSessionFile.exists()) return null
        return runCatching {
            decodeSnapshot(JSONObject(lastSessionFile.readText()))
        }.getOrNull()
    }

    fun saveKit(name: String, snapshot: KitSnapshot): SavedKitSummary {
        val cleanName = name.trim().ifEmpty { "Custom Kit" }
        val safeSlug = cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "kit" }
        val fileName = "${safeSlug}_${System.currentTimeMillis()}.json"
        val outFile = File(kitsDir, fileName)
        val updated = snapshot.copy(kitName = cleanName)
        outFile.writeText(encodeSnapshot(updated).toString(2))
        return SavedKitSummary(
            name = cleanName,
            fileName = fileName,
            assignedPads = updated.pads.count { it.hasAudio },
            updatedAtMillis = outFile.lastModified()
        )
    }

    fun listKits(): List<SavedKitSummary> {
        val files = kitsDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val obj = JSONObject(file.readText())
                val padsArr = obj.optJSONArray("pads") ?: JSONArray()
                var assigned = 0
                for (i in 0 until padsArr.length()) {
                    if (padsArr.optJSONObject(i)?.optBoolean("hasAudio", false) == true) assigned++
                }
                SavedKitSummary(
                    name = obj.optString("kitName", file.nameWithoutExtension),
                    fileName = file.name,
                    assignedPads = assigned,
                    updatedAtMillis = file.lastModified()
                )
            }.getOrNull()
        }.sortedByDescending { it.updatedAtMillis }
    }

    fun loadKit(fileName: String): KitSnapshot? {
        val f = File(kitsDir, fileName)
        if (!f.exists()) return null
        return runCatching {
            decodeSnapshot(JSONObject(f.readText()))
        }.getOrNull()
    }

    fun deleteKit(fileName: String): Boolean {
        val f = File(kitsDir, fileName)
        return f.exists() && f.delete()
    }

    fun saveMixerPreset(name: String, summary: String, channels: List<ChannelState>): MixerPreset {
        val cleanName = name.trim().ifEmpty { "Custom Preset" }
        val safeSlug = cleanName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifEmpty { "preset" }
        val fileName = "${safeSlug}_${System.currentTimeMillis()}.json"
        val outFile = File(presetsDir, fileName)
        val obj = JSONObject().apply {
            put("name", cleanName)
            put("summary", summary)
            put("channels", encodeChannels(channels))
        }
        outFile.writeText(obj.toString(2))
        return MixerPreset(
            id = fileName.removeSuffix(".json"),
            name = cleanName,
            summary = summary,
            isBuiltIn = false,
            channels = channels,
            fileName = fileName
        )
    }

    fun listMixerPresets(): List<MixerPreset> {
        val files = presetsDir.listFiles { f -> f.isFile && f.extension == "json" } ?: return emptyList()
        return files.mapNotNull { file ->
            runCatching {
                val obj = JSONObject(file.readText())
                val name = obj.optString("name", file.nameWithoutExtension)
                val summary = obj.optString("summary", "Preset tersimpan")
                val channels = decodeChannels(obj.optJSONArray("channels") ?: JSONArray())
                MixerPreset(
                    id = file.nameWithoutExtension,
                    name = name,
                    summary = summary,
                    isBuiltIn = false,
                    channels = channels,
                    fileName = file.name
                )
            }.getOrNull()
        }.sortedByDescending { File(presetsDir, it.fileName ?: "").lastModified() }
    }

    fun deleteMixerPreset(fileName: String): Boolean {
        val f = File(presetsDir, fileName)
        return f.exists() && f.delete()
    }

    companion object {
        fun encodeChannels(channels: List<ChannelState>): JSONArray {
            val chArr = JSONArray()
            channels.forEach { ch ->
                chArr.put(JSONObject().apply {
                    put("id", ch.id.index)
                    put("channelName", ch.id.name)
                    put("gainDb", ch.gainDb.toDouble())
                    put("faderDb", ch.faderDb.toDouble())
                    put("pan", ch.pan.toDouble())
                    put("mute", ch.mute)
                    put("solo", ch.solo)
                    put("phaseInvert", ch.phaseInvert)
                    put("sendLevel", ch.sendLevel.toDouble())
                    put("sendPreFader", ch.sendPreFader)
                    put("sendMute", ch.sendMute)
                    put("hpfEnabled", ch.hpfEnabled)
                    put("hpfFreqHz", ch.hpfFreqHz.toDouble())
                    put("lpfEnabled", ch.lpfEnabled)
                    put("lpfFreqHz", ch.lpfFreqHz.toDouble())
                    put("eqEnabled", ch.eqEnabled)
                    put("eqLowDb", ch.eqLowDb.toDouble())
                    put("eqMidDb", ch.eqMidDb.toDouble())
                    put("eqHighDb", ch.eqHighDb.toDouble())
                    put("denoiseEnabled", ch.denoiseEnabled)
                    put("denoiseAmount", ch.denoiseAmount.toDouble())
                    put("denoiseRangeDb", ch.denoiseRangeDb.toDouble())
                    put("gateEnabled", ch.gateEnabled)
                    put("gateThresholdDb", ch.gateThresholdDb.toDouble())
                    put("compEnabled", ch.compEnabled)
                    put("compThresholdDb", ch.compThresholdDb.toDouble())
                    put("compRatio", ch.compRatio.toDouble())
                    put("compMakeupDb", ch.compMakeupDb.toDouble())
                    put("reverbEnabled", ch.reverbEnabled)
                    put("reverbType", ch.reverbType.code)
                    put("reverbRoom", ch.reverbRoom.toDouble())
                    put("reverbDamp", ch.reverbDamp.toDouble())
                    put("reverbWet", ch.reverbWet.toDouble())
                    put("delayEnabled", ch.delayEnabled)
                    put("delayTimeMs", ch.delayTimeMs.toDouble())
                    put("delayFeedback", ch.delayFeedback.toDouble())
                    put("delayPingPong", ch.delayPingPong)
                    put("delayWet", ch.delayWet.toDouble())
                })
            }
            return chArr
        }

        fun decodeChannels(chArr: JSONArray): List<ChannelState> {
            val defaultsCh = defaultChannels().associateBy { it.id.index }.toMutableMap()
            val isLegacy5Ch = chArr.length() == 5 && !chArr.optJSONObject(0).has("channelName")
            for (i in 0 until chArr.length()) {
                val o = chArr.optJSONObject(i) ?: continue
                val id = if (o.has("channelName")) {
                    ChannelId.entries.firstOrNull { it.name == o.optString("channelName") } ?: ChannelId.MASTER
                } else if (isLegacy5Ch) {
                    when (o.optInt("id", i)) {
                        0 -> ChannelId.MIC
                        1 -> ChannelId.PADS
                        2 -> ChannelId.BGM
                        3 -> ChannelId.FX_BUS
                        else -> ChannelId.MASTER
                    }
                } else {
                    ChannelId.fromIndex(o.optInt("id", i))
                }
                val base = defaultsCh[id.index] ?: ChannelState(id)
                defaultsCh[id.index] = base.copy(
                    gainDb = o.optDouble("gainDb", base.gainDb.toDouble()).toFloat(),
                    faderDb = o.optDouble("faderDb", base.faderDb.toDouble()).toFloat(),
                    pan = o.optDouble("pan", base.pan.toDouble()).toFloat(),
                    mute = o.optBoolean("mute", base.mute),
                    solo = o.optBoolean("solo", base.solo),
                    phaseInvert = o.optBoolean("phaseInvert", base.phaseInvert),
                    sendLevel = o.optDouble("sendLevel", base.sendLevel.toDouble()).toFloat(),
                    sendPreFader = o.optBoolean("sendPreFader", base.sendPreFader),
                    sendMute = o.optBoolean("sendMute", base.sendMute),
                    hpfEnabled = o.optBoolean("hpfEnabled", base.hpfEnabled),
                    hpfFreqHz = o.optDouble("hpfFreqHz", base.hpfFreqHz.toDouble()).toFloat(),
                    lpfEnabled = o.optBoolean("lpfEnabled", base.lpfEnabled),
                    lpfFreqHz = o.optDouble("lpfFreqHz", base.lpfFreqHz.toDouble()).toFloat(),
                    eqEnabled = o.optBoolean("eqEnabled", base.eqEnabled),
                    eqLowDb = o.optDouble("eqLowDb", base.eqLowDb.toDouble()).toFloat(),
                    eqMidDb = o.optDouble("eqMidDb", base.eqMidDb.toDouble()).toFloat(),
                    eqHighDb = o.optDouble("eqHighDb", base.eqHighDb.toDouble()).toFloat(),
                    denoiseEnabled = o.optBoolean("denoiseEnabled", base.denoiseEnabled),
                    denoiseAmount = o.optDouble("denoiseAmount", base.denoiseAmount.toDouble()).toFloat(),
                    denoiseRangeDb = o.optDouble("denoiseRangeDb", base.denoiseRangeDb.toDouble()).toFloat(),
                    gateEnabled = o.optBoolean("gateEnabled", base.gateEnabled),
                    gateThresholdDb = o.optDouble("gateThresholdDb", base.gateThresholdDb.toDouble()).toFloat(),
                    compEnabled = o.optBoolean("compEnabled", base.compEnabled),
                    compThresholdDb = o.optDouble("compThresholdDb", base.compThresholdDb.toDouble()).toFloat(),
                    compRatio = o.optDouble("compRatio", base.compRatio.toDouble()).toFloat(),
                    compMakeupDb = o.optDouble("compMakeupDb", base.compMakeupDb.toDouble()).toFloat(),
                    reverbEnabled = o.optBoolean("reverbEnabled", base.reverbEnabled),
                    reverbType = ReverbType.fromCode(o.optInt("reverbType", base.reverbType.code)),
                    reverbRoom = o.optDouble("reverbRoom", base.reverbRoom.toDouble()).toFloat(),
                    reverbDamp = o.optDouble("reverbDamp", base.reverbDamp.toDouble()).toFloat(),
                    reverbWet = o.optDouble("reverbWet", base.reverbWet.toDouble()).toFloat(),
                    delayEnabled = o.optBoolean("delayEnabled", base.delayEnabled),
                    delayTimeMs = o.optDouble("delayTimeMs", base.delayTimeMs.toDouble()).toFloat(),
                    delayFeedback = o.optDouble("delayFeedback", base.delayFeedback.toDouble()).toFloat(),
                    delayPingPong = o.optBoolean("delayPingPong", base.delayPingPong),
                    delayWet = o.optDouble("delayWet", base.delayWet.toDouble()).toFloat()
                )
            }
            return ChannelId.entries.map { defaultsCh[it.index]!! }
        }

        fun encodeSnapshot(s: KitSnapshot): JSONObject {
            val root = JSONObject()
            root.put("kitName", s.kitName)
            root.put("activePresetName", s.activePresetName)
            root.put("bufferProfile", s.bufferProfile.code)
            root.put("channels", encodeChannels(s.channels))

            val padArr = JSONArray()
            s.pads.forEach { p ->
                padArr.put(JSONObject().apply {
                    put("index", p.index)
                    put("label", p.label)
                    put("colorId", p.colorId)
                    put("volume", p.volume.toDouble())
                    put("mode", p.mode.code)
                    put("chokeGroup", p.chokeGroup)
                    put("hasAudio", p.hasAudio)
                    put("isBuiltInStarter", p.isBuiltInStarter)
                    put("localFileName", p.localFileName ?: "")
                    put("durationSec", p.durationSec.toDouble())
                })
            }
            root.put("pads", padArr)

            val keyArr = JSONArray()
            s.controlKeys.forEach { k ->
                keyArr.put(JSONObject().apply {
                    put("id", k.id)
                    put("label", k.label)
                    put("colorId", k.colorId)
                })
            }
            root.put("controlKeys", keyArr)

            val bmArr = JSONArray()
            s.bookmarks.forEach { b ->
                bmArr.put(JSONObject().apply {
                    put("title", b.title)
                    put("url", b.url)
                })
            }
            root.put("bookmarks", bmArr)
            return root
        }

        fun decodeSnapshot(root: JSONObject): KitSnapshot {
            val channels = decodeChannels(root.optJSONArray("channels") ?: JSONArray())

            val pads = defaultPads().toMutableList()
            val padArr = root.optJSONArray("pads") ?: JSONArray()
            for (i in 0 until padArr.length()) {
                val o = padArr.optJSONObject(i) ?: continue
                val idx = o.optInt("index", i)
                if (idx in 0 until 64) {
                    val fileStr = o.optString("localFileName", "").takeIf { it.isNotBlank() }
                    pads[idx] = PadState(
                        index = idx,
                        label = o.optString("label", ""),
                        colorId = PadColorPreset.fromId(o.optString("colorId", PadColorPreset.SLATE.id)).id,
                        volume = o.optDouble("volume", 1.0).toFloat(),
                        mode = PadPlayMode.fromCode(o.optInt("mode", 0)),
                        chokeGroup = o.optInt("chokeGroup", 0).coerceIn(0, 4),
                        hasAudio = o.optBoolean("hasAudio", false),
                        isBuiltInStarter = o.optBoolean("isBuiltInStarter", false),
                        localFileName = fileStr,
                        durationSec = o.optDouble("durationSec", 0.0).toFloat()
                    )
                }
            }

            val keys = defaultControlKeys().toMutableList()
            val keyArr = root.optJSONArray("controlKeys")
            if (keyArr != null && keyArr.length() == 4) {
                for (i in 0 until 4) {
                    val o = keyArr.optJSONObject(i) ?: continue
                    keys[i] = ControlKeyConfig(
                        id = o.optString("id", keys[i].id),
                        label = o.optString("label", keys[i].label),
                        colorId = PadColorPreset.fromId(o.optString("colorId", keys[i].colorId)).id
                    )
                }
            }

            val bmArr = root.optJSONArray("bookmarks")
            val bookmarks = if (bmArr != null && bmArr.length() > 0) {
                buildList {
                    for (i in 0 until bmArr.length()) {
                        val o = bmArr.optJSONObject(i) ?: continue
                        val t = o.optString("title", "").trim()
                        val u = o.optString("url", "").trim()
                        if (t.isNotEmpty() && u.isNotEmpty()) add(WebBookmark(t, u))
                    }
                }.ifEmpty { defaultBookmarks() }
            } else {
                defaultBookmarks()
            }

            return KitSnapshot(
                kitName = root.optString("kitName", "Custom Kit"),
                channels = channels,
                pads = pads,
                controlKeys = keys,
                bookmarks = bookmarks,
                activePresetName = root.optString("activePresetName", "Default"),
                bufferProfile = BufferProfile.fromCode(root.optInt("bufferProfile", 0))
            )
        }
    }
}
