package com.ketick.n6

import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

fun navEnabled(ctx: Context): Boolean {
    if (NavService.instance != null) return true
    val s = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    return s.contains(ComponentName(ctx, NavService::class.java).flattenToString())
}

@Composable
fun SettingsScreen(onClose: () -> Unit, onRefresh: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) { tick++ }
    fun changed() {
        Store.save()
        Pal.update(ctx)
        onRefresh()
    }

    Column(Modifier.fillMaxSize().background(T.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Tetapan", style = ts(26.sp, T.fg), modifier = Modifier.weight(1f))
            Text("✕", style = ts(20.sp, T.fg), modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {

            Section("RUPA")
            Group {
                Choice("Mod laci & tetapan", Look.entries, Store.look, { it.label }) { Store.look = it; changed() }
                Choice("Wallpaper", WallSource.entries, Store.wall, { it.label }) {
                    if (it == WallSource.CUSTOM) Req.pickWallpaper() else {
                        Store.wall = it
                        changed()
                    }
                }
                if (Store.wall == WallSource.GRADIENT) {
                    Label("Gradien")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GRADIENTS.forEachIndexed { i, (n, cols) ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    Modifier.size(54.dp).clip(CircleShape).background(Brush.linearGradient(cols))
                                        .border(if (Store.gradient == i) 2.dp else 0.dp, if (Store.gradient == i) NRed else Color.Transparent, CircleShape)
                                        .clickable { Store.gradient = i; changed() },
                                )
                                Text(n, style = ts(11.sp, T.dim))
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (Store.wall == WallSource.CUSTOM) Btn("Tukar gambar") { Req.pickWallpaper() }
                Toggle("Warna sedar-wallpaper", "Aksen & widget ambil warna dari wallpaper", Store.autoColour) { Store.autoColour = it; changed() }
                Toggle("Widget lutsinar", "Kaca nipis atas wallpaper", Store.transparent) { Store.transparent = it; changed() }
                Choice("Fon sistem", UiFont.entries, Store.font, { it.label }) { Store.font = it; changed() }
            }

            Section("HOME")
            Group {
                Choice("Gaya ikon", IconStyle.entries, Store.iconStyle, { it.label }) {
                    Store.iconStyle = it
                    Icons.clear()
                    changed()
                }
                Choice("Kolum", listOf(3, 4, 5), Store.cols, { "$it" }) { Store.cols = it; changed() }
                Choice("Baris", listOf(5, 6, 7), Store.rows, { "$it" }) { Store.rows = it; changed() }
                Toggle("Label app", null, Store.labels) { Store.labels = it; changed() }
                Toggle("Leret bawah = pemberitahuan", null, Store.pullNotif) { Store.pullNotif = it; changed() }
                Toggle("Ketuk dua kali = kunci skrin", "Perlu Gestur NothingOS6 dihidupkan", Store.doubleTapLock) { Store.doubleTapLock = it; changed() }
                Toggle("Getaran", null, Store.haptics) { Store.haptics = it; changed() }
                Text("Tekan lama ruang kosong untuk edit home. Dalam mod edit: ketuk untuk pilih banyak item, seret untuk alih.", style = ts(12.sp, T.dim), modifier = Modifier.padding(vertical = 8.dp))
            }

            Section("GESTUR NAVIGASI")
            Group {
                val on = remember(tick) { navEnabled(ctx) }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                    Box(Modifier.size(8.dp).clip(CircleShape).background(if (on) Color(0xFF30D158) else NRed))
                    Spacer(Modifier.width(8.dp))
                    Text(if (on) "Aktif" else "Belum aktif", style = ts(15.sp, T.fg), modifier = Modifier.weight(1f))
                    Btn(if (on) "Accessibility" else "Hidupkan") { Apps.openAccessibility(ctx) }
                }
                Text(
                    "Accessibility > App dipasang > NothingOS6 Gestur > Hidupkan.\n" +
                        "• Leret dari tepi kiri/kanan = Kembali\n• Leret ke atas dari bawah = Home\n" +
                        "• Leret ke atas & tahan = Terkini\n• Leret mendatar di bawah = app sebelum\n\n" +
                        "HyperOS: kekalkan butang 3-butang sistem, atau cuba Tetapan > Paparan skrin penuh > Gestur dulu. " +
                        "Jika HyperOS halang gestur dengan launcher pihak ketiga, guna gestur ini.",
                    style = ts(12.sp, T.dim),
                )
                Spacer(Modifier.height(6.dp))
                Toggle("Leret tepi (Kembali)", null, Store.navSide) { Store.navSide = it; changed() }
                Toggle("Leret bawah (Home/Terkini)", null, Store.navBottom) { Store.navBottom = it; changed() }
                Toggle("Tunjuk pil bawah", null, Store.navPill) { Store.navPill = it; changed() }
                Choice("Lebar kawasan leret", listOf(12, 18, 24, 32), Store.navWidth, { "${it}dp" }) { Store.navWidth = it; changed() }
                Choice("Kepekaan", listOf(1, 2, 3), Store.navSens, { listOf("", "Rendah", "Sederhana", "Tinggi")[it] }) { Store.navSens = it; changed() }
            }

            Section("CUACA")
            Group {
                var q by remember { mutableStateOf("") }
                var res by remember { mutableStateOf<List<Triple<String, Double, Double>>>(emptyList()) }
                Text("Lokasi: ${Store.place}", style = ts(15.sp, T.fg), modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    Modifier.fillMaxWidth().height(44.dp).clip(CircleShape).background(T.bg).padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f)) {
                        if (q.isEmpty()) Text("Cari bandar…", style = ts(14.sp, T.dim))
                        BasicTextField(
                            q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, textStyle = ts(14.sp, T.fg),
                            cursorBrush = SolidColor(NRed),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { scope.launch { res = Weather.geocode(q) } }),
                        )
                    }
                    Text("CARI", style = capStyle(11.sp, T.fg), modifier = Modifier.clickable { scope.launch { res = Weather.geocode(q) } })
                }
                res.forEach { (n, la, lo) ->
                    Text(
                        n, style = ts(14.sp, T.fg),
                        modifier = Modifier.fillMaxWidth().clickable {
                            Store.place = n
                            Store.lat = la
                            Store.lon = lo
                            Store.save()
                            res = emptyList()
                            q = ""
                            scope.launch { Weather.refresh() }
                        }.padding(vertical = 10.dp),
                    )
                }
                Spacer(Modifier.height(8.dp))
            }

            Section("IZIN")
            Group {
                Perm("Akses penggunaan", "Masa Skrin & Masa Jauh", Usage.hasAccess(ctx)) { Apps.openUsageSettings(ctx) }
                Perm("Akses pemberitahuan", "Widget Media", Media.connected) { Apps.openListenerSettings(ctx) }
                Perm(
                    "Kalendar", "Jam Ayat & Kalendar",
                    ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) == android.content.pm.PackageManager.PERMISSION_GRANTED,
                ) { Req.permission(android.Manifest.permission.READ_CALENDAR) }
                Perm(
                    "Aktiviti fizikal", "Pedometer",
                    ctx.checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) == android.content.pm.PackageManager.PERMISSION_GRANTED,
                ) { Req.permission(android.Manifest.permission.ACTIVITY_RECOGNITION) }
                Perm("Launcher lalai", "Jadikan NothingOS6 home", false) { Apps.openHomeSettings(ctx) }
            }

            Section("TENTANG")
            Group {
                Text("NothingOS6 Launcher 6.0", style = ts(15.sp, T.fg))
                Text("Fon Geist / Geist Mono / Geist Pixel © Vercel, lesen SIL OFL 1.1.", style = ts(12.sp, T.dim))
                Spacer(Modifier.height(8.dp))
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun Section(t: String) {
    Text(t, style = capStyle(11.sp, NRed), modifier = Modifier.padding(start = 6.dp, top = 22.dp, bottom = 8.dp))
}

@Composable
private fun Group(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(T.surface).padding(horizontal = 16.dp, vertical = 8.dp)) {
        content()
    }
}

