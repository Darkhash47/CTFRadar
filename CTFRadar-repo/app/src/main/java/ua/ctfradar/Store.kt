package ua.ctfradar

import android.content.Context
import android.content.SharedPreferences
import android.content.res.Configuration
import java.io.File
import java.util.Locale

/** Shared access to preferences and cached data for the activity, widget and receivers. */
object Store {
    fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("ctfradar", Context.MODE_PRIVATE)

    fun cacheFile(ctx: Context) = File(ctx.filesDir, "events.json")
    fun pastFile(ctx: Context) = File(ctx.filesDir, "past.json")

    fun loadEvents(ctx: Context): List<CtfEvent> = try {
        val f = cacheFile(ctx)
        if (f.exists()) CtfApi.parse(f.readText()) else emptyList()
    } catch (ignored: Exception) {
        emptyList()
    }

    fun favs(ctx: Context): Set<String> = prefs(ctx).getStringSet("fav", emptySet()) ?: emptySet()
    fun hidden(ctx: Context): Set<String> = prefs(ctx).getStringSet("hidden", emptySet()) ?: emptySet()

    fun toggle(ctx: Context, key: String, id: Int): Boolean {
        val s = HashSet(prefs(ctx).getStringSet(key, emptySet()) ?: emptySet())
        val on = if (s.remove(id.toString())) false else { s.add(id.toString()); true }
        prefs(ctx).edit().putStringSet(key, s).apply()
        return on
    }

    fun lang(ctx: Context): Int = prefs(ctx).getInt("lang", L.defaultFor(Locale.getDefault().language))

    fun isDark(ctx: Context): Boolean = when (prefs(ctx).getInt("theme", 0)) {
        1 -> false
        2 -> true
        else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
    }
}
