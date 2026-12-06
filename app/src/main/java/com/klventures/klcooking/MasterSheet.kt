package com.klventures.klcooking

/**
 * The person's private setup sheet ("KL Master Config"). If the app can't find one, it makes one in the person's own
 * Drive using only the Drive file permission it already has. A sheet made this way is read back through Drive too,
 * so it needs no Sheets API and no extra permission.
 */
object MasterSheet {
    const val NAME = "KL Master Config"
    const val MIME = "application/vnd.google-apps.spreadsheet"

    private fun cell(v: String) = if (v.any { it == ',' || it == '"' || it == '\n' }) "\"" + v.replace("\"", "\"\"") + "\"" else v

    /** Column A = Setting, column B = Value. Only non-secret facts are filled in, plus whatever the app already holds. */
    fun csv(projectName: String, pkg: String, sha1: String, apiKey: String, webAddress: String): String {
        val rows = listOf(
            "Setting" to "Value",
            "google_account" to "",
            "project_name" to projectName,
            "package_name" to pkg,
            "sha1" to sha1,
            "api_key" to apiKey,
            "web_address" to webAddress,
            "notes" to "Private to your Google account. Type api_key and web_address here, then tap Check my setup sheet in the app.",
        )
        return rows.joinToString("\n") { cell(it.first) + "," + cell(it.second) } + "\n"
    }

    class Result(val id: String, val created: Boolean)

    /** Blocking. Finds the sheet this app already made, or makes it. */
    fun findOrCreate(api: DriveApi, token: String, csv: String): Result {
        api.findByName(token, NAME, MIME)?.let { return Result(it, false) }
        return Result(api.createSheetFromCsv(token, NAME, csv), true)
    }

    fun read(api: DriveApi, token: String, id: String): SetupInfo = SetupSheet.parse(api.exportCsv(token, id))
}
