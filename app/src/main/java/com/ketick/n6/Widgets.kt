package com.ketick.n6

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.hardware.camera2.CameraManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.Settings
import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

val MS: Locale = Locale.forLanguageTag("ms-MY")

/** Lukis widget ikut jenis. */
@Composable
fun WidgetView(c: Cell, onChange: (Cell) -> Unit) {
    val m = Modifier.fillMaxSize()
    when (c.widget) {
        W.BIG_CLOCK -> BigClock(c, m)
        W.SENTENCE -> SentenceClock(m)
        W.GLYPH_TIMER -> GlyphTimerW(c, m, onChange)
        W.AWAY -> AwayW(c, m)
        W.COLLECTOR -> CollectorW(c, m)
        W.DOT_CLOCK -> DotClock(c, m)
        W.ANALOG -> AnalogW(c, m)
        W.WORLD -> WorldW(c, m)
        W.WEATHER -> WeatherW(c, m)
        W.BATTERY -> BatteryW(c, m)
        W.QUICK -> QuickW(c, m)
        W.TORCH -> TorchW(m)
        W.STEPS -> StepsW(m)
        W.SCREEN_TIME -> ScreenTimeW(c, m)
        W.MEDIA -> MediaW(c, m)
        W.PHOTO -> PhotoW(c, m)
        W.COMPASS -> CompassW(m)
        W.COUNTDOWN -> CountdownW(c, m)
        W.CALENDAR -> CalendarW(m)
        null -> Unit
    }
}

// ---------- Utiliti ----------

@Composable
fun rememberNow(stepMs: Long = 1000L): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(stepMs) {
        while (true) {
            now = LocalDateTime.now()
            delay(stepMs - System.currentTimeMillis() % stepMs)
        }
    }
    return now
}

fun is24(ctx: Context) = DateFormat.is24HourFormat(ctx)

fun hhmm(ctx: Context, t: LocalDateTime): String =
    t.format(DateTimeFormatter.ofPattern(if (is24(ctx)) "HH:mm" else "h:mm"))

@Composable
private fun Card(modifier: Modifier, round: Boolean = false, pad: Dp = 14.dp, content: @Composable BoxScope.() -> Unit) {
    val shape = if (round) CircleShape else RoundedCornerShape(26.dp)
    Box(modifier.card(shape).padding(pad), content = content)
}

@Composable
private fun Chip(text: String, filled: Boolean = false, color: Color = T.cardFg) {
    val shape = RoundedCornerShape(50)
    val base = Modifier.clip(shape)
    val m = if (filled) base.background(color, shape) else base.border(1.dp, color, shape)
    Text(
        text,
        m.padding(horizontal = 6.dp, vertical = 0.dp),
        style = capStyle(13.sp, if (filled) (if (color.red + color.green + color.blue > 1.5f) Color.Black else Color.White) else color),
        maxLines = 1,
    )
}

/** Cincin titik ala Glyph. */
@Composable
fun DotRing(modifier: Modifier, count: Int, lit: Float, on: Color, off: Color, dot: Dp = 3.dp) {
    Canvas(modifier) {
        val r = min(size.width, size.height) / 2 - dot.toPx() * 1.5f
        val c = Offset(size.width / 2, size.height / 2)
        val litN = (count * lit.coerceIn(0f, 1f)).toInt()
        for (i in 0 until count) {
            val a = -PI / 2 + 2 * PI * i / count
            drawCircle(
                if (i < litN) on else off,
                radius = dot.toPx(),
                center = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat()),
            )
        }
    }
}

@Composable
fun rememberUriBitmap(uri: String?, max: Int = 900): Bitmap? {
    val ctx = LocalContext.current
    val s by produceState<Bitmap?>(null, uri) {
        value = if (uri.isNullOrEmpty()) null else withContext(Dispatchers.IO) {
            runCatching {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, Uri.parse(uri))) { d, info, _ ->
                    d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val big = maxOf(w, h)
                    if (big > max) d.setTargetSize(w * max / big, h * max / big)
                }
            }.getOrNull()
        }
    }
    return s
}

@Composable
private fun Ask(modifier: Modifier, text: String, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("○", style = dotStyle(22.sp, T.accent))
            Spacer(Modifier.height(6.dp))
            Text(text, style = ts(12.sp, T.cardFg), textAlign = TextAlign.Center)
        }
    }
}

