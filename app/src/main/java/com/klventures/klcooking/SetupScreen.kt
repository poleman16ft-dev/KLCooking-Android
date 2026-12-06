package com.klventures.klcooking

import android.content.Context
import android.content.Intent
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
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp

private const val PKG = "com.klventures.klcooking"

/** One beginner step: what/why, numbered actions, optional tip. Extra buttons come from [extra]. */
private class SetupStep(
    val title: String,
    val why: String,
    val actions: List<String>,
    val tip: String? = null,
)

private val STEPS = listOf(
    SetupStep(
        "Open Google Cloud",
        "Google Cloud is Google's control room for apps. You only use a tiny, free part of it to tell Google that KL Cooking is allowed to ask for permission to use your Drive.",
        listOf(
            "Tap the button below. Your browser opens console.cloud.google.com.",
            "Sign in with the Google account (Gmail) you want your recipes saved in.",
            "If it shows Terms of Service, tick the box and tap Agree and continue.",
            "If it offers a free trial, credit or asks for a card: close it or tap Not now. You do not need it.",
        ),
        "Easier on a computer. A phone works, but turn on \"Desktop site\" in your browser menu.",
    ),
    SetupStep(
        "Create a project",
        "A project is just a folder at Google that holds your settings. Everything below must be done inside this one project.",
        listOf(
            "Tap the button below.",
            "Project name: type KL Cooking",
            "Leave Organization / Location as they are. Tap Create.",
            "Wait a few seconds. At the top of the page, check that it says KL Cooking. If it doesn't, tap the project name at the top and pick KL Cooking.",
        ),
    ),
    SetupStep(
        "Turn on the Google Drive and Sheets APIs",
        "These switches let apps in your project talk to Google Drive (your recipes) and Google Sheets (your private setup sheet). Both are free.",
        listOf(
            "Tap the button below. It opens the Google Drive API page.",
            "Make sure KL Cooking is the project shown at the top.",
            "Tap the blue Enable button. If you see Manage instead, it is already on.",
            "Now tap the second button below (Google Sheets API) and tap Enable there too. It lets the app read your private setup sheet.",
        ),
    ),
    SetupStep(
        "Set up the consent screen",
        "This is the screen Google shows when you tap Connect in the app (\"KL Cooking wants to…\"). Google requires it, even if you are the only user. The two scopes below are the only things the app can ask for.",
        listOf(
            "Tap the button below to open Google Auth Platform. Tap Get started.",
            "App name: KL Cooking. User support email: pick your Gmail. Tap Next.",
            "Audience: choose External. Tap Next.",
            "Contact email: your Gmail. Tap Next, tick the policy box, tap Continue, then Create.",
            "Left menu → Data Access → Add or remove scopes → tick the scope that ends in /auth/drive.file (\"See, edit, create and delete only the specific Google Drive files you use with this app\"). Also tick the one that ends in /auth/spreadsheets.readonly (\"See all your Google Sheets spreadsheets\"), so the app can read your private setup sheet. → Update → Save. Do NOT pick the plain \"…/auth/drive\" one.",
            "Left menu → Audience → Test users → Add users → type your Gmail → Save.",
        ),
        "While the app is \"In testing\", only the Gmails you list can sign in, and Google may ask you to sign in again about once a week. When you are ready, tap Publish app on the Audience page. This scope is not sensitive, so Google does not need to review it.",
    ),
    SetupStep(
        "Create the Android sign-in key",
        "This tells Google exactly which app is allowed to sign in: its name and its signing fingerprint (SHA-1). It must match what's in the box at the top of this screen. This is the step the error UNREGISTERED_ON_API_CONSOLE is asking for.",
        listOf(
            "Tap Copy next to Package name and SHA-1 at the top of this screen whenever you need them.",
            "Tap the button below (Google Auth Platform → Clients → Create client).",
            "Application type: Android. Name: KL Cooking Android.",
            "Package name: paste the one from the top of this screen.",
            "SHA-1 certificate fingerprint: paste the one from the top of this screen (with the colons).",
            "Leave the other options alone. Tap Create.",
            "Wait 5 minutes (Google says it can take up to a few hours) before you tap Connect.",
        ),
        "Installing from the Google Play Store? Play re-signs the app with its own key. Make a second Android client with the same package name and the SHA-1 from Play Console → your app → Test and release → App integrity → App signing key certificate.",
    ),
    SetupStep(
        "Create an API key (for sharing)",
        "Sharing recipes by link needs a free key so the website and app can read the recipes you choose to share. Skip this step if you only want backup.",
        listOf(
            "Tap the button below to open Credentials.",
            "Tap Create credentials → API key. A box shows the key. Tap Copy.",
            "Tap Edit API key (or the key's name) → API restrictions → Restrict key → tick Google Drive API → Save.",
            "Come back here and paste the key into the box below. It saves as you type.",
        ),
        "Keep the key private. It is restricted to the Drive API, which limits what it can do.",
    ),
    SetupStep(
        "Put the recipe website online (optional)",
        "Shared links open on a small website that matches the app. It is free to host. Skip this if you only want backup or you only share inside the app.",
        listOf(
            "You need a computer for this one.",
            "In the KLCooking folder (from the zip), open web/config.js and replace PASTE_YOUR_API_KEY_HERE with your API key.",
            "Install Node.js, then in a terminal run: npm install -g firebase-tools",
            "Run: firebase login, then in the project folder: firebase init hosting (public directory: web; single-page app: No; do not overwrite files).",
            "Run: firebase deploy --only hosting. It prints your website address.",
            "Come back here and paste that address into the box below (ending with a slash).",
        ),
        "Don't want to type commands? Use the Claude prompt at the bottom of this screen. Claude will walk you through it one tiny step at a time. GitHub Pages also works.",
    ),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(vm: AppVM, onBack: () -> Unit, onSettings: () -> Unit) {
    val ctx = LocalContext.current
    val uri = LocalUriHandler.current
    val clip = LocalClipboardManager.current
    val sync by vm.sync.collectAsState()
    val prefs = remember { ctx.getSharedPreferences("klsetup", Context.MODE_PRIVATE) }
    var done by remember { mutableStateOf(prefs.getStringSet("done", emptySet()).orEmpty()) }
    val sha1 = remember { AppInfo.signingSha1(ctx) }
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(vm.repo.apiKey) }
    var web by remember { mutableStateOf(vm.repo.webBase) }
    var sheet by remember { mutableStateOf(vm.repo.setupSheetLink) }
    var loading by remember { mutableStateOf(false) }
    var sheetMsg by remember { mutableStateOf<String?>(null) }
    var sheetErr by remember { mutableStateOf(false) }
    fun checkPrivate() {
        loading = true; sheetMsg = null
        scope.launch {
            val link = SetupSheet.extractLink(sheet) ?: sheet.trim()
            vm.repo.setup.saveSheetLink(link)
            val msg = vm.repo.checkSetupSheet(interactive = true, onlyMissing = false)
            key = vm.repo.apiKey; web = vm.repo.webBase
            sheetErr = msg != null && !msg.startsWith("From your") && !msg.startsWith("Checked")
            sheetMsg = msg
            loading = false
        }
    }

    fun loadPublic() {
        loading = true; sheetMsg = null
        scope.launch {
            try {
                val info = vm.repo.loadSetupSheet(sheet)
                key = vm.repo.apiKey; web = vm.repo.webBase
                sheetErr = false
                sheetMsg = "Loaded: " + listOfNotNull(
                    if (info.apiKey.isNotBlank()) "API key" else null,
                    if (info.webAddress.isNotBlank()) "web address" else null,
                ).joinToString(" and ") + ". Saved on this phone."
            } catch (e: Exception) {
                sheetErr = true
                sheetMsg = e.message ?: "Couldn't read that sheet."
            }
            loading = false
        }
    }

    fun status() = setupStatus(sync.connected, vm.repo.apiKey.isNotBlank(), vm.repo.webBase, vm.repo.setupSheetLink.isNotBlank())

    fun toggle(i: Int, on: Boolean) {
        val k = i.toString()
        done = if (on) done + k else done - k
        prefs.edit().putStringSet("done", done).apply()
    }

    val links = listOf(
        "Open Google Cloud" to "https://console.cloud.google.com/",
        "Create the project" to "https://console.cloud.google.com/projectcreate",
        "Open the Drive API page" to "https://console.cloud.google.com/apis/library/drive.googleapis.com",
        "Open Google Auth Platform" to "https://console.cloud.google.com/auth/overview",
        "Create the Android client" to "https://console.cloud.google.com/auth/clients/create",
        "Open Credentials" to "https://console.cloud.google.com/apis/credentials",
        null to "",
    )

    SheetSavedDialog(vm)

    // a sheet link shared into the app (e.g. from Claude): fill it in and check it right away
    LaunchedEffect(Unit) {
        vm.pendingSheet.value?.let { shared ->
            vm.pendingSheet.value = null
            sheet = SetupSheet.extractLink(shared) ?: shared
            checkPrivate()
        } ?: vm.repo.ensureSetupInfo().also { key = vm.repo.apiKey; web = vm.repo.webBase }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Setup guide") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SheetReminderCard(vm)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Read this first", style = MaterialTheme.typography.titleMedium)
                    listOf(
                        "Free. You never need a credit card.",
                        "About 15 to 20 minutes, done once.",
                        "Your recipes are saved in your own Google Drive, in a folder called KL Cooking. The app can't see anything else in your Drive.",
                        "Tick each card when you finish it. We remember where you are.",
                        "Stuck? Scroll to the bottom and let Claude walk you through it.",
                        "The app works without any of this. Setup only adds backup and sharing.",
                    ).forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Have a paid Claude plan? Let Claude do it", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Claude can click through the Google Cloud pages for you in your own Chrome browser and hand you the API key. " +
                            "It needs a computer with Chrome and the free Claude in Chrome extension, signed in to your paid Claude account " +
                            "(it doesn't work on phones). You still sign in to Google yourself, and you tap Connect in this app at the end.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text("1.  Tap the button. It opens Claude with the prompt already typed in.", style = MaterialTheme.typography.bodyLarge)
                    Text("2.  Press send. (Box empty? The prompt is also copied: paste it. On your phone? Use Send to my computer, since Chrome control needs a computer.)", style = MaterialTheme.typography.bodyLarge)
                    Text("3.  Watch Claude work in Chrome. Say \"done\" when it asks you to sign in.", style = MaterialTheme.typography.bodyLarge)
                    Text("4.  Claude saves your setup info in a Google Sheet and gives you its link. Paste the link in the Setup sheet card below and tap Load. Then tap Connect.", style = MaterialTheme.typography.bodyLarge)
                    Button(
                        onClick = {
                            openClaudeWith(ctx, clip, AppInfo.autopilotPrompt(ctx, status()))
                            vm.say("Opening Claude. If the box is empty, paste: the prompt is copied.")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Set up with Claude") }
                    OutlinedButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, AppInfo.autopilotPrompt(ctx, status()))
                                putExtra(Intent.EXTRA_SUBJECT, "KL Cooking: Claude setup prompt")
                            }
                            ctx.startActivity(Intent.createChooser(send, "Send the prompt to my computer…"))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Send to my computer (email, Drive, Messages)") }
                    TextButton(onClick = { uri.openUri("https://support.claude.com/en/articles/12012173") }) {
                        Text("How to get Claude in Chrome")
                    }
                }
            }

            val sheetStatus by vm.repo.setup.sheetStatus.collectAsState()
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Setup sheet (private)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Keep your setup info (API key, website address) in one private Google Sheet, such as your KL Master Config. " +
                            "Paste its link once. From then on the app looks in the sheet first whenever it is missing something, " +
                            "and only asks you if the sheet doesn't have it.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        "The sheet stays private. The app reads it with your own Google sign-in, in read-only mode, and only the tab named \"KL Cooking\" " +
                            "(column A = Setting, column B = Value; rows api_key and web_address). " +
                            "Google's permission for this covers viewing your sheets, but the app only reads that one tab. " +
                            "You'll see an \"unverified app\" notice. That's expected for your own app.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        sheet, { sheet = it; sheetMsg = null },
                        label = { Text("Link to your setup sheet") }, placeholder = { Text("https://docs.google.com/spreadsheets/d/…") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    )
                    if (sheet.isBlank()) {
                        Button(
                            enabled = !loading,
                            onClick = {
                                loading = true; sheetMsg = null
                                scope.launch {
                                    val msg = vm.repo.ensureMasterSheet(interactive = true)
                                    sheet = vm.repo.setupSheetLink
                                    sheetErr = sheet.isBlank()
                                    sheetMsg = msg
                                    loading = false
                                }
                            },
                        ) { Text(if (loading) "Working…" else "Make my setup sheet") }
                        Text(
                            "No sheet yet? Tap this and the app makes a private one called KL Master Config in your own Google Drive. " +
                                "It also does this by itself once you connect Google Drive.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else if (sheet.isNotBlank() && SetupSheet.sheetId(sheet) != null) {
                        TextButton(onClick = { SetupSheet.openUrl(sheet)?.let { uri.openUri(it) } }) { Text("Open my setup sheet") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { clip.getText()?.text?.let { sheet = SetupSheet.extractLink(it) ?: it; sheetMsg = null } }) { Text("Paste") }
                        Button(
                            enabled = sheet.isNotBlank() && !loading,
                            onClick = { checkPrivate() },
                        ) { Text(if (loading) "Checking…" else "Check my setup sheet") }
                    }
                    (sheetMsg ?: sheetStatus)?.let {
                        Text(it, color = if (sheetErr) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    Text(
                        "Tip: in your chat with Claude, share the sheet link to KL Cooking and it lands here.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        enabled = sheet.isNotBlank() && !loading,
                        onClick = { loadPublic() },
                    ) { Text("Old way: load from a public link instead") }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This app's details (Google asks for these)", style = MaterialTheme.typography.titleMedium)
                    CopyRow("Package name", PKG, clip)
                    CopyRow("SHA-1 fingerprint", sha1.ifBlank { "Couldn't read it" }, clip)
                    Text("Version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            STEPS.forEachIndexed { i, step ->
                val n = i + 1
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            StepBadge(n)
                            Text(step.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            Checkbox(checked = done.contains(i.toString()), onCheckedChange = { toggle(i, it) })
                        }
                        Text(step.why, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        step.actions.forEachIndexed { j, a -> Text("${j + 1}.  $a", style = MaterialTheme.typography.bodyLarge) }
                        step.tip?.let { Text("Tip: $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.secondary) }
                        val l = links[i]
                        if (l.first != null) {
                            Button(onClick = { uri.openUri(l.second) }, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                                Text(l.first!!)
                                Spacer(Modifier.padding(4.dp))
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null)
                            }
                        }
                        if (i == 2) OutlinedButton(
                            onClick = { uri.openUri("https://console.cloud.google.com/apis/library/sheets.googleapis.com") },
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                        ) { Text("Open the Google Sheets API page") }
                        if (i == 5) OutlinedTextField(
                            key, { key = it; vm.repo.apiKey = it },
                            label = { Text("Google API key (starts with AIza)") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                        )
                        if (i == 6) OutlinedTextField(
                            web, { web = it; vm.repo.webBase = it },
                            label = { Text("Web address (ends with /)") }, placeholder = { Text("https://klcooking.web.app/") },
                            singleLine = true, modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        )
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepBadge(STEPS.size + 1)
                        Text("Connect Google Drive", style = MaterialTheme.typography.titleMedium)
                    }
                    if (sync.connected) {
                        Text("Connected. You're done.", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.titleMedium)
                    } else {
                        Text(
                            "Finished the cards above? Tap Connect, pick your Gmail, then tap Allow. If you see an error, check the list below.",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        sync.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                        Button(onClick = { vm.connect() }, enabled = !sync.syncing, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                            Text(if (sync.syncing) "Connecting…" else "Connect Google Drive")
                        }
                    }
                }
            }

            val pendingPrivate by vm.repo.setup.reminder.collectAsState()
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        StepBadge(STEPS.size + 2)
                        Text("Make the setup sheet private", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        "Only if you used a setup sheet. Once the app says the key is saved, set the sheet back to private. " +
                            "Your key now lives in the app, which keeps working without the sheet.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(
                        "Tap Open my sheet.",
                        "Tap Share.",
                        "Under General access, change Anyone with the link back to Restricted.",
                        "Come back and tap Done, it's private.",
                    ).forEachIndexed { j, a -> Text("${j + 1}.  $a", style = MaterialTheme.typography.bodyLarge) }
                    if (pendingPrivate) {
                        val sheetUrl = SetupSheet.openUrl(vm.repo.setup.sheetLink)
                        if (sheetUrl != null) OutlinedButton(onClick = { uri.openUri(sheetUrl) }, modifier = Modifier.fillMaxWidth()) { Text("Open my sheet") }
                        Button(onClick = { vm.repo.setup.markPrivate() }, modifier = Modifier.fillMaxWidth().height(48.dp)) { Text("Done, it's private") }
                    } else {
                        Text("Nothing to do. Your sheet is marked private (or you didn't use one).", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("If you see an error", style = MaterialTheme.typography.titleMedium)
                    listOf(
                        "UNREGISTERED_ON_API_CONSOLE, \"Unknown error [8]\" or error 10 → Step 5. The package name and SHA-1 must match the box at the top exactly, and it must be made in the same project as Step 3. Brand-new? Wait a few minutes, up to a few hours.",
                        "accessNotConfigured, or \"Sheets API has not been used\" → Step 3. The Drive API or the Google Sheets API isn't on in this project.",
                        "\"Access blocked\" or \"app not verified\" → Step 4. Add your Gmail under Audience → Test users, and use that same account.",
                        "Installed from Google Play and it fails → Step 5 tip: add the Play signing key as a second Android client.",
                        "Connected, but sharing says \"isn't available\" → Steps 6 and 7: API key missing or web address not set.",
                        "Asked for a credit card → close the page. Nothing here needs one.",
                    ).forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
                }
            }

            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Let Claude walk you through it", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Tap the button: Claude opens with this prompt already typed in. Press send. " +
                            "Claude will guide you one tiny step at a time, assume you know nothing, and help fix any error. " +
                            "Your app's exact package name and SHA-1 are already filled in.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = {
                            openClaudeWith(ctx, clip, AppInfo.claudePrompt(ctx, status()))
                            vm.say("Opening Claude. If the box is empty, paste: the prompt is copied.")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Open Claude with this prompt") }
                    OutlinedButton(
                        onClick = { clip.setText(AnnotatedString(AppInfo.claudePrompt(ctx, status()))); vm.say("Prompt copied.") },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Filled.ContentCopy, null)
                        Spacer(Modifier.padding(4.dp))
                        Text("Just copy it")
                    }
                    OutlinedButton(
                        onClick = {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"; putExtra(Intent.EXTRA_TEXT, AppInfo.claudePrompt(ctx, status()))
                            }
                            ctx.startActivity(Intent.createChooser(send, "Send the prompt to…"))
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Share the prompt") }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** Opens a new Claude chat with the prompt prefilled; also copies it as a fallback. */
private fun openClaudeWith(ctx: Context, clip: androidx.compose.ui.platform.ClipboardManager, prompt: String) {
    clip.setText(AnnotatedString(prompt))
    try {
        ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(claudeNewChatUrl(prompt))))
    } catch (e: Exception) { /* no app or browser: the prompt is still on the clipboard */ }
}

@Composable
private fun CopyRow(label: String, value: String, clip: androidx.compose.ui.platform.ClipboardManager) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.bodyLarge)
        }
        OutlinedButton(onClick = { clip.setText(AnnotatedString(value)) }) { Text("Copy") }
    }
}
