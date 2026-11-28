package com.ketick.n6

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

data class AppEntry(val label: String, val pkg: String, val cls: String) {
    val key: String get() = "$pkg/$cls"
}

object Apps {

    fun load(ctx: Context): List<AppEntry> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            .asSequence()
            .filter { it.activityInfo.packageName != ctx.packageName }
            .map { AppEntry(it.loadLabel(pm).toString().trim(), it.activityInfo.packageName, it.activityInfo.name) }
            .distinctBy { it.key }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    /** Dock lalai: dailer, mesej, pelayar, kamera. */
    fun defaultDock(ctx: Context, apps: List<AppEntry>): List<String> {
        val pm = ctx.packageManager
        val intents = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING),
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER),
            Intent(MediaStore.ACTION_IMAGE_CAPTURE),
        )
        return intents.mapNotNull { i ->
            val pkg = pm.resolveActivity(i, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
                ?.activityInfo?.packageName ?: return@mapNotNull null
            apps.firstOrNull { it.pkg == pkg }?.key
        }.distinct()
    }

    fun pkgOf(key: String): String = key.substringBefore("/")

    fun launch(ctx: Context, key: String) {
        val parts = key.split("/", limit = 2)
        if (parts.size != 2) return
        val i = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(ComponentName(parts[0], parts[1]))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        try {
            ctx.startActivity(i)
        } catch (e: Exception) {
            toast(ctx, "Gagal buka app")
        }
    }

    fun info(ctx: Context, key: String) = start(
        ctx, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${pkgOf(key)}")),
    )

    fun uninstall(ctx: Context, key: String) = start(
        ctx, Intent(Intent.ACTION_DELETE, Uri.parse("package:${pkgOf(key)}")),
    )

    fun openHomeSettings(ctx: Context) {
        if (!start(ctx, Intent(Settings.ACTION_HOME_SETTINGS))) start(ctx, Intent(Settings.ACTION_SETTINGS))
    }

    fun openUsageSettings(ctx: Context) {
        start(ctx, Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
    }

    fun openAccessibility(ctx: Context) {
        start(ctx, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
    }

    fun openListenerSettings(ctx: Context) {
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(ctx, MediaService::class.java).flattenToString(),
            )
        if (!start(ctx, detail)) start(ctx, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    @SuppressLint("WrongConstant", "PrivateApi")
    fun expandNotifications(ctx: Context) {
        try {
            val sb = ctx.getSystemService("statusbar")
            Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
        } catch (_: Throwable) {
        }
    }

    fun start(ctx: Context, i: Intent): Boolean = try {
        ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }

    fun toast(ctx: Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
}

/** Ikon: cache ikut kunci + gaya. */
object Icons {
    private val cache = HashMap<String, ImageBitmap>()

    fun clear() = cache.clear()

    fun get(ctx: Context, key: String, style: IconStyle, px: Int = 144): ImageBitmap? {
        val ck = "$key|${style.name}"
        cache[ck]?.let { return it }
        val parts = key.split("/", limit = 2)
        if (parts.size != 2) return null
        val d: Drawable = try {
            ctx.packageManager.getActivityIcon(ComponentName(parts[0], parts[1]))
        } catch (_: Exception) {
            return null
        }
        val bmp = when (style) {
            IconStyle.ORIGINAL -> d.toBitmap(px, px, Bitmap.Config.ARGB_8888)
            else -> mono(d, px, style)
        }
        val img = bmp.asImageBitmap()
        cache[ck] = img
        return img
    }

    /**
     * Glyph monokrom: guna lapisan "monochrome" Android 13 jika ada,
     * jika tiada, guna bentuk ikon asal dan warnakan rata.
     */
    private fun mono(d: Drawable, px: Int, style: IconStyle): Bitmap {
        val tint = when (style) {
            IconStyle.MONO_DARK -> android.graphics.Color.WHITE
            IconStyle.MONO_LIGHT -> android.graphics.Color.BLACK
            else -> android.graphics.Color.WHITE
        }
        val out = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val c = Canvas(out)
        val monoLayer = (d as? AdaptiveIconDrawable)?.monochrome
        if (monoLayer != null) {
            // Lapisan adaptif 108dp; kawasan selamat ~66dp. Besarkan sedikit.
            val pad = -(px * 0.12f).toInt()
            monoLayer.setBounds(pad, pad, px - pad, px - pad)
            monoLayer.colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
            monoLayer.draw(c)
        } else {
            val src = if (d is AdaptiveIconDrawable && d.foreground != null) d.foreground else d
            val inner = (px * 0.62f).toInt()
            val b = if (d is AdaptiveIconDrawable) {
                val pad = -(px * 0.12f).toInt()
                val tmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val tc = Canvas(tmp)
                src.setBounds(pad, pad, px - pad, px - pad)
                src.draw(tc)
                tmp
            } else {
                val tmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
                val tc = Canvas(tmp)
                val o = (px - inner) / 2
                src.setBounds(o, o, o + inner, o + inner)
                src.draw(tc)
                tmp
            }
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                colorFilter = PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN)
                alpha = 235
            }
            c.drawBitmap(b, 0f, 0f, p)
        }
        return out
    }
}

/** Carian: awalan > awalan perkataan > huruf awal > mengandungi. */
fun filterApps(apps: List<AppEntry>, query: String): List<AppEntry> {
    val s = query.trim().lowercase()
    if (s.isEmpty()) return apps
    return apps.mapNotNull { a ->
        val l = a.label.lowercase()
        val words = l.split(' ', '-', '_', '.').filter { it.isNotEmpty() }
        val initials = words.joinToString("") { it.take(1) }
        val score = when {
            l.startsWith(s) -> 0
            words.any { it.startsWith(s) } -> 1
            initials.startsWith(s) -> 2
            l.contains(s) -> 3
            a.pkg.lowercase().contains(s) -> 4
            else -> -1
        }
        if (score < 0) null else score to a
    }
        .sortedWith(compareBy<Pair<Int, AppEntry>>({ it.first }, { it.second.label.lowercase() }))
        .map { it.second }
}
