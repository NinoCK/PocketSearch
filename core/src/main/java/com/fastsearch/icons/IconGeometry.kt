package com.fastsearch.icons

import kotlin.math.max

// Where an icon's artwork goes in a square icon; ported from PocketLauncher's core (IconStyle.kt) with the glyph maths.

/**
 * The box of [pixels] (ARGB, [width] × [height], row by row) whose alpha is above [threshold]: left, top, right and
 * bottom, right and bottom exclusive. Null when nothing is that opaque.
 */
fun opaqueBounds(pixels: IntArray, width: Int, height: Int, threshold: Int = 8): IntArray? {
    var left = width
    var top = height
    var right = -1
    var bottom = -1
    for (y in 0 until height) {
        val row = y * width
        for (x in 0 until width) {
            if (pixels[row + x] ushr 24 > threshold) {
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                bottom = y
            }
        }
    }
    return if (right < 0) null else intArrayOf(left, top, right + 1, bottom + 1)
}

/**
 * Where a legacy drawable is drawn in a square [size] wide before its margins are trimmed: the whole square, or, for
 * a drawable whose intrinsic size ([width] × [height]) isn't square, the largest box of its own aspect, centred, so
 * it is never stretched. Returns left, top, right, bottom.
 */
fun legacyBounds(width: Int, height: Int, size: Int): IntArray {
    if (width <= 0 || height <= 0 || width == height) return intArrayOf(0, 0, size, size)
    val scale = size.toFloat() / max(width, height)
    val w = Math.round(width * scale).coerceIn(1, size)
    val h = Math.round(height * scale).coerceIn(1, size)
    val left = (size - w) / 2
    val top = (size - h) / 2
    return intArrayOf(left, top, left + w, top + h)
}

/**
 * Where a legacy icon's visible content goes on its plate: the content's box ([left], [top], [right], [bottom] in
 * pixels of a square [size] wide, its non-transparent pixels) scaled so its longer side is [fraction] of [size],
 * centred. Returns left, top, right, bottom; null when there is no visible content.
 */
fun legacyContentRect(left: Int, top: Int, right: Int, bottom: Int, size: Int, fraction: Float): FloatArray? {
    val width = right - left
    val height = bottom - top
    if (width <= 0 || height <= 0 || size <= 0) return null
    val scale = fraction * size / max(width, height)
    val w = width * scale
    val h = height * scale
    val x = (size - w) / 2f
    val y = (size - h) / 2f
    return floatArrayOf(x, y, x + w, y + h)
}
