package com.ketick.n6

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Keadaan home yang dikongsi dengan MainActivity (butang Home ditekan dll). */
object HomeState {
    var edit by mutableStateOf(false)
    val selected = mutableStateListOf<String>()
    var goPage by mutableStateOf(-1)

    fun exitEdit() {
        edit = false
        selected.clear()
        Store.trimPages()
    }
}

@Composable
fun HomeScreen(
    byKey: Map<String, AppEntry>,
    onDrawer: (search: Boolean) -> Unit,
    onWidgets: (page: Int) -> Unit,
    onSettings: () -> Unit,
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val pager = rememberPagerState(pageCount = { Store.pages + if (HomeState.edit) 1 else 0 })
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var worldFor by remember { mutableStateOf<Cell?>(null) }

    LaunchedEffect(HomeState.goPage) {
        if (HomeState.goPage >= 0) {
            pager.animateScrollToPage(HomeState.goPage)
            HomeState.goPage = -1
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(HomeState.edit) {
                if (HomeState.edit) return@pointerInput
                var total = 0f
                detectVerticalDragGestures(
                    onDragStart = { total = 0f },
                    onDragEnd = {
                        if (total < -120f) onDrawer(false)
                        else if (total > 120f && Store.pullNotif) Apps.expandNotifications(ctx)
                    },
                ) { _, d -> total += d }
            },
    ) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (HomeState.edit) EditBar(onDone = { HomeState.exitEdit() }, onWidgets = { onWidgets(pager.currentPage.coerceAtMost(Store.pages - 1)) }, onSettings = onSettings)
            else Spacer(Modifier.height(8.dp))

            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                userScrollEnabled = !dragging,
                beyondViewportPageCount = 1,
            ) { page ->
                if (page >= Store.pages) {
                    // Halaman "tambah" dalam mod edit.
                    Box(
                        Modifier.fillMaxSize().padding(16.dp).clip(RoundedCornerShape(28.dp))
                            .border(1.5.dp, T.onWallDim, RoundedCornerShape(28.dp))
                            .clickable {
                                Store.pages += 1
                                Store.save()
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("+  HALAMAN BARU", style = capStyle(12.sp, T.onWall)) }
                } else {
                    HomePage(
                        page = page,
                        byKey = byKey,
                        onDrag = { dragging = it },
                        onConfigWorld = { worldFor = it },
                        onLongEmpty = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            HomeState.edit = true
                        },
                    )
                }
            }

            PageDots(pager.currentPage, Store.pages + if (HomeState.edit) 1 else 0) { p -> scope.launch { pager.animateScrollToPage(p) } }
            Spacer(Modifier.height(10.dp))
            if (HomeState.edit && HomeState.selected.isNotEmpty()) {
                SelectionBar(pager.currentPage, onConfigWorld = { worldFor = it }) { p -> scope.launch { pager.animateScrollToPage(p) } }
            } else {
                Dock(byKey)
                Spacer(Modifier.height(12.dp))
                SearchPill { onDrawer(true) }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    worldFor?.let { c ->
        AlertDialog(
            onDismissRequest = { worldFor = null },
            confirmButton = { TextButton({ worldFor = null }) { Text("Tutup") } },
            title = { Text("Pilih bandar", style = ts(18.sp)) },
            text = {
                Column {
                    ZONES.forEach { (z, n) ->
                        Text(
                            n, style = ts(15.sp),
                            modifier = Modifier.fillMaxWidth().clickable {
                                Store.update(c.copy(data = z))
                                worldFor = null
                            }.padding(vertical = 10.dp),
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun HomePage(
    page: Int,
    byKey: Map<String, AppEntry>,
    onDrag: (Boolean) -> Unit,
    onConfigWorld: (Cell) -> Unit,
    onLongEmpty: () -> Unit,
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragOff by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 10.dp)) {
        val cw: Dp = maxWidth / Store.cols
        val ch: Dp = maxHeight / Store.rows
        val cwPx = with(density) { cw.toPx() }
        val chPx = with(density) { ch.toPx() }

        // Latar: ketuk dua kali = kunci, tekan lama = edit.
        Box(
            Modifier.fillMaxSize().pointerInput(HomeState.edit) {
                detectTapGestures(
                    onDoubleTap = {
                        if (!HomeState.edit && Store.doubleTapLock && !NavService.lock()) {
                            Apps.toast(ctx, "Hidupkan NothingOS6 Gestur (Accessibility) untuk kunci skrin")
                        }
                    },
                    onLongPress = { if (!HomeState.edit) onLongEmpty() },
                    onTap = { if (HomeState.edit) HomeState.selected.clear() },
                )
            },
        )

        if (HomeState.edit) {
            // Grid panduan
            for (y in 0 until Store.rows) for (x in 0 until Store.cols) {
                Box(
                    Modifier.offset(cw * x, ch * y).size(cw, ch).padding(4.dp)
                        .clip(RoundedCornerShape(14.dp)).background(T.onWall.copy(alpha = 0.06f)),
                )
            }
        }

        Store.cells.filter { it.page == page }.forEach { c ->
            val isDrag = dragId == c.id
            val sel = c.id in HomeState.selected
            Box(
                Modifier
                    .offset { IntOffset((cwPx * c.x).roundToInt(), (chPx * c.y).roundToInt()) }
                    .offset { if (isDrag) IntOffset(dragOff.x.roundToInt(), dragOff.y.roundToInt()) else IntOffset.Zero }
                    .size(cw * c.w, ch * c.h)
                    .graphicsLayer {
                        val s = if (isDrag) 1.06f else if (HomeState.edit) 0.94f else 1f
                        scaleX = s
                        scaleY = s
                    }
                    .then(
                        if (HomeState.edit) {
                            Modifier.pointerInput(c) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragId = c.id
                                        dragOff = Offset.Zero
                                        onDrag(true)
                                    },
                                    onDragEnd = {
                                        val nx = (c.x + dragOff.x / cwPx).roundToInt()
                                        val ny = (c.y + dragOff.y / chPx).roundToInt()
                                        if (Store.fits(page, nx, ny, c.w, c.h, setOf(c.id))) {
                                            Store.update(c.copy(x = nx, y = ny))
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                        dragId = null
                                        dragOff = Offset.Zero
                                        onDrag(false)
                                    },
                                    onDragCancel = {
                                        dragId = null
                                        dragOff = Offset.Zero
                                        onDrag(false)
                                    },
                                ) { ch2, d ->
                                    ch2.consume()
                                    dragOff += d
                                }
                            }.pointerInput(c.id) {
                                detectTapGestures {
                                    if (c.id in HomeState.selected) HomeState.selected.remove(c.id) else HomeState.selected.add(c.id)
                                }
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                when (c.type) {
                    CellType.APP -> {
                        val app = c.app?.let { byKey[it] }
                        if (app != null) {
                            AppCell(app, Modifier.fillMaxSize(), enabled = !HomeState.edit, onEdit = {
                                HomeState.edit = true
                                HomeState.selected.clear()
                                HomeState.selected.add(c.id)
                            }, onRemove = { Store.remove(listOf(c.id)) })
                        }
                    }
                    CellType.WIDGET -> Box(
                        Modifier.fillMaxSize().padding(6.dp).then(
                            if (!HomeState.edit) {
                                Modifier.longPressFirst {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    HomeState.edit = true
                                    HomeState.selected.clear()
                                    HomeState.selected.add(c.id)
                                }.then(
                                    if (c.widget !in INTERACTIVE) Modifier.clickable { tapWidget(ctx, c) } else Modifier,
                                )
                            } else {
                                Modifier
                            },
                        ),
                    ) {
                        WidgetView(c) { Store.update(it) }
                        // Mod edit: halang widget terima ketukan.
                        if (HomeState.edit) Box(Modifier.fillMaxSize())
                    }
                }
                if (HomeState.edit) {
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(20.dp).clip(CircleShape)
                            .background(if (sel) T.accent else Color.Black.copy(alpha = 0.35f))
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { if (sel) Text("✓", style = ts(11.sp, Color.White)) }
                }
            }
        }
    }
}

/**
 * Ketuk widget (luar mod edit). Kebanyakan widget urus ketukan sendiri melalui
 * lapisan di atas ini, jadi di sini hanya tindakan lalai yang membuka app berkaitan.
 */
private fun tapWidget(ctx: android.content.Context, c: Cell) {
    when (c.widget) {
        W.BIG_CLOCK, W.DOT_CLOCK, W.ANALOG, W.WORLD, W.SENTENCE ->
            Apps.start(ctx, android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS))
        W.CALENDAR -> Apps.start(
            ctx,
            android.content.Intent(android.content.Intent.ACTION_VIEW)
                .setData(android.provider.CalendarContract.CONTENT_URI.buildUpon().appendPath("time").build()),
        )
        W.BATTERY -> Apps.start(ctx, android.content.Intent(android.content.Intent.ACTION_POWER_USAGE_SUMMARY))
        else -> Unit
    }
}

/** Widget yang ada kawalan sendiri: lapisan ketuk tak boleh menutupnya. */
private val INTERACTIVE = setOf(W.GLYPH_TIMER, W.QUICK, W.TORCH, W.MEDIA, W.COLLECTOR, W.PHOTO, W.COUNTDOWN, W.STEPS, W.AWAY, W.SCREEN_TIME, W.CALENDAR)

// ---------- Ikon app ----------

@Composable
fun AppIcon(key: String, size: Dp, label: String = "") {
    val ctx = LocalContext.current
    val style = Store.iconStyle
    val px = with(LocalDensity.current) { size.roundToPx() }.coerceIn(48, 256)
    val img = remember(key, style, px) { Icons.get(ctx, key, style, px) }
    when (style) {
        IconStyle.ORIGINAL -> {
            if (img != null) Image(img, label, Modifier.size(size))
            else Box(Modifier.size(size).clip(CircleShape).background(Color.Gray))
        }
        IconStyle.MONO_DARK, IconStyle.MONO_LIGHT, IconStyle.GLASS -> {
            val bg = when (style) {
                IconStyle.MONO_DARK -> Color(0xFF121212)
                IconStyle.MONO_LIGHT -> Color(0xFFF2F2F2)
                else -> T.card
            }
            val m = Modifier.size(size).clip(CircleShape).background(bg)
            Box(
                if (style == IconStyle.GLASS) m.border(1.dp, T.cardEdge, CircleShape) else m,
                contentAlignment = Alignment.Center,
            ) {
                if (img != null) {
                    Image(
                        img, label, Modifier.size(size * 0.92f),
                        colorFilter = if (style == IconStyle.GLASS) ColorFilter.tint(T.onWall) else null,
                    )
                } else {
                    Text(label.take(1), style = ts(18.sp, if (style == IconStyle.MONO_LIGHT) Color.Black else Color.White))
                }
            }
        }
    }
}

@Composable
fun AppCell(
    app: AppEntry,
    modifier: Modifier,
    enabled: Boolean = true,
    showLabel: Boolean = Store.labels,
    labelColor: Color = T.onWall,
    onEdit: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    extra: List<Pair<String, () -> Unit>> = emptyList(),
) {
    val ctx = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            Modifier
                .scale(if (pressed) 0.9f else 1f)
                .then(
                    if (enabled) {
                        Modifier.pointerInput(app.key) {
                            detectTapGestures(
                                onPress = {
                                    pressed = true
                                    tryAwaitRelease()
                                    pressed = false
                                },
                                onTap = { Apps.launch(ctx, app.key) },
                                onLongPress = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    menu = true
                                },
                            )
                        }
                    } else {
                        Modifier
                    },
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppIcon(app.key, 54.dp, app.label)
            if (showLabel) {
                Spacer(Modifier.height(5.dp))
                Text(
                    app.label,
                    style = ts(11.sp, labelColor).copy(
                        shadow = if (labelColor == Color.White) Shadow(Color.Black.copy(alpha = 0.35f), blurRadius = 6f) else null,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.width(76.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        DropdownMenu(menu, { menu = false }) {
            extra.forEach { (t, f) -> DropdownMenuItem({ Text(t) }, { menu = false; f() }) }
            if (onEdit != null) DropdownMenuItem({ Text("Edit home") }, { menu = false; onEdit() })
            if (onRemove != null) DropdownMenuItem({ Text("Buang dari home") }, { menu = false; onRemove() })
            if (app.key !in Store.dock && Store.dock.size < Store.MAX_DOCK) {
                DropdownMenuItem({ Text("Tambah ke dock") }, {
                    menu = false
                    Store.dock.add(app.key)
                    Store.save()
                })
            }
            if (app.key in Store.dock) {
                DropdownMenuItem({ Text("Buang dari dock") }, {
                    menu = false
                    Store.dock.remove(app.key)
                    Store.save()
                })
            }
            DropdownMenuItem({ Text("Info app") }, { menu = false; Apps.info(ctx, app.key) })
            DropdownMenuItem({ Text("Nyahpasang") }, { menu = false; Apps.uninstall(ctx, app.key) })
        }
    }
}

// ---------- Bar & dock ----------

@Composable
private fun PageDots(current: Int, count: Int, onClick: (Int) -> Unit) {
    if (count <= 1) return
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(count) { i ->
            val on = i == current
            Box(
                Modifier.padding(horizontal = 3.dp).size(if (on) 7.dp else 5.dp).clip(CircleShape)
                    .background(if (on) T.onWall else T.onWall.copy(alpha = 0.35f))
                    .clickable { onClick(i) },
            )
        }
    }
}

@Composable
private fun Dock(byKey: Map<String, AppEntry>) {
    val apps = Store.dock.mapNotNull { byKey[it] }
    if (apps.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
        apps.forEach { AppCell(it, Modifier.weight(1f), showLabel = false) }
        repeat(Store.MAX_DOCK - apps.size) { Spacer(Modifier.weight(1f)) }
    }
}

@Composable
private fun SearchPill(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 22.dp)) {
        Row(
            Modifier.fillMaxWidth().height(46.dp).card(CircleShape).clickable(onClick = onClick).padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("⌕", style = ts(18.sp, T.cardFg))
            Spacer(Modifier.width(10.dp))
            Text("Cari", style = ts(14.sp, T.cardDim), modifier = Modifier.weight(1f))
            Box(Modifier.size(6.dp).clip(CircleShape).background(NRed))
        }
    }
}

@Composable
private fun EditBar(onDone: () -> Unit, onWidgets: () -> Unit, onSettings: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Pill("+ WIDGET", onClick = onWidgets)
        Pill("TETAPAN", onClick = onSettings)
        Spacer(Modifier.weight(1f))
        Pill("SELESAI", filled = true, onClick = onDone)
    }
}

@Composable
fun Pill(text: String, filled: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    val m = Modifier.clip(shape)
    Text(
        text,
        (if (filled) m.background(T.onWall) else m.card(shape)).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp),
        style = capStyle(11.sp, if (filled) (if (T.onWall == Color.White) Color.Black else Color.White) else T.cardFg),
    )
}

/** Suntingan berkumpulan: tindakan untuk semua item dipilih. */
@Composable
private fun SelectionBar(page: Int, onConfigWorld: (Cell) -> Unit, goPage: (Int) -> Unit) {
    val ctx = LocalContext.current
    val sel = Store.cells.filter { it.id in HomeState.selected }
    val single = sel.singleOrNull()
    Column(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
        Text("${sel.size} DIPILIH", style = capStyle(10.sp, T.onWallDim), modifier = Modifier.padding(start = 6.dp, bottom = 6.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Pill("SEMUA") {
                HomeState.selected.clear()
                HomeState.selected.addAll(Store.cells.filter { it.page == page }.map { it.id })
            }
            Pill("← HLM") {
                val p = (page - 1).coerceAtLeast(0)
                Store.moveToPage(HomeState.selected.toList(), p)
                goPage(p)
            }
            Pill("HLM →") {
                val p = page + 1
                Store.moveToPage(HomeState.selected.toList(), p)
                goPage(p)
            }
            if (single?.type == CellType.WIDGET && single.widget!!.sizes.size > 1) {
                Pill("SAIZ") {
                    val sizes = single.widget!!.sizes
                    val i = sizes.indexOf(single.w to single.h)
                    val (nw, nh) = sizes[(i + 1) % sizes.size]
                    if (Store.fits(single.page, single.x, single.y, nw, nh, setOf(single.id))) {
                        Store.update(single.copy(w = nw, h = nh))
                    } else {
                        val (p, x, y) = Store.findSpot(nw, nh, single.page)
                        Store.update(single.copy(page = p, x = x, y = y, w = nw, h = nh))
                    }
                }
            }
            if (single?.type == CellType.WIDGET) {
                when (single.widget) {
                    W.PHOTO -> Pill("TUKAR FOTO") { Req.pickImages(single.id, false) }
                    W.COLLECTOR -> {
                        Pill("+ FOTO") { Req.pickImages(single.id, true) }
                        Pill("KOSONGKAN") { Store.update(single.copy(data = "")) }
                    }
                    W.COUNTDOWN -> Pill("TARIKH") { Req.pickDate(single.id) }
                    W.WORLD -> Pill("BANDAR") { onConfigWorld(single) }
                    else -> Unit
                }
            }
            if (single?.type == CellType.APP && single.app != null && single.app !in Store.dock && Store.dock.size < Store.MAX_DOCK) {
                Pill("KE DOCK") {
                    Store.dock.add(single.app!!)
                    Store.remove(listOf(single.id))
                    HomeState.selected.clear()
                }
            }
            val appKeys = sel.mapNotNull { it.app }
            if (appKeys.isNotEmpty()) {
                Pill("SEMBUNYI") {
                    Store.hide(appKeys)
                    HomeState.selected.clear()
                    Apps.toast(ctx, "${appKeys.size} app disembunyikan")
                }
            }
            Pill("BUANG", filled = true) {
                Store.remove(HomeState.selected.toList())
                HomeState.selected.clear()
            }
        }
    }
}

/**
 * Tekan lama yang dikesan pada laluan "Initial" (sebelum anak widget),
 * supaya widget yang ada butang sendiri tetap boleh masuk mod edit.
 * Dibatalkan jika jari bergerak (cth. leret halaman).
 */
fun Modifier.longPressFirst(onLong: () -> Unit): Modifier = this.pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val slop = viewConfiguration.touchSlop
        var fired = false
        val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val ch = e.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                if (!ch.pressed) return@withTimeoutOrNull true
                if ((ch.position - down.position).getDistance() > slop) return@withTimeoutOrNull true
            }
            @Suppress("UNREACHABLE_CODE")
            true
        }
        if (ended == null) {
            fired = true
            onLong()
        }
        if (fired) {
            // Telan baki sentuhan supaya anak tak terima "klik".
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                e.changes.forEach { it.consume() }
                if (e.changes.none { it.pressed }) break
            }
        }
    }
}
