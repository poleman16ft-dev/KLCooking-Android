package com.klventures.klcooking

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import android.net.Uri

@Composable
fun AppRoot(vm: AppVM) {
    val nav = rememberNavController()
    val snack = remember { SnackbarHostState() }
    val pending by vm.pendingImport.collectAsState()
    val sharedIn by vm.pendingPaste.collectAsState()

    LaunchedEffect(Unit) { vm.messages.collect { snack.showSnackbar(it) } }
    LaunchedEffect(pending) {
        pending?.let {
            nav.navigate("import?link=${Uri.encode(it)}")
            vm.pendingImport.value = null
        }
    }

    LaunchedEffect(sharedIn) { if (sharedIn != null) nav.navigate("edit/new") }
    val sharedSheet by vm.pendingSheet.collectAsState()
    LaunchedEffect(sharedSheet) { if (sharedSheet != null) nav.navigate("setup") }

    // remember where you are, and after an app update go straight back to it
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) {
        val rs = SessionStore.resume
        if (rs != null && !SessionStore.navDone) {
            SessionStore.navDone = true
            nav.navigate("recipe/${rs.id}")
            if (rs.route == "cook") nav.navigate("cook/${rs.id}") else SessionStore.finishResume(ctx)
        }
    }
    LaunchedEffect(nav) {
        nav.currentBackStackEntryFlow.collect { e ->
            val id = e.arguments?.getString("id")
            when {
                id != null && e.destination.route == "recipe/{id}" -> SessionStore.saveRoute(ctx, "recipe", id)
                id != null && e.destination.route == "cook/{id}" -> SessionStore.saveRoute(ctx, "cook", id)
                else -> SessionStore.clearRoute(ctx)
            }
        }
    }

    CrashReportDialog()

    Box(Modifier.fillMaxSize()) {
        NavHost(nav, startDestination = "home") {
            composable("home") {
                HomeScreen(
                    vm,
                    onOpen = { nav.navigate("recipe/$it") },
                    onNew = { nav.navigate("edit/new") },
                    onPaste = { vm.openPaste.value = true; nav.navigate("edit/new") },
                    onPasteLink = { vm.openLink.value = true; nav.navigate("edit/new") },
                    onSettings = { nav.navigate("settings") },
                    onSetup = { nav.navigate("setup") },
                )
            }
            composable("recipe/{id}", listOf(navArgument("id") { type = NavType.StringType })) {
                val id = it.arguments!!.getString("id")!!
                DetailScreen(
                    vm, id,
                    onBack = { nav.popBackStack() },
                    onEdit = { nav.navigate("edit/$id") },
                    onCook = { nav.navigate("cook/$id") },
                )
            }
            composable("edit/{id}", listOf(navArgument("id") { type = NavType.StringType })) {
                EditorScreen(vm, it.arguments!!.getString("id")!!, onClose = { nav.popBackStack() })
            }
            composable("cook/{id}", listOf(navArgument("id") { type = NavType.StringType })) {
                CookScreen(
                    vm, it.arguments!!.getString("id")!!,
                    onClose = { nav.popBackStack() },
                    onAppHome = { nav.popBackStack("home", false) },
                )
            }
            composable("settings") {
                SettingsScreen(
                    vm, onBack = { nav.popBackStack() }, onImport = { nav.navigate("import?link=") },
                    onSetup = { nav.navigate("setup") },
                )
            }
            composable("setup") {
                SetupScreen(vm, onBack = { nav.popBackStack() }, onSettings = { nav.navigate("settings") })
            }
            composable(
                "import?link={link}",
                listOf(navArgument("link") { type = NavType.StringType; defaultValue = "" }),
            ) {
                ImportScreen(
                    vm, it.arguments?.getString("link").orEmpty(),
                    onBack = { nav.popBackStack() },
                    onImported = { id ->
                        nav.popBackStack("home", false)
                        nav.navigate("recipe/$id")
                    },
                )
            }
        }
        SnackbarHost(
            snack,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(),
        ) { Snackbar(it) }
    }
}
