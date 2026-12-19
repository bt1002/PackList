package com.packlist.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.packlist.app.data.AppState
import com.packlist.app.data.ItemDraft
import com.packlist.app.data.Pack
import com.packlist.app.data.PackItem
import com.packlist.app.data.PackLogic
import com.packlist.app.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate

private fun packSummary(pack: Pack): String = listOfNotNull(
    if (pack.items.size == 1) "1 item" else "${pack.items.size} items",
    if (pack.everyTrip) "Every trip" else null,
    pack.tags.joinToString().ifEmpty { null },
).joinToString(" · ")

@Composable
fun PacksTab(state: AppState, padding: PaddingValues, onOpen: (String) -> Unit) {
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.packs.isEmpty()) item(key = "empty") {
            Text("A pack is a reusable list. Make one for each kind of trip you take.", Modifier.padding(top = 24.dp))
        }
        items(state.packs, key = { it.id }) { pack ->
            Card(onClick = { onOpen(pack.id) }, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(pack.name, style = MaterialTheme.typography.titleLarge)
                    Text(packSummary(pack), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
fun PackScreen(
    state: AppState, pack: Pack, store: Store, snackbar: SnackbarHostState, scope: CoroutineScope,
    onBack: () -> Unit, onOpenPack: (String) -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    fun change(f: (Pack) -> Pack) = store.update { PackLogic.updatePack(it, pack.id, f) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(pack.name, maxLines = 1) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, "Rename pack") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Duplicate") }, onClick = {
                            menu = false
                            val id = PackLogic.newId()
                            store.update { it.copy(packs = it.packs + PackLogic.duplicatePack(pack, id)) }
                            onOpenPack(id)
                        })
                        DropdownMenuItem(text = { Text("Delete pack") }, onClick = {
                            menu = false
                            store.update { s -> s.copy(packs = s.packs.filterNot { it.id == pack.id }) }
                            onBack()
                            scope.offerUndo(snackbar, "${pack.name} deleted") {
                                store.update { s -> s.copy(packs = s.packs + pack) }
                            }
                        })
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text("Add item") }, icon = { Icon(Icons.Filled.Add, null) }, onClick = { adding = true },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 96.dp)) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Use on every trip")
                            Text("Suggested whatever the trip type", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(checked = pack.everyTrip, onCheckedChange = { on -> change { it.copy(everyTrip = on) } })
                    }
                    if (!pack.everyTrip) {
                        SectionTitle("Suggest for these trip types")
                        TagPicker(
                            state.tags, pack.tags, onChange = { tags -> change { it.copy(tags = tags) } },
                            onNewTag = { tag -> store.update { PackLogic.addTag(it, tag) } },
                        )
                    }
                }
            }
            if (pack.items.isEmpty()) item(key = "empty") { Text("Tap Add item to start this pack.", Modifier.padding(16.dp)) }
            byCategory(pack.items) { it.category }.forEach { (category, items) ->
                item(key = "cat:$category") { SectionTitle(category, Modifier.padding(horizontal = 16.dp)) }
                items(items, key = { it.id }) { item -> PackItemRow(item) { editing = item.id } }
            }
        }
    }

    if (renaming) NameDialog("Rename pack", "Pack name", pack.name, "Save", onDismiss = { renaming = false }) { name ->
        renaming = false
        change { it.copy(name = name) }
    }
    if (adding) ItemDialog(null, emptyList(), onDismiss = { adding = false }) { draft, _ ->
        val trips = PackLogic.tripsMissing(store.state.value, pack.id, draft.name, LocalDate.now())
        store.update { PackLogic.putPackItem(it, pack.id, draft) }
        if (trips.isNotEmpty()) scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar("${draft.name} also added to ${trips.joinToString { it.name }}")
        }
    }
    pack.items.firstOrNull { it.id == editing }?.let { item ->
        ItemDialog(
            ItemDraft(item.name, item.category, item.quantity, item.perDay), emptyList(),
            onDismiss = { editing = null },
            onDelete = {
                editing = null
                change { p -> p.copy(items = p.items.filterNot { it.id == item.id }) }
                scope.offerUndo(snackbar, "${item.name} removed") { change { it.copy(items = it.items + item) } }
            },
        ) { draft, _ -> store.update { PackLogic.putPackItem(it, pack.id, draft, item.id) } }
    }
}

@Composable
private fun PackItemRow(item: PackItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(item.name, Modifier.weight(1f))
        val amount = when {
            item.perDay -> "${item.quantity} per day"
            item.quantity > 1 -> "×${item.quantity}"
            else -> null
        }
        if (amount != null) Text(amount, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
