package com.klventures.klcooking

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.URLEncoder
import java.time.Instant
import java.util.concurrent.TimeUnit

class DriveException(val code: Int, message: String) : Exception(message)

data class RemoteFile(val id: String, val modified: Long, val props: Map<String, String> = emptyMap())

/**
 * Minimal Google Drive v3 REST client. Blocking; call from a background thread.
 * Pass [token] (OAuth access token) for the user's own files, or [key] (API key) to read public files.
 */
class DriveApi(
    private val http: OkHttpClient = OkHttpClient.Builder()
        .callTimeout(90, TimeUnit.SECONDS)
        .build(),
    private val base: String = "https://www.googleapis.com/drive/v3",
    private val uploadBase: String = "https://www.googleapis.com/upload/drive/v3",
) {
    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun builder(url: String, token: String?, key: String?): Request.Builder {
        val u = if (token == null && !key.isNullOrBlank()) {
            url + (if ("?" in url) "&" else "?") + "key=" + enc(key)
        } else url
        val b = Request.Builder().url(u)
        if (token != null) b.header("Authorization", "Bearer $token")
        return b
    }

    private fun exec(req: Request): okhttp3.Response {
        val resp = http.newCall(req).execute()
        if (!resp.isSuccessful) {
            val body = try { resp.body?.string().orEmpty() } catch (e: Exception) { "" }
            resp.close()
            throw DriveException(resp.code, "Drive ${req.method} failed (${resp.code}): ${body.take(300)}")
        }
        return resp
    }

    private fun json(req: Request): JSONObject = exec(req).use { JSONObject(it.body!!.string()) }

    private fun parseTime(s: String): Long = try { Instant.parse(s).toEpochMilli() } catch (e: Exception) { 0L }

    fun findOrCreateFolder(token: String, name: String = "KL Cooking"): String {
        val q = "mimeType='application/vnd.google-apps.folder' and name='$name' and trashed=false"
        val found = json(builder("$base/files?q=${enc(q)}&fields=files(id)&pageSize=10", token, null).get().build())
        val arr = found.optJSONArray("files")
        if (arr != null && arr.length() > 0) return arr.getJSONObject(0).getString("id")
        val meta = JSONObject().put("name", name).put("mimeType", "application/vnd.google-apps.folder")
        return json(
            builder("$base/files?fields=id", token, null)
                .post(meta.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())).build()
        ).getString("id")
    }

    fun listRecipes(token: String, folderId: String): List<RemoteFile> {
        val out = mutableListOf<RemoteFile>()
        var page: String? = null
        val q = "'$folderId' in parents and trashed=false and appProperties has { key='kind' and value='recipe' }"
        do {
            var url = "$base/files?q=${enc(q)}&fields=${enc("nextPageToken,files(id,modifiedTime,appProperties)")}&pageSize=200"
            if (page != null) url += "&pageToken=${enc(page)}"
            val o = json(builder(url, token, null).get().build())
            val files = o.optJSONArray("files")
            if (files != null) for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                val props = mutableMapOf<String, String>()
                f.optJSONObject("appProperties")?.let { p -> p.keys().forEach { k -> props[k] = p.optString(k) } }
                out += RemoteFile(f.getString("id"), parseTime(f.optString("modifiedTime")), props)
            }
            page = if (o.has("nextPageToken")) o.getString("nextPageToken") else null
        } while (page != null)
        return out
    }

    private fun multipart(meta: JSONObject, mime: String, bytes: ByteArray): RequestBody =
        MultipartBody.Builder().setType("multipart/related".toMediaType())
            .addPart(meta.toString().toRequestBody("application/json; charset=UTF-8".toMediaType()))
            .addPart(bytes.toRequestBody(mime.toMediaType()))
            .build()

    /** Returns (file id, modifiedTime ms). */
    fun createFile(
        token: String, folderId: String, name: String, mime: String,
        bytes: ByteArray, props: Map<String, String>,
    ): RemoteFile {
        val meta = JSONObject().put("name", name).put("parents", org.json.JSONArray().put(folderId))
            .put("appProperties", JSONObject(props))
        val o = json(
            builder("$uploadBase/files?uploadType=multipart&fields=${enc("id,modifiedTime")}", token, null)
                .post(multipart(meta, mime, bytes)).build()
        )
        return RemoteFile(o.getString("id"), parseTime(o.optString("modifiedTime")))
    }

    fun updateFile(token: String, id: String, mime: String, bytes: ByteArray, props: Map<String, String>): RemoteFile {
        val meta = JSONObject().put("appProperties", JSONObject(props))
        val o = json(
            builder("$uploadBase/files/$id?uploadType=multipart&fields=${enc("id,modifiedTime")}", token, null)
                .patch(multipart(meta, mime, bytes)).build()
        )
        return RemoteFile(o.getString("id"), parseTime(o.optString("modifiedTime")))
    }

    /** Id of the first non-trashed file with this exact name and type that this app can see, or null. */
    fun findByName(token: String, name: String, mime: String): String? {
        val q = "mimeType='$mime' and name='${name.replace("'", "\\'")}' and trashed=false"
        val o = json(builder("$base/files?q=${enc(q)}&fields=files(id)&orderBy=createdTime&pageSize=5", token, null).get().build())
        val arr = o.optJSONArray("files")
        return if (arr != null && arr.length() > 0) arr.getJSONObject(0).getString("id") else null
    }

    /** Makes a private Google Sheet in My Drive from CSV text (Google converts it). Returns the new file id. */
    fun createSheetFromCsv(token: String, name: String, csv: String): String {
        val meta = JSONObject().put("name", name).put("mimeType", "application/vnd.google-apps.spreadsheet")
        return json(
            builder("$uploadBase/files?uploadType=multipart&fields=id", token, null)
                .post(multipart(meta, "text/csv", csv.toByteArray(Charsets.UTF_8))).build()
        ).getString("id")
    }

    /** First tab of a Google Sheet this app made, as CSV text. Works with the Drive file permission alone. */
    fun exportCsv(token: String, id: String): String =
        exec(builder("$base/files/$id/export?mimeType=${enc("text/csv")}", token, null).get().build())
            .use { it.body!!.string() }

    fun download(id: String, token: String?, key: String?): ByteArray =
        exec(builder("$base/files/$id?alt=media", token, key).get().build()).use { it.body!!.bytes() }

    /** "Anyone with the link can view". */
    fun makePublic(token: String, id: String) {
        val body = JSONObject().put("role", "reader").put("type", "anyone")
        exec(
            builder("$base/files/$id/permissions", token, null)
                .post(body.toString().toRequestBody("application/json; charset=UTF-8".toMediaType())).build()
        ).close()
    }

    fun unshare(token: String, id: String) {
        try {
            exec(builder("$base/files/$id/permissions/anyoneWithLink", token, null).delete().build()).close()
        } catch (e: DriveException) {
            if (e.code != 404) throw e
        }
    }

    fun delete(token: String, id: String) {
        exec(builder("$base/files/$id", token, null).delete().build()).close()
    }
}
