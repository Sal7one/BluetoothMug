package dev.sal7one.still

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import android.graphics.BitmapFactory
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.*

@Composable
internal fun Scene(dark: Boolean, porcelain: Boolean, led: Color, warm: Boolean, motion: Boolean) {
    var wide by remember { mutableStateOf(false) }
    val dawn by backdrop(if (wide) R.drawable.dawn_wide else R.drawable.dawn)
    val night by backdrop(if (wide) R.drawable.night_wide else R.drawable.night)
    val twilight = animateFloatAsState(if (dark) 1f else 0f, tween(if (motion) 760 else 0),
        label = "Twilight")
    val cup by produceState<ImageBitmap?>(null, porcelain) {
        value = withContext(Dispatchers.Default) { ceramic(porcelain).asImageBitmap() }
    }
    val cycle = if (motion) {
        rememberInfiniteTransition(label = "Breeze").animateFloat(
            0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing)), label = "Phase"
        )
    } else remember { mutableFloatStateOf(.32f) }

    val arrival = animateFloatAsState(if (cup == null) 0f else 1f, tween(if (motion) 680 else 0),
        label = "First pour")
    Canvas(Modifier.fillMaxSize().onSizeChanged {
        wide = it.width > it.height * 1.2f
    }) {
        val t = cycle.value * 2f * PI.toFloat()
        val w = size.width / 400
        val h = size.height / 500
        val room = when {
            size.height < 320.dp.toPx() -> .73f
            size.height < 440.dp.toPx() -> .91f
            else -> 1f
        }
        val unit = min(w * 1.34f, h * room)
        val blend = twilight.value
        if (blend < 1f) dawn?.let { landscape(it, 1f) }
        if (blend > 0f) night?.let { landscape(it, blend) }
        // Preserve header contrast across tree branches and the aurora.
        val shade = if (dark) Color(0xFF071328) else Color(0xFFFFF8EF)
        drawRect(Brush.verticalGradient(
            0f to shade.copy(alpha = if (wide) .87f else .57f),
            .19f to shade.copy(alpha = if (wide) .69f else .16f),
            .45f to shade.copy(alpha = 0f),
        ))
        if (dark) starlight(t)
        // The ripples track the water, while the birds keep their proportions.
        if (!dark) {
            translate(74f * w, 225f * h) {
                scale(min(w, h), min(w, h), Offset.Zero) {
                    bird(3f + sin(t) * 12, -8f + cos(t * 2) * 3, 1f, sin(t * 6))
                    bird(-18f + sin(t) * 10, 1f + cos(t * 2) * 2, .68f, cos(t * 5))
                    bird(20f + sin(t) * 13, 8f + cos(t * 2) * 2, .52f, cos(t * 7))
                }
            }
        }
        scale(w, h, Offset.Zero) {
            repeat(14) {
                val x = 318 + 14 * sin(it * 16f + t)
                val y = 351 + it * 4f
                drawLine(Color.White.copy(alpha = .18f + sin(t * 4 + it) * .17f),
                    Offset(x, y), Offset(x + 9, y), .95f)
            }
        }
        if (cup == null) return@Canvas
        translate((w - unit) * 200, (h - unit) * 450 + (1 - arrival.value) * 62 * unit) {
            scale(unit, unit, Offset.Zero) {
                cup?.let { drawImage(it, dstSize = IntSize(400, 500), alpha = arrival.value) }
                if (warm && arrival.value > .7f) steam(t)
                val center = Offset(189f, 425f)
                val pulse = arrival.value * (.80f + .16f * sin(t * 4))
                drawCircle(Brush.radialGradient(listOf(led.copy(.65f * pulse), led.copy(0f)),
                    center, 14f), 14f, center)
                drawCircle(led, 3.5f, center)
                drawCircle(Color.White.copy(.86f * pulse), 2.1f, center)
            }
        }
    }
}

@Composable
private fun backdrop(resource: Int): State<ImageBitmap?> {
    val resources = LocalResources.current
    return produceState<ImageBitmap?>(null, resource) {
        value = withContext(Dispatchers.Default) {
            BitmapFactory.decodeResource(resources, resource).asImageBitmap()
        }
    }
}

/** Fit a portrait or panoramic painting to the pane. Anchor the ledge at 84% height. */
private fun DrawScope.landscape(image: ImageBitmap, opacity: Float) {
    val scale = max(size.width / image.width, size.height / image.height)
    val width = (image.width * scale).roundToInt()
    val height = (image.height * scale).roundToInt()
    drawImage(image, dstSize = IntSize(width, height),
        dstOffset = IntOffset(((size.width - width) / 2).roundToInt(), ((size.height - height) * .84f).roundToInt()),
        alpha = opacity)
}

private fun DrawScope.starlight(phase: Float) {
    // Only twinkle at the edges, away from the temperature.
    repeat(22) { i ->
        val edge = .02f + .26f * abs(sin(i * 7.2f))
        val x = size.width * (if (i % 2 == 0) edge else 1 - edge)
        val y = size.height * (.04f + .30f * abs(cos(i * 3.7f)))
        val strength = (.5f + .5f * sin(phase * 3 + i * 4f)).pow(4)
        drawCircle(Color.White.copy(.72f * strength), .85.dp.toPx(), Offset(x, y))
        drawCircle(Color(0xff9cf7ee).copy(.1f * strength), 3.dp.toPx(), Offset(x, y))
    }
}

private fun DrawScope.bird(x: Float, y: Float, s: Float, flap: Float) {
    val wing = (3 + flap * 2) * s
    drawPath(Path().apply {
        moveTo(x - 8*s, y - wing)
        quadraticTo(x - 3*s, y - wing, x, y)
        quadraticTo(x + 2*s, y - wing, x + 7*s, y - wing - s)
        quadraticTo(x + 2*s, y - wing + s, x, y + 1.6f*s)
        quadraticTo(x - 4*s, y - wing + s, x - 8*s, y - wing)
    }, Color(0xCC363041))
}

private fun DrawScope.steam(phase: Float) {
    repeat(3) { i ->
        val x = 160f + i * 26
        val height = if (i == 1) 80f else 60f
        val curl = Path()
        repeat(35) { step ->
            val v = step / 34f
            val dx = (3 + 7 * v) * sin(phase * 3 + i - v * 7) + v * 9 * cos(phase * 2)
            if (step == 0) curl.moveTo(x + dx, 290f) else curl.lineTo(x + dx, 290 - v * height)
        }
        for (width in listOf(14f, 9f, 5f, 2.5f)) {
            drawPath(curl, Brush.verticalGradient(
                0f to Color.White.copy(0f), .6f to Color.White.copy(.14f),
                .9f to Color.White.copy(.10f), 1f to Color.White.copy(0f),
                startY = 290 - height, endY = 290f
            ), style = Stroke(width, join = StrokeJoin.Round))
        }
    }
}
