package com.klventures.klcooking

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val vm: AppVM by viewModels()
    private lateinit var auth: Auth

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        auth = Auth(this)
        vm.repo.tokenProvider = { interactive -> auth.token(interactive) }
        vm.repo.sheetsTokenProvider = { interactive -> auth.token(interactive, sheets = true) }
        Timers.ensureChannel(this)
        if (savedInstanceState == null) {
            vm.handleIntent(intent)
            vm.onStart()
        }
        setContent { KLTheme { AppRoot(vm) } }
    }

    override fun onStop() {
        Timers.appVisible = false
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        Timers.appVisible = true
        UpdateCheck.run(this)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        vm.handleIntent(intent)
    }
}
