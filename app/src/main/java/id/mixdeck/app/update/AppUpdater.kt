package id.mixdeck.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import id.mixdeck.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class AppReleaseInfo(
    val versionName: String,
    val tagName: String,
    val downloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val releaseNotes: String,
    val htmlUrl: String
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

interface AppUpdateClient {
    suspend fun checkLatest(currentVersion: String): UpdateCheckResult
    suspend fun downloadApk(
        release: AppReleaseInfo,
        targetFile: File,
        onProgress: (Int) -> Unit
    ): Result<File>
}

object AppUpdateHelper {
    private val SEMVER_REGEX = Regex("""(\d+)(?:\.(\d+))?(?:\.(\d+))?""")
    private val SHA256_REGEX = Regex("""SHA256[:\s=]+([0-9a-fA-F]{64})""", RegexOption.IGNORE_CASE)
    private val ASSET_DIGEST_REGEX = Regex("""^(?:sha256:)?([0-9a-fA-F]{64})$""", RegexOption.IGNORE_CASE)
    private val ALLOWED_HOSTS = setOf(
        "github.com",
        "api.github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com"
    )

    fun parseSemVer(version: String): List<Int>? {
        val cleaned = version.trim().removePrefix("v").removePrefix("V")
        val match = SEMVER_REGEX.find(cleaned) ?: return null
        val major = match.groupValues[1].toIntOrNull() ?: return null
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        val patch = match.groupValues[3].toIntOrNull() ?: 0
        return listOf(major, minor, patch)
    }

    fun isNewerVersion(currentVersion: String, latestVersion: String): Boolean {
        val current = parseSemVer(currentVersion) ?: return false
        val latest = parseSemVer(latestVersion) ?: return false
        for (i in 0..2) {
            if (latest[i] != current[i]) return latest[i] > current[i]
        }
        return false
    }

    fun isAllowedDownloadUrl(rawUrl: String): Boolean {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        val host = uri.host?.lowercase() ?: return false
        return host in ALLOWED_HOSTS || host.endsWith(".githubusercontent.com")
    }

    fun extractSha256(body: String): String? {
        return SHA256_REGEX.find(body)?.groupValues?.getOrNull(1)?.lowercase()
    }

    fun parseReleaseJson(jsonText: String): AppReleaseInfo? {
        val root = runCatching { JSONObject(jsonText) }.getOrNull() ?: return null
        if (root.optBoolean("draft", false) || root.optBoolean("prerelease", false)) {
            return null
        }
        val tagName = root.optString("tag_name").trim()
        if (tagName.isBlank() || parseSemVer(tagName) == null) return null

        val body = root.optString("body", "").trim()
        val htmlUrl = root.optString("html_url", "").trim()
        val assets = root.optJSONArray("assets") ?: return null

        var fallbackApk: JSONObject? = null
        var preferredApk: JSONObject? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name", "")
            val url = asset.optString("browser_download_url", "")
            if (!name.endsWith(".apk", ignoreCase = true) || !isAllowedDownloadUrl(url)) continue
            if (fallbackApk == null) fallbackApk = asset
            if (!name.contains("debug", ignoreCase = true)) {
                preferredApk = asset
                break
            }
        }
        val chosenAsset = preferredApk ?: fallbackApk ?: return null
        val downloadUrl = chosenAsset.optString("browser_download_url", "").trim()
        val apkSizeBytes = chosenAsset.optLong("size", 0L).coerceAtLeast(0L)
        val rawDigest = chosenAsset.optString("digest", "").trim()
        val assetSha256 = ASSET_DIGEST_REGEX.find(rawDigest)?.groupValues?.getOrNull(1)?.lowercase()
        val expectedSha256 = assetSha256 ?: extractSha256(body)

        return AppReleaseInfo(
            versionName = tagName.removePrefix("v").removePrefix("V"),
            tagName = tagName,
            downloadUrl = downloadUrl,
            apkSizeBytes = apkSizeBytes,
            expectedSha256 = expectedSha256,
            releaseNotes = body,
            htmlUrl = htmlUrl
        )
    }

    fun computeSha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8192)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun canInstallPackages(context: Context): Boolean {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()
    }

    fun buildUnknownSourcesIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun buildInstallApkIntent(context: Context, apkFile: File): Intent {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun cleanupOldApks(updatesDir: File, keepFile: File? = null) {
        if (!updatesDir.exists()) return
        updatesDir.listFiles()?.forEach { file ->
            if (file != keepFile && (file.name.endsWith(".apk") || file.name.endsWith(".part"))) {
                file.delete()
            }
        }
    }
}

