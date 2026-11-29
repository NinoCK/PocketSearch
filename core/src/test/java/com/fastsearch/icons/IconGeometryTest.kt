package com.fastsearch.icons

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Where an icon's artwork goes in its square: ported with the code from PocketLauncher's IconStyleTest. */
class IconGeometryTest {
    @Test fun opaqueBounds_findTheVisiblePart() {
        val w = 6
        val pixels = IntArray(w * 4)
        // Two opaque pixels at (1, 1) and (4, 2), a nearly transparent one at (5, 3).
        pixels[1 * w + 1] = 0xFF000000.toInt()
        pixels[2 * w + 4] = 0x80FFFFFF.toInt()
        pixels[3 * w + 5] = 0x05FFFFFF
        assertArrayEquals(intArrayOf(1, 1, 5, 3), opaqueBounds(pixels, w, 4)!!)
        assertNull(opaqueBounds(IntArray(w * 4), w, 4))
    }

    @Test fun aNonSquareLegacyDrawable_keepsItsAspect() {
        assertArrayEquals(intArrayOf(0, 0, 100, 100), legacyBounds(48, 48, 100))
        // No intrinsic size (a colour, say): the whole square.
        assertArrayEquals(intArrayOf(0, 0, 100, 100), legacyBounds(-1, -1, 100))
        // Twice as wide as tall: full width, half height, centred.
        assertArrayEquals(intArrayOf(0, 25, 100, 75), legacyBounds(96, 48, 100))
        assertArrayEquals(intArrayOf(25, 0, 75, 100), legacyBounds(48, 96, 100))
    }

    @Test fun legacyContent_isScaledToTheFraction_andCentred() {
        // A full-bleed square icon: its longer side becomes 70 % of the plate.
        assertArrayEquals(floatArrayOf(15f, 15f, 85f, 85f), legacyContentRect(0, 0, 100, 100, 100, 0.7f)!!, 0.001f)
        // A wide icon with transparent margins: only the visible part counts, centred.
        val wide = legacyContentRect(10, 30, 90, 70, 100, 0.7f)!!
        assertEquals(70f, wide[2] - wide[0], 0.001f)
        assertEquals(35f, wide[3] - wide[1], 0.001f)
        assertEquals(50f, (wide[0] + wide[2]) / 2f, 0.001f)
        assertEquals(50f, (wide[1] + wide[3]) / 2f, 0.001f)
        assertNull("nothing visible", legacyContentRect(0, 0, 0, 0, 100, 0.7f))
    }
}
