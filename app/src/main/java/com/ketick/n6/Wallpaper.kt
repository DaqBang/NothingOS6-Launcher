package com.ketick.n6

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Latar home ikut sumber wallpaper. SYSTEM = lutsinar (wallpaper sistem di belakang). */
@Composable
fun Wallpaper(dim: Float = 0f) {
    when (Store.wall) {
        WallSource.SYSTEM -> Unit
        WallSource.BLACK -> Box(Modifier.fillMaxSize().background(Color.Black))
        WallSource.CUSTOM -> {
            val b = Pal.customWall
            if (b != null) {
                Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            } else {
                LiveGradient()
            }
        }
        WallSource.GRADIENT -> LiveGradient()
    }
    if (dim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = dim)))
}

/** Gradien bertompok yang mengalir perlahan (gaya OS6). */
@Composable
fun LiveGradient() {
    val cols = GRADIENTS[Store.gradient.coerceIn(0, GRADIENTS.lastIndex)].second
    val tr = rememberInfiniteTransition(label = "wall")
    val t by tr.animateFloat(
        0f, (2 * Math.PI).toFloat(),
        infiniteRepeatable(tween(36_000, easing = LinearEasing), RepeatMode.Restart),
        label = "t",
    )
    Canvas(Modifier.fillMaxSize()) {
        drawRect(cols[3])
        val r = max(size.width, size.height) * 0.75f
        val pts = listOf(
            Offset(0.2f + 0.12f * cos(t), 0.18f + 0.08f * sin(t * 2)),
            Offset(0.85f + 0.1f * sin(t), 0.45f + 0.12f * cos(t)),
            Offset(0.3f + 0.14f * sin(t + 1f), 0.85f + 0.07f * cos(t * 2 + 1f)),
        )
        pts.forEachIndexed { i, p ->
            val c = Offset(p.x * size.width, p.y * size.height)
            drawCircle(
                Brush.radialGradient(listOf(cols[i], cols[i].copy(alpha = 0f)), c, r),
                radius = r,
                center = c,
            )
        }
    }
}
