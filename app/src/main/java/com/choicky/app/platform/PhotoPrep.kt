package com.choicky.app.platform

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.choicky.core.social.SocialLimits
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Turns a picked image into what the server takes: upright, long edge at most
 * [SocialLimits.PHOTO_EDGE_MAX], JPEG. Re-encoding also drops every EXIF tag,
 * including any GPS position the camera wrote, before the photo leaves the phone.
 */
object PhotoPrep {
    sealed interface Result {
        class Ok(val jpeg: ByteArray) : Result
        data object TooSmall : Result
        data object Unreadable : Result
    }

    fun prepare(resolver: ContentResolver, uri: Uri): Result {
        val bitmap = runCatching { decode(resolver, uri) }.getOrNull() ?: return Result.Unreadable
        if (min(bitmap.width, bitmap.height) < SocialLimits.PHOTO_EDGE_MIN) return Result.TooSmall
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 86, out)
        bitmap.recycle()
        return Result.Ok(out.toByteArray())
    }

    private fun decode(resolver: ContentResolver, uri: Uri): Bitmap? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder applies the EXIF rotation itself and reads HEIC.
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = min(1f, SocialLimits.PHOTO_EDGE_MAX.toFloat() / max(w, h))
                if (scale < 1f) decoder.setTargetSize((w * scale).roundToInt(), (h * scale).roundToInt())
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            decodeLegacy(resolver, uri)
        }

    /** Android 8 and 8.1: BitmapFactory, with the EXIF rotation applied by hand. */
    private fun decodeLegacy(resolver: ContentResolver, uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } ?: return null
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= SocialLimits.PHOTO_EDGE_MAX) sample *= 2
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val degrees = resolver.openInputStream(uri)?.use { stream ->
            when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
        val scale = min(1f, SocialLimits.PHOTO_EDGE_MAX.toFloat() / max(raw.width, raw.height))
        if (degrees == 0f && scale == 1f) return raw
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(degrees)
        }
        return Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true).also { if (it !== raw) raw.recycle() }
    }
}
