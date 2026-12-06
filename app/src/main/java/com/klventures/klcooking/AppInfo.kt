package com.klventures.klcooking

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

/** Facts about the installed app that Google needs to recognise it. */
object AppInfo {
    /** SHA-1 fingerprint of the key this installed copy was signed with ("" if unreadable). */
    fun signingSha1(ctx: Context): String = try {
        val pm = ctx.packageManager
        val sig = if (Build.VERSION.SDK_INT >= 28) {
            val si = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
            si?.apkContentsSigners?.firstOrNull()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures?.firstOrNull()
        }
        sig?.let { sha1Colon(it.toByteArray()) } ?: ""
    } catch (e: Exception) {
        ""
    }

    fun claudePrompt(ctx: Context, status: String = ""): String = prompt(ctx, R.raw.claude_setup_prompt, status)

    /** "Do it for me" version for people with a paid plan and Claude in Chrome. */
    fun autopilotPrompt(ctx: Context, status: String = ""): String = prompt(ctx, R.raw.claude_autopilot_prompt, status)

    private fun prompt(ctx: Context, res: Int, status: String): String {
        val raw = ctx.resources.openRawResource(res).bufferedReader().use { it.readText() }
        return fillPrompt(raw, ctx.packageName, signingSha1(ctx), BuildConfig.VERSION_NAME, status)
    }
}
