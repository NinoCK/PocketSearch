package com.fastsearch.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** When app icons are drawn again for themed icons: only when what their pixels depend on changes. */
class ThemedIconStyleTest {
    private val light = PLATE to INK
    private val dark = 0xFF333DAF.toInt() to 0xFFE0E0FF.toInt()

    @Test fun off_isOneStyle_whateverTheTheme() {
        var asked = 0
        val off = ThemedIconStyle.of(ThemedIconMode.OFF, 36) { asked++; light }
        assertSame(ThemedIconStyle.OFF, off)
        assertEquals(ThemedIconStyle.OFF, ThemedIconStyle.of(ThemedIconMode.OFF, 36) { dark })
        assertFalse(off.isOn)
        assertEquals("the theme's colours aren't even worked out", 0, asked)
    }

    @Test fun belowAndroid13_themedIconsAreOff() {
        assertSame(ThemedIconStyle.OFF, ThemedIconStyle.of(ThemedIconMode.ALL, 32) { light })
        assertSame(ThemedIconStyle.OFF, ThemedIconStyle.of(ThemedIconMode.SUPPORTED, 29) { light })
        assertTrue(ThemedIconStyle.of(ThemedIconMode.SUPPORTED, ThemedIconStyle.MIN_SDK) { light }.isOn)
    }

    @Test fun whileOn_theModeAndTheColoursMakeTheStyle() {
        val supported = ThemedIconStyle.of(ThemedIconMode.SUPPORTED, 36) { light }
        assertEquals(ThemedIconStyle(ThemedIconMode.SUPPORTED, PLATE, INK), supported)
        assertEquals("the same settings and theme: nothing is drawn again", supported, ThemedIconStyle.of(ThemedIconMode.SUPPORTED, 36) { light })
        assertNotEquals("all apps", supported, ThemedIconStyle.of(ThemedIconMode.ALL, 36) { light })
        assertNotEquals("dark theme, or new wallpaper colours", supported, ThemedIconStyle.of(ThemedIconMode.SUPPORTED, 36) { dark })
    }

    private companion object {
        const val PLATE = 0xFFE0E0FF.toInt()
        const val INK = 0xFF00105C.toInt()
    }
}
