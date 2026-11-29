package com.fastsearch.icons

/**
 * Everything a themed app icon's pixels depend on besides the app: which apps are themed ([mode]), and the theme's
 * two colours they are drawn in, ARGB: [plate], its primary container, and [ink], on-primary-container. App icons are
 * drawn again when the style in use changes, so it holds only what changes them: with themed icons off (as they always
 * are below Android 13) it is [OFF] whatever the theme, and a change of theme draws nothing again.
 */
data class ThemedIconStyle(val mode: ThemedIconMode, val plate: Int, val ink: Int) {
    val isOn: Boolean get() = mode != ThemedIconMode.OFF

    companion object {
        /** Themed icons off: every app keeps its own icon. */
        val OFF = ThemedIconStyle(ThemedIconMode.OFF, 0, 0)

        /** Android 13 (API 33), the first with monochrome icon layers; themed icons, generated ones too, start there. */
        const val MIN_SDK = 33

        /**
         * The style for the [mode] chosen in settings on a phone running [sdk]: [OFF] below [MIN_SDK] or when off,
         * otherwise drawn in the [colors] (plate, ink) the theme gives, which are only worked out then.
         */
        fun of(mode: ThemedIconMode, sdk: Int, colors: () -> Pair<Int, Int>): ThemedIconStyle {
            if (mode == ThemedIconMode.OFF || sdk < MIN_SDK) return OFF
            val (plate, ink) = colors()
            return ThemedIconStyle(mode, plate, ink)
        }
    }
}
