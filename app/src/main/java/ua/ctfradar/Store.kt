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

    fun systemDark(ctx: Context): Boolean =
        (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    fun theme(ctx: Context): Int = prefs(ctx).getInt("theme", Themes.SYSTEM)

    /** Saved custom theme colors (background, text or null for auto, accent). */
    fun customColors(ctx: Context): Triple<Int, Int?, Int> {
        val pr = prefs(ctx)
        val bg = pr.getInt("c_bg", Themes.dark.bg)
        val fg = if (pr.getBoolean("c_fg_auto", true)) null else pr.getInt("c_fg", Themes.dark.fg)
        val accent = pr.getInt("c_accent", 0xFF39FF6A.toInt())
        return Triple(bg, fg, accent)
    }

    fun saveCustom(ctx: Context, bg: Int, fg: Int?, accent: Int) {
        prefs(ctx).edit()
            .putInt("c_bg", bg)
            .putBoolean("c_fg_auto", fg == null)
            .putInt("c_fg", fg ?: Pal.autoText(bg))
            .putInt("c_accent", accent)
            .putInt("theme", Themes.CUSTOM)
            .apply()
    }

    fun palette(ctx: Context): Pal = when (val t = theme(ctx)) {
        Themes.LIGHT -> Themes.light.pal()
        Themes.DARK -> Themes.dark.pal()
        Themes.CUSTOM -> customColors(ctx).let { (bg, fg, ac) -> Pal(bg, fg ?: Pal.autoText(bg), ac) }
        Themes.SYSTEM -> if (systemDark(ctx)) Themes.dark.pal() else Themes.light.pal()
        else -> Themes.presets.getOrNull(t - Themes.PRESET_BASE)?.pal() ?: Themes.dark.pal()
    }
}
