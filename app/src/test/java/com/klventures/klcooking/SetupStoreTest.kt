package com.klventures.klcooking

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class MapKV : KV {
    val m = HashMap<String, Any>()
    override fun str(k: String) = m[k] as String?
    override fun putStr(k: String, v: String) { m[k] = v }
    override fun bool(k: String) = (m[k] as Boolean?) ?: false
    override fun putBool(k: String, v: Boolean) { m[k] = v }
}

class SetupStoreTest {
    private val link = "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit"
    private val info = SetupInfo("AIzaKEY", "https://kl.web.app", mapOf("api_key" to "AIzaKEY"))

    @Test fun loadSavesValuesAndRaisesReminderAndDialog() {
        val s = SetupStore(MapKV())
        assertFalse(s.reminder.value)
        assertTrue(s.applySheet(info, link))
        assertEquals("AIzaKEY", s.apiKey)
        assertEquals("https://kl.web.app/", s.webBase)   // trailing slash added
        assertEquals(link, s.sheetLink)
        assertTrue(s.reminder.value)
        assertTrue(s.savedDialog.value)
    }

    @Test fun closingDialogKeepsReminderUntilDone() {
        val s = SetupStore(MapKV())
        s.applySheet(info, link)
        s.closeDialog()
        assertFalse(s.savedDialog.value)
        assertTrue(s.reminder.value)       // still reminding
        s.markPrivate()
        assertFalse(s.reminder.value)
        assertFalse(s.savedDialog.value)
    }

    @Test fun reminderSurvivesAppRestartAndDoneSurvivesToo() {
        val kv = MapKV()
        SetupStore(kv).applySheet(info, link)
        val restarted = SetupStore(kv)
        assertTrue(restarted.reminder.value)
        assertFalse(restarted.savedDialog.value)   // dialog is one-shot, not repeated on every launch
        restarted.markPrivate()
        assertFalse(SetupStore(kv).reminder.value)
    }

    @Test fun typingValuesYourselfNeverRaisesReminder() {
        val kv = MapKV()
        val s = SetupStore(kv)
        s.apiKey = "  AIzaTyped "
        s.webBase = "https://x.web.app/"
        assertEquals("AIzaTyped", s.apiKey)
        assertFalse(s.reminder.value)
        assertFalse(SetupStore(kv).reminder.value)
    }

    @Test fun nothingSavedMeansNoReminder() {
        val s = SetupStore(MapKV())
        assertFalse(s.applySheet(SetupInfo("", "", emptyMap()), link))
        assertFalse(s.reminder.value)
        assertFalse(s.savedDialog.value)
    }

    @Test fun appKeepsWorkingAfterSheetIsPrivate() {
        // load once from a "shared" sheet, then the sheet goes private (server answers 403) and the app restarts
        val server = MockWebServer(); server.start()
        try {
            val kv = MapKV()
            server.enqueue(MockResponse().setBody("Setting,Value\napi_key,AIzaKEY\nweb_address,https://kl.web.app/\n"))
            val got = SetupSheet.fetch(OkHttpClient(), link, server.url("").toString().trimEnd('/'))
            SetupStore(kv).applySheet(got, link)
            val requestsAfterLoad = server.requestCount

            server.enqueue(MockResponse().setResponseCode(403))   // sheet is private now
            val later = SetupStore(kv)                              // "app restart"
            assertEquals("AIzaKEY", later.apiKey)
            assertEquals("https://kl.web.app/", later.webBase)
            assertEquals(requestsAfterLoad, server.requestCount)    // reading the values never touched the sheet
        } finally { server.shutdown() }
    }

    @Test fun openSheetUrlAndStatusLine() {
        assertEquals("https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit", SetupSheet.openUrl(link))
        assertEquals("https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit",
            SetupSheet.openUrl("1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789"))
        assertNull(SetupSheet.openUrl(""))
        val st = setupStatus(false, true, "", true)
        assertTrue(st.contains("API key already saved in the app: yes") && st.contains("web address in the app: none"))
        assertFalse(st.contains("AIza"))
    }

    @Test fun promptsCarryStatusPrivateStepAndAskLess() {
        for (f in listOf("claude_autopilot_prompt.txt", "claude_setup_prompt.txt")) {
            val raw = java.io.File("src/main/res/raw/$f").readText()
            val out = fillPrompt(raw, "com.klventures.klcooking", "AA:BB", "1.7", "Google Drive connected: no")
            assertFalse(f, out.contains("{{"))
            assertTrue(f, out.contains("Google Drive connected: no"))
            assertTrue(f, out.contains("Once the app says the key is saved, set the sheet back to private."))
            assertTrue(f, out.contains("Restricted"))
            assertTrue(f, out.contains("kl-cooking"))
            assertTrue(f, out.contains("spreadsheets.readonly") && out.contains("sheets.googleapis.com"))
            assertTrue(f, out.contains("KL Master Config") && out.contains("Check my setup sheet"))
        }
        val auto = java.io.File("src/main/res/raw/claude_autopilot_prompt.txt").readText()
        assertTrue(auto.contains("Once the app says the key is saved, set the sheet back to private."))
        assertTrue(auto.length < 12000)
    }

    @Test fun checkBeforeAskOnlyFillsWhatIsMissing() {
        val kv = MapKV()
        val s = SetupStore(kv)
        assertTrue(s.missing())
        // automatic check on an empty app: fills both, no "make it private" reminder (the sheet never went public)
        assertEquals(listOf("API key", "web address"), s.applyPrivate(info, onlyMissing = true))
        assertEquals("AIzaKEY", s.apiKey)
        assertEquals("https://kl.web.app/", s.webBase)
        assertFalse(s.reminder.value); assertFalse(s.savedDialog.value)
        assertFalse(s.missing())
        // the person typed a different key; the automatic check must not overwrite it
        s.apiKey = "AIzaTYPED"
        assertTrue(s.applyPrivate(SetupInfo("AIzaOTHER", "https://other.app/", emptyMap()), onlyMissing = true).isEmpty())
        assertEquals("AIzaTYPED", s.apiKey)
        // explicit "Check my setup sheet" refreshes everything the sheet has
        assertEquals(listOf("API key", "web address"), s.applyPrivate(SetupInfo("AIzaOTHER", "https://other.app", emptyMap()), onlyMissing = false))
        assertEquals("AIzaOTHER", s.apiKey)
        assertEquals("https://other.app/", s.webBase)
        // survives restart
        assertEquals("AIzaOTHER", SetupStore(kv).apiKey)
    }

    @Test fun onlyTheMissingOneIsFilled() {
        val s = SetupStore(MapKV())
        s.webBase = "https://mine.web.app/"
        assertTrue(s.missing())   // key still missing
        assertEquals(listOf("API key"), s.applyPrivate(info, onlyMissing = true))
        assertEquals("https://mine.web.app/", s.webBase)
        assertFalse(s.missing())
    }
}
