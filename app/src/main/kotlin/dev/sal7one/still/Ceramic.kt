package dev.sal7one.still

import android.graphics.*
import androidx.core.graphics.withSave

internal fun ceramic(white: Boolean) = illustration {
    // Contact shadow on the wood, with a long penumbra away from the sun.
    withSave {
        translate(174f, 451f)
        scale(1f, .17f)
        halo(-22f, 0f, 161f, 0x0A0814, 180)
        halo(14f, 0f, 96f, 0x09081B, 255)
    }
    drawOval(125f, 437f, 252f, 462f, ink(0x100D19, 160))

    fun finish(light: Int, dark: Int) = if (white) light else dark
    val lit = finish(0xFFE3BF, 0x966959)
    val edge = finish(0xFFFBEE, 0x6B6969)
    val shade = finish(0xADA4A4, 0x121421)
    val handle = Path().apply {
        moveTo(247f, 312f)
        cubicTo(324f, 284f, 329f, 396f, 241f, 405f)
    }
    fun handleStroke(width: Float, dy: Float, paint: Paint) {
        withSave {
            translate(0f, dy)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
            drawPath(handle, paint)
        }
    }
    handleStroke(19f, 3f, gradient(248f, 320f, 306f, 348f, finish(0x655765, 0x090914), shade, lit))
    handleStroke(17f, 0f, gradient(250f, 326f, 310f, 342f, shade, edge, lit))
    handleStroke(11f, -1f, gradient(256f, 313f, 293f, 404f, edge, lit, shade))
    drawOval(126f, 432f, 252f, 460f, ink(finish(0x796962, 0x0B0A0C)))
    val body = Path().apply {
        moveTo(114f, 285f)
        lineTo(120f, 426f)
        cubicTo(121f, 449f, 136f, 457f, 189f, 457f)
        cubicTo(242f, 457f, 257f, 449f, 258f, 426f)
        lineTo(264f, 285f)
        close()
    }
    val shades = if (white) intArrayOf(0xD2B5A8, 0xA7A0A6, 0xC7C1C2, 0xE7DEDA,
        0xFFF1DB, 0xFFE3BB, 0xFFD3A3)
    else intArrayOf(0x57505B, 0x2F3039, 0x21232C, 0x17171F, 0x161418, 0x292020, 0x765044)
    drawPath(body, gradient(114f, 348f, 264f, 348f, *shades))
    withSave {
        clipPath(body)
        drawRect(110f, 285f, 268f, 458f, ink(0).apply {
            shader = LinearGradient(0f, 285f, 0f, 458f,
                intArrayOf(0x30FFFFFF, 0, 0x10070721, 0x580E081D, 0x8A23100B.toInt()),
                floatArrayOf(0f,.15f,.75f,.95f,1f), Shader.TileMode.CLAMP)
        })
        halo(260f, 300f, 82f, 0xFFD0A3, 56)
    }
    drawOval(114f, 268f, 264f, 303f, gradient(114f, 280f, 263f, 282f, edge, lit, 0xFFF2D7))
    drawOval(118f, 270f, 260f, 300f, gradient(118f, 273f, 260f, 291f, shade, finish(0x67555A, 0x17151C), shade))
    withSave {
        clipPath(Path().apply { addOval(118f, 270f, 260f, 300f, Path.Direction.CW) })
        drawOval(117f, 278f, 261f, 308f, gradient(130f, 281f, 246f, 295f, 0x71391F, 0x32150C, 0xCB7740))
        drawOval(120f, 280f, 258f, 309f, gradient(143f, 305f, 228f, 274f, 0x180D10, 0x3F1B0D, 0x784632))
        drawOval(202f, 283f, 246f, 285f, ink(0xFFCA8D, 125))
    }
    drawArc(114f, 268f, 264f, 303f, 180f, 180f, false, ink(0xFFF0D8, 205).apply {
        style = Paint.Style.STROKE
        strokeWidth = .9f
    })
}
