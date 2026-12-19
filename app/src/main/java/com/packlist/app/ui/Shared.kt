package com.packlist.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.packlist.app.data.CATEGORIES
import com.packlist.app.data.CLOTHES
import com.packlist.app.data.ItemDraft
import com.packlist.app.data.Multiplier
import com.packlist.app.data.Pack
import com.packlist.app.data.PackLogic
import com.packlist.app.data.Trip
import java.time.format.DateTimeFormatter

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text, modifier.padding(top = 20.dp, bottom = 8.dp),
        style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
fun BackButton(onBack: () -> Unit) {
    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
}

/** Trip type tags to switch on and off, plus a chip for making a new one. */
@Composable
fun TagPicker(all: List<String>, selected: List<String>, onChange: (List<String>) -> Unit, onNewTag: (String) -> Unit) {
    var adding by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { tag ->
            val on = selected.any { PackLogic.sameName(it, tag) }
            FilterChip(
                selected = on, label = { Text(tag) },
                onClick = {
                    onChange(if (on) selected.filterNot { PackLogic.sameName(it, tag) } else selected + tag)
                },
            )
        }
        FilterChip(
            selected = false, onClick = { adding = true }, label = { Text("New type") },
            leadingIcon = { Icon(Icons.Filled.Add, null) },
        )
    }
    if (adding) NameDialog("New trip type", "Name, like Ski or Wedding", "", "Add", onDismiss = { adding = false }) { name ->
        adding = false
        onNewTag(name)
        val existing = all.firstOrNull { PackLogic.sameName(it, name) } ?: name
        if (selected.none { PackLogic.sameName(it, existing) }) onChange(selected + existing)
    }
}

/** Names a washer choice and sets its multiplier in steps of 0.05. */
@Composable
fun MultiplierDialog(initial: Multiplier?, onDismiss: () -> Unit, onSave: (Multiplier) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var percent by rememberSaveable { mutableStateOf(initial?.percent ?: 50) }
    val draft = Multiplier(initial?.id ?: PackLogic.newId(), name.trim(), percent)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New washer choice" else "Edit washer choice") },
        text = {
            Column {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Name, like Laundromat") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                SectionTitle("Multiplier")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { percent -= 5 }, enabled = percent > 5) { Text("−") }
                    Text(draft.label, Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = { percent += 5 }, enabled = percent < 200) { Text("+") }
                }
                Text(
                    "10 days of socks: pack ${PackLogic.perDayQuantity(1, 10, CLOTHES, percent)}",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(draft) }, enabled = name.isNotBlank()) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun NameDialog(
    title: String, label: String, initial: String, confirm: String,
    onDismiss: () -> Unit, onConfirm: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it }, label = { Text(label) }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * Adds or edits an item. On a trip, [savePacks] lists the packs it could be saved to as well,
 * and the chosen pack's id (or null for "just this trip") is passed back with the draft.
 */
@Composable
fun ItemDialog(
    initial: ItemDraft?, savePacks: List<Pack>, onDismiss: () -> Unit,
    onDelete: (() -> Unit)? = null, onSave: (ItemDraft, String?) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var category by rememberSaveable { mutableStateOf(initial?.category ?: "Clothes") }
    var quantity by rememberSaveable { mutableStateOf(initial?.quantity ?: 1) }
    var perDay by rememberSaveable { mutableStateOf(initial?.perDay ?: false) }
    var packId by rememberSaveable { mutableStateOf<String?>(null) }
    val draft = ItemDraft(name.trim(), category, quantity, perDay)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add item" else "Edit item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, label = { Text("Item") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                SectionTitle("How many")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { quantity-- }, enabled = quantity > 1) { Text("−") }
                    Text("$quantity", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge)
                    OutlinedButton(onClick = { quantity++ }, enabled = quantity < 99) { Text("+") }
                }
                Row(
                    Modifier.fillMaxWidth().clickable { perDay = !perDay }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = perDay, onCheckedChange = { perDay = it })
                    Text("For each day of the trip")
                }
                SectionTitle("Category")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CATEGORIES.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                    }
                }
                if (savePacks.isNotEmpty()) {
                    SectionTitle("Save to")
                    SaveChoice("Just this trip", packId == null) { packId = null }
                    savePacks.forEach { p ->
                        SaveChoice("This trip and the ${p.name} pack", packId == p.id) { packId = p.id }
                    }
                }
                if (onDelete != null) {
                    TextButton(onClick = onDelete, modifier = Modifier.padding(top = 8.dp)) {
                        Text("Delete item", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Row {
                if (initial == null) {
                    TextButton(
                        onClick = { onSave(draft, packId); name = ""; quantity = 1; perDay = false },
                        enabled = name.isNotBlank(),
                    ) { Text("Add another") }
                }
                TextButton(onClick = { onSave(draft, packId); onDismiss() }, enabled = name.isNotBlank()) {
                    Text(if (initial == null) "Add" else "Save")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SaveChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(selected = selected, onClick = onClick)
        Text(label)
    }
}

/** Groups in the standard category order, with anything unrecognised last. */
fun <T> byCategory(items: List<T>, category: (T) -> String): List<Pair<String, List<T>>> =
    items.groupBy(category).toList().sortedBy { (c, _) -> CATEGORIES.indexOf(c).let { if (it < 0) CATEGORIES.size else it } }

fun dateRange(start: String?, end: String?): String? {
    val s = PackLogic.parseDate(start) ?: return null
    val e = PackLogic.parseDate(end) ?: s
    val short = DateTimeFormatter.ofPattern("MMM d")
    val long = DateTimeFormatter.ofPattern("MMM d, yyyy")
    return if (s == e) s.format(long) else "${s.format(if (s.year == e.year) short else long)} – ${e.format(long)}"
}
