package id.yonbox.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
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
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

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
    val apkSizeBytes: Long,
    val expectedSha256: String? = null
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data object UnavailableOrPrivate : UpdateCheckResult
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

object UpdateChecker {

    private val json = Json { ignoreUnknownKeys = true }

    fun selectApkAsset(assets: List<GithubAssetDto>, isBetaChannel: Boolean): GithubAssetDto? {
        val apks = assets.filter {
            it.name.endsWith(".apk", ignoreCase = true) && !it.name.contains("debug", ignoreCase = true)
        }
        return if (isBetaChannel) {
            apks.firstOrNull {
                it.name.contains("beta", ignoreCase = true) && it.name.contains("release", ignoreCase = true)
            } ?: apks.firstOrNull { it.name.contains("beta", ignoreCase = true) }
        } else {
            apks.firstOrNull {
                it.name.contains("official", ignoreCase = true) && it.name.contains("release", ignoreCase = true)
            } ?: apks.firstOrNull {
                !it.name.contains("beta", ignoreCase = true) && it.name.contains("release", ignoreCase = true)
            } ?: apks.firstOrNull { !it.name.contains("beta", ignoreCase = true) }
        }
    }

    fun parseSha256ForAsset(sumsText: String, assetFileName: String): String? {
        if (sumsText.isBlank() || assetFileName.isBlank()) return null
        sumsText.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            val parts = trimmed.split(Regex("\\s+"), limit = 2)
            if (parts.size == 2) {
                val hash = parts[0].trim().lowercase()
                val file = parts[1].trim().removePrefix("*").substringAfterLast('/')
                if (file.equals(assetFileName, ignoreCase = true) && Regex("^[0-9a-f]{64}$").matches(hash)) {
                    return hash
                }
            }
        }
        return null
    }

    suspend fun checkLatestRelease(
        owner: String = BuildConfig.GITHUB_OWNER,
        repo: String = BuildConfig.GITHUB_REPO,
        currentVersion: String = BuildConfig.VERSION_NAME,
        isBetaChannel: Boolean = BuildConfig.IS_BETA
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        val apiUrl = if (isBetaChannel) {
            "https://api.github.com/repos/$owner/$repo/releases?per_page=10"
        } else {
            "https://api.github.com/repos/$owner/$repo/releases/latest"
        }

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
            if (code == 404 || code == 401 || code == 403) {
                return@withContext UpdateCheckResult.UnavailableOrPrivate
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub API HTTP $code")
            }

            val raw = conn.inputStream.bufferedReader().use { it.readText() }
            val dto: GithubReleaseDto? = if (isBetaChannel) {
                val list = json.decodeFromString<List<GithubReleaseDto>>(raw)
                list.firstOrNull { rel ->
                    !rel.draft &&
                        rel.tagName.isNotBlank() &&
                        (rel.prerelease || rel.tagName.contains("beta", ignoreCase = true) ||
                            rel.assets.any { it.name.contains("beta", ignoreCase = true) })
                }
            } else {
                json.decodeFromString<GithubReleaseDto>(raw).takeUnless { it.draft || it.prerelease }
            }

            if (dto == null || dto.tagName.isBlank()) {
                return@withContext UpdateCheckResult.UpToDate
            }
            if (!VersionComparator.isNewer(dto.tagName, currentVersion)) {
                return@withContext UpdateCheckResult.UpToDate
            }

            val apkAsset = selectApkAsset(dto.assets, isBetaChannel)
            val sumsAsset = dto.assets.firstOrNull { it.name.equals("sha256sums.txt", ignoreCase = true) }
            val expectedSha = if (apkAsset != null && sumsAsset != null && sumsAsset.browserDownloadUrl.isNotBlank()) {
                fetchTextSafe(sumsAsset.browserDownloadUrl, currentVersion)?.let { text ->
                    parseSha256ForAsset(text, apkAsset.name)
                }
            } else null

            UpdateCheckResult.UpdateAvailable(
                ReleaseUpdateInfo(
                    versionTag = dto.tagName,
                    title = dto.name.ifBlank { "Yonbox ${dto.tagName}" },
                    changelog = dto.body.trim().ifBlank { "Pembaruan fitur, stabilitas, dan perbaikan bug terbaru." },
                    releasePageUrl = dto.htmlUrl.ifBlank { "https://github.com/$owner/$repo/releases" },
                    apkDownloadUrl = apkAsset?.browserDownloadUrl,
                    apkFileName = apkAsset?.name,
                    apkSizeBytes = apkAsset?.size ?: 0L,
                    expectedSha256 = expectedSha
                )
            )
        } catch (t: Throwable) {
            UpdateCheckResult.Error(t.message ?: "Gagal memeriksa pembaruan")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        info: ReleaseUpdateInfo,
        expectedSigningSha256: String,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        val downloadUrl = info.apkDownloadUrl
            ?: return@withContext Result.failure(IllegalStateException("URL APK tidak tersedia"))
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

            // 1. Verify SHA-256 checksum against sha256sums.txt when published in the release
            val expectedHash = info.expectedSha256
            if (!expectedHash.isNullOrBlank()) {
                val actualHash = sha256File(outFile)
                if (!actualHash.equals(expectedHash, ignoreCase = true)) {
                    outFile.delete()
                    return@withContext Result.failure(
                        SecurityException("Verifikasi SHA-256 APK gagal! File mungkin rusak atau tidak valid.")
                    )
                }
            }

            // 2. Verify downloaded APK package ID & release signing certificate match the running app
            val pkgError = verifyApkPackageAndCert(context, outFile, expectedSigningSha256)
            if (pkgError != null) {
                outFile.delete()
                return@withContext Result.failure(SecurityException(pkgError))
            }

            Result.success(outFile)
        } catch (t: Throwable) {
            Result.failure(t)
        } finally {
            conn?.disconnect()
        }
    }

    private fun verifyApkPackageAndCert(
        context: Context,
        apkFile: File,
        expectedCertSha256: String
    ): String? {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
        val info: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageArchiveInfo(apkFile.absolutePath, PackageManager.PackageInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
        } ?: return "APK unduhan tidak valid atau korup."

        if (info.packageName != context.packageName) {
            return "Paket APK (${info.packageName}) tidak cocok dengan kanal terpasang (${context.packageName})."
        }

        val cleanExpected = expectedCertSha256.replace(":", "").trim()
        if (cleanExpected.isNotBlank() && Regex("^[0-9a-fA-F]{64}$").matches(cleanExpected)) {
            val md = MessageDigest.getInstance("SHA-256")
            val archiveDigests = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.signingInfo?.apkContentsSigners?.map { sig ->
                    md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
                }.orEmpty()
            } else {
                @Suppress("DEPRECATION")
                info.signatures?.map { sig ->
                    md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
                }.orEmpty()
            }
            if (archiveDigests.isEmpty() || archiveDigests.none { it.equals(cleanExpected, ignoreCase = true) }) {
                return "Sertifikat penanda APK pembaruan tidak cocok dengan rilis resmi Yonbox!"
            }
        }
        return null
    }

    private fun sha256File(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                md.update(buf, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private fun fetchTextSafe(urlStr: String, currentVersion: String): String? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 6_000
                readTimeout = 8_000
                setRequestProperty("User-Agent", "Yonbox/$currentVersion")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.bufferedReader().use { it.readText() }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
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
