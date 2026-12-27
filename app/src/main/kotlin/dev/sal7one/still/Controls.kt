package dev.sal7one.still

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import dev.sal7one.mug.DrinkState
import dev.sal7one.mug.Temperature
import kotlin.math.*

@Composable
internal fun Controls(
    model: DrinkState, changeTarget: (Int) -> Unit, dismissError: () -> Unit,
    fahrenheit: Boolean, unit: (Boolean) -> Unit, open: (Sheet) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Target temperature", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                letterSpacing = (-.2).sp, modifier = Modifier.weight(1f))
            Row(Modifier.background(colors.surfaceContainer, CircleShape)) {
                for (f in listOf(false, true)) {
                    val active = f == fahrenheit
                    Box(Modifier.size(48.dp, 48.dp).clip(CircleShape)
                        .background(if (active) colors.onSurface else Color.Transparent)
                        .semantics { selected = active }.clickable { unit(f) },
                        contentAlignment = Alignment.Center) {
                        Text(if (f) "°F" else "°C", color = if (active) colors.surface else colors.onSurface,
                            fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    }
                }
            }
        }
        Row(Modifier.padding(horizontal = 32.dp).fillMaxWidth().height(72.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Step(false, model.target, changeTarget)
            AnimatedContent(model.target, transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                (slideInVertically { it * direction / 2 } + fadeIn()) togetherWith
                    (slideOutVertically { -it * direction / 2 } + fadeOut())
            }, label = "Set point") {
                Text(degrees(it, fahrenheit), color = colors.primary, fontWeight = FontWeight.Bold,
                    fontSize = 36.sp, letterSpacing = (-.6).sp)
            }
            Step(true, model.target, changeTarget)
        }
        Ruler(model.target, fahrenheit, changeTarget)
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Preset("Latte", Glyph.LocalCafe, 5300, model, changeTarget)
            Preset("Coffee", Glyph.Coffee, 5700, model, changeTarget)
            Preset("Tea", Glyph.Eco, 6100, model, changeTarget)
        }
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = colors.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp, horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Tool(if (model.canLight) "Mug light" else "Style", { open(Sheet.Mug) }) {
                Box(Modifier.size(17.dp).background(Color(0xFF000000 or model.led.toLong()), CircleShape)
                    .border(1.dp, colors.onSurface.copy(.12f), CircleShape))
            }
            Tool(if (model.heating) "Heat on" else "Heat off", { changeTarget(if (model.heating) 0 else model.target) }) {
                Icon(Glyph.PowerSettingsNew, null, Modifier.size(20.dp),
                    tint = if (model.heating) colors.primary else colors.onSurfaceVariant)
            }
            Tool("Pipeline", { open(Sheet.Pipeline) }) {
                Icon(Glyph.MonitorHeart, null, Modifier.size(20.dp))
            }
        }
        model.error?.let { TextButton(onClick = dismissError) { Text("$it · Dismiss", color = colors.error) } }
    }
}

@Composable
private fun RowScope.Tool(name: String, action: () -> Unit, icon: @Composable () -> Unit) {
    Row(Modifier.weight(1f).heightIn(min = 48.dp).clip(CircleShape).clickable(onClick = action),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        icon()
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun RowScope.Preset(name: String, icon: ImageVector, target: Int, model: DrinkState, changeTarget: (Int) -> Unit) {
    val active = model.heating && model.target == target
    val background by animateColorAsState(if (active) colors.onSurface else colors.surface, label = name)
    val foreground by animateColorAsState(if (active) colors.surface else colors.onSurface, label = name)
    Row(Modifier.weight(1f).heightIn(min = 50.dp).clip(CircleShape).background(background)
        .border(1.dp, if (active) Color.Transparent else colors.outlineVariant, CircleShape)
        .semantics { selected = active }.clickable { changeTarget(target) },
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(20.dp), tint = foreground)
        Text(name, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = foreground)
    }
}

@Composable
private fun Step(up: Boolean, target: Int, changeTarget: (Int) -> Unit) {
    val next = target + if (up) 50 else -50
    IconButton(onClick = { changeTarget(next) }, enabled = next in Temperature.range,
        modifier = Modifier.size(48.dp).background(colors.surfaceContainer, CircleShape)) {
        Icon(if (up) Glyph.Add else Glyph.Remove,
            if (up) "Increase target" else "Decrease target")
    }
}

@Composable
private fun Ruler(value: Int, fahrenheit: Boolean, update: (Int) -> Unit) {
    val latest by rememberUpdatedState(value)
    val onSelect by rememberUpdatedState(update)
    val haptic = LocalHapticFeedback.current
    val tint = colors.onSurface
    val highlight = colors.primary
    val animated by animateFloatAsState(value / 50f, spring(stiffness = 620f), label = "Scale")
    fun select(v: Int) {
        val next = v.coerceIn(Temperature.range)
        if (latest != next) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onSelect(next)
        }
    }
    Canvas(Modifier.fillMaxWidth().height(54.dp)
        .semantics {
            fun display(c: Int) = Temperature.display(c, fahrenheit).toFloat()
            contentDescription = if (fahrenheit) "Target in Fahrenheit" else "Target in Celsius"
            stateDescription = degrees(value, fahrenheit)
            val range = Temperature.range
            progressBarRangeInfo = ProgressBarRangeInfo(display(value), display(range.first)..display(range.last), 26)
            setProgress {
                val celsius = if (fahrenheit) (it - 32) / 1.8f else it
                select((celsius * 2).roundToInt() * 50)
                true
            }
        }
        .pointerInput(Unit) {
            detectTapGestures { select(latest + ((it.x - size.width / 2) / 26.dp.toPx()).roundToInt() * 50) }
        }
        .pointerInput(Unit) {
            var original = 0
            var distance = 0f
            detectHorizontalDragGestures(onDragStart = { original = latest; distance = 0f }) { change, dx ->
                change.consume()
                distance += dx
                select(original - (distance / 26.dp.toPx()).roundToInt() * 50)
            }
        }) {
        val space = 13.dp.toPx()
        for (i in 196..250) {
            val x = center.x + (i - 2 * animated) * space
            val height = when (i % 4) { 0 -> 29; 2 -> 21; else -> 13 }.dp.toPx()
            val alpha = (1 - abs(x - center.x) / center.x).coerceIn(0f, 1f)
            drawLine(tint.copy(alpha * if (i % 4 == 0) .65f else .34f),
                Offset(x, center.y - height / 2), Offset(x, center.y + height / 2),
                1.8.dp.toPx(), StrokeCap.Round)
        }
        drawLine(highlight, Offset(center.x, 6.dp.toPx()), Offset(center.x, size.height - 6.dp.toPx()),
            3.dp.toPx(), StrokeCap.Round)
    }
}
