package com.klventures.klcooking

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SheetRecipeTest {
    private val link = "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit#gid=222"

    @Test fun gidFromLink() {
        assertEquals("222", SheetRecipe.gid(link))
        assertNull(SheetRecipe.gid("https://docs.google.com/spreadsheets/d/abc/edit"))
    }

    @Test fun columnLayout() {
        val rows = listOf(
            listOf("Pasta Sauce"),
            listOf("Servings", "4"),
            listOf("Prep time", "10 min"),
            listOf("Cook time", "30 min"),
            listOf(),
            listOf("Amount", "Unit", "Ingredients", "Steps"),
            listOf("7", "", "Roma tomatoes", "1. Boil the tomatoes for 5 minutes."),
            listOf("2", "tbsp", "olive oil", "2. Blend until smooth."),
            listOf("", "", "salt", "Simmer 20 minutes."),
        )
        val p = SheetRecipe.parse(rows)!!
        assertEquals("Pasta Sauce", p.title)
        assertEquals("4", p.servings)
        assertEquals(10, p.prepMin)
        assertEquals(30, p.cookMin)
        assertEquals(3, p.ingredients.size)
        assertEquals("7", p.ingredients[0].amount)
        assertEquals("Roma tomatoes", p.ingredients[0].name)
        assertEquals("2 tbsp", p.ingredients[1].amount)
        assertEquals(3, p.steps.size)
        assertEquals("Boil the tomatoes for 5 minutes.", p.steps[0].text)
        assertEquals(300, p.steps[0].timerSec)
    }

    @Test fun columnLayoutWithoutAmountColumnSplitsIngredient() {
        val rows = listOf(
            listOf("Ingredients", "Instructions"),
            listOf("2 cups flour", "Mix everything."),
            listOf("1 tsp salt", "Bake 30 minutes."),
        )
        val p = SheetRecipe.parse(rows)!!
        assertEquals(2, p.ingredients.size)
        assertEquals("flour", p.ingredients[0].name)
        assertEquals(2, p.steps.size)
    }

    @Test fun textLayoutWithHeadingCells() {
        val rows = listOf(
            listOf("Weeknight Soup"),
            listOf("Servings:", "6"),
            listOf("Ingredients"),
            listOf("2 carrots"),
            listOf("1 onion"),
            listOf("Instructions"),
            listOf("1. Chop the vegetables."),
            listOf("2. Simmer for 25 minutes."),
        )
        val p = SheetRecipe.parse(rows)!!
        assertEquals("6", p.servings)
        assertEquals(2, p.ingredients.size)
        assertEquals(2, p.steps.size)
    }

    @Test fun emptyOrUnrelatedSheetIsNull() {
        assertNull(SheetRecipe.parse(emptyList()))
        assertNull(SheetRecipe.parse(listOf(listOf("Date", "Amount"), listOf("Mon", "5"))))
    }

    @Test fun detectsSetupSheet() {
        assertTrue(SheetRecipe.isSetupSheet(listOf(listOf("Setting", "Value"), listOf("api_key", "x"))))
        assertFalse(SheetRecipe.isSetupSheet(listOf(listOf("Ingredients", "Steps"))))
    }
}

class SheetsReadGridTest {
    private lateinit var server: MockWebServer
    private val client = OkHttpClient()
    private val link = "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit#gid=222"

    @Before fun up() { server = MockWebServer(); server.start() }
    @After fun down() { server.shutdown() }
    private fun base() = server.url("").toString().trimEnd('/')

    @Test fun readsTabMatchingGid() {
        server.enqueue(MockResponse().setBody("""{"sheets":[{"properties":{"sheetId":0,"title":"Other"}},{"properties":{"sheetId":222,"title":"Mom's Soup"}}]}"""))
        server.enqueue(MockResponse().setBody("""{"values":[["Ingredients","Steps"],["carrot","Chop"]]}"""))
        val rows = SheetsApi.readGrid(client, "tok", link, base = base())
        assertEquals(2, rows.size)
        assertEquals("carrot", rows[1][0])
        val meta = server.takeRequest()
        assertEquals("Bearer tok", meta.getHeader("Authorization"))
        val vals = server.takeRequest()
        assertTrue(vals.path!!.contains("Mom"))
    }

    @Test fun fallsBackToFirstTab() {
        server.enqueue(MockResponse().setBody("""{"sheets":[{"properties":{"sheetId":5,"title":"Recipe"}}]}"""))
        server.enqueue(MockResponse().setBody("""{"values":[["a"]]}"""))
        val rows = SheetsApi.readGrid(client, "tok", "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit", base = base())
        assertNotNull(rows)
        assertEquals(1, rows.size)
        server.takeRequest()
        assertTrue(server.takeRequest().path!!.contains("Recipe"))
    }

    @Test fun errorIsFriendly() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":{"message":"no"}}"""))
        try { SheetsApi.readGrid(client, "tok", link, base = base()); org.junit.Assert.fail() }
        catch (e: SheetsApi.SheetsException) { assertEquals(403, e.code) }
    }
}

class SheetCrabCakesTest {
    @Test fun noIngredientHeadingButMethodHeading() {
        val rows = listOf(listOf("crab cakes"), listOf(""),
            listOf("1 med onion diced"), listOf("6 eggs"), listOf("2 ribs celery medium diced"),
            listOf("4T chopped italian parsley"), listOf("2# claw crab meat"), listOf("1.5T old bay"),
            listOf("1 cup heavy mayo"), listOf("1T english dry mustard"), listOf("1T kosher salt"),
            listOf("2T hot sauce"), listOf("1 lemon, lime,orange zest"), listOf("5 cups panko (then as needed)"),
            listOf(""), listOf("method"),
            listOf("1. everything excerpt crab,zest, and panko"), listOf("2. add crab and fold gently"),
            listOf("3. add zest and fold gently"), listOf("4. add panko 1 cup at a time."),
            listOf("5. let sit 1 hour"), listOf("6. in a half pan lined with wax paper use a green level scoop"),
            listOf("7. flatten balls to about 1\" thickness"))
        val p = SheetRecipe.parse(rows)!!
        assertEquals("crab cakes", p.title)
        assertEquals(12, p.ingredients.size)
        assertEquals("4 tbsp", p.ingredients[3].amount)
        assertEquals("2 lb", p.ingredients[4].amount)
        assertEquals("claw crab meat", p.ingredients[4].name)
        assertEquals(7, p.steps.size)
        assertEquals("add crab and fold gently", p.steps[1].text)
        assertEquals("", p.description)
    }
}
