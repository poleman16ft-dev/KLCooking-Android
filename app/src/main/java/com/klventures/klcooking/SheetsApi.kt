package com.klventures.klcooking

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Reads the setup values from a PRIVATE Google Sheet through the Sheets API, using the person's own
 * Google sign-in (read-only). The app reads just one tab; the sheet never has to be shared.
 */
object SheetsApi {
    const val SCOPE = "https://www.googleapis.com/auth/spreadsheets.readonly"
    const val APP_TAB = "KL Cooking"
    private const val BASE = "https://sheets.googleapis.com"

    class SheetsException(val code: Int, message: String) : Exception(message)

    private fun url(base: String, id: String, range: String) =
        base.toHttpUrl().newBuilder()
            .addPathSegments("v4/spreadsheets/$id/values")
            .addPathSegment(range)
            .addQueryParameter("majorDimension", "ROWS")
            .build()

    private fun get(client: OkHttpClient, token: String, u: okhttp3.HttpUrl): Pair<Int, String> =
        client.newCall(Request.Builder().url(u).header("Authorization", "Bearer $token").build())
            .execute().use { it.code to it.body?.string().orEmpty() }

    /** Reads columns A:B of [tab] (falls back to the first tab if that tab doesn't exist). Blocking. */
    fun read(client: OkHttpClient, token: String, link: String, tab: String = APP_TAB, base: String = BASE): SetupInfo {
        val id = SetupSheet.sheetId(link) ?: throw SheetsException(0, "That doesn't look like a Google Sheets link.")
        var (code, body) = try {
            get(client, token, url(base, id, "'$tab'!A:B"))
        } catch (e: java.io.IOException) {
            throw SheetsException(0, "No connection. Check your internet and try again.")
        }
        if (code == 400 && body.contains("Unable to parse range")) {
            // no tab with that name: use the sheet's first tab
            val r = try { get(client, token, url(base, id, "A:B")) } catch (e: java.io.IOException) {
                throw SheetsException(0, "No connection. Check your internet and try again.")
            }
            code = r.first; body = r.second
        }
        if (code !in 200..299) throw SheetsException(code, explain(code, body))
        val arr = JSONObject(body).optJSONArray("values")
        val rows = ArrayList<List<String>>()
        if (arr != null) for (i in 0 until arr.length()) {
            val r = arr.getJSONArray(i)
            rows.add((0 until r.length()).map { r.optString(it, "") })
        }
        val info = SetupSheet.parseRows(rows)
        if (info.apiKey.isEmpty() && info.webAddress.isEmpty()) {
            throw SheetsException(0, "Found the sheet, but its \"$tab\" tab has no api_key or web_address rows. Column A = Setting, column B = Value.")
        }
        return info
    }

    /**
     * All the cells of one tab (the tab with this [gid] in the link, else the first tab), as rows. Blocking.
     * Used to read a recipe typed into a sheet that is not shared publicly.
     */
    fun readGrid(client: OkHttpClient, token: String, link: String, base: String = BASE): List<List<String>> {
        val id = SetupSheet.sheetId(link) ?: throw SheetsException(0, "That doesn't look like a Google Sheets link.")
        fun call(u: okhttp3.HttpUrl): String {
            val (code, body) = try { get(client, token, u) } catch (e: java.io.IOException) {
                throw SheetsException(0, "No connection. Check your internet and try again.")
            }
            if (code !in 200..299) throw SheetsException(code, explain(code, body))
            return body
        }
        val meta = JSONObject(call(base.toHttpUrl().newBuilder()
            .addPathSegments("v4/spreadsheets/$id")
            .addQueryParameter("fields", "sheets.properties(sheetId,title)").build()))
        val tabs = meta.optJSONArray("sheets")
        val wanted = SheetRecipe.gid(link)
        var title: String? = null
        if (tabs != null) for (i in 0 until tabs.length()) {
            val p = tabs.getJSONObject(i).optJSONObject("properties") ?: continue
            if (title == null) title = p.optString("title")
            if (wanted != null && p.optInt("sheetId", -1).toString() == wanted) { title = p.optString("title"); break }
        }
        val range = if (title.isNullOrEmpty()) "A1:Z500" else "'${title.replace("'", "''")}'!A1:Z500"
        val arr = JSONObject(call(url(base, id, range))).optJSONArray("values")
        val rows = ArrayList<List<String>>()
        if (arr != null) for (i in 0 until arr.length()) {
            val r = arr.getJSONArray(i)
            rows.add((0 until r.length()).map { r.optString(it, "") })
        }
        return rows
    }

    fun explain(code: Int, body: String): String = when {
        code == 401 -> "Google needs you to sign in again. Tap Check my setup sheet."
        code == 403 && (body.contains("SERVICE_DISABLED") || body.contains("has not been used") || body.contains("accessNotConfigured")) ->
            "The Google Sheets API isn't turned on in your Google Cloud project. See Setup guide Step 3."
        code == 403 && body.contains("insufficient", ignoreCase = true) ->
            "Google didn't give the app permission to read sheets. Tap Check my setup sheet and allow it."
        code == 403 || code == 404 ->
            "Couldn't open that sheet. Is it in the Google account you signed in with?"
        else -> "Google said error $code for that sheet."
    }
}
