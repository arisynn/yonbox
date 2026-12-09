package id.yonbox.app.data

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap

enum class ArtworkSource {
    CUSTOM_GALLERY,
    PLAY_STORE_CACHE,
    ICON_AMBIENT_FALLBACK
}

data class ConsolePalette(
    val primaryColor: Int,
    val accentColor: Int
)

data class ConsoleArtworkState(
    val packageName: String,
    val wallpaper: Bitmap?,
    val source: ArtworkSource,
    val palette: ConsolePalette
)

/**
 * 3-tier PS5 hero wallpaper engine for Yonbox Console:
 * 1. User-picked Gallery image (`filesDir/console_wallpapers/<pkg>.jpg`)
 * 2. Cached Google Play landscape screenshot (`filesDir/console_art/<pkg>.jpg`, `=w1280`)
 * 3. Instant APK icon color palette fallback for PS5 radial spotlight + icon watermark
 */
class ConsoleArtworkRepository(private val appContext: Context) {

    private val customDir = File(appContext.filesDir, "console_wallpapers").apply { mkdirs() }
    private val cacheDir = File(appContext.filesDir, "console_art").apply { mkdirs() }

    private val memoryBitmaps = object : LruCache<String, Bitmap>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val paletteCache = ConcurrentHashMap<String, ConsolePalette>()
    private val fetchLocks = ConcurrentHashMap<String, Mutex>()

    suspend fun getPalette(packageName: String): ConsolePalette = withContext(Dispatchers.Default) {
        paletteCache[packageName]?.let { return@withContext it }
        val extracted = extractPaletteFromAppIcon(packageName)
        paletteCache[packageName] = extracted
        extracted
    }

    suspend fun loadArtwork(
        packageName: String,
        allowRemoteFetch: Boolean = true
    ): ConsoleArtworkState = withContext(Dispatchers.IO) {
        val palette = getPalette(packageName)
        val safeName = sanitizeFileKey(packageName)

        // Tier 1: Custom Gallery wallpaper
        val customKey = "custom:$safeName"
        memoryBitmaps.get(customKey)?.let { bmp ->
            return@withContext ConsoleArtworkState(packageName, bmp, ArtworkSource.CUSTOM_GALLERY, palette)
        }
        val customFile = File(customDir, "$safeName.jpg")
        if (customFile.exists() && customFile.length() > 1024L) {
            decodeSampledFile(customFile, 1280)?.let { bmp ->
                memoryBitmaps.put(customKey, bmp)
                return@withContext ConsoleArtworkState(packageName, bmp, ArtworkSource.CUSTOM_GALLERY, palette)
            }
        }

        // Tier 2: Cached Play Store artwork
        val playKey = "play:$safeName"
        memoryBitmaps.get(playKey)?.let { bmp ->
            return@withContext ConsoleArtworkState(packageName, bmp, ArtworkSource.PLAY_STORE_CACHE, palette)
        }
        val cacheFile = File(cacheDir, "$safeName.jpg")
        if (cacheFile.exists() && cacheFile.length() > 2048L) {
            decodeSampledFile(cacheFile, 1280)?.let { bmp ->
                memoryBitmaps.put(playKey, bmp)
                return@withContext ConsoleArtworkState(packageName, bmp, ArtworkSource.PLAY_STORE_CACHE, palette)
            }
        }

        if (allowRemoteFetch) {
            val lock = fetchLocks.getOrPut(packageName) { Mutex() }
            lock.withLock {
                // Re-check disk after acquiring lock
                if (cacheFile.exists() && cacheFile.length() > 2048L) {
                    decodeSampledFile(cacheFile, 1280)?.let { bmp ->
                        memoryBitmaps.put(playKey, bmp)
                        return@withContext ConsoleArtworkState(packageName, bmp, ArtworkSource.PLAY_STORE_CACHE, palette)
                    }
                }
                val missFile = File(cacheDir, "$safeName.miss")
                val missFresh = missFile.exists() &&
                    (System.currentTimeMillis() - missFile.lastModified() < NEGATIVE_CACHE_TTL_MS)
                if (!missFresh) {
                    val fetched = fetchAndCachePlayStoreBanner(packageName, cacheFile)
                    if (fetched != null) {
                        missFile.delete()
                        memoryBitmaps.put(playKey, fetched)
                        return@withContext ConsoleArtworkState(
                            packageName,
                            fetched,
                            ArtworkSource.PLAY_STORE_CACHE,
                            palette
                        )
                    } else {
                        runCatching { missFile.writeText(System.currentTimeMillis().toString()) }
                    }
                }
            }
        }

        // Tier 3: Fallback
        ConsoleArtworkState(
            packageName = packageName,
            wallpaper = null,
            source = ArtworkSource.ICON_AMBIENT_FALLBACK,
            palette = palette
        )
    }

