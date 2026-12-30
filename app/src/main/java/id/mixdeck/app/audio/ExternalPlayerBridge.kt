package id.mixdeck.app.audio

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.view.KeyEvent

enum class ExternalMusicApp(
    val id: String,
    val label: String,
    val packageCandidates: List<String>,
    val webFallbackUrl: String
) {
    YMUSIC(
        id = "ymusic",
        label = "YMusic",
        packageCandidates = listOf("com.kapp.youtube.final", "com.ymusic", "com.ymusic.app"),
        webFallbackUrl = "https://music.youtube.com"
    ),
    YT_MUSIC(
        id = "yt_music",
        label = "YT Music",
        packageCandidates = listOf("com.google.android.apps.youtube.music", "app.revanced.android.apps.youtube.music"),
        webFallbackUrl = "https://music.youtube.com"
    ),
    YOUTUBE(
        id = "youtube",
        label = "YouTube",
        packageCandidates = listOf("com.google.android.youtube", "app.revanced.android.youtube"),
        webFallbackUrl = "https://m.youtube.com"
    )
}

object ExternalPlayerBridge {
    fun detectInstalledAppIds(context: Context): Set<String> {
        return ExternalMusicApp.entries
            .filter { findInstalledPackage(context, it) != null }
            .map { it.id }
            .toSet()
    }

    fun findInstalledPackage(context: Context, app: ExternalMusicApp): String? {
        val pm = context.packageManager ?: return null
        for (pkg in app.packageCandidates) {
            val launch = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull()
            if (launch != null) return pkg
        }
        return null
    }

    fun launchInstalledApp(context: Context, app: ExternalMusicApp): Boolean {
        val pm = context.packageManager ?: return false
        val pkg = findInstalledPackage(context, app) ?: return false
        val intent = runCatching { pm.getLaunchIntentForPackage(pkg) }.getOrNull() ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun sendMediaKey(context: Context, keyCode: Int) {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        runCatching {
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
    }

    fun resolveSearchOrUrl(rawInput: String, currentUrl: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return ""
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
        }
        if (trimmed.contains(".") && !trimmed.contains(" ")) {
            return "https://$trimmed"
        }
        val encoded = Uri.encode(trimmed)
        return if (currentUrl.contains("music.youtube.com", ignoreCase = true)) {
            "https://music.youtube.com/search?q=$encoded"
        } else {
            "https://m.youtube.com/results?search_query=$encoded"
        }
    }
}
