package id.g6hifiplayer

import android.content.Context

/**
 * Hifi Fusion: one app, three looks. Shapes and icons are always Blur's; a mode only changes the Now Playing layout and the colouring.
 * BLUR = blurred cover + cover accent; CLASSIC = grey cover band, black / white; ROUND = Classic plus the cover tint.
 */
internal object UiMode {
    const val BLUR = 0
    const val CLASSIC = 1
    const val ROUND = 2
    const val KEY = "ui_mode"
    @Volatile var mode = BLUR
    val classic get() = mode != BLUR          // Classic Now Playing layout + Classic backdrop
    val round get() = mode == ROUND           // cover tint on top of Classic

    fun refresh(context: Context) {
        mode = context.getSharedPreferences("id.g6hifiplayer.MainActivity", Context.MODE_PRIVATE).getInt(KEY, BLUR)
    }
}
