package com.ketick.n6

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class CellType { APP, WIDGET }

/** Widget: label, saiz dibenarkan (lebar x tinggi), baru dalam OS6 atau dari OS lama. */
enum class W(val label: String, val sizes: List<Pair<Int, Int>>, val os6: Boolean = false) {
    // --- Baru NothingOS 6 ---
    BIG_CLOCK("Jam Besar", listOf(4 to 2, 2 to 2), true),
    SENTENCE("Jam Ayat", listOf(4 to 2), true),
    GLYPH_TIMER("Pemasa Glyph", listOf(2 to 2), true),
    AWAY("Masa Jauh", listOf(4 to 2, 2 to 2), true),
    COLLECTOR("Pengumpul", listOf(2 to 2, 4 to 2), true),

    // --- Dari Nothing OS sebelum ni ---
    DOT_CLOCK("Jam Dot", listOf(2 to 2, 4 to 2)),
    ANALOG("Jam Analog", listOf(2 to 2, 1 to 1)),
    WORLD("Jam Dunia", listOf(2 to 2)),
    WEATHER("Cuaca", listOf(2 to 2, 4 to 2)),
    BATTERY("Bateri", listOf(2 to 2, 1 to 1)),
    QUICK("Tetapan Pantas", listOf(2 to 2, 4 to 1)),
    TORCH("Lampu Suluh", listOf(1 to 1)),
    STEPS("Pedometer", listOf(2 to 2)),
    SCREEN_TIME("Masa Skrin", listOf(2 to 2, 4 to 2)),
    MEDIA("Media", listOf(4 to 2, 2 to 2)),
    PHOTO("Foto", listOf(2 to 2, 4 to 2, 4 to 4)),
    COMPASS("Kompas", listOf(2 to 2)),
    COUNTDOWN("Kira Detik", listOf(2 to 2)),
    CALENDAR("Kalendar", listOf(4 to 2)),
}

enum class IconStyle(val label: String) {
    MONO_DARK("Mono gelap"), MONO_LIGHT("Mono cerah"), GLASS("Lutsinar"), ORIGINAL("Asal")
}

enum class Look(val label: String) { AUTO("Ikut sistem"), LIGHT("Cerah"), DARK("Gelap") }

enum class WallSource(val label: String) {
    GRADIENT("Gradien OS6 (hidup)"), SYSTEM("Wallpaper sistem"), CUSTOM("Gambar sendiri"), BLACK("Hitam OLED")
}

enum class UiFont(val label: String) { GEIST("Geist"), MONO("Geist Mono") }

/** Satu item di home. */
data class Cell(
    val id: String,
    val type: CellType,
    val page: Int,
    val x: Int,
    val y: Int,
    val w: Int = 1,
    val h: Int = 1,
    val app: String? = null,
    val widget: W? = null,
    val data: String = "",
)

fun newId(): String = UUID.randomUUID().toString().take(8)

object Store {
    const val PREFS = "n6"
    private lateinit var sp: SharedPreferences

    val cells = mutableStateListOf<Cell>()
    val dock = mutableStateListOf<String>()
    val hidden = mutableStateListOf<String>()
    const val MAX_DOCK = 4

    var pages by mutableStateOf(2)
    var cols by mutableStateOf(4)
    var rows by mutableStateOf(6)
    var labels by mutableStateOf(true)
    var iconStyle by mutableStateOf(IconStyle.MONO_DARK)
    var look by mutableStateOf(Look.AUTO)
    var wall by mutableStateOf(WallSource.GRADIENT)
    var wallVersion by mutableStateOf(0)
    var gradient by mutableStateOf(0)
    var font by mutableStateOf(UiFont.GEIST)
    var autoColour by mutableStateOf(true)
    var transparent by mutableStateOf(true)
    var haptics by mutableStateOf(true)
    var pullNotif by mutableStateOf(true)
    var doubleTapLock by mutableStateOf(true)

    var lat by mutableStateOf(3.139)
    var lon by mutableStateOf(101.6869)
    var place by mutableStateOf("Kuala Lumpur")
    var firstRun by mutableStateOf(true)

    // Gestur navigasi (juga dibaca terus oleh NavService)
    var navSide by mutableStateOf(true)
    var navBottom by mutableStateOf(true)
    var navPill by mutableStateOf(true)
    var navWidth by mutableStateOf(18)
    var navSens by mutableStateOf(2)

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        pages = sp.getInt("pages", 2)
        cols = sp.getInt("cols", 4)
        rows = sp.getInt("rows", 6)
        labels = sp.getBoolean("labels", true)
        iconStyle = enumOr(sp.getString("iconStyle", null), IconStyle.MONO_DARK)
        look = enumOr(sp.getString("look", null), Look.AUTO)
        wall = enumOr(sp.getString("wall", null), WallSource.GRADIENT)
        gradient = sp.getInt("gradient", 0)
        font = enumOr(sp.getString("font", null), UiFont.GEIST)
        autoColour = sp.getBoolean("autoColour", true)
        transparent = sp.getBoolean("transparent", true)
        haptics = sp.getBoolean("haptics", true)
        pullNotif = sp.getBoolean("pullNotif", true)
        doubleTapLock = sp.getBoolean("doubleTapLock", true)
        lat = sp.getFloat("lat", 3.139f).toDouble()
        lon = sp.getFloat("lon", 101.6869f).toDouble()
        place = sp.getString("place", "Kuala Lumpur") ?: "Kuala Lumpur"
        firstRun = sp.getBoolean("firstRun", true)
        navSide = sp.getBoolean("navSide", true)
        navBottom = sp.getBoolean("navBottom", true)
        navPill = sp.getBoolean("navPill", true)
        navWidth = sp.getInt("navWidth", 18)
        navSens = sp.getInt("navSens", 2)

