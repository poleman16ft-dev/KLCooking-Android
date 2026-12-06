package com.klventures.klcooking

import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** What the importer found. Nothing here touches a recipe until the user taps Apply. */
data class ParsedRecipe(
    val title: String = "",
    val description: String = "",
    val servings: String = "",
    val prepMin: Int = 0,
    val cookMin: Int = 0,
    val tags: List<String> = emptyList(),
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<Step> = emptyList(),
    val imageUrl: String? = null,
    /** One entry per step (same order): that step's photo web address, or null. */
    val stepImageUrls: List<String?> = emptyList(),
    val sourceUrl: String = "",
    val author: String = "",
) {
    val isEmpty get() = title.isBlank() && ingredients.isEmpty() && steps.isEmpty()
    val timerCount get() = steps.count { it.timerSec > 0 }
}

/** Parsed result plus the cover photo (already shrunk and saved locally) when a link had one. */
data class Imported(
    val parsed: ParsedRecipe,
    val cover: Photo? = null,
    val fromLink: Boolean = false,
    /** Downloaded step photos, same order as parsed.steps (null where a step has none). */
    val stepPhotos: List<Photo?> = emptyList(),
)

object RecipeImport {

    // ---------------------------------------------------------------- entry points

    /** If the pasted text is basically just one web address, return it. */
    fun extractUrl(text: String): String? {
        val urls = Regex("https?://[^\\s<>\"']+").findAll(text).map { it.value.trimEnd('.', ',', ')', ';') }.toList()
        if (urls.size != 1) return null
        val rest = text.replace(urls[0], "").trim()
        return if (rest.length < 150) urls[0] else null
    }

    fun parseText(raw: String): ParsedRecipe = TextParser.parse(raw)

    // ---------------------------------------------------------------- numbers / times

    private const val FR = "½¼¾⅓⅔⅛⅜⅝⅞"
    private val NUM = "(?:\\d+\\s+\\d+/\\d+|\\d+/\\d+|\\d+(?:[.,]\\d+)?\\s?[$FR]?|[$FR])"
    private val QTY = "$NUM(?:\\s*(?:-|–|—|to)\\s*$NUM)?"
    private const val UNITS = "cups?|tablespoons?|tbsps?\\.?|tbs\\.?|teaspoons?|tsps?\\.?|ounces?|oz\\.?|fl\\.? oz\\.?|pounds?|lbs?\\.?|" +
        "grams?|g|kilograms?|kg|milliliters?|millilitres?|ml|liters?|litres?|l|pints?|quarts?|gallons?|cloves?|cans?|jars?|" +
        "packages?|pkgs?\\.?|packets?|sticks?|slices?|pieces?|pinch(?:es)?|dash(?:es)?|bunch(?:es)?|sprigs?|heads?|stalks?|" +
        "ears?|fillets?|handfuls?|splash(?:es)?|drizzles?|knobs?"
    private val INGREDIENT_RE = Regex(
        "^\\s*($QTY)\\s*(\\((?:[^)]*)\\))?\\s*($UNITS)?\\b\\.?\\s*(?:of\\s+)?(.*)$", RegexOption.IGNORE_CASE
    )
    private val WORD_QTY_RE = Regex(
        "^\\s*(pinch(?:es)?|dash(?:es)?|handful|splash|drizzle|knob|bunch|sprig)(?:\\s+of)?\\s+(.+)$", RegexOption.IGNORE_CASE
    )

    private val SHORT_UNIT = Regex("^(\\s*$QTY)\\s*(Tb|[TtCc#])(?=\\s)")

    /** Kitchen shorthand: "4T parsley" -> "4 tbsp parsley", "1t salt" -> "1 tsp salt", "1C milk" -> "1 cup milk", "2# crab" -> "2 lb crab". */
    fun normUnits(line: String): String = SHORT_UNIT.replace(line) {
        val u = when (it.groupValues[2]) { "T", "Tb" -> "tbsp"; "t" -> "tsp"; "C", "c" -> "cup"; else -> "lb" }
        "${it.groupValues[1].trim()} $u"
    }

