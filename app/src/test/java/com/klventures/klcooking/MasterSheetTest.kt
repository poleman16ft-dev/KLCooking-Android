package com.klventures.klcooking

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class MasterSheetTest {
    private lateinit var server: MockWebServer
    private lateinit var api: DriveApi

    @Before fun up() {
        server = MockWebServer(); server.start()
        val b = server.url("").toString().trimEnd('/')
        api = DriveApi(base = "$b/drive/v3", uploadBase = "$b/upload/drive/v3")
    }
    @After fun down() { server.shutdown() }

    private val csv = MasterSheet.csv("KL Cooking", "com.klventures.klcooking", "F8:24:A3", "", "")

    @Test fun csvHasNeededRowsAndNoSecretsBeyondWhatAppHolds() {
        val rows = SetupSheet.parseCsv(csv)
        assertEquals(listOf("Setting", "Value"), rows[0])
        assertEquals(listOf("package_name", "com.klventures.klcooking"), rows.first { it[0] == "package_name" })
        assertEquals("F8:24:A3", rows.first { it[0] == "sha1" }[1])
        assertEquals("", rows.first { it[0] == "api_key" }[1])
        assertTrue(rows.any { it[0] == "notes" && it[1].contains("Check my setup sheet") })
    }

    @Test fun csvQuotesCommasInValues() {
        val c = MasterSheet.csv("KL, Cooking", "p", "s", "k", "w")
        assertEquals("KL, Cooking", SetupSheet.parseCsv(c).first { it[0] == "project_name" }[1])
    }

    @Test fun makesTheSheetWhenNoneExists() {
        server.enqueue(MockResponse().setBody("""{"files":[]}"""))
        server.enqueue(MockResponse().setBody("""{"id":"NEWSHEET123"}"""))
        val r = MasterSheet.findOrCreate(api, "tok", csv)
        assertEquals("NEWSHEET123", r.id)
        assertTrue(r.created)
        val find = server.takeRequest()
        assertEquals("GET", find.method)
        assertEquals("Bearer tok", find.getHeader("Authorization"))
        assertTrue(find.requestUrl!!.queryParameter("q")!!.contains("name='KL Master Config'"))
        val create = server.takeRequest()
        assertEquals("POST", create.method)
        assertTrue(create.path!!.startsWith("/upload/drive/v3/files"))
        val body = create.body.readUtf8()
        assertTrue(body.contains("application/vnd.google-apps.spreadsheet"))
        assertTrue(body.contains("text/csv"))
        assertTrue(body.contains("package_name,com.klventures.klcooking"))
    }

    @Test fun reusesTheSheetItAlreadyMade() {
        server.enqueue(MockResponse().setBody("""{"files":[{"id":"EXISTING999"}]}"""))
        val r = MasterSheet.findOrCreate(api, "tok", csv)
        assertEquals("EXISTING999", r.id)
        assertFalse(r.created)
        assertEquals(1, server.requestCount)
    }

    @Test fun readsValuesBackThroughDrive() {
        server.enqueue(MockResponse().setBody("Setting,Value\napi_key,AIzaMINE\nweb_address,https://x.web.app\n"))
        val i = MasterSheet.read(api, "tok", "ID1")
        assertEquals("AIzaMINE", i.apiKey)
        assertEquals("https://x.web.app", i.webAddress)
        val req = server.takeRequest()
        assertTrue(req.path!!.startsWith("/drive/v3/files/ID1/export"))
        assertEquals("text/csv", req.requestUrl!!.queryParameter("mimeType"))
    }

    @Test fun driveErrorsSurface() {
        server.enqueue(MockResponse().setResponseCode(403).setBody("no"))
        try { MasterSheet.findOrCreate(api, "tok", csv); fail() } catch (e: DriveException) { assertEquals(403, e.code) }
    }
}
