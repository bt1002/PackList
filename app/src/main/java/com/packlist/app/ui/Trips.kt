package com.packlist.app.ui

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.packlist.app.data.AppState
import com.packlist.app.data.ItemDraft
import com.packlist.app.data.Pack
import com.packlist.app.data.PackLogic
import com.packlist.app.data.Store
import com.packlist.app.data.Trip
import com.packlist.app.data.TripItem
import com.packlist.app.update.UpdateController
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
fun TripsTab(state: AppState, updates: UpdateController, padding: PaddingValues, onOpen: (String) -> Unit) {
    val today = LocalDate.now()
    val (past, upcoming) = state.trips.partition { PackLogic.isPast(it, today) }
    LazyColumn(
        Modifier.fillMaxSize().padding(padding),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (updates.available != null) item(key = "update") { UpdateBanner(updates) }
        if (state.trips.isEmpty()) item(key = "empty") {
            Column(Modifier.padding(top = 32.dp)) {
                Text("No trips yet", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text("Tap New trip, choose its type, and your matching packs become the checklist.")
            }
        }
        items(upcoming.sortedBy { it.startDate ?: "9999" }, key = { it.id }) { TripCard(it) { onOpen(it.id) } }
        if (past.isNotEmpty()) {
            item(key = "past") { SectionTitle("Past trips") }
            items(past.sortedByDescending { it.startDate.orEmpty() }, key = { it.id }) { TripCard(it) { onOpen(it.id) } }
        }
    }
}

@Composable
private fun UpdateBanner(updates: UpdateController) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Version 1.${updates.available?.versionCode} is ready", style = MaterialTheme.typography.titleMedium)
            UpdateControls(updates)
        }
    }
}

@Composable
private fun TripCard(trip: Trip, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(trip.name, style = MaterialTheme.typography.titleLarge)
            val details = listOfNotNull(dateRange(trip.startDate, trip.endDate), trip.tags.joinToString().ifEmpty { null })
            if (details.isNotEmpty()) Text(details.joinToString(" · "), style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            PackedProgress(trip)
        }
    }
}

@Composable
private fun PackedProgress(trip: Trip) {
    val total = trip.items.size
    LinearProgressIndicator(
        progress = { if (total == 0) 0f else trip.packedCount.toFloat() / total },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(6.dp))
    Text(
        when {
            total == 0 -> "Nothing on the list yet"
            trip.packedCount == total -> "All packed"
            else -> "${trip.packedCount} of $total packed"
        },
        style = MaterialTheme.typography.bodySmall,
    )
}

