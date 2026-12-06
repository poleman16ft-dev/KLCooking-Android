package com.klventures.klcooking

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Tiny in-memory imitation of the parts of Google Drive v3 that KL Cooking uses. */
class FakeDrive(private val goodToken: String = "tok", private val goodKey: String = "key") : Dispatcher() {
    class F(
        val id: String, var name: String, var mime: String, var bytes: ByteArray,
        var props: Map<String, String>, var parent: String?, var modified: Long, var public: Boolean = false,
    )

    val files = linkedMapOf<String, F>()
    private var counter = 0
    private var clock = 1_700_000_000_000L
    val requests = mutableListOf<String>()

    private fun tick(): Long { clock += 1000; return clock }
    private fun iso(ms: Long) = Instant.ofEpochMilli(ms).toString()
    private fun json(o: JSONObject, code: Int = 200) = MockResponse().setResponseCode(code)
        .setHeader("Content-Type", "application/json").setBody(o.toString())
    private fun err(code: Int) = MockResponse().setResponseCode(code).setBody("""{"error":{"code":$code}}""")

    fun recipeFiles() = files.values.filter { it.props["kind"] == "recipe" }
    fun photoFiles() = files.values.filter { it.props["kind"] == "photo" }

    override fun dispatch(request: RecordedRequest): MockResponse {
        val url = request.requestUrl!!
        val path = url.encodedPath
        requests += "${request.method} $path"
        val auth = request.getHeader("Authorization")
        val key = url.queryParameter("key")
        val authed = auth == "Bearer $goodToken"
        val keyed = key == goodKey

        val seg = path.removePrefix("/").split("/")
        // seg: drive/v3/files[/id[/permissions[/anyoneWithLink]]]  or upload/drive/v3/files[/id]
        val upload = seg[0] == "upload"
        val rest = seg.drop(if (upload) 3 else 2)  // after "files"
        val id = rest.getOrNull(1)

        if (!authed && !keyed) return err(401)

        return when {
            // list / find folder
            request.method == "GET" && !upload && id == null -> {
                if (!authed) return err(403)
                val q = url.queryParameter("q").orEmpty()
                val arr = JSONArray()
                if ("google-apps.folder" in q) {
                    files.values.filter { it.mime == "application/vnd.google-apps.folder" }.forEach {
                        arr.put(JSONObject().put("id", it.id))
                    }
                } else {
                    recipeFiles().forEach {
                        arr.put(JSONObject().put("id", it.id).put("modifiedTime", iso(it.modified)).put("appProperties", JSONObject(it.props)))
                    }
                }
                json(JSONObject().put("files", arr))
            }
            // create folder
            request.method == "POST" && !upload && id == null -> {
                if (!authed) return err(403)
                val meta = JSONObject(request.body.readUtf8())
                val f = F("id${++counter}", meta.getString("name"), meta.getString("mimeType"), ByteArray(0), emptyMap(), null, tick())
                files[f.id] = f
                json(JSONObject().put("id", f.id))
            }
            // multipart create
            request.method == "POST" && upload && id == null -> {
                if (!authed) return err(403)
                val (meta, content, ctype) = parseMultipart(request)
                val f = F(
                    "id${++counter}", meta.getString("name"), ctype, content,
                    props(meta), meta.optJSONArray("parents")?.optString(0), tick(),
                )
                files[f.id] = f
                json(JSONObject().put("id", f.id).put("modifiedTime", iso(f.modified)))
            }
            // multipart update
            request.method == "PATCH" && upload && id != null -> {
                if (!authed) return err(403)
                val f = files[id] ?: return err(404)
                val (meta, content, ctype) = parseMultipart(request)
                f.bytes = content; f.mime = ctype; f.props = props(meta); f.modified = tick()
                json(JSONObject().put("id", f.id).put("modifiedTime", iso(f.modified)))
            }
            // download
            request.method == "GET" && !upload && id != null && rest.size == 2 -> {
                val f = files[id] ?: return err(404)
                if (url.queryParameter("alt") != "media") return err(400)
                // a key (no login) may only read public files
                if (!authed && !f.public) return err(404)
                MockResponse().setBody(Buffer().write(f.bytes))
            }
            // permissions
            request.method == "POST" && rest.getOrNull(2) == "permissions" -> {
                if (!authed) return err(403)
                val f = files[id] ?: return err(404)
                val b = JSONObject(request.body.readUtf8())
                if (b.getString("role") != "reader" || b.getString("type") != "anyone") return err(400)
                f.public = true
                json(JSONObject().put("id", "anyoneWithLink"))
            }
            request.method == "DELETE" && rest.getOrNull(2) == "permissions" -> {
                if (!authed) return err(403)
                val f = files[id] ?: return err(404)
                if (!f.public) return err(404)
                f.public = false
                MockResponse().setResponseCode(204)
            }
            request.method == "DELETE" && id != null -> {
                if (!authed) return err(403)
                if (files.remove(id) == null) err(404) else MockResponse().setResponseCode(204)
            }
            else -> err(400)
        }
    }

    private fun props(meta: JSONObject): Map<String, String> =
        meta.optJSONObject("appProperties")?.let { p -> p.keys().asSequence().associateWith { p.getString(it) } } ?: emptyMap()

    private fun parseMultipart(req: RecordedRequest): Triple<JSONObject, ByteArray, String> {
        val ct = req.getHeader("Content-Type")!!
        require(ct.startsWith("multipart/related")) { "Drive needs multipart/related, got $ct" }
        val boundary = ct.substringAfter("boundary=").trim('"')
        val raw = req.body.readByteString().toByteArray()
        val s = String(raw, Charsets.ISO_8859_1)
        val parts = s.split("--$boundary").filter { it.isNotBlank() && !it.startsWith("--") }
        require(parts.size == 2) { "expected 2 parts, got ${parts.size}" }
        fun split(p: String): Pair<String, ByteArray> {
            val body = p.removePrefix("\r\n")
            val i = body.indexOf("\r\n\r\n")
            val headers = body.substring(0, i)
            var content = body.substring(i + 4)
            if (content.endsWith("\r\n")) content = content.dropLast(2)
            return headers to content.toByteArray(Charsets.ISO_8859_1)
        }
        val (_, metaBytes) = split(parts[0])
        val (h2, contentBytes) = split(parts[1])
        val mime = Regex("Content-Type: ([^\\r\\n]+)", RegexOption.IGNORE_CASE).find(h2)?.groupValues?.get(1) ?: "application/octet-stream"
        return Triple(JSONObject(String(metaBytes, Charsets.UTF_8)), contentBytes, mime)
    }
}