// ================= BARU OS6 =================

/** Jam besar tebal (muka jam baru). */
@Composable
private fun BigClock(c: Cell, m: Modifier) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val h = now.format(DateTimeFormatter.ofPattern(if (is24(ctx)) "HH" else "hh"))
    val mm = now.format(DateTimeFormatter.ofPattern("mm"))
    Card(m) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(now.format(DateTimeFormatter.ofPattern("EEE d, MMM", MS)), style = ts(13.sp, T.cardDim))
            if (c.w >= 4) {
                Text("$h:$mm", style = ts(82.sp, T.cardFg, family = Fonts.pixel).copy(lineHeight = 84.sp))
            } else {
                Text(h, style = ts(58.sp, T.cardFg, family = Fonts.pixel).copy(lineHeight = 56.sp))
                Text(mm, style = ts(58.sp, T.cardFg, family = Fonts.pixel).copy(lineHeight = 56.sp))
            }
        }
    }
}

/** Muka jam "ayat": tarikh, cuaca, acara seterusnya dalam cip. */
@Composable
private fun SentenceClock(m: Modifier) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val wx = Weather.data
    val ev = Agenda.events.firstOrNull { it.begin > System.currentTimeMillis() - 30 * 60_000L }
    Card(m, pad = 16.dp) {
        Column(Modifier.align(Alignment.CenterStart), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(now.format(DateTimeFormatter.ofPattern("EEE", MS)).uppercase(), style = capStyle(15.sp, T.cardFg))
                Chip(now.dayOfMonth.toString(), filled = true)
                Chip(now.format(DateTimeFormatter.ofPattern("MMM", MS)).uppercase())
                Text("✶ " + hhmm(ctx, now), style = capStyle(15.sp, T.cardFg))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (wx != null) {
                    Text("${wx.temp}°C ${wxGlyph(wx.code, wx.isDay)}", style = capStyle(15.sp, T.cardFg))
                    Chip(wxLabel(wx.code, wx.isDay).uppercase(), filled = true)
                } else {
                    Text("--°C", style = capStyle(15.sp, T.cardFg))
                }
                Text("${Power.pct}%", style = capStyle(15.sp, T.cardDim))
            }
            if (ev != null) {
                val mins = (ev.begin - System.currentTimeMillis()) / 60_000L
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("● " + ev.title.uppercase(), style = capStyle(15.sp, T.cardFg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                    Chip("→")
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("BERMULA", style = capStyle(15.sp, T.cardFg))
                    Chip(
                        when {
                            ev.allDay -> "HARI INI"
                            mins <= 0 -> "SEKARANG"
                            mins < 60 -> "${mins}MIN"
                            mins < 24 * 60 -> "${mins / 60}J ${mins % 60}M"
                            else -> "${mins / 1440} HARI"
                        },
                        filled = true, color = T.accent,
                    )
                }
            } else {
                Text("● TIADA ACARA. HARI YANG TENANG.", style = capStyle(15.sp, T.cardDim), maxLines = 1)
            }
        }
    }
}

private val TIMER_PRESETS = listOf(1, 3, 5, 10, 15, 25, 45, 60)

