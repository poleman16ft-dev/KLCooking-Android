package com.klventures.klcooking

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

data class SyncUi(
    val connected: Boolean = false,
    val syncing: Boolean = false,
    val lastSync: Long = 0,
    val error: String? = null,
)

/** Everything the UI needs: local recipes, photos, Drive sync, sharing. */
class Repo(private val app: Application) {
    private val data = LocalData(app.filesDir)
    private val api = DriveApi()
    private val engine = SyncEngine(api, data)
    private val prefs = app.getSharedPreferences("klcooking", 0)
    private val lock = Mutex()

    /** Supplied by MainActivity: returns a Drive access token (interactive = may show Google's consent UI). */
    var tokenProvider: suspend (Boolean) -> String? = { null }

    /** Supplied by MainActivity: a read-only Google Sheets token (used only for the private setup sheet). */
    var sheetsTokenProvider: suspend (Boolean) -> String? = { null }

    private var cachedToken: String? = null
    private var cachedAt = 0L

    val recipes = MutableStateFlow(sorted(data.loadAll()))
    val sync = MutableStateFlow(
        SyncUi(connected = prefs.getBoolean("connected", false), lastSync = prefs.getLong("lastSync", 0))
    )

    /** API key, web address, setup-sheet link and the "make the sheet private" reminder. */
    val setup = SetupStore(PrefsKV(prefs), BuildConfig.API_KEY, BuildConfig.WEB_BASE)

    var apiKey: String
        get() = setup.apiKey
        set(v) { setup.apiKey = v }

    var webBase: String
        get() = setup.webBase
        set(v) { setup.webBase = v }

    private fun sorted(l: List<Recipe>) = l.sortedByDescending { it.updated }
    private fun reload() { recipes.value = sorted(data.loadAll()) }

    fun recipe(id: String): Recipe? = recipes.value.find { it.id == id }

    fun newId(): String = UUID.randomUUID().toString()

    // ---------- recipes ----------

    suspend fun save(r: Recipe) = withContext(Dispatchers.IO) {
        data.save(r.copy(updated = System.currentTimeMillis()), markDirty = true)
        reload()
    }