class GitHubAppUpdateClient(
    private val repo: String = BuildConfig.UPDATE_REPO
) : AppUpdateClient {

    override suspend fun checkLatest(currentVersion: String): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (repo.isBlank() || !repo.contains("/")) {
            return@withContext UpdateCheckResult.Error("Repositori update belum dikonfigurasi.")
        }
        var connection: HttpURLConnection? = null
        try {
            val url = URL("https://api.github.com/repos/$repo/releases/latest")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "MixDeck-Mobile/$currentVersion")
            }
            val statusCode = connection.responseCode
            if (statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }
            if (statusCode !in 200..299) {
                return@withContext UpdateCheckResult.Error("Gagal cek update (HTTP $statusCode).")
            }
            val responseText = connection.inputStream.bufferedReader().use { it.readText() }
            val release = AppUpdateHelper.parseReleaseJson(responseText)
                ?: return@withContext UpdateCheckResult.UpToDate(currentVersion)

            if (AppUpdateHelper.isNewerVersion(currentVersion, release.versionName)) {
                UpdateCheckResult.UpdateAvailable(release)
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Tidak dapat terhubung ke server update.")
        } finally {
            connection?.disconnect()
        }
    }

    override suspend fun downloadApk(
        release: AppReleaseInfo,
        targetFile: File,
        onProgress: (Int) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val parentDir = targetFile.parentFile
        if (parentDir != null && !parentDir.exists()) {
            parentDir.mkdirs()
        }
        val partFile = File(parentDir, "${targetFile.name}.part")
        partFile.delete()

        var connection: HttpURLConnection? = null
        try {
            connection = openValidatedHttpsConnection(release.downloadUrl)
            val statusCode = connection.responseCode
            if (statusCode !in 200..299) {
                return@withContext Result.failure(
                    IllegalStateException("Download gagal (HTTP $statusCode).")
                )
            }
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloadedBytes = 0L
            var lastReportedPct = -1

            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(16_384)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedPct) {
                                lastReportedPct = pct
                                onProgress(pct)
                            }
                        }
                    }
                    output.fd.sync()
                }
            }

            if (partFile.length() <= 0L) {
                partFile.delete()
                return@withContext Result.failure(IllegalStateException("File APK kosong."))
            }

            val expectedSha = release.expectedSha256
            if (!expectedSha.isNullOrBlank()) {
                val actualSha = AppUpdateHelper.computeSha256(partFile)
                if (!actualSha.equals(expectedSha, ignoreCase = true)) {
                    partFile.delete()
                    return@withContext Result.failure(
                        IllegalStateException("Checksum APK tidak cocok. Download dibatalkan.")
                    )
                }
            }

            if (targetFile.exists()) targetFile.delete()
            if (!partFile.renameTo(targetFile)) {
                partFile.copyTo(targetFile, overwrite = true)
                partFile.delete()
            }
            if (parentDir != null) {
                AppUpdateHelper.cleanupOldApks(parentDir, keepFile = targetFile)
            }
            onProgress(100)
            Result.success(targetFile)
        } catch (e: Exception) {
            partFile.delete()
            Result.failure(e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun openValidatedHttpsConnection(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0..5) {
            if (!AppUpdateHelper.isAllowedDownloadUrl(currentUrl)) {
                throw SecurityException("URL update tidak berasal dari domain GitHub resmi.")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 60_000
                setRequestProperty("User-Agent", "MixDeck-Mobile/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect download tidak memiliki tujuan.")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
                continue
            }
            return conn
        }
        throw IllegalStateException("Terlalu banyak redirect saat download APK.")
    }
}
