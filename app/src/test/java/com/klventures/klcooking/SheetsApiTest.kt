package com.klventures.klcooking

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class SheetsApiTest {
    private lateinit var server: MockWebServer
    private val client = OkHttpClient()
    private val link = "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit"
    private val values = """{"range":"'KL Cooking'!A1:B9","majorDimension":"ROWS","values":[
        ["Setting","Value"],["project_id","kl-cooking"],["api_key","AIzaPRIVATE"],["web_address","https://kl-cooking.web.app"],["notes"]]}"""

    @Before fun up() { server = MockWebServer(); server.start() }
    @After fun down() { server.shutdown() }
    private fun base() = server.url("").toString().trimEnd('/')

    @Test fun readsPrivateTabWithBearerToken() {
        server.enqueue(MockResponse().setBody(values))
        val i = SheetsApi.read(client, "tok123", link, base = base())
        assertEquals("AIzaPRIVATE", i.apiKey)
        assertEquals("https://kl-cooking.web.app", i.webAddress)
        assertEquals("kl-cooking", i.extras["project_id"])
        val r = server.takeRequest()
        assertEquals("Bearer tok123", r.getHeader("Authorization"))
        assertTrue(r.path!!.startsWith("/v4/spreadsheets/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/values/"))
        assertTrue(r.path!!.contains("KL%20Cooking"))
        assertTrue(r.path!!.contains("majorDimension=ROWS"))
    }

    @Test fun missingTabFallsBackToFirstSheet() {
        server.enqueue(MockResponse().setResponseCode(400).setBody("""{"error":{"message":"Unable to parse range: 'KL Cooking'!A:B"}}"""))
        server.enqueue(MockResponse().setBody(values))
        val i = SheetsApi.read(client, "t", link, base = base())
        assertEquals("AIzaPRIVATE", i.apiKey)
        assertEquals(2, server.requestCount)
        server.takeRequest()
        assertTrue(server.takeRequest().path!!.endsWith("/A:B?majorDimension=ROWS"))
    }

    private fun failsWith(code: Int, body: String, contains: String) {
        server.enqueue(MockResponse().setResponseCode(code).setBody(body))
        try { SheetsApi.read(client, "t", link, base = base()); fail("expected failure") } catch (e: SheetsApi.SheetsException) {
            assertEquals(code, e.code)
            assertTrue(e.message, e.message!!.contains(contains))
        }
    }

    @Test fun friendlyErrors() {
        failsWith(401, "{}", "sign in again")
        failsWith(403, """{"error":{"status":"PERMISSION_DENIED","details":[{"reason":"SERVICE_DISABLED"}]}}""", "Sheets API")
        failsWith(403, """{"error":{"message":"Request had insufficient authentication scopes."}}""", "permission")
        failsWith(404, "{}", "Google account you signed in with")
    }

    @Test fun emptyOrWrongLayoutAndBadLink() {
        server.enqueue(MockResponse().setBody("""{"values":[["a","b"],["1","2"]]}"""))
        try { SheetsApi.read(client, "t", link, base = base()); fail() } catch (e: SheetsApi.SheetsException) {
            assertTrue(e.message!!.contains("api_key"))
        }
        server.enqueue(MockResponse().setBody("""{"range":"x"}"""))   // no values key at all
        try { SheetsApi.read(client, "t", link, base = base()); fail() } catch (e: SheetsApi.SheetsException) {
            assertTrue(e.message!!.contains("api_key"))
        }
        try { SheetsApi.read(client, "t", "not a sheet", base = base()); fail() } catch (e: SheetsApi.SheetsException) {
            assertTrue(e.message!!.contains("Google Sheets link"))
        }
    }

    @Test fun sharedTextLinksAreRecognised() {
        val msg = "Here is your sheet: https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit?usp=sharing thanks"
        assertTrue(SetupSheet.isSheetsLink(msg))
        assertEquals("https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit?usp=sharing", SetupSheet.extractLink(msg))
        assertFalse(SetupSheet.isSheetsLink("https://www.example.com/recipe/pie"))
        assertNull(SetupSheet.extractLink("no link here"))
    }
}