    /** Adds every recipe in a cookbook file. A recipe whose name is already in the app is skipped, so importing twice is safe. */
    suspend fun importCookbook(json: String): Cookbook.Result = withContext(Dispatchers.IO) {
        val items = Cookbook.parse(json)
        val have = recipes.value.map { it.title.trim().lowercase() }.toMutableSet()
        var added = 0
        var skipped = 0
        for (i in items) {
            if (!have.add(i.title.trim().lowercase())) { skipped++; continue }
            data.save(Cookbook.toRecipe(i, newId()).copy(updated = System.currentTimeMillis()), markDirty = true)
            added++
        }
        reload()
        Cookbook.Result(added, skipped)
    }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        data.delete(id)
        reload()
    }

    // ---------- Drive sync ----------

    private suspend fun token(interactive: Boolean): String? {
        if (!interactive && cachedToken != null && System.currentTimeMillis() - cachedAt < 45 * 60_000) return cachedToken
        val t = tokenProvider(interactive)
        cachedToken = t
        cachedAt = System.currentTimeMillis()
        return t
    }

    private fun setConnected(v: Boolean) {
        prefs.edit().putBoolean("connected", v).apply()
        sync.value = sync.value.copy(connected = v)
    }

    fun disconnect() {
        cachedToken = null
        setConnected(false)
    }

    /** Runs a sync. Returns null on success or a user-readable error. */
    suspend fun syncNow(interactive: Boolean): String? = lock.withLock {
        sync.value = sync.value.copy(syncing = true, error = null)
        try {
            var t = token(interactive) ?: run {
                if (interactive) throw IllegalStateException("Google Drive access was not granted.")
                sync.value = sync.value.copy(syncing = false)
                return@withLock null
            }
            if (interactive) setConnected(true)
            try {
                withContext(Dispatchers.IO) { engine.sync(t) }
            } catch (e: DriveException) {
                if (e.code != 401) throw e
                cachedToken = null
                t = token(false) ?: throw e
                withContext(Dispatchers.IO) { engine.sync(t) }
            }
            reload()
            if (setup.sheetLink.isBlank()) ensureMasterSheet(interactive = false)
            val now = System.currentTimeMillis()
            prefs.edit().putLong("lastSync", now).apply()
            sync.value = sync.value.copy(syncing = false, lastSync = now, error = null)
            null
        } catch (e: Exception) {
            val msg = friendly(e)
            sync.value = sync.value.copy(syncing = false, error = msg)
            msg
        }
    }

    private fun friendly(e: Exception): String = friendlySignInError(
        (e as? com.google.android.gms.common.api.ApiException)?.statusCode, e.message,
    ) ?: when {
        e is DriveException && e.code == 403 && e.message?.contains("accessNotConfigured") == true ->
            "The Google Drive API isn't enabled for your Google Cloud project. See the setup guide."
        e is DriveException -> "Google Drive said: ${e.message?.take(160)}"
        e is java.io.IOException -> "No connection. Your changes are saved and will sync later."
        else -> e.message ?: "Something went wrong."
    }

    // ---------- sharing ----------

    /** Returns the share link, or throws with a readable message. */
    suspend fun share(id: String): String {
        if (webBase.isBlank()) ensureSetupInfo()
        if (webBase.isBlank()) throw IllegalStateException("Set your web address in Settings first (see the setup guide).")
        val t = token(true) ?: throw IllegalStateException("Google Drive access was not granted.")
        setConnected(true)
        val r = try {
            withContext(Dispatchers.IO) { lock.withLock { engine.setShared(t, id, true) } }
        } catch (e: Exception) {
            throw IllegalStateException(friendly(e))
        }
        reload()
        return shareUrl(r)
    }

    suspend fun unshare(id: String) {
        val t = token(true) ?: throw IllegalStateException("Google Drive access was not granted.")
        try {
            withContext(Dispatchers.IO) { lock.withLock { engine.setShared(t, id, false) } }
        } catch (e: Exception) {
            throw IllegalStateException(friendly(e))
        }
        reload()
    }

    fun shareUrl(r: Recipe): String {
        val base = webBase.trim().let { if (it.endsWith("/")) it else "$it/" }
        return "$base#r=${r.driveId}"
    }

    /** Look up a shared recipe by pasted link or id. Needs the API key. */
    suspend fun fetchShared(input: String): Recipe = withContext(Dispatchers.IO) {
        val id = parseShareId(input) ?: throw IllegalArgumentException("That doesn't look like a KL Cooking link.")
        if (apiKey.isBlank()) ensureSetupInfo()
        val key = apiKey
        if (key.isBlank()) throw IllegalStateException("Add your Google API key in the Setup guide (Step 6) to open shared recipes.")
        val bytes = try {
            api.download(id, null, key)
        } catch (e: DriveException) {
            throw IllegalStateException(
                if (e.code == 404 || e.code == 403) "Couldn't open that recipe. It may not be shared any more."
                else friendly(e)
            )
        }
        Recipe.fromJson(JSONObject(String(bytes, Charsets.UTF_8)))
    }

    /** Copy a shared recipe (and its photos) into my own cookbook. Returns the new recipe id. */
    suspend fun importShared(r: Recipe): String = withContext(Dispatchers.IO) {
        val key = apiKey
        fun copyPhoto(p: Photo?): Photo? {
            if (p?.d == null) return null
            return try {
                val bytes = api.download(p.d, null, key)
                val u = UUID.randomUUID().toString()
                data.photoFile(u).writeBytes(bytes)
                Photo(u, null, p.n)
            } catch (e: Exception) { null }
        }
        val copy = r.copy(
            id = newId(),
            driveId = null,
            remoteMod = 0,
            shared = false,
            cover = copyPhoto(r.cover),
            steps = r.steps.map { it.copy(photo = copyPhoto(it.photo)) },
            updated = System.currentTimeMillis(),
        )
        data.save(copy, markDirty = true)
        reload()
        copy.id
    }

    // ---------- import a recipe from pasted text or a link ----------

    private val web = okhttp3.OkHttpClient.Builder()
        .callTimeout(30, java.util.concurrent.TimeUnit.SECONDS).followRedirects(true).build()

    /** Loads api_key / web_address from a shared setup Google Sheet and saves them on the phone. */
    suspend fun loadSetupSheet(link: String): SetupInfo {
        val info = withContext(Dispatchers.IO) { SetupSheet.fetch(web, link) }
        setup.applySheet(info, link)
        return info
    }

    val setupSheetLink: String get() = setup.sheetLink

    /**
     * Checks the person's PRIVATE setup sheet (via Google sign-in) before anyone is asked to type anything.
     * [onlyMissing] = automatic: fill in only what the app lacks. Otherwise refresh everything the sheet has.
     * Silent (interactive = false) never shows a Google screen and never throws. Returns a short result message or null.
     */
    suspend fun checkSetupSheet(interactive: Boolean, onlyMissing: Boolean): String? {
        val link = setup.sheetLink
        if (link.isBlank()) return null
        if (onlyMissing && !setup.missing()) return null
        return try {
            val info = if (linkIsMine(link)) {
                val t = token(interactive)
                    ?: return if (interactive) "Google Drive access was not granted." else null
                withContext(Dispatchers.IO) { MasterSheet.read(api, t, masterId) }
            } else {
                val token = sheetsTokenProvider(interactive)
                    ?: return if (interactive) "Google didn't give the app permission to read your sheet." else null
                withContext(Dispatchers.IO) { SheetsApi.read(web, token, link) }
            }
            val saved = setup.applyPrivate(info, onlyMissing)
            val msg = if (saved.isEmpty()) "Checked your setup sheet. The app already has everything."
            else "From your setup sheet, saved: " + saved.joinToString(" and ") + "."
            setup.sheetStatus.value = msg
            msg
        } catch (e: Exception) {
            val msg = (e as? SheetsApi.SheetsException)?.message
                ?: friendlySignInError((e as? com.google.android.gms.common.api.ApiException)?.statusCode, e.message)
                ?: (e.message ?: "Couldn't read your setup sheet.")
            setup.sheetStatus.value = msg
            if (interactive) msg else null
        }
    }

    /**
     * Called before the app would say "add your key / web address": looks in the sheet first.
     * With no sheet at all, makes one in the person's own Drive (only once they have connected Google Drive).
     */
    suspend fun ensureSetupInfo() {
        if (setup.sheetLink.isBlank() && sync.value.connected) ensureMasterSheet(interactive = false)
        checkSetupSheet(interactive = false, onlyMissing = true)
    }

    private val masterId: String get() = prefs.getString("masterSheetId", null).orEmpty()

    /** True when the saved setup sheet is the one this app made (readable through Drive, no Sheets permission). */
    private fun linkIsMine(link: String): Boolean = masterId.isNotEmpty() && SetupSheet.sheetId(link) == masterId

    /**
     * If there is no setup sheet yet, finds the "KL Master Config" this app made before or makes a new one in the
     * person's Drive and remembers it. Returns a short message when something happened, else null. Never throws.
     */
    suspend fun ensureMasterSheet(interactive: Boolean): String? {
        if (setup.sheetLink.isNotBlank()) return null
        return try {
            val t = token(interactive)
                ?: return if (interactive) "Google Drive access was not granted." else null
            val csv = MasterSheet.csv("KL Cooking", app.packageName, AppInfo.signingSha1(app), apiKey, webBase)
            val r = withContext(Dispatchers.IO) { MasterSheet.findOrCreate(api, t, csv) }
            prefs.edit().putString("masterSheetId", r.id).apply()
            setup.saveSheetLink(SetupSheet.openUrl(r.id)!!)
            val msg = if (r.created) "Made your private setup sheet \"${MasterSheet.NAME}\" in your Google Drive. Open it to add your API key and web address."
            else "Found your setup sheet \"${MasterSheet.NAME}\" in your Google Drive."
            setup.sheetStatus.value = msg
            msg
        } catch (e: Exception) {
            val msg = friendly(e)
            if (interactive) msg else null
        }
    }

    private fun browserGet(url: String): okhttp3.Request =
        okhttp3.Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36")
            .header("Accept", "text/html,application/xhtml+xml,image/*;q=0.8,*/*;q=0.5")
            .build()

    /** Pasted text or a link -> what we found (nothing is saved or applied yet). */
    suspend fun lookupRecipe(text: String): Imported = withContext(Dispatchers.IO) {
        val url = RecipeImport.extractUrl(text)
        if (url != null) return@withContext if (SetupSheet.isSheetsLink(url)) importFromSheet(url) else importFromUrl(url)
        val p = RecipeImport.parseText(text)
        if (p.ingredients.isEmpty() && p.steps.isEmpty()) {
            throw IllegalStateException("Couldn't find ingredients or steps in that text. Make sure you pasted the whole recipe.")
        }
        Imported(p)
    }

    /**
     * A recipe typed into a Google Sheet. Tries the public view first (works when the sheet is shared as
     * "Anyone with the link"); otherwise reads it privately with the person's Google sign-in.
     */
    private suspend fun importFromSheet(link: String): Imported {
        val id = SetupSheet.sheetId(link)!!
        val gid = SheetRecipe.gid(link)
        var rows: List<List<String>>? = try {
            web.newCall(browserGet(SetupSheet.exportUrl(id) + (if (gid != null) "&gid=$gid" else ""))).execute().use { r ->
                val body = r.body?.string().orEmpty()
                if (r.isSuccessful && !body.trimStart().startsWith("<")) SetupSheet.parseCsv(body) else null
            }
        } catch (e: java.io.IOException) { null }
        if (rows == null) {
            val t = try { sheetsTokenProvider(true) } catch (e: Exception) { null }
                ?: throw IllegalStateException(
                    "Couldn't open that sheet. Share it as \"Anyone with the link\" (Viewer), or sign in with Google " +
                        "(Settings, Setup guide) so the app can read your own sheets. You can also copy the cells and paste them as text."
                )
            rows = try { SheetsApi.readGrid(web, t, link) } catch (e: SheetsApi.SheetsException) {
                throw IllegalStateException(e.message)
            }
        }
        if (SheetRecipe.isSetupSheet(rows)) {
            throw IllegalStateException("That looks like your setup sheet, not a recipe. Paste it in Settings, Setup guide, Setup sheet instead.")
        }
        val parsed = SheetRecipe.parse(rows)
            ?: throw IllegalStateException(
                "Couldn't find a recipe in that sheet. Put \"Ingredients\" and \"Steps\" as column headings (or as heading cells), " +
                    "with one ingredient or step per cell below."
            )
        val base = link.substringBefore('#')
        val withSource = parsed.copy(
            sourceUrl = base,
            description = (parsed.description.trim() + "\n\nSource: $base").trim().take(1200),
        )
        return Imported(withSource, null, fromLink = true)
    }

    private fun importFromUrl(url: String): Imported {
        val fallback = " Copy the recipe text from the page and paste that instead."
        val html = try {
            web.newCall(browserGet(url)).execute().use { r ->
                if (!r.isSuccessful) throw IllegalStateException("That site wouldn't open the recipe (error ${r.code}).$fallback")
                r.body?.string().orEmpty().take(4_000_000)
            }
        } catch (e: java.io.IOException) {
            throw IllegalStateException("Couldn't reach that link. Check your connection.$fallback")
        } catch (e: IllegalArgumentException) {
            throw IllegalStateException("That link doesn't look right.")
        }
        val parsed = RecipeImport.parseHtml(html, url)
            ?: throw IllegalStateException("Couldn't find a recipe on that page.$fallback")
        if (parsed.ingredients.isEmpty() && parsed.steps.isEmpty()) {
            throw IllegalStateException("That page had a recipe card but no ingredients or steps.$fallback")
        }
        val cover = parsed.imageUrl?.let { downloadPhoto(it) }
        // step pictures: skip repeats of the cover, a few failures are fine, and cap the total so a big page stays quick
        var budget = 12
        val seen = HashMap<String, Photo?>()
        parsed.imageUrl?.let { seen[it] = cover }
        val stepPhotos = parsed.stepImageUrls.map { u ->
            if (u == null) null
            else if (seen.containsKey(u)) seen[u]
            else if (budget <= 0) null
            else { budget--; downloadPhoto(u).also { seen[u] = it } }
        }
        return Imported(parsed, cover, fromLink = true, stepPhotos = stepPhotos)
    }

    /** Download a web picture, shrink it and save it locally; null if it can't be fetched. */
    private fun downloadPhoto(abs: String): Photo? = try {
        val bytes = web.newCall(browserGet(abs)).execute().use { r ->
            if (!r.isSuccessful) null else r.body?.bytes()?.takeIf { it.size in 1..10_000_000 }
        }
        if (bytes == null) null else {
            val tmp = File(app.cacheDir, "import_${UUID.randomUUID()}.img")
            tmp.writeBytes(bytes)
            try { kotlinx.coroutines.runBlocking { importPhoto(Uri.fromFile(tmp)) } } finally { tmp.delete() }
        }
    } catch (e: Exception) { null }

    // ---------- photos ----------

    /** Local file for a photo, downloading it from Drive the first time. */
    suspend fun photoFile(p: Photo): File? = withContext(Dispatchers.IO) {
        val f = data.photoFile(p.u)
        if (f.exists() && f.length() > 0) return@withContext f
        val d = p.d ?: return@withContext null
        var bytes: ByteArray? = null
        if (sync.value.connected) {
            val t = runCatching { token(false) }.getOrNull()
            if (t != null) bytes = runCatching { api.download(d, t, null) }.getOrNull()
        }
        if (bytes == null && apiKey.isNotBlank()) bytes = runCatching { api.download(d, null, apiKey) }.getOrNull()
        if (bytes == null) return@withContext null
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bytes)
        tmp.renameTo(f)
        f
    }

    /** Decode, rotate, shrink (max 1600px) and save a picked/taken photo as JPEG. */
    suspend fun importPhoto(uri: Uri): Photo = withContext(Dispatchers.IO) {
        val cr = app.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 3200) sample *= 2
        var bmp = cr.openInputStream(uri)!!.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: throw IllegalStateException("Couldn't read that photo.")
        val rotation = try {
            cr.openInputStream(uri)!!.use { ExifInterface(it).rotationDegrees }
        } catch (e: Exception) { 0 }
        val longest = max(bmp.width, bmp.height)
        if (longest > 1600) {
            val s = 1600f / longest
            bmp = Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt(), (bmp.height * s).toInt(), true)
        }
        if (rotation != 0) {
            bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        }
        val u = UUID.randomUUID().toString()
        FileOutputStream(data.photoFile(u)).use { bmp.compress(Bitmap.CompressFormat.JPEG, 82, it) }
        Photo(u)
    }
}
