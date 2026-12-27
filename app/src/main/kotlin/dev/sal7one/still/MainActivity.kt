package dev.sal7one.still

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sal7one.mug.DrinkState
import dev.sal7one.mug.Liquid
import dev.sal7one.mug.Temperature
import java.util.Locale
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    private val model by viewModels<StillModel>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Still(model) }
    }
}

private val sans = FontFamily(Font(R.font.dmsans))
internal val display = FontFamily(Font(R.font.lora))
private val dawn = lightColorScheme(
    onPrimary = Color.White,
    surface = Color(0xFFFFFAF4), onSurface = Color(0xFF192535),
    onSurfaceVariant = Color(0xFF58606B), primary = Color(0xFFB94320),
    primaryContainer = Color(0xFFFFD8B4), outlineVariant = Color(0xFFE7DFD6),
    surfaceContainer = Color(0xFFF1EBE3)
)
private val dusk = darkColorScheme(
    onPrimary = Color(0xFF121D30),
    surface = Color(0xFF121D30), onSurface = Color(0xFFFFF7ED),
    onSurfaceVariant = Color(0xFFBBC6D9), primary = Color(0xFFFFB47D),
    primaryContainer = Color(0xFF73361F), outlineVariant = Color(0xFF344057),
    surfaceContainer = Color(0xFF202E45)
)
internal val colors: ColorScheme @Composable get() = MaterialTheme.colorScheme

internal fun degrees(value: Int, fahrenheit: Boolean, whole: Boolean = false): String {
    val n = (Temperature.display(value, fahrenheit) * 10).roundToInt() / 10.0
    return if (whole || n == n.roundToInt().toDouble()) "${n.roundToInt()}°"
        else String.format(Locale.getDefault(), "%.1f°", n)
}

internal enum class Sheet { Mug, Pipeline, Devices }

@Composable
private fun Still(model: StillModel) {
    var dark by rememberSaveable { mutableStateOf(false) }
    var white by rememberSaveable { mutableStateOf(false) }
    var fahrenheit by rememberSaveable { mutableStateOf(false) }
    var motion by rememberSaveable { mutableStateOf(true) }
    var sheet by rememberSaveable { mutableStateOf<Sheet?>(null) }
    val view = LocalView.current
    val window = requireNotNull(LocalActivity.current).window
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }
    }
    val scope = rememberCoroutineScope()
    val session = model.drink
    val reading by key(session) { session.state.collectAsStateWithLifecycle() }
    val drink = reading.copy(deviceName = model.activeName ?: reading.deviceName)
    LifecycleStartEffect(session) {
        val job = scope.launch { session.observe() }
        onStopOrDispose { job.cancel() }
    }
    MaterialTheme(colorScheme = if (dark) dusk else dawn) {
        CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
            ProvideTextStyle(TextStyle(fontFamily = sans, fontSize = 16.sp)) {
                AdaptiveMug(
                    scene = { height ->
                        val light by animateColorAsState(Color(0xFF000000 or drink.led.toLong()), label = "LED")
                        Scene(dark, white, light, drink.current > 4000 && drink.liquid != Liquid.Empty, motion)
                        Readout(drink, fahrenheit, dark, height,
                            { dark = !dark }, { sheet = Sheet.Mug }, { sheet = Sheet.Devices })
                    },
                    controls = { expanded ->
                        key(session) {
                            if (expanded) SessionHeader(drink) { sheet = Sheet.Devices }
                            Controls(drink, session::changeTarget, session::dismissError, fahrenheit, { fahrenheit = it }, { sheet = it })
                            if (expanded) TrafficCard(session.queue) { sheet = Sheet.Pipeline }
                        }
                    },
                )
                if (sheet == Sheet.Devices) {
                    DevicePicker(model, fahrenheit, close = { model.closePicker(); sheet = null })
                } else {
                    Details(sheet, { sheet = null }, drink, session, white, { white = it }, motion, { motion = it })
                }
                if (model.lost) {
                    AlertDialog(onDismissRequest = model::acknowledgeLoss,
                        title = { Text("Connection lost") },
                        text = { Text("Still switched back to the demo mug. Changes here won’t affect your drink.") },
                        confirmButton = {
                            TextButton(onClick = { model.acknowledgeLoss(); sheet = Sheet.Devices }) { Text("Reconnect") }
                        },
                        dismissButton = { TextButton(onClick = model::acknowledgeLoss) { Text("Stay in demo") } })
                }
            }
        }
    }
}

