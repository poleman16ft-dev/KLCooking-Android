package com.klventures.klcooking

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CookScreen(vm: AppVM, id: String, onClose: () -> Unit, onAppHome: () -> Unit = onClose) {
    val ctx = LocalContext.current
    val r = remember(id) { vm.repo.recipe(id) }
    if (r == null || r.steps.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    // after an app update, come back to the same step
    val resumed = remember(id) { SessionStore.resume?.takeIf { it.route == "cook" && it.id == id } }
    var step by rememberSaveable { mutableStateOf((resumed?.step ?: 0).coerceIn(0, r.steps.lastIndex)) }
    var done by rememberSaveable { mutableStateOf(resumed?.done ?: false) }
    var showIngredients by remember { mutableStateOf(false) }
    var showQuick by remember { mutableStateOf(false) }
    var confirmExit by remember { mutableStateOf(false) }
    val checked = remember { mutableStateListOf<Int>().apply { resumed?.let { addAll(it.checked) } } }
    LaunchedEffect(Unit) { if (resumed != null) SessionStore.finishResume(ctx) }
    LaunchedEffect(step, done, checked.toList()) { SessionStore.saveCook(ctx, id, step, done, checked.toList()) }
    val timers by Timers.list.collectAsState()

    // keep the screen on while cooking
    val view = LocalView.current
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // ask for notification permission the first time a timer starts (Android 13+)
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) vm.say("Notifications are off, so a timer can't alert you when the app is in the background. Turn them on in Android Settings > Apps > KL Cooking.")
    }
    fun startTimer(tid: String, label: String, sec: Int) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) try { notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) } catch (e: Exception) { CrashLog.note("permission: $e") }
        if (Build.VERSION.SDK_INT < 33 && !androidx.core.app.NotificationManagerCompat.from(ctx).areNotificationsEnabled())
            vm.say("Notifications are off for this app, so a timer can't alert you in the background. Turn them on in Android Settings.")
        try {
            Timers.start(ctx, tid, label, sec)
        } catch (e: Exception) {
            CrashLog.note("start timer: $e")
            vm.say("Couldn't start that timer: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun exit() { if (timers.any { it.running }) confirmExit = true else onClose() }
    BackHandler { if (done) onClose() else exit() }

    // 250ms clock for smooth countdowns
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }

    val s = r.steps[step]
    val timerId = "${r.id}:$step"
    val myTimer = timers.find { it.id == timerId }
    val ringing = timers.filter { it.finished }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // top bar
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (done) onClose() else exit() }) { Icon(Icons.Filled.Close, "Close") }
                Column(Modifier.weight(1f)) {
                    Text(r.title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        if (done) "All done" else "Step ${step + 1} of ${r.steps.size}",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { showQuick = true }) { Icon(Icons.Filled.Timer, "Add a timer") }
                if (r.ingredients.isNotEmpty()) {
                    IconButton(onClick = { showIngredients = true }) { Icon(Icons.AutoMirrored.Filled.List, "Ingredients") }
                }
            }
            LinearProgressIndicator(
                progress = { if (done) 1f else (step + 1f) / r.steps.size },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
            )

            // timers that are running or ringing (from any step)
            if (timers.isNotEmpty()) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    timers.forEach { t ->
                        TimerStrip(t, now,
                            onClick = {
                                val idx = t.id.substringAfter(':', "").toIntOrNull()
                                if (t.id.startsWith(r.id + ":") && idx != null) { step = idx; done = false }
                            },
                            onDismiss = { Timers.dismiss(ctx, t.id) })
                    }
                }
            }

            if (done) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().padding(32.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(96.dp).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Filled.Check, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.secondary) }
                    Spacer(Modifier.height(20.dp))
                    Text("Enjoy your ${r.title}!", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { done = false; step = 0; checked.clear() }, Modifier.fillMaxWidth().height(52.dp)) { Text("Restart recipe") }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(onClick = onAppHome, Modifier.fillMaxWidth().height(52.dp)) { Text("Go to app home screen") }
                    Spacer(Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            var c: Context? = ctx
                            while (c is ContextWrapper && c !is Activity) c = c.baseContext
                            (c as? Activity)?.moveTaskToBack(true)
                        },
                        Modifier.fillMaxWidth().height(52.dp),
                    ) { Text("Go to phone home screen") }
                }
            } else {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                ) {
                    if (s.photo != null) {
                        RecipePhoto(s.photo, vm.repo, Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(20.dp)))
                        PhotoNote(s.photo, large = true)
                        Spacer(Modifier.height(16.dp))
                    }
                    Text(s.text, fontSize = 26.sp, lineHeight = 36.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Medium)

                    if (s.timerSec > 0) {
                        Spacer(Modifier.height(20.dp))
                        StepTimerCard(
                            totalSec = s.timerSec, timer = myTimer, now = now,
                            onStart = { startTimer(timerId, "Step ${step + 1}: ${s.text.take(40)}", s.timerSec) },
                            onPause = { Timers.pause(ctx, timerId) },
                            onResume = { Timers.resume(ctx, timerId) },
                            onReset = { Timers.dismiss(ctx, timerId) },
                        )
                    }
                }

                // back / next
                Surface(shadowElevation = 8.dp, color = MaterialTheme.colorScheme.surface) {
                    Row(
                        Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        OutlinedButton(
                            onClick = { step-- }, enabled = step > 0,
                            modifier = Modifier.weight(1f).height(60.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, null); Spacer(Modifier.width(6.dp)); Text("Back", fontSize = 18.sp)
                        }
                        Button(
                            onClick = { if (step == r.steps.lastIndex) done = true else step++ },
                            modifier = Modifier.weight(2f).height(60.dp),
                        ) {
                            val last = step == r.steps.lastIndex
                            Text(if (last) "Finish" else "Next step", fontSize = 18.sp)
                            Spacer(Modifier.width(6.dp))
                            Icon(if (last) Icons.Filled.Check else Icons.AutoMirrored.Filled.ArrowForward, null)
                        }
                    }
                }
            }
        }
    }

    // anything ringing? silence when the user dismisses; also dismissed from the strip
    if (ringing.isEmpty()) Timers.stopRinging()

    if (showIngredients) {
        ModalBottomSheet(onDismissRequest = { showIngredients = false }) {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 32.dp).verticalScroll(rememberScrollState())) {
                Text("Ingredients", style = MaterialTheme.typography.titleLarge)
                Text("Tick things off as you gather them.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                r.ingredients.forEachIndexed { i, ing ->
                    Row(
                        Modifier.fillMaxWidth().clickable { if (i in checked) checked.remove(i) else checked.add(i) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = i in checked, onCheckedChange = { if (it) checked.add(i) else checked.remove(i) })
                        Text(
                            "${ing.amount} ${ing.name}".trim(), style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (i in checked) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                        )
                    }
                }
            }
        }
    }

    if (showQuick) QuickTimerDialog(
        onDismiss = { showQuick = false },
        onStart = { sec ->
            showQuick = false
            startTimer("quick:${UUID.randomUUID()}", "Timer ${fmtTimerWords(sec)}", sec)
        },
    )

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text("Leave cook mode?") },
            text = { Text("Your timers keep running and will still ring.") },
            confirmButton = { TextButton(onClick = { confirmExit = false; onClose() }) { Text("Leave") } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text("Stay") } },
        )
    }
}

