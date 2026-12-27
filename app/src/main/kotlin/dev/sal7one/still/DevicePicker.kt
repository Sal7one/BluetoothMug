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
internal fun DeviceLabel(demo: Boolean, devices: () -> Unit, modifier: Modifier) {
    Box(modifier) {
        Row(Modifier.heightIn(min = 48.dp).clip(CircleShape)
            .clickable(onClickLabel = "Bluetooth devices", onClick = devices),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Ember Mug", Modifier.weight(1f, fill = false), fontSize = 19.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-.3).sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(8.dp))
            Row(Modifier.background(colors.onSurface.copy(.10f), CircleShape)
                .padding(horizontal = 7.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Glyph.Bluetooth, null, Modifier.size(15.dp))
                Text(if (demo) "Demo" else "Live", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Icon(Glyph.Expand, null, Modifier.size(14.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DevicePicker(model: StillModel, deviceName: String?, close: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(model.radio.status()) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        status = model.radio.status()
        denied = status == RadioStatus.PermissionRequired
        if (status == RadioStatus.Ready) model.scan()
    }
    LifecycleResumeEffect(model) {
        status = model.radio.status()
        onPauseOrDispose { model.stopScan() }
    }
    val dismiss = { model.cancelConnection(); close() }
    ModalBottomSheet(onDismissRequest = dismiss, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            val live = deviceName != null
            val busy = model.progress
            Beacon(model.scanning || busy != null)
            Text(when {
                live -> "Connected"
                busy != null -> "Connecting"
                model.scanning -> "Looking nearby"
                else -> "Find your mug"
            }, fontFamily = display, fontSize = 30.sp)
            val description = when {
                live -> deviceName.orEmpty()
                busy != null -> busy
                status == RadioStatus.Unsupported -> "This device doesn’t support Bluetooth LE."
                status == RadioStatus.Disabled -> "Turn on Bluetooth to find nearby mugs."
                status == RadioStatus.LocationDisabled -> "Enable location services for Bluetooth scanning on this Android version."
                status == RadioStatus.PermissionRequired && denied -> "Allow Bluetooth scanning in app permissions, then try again."
                else -> "Put your Ember in pairing mode until the light pulses blue. Select your mug to pair and connect."
            }
            Text(description, color = colors.onSurfaceVariant, textAlign = TextAlign.Center, lineHeight = 22.sp)
            if (!live && busy == null) {
                model.connectionError?.let { Text(it, color = colors.error, textAlign = TextAlign.Center) }
                if (status == RadioStatus.Ready) {
                    model.nearby.sortedBy { it.peer.id }.forEach { found ->
                        key(found.peer.id) {
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                                .background(colors.surfaceContainer).clickable { model.connect(found) }
                                .padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Glyph.Coffee, null, tint = colors.primary)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(found.label, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${if (found.peer.paired) "Paired" else "Pair & connect"} · ${found.peer.rssi} dBm",
                                        color = colors.onSurfaceVariant, fontSize = 13.sp)
                                }
                                Icon(Glyph.Bluetooth, "Connect")
                            }
                        }
                    }
                }
            }
            if (live) {
                Button(onClick = { model.disconnect(); close() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                    Text("Disconnect and return to demo")
                }
                TextButton(onClick = close) { Text("Back to mug") }
            } else if (busy != null) {
                TextButton(onClick = model::cancelConnection) { Text("Cancel") }
            } else if (status != RadioStatus.Unsupported) {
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
                TextButton(onClick = dismiss) { Text("Stay in demo") }
            }
        }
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
