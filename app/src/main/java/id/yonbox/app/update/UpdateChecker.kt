package id.yonbox.app.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import id.yonbox.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

@Serializable
data class GithubReleaseDto(
    @SerialName("tag_name") val tagName: String = "",
    val name: String = "",
    val body: String = "",
    @SerialName("html_url") val htmlUrl: String = "",
    val prerelease: Boolean = false,
    val draft: Boolean = false,
    val assets: List<GithubAssetDto> = emptyList()
)

@Serializable
data class GithubAssetDto(
    val name: String = "",
    @SerialName("browser_download_url") val browserDownloadUrl: String = "",
    val size: Long = 0L
)

data class ReleaseUpdateInfo(
    val versionTag: String,
    val title: String,
    val changelog: String,
    val releasePageUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String?,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data object UnavailableOrPrivate : UpdateCheckResult
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object UpdateChecker {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun checkLatestRelease(
        owner: String = BuildConfig.GITHUB_OWNER,
        repo: String = BuildConfig.GITHUB_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val apiUrl = "https://api.github.com/repos/$owner/$repo/releases/latest"
        var conn: HttpURLConnection? = null
        try {
            conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8_000
                readTimeout = 8_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Yonbox/$currentVersion")
            }
            val code = conn.responseCode
            // 404/401/403 happens while repo is still Private or no official Release is published yet -> fail-open cleanly!
            if (code == 404 || code == 401 || code == 403) {
                return@withContext UpdateCheckResult.UnavailableOrPrivate
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub API HTTP $code")
            }
            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val dto = json.decodeFromString<GithubReleaseDto>(raw)
            if (dto.draft || dto.tagName.isBlank()) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (!VersionComparator.isNewer(dto.tagName, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val apkAsset = dto.assets.firstOrNull {
                it.name.endsWith(".apk", ignoreCase = true) && it.name.contains("release", ignoreCase = true)
            } ?: dto.assets.firstOrNull { it.name.endsWith(".apk", ignoreCase = true) }

            UpdateCheckResult.UpdateAvailable(
                ReleaseUpdateInfo(
                    versionTag = dto.tagName,
                    title = dto.name.ifBlank { "Yonbox ${dto.tagName}" },
                    changelog = dto.body.trim().ifBlank { "Pembaruan fitur, stabilitas, dan perbaikan bug terbaru." },
                    releasePageUrl = dto.htmlUrl.ifBlank { "https://github.com/$owner/$repo/releases/latest" },
                    apkDownloadUrl = apkAsset?.browserDownloadUrl,
                    apkFileName = apkAsset?.name,
                    apkSizeBytes = apkAsset?.size ?: 0L
                )
            )
        } catch (t: Throwable) {
            UpdateCheckResult.Error(t.message ?: "Gagal memeriksa pembaruan")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadApk(
        context: Context,
        downloadUrl: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val outFile = File(updatesDir, "yonbox-update.apk")
            if (outFile.exists()) outFile.delete()

            conn = (URL(downloadUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("User-Agent", "Yonbox/${BuildConfig.VERSION_NAME}")
            }
            if (conn.responseCode !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Download gagal (HTTP ${conn.responseCode})"))
            }
            val total = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var read: Int
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        onProgress(downloaded, total)
                    }
                    output.flush()
                }
            }
            Result.success(outFile)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            conn?.disconnect()
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else true
    }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }
}
