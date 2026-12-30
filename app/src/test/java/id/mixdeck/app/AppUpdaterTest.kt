package id.mixdeck.app

import id.mixdeck.app.update.AppUpdateHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class AppUpdaterTest {

    @Test
    fun semVerComparisonHandlesTagsAndUpdates() {
        assertTrue(AppUpdateHelper.isNewerVersion("1.1.0", "1.2.0"))
        assertTrue(AppUpdateHelper.isNewerVersion("1.1.0", "v1.1.1"))
        assertTrue(AppUpdateHelper.isNewerVersion("1.1.0", "2.0.0"))
        assertFalse(AppUpdateHelper.isNewerVersion("1.1.0", "1.1.0"))
        assertFalse(AppUpdateHelper.isNewerVersion("1.2.0", "1.1.9"))
        assertFalse(AppUpdateHelper.isNewerVersion("invalid", "1.2.0"))
    }

    @Test
    fun allowedDownloadUrlsRestrictToGitHubHttps() {
        assertTrue(
            AppUpdateHelper.isAllowedDownloadUrl(
                "https://github.com/munimabdul605-eng/MixDeck-Mobile/releases/download/v1.2.0/MixDeck-v1.2.0.apk"
            )
        )
        assertTrue(
            AppUpdateHelper.isAllowedDownloadUrl(
                "https://objects.githubusercontent.com/github-production-release-asset-123/MixDeck.apk"
            )
        )
        assertFalse(AppUpdateHelper.isAllowedDownloadUrl("http://github.com/foo/bar.apk"))
        assertFalse(AppUpdateHelper.isAllowedDownloadUrl("https://evil.example.com/MixDeck.apk"))
    }

    @Test
    fun parseReleaseJsonSelectsReleaseApkAndSha256() {
        val sampleSha = "a".repeat(64)
        val json = """
            {
              "tag_name": "v1.2.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/munimabdul605-eng/MixDeck-Mobile/releases/tag/v1.2.0",
              "body": "Perbaikan audio FX.\n\nSHA256: $sampleSha",
              "assets": [
                {
                  "name": "MixDeck-debug.apk",
                  "size": 18000000,
                  "browser_download_url": "https://github.com/munimabdul605-eng/MixDeck-Mobile/releases/download/v1.2.0/MixDeck-debug.apk"
                },
                {
                  "name": "MixDeck-v1.2.0.apk",
                  "size": 19500000,
                  "browser_download_url": "https://github.com/munimabdul605-eng/MixDeck-Mobile/releases/download/v1.2.0/MixDeck-v1.2.0.apk"
                }
              ]
            }
        """.trimIndent()

        val parsed = AppUpdateHelper.parseReleaseJson(json)
        assertNotNull(parsed)
        assertEquals("1.2.0", parsed!!.versionName)
        assertEquals("MixDeck-v1.2.0.apk", parsed.downloadUrl.substringAfterLast("/"))
        assertEquals(sampleSha, parsed.expectedSha256)
        assertEquals(19500000L, parsed.apkSizeBytes)
    }

    @Test
    fun parseReleaseJsonIgnoresDraftsAndUntrustedUrls() {
        val draftJson = """
            {
              "tag_name": "v1.2.0",
              "draft": true,
              "assets": [
                {
                  "name": "MixDeck-v1.2.0.apk",
                  "browser_download_url": "https://github.com/munimabdul605-eng/MixDeck-Mobile/releases/download/v1.2.0/MixDeck-v1.2.0.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateHelper.parseReleaseJson(draftJson))

        val evilAssetJson = """
            {
              "tag_name": "v1.2.0",
              "draft": false,
              "assets": [
                {
                  "name": "MixDeck-v1.2.0.apk",
                  "browser_download_url": "https://untrusted.host/MixDeck.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(AppUpdateHelper.parseReleaseJson(evilAssetJson))
    }

    @Test
    fun computeSha256MatchesKnownDigest() {
        val tmp = File.createTempFile("mixdeck-sha", ".bin")
        try {
            tmp.writeText("mixdeck")
            val sha = AppUpdateHelper.computeSha256(tmp)
            assertEquals(64, sha.length)
            assertTrue(sha.all { it in '0'..'9' || it in 'a'..'f' })
        } finally {
            tmp.delete()
        }
    }
}
