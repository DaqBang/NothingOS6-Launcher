package com.ketick.n6

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import kotlin.math.abs
import kotlin.math.min

/**
 * Navigasi gestur untuk launcher pihak ketiga.
 * Jalur halimunan di tepi skrin (overlay Accessibility, tiada izin "papar atas app"):
 *  - leret ke dalam dari kiri / kanan  = Kembali
 *  - leret ke atas dari bawah          = Home
 *  - leret ke atas & tahan             = Terkini (Recents)
 *  - leret mendatar di bawah           = app sebelum
 */
class NavService : AccessibilityService(), SharedPreferences.OnSharedPreferenceChangeListener {

    companion object {
        var instance: NavService? = null
            private set

        fun lock(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
    }

    private lateinit var wm: WindowManager
    private lateinit var sp: SharedPreferences
    private val main = Handler(Looper.getMainLooper())
    private val views = ArrayList<View>()

    private fun dp(v: Float) = v * resources.displayMetrics.density

    override fun onServiceConnected() {
        instance = this
        wm = getSystemService(WindowManager::class.java)
        sp = getSharedPreferences(Store.PREFS, Context.MODE_PRIVATE)
        sp.registerOnSharedPreferenceChangeListener(this)
        build()
    }

    override fun onDestroy() {
        instance = null
        runCatching { sp.unregisterOnSharedPreferenceChangeListener(this) }
        clear()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    override fun onSharedPreferenceChanged(p: SharedPreferences?, key: String?) {
        if (key != null && key.startsWith("nav")) main.post { build() }
    }

    private fun clear() {
        views.forEach { runCatching { wm.removeView(it) } }
        views.clear()
    }

    private fun threshold(): Float = when (sp.getInt("navSens", 2)) {
        1 -> dp(90f)
        3 -> dp(36f)
        else -> dp(60f)
    }

    private fun build() {
        clear()
        val w = dp(sp.getInt("navWidth", 18).toFloat()).toInt()
        val screenH = resources.displayMetrics.heightPixels
        if (sp.getBoolean("navSide", true)) {
            listOf(Gravity.START, Gravity.END).forEach { g ->
                val v = EdgeView(this, g == Gravity.START)
                val lp = params(w, (screenH * 0.62f).toInt(), g or Gravity.CENTER_VERTICAL)
                v.lp = lp
                v.collapsedW = w
                add(v, lp)
            }
        }
        if (sp.getBoolean("navBottom", true)) {
            val v = BottomView(this, sp.getBoolean("navPill", true))
            add(v, params(WindowManager.LayoutParams.MATCH_PARENT, maxOf(w, dp(16f).toInt()), Gravity.BOTTOM))
        }
    }

    private fun params(w: Int, h: Int, gravity: Int) = WindowManager.LayoutParams(
        w, h,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT,
    ).apply {
        this.gravity = gravity
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
    }

    private fun add(v: View, lp: WindowManager.LayoutParams) {
        runCatching {
            wm.addView(v, lp)
            views.add(v)
        }
    }

    private fun buzz(v: View) {
        if (sp.getBoolean("haptics", true)) v.performHapticFeedback(HapticFeedbackConstants.GESTURE_END)
    }

    // ---------- Tepi kiri / kanan: Kembali ----------

    @SuppressLint("ViewConstructor")
    private inner class EdgeView(ctx: Context, val left: Boolean) : View(ctx) {
        var lp: WindowManager.LayoutParams? = null
        var collapsedW = 0
        private var downX = 0f
        private var downY = 0f
        private var pull = 0f
        private var armed = false
        private val bulge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(220, 0, 0, 0) }
        private val arrow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = dp(2.5f)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val path = Path()

        private fun widen(on: Boolean) {
            val p = lp ?: return
            val target = if (on) dp(140f).toInt() else collapsedW
            if (p.width == target) return
            p.width = target
            runCatching { wm.updateViewLayout(this, p) }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    pull = 0f
                    armed = false
                    widen(true)
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = if (left) e.rawX - downX else downX - e.rawX
                    pull = dx.coerceAtLeast(0f)
                    val nowArmed = pull > threshold() * 0.8f
                    if (nowArmed && !armed) buzz(this)
                    armed = nowArmed
                    downY = e.rawY.coerceAtLeast(0f)
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    if (armed) performGlobalAction(GLOBAL_ACTION_BACK)
                    reset()
                }
                MotionEvent.ACTION_CANCEL -> reset()
            }
            return true
        }

