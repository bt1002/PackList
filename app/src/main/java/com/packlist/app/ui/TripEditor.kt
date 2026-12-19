package com.packlist.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.packlist.app.data.AppState
import com.packlist.app.data.CLOTHES
import com.packlist.app.data.Pack
import com.packlist.app.data.PackLogic
import com.packlist.app.data.Store
import com.packlist.app.data.Trip
import java.time.Instant
import java.time.ZoneOffset

/** Creates a trip, or edits one when [trip] is given. Deselecting a pack takes its items off the trip. */
@Composable
fun TripEditor(state: AppState, store: Store, trip: Trip?, onBack: () -> Unit, onSaved: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(trip?.name ?: "") }
    var start by rememberSaveable { mutableStateOf(trip?.startDate) }
    var end by rememberSaveable { mutableStateOf(trip?.endDate) }
    var tags by rememberSaveable { mutableStateOf(ArrayList(trip?.tags.orEmpty())) }
    var washer by rememberSaveable { mutableStateOf(trip?.washer) }
    var addingWasher by remember { mutableStateOf(false) }
    // Packs the user ticked or unticked by hand; everything else follows the trip type.
    var ticked by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var unticked by rememberSaveable { mutableStateOf(ArrayList<String>()) }
    var pickDates by remember { mutableStateOf(false) }

    fun isUsed(p: Pack) = trip != null && p.id in trip.packIds
    fun isOn(p: Pack) = p.id in ticked ||
        (p.id !in unticked && PackLogic.startsSelected(p, trip, tags))

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (trip == null) "New trip" else "Edit trip") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    Button(
                        enabled = name.isNotBlank(), modifier = Modifier.padding(end = 12.dp),
                        onClick = {
                            val id = trip?.id ?: PackLogic.newId()
                            val packs = state.packs.filter { isOn(it) }.map { it.id }
                            store.update { PackLogic.saveTrip(it, id, name, start, end, tags.toList(), packs, washer) }
                            onSaved(id)
                        },
                    ) { Text(if (trip == null) "Create" else "Save") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text("Trip name") }, singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            )
            SectionTitle("Dates")
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pickDates = true }) { Text(dateRange(start, end) ?: "Choose dates") }
                if (start != null) TextButton(onClick = { start = null; end = null }) { Text("Clear") }
            }
            Text("Trip length sets how many of each per-day item you need.", style = MaterialTheme.typography.bodySmall)

            SectionTitle("Trip type")
            TagPicker(
                state.tags, tags, onChange = { tags = ArrayList(it) },
                onNewTag = { tag -> store.update { PackLogic.addTag(it, tag) } },
            )

            val empty = PackLogic.tagsWithoutItems(state, tags)
            if (empty.isNotEmpty()) Text(
                "No items come with ${empty.joinToString()} yet. On the Packs tab, make a pack, choose that trip type and add items.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
            )

            SectionTitle("Washing machine")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = washer == null, onClick = { washer = null }, label = { Text("None ×1") })
                // A choice edited or deleted in Settings since this trip was saved still shows as its own chip.
                (state.multipliers + listOfNotNull(trip?.washer, washer)).distinct().forEach { m ->
                    FilterChip(selected = washer == m, onClick = { washer = m }, label = { Text("${m.name} ${m.label}") })
                }
                FilterChip(
                    selected = false, onClick = { addingWasher = true }, label = { Text("New choice") },
                    leadingIcon = { Icon(Icons.Filled.Add, null) },
                )
            }
            val days = PackLogic.tripDays(start, end)
            val each = PackLogic.perDayQuantity(1, days, CLOTHES, washer?.percent ?: 100)
            Text(
                "For $days ${if (days == 1) "day" else "days"}, pack $each of each one-per-day clothing item.",
                style = MaterialTheme.typography.bodySmall,
            )

            SectionTitle("Packs")
            val (matching, others) = state.packs.partition { isUsed(it) || PackLogic.isSuggested(it, tags) }
            (matching + others).forEach { pack ->
                val on = isOn(pack)
                val toggle = {
                    if (on) {
                        ticked = ArrayList(ticked - pack.id); unticked = ArrayList(unticked + pack.id)
                    } else {
                        unticked = ArrayList(unticked - pack.id); ticked = ArrayList(ticked + pack.id)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { toggle() }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = on, onCheckedChange = { toggle() })
                    Column {
                        Text(pack.name)
                        val note = when {
                            isUsed(pack) && !on -> "Will be taken off this trip"
                            isUsed(pack) -> "On this trip"
                            pack.everyTrip -> "Every trip"
                            PackLogic.isSuggested(pack, tags) -> "Matches this trip type"
                            else -> null
                        }
                        Text(
                            listOfNotNull("${pack.items.size} items", note).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
            val (staying, leaving) = state.packs.filter { isUsed(it) || isOn(it) }.partition { isOn(it) }
            val lost = PackLogic.itemsOnlyFrom(trip?.items.orEmpty(), leaving, staying)
            if (lost.isNotEmpty()) {
                val packed = lost.count { it.packed }
                Text(
                    "Saving removes ${lost.size} ${if (lost.size == 1) "item" else "items"} from this trip" +
                        (if (packed > 0) ", including $packed already packed." else "."),
                    Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error,
                )
            }
            if (state.packs.isEmpty()) Text("You have no packs yet. You can still add items to the trip one by one.")
            Spacer(Modifier.height(32.dp))
        }
    }

    if (addingWasher) MultiplierDialog(null, onDismiss = { addingWasher = false }) { m ->
        addingWasher = false
        store.update { PackLogic.putMultiplier(it, m) }
        washer = m
    }
    if (pickDates) DatesDialog(start, end, onDismiss = { pickDates = false }) { s, e ->
        start = s; end = e; pickDates = false
    }
}

@Composable
private fun DatesDialog(start: String?, end: String?, onDismiss: () -> Unit, onPick: (String, String) -> Unit) {
    // The picker works in UTC midnights, so convert in UTC both ways to avoid off-by-one days.
    fun millis(iso: String?) = PackLogic.parseDate(iso)?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli()
    fun iso(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
    val picker = rememberDateRangePickerState(
        initialSelectedStartDateMillis = millis(start), initialSelectedEndDateMillis = millis(end),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = picker.selectedStartDateMillis != null,
                onClick = {
                    picker.selectedStartDateMillis?.let { s ->
                        onPick(iso(s), iso(picker.selectedEndDateMillis ?: s))
                    }
                },
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DateRangePicker(state = picker, modifier = Modifier.weight(1f), title = {
            Text("First and last day", Modifier.padding(start = 24.dp, top = 16.dp))
        })
    }
}