    suspend fun saveCustomWallpaper(packageName: String, uri: Uri): Boolean = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileKey(packageName)
        val decoded = decodeSampledUri(uri, 1280) ?: return@withContext false
        val outFile = File(customDir, "$safeName.jpg")
        val ok = runCatching {
            FileOutputStream(outFile).use { fos ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 88, fos)
            }
            true
        }.getOrDefault(false)
        if (ok) {
            memoryBitmaps.put("custom:$safeName", decoded)
        }
        ok
    }

    suspend fun clearCustomWallpaper(packageName: String): Boolean = withContext(Dispatchers.IO) {
        val safeName = sanitizeFileKey(packageName)
        memoryBitmaps.remove("custom:$safeName")
        val file = File(customDir, "$safeName.jpg")
        !file.exists() || file.delete()
    }

    fun hasCustomWallpaper(packageName: String): Boolean {
        val file = File(customDir, "${sanitizeFileKey(packageName)}.jpg")
        return file.exists() && file.length() > 1024L
    }

    private fun fetchAndCachePlayStoreBanner(packageName: String, destFile: File): Bitmap? {
        val locales = listOf("hl=id&gl=ID", "hl=en&gl=US")
        for (locale in locales) {
            val html = httpGetText("https://play.google.com/store/apps/details?id=$packageName&$locale")
                ?: continue
            val candidates = extractPlayImageUrls(html)
            for (rawUrl in candidates) {
                val hiResUrl = normalizePlayImageUrl(rawUrl, 1280)
                val bytes = httpGetBytes(hiResUrl) ?: continue
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
                if (opts.outWidth < 360 || opts.outHeight < 200) continue
                val bmp = decodeSampledBytes(bytes, 1280) ?: continue
                runCatching {
                    FileOutputStream(destFile).use { fos ->
                        bmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
                    }
                }
                return bmp
            }
        }
        return null
    }

    private fun extractPlayImageUrls(html: String): List<String> {
        val results = LinkedHashSet<String>()

        // Prefer Play Store screenshot slots first (usually landscape hero gameplay/key-art)
        val screenshotRegex = Regex(
            """data-screenshot-index="\d+".*?src="(https://play-lh\.googleusercontent\.com/[^"]+)"""",
            setOf(RegexOption.DOT_MATCHES_ALL)
        )
        screenshotRegex.findAll(html).take(4).forEach { match ->
            results.add(match.groupValues[1])
        }

        // Alt srcset/img candidates for promo banner / trailer poster
        val anyPlayImgRegex = Regex("""https://play-lh\.googleusercontent\.com/[A-Za-z0-9_-]+(?:=[A-Za-z0-9_-]+)?""")
        anyPlayImgRegex.findAll(html).forEach { match ->
            val url = match.value
            if (!url.contains("=s32") && !url.contains("=s48") && !url.contains("=s64") && !url.contains("=w48")) {
                results.add(url)
            }
            if (results.size >= 8) return@forEach
        }

        // OpenGraph fallback image
        val ogRegex = Regex("""property="og:image"\s+content="(https://play-lh\.googleusercontent\.com/[^"]+)"""")
        ogRegex.find(html)?.let { results.add(it.groupValues[1]) }

        return results.toList().take(6)
    }

    private fun normalizePlayImageUrl(url: String, width: Int): String {
        val base = url.substringBefore("=").substringBefore("?")
        return "$base=w$width"
    }

    private fun httpGetText(urlStr: String): String? {
        val bytes = httpGetBytes(urlStr) ?: return null
        return bytes.toString(Charsets.UTF_8)
    }

    private fun httpGetBytes(urlStr: String): ByteArray? {
        return runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5000
                readTimeout = 7000
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 15; Pixel 8 Pro) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                )
                setRequestProperty("Accept-Language", "id-ID,id;q=0.9,en-US;q=0.8")
            }
            try {
                if (conn.responseCode !in 200..299) return@runCatching null
                conn.inputStream.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_DOWNLOAD_BYTES) return@runCatching null
                        out.write(buf, 0, read)
                    }
                    out.toByteArray()
                }
            } finally {
                conn.disconnect()
            }
        }.getOrNull()
    }

    private fun decodeSampledUri(uri: Uri, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim, maxDim)
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            val raw = appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null
            scaleDownIfNeeded(raw, maxDim)
        }.getOrNull()
    }

    private fun decodeSampledFile(file: File, maxDim: Int): Bitmap? {
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val opts = BitmapFactory.Options().apply {
                inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim, maxDim)
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    private fun decodeSampledBytes(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim, maxDim)
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
        return scaleDownIfNeeded(raw, maxDim)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val maxSide = maxOf(w, h)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetW = (w * ratio).toInt().coerceAtLeast(1)
        val targetH = (h * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }

    private fun calculateInSampleSize(width: Int, height: Int, reqW: Int, reqH: Int): Int {
        var inSampleSize = 1
        while ((width / inSampleSize) > reqW * 2 || (height / inSampleSize) > reqH * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun extractPaletteFromAppIcon(packageName: String): ConsolePalette {
        val defaultPalette = ConsolePalette(
            primaryColor = DEFAULT_NAVY,
            accentColor = DEFAULT_BLUE
        )
        val drawable: Drawable = try {
            appContext.packageManager.getApplicationIcon(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            return defaultPalette
        }
        val sampleBmp = drawableToSmallBitmap(drawable, 24) ?: return defaultPalette
        var bestAccent = DEFAULT_BLUE
        var bestScore = -1f
        val hsv = FloatArray(3)
        for (y in 0 until sampleBmp.height) {
            for (x in 0 until sampleBmp.width) {
                val px = sampleBmp.getPixel(x, y)
                if (Color.alpha(px) < 180) continue
                Color.colorToHSV(px, hsv)
                val sat = hsv[1]
                val valB = hsv[2]
                // Favor saturated mid-bright colors for accent glow
                val score = sat * 2.2f + (1f - kotlin.math.abs(valB - 0.65f))
                if (sat > 0.22f && valB in 0.25f..0.95f && score > bestScore) {
                    bestScore = score
                    bestAccent = px
                }
            }
        }
        sampleBmp.recycle()

        // Clamp primary dark background tint while preserving brand navy feel
        Color.colorToHSV(bestAccent, hsv)
        val primaryHsv = floatArrayOf(hsv[0], (hsv[1] * 0.72f).coerceIn(0.25f, 0.80f), 0.20f)
        val accentHsv = floatArrayOf(hsv[0], hsv[1].coerceIn(0.45f, 0.92f), hsv[2].coerceIn(0.58f, 0.96f))
        return ConsolePalette(
            primaryColor = Color.HSVToColor(primaryHsv),
            accentColor = Color.HSVToColor(accentHsv)
        )
    }

    private fun drawableToSmallBitmap(drawable: Drawable, size: Int): Bitmap? {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, size, size, true)
        }
        return runCatching {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, size, size)
            drawable.draw(canvas)
            bmp
        }.getOrNull()
    }

    private fun sanitizeFileKey(pkg: String): String {
        return pkg.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    companion object {
        private const val DEFAULT_NAVY = 0xFF080F32.toInt()
        private const val DEFAULT_BLUE = 0xFF0554F7.toInt()
        private const val NEGATIVE_CACHE_TTL_MS = 24L * 60L * 60L * 1000L
        private const val MAX_DOWNLOAD_BYTES = 8 * 1024 * 1024
    }
}