        private fun reset() {
            pull = 0f
            armed = false
            invalidate()
            widen(false)
        }

        override fun onDraw(c: Canvas) {
            if (pull <= 2f) return
            val loc = IntArray(2)
            getLocationOnScreen(loc)
            val cy = downY - loc[1]
            val reach = min(pull, threshold() * 1.1f) * 0.55f
            val h = dp(130f)
            val edge = if (left) 0f else width.toFloat()
            val dir = if (left) 1f else -1f
            path.reset()
            path.moveTo(edge, cy - h / 2)
            path.cubicTo(edge, cy - h / 4, edge + dir * reach, cy - h / 5, edge + dir * reach, cy)
            path.cubicTo(edge + dir * reach, cy + h / 5, edge, cy + h / 4, edge, cy + h / 2)
            path.close()
            bulge.alpha = (90 + 130 * (reach / (threshold() * 0.6f)).coerceIn(0f, 1f)).toInt()
            c.drawPath(path, bulge)
            if (reach > dp(14f)) {
                val ax = edge + dir * (reach * 0.55f)
                val s = dp(5f)
                arrow.alpha = if (armed) 255 else 150
                c.drawLine(ax + dir * s * 0.6f, cy - s, ax - dir * s * 0.4f, cy, arrow)
                c.drawLine(ax - dir * s * 0.4f, cy, ax + dir * s * 0.6f, cy + s, arrow)
            }
        }
    }

    // ---------- Bawah: Home / Terkini / app sebelum ----------

    @SuppressLint("ViewConstructor")
    private inner class BottomView(ctx: Context, val pill: Boolean) : View(ctx) {
        private var downX = 0f
        private var downY = 0f
        private var lastMoveAt = 0L
        private var fired = false
        private var lift = 0f
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(200, 255, 255, 255) }
        private val shade = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(90, 0, 0, 0) }
        private val rect = RectF()

        private val holdCheck = object : Runnable {
            override fun run() {
                if (fired) return
                val still = System.currentTimeMillis() - lastMoveAt
                if (lift > threshold() && still >= 260) {
                    fired = true
                    buzz(this@BottomView)
                    performGlobalAction(GLOBAL_ACTION_RECENTS)
                } else {
                    main.postDelayed(this, 60)
                }
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    fired = false
                    lift = 0f
                    lastMoveAt = System.currentTimeMillis()
                    main.postDelayed(holdCheck, 120)
                }
                MotionEvent.ACTION_MOVE -> {
                    val nl = downY - e.rawY
                    if (abs(nl - lift) > dp(3f)) lastMoveAt = System.currentTimeMillis()
                    lift = nl
                    invalidate()
                }
                MotionEvent.ACTION_UP -> {
                    main.removeCallbacks(holdCheck)
                    if (!fired) {
                        val dx = e.rawX - downX
                        when {
                            lift > threshold() -> {
                                buzz(this)
                                performGlobalAction(GLOBAL_ACTION_HOME)
                            }
                            abs(dx) > threshold() * 1.3f && abs(dx) > lift * 2 -> {
                                buzz(this)
                                // Terkini dua kali = tukar ke app sebelum.
                                performGlobalAction(GLOBAL_ACTION_RECENTS)
                                main.postDelayed({ performGlobalAction(GLOBAL_ACTION_RECENTS) }, 260)
                            }
                        }
                    }
                    lift = 0f
                    invalidate()
                }
                MotionEvent.ACTION_CANCEL -> {
                    main.removeCallbacks(holdCheck)
                    lift = 0f
                    invalidate()
                }
            }
            return true
        }

        override fun onDraw(c: Canvas) {
            if (!pill) return
            val pw = dp(110f)
            val ph = dp(4f)
            val cy = height - dp(8f) - min(lift, dp(20f)) * 0.2f
            rect.set(width / 2f - pw / 2, cy - ph / 2, width / 2f + pw / 2, cy + ph / 2)
            val sh = RectF(rect.left - 1, rect.top - 1, rect.right + 1, rect.bottom + 1)
            c.drawRoundRect(sh, ph, ph, shade)
            c.drawRoundRect(rect, ph, ph, pillPaint)
        }
    }
}
