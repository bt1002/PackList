package com.packlist.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.packlist.app.R
import com.packlist.app.data.Pack
import com.packlist.app.data.PackLogic
import com.packlist.app.data.Store
import com.packlist.app.update.UpdateController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Screens are plain strings ("trip:ID") so the open one survives rotation and process death. */
private fun String.idFor(kind: String): String? = takeIf { startsWith("$kind:") }?.substringAfter(':')

@Composable
fun PackListRoot() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { Store.get(context) }
    val state by store.state.collectAsState()
    val snackbar = remember { SnackbarHostState() }
    val updates = remember { UpdateController(context.applicationContext, scope) }
    var tab by rememberSaveable { mutableStateOf("trips") }
    var screen by rememberSaveable { mutableStateOf("tabs") }

    // Quietly look for a newer build once per launch.
    LaunchedEffect(Unit) { updates.check(quiet = true) }

    val editId = screen.idFor("edittrip")
    val goBack = { screen = if (editId != null) "trip:$editId" else "tabs" }
    BackHandler(enabled = screen != "tabs") { goBack() }

    val trip = state.trips.firstOrNull { it.id == (screen.idFor("trip") ?: editId) }
    val pack = state.packs.firstOrNull { it.id == screen.idFor("pack") }
    when {
        screen == "newtrip" || (editId != null && trip != null) ->
            TripEditor(state, store, trip, onBack = goBack, onSaved = { screen = "trip:$it" })
        trip != null ->
            TripScreen(state, trip, store, snackbar, scope, onBack = goBack,
                onEdit = { screen = "edittrip:${trip.id}" }, onOpenPack = { screen = "pack:$it" })
        pack != null ->
            PackScreen(state, pack, store, snackbar, scope, onBack = goBack, onOpenPack = { screen = "pack:$it" })
        else -> Scaffold(
            topBar = {
                TopAppBar(title = {
                    Text(when (tab) { "trips" -> "Trips"; "packs" -> "Packs"; else -> "Settings" })
                })
            },
            snackbarHost = { SnackbarHost(snackbar) },
            floatingActionButton = {
                when (tab) {
                    "trips" -> ExtendedFloatingActionButton(
                        text = { Text("New trip") }, icon = { Icon(Icons.Filled.Add, null) },
                        onClick = { screen = "newtrip" },
                    )
                    "packs" -> ExtendedFloatingActionButton(
                        text = { Text("New pack") }, icon = { Icon(Icons.Filled.Add, null) },
                        onClick = {
                            val id = PackLogic.newId()
                            store.update { it.copy(packs = it.packs + Pack(id = id, name = "New pack")) }
                            screen = "pack:$id"
                        },
                    )
                }
            },
            bottomBar = {
                NavigationBar {
                    NavigationBarItem(
                        selected = tab == "trips", onClick = { tab = "trips" }, label = { Text("Trips") },
                        icon = { Icon(painterResource(R.drawable.ic_luggage), null) },
                    )
                    NavigationBarItem(
                        selected = tab == "packs", onClick = { tab = "packs" }, label = { Text("Packs") },
                        icon = { Icon(Icons.AutoMirrored.Filled.List, null) },
                    )
                    NavigationBarItem(
                        selected = tab == "settings", onClick = { tab = "settings" }, label = { Text("Settings") },
                        icon = { Icon(Icons.Filled.Settings, null) },
                    )
                }
            },
        ) { padding ->
            when (tab) {
                "trips" -> TripsTab(state, updates, padding) { screen = "trip:$it" }
                "packs" -> PacksTab(state, padding) { screen = "pack:$it" }
                else -> SettingsTab(state, store, updates, snackbar, scope, padding)
            }
        }
    }
}

/** Shows a message with Undo, and runs [undo] if it's tapped. */
fun CoroutineScope.offerUndo(snackbar: SnackbarHostState, message: String, undo: () -> Unit) {
    launch {
        snackbar.currentSnackbarData?.dismiss()
        val result = snackbar.showSnackbar(message, actionLabel = "Undo", duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) undo()
    }
}
