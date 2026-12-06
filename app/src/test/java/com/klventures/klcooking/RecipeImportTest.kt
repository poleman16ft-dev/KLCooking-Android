package com.klventures.klcooking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeImportTest {

    private fun ing(amount: String, name: String) = Ingredient(amount, name)

    // ---------------------------------------------------------------- ingredient lines

    @Test fun ingredientLinesSplitIntoAmountAndName() {
        val cases = listOf(
            "2 lb ground beef" to ing("2 lb", "ground beef"),
            "1 1/2 cups beef broth" to ing("1 1/2 cups", "beef broth"),
            "1½ cups sugar" to ing("1½ cups", "sugar"),
            "½ teaspoon salt" to ing("½ teaspoon", "salt"),
            "2 tbsp. olive oil" to ing("2 tbsp", "olive oil"),
            "2 tablespoons chili powder" to ing("2 tablespoons", "chili powder"),
            "1 (15 oz) can kidney beans, drained" to ing("1 (15 oz) can", "kidney beans, drained"),
            "200g plain flour" to ing("200 g", "plain flour"),
            "3 cloves garlic, minced" to ing("3 cloves", "garlic, minced"),
            "2 garlic cloves" to ing("2", "garlic cloves"),
            "2 large eggs" to ing("2", "large eggs"),
            "1-2 tsp hot sauce" to ing("1-2 tsp", "hot sauce"),
            "1 to 2 cups water" to ing("1 to 2 cups", "water"),
            "1.5 kg potatoes" to ing("1.5 kg", "potatoes"),
            "Pinch of salt" to ing("Pinch", "salt"),
            "Salt and pepper, to taste" to ing("", "Salt and pepper, to taste"),
            "Fresh parsley for garnish" to ing("", "Fresh parsley for garnish"),
            "1 can diced tomatoes" to ing("1 can", "diced tomatoes"),
            "3/4 cup milk" to ing("3/4 cup", "milk"),
            "1 stick butter" to ing("1 stick", "butter"),
        )
        for ((line, want) in cases) assertEquals(line, want, RecipeImport.splitIngredient(line))
    }

    @Test fun ingredientWithOnlyAQuantityKeepsTheWholeLine() {
        assertEquals(ing("", "2 cups"), RecipeImport.splitIngredient("2 cups"))
    }

    // ---------------------------------------------------------------- times

    @Test fun durations() {
        assertEquals(15, RecipeImport.parseDurationMinutes("15 minutes"))
        assertEquals(90, RecipeImport.parseDurationMinutes("1 hr 30 min"))
        assertEquals(90, RecipeImport.parseDurationMinutes("1 hour and 30 minutes"))
        assertEquals(75, RecipeImport.parseDurationMinutes("1h15m"))
        assertEquals(45, RecipeImport.parseDurationMinutes("45 mins"))
        assertEquals(90, RecipeImport.parseDurationMinutes("PT1H30M"))
        assertEquals(20, RecipeImport.parseDurationMinutes("PT20M"))
        assertEquals(0, RecipeImport.parseDurationMinutes("overnight"))
    }

    @Test fun stepTimers() {
        assertEquals(600, RecipeImport.timerSeconds("Brown the beef for 10 minutes."))
        assertEquals(1500, RecipeImport.timerSeconds("Bake 25-30 minutes until golden."))
        assertEquals(1200, RecipeImport.timerSeconds("Simmer for 20 to 25 mins."))
        assertEquals(5400, RecipeImport.timerSeconds("Cook 1 hour 30 minutes."))
        assertEquals(3600, RecipeImport.timerSeconds("Roast for 1 hour."))
        assertEquals(30, RecipeImport.timerSeconds("Sear for 30 seconds per side."))
        assertEquals(0, RecipeImport.timerSeconds("Preheat the oven to 350°F."))
        assertEquals(0, RecipeImport.timerSeconds("Stir in the flour."))
        assertEquals(0, RecipeImport.timerSeconds("Season with salt and pepper to taste."))
    }

    // ---------------------------------------------------------------- pasted text

    @Test fun classicRecipeWithHeadersAndMeta() {
        val text = """
            Grandma's Slow Chili

            A hearty chili that gets better the next day.

            Prep Time: 15 minutes
            Cook Time: 1 hour 30 minutes
            Total Time: 1 hour 45 minutes
            Servings: 6

            Ingredients
            2 lb ground beef
            1 (15 oz) can kidney beans
            1 1/2 cups beef broth
            2 tbsp chili powder
            Salt and pepper, to taste

            Instructions
            1. Brown the beef in a large pot for 10 minutes.
            2. Add the beans, broth and chili powder.
            3. Simmer for 1 hour 30 minutes, stirring occasionally.
            4. Season and serve hot.
        """.trimIndent()
        val r = RecipeImport.parseText(text)
        assertEquals("Grandma's Slow Chili", r.title)
        assertEquals("A hearty chili that gets better the next day.", r.description)
        assertEquals("6", r.servings)
        assertEquals(15, r.prepMin)
        assertEquals(90, r.cookMin)
        assertEquals(5, r.ingredients.size)
        assertEquals(ing("2 lb", "ground beef"), r.ingredients[0])
        assertEquals(ing("1 (15 oz) can", "kidney beans"), r.ingredients[1])
        assertEquals(ing("", "Salt and pepper, to taste"), r.ingredients[4])
        assertEquals(4, r.steps.size)
        assertEquals("Brown the beef in a large pot for 10 minutes.", r.steps[0].text)
        assertEquals(600, r.steps[0].timerSec)
        assertEquals(0, r.steps[1].timerSec)
        assertEquals(5400, r.steps[2].timerSec)
        assertEquals(2, r.timerCount)
    }

    @Test fun markdownStyleWithBulletsAndBold() {
        val text = """
            # Lemon Garlic Chicken

            **Prep:** 10 min | **Cook:** 25 min | **Serves:** 4

            ## Ingredients
            - 4 chicken breasts
            - 3 cloves garlic, minced
            - 1/4 cup lemon juice
            - 2 tbsp olive oil

            ## Directions
            - Heat the oil in a skillet over medium-high heat.
            - Cook the chicken 6-7 minutes per side.
            - Add garlic and lemon juice and simmer 2 minutes.

            ## Notes
            Great with rice.
        """.trimIndent()
        val r = RecipeImport.parseText(text)
        assertEquals("Lemon Garlic Chicken", r.title)
        assertEquals(10, r.prepMin)
        assertEquals(25, r.cookMin)
        assertEquals("4", r.servings)
        assertEquals(4, r.ingredients.size)
        assertEquals(ing("1/4 cup", "lemon juice"), r.ingredients[2])
        assertEquals(3, r.steps.size)
        assertEquals(360, r.steps[1].timerSec)
        assertEquals(120, r.steps[2].timerSec)
        assertTrue(r.description.contains("Great with rice"))
    }

    @Test fun noHeadersAtAll() {
        val text = """
            Quick Garlic Noodles
            8 oz spaghetti
            4 cloves garlic
            3 tbsp butter
            1/4 cup parmesan
            Boil the spaghetti for 9 minutes until al dente.
            Melt the butter and cook the garlic for 1 minute.
            Toss everything together and top with parmesan.
        """.trimIndent()
        val r = RecipeImport.parseText(text)
        assertEquals("Quick Garlic Noodles", r.title)
        assertEquals(4, r.ingredients.size)
        assertEquals(ing("8 oz", "spaghetti"), r.ingredients[0])
        assertEquals(3, r.steps.size)
        assertEquals(540, r.steps[0].timerSec)
        assertEquals(60, r.steps[1].timerSec)
    }

    @Test fun webPageCopyWithNoiseNutritionAndSubheadings() {
        val text = """
            Print Recipe
            Jump to Recipe
            Best Banana Bread
            4.8 from 215 votes
            Prep Time 10 mins
            Cook Time 55 mins
            Yield 1 loaf
            Ingredients
            For the bread:
            3 ripe bananas
            1/3 cup melted butter
            3/4 cup sugar
            1 egg
            1 tsp baking soda
            1 1/2 cups flour
            For the topping:
            2 tbsp brown sugar
            Instructions
            Preheat oven to 350°F and grease a loaf pan.
            Mash bananas, then mix in butter, sugar and egg.
            Stir in baking soda and flour.
            Bake for 55 minutes, until a toothpick comes out clean.
            Nutrition
            Calories: 250kcal
            Carbohydrates: 40g
            Related Recipes
            Zucchini Bread
        """.trimIndent()
        val r = RecipeImport.parseText(text)
        assertEquals("Best Banana Bread", r.title)
        assertEquals(10, r.prepMin)
        assertEquals(55, r.cookMin)
        assertEquals("1", r.servings)
        assertEquals(7, r.ingredients.size)           // sub-headings dropped, nothing from nutrition
        assertEquals(ing("1 1/2 cups", "flour"), r.ingredients[5])
        assertEquals(4, r.steps.size)
        assertEquals(3300, r.steps[3].timerSec)
        assertTrue(r.steps.none { it.text.contains("Calories") || it.text.contains("Zucchini") })
    }

    @Test fun numberOnItsOwnLineThenStepText() {
        val text = """
            Toast
            Ingredients
            2 slices bread
            Method
            1
            Put the bread in the toaster.
            2
            Wait 2 minutes.
        """.trimIndent()
        val r = RecipeImport.parseText(text)
        assertEquals(listOf("Put the bread in the toaster.", "Wait 2 minutes."), r.steps.map { it.text })
        assertEquals(120, r.steps[1].timerSec)
    }

    @Test fun oneBigParagraphOfInstructionsBecomesSeparateSteps() {
        val text = """
            Pancakes
            Ingredients
            1 cup flour
            1 cup milk
            1 egg
            Directions
            Whisk the flour, milk and egg together until smooth. Heat a lightly oiled pan over medium heat. Pour in about a quarter cup of batter per pancake and cook for 2 minutes per side. Serve warm with syrup and fresh berries for the whole family.
        """.trimIndent()
        val r = RecipeImport.parseText(text)
        assertEquals(4, r.steps.size)
        assertEquals(120, r.steps[2].timerSec)
    }

    @Test fun inlineMetaLineAndProseThatMentionsServings() {
        val text = """
            Tomato Soup
            This recipe makes 6 bowls and freezes well.
            Prep: 10 min   Cook: 30 min   Serves: 6
            Ingredients
            1 can tomatoes
            Instructions
            Blend.
        """.trimIndent()
        val r = RecipeImport.parseText(text)
        assertEquals(10, r.prepMin)
        assertEquals(30, r.cookMin)
        assertEquals("6", r.servings)
        assertTrue("prose kept as description", r.description.startsWith("This recipe makes 6 bowls"))
    }

    @Test fun totalTimeOnlyBecomesCookTime() {
        val r = RecipeImport.parseText("Eggs\nTotal Time: 12 minutes\nIngredients\n2 eggs\nInstructions\nBoil.")
        assertEquals(0, r.prepMin)
        assertEquals(12, r.cookMin)
    }

    @Test fun nonRecipeTextGivesAnEmptyResult() {
        assertTrue(RecipeImport.parseText("").isEmpty)
        assertTrue(RecipeImport.parseText("   \n\n  ").isEmpty)
    }

    @Test fun cookingVerbAtStartOfAStepIsNotMistakenForAMetaLabel() {
        val r = RecipeImport.parseText("Rice\nIngredients\n1 cup rice\nInstructions\nCook rice for 15 minutes.\nPrep the plates.")
        assertEquals(listOf("Cook rice for 15 minutes.", "Prep the plates."), r.steps.map { it.text })
        assertEquals(0, r.prepMin)
    }

    @Test fun windowsLineEndingsAndFancyBullets() {
        val r = RecipeImport.parseText("Soup\r\nIngredients\r\n• 2 cups stock\r\n▢ 1 onion\r\nInstructions\r\n1) Boil.\r\n2) Serve.")
        assertEquals(2, r.ingredients.size)
        assertEquals(ing("2 cups", "stock"), r.ingredients[0])
        assertEquals(listOf("Boil.", "Serve."), r.steps.map { it.text })
    }

    // ---------------------------------------------------------------- links

    @Test fun urlDetection() {
        assertEquals("https://example.com/recipe/chili", RecipeImport.extractUrl("https://example.com/recipe/chili"))
        assertEquals("https://example.com/r?id=5", RecipeImport.extractUrl("Best chili ever\nhttps://example.com/r?id=5"))
        assertNull(RecipeImport.extractUrl("2 cups flour\n1 egg"))
        assertNull(RecipeImport.extractUrl("a".repeat(400) + " https://example.com/x"))
        assertNull(RecipeImport.extractUrl("https://a.com/1 and https://b.com/2"))
    }

    private val html = """
        <html><head><title>x</title>
        <script type="application/ld+json">{"@context":"https://schema.org","@type":"WebSite","name":"Site"}</script>
        <script type="application/ld+json">
        {"@context":"https://schema.org","@graph":[
          {"@type":"Organization","name":"Org"},
          {"@type":["Recipe","NewsArticle"],"name":"Mom&#39;s Mac &amp; Cheese","description":"<p>Creamy &amp; rich.</p>",
           "image":["https://img.example.com/a.jpg","https://img.example.com/b.jpg"],
           "prepTime":"PT15M","cookTime":"PT1H","totalTime":"PT1H15M","recipeYield":["8","8 servings"],
           "recipeCategory":["Dinner"],"recipeCuisine":"American","keywords":"comfort food, pasta, Dinner",
           "recipeIngredient":["1 lb elbow macaroni","2 cups shredded cheddar","1 1/2 cups milk","Salt &amp; pepper"],
           "recipeInstructions":[
             {"@type":"HowToSection","name":"Pasta","itemListElement":[
                {"@type":"HowToStep","text":"Boil the macaroni for 8 minutes."},
                {"@type":"HowToStep","text":"Drain well."}]},
             {"@type":"HowToStep","text":"Stir in cheese and milk.<br>Bake 25-30 minutes."}
           ]}
        ]}
        </script></head><body></body></html>
    """.trimIndent()

    @Test fun jsonLdRecipeFromAWebPage() {
        val r = RecipeImport.parseHtml(html)
        assertNotNull(r)
        r!!
        assertEquals("Mom's Mac & Cheese", r.title)
        assertEquals("Creamy & rich.", r.description)
        assertEquals("https://img.example.com/a.jpg", r.imageUrl)
        assertEquals(15, r.prepMin)
        assertEquals(60, r.cookMin)
        assertEquals("8", r.servings)
        assertEquals(listOf("Dinner", "American", "comfort food", "pasta"), r.tags)
        assertEquals(4, r.ingredients.size)
        assertEquals(ing("1 lb", "elbow macaroni"), r.ingredients[0])
        assertEquals(ing("", "Salt & pepper"), r.ingredients[3])
        assertEquals(listOf("Boil the macaroni for 8 minutes.", "Drain well.", "Stir in cheese and milk.", "Bake 25-30 minutes."), r.steps.map { it.text })
        assertEquals(480, r.steps[0].timerSec)
        assertEquals(1500, r.steps[3].timerSec)
    }

    @Test fun jsonLdWithOnlyTotalTimeAndStringInstructions() {
        val h = """<script type="application/ld+json">{"@type":"Recipe","name":"Toast","totalTime":"PT5M","recipeYield":"2 slices",
            "recipeIngredient":["2 slices bread"],"recipeInstructions":"Toast the bread.\nButter it."}</script>"""
        val r = RecipeImport.parseHtml(h)!!
        assertEquals(5, r.cookMin)
        assertEquals(0, r.prepMin)
        assertEquals("2", r.servings)
        assertEquals(2, r.steps.size)
    }

    @Test fun pageWithoutRecipeDataReturnsNull() {
        assertNull(RecipeImport.parseHtml("<html><script type=\"application/ld+json\">{\"@type\":\"Article\"}</script></html>"))
        assertNull(RecipeImport.parseHtml("<html>nothing</html>"))
        assertNull(RecipeImport.parseHtml("<script type=\"application/ld+json\">{broken json</script>"))
    }

    private val saucePlain = """7 Roma tomatoes 
1/2 red onion
Hand full of garlic gloves
1 tablespoon sugar
Fresh basil 
Salt and pepper
1/4 cup Italian seasoning 
Olive oil

Cut onion and tomatoes in half

Place on a baking sheet with garlic

Drizzle olive oil and salt and pepper on top

Roast at 350 for about 45 mins or till onions are soft and tomatoes are heavily wrinkled. 

Move baking sheet contents to blender 

Blend to smooth 

Add sugar and Italian seasoning

Cut up basil smaller the better and add to blender. 

At this point you can jar or go straight to use 

When using one 24oz  will be enough for 1lb of pasta. 

Cook pasta slightly under al dente

Save pasta water when draining 

Place sauce in the same pot used for pasta. If adding meat cook that in the pot 1st

Bring sauce up to temp and and 2 ladles of the pasta water (can add a large handful of shredded cheese if wanting a creamer sauce)

Bring to simmer 

Add cooked pasta

Finish cooking pasta in sauce"""
    private val sauceNoSpace = """7 Roma tomatoes 
1/2 red onion
Hand full of garlic gloves
1 tablespoon sugar
Fresh basil 
Salt and pepper
1/4 cup Italian seasoning 
Olive oil

1.Cut onion and tomatoes in half

2.Place on a baking sheet with garlic

3.Drizzle olive oil and salt and pepper on top

4.Roast at 350 for about 45 mins or till onions are soft and tomatoes are heavily wrinkled. 

5.Move baking sheet contents to blender 

6.Blend to smooth 

7.Add sugar and Italian seasoning

8.Cut up basil smaller the better and add to blender. 

9.At this point you can jar or go straight to use 

10.When using one 24oz  will be enough for 1lb of pasta. 

11.Cook pasta slightly under al dente

12.Save pasta water when draining 

13.Place sauce in the same pot used for pasta. If adding meat cook that in the pot 1st

14.Bring sauce up to temp and and 2 ladles of the pasta water (can add a large handful of shredded cheese if wanting a creamer sauce)

15.Bring to simmer 

16.Add cooked pasta

17.Finish cooking pasta in sauce"""
    private val sauceSpaced = """7 Roma tomatoes 
1/2 red onion
Hand full of garlic gloves
1 tablespoon sugar
Fresh basil 
Salt and pepper
1/4 cup Italian seasoning 
Olive oil

1. Cut onion and tomatoes in half

2. Place on a baking sheet with garlic

3. Drizzle olive oil and salt and pepper on top

4. Roast at 350 for about 45 mins or till onions are soft and tomatoes are heavily wrinkled. 

5. Move baking sheet contents to blender 

6. Blend to smooth 

7. Add sugar and Italian seasoning

8. Cut up basil smaller the better and add to blender. 

9. At this point you can jar or go straight to use 

10. When using one 24oz  will be enough for 1lb of pasta. 

11. Cook pasta slightly under al dente

12. Save pasta water when draining 

13. Place sauce in the same pot used for pasta. If adding meat cook that in the pot 1st

14. Bring sauce up to temp and and 2 ladles of the pasta water (can add a large handful of shredded cheese if wanting a creamer sauce)

15. Bring to simmer 

16. Add cooked pasta

17. Finish cooking pasta in sauce"""

    private fun checkSauce(text: String) {
        val p = RecipeImport.parseText(text)
        assertEquals(p.ingredients.map { it.name }.toString(), 8, p.ingredients.size)
        assertEquals(p.steps.map { it.text }.toString(), 17, p.steps.size)
        assertEquals("Cut onion and tomatoes in half", p.steps[0].text)
        assertEquals("Place on a baking sheet with garlic", p.steps[1].text)
        assertEquals("Drizzle olive oil and salt and pepper on top", p.steps[2].text)
        assertEquals("Finish cooking pasta in sauce", p.steps[16].text)
        assertEquals(45 * 60, p.steps[3].timerSec)
        assertTrue(p.ingredients.any { it.name.contains("Salt and pepper") })
        assertTrue(p.steps.none { it.text.matches(Regex("^\\d+\\..*")) })
    }

    @Test fun headerlessRecipeKeepsShortFirstStepsOutOfIngredients() = checkSauce(sauceNoSpace)
    @Test fun unnumberedHeaderlessRecipe() = checkSauce(saucePlain)
    @Test fun numberedWithSpacesHeaderlessRecipe() = checkSauce(sauceSpaced)
    @Test fun decimalAmountIsNotAStepNumber() {
        val p = RecipeImport.parseText("Ingredients\n1.5 cups flour\nInstructions\n1.Mix well\n2.Bake")
        assertEquals("1.5 cups", p.ingredients[0].amount)
        assertEquals(listOf("Mix well", "Bake"), p.steps.map { it.text })
    }
}
