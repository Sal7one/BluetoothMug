package dev.sal7one.still

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontFamily
import dev.sal7one.mug.DrinkSession
import dev.sal7one.mug.DrinkState
import dev.sal7one.pipeline.Snapshot
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sal7one.pipeline.Outcome

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Details(
    sheet: Sheet?, close: () -> Unit, model: DrinkState, session: DrinkSession, white: Boolean,
    finish: (Boolean) -> Unit, motion: Boolean, animate: (Boolean) -> Unit
) {
    if (sheet == null) return
    ModalBottomSheet(onDismissRequest = close, containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(if (sheet == Sheet.Mug) "Your mug" else "Pipeline", fontFamily = display, fontSize = 32.sp)
            if (sheet == Sheet.Mug) {
                if (model.canLight) Text("Mug light", fontWeight = FontWeight.Bold)
                if (model.canLight) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("Apricot" to 0xff9249, "Rose" to 0xed4363, "Lilac" to 0xb197fc,
                        "Sky" to 0x50b8ff, "Mint" to 0x42cea6, "Ivory" to 0xffeda8).forEach { (name, rgb) ->
                        Box(Modifier.weight(1f).height(48.dp).clip(CircleShape)
                            .semantics { contentDescription = name; selected = model.led == rgb }
                            .clickable { session.changeLight(rgb) }, contentAlignment = Alignment.Center) {
                            Box(Modifier.size(36.dp).background(Color(0xff000000 or rgb.toLong()), CircleShape))
                            if (model.led == rgb) Icon(Glyph.Check, null, tint = Color.Black)
                        }
                    }
                }
                model.error?.let { Text(it, color = colors.error, fontSize = 14.sp) }
                Toggle("Porcelain finish", white, finish)
                Toggle("Animate landscape", motion, animate)
                Text(model.deviceName ?: "Demo mug  ·  No Bluetooth connection", fontSize = 14.sp, color = colors.onSurfaceVariant)
                if (!model.demo) model.battery?.let { battery ->
                    val source = if (battery.charging) "Charging" else "On battery"
                    val cell = battery.centiCelsius?.let { "  ·  Cell ${degrees(it, false)}C" }.orEmpty()
                    Text("$source  ·  ${battery.percent}%$cell", fontSize = 14.sp, color = colors.onSurfaceVariant)
                }
                LicenseButton()
            } else {
                val state by session.queue.collectAsStateWithLifecycle()
                Inspector(state, if (model.demo) session::burst else null)
            }
        }
    }
}

@Composable
private fun Toggle(name: String, value: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = change, modifier = Modifier.semantics { contentDescription = name })
    }
}

@Composable
private fun Inspector(snapshot: Snapshot, burst: (() -> Unit)?) {
    Column(Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(20.dp))
        .padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Glyph.MonitorHeart, null, tint = colors.primary)
            Spacer(Modifier.width(8.dp))
            Text(snapshot.active ?: if (snapshot.closed) "Closed" else "Idle",
                Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text("${snapshot.waiting} waiting", fontSize = 14.sp, color = colors.onSurfaceVariant)
        }
        val tint = colors.primary
        val neutral = colors.onSurfaceVariant
        val history = snapshot.recent
        val scroll = remember { Animatable(0f) }
        LaunchedEffect(history) {
            scroll.snapTo(1f)
            scroll.animateTo(0f, tween(190))
        }
        Canvas(Modifier.fillMaxWidth().height(64.dp).semantics {
            contentDescription = "Last ${history.size} operations. Taller bars indicate longer execution."
        }) {
            val pitch = size.width / 20
            repeat(20) { i ->
                val record = history.getOrNull(i)
                val elapsed = record?.elapsed?.inWholeMilliseconds ?: 0L
                val fraction = (elapsed / 350f).coerceIn(.01f, .98f)
                val x = size.width - pitch * (i + .5f - scroll.value)
                val bottom = size.height - 4.dp.toPx()
                val color = when (record?.outcome) {
                    null -> neutral.copy(.24f)
                    Outcome.Completed -> neutral
                    else -> tint
                }
                drawLine(color, Offset(x, bottom), Offset(x, bottom - (bottom - 4.dp.toPx()) * fraction),
                    pitch * .48f, StrokeCap.Round)
            }
        }
        Row {
            Text("Execution time", Modifier.weight(1f), color = colors.onSurfaceVariant, fontSize = 12.sp)
            Text("Latest →", color = colors.onSurfaceVariant, fontSize = 12.sp)
        }
    }
    if (burst != null) Text("Send five light updates and two reads to the demo mug. The newest waiting update replaces earlier ones.",
        fontSize = 14.sp, lineHeight = 20.sp)
    if (burst != null) Button(onClick = burst, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Text("Run burst", fontFamily = FontFamily.Default, fontSize = 16.sp)
    }
    Text("Recent operations", fontWeight = FontWeight.Bold)
    Column(Modifier.heightIn(min = 260.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        snapshot.recent.take(8).forEach {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val completed = it.outcome == Outcome.Completed
                val color = if (completed) colors.onSurfaceVariant else colors.primary
                Box(Modifier.size(7.dp).background(color, CircleShape))
                Spacer(Modifier.width(12.dp))
                Text(it.label, Modifier.weight(1f), fontSize = 14.sp)
                Text(if (completed) "${it.elapsed.inWholeMilliseconds} ms" else it.outcome.name,
                    fontSize = 13.sp, fontFamily = FontFamily.Monospace, color = color)
            }
        }
    }
}
