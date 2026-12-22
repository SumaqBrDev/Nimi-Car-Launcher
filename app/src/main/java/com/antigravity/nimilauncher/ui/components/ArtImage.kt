package com.antigravity.nimilauncher.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import com.antigravity.nimilauncher.BuildConfig
import com.antigravity.nimilauncher.data.radio.RadioBrowserApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL

/** In-memory bitmap cache plus loaders for web URLs and content URIs, sized for tile artwork. */
object ArtLoader {

    private const val CACHE_BYTES = 24 * 1024 * 1024
    private const val TARGET_PX = 400
    private const val MAX_DOWNLOAD_BYTES = 4 * 1024 * 1024
    private const val TIMEOUT_MS = 8_000
    private const val MAX_REDIRECTS = 4
    private const val MISS_ENTRIES = 256
    private const val MISS_TTL_MS = 5 * 60_000L

    private val cache = object : LruCache<String, Bitmap>(CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    /** Keys whose load failed, with the time of the failure, so broken artwork is not retried on every recomposition. */
    private val misses = LruCache<String, Long>(MISS_ENTRIES)

    private fun recentlyFailed(key: String): Boolean {
        val failedAt = misses.get(key) ?: return false
        if (SystemClock.elapsedRealtime() - failedAt < MISS_TTL_MS) return true
        misses.remove(key)
        return false
    }

    private fun recordMiss(key: String) {
        misses.put(key, SystemClock.elapsedRealtime())
    }

    /** Cached bitmap for [key] without any IO, or null. */
    fun peek(key: String): ImageBitmap? = cache.get(key)?.asImageBitmap()

    /** Loads an http(s) image, following redirects across protocols. Null on any failure. */
    suspend fun loadUrl(url: String): ImageBitmap? {
        cache.get(url)?.let { return it.asImageBitmap() }
        if (recentlyFailed(url)) return null
        val bitmap = withContext(Dispatchers.IO) { download(url) }
        if (bitmap == null) {
            recordMiss(url)
            return null
        }
        cache.put(url, bitmap)
        return bitmap.asImageBitmap()
    }

    /** Loads a MediaStore artwork [uri] through the thumbnail API, then a raw stream. Null on failure. */
    suspend fun loadContent(context: Context, uri: Uri): ImageBitmap? {
        val key = uri.toString()
        cache.get(key)?.let { return it.asImageBitmap() }
        if (recentlyFailed(key)) return null
        val bitmap = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(TARGET_PX, TARGET_PX), null) }.getOrNull()
                ?: runCatching {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
        }
        if (bitmap == null) {
            recordMiss(key)
            return null
        }
        cache.put(key, bitmap)
        return bitmap.asImageBitmap()
    }

    private fun download(start: String): Bitmap? {
        var target = start
        repeat(MAX_REDIRECTS + 1) {
            val connection = try {
                URL(target).openConnection() as HttpURLConnection
            } catch (_: IOException) {
                return null
            }
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                connection.setRequestProperty("User-Agent", RadioBrowserApi.USER_AGENT)
                val code = connection.responseCode
                if (code in REDIRECT_CODES) {
                    target = connection.getHeaderField("Location")
                        ?.let { URL(URL(target), it).toString() }
                        ?: return null
                    return@repeat
                }
                if (code != HttpURLConnection.HTTP_OK) return null
                return decode(connection.inputStream.use { readLimited(it) } ?: return null)
            } catch (_: IOException) {
                return null
            } finally {
                connection.disconnect()
            }
        }
        return null
    }

    private fun readLimited(stream: java.io.InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_DOWNLOAD_BYTES) return null
        }
        return out.toByteArray()
    }

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= TARGET_PX && bounds.outHeight / (sample * 2) >= TARGET_PX) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    private val REDIRECT_CODES = setOf(
        HttpURLConnection.HTTP_MOVED_PERM,
        HttpURLConnection.HTTP_MOVED_TEMP,
        HttpURLConnection.HTTP_SEE_OTHER,
        307,
        308,
    )
}

/** Where a `String` artwork model is loaded from. */
internal enum class ArtSource { WEB, LOCAL, NONE }

/**
 * Accepts `http(s)` (web), `content:` (local; media sessions publish artwork this way) and `file:`
 * only when it resolves, after normalisation, to a file inside [allowedFileDir] (the demo art cache;
 * null disables `file:` entirely). Blank or any other scheme is [ArtSource.NONE].
 */
internal fun artSourceOf(model: String, allowedFileDir: String? = null): ArtSource {
    val trimmed = model.trim()
    return when (trimmed.substringBefore(':', missingDelimiterValue = "").lowercase()) {
        "http", "https" -> ArtSource.WEB
        "content" -> ArtSource.LOCAL
        "file" -> if (allowedFileDir != null && isFileInside(trimmed, allowedFileDir)) ArtSource.LOCAL else ArtSource.NONE
        else -> ArtSource.NONE
    }
}

private fun isFileInside(fileUri: String, dir: String): Boolean = try {
    val uri = URI(fileUri)
    val path = uri.path
    if (!uri.authority.isNullOrEmpty() || path.isNullOrEmpty()) {
        false
    } else {
        val root = File(dir).canonicalFile
        File(path).canonicalFile.path.startsWith(root.path + File.separator)
    }
} catch (_: URISyntaxException) {
    false
} catch (_: IOException) {
    false
}

/** Resolves artwork [model] (web URL `String`, `Uri` or `ImageBitmap`) to a bitmap; null while loading or on failure. */
@Composable
fun rememberArtBitmap(model: Any?): State<ImageBitmap?> {
    val context = LocalContext.current
    val demoArtDir = remember(context) {
        if (BuildConfig.DEMO_MODE) File(context.cacheDir, "demo-art").path else null
    }
    return produceState<ImageBitmap?>(
        initialValue = when (model) {
            is ImageBitmap -> model
            is String -> ArtLoader.peek(model)
            is Uri -> ArtLoader.peek(model.toString())
            else -> null
        },
        key1 = model,
    ) {
        value = when (model) {
            is ImageBitmap -> model
            is String -> when (artSourceOf(model, demoArtDir)) {
                ArtSource.WEB -> ArtLoader.loadUrl(model.trim())
                ArtSource.LOCAL -> ArtLoader.loadContent(context, Uri.parse(model.trim()))
                ArtSource.NONE -> null
            }
            is Uri -> when (artSourceOf(model.toString(), demoArtDir)) {
                ArtSource.WEB -> ArtLoader.loadUrl(model.toString())
                ArtSource.LOCAL -> ArtLoader.loadContent(context, model)
                ArtSource.NONE -> null
            }
            else -> null
        }
    }
}

/**
 * Draws artwork from a web URL (`String`), a content `Uri` or an in-memory `ImageBitmap`.
 * While it loads, or when it fails, [fallback] is shown.
 */
@Composable
fun ArtImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    fallback: @Composable () -> Unit,
) {
    val image by rememberArtBitmap(model)
    val loaded = image
    if (loaded != null) {
        Image(bitmap = loaded, contentDescription = contentDescription, contentScale = contentScale, modifier = modifier)
    } else {
        fallback()
    }
}
