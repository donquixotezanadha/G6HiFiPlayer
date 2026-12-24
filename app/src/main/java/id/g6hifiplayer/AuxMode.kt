package id.g6hifiplayer

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.SystemClock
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

    // Fusion II 105: the phone needs 2-5 s of silence to change the path (a small click); play is locked for that long
    private const val LOCK_MS = 5000L
    @Volatile private var lockedUntil = 0L

    /** Whole seconds left of the lock, 0 when play is allowed. */
    fun lockSeconds(): Int = ((lockedUntil - SystemClock.elapsedRealtime() + 999L) / 1000L).coerceIn(0L, LOCK_MS / 1000L).toInt()

    fun mode(context: Context): Int {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return p.getInt(KEY, if (p.getBoolean(OLD_KEY, false)) AUX else NORMAL)
    }

    /** Fusion II 103: how far each mode is turned down compared with NORMAL, in steps of the phone's own 0..75 slider. */
    private const val SLIDER_STEPS = 75   // Fusion II 104: LG's slider shows 0..75, but an app is given a coarser scale (0..15 on his phone)
    private fun offset(mode: Int): Int = when (mode) { AUX -> 10; HIGH -> 20; else -> 0 }

    fun isStronger(from: Int, to: Int): Boolean = offset(to) > offset(from)

    fun wiredConnected(context: Context): Boolean =
        (context.getSystemService(Context.AUDIO_SERVICE) as AudioManager).getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }

    /**
     * Going to a stronger mode lowers the music volume first (the phone's volume panel shows the number). Going to a weaker
     * mode leaves it alone. Returns "old -> new", or null when nothing changed.
     */
    fun lowerVolume(context: Context, from: Int, to: Int): String? {
        val drop = offset(to) - offset(from)
        if (drop <= 0) return null
        return try {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val old = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val steps = Math.round(drop * max / SLIDER_STEPS.toFloat())   // 0..15: 10 slider steps = 2, 20 = 4
            am.setStreamVolume(AudioManager.STREAM_MUSIC, maxOf(0, old - steps), AudioManager.FLAG_SHOW_UI)
            val now = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            Log.i("HifiAux", "volume $old -> $now of $max")
            "${Math.round(old * SLIDER_STEPS / max.toFloat())} -> ${Math.round(now * SLIDER_STEPS / max.toFloat())}"
        } catch (t: Throwable) {
            Log.e("HifiAux", "setStreamVolume failed", t)
            null
        }
    }

    fun set(context: Context, mode: Int) {
        init(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, mode).remove(OLD_KEY).commit()
        if (wiredConnected(context)) lockedUntil = SystemClock.elapsedRealtime() + LOCK_MS
        send(if (mode == NORMAL) 1 else mode)
    }

    /**
     * 44.1 kHz TEST build only: asks the HAL to open its native 44.1 gate ("native_audio_mode=true", lower case: the HAL compares
     * the text exactly), then reads the flag back. Returns the HAL's answer ("" = it reports nothing, the gate did not open).
     */
    fun openNative44(): String {
        val c = app ?: return ""
        return try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.setParameters("native_audio_mode=true")
            val answer = am.getParameters("audio.nat.codec.enabled").orEmpty()
            Log.i("HifiN44", "sent native_audio_mode=true, HAL answers [$answer]")
            answer
        } catch (t: Throwable) {
            Log.e("HifiN44", "native_audio_mode failed", t)
            ""
        }
    }

    /** Does nothing in NORMAL, so the phone's own detection stays untouched. */
    fun apply() {
        val c = app ?: return
        openNative44()
        val m = mode(c)
        if (m != NORMAL) send(m)
    }

    private fun send(state: Int) {
        val c = app ?: return
        try {
            val am = c.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (!wiredConnected(c)) return
            am.setParameters("HeadsetState=$state")
            Log.i("HifiAux", "sent HeadsetState=$state")
        } catch (t: Throwable) {
            Log.e("HifiAux", "setParameters failed", t)
        }
    }
}
