package com.klventures.klcooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi

/**
 * "Check what we found": shows everything the importer pulled out of the pasted text or link,
 * including the photo, before anything is applied to the recipe.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ImportPreview(
    repo: Repo,
    imp: Imported,
    useCover: Boolean,
    onUseCover: (Boolean) -> Unit,
    onApply: () -> Unit,
    onCancel: () -> Unit,
) {
    val p = imp.parsed
    BackHandler(onBack = onCancel)
    // Drawn in the normal screen (not a separate dialog window) so the phone's system bars are measured correctly
    // and the buttons at the bottom stay on screen.
    run {
        Surface(Modifier.fillMaxSize().systemBarsPadding(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onCancel) { Icon(Icons.Filled.Close, "Cancel") }
                    Column(Modifier.weight(1f)) {
                        Text("Check what we found", style = MaterialTheme.typography.titleLarge)
                        Text(
                            if (imp.fromLink) "From the link you pasted" else "From the text you pasted",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Button(onClick = onApply) { Text("Apply") }
                }

                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                    if (imp.cover != null) {
                        RecipePhoto(imp.cover, repo, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(20.dp)))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = useCover, onCheckedChange = onUseCover)
                            Text("Use this as the cover photo")
                        }
                    }
                    Text(p.title.ifBlank { "No title found" }, style = MaterialTheme.typography.headlineMedium,
                        modifier = Modifier.padding(top = 8.dp))
                    if (p.description.isNotBlank()) {
                        Text(p.description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp))
                    }
                    FlowRow(
                        Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (p.servings.isNotBlank()) MetaChip("Serves ${p.servings}")
                        if (p.prepMin > 0) MetaChip("Prep ${fmtMinutes(p.prepMin)}")
                        if (p.cookMin > 0) MetaChip("Cook ${fmtMinutes(p.cookMin)}")
                        p.tags.forEach { MetaChip("#$it") }
                    }

                    SectionTitle("Ingredients · ${p.ingredients.size} found")
                    if (p.ingredients.isEmpty()) {
                        Text("None found. You can add them after applying.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                p.ingredients.forEach { ing ->
                                    Row {
                                        Text(ing.amount, color = MaterialTheme.colorScheme.primary, modifier = Modifier.width(104.dp))
                                        Text(ing.name)
                                    }
                                }
                            }
                        }
                    }

                    SectionTitle("Steps · ${p.steps.size} found")
                    if (p.steps.isEmpty()) {
                        Text("None found. You can add them after applying.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    p.steps.forEachIndexed { i, s ->
                        Row(Modifier.padding(vertical = 6.dp)) {
                            StepBadge(i + 1)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(s.text, style = MaterialTheme.typography.bodyMedium)
                                imp.stepPhotos.getOrNull(i)?.let { ph ->
                                    RecipePhoto(
                                        ph, repo,
                                        Modifier.padding(top = 6.dp).fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(12.dp)),
                                    )
                                }
                                if (s.timerSec > 0) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Filled.Timer, null, Modifier.width(16.dp), tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(4.dp))
                                        Text("Timer ${fmtTimerWords(s.timerSec)} added", color = MaterialTheme.colorScheme.secondary,
                                            style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            "You can edit everything after applying.",
                            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.CenterHorizontally).padding(bottom = 10.dp),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                            Button(onClick = onApply, modifier = Modifier.weight(2f).height(52.dp)) { Text("Apply to recipe") }
                        }
                    }
                }
            }
        }
    }
}
