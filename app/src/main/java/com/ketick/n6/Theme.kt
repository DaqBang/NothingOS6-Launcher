package com.ketick.n6

import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.palette.graphics.Palette
import java.io.File

val NRed = Color(0xFFD71921)

object Fonts {
    val geist = FontFamily(
        Font(R.font.geist_light, FontWeight.Light),
        Font(R.font.geist_regular, FontWeight.Normal),
        Font(R.font.geist_medium, FontWeight.Medium),
        Font(R.font.geist_semibold, FontWeight.SemiBold),
    )
    val mono = FontFamily(
        Font(R.font.geistmono_regular, FontWeight.Normal),
        Font(R.font.geistmono_medium, FontWeight.Medium),
    )

    /** Fon titik (dot-matrix) gaya Nothing. */
    val dot = FontFamily(Font(R.font.geistpixel_circle, FontWeight.Normal))
    val pixel = FontFamily(Font(R.font.geistpixel_square, FontWeight.Normal))

    val ui: FontFamily get() = if (Store.font == UiFont.MONO) mono else geist
}

/** Gradien wallpaper OS6 (pastel). */
val GRADIENTS: List<Pair<String, List<Color>>> = listOf(
    "Aurora" to listOf(Color(0xFFB9C7F2), Color(0xFFBFE3A8), Color(0xFFF2C7D9), Color(0xFFE9E3F5)),
    "Langit" to listOf(Color(0xFF7FA6F5), Color(0xFFE7B8E8), Color(0xFF9EC0FF), Color(0xFFF4D7EE)),
    "Zaitun" to listOf(Color(0xFFB5BF8E), Color(0xFF9FB3C8), Color(0xFFD8D3A6), Color(0xFF8FA0B5)),
    "Senja" to listOf(Color(0xFFE59866), Color(0xFF5E4B56), Color(0xFFF0B27A), Color(0xFF2E2A33)),
    "Malam" to listOf(Color(0xFF14161C), Color(0xFF2A2F45), Color(0xFF3A1E2A), Color(0xFF0A0A0C)),
)

/** Warna sedar-wallpaper. */
object Pal {
    var seed by mutableStateOf(Color(0xFFB9C7F2))
    var wallLight by mutableStateOf(true)
    var sysDark by mutableStateOf(false)
    var customWall by mutableStateOf<Bitmap?>(null)

    fun update(ctx: Context) {
        sysDark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        when (Store.wall) {
            WallSource.GRADIENT -> {
                val g = GRADIENTS[Store.gradient.coerceIn(0, GRADIENTS.lastIndex)].second
                seed = g[0]
                wallLight = g.map { it.luminance() }.average() > 0.42
            }
            WallSource.BLACK -> {
                seed = Color(0xFF222222)
                wallLight = false
            }
            WallSource.SYSTEM -> runCatching {
                val wc = WallpaperManager.getInstance(ctx).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                if (wc != null) {
                    seed = Color(wc.primaryColor.toArgb())
                    wallLight = (wc.colorHints and android.app.WallpaperColors.HINT_SUPPORTS_DARK_TEXT) != 0
                }
            }
            WallSource.CUSTOM -> {
                val b = loadCustom(ctx)
                customWall = b
                if (b != null) {
                    val p = Palette.from(b).maximumColorCount(12).generate()
                    seed = Color(p.getDominantColor(0xFFB9C7F2.toInt()))
                    val small = Bitmap.createScaledBitmap(b, 24, 24, true)
                    var sum = 0.0
                    for (x in 0 until 24) for (y in 0 until 24) sum += Color(small.getPixel(x, y)).luminance()
                    wallLight = sum / 576 > 0.5
                }
            }
        }
    }

    fun customFile(ctx: Context) = File(ctx.filesDir, "wall.jpg")

    fun loadCustom(ctx: Context): Bitmap? = runCatching {
        val f = customFile(ctx)
        if (!f.exists()) null else ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { d, _, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }.getOrNull()

    fun saveCustom(ctx: Context, uri: Uri): Boolean = runCatching {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        val bmp = ImageDecoder.decodeBitmap(src) { d, info, _ ->
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            if (w > 1440) d.setTargetSize(1440, info.size.height * 1440 / w)
        }
        customFile(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        true
    }.getOrDefault(false)
}

/** Token warna semasa. */
object T {
    /** Mod gelap untuk laci & tetapan. */
    val dark: Boolean
        get() = when (Store.look) {
            Look.AUTO -> Pal.sysDark
            Look.DARK -> true
            Look.LIGHT -> false
        }

    /** Teks di atas wallpaper. */
    val onWall: Color get() = if (Pal.wallLight) Color(0xFF101010) else Color.White
    val onWallDim: Color get() = onWall.copy(alpha = 0.6f)

    val bg: Color get() = if (dark) Color(0xFF000000) else Color(0xFFF4F4F4)
    val fg: Color get() = if (dark) Color.White else Color(0xFF111111)
    val dim: Color get() = fg.copy(alpha = 0.55f)
    val line: Color get() = fg.copy(alpha = 0.12f)
    val surface: Color get() = if (dark) Color(0xFF141414) else Color.White

    /** Widget: lutsinar (sedar wallpaper) atau padat. */
    val card: Color
        get() = if (Store.transparent) {
            val base = if (Pal.wallLight) Color.White else Color.Black
            val tint = if (Store.autoColour) lerp(base, Pal.seed, 0.14f) else base
            tint.copy(alpha = if (Pal.wallLight) 0.42f else 0.34f)
        } else {
            if (dark) Color(0xFF111111) else Color(0xFFF7F7F7)
        }
    val cardFg: Color get() = if (Store.transparent) onWall else fg
    val cardDim: Color get() = cardFg.copy(alpha = 0.55f)
    val cardEdge: Color get() = if (Store.transparent) Color.White.copy(alpha = if (Pal.wallLight) 0.55f else 0.14f) else line

    /** Aksen: merah Nothing, atau warna wallpaper (digelapkan/dicerahkan supaya jelas). */
    val accent: Color
        get() = if (Store.autoColour && Store.wall != WallSource.BLACK) {
            val s = Pal.seed
            if (s.luminance() > 0.5f) lerp(s, Color.Black, 0.45f) else lerp(s, Color.White, 0.25f)
        } else {
            NRed
        }
}

fun ts(
    size: TextUnit,
    color: Color = T.fg,
    weight: FontWeight = FontWeight.Normal,
    family: FontFamily = Fonts.ui,
    spacing: TextUnit = 0.sp,
): TextStyle = TextStyle(
    fontFamily = family,
    fontSize = size,
    color = color,
    fontWeight = weight,
    letterSpacing = spacing,
)

fun dotStyle(size: TextUnit, color: Color = T.cardFg) = TextStyle(
    fontFamily = Fonts.dot,
    fontSize = size,
    color = color,
    lineHeight = size,
)

/** Label huruf besar mono kecil gaya Nothing. */
fun capStyle(size: TextUnit = 10.sp, color: Color = T.cardDim) = TextStyle(
    fontFamily = Fonts.mono,
    fontSize = size,
    color = color,
    letterSpacing = 1.2.sp,
)

fun Modifier.card(shape: Shape = RoundedCornerShape(26.dp), edge: Dp = 1.dp): Modifier =
    this.clip(shape).background(T.card, shape).border(edge, T.cardEdge, shape)
