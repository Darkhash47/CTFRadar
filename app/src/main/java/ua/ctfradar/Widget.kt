package ua.ctfradar

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/** 2x1: countdown to the nearest saved (or upcoming) CTF. */
class SmallCtfWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = Widget.build(ctx, Widget.Kind.SMALL)
        for (id in ids) mgr.updateAppWidget(id, v)
    }
}

/** 4x2: nearest saved CTF with a live countdown. Class name kept so placed widgets survive updates. */
class NextCtfWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = Widget.build(ctx, Widget.Kind.MEDIUM)
        for (id in ids) mgr.updateAppWidget(id, v)
    }
}

/** 4x3: nearest saved CTF plus the next three. */
class ListCtfWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        val v = Widget.build(ctx, Widget.Kind.LARGE)
        for (id in ids) mgr.updateAppWidget(id, v)
    }
}

object Widget {
    enum class Kind { SMALL, MEDIUM, LARGE }

    fun updateAll(ctx: Context) {
        try {
            val mgr = AppWidgetManager.getInstance(ctx)
            val targets = listOf(
                SmallCtfWidget::class.java to Kind.SMALL,
                NextCtfWidget::class.java to Kind.MEDIUM,
                ListCtfWidget::class.java to Kind.LARGE,
            )
            for ((cls, kind) in targets) {
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
                if (ids.isNotEmpty()) mgr.updateAppWidget(ids, build(ctx, kind))
            }
        } catch (ignored: Exception) {
        }
    }

    /** Saved events first (live ones, then by start). Falls back to all upcoming if nothing is saved. */
    private fun pick(ctx: Context, now: ZonedDateTime): Pair<Boolean, List<CtfEvent>> {
        val hidden = Store.hidden(ctx)
        val favs = Store.favs(ctx)
        val upcoming = Store.loadEvents(ctx)
            .filter { it.finish.isAfter(now) && !hidden.contains(it.id.toString()) }
        val order = compareBy<CtfEvent>({ if (!it.start.isAfter(now)) 0 else 1 }, { if (!it.start.isAfter(now)) it.finish else it.start })
        val saved = upcoming.filter { favs.contains(it.id.toString()) }.sortedWith(order)
        return if (saved.isNotEmpty()) Pair(true, saved) else Pair(false, upcoming.sortedWith(order))
    }

    private fun short(d: Duration): String {
        val totalMin = d.toMinutes().coerceAtLeast(0)
        val days = totalMin / 1440
        val hours = (totalMin % 1440) / 60
        val mins = totalMin % 60
        val ud = L.t("u_d"); val uh = L.t("u_h"); val um = L.t("u_m")
        return when {
            days > 0 -> "$days$ud $hours$uh"
            hours > 0 -> "$hours$uh ${String.format("%02d", mins)}$um"
            else -> "$mins$um"
        }.uppercase(L.locale)
    }

