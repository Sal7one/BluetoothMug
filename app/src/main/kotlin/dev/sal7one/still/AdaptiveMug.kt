package dev.sal7one.still

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.layout.FoldingFeature
import androidx.window.layout.WindowInfoTracker
import dev.sal7one.mug.DrinkState
import dev.sal7one.pipeline.Snapshot
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map

/** Physical hinge coordinates are relative to the window, not the inset content. */
@Composable
private fun fold(): FoldingFeature? {
    val activity = requireNotNull(LocalActivity.current)
    val features = remember(activity) {
        WindowInfoTracker.getOrCreate(activity).windowLayoutInfo(activity).map { info ->
            info.displayFeatures.filterIsInstance<FoldingFeature>().firstOrNull {
                it.isSeparating || it.state == FoldingFeature.State.HALF_OPENED
            }
        }
    }
    return features.collectAsStateWithLifecycle(null).value
}

@Composable
internal fun AdaptiveMug(scene: @Composable (Dp) -> Unit, controls: @Composable (Boolean) -> Unit) {
    val fold = fold()
    val density = LocalDensity.current
    BoxWithConstraints(Modifier.fillMaxSize().background(colors.surface)) {
        // Layout and hinge updates arrive independently during rotation. Discard stale
        // bounds until the reported hinge is inside the new window.
        val hinge = fold?.bounds
        val horizontal = fold?.orientation == FoldingFeature.Orientation.HORIZONTAL
        val extent = if (horizontal) constraints.maxHeight else constraints.maxWidth
        val gap = hinge?.let {
            if (horizontal) it.top..it.bottom else it.left..it.right
        }?.takeIf { !it.isEmpty() && it.first > 0 && it.last < extent }
        val tabletop = gap != null && horizontal
        val split = !tabletop && (gap != null || maxWidth >= 680.dp ||
            (maxWidth >= 640.dp && maxHeight < 480.dp))
        val first = when {
            gap != null -> with(density) { gap.first.toDp() }
            split -> maxWidth / 2
            else -> (maxHeight - 338.dp).coerceIn(396.dp, 720.dp).coerceAtMost(maxWidth * 1.62f)
        }
        val second = if (gap == null) first else with(density) { gap.last.toDp() }
        if (split || tabletop) {
            val height = if (tabletop) first else maxHeight
            val sceneSize = if (split) Modifier.width(first).fillMaxHeight() else Modifier.fillMaxWidth().height(first)
            Box(sceneSize.align(AbsoluteAlignment.TopLeft).clipToBounds()) { scene(height) }
            val paneHeight = if (split) maxHeight else maxHeight - second
            val paneWidth = if (split) maxWidth - second else maxWidth
            // The controls touch only the outside edges of the window.
            val edges = if (tabletop) WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                else WindowInsetsSides.Vertical + WindowInsetsSides.Right
            Box(Modifier.align(AbsoluteAlignment.BottomRight).size(paneWidth, paneHeight)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(edges)), contentAlignment = Alignment.Center) {
                Column(Modifier.widthIn(max = 540.dp).verticalScroll(rememberScrollState())
                    .padding(horizontal = if (paneWidth >= 420.dp) 16.dp else 0.dp)) {
                    controls(paneHeight >= 600.dp)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy((-24).dp)) {
                Box(Modifier.fillMaxWidth().height(first).clipToBounds()) { scene(first) }
                Box(Modifier.fillMaxWidth().navigationBarsPadding()
                    .background(colors.surface, RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)),
                    contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.widthIn(max = 540.dp)) { controls(false) }
                }
            }
        }
    }
}

@Composable
internal fun SessionHeader(drink: DrinkState, devices: () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).clickable(onClick = devices).padding(24.dp)) {
        Text("Your drink", fontFamily = display, fontSize = 36.sp)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Glyph.Bluetooth, null, Modifier.size(18.dp), tint = colors.primary)
            Spacer(Modifier.width(4.dp))
            val name = drink.deviceName ?: "Demo mug"
            val status = if (drink.battery?.charging == true) "Charging" else if (drink.demo) "Connect a mug" else "Connected"
            Text("$name  ·  $status", color = colors.onSurfaceVariant, fontSize = 14.sp)
        }
    }
}

@Composable
internal fun TrafficCard(activity: StateFlow<Snapshot>, open: () -> Unit) {
    val queue by activity.collectAsStateWithLifecycle()
    val accent = colors.primary
    val subtle = colors.onSurfaceVariant
    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth()
        .clip(RoundedCornerShape(24.dp)).background(colors.surfaceContainer)
        .clickable(onClickLabel = "View pipeline", onClick = open).padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Recent activity", Modifier.weight(1f), fontWeight = FontWeight.Bold)
            Text("${queue.waiting} waiting", color = subtle, fontSize = 14.sp)
        }
        Spacer(Modifier.height(16.dp))
        Canvas(Modifier.fillMaxWidth().height(44.dp)) {
            val step = size.width / 20
            repeat(20) { i ->
                val event = queue.recent.getOrNull(i)
                val x = size.width - (i + .5f) * step
                val height = (event?.elapsed?.inWholeMilliseconds ?: 0L).coerceIn(0, 500) / 500f
                val end = size.height - step / 4
                drawLine(if (event == null) subtle.copy(.25f) else accent, Offset(x, end),
                    Offset(x, end - (end - step / 4) * height - 1), step * .44f, StrokeCap.Round)
            }
        }
        Spacer(Modifier.height(12.dp))
        val latest = queue.recent.firstOrNull()
        Text(queue.active ?: latest?.let { "${it.label}  ·  ${it.elapsed.inWholeMilliseconds} ms" } ?: "Idle",
            fontSize = 14.sp, color = subtle)
    }
}
