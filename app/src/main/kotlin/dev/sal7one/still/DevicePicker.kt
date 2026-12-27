package dev.sal7one.still

import android.content.Intent
import androidx.core.net.toUri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.sal7one.ble.android.RadioStatus

@Composable
internal fun DeviceLabel(deviceName: String?, devices: () -> Unit, modifier: Modifier) {
    Box(modifier) {
        Row(Modifier.heightIn(min = 48.dp).clip(CircleShape)
            .clickable(onClickLabel = "Bluetooth devices", onClick = devices),
            verticalAlignment = Alignment.CenterVertically) {
            Text(deviceName ?: "Ember Mug", Modifier.weight(1f, fill = false), fontSize = 19.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-.3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Row(Modifier.background(colors.onSurface.copy(.10f), CircleShape)
                .padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.Bluetooth, null, Modifier.size(15.dp))
                Text(if (deviceName == null) "Demo" else "Live", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Icon(Glyph.Expand, null, Modifier.size(14.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevicePicker(model: StillModel, fahrenheit: Boolean, close: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(model.radio.status()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        status = model.radio.status()
        denied = status == RadioStatus.PermissionRequired
        if (status == RadioStatus.Ready) { model.refreshPaired(); model.scan() }
    }
    LifecycleResumeEffect(model) {
        status = model.radio.status()
        model.refreshPaired()
        onPauseOrDispose { model.stopScan() }
    }
    var historyId by remember { mutableStateOf<String?>(null) }
    val saved = model.history.devices
    val detail = saved.find { it.id == historyId }
    ModalBottomSheet(onDismissRequest = close, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(key(detail?.id) { rememberScrollState() })
            .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (detail != null) {
                MugHistoryView(detail, fahrenheit, detail.id == model.activeId,
                    back = { historyId = null },
                    rename = { model.history.rename(detail.id, it) },
                    clearReadings = { model.history.clearReadings(detail.id) },
                    forget = { model.forget(detail.id); historyId = null })
                return@Column
            }
            val live = !model.drink.demo
            val busy = model.progress
            val available = if (status == RadioStatus.Ready) model.available else emptyList()
            val newMugs = available.filter { found -> saved.none { it.id == found.peer.id } }
            if (saved.isEmpty() || busy != null) Beacon(model.scanning || busy != null)
            Text(when {
                busy != null -> "Connecting"
                model.scanning -> "Looking nearby"
                saved.isNotEmpty() -> "My mugs"
                else -> "Find your mug"
            }, fontFamily = display, fontSize = 30.sp)
            val description = when {
                busy != null -> busy
                status == RadioStatus.Unsupported -> "This device doesn’t support Bluetooth LE."
                status == RadioStatus.Disabled -> "Turn on Bluetooth to find nearby mugs."
                status == RadioStatus.LocationDisabled -> "Enable location services for Bluetooth scanning on this Android version."
                status == RadioStatus.PermissionRequired && denied -> "Allow Bluetooth scanning in app permissions, then try again."
                model.scanning -> "Put a new mug in pairing mode to find it here."
                live -> "Switching disconnects the current mug."
                saved.isNotEmpty() -> "Reconnect a saved mug or scan for another."
                else -> "Put your Ember in pairing mode until the light pulses blue. Select your mug to pair and connect."
            }
            Text(description, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, lineHeight = 22.sp)
            if (busy != null) {
                TextButton(onClick = model::cancelConnection) { Text("Cancel") }
                return@Column
            }
            model.connectionError?.let { Text(it, color = colors.error, textAlign = TextAlign.Center) }
            // Keep discoveries visible near the scan control even with a long saved list.
            if (status != RadioStatus.Unsupported) {
                val action = when (status) {
                    RadioStatus.Disabled -> "Bluetooth settings"
                    RadioStatus.LocationDisabled -> "Location settings"
                    RadioStatus.PermissionRequired -> if (denied) "App settings" else "Allow access and scan"
                    else -> if (model.scanning) "Stop scan" else "Scan for mugs"
                }
                Button(modifier = Modifier.fillMaxWidth().height(52.dp), onClick = {
                    status = model.radio.status()
                    when (status) {
                        RadioStatus.PermissionRequired -> if (denied) {
                            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                "package:${context.packageName}".toUri()))
                        } else permissions.launch(model.radio.permissions)
                        RadioStatus.Disabled -> context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                        RadioStatus.LocationDisabled -> context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                        RadioStatus.Ready -> if (model.scanning) model.stopScan() else model.scan()
                        RadioStatus.Unsupported -> Unit
                    }
                }) { Text(action, fontSize = 16.sp) }
            }
            if (newMugs.isNotEmpty()) {
                Text("Available", Modifier.fillMaxWidth(), fontWeight = FontWeight.Bold)
                newMugs.sortedBy { it.peer.id }.forEach { found ->
                    val hint = if (found.peer.paired) "Paired" else "Pair & connect"
                    val signal = if (found.peer.rssi == 0) "" else "  ·  ${found.peer.rssi} dBm"
                    key(found.peer.id) {
                        MugRow(found.label, hint + signal, false, { model.connect(found) })
                    }
                }
            }
            if (saved.isNotEmpty()) {
                Text("Saved on this phone", Modifier.fillMaxWidth(), fontWeight = FontWeight.Bold)
                saved.forEach { mug ->
                    val current = mug.id == model.activeId
                    val peer = available.find { it.peer.id == mug.id }
                    val last = mug.readings.firstOrNull()
                    val hint = when {
                        current -> "Connected"
                        peer == null -> "Scan to reconnect"
                        live -> "Switch to this mug"
                        else -> "Connect"
                    }
                    val reading = last?.let { "  ·  " + degrees(it.current, fahrenheit) } ?: ""
                    val connect: (() -> Unit)? = if (current || peer == null) null else ({ model.connect(peer) })
                    key(mug.id) {
                        MugRow(mug.name, hint + reading, current, connect) {
                            model.stopScan()
                            historyId = mug.id
                        }
                    }
                }
            }
            if (live) {
                OutlinedButton(onClick = { model.disconnect(); close() },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Disconnect and return to demo")
                }
            }
            TextButton(onClick = close) { Text(if (live) "Back to mug" else "Stay in demo") }
            if (saved.isEmpty()) {
                Text("Connected mugs and recent readings are saved on this phone.",
                    textAlign = TextAlign.Center, color = colors.onSurfaceVariant, fontSize = 13.sp)
            }
        }
    }
}

@Composable
private fun MugRow(
    name: String, hint: String, active: Boolean, connect: (() -> Unit)?, history: (() -> Unit)? = null,
) {
    val container = if (active) colors.primaryContainer.copy(alpha = .45f) else colors.surfaceContainer
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(container).padding(end = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        val action = connect ?: history
        val touch = if (action == null) Modifier else Modifier.clickable(onClick = action)
        Row(Modifier.weight(1f).then(touch).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (active) Glyph.CheckCircle else Glyph.Coffee, null, tint = colors.primary)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(hint, color = colors.onSurfaceVariant, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
        if (history != null) TextButton(onClick = history) { Text("History") }
        else if (connect != null) IconButton(onClick = connect) { Icon(Glyph.Bluetooth, "Connect to $name") }
    }
}

@Composable
private fun Beacon(searching: Boolean) {
    val accent = colors.primary
    Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
        val phase = if (searching) rememberInfiniteTransition(label = "Scan")
            .animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing)), label = "Wave")
            else remember { mutableFloatStateOf(.35f) }
        Canvas(Modifier.fillMaxSize()) {
            repeat(3) {
                val age = (phase.value + it / 3f) % 1f
                drawCircle(accent.copy(alpha = .42f * (1f - age)),
                    radius = size.width * (.22f + .27f * age), style = Stroke(1.3.dp.toPx()))
            }
        }
        Icon(Glyph.Bluetooth, null, Modifier.size(52.dp).background(accent, CircleShape)
            .padding(10.dp), tint = colors.onPrimary)
    }
}
