package com.fastsearch.data

import com.fastsearch.launcher.LauncherAppKey
import com.fastsearch.launcher.LauncherShortcut
import com.fastsearch.launcher.LauncherState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LauncherStateCodecTest {
    private val mail = LauncherAppKey("com.mail", "com.mail.Main", 0)
    private val workMaps = LauncherAppKey("com.maps", "com.maps.Main", 10)

    @Test fun roundTrip_keepsEverything_nullsIncluded() {
        val state = LauncherState(
            hidden = setOf(mail),
            labels = mapOf(workMaps to "Directions"),
            shortcuts = listOf(
                LauncherShortcut("com.maps", "home", 10, "com.maps.Main", "Home", "Navigate home", enabled = true),
                LauncherShortcut("com.notes", "new", 0, null, "New note", null, enabled = false),
            ),
        )
        assertEquals(state, LauncherStateCodec.decode(LauncherStateCodec.encode(state)))
        assertEquals(LauncherState.NONE, LauncherStateCodec.decode(LauncherStateCodec.encode(LauncherState.NONE)))
    }

    @Test fun nothingOrDamaged_readsAsNothingKept() {
        assertNull(LauncherStateCodec.decode(null))
        assertNull(LauncherStateCodec.decode(""))
        assertNull(LauncherStateCodec.decode("{not json"))
        assertNull(LauncherStateCodec.decode("""{"hidden":[{"package":"com.mail"}],"labels":[],"shortcuts":[]}"""))
    }
}
