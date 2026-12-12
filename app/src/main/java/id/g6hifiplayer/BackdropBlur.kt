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
    const val SATURATION = 1.0f   // Hifi 3.0 simplified 8: no extra colour strength (was 1.3 in Blur)
    /** Hifi 3.0 simplified 4: true = fixed pure veil (see veilColor). */
    const val SIMPLE_VEIL = true

    /** simplified 196: the "Color" background: a plain surface in the accent hue of the cover, no blur (false = the Blur look). */
    @Volatile var colorMode = false

    /** The colour behind the text: Blur = the dominant cover colour; Color = the accent softened (Light) or darkened (Dark), neutral for a grey cover. */
    fun surfaceColor(soft: Bitmap?, light: Boolean): Int? {
        if (!colorMode) return dominantColor(soft)
        if (soft == null || soft.isRecycled || soft.width <= 0 || soft.height <= 0) return null
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(AlbumAccent.from(soft).dark, hsv)
        if (hsv[1] < 0.2f) return if (light) 0xFFEDEDF0.toInt() else 0xFF161618.toInt()
        return tinted(hsv[0], light, 0f)
    }

    /** One surface of the Color look in hue [hue]; [extra] = more colour (0.20 = the top of the gradient). */
    private fun tinted(hue: Float, light: Boolean, extra: Float): Int {
        val c = android.graphics.Color.HSVToColor(floatArrayOf(hue, if (light) 0.20f else 0.62f, if (light) 0.96f else 0.22f))
        // simplified 198: calmer: pulled towards the grey of the same brightness (without the blurred cover the plain colour looked too vivid)
        val grey = 0.299f * android.graphics.Color.red(c) + 0.587f * android.graphics.Color.green(c) + 0.114f * android.graphics.Color.blue(c)
        val keep = ((if (light) 0.50f else 0.73f) + extra).coerceAtMost(1f)   // simplified 204: dark = 45% saturation (0.62 x 0.73)
        fun soft(v: Int) = (grey + (v - grey) * keep).toInt().coerceIn(0, 255)
        return android.graphics.Color.rgb(soft(android.graphics.Color.red(c)), soft(android.graphics.Color.green(c)), soft(android.graphics.Color.blue(c)))
    }

    /**
     * simplified 205: Color mode gradient. The other end (top of the page, left of the widgets) = the SECOND colour of the cover (the biggest hue at
     * least 40 degrees away from the accent hue), 20 points more colour than the base. One colour cover = the same hue, a grey cover = no gradient (null).
     */
    fun topSurface(soft: Bitmap?, light: Boolean?): Int? {
        if (!colorMode || soft == null || soft.isRecycled || soft.width <= 0 || soft.height <= 0) return null
        val lt = light ?: return null
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(AlbumAccent.from(soft).dark, hsv)
        if (hsv[1] < 0.2f) return null
        val main = hsv[0]
        val bins = FloatArray(24)
        var total = 0f
        val px = FloatArray(3)
        var y = 0
        while (y < soft.height) {
            var x = 0
            while (x < soft.width) {
                android.graphics.Color.colorToHSV(soft.getPixel(x, y), px)
                if (px[1] >= 0.25f && px[2] >= 0.2f) { val wgt = px[1] * px[2]; bins[(px[0] / 15f).toInt().coerceIn(0, 23)] += wgt; total += wgt }
                x += 3
            }
            y += 3
        }
        var best = -1; var bestW = 0f
        for (i in 0 until 24) {
            val h = i * 15f + 7.5f
            var dist = Math.abs(h - main); if (dist > 180f) dist = 360f - dist
            if (dist >= 40f && bins[i] > bestW) { bestW = bins[i]; best = i }
        }
        val hue = if (best >= 0 && total > 0f && bestW / total >= 0.04f) best * 15f + 7.5f else main
        return tinted(hue, lt, 0.10f)   // simplified 206: 0.20 -> 0.10 (softer when the two colours clash)
    }

    /** Color mode: the play box / progress colour shares the hue of the background, so it is moved away from it until it stands out. */
    fun standOut(colour: Int, bg: Int, light: Boolean): Int {
        if (!colorMode) return colour
        var f = 0f; var out = colour
        while (contrast(out, bg) < 2.2 && f < 0.8f) { f += 0.05f; out = softWindow(colour, if (light) android.graphics.Color.BLACK else android.graphics.Color.WHITE, f) }
        return out or (0xFF shl 24)
    }

    /**
     * Hifi 2.8: strength (alpha) of the white veil in Light. 70% (0xB3) as before, but over a mostly black cover the veil grows up to 85%
     * (0xD9) so the page stays light; covers that are not dominated by black keep exactly 70%.
     */
    // Hifi 2.57c: the denser veil of 2.66: Light 82% (was 70%), up to 90% over a mostly black cover (was 85%); Dark 69-82% (was 55-70%).
    fun lightVeilAlpha(soft: Bitmap?): Int {
        if (soft == null || soft.isRecycled) return 0xD0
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
        if (n == 0) return 0xD0
        val lum = sum / n
        val f = ((0.40 - lum) / 0.40).coerceIn(0.0, 1.0)
        return (0xD0 + f * (0xE6 - 0xD0)).toInt()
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
        val f = ((sum / n - 0.25) / 0.25).coerceIn(0.0, 1.0)
        return (0xB0 + f * (0xD0 - 0xB0)).toInt()
    }

    /**
     * Hifi 2.50: the veil over the blurred cover, one function for the player and the widgets. Neutral theme veil (black 70% in Dark, white in
     * Light, see [lightVeilAlpha]) that takes on the colour of the cover only when the cover is really colourful: grey, black/white or almost
     * grey covers with a small coloured detail stay exactly neutral (the v2.22 fix), colourful covers get a dark (Dark) or pastel (Light) tint
     * of their own colour, growing smoothly with the mean colourfulness of the blurred cover.
     */
    /**
     * Hifi 3.0 simplified 5: the dominant colour by AREA, the way Android's media notification does it (Palette: the most populous swatch).
     * Pixels are put in 512 colour boxes (3 bits per channel) and the box with the most pixels wins; its real average colour is returned.
     * Black, white and grey count like any colour: a mostly black cover gives black, a cream cover gives cream.
     */
    fun dominantColor(soft: Bitmap?): Int? {
        if (soft == null || soft.isRecycled || soft.width <= 0 || soft.height <= 0) return null
        val cnt = IntArray(512); val sr = LongArray(512); val sg = LongArray(512); val sb = LongArray(512)
        var y = 0
        while (y < soft.height) {
            var x = 0
            while (x < soft.width) {
                val p = soft.getPixel(x, y)
                val r = (p shr 16) and 0xFF; val g = (p shr 8) and 0xFF; val b = p and 0xFF
                val k = ((r shr 5) shl 6) or ((g shr 5) shl 3) or (b shr 5)
                cnt[k]++; sr[k] += r.toLong(); sg[k] += g.toLong(); sb[k] += b.toLong()
                x += 2
            }
            y += 2
        }
        var best = -1; var bestN = 0
        for (k in 0 until 512) if (cnt[k] > bestN) { bestN = cnt[k]; best = k }
        if (best < 0) return null
        return android.graphics.Color.rgb((sr[best] / bestN).toInt(), (sg[best] / bestN).toInt(), (sb[best] / bestN).toInt())
    }

    /** Hifi 3.0 simplified 9: WCAG relative luminance and contrast ratio. */
    fun luminance(colour: Int): Double {
        fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4) }
        return 0.2126 * lin(android.graphics.Color.red(colour)) + 0.7152 * lin(android.graphics.Color.green(colour)) + 0.0722 * lin(android.graphics.Color.blue(colour))
    }
    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /**
     * Hifi 3.0 simplified 11: the readable-colour rules of the app, shared with the widgets. [bg] = the veil colour (dominant cover colour); [light] = black ink.
     * Ink mixed into bg at [frac] and raised in 5% steps until the contrast against bg reaches [minContrast].
     */
    fun readableInk(bg: Int, light: Boolean, frac: Float, minContrast: Double): Int {
        val ink = if (light) 0xFF171720.toInt() else android.graphics.Color.WHITE
        fun mix(t: Float) = android.graphics.Color.rgb(
            (android.graphics.Color.red(bg) * (1 - t) + android.graphics.Color.red(ink) * t).toInt().coerceIn(0, 255),
            (android.graphics.Color.green(bg) * (1 - t) + android.graphics.Color.green(ink) * t).toInt().coerceIn(0, 255),
            (android.graphics.Color.blue(bg) * (1 - t) + android.graphics.Color.blue(ink) * t).toInt().coerceIn(0, 255))
        var f = frac; var c = mix(f)
        while (contrast(c, bg) < minContrast && f < 1f) { f = minOf(1f, f + 0.05f); c = mix(f) }
        return c or 0xFF000000.toInt()
    }

    /** Hifi 3.0 simplified 11: window / mini player / widget card colour = bg with [share] of the accent mixed in (same rule as the app's floatingColor). */
    fun softWindow(bg: Int, accent: Int, share: Float): Int = android.graphics.Color.rgb(
        (android.graphics.Color.red(bg) * (1 - share) + android.graphics.Color.red(accent) * share).toInt().coerceIn(0, 255),
        (android.graphics.Color.green(bg) * (1 - share) + android.graphics.Color.green(accent) * share).toInt().coerceIn(0, 255),
        (android.graphics.Color.blue(bg) * (1 - share) + android.graphics.Color.blue(accent) * share).toInt().coerceIn(0, 255)) or 0xFF000000.toInt()

    /** Hifi 3.0 simplified 5: true when black ink reads better than white on [colour] (WCAG contrast, the choice Android's notification makes). */
    fun prefersDarkInk(colour: Int): Boolean {
        fun lin(c: Int): Double { val v = c / 255.0; return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4) }
        val l = 0.2126 * lin(android.graphics.Color.red(colour)) + 0.7152 * lin(android.graphics.Color.green(colour)) + 0.0722 * lin(android.graphics.Color.blue(colour))
        // simplified 7: biased towards white ink (Dark rule): black ink only from relative luminance 0.30 (the plain WCAG tie is 0.18, which put black ink
        // on vivid red). Red, saturated blue / purple / dark orange now get white ink; yellow, light green, cyan, pastel, cream, white keep black ink.
        return l >= 0.30
    }

    fun veilColor(soft: Bitmap?, light: Boolean): Int {
        if (colorMode) surfaceColor(soft, light)?.let { return it or (0xFF shl 24) }
        // Hifi 3.0 simplified 5: the veil IS the dominant colour of the cover (like the Android 9 media notification: background = the most populous
        // colour of the artwork, ink white or black by contrast). Strong (75%, simplified 6; was 84%), the blur still shows through. No grey/white/black neutral veil,
        // no cover-dependent strength. A cover without any picture keeps the plain white / black veil. The old code below is no longer reached.
        if (SIMPLE_VEIL) {
            val dom = dominantColor(soft) ?: return if (light) 0xC0FFFFFF.toInt() else 0xC0000000.toInt()
            return (0xC0 shl 24) or (dom and 0xFFFFFF)
        }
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
            repeat(PASSES) { boxBlur(pixels, w, h, RADIUS) }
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

    // ---- Classic members kept for the widgets and the floating windows (Hifi 3.0 blur 3) ----
    /** Hifi 2.61: Classic UI base colours = the original theme colours (Light 0xFFF8F8FC, Dark 0F1114); since 2.73 classic 14 their thin cold-blue
     *  touch is replaced by the same thin touch in the colour of the cover (see [setTintFromCoverDark]); lightness (luminance) stays exactly the same. */
    const val CLASSIC_LIGHT_BASE = 0xFFFFFFFF.toInt()
    const val CLASSIC_DARK_BASE = 0xFF000000.toInt()
    const val CLASSIC_WINDOW_DARK_BASE = 0xFF1E1E1E.toInt()
    const val CLASSIC_CARD_LIGHT_BASE = 0xFFDBDBDB.toInt()

    @Volatile private var tintHue = 0f        // hue (0..360) of the cover colour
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
        return false   // Hifi 2.73 classic 17: backgrounds no longer follow the cover colour
    }
    fun tintState(): Pair<Float, Float> = Pair(tintHue, tintK)
    fun restoreTint(hue: Float, k: Float) { tintHue = hue; tintK = k }

    private fun lum(c: Int) = 0.299f * android.graphics.Color.red(c) + 0.587f * android.graphics.Color.green(c) + 0.114f * android.graphics.Color.blue(c)

    /** Same lightness (luminance) and the same thinness (saturation) as [base], but the hue of the cover; a grey cover gives a plain grey. */
    /** Hifi 2.73 classic 17: no tint any more, the bases are pure black / white and neutral greys derived from them. */
    private fun tinted(base: Int): Int = base

    /** Hifi 2.60: Classic tone band. 2.73 classic 14: the cover band takes the tint of the background it lies on (like an Overlay blend), so it
     *  follows the cover-tinted background: channel gains = background channel / strongest channel. */
    fun classicTone(light: Boolean, lightLo: Float, lightHi: Float, darkLo: Float, darkHi: Float): android.graphics.ColorMatrixColorFilter {
        val gr = 1f; val gg = 1f; val gb = 1f   // Hifi 2.73 classic 17: neutral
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
            ar * 0.299f, ar * 0.587f, ar * 0.114f, 0f, darkLo * 255f,
            ag * 0.299f, ag * 0.587f, ag * 0.114f, 0f, darkLo * 255f,
            ab * 0.299f, ab * 0.587f, ab * 0.114f, 0f, darkLo * 255f,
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