/** Pemasa Glyph: cincin titik berkurang. */
@Composable
private fun GlyphTimerW(c: Cell, m: Modifier, onChange: (Cell) -> Unit) {
    val ctx = LocalContext.current
    val mins = c.data.toIntOrNull() ?: 5
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(GlyphTimer.endAt) {
        while (GlyphTimer.endAt > 0) {
            now = System.currentTimeMillis()
            if (now >= GlyphTimer.endAt) {
                GlyphTimer.endAt = 0
                break
            }
            delay(250)
        }
    }
    val running = GlyphTimer.endAt > now
    val left = if (running) GlyphTimer.endAt - now else mins * 60_000L
    val frac = if (running && GlyphTimer.total > 0) left.toFloat() / GlyphTimer.total else 1f
    Card(m, round = true, pad = 6.dp) {
        DotRing(Modifier.fillMaxSize(), 40, frac, if (running) T.accent else T.cardFg, T.cardFg.copy(alpha = 0.15f), 2.6.dp)
        Column(
            Modifier.align(Alignment.Center).clip(CircleShape).clickable {
                if (running) {
                    GlyphTimer.endAt = 0
                    Apps.start(ctx, Intent(AlarmClock.ACTION_DISMISS_TIMER))
                } else {
                    GlyphTimer.total = mins * 60_000L
                    GlyphTimer.endAt = System.currentTimeMillis() + GlyphTimer.total
                    // Pemasa sistem senyap supaya loceng tetap berbunyi walau launcher ditutup.
                    Apps.start(
                        ctx,
                        Intent(AlarmClock.ACTION_SET_TIMER)
                            .putExtra(AlarmClock.EXTRA_LENGTH, mins * 60)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, "Pemasa Glyph")
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, true),
                    )
                }
            }.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val s = left / 1000
            Text("%02d:%02d".format(s / 60, s % 60), style = dotStyle(26.sp))
            Text(if (running) "KETUK: HENTI" else "KETUK: MULA", style = capStyle(8.sp))
        }
        if (!running) {
            Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("−", style = ts(18.sp, T.cardFg), modifier = Modifier.clickable {
                    val i = TIMER_PRESETS.indexOfFirst { it >= mins }.coerceAtLeast(0)
                    onChange(c.copy(data = TIMER_PRESETS[(i - 1).coerceAtLeast(0)].toString()))
                })
                Text("+", style = ts(18.sp, T.cardFg), modifier = Modifier.clickable {
                    val i = TIMER_PRESETS.indexOfLast { it <= mins }.coerceAtLeast(0)
                    onChange(c.copy(data = TIMER_PRESETS[(i + 1).coerceAtMost(TIMER_PRESETS.lastIndex)].toString()))
                })
            }
        }
    }
}

/** Masa Jauh: berapa lama skrin mati hari ini. */
@Composable
private fun AwayW(c: Cell, m: Modifier) {
    val ctx = LocalContext.current
    if (!Usage.granted) {
        Ask(m, "Masa Jauh perlukan\nAkses penggunaan") { Apps.openUsageSettings(ctx) }
        return
    }
    val nowH = LocalDateTime.now().hour
    Card(m, pad = 16.dp) {
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("JAUH HARI INI", style = capStyle(), modifier = Modifier.weight(1f))
                Box(Modifier.size(7.dp).clip(CircleShape).background(T.accent))
            }
            Text(hm(Usage.awayMs), style = ts(if (c.w >= 4) 34.sp else 28.sp, T.cardFg, FontWeight.Light))
            if (c.w >= 4) {
                Text("Paling lama: ${hm(Usage.longestAwayMs)}  ·  Skrin: ${hm(Usage.screenMs)}", style = ts(11.sp, T.cardDim))
            }
            Spacer(Modifier.weight(1f))
            Canvas(Modifier.fillMaxWidth().height(if (c.w >= 4) 34.dp else 26.dp)) {
                val n = 24
                val gap = 3.dp.toPx()
                val bw = (size.width - gap * (n - 1)) / n
                Usage.awayByHour.forEachIndexed { i, v ->
                    val f = (v / 60f).coerceIn(0f, 1f)
                    val x = i * (bw + gap)
                    val col = if (i > nowH) T.cardFg.copy(alpha = 0.08f) else if (i == nowH) T.accent else T.cardFg.copy(alpha = 0.25f + 0.6f * f)
                    val h = size.height * (0.12f + 0.88f * f)
                    drawRoundRect(col, Offset(x, size.height - h), androidx.compose.ui.geometry.Size(bw, h), androidx.compose.ui.geometry.CornerRadius(bw / 2))
                }
            }
        }
    }
}

/** Pengumpul: koleksi foto bertukar sendiri. */
@Composable
private fun CollectorW(c: Cell, m: Modifier) {
    val uris = c.data.split("\n").filter { it.isNotBlank() }
    if (uris.isEmpty()) {
        Ask(m, "Pengumpul\nKetuk untuk tambah foto") { Req.pickImages(c.id, true) }
        return
    }
    var idx by remember { mutableIntStateOf(0) }
    LaunchedEffect(uris.size) {
        while (true) {
            delay(7000)
            idx = (idx + 1) % uris.size
        }
    }
    val shape = RoundedCornerShape(26.dp)
    Box(m.clip(shape).border(1.dp, T.cardEdge, shape).clickable { idx = (idx + 1) % uris.size }) {
        Crossfade(idx % uris.size, label = "col") { i ->
            val b = rememberUriBitmap(uris[i])
            if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(T.card))
        }
        Row(Modifier.align(Alignment.BottomStart).padding(10.dp)) {
            Text(
                "${idx % uris.size + 1}/${uris.size}",
                Modifier.clip(RoundedCornerShape(50)).background(Color.Black.copy(alpha = 0.45f)).padding(horizontal = 8.dp, vertical = 2.dp),
                style = capStyle(10.sp, Color.White),
            )
        }
    }
}

