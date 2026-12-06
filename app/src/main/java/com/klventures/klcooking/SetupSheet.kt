package com.klventures.klcooking

import okhttp3.OkHttpClient
import okhttp3.Request

/** What the app learns from a "KL Cooking Setup" Google Sheet. Extra rows (notes etc.) are kept but ignored. */
data class SetupInfo(val apiKey: String, val webAddress: String, val extras: Map<String, String>)

/**
 * Reads setup values from a Google Sheet that is shared as "anyone with the link can view".
 * Layout: column A = Setting, column B = Value (row 1 may be a header). Needed rows: api_key, web_address.
 */
object SetupSheet {
    private const val DOCS = "https://docs.google.com"
    private val ID = Regex("/spreadsheets/d/([A-Za-z0-9_-]{10,})")
    private val BARE_ID = Regex("^[A-Za-z0-9_-]{20,}$")

    fun sheetId(link: String): String? {
        val t = link.trim()
        return ID.find(t)?.groupValues?.get(1) ?: t.takeIf { BARE_ID.matches(it) }
    }

    /** The normal browser link to open the sheet (from a full link or a bare id). */
    fun openUrl(link: String): String? = sheetId(link)?.let { "$DOCS/spreadsheets/d/$it/edit" }

    /** True if shared text is (or contains) a Google Sheets link. */
    fun isSheetsLink(text: String): Boolean = ID.containsMatchIn(text)

    /** First Google Sheets link found in [text], or null. */
    fun extractLink(text: String): String? =
        Regex("https?://docs\\.google\\.com/spreadsheets/d/[A-Za-z0-9_-]{10,}[^\\s]*").find(text)?.value

    fun exportUrl(id: String, base: String = DOCS) = "$base/spreadsheets/d/$id/export?format=csv"

    /** Minimal CSV reader: quotes, escaped quotes, CRLF, BOM. */
    fun parseCsv(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val cell = StringBuilder()
        var quoted = false
        var i = 0
        val s = text.removePrefix("﻿")
        while (i < s.length) {
            val c = s[i]
            when {
                quoted && c == '"' && i + 1 < s.length && s[i + 1] == '"' -> { cell.append('"'); i++ }
                c == '"' -> quoted = !quoted
                !quoted && c == ',' -> { row.add(cell.toString()); cell.clear() }
                !quoted && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < s.length && s[i + 1] == '\n') i++
                    row.add(cell.toString()); cell.clear()
                    rows.add(row); row = ArrayList()
                }
                else -> cell.append(c)
            }
            i++
        }
        if (cell.isNotEmpty() || row.isNotEmpty()) { row.add(cell.toString()); rows.add(row) }
        return rows
    }

    private fun norm(k: String) = k.trim().lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    fun parse(csv: String): SetupInfo = parseRows(parseCsv(csv))

    fun parseRows(rows: List<List<String>>): SetupInfo {
        val map = LinkedHashMap<String, String>()
        for (r in rows) {
            if (r.size < 2) continue
            val k = norm(r[0]); val v = r[1].trim()
            if (k.isNotEmpty() && v.isNotEmpty() && !map.containsKey(k)) map[k] = v
        }
        fun pick(vararg names: String) = names.firstNotNullOfOrNull { map[it] }.orEmpty()
        return SetupInfo(
            apiKey = pick("api_key", "google_api_key", "key"),
            webAddress = pick("web_address", "website", "web_url", "web", "site", "url"),
            extras = map,
        )
    }

    /** Blocking. Throws IllegalStateException with a plain-English message. */
    fun fetch(client: OkHttpClient, link: String, base: String = DOCS): SetupInfo {
        val id = sheetId(link) ?: throw IllegalStateException("That doesn't look like a Google Sheets link.")
        val req = Request.Builder().url(exportUrl(id, base)).build()
        val body = try {
            client.newCall(req).execute().use { r ->
                if (!r.isSuccessful) {
                    throw IllegalStateException(
                        if (r.code == 401 || r.code == 403 || r.code == 404)
                            "Couldn't open the sheet. In Google Sheets tap Share → General access → \"Anyone with the link\" → Viewer."
                        else "Google said error ${r.code} for that sheet.",
                    )
                }
                r.body?.string().orEmpty()
            }
        } catch (e: java.io.IOException) {
            throw IllegalStateException("No connection. Check your internet and try again.")
        }
        // a sheet that isn't shared answers with Google's sign-in web page instead of data
        if (body.trimStart().startsWith("<")) {
            throw IllegalStateException(
                "That sheet isn't shared yet. In Google Sheets tap Share → General access → \"Anyone with the link\" → Viewer.",
            )
        }
        val info = parse(body)
        if (info.apiKey.isEmpty() && info.webAddress.isEmpty()) {
            throw IllegalStateException(
                "Found the sheet, but no api_key or web_address rows. Column A = Setting, column B = Value.",
            )
        }
        return info
    }
}
