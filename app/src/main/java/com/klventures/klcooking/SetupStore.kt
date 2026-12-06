package com.klventures.klcooking

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow

/** Tiny storage interface so the setup logic can be tested without Android. */
interface KV {
    fun str(k: String): String?
    fun putStr(k: String, v: String)
    fun bool(k: String): Boolean
    fun putBool(k: String, v: Boolean)
}

class PrefsKV(private val p: SharedPreferences) : KV {
    override fun str(k: String): String? = p.getString(k, null)
    override fun putStr(k: String, v: String) { p.edit().putString(k, v).apply() }
    override fun bool(k: String) = p.getBoolean(k, false)
    override fun putBool(k: String, v: Boolean) { p.edit().putBoolean(k, v).apply() }
}

/**
 * Setup values (API key, web address, setup-sheet link) plus the "make your sheet private" reminder.
 * Values are saved on the phone the moment they are loaded. After that the app never reads the sheet again
 * unless the person taps "Load from sheet", so the sheet can safely be set back to private.
 */
class SetupStore(private val kv: KV, private val defaultKey: String = "", private val defaultWeb: String = "") {
    var apiKey: String
        get() = kv.str("apiKey") ?: defaultKey
        set(v) = kv.putStr("apiKey", v.trim())

    var webBase: String
        get() = kv.str("webBase") ?: defaultWeb
        set(v) = kv.putStr("webBase", v.trim())

    val sheetLink: String get() = kv.str("setupSheet") ?: ""

    /** True from the moment a sheet load saved something until the person taps "Done, it's private". Survives restarts. */
    val reminder = MutableStateFlow(kv.bool("sheetReminder"))

    /** Shows the "Your key is saved" dialog right after a successful load. Not persisted: the reminder is. */
    val savedDialog = MutableStateFlow(false)

    /** Saves what the sheet had. Returns true if anything was saved. */
    fun applySheet(info: SetupInfo, link: String): Boolean {
        var saved = false
        if (info.apiKey.isNotBlank()) { apiKey = info.apiKey; saved = true }
        if (info.webAddress.isNotBlank()) { webBase = normalizeWeb(info.webAddress); saved = true }
        kv.putStr("setupSheet", link.trim())
        if (saved) {
            kv.putBool("sheetReminder", true)
            reminder.value = true
            savedDialog.value = true
        }
        return saved
    }

    /** Plain-English result of the last sheet check, shown in the Setup guide. */
    val sheetStatus = MutableStateFlow<String?>(null)

    /** True when the app still lacks something it needs to share or open shared recipes. */
    fun missing(): Boolean = apiKey.isBlank() || webBase.isBlank()

    /**
     * Saves values read from the PRIVATE sheet. [onlyMissing] = the automatic check: never overwrite what is already
     * there. Returns the names it saved. No "make it private" reminder, because the sheet never went public.
     */
    fun applyPrivate(info: SetupInfo, onlyMissing: Boolean): List<String> {
        val saved = ArrayList<String>()
        if (info.apiKey.isNotBlank() && (!onlyMissing || apiKey.isBlank())) { apiKey = info.apiKey; saved.add("API key") }
        if (info.webAddress.isNotBlank() && (!onlyMissing || webBase.isBlank())) { webBase = normalizeWeb(info.webAddress); saved.add("web address") }
        return saved
    }

    fun saveSheetLink(link: String) = kv.putStr("setupSheet", link.trim())

    fun closeDialog() { savedDialog.value = false }

    fun markPrivate() {
        kv.putBool("sheetReminder", false)
        reminder.value = false
        savedDialog.value = false
    }

    companion object {
        fun normalizeWeb(w: String): String {
            val t = w.trim()
            return if (t.startsWith("http") && !t.endsWith("/")) "$t/" else t
        }
    }
}
