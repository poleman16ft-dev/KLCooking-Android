package com.klventures.klcooking

import kotlin.math.max

/** 75 -> "01:15", 3725 -> "1:02:05" */
fun fmtTimer(sec: Int): String {
    val s = max(0, sec)
    val h = s / 3600
    val m = (s % 3600) / 60
    val ss = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, ss) else "%02d:%02d".format(m, ss)
}

/** 65 -> "1 hr 5 min", 45 -> "45 min", 0 -> "" */
fun fmtMinutes(min: Int): String {
    if (min <= 0) return ""
    val h = min / 60
    val m = min % 60
    return when {
        h > 0 && m > 0 -> "$h hr $m min"
        h > 0 -> "$h hr"
        else -> "$m min"
    }
}

/** Short spoken form for a timer length: 90 -> "1 min 30 sec". */
fun fmtTimerWords(sec: Int): String {
    val m = sec / 60
    val s = sec % 60
    return when {
        m > 0 && s > 0 -> "$m min $s sec"
        m > 0 -> "$m min"
        else -> "$s sec"
    }
}

/** Trim a string so its UTF-8 encoding is at most [maxBytes] (Drive appProperties are size limited). */
fun truncUtf8(s: String, maxBytes: Int): String {
    if (s.toByteArray(Charsets.UTF_8).size <= maxBytes) return s
    var end = s.length
    while (end > 0 && s.substring(0, end).toByteArray(Charsets.UTF_8).size > maxBytes) end--
    // don't split a surrogate pair
    if (end > 0 && Character.isHighSurrogate(s[end - 1])) end--
    return s.substring(0, end)
}

private val idRegex = Regex("^[A-Za-z0-9_-]{20,}$")

/**
 * Pulls a Drive file id out of whatever the user pasted: a KL Cooking web link (#r=ID),
 * a klcooking://r/ID link, a Drive link (/d/ID or ?id=ID) or the bare id.
 */
fun parseShareId(input: String): String? {
    val s = input.trim()
    if (s.isEmpty()) return null
    Regex("[#&?]r=([A-Za-z0-9_-]+)").find(s)?.let { return it.groupValues[1] }
    Regex("klcooking://r/([A-Za-z0-9_-]+)").find(s)?.let { return it.groupValues[1] }
    Regex("/d/([A-Za-z0-9_-]+)").find(s)?.let { return it.groupValues[1] }
    Regex("[?&]id=([A-Za-z0-9_-]+)").find(s)?.let { return it.groupValues[1] }
    return if (idRegex.matches(s)) s else null
}

/** "F8:24:..." style SHA-1 of a certificate's bytes (what Google asks for when you register the app). */
fun sha1Colon(bytes: ByteArray): String =
    java.security.MessageDigest.getInstance("SHA-1").digest(bytes).joinToString(":") { "%02X".format(it) }

/** Plain-English text for Google sign-in failures, or null when we have nothing special to say. */
fun friendlySignInError(statusCode: Int?, message: String?): String? = when {
    message?.contains("UNREGISTERED_ON_API_CONSOLE") == true || statusCode == 10 ->
        "Google doesn't recognise this app yet. Open Settings \u2192 Setup guide and finish Step 5 " +
            "(the Android sign-in key). Then wait a few minutes and try again."
    statusCode == 16 || statusCode == 12501 -> "Sign-in was cancelled."
    message?.contains("access_denied", ignoreCase = true) == true ->
        "Google blocked the sign-in. In Setup guide Step 4, add your Gmail as a test user."
    else -> null
}

/** Fills {{PACKAGE}}, {{SHA1}} and {{VERSION}} in the Claude setup prompt. */
fun fillPrompt(template: String, pkg: String, sha1: String, version: String, status: String = ""): String =
    template.replace("{{STATUS}}", status.ifBlank { "(not available)" })
        .replace("{{PACKAGE}}", pkg)
        .replace("{{SHA1}}", sha1.ifBlank { "(open Settings > Setup guide in the app to read it)" })
        .replace("{{VERSION}}", version)

/** claude.ai link that opens a new chat with [prompt] already typed in (Claude cuts q at ~14,000 characters). */
fun claudeNewChatUrl(prompt: String): String =
    "https://claude.ai/new?q=" + java.net.URLEncoder.encode(prompt, "UTF-8").replace("+", "%20")

/** One line telling Claude what the app already has (never includes the key itself). */
fun setupStatus(connected: Boolean, hasKey: Boolean, webBase: String, hasSheet: Boolean): String =
    "Google Drive connected: ${if (connected) "yes" else "no"}; " +
        "API key already saved in the app: ${if (hasKey) "yes" else "no"}; " +
        "web address in the app: ${webBase.ifBlank { "none" }}; " +
        "setup sheet link saved in the app: ${if (hasSheet) "yes" else "no"}"
