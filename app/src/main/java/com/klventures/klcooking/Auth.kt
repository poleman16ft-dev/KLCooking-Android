package com.klventures.klcooking

import androidx.activity.ComponentActivity
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Google sign-in + Drive permission in one step. The scope is drive.file: the app can only see
 * files it created itself, never the rest of your Drive.
 */
class Auth(private val activity: ComponentActivity) {
    private var pending: CompletableDeferred<String?>? = null

    private val launcher = activity.registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        try {
            val res = Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(r.data)
            pending?.complete(res.accessToken)
        } catch (e: Exception) {
            pending?.completeExceptionally(e)
        }
    }

    /** [sheets] = ask for read-only access to Google Sheets instead (only when a setup sheet is used). */
    suspend fun token(interactive: Boolean, sheets: Boolean = false): String? {
        val scope = if (sheets) SheetsApi.SCOPE else "https://www.googleapis.com/auth/drive.file"
        val req = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(scope)))
            .build()
        val res = Identity.getAuthorizationClient(activity).authorize(req).await()
        if (!res.hasResolution()) return res.accessToken
        if (!interactive) return null
        val d = CompletableDeferred<String?>()
        pending = d
        withContext(Dispatchers.Main) {
            launcher.launch(IntentSenderRequest.Builder(res.pendingIntent!!.intentSender).build())
        }
        return d.await()
    }
}