// ================= DARI NOTHING OS SEBELUM =================

@Composable
private fun DotClock(c: Cell, m: Modifier) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val h = now.format(DateTimeFormatter.ofPattern(if (is24(ctx)) "HH" else "hh"))
    val mm = now.format(DateTimeFormatter.ofPattern("mm"))
    Card(m) {
        Box(Modifier.align(Alignment.TopEnd).size(8.dp).clip(CircleShape).background(NRed))
        if (c.w >= 4) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$h:$mm", style = dotStyle(74.sp))
                Text(now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", MS)).uppercase(), style = capStyle())
            }
        } else {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(h, style = dotStyle(54.sp))
                Text(mm, style = dotStyle(54.sp))
            }
        }
    }
}

@Composable
private fun AnalogFace(modifier: Modifier, t: ZonedDateTime, small: Boolean) {
    val fg = T.cardFg
    val red = NRed
    Canvas(modifier) {
        val r = min(size.width, size.height) / 2
        val c = Offset(size.width / 2, size.height / 2)
        if (!small) {
            for (i in 0 until 12) {
                val a = 2 * PI * i / 12 - PI / 2
                drawCircle(fg.copy(alpha = 0.35f), r * 0.025f, Offset(c.x + r * 0.84f * cos(a).toFloat(), c.y + r * 0.84f * sin(a).toFloat()))
            }
        }
        val hA = ((t.hour % 12) + t.minute / 60f) / 12f * 360f
        val mA = (t.minute + t.second / 60f) / 60f * 360f
        val sA = t.second / 60f * 360f
        rotate(hA, c) { drawLine(fg, c, Offset(c.x, c.y - r * 0.45f), r * 0.11f, StrokeCap.Round) }
        rotate(mA, c) { drawLine(fg.copy(alpha = 0.85f), c, Offset(c.x, c.y - r * 0.7f), r * 0.07f, StrokeCap.Round) }
        rotate(sA, c) { drawCircle(red, r * 0.06f, Offset(c.x, c.y - r * 0.82f)) }
        drawCircle(fg, r * 0.06f, c)
    }
}

@Composable
private fun AnalogW(c: Cell, m: Modifier) {
    val now = rememberNow()
    Card(m, round = true, pad = if (c.w == 1) 6.dp else 12.dp) {
        AnalogFace(Modifier.fillMaxSize(), now.atZone(ZoneId.systemDefault()), c.w == 1)
    }
}

val ZONES = listOf(
    "Europe/London" to "London", "Asia/Tokyo" to "Tokyo", "America/New_York" to "New York",
    "Asia/Dubai" to "Dubai", "Asia/Jakarta" to "Jakarta", "Australia/Sydney" to "Sydney",
    "Europe/Paris" to "Paris", "Asia/Riyadh" to "Makkah", "Asia/Seoul" to "Seoul", "America/Los_Angeles" to "L.A.",
)