    /** "1 1/2 cups flour, sifted" -> amount "1 1/2 cups", name "flour, sifted". */
    fun splitIngredient(line: String): Ingredient {
        val s = normUnits(line.trim())
        WORD_QTY_RE.find(s)?.let {
            return Ingredient(it.groupValues[1].replaceFirstChar(Char::uppercase), it.groupValues[2].trim())
        }
        val m = INGREDIENT_RE.find(s) ?: return Ingredient("", s)
        val qty = m.groupValues[1].trim()
        val paren = m.groupValues[2].trim()
        val unit = m.groupValues[3].trim()
        val name = m.groupValues[4].trim().trimStart(',', '-', '–').trim()
        if (name.isEmpty()) return Ingredient("", s)
        // "2 3 cups" style accidents, or a number that is really part of a name ("7 Up", "5-spice")
        if (unit.isEmpty() && paren.isEmpty() && name.firstOrNull()?.isLetter() != true) return Ingredient("", s)
        val amount = listOf(qty, paren, unit).filter { it.isNotEmpty() }.joinToString(" ")
        return Ingredient(amount, name)
    }

    private val DUR_RE = Regex(
        "(\\d+(?:\\.\\d+)?)\\s*(hours?|hrs?|h|minutes?|mins?|m)(?![a-z])", RegexOption.IGNORE_CASE
    )

    /** "1 hr 30 min", "45 minutes", "1h30m", "PT1H30M" -> minutes. 0 when nothing recognisable. */
    fun parseDurationMinutes(text: String): Int {
        val s = text.trim()
        Regex("^P(?:(\\d+)D)?T?(?:(\\d+)H)?(?:(\\d+)M)?(?:(\\d+)S)?$", RegexOption.IGNORE_CASE).find(s)?.let {
            val d = it.groupValues[1].toIntOrNull() ?: 0
            val h = it.groupValues[2].toIntOrNull() ?: 0
            val m = it.groupValues[3].toIntOrNull() ?: 0
            return d * 1440 + h * 60 + m
        }
        var total = 0.0
        DUR_RE.findAll(s).forEach {
            val v = it.groupValues[1].toDouble()
            total += if (it.groupValues[2].lowercase().startsWith("h")) v * 60 else v
        }
        return total.roundToInt()
    }

    private val SEC_RE = Regex(
        "(\\d+(?:\\.\\d+)?)(?:\\s*(?:-|–|—|to)\\s*(\\d+(?:\\.\\d+)?))?\\s*(hours?|hrs?|minutes?|mins?|seconds?|secs?)\\b",
        RegexOption.IGNORE_CASE,
    )
    private val HR_MIN_RE = Regex("(\\d+)\\s*(?:hours?|hrs?)\\s*(?:and\\s*)?(\\d+)\\s*(?:minutes?|mins?)", RegexOption.IGNORE_CASE)

    /** The first cooking time mentioned in a step, in seconds (lower end of a range), or 0. */
    fun timerSeconds(step: String): Int {
        HR_MIN_RE.find(step)?.let { return it.groupValues[1].toInt() * 3600 + it.groupValues[2].toInt() * 60 }
        val m = SEC_RE.find(step) ?: return 0
        val v = m.groupValues[1].toDouble()
        val unit = m.groupValues[3].lowercase()
        val secs = when {
            unit.startsWith("h") -> v * 3600
            unit.startsWith("m") -> v * 60
            else -> v
        }.roundToInt()
        return if (secs in 5..(12 * 3600)) secs else 0
    }

    // ---------------------------------------------------------------- web page (schema.org JSON-LD)

