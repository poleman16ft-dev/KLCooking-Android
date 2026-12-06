package com.klventures.klcooking

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp

private const val HOW = "Open the sheet, tap Share, and set General access back to Restricted."

/** Small reminder card. Shown only on the Setup guide and Settings, and only until "Done, it's private". */
@Composable
fun SheetReminderCard(vm: AppVM, modifier: Modifier = Modifier) {
    val pending by vm.repo.setup.reminder.collectAsState()
    if (!pending) return
    val uri = LocalUriHandler.current
    val url = SetupSheet.openUrl(vm.repo.setup.sheetLink)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Reminder: make your setup sheet private", style = MaterialTheme.typography.titleSmall)
            Text(
                "It holds your API key. $HOW The app keeps working without it.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (url != null) OutlinedButton(onClick = { uri.openUri(url) }) { Text("Open my sheet") }
                Button(onClick = { vm.repo.setup.markPrivate() }) { Text("Done, it's private") }
            }
        }
    }
}

/** Pops up right after "Load from sheet" saved the key. Closing it without "Done" keeps the small reminder. */
@Composable
fun SheetSavedDialog(vm: AppVM) {
    val show by vm.repo.setup.savedDialog.collectAsState()
    if (!show) return
    val uri = LocalUriHandler.current
    val url = SetupSheet.openUrl(vm.repo.setup.sheetLink)
    AlertDialog(
        onDismissRequest = { vm.repo.setup.closeDialog() },
        title = { Text("Your key is saved in the app") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Now make your setup sheet private: open the sheet, tap Share, set General access back to Restricted.",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    "The app keeps working with the sheet private. It only needs the sheet again if you tap Load from sheet.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (url != null) OutlinedButton(onClick = { uri.openUri(url) }, modifier = Modifier.fillMaxWidth()) { Text("Open my sheet") }
            }
        },
        confirmButton = { Button(onClick = { vm.repo.setup.markPrivate() }) { Text("Done, it's private") } },
        dismissButton = { TextButton(onClick = { vm.repo.setup.closeDialog() }) { Text("Later") } },
    )
}
