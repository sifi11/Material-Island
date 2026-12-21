package dev.sifi11.materialisland.island

import design.dither.theme.DitherPalette
import design.dither.theme.ThemeMode

/** A theme, as this app and Dither Launcher both describe one. */
data class Look(val palette: DitherPalette, val mode: ThemeMode, val dither: Float) {
    /** How it is kept in settings. */
    fun save() = "${palette.name} ${mode.name} $dither"

    companion object {
        /** Null when a part is missing or unknown, as from a launcher with palettes this app doesn't have. */
        fun of(palette: String?, mode: String?, dither: Float?): Look? {
            val p = DitherPalette.entries.firstOrNull { it.name == palette } ?: return null
            val m = ThemeMode.entries.firstOrNull { it.name == mode } ?: return null
            val d = dither?.takeIf { it.isFinite() } ?: return null
            return Look(p, m, d.coerceIn(0f, 1f))
        }

        fun read(saved: String): Look? = saved.split(' ').takeIf { it.size == 3 }?.let { (p, m, d) -> of(p, m, d.toFloatOrNull()) }
    }
}
