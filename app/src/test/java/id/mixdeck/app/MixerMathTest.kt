package id.mixdeck.app

import android.media.AudioFormat
import id.mixdeck.app.audio.AudioDecoder
import id.mixdeck.app.data.KitRepository
import id.mixdeck.app.data.KitSnapshot
import id.mixdeck.app.model.ChannelId
import id.mixdeck.app.model.MixerMath
import id.mixdeck.app.model.PadColorPreset
import id.mixdeck.app.model.PadPlayMode
import id.mixdeck.app.model.WebBookmark
import id.mixdeck.app.model.defaultBookmarks
import id.mixdeck.app.model.defaultChannels
import id.mixdeck.app.model.defaultControlKeys
import id.mixdeck.app.model.defaultPads
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files

class MixerMathTest {

    @Test
    fun dbAndLinearRoundTrip() {
        assertEquals(1.0f, MixerMath.dbToLinear(0f), 0.001f)
        assertEquals(0.0f, MixerMath.dbToLinear(-60f), 0.0001f)
        assertEquals(-6.0f, MixerMath.linearToDb(MixerMath.dbToLinear(-6f)), 0.02f)
        assertEquals(6.0f, MixerMath.linearToDb(MixerMath.dbToLinear(6f)), 0.02f)
    }

    @Test
    fun faderMappingPreservesUnityAndBounds() {
        assertEquals(MixerMath.MIN_DB, MixerMath.faderPosToDb(0f), 0.01f)
        assertEquals(0f, MixerMath.faderPosToDb(0.78f), 0.05f)
        assertEquals(MixerMath.MAX_FADER_DB, MixerMath.faderPosToDb(1f), 0.01f)

        val roundTrip = MixerMath.faderPosToDb(MixerMath.dbToFaderPos(-12f))
        assertEquals(-12f, roundTrip, 0.1f)
    }

    @Test
    fun equalPowerPanMaintainsConstantPower() {
        val l = MixerMath.equalPowerPanL(0f)
        val r = MixerMath.equalPowerPanR(0f)
        assertEquals(1.0f, l, 0.01f)
        assertEquals(1.0f, r, 0.01f)

        val hardLeftL = MixerMath.equalPowerPanL(-1f)
        val hardLeftR = MixerMath.equalPowerPanR(-1f)
        assertTrue(hardLeftL > 1.3f)
        assertEquals(0f, hardLeftR, 0.001f)
    }

    @Test
    fun soloInPlaceMutesNonSoloChannels() {
        val channels = defaultChannels().map {
            if (it.id == ChannelId.MIC) it.copy(solo = true) else it
        }
        val anySolo = channels.any { it.solo }
        assertFalse(MixerMath.resolveEffectiveMute(channels[ChannelId.MIC.index], anySolo))
        assertTrue(MixerMath.resolveEffectiveMute(channels[ChannelId.BGM.index], anySolo))
        assertTrue(MixerMath.resolveEffectiveMute(channels[ChannelId.APP.index], anySolo))
        assertFalse(MixerMath.resolveEffectiveMute(channels[ChannelId.MASTER.index], anySolo))
    }

    @Test
    fun kitRepositorySaveLoadRoundTripWithSixChannelsAndBookmarks() {
        val tempDir = Files.createTempDirectory("mixdeck_test").toFile()
        try {
            val repo = KitRepository(tempDir)
            val pads = defaultPads().toMutableList()
            pads[10] = pads[10].copy(
                label = "Custom Drop",
                colorId = PadColorPreset.TEAL.id,
                mode = PadPlayMode.LOOP,
                chokeGroup = 3,
                hasAudio = true
            )
            val channels = defaultChannels().map {
                if (it.id == ChannelId.MIC) it.copy(denoiseEnabled = true, denoiseAmount = 0.8f) else it
            }
            val bookmarks = defaultBookmarks() + WebBookmark("Radio", "https://example.org")
            val snap = KitSnapshot(
                kitName = "Live Stage",
                channels = channels,
                pads = pads,
                controlKeys = defaultControlKeys(),
                bookmarks = bookmarks
            )
            val summary = repo.saveKit("Live Stage", snap)
            assertEquals("Live Stage", summary.name)

            val loaded = repo.loadKit(summary.fileName)
            assertNotNull(loaded)
            assertEquals(6, loaded!!.channels.size)
            assertTrue(loaded.channels[ChannelId.MIC.index].denoiseEnabled)
            assertEquals(-12f, loaded.channels[ChannelId.APP.index].faderDb, 0.01f)
            assertEquals("Custom Drop", loaded.pads[10].label)
            assertEquals(PadPlayMode.LOOP, loaded.pads[10].mode)
            assertEquals(3, loaded.pads[10].chokeGroup)
            assertTrue(loaded.bookmarks.any { it.title == "Radio" })
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun audioDecoderConvertsPcmAndResamplesLinear() {
        val bb = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
        bb.putShort(16384)
        bb.putShort((-16384).toShort())
        val stereo = AudioDecoder.convertRawToStereoFloat(bb.array(), channels = 1, pcmEncoding = AudioFormat.ENCODING_PCM_16BIT)
        assertEquals(4, stereo.size)
        assertEquals(0.5f, stereo[0], 0.001f)
        assertEquals(0.5f, stereo[1], 0.001f)
        assertEquals(-0.5f, stereo[2], 0.001f)
        assertEquals(-0.5f, stereo[3], 0.001f)

        val src = FloatArray(441 * 2) { 0.25f }
        val resampled = AudioDecoder.resampleStereoLinear(src, srcRate = 44100, dstRate = 48000)
        assertEquals(480 * 2, resampled.size)
        assertEquals(0.25f, resampled[10], 0.001f)
    }
}
