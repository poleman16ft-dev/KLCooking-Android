package com.klventures.klcooking

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

/** Shows a recipe/step photo (downloads it from Drive the first time) or a friendly placeholder. */
@Composable
fun RecipePhoto(
    photo: Photo?,
    repo: Repo,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    var file by remember(photo) { mutableStateOf<File?>(null) }
    LaunchedEffect(photo) { file = photo?.let { repo.photoFile(it) } }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val f = file
        if (f != null) {
            AsyncImage(model = f, contentDescription = null, contentScale = contentScale, modifier = Modifier.fillMaxSize())
        } else {
            Icon(
                Icons.Filled.Restaurant, contentDescription = null,
                tint = MaterialTheme.colorScheme.outline, modifier = Modifier.size(36.dp)
            )
        }
    }
}

/**
 * Returns a function that opens a "Take photo / Choose from gallery" dialog.
 * The chosen image is shrunk and handed to [onPhoto].
 */
@Composable
fun rememberPhotoPicker(repo: Repo, onPhoto: (Photo) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var show by remember { mutableStateOf(false) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { runCatching { repo.importPhoto(uri) }.onSuccess(onPhoto) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = cameraUri
        if (ok && u != null) scope.launch { runCatching { repo.importPhoto(u) }.onSuccess(onPhoto) }
    }

    if (show) {
        AlertDialog(
            onDismissRequest = { show = false },
            title = { Text("Add a photo") },
            text = {
                Column {
                    TextButton(onClick = {
                        show = false
                        cameraUri = newCameraUri(ctx)
                        camera.launch(cameraUri!!)
                    }) {
                        Icon(Icons.Filled.CameraAlt, null); Spacer(Modifier.width(8.dp)); Text("Take a photo")
                    }
                    TextButton(onClick = {
                        show = false
                        gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }) {
                        Icon(Icons.Filled.PhotoLibrary, null); Spacer(Modifier.width(8.dp)); Text("Choose from gallery")
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { show = false }) { Text("Cancel") } },
        )
    }
    return { show = true }
}

private fun newCameraUri(ctx: Context): Uri {
    val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
    val f = File(dir, "shot_${UUID.randomUUID()}.jpg")
    return FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
}

/** The note a cook wrote about a photo, shown under it. */
@Composable
fun PhotoNote(photo: Photo?, modifier: Modifier = Modifier, large: Boolean = false) {
    val n = photo?.n?.trim().orEmpty()
    if (n.isEmpty()) return
    Text(
        n,
        style = if (large) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium,
        fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 6.dp),
    )
}

@Composable
fun MetaChip(text: String, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Text(
            text, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(top = 20.dp, bottom = 8.dp)
    )
}

@Composable
fun StepBadge(n: Int, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(32.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.primary),
        contentAlignment = Alignment.Center,
    ) {
        Text(n.toString(), color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.titleMedium)
    }
}
