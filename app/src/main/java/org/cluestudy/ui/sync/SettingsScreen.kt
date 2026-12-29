package org.cluestudy.ui.sync

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.NumberFormat
import org.cluestudy.model.PackInfo
import org.cluestudy.model.airDateLabel
import org.cluestudy.ui.theme.Gold
import org.cluestudy.ui.theme.TextDim

private val ErrorRed = Color(0xFFE57368)
private val OkGreen = Color(0xFF5FC98A)

fun waitingLabel(waiting: Int?): String = when (waiting) {
    null -> "Checking…"
    0 -> "Nothing waiting to sync"
    1 -> "1 result waiting to sync"
    else -> "$waiting results waiting to sync"
}

fun lastSyncLabel(at: Long?, now: Long = System.currentTimeMillis()): String = when {
    at == null -> "Never synced"
    now - at < 60_000 -> "Last synced just now"
    else -> "Last synced " + DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS)
}

/** On the topic screen: what's waiting, and the button. */
@Composable
fun SyncBar(vm: SyncViewModel, onSettings: () -> Unit, modifier: Modifier = Modifier) {
    val s by vm.state.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(waitingLabel(s.waiting), fontWeight = FontWeight.SemiBold)
                Text(
                    if (s.serverUrl == null) "Sync isn't set up yet" else lastSyncLabel(s.lastSyncAt),
                    color = TextDim,
                    fontSize = 13.sp,
                )
            }
            if (s.serverUrl == null) {
                OutlinedButton(onClick = onSettings) { Text("Set up sync") }
            } else {
                OutlinedButton(onClick = vm::syncNow, enabled = !s.running) {
                    Text(if (s.running) "Syncing…" else "Sync now")
                }
            }
        }
        SyncMessage(s)
    }
}

@Composable
private fun SyncMessage(s: SyncState) {
    s.message?.let {
        Text(
            it,
            color = if (s.messageIsError) ErrorRed else OkGreen,
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

@Composable
fun SettingsScreen(vm: SyncViewModel, pack: PackInfo?, appVersion: String, onExit: () -> Unit) {
    val s by vm.state.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    var address by rememberSaveable { mutableStateOf(s.serverUrl?.removePrefix("http://").orEmpty()) }
    val save = { if (vm.saveAddress(address)) keyboard?.hide() }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()
                .verticalScroll(rememberScrollState()),
        ) {
            TextButton(onClick = onExit, modifier = Modifier.padding(horizontal = 4.dp)) {
                Text("← Topics", color = TextDim)
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Text("Settings", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Black)

                Heading("Sync")
                Text(
                    "Tracked results are saved on this phone, then sent to ClueApi on your Mac over home Wi-Fi.",
                    color = TextDim,
                )
                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Mac's address") },
                    placeholder = { Text("192.168.1.20") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.None,
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { save() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Row {
                    Button(onClick = { save() }, enabled = address.isNotBlank() && !s.running) {
                        Text(if (s.running) "Connecting…" else "Save and connect")
                    }
                }
                SyncMessage(s)

                Spacer(Modifier.height(20.dp))
                Text(waitingLabel(s.waiting), fontWeight = FontWeight.SemiBold)
                Text(lastSyncLabel(s.lastSyncAt), color = TextDim)
                if (s.serverUrl != null) {
                    Text(
                        "Also syncs by itself on Wi-Fi: when you open or leave the app, after a session, and every 6 hours.",
                        color = TextDim,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                Heading("Clue pack")
                if (pack != null) {
                    Text("${NumberFormat.getIntegerInstance().format(pack.rowCount)} clues")
                    Text(
                        listOfNotNull(
                            pack.builtAt?.let { "Built ${airDateLabel(it.take(10))}" },
                            pack.fromDate?.let { "aired since ${airDateLabel(it)}" },
                        ).joinToString(" · "),
                        color = TextDim,
                    )
                }
                Text("App version $appVersion", color = TextDim, modifier = Modifier.padding(top = 8.dp, bottom = 24.dp))
            }
        }
    }
}

@Composable
private fun Heading(text: String) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 24.dp))
    Text(text, fontWeight = FontWeight.Bold, fontSize = 19.sp, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
}
