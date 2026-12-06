package com.klventures.klcooking

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.PaddingValues

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(vm: AppVM, id: String, onBack: () -> Unit, onEdit: () -> Unit, onCook: () -> Unit) {
    val recipes by vm.recipes.collectAsState()
    val r = recipes.find { it.id == id }
    val ctx = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    // recipe was deleted (here or on another device)
    LaunchedEffect(r == null) { if (r == null) onBack() }
    if (r == null) return

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = {
                    IconButton(onClick = {
                        vm.share(r.id) { url ->
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, r.title)
                                putExtra(Intent.EXTRA_TEXT, "${r.title}\n$url")
                            }
                            ctx.startActivity(Intent.createChooser(send, "Share recipe"))
                        }
                    }) { Icon(Icons.Filled.Share, "Share") }
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit") }
                    Column {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            if (r.shared) DropdownMenuItem(
                                text = { Text("Stop sharing") },
                                onClick = { menu = false; vm.unshare(r.id) },
                            )
                            DropdownMenuItem(
                                text = { Text("Delete recipe") },
                                leadingIcon = { Icon(Icons.Filled.Delete, null) },
                                onClick = { menu = false; confirmDelete = true },
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                Button(
                    onClick = onCook,
                    enabled = r.steps.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(56.dp),
                ) {
                    Icon(Icons.Filled.PlayArrow, null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (r.steps.isEmpty()) "Add steps to start cooking" else "Start cooking", style = MaterialTheme.typography.titleMedium)
                }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
        ) {
            item {
                if (r.cover != null) {
                    RecipePhoto(r.cover, vm.repo, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(20.dp)))
                    PhotoNote(r.cover)
                    Spacer(Modifier.height(16.dp))
                }
                Text(r.title.ifBlank { "Untitled" }, style = MaterialTheme.typography.headlineMedium)
                if (r.description.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(r.description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(12.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (r.servings.isNotBlank()) MetaChip("Serves ${r.servings}")
                    if (r.prepMin > 0) MetaChip("Prep ${fmtMinutes(r.prepMin)}")
                    if (r.cookMin > 0) MetaChip("Cook ${fmtMinutes(r.cookMin)}")
                    if (r.shared) MetaChip("Shared")
                    r.tags.forEach { MetaChip("#$it") }
                }
            }
            if (r.ingredients.isNotEmpty()) {
                item { SectionTitle("Ingredients") }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            r.ingredients.forEach { ing ->
                                Row {
                                    Text(ing.amount, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.width(96.dp))
                                    Text(ing.name, style = MaterialTheme.typography.bodyLarge)
                                }
                            }
                        }
                    }
                }
            }
            if (r.steps.isNotEmpty()) {
                item { SectionTitle("Steps") }
                r.steps.forEachIndexed { i, s ->
                    item {
                        Row(Modifier.padding(vertical = 8.dp)) {
                            StepBadge(i + 1)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(s.text, style = MaterialTheme.typography.bodyLarge)
                                if (s.timerSec > 0) {
                                    Spacer(Modifier.height(6.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Timer, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(4.dp))
                                        Text(fmtTimerWords(s.timerSec), color = MaterialTheme.colorScheme.secondary,
                                            style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                if (s.photo != null) {
                                    Spacer(Modifier.height(8.dp))
                                    RecipePhoto(s.photo, vm.repo, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(14.dp)))
                                    PhotoNote(s.photo)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this recipe?") },
            text = { Text("It will also be removed from your Google Drive. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; vm.delete(r.id) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } },
        )
    }
}
