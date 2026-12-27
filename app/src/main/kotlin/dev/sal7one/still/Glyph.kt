package dev.sal7one.still

import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.*
import androidx.compose.ui.unit.dp

/** Small stroke icons on a common 24-unit grid. */
internal object Glyph {
    private fun line(name: String, path: String): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            addPath(
                pathData = PathParser().parsePathString(path).toNodes(),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }.build()

    val Bluetooth = line("Bluetooth", "M5 6l13 11 -6 5V2l6 5L5 18")
    val Expand = line("Expand", "M6 9l6 6 6 -6")
    val DarkMode = line("Moon", "M21 14 A9.3 9.3 0 0 1 10 3 A8.8 8.8 0 1 0 21 14Z")
    val LightMode = line("Sun", "M17 12a5 5 0 1 1 -10 0a5 5 0 1 1 10 0 M12 2v2 M12 20v2 M2 12h2 M20 12h2 M5 5l1.4 1.4 M17.6 17.6L19 19 M5 19l1.4 -1.4 M17.6 6.4L19 5")
    val LocalFireDepartment = line("Flame", "M13 2 C13 7 20 10 20 15 A8 7 0 0 1 4 15 Q4 11 8 8 L9 12 Q13 8 13 2 Z M9 21 Q7 18 12 14 Q17 18 15 21")
    val CheckCircle = line("Ready", "M21 12a9 9 0 1 1 -18 0a9 9 0 1 1 18 0 M8 12l3 3 5 -6")
    val Air = line("Wind", "M3 8h9a3 3 0 1 0 -3 -3 M2 12h17a2.5 2.5 0 1 0 -2 -4 M4 16h9a3 3 0 1 1 -3 3")
    val PowerSettingsNew = line("Power", "M12 2v10 M6.5 5.5a9 9 0 1 0 11 0")
    val LocalCafe = line("Latte", "M5 5h13l-2 16h-9Z M6 10h11 M7 16h9 M4 5q1 -3 5 -2q3 -3 6 0q3 -1 4 2")
    val Coffee = line("Coffee", "M3 8h14v4q0 6 -7 6t-7 -6Z M17 8h2a3 3 0 0 1 0 6h-2 M3 21h15 M7 5q-1 -1 0 -3 M12 5q-1 -1 0 -3")
    val Eco = line("Tea", "M20 3 C14 6 2 4 4 15 C6 24 23 21 20 3Z M3 22Q7 16 15 10")
    val MonitorHeart = line("Pulse", "M2 13h5l3 -9 4 16 3 -10 2 3h3")
    val Add = line("Plus", "M4 12h16 M12 4v16")
    val Remove = line("Minus", "M4 12h16")
    val Check = line("Check", "M5 12l5 5 9 -10")
}
