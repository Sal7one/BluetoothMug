package dev.sal7one.still

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.sal7one.ble.android.*
import dev.sal7one.mug.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

internal data class NearbyMug(val peer: Peer, val label: String)

// Name-only advertisements are common, but e.g. "September" is not a mug.
private val emberName = Regex("""\bember(?:\b|[_-]|mug|cup|travel|tumbler)""", RegexOption.IGNORE_CASE)

internal fun Peer.asNearbyMug(): NearbyMug? {
    val data = manufacturerData[EMBER_MANUFACTURER]
    val serviceMatch = services.any { it in EMBER_SERVICES }
    if (!serviceMatch && data == null && !emberName.containsMatchIn(name.orEmpty())) return null
    val fixture = serviceMatch && manufacturerData[0xffff]?.contentEquals("STILL".toByteArray()) == true
    val label = if (fixture) "Still test mug" else modelName(data)
        ?: name?.takeIf { it.isNotBlank() && !it.equals(id, ignoreCase = true) } ?: "Ember device"
    return NearbyMug(this, label)
}

/** A fresh scan retains the LE address type and signal strength. Never identify mugs by name. */
internal fun availableMugs(
    scans: List<Peer>,
    bonded: List<Peer>,
    remembered: List<SavedMug>,
): List<NearbyMug> {
    val names = remembered.associate { it.id to it.name }
    return (scans + bonded).distinctBy { it.id }.mapNotNull { peer ->
        names[peer.id]?.let { NearbyMug(peer, it) } ?: peer.asNearbyMug()
    }
}

private class ActiveDrink(val id: String?, val session: DrinkSession)

internal class StillModel(application: Application) : AndroidViewModel(application) {
    val radio = AndroidRadio(application)
    val history = MugHistory(application)
    private var active by mutableStateOf(demo())
    val drink get() = active.session
    val activeId get() = active.id
    val activeName get() = history.devices.firstOrNull { it.id == activeId }?.name

    private var scans by mutableStateOf(emptyList<Peer>())
    private var bonded by mutableStateOf(emptyList<Peer>())
    val available get() = availableMugs(scans, bonded, history.devices)
    var scanning by mutableStateOf(false)
        private set
    var progress by mutableStateOf<String?>(null)
        private set
    var connectionError by mutableStateOf<String?>(null)
        private set
    var lost by mutableStateOf(false)
        private set

    private var scanJob: Job? = null
    private var attempt: Job? = null
    private var watcher: Job? = null

    private fun demo() = ActiveDrink(null, DrinkSession.demo(viewModelScope))

    fun refreshPaired() {
        bonded = radio.pairedPeers().filter { peer ->
            history.devices.any { it.id == peer.id } || peer.asNearbyMug() != null
        }
    }

    fun scan() {
        if (scanning || progress != null) return
        scans = emptyList()
        connectionError = null
        scanning = true
        scanJob = viewModelScope.launch {
            try {
                withTimeoutOrNull(15_000) {
                    radio.scan().collect { peer ->
                        if (peer.asNearbyMug() == null && history.devices.none { it.id == peer.id }) return@collect
                        scans = scans.filterNot { it.id == peer.id } + peer
                    }
                }
                if (scans.none { it.id != activeId }) connectionError = "No other mugs found. Check pairing mode and try again."
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                connectionError = failure.message ?: "Scan failed"
            } finally {
                scanning = false
            }
        }
    }

    fun stopScan() { scanJob?.cancel() }

    fun cancelConnection() {
        stopScan()
        attempt?.cancel()
    }

    fun closePicker() {
        cancelConnection()
        scans = emptyList()
        bonded = emptyList()
        connectionError = null
    }

    fun connect(found: NearbyMug) {
        val id = found.peer.id
        if (progress != null || id == activeId) return
        connectionError = null
        progress = "Preparing…"
        attempt = viewModelScope.launch {
            try {
                scanJob?.cancelAndJoin()
                // A switch closes the old link before pairing. No write can cross this boundary.
                if (!drink.demo) disconnect()
                delay(350)
                val ble = radio.connect(viewModelScope, found.peer, bond = true) { stage ->
                    progress = when (stage) {
                        Phase.Pairing -> "Confirm pairing in Android"
                        Phase.Connecting -> "Connecting…"
                        Phase.Discovering -> "Discovering services…"
                    }
                }
                progress = "Reading your mug…"
                val next = DrinkSession.open(viewModelScope, ble, found.label)
                try {
                    history.connected(id, found.label, next.state.value)
                } catch (failure: Throwable) {
                    next.close()
                    throw failure
                }
                switch(ActiveDrink(id, next))
                scans = emptyList()
                refreshPaired()
                watcher = viewModelScope.launch {
                    launch {
                        next.state.collect { state ->
                            if (drink === next && !next.queue.value.closed) history.record(id, state)
                        }
                    }
                    next.queue.first { it.closed }
                    if (drink === next) {
                        lost = true
                        switch(demo())
                    }
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                connectionError = failure.message ?: "Unable to connect"
            } finally {
                progress = null
            }
        }
    }

    private fun switch(next: ActiveDrink) {
        watcher?.cancel()
        watcher = null
        val previous = drink
        active = next
        previous.close()
    }

    fun disconnect() {
        if (!drink.demo) switch(demo())
    }

    fun forget(id: String) {
        if (id == activeId) disconnect()
        history.forget(id)
        scans = scans.filterNot { it.id == id }
        refreshPaired()
    }

    fun acknowledgeLoss() { lost = false }
}
