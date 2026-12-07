package com.choicky.app.platform

import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.choicky.app.ui.components.PhotoSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Photos for the UI: decoded bitmaps in memory, the server's JPEGs on disk.
 * A photo id never changes its bytes, so nothing here ever goes stale; the
 * disk copy is only trimmed for space.
 */
class AndroidPhotos(private val dir: File, private val fetch: (String) -> ByteArray) : PhotoSource {
    private val memory = object : LruCache<String, ImageBitmap>(memoryBudget()) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.width * value.height * 4
    }
    /** One download per photo at a time, however many places ask for it. */
    private val locks = ConcurrentHashMap<String, Mutex>()

    override fun cached(id: String, widthPx: Int): ImageBitmap? = memory.get(key(id, widthPx))

    override suspend fun load(id: String, widthPx: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = key(id, widthPx)
        memory.get(key) ?: run {
            val bytes = bytes(id) ?: return@withContext null
            decode(bytes, widthPx)?.also { memory.put(key, it) }
        }
    }

    private suspend fun bytes(id: String): ByteArray? = locks.computeIfAbsent(id) { Mutex() }.withLock {
        val file = File(dir, safe(id))
        if (file.isFile) {
            runCatching { file.readBytes() }.getOrNull()?.let { return@withLock it }
        }
        val fetched = runCatching { fetch(id) }.getOrNull() ?: return@withLock null
        runCatching {
            dir.mkdirs()
            val tmp = File(dir, safe(id) + ".part")
            tmp.writeBytes(fetched)
            tmp.renameTo(file)
        }
        fetched
    }

    /** Decodes at the smallest power-of-two scale that is still at least [widthPx] wide. */
    private fun decode(bytes: ByteArray, widthPx: Int): ImageBitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= widthPx) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    /** Keeps the disk copy under [maxBytes], oldest first. Call it off the main thread. */
    fun trim(maxBytes: Long = 160L * 1024 * 1024) {
        val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.lastModified() } ?: return
        var total = files.sumOf { it.length() }
        for (f in files) {
            if (total <= maxBytes) break
            total -= f.length()
            f.delete()
        }
    }

    private fun key(id: String, widthPx: Int) = "$id@$widthPx"

    private fun safe(id: String) = id.filter { it.isLetterOrDigit() || it == '-' || it == '_' }.ifEmpty { "_" }

    private companion object {
        fun memoryBudget(): Int = (Runtime.getRuntime().maxMemory() / 6).coerceAtMost(96L * 1024 * 1024).toInt()
    }
}
