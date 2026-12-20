package id.g6hifiplayer

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable

/**
 * Build 2.30: small Hi-Res Audio logo (picture, not text) in the bottom-right corner of a cover, like UAPP.
 * Only used for 24-bit (hi-res) tracks; every other cover stays untouched.
 * Drawn as a view foreground, or onto a bitmap for the notification / widgets.
 * [circle] = the cover is round (2x2 widget): the logo sits further in, so it is not cut off by the circle.
 */
class HiResBadgeDrawable(context: Context, private val minWidthPx: Float = 0f, private val circle: Boolean = false, private val flush: Boolean = false) : Drawable() {
    private val logo: Bitmap? = loadLogo(context.applicationContext)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val src = Rect()
    private val box = RectF()

    override fun draw(canvas: Canvas) {
        val img = logo ?: return
        val b = bounds
        val w = b.width().toFloat()
        if (w <= 0f || b.height() <= 0) return
        // Build 2.31: reduce the logo to 60% of its previous size (12% vs 20% of the cover width).
        val side = maxOf(w * 0.12f, minWidthPx).coerceAtMost(w * 0.4f)
        if (circle) {
            // Bottom-right corner of the logo at 0.66 of the radius from the centre on both axes (inside the circle).
            val r = minOf(w, b.height().toFloat()) / 2f
            val right = b.exactCenterX() + r * 0.66f
            val bottom = b.exactCenterY() + r * 0.66f
            box.set(right - side, bottom - side, right, bottom)
        } else {
            val margin = if (flush) 0f else maxOf(w * 0.04f, side * 0.12f)   // Fusion II 58: TINT (round covers) = flush in the corner of the cover box, outside the circle
            box.set(b.right - margin - side, b.bottom - margin - side, b.right - margin, b.bottom - margin)
        }
        src.set(0, 0, img.width, img.height)
        canvas.drawBitmap(img, src, box, paint)
    }

    override fun setAlpha(alpha: Int) { }
    override fun setColorFilter(colorFilter: ColorFilter?) { }
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        @Volatile private var cached: Bitmap? = null

        private fun loadLogo(context: Context): Bitmap? {
            cached?.let { if (!it.isRecycled) return it }
            return try {
                BitmapFactory.decodeResource(context.resources, R.drawable.hires_logo)?.also { cached = it }
            } catch (_: Throwable) { null }
        }
    }
}

/** Fusion II 58: small dot at the bottom-right corner of a suggestion cover = Hi-Res album, colours of the Hi-Res logo (yellow top-left to orange bottom-right). */
class HiResDotDrawable(private val radiusPx: Float, private val inset: Float) : Drawable() {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0x66000000; strokeWidth = maxOf(1f, radiusPx * 0.22f) }
    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0) return
        val cx = b.right - inset - radiusPx
        val cy = b.bottom - inset - radiusPx
        fill.shader = android.graphics.LinearGradient(cx - radiusPx, cy - radiusPx, cx + radiusPx, cy + radiusPx, 0xFFFFD84A.toInt(), 0xFFFF8A1E.toInt(), android.graphics.Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radiusPx, fill)
        canvas.drawCircle(cx, cy, radiusPx, ring)
    }
    override fun setAlpha(alpha: Int) { }
    override fun setColorFilter(colorFilter: ColorFilter?) { }
    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
