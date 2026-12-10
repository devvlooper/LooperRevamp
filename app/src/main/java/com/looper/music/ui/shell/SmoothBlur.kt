package com.looper.music.ui.shell

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Blurs [rgba] ([width] x [height], opaque RGBA8888) by [sigma] pixels with mirrored edges
 * and returns it enlarged to [outWidth] x [outHeight].
 *
 * Three box-blur passes approximate a Gaussian blur of [sigma], computed in floats and
 * finished with triangular 8-bit dithering so dark gradients never band.
 * Call off the main thread (`Dispatchers.Default`).
 */
fun smoothBlur(
    rgba: ByteArray,
    width: Int,
    height: Int,
    sigma: Float,
    outWidth: Int,
    outHeight: Int,
): ByteArray {
    if (width <= 0 || height <= 0 || outWidth <= 0 || outHeight <= 0) {
        return ByteArray(0)
    }
    val pixels = width * height
    if (rgba.size < pixels * 4) return ByteArray(outWidth * outHeight * 4)

    val channels = Array(3) { FloatArray(pixels) }
    for (i in 0 until pixels) {
        val base = i * 4
        channels[0][i] = (rgba[base].toInt() and 0xFF).toFloat()
        channels[1][i] = (rgba[base + 1].toInt() and 0xFF).toFloat()
        channels[2][i] = (rgba[base + 2].toInt() and 0xFF).toFloat()
    }

    // Three box passes are visually a Gaussian of this sigma.
    val radius = max(1, ((sqrt(4f * sigma * sigma + 1f) - 1f) / 2f).roundToInt())
    for (channel in channels) {
        for (pass in 0 until 3) {
            for (y in 0 until height) {
                boxLine(channel, y * width, 1, width, radius)
            }
            for (x in 0 until width) {
                boxLine(channel, x, width, height, radius)
            }
        }
    }

    val out = ByteArray(outWidth * outHeight * 4)
    var seed = 0x2545F491L
    fun noise(): Float {
        seed = seed xor ((seed shl 13) and 0xFFFFFFFFL)
        seed = seed xor (seed ushr 17)
        seed = seed xor ((seed shl 5) and 0xFFFFFFFFL)
        return (seed and 0xFFFFL).toFloat() / 65535f
    }

    var o = 0
    val maxY = (height - 1).toFloat()
    val maxX = (width - 1).toFloat()
    for (oy in 0 until outHeight) {
        val fy = ((oy + 0.5f) * height / outHeight - 0.5f).coerceIn(0f, maxY)
        val y0 = floor(fy).toInt()
        val y1 = min(y0 + 1, height - 1)
        val ty = fy - y0
        val oneMinusTy = 1f - ty
        for (ox in 0 until outWidth) {
            val fx = ((ox + 0.5f) * width / outWidth - 0.5f).coerceIn(0f, maxX)
            val x0 = floor(fx).toInt()
            val x1 = min(x0 + 1, width - 1)
            val tx = fx - x0
            val oneMinusTx = 1f - tx
            for (c in 0 until 3) {
                val p = channels[c]
                val top = p[y0 * width + x0] * oneMinusTx + p[y0 * width + x1] * tx
                val bottom = p[y1 * width + x0] * oneMinusTx + p[y1 * width + x1] * tx
                // Triangular dither, one 8-bit step either way.
                val v = top * oneMinusTy + bottom * ty + noise() - noise()
                out[o++] = v.roundToInt().coerceIn(0, 255).toByte()
            }
            out[o++] = 255.toByte()
        }
    }
    return out
}

/** One box-filter pass over [count] values, [stride] apart from [start]. */
private fun boxLine(
    data: FloatArray,
    start: Int,
    stride: Int,
    count: Int,
    radius: Int,
) {
    if (count <= 0) return
    val line = FloatArray(count)
    for (i in 0 until count) {
        line[i] = data[start + i * stride]
    }
    val period = 2 * count
    fun at(idx: Int): Float {
        var m = idx % period
        if (m < 0) m += period
        return line[if (m < count) m else period - 1 - m]
    }

    var sum = 0f
    for (i in -radius..radius) {
        sum += at(i)
    }
    val size = (2 * radius + 1).toFloat()
    for (i in 0 until count) {
        data[start + i * stride] = sum / size
        sum += at(i + radius + 1) - at(i - radius)
    }
}
