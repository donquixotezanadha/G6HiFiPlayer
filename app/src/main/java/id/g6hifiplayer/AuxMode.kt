package id.g6hifiplayer

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.util.Log

/**
 * Fusion II 100 (test): LG's audio HAL on the G6 picks the Quad DAC path from the "HeadsetState" parameter
 * (1 = normal headphones, 3 = AUX; seen in logcat with the cable trick). When AUX is switched on, the app sends 3
 * itself. The system sends its own value at every plug-in, so it is sent again after a plug-in and before every start.
 */
internal object AuxMode {
    private const val PREFS = "aux_mode"
    private const val KEY = "on"
    @Volatile private var app: Context? = null

    fun init(context: Context) { app = context.applicationContext }

    fun isOn(context: Context): Boolean = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    fun set(context: Context, on: Boolean) {
        init(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).commit()
        send(if (on) 3 else 1)
    }

    /** Does nothing while AUX is off, so the phone's own detection stays untouched. */
    fun apply() {
        val c = app ?: return
        if (isOn(c)) send(3)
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
