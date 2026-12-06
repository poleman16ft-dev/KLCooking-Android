package com.klventures.klcooking

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

/** Shown once after the app closed unexpectedly. The text can be copied and sent for a fix. */
@Composable
fun CrashReportDialog() {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    var report by remember { mutableStateOf(CrashLog.read(ctx)) }
    val text = report ?: return
    AlertDialog(
        onDismissRequest = { CrashLog.clear(ctx); report = null },
        title = { Text("KL Cooking closed unexpectedly") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Tap Copy, then paste it to Claude so it can be fixed. Nothing was sent anywhere.", style = MaterialTheme.typography.bodyMedium)
                Text(text.take(1500), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = { TextButton(onClick = { clip.setText(AnnotatedString(text)) }) { Text("Copy") } },
        dismissButton = { TextButton(onClick = { CrashLog.clear(ctx); report = null }) { Text("Close") } },
    )
}
