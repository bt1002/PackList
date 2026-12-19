package com.packlist.app.update

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Update state shared by the banner on the Trips tab and the Settings section. */
class UpdateController(private val context: Context, private val scope: CoroutineScope) {
    var available by mutableStateOf<UpdateInfo?>(null)
        private set
    var progress by mutableStateOf<Float?>(null)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    private var busy = false

    /** [quiet] is for the check at launch: being offline shouldn't show an error. */
    fun check(quiet: Boolean) {
        if (busy) return
        busy = true
        if (!quiet) message = "Checking…"
        scope.launch {
            try {
                val info = withContext(Dispatchers.IO) { Updater.check() }
                available = info
                message = if (info == null && !quiet) "You're on the latest version." else null
            } catch (e: Exception) {
                if (!quiet) message = e.message ?: "Couldn't check for updates"
            } finally {
                busy = false
            }
        }
    }

    fun install() {
        val info = available ?: return
        if (busy) return
        if (!Updater.canInstall(context)) {
            message = "Allow PackList to install updates, then come back and tap Update again."
            Updater.openInstallPermissionSettings(context)
            return
        }
        busy = true
        progress = 0f
        message = null
        scope.launch {
            try {
                val apk = withContext(Dispatchers.IO) { Updater.download(context, info) { progress = it } }
                message = "Installing…"
                withContext(Dispatchers.IO) { Updater.install(context, apk) }
            } catch (e: Exception) {
                message = "Update failed: ${e.message}"
            } finally {
                progress = null
                busy = false
            }
        }
    }
}
