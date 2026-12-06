package com.klventures.klcooking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CookbookTest {
    private val json = javaClass.classLoader!!.getResourceAsStream("KL-Cookbook.json")!!.bufferedReader().readText()

    @Test fun parsesAll37Recipes() {
        val items = Cookbook.parse(json)
        assertEquals(37, items.size)
        assertTrue(items.all { it.title.isNotBlank() && it.tags.size == 1 })
        assertEquals(37, items.map { it.title.lowercase() }.toSet().size)
    }

    @Test fun crabCakesSplitCorrectly() {
        val c = Cookbook.parse(json).first { it.title == "Crab cakes" }
        assertEquals(12, c.ingredients.size)
        assertEquals("4 tbsp", c.ingredients[3].amount)
        assertEquals("2 lb", c.ingredients[4].amount)
        assertEquals(8, c.steps.size)
        assertEquals(listOf("Main meals"), c.tags)
    }

    @Test fun capitalCIsCups() {
        val e = Cookbook.parse(json).first { it.title == "Etouffee" }
        assertEquals("4 cup", e.ingredients.first { it.name.startsWith("onion") }.amount)
        val w = Cookbook.parse(json).first { it.title == "Whiskey sauce" }
        assertEquals("1 cup", w.ingredients[0].amount)
    }

    @Test fun timersFoundInSteps() {
        val r = Cookbook.toRecipe(Cookbook.parse(json).first { it.title == "Birria tacos" }, "x")
        assertTrue(r.steps.any { it.timerSec >= 3 * 3600 })
    }

    @Test fun exportThenParseRoundTrips() {
        val r = Recipe(id = "1", title = "Soup", tags = listOf("Sides"), servings = "4", prepMin = 5, cookMin = 20,
            ingredients = listOf(Ingredient("2 cups", "water")), steps = listOf(Step("Boil 10 minutes.")))
        val back = Cookbook.parse(Cookbook.export(listOf(r)))
        assertEquals(1, back.size)
        assertEquals("2 cups", back[0].ingredients[0].amount)
        assertEquals("Boil 10 minutes.", back[0].steps[0])
        assertEquals(20, back[0].cookMin)
    }

    @Test fun rejectsOtherFiles() {
        try { Cookbook.parse("""{"hello":1}"""); fail() } catch (e: IllegalArgumentException) { assertTrue(e.message!!.contains("cookbook")) }
        try { Cookbook.parse("not json"); fail() } catch (e: IllegalArgumentException) { }
    }
}
