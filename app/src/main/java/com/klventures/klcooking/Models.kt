package com.klventures.klcooking

import org.json.JSONArray
import org.json.JSONObject

/** A photo: [u] is the local file name (uuid), [d] is its Google Drive file id once uploaded. */
/** [n] is the note/caption the cook wrote for this photo. */
data class Photo(val u: String, val d: String? = null, val n: String = "") {
    companion object
}

data class Ingredient(val amount: String = "", val name: String = "")

data class Step(val text: String = "", val timerSec: Int = 0, val photo: Photo? = null)

data class Recipe(
    val id: String,
    val title: String = "",
    val description: String = "",
    val servings: String = "",
    val prepMin: Int = 0,
    val cookMin: Int = 0,
    val tags: List<String> = emptyList(),
    val cover: Photo? = null,
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<Step> = emptyList(),
    val shared: Boolean = false,
    val updated: Long = 0,
    /** Drive file id of the recipe JSON (local bookkeeping). */
    val driveId: String? = null,
    /** Drive modifiedTime (ms) we last synced (local bookkeeping). */
    val remoteMod: Long = 0,
) {
    val totalMin: Int get() = prepMin + cookMin

    fun toJson(): JSONObject = JSONObject().apply {
        put("v", 1)
        put("id", id)
        put("title", title)
        put("description", description)
        put("servings", servings)
        put("prepMin", prepMin)
        put("cookMin", cookMin)
        put("tags", JSONArray(tags))
        put("cover", cover?.toJson() ?: JSONObject.NULL)
        put("ingredients", JSONArray().also { a ->
            ingredients.forEach { a.put(JSONObject().put("amount", it.amount).put("name", it.name)) }
        })
        put("steps", JSONArray().also { a ->
            steps.forEach {
                a.put(
                    JSONObject().put("text", it.text).put("timerSec", it.timerSec)
                        .put("photo", it.photo?.toJson() ?: JSONObject.NULL)
                )
            }
        })
        put("shared", shared)
        put("updated", updated)
        put("driveId", driveId ?: JSONObject.NULL)
        put("remoteMod", remoteMod)
    }

    companion object {
        fun fromJson(o: JSONObject): Recipe {
            val tags = o.optJSONArray("tags")?.let { a -> List(a.length()) { a.optString(it) } } ?: emptyList()
            val ing = o.optJSONArray("ingredients")?.let { a ->
                List(a.length()) { i ->
                    val x = a.getJSONObject(i)
                    Ingredient(x.optString("amount"), x.optString("name"))
                }
            } ?: emptyList()
            val steps = o.optJSONArray("steps")?.let { a ->
                List(a.length()) { i ->
                    val x = a.getJSONObject(i)
                    Step(x.optString("text"), x.optInt("timerSec", 0), Photo.fromJson(x.optJSONObject("photo")))
                }
            } ?: emptyList()
            return Recipe(
                id = o.getString("id"),
                title = o.optString("title"),
                description = o.optString("description"),
                servings = o.optString("servings"),
                prepMin = o.optInt("prepMin", 0),
                cookMin = o.optInt("cookMin", 0),
                tags = tags.filter { it.isNotBlank() },
                cover = Photo.fromJson(o.optJSONObject("cover")),
                ingredients = ing,
                steps = steps,
                shared = o.optBoolean("shared", false),
                updated = o.optLong("updated", 0),
                driveId = if (o.isNull("driveId")) null else o.optString("driveId").ifEmpty { null },
                remoteMod = o.optLong("remoteMod", 0),
            )
        }
    }
}

fun Photo.toJson(): JSONObject = JSONObject().put("u", u).put("d", d ?: JSONObject.NULL).put("n", n)

fun Photo.Companion.fromJson(o: JSONObject?): Photo? {
    if (o == null) return null
    val u = o.optString("u")
    if (u.isEmpty()) return null
    return Photo(u, if (o.isNull("d")) null else o.optString("d").ifEmpty { null }, o.optString("n"))
}
