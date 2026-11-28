package com.ketick.n6

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.BatteryManager
import android.os.Process
import android.provider.CalendarContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

// ---------- Cuaca (Open-Meteo, tanpa API key) ----------

data class Hour(val time: String, val temp: Int, val code: Int)

data class WxData(
    val temp: Int,
    val code: Int,
    val isDay: Boolean,
    val max: Int,
    val min: Int,
    val hourly: List<Hour>,
)

object Weather {
    var data by mutableStateOf<WxData?>(null)
        private set

    suspend fun refresh() {
        val d = withContext(Dispatchers.IO) {
            runCatching {
                val o = getJson(
                    "https://api.open-meteo.com/v1/forecast?latitude=${Store.lat}&longitude=${Store.lon}" +
                        "&current=temperature_2m,weather_code,is_day" +
                        "&hourly=temperature_2m,weather_code&daily=temperature_2m_max,temperature_2m_min" +
                        "&forecast_days=1&forecast_hours=5&timezone=auto",
                )
                val cur = o.getJSONObject("current")
                val daily = o.getJSONObject("daily")
                val hourly = o.getJSONObject("hourly")
                val times = hourly.getJSONArray("time")
                val temps = hourly.getJSONArray("temperature_2m")
                val codes = hourly.getJSONArray("weather_code")
                WxData(
                    temp = cur.getDouble("temperature_2m").roundToInt(),
                    code = cur.getInt("weather_code"),
                    isDay = cur.optInt("is_day", 1) == 1,
                    max = daily.getJSONArray("temperature_2m_max").getDouble(0).roundToInt(),
                    min = daily.getJSONArray("temperature_2m_min").getDouble(0).roundToInt(),
                    hourly = (0 until times.length()).map {
                        Hour(times.getString(it).substring(11, 16), temps.getDouble(it).roundToInt(), codes.getInt(it))
                    },
                )
            }.getOrNull()
        }
        if (d != null) data = d
    }