@Composable
private fun StepTimerCard(
    totalSec: Int, timer: KTimer?, now: Long,
    onStart: () -> Unit, onPause: () -> Unit, onResume: () -> Unit, onReset: () -> Unit,
) {
    val finished = timer?.finished == true
    val remainingSec = when {
        timer == null -> totalSec
        else -> ((timer.remaining(now) + 999) / 1000).toInt()
    }
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (finished) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Timer, null)
                Spacer(Modifier.width(8.dp))
                Text(if (finished) "Time's up!" else "Timer", style = MaterialTheme.typography.titleMedium)
            }
            Text(fmtTimer(remainingSec), fontSize = 64.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    timer == null -> Button(onClick = onStart, Modifier.height(52.dp)) {
                        Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Start timer", fontSize = 18.sp)
                    }
                    finished -> Button(onClick = onReset, Modifier.height(52.dp)) { Text("Dismiss", fontSize = 18.sp) }
                    timer.running -> {
                        Button(onClick = onPause, Modifier.height(52.dp)) {
                            Icon(Icons.Filled.Pause, null); Spacer(Modifier.width(6.dp)); Text("Pause", fontSize = 18.sp)
                        }
                        OutlinedButton(onClick = onReset, Modifier.height(52.dp)) {
                            Icon(Icons.Filled.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Reset", fontSize = 18.sp)
                        }
                    }
                    else -> {
                        Button(onClick = onResume, Modifier.height(52.dp)) {
                            Icon(Icons.Filled.PlayArrow, null); Spacer(Modifier.width(6.dp)); Text("Resume", fontSize = 18.sp)
                        }
                        OutlinedButton(onClick = onReset, Modifier.height(52.dp)) {
                            Icon(Icons.Filled.Refresh, null); Spacer(Modifier.width(6.dp)); Text("Reset", fontSize = 18.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerStrip(t: KTimer, now: Long, onClick: () -> Unit, onDismiss: () -> Unit) {
    val sec = ((t.remaining(now) + 999) / 1000).toInt()
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (t.finished) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (t.finished) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 4.dp, bottom = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Timer, null, Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(t.label, Modifier.weight(1f), maxLines = 1, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (t.finished) "Done!" else fmtTimer(sec) + if (!t.running) " (paused)" else "",
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            )
            IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Dismiss timer") }
        }
    }
}

@Composable
private fun QuickTimerDialog(onDismiss: () -> Unit, onStart: (Int) -> Unit) {
    var min by remember { mutableStateOf("") }
    var sec by remember { mutableStateOf("") }
    val total = (min.toIntOrNull() ?: 0) * 60 + (sec.toIntOrNull() ?: 0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Start a timer") },
        text = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(min, { min = it.filter(Char::isDigit).take(3) }, label = { Text("Minutes") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                OutlinedTextField(sec, { sec = it.filter(Char::isDigit).take(2) }, label = { Text("Seconds") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            }
        },
        confirmButton = { TextButton(onClick = { onStart(total) }, enabled = total > 0) { Text("Start") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
