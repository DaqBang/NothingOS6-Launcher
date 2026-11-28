package com.ketick.n6

import android.app.DatePickerDialog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Bundle
import android.widget.EditText
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Permintaan dari widget (pilih foto, tarikh, izin). Diisi oleh MainActivity. */
object Req {
    var pickImages: (cellId: String, multiple: Boolean) -> Unit = { _, _ -> }
    var pickDate: (cellId: String) -> Unit = {}
    var permission: (perm: String) -> Unit = {}
    var pickWallpaper: () -> Unit = {}
}

enum class Screen { HOME, DRAWER, WIDGETS, SETTINGS }

class MainActivity : ComponentActivity() {

    private var screen by mutableStateOf(Screen.HOME)
    private var drawerSearch by mutableStateOf(false)
    private var widgetPage by mutableStateOf(0)
    private var apps by mutableStateOf<List<AppEntry>>(emptyList())
    private var resumeTick by mutableStateOf(0)
    private var pendingCell: String? = null

    private val pkgReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            Icons.clear()
            reloadApps()
        }
    }

    private val pickOne = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        val id = pendingCell ?: return@registerForActivityResult
        if (uri != null) {
            persist(uri)
            Store.cells.firstOrNull { it.id == id }?.let { Store.update(it.copy(data = uri.toString())) }
        }
    }

    private val pickMany = registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(30)) { uris ->
        val id = pendingCell ?: return@registerForActivityResult
        if (uris.isNotEmpty()) {
            uris.forEach { persist(it) }
            Store.cells.firstOrNull { it.id == id }?.let { c ->
                val all = (c.data.split("\n").filter { it.isNotBlank() } + uris.map { it.toString() }).distinct()
                Store.update(c.copy(data = all.joinToString("\n")))
            }
        }
    }

    private val pickWall = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && Pal.saveCustom(this, uri)) {
            Store.wall = WallSource.CUSTOM
            Store.save()
            Pal.update(this)
        }
    }

    private val askPerm = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        Steps.start(this)
        lifecycleScope.launch { Agenda.refresh(this@MainActivity) }
        resumeTick++
    }

    private fun persist(uri: Uri) {
        runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        Store.init(this)
        Pal.update(this)
        Torch.init(this)
        registerReceiver(Power.receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        registerReceiver(
            pkgReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_PACKAGE_ADDED)
                addAction(Intent.ACTION_PACKAGE_REMOVED)
                addAction(Intent.ACTION_PACKAGE_CHANGED)
                addDataScheme("package")
            },
        )

        Req.pickImages = { id, multiple ->
            pendingCell = id
            val r = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            if (multiple) pickMany.launch(r) else pickOne.launch(r)
        }
        Req.pickWallpaper = { pickWall.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
        Req.permission = { askPerm.launch(it) }
        Req.pickDate = { id -> pickDate(id) }

        reloadApps()

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    Weather.refresh()
                    delay(30 * 60_000L)
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    Usage.refresh(this@MainActivity)
                    delay(5 * 60_000L)
                }
            }
        }

        setContent { Root() }
    }

    override fun onResume() {
        super.onResume()
        Pal.update(this)
        Steps.start(this)
        resumeTick++
        lifecycleScope.launch {
            Usage.refresh(this@MainActivity)
            Agenda.refresh(this@MainActivity)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        // Butang/gestur Home ketika sudah di home.
        when {
            screen != Screen.HOME -> screen = Screen.HOME
            HomeState.edit -> HomeState.exitEdit()
            else -> HomeState.goPage = 0
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(Power.receiver) }
        runCatching { unregisterReceiver(pkgReceiver) }
        super.onDestroy()
    }

    private fun reloadApps() {
        lifecycleScope.launch {
            val list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { Apps.load(this@MainActivity) }
            apps = list
            if (Store.firstRun) firstRun(list)
            // Buang app yang telah dinyahpasang dari home & dock.
            val keys = list.map { it.key }.toSet()
            val stale = Store.cells.filter { it.type == CellType.APP && it.app !in keys }.map { it.id }
            if (stale.isNotEmpty()) Store.remove(stale)
            if (Store.dock.removeAll { it !in keys }) Store.save()
        }
    }

    /** Susun atur awal: tunjuk widget OS6 + widget lama. */
    private fun firstRun(list: List<AppEntry>) {
        Store.firstRun = false
        Store.dock.clear()
        Store.dock.addAll(Apps.defaultDock(this, list).take(Store.MAX_DOCK))
        Store.cells.clear()
        Store.pages = 2
        fun w(t: W, p: Int, x: Int, y: Int, sw: Int, sh: Int, d: String = "") =
            Store.cells.add(Cell(newId(), CellType.WIDGET, p, x, y, sw, sh, widget = t, data = d))
        w(W.SENTENCE, 0, 0, 0, 4, 2)
        w(W.ANALOG, 0, 0, 2, 2, 2)
        w(W.WEATHER, 0, 2, 2, 2, 2)
        w(W.BATTERY, 0, 0, 4, 2, 2)
        w(W.QUICK, 0, 2, 4, 2, 2)
        w(W.BIG_CLOCK, 1, 0, 0, 4, 2)
        w(W.GLYPH_TIMER, 1, 0, 2, 2, 2, "5")
        w(W.DOT_CLOCK, 1, 2, 2, 2, 2)
        w(W.AWAY, 1, 0, 4, 4, 2)
        Store.save()
    }

    private fun pickDate(id: String) {
        val c = Store.cells.firstOrNull { it.id == id } ?: return
        val parts = c.data.split("|")
        val start = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: LocalDate.now().plusDays(7)
        DatePickerDialog(this, { _, y, m, d ->
            val date = LocalDate.of(y, m + 1, d)
            val input = EditText(this).apply {
                setText(parts.getOrNull(1) ?: "")
                hint = "Nama (cth. Raya)"
            }
            android.app.AlertDialog.Builder(this)
                .setTitle("Nama kira detik")
                .setView(input)
                .setPositiveButton("OK") { _, _ ->
                    Store.cells.firstOrNull { it.id == id }?.let {
                        Store.update(it.copy(data = "$date|${input.text.toString().replace("|", " ")}"))
                    }
                }
                .show()
        }, start.year, start.monthValue - 1, start.dayOfMonth).show()
    }

    @Composable
    private fun Root() {
        // Ikon bar status ikut terang/gelap wallpaper.
        val lightBars = if (screen == Screen.HOME) Pal.wallLight else !T.dark
        LaunchedEffect(lightBars) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = lightBars
                isAppearanceLightNavigationBars = lightBars
            }
        }
        val byKey = remember(apps) { apps.associateBy { it.key } }
        val scheme = if (T.dark) darkColorScheme() else lightColorScheme()

        BackHandler(enabled = screen != Screen.HOME || HomeState.edit) {
            if (screen != Screen.HOME) screen = Screen.HOME else HomeState.exitEdit()
        }

        MaterialTheme(colorScheme = scheme) {
            Box(Modifier.fillMaxSize()) {
                Wallpaper()
                HomeScreen(
                    byKey = byKey,
                    onDrawer = { s ->
                        drawerSearch = s
                        screen = Screen.DRAWER
                    },
                    onWidgets = { p ->
                        widgetPage = p
                        screen = Screen.WIDGETS
                    },
                    onSettings = { screen = Screen.SETTINGS },
                )
                AnimatedVisibility(
                    screen == Screen.DRAWER,
                    enter = slideInVertically { it / 4 } + fadeIn(),
                    exit = slideOutVertically { it / 4 } + fadeOut(),
                ) {
                    Drawer(apps, drawerSearch) { screen = Screen.HOME }
                }
                AnimatedVisibility(
                    screen == Screen.WIDGETS,
                    enter = slideInVertically { it / 3 } + fadeIn(),
                    exit = slideOutVertically { it / 3 } + fadeOut(),
                ) {
                    WidgetPicker(widgetPage) { screen = Screen.HOME }
                }
                AnimatedVisibility(
                    screen == Screen.SETTINGS,
                    enter = slideInVertically { it / 3 } + fadeIn(),
                    exit = slideOutVertically { it / 3 } + fadeOut(),
                ) {
                    SettingsScreen(onClose = { screen = Screen.HOME }, onRefresh = { resumeTick++ })
                }
            }
        }
    }
}