    /** Cari bandar → (nama, lat, lon). */
    suspend fun geocode(name: String): List<Triple<String, Double, Double>> = withContext(Dispatchers.IO) {
        runCatching {
            val o = getJson(
                "https://geocoding-api.open-meteo.com/v1/search?count=6&language=en&name=" +
                    URLEncoder.encode(name, "UTF-8"),
            )
            val r = o.optJSONArray("results") ?: return@runCatching emptyList()
            (0 until r.length()).map {
                val x = r.getJSONObject(it)
                Triple(
                    x.getString("name") + (x.optString("country").let { c -> if (c.isNotEmpty()) ", $c" else "" }),
                    x.getDouble("latitude"),
                    x.getDouble("longitude"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun getJson(u: String): JSONObject {
        val conn = URL(u).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        try {
            return JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }
}

fun wxLabel(code: Int, day: Boolean = true): String = when (code) {
    0 -> if (day) "Cerah" else "Malam cerah"
    1, 2 -> "Separa berawan"
    3 -> "Berawan"
    45, 48 -> "Berkabus"
    in 51..57 -> "Gerimis"
    in 61..67, in 80..82 -> "Hujan"
    in 71..77, 85, 86 -> "Salji"
    in 95..99 -> "Ribut petir"
    else -> "-"
}

/** Simbol cuaca ringkas (monokrom). */
fun wxGlyph(code: Int, day: Boolean = true): String = when (code) {
    0 -> if (day) "☀" else "☾"
    1, 2 -> "⛅"
    3 -> "☁"
    45, 48 -> "≋"
    in 51..67, in 80..82 -> "☂"
    in 71..77, 85, 86 -> "❄"
    in 95..99 -> "ϟ"
    else -> "·"
}

// ---------- Bateri ----------

object Power {
    var pct by mutableIntStateOf(100)
        private set
    var charging by mutableStateOf(false)
        private set

    val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            if (level >= 0) pct = level * 100 / scale
        }
    }
}

// ---------- Langkah (sensor pembilang langkah) ----------

object Steps : SensorEventListener {
    var today by mutableIntStateOf(0)
        private set
    var available by mutableStateOf(true)
        private set
    private var started = false
    private lateinit var appCtx: Context

    fun start(ctx: Context) {
        if (started) return
        appCtx = ctx.applicationContext
        if (ctx.checkSelfPermission(android.Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) {
            available = false
            return
        }
        val sm = ctx.getSystemService(SensorManager::class.java)
        val s = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (s == null) {
            available = false
            return
        }
        available = true
        started = true
        sm.registerListener(this, s, SensorManager.SENSOR_DELAY_NORMAL)
    }

    override fun onSensorChanged(e: SensorEvent) {
        val total = e.values[0].toLong()
        val sp = appCtx.getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
        val day = LocalDate.now().toString()
        var base = sp.getLong("stepBase", -1L)
        // Hari baru, atau telefon dihidupkan semula (pembilang reset).
        if (sp.getString("stepDay", "") != day || base < 0 || total < base) {
            base = total
            sp.edit().putString("stepDay", day).putLong("stepBase", base).apply()
        }
        today = (total - base).toInt()
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

// ---------- Masa skrin & Masa Jauh (UsageStats) ----------

object Usage {
    var screenMs by mutableLongStateOf(0L)
        private set
    var awayMs by mutableLongStateOf(0L)
        private set
    var longestAwayMs by mutableLongStateOf(0L)
        private set
    /** Minit "jauh" bagi setiap jam hari ini (24). */
    var awayByHour by mutableStateOf(List(24) { 0 })
        private set
    var top by mutableStateOf<List<Pair<String, Long>>>(emptyList())
        private set
    var granted by mutableStateOf(false)
        private set

    fun hasAccess(ctx: Context): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun refresh(ctx: Context) {
        granted = hasAccess(ctx)
        if (!granted) return
        withContext(Dispatchers.IO) {
            runCatching {
                val usm = ctx.getSystemService(UsageStatsManager::class.java)
                val start = LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                val now = System.currentTimeMillis()
                val ev = usm.queryEvents(start, now)
                val e = UsageEvents.Event()
                var lastOff = start
                var on = false
                var screen = 0L
                var lastOn = 0L
                var away = 0L
                var longest = 0L
                val perHour = IntArray(24)
                val fg = HashMap<String, Long>()
                val fgStart = HashMap<String, Long>()
                fun addAway(a: Long, b: Long) {
                    if (b <= a) return
                    away += b - a
                    longest = maxOf(longest, b - a)
                    var t = a
                    while (t < b) {
                        val h = ((t - start) / 3_600_000L).toInt().coerceIn(0, 23)
                        val hourEnd = start + (h + 1) * 3_600_000L
                        val seg = minOf(b, hourEnd) - t
                        perHour[h] += (seg / 60_000L).toInt()
                        t += seg.coerceAtLeast(1)
                    }
                }
                while (ev.hasNextEvent()) {
                    ev.getNextEvent(e)
                    when (e.eventType) {
                        UsageEvents.Event.SCREEN_INTERACTIVE -> {
                            if (!on) addAway(lastOff, e.timeStamp)
                            on = true
                            lastOn = e.timeStamp
                        }
                        UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                            if (on) screen += e.timeStamp - lastOn
                            on = false
                            lastOff = e.timeStamp
                        }
                        UsageEvents.Event.ACTIVITY_RESUMED -> fgStart[e.packageName] = e.timeStamp
                        UsageEvents.Event.ACTIVITY_PAUSED -> {
                            val s = fgStart.remove(e.packageName)
                            if (s != null) fg[e.packageName] = (fg[e.packageName] ?: 0L) + (e.timeStamp - s)
                        }
                    }
                }
                if (on) screen += now - lastOn
                screenMs = screen
                awayMs = away
                longestAwayMs = longest
                awayByHour = perHour.toList()
                top = fg.filterKeys { it != ctx.packageName }.entries
                    .sortedByDescending { it.value }.take(3).map { it.key to it.value }
            }
        }
    }
}

fun hm(ms: Long): String {
    val m = ms / 60_000L
    return if (m >= 60) "${m / 60}j ${m % 60}m" else "${m}m"
}

// ---------- Kalendar ----------

data class Ev(val title: String, val begin: Long, val allDay: Boolean)

object Agenda {
    var events by mutableStateOf<List<Ev>>(emptyList())
        private set

    suspend fun refresh(ctx: Context) {
        if (ctx.checkSelfPermission(android.Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return
        val list = withContext(Dispatchers.IO) {
            runCatching {
                val now = System.currentTimeMillis()
                val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
                    .appendPath(now.toString()).appendPath((now + 3L * 86_400_000L).toString()).build()
                val out = ArrayList<Ev>()
                ctx.contentResolver.query(
                    uri,
                    arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY),
                    null, null, CalendarContract.Instances.BEGIN + " ASC",
                )?.use { c ->
                    while (c.moveToNext() && out.size < 6) {
                        out.add(Ev(c.getString(0) ?: "(Tiada tajuk)", c.getLong(1), c.getInt(2) == 1))
                    }
                }
                out.toList()
            }.getOrDefault(emptyList())
        }
        events = list
    }
}

// ---------- Kompas ----------

object Compass : SensorEventListener {
    var azimuth by mutableFloatStateOf(0f)
        private set
    private var users = 0
    private val rot = FloatArray(9)
    private val ori = FloatArray(3)

    fun attach(ctx: Context) {
        users++
        if (users > 1) return
        val sm = ctx.getSystemService(SensorManager::class.java)
        sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)?.let {
            sm.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun detach(ctx: Context) {
        users--
        if (users > 0) return
        users = 0
        ctx.getSystemService(SensorManager::class.java).unregisterListener(this)
    }

    override fun onSensorChanged(e: SensorEvent) {
        SensorManager.getRotationMatrixFromVector(rot, e.values)
        SensorManager.getOrientation(rot, ori)
        val deg = ((Math.toDegrees(ori[0].toDouble()) + 360) % 360).toFloat()
        // Lembutkan sedikit
        var d = deg - azimuth
        if (d > 180) d -= 360
        if (d < -180) d += 360
        azimuth = (azimuth + d * 0.25f + 360) % 360
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

// ---------- Pemasa Glyph ----------

object GlyphTimer {
    /** Masa tamat (epoch ms), 0 = tiada. */
    var endAt by mutableLongStateOf(0L)
    var total by mutableLongStateOf(0L)
}
