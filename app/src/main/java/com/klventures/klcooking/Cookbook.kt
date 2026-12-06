package com.klventures.klcooking

import org.json.JSONArray
import org.json.JSONObject

/**
 * A whole cookbook in one small text file (no photos). Used to bring many recipes in at once, and to share
 * or back up your whole cookbook. Ingredients may be plain lines ("4T parsley") or amount/name pairs.
 */
object Cookbook {
    const val KIND = "klcooking-cookbook"
    const val FILE_NAME = "KL-Cookbook.json"

    class Item(
        val title: String, val description: String, val servings: String, val prepMin: Int, val cookMin: Int,
        val tags: List<String>, val ingredients: List<Ingredient>, val steps: List<String>,
    )

    class Result(val added: Int, val skipped: Int)

    fun parse(json: String): List<Item> {
        val root = try { JSONObject(json.trim().removePrefix("﻿")) } catch (e: Exception) {
            throw IllegalArgumentException("That file isn't a KL Cooking cookbook.")
        }
        if (root.optString("kind") != KIND) throw IllegalArgumentException("That file isn't a KL Cooking cookbook.")
        val arr = root.optJSONArray("recipes") ?: JSONArray()
        val out = ArrayList<Item>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val title = o.optString("title").trim()
            if (title.isEmpty()) continue
            val ing = ArrayList<Ingredient>()
            o.optJSONArray("ingredients")?.let { a ->
                for (k in 0 until a.length()) a.optJSONObject(k)?.let { ing += Ingredient(it.optString("amount"), it.optString("name")) }
            }
            if (ing.isEmpty()) o.optJSONArray("ingredientLines")?.let { a ->
                for (k in 0 until a.length()) a.optString(k).takeIf { it.isNotBlank() }?.let { ing += RecipeImport.splitIngredient(it) }
            }
            out += Item(
                title, o.optString("description"), o.optString("servings"), o.optInt("prepMin"), o.optInt("cookMin"),
                strings(o.optJSONArray("tags")), ing, strings(o.optJSONArray("steps")),
            )
        }
        return out
    }

    private fun strings(a: JSONArray?): List<String> =
        if (a == null) emptyList() else (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotEmpty() }

    fun toRecipe(i: Item, id: String): Recipe = Recipe(
        id = id, title = i.title, description = i.description, servings = i.servings,
        prepMin = i.prepMin, cookMin = i.cookMin, tags = i.tags, ingredients = i.ingredients,
        steps = i.steps.map { Step(it, RecipeImport.timerSeconds(it)) },
    )

    /** Everything in [recipes] as one cookbook file. Photos are not included. */
    fun export(recipes: List<Recipe>): String {
        val arr = JSONArray()
        recipes.sortedBy { it.title.lowercase() }.forEach { r ->
            arr.put(JSONObject().apply {
                put("title", r.title); put("description", r.description); put("servings", r.servings)
                put("prepMin", r.prepMin); put("cookMin", r.cookMin); put("tags", JSONArray(r.tags))
                put("ingredients", JSONArray().also { a -> r.ingredients.forEach { a.put(JSONObject().put("amount", it.amount).put("name", it.name)) } })
                put("steps", JSONArray(r.steps.map { it.text }))
            })
        }
        return JSONObject().put("kind", KIND).put("version", 1).put("recipes", arr).toString(1)
    }
}