@Composable
fun TripScreen(
    state: AppState, trip: Trip, store: Store, snackbar: SnackbarHostState, scope: CoroutineScope,
    onBack: () -> Unit, onEdit: () -> Unit, onOpenPack: (String) -> Unit,
) {
    var status by rememberSaveable { mutableStateOf("all") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    var packFilter by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var menu by remember { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var savingAsPack by rememberSaveable { mutableStateOf(false) }

    // Choices that no longer exist on this trip are ignored, so a stale filter can't hide everything.
    val categories = byCategory(trip.items) { it.category }.map { it.first }
    val activeCategory = category?.takeIf { it in categories }
    val packOptions = state.packs.filter { it.id in trip.packIds }.map { it.id to it.name } +
        (PackLogic.NO_PACK to "Not in a pack")
    val activePacks = packFilter.filter { id -> packOptions.any { it.first == id } }
    val scoped = PackLogic.filterItems(state, trip, activeCategory, activePacks)
    val shown = when (status) {
        "todo" -> scoped.filterNot { it.packed }
        "packed" -> scoped.filter { it.packed }
        else -> scoped
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(trip.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        Text(
                            listOfNotNull(
                                "${trip.packedCount} of ${trip.items.size} packed",
                                dateRange(trip.startDate, trip.endDate), trip.tags.joinToString().ifEmpty { null },
                                trip.washer?.let { "${it.name} ${it.label}" },
                            ).joinToString(" · "),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit trip") }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, "More") }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text("Choose packs") }, onClick = { menu = false; onEdit() })
                        DropdownMenuItem(text = { Text("Add missing pack items") }, onClick = {
                            menu = false
                            val had = trip.items.map { it.id }.toSet()
                            store.update { PackLogic.addMissing(it, trip.id) }
                            val new = store.state.value.trips.firstOrNull { it.id == trip.id }?.items.orEmpty()
                                .filterNot { it.id in had }
                            if (new.isEmpty()) scope.launch { snackbar.showSnackbar("Nothing missing from this trip's packs") }
                            else scope.offerUndo(snackbar, "Added ${new.joinToString { it.name }}") {
                                val ids = new.map { it.id }.toSet()
                                store.update { s ->
                                    PackLogic.updateTrip(s, trip.id) { t -> t.copy(items = t.items.filterNot { it.id in ids }) }
                                }
                            }
                        })
                        DropdownMenuItem(text = { Text("Save list as a pack") }, onClick = { menu = false; savingAsPack = true })
                        DropdownMenuItem(text = { Text("Uncheck everything") }, onClick = {
                            menu = false
                            val before = trip.items
                            store.update { s ->
                                PackLogic.updateTrip(s, trip.id) { t -> t.copy(items = t.items.map { it.copy(packed = false) }) }
                            }
                            scope.offerUndo(snackbar, "Everything unchecked") {
                                store.update { s -> PackLogic.updateTrip(s, trip.id) { it.copy(items = before) } }
                            }
                        })
                        DropdownMenuItem(text = { Text("Delete trip") }, onClick = {
                            menu = false
                            store.update { s -> s.copy(trips = s.trips.filterNot { it.id == trip.id }) }
                            onBack()
                            scope.offerUndo(snackbar, "${trip.name} deleted") {
                                store.update { s -> s.copy(trips = s.trips + trip) }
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
        Column(Modifier.fillMaxSize().padding(padding)) {
            LinearProgressIndicator(
                progress = { if (trip.items.isEmpty()) 0f else trip.packedCount.toFloat() / trip.items.size },
                modifier = Modifier.fillMaxWidth(),
            )
            if (trip.items.isNotEmpty()) {
                TripFilters(
                    status, { status = it }, scoped, categories, activeCategory, { category = it },
                    packOptions, activePacks, { packFilter = ArrayList(it) },
                )
                HorizontalDivider()
            }
            LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(bottom = 88.dp)) {
            val missing = PackLogic.missingItems(state, trip)
            if (missing.isNotEmpty()) item(key = "missing") {
                Card(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                ) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp)) {
                        Text("In your packs but not on this trip", style = MaterialTheme.typography.titleMedium)
                        Text(missing.joinToString { it.name })
                        Row(Modifier.padding(top = 8.dp)) {
                            Button(onClick = { store.update { PackLogic.addMissingItems(it, trip.id) } }) {
                                Text(if (missing.size == 1) "Add item" else "Add ${missing.size} items")
                            }
                            TextButton(onClick = { store.update { PackLogic.skipMissingItems(it, trip.id) } }) {
                                Text("Leave off")
                            }
                        }
                    }
                }
            }
            if (shown.isEmpty()) item(key = "empty") {
                Text(
                    when {
                        trip.items.isEmpty() -> "Tap Add item, or use the menu to choose packs."
                        status == "todo" && scoped.isNotEmpty() -> "Everything here is packed."
                        else -> "Nothing matches these filters."
                    },
                    Modifier.padding(16.dp),
                )
            }
            byCategory(shown) { it.category }.forEach { (category, items) ->
                item(key = "cat:$category") {
                    val all = scoped.filter { it.category == category }
                    Row(
                        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(category, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text("${all.count { it.packed }}/${all.size}", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                items(items, key = { it.id }) { item ->
                    TripItemRow(
                        item,
                        onToggle = { store.update { PackLogic.togglePacked(it, trip.id, item.id) } },
                        onEdit = { editing = item.id },
                    )
                }
            }
            if (shown.isNotEmpty()) item(key = "hint") {
                Text(
                    "Press and hold an item to edit it.", Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            }
        }
    }

    // The trip's own packs come first, since that's usually where a new item belongs.
    val savePacks = state.packs.sortedByDescending { it.id in trip.packIds }
    if (adding) ItemDialog(null, savePacks, onDismiss = { adding = false }) { draft, packId ->
        store.update { PackLogic.putTripItem(it, trip.id, draft, alsoPackId = packId) }
        // Don't let a filter hide what was just added.
        category = null
        packFilter = ArrayList()
        if (status == "packed") status = "all"
    }
    trip.items.firstOrNull { it.id == editing }?.let { item ->
        ItemDialog(
            ItemDraft(item.name, item.category, item.perDayRate ?: item.quantity, item.perDayRate != null),
            savePacks, onDismiss = { editing = null },
            onDelete = {
                editing = null
                store.update { PackLogic.removeTripItem(it, trip.id, item) }
                scope.offerUndo(snackbar, "${item.name} removed") {
                    store.update { PackLogic.restoreTripItem(it, trip.id, item) }
                }
            },
        ) { draft, packId -> store.update { PackLogic.putTripItem(it, trip.id, draft, item.id, packId) } }
    }
    if (savingAsPack) NameDialog("Save as a pack", "Pack name", trip.name, "Save", onDismiss = { savingAsPack = false }) { name ->
        savingAsPack = false
        val id = PackLogic.newId()
        store.update { it.copy(packs = it.packs + PackLogic.tripAsPack(trip, id, name)) }
        onOpenPack(id)
    }
}

/** Both filter rows scroll sideways, so they stay one line each however many categories there are. */
@Composable
private fun TripFilters(
    status: String, onStatus: (String) -> Unit, scoped: List<TripItem>,
    categories: List<String>, category: String?, onCategory: (String?) -> Unit,
    packs: List<Pair<String, String>>, chosenPacks: List<String>, onPacks: (List<String>) -> Unit,
) {
    var packMenu by remember { mutableStateOf(false) }
    val packed = scoped.count { it.packed }
    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides 40.dp) {
        Column(Modifier.padding(vertical = 2.dp)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(
                    Triple("all", "All", scoped.size),
                    Triple("todo", "To pack", scoped.size - packed),
                    Triple("packed", "Packed", packed),
                ).forEach { (key, label, count) ->
                    FilterChip(selected = status == key, onClick = { onStatus(key) }, label = { Text("$label $count") })
                }
                Box {
                    FilterChip(
                        selected = chosenPacks.isNotEmpty(), onClick = { packMenu = true },
                        label = { Text(if (chosenPacks.isEmpty()) "Packs" else "Packs ${chosenPacks.size}") },
                        trailingIcon = { Icon(Icons.Filled.ArrowDropDown, null) },
                    )
                    DropdownMenu(expanded = packMenu, onDismissRequest = { packMenu = false }) {
                        packs.forEach { (id, name) ->
                            val on = id in chosenPacks
                            DropdownMenuItem(
                                text = { Text(name) },
                                leadingIcon = { Checkbox(checked = on, onCheckedChange = null) },
                                onClick = { onPacks(if (on) chosenPacks - id else chosenPacks + id) },
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(text = { Text("Show all packs") }, onClick = { onPacks(emptyList()); packMenu = false })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = category == null, onClick = { onCategory(null) }, label = { Text("Everything") })
                categories.forEach { c ->
                    FilterChip(
                        selected = category == c, label = { Text(c) },
                        onClick = { onCategory(if (category == c) null else c) },
                    )
                }
            }
        }
    }
}

/** Tap to check off, press and hold to edit. */
@Composable
private fun TripItemRow(item: TripItem, onToggle: () -> Unit, onEdit: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.fillMaxWidth()
            .combinedClickable(
                role = Role.Checkbox,
                onLongClickLabel = "Edit ${item.name}",
                onLongClick = { haptics.performHapticFeedback(HapticFeedbackType.LongPress); onEdit() },
                onClick = onToggle,
            )
            .semantics { toggleableState = if (item.packed) ToggleableState.On else ToggleableState.Off }
            .heightIn(min = 36.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = item.packed, onCheckedChange = null)
        Text(
            item.name, Modifier.weight(1f).padding(start = 12.dp, top = 4.dp, bottom = 4.dp),
            color = if (item.packed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            textDecoration = if (item.packed) TextDecoration.LineThrough else null,
        )
        if (item.quantity > 1) Text("×${item.quantity}", fontWeight = FontWeight.SemiBold)
    }
}
