package com.ketick.n6

import android.app.SearchManager
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Drawer(apps: List<AppEntry>, search: Boolean, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val kb = LocalSoftwareKeyboardController.current
    var q by remember { mutableStateOf("") }
    var showHidden by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val visible = apps.filter { showHidden || it.key !in Store.hidden }
    val list = filterApps(visible, q)

    LaunchedEffect(search) {
        if (search) {
            runCatching { focus.requestFocus() }
            kb?.show()
        }
    }

    // Tarik ke bawah di bahagian atas senarai = tutup.
    val pullClose = remember {
        object : NestedScrollConnection {
            var acc = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0) {
                    acc += available.y
                    if (acc > 260f) {
                        acc = 0f
                        onClose()
                    }
                } else {
                    acc = 0f
                }
                return Offset.Zero
            }
        }
    }

    Column(
        Modifier.fillMaxSize().background(T.bg.copy(alpha = 0.97f)).statusBarsPadding().navigationBarsPadding().imePadding(),
    ) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).height(46.dp).clip(CircleShape).background(T.surface).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("⌕", style = ts(18.sp, T.fg))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f)) {
                    if (q.isEmpty()) Text("Cari app", style = ts(15.sp, T.dim))
                    BasicTextField(
                        q, { q = it },
                        Modifier.fillMaxWidth().focusRequester(focus),
                        singleLine = true,
                        textStyle = ts(15.sp, T.fg),
                        cursorBrush = SolidColor(NRed),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = {
                            list.firstOrNull()?.let {
                                Apps.launch(ctx, it.key)
                                onClose()
                            }
                        }),
                    )
                }
                if (q.isNotEmpty()) Text("✕", style = ts(14.sp, T.dim), modifier = Modifier.clickable { q = "" })
            }
            Spacer(Modifier.width(10.dp))
            Text("⋯", style = ts(22.sp, T.fg), modifier = Modifier.clickable { showHidden = !showHidden }.padding(6.dp))
        }
        if (showHidden) Text("Menunjukkan app tersembunyi", style = capStyle(10.sp, NRed), modifier = Modifier.padding(start = 22.dp, bottom = 6.dp))

        LazyVerticalGrid(
            GridCells.Fixed(4),
            Modifier.weight(1f).nestedScroll(pullClose),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (q.isNotBlank()) {
                item(span = { GridItemSpan(4) }) {
                    Text(
                        "Cari \"$q\" di web  →",
                        style = ts(13.sp, T.dim),
                        modifier = Modifier.padding(horizontal = 22.dp, vertical = 4.dp).clickable {
                            Apps.start(ctx, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, q))
                        },
                    )
                }
            }
            items(list, key = { it.key }) { a ->
                val hidden = a.key in Store.hidden
                AppCell(
                    a, Modifier.fillMaxWidth(), labelColor = T.fg, showLabel = true,
                    extra = listOf(
                        "Tambah ke home" to {
                            Store.addApp(a.key)
                            Apps.toast(ctx, "Ditambah ke home")
                        },
                        (if (hidden) "Tunjuk semula" else "Sembunyi") to {
                            if (hidden) Store.hidden.remove(a.key) else Store.hide(listOf(a.key))
                            Store.save()
                        },
                    ),
                )
            }
        }
    }
}

/** Pemilih widget dengan pratonton hidup. */
@Composable
fun WidgetPicker(page: Int, onClose: () -> Unit) {
    val groups = listOf(
        "BARU DALAM NOTHINGOS 6" to W.entries.filter { it.os6 },
        "DARI NOTHING OS SEBELUM" to W.entries.filter { !it.os6 },
    )
    Column(Modifier.fillMaxSize().background(T.bg).statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Widget", style = ts(26.sp, T.fg), modifier = Modifier.weight(1f))
            Text("✕", style = ts(20.sp, T.fg), modifier = Modifier.clickable(onClick = onClose).padding(8.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            groups.forEach { (title, ws) ->
                item { Text(title, style = capStyle(11.sp, NRed), modifier = Modifier.padding(start = 20.dp, top = 8.dp)) }
                items(ws) { w ->
                    val (sw, sh) = w.sizes.first()
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(24.dp))
                            .background(T.surface).clickable {
                                Store.addWidget(w, page)
                                onClose()
                            }.padding(14.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w.label, style = ts(15.sp, T.fg), modifier = Modifier.weight(1f))
                            Text(w.sizes.joinToString("  ") { "${it.first}×${it.second}" }, style = capStyle(10.sp, T.dim))
                        }
                        Spacer(Modifier.height(10.dp))
                        // Pratonton: latar gelap supaya widget lutsinar nampak.
                        val unit = 72.dp
                        Box(
                            Modifier.clip(RoundedCornerShape(20.dp)).background(Pal.seed.copy(alpha = 0.6f)).padding(8.dp),
                        ) {
                            Box(Modifier.size(unit * sw, unit * sh)) {
                                WidgetView(Cell("preview", CellType.WIDGET, 0, 0, 0, sw, sh, widget = w)) {}
                                Box(Modifier.fillMaxSize().clickable {
                                    Store.addWidget(w, page)
                                    onClose()
                                })
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(30.dp)) }
        }
    }
}
