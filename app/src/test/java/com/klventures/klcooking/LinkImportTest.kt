package com.klventures.klcooking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkImportTest {
    private val page = """
<html><head>
<meta property="og:image" content="/img/og.jpg">
<script type="application/ld+json">
{"@context":"https://schema.org","@graph":[{"@type":"WebSite","name":"Site"},
{"@type":"Recipe","name":"Roasted Tomato Sauce","description":"Simple &amp; good.",
 "author":{"@type":"Person","name":"Pat Cook"},
 "image":["https://cdn.example.com/a.jpg","https://cdn.example.com/b.jpg"],
 "prepTime":"PT15M","cookTime":"PT45M","recipeYield":["6","6 servings"],
 "recipeIngredient":["7 Roma tomatoes","1/2 red onion","1 tablespoon sugar"],
 "nutrition":{"@type":"NutritionInformation","calories":"120 calories","proteinContent":"3 g"},
 "recipeInstructions":[
  {"@type":"HowToSection","name":"Roast","itemListElement":[
    {"@type":"HowToStep","text":"Cut tomatoes in half.","image":"/steps/1.jpg"},
    {"@type":"HowToStep","text":"Roast at 350 for 45 minutes.","image":{"@type":"ImageObject","url":"https://cdn.example.com/steps/2.jpg"}}]},
  {"@type":"HowToStep","text":"Blend to smooth."}]}]}
</script></head><body></body></html>"""

    @Test fun readsEverythingFromAPage() {
        val r = RecipeImport.parseHtml(page, "https://www.example.com/recipes/tomato-sauce")!!
        assertEquals("Roasted Tomato Sauce", r.title)
        assertEquals(3, r.ingredients.size)
        assertEquals(listOf("Cut tomatoes in half.", "Roast at 350 for 45 minutes.", "Blend to smooth."), r.steps.map { it.text })
        assertEquals(45 * 60, r.steps[1].timerSec)
        assertEquals("6", r.servings)
        assertEquals(15, r.prepMin); assertEquals(45, r.cookMin)
        assertEquals("https://cdn.example.com/a.jpg", r.imageUrl)
        assertEquals("Pat Cook", r.author)
        assertEquals("https://www.example.com/recipes/tomato-sauce", r.sourceUrl)
        assertTrue(r.description, r.description.startsWith("Simple & good."))
        assertTrue(r.description, r.description.contains("Nutrition (per serving): 120 calories, 3 g protein"))
        assertTrue(r.description, r.description.contains("By Pat Cook · Source: https://www.example.com/recipes/tomato-sauce"))
    }

    @Test fun stepPicturesAreLinedUpAndMadeComplete() {
        val r = RecipeImport.parseHtml(page, "https://www.example.com/recipes/tomato-sauce")!!
        assertEquals(
            listOf<String?>("https://www.example.com/steps/1.jpg", "https://cdn.example.com/steps/2.jpg", null),
            r.stepImageUrls,
        )
    }

    @Test fun relativeCoverBecomesFullAddress() {
        val h = """<meta property="og:image" content="/img/og.jpg">
            <script type="application/ld+json">{"@type":"Recipe","name":"X","recipeIngredient":["1 egg"],"recipeInstructions":"Cook it."}</script>"""
        assertEquals("https://a.com/img/og.jpg", RecipeImport.parseHtml(h, "https://a.com/r/x")!!.imageUrl)
    }

    @Test fun usesThePagePictureWhenTheRecipeHasNone() {
        val h = """<meta property="og:image" content="https://a.com/p.jpg">
            <script type="application/ld+json">{"@type":"Recipe","name":"X","recipeIngredient":["1 egg"],"recipeInstructions":"Cook it."}</script>"""
        assertEquals("https://a.com/p.jpg", RecipeImport.parseHtml(h)!!.imageUrl)
    }

    @Test fun picksTheFullestRecipeWhenAPageHasTwo() {
        val h = """<script type="application/ld+json">{"@type":"Recipe","name":"Teaser"}</script>
            <script type="application/ld+json">{"@type":"Recipe","name":"Full","recipeIngredient":["1 egg","2 cups flour"],"recipeInstructions":["Mix.","Bake."]}</script>"""
        assertEquals("Full", RecipeImport.parseHtml(h)!!.title)
    }

    @Test fun readsOlderMicrodataMarkupAndPageTitle() {
        val h = """<head><meta property="og:title" content="Grandma's Pie"><meta property="og:image" content="https://a.com/pie.jpg"></head>
            <body><span itemprop="name">Grandma's Pie</span>
            <li itemprop="recipeIngredient">2 cups flour</li><li itemprop="recipeIngredient">1 cup butter</li>
            <div itemprop="recipeInstructions">Mix the dough.</div><div itemprop="recipeInstructions">Bake 30 minutes.</div></body>"""
        val r = RecipeImport.parseHtml(h, "https://a.com/pie")!!
        assertEquals("Grandma's Pie", r.title)
        assertEquals(2, r.ingredients.size)
        assertEquals(listOf("Mix the dough.", "Bake 30 minutes."), r.steps.map { it.text })
        assertEquals(30 * 60, r.steps[1].timerSec)
        assertEquals("https://a.com/pie.jpg", r.imageUrl)
    }

    @Test fun notARecipePageIsNull() {
        assertNull(RecipeImport.parseHtml("<html><head><meta property=\"og:title\" content=\"News\"></head></html>", "https://a.com"))
        assertNotNull(RecipeImport.parseHtml(page))
    }
}
