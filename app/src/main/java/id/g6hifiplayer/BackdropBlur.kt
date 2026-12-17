package id.g6hifiplayer

import android.graphics.Bitmap

/**
 * Hifi 1.75: the soft cover used as page backdrop in the app and as background of the Blur 4x1 widget. One place for the blur strength:
 * raise [RADIUS] for more blur (1.75: 3 -> 4, one level more; 2 passes as before).
 */
internal object BackdropBlur {
    const val RADIUS = 4
    const val PASSES = 2
    private const val SIDE = 96
    /** Hifi 2.56: colour strength of the blurred cover (1.0 = as the cover, brightness kept). Grey stays grey. */
    const val SATURATION = 1.0f   // Hifi Fusion II (as Simplified Fusion): no extra colour strength

    /**
     * Hifi 2.8: strength (alpha) of the white veil in Light. 70% (0xB3) as before, but over a mostly black cover the veil grows up to 85%
     * (0xD9) so the page stays light; covers that are not dominated by black keep exactly 70%.
     */
    // Hifi 2.57c: the denser veil of 2.66: Light 82% (was 70%), up to 90% over a mostly black cover (was 85%); Dark 69-82% (was 55-70%).
    // Hifi 3.0 blur 23: thinner Light veil so the blur shows: 65% (was 82%), up to 78% over a mostly black cover (was 90%). Dark unchanged.
    fun lightVeilAlpha(soft: Bitmap?): Int {
        if (soft == null || soft.isRecycled) return 0xA6
        var sum = 0.0
        var n = 0
        val step = 4
        var y = 0
        while (y < soft.height) {
            var x = 0
            while (x < soft.width) {
                val p = soft.getPixel(x, y)
                sum += (0.299 * ((p shr 16) and 0xFF) + 0.587 * ((p shr 8) and 0xFF) + 0.114 * (p and 0xFF)) / 255.0
                n++
                x += step
            }
            y += step
        }
        if (n == 0) return 0xA6
        val lum = sum / n
        val f = ((0.40 - lum) / 0.40).coerceIn(0.0, 1.0)
        return (0xA6 + f * (0xC7 - 0xA6)).toInt()
    }


    /**
     * Hifi 2.56: strength of the black veil in Dark. 70% (0xB3) as before for bright covers (white text stays readable), but down to 55% (0x8C)
     * over dark covers so their colour shows more. Linear in the mean brightness of the blurred cover: 55% up to 25%, 70% from 50%.
     */
    fun darkVeilAlpha(soft: Bitmap?): Int {
        if (soft == null || soft.isRecycled) return 0xD0
        var sum = 0.0
        var n = 0
        var y = 0
        while (y < soft.height) {
            var x = 0
            while (x < soft.width) {
                val p = soft.getPixel(x, y)
                sum += (0.299 * ((p shr 16) and 0xFF) + 0.587 * ((p shr 8) and 0xFF) + 0.114 * (p and 0xFF)) / 255.0
                n++
                x += 4
            }
            y += 4
        }
        if (n == 0) return 0xD0
        // Hifi Fusion II (as Simplified Fusion 34): a light, mid-tone Blur: the veil only runs from 16 % (dark cover) to 53 % (bright cover, mean brightness from 55 %)
        val f = ((sum / n - 0.10) / 0.45).coerceIn(0.0, 1.0)
        return (0x28 + f * (0x88 - 0x28)).toInt()
    }

    /**
     * Hifi 2.50: the veil over the blurred cover, one function for the player and the widgets. Neutral theme veil (black 70% in Dark, white in
     * Light, see [lightVeilAlpha]) that takes on the colour of the cover only when the cover is really colourful: grey, black/white or almost
     * grey covers with a small coloured detail stay exactly neutral (the v2.22 fix), colourful covers get a dark (Dark) or pastel (Light) tint
     * of their own colour, growing smoothly with the mean colourfulness of the blurred cover.
     */
    /** Fusion 6: TINT = the "Color" background of Simplified 207: a plain surface in the accent hue of the cover, no blur. */
    val colorMode: Boolean get() = UiMode.round

