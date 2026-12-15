package id.g6hifiplayer

import android.content.Context

/**
 * Hifi Simplified Fusion: one app, three looks, chosen in the window of the three dots; a change restarts the app. All covers are flat squares.
 * BLUR = the Simplified look as it is. CLASSIC = white only, Classic icons, flat progress, round play box, square playing dots.
 * TINT = Hifi Fusion's Tint colouring (flat cover-hue surface with a soft gradient), Light / Dark follows the cover. No manual theme in any mode.
 */
internal object UiMode {
    const val BLUR = 0
    const val CLASSIC = 1
    const val TINT = 2
    const val BLACK = 3   // Simplified Fusion 22: the Classic look in its dark theme
    const val KEY = "ui_mode"
    @Volatile var mode = BLUR
    /** the Classic look (white or black): Classic icons, flat progress, flat covers, no cover colours */
    val classic get() = mode == CLASSIC || mode == BLACK
    val black get() = mode == BLACK
    val tint get() = mode == TINT

    fun refresh(context: Context) {
        mode = context.getSharedPreferences("id.g6hifiplayer.MainActivity", Context.MODE_PRIVATE).getInt(KEY, BLUR)
    }
}
