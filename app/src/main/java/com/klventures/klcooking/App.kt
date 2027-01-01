package com.klventures.klcooking

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

class CookApp : Application() {
    val repo by lazy { Repo(this) }

    override fun onCreate() {
        super.onCreate()
        CrashLog.install(this)
        SessionStore.load(this)
        Timers.restore(this)
        // keep the timers saved so an update or a phone cleanup can't lose them
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
            Timers.list.collect { SessionStore.saveTimers(this@CookApp, it) }
        }
    }
}

class AppVM(app: Application) : AndroidViewModel(app) {
    val repo = (app as CookApp).repo
    val recipes = repo.recipes
    val sync = repo.sync

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    /** Set by a klcooking://r/<id> link; the UI opens the import screen for it. */
    val pendingImport = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Text shared into the app from another app's Share menu; the editor picks it up. */
    val pendingPaste = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** Set by the Home "Paste a recipe" button; the new-recipe editor opens its paste box. */
    val openPaste = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** Set by the Home "Paste a link" button; the new-recipe editor opens its link box (or goes straight to a link on the clipboard). */
    val openLink = kotlinx.coroutines.flow.MutableStateFlow(false)

    /** A Google Sheets link shared into the app (from Claude or anywhere); the Setup guide picks it up. */
    val pendingSheet = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    fun say(m: String) { _messages.tryEmit(m) }

    /** Auto-sync when the app opens (silent; never shows Google's consent screen). */
    fun onStart() {
        if (repo.sync.value.connected) viewModelScope.launch { repo.syncNow(false)?.let(::say) }
        // look in the setup sheet before anyone has to type a missing key / web address
        viewModelScope.launch { repo.ensureSetupInfo() }
    }

    fun refresh() = viewModelScope.launch {
        if (!repo.sync.value.connected) { say("Connect Google Drive in Settings to sync."); return@launch }
        repo.syncNow(false)?.let(::say)
    }

    fun connect() = viewModelScope.launch {
        val err = repo.syncNow(true)
        say(err ?: "Connected. Your recipes are syncing with Google Drive.")
    }

    fun disconnect() { repo.disconnect(); say("Disconnected. Recipes stay on this phone and in your Drive.") }

    private fun autoSync() {
        if (repo.sync.value.connected) viewModelScope.launch { repo.syncNow(false) }
    }

    fun save(r: Recipe, done: () -> Unit) = viewModelScope.launch {
        repo.save(r)
        done()
        autoSync()
    }

    fun importCookbook(json: String) = viewModelScope.launch {
        try {
            val r = repo.importCookbook(json)
            say(
                if (r.added == 0) "Nothing new: all ${r.skipped} recipes are already in your app."
                else "Added ${r.added} recipes" + (if (r.skipped > 0) " (${r.skipped} were already here)." else ".")
            )
            autoSync()
        } catch (e: Exception) { say(e.message ?: "Couldn't read that cookbook file.") }
    }

    fun delete(id: String) = viewModelScope.launch {
        repo.delete(id)
        autoSync()
    }

    fun share(id: String, onLink: (String) -> Unit) = viewModelScope.launch {
        try {
            onLink(repo.share(id))
        } catch (e: Exception) {
            say(e.message ?: "Couldn't share.")
        }
    }

    fun unshare(id: String) = viewModelScope.launch {
        try {
            repo.unshare(id)
            say("Sharing is off. The old link no longer works.")
        } catch (e: Exception) {
            say(e.message ?: "Couldn't stop sharing.")
        }
    }

    fun handleIntent(i: Intent?) {
        if (i?.action == Intent.ACTION_SEND && i.type?.startsWith("text/") == true) {
            val shared = i.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() }
            if (shared != null) {
                if (SetupSheet.isSheetsLink(shared) && repo.setup.missing()) pendingSheet.value = shared else pendingPaste.value = shared
            }
            return
        }
        val data: Uri = i?.data ?: return
        if (data.scheme == "klcooking") {
            pendingImport.value = data.toString()
        }
    }
}