@Composable
private fun Label(t: String) {
    Text(t, style = ts(15.sp, T.fg), modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
}

@Composable
private fun <E> Choice(title: String, options: List<E>, current: E, label: (E) -> String, onPick: (E) -> Unit) {
    Label(title)
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { o ->
            val sel = o == current
            val shape = RoundedCornerShape(50)
            Text(
                label(o),
                Modifier.clip(shape)
                    .background(if (sel) T.fg else Color.Transparent)
                    .border(1.dp, if (sel) T.fg else T.line, shape)
                    .clickable { onPick(o) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                style = ts(13.sp, if (sel) T.bg else T.fg),
            )
        }
    }
}

@Composable
private fun Toggle(title: String, sub: String?, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(15.sp, T.fg))
            if (sub != null) Text(sub, style = ts(12.sp, T.dim))
        }
        Switch(
            value, onChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = NRed,
                uncheckedThumbColor = T.dim, uncheckedTrackColor = T.line, uncheckedBorderColor = T.line,
            ),
        )
    }
}

@Composable
private fun Btn(t: String, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        t,
        Modifier.clip(shape).background(T.fg).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = ts(13.sp, T.bg),
    )
}

@Composable
private fun Perm(title: String, sub: String, ok: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = ts(15.sp, T.fg))
            Text(sub, style = ts(12.sp, T.dim))
        }
        Text(if (ok) "✓" else "→", style = ts(16.sp, if (ok) Color(0xFF30D158) else T.dim))
    }
}