    private fun pixelBitmap(ctx: Context, text: String, color: Int, sizePx: Float): Bitmap {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ctx.resources.getFont(R.font.tiny5)
            textSize = sizePx
            this.color = color
        }
        val fm = paint.fontMetrics
        val w = paint.measureText(text).toInt().coerceAtLeast(1) + 2
        val h = (fm.descent - fm.ascent).toInt().coerceAtLeast(1) + 2
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawText(text, 0f, -fm.ascent, paint)
        return bmp
    }

    private fun layoutFor(kind: Kind) = when (kind) {
        Kind.SMALL -> R.layout.widget_small
        Kind.MEDIUM -> R.layout.widget_next
        Kind.LARGE -> R.layout.widget_list
    }

    fun build(ctx: Context, kind: Kind): RemoteViews {
        L.lang = Store.lang(ctx)
        val pal = Pal(Store.isDark(ctx))
        val rv = RemoteViews(ctx.packageName, layoutFor(kind))
        rv.setInt(R.id.w_root, "setBackgroundColor", pal.bg)
        rv.setTextColor(R.id.w_label, pal.fg3)
        rv.setTextColor(R.id.w_title, pal.fg)
        if (kind != Kind.SMALL) {
            rv.setTextColor(R.id.w_meta, pal.fg2)
            rv.setTextColor(R.id.w_chrono, pal.fg2)
        }
        val sp = ctx.resources.displayMetrics.scaledDensity
        val pixelSize = (if (kind == Kind.SMALL) 24f else 30f) * sp

        val now = ZonedDateTime.now()
        val (isSaved, list) = pick(ctx, now)
        val e = list.firstOrNull()

        if (e == null) {
            rv.setTextViewText(R.id.w_label, "CTF RADAR")
            rv.setImageViewBitmap(R.id.w_count, pixelBitmap(ctx, "--", pal.fg, pixelSize))
            rv.setTextViewText(R.id.w_title, L.t("w_empty"))
            if (kind != Kind.SMALL) {
                rv.setTextViewText(R.id.w_meta, "ctftime.org")
                rv.setViewVisibility(R.id.w_chrono, View.GONE)
            }
            if (kind == Kind.LARGE) hideRows(rv, 0)
            val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            rv.setOnClickPendingIntent(R.id.w_root,
                PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            return rv
        }

        val live = !e.start.isAfter(now)
        val head = if (isSaved) L.t("tab_fav") else L.t("next_up")
        val tail = if (live) L.t("live_now") else L.t("to_start")
        rv.setTextViewText(R.id.w_label, (if (kind == Kind.SMALL) tail else "$head · $tail").uppercase(L.locale))
        rv.setTextColor(R.id.w_label, if (live) pal.live else pal.fg3)

        val target = if (live) e.finish else e.start
        val left = Duration.between(now, target)
        rv.setImageViewBitmap(R.id.w_count, pixelBitmap(ctx, short(left), pal.fg, pixelSize))
        rv.setTextViewText(R.id.w_title, e.title)

        if (kind != Kind.SMALL) {
            val fmt = DateTimeFormatter.ofPattern("d MMM HH:mm", L.locale)
            val place = if (e.onsite) L.t("onsite") else L.t("online")
            rv.setTextViewText(R.id.w_meta,
                (e.start.format(fmt).replace(".", "") + " · " + place +
                    (if (e.format.isNotBlank()) " · " + e.format else "")).uppercase(L.locale))
            // Ticking countdown handled by the launcher itself
            val base = SystemClock.elapsedRealtime() + left.toMillis()
            rv.setViewVisibility(R.id.w_chrono, View.VISIBLE)
            rv.setChronometer(R.id.w_chrono, base, null, true)
            rv.setChronometerCountDown(R.id.w_chrono, true)
        }

        if (kind == Kind.LARGE) {
            rv.setInt(R.id.w_div, "setBackgroundColor", pal.line)
            val rest = list.drop(1).take(3)
            val dayFmt = DateTimeFormatter.ofPattern("d MMM", L.locale)
            val rowIds = listOf(
                Triple(R.id.w_row1, R.id.w_row1_date, R.id.w_row1_title),
                Triple(R.id.w_row2, R.id.w_row2_date, R.id.w_row2_title),
                Triple(R.id.w_row3, R.id.w_row3_date, R.id.w_row3_title),
            )
            val leftIds = listOf(R.id.w_row1_left, R.id.w_row2_left, R.id.w_row3_left)
            rowIds.forEachIndexed { i, (row, date, title) ->
                val ev = rest.getOrNull(i)
                if (ev == null) {
                    rv.setViewVisibility(row, View.GONE)
                } else {
                    val evLive = !ev.start.isAfter(now)
                    rv.setViewVisibility(row, View.VISIBLE)
                    rv.setTextViewText(date, ev.start.format(dayFmt).replace(".", "").uppercase(L.locale))
                    rv.setTextColor(date, pal.fg3)
                    rv.setTextViewText(title, ev.title)
                    rv.setTextColor(title, pal.fg)
                    rv.setTextViewText(leftIds[i],
                        short(Duration.between(now, if (evLive) ev.finish else ev.start)))
                    rv.setTextColor(leftIds[i], if (evLive) pal.live else pal.fg2)
                    rv.setOnClickPendingIntent(row, Reminders.openIntent(ctx, ev.id))
                }
            }
            rv.setViewVisibility(R.id.w_div, if (rest.isEmpty()) View.GONE else View.VISIBLE)
        }

        rv.setOnClickPendingIntent(R.id.w_root, Reminders.openIntent(ctx, e.id))
        return rv
    }

    private fun hideRows(rv: RemoteViews, from: Int) {
        val rows = listOf(R.id.w_row1, R.id.w_row2, R.id.w_row3)
        for (i in from until rows.size) rv.setViewVisibility(rows[i], View.GONE)
        rv.setViewVisibility(R.id.w_div, View.GONE)
    }
}
