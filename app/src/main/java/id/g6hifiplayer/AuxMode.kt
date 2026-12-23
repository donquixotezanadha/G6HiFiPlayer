package id.g6hifiplayer

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log

/**
 * Fusion II 100 / 101 (test): LG's audio HAL on the G6 picks the Quad DAC path from the "HeadsetState" parameter
 * (1 = normal headphones, 2 = the HAL's "advanced" (high impedance) path, 3 = AUX). The app can send 2 or 3 itself.
 * The system sends its own value at every plug-in, so ours is sent again after a plug-in and before every start.
 */
internal object AuxMode {
    const val NORMAL = 0
    const val HIGH = 2
    const val AUX = 3
    private const val PREFS = "aux_mode"
    private const val KEY = "mode"
    private const val OLD_KEY = "on"   // build 100: AUX on / off
    @Volatile private var app: Context? = null

    fun init(context: Context) { app = context.applicationContext }

    fun mode(context: Context): Int {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return p.getInt(KEY, if (p.getBoolean(OLD_KEY, false)) AUX else NORMAL)
    }

    fun set(context: Context, mode: Int) {
        init(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, mode).remove(OLD_KEY).commit()
        send(if (mode == NORMAL) 1 else mode)
    }

    /** Does nothing in NORMAL, so the phone's own detection stays untouched. */
    fun apply() {
        val c = app ?: return
        val m = mode(c)
        if (m != NORMAL) send(m)
    }

    private fun send(state: Int) {
        val c = app ?: return
        try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val wired = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            }
            if (!wired) return
            am.setParameters("HeadsetState=$state")
            Log.i("HifiAux", "sent HeadsetState=$state")
        } catch (t: Throwable) {
            Log.e("HifiAux", "setParameters failed", t)
        }
    }
}
