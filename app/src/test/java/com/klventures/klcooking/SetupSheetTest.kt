package com.klventures.klcooking

import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class SetupSheetTest {
    private lateinit var server: MockWebServer
    private val client = OkHttpClient()
    private val link = "https://docs.google.com/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/edit?usp=sharing"

    @Before fun up() { server = MockWebServer(); server.start() }
    @After fun down() { server.shutdown() }

    private fun base() = server.url("").toString().trimEnd('/')

    @Test fun extractsSheetId() {
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789", SetupSheet.sheetId(link))
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789", SetupSheet.sheetId("1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789"))
        assertNull(SetupSheet.sheetId("https://example.com/recipe"))
        assertNull(SetupSheet.sheetId("hello"))
    }

    @Test fun parsesHeaderQuotesAndAliases() {
        val csv = "﻿Setting,Value\r\nGoogle API key,AIzaSyTest-123\r\nWeb address,\"https://x.web.app/\"\r\n" +
            "notes,\"has, a comma and \"\"quotes\"\"\"\r\nblank,\r\n"
        val i = SetupSheet.parse(csv)
        assertEquals("AIzaSyTest-123", i.apiKey)
        assertEquals("https://x.web.app/", i.webAddress)
        assertEquals("has, a comma and \"quotes\"", i.extras["notes"])
        assertNull(i.extras["blank"])
    }

    @Test fun fetchReadsSharedSheet() {
        server.enqueue(MockResponse().setBody("Setting,Value\napi_key,AIzaABC\nweb_address,https://k.web.app/\n"))
        val i = SetupSheet.fetch(client, link, base())
        assertEquals("AIzaABC", i.apiKey)
        assertEquals("https://k.web.app/", i.webAddress)
        val req = server.takeRequest()
        assertTrue(req.path!!.contains("/spreadsheets/d/1AbCdEfGhIjKlMnOpQrStUvWxYz0123456789/export?format=csv"))
    }

    @Test fun unsharedSheetGivesFriendlyError() {
        server.enqueue(MockResponse().setBody("<!DOCTYPE html><html>Sign in</html>"))
        try { SetupSheet.fetch(client, link, base()); fail() } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("Anyone with the link"))
        }
        server.enqueue(MockResponse().setResponseCode(403))
        try { SetupSheet.fetch(client, link, base()); fail() } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("Anyone with the link"))
        }
    }

    @Test fun wrongLayoutAndBadLink() {
        server.enqueue(MockResponse().setBody("a,b\n1,2\n"))
        try { SetupSheet.fetch(client, link, base()); fail() } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("api_key"))
        }
        try { SetupSheet.fetch(client, "nope", base()); fail() } catch (e: IllegalStateException) {
            assertTrue(e.message!!.contains("Google Sheets link"))
        }
    }

    @Test fun onlyApiKeyIsEnough() {
        server.enqueue(MockResponse().setBody("api_key,AIzaONLY\nweb_address,\n"))
        val i = SetupSheet.fetch(client, link, base())
        assertEquals("AIzaONLY", i.apiKey)
        assertEquals("", i.webAddress)
    }
}
