package com.choicky.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.choicky.app.ui.theme.Palette
import com.choicky.app.ui.theme.Ty

/**
 * Where photos come from. Photo ids never change their bytes, so a loader
 * may cache forever. [widthPx] lets it decode no bigger than it is shown.
 */
interface PhotoSource {
    /** A photo already in memory, so cards that re-enter composition never flash. */
    fun cached(id: String, widthPx: Int): ImageBitmap?
    suspend fun load(id: String, widthPx: Int): ImageBitmap?
}

object NoPhotos : PhotoSource {
    override fun cached(id: String, widthPx: Int): ImageBitmap? = null
    override suspend fun load(id: String, widthPx: Int): ImageBitmap? = null
}

val LocalPhotos = staticCompositionLocalOf<PhotoSource> { NoPhotos }

/** Buckets so a photo decoded for one size serves nearby sizes too. */
private fun bucket(px: Int): Int = when {
    px <= 160 -> 160
    px <= 400 -> 400
    px <= 800 -> 800
    else -> 1440
}

/** A remote photo, cropped to fill, fading in once loaded over a quiet placeholder. */
@Composable
fun Photo(id: String?, modifier: Modifier = Modifier, description: String? = null) {
    val source = LocalPhotos.current
    BoxWithConstraints(modifier.background(Palette.Surface2)) {
        if (id == null) return@BoxWithConstraints
        val px = bucket(with(LocalDensity.current) { maxWidth.roundToPx() }.coerceAtLeast(1))
        var image by remember(id, px) { mutableStateOf(source.cached(id, px)) }
        val wasCached = remember(id, px) { image != null }
        LaunchedEffect(id, px) {
            if (image == null) image = source.load(id, px)
        }
        val alpha by animateFloatAsState(if (image != null) 1f else 0f, if (wasCached) tween(0) else tween(220), label = "photo")
        image?.let {
            Image(it, description, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha }, contentScale = ContentScale.Crop)
        }
    }
}

/** A round face, or an initial when there's no photo. */
@Composable
fun Avatar(photo: String?, name: String, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    Box(modifier.size(size).clip(CircleShape).background(Palette.Surface2), contentAlignment = Alignment.Center) {
        if (photo != null) {
            Photo(photo, Modifier.fillMaxSize())
        } else {
            Text(name.take(1).uppercase(), style = Ty.headline.copy(fontWeight = FontWeight.SemiBold), color = Palette.Label2)
        }
    }
}

/** Warms the cache for photos about to be shown, such as the next cards in the deck. */
@Composable
fun Prefetch(ids: List<String>, widthPx: Int) {
    val source = LocalPhotos.current
    val px = bucket(widthPx)
    LaunchedEffect(ids, px) {
        ids.forEach { if (source.cached(it, px) == null) source.load(it, px) }
    }
}
