package com.klventures.klcooking

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Offline-first local storage (plain files, no Android classes so it can be unit tested):
 *   recipes/<id>.json   one file per recipe
 *   photos/<uuid>.jpg   photos
 *   state.json          dirty ids, pending Drive deletes, Drive folder id
 */
class LocalData(private val root: File) {
    private val recipesDir = File(root, "recipes").apply { mkdirs() }
    private val photosDir = File(root, "photos").apply { mkdirs() }
    private val stateFile = File(root, "state.json")

    data class State(val dirty: Set<String>, val deleted: Set<String>, val folderId: String?)

    @Synchronized
    fun state(): State {
        if (!stateFile.exists()) return State(emptySet(), emptySet(), null)
        return try {
            val o = JSONObject(stateFile.readText())
            State(
                o.optJSONArray("dirty").toSet(),
                o.optJSONArray("deleted").toSet(),
                o.optString("folderId").ifEmpty { null },
            )
        } catch (e: Exception) {
            State(emptySet(), emptySet(), null)
        }
    }

    @Synchronized
    private fun writeState(s: State) {
        val o = JSONObject()
            .put("dirty", JSONArray(s.dirty.toList()))
            .put("deleted", JSONArray(s.deleted.toList()))
            .put("folderId", s.folderId ?: JSONObject.NULL)
        atomicWrite(stateFile, o.toString().toByteArray())
    }

    @Synchronized
    fun loadAll(): List<Recipe> =
        (recipesDir.listFiles { f -> f.name.endsWith(".json") } ?: emptyArray()).mapNotNull {
            try { Recipe.fromJson(JSONObject(it.readText())) } catch (e: Exception) { null }
        }

    @Synchronized
    fun load(id: String): Recipe? {
        val f = File(recipesDir, "$id.json")
        if (!f.exists()) return null
        return try { Recipe.fromJson(JSONObject(f.readText())) } catch (e: Exception) { null }
    }

    @Synchronized
    fun save(r: Recipe, markDirty: Boolean) {
        atomicWrite(File(recipesDir, "${r.id}.json"), r.toJson().toString().toByteArray())
        if (markDirty) {
            val s = state()
            writeState(s.copy(dirty = s.dirty + r.id))
        }
    }

    /** User deleted a recipe: remove locally and remember to delete it from Drive. */
    @Synchronized
    fun delete(id: String) {
        val r = load(id)
        File(recipesDir, "$id.json").delete()
        val s = state()
        writeState(
            s.copy(
                dirty = s.dirty - id,
                deleted = if (r?.driveId != null) s.deleted + r.driveId else s.deleted,
            )
        )
    }

    /** Recipe vanished from Drive (deleted elsewhere): remove locally only. */
    @Synchronized
    fun deleteLocalOnly(id: String) {
        File(recipesDir, "$id.json").delete()
        val s = state()
        writeState(s.copy(dirty = s.dirty - id))
    }

    @Synchronized
    fun clearDirty(id: String) {
        val s = state()
        writeState(s.copy(dirty = s.dirty - id))
    }

    @Synchronized
    fun removeDeleted(driveId: String) {
        val s = state()
        writeState(s.copy(deleted = s.deleted - driveId))
    }

    @Synchronized
    fun setFolder(id: String?) {
        writeState(state().copy(folderId = id))
    }

    fun photoFile(u: String) = File(photosDir, "$u.jpg")

    private fun atomicWrite(f: File, bytes: ByteArray) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(f)) {
            f.writeBytes(bytes)
            tmp.delete()
        }
    }

    private fun JSONArray?.toSet(): Set<String> =
        if (this == null) emptySet() else (0 until length()).map { getString(it) }.toSet()
}