@Composable
private fun Readout(
    model: DrinkState, fahrenheit: Boolean, dark: Boolean, height: Dp,
    toggleNight: () -> Unit, customize: () -> Unit, devices: () -> Unit
) {
    val compact = height < 465.dp
    val readingSize = with(LocalDensity.current) {
        ((height - 220.dp) * .32f).coerceIn(44.dp, 88.dp).toSp()
    }
    val status = when {
        model.syncing && !model.demo -> "Updating…"
        model.liquid == Liquid.Empty -> "Empty"
        model.liquid == Liquid.Filling -> "Filling"
        !model.heating -> "Heat off"
        model.liquid == Liquid.Ready -> "Ready"
        model.liquid == Liquid.Cooling -> "Cooling"
        model.liquid == Liquid.Heating -> "Heating"
        model.liquid == Liquid.Cold -> "Cold"
        model.liquid == Liquid.Standby -> "Standby"
        model.current < model.target -> "Heating"
        model.current > model.target -> "Cooling"
        else -> "Ready"
    }
    Column(Modifier.fillMaxSize().statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = if (compact) 14.dp else 20.dp).height(if (compact) 48.dp else 56.dp),
            verticalAlignment = Alignment.CenterVertically) {
            DeviceLabel(model.deviceName, devices, Modifier.weight(1f))
            val charge = model.battery
            Text(charge?.let { "${it.percent}%" } ?: "…", fontSize = 14.sp)
            Spacer(Modifier.width(5.dp))
            Battery(charge?.percent ?: 0)
            Spacer(Modifier.width(12.dp))
            IconButton(onClick = toggleNight, Modifier.background(colors.surface.copy(.5f), CircleShape)) {
                Icon(if (dark) Glyph.LightMode else Glyph.DarkMode,
                    if (dark) "Day mode" else "Night mode", Modifier.size(23.dp))
            }
        }
        Spacer(Modifier.height(((height - 390.dp) * .09f).coerceAtLeast(0.dp)))
        AnimatedContent(degrees(model.current, fahrenheit, whole = model.current != model.target),
            transitionSpec = { (slideInVertically { it / 4 } + fadeIn()) togetherWith (slideOutVertically { -it / 4 } + fadeOut()) }, label = "Reading") {
            Text(it, fontFamily = display, fontSize = readingSize,
                letterSpacing = (-1.5).sp, maxLines = 1)
        }
        AnimatedContent(status, label = "Heat status") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(when (it) {
                    "Heating" -> Glyph.LocalFireDepartment
                    "Ready" -> Glyph.CheckCircle
                    "Cooling" -> Glyph.Air
                    else -> Glyph.PowerSettingsNew
                }, null, Modifier.size(19.dp), tint = if (dark) colors.primary else Color(0xFFA3391B))
                Text(it, fontWeight = FontWeight.Medium)
            }
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.padding(bottom = height * .08f).fillMaxWidth(.53f).height(height * .38f)
            .clip(CircleShape).clickable(onClickLabel = "Customize mug", onClick = customize))
    }
}

@Composable
private fun Battery(percent: Int) {
    val tint = colors.onSurface
    Canvas(Modifier.size(24.dp, 12.dp)) {
        val w = size.width * .89f
        val r = androidx.compose.ui.geometry.CornerRadius(3.dp.toPx())
        drawRoundRect(tint, size = size.copy(width = w), cornerRadius = r,
            style = androidx.compose.ui.graphics.drawscope.Stroke(1.2.dp.toPx()))
        drawRoundRect(tint, androidx.compose.ui.geometry.Offset(2.dp.toPx(), 2.dp.toPx()),
            size.copy(width = (w - 4.dp.toPx()) * percent / 100, height = size.height - 4.dp.toPx()),
            androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()))
        drawCircle(tint, 1.3.dp.toPx(), center.copy(x = size.width))
    }
}