        dock.clear()
        dock.addAll(list("dock"))
        hidden.clear()
        hidden.addAll(list("hidden"))
        cells.clear()
        runCatching {
            val arr = JSONArray(sp.getString("cells", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val type = enumOr(o.optString("t"), CellType.APP)
                val wid = if (type == CellType.WIDGET) enumOrNull<W>(o.optString("wd")) else null
                if (type == CellType.WIDGET && wid == null) continue
                cells.add(
                    Cell(
                        id = o.getString("id"),
                        type = type,
                        page = o.optInt("p"),
                        x = o.optInt("x"),
                        y = o.optInt("y"),
                        w = o.optInt("w", 1),
                        h = o.optInt("h", 1),
                        app = o.optString("a").ifEmpty { null },
                        widget = wid,
                        data = o.optString("d"),
                    ),
                )
            }
        }
    }

    fun save() {
        val arr = JSONArray()
        cells.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id).put("t", c.type.name).put("p", c.page)
                    .put("x", c.x).put("y", c.y).put("w", c.w).put("h", c.h)
                    .put("a", c.app ?: "").put("wd", c.widget?.name ?: "").put("d", c.data),
            )
        }
        sp.edit()
            .putString("cells", arr.toString())
            .putString("dock", JSONArray(dock.toList()).toString())
            .putString("hidden", JSONArray(hidden.toList()).toString())
            .putInt("pages", pages).putInt("cols", cols).putInt("rows", rows)
            .putBoolean("labels", labels)
            .putString("iconStyle", iconStyle.name).putString("look", look.name)
            .putString("wall", wall.name).putInt("gradient", gradient)
            .putString("font", font.name)
            .putBoolean("autoColour", autoColour).putBoolean("transparent", transparent)
            .putBoolean("haptics", haptics).putBoolean("pullNotif", pullNotif)
            .putBoolean("doubleTapLock", doubleTapLock)
            .putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).putString("place", place)
            .putBoolean("firstRun", firstRun)
            .putBoolean("navSide", navSide).putBoolean("navBottom", navBottom)
            .putBoolean("navPill", navPill).putInt("navWidth", navWidth).putInt("navSens", navSens)
            .apply()
    }

    private fun list(key: String): List<String> = runCatching {
        val a = JSONArray(sp.getString(key, "[]"))
        (0 until a.length()).map { a.getString(it) }
    }.getOrDefault(emptyList())

    // ---------- Grid ----------

    fun occupied(page: Int, skip: Set<String> = emptySet()): Array<BooleanArray> {
        val g = Array(rows) { BooleanArray(cols) }
        cells.filter { it.page == page && it.id !in skip }.forEach { c ->
            for (yy in c.y until (c.y + c.h).coerceAtMost(rows)) {
                for (xx in c.x until (c.x + c.w).coerceAtMost(cols)) {
                    if (yy >= 0 && xx >= 0) g[yy][xx] = true
                }
            }
        }
        return g
    }

    fun fits(page: Int, x: Int, y: Int, w: Int, h: Int, skip: Set<String> = emptySet()): Boolean {
        if (x < 0 || y < 0 || x + w > cols || y + h > rows) return false
        val g = occupied(page, skip)
        for (yy in y until y + h) for (xx in x until x + w) if (g[yy][xx]) return false
        return true
    }

    /** Cari ruang kosong pertama; mula dari [startPage], tambah halaman jika penuh. */
    fun findSpot(w: Int, h: Int, startPage: Int = 0): Triple<Int, Int, Int> {
        var p = startPage
        while (true) {
            if (p >= pages) pages = p + 1
            for (y in 0..rows - h) for (x in 0..cols - w) if (fits(p, x, y, w, h)) return Triple(p, x, y)
            p++
            if (p > 30) return Triple(0, 0, 0)
        }
    }

    fun addApp(key: String, page: Int = 0) {
        if (cells.any { it.app == key }) return
        val (p, x, y) = findSpot(1, 1, page)
        cells.add(Cell(newId(), CellType.APP, p, x, y, app = key))
        save()
    }

    fun addWidget(w: W, page: Int) {
        val (sw, sh) = w.sizes.first()
        val (p, x, y) = findSpot(sw.coerceAtMost(cols), sh, page)
        cells.add(Cell(newId(), CellType.WIDGET, p, x, y, sw.coerceAtMost(cols), sh, widget = w))
        save()
    }

    fun update(c: Cell) {
        val i = cells.indexOfFirst { it.id == c.id }
        if (i >= 0) cells[i] = c
        save()
    }

    fun remove(ids: Collection<String>) {
        cells.removeAll { it.id in ids }
        save()
    }

    /** Pindah sel ke halaman lain (cari ruang kosong di sana). */
    fun moveToPage(ids: Collection<String>, page: Int) {
        ids.forEach { id ->
            val c = cells.firstOrNull { it.id == id } ?: return@forEach
            cells.removeAll { it.id == id }
            val (p, x, y) = findSpot(c.w, c.h, page)
            cells.add(c.copy(page = p, x = x, y = y))
        }
        save()
    }

    fun hide(keys: Collection<String>) {
        keys.forEach { if (it !in hidden) hidden.add(it) }
        cells.removeAll { it.app in keys }
        dock.removeAll { it in keys }
        save()
    }

    /** Buang halaman kosong di hujung. */
    fun trimPages() {
        val last = cells.maxOfOrNull { it.page } ?: 0
        pages = maxOf(1, last + 1)
        save()
    }
}

inline fun <reified T : Enum<T>> enumOr(name: String?, def: T): T =
    enumValues<T>().firstOrNull { it.name == name } ?: def

inline fun <reified T : Enum<T>> enumOrNull(name: String?): T? =
    enumValues<T>().firstOrNull { it.name == name }
