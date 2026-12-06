package com.klventures.klcooking

/** Push local changes to Drive, then pull remote changes. Blocking; no Android classes. */
class SyncEngine(
    private val api: DriveApi,
    private val data: LocalData,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    data class Result(val pushed: Int, val pulled: Int, val removed: Int)

    private fun folder(token: String): String {
        data.state().folderId?.let { return it }
        return api.findOrCreateFolder(token).also { data.setFolder(it) }
    }

    fun sync(token: String): Result {
        val folder = folder(token)

        // 1. deletes made while offline
        for (d in data.state().deleted.toList()) {
            try { api.delete(token, d) } catch (e: DriveException) { if (e.code != 404) throw e }
            data.removeDeleted(d)
        }

        // 2. push dirty recipes (and their new photos)
        var pushed = 0
        for (id in data.state().dirty.toList()) {
            val r = data.load(id)
            if (r == null) { data.clearDirty(id); continue }
            push(token, folder, r)
            pushed++
        }

        // 3. pull
        val remote = api.listRecipes(token, folder)
        val remoteIds = remote.map { it.id }.toSet()
        val locals = data.loadAll()
        val dirty = data.state().dirty
        var pulled = 0
        for (rf in remote) {
            val local = locals.find { it.driveId == rf.id }
            if (local == null || (rf.modified > local.remoteMod && local.id !in dirty)) {
                val bytes = api.download(rf.id, token, null)
                val parsed = Recipe.fromJson(org.json.JSONObject(String(bytes, Charsets.UTF_8)))
                data.save(parsed.copy(driveId = rf.id, remoteMod = rf.modified), markDirty = false)
                pulled++
            }
        }
        var removed = 0
        for (l in locals) {
            if (l.driveId != null && l.driveId !in remoteIds && l.id !in dirty) {
                data.deleteLocalOnly(l.id)
                removed++
            }
        }
        return Result(pushed, pulled, removed)
    }

    private fun push(token: String, folder: String, r0: Recipe): Recipe {
        fun up(p: Photo?): Photo? {
            if (p == null || p.d != null) return p
            val f = data.photoFile(p.u)
            if (!f.exists()) return p
            val remote = api.createFile(
                token, folder, "photo_${p.u}.jpg", "image/jpeg", f.readBytes(),
                mapOf("kind" to "photo", "u" to p.u),
            )
            if (r0.shared) api.makePublic(token, remote.id)
            return p.copy(d = remote.id)
        }

        val r = r0.copy(cover = up(r0.cover), steps = r0.steps.map { it.copy(photo = up(it.photo)) })
        val bytes = r.toJson().toString().toByteArray(Charsets.UTF_8)
        val props = mapOf("kind" to "recipe", "title" to truncUtf8(r.title, 80))
        val name = "recipe_${r.id}.json"

        var res: RemoteFile? = null
        if (r.driveId != null) {
            res = try {
                api.updateFile(token, r.driveId, "application/json", bytes, props)
            } catch (e: DriveException) {
                if (e.code == 404) null else throw e
            }
        }
        if (res == null) {
            res = api.createFile(token, folder, name, "application/json", bytes, props)
            if (r.shared) api.makePublic(token, res.id)
        }
        val saved = r.copy(driveId = res.id, remoteMod = res.modified)
        data.save(saved, markDirty = false)
        data.clearDirty(r.id)
        return saved
    }

    /** Turn "anyone with the link" on/off for a recipe and all its photos. Returns the updated recipe. */
    fun setShared(token: String, recipeId: String, on: Boolean): Recipe {
        val folder = folder(token)
        val r0 = data.load(recipeId) ?: error("Recipe not found")
        val r1 = r0.copy(shared = on, updated = now())
        data.save(r1, markDirty = true)
        val r = push(token, folder, r1)
        val ids = listOfNotNull(r.driveId, r.cover?.d) + r.steps.mapNotNull { it.photo?.d }
        for (id in ids.distinct()) {
            if (on) api.makePublic(token, id) else api.unshare(token, id)
        }
        return r
    }
}
