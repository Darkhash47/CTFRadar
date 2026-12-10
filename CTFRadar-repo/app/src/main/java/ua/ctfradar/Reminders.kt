package ua.ctfradar

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build

/** Reminders for saved events, scheduled with AlarmManager. */
object Reminders {
    const val CHANNEL = "reminders"

    /** Lead times in minutes: 1 day, 1 hour, at start. */
    val LEADS = listOf(24 * 60L, 60L, 0L)

    fun enabled(ctx: Context) = Store.prefs(ctx).getBoolean("notif_on", true)
    fun leadOn(ctx: Context, i: Int) = Store.prefs(ctx).getBoolean("notif_lead_$i", i != 2)

    fun ensureChannel(ctx: Context) {
        L.lang = Store.lang(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        val ch = NotificationChannel(CHANNEL, L.t("notif"), NotificationManager.IMPORTANCE_HIGH)
        nm.createNotificationChannel(ch)
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED

    private fun intentFor(ctx: Context) = Intent(ctx, ReminderReceiver::class.java)

    fun reschedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val prefs = Store.prefs(ctx)

        // Cancel what was scheduled before
        for (c in prefs.getStringSet("alarm_codes", emptySet()) ?: emptySet()) {
            val code = c.toIntOrNull() ?: continue
            val pi = PendingIntent.getBroadcast(ctx, code, intentFor(ctx),
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }

        val codes = HashSet<String>()
        if (enabled(ctx)) {
            val favs = Store.favs(ctx)
            val now = System.currentTimeMillis()
            for (e in Store.loadEvents(ctx)) {
                if (!favs.contains(e.id.toString())) continue
                LEADS.forEachIndexed { i, lead ->
                    if (!leadOn(ctx, i)) return@forEachIndexed
                    val t = e.start.toInstant().toEpochMilli() - lead * 60_000L
                    if (t <= now) return@forEachIndexed
                    val code = e.id * 4 + i
                    val intent = intentFor(ctx).putExtra("id", e.id).putExtra("lead", i)
                    val pi = PendingIntent.getBroadcast(ctx, code, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, t, pi)
                    codes.add(code.toString())
                }
            }
        }
        prefs.edit().putStringSet("alarm_codes", codes).apply()
    }

    fun openIntent(ctx: Context, id: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java)
            .putExtra("event_id", id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        L.lang = Store.lang(ctx)
        val id = intent.getIntExtra("id", -1)
        val lead = intent.getIntExtra("lead", 0)
        val e = Store.loadEvents(ctx).firstOrNull { it.id == id } ?: return
        if (!Store.favs(ctx).contains(id.toString())) return
        Widget.updateAll(ctx)
        if (!Reminders.canNotify(ctx)) return
        Reminders.ensureChannel(ctx)

        val head = when (lead) {
            0 -> L.t("n_day")
            1 -> L.t("n_hour")
            else -> L.t("n_start")
        }
        val place = if (e.onsite) L.t("onsite") else L.t("online")
        val body = listOf(head, place, e.format).filter { it.isNotBlank() }.joinToString(" · ")

        val n = Notification.Builder(ctx, Reminders.CHANNEL)
            .setSmallIcon(R.drawable.ic_flag)
            .setContentTitle(e.title)
            .setContentText(body)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(Reminders.openIntent(ctx, id))
            .build()
        ctx.getSystemService(NotificationManager::class.java)?.notify(id * 4 + lead, n)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Reminders.reschedule(ctx)
        Widget.updateAll(ctx)
    }
}
