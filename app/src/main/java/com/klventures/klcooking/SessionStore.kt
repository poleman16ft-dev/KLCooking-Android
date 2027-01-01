package com.klventures.klcooking

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Remembers where you are (recipe, cook step, ticked ingredients) and your timers, so an app update
 * (or the phone killing the app) doesn't lose your place. Timers are always kept; the screen position is
 * only restored after the app's own update.
 */
object SessionStore {
    private const val P = "klsession"
    private const val FRESH_MS = 30 * 60 * 1000L

    data class Resume(val route: String, val id: String, val step: Int, val done: Boolean, val checked: List<Int>)

    /** Position to go back to after an update; null when there is nothing to restore. */
    @Volatile var resume: Resume? = null
    @Volatile var navDone = false

    private fun sp(c: Context) = c.applicationContext.getSharedPreferences(P, Context.MODE_PRIVATE)

    /** Called just before the app installs its own update. Commit (not apply): the process dies right after. */
    @JvmStatic fun markUpdating(c: Context) {
        sp(c).edit().putLong("updating", System.currentTimeMillis()).commit()
    }

    fun wasUpdating(c: Context): Boolean {
        val t = sp(c).getLong("updating", 0)
        return t > 0 && System.currentTimeMillis() - t < FRESH_MS
    }

    /** Runs when the app process starts. */
    fun load(c: Context) {
        val s = sp(c)
        if (!wasUpdating(c)) { s.edit().remove("updating").apply(); return }
        val route = s.getString("route", "").orEmpty()
        val id = s.getString("id", "").orEmpty()
        if (route.isEmpty() || id.isEmpty()) return
        val checked = s.getString("checked", "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
        resume = Resume(route, id, s.getInt("step", 0), s.getBoolean("done", false), checked)
    }

    fun finishResume(c: Context) {
        resume = null
        sp(c).edit().remove("updating").apply()
    }

    fun saveRoute(c: Context, route: String, id: String) {
        if (resume != null) return // don't overwrite what we're about to restore
        val e = sp(c).edit().putString("route", route).putString("id", id)
        if (route != "cook" || sp(c).getString("cookId", "") != id) e.remove("step").remove("done").remove("checked")
        e.apply()
    }

    fun clearRoute(c: Context) {
        if (resume != null) return
        sp(c).edit().remove("route").remove("id").remove("step").remove("done").remove("checked").remove("cookId").apply()
    }

    fun saveCook(c: Context, id: String, step: Int, done: Boolean, checked: List<Int>) {
        if (resume != null && resume?.id != id) return
        sp(c).edit().putString("cookId", id).putInt("step", step).putBoolean("done", done)
            .putString("checked", checked.joinToString(",")).apply()
    }

    fun saveTimers(c: Context, list: List<KTimer>) {
        val a = JSONArray()
        list.forEach {
            a.put(JSONObject().put("id", it.id).put("label", it.label).put("total", it.totalMs).put("end", it.endAt)
                .put("rem", it.remainingMs).put("run", it.running).put("fin", it.finished))
        }
        sp(c).edit().putString("timers", a.toString()).apply()
    }

    fun loadTimers(c: Context): List<KTimer> = try {
        val a = JSONArray(sp(c).getString("timers", "[]"))
        (0 until a.length()).map {
            val o = a.getJSONObject(it)
            KTimer(o.getString("id"), o.getString("label"), o.getLong("total"), o.getLong("end"),
                o.getLong("rem"), o.getBoolean("run"), o.getBoolean("fin"))
        }
    } catch (e: Exception) { emptyList() }
}
