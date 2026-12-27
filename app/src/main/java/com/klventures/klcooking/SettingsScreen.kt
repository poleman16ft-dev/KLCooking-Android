package com.klventures.klcooking

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: AppVM, onBack: () -> Unit, onImport: () -> Unit, onSetup: () -> Unit) {
    val sync by vm.sync.collectAsState()
    val uri = LocalUriHandler.current
    var key by remember { mutableStateOf(vm.repo.apiKey) }
    var web by remember { mutableStateOf(vm.repo.webBase) }
    val ctx = LocalContext.current
    val openBook = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            val text = try { ctx.contentResolver.openInputStream(u)?.bufferedReader()?.use { it.readText() } } catch (e: Exception) { null }
            if (text == null) vm.say("Couldn't open that file.") else vm.importCookbook(text)
        }
    }
    val saveBook = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        if (u != null) {
            try {
                ctx.contentResolver.openOutputStream(u)?.bufferedWriter()?.use { it.write(Cookbook.export(vm.repo.recipes.value)) }
                vm.say("Saved your cookbook (${vm.repo.recipes.value.size} recipes). Photos are not included.")
            } catch (e: Exception) { vm.say("Couldn't save the file.") }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SheetReminderCard(vm)
            Button(onClick = onSetup, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Setup guide (start here)") }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Google Drive backup", style = MaterialTheme.typography.titleMedium)
                    if (!sync.connected) {
                        Text(
                            "Connect to save your recipes and photos in a \"KL Cooking\" folder in your own Google Drive. " +
                                "The app can only see files it creates.",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        sync.error?.let {
                            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = onSetup, modifier = Modifier.fillMaxWidth()) { Text("Open the setup guide") }
                        }
                        Button(onClick = { vm.connect() }, enabled = !sync.syncing, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            if (sync.syncing) CircularProgressIndicator(Modifier.height(20.dp), strokeWidth = 2.dp) else Text("Connect Google Drive")
                        }
                    } else {
                        Text("Connected", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleMedium)
                        if (sync.lastSync > 0) {
                            Text("Last sync: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(sync.lastSync)),
                                style = MaterialTheme.typography.bodyMedium)
                        }
                        sync.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { vm.refresh() }, enabled = !sync.syncing) { Text(if (sync.syncing) "Syncing…" else "Sync now") }
                            OutlinedButton(onClick = { vm.disconnect() }) { Text("Disconnect") }
                        }
                        TextButton(onClick = { uri.openUri("https://myaccount.google.com/permissions") }) {
                            Text("Remove access in my Google account")
                        }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cookbook", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Your recipes are saved on this phone, and in your Google Drive \"KL Cooking\" folder once connected. " +
                            "Export saves your whole cookbook as one file you can send to anyone. Import adds the recipes from a cookbook file " +
                            "(recipes already in the app are skipped).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { openBook.launch(arrayOf("*/*")) }) { Text("Import cookbook") }
                        OutlinedButton(onClick = { saveBook.launch(Cookbook.FILE_NAME) }) { Text("Export cookbook") }
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sharing", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Shared recipes open on your KL Cooking website. Enter its address and a Google API key " +
                            "(both explained in the setup guide).",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        web, { web = it; vm.repo.webBase = it },
                        label = { Text("Web address") }, placeholder = { Text("https://klcooking.web.app/") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    OutlinedTextField(
                        key, { key = it; vm.repo.apiKey = it },
                        label = { Text("Google API key") }, placeholder = { Text("AIza…") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { uri.openUri("https://console.cloud.google.com/apis/credentials") }) {
                        Text("Open Google Cloud credentials page")
                    }
                }
            }

            OutlinedButton(onClick = onImport, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Open a shared recipe by link")
            }

            UpdateCheckRow()

            Spacer(Modifier.height(8.dp))
            Text(
                "KL Cooking v${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
