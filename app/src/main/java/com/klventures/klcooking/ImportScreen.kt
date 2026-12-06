package com.klventures.klcooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportScreen(vm: AppVM, initialLink: String, onBack: () -> Unit, onImported: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf(initialLink) }
    var loading by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<Recipe?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    fun lookup() {
        scope.launch {
            loading = true; error = null; found = null
            try { found = vm.repo.fetchShared(link) } catch (e: Exception) { error = e.message ?: "Couldn't open that recipe." }
            loading = false
        }
    }
    LaunchedEffect(Unit) { if (initialLink.isNotBlank()) lookup() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Open a shared recipe") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Paste a KL Cooking link someone sent you.", style = MaterialTheme.typography.bodyLarge)
            OutlinedTextField(
                value = link, onValueChange = { link = it }, label = { Text("Recipe link") },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = ::lookup, enabled = link.isNotBlank() && !loading, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                Text("Find recipe")
            }
            if (loading) CircularProgressIndicator()
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            found?.let { r ->
                RecipePhoto(r.cover, vm.repo, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(20.dp)))
                Text(r.title, style = MaterialTheme.typography.headlineMedium)
                Text(
                    "${r.ingredients.size} ingredients · ${r.steps.size} steps" +
                        fmtMinutes(r.totalMin).let { if (it.isEmpty()) "" else " · $it" },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Button(
                    onClick = {
                        scope.launch {
                            loading = true
                            val newId = vm.repo.importShared(r)
                            loading = false
                            vm.say("Saved to your cookbook.")
                            onImported(newId)
                        }
                    },
                    enabled = !loading,
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) { Text("Save to my cookbook") }
            }
        }
    }
}
