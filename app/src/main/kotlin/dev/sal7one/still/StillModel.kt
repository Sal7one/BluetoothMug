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
    val label = if (fixture) "Still test mug" else modelName(data) ?: name?.takeIf { it.isNotBlank() } ?: "Ember device"
    return NearbyMug(this, label)
}

internal class StillModel(application: Application) : AndroidViewModel(application) {
    val radio = AndroidRadio(application)
    var drink by mutableStateOf(demo())
        private set
    var nearby by mutableStateOf(emptyList<NearbyMug>())
        private set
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

    private fun demo() = DrinkSession.demo(viewModelScope)

    fun scan() {
        if (scanning || progress != null || !drink.demo) return
        nearby = emptyList()
        connectionError = null
        scanning = true
        scanJob = viewModelScope.launch {
            try {
                withTimeoutOrNull(15_000) {
                    radio.scan().collect { peer ->
                        val found = peer.asNearbyMug() ?: return@collect
                        nearby = nearby.filterNot { it.peer.id == peer.id } + found
                    }
                }
                if (nearby.isEmpty()) connectionError = "No mugs found. Check pairing mode and try again."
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

    fun connect(found: NearbyMug) {
        if (progress != null || !drink.demo) return
        connectionError = null
        progress = "Preparing…"
        attempt = viewModelScope.launch {
            try {
                scanJob?.cancelAndJoin()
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
                switch(next)
                nearby = emptyList()
                watcher = viewModelScope.launch {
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

    private fun switch(next: DrinkSession) {
        val previous = drink
        drink = next
        previous.close()
    }

    fun disconnect() {
        watcher?.cancel()
        switch(demo())
    }

    fun acknowledgeLoss() { lost = false }
}
