package dev.sal7one.still

import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Date

private const val readingsPerPage = 5
private enum class MugAction { Rename, Clear, Forget }

@Composable
internal fun MugHistoryView(
    mug: SavedMug,
    fahrenheit: Boolean,
    active: Boolean,
    back: () -> Unit,
    rename: (String) -> Unit,
    clearReadings: () -> Unit,
    forget: () -> Unit,
) {
    var dialog by rememberSaveable(mug.id) { mutableStateOf<MugAction?>(null) }
    var page by rememberSaveable(mug.id) { mutableIntStateOf(0) }
    val context = LocalContext.current
    val date = remember(context) { DateFormat.getMediumDateFormat(context) }
    val clock = remember(context) { DateFormat.getTimeFormat(context) }
    fun timestamp(time: Long) = Date(time).let { "${date.format(it)} · ${clock.format(it)}" }
    fun temperature(value: Int) = degrees(value, fahrenheit) + if (fahrenheit) "F" else "C"

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = back) {
            Icon(Glyph.Expand, null, Modifier.size(20.dp).rotate(90f))
            Text("My mugs")
        }
        TextButton(onClick = { dialog = MugAction.Rename }) { Text("Rename") }
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(mug.name, fontFamily = display, fontSize = 30.sp, lineHeight = 36.sp)
        Text(if (active) "Connected" else "Last connected ${timestamp(mug.lastConnected)}",
            fontSize = 14.sp, color = colors.onSurfaceVariant)
    }

    val readings = mug.readings
    val latest = readings.firstOrNull()
    if (latest == null) {
        Text(if (active) "New readings will appear here." else "Connect this mug to start a new history.",
            Modifier.fillMaxWidth().padding(vertical = 20.dp), color = colors.onSurfaceVariant)
    } else {
        Column(Modifier.fillMaxWidth().background(colors.surfaceContainer, RoundedCornerShape(24.dp))
            .padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Latest reading", color = colors.onSurfaceVariant, fontSize = 14.sp)
            Text(temperature(latest.current), fontFamily = display, color = colors.primary, fontSize = 38.sp)
            if (readings.size > 1) {
                val oldest = temperature(readings.last().current)
                TemperatureTrend(readings, "Drink temperature from $oldest to ${temperature(latest.current)}")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("Oldest", fontSize = 12.sp, color = colors.onSurfaceVariant)
                    Text("Latest", fontSize = 12.sp, color = colors.onSurfaceVariant)
                }
            }
        }
        val lastPage = readings.lastIndex / readingsPerPage
        val index = page.coerceAtMost(lastPage)
        Column(Modifier.fillMaxWidth()) {
            Text("Reading history", fontWeight = FontWeight.Bold)
            for (reading in readings.drop(index * readingsPerPage).take(readingsPerPage)) {
                val target = if (reading.target == 0) "Heat off" else "Target ${temperature(reading.target)}"
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(timestamp(reading.time), fontSize = 14.sp)
                        Text("$target  ·  ${reading.battery}% battery",
                            fontSize = 13.sp, color = colors.onSurfaceVariant)
                    }
                    Text(temperature(reading.current), fontWeight = FontWeight.Bold)
                }
                HorizontalDivider(color = colors.outlineVariant)
            }
            if (lastPage > 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { page = index - 1 }, enabled = index > 0) { Text("Newer") }
                    Text("${index + 1} / ${lastPage + 1}", color = colors.onSurfaceVariant)
                    TextButton(onClick = { page = index + 1 }, enabled = index < lastPage) { Text("Older") }
                }
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { dialog = MugAction.Clear }, enabled = readings.isNotEmpty()) {
            Text("Clear readings")
        }
        TextButton(onClick = { dialog = MugAction.Forget }) { Text("Forget mug", color = colors.error) }
    }
    dialog?.let { action ->
        var name by rememberSaveable(mug.name) { mutableStateOf(mug.name) }
        val dismiss = { dialog = null }
        val title = when (action) {
            MugAction.Rename -> "Rename mug"
            MugAction.Clear -> "Clear readings?"
            MugAction.Forget -> "Forget this mug?"
        }
        AlertDialog(
            onDismissRequest = dismiss,
            title = { Text(title, fontFamily = display) },
            text = {
                when (action) {
                    MugAction.Rename -> OutlinedTextField(
                        value = name, onValueChange = { if (it.length <= 24) name = it },
                        singleLine = true, label = { Text("Name on this phone") },
                        supportingText = { Text("${name.length} / 24") },
                    )
                    MugAction.Clear -> Text("Delete all readings for ${mug.name} from this phone? The mug will stay saved.")
                    MugAction.Forget -> Text(
                        (if (active) "Still will disconnect. " else "") +
                            "Remove ${mug.name} and its readings from this phone? Android will keep the Bluetooth pairing."
                    )
                }
            },
            dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } },
            confirmButton = {
                when (action) {
                    MugAction.Rename -> TextButton(enabled = name.isNotBlank(),
                        onClick = { dismiss(); rename(name.trim()) }) { Text("Save") }
                    MugAction.Clear -> TextButton(onClick = { dismiss(); page = 0; clearReadings() }) {
                        Text("Clear", color = colors.error)
                    }
                    MugAction.Forget -> TextButton(onClick = { dismiss(); forget() }) {
                        Text("Forget", color = colors.error)
                    }
                }
            },
        )
    }
}

/** Equally spaced observations, with at least a one-degree vertical range. */
@Composable
private fun TemperatureTrend(readings: List<MugReading>, summary: String) {
    val accent = colors.primary
    val surface = colors.surfaceContainer
    val data = remember(readings) { readings.asReversed().map { it.current } }
    val low = data.min()
    val high = data.max()
    val span = (high - low).coerceAtLeast(100)
    val center = (high + low) / 2f
    Canvas(Modifier.fillMaxWidth().height(64.dp).semantics { contentDescription = summary }) {
        val inset = 6.dp.toPx()
        val curve = Path()
        val step = (size.width - 2 * inset) / data.lastIndex
        var endpoint = Offset.Zero
        data.forEachIndexed { i, value ->
            val x = inset + i * step
            val y = size.height / 2f - (value - center) * (size.height - 2 * inset) / span
            if (i == 0) curve.moveTo(x, y) else curve.lineTo(x, y)
            endpoint = Offset(x, y)
        }
        val fill = Path().apply {
            addPath(curve)
            lineTo(endpoint.x, size.height)
            lineTo(inset, size.height)
            close()
        }
        drawPath(fill, Brush.verticalGradient(listOf(accent.copy(.25f), accent.copy(0f))))
        drawPath(curve, accent, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(surface, inset, endpoint)
        drawCircle(accent, 4.dp.toPx(), endpoint)
    }
}