    /** Accent softened (Light) or darkened (Dark), neutral for a grey cover; null without a cover. */
    fun surfaceColor(soft: Bitmap?, light: Boolean): Int? {
        if (soft == null || soft.isRecycled || soft.width <= 0 || soft.height <= 0) return null
        val hsv = FloatArray(3)
        val acc = AlbumAccent.from(soft)
        android.graphics.Color.colorToHSV(acc.dark, hsv)
        val neutral = if (light) 0xFFEDEDF0.toInt() else 0xFF1F1F21.toInt()
        if (hsv[1] < 0.2f) return neutral
        // Hifi Fusion 33: the tint fades in between 10% and 30% area of the dominant colour (it used to switch on at exactly 10%: a white cover with a small coloured
        // figure was tinted red in the app and grey in the widget, because of tiny differences of the scaled cover)
        val strength = ((acc.share - 0.10f) / 0.20f).coerceIn(0f, 1f)
        if (strength <= 0.02f) return neutral
        val c = android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], if (light) 0.20f else 0.60f, if (light) 0.96f else 0.26f))
        val grey = 0.299f * android.graphics.Color.red(c) + 0.587f * android.graphics.Color.green(c) + 0.114f * android.graphics.Color.blue(c)
        val keep = if (light) 0.75f else 0.81f
        fun calm(v: Int) = (grey + (v - grey) * keep).toInt().coerceIn(0, 255)
        fun fade(v: Int, n: Int) = (n + (v - n) * strength).toInt().coerceIn(0, 255)
        return android.graphics.Color.rgb(fade(calm(android.graphics.Color.red(c)), android.graphics.Color.red(neutral)),
            fade(calm(android.graphics.Color.green(c)), android.graphics.Color.green(neutral)), fade(calm(android.graphics.Color.blue(c)), android.graphics.Color.blue(neutral)))
    }

    /** Fusion 8: the bottom (app) / right (widget) end of the TINT background: the same hue as the surface, darkened in Light and lightened in Dark. */
    fun gradientEnd(surface: Int, light: Boolean): Int {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(surface, hsv)
        if (light) { if (hsv[1] >= 0.02f) hsv[1] = (hsv[1] * 1.6f).coerceAtMost(0.32f); hsv[2] *= 0.93f }   // Fusion 10: half as strong
        else hsv[2] = (hsv[2] + 0.10f).coerceAtMost(1f)
        return android.graphics.Color.HSVToColor(hsv)
    }

    /** Fusion 10: an oval glow of [gradientEnd] fading (smoothstep) into the surface. Fusion 18 (all reversed): app from the top middle (Dark) / bottom middle (Light);
     *  widget ([horizontal]): from the left middle (Dark) / right middle (Light). */
    fun tintGradient(left: Float, top: Float, w: Float, h: Float, surface: Int, light: Boolean, horizontal: Boolean): android.graphics.Shader {
        val end = gradientEnd(surface, light)
        val n = 10
        val colors = IntArray(n + 1); val pos = FloatArray(n + 1)
        for (i in 0..n) {
            val t = i / n.toFloat()
            colors[i] = softWindow(surface, end, 1f - t * t * (3f - 2f * t))
            pos[i] = t
        }
        val glow = android.graphics.RadialGradient(0f, 0f, 1f, colors, pos, android.graphics.Shader.TileMode.CLAMP)
        val m = android.graphics.Matrix()
        if (horizontal) { m.setScale(w * 0.85f, h * 1.1f); m.postTranslate(left + if (light) w else 0f, top + h / 2f) }
        else { m.setScale(w * 1.0f, h * 0.65f); m.postTranslate(left + w / 2f, top + if (light) h else 0f) }
        glow.setLocalMatrix(m)
        return glow
    }

    /** The progress colour shares the hue of the background, so it is moved away from it until it stands out. */
    fun standOut(colour: Int, bg: Int, light: Boolean): Int {
        var f = 0f; var out = colour
        while (contrast(out, bg) < 2.2 && f < 0.8f) { f += 0.05f; out = softWindow(colour, if (light) android.graphics.Color.BLACK else android.graphics.Color.WHITE, f) }
        return out or (0xFF shl 24)
    }

    /** WCAG relative luminance and contrast ratio. */
    fun luminance(colour: Int): Double {
        fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin(android.graphics.Color.red(colour)) + 0.7152 * lin(android.graphics.Color.green(colour)) + 0.0722 * lin(android.graphics.Color.blue(colour))
    }
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Ink mixed into [bg] at [frac] and raised in 5% steps until the contrast against bg reaches [minContrast]. */
    fun readableInk(bg: Int, light: Boolean, frac: Float, minContrast: Double): Int {
        val ink = if (light) 0xFF171720.toInt() else android.graphics.Color.WHITE
        var f = frac; var c = softWindow(bg, ink, f)
        while (contrast(c, bg) < minContrast && f < 1f) { f = minOf(1f, f + 0.05f); c = softWindow(bg, ink, f) }
        return c
    }

    /** [bg] with [share] of [accent] mixed in. */
    fun softWindow(bg: Int, accent: Int, share: Float): Int = android.graphics.Color.rgb(
        (android.graphics.Color.red(bg) * (1 - share) + android.graphics.Color.red(accent) * share).toInt().coerceIn(0, 255),
        (android.graphics.Color.green(bg) * (1 - share) + android.graphics.Color.green(accent) * share).toInt().coerceIn(0, 255),
        (android.graphics.Color.blue(bg) * (1 - share) + android.graphics.Color.blue(accent) * share).toInt().coerceIn(0, 255)) or 0xFF000000.toInt()

    fun veilColor(soft: Bitmap?, light: Boolean): Int {
        if (colorMode) surfaceColor(soft, light)?.let { return it or (0xFF shl 24) }
        val neutralAlpha = if (light) lightVeilAlpha(soft) else darkVeilAlpha(soft)
        val neutral = if (light) 0xFFFFFF else 0x000000
        if (soft == null || soft.isRecycled) return (neutralAlpha shl 24) or neutral
        var chromaSum = 0.0
        var n = 0
        var chromaNb = 0.0; var nNb = 0   // Hifi 3.0 blur 11: chroma of the NOT dark samples only (a big black area no longer dilutes a pastel / cream cover)
        // Hifi 3.0 blur 10: the hue = the DOMINANT colour by area (Classic Round 17 method); before it was the chroma-weighted mean RGB of the whole cover,
        // which mixes two colours into a third one. Strength (meanChroma -> t), saturation / value rules and the veil alpha are unchanged.
        val bins = 36
        val bc = IntArray(bins); val br = DoubleArray(bins); val bg = DoubleArray(bins); val bb2 = DoubleArray(bins); val bch = DoubleArray(bins)
        var seen = 0
        val hsv = FloatArray(3)
        val step = 3
        var y = 0
        while (y < soft.height) {
            var x = 0
            while (x < soft.width) {
                val p = soft.getPixel(x, y)
                val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
                val c = (maxOf(r, g, b) - minOf(r, g, b)) / 255.0
                chromaSum += c
                n++
                android.graphics.Color.RGBToHSV(r, g, b, hsv)
                if (hsv[2] >= 0.30f) { chromaNb += c; nNb++ }
                if (hsv[2] >= 0.12f) seen++
                if (hsv[1] >= 0.08f && hsv[2] >= 0.20f) {
                    val bin = ((hsv[0] / 360f) * bins).toInt().coerceIn(0, bins - 1)
                    bc[bin]++; br[bin] += r * c; bg[bin] += g * c; bb2[bin] += b * c; bch[bin] += c
                }
                x += step
            }
            y += step
        }
        if (n == 0 || chromaSum <= 0.0) return (neutralAlpha shl 24) or neutral
        val meanChroma = chromaSum / n
        val tOld = ((meanChroma - 0.08) / (0.30 - 0.08)).coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }   // smoothstep: 0 below 8%, full from 30%
        // blur 11: second strength from the not-dark samples (needs 15% of the cover), a little more tolerant towards pastel / cream (from 6%); the stronger of the two counts,
        // so covers without a big dark area keep exactly their old strength
        val tNb = if (nNb >= n * 0.15) (((chromaNb / nNb) - 0.06) / (0.30 - 0.06)).coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) } else 0.0
        val t = maxOf(tOld, tNb)
        if (t <= 0.0) return (neutralAlpha shl 24) or neutral
        var best = -1; var bestN = 0
        for (q in 0 until bins) {
            val cN = bc[(q + bins - 1) % bins] + bc[q] + bc[(q + 1) % bins]
            if (cN > bestN) { bestN = cN; best = q }
        }
        if (best < 0 || seen <= 0 || bestN.toFloat() / seen < 0.10f) return (neutralAlpha shl 24) or neutral
        var wr = 0.0; var wg = 0.0; var wb = 0.0; var chromaWin = 0.0
        for (d in -1..1) { val q = (best + d + bins) % bins; wr += br[q]; wg += bg[q]; wb += bb2[q]; chromaWin += bch[q] }
        if (chromaWin <= 0.0) return (neutralAlpha shl 24) or neutral
        android.graphics.Color.RGBToHSV((wr / chromaWin).toInt().coerceIn(0, 255), (wg / chromaWin).toInt().coerceIn(0, 255), (wb / chromaWin).toInt().coerceIn(0, 255), hsv)
        val tint = if (light) android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], 0.34f, 1f))
                   else android.graphics.Color.HSVToColor(floatArrayOf(hsv[0], hsv[1].coerceIn(0.45f, 0.95f), 0.34f))
        val k = (0.85 * t).toFloat()
        val rr = (((neutral shr 16) and 0xFF) * (1 - k) + android.graphics.Color.red(tint) * k).toInt()
        val gg = (((neutral shr 8) and 0xFF) * (1 - k) + android.graphics.Color.green(tint) * k).toInt()
        val bb = ((neutral and 0xFF) * (1 - k) + android.graphics.Color.blue(tint) * k).toInt()
        return (neutralAlpha shl 24) or (rr shl 16) or (gg shl 8) or bb
    }

    fun soft(source: Bitmap): Bitmap? = try {
        if (source.isRecycled || source.width <= 0 || source.height <= 0) null else {
            val ratio = SIDE.toFloat() / maxOf(source.width, source.height)
            val w = (source.width * ratio).toInt().coerceAtLeast(2)
            val h = (source.height * ratio).toInt().coerceAtLeast(2)
            val scaled = Bitmap.createScaledBitmap(source, w, h, true)
            val small = scaled.copy(Bitmap.Config.ARGB_8888, true)
            val pixels = IntArray(w * h)
            small.getPixels(pixels, 0, w, 0, 0, w, h)
            val radius = if (UiMode.mono || UiMode.round) RADIUS else RADIUS * 2   // Hifi Fusion II (Simplified Fusion 35): the Blur look blurs twice as wide
            repeat(PASSES) { boxBlur(pixels, w, h, radius) }
            saturate(pixels, SATURATION)
            small.setPixels(pixels, 0, w, 0, 0, w, h)
            small
        }
    } catch (_: Throwable) { null }

    private fun saturate(px: IntArray, k: Float) {
        for (i in px.indices) {
            val p = px[i]
            val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            val rr = (l + (r - l) * k).toInt().coerceIn(0, 255)
            val gg = (l + (g - l) * k).toInt().coerceIn(0, 255)
            val bb = (l + (b - l) * k).toInt().coerceIn(0, 255)
            px[i] = (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
        }
    }

    private fun boxBlur(px: IntArray, w: Int, h: Int, r: Int) {
        val tmp = IntArray(px.size)
        val n = 2 * r + 1
        for (y in 0 until h) {
            val row = y * w
            var rs = 0; var gs = 0; var bs = 0
            for (i in -r..r) {
                val p = px[row + i.coerceIn(0, w - 1)]
                rs += (p shr 16) and 0xFF; gs += (p shr 8) and 0xFF; bs += p and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
                val add = px[row + (x + r + 1).coerceAtMost(w - 1)]
                val sub = px[row + (x - r).coerceAtLeast(0)]
                rs += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
                gs += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
                bs += (add and 0xFF) - (sub and 0xFF)
            }
        }
        for (x in 0 until w) {
            var rs = 0; var gs = 0; var bs = 0
            for (i in -r..r) {
                val p = tmp[i.coerceIn(0, h - 1) * w + x]
                rs += (p shr 16) and 0xFF; gs += (p shr 8) and 0xFF; bs += p and 0xFF
            }
            for (y in 0 until h) {
                px[y * w + x] = (0xFF shl 24) or ((rs / n) shl 16) or ((gs / n) shl 8) or (bs / n)
                val add = tmp[(y + r + 1).coerceAtMost(h - 1) * w + x]
                val sub = tmp[(y - r).coerceAtLeast(0) * w + x]
                rs += ((add shr 16) and 0xFF) - ((sub shr 16) and 0xFF)
                gs += ((add shr 8) and 0xFF) - ((sub shr 8) and 0xFF)
                bs += (add and 0xFF) - (sub and 0xFF)
            }
        }
    }

    /** Hifi 2.61: Classic UI base colours = the original theme colours (Light 0xFFF8F8FC, Dark 0F1114); since 2.73 classic 14 their thin cold-blue
     *  touch is replaced by the same thin touch in the colour of the cover (see [setTintFromCoverDark]); lightness (luminance) stays exactly the same. */
    private val CLASSIC_LIGHT_BASE get() = if (UiMode.round) 0xFFF5F5FF.toInt() else 0xFFFFFFFF.toInt()
    private val CLASSIC_DARK_BASE get() = if (UiMode.round) 0xFF0F1114.toInt() else 0xFF000000.toInt()
    private val CLASSIC_WINDOW_DARK_BASE get() = if (UiMode.round) 0xFF1E2128.toInt() else 0xFF1E1E1E.toInt()
    private val CLASSIC_CARD_LIGHT_BASE get() = if (UiMode.round) 0xFFD9D9E1.toInt() else 0xFFDBDBDB.toInt()

    private const val TINT_GAIN_DARK = 3.5f    // Hifi 2.73 classic round 14: Dark keeps round 13 (x3.5)
    private const val TINT_GAIN_LIGHT = 6f     // Light bases start almost white (saturation ~4% vs 25% in Dark), so Light gets its own, higher gain

    @Volatile private var tintHue = 0f        // hue (0..360) of the cover colour
    @Volatile private var tintVivid = 0f      // Hifi 2.73 classic round 18: 0 = pastel / dull cover colour, 1 = very vivid (carried in the value channel of the tint colour)
    private const val LIGHT_VIVID_EXTRA_CUT = 0.85f  // round 21: Light only: strongly vivid colours get up to 85% less tint on top of the shared protection (round 18-20: 50%, later ramp)
    private const val LIGHT_VIVID_FROM = 0.32f       // round 21: Light starts softening at saturation x brightness 0.32 and is at full cut from 0.70 (pastel / cream stay below 0.32)
    private const val LIGHT_VIVID_SPAN = 0.38f
    /** Hifi 2.73 classic round 24: Light gain as ONE monotonic curve over the vividness (saturation x brightness): pastel / weak colours (<= 0.30) get a soft, small tint
     *  (gain 4.0, round 14-21: 6), strong colours (>= 0.70) stay very soft (0.8), and the middle falls quickly in between (0.45 -> about 2.0, 0.65 -> about 0.9).
     *  The Dark-style shared vivid cut already inside tintK is divided out first, so Light is shaped only by this curve. */
    private fun lightGain(): Float { val t = ((tintVivid - 0.30f) / 0.40f).coerceIn(0f, 1f); val e = 1f - (1f - t) * (1f - t); return 4.0f - 3.2f * e }
    /** Hifi 2.73 classic round 25: Light only: green, cyan and blue read as much stronger than warm hues at the same saturation, so their tint is softened
     *  (yellow-green 70 deg to blue-violet 260 deg: x0.55, smooth 25 deg edges); reds, oranges, yellows, pinks and violet-magenta keep the full curve. */
    private fun lightHueFactor(): Float {
        val h = tintHue
        fun ss(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
        val inBand = ss((h - 45f) / 25f) * (1f - ss((h - 260f) / 25f))
        return 1f - 0.55f * inBand   // round 26: x0.45 in the green..blue band (round 25: x0.55)
    }
    private fun lightBaseK(): Float { val x = ((tintVivid - 0.45f) / 0.45f).coerceIn(0f, 1f); val keep = (1f - 0.85f * (x * x * (3f - 2f * x))).coerceAtLeast(0.15f); return (tintK / keep).coerceAtMost(1f) }
    @Volatile private var tintK = 0f          // 0 = grey cover (no tint), 1 = colourful cover (full thin tint)

    val CLASSIC_LIGHT: Int get() = tinted(CLASSIC_LIGHT_BASE)
    val CLASSIC_DARK: Int get() = tinted(CLASSIC_DARK_BASE)
    fun windowDark(): Int = tinted(CLASSIC_WINDOW_DARK_BASE)
    fun cardLight(): Int = tinted(CLASSIC_CARD_LIGHT_BASE)

    /** Takes hue and strength from AlbumAccent.Result.dark (the darkened cover colour; neutral grey for a grey cover). True when the tint changed. */
    fun setTintFromCoverDark(dark: Int): Boolean {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(dark, hsv)
        val k = (hsv[1] / 0.45f).coerceIn(0f, 1f)
        val h = if (k <= 0.001f) 0f else hsv[0]
        if (!UiMode.round) return false
        val v = ((hsv[2] - 0.20f) / 0.60f).coerceIn(0f, 1f)
        val changed = Math.abs(h - tintHue) > 0.5f || Math.abs(k - tintK) > 0.01f || Math.abs(v - tintVivid) > 0.02f
        tintHue = h; tintK = k; tintVivid = v
        return changed
    }
    fun tintState(): Pair<Float, Float> = Pair(tintHue, tintK)
    fun vividState(): Float = tintVivid
    fun restoreTint(hue: Float, k: Float, vivid: Float = 0f) { tintHue = hue; tintK = k; tintVivid = vivid }

    private fun lum(c: Int) = 0.299f * android.graphics.Color.red(c) + 0.587f * android.graphics.Color.green(c) + 0.114f * android.graphics.Color.blue(c)

    /** Same lightness (luminance) and the same thinness (saturation) as [base], but the hue of the cover; a grey cover gives a plain grey. */
    /** Fusion 2: Tint mode, Dark only: strong colours get up to 40% less tint. Pastel / weak colours (vividness <= 0.25) are unchanged; the very vivid ones,
     *  already cut by the shared protection, get only a little extra so they do not turn grey. */
    private fun darkVividSoft(): Float {
        fun ss(x: Float): Float { val t = x.coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
        return 1f - 0.40f * ss((tintVivid - 0.25f) / 0.25f) * (1f - 0.6f * ss((tintVivid - 0.65f) / 0.25f))
    }

    private fun tinted(base: Int): Int {
        if (!UiMode.round) return base   // Classic: pure black / white and neutral greys
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(base, hsv)
        hsv[0] = tintHue
        hsv[1] = (hsv[1] * (if (lum(base) > 128f) lightBaseK() * lightGain() * lightHueFactor() else tintK * TINT_GAIN_DARK * darkVividSoft())).coerceAtMost(1f)   // Hifi 2.73 classic round 12: tint gain 3.5 (round 11 = x1, round 12 = x2)
        val c = android.graphics.Color.HSVToColor(hsv)
        val y1 = lum(c)
        val f = if (y1 > 0.5f) lum(base) / y1 else 1f
        fun ch(v: Int) = Math.round(v * f).coerceIn(0, 255)
        return android.graphics.Color.rgb(ch(android.graphics.Color.red(c)), ch(android.graphics.Color.green(c)), ch(android.graphics.Color.blue(c)))
    }

    /** Hifi 2.60: Classic tone band. 2.73 classic 14: the cover band takes the tint of the background it lies on (like an Overlay blend), so it
     *  follows the cover-tinted background: channel gains = background channel / strongest channel. */
    fun classicTone(light: Boolean, lightLo: Float, lightHi: Float, darkLo: Float, darkHi: Float): android.graphics.ColorMatrixColorFilter {
        val base = if (light) CLASSIC_LIGHT else CLASSIC_DARK
        val br = android.graphics.Color.red(base).toFloat(); val bg = android.graphics.Color.green(base).toFloat(); val bb = android.graphics.Color.blue(base).toFloat()
        val mx = maxOf(br, bg, bb).coerceAtLeast(1f)
        val tintOn = UiMode.round
        val gr = if (tintOn) br / mx else 1f; val gg = if (tintOn) bg / mx else 1f; val gb = if (tintOn) bb / mx else 1f
        val oR = if (tintOn) br else darkLo * 255f; val oG = if (tintOn) bg else darkLo * 255f; val oB = if (tintOn) bb else darkLo * 255f
        if (light) {
            val a = lightHi - lightLo; val o = lightLo * 255f
            return android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(
                gr * a * 0.299f, gr * a * 0.587f, gr * a * 0.114f, 0f, gr * o,
                gg * a * 0.299f, gg * a * 0.587f, gg * a * 0.114f, 0f, gg * o,
                gb * a * 0.299f, gb * a * 0.587f, gb * a * 0.114f, 0f, gb * o,
                0f, 0f, 0f, 1f, 0f
            )))
        }
        val span = darkHi - darkLo
        val ar = span * gr; val ag = span * gg; val ab = span * gb
        return android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(
            ar * 0.299f, ar * 0.587f, ar * 0.114f, 0f, oR,
            ag * 0.299f, ag * 0.587f, ag * 0.114f, 0f, oG,
            ab * 0.299f, ab * 0.587f, ab * 0.114f, 0f, oB,
            0f, 0f, 0f, 1f, 0f
        )))
    }

    /** Hifi 2.60: Classic tone: grey value of every pixel mapped into the band [lo, hi] (0..1), so a cover loses its colour but stays visible. */
    fun toneFilter(lo: Float, hi: Float): android.graphics.ColorMatrixColorFilter {
        val a = hi - lo
        val o = lo * 255f
        return android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix(floatArrayOf(
            a * 0.299f, a * 0.587f, a * 0.114f, 0f, o,
            a * 0.299f, a * 0.587f, a * 0.114f, 0f, o,
            a * 0.299f, a * 0.587f, a * 0.114f, 0f, o,
            0f, 0f, 0f, 1f, 0f
        )))
    }

    /** Hifi 2.61: alpha mask for the bottom fade of the Now Playing cover (smootherstep over the lower [fade] share), as NowPlayingCoverView draws it. */
    fun fadeShader(top: Float, bottom: Float, fade: Float): android.graphics.LinearGradient {
        val start = 1f - fade
        val n = 16
        val colors = IntArray(n + 2); val pos = FloatArray(n + 2)
        colors[0] = -0x1000000; pos[0] = 0f
        for (i in 0..n) {
            val tt = i / n.toFloat()
            val sm = tt * tt * tt * (tt * (tt * 6f - 15f) + 10f)
            colors[i + 1] = (Math.round(255f * (1f - sm)) shl 24)
            pos[i + 1] = start + (1f - start) * tt
        }
        return android.graphics.LinearGradient(0f, top, 0f, bottom, colors, pos, android.graphics.Shader.TileMode.CLAMP)
    }
}