@Composable
private fun WorldW(c: Cell, m: Modifier) {
    val ctx = LocalContext.current
    rememberNow()
    val zid = c.data.ifEmpty { ZONES[0].first }
    val name = ZONES.firstOrNull { it.first == zid }?.second ?: zid.substringAfter("/")
    val z = runCatching { ZoneId.of(zid) }.getOrDefault(ZoneId.of("UTC"))
    val there = ZonedDateTime.now(z)
    val here = ZonedDateTime.now()
    val diff = ChronoUnit.HOURS.between(here.toLocalDateTime(), there.toLocalDateTime())
    Card(m) {
        Column(Modifier.fillMaxSize()) {
            Text(name.uppercase(), style = capStyle(11.sp, T.cardFg))
            Text((if (diff >= 0) "+" else "") + "${diff}J", style = capStyle())
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                AnalogFace(Modifier.aspectRatio(1f).fillMaxHeight(), there, false)
            }
            Text(hhmm(ctx, there.toLocalDateTime()), style = ts(13.sp, T.cardFg), modifier = Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

@Composable
private fun WeatherW(c: Cell, m: Modifier) {
    val wx = Weather.data
    Card(m) {
        if (wx == null) {
            Text("Memuat cuaca…", style = ts(12.sp, T.cardDim), modifier = Modifier.align(Alignment.Center))
            return@Card
        }
        Column(Modifier.fillMaxSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Store.place.substringBefore(",").uppercase(), style = capStyle(), modifier = Modifier.weight(1f), maxLines = 1)
                Text(wxGlyph(wx.code, wx.isDay), style = ts(18.sp, T.cardFg))
            }
            Text("${wx.temp}°", style = dotStyle(if (c.w >= 4) 52.sp else 48.sp))
            Text(wxLabel(wx.code, wx.isDay), style = ts(12.sp, T.cardFg), maxLines = 1)
            Text("T ${wx.max}°  R ${wx.min}°", style = ts(11.sp, T.cardDim))
            if (c.w >= 4) {
                Spacer(Modifier.weight(1f))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    wx.hourly.forEach { h ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(h.time, style = capStyle(9.sp))
                            Text(wxGlyph(h.code), style = ts(14.sp, T.cardFg))
                            Text("${h.temp}°", style = ts(12.sp, T.cardFg))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BatteryW(c: Cell, m: Modifier) {
    val pct = Power.pct
    val low = pct <= 20 && !Power.charging
    Card(m, round = true, pad = 6.dp) {
        DotRing(Modifier.fillMaxSize(), if (c.w == 1) 24 else 36, pct / 100f, if (low) NRed else T.cardFg, T.cardFg.copy(alpha = 0.15f), if (c.w == 1) 1.8.dp else 2.8.dp)
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$pct", style = dotStyle(if (c.w == 1) 20.sp else 40.sp, if (low) NRed else T.cardFg))
            if (c.w > 1) Text(if (Power.charging) "MENGECAS ϟ" else "BATERI %", style = capStyle(9.sp))
        }
    }
}

object Torch {
    var on by mutableStateOf(false)
    private var registered = false

    fun init(ctx: Context) {
        if (registered) return
        registered = true
        val cm = ctx.getSystemService(CameraManager::class.java)
        cm.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                on = enabled
            }
        }, null)
    }

    fun toggle(ctx: Context) {
        runCatching {
            val cm = ctx.getSystemService(CameraManager::class.java)
            val id = cm.cameraIdList.firstOrNull {
                cm.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return
            cm.setTorchMode(id, !on)
        }
    }
}

@Composable
private fun Toggle(label: String, glyph: String, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.size(48.dp).clip(CircleShape)
                .background(if (on) T.cardFg else T.cardFg.copy(alpha = 0.1f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { Text(glyph, style = ts(18.sp, if (on) (if (T.cardFg == Color.White) Color.Black else Color.White) else T.cardFg)) }
        Spacer(Modifier.height(3.dp))
        Text(label, style = capStyle(8.sp))
    }
}

@Composable
private fun QuickW(c: Cell, m: Modifier) {
    val ctx = LocalContext.current
    val nm = ctx.getSystemService(android.app.NotificationManager::class.java)
    var dnd by remember { mutableStateOf(nm.currentInterruptionFilter > android.app.NotificationManager.INTERRUPTION_FILTER_ALL) }
    Card(m, pad = 10.dp) {
        val items: List<@Composable (Modifier) -> Unit> = listOf(
            { md -> Toggle("INTERNET", "◠", false, md) { Apps.start(ctx, Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) } },
            { md -> Toggle("BLUETOOTH", "ᛒ", false, md) { Apps.start(ctx, Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) } },
            { md -> Toggle("SULUH", "◉", Torch.on, md) { Torch.toggle(ctx) } },
            { md ->
                Toggle("SENYAP", "☾", dnd, md) {
                    if (nm.isNotificationPolicyAccessGranted) {
                        val next = !dnd
                        nm.setInterruptionFilter(
                            if (next) android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY else android.app.NotificationManager.INTERRUPTION_FILTER_ALL,
                        )
                        dnd = next
                    } else {
                        Apps.start(ctx, Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    }
                }
            },
        )
        if (c.h == 1) {
            Row(Modifier.align(Alignment.Center).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                items.forEach { it(Modifier) }
            }
        } else {
            Column(Modifier.align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { items[0](Modifier); items[1](Modifier) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) { items[2](Modifier); items[3](Modifier) }
            }
        }
    }
}

@Composable
private fun TorchW(m: Modifier) {
    val ctx = LocalContext.current
    Box(
        m.clip(CircleShape)
            .background(if (Torch.on) T.cardFg else T.card)
            .border(1.dp, T.cardEdge, CircleShape)
            .clickable { Torch.toggle(ctx) },
        contentAlignment = Alignment.Center,
    ) { Text("◉", style = ts(22.sp, if (Torch.on) T.accent else T.cardFg)) }
}

@Composable
private fun StepsW(m: Modifier) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { Steps.start(ctx) }
    if (!Steps.available) {
        Ask(m, "Pedometer perlukan\nizin aktiviti") { Req.permission(android.Manifest.permission.ACTIVITY_RECOGNITION) }
        return
    }
    val goal = 8000
    Card(m, round = true, pad = 6.dp) {
        DotRing(Modifier.fillMaxSize(), 36, Steps.today / goal.toFloat(), T.accent, T.cardFg.copy(alpha = 0.15f), 2.8.dp)
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("LANGKAH", style = capStyle(9.sp))
            Text("${Steps.today}", style = dotStyle(30.sp))
            Text("/ $goal", style = capStyle(9.sp))
        }
    }
}

@Composable
private fun ScreenTimeW(c: Cell, m: Modifier) {
    val ctx = LocalContext.current
    if (!Usage.granted) {
        Ask(m, "Masa Skrin perlukan\nAkses penggunaan") { Apps.openUsageSettings(ctx) }
        return
    }
    val pm = ctx.packageManager
    Card(m) {
        Column(Modifier.fillMaxSize()) {
            Text("MASA SKRIN", style = capStyle())
            Text(hm(Usage.screenMs), style = dotStyle(34.sp))
            Spacer(Modifier.weight(1f))
            val maxV = (Usage.top.firstOrNull()?.second ?: 1L).coerceAtLeast(1L)
            Usage.top.take(if (c.w >= 4) 3 else 2).forEach { (pkg, ms) ->
                val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(label, style = ts(11.sp, T.cardFg), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(if (c.w >= 4) 90.dp else 60.dp))
                    Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(T.cardFg.copy(alpha = 0.1f))) {
                        Box(Modifier.fillMaxHeight().fillMaxWidth(ms.toFloat() / maxV).background(T.cardFg))
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(hm(ms), style = capStyle(9.sp))
                }
                Spacer(Modifier.height(3.dp))
            }
        }
    }
}

@Composable
private fun MediaW(c: Cell, m: Modifier) {
    val ctx = LocalContext.current
    if (!Media.connected) {
        Ask(m, "Media perlukan\nAkses pemberitahuan") { Apps.openListenerSettings(ctx) }
        return
    }
    val shape = RoundedCornerShape(26.dp)
    Box(m.clip(shape).background(T.card).border(1.dp, T.cardEdge, shape)) {
        val art = Media.art
        if (art != null) {
            Image(art.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f)))))
        }
        val fg = if (art != null) Color.White else T.cardFg
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            Text(if (Media.playing) "SEDANG DIMAINKAN" else "MEDIA", style = capStyle(10.sp, fg.copy(alpha = 0.7f)))
            Spacer(Modifier.weight(1f))
            Text(Media.title.ifEmpty { "Tiada muzik" }, style = ts(15.sp, fg, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (Media.artist.isNotEmpty()) Text(Media.artist, style = ts(12.sp, fg.copy(alpha = 0.7f)), maxLines = 1)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = if (c.w >= 4) Arrangement.spacedBy(22.dp) else Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("⏮", style = ts(20.sp, fg), modifier = Modifier.clickable { Media.prev() })
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(fg).clickable { Media.toggle() },
                    contentAlignment = Alignment.Center,
                ) { Text(if (Media.playing) "❚❚" else "▶", style = ts(13.sp, if (fg == Color.White) Color.Black else Color.White)) }
                Text("⏭", style = ts(20.sp, fg), modifier = Modifier.clickable { Media.next() })
            }
        }
    }
}

