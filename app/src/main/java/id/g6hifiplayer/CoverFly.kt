package id.g6hifiplayer

import android.animation.ValueAnimator
import android.os.Handler
import android.os.Looper
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator

/**
 * Hifi Fusion 26: one play / pause state for the main cover of every mode (from Simplified Fusion). It lives in the activity, so a
 * theme change that rebuilds the views never resets it: the new views just read [fly] again.
 * BLUR: the bottom fade rises when paused and sinks when playing. CLASSIC: the cover rises 4dp with a wider shadow. TINT: the disc turns while playing.
 */
internal class CoverFly {
    var playing = false; private set
    /** 0 = paused, 1 = playing */
    var fly = 0f; private set
    private var target = 0f
    private var inited = false
    private var anim: ValueAnimator? = null
    private val handler = Handler(Looper.getMainLooper())
    private val listeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    private val pauseLater = Runnable { move(0f) }

    fun add(l: () -> Unit) { if (!listeners.contains(l)) listeners.add(l) }
    fun remove(l: () -> Unit) { listeners.remove(l) }
    private fun fire() { for (l in listeners) l() }

    fun setPlaying(value: Boolean) {
        val first = !inited; inited = true
        playing = value
        handler.removeCallbacks(pauseLater)
        if (first) { target = if (value) 1f else 0f; fly = target }
        else if (value) move(1f) else handler.postDelayed(pauseLater, 350L)   // a short gap between two tracks does not drop the cover
        fire()
    }

    private fun move(t: Float) {
        if (target == t) return
        target = t
        val from = fly
        anim?.cancel()
        val blur = UiMode.mode == UiMode.BLUR
        anim = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = if (blur) (if (t == 0f) 620L else 750L) else 520L
            interpolator = if (blur) AccelerateDecelerateInterpolator() else DecelerateInterpolator(1.6f)
            addUpdateListener { fly = from + (target - from) * (it.animatedValue as Float); fire() }
            start()
        }
    }
}
