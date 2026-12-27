package dev.sal7one.still

import android.graphics.*
import androidx.core.graphics.createBitmap
import kotlin.random.Random

/** Paint the static layers once, in a 400 × 500 coordinate system. */
internal fun illustration(draw: Canvas.() -> Unit): Bitmap {
    val bitmap = createBitmap(1000, 1250)
    Canvas(bitmap).apply { scale(2.5f, 2.5f); draw() }
    // Fine paper grain. Keep alpha untouched for the separate mug layer.
    val row = IntArray(bitmap.width)
    val random = Random(1996)
    for (y in 0 until bitmap.height) {
        bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
        for (x in row.indices) {
            val c = row[x]
            if (c ushr 24 != 255) continue
            val n = random.nextInt(-5, 6)
            row[x] = Color.rgb(
                (Color.red(c) + n).coerceIn(0, 255),
                (Color.green(c) + n).coerceIn(0, 255),
                (Color.blue(c) + n).coerceIn(0, 255),
            )
        }
        bitmap.setPixels(row, 0, row.size, 0, y, row.size, 1)
    }
    return bitmap
}

internal fun ink(rgb: Int, opacity: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    color = rgb or (opacity shl 24)
}
internal fun gradient(x: Float, y: Float, endX: Float, endY: Float, vararg colors: Int) =
    ink(0).apply {
        shader = LinearGradient(x, y, endX, endY, colors.map { it or Color.BLACK }.toIntArray(),
            null, Shader.TileMode.CLAMP)
    }

internal fun Canvas.halo(x: Float, y: Float, radius: Float, rgb: Int, alpha: Int) {
    drawCircle(x, y, radius, ink(0).apply {
        shader = RadialGradient(x, y, radius, rgb or (alpha shl 24), rgb, Shader.TileMode.CLAMP)
    })
}