@Composable
private fun PhotoW(c: Cell, m: Modifier) {
    if (c.data.isBlank()) {
        Ask(m, "Foto\nKetuk untuk pilih") { Req.pickImages(c.id, false) }
        return
    }
    val b = rememberUriBitmap(c.data, 1200)
    val shape = RoundedCornerShape(26.dp)
    Box(m.clip(shape).border(1.dp, T.cardEdge, shape).background(T.card)) {
        if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

@Composable
private fun CompassW(m: Modifier) {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        Compass.attach(ctx)
        onDispose { Compass.detach(ctx) }
    }
    val az = Compass.azimuth
    val fg = T.cardFg
    Card(m, round = true, pad = 10.dp) {
        Canvas(Modifier.fillMaxSize().rotate(-az)) {
            val r = min(size.width, size.height) / 2
            val c = Offset(size.width / 2, size.height / 2)
            for (i in 0 until 60) {
                val a = 2 * PI * i / 60 - PI / 2
                val long = i % 15 == 0
                val r1 = r * (if (long) 0.78f else 0.86f)
                drawLine(
                    if (i == 0) NRed else fg.copy(alpha = if (long) 0.9f else 0.3f),
                    Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
                    Offset(c.x + r * 0.95f * cos(a).toFloat(), c.y + r * 0.95f * sin(a).toFloat()),
                    strokeWidth = if (long) 3f else 1.5f,
                )
            }
            drawCircle(NRed, r * 0.07f, Offset(c.x, c.y - r * 0.6f))
            drawCircle(fg.copy(alpha = 0.3f), r * 0.45f, c, style = Stroke(1.5f))
        }
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${az.toInt()}°", style = dotStyle(22.sp))
            Text(dir8(az), style = capStyle(9.sp))
        }
    }
}