    /**
     * Reads the recipe from a web page. First choice is the structured recipe data nearly every recipe site embeds
     * (schema.org JSON-LD); next the older "microdata" markup; last the page's own title, description and picture.
     * [pageUrl] (when known) is used to make picture addresses complete and is kept as the source link.
     */
    fun parseHtml(html: String, pageUrl: String = ""): ParsedRecipe? {
        val scripts = Regex(
            "<script[^>]*type\\s*=\\s*[\"']application/ld\\+json[\"'][^>]*>(.*?)</script>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        ).findAll(html)
        var best: ParsedRecipe? = null
        for (sc in scripts) {
            val body = sc.groupValues[1].trim().removePrefix("<!--").removeSuffix("-->").trim()
            val parsed: Any? = try {
                if (body.startsWith("[")) JSONArray(body) else JSONObject(body)
            } catch (e: Exception) { null }
            val node = findRecipeNode(parsed) ?: continue
            val r = fromJsonLd(node)
            if (best == null || (r.ingredients.size + r.steps.size) > (best.ingredients.size + best.steps.size)) best = r
        }
        val meta = pageMeta(html)
        var r = best
        if (r == null || (r.ingredients.isEmpty() && r.steps.isEmpty())) {
            microdata(html)?.let { m -> r = if (r == null) m else r!!.copy(ingredients = m.ingredients, steps = m.steps) }
        }
        val cur = r ?: return null
        val image = cur.imageUrl ?: meta["og:image"] ?: meta["twitter:image"]
        return finish(
            cur.copy(
                title = cur.title.ifBlank { meta["og:title"].orEmpty() },
                description = cur.description.ifBlank { meta["og:description"] ?: meta["description"] ?: "" },
                imageUrl = image,
            ),
            pageUrl,
        )
    }

    /** Make picture addresses complete, add the source line to the description, line up step pictures. */
    private fun finish(r: ParsedRecipe, pageUrl: String): ParsedRecipe {
        fun abs(u: String?): String? {
            if (u.isNullOrBlank()) return null
            return try { if (pageUrl.isNotBlank()) java.net.URI(pageUrl).resolve(u.trim()).toString() else u.trim() } catch (e: Exception) { u.trim() }
        }
        val stepImgs = r.steps.indices.map { abs(r.stepImageUrls.getOrNull(it)) }
        val extra = buildList {
            if (r.author.isNotBlank()) add("By ${r.author}")
            if (pageUrl.isNotBlank()) add("Source: $pageUrl")
        }.joinToString(" · ")
        val desc = (r.description.trim() + (if (extra.isNotEmpty()) "\n\n$extra" else "")).trim()
        return r.copy(
            description = desc.take(1200), imageUrl = abs(r.imageUrl), stepImageUrls = stepImgs,
            sourceUrl = pageUrl,
        )
    }

    private fun pageMeta(html: String): Map<String, String> {
        val out = HashMap<String, String>()
        Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).forEach { m ->
            val tag = m.value
            val key = Regex("(?:property|name)\\s*=\\s*[\"']([^\"']+)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)?.lowercase()
            val value = Regex("content\\s*=\\s*[\"']([^\"']*)[\"']", RegexOption.IGNORE_CASE).find(tag)?.groupValues?.get(1)
            if (key != null && value != null && key !in out) out[key] = decodeEntities(value).trim()
        }
        return out
    }

    /** Older schema.org markup written into the page itself (itemprop="recipeIngredient" and friends). */
    private fun microdata(html: String): ParsedRecipe? {
        fun items(prop: String): List<String> =
            Regex("<([a-z0-9]+)\\b[^>]*itemprop\\s*=\\s*[\"']$prop[\"'][^>]*>(.*?)</\\1>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .findAll(html).map { decodeEntities(stripTags(it.groupValues[2])).replace(Regex("\\s+"), " ").trim() }
                .filter { it.isNotEmpty() }.toList()
        val ing = (items("recipeIngredient") + items("ingredients")).distinct()
        val steps = items("recipeInstructions").flatMap { it.split(Regex("(?<=[.!?])\\s+(?=\\d+[.)]\\s)")) }.map { it.trim() }.filter { it.isNotEmpty() }
        if (ing.isEmpty() && steps.isEmpty()) return null
        return ParsedRecipe(
            title = items("name").firstOrNull().orEmpty(),
            ingredients = ing.map(::splitIngredient),
            steps = steps.map { Step(it.replace(Regex("^\\d+[.)]\\s*"), ""), timerSeconds(it)) },
        )
    }

    private fun isRecipeType(o: JSONObject): Boolean {
        val t = o.opt("@type")
        return when (t) {
            is String -> t.equals("Recipe", true)
            is JSONArray -> (0 until t.length()).any { t.optString(it).equals("Recipe", true) }
            else -> false
        }
    }

    private fun findRecipeNode(n: Any?): JSONObject? {
        when (n) {
            is JSONObject -> {
                if (isRecipeType(n)) return n
                n.optJSONArray("@graph")?.let { g -> findRecipeNode(g)?.let { return it } }
                (n.opt("mainEntity") as? JSONObject)?.let { m -> findRecipeNode(m)?.let { return it } }
            }
            is JSONArray -> for (i in 0 until n.length()) findRecipeNode(n.opt(i))?.let { return it }
        }
        return null
    }

    private fun strings(v: Any?): List<String> = when (v) {
        is String -> listOf(v)
        is JSONArray -> (0 until v.length()).flatMap { strings(v.opt(it)) }
        is JSONObject -> listOfNotNull(v.optString("name").ifEmpty { null })
        else -> emptyList()
    }

    private fun fromJsonLd(o: JSONObject): ParsedRecipe {
        fun clean(s: String) = decodeEntities(stripTags(s)).replace(Regex("[ \\t]+"), " ").trim()

        val ingredients = strings(o.opt("recipeIngredient")).map { clean(it) }.filter { it.isNotEmpty() }.map(::splitIngredient)

        val steps = mutableListOf<String>()
        val stepImgs = mutableListOf<String?>()
        fun imageOf(v: Any?): String? = when (v) {
            is String -> v.ifBlank { null }
            is JSONArray -> (0 until v.length()).firstNotNullOfOrNull { imageOf(v.opt(it)) }
            is JSONObject -> (v.optString("url").ifEmpty { v.optString("contentUrl") }).ifEmpty { null }
            else -> null
        }
        fun addInstruction(v: Any?, inheritedImage: String? = null) {
            when (v) {
                is String -> clean(v.replace(Regex("(?i)<br\\s*/?>|</p>|</li>"), "\n")).split('\n')
                    .map { it.trim() }.filter { it.isNotEmpty() }.forEach { steps += it; stepImgs += inheritedImage }
                is JSONArray -> for (i in 0 until v.length()) addInstruction(v.opt(i), inheritedImage)
                is JSONObject -> {
                    if (v.has("itemListElement")) addInstruction(v.opt("itemListElement"), imageOf(v.opt("image")) ?: inheritedImage)
                    else {
                        val before = steps.size
                        addInstruction(v.optString("text").ifEmpty { v.optString("name") }, null)
                        val img = imageOf(v.opt("image")) ?: inheritedImage
                        if (img != null && steps.size > before) stepImgs[before] = img
                    }
                }
            }
        }
        addInstruction(o.opt("recipeInstructions"))

        var prep = parseDurationMinutes(o.optString("prepTime"))
        var cook = parseDurationMinutes(o.optString("cookTime"))
        val total = parseDurationMinutes(o.optString("totalTime"))
        if (prep == 0 && cook == 0 && total > 0) cook = total

        val yieldText = strings(o.opt("recipeYield")).let { l -> l.firstOrNull { it.any(Char::isDigit) } ?: l.firstOrNull() }.orEmpty()
        val servings = Regex("\\d+").find(yieldText)?.value ?: clean(yieldText)

        val tags = (strings(o.opt("recipeCategory")) + strings(o.opt("recipeCuisine")) +
            strings(o.opt("keywords")).flatMap { it.split(",") })
            .map { clean(it) }.filter { it.isNotEmpty() && it.length <= 24 }
            .distinctBy { it.lowercase() }.take(6)

        val image = imageOf(o.opt("image"))
        val author = when (val a = o.opt("author")) {
            is String -> a
            is JSONObject -> a.optString("name")
            is JSONArray -> (0 until a.length()).mapNotNull { (a.opt(it) as? JSONObject)?.optString("name") ?: (a.opt(it) as? String) }.joinToString(", ")
            else -> ""
        }.let { clean(it) }
        val nutrition = (o.opt("nutrition") as? JSONObject)?.let { n ->
            listOf("calories" to "calories", "proteinContent" to "protein", "carbohydrateContent" to "carbs", "fatContent" to "fat")
                .mapNotNull { (k, label) ->
                    n.optString(k).takeIf { it.isNotBlank() }?.let { v ->
                        if (k == "calories") clean(v).let { c -> if (c.any(Char::isLetter)) c else "$c calories" } else "${clean(v)} $label"
                    }
                }.takeIf { it.isNotEmpty() }?.joinToString(", ")
        }
        val descr = listOf(clean(o.optString("description")).take(500), nutrition?.let { "Nutrition (per serving): $it" }.orEmpty())
            .filter { it.isNotBlank() }.joinToString("\n\n")

        return ParsedRecipe(
            title = clean(o.optString("name")),
            description = descr,
            servings = servings,
            prepMin = prep, cookMin = cook,
            tags = tags,
            ingredients = ingredients,
            steps = steps.map { Step(it, timerSeconds(it)) },
            imageUrl = image,
            stepImageUrls = stepImgs.toList(),
            author = author,
        )
    }

    private fun stripTags(s: String) = s.replace(Regex("<[^>]+>"), "")

    fun decodeEntities(s: String): String {
        var t = s
        mapOf("&amp;" to "&", "&lt;" to "<", "&gt;" to ">", "&quot;" to "\"", "&apos;" to "'", "&#39;" to "'",
            "&#x27;" to "'", "&nbsp;" to " ", "&rsquo;" to "\u2019", "&lsquo;" to "\u2018", "&ndash;" to "\u2013",
            "&mdash;" to "\u2014", "&deg;" to "\u00b0", "&frac12;" to "\u00bd", "&frac14;" to "\u00bc", "&frac34;" to "\u00be")
            .forEach { (k, v) -> t = t.replace(k, v) }
        t = Regex("&#(\\d+);").replace(t) { it.groupValues[1].toIntOrNull()?.let { c -> String(Character.toChars(c)) } ?: it.value }
        t = Regex("&#x([0-9a-fA-F]+);").replace(t) { it.groupValues[1].toIntOrNull(16)?.let { c -> String(Character.toChars(c)) } ?: it.value }
        return t
    }

    // ---------------------------------------------------------------- pasted text

    private object TextParser {
        private val NOISE = Regex(
            "^(print(\\s+recipe)?|pin(\\s+recipe)?|save(\\s+recipe)?|jump to recipe|jump to video|rate(\\s+this\\s+recipe)?|share|email|" +
                "leave a (comment|review)|comments?|reviews?|advertisement|skip to (content|main content)|" +
                "[\\d.,]+\\s*(stars?|ratings?|reviews?|votes?|comments?)|from\\s+\\d+\\s+(votes?|ratings?)|[★☆⭐ ]+|recipe video|watch the video|" +
                "print|home|menu|search|subscribe|follow me)\\s*[:.!]*$",
            RegexOption.IGNORE_CASE,
        )
        private val ING_HDR = Regex("^(the\\s+)?(ingredients?|what you.?ll need|you.?ll need|shopping list)\\b[^.]{0,20}$", RegexOption.IGNORE_CASE)
        private val STEP_HDR = Regex(
            "^(the\\s+)?(instructions?|directions?|method|steps?|preparation|how to make( it)?|procedure|cooking instructions)\\b[^.]{0,20}$",
            RegexOption.IGNORE_CASE,
        )
        private val NOTES_HDR = Regex("^(recipe\\s+|cook'?s\\s+)?(notes?|tips?|tips and tricks|chef'?s notes?)\\s*[:]?$", RegexOption.IGNORE_CASE)
        private val SKIP_HDR = Regex(
            "^(nutrition( facts| information| info)?|nutritional (information|facts)|equipment|tools|related( recipes)?|you might also like|" +
                "more recipes|storage|reviews?|comments?|about the author|frequently asked questions|faqs?)\\s*[:]?$",
            RegexOption.IGNORE_CASE,
        )
        private val SUB_HDR = Regex("^(for (the )?[^:]{2,40}|[A-Za-z][A-Za-z ]{1,30}):$")
        // "1. Cut", "2) Cut", "Step 3: Cut" and also "4.Cut" with no space (notes apps often paste it that way). "1.5 cups" is not a step number.
        private val NUMBERING = Regex("^\\s*(?:step\\s*)?\\d{1,2}\\s*(?:[.):\\-–]\\s+|[.):](?=[A-Za-z]))", RegexOption.IGNORE_CASE)
        private val ACTION = Regex(
            "^(cut|chop|place|put|drizzle|heat|preheat|mix|stir|add|combine|whisk|bake|roast|cook|boil|simmer|bring|blend|move|pour|season|" +
                "slice|dice|mince|peel|wash|rinse|drain|toss|fold|spread|transfer|remove|serve|let|set|cover|reduce|saut[eé]|fry|grill|knead|" +
                "rest|cool|chill|top|finish|melt|beat|cream|sift|marinate|save|stuff|brush|sprinkle|squeeze|mash|puree|purée|strain|garnish|whip)\\b",
            RegexOption.IGNORE_CASE,
        )
        private val BARE_NUMBER = Regex("^\\s*(?:step\\s*)?\\d{1,2}\\s*[.):]?\\s*$", RegexOption.IGNORE_CASE)
        private val QTY_START = Regex("^\\s*(?:$QTY|pinch|dash|handful|splash)\\b", RegexOption.IGNORE_CASE)
        private val QTY_START_FR = Regex("^\\s*[$FR]")

        private val META = Regex(
            "(prep(?:aration)?(?:\\s+time)?|cook(?:ing)?(?:\\s+time)?|total(?:\\s+time)?|ready\\s+in|active\\s+time)\\s*:\\s*([^|•·;]+?)(?=\\s{2,}|\\s*[|•·;]|\\s+(?:prep|cook|total|serves|servings|yield|makes)\\b|$)|" +
                "(prep(?:aration)?|cook(?:ing)?|total)\\s+time\\s+(\\d[^|•·;]*?)(?=\\s{2,}|\\s*[|•·;]|\\s+(?:prep|cook|total|serves|servings|yield|makes)\\b|$)|" +
                "(serves|servings?|yields?|makes|portions?)\\s*:?\\s*(\\d[^|•·;]*?)(?=\\s{2,}|\\s*[|•·;]|\\s+(?:prep|cook|total)\\b|$)|" +
                "(course|cuisine|category)\\s*:\\s*([^|•·;]+)",
            RegexOption.IGNORE_CASE,
        )

        private class Meta(var prep: Int = 0, var cook: Int = 0, var total: Int = 0, var servings: String = "", val tags: MutableList<String> = mutableListOf())

        private fun clean(line: String): String {
            var s = line.replace("\u00a0", " ").trim()
            s = s.replace(Regex("^#{1,6}\\s*"), "")
            s = s.replace(Regex("^[\\-*•·▪■□☐▢◦‣✔✓–—]+\\s+"), "")
            s = s.replace(Regex("^[☐▢□]\\s*"), "")
            s = s.replace("**", "").replace("__", "")
            s = s.replace(Regex("^\\*+|\\*+$"), "")
            return s.trim()
        }

        private fun readMeta(s: String, m: Meta): Boolean {
            if (s.length > 160) return false
            var found = false
            var lastEnd = 0
            META.findAll(s).forEach { r ->
                val gap = s.substring(lastEnd, r.range.first).trim(' ', '|', '\u2022', '\u00b7', ';', ',')
                if (gap.isNotEmpty()) return@forEach   // "...this recipe makes 12 cookies" is prose, not a label
                lastEnd = r.range.last + 1
                val g = r.groupValues
                val (label, value) = when {
                    g[1].isNotEmpty() -> g[1] to g[2]
                    g[3].isNotEmpty() -> g[3] to g[4]
                    g[5].isNotEmpty() -> g[5] to g[6]
                    else -> g[7] to g[8]
                }
                val l = label.lowercase().trim()
                val v = value.trim().trimEnd('.', ',')
                when {
                    l.startsWith("prep") || l.startsWith("active") -> m.prep = parseDurationMinutes(v)
                    l.startsWith("cook") -> m.cook = parseDurationMinutes(v)
                    l.startsWith("total") || l.startsWith("ready") -> m.total = parseDurationMinutes(v)
                    l.startsWith("serv") || l.startsWith("yield") || l.startsWith("make") || l.startsWith("portion") ->
                        m.servings = Regex("\\d+(?:\\s*(?:-|–|to)\\s*\\d+)?").find(v)?.value ?: v
                    else -> if (v.length <= 24) m.tags += v
                }
                found = true
            }
            return found
        }

        private enum class Sec { HEAD, ING, STEPS, NOTES, SKIP }

        fun parse(raw: String): ParsedRecipe {
            val lines = raw.replace("\r", "").split('\n').map { clean(it) }
            val meta = Meta()
            var sec = Sec.HEAD
            var sawHeader = false
            var sawIngHeader = false
            var title = ""
            val head = mutableListOf<String>()
            val ing = mutableListOf<String>()
            val steps = mutableListOf<String>()
            val notes = mutableListOf<String>()
            var pendingNumber = false

            for (line in lines) {
                if (line.isEmpty()) { continue }
                if (NOISE.matches(line)) continue
                val noColon = line.trimEnd(':', ' ')

                if (sec == Sec.HEAD && readMeta(line, meta)) continue

                // section headers
                when {
                    ING_HDR.matches(noColon) && !QTY_START.containsMatchIn(noColon) -> { sec = Sec.ING; sawHeader = true; sawIngHeader = true; continue }
                    STEP_HDR.matches(noColon) -> { sec = Sec.STEPS; sawHeader = true; pendingNumber = false; continue }
                    NOTES_HDR.matches(noColon) -> { sec = Sec.NOTES; sawHeader = true; continue }
                    SKIP_HDR.matches(noColon) -> { sec = Sec.SKIP; sawHeader = true; continue }
                }


                when (sec) {
                    Sec.HEAD -> {
                        if (title.isEmpty() && head.isEmpty() && line.length <= 110 && !QTY_START.containsMatchIn(line) && !NUMBERING.containsMatchIn(line)) {
                            title = line.replace(Regex("^recipe\\s*:\\s*", RegexOption.IGNORE_CASE), "").trimEnd(':')
                        } else head += line
                    }
                    Sec.ING -> {
                        if (SUB_HDR.matches(line) && line.none(Char::isDigit)) continue
                        if (STEP_HDR.matches(line.trimEnd(':'))) continue
                        ing += line
                    }
                    Sec.STEPS -> {
                        if (BARE_NUMBER.matches(line)) { pendingNumber = true; continue }
                        if (SUB_HDR.matches(line) && line.length < 40) continue
                        pendingNumber = false
                        steps += line.replace(NUMBERING, "").trim()
                    }
                    Sec.NOTES -> notes += line
                    Sec.SKIP -> {}
                }
            }

            // No headers: work out ingredients vs steps from the shape of each line
            var description = ""
            if (!sawHeader || (!sawIngHeader && ing.isEmpty() && head.isNotEmpty())) {
                var phase = 0 // 0 = description, 1 = ingredients, 2 = steps
                val extraSteps = steps.toList()
                steps.clear()
                for (l0 in head) {
                    val l = normUnits(l0)
                    val isNumbered = NUMBERING.containsMatchIn(l)
                    val looksIngredient = !isNumbered && (QTY_START.containsMatchIn(l) || QTY_START_FR.containsMatchIn(l)) &&
                        l.length <= 100 && l.split(" ").size <= 16
                    when {
                        phase < 2 && looksIngredient -> { phase = 1; ing += l }
                        phase == 1 && !looksIngredient && l.length < 40 && !l.endsWith(".") && !isNumbered &&
                            !ACTION.containsMatchIn(l) -> ing += l // "salt and pepper", but not "Cut onion and tomatoes in half"
                        phase == 0 && !looksIngredient && !isNumbered && l.length < 200 && ing.isEmpty() && steps.isEmpty() && description.isEmpty() &&
                            !l.contains(". ") -> description = l
                        else -> { phase = 2; steps += l.replace(NUMBERING, "").trim() }
                    }
                }
                steps += extraSteps
                head.clear()
            } else {
                description = head.joinToString(" ").take(500)
            }
            if (description.isEmpty() && head.isNotEmpty()) description = head.joinToString(" ").take(500)
            if (notes.isNotEmpty()) {
                val n = notes.joinToString(" ").take(600)
                description = if (description.isEmpty()) "Notes: $n" else "$description\n\nNotes: $n"
            }

            // a single long paragraph of instructions -> one step per sentence
            var stepList: List<String> = steps.filter { it.isNotBlank() }
            if (stepList.size == 1 && stepList[0].length > 180) {
                stepList = stepList[0].split(Regex("(?<=[.!?])\\s+(?=[A-Z])")).map { it.trim() }.filter { it.isNotEmpty() }
            }

            if (meta.prep == 0 && meta.cook == 0 && meta.total > 0) meta.cook = meta.total

            return ParsedRecipe(
                title = title,
                description = description,
                servings = meta.servings,
                prepMin = meta.prep, cookMin = meta.cook,
                tags = meta.tags.distinctBy { it.lowercase() }.take(6),
                ingredients = ing.filter { it.isNotBlank() }.map(::splitIngredient),
                steps = stepList.map { Step(it, timerSeconds(it)) },
            )
        }
    }
}
