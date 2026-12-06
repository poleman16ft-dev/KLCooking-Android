package com.klventures.klcooking

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BasicsTest {
    private val fullRecipe = Recipe(
        id = "abc", title = "Chili 🌶️", description = "Smoky", servings = "6", prepMin = 15, cookMin = 90,
        tags = listOf("dinner", "spicy"),
        cover = Photo("c1", "drive-c1", "Fresh out of the pot"),
        ingredients = listOf(Ingredient("2 lb", "ground beef"), Ingredient("1 can", "beans")),
        steps = listOf(
            Step("Brown the beef", 600, Photo("s1", null, "Brown, not grey")),
            Step("Add everything and simmer", 5400, null),
        ),
        shared = true, updated = 123, driveId = "drv", remoteMod = 456,
    )

    @Test fun recipeJsonRoundTripKeepsEverythingIncludingPhotoNotes() {
        val back = Recipe.fromJson(JSONObject(fullRecipe.toJson().toString()))
        assertEquals(fullRecipe, back)
        assertEquals("Brown, not grey", back.steps[0].photo?.n)
        assertEquals("Fresh out of the pot", back.cover?.n)
    }

    @Test fun oldRecipeWithoutNotesStillLoads() {
        val o = JSONObject("""{"id":"x","title":"Old","cover":{"u":"p","d":null},"steps":[{"text":"hi","photo":{"u":"q","d":"z"}}]}""")
        val r = Recipe.fromJson(o)
        assertEquals("", r.cover?.n)
        assertEquals("z", r.steps[0].photo?.d)
        assertNull(r.driveId)
    }

    @Test fun timerFormatting() {
        assertEquals("00:00", fmtTimer(0))
        assertEquals("01:15", fmtTimer(75))
        assertEquals("10:00", fmtTimer(600))
        assertEquals("1:02:05", fmtTimer(3725))
        assertEquals("00:00", fmtTimer(-5))
    }

    @Test fun minuteFormatting() {
        assertEquals("", fmtMinutes(0))
        assertEquals("45 min", fmtMinutes(45))
        assertEquals("1 hr", fmtMinutes(60))
        assertEquals("1 hr 5 min", fmtMinutes(65))
        assertEquals("1 min 30 sec", fmtTimerWords(90))
        assertEquals("45 sec", fmtTimerWords(45))
        assertEquals("10 min", fmtTimerWords(600))
    }

    @Test fun truncUtf8NeverSplitsCharacters() {
        assertEquals("hello", truncUtf8("hello", 10))
        val t = truncUtf8("café 🍲 soup", 7)
        assertTrue(t.toByteArray(Charsets.UTF_8).size <= 7)
        assertTrue(!t.endsWith("\uD83C"))
        assertEquals("", truncUtf8("🍲", 3))
    }

    @Test fun shareLinkParsing() {
        val id = "1AbCdEfGhIjKlMnOpQrStUvWxYz_-123"
        assertEquals(id, parseShareId("https://klcooking.web.app/#r=$id"))
        assertEquals(id, parseShareId("  https://x.web.app/#r=$id  "))
        assertEquals(id, parseShareId("klcooking://r/$id"))
        assertEquals(id, parseShareId("https://drive.google.com/file/d/$id/view?usp=sharing"))
        assertEquals(id, parseShareId("https://drive.google.com/open?id=$id"))
        assertEquals(id, parseShareId(id))
        assertNull(parseShareId(""))
        assertNull(parseShareId("hello world"))
        assertNull(parseShareId("short"))
    }

    @Test fun sha1Format() {
        // SHA-1 of empty input is da39a3ee5e6b4b0d3255bfef95601890afd80709
        assertEquals("DA:39:A3:EE:5E:6B:4B:0D:32:55:BF:EF:95:60:18:90:AF:D8:07:09", sha1Colon(ByteArray(0)))
    }

    @Test fun signInErrorsAreFriendly() {
        val a = friendlySignInError(8, "8: [8] Unknown error [status=UNREGISTERED_ON_API_CONSOLE].")
        assertTrue(a!!.contains("Step 5"))
        assertTrue(friendlySignInError(10, null)!!.contains("Step 5"))
        assertEquals("Sign-in was cancelled.", friendlySignInError(16, null))
        assertNull(friendlySignInError(null, "boom"))
    }

    @Test fun promptFillsPlaceholders() {
        val raw = java.io.File("src/main/res/raw/claude_setup_prompt.txt").readText()
        val out = fillPrompt(raw, "com.klventures.klcooking", "AA:BB", "1.2")
        assertFalse(out.contains("{{"))
        assertTrue(out.contains("com.klventures.klcooking") && out.contains("AA:BB") && out.contains("UNREGISTERED_ON_API_CONSOLE"))
        assertTrue(out.contains("credit card"))
    }

    @Test fun autopilotPromptFillsAndStaysFree() {
        val raw = java.io.File("src/main/res/raw/claude_autopilot_prompt.txt").readText()
        val out = fillPrompt(raw, "com.klventures.klcooking", "AA:BB:CC", "1.3")
        assertFalse(out.contains("{{"))
        assertTrue(out.contains("com.klventures.klcooking") && out.contains("AA:BB:CC"))
        assertTrue(out.contains("NEVER start a free trial") && out.contains("drive.file"))
        assertTrue(raw.length < 12000) // stays well under chat prefill limits
    }

    @Test fun claudeLinkCarriesWholePrompt() {
        val raw = java.io.File("src/main/res/raw/claude_autopilot_prompt.txt").readText()
        val coach = java.io.File("src/main/res/raw/claude_setup_prompt.txt").readText()
        for (t in listOf(raw, coach)) {
            val url = claudeNewChatUrl(t)
            assertTrue(url.startsWith("https://claude.ai/new?q="))
            assertFalse(url.contains(" ") || url.contains("\n"))
            val back = java.net.URLDecoder.decode(url.removePrefix("https://claude.ai/new?q=").replace("%20", "+"), "UTF-8")
            assertEquals(t, back)
            assertTrue(t.length < 14000)
        }
    }
}