private fun dir8(a: Float): String = listOf("U", "TL", "T", "TG", "S", "BD", "B", "BL")[(((a + 22.5f) % 360) / 45f).toInt().coerceIn(0, 7)]

@Composable
private fun CountdownW(c: Cell, m: Modifier) {
    val parts = c.data.split("|")
    val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull()
    val label = parts.getOrNull(1)?.ifBlank { null } ?: "HARI BESAR"
    if (date == null) {
        Ask(m, "Kira Detik\nKetuk untuk tetapkan tarikh") { Req.pickDate(c.id) }
        return
    }
    val days = ChronoUnit.DAYS.between(LocalDate.now(), date)
    Card(m.clickable { Req.pickDate(c.id) }) {
        Column(Modifier.fillMaxSize()) {
            Text(label.uppercase(), style = capStyle(10.sp, T.cardFg), maxLines = 1)
            Text(date.format(DateTimeFormatter.ofPattern("d MMM yyyy", MS)), style = capStyle(9.sp))
            Spacer(Modifier.weight(1f))
            Text(if (days >= 0) "$days" else "${-days}", style = dotStyle(52.sp, if (days in 0..3) T.accent else T.cardFg))
            Text(if (days >= 0) "HARI LAGI" else "HARI LALU", style = capStyle(9.sp))
        }
    }
}

@Composable
private fun CalendarW(m: Modifier) {
    val ctx = LocalContext.current
    if (ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
        Ask(m, "Kalendar perlukan izin") { Req.permission(android.Manifest.permission.READ_CALENDAR) }
        return
    }
    val now = rememberNow(60_000L)
    Card(m) {
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(72.dp)) {
                Text(now.format(DateTimeFormatter.ofPattern("EEE", MS)).uppercase(), style = capStyle(11.sp, T.accent))
                Text("${now.dayOfMonth}", style = dotStyle(46.sp))
                Text(now.format(DateTimeFormatter.ofPattern("MMMM", MS)).uppercase(), style = capStyle(9.sp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (Agenda.events.isEmpty()) Text("Tiada acara 3 hari ni.", style = ts(12.sp, T.cardDim))
                Agenda.events.take(3).forEach { e ->
                    val t = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(e.begin), ZoneId.systemDefault())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(3.dp).height(26.dp).clip(RoundedCornerShape(2.dp)).background(T.accent))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(e.title, style = ts(12.sp, T.cardFg, FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                if (e.allDay) "Sepanjang hari" else t.format(DateTimeFormatter.ofPattern("EEE, HH:mm", MS)),
                                style = ts(10.sp, T.cardDim),
                            )
                        }
                    }
                }
            }
        }
    }
}
