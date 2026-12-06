package com.klventures.klcooking

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.material.icons.filled.ContentPaste
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditorScreen(vm: AppVM, id: String, onClose: () -> Unit) {
    val repo = vm.repo
    val isNew = id == "new"
    val initial = remember(id) { if (isNew) Recipe(id = repo.newId()) else repo.recipe(id) ?: Recipe(id = repo.newId()) }

    var title by remember { mutableStateOf(initial.title) }
    var description by remember { mutableStateOf(initial.description) }
    var servings by remember { mutableStateOf(initial.servings) }
    var prep by remember { mutableStateOf(if (initial.prepMin > 0) initial.prepMin.toString() else "") }
    var cook by remember { mutableStateOf(if (initial.cookMin > 0) initial.cookMin.toString() else "") }
    var tags by remember { mutableStateOf(initial.tags.joinToString(", ")) }
    var cover by remember { mutableStateOf(initial.cover) }
    val ingredients = remember { mutableStateListOf<Ingredient>().apply { addAll(initial.ingredients.ifEmpty { listOf(Ingredient()) }) } }
    val steps = remember { mutableStateListOf<Step>().apply { addAll(initial.steps.ifEmpty { listOf(Step()) }) } }
    var titleError by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }

    fun build() = initial.copy(
        title = title.trim(),
        description = description.trim(),
        servings = servings.trim(),
        prepMin = prep.toIntOrNull() ?: 0,
        cookMin = cook.toIntOrNull() ?: 0,
        tags = tags.split(",").map { it.trim().trimStart('#') }.filter { it.isNotEmpty() },
        cover = cover,
        ingredients = ingredients.filter { it.name.isNotBlank() || it.amount.isNotBlank() },
        steps = steps.filter { it.text.isNotBlank() || it.photo != null },
    )

    fun changed(): Boolean = build() != initial

    fun tryClose() { if (changed()) confirmDiscard = true else onClose() }
    BackHandler { tryClose() }

    val pickCover = rememberPhotoPicker(repo) { cover = it.copy(n = cover?.n ?: "") }

    // ---- paste a recipe (text or link) -> preview -> apply
    val scope = rememberCoroutineScope()
    val scroll = rememberScrollState()
    val clipboard = LocalClipboardManager.current
    var showPaste by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var finding by remember { mutableStateOf(false) }
    var pasteError by remember { mutableStateOf<String?>(null) }
    var showLink by remember { mutableStateOf(false) }
    var linkText by remember { mutableStateOf("") }
    var linkError by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Imported?>(null) }
    var useCover by remember { mutableStateOf(true) }
    val hasContent = title.isNotBlank() || ingredients.any { it.name.isNotBlank() } || steps.any { it.text.isNotBlank() }

    fun runLookup(text: String, fromLink: Boolean = false) {
        scope.launch {
            finding = true; pasteError = null; linkError = null
            try {
                preview = repo.lookupRecipe(text)
                useCover = true
                showPaste = false; showLink = false
            } catch (e: Exception) {
                val msg = e.message ?: "Couldn't read that."
                if (fromLink) { linkText = text; linkError = msg; showLink = true }
                else { pasteText = text; pasteError = msg; showPaste = true }
            }
            finding = false
        }
    }

    /** The first web address in some text, or null. */
    fun firstUrl(text: String): String? =
        Regex("https?://[^\\s<>\"']+").find(text)?.value?.trimEnd('.', ',', ')', ';')

    // Home's "Paste a recipe" button opens the paste box straight away
    LaunchedEffect(Unit) {
        if (vm.openPaste.value) { vm.openPaste.value = false; pasteError = null; showPaste = true }
    }

    // Home's "Paste a link" button: go straight to a link on the clipboard, otherwise ask for one
    LaunchedEffect(Unit) {
        if (vm.openLink.value) {
            vm.openLink.value = false
            val url = clipboard.getText()?.text?.let { firstUrl(it) }
            if (url != null) { linkText = url; runLookup(url, fromLink = true) } else { linkError = null; showLink = true }
        }
    }

    // something was shared into the app from another app
    LaunchedEffect(Unit) {
        vm.pendingPaste.value?.let { shared ->
            vm.pendingPaste.value = null
            pasteText = shared
            runLookup(shared)
        }
    }

    fun applyImported(imp: Imported) {
        val p = imp.parsed
        if (p.title.isNotBlank()) title = p.title
        description = p.description
        servings = p.servings
        prep = if (p.prepMin > 0) p.prepMin.toString() else ""
        cook = if (p.cookMin > 0) p.cookMin.toString() else ""
        tags = p.tags.joinToString(", ")
        ingredients.clear(); ingredients.addAll(p.ingredients.ifEmpty { listOf(Ingredient()) })
        steps.clear()
        steps.addAll(
            if (p.steps.isEmpty()) listOf(Step())
            else p.steps.mapIndexed { i, st -> imp.stepPhotos.getOrNull(i)?.let { ph -> st.copy(photo = ph) } ?: st }
        )
        if (useCover && imp.cover != null) cover = imp.cover
        preview = null; pasteText = ""
        vm.say("Filled in ${p.ingredients.size} ingredients, ${p.steps.size} steps" +
            (if (p.timerCount > 0) " and ${p.timerCount} timers" else "") +
            (if (imp.stepPhotos.any { it != null }) ", with ${imp.stepPhotos.count { it != null }} step photos" else "") +
            ". Check it over, then Save.")
        scope.launch { scroll.animateScrollTo(0) }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text(if (isNew) "New recipe" else "Edit recipe") },
                navigationIcon = { IconButton(onClick = ::tryClose) { Icon(Icons.Filled.Close, "Close") } },
                actions = {
                    Button(onClick = {
                        if (title.isBlank()) { titleError = true; return@Button }
                        vm.save(build()) { onClose() }
                    }, modifier = Modifier.padding(end = 8.dp)) { Text("Save") }
                },
            )
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(scroll)
                .padding(horizontal = 16.dp).navigationBarsPadding(),
        ) {
            if (isNew || !hasContent) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Have the recipe somewhere else?", style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer)
                        Text("Paste the text or a link and we'll fill this in for you. You'll check it first.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(top = 4.dp, bottom = 10.dp))
                        Button(onClick = { pasteError = null; showPaste = true }, enabled = !finding) {
                            if (finding) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                            else Icon(Icons.Filled.ContentPaste, null, Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (finding) "Reading…" else "Paste a recipe")
                        }
                    }
                }
            }

            // cover photo
            Box(
                Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(20.dp)).clickable { pickCover() },
                contentAlignment = Alignment.Center,
            ) {
                RecipePhoto(cover, repo, Modifier.fillMaxSize())
                if (cover == null) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Filled.AddAPhoto, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary)
                        Text("Add a photo of the finished dish", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
            cover?.let { c ->
                OutlinedTextField(
                    value = c.n, onValueChange = { cover = c.copy(n = it) },
                    label = { Text("Note about this photo (optional)") },
                    placeholder = { Text("e.g. Golden brown and ready to serve") },
                    minLines = 1, maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                TextButton(onClick = { cover = null }) { Text("Remove photo") }
            }

            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = title, onValueChange = { title = it; titleError = false },
                label = { Text("Recipe name") }, singleLine = true, isError = titleError,
                supportingText = if (titleError) ({ Text("Give your recipe a name") }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = description, onValueChange = { description = it },
                label = { Text("Description (optional)") }, minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(servings, { servings = it }, label = { Text("Serves") }, singleLine = true,
                    modifier = Modifier.weight(1f))
                OutlinedTextField(prep, { prep = it.filter(Char::isDigit).take(4) }, label = { Text("Prep min") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                OutlinedTextField(cook, { cook = it.filter(Char::isDigit).take(4) }, label = { Text("Cook min") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = tags, onValueChange = { tags = it },
                label = { Text("Tags (comma separated)") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle("Ingredients")
            ingredients.forEachIndexed { i, ing ->
                Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        ing.amount, { ingredients[i] = ing.copy(amount = it) },
                        placeholder = { Text("1 cup") }, singleLine = true, modifier = Modifier.width(110.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    OutlinedTextField(
                        ing.name, { ingredients[i] = ing.copy(name = it) },
                        placeholder = { Text("flour") }, singleLine = true, modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { if (ingredients.size > 1) ingredients.removeAt(i) else ingredients[i] = Ingredient() }) {
                        Icon(Icons.Filled.Delete, "Remove ingredient")
                    }
                }
            }
            OutlinedButton(onClick = { ingredients.add(Ingredient()) }) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Add ingredient")
            }

            SectionTitle("Steps")
            steps.forEachIndexed { i, step ->
                StepEditor(
                    repo, i, step, last = i == steps.lastIndex,
                    onChange = { steps[i] = it },
                    onUp = { if (i > 0) { val t = steps[i]; steps[i] = steps[i - 1]; steps[i - 1] = t } },
                    onDown = { if (i < steps.lastIndex) { val t = steps[i]; steps[i] = steps[i + 1]; steps[i + 1] = t } },
                    onDelete = { if (steps.size > 1) steps.removeAt(i) else steps[i] = Step() },
                )
                Spacer(Modifier.height(10.dp))
            }
            OutlinedButton(onClick = { steps.add(Step()) }) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text("Add step")
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    if (showPaste) {
        AlertDialog(
            onDismissRequest = { if (!finding) showPaste = false },
            title = { Text("Paste a recipe") },
            text = {
                Column {
                    OutlinedTextField(
                        value = pasteText, onValueChange = { pasteText = it; pasteError = null },
                        label = { Text("Recipe text or link") },
                        minLines = 6, maxLines = 10,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { clipboard.getText()?.text?.let { pasteText = it; pasteError = null } }) {
                        Icon(Icons.Filled.ContentPaste, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste from clipboard")
                    }
                    pasteError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    if (hasContent) {
                        Text(
                            "This replaces the text already in this recipe. Step photos will be removed.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { runLookup(pasteText) }, enabled = pasteText.isNotBlank() && !finding) {
                    if (finding) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Find recipe")
                }
            },
            dismissButton = { TextButton(onClick = { showPaste = false }, enabled = !finding) { Text("Cancel") } },
        )
    }

    if (showLink) {
        AlertDialog(
            onDismissRequest = { if (!finding) showLink = false },
            title = { Text("Paste a link") },
            text = {
                Column {
                    OutlinedTextField(
                        value = linkText, onValueChange = { linkText = it; linkError = null },
                        label = { Text("Recipe web address") },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    TextButton(onClick = { clipboard.getText()?.text?.let { linkText = firstUrl(it) ?: it; linkError = null } }) {
                        Icon(Icons.Filled.ContentPaste, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste from clipboard")
                    }
                    Text(
                        "The app brings in the ingredients, steps, times, photos, nutrition and the source.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    linkError?.let {
                        Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                    }
                    if (hasContent) {
                        Text(
                            "This replaces the text already in this recipe. Step photos will be removed.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val u = firstUrl(linkText)
                        if (u == null) linkError = "That doesn't look like a web address. It should start with http."
                        else runLookup(u, fromLink = true)
                    },
                    enabled = linkText.isNotBlank() && !finding,
                ) { if (finding) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Find recipe") }
            },
            dismissButton = { TextButton(onClick = { showLink = false }, enabled = !finding) { Text("Cancel") } },
        )
    }

    preview?.let { imp ->
        ImportPreview(
            repo = repo, imp = imp, useCover = useCover, onUseCover = { useCover = it },
            onApply = { applyImported(imp) },
            onCancel = { preview = null },
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            text = { Text("Your edits to this recipe haven't been saved.") },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; onClose() }) { Text("Discard") } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") } },
        )
    }
}

@Composable
private fun StepEditor(
    repo: Repo, index: Int, step: Step, last: Boolean,
    onChange: (Step) -> Unit, onUp: () -> Unit, onDown: () -> Unit, onDelete: () -> Unit,
) {
    val pick = rememberPhotoPicker(repo) { onChange(step.copy(photo = it.copy(n = step.photo?.n ?: ""))) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepBadge(index + 1)
                Spacer(Modifier.weight(1f))
                IconButton(onClick = onUp, enabled = index > 0) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                IconButton(onClick = onDown, enabled = !last) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete step") }
            }
            OutlinedTextField(
                value = step.text, onValueChange = { onChange(step.copy(text = it)) },
                label = { Text("What to do") }, minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Timer, null, tint = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = if (step.timerSec > 0) (step.timerSec / 60).toString() else "",
                    onValueChange = {
                        val m = it.filter(Char::isDigit).take(3).toIntOrNull() ?: 0
                        onChange(step.copy(timerSec = m * 60 + step.timerSec % 60))
                    },
                    label = { Text("Timer min") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                OutlinedTextField(
                    value = if (step.timerSec % 60 > 0) (step.timerSec % 60).toString() else "",
                    onValueChange = {
                        val s = (it.filter(Char::isDigit).take(2).toIntOrNull() ?: 0).coerceAtMost(59)
                        onChange(step.copy(timerSec = (step.timerSec / 60) * 60 + s))
                    },
                    label = { Text("sec") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(8.dp))
            if (step.photo != null) {
                Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp)).clickable { pick() }) {
                    RecipePhoto(step.photo, repo, Modifier.fillMaxSize())
                }
                OutlinedTextField(
                    value = step.photo.n, onValueChange = { onChange(step.copy(photo = step.photo.copy(n = it))) },
                    label = { Text("Note about this photo (optional)") },
                    placeholder = { Text("e.g. Onions should look like this") },
                    minLines = 1, maxLines = 4,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                TextButton(onClick = { onChange(step.copy(photo = null)) }) { Text("Remove photo") }
            } else {
                OutlinedButton(onClick = { pick() }) {
                    Icon(Icons.Filled.AddAPhoto, null); Spacer(Modifier.width(6.dp)); Text("Add step photo")
                }
            }
        }
    }
}
