package com.packlist.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.packlist.app.BuildConfig
import com.packlist.app.data.AppState
import com.packlist.app.data.PackLogic
import com.packlist.app.data.StateJson
import com.packlist.app.data.Store
import com.packlist.app.data.Trip
import com.packlist.app.update.UpdateController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun UpdateControls(updates: UpdateController) {
    val progress = updates.progress
    val info = updates.available
    when {
        progress != null -> {
            Text("Downloading… ${(progress * 100).toInt()}%", Modifier.padding(top = 8.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        info != null -> Button(onClick = { updates.install() }, modifier = Modifier.padding(top = 8.dp)) {
            Text("Update to 1.${info.versionCode}")
        }
        else -> OutlinedButton(onClick = { updates.check(quiet = false) }, modifier = Modifier.padding(top = 8.dp)) {
            Text("Check for updates")
        }
    }
    updates.message?.let { Text(it, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall) }
}

@Composable
fun SettingsTab(
    state: AppState, store: Store, updates: UpdateController, snackbar: SnackbarHostState,
    scope: CoroutineScope, padding: PaddingValues,
) {
    val context = LocalContext.current
    var addingWasher by rememberSaveable { mutableStateOf(false) }
    var editingWasher by rememberSaveable { mutableStateOf<String?>(null) }
    // Look again whenever Settings opens, so a new version shows up without restarting the app.
    LaunchedEffect(Unit) { updates.check(quiet = false) }
    var addingTag by rememberSaveable { mutableStateOf(false) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val stream = context.contentResolver.openOutputStream(uri) ?: error("Can't open the file")
                    stream.use { it.write(StateJson.write(store.state.value).toByteArray()) }
                }.isSuccess
            }
            snackbar.showSnackbar(if (ok) "Backup saved" else "Couldn't save the backup")
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val restored = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                }.getOrNull()?.let { StateJson.read(it) }
            }
            if (restored == null) snackbar.showSnackbar("That file isn't a PackList backup")
            else {
                val before = store.state.value
                store.update { restored }
                scope.offerUndo(snackbar, "Backup restored") { store.update { before } }
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        SectionTitle("App updates")
        Text("Installed version ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall)
        UpdateControls(updates)

        HorizontalDivider(Modifier.padding(top = 20.dp))
        SectionTitle("Trip types")
        state.tags.forEach { tag ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tag, Modifier.weight(1f))
                IconButton(onClick = {
                    val before = store.state.value
                    store.update { PackLogic.deleteTag(it, tag) }
                    scope.offerUndo(snackbar, "$tag removed from your trips and packs") { store.update { before } }
                }) { Icon(Icons.Filled.Delete, "Delete $tag") }
            }
        }
        OutlinedButton(onClick = { addingTag = true }) { Text("Add a trip type") }

        HorizontalDivider(Modifier.padding(top = 20.dp))
        SectionTitle("Washing machine choices")
        Text("Multiplies your per-day clothes. Tap one to edit it. Trips you've already made keep their numbers.",
            style = MaterialTheme.typography.bodySmall)
        state.multipliers.forEach { m ->
            Row(Modifier.clickable { editingWasher = m.id }, verticalAlignment = Alignment.CenterVertically) {
                Text(m.name, Modifier.weight(1f))
                Text(m.label)
                IconButton(onClick = {
                    store.update { s -> s.copy(multipliers = s.multipliers.filterNot { it.id == m.id }) }
                    scope.offerUndo(snackbar, "${m.name} deleted") { store.update { PackLogic.putMultiplier(it, m) } }
                }) { Icon(Icons.Filled.Delete, "Delete ${m.name}") }
            }
        }
        OutlinedButton(onClick = { addingWasher = true }) { Text("Add a washer choice") }

        HorizontalDivider(Modifier.padding(top = 20.dp))
        SectionTitle("Backup")
        Text("Saves your packs and trips to a file you can restore on a new phone. Restoring replaces what's here now.",
            style = MaterialTheme.typography.bodySmall)
        Row(Modifier.padding(top = 8.dp)) {
            OutlinedButton(onClick = { exporter.launch("PackList-backup.json") }) { Text("Save backup") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = { importer.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }) {
                Text("Restore")
            }
        }
        Spacer(Modifier.height(32.dp))
    }

    val editedWasher = state.multipliers.firstOrNull { it.id == editingWasher }
    if (addingWasher || editedWasher != null) {
        val close = { addingWasher = false; editingWasher = null }
        MultiplierDialog(editedWasher, onDismiss = close) { m ->
            close()
            store.update { PackLogic.putMultiplier(it, m) }
        }
    }
    if (addingTag) NameDialog("New trip type", "Name, like Ski or Wedding", "", "Add", onDismiss = { addingTag = false }) { name ->
        addingTag = false
        store.update { PackLogic.addTag(it, name) }
    }
}
