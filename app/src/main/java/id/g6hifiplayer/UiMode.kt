package id.g6hifiplayer

import android.content.Context

/**
 * Hifi Fusion: one app, three looks. Shapes and icons are always Blur's; a mode only changes the Now Playing layout and the colouring.
 * BLUR = blurred cover + cover accent; CLASSIC = grey cover band, black / white; ROUND (TINT) = Classic layout with the Simplified 207 Color style.
 */
internal object UiMode {
    const val BLUR = 0
    const val CLASSIC = 1
    const val ROUND = 2
    const val KEY = "ui_mode"
    @Volatile var mode = BLUR
    val classic get() = mode != BLUR          // Classic Now Playing layout + Classic backdrop
    val round get() = mode == ROUND           // TINT: Classic layout, "Color" colouring of Simplified 207 (flat cover-hue surface)
    val mono get() = mode == CLASSIC          // Classic colouring: black / white with the grey cover band

    fun refresh(context: Context) {
        mode = context.getSharedPreferences("id.g6hifiplayer.MainActivity", Context.MODE_PRIVATE).getInt(KEY, BLUR)
    }
}
