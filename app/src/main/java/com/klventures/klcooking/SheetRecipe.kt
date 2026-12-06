package com.klventures.klcooking

/**
 * Turns the cells of a Google Sheet into a recipe. Understands three layouts:
 *  1. Columns with headers in one row ("Ingredients" next to "Steps", optionally "Amount" and "Unit" columns).
 *  2. Rows of "Title / Servings / Prep time / Cook time / Description / Tags" with the value beside the name.
 *  3. Anything else read top to bottom like pasted text, with "Ingredients" and "Instructions" heading cells.
 */
object SheetRecipe {
    private val ING_H = Regex("^(?:ingredients?(?: list)?)$", RegexOption.IGNORE_CASE)
    private val STEP_H = Regex("^(?:steps?|instructions?|directions?|method|preparation|procedure)$", RegexOption.IGNORE_CASE)
    private val AMT_H = Regex("^(?:amounts?|quantity|quantities|qty|measure(?:ment)?s?)$", RegexOption.IGNORE_CASE)
    private val UNIT_H = Regex("^units?$", RegexOption.IGNORE_CASE)
    private val NUMBERING = Regex("^\\s*(?:step\\s*)?\\d{1,2}\\s*(?:[.):\\-–]\\s+|[.):](?=[A-Za-z]))", RegexOption.IGNORE_CASE)
    private val META_KEYS = mapOf(
        "title" to "title", "name" to "title", "recipe" to "title", "recipe name" to "title",
        "servings" to "servings", "serves" to "servings", "yield" to "servings", "makes" to "servings",
        "prep time" to "prep", "prep" to "prep", "preparation time" to "prep",
        "cook time" to "cook", "cook" to "cook", "cooking time" to "cook",
        "description" to "description", "notes" to "description", "about" to "description", "summary" to "description",
        "tags" to "tags", "category" to "tags", "cuisine" to "tags",
    )

    fun gid(link: String): String? = Regex("[#&?]gid=(\\d+)").find(link)?.groupValues?.get(1)

    private fun norm(rows: List<List<String>>): List<List<String>> =
        rows.map { r -> r.map { it.replace(" ", " ").trim() } }

    /** True for the KL setup sheet (Setting / Value with api_key or web_address rows), which is not a recipe. */
    fun isSetupSheet(rows: List<List<String>>): Boolean {
        val n = norm(rows)
        return n.any { it.firstOrNull()?.lowercase() in setOf("api_key", "web_address", "package_name", "sha1") }
    }

    fun parse(rows: List<List<String>>): ParsedRecipe? {
        val n = norm(rows)
        return fromColumns(n) ?: fromRows(n)
    }

    private fun key(s: String) = s.lowercase().trimEnd(':').trim()

    private fun applyMeta(p: ParsedRecipe, meta: Map<String, String>): ParsedRecipe {
        fun mins(s: String?) = s?.let { RecipeImport.parseDurationMinutes(it).takeIf { m -> m > 0 } ?: it.trim().toIntOrNull() } ?: 0
        return p.copy(
            title = meta["title"]?.takeIf { it.isNotBlank() } ?: p.title,
            servings = meta["servings"]?.let { Regex("\\d+").find(it)?.value ?: it } ?: p.servings,
            prepMin = mins(meta["prep"]).takeIf { it > 0 } ?: p.prepMin,
            cookMin = mins(meta["cook"]).takeIf { it > 0 } ?: p.cookMin,
            description = meta["description"]?.takeIf { it.isNotBlank() } ?: p.description,
            tags = meta["tags"]?.split(",", ";")?.map { it.trim() }?.filter { it.isNotEmpty() }?.take(6) ?: p.tags,
        )
    }

    private fun metaFrom(rows: List<List<String>>): Map<String, String> {
        val m = HashMap<String, String>()
        for (r in rows) {
            val cells = r.filter { it.isNotEmpty() }
            if (cells.size >= 2) META_KEYS[key(cells[0])]?.let { k -> if (k !in m) m[k] = cells[1] }
        }
        return m
    }

    // ---- layout 1: header row with an Ingredients column and a Steps column
    private fun fromColumns(rows: List<List<String>>): ParsedRecipe? {
        for ((ri, r) in rows.withIndex()) {
            val ingCols = r.indices.filter { ING_H.matches(r[it]) }
            val stepCols = r.indices.filter { STEP_H.matches(r[it]) }
            if (ingCols.isEmpty() || stepCols.isEmpty()) continue
            val below = rows.drop(ri + 1)
            fun col(c: Int) = below.map { it.getOrElse(c) { "" } }
            val ingCol = ingCols.first()
            // a "Step | Instruction" pair: take the column with the most text
            val stepCol = stepCols.maxByOrNull { c -> col(c).sumOf { it.length } } ?: continue
            val amtCol = r.indices.firstOrNull { AMT_H.matches(r[it]) }
            val unitCol = r.indices.firstOrNull { UNIT_H.matches(r[it]) }
            val ingredients = below.mapNotNull { row ->
                val name = row.getOrElse(ingCol) { "" }
                if (name.isEmpty()) return@mapNotNull null
                val amount = listOfNotNull(amtCol?.let { row.getOrElse(it) { "" } }, unitCol?.let { row.getOrElse(it) { "" } })
                    .filter { it.isNotEmpty() }.joinToString(" ")
                if (amount.isEmpty()) RecipeImport.splitIngredient(name) else Ingredient(amount, name)
            }
            val steps = col(stepCol).filter { it.isNotEmpty() }.map { NUMBERING.replace(it, "").trim() }.filter { it.isNotEmpty() }
            if (ingredients.isEmpty() && steps.isEmpty()) continue
            val above = rows.take(ri)
            val title = metaFrom(above)["title"]
                ?: above.firstNotNullOfOrNull { row -> row.firstOrNull { it.isNotEmpty() }?.takeIf { META_KEYS[key(it)] == null } }.orEmpty()
            val base = ParsedRecipe(
                title = title, ingredients = ingredients,
                steps = steps.map { Step(it, RecipeImport.timerSeconds(it)) },
            )
            return applyMeta(base, metaFrom(above))
        }
        return null
    }

    // ---- layouts 2 and 3: name/value rows plus text read top to bottom
    private fun fromRows(rows: List<List<String>>): ParsedRecipe? {
        val meta = HashMap<String, String>()
        val lines = ArrayList<String>()
        for (r in rows) {
            val cells = r.filter { it.isNotEmpty() }
            if (cells.isEmpty()) { lines += ""; continue }
            val k = if (cells.size >= 2) META_KEYS[key(cells[0])] else null
            if (k != null && cells[0].length <= 20) { if (k !in meta) meta[k] = cells[1]; continue }
            lines += cells.joinToString(" ")
        }
        val text = lines.joinToString("\n").trim()
        if (text.isEmpty()) return null
        val parsed = RecipeImport.parseText(text)
        if (parsed.ingredients.isEmpty() && parsed.steps.isEmpty()) return null
        return applyMeta(parsed, meta)
    }
}
