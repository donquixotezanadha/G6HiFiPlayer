package id.g6hifiplayer

import android.app.Activity
import android.content.Context
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipboardManager
import android.content.ClipData
import android.widget.ProgressBar
import android.widget.Toast
import android.graphics.drawable.BitmapDrawable
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.common.util.UnstableApi
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.media.MediaMetadata
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

private const val COVER_MAIN_MS = 700L   // the queue glide
/** Simplified Fusion 12: gap between the cover and the bit-perfect line under it. */
private const val INFO_UNDER_COVER_DP = 14
/** classic 28: a gentler start than SOFT_LAND. */
private val COVER_EASE = android.view.animation.PathInterpolator(0.3f, 0.4f, 0.2f, 1f)
/** animation pass: fast start, long soft landing before the target (one curve for all movements). */
private val SOFT_LAND = android.view.animation.PathInterpolator(0.2f, 0.8f, 0.2f, 1f)

class MainActivity : Activity() {
    private data class Track(val uri: Uri, val title: String, val artist: String, val album: String, val coverUri: Uri?, val trackNumber: Int = Int.MAX_VALUE,
                                  /** Build 2.4: year from the ID tag. null = not read yet (library saved by an older build), "" = the file has none. */
                                  val year: String? = null,
                                  /** Build 2.31: source bit depth cached during library scan for persistent Hi-Res cover badges. */
                                  val bitDepth: Int? = null,
                                  /** Hifi 3.0 simplified 19: source sample rate in Hz (FLAC / WAV / ALAC), cached during the scan. */
                                  val sampleRate: Int? = null) {
        /** Hifi 2.34: the folder the file sits in. One folder = one album, whatever the album tags of its files say. */
        val folder: String by lazy {
            val u = uri.toString()
            val cut = u.lastIndexOf("%2F").let { if (it >= 0) it else u.lastIndexOf('/') }
            if (cut > 0) u.substring(0, cut) else u
        }
    }
    private var player: ExoPlayer? = null
    private var playerListener: Player.Listener? = null
    private var strictBlocked = false   // Hifi 1.29: the current file has no renderer (not FLAC / ALAC / WAV)
    private var mediaSession: MediaSession? = null
    private val notificationWidgetExecutor = Executors.newSingleThreadExecutor()
    private var sourceRate: Int? = null
    private var sourceBits: Int? = null
    private var sourceBitrate: Int? = null
    private var durationMs = 0
    private var prepared = false
    private var seeking = false
    private var pendingAutoplay = false
    private var pendingRestorePositionMs: Long? = null
    private var lastPlaybackPersistAtMs = 0L
    private var lastWidgetProgressUpdateAtMs = 0L
    private var lastPlaybackRestoreAttempted = false
    private var tracks: List<Track> = emptyList()
    private var currentIndex = -1
    // Queue stores indices into the scanned library; album playback stays inside that album.
    private var playbackQueue: List<Int> = emptyList()
    private var playbackOrder: List<Int> = emptyList()
    private var seekZoneRef: View? = null   // simplified 76: the progress bar zone never starts a page swipe
    private var selectedAlbum: String? = null
    private var trackRowHook: (() -> Unit)? = null
    private val albumBackStack = ArrayList<String>()   // Hifi 2.37: albums opened from inside an album; Back returns to the previous one
    // A dismissed notification stays hidden until the user starts another track.
    private var notificationDismissed = false
    // Avoid rebuilding MediaSession metadata/artwork on every Play/Pause notification tap.
    private var lastNotificationMetadataKey: String? = null
    private var artToken = 0
    // Build 1.42: one palette for every page. Surface = dominant cover colour, ink = white/near-black by contrast.
    // Build 1.45: in the Classic theme the accent is the original purple instead of the page ink.
    // Hifi 2.1: the accent is no longer the fixed purple: it comes from the cover (see AlbumAccent). Light keeps the old purple.
    private var albumAccent = AlbumAccent.DEFAULT_ACCENT
    private var albumDark = AlbumAccent.DEFAULT_DARK
    private var albumAccentLight = AlbumAccent.DEFAULT_LIGHT_ACCENT   // Hifi 2.6
    private var albumTint = AlbumAccent.DEFAULT_LIGHT_TINT           // Hifi 2.6: pastel of the cover colour (Light)
    private val progressEnd: Int? get() = if (UiMode.classic) null else if (UiMode.tint) AlbumAccent.vivid(albumDark, lightTheme)?.let { BackdropBlur.standOut(it, tintDeep(), lightTheme) } else AlbumAccent.vivid(albumDark, lightTheme)   // simplified 163: the played part ends in the vivid cover colour (like Classic); Hifi 3.0 blur 3 had no gradient
    private val accentColor get() = if (UiMode.classic) (if (lightTheme) Color.BLACK else Color.WHITE) else if (UiMode.tint) BackdropBlur.standOut(if (lightTheme) albumAccentLight else albumAccent, tintDeep(), lightTheme) else if (lightTheme) albumAccentLight else albumAccent
    /** Simplified Fusion 2: CLASSIC progress is one flat colour, the colour of the play box (grey cover: the theme accent). */
    private val progressStart: Int get() = if (UiMode.classic && AlbumAccent.vivid(albumDark, lightTheme) != null) playBoxColor() else accentColor
    private val accentCache = java.util.concurrent.ConcurrentHashMap<String, AlbumAccent.Result>()
    // Now Playing look (Build 1.41): the surface is the dominant colour of the cover, the ink is the
    // text/button colour with the best contrast on it. This is the default ("Adaptive" in Setting).
    private var playerSurface = DEFAULT_ACCENT
    private var playerInk = Color.WHITE
    private var appliedPlayerSurface: Int? = null
    private val dominantColorCache = java.util.concurrent.ConcurrentHashMap<String, Int>()
    // Build 1.45 Classic theme: the cover, softened and darkened, behind every page; purple accent, white and grey text.
    private var darkBackdropBitmap: android.graphics.Bitmap? = null   // Hifi 3.0 blur 3: the blurred cover behind every page
    private var darkBackdropSource: java.lang.ref.WeakReference<android.graphics.Bitmap>? = null
    private val darkDrawables = mutableListOf<DarkBackdropDrawable>()
    /** True when the surface is light and the ink is dark (drives the status/navigation bar icon style). */
    private var lightTheme = false
    private var appliedInkSig: Int? = null
    // Build 3.08: show the startup splash only on the Activity's first creation, not on theme rebuilds.
    private var startupSplashShown = false
    private var startupSplashView: FrameLayout? = null   // Hifi 2.73 classic 123: while the splash is on screen the Now Playing cover is placed at once (no fade / slide-up under the dissolving splash)
    private var firstCoverRevealDone = false
    private val BG get() = if (lightTheme) LIGHT_SURFACE else playerSurface
    // Hifi 2.2: the dark greys follow the darkened accent of the cover (the old greys stay for covers without colour / no cover).
    private val hasAlbumTint get() = !UiMode.classic && if (lightTheme) albumTint != AlbumAccent.DEFAULT_LIGHT_TINT else albumDark != AlbumAccent.DEFAULT_DARK
    private val CARD get() = if (lightTheme) (if (hasAlbumTint) withAlpha(albumTint, 0xCC) else 0xCCFFFFFF.toInt()) else if (hasAlbumTint) withAlpha(mixColors(albumDark, Color.BLACK, 0.35f), 0xCC) else 0xCC101014.toInt()
    private val ART get() = if (lightTheme) (if (hasAlbumTint) mixColors(albumTint, Color.BLACK, 0.06f) or 0xFF000000.toInt() else 0xFFE9E9F0.toInt()) else if (hasAlbumTint) mixColors(albumDark, Color.BLACK, 0.20f) or 0xFF000000.toInt() else 0xFF181820.toInt()
    private val LINE get() = if (lightTheme) (if (hasAlbumTint) 0x1F000000 else if (UiMode.classic) 0x1A000000 else 0xCCE1E1EC.toInt()) else if (hasAlbumTint) withAlpha(mixColors(albumDark, Color.WHITE, 0.10f), 0xCC) else 0xCC292932.toInt()
    /**
     * Veil over the blurred cover. Hifi 2.22: neutral in both themes (black 70% in Dark, white in Light; Light adds [BackdropBlur.lightVeilAlpha] over a black cover),
     * never the accent colour: the cover colour shows only in the blur itself, the accent only in surfaces, buttons and progress.
     */
    private fun backdropVeil(): Int = if (lightTheme) 0xD0FFFFFF.toInt() else 0xD0000000.toInt()
    private val WHITE get() = if (UiMode.classic) (if (lightTheme) Color.BLACK else playerInk) else if (lightTheme) 0xFF171720.toInt() else playerInk
    // Hifi 1.22: Light grey text 0xFF686875 -> 0xFF484855 (darker). Dark is unchanged (0xFFA4A4B2).
    // Hifi 3.0 simplified 9: secondary text and icons are no longer fixed greys (they were made for a neutral surface and turned unreadable on a coloured veil).
    // They are the main ink (white / near-black) mixed into the veil colour: text 75%, icons 65%, pushed towards the full ink until the WCAG contrast against
    // the veil colour reaches 4.5 (text) / 3.0 (icons).
    private val ICON_SOFT get() = if (UiMode.classic) (if (lightTheme) Color.BLACK else Color.WHITE) else readableInk(0.65f, 3.0)
    private val MUTED get() = if (UiMode.classic) (if (lightTheme) 0xFF484848.toInt() else 0xFFA5A5A5.toInt()) else readableInk(0.75f, 4.5)
    /** Hifi 3.0 simplified 10: the "+" / "x" buttons in the lists have no background, so they are treated exactly like the icons (was a fixed grey 8E8E98). */
    private val ACTION_GREY get() = ICON_SOFT
    private var veilCacheFor: android.graphics.Bitmap? = null
    private var veilCache = 0
    private var veilCacheLight = false
    /** TINT: text and controls are checked against the strongest end of the gradient; other modes against the surface itself. */
    private fun tintDeep(): Int = if (UiMode.tint) BackdropBlur.gradientEnd(veilSurface(), lightTheme) else veilSurface()
    /** The colour behind the text = the dominant cover colour (the veil, 75% over the blur); white / black when there is no cover. */
    private fun veilSurface(): Int {
        val b = darkBackdropBitmap
        if (UiMode.classic) return if (lightTheme) Color.WHITE else Color.BLACK
        if (b !== veilCacheFor || lightTheme != veilCacheLight) { veilCacheFor = b; veilCacheLight = lightTheme; veilCache = (if (UiMode.tint) BackdropBlur.surfaceColor(b, lightTheme) else (BackdropBlur.veilColor(b, lightTheme) or 0xFF000000.toInt())) ?: 0 }   // Simplified Fusion 32: BLUR = the Hifi Fusion dark veil
        return if (veilCache == 0) (if (lightTheme) Color.WHITE else Color.BLACK) else veilCache
    }
    private fun readableInk(frac: Float, minContrast: Double): Int {
        val bg = tintDeep()
        val ink = if (lightTheme) 0xFF171720.toInt() else Color.WHITE
        var f = frac
        var c = mixColors(bg, ink, f)
        while (BackdropBlur.contrast(c, bg) < minContrast && f < 1f) { f = minOf(1f, f + 0.05f); c = mixColors(bg, ink, f) }
        return c or 0xFF000000.toInt()
    }
    /** A fixed signal colour (verdict green / orange) moved towards black (Light) or white (Dark) until it reads on the veil (up to contrast [minContrast]). */
    private fun readableSignal(base: Int, minContrast: Double): Int {
        val bg = tintDeep()
        val target = if (lightTheme) Color.BLACK else Color.WHITE
        var f = 0f
        var c = base
        while (BackdropBlur.contrast(c, bg) < minContrast && f < 0.9f) { f += 0.05f; c = mixColors(base, target, f) }
        return c or 0xFF000000.toInt()
    }
    private var pageRoot: LinearLayout? = null
    private var tabsPaletteDirty = false
    private var paletteVersion = 0   // Hifi 2.73 classic 120: counts palette changes; the kept Album grid is only reused when it was built / re-tinted with the current palette
    private var gridCachePalette = 0
    private var playerRetintPending = false   // the player's own views are re-tinted when Now Playing is left; everything else is re-tinted while Now Playing is idle
    private var buildingUi = false
    private val themers = java.util.WeakHashMap<View, MutableList<(View) -> Unit>>()
    private var albumGridColumns = 2
    // Library thumbnails (Hifi 1.15: 512 px, full colour; ~1 MB each, so the cache holds about 60) and the album-detail covers.
    private val bitmapArtworkCache = object : android.util.LruCache<String, android.graphics.Bitmap>(64 * 1024 * 1024) {
        override fun sizeOf(key: String, value: android.graphics.Bitmap): Int = value.byteCount
    }
    // Now Playing covers (Hifi 1.44: up to NOW_PLAYING_COVER_PX = 1440 px (the screen width), ARGB_8888 = up to ~8 MB each; the cover is fitted to the width
    // at screen size). Kept apart from the thumbnails so the prefetch of neighbouring covers can no longer be evicted by (or evict) the library grid.
    private val playerArtworkCache = object : android.util.LruCache<String, android.graphics.Bitmap>(48 * 1024 * 1024) {
        override fun sizeOf(key: String, value: android.graphics.Bitmap): Int = value.byteCount
    }
    // 512 px copies used for the notification, MediaSession and lock screen (small Binder payload).
    private val notificationArtworkCache = object : android.util.LruCache<String, android.graphics.Bitmap>(8 * 1024 * 1024) {
        override fun sizeOf(key: String, value: android.graphics.Bitmap): Int = value.byteCount
    }
    private val noArtworkTracks = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())
    private val artworkDecodeLocks = java.util.concurrent.ConcurrentHashMap<String, Any>()
    private val artworkDiskDir by lazy { File(cacheDir, "player_art").apply { mkdirs() } }
    // Build 2.2: small (320 px) JPEG copies of the album-grid covers, so the grid paints from disk at start-up.
    private val thumbDiskDir by lazy {
        File(cacheDir, "thumbs").apply {
            mkdirs()
            // Hifi 1.15: grid thumbnails are 512 px now; the old 320 px files (and "no cover" markers) are dropped once and rebuilt sharp.
            val prefs = getPreferences(MODE_PRIVATE)
            if (prefs.getInt("thumb_px", 0) != THUMB_PX) {
                listFiles()?.forEach { it.delete() }
                prefs.edit().putInt("thumb_px", THUMB_PX).apply()
            }
        }
    }
    // Build 2.2: every library scan gets a number; a result from an older scan is dropped.
    private var scanGeneration = 0
    @Volatile private var backgroundScanRunning = false
    private var lastBackgroundScanAt = 0L
    private var visibleTrackLimit = 80
    private val artworkExecutor = Executors.newFixedThreadPool(2)
    // Coalesce duplicate thumbnail requests when grid cells are rebuilt after album expansion.
    private val artworkTargetsInFlight = mutableMapOf<String, MutableList<java.lang.ref.WeakReference<ImageView>>>()
    // Keep current-player artwork independent of the library thumbnails backlog.
    private val playbackArtworkExecutor = Executors.newSingleThreadExecutor()
    // Neighbour prefetch and disk writes run at background priority and never delay the current cover.
    private var prefetchToken = 0
    private val artworkBackgroundExecutor = Executors.newSingleThreadExecutor { r ->
        Thread({
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) } catch (_: Throwable) { }
            r.run()
        }, "g6-art-bg")
    }
    private val metadataExecutor = Executors.newFixedThreadPool(2)
    private val artworkBytesCache = java.util.Collections.synchronizedMap(java.util.LinkedHashMap<String, ByteArray>(16, 0.75f, true))
    private val diagnosticEvents = java.util.Collections.synchronizedList(mutableListOf<String>())
    private lateinit var scanProgress: ProgressBar
    private lateinit var scanProgressText: TextView
    private lateinit var albumScanSummary: TextView
    private lateinit var audioInfoInline: TextView
    private lateinit var audioStatusInline: TextView
    private var sourceFormat: String? = null
    private lateinit var playerPanel: FrameLayout
    private lateinit var libraryPanel: LinearLayout
    private lateinit var songsPanel: LinearLayout
    private lateinit var songRows: LinearLayout
    private lateinit var songSearchInput: EditText
    private var songSearchQuery = ""
    private lateinit var settingsPanel: LinearLayout
    private lateinit var queueRows: LinearLayout
    // Hifi 3.0 simplified 27: the FULL queue page (swipe up on the Clear / album row of Now Playing): overlay over the page, its own list, header "Queue" + Clear
    private var frontZoneTopPx = 0   // simplified 116: top of the queue box on Now Playing, counted from the bottom of the screen (the drop zone of a lifted cover)
    private var queueStageRef: View? = null
    private var queueContentStageRef: View? = null
    private var currentPage = "player"
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var albumView: TextView
    private lateinit var playView: ImageView
    private var pendingLogDots: View? = null
    private var playBoxView: PlayBoxView? = null
    private lateinit var statusView: TextView
    private lateinit var seek: SeekBar
    private lateinit var elapsed: TextView
    private lateinit var duration: TextView
    private lateinit var playerBottomDock: LinearLayout
    private lateinit var prevView: ImageView
    private lateinit var nextView: ImageView
    private lateinit var artPlaceholder: TextView
    private lateinit var librarySummary: TextView
    // Hifi 1.4: page header (title left, gear right), floating settings window (2.15: no swipe between pages any more).
    private lateinit var headerTitle: TextView
    private var pageContentView: View? = null
    // Hifi 1.39: slide left on Now Playing goes to Album (the mini player rises from the bottom); slide right on Album, tapping the mini player, Back and play actions slide back to Now Playing.
    private var pageAnimToken = 0   // Hifi 1.39: a newer page slide makes the end action of an older one do nothing
    private var headerGear: View? = null
    private var headerBar: View? = null
    private var headerInset = 0
    /** Hifi 2.73 classic 60: "Choose music folder" lives on the empty Album page: first start (no folder yet) or a folder with no playable songs. */
    private var libraryNeedsFolder = false
    private var autoNextAlbum = true   // Hifi 2.73 classic 61: the next album follows only after "Play album"; saved in preferences
    private var headerBack: View? = null   // Hifi 2.73 classic 25 / 2.80
    private var themeIconView: ImageView? = null   // Hifi 2.11: theme / queue / album row under the controls
    private var albumIconView: ImageView? = null
    private var queueFullAlbumIcon: ImageView? = null
    private val clearButtons = ArrayList<View>()   // simplified 33: both Clear buttons (Now Playing + queue page) follow the cover colour at the same moment
    private var queueRowsSig = Int.MIN_VALUE
    private var pageScroll: ScrollView? = null
    private var listScrollY = 0
    private var albumSwapToken = 0   // Hifi 2.73 classic 90: cancels an unfinished grid <-> album fade
    private var albumPageScrollY = 0   // Hifi 2.73 classic 82: where the opened album page was, so it stays there after Now Playing
    private var restoringScroll = false
    private var queueMiniHost: FrameLayout? = null   // simplified 48: the host of the Album tab's queue section (it replaced the mini player card)
    private var queueSectionView2: View? = null
    private val ALBUM_STRIP_GAP_DP = 9   // simplified 82
    private val MINI_H_DP = 89                  // simplified 88: 80 -> 66 (outline 68 -> 54dp, about 20% lower): art 42 + 12 + 12 (6dp gap + 6dp padding above and below the outline card); simplified 80: art 52 + 14 + 14
    private var lastQueueCurrent = -1
    private var albumBackBtn: View? = null          // simplified 52: the album tab's button back to Now Playing (floats above the queue, NOT part of it)
    private var emptyAreaView: FrameLayout? = null   // simplified 176: the rounded empty-queue marker on the front layer
    private var frontClearBtn: View? = null          // simplified 113: Clear on the front queue (Now Playing), right of the swipe handler
    /** simplified 48: height of the Album tab's queue host = the Now Playing queue section from its top to the screen bottom (the section itself reaches 4dp below, like on Now Playing). */
    /** simplified 58: from the old section top to the top of the LIST (pad 10 + handle row 11 + gap 10): the universal queue is only the list now; handlers belong to the pages. */
    private val LIST_TOP_DP = 26   // simplified 85: 31 -> 26: the list rises 5dp towards the handler (the full page keeps its look: see FULL_LIST_DROP_DP and its list margin)
    /** simplified 95: the mini bar (box / mini player) sits at the bottom, above the navigation bar, in front of everything. Its outline top (from the screen bottom), and the real queue host: ONE next-song row above the bar, the rest runs behind it and fades. */
    private val QUEUE_ABOVE_BAR_DP = 46 + GROUP_RISE_DP + 12   // simplified 144: the queue area is 12dp longer at the bottom (its top stays)
    private fun barOutlineTopPx() = bottomInsetPx + dp(MINI_H_DP) - dp(6)
    /** simplified 141b: the queue list sits between the progress and the controls: its host is only as tall as the visible list (1.5 rows); its bottom = the bottom of the placeholder in the dock (measured, queueHostBottomPx). */
    private fun queueHostHeight() = dp(QUEUE_ABOVE_BAR_DP + 32)   // the list area starts at the top of the old handle; it is the only queue area, fully scrollable
    private var queueHostBottomPx = 0
    private fun albumQueueHostHeight() = realQueueBase() + dp(6) + bottomInsetPx - dp(LIST_TOP_DP)
    /** simplified 50: the content of the queue (header + list) sits QUEUE_DROP_DP lower inside the section, the cut above it stays; the controls came down by the same amount, so the placeholder in the dock is that much shorter. */
    private val QUEUE_DROP_DP = 10
    private val CONTROL_UP_DP = 4 + GROUP_RISE_DP   // simplified 72: controls 4dp higher: the title group, More album and the list stay exactly where they were (the 4dp go to the gap below the controls)
    private val QUEUE_SHRINK_DP = 30   // simplified 79: queue group (list + handler row + arrow) 10dp lower: the queue area is 10dp smaller, its bottom stays, everything above follows (Android 9 has no gesture area at the bottom)   // simplified 61: 8 -> 12 (another 4dp); 60: 8, 59: 4; was simplified 60: 4 -> 8 (another 4dp); 59: 4
    private val SECTION_SHRINK_DP = 34 - 11   // the freed 23dp: the cut above the queue moves down by this much (the list itself stays where it is)
    private val CONTROL_DROP_DP = 14   // simplified 53: controls 12dp lower than 51 (half of the way the queue top came down); 51: 2dp; simplified 51: the controls are only 2dp lower than in 49 (50: 10dp): they sit in the middle between the info line and the Clear row
    private fun realQueueBase() = queueSectionBasePx + dp(CONTROL_DROP_DP) - dp(SECTION_SHRINK_DP)
    private var scrollFadeHost: EdgeCutLayout? = null
    private var queueSectionView: View? = null
    private var handlerLiftDTop = 0               // px: top of the list minus the centre of the handler text, measured on Now Playing
    /** simplified 78: how far above the top of the list the mini player's bottom edge sits (the mini player rises by the handler row). */
    private fun handlerLiftPx() = handlerLiftDTop + dp(22) + dp(2) - dp(4)   // simplified 83: the mini player / box sit 4dp closer to the handler
    private var liftRetries = 0
    private var liftRetryPending = false
    private fun updateHandlerLift() {
        val sec = queueSectionView; val host = queueMiniHost; val pc = pageContentView
        val stgM = queueContentStageRef
        // simplified 152: a measure skipped while the page is still sliding / fading in (or while the theme was rebuilt) used to be lost: nothing laid out again afterwards, so the list stayed
        // where the other page had put it (touching the progress bar) until the next album change. Now it tries again shortly, until the page has settled.
        if (sec != null && host != null && stgM != null && currentPage == "player" && pc != null && (pc.translationX != 0f || pc.alpha < 0.99f || sec.height <= 0 || stgM.height <= 0)) {
            if (!liftRetryPending && liftRetries++ < 25) { liftRetryPending = true; handler.postDelayed({ liftRetryPending = false; updateHandlerLift() }, 80) } else if (liftRetries >= 25) liftRetries = 0
        } else liftRetries = 0
        if (sec != null && host != null && stgM != null && sec.height > 0 && stgM.height > 0 && currentPage == "player" && (pc == null || (pc.translationX == 0f && pc.alpha >= 0.99f))) {
            val a = IntArray(2); val b = IntArray(2)
            sec.getLocationOnScreen(a); stgM.getLocationOnScreen(b)
            val bm = (b[1] + stgM.height) - (a[1] + sec.height)   // distance from the bottom of the placeholder to the bottom of the stage
            if (bm in 0..dp(700)) queueHostBottomPx = bm
        }
        updateBarBackdrop()
        val hostH = queueHostHeight()
        (host?.layoutParams as? FrameLayout.LayoutParams)?.let { hl -> if (hl.bottomMargin != queueHostBottomPx) { hl.bottomMargin = queueHostBottomPx; host?.layoutParams = hl } }
        frontZoneTopPx = queueHostBottomPx + hostH   // simplified 145: the whole queue area (from the top of the old handle down to its fade) is the drop zone
        syncFrontClear()
        syncEmptyArea()
        for (bar in listOfNotNull<View>(albumStrip)) (bar.layoutParams as? FrameLayout.LayoutParams)?.let { bl -> if (bl.bottomMargin != bottomInsetPx) { bl.bottomMargin = bottomInsetPx; bar.layoutParams = bl } }   // simplified 95
        val sig = (hostH + queueHostBottomPx) * 1000
        if (sig != liftSig) {
            liftSig = sig
            if (::libraryPanel.isInitialized) libraryPanel.setPadding(dp(4), dp(12), dp(4), dp(7))   // simplified 117: bottom gap = the top gap (6 + 7 + the last row's own 5 = 18dp)
            updateBottomFade()
        }
    }
    /** simplified 97: places the backdrop of the mini bar (full stage size, from the stage top) and the rounded shape of the bar; runs after every layout change (the header height differs between the pages). */
    private fun updateBarBackdrop() {
        val bb = barBackdrop ?: return
        val st = queueStageRef; val cs = queueContentStageRef
        if (st == null || cs == null || st.height <= 0 || cs.height <= 0) return
        val a = IntArray(2); val c = IntArray(2); st.getLocationOnScreen(a); cs.getLocationOnScreen(c)
        val lp = bb.layoutParams as FrameLayout.LayoutParams
        val top = if (bb.parent === st) 0 else a[1] - c[1]   // simplified 104: the panel lives in the stage now
        if (lp.height != st.height || lp.topMargin != top) { lp.height = st.height; lp.topMargin = top; bb.layoutParams = lp }
        albumPopupBg?.let { pb ->
            val q = pb.layoutParams as FrameLayout.LayoutParams
            val mt = -((albumPopup?.layoutParams as? FrameLayout.LayoutParams)?.topMargin ?: 0)
            if (q.width != st.width || q.height != st.height || q.leftMargin != 0 || q.topMargin != mt) { q.width = st.width; q.height = st.height; q.leftMargin = 0; q.topMargin = mt; pb.layoutParams = q }
        }
        (albumPopup?.layoutParams as? FrameLayout.LayoutParams)?.let { q -> val want = bottomInsetPx + dp(MINI_H_DP); if (q.bottomMargin != want) { q.bottomMargin = want; albumPopup?.layoutParams = q } }
        // bar slot: bottom = contentStage bottom - inset; the shape is inset 6dp at the top and bottom (as the outline)
        val slotBottom = (cs.bottom - cs.top) - bottomInsetPx + (c[1] - a[1])
        val bt = (slotBottom - dp(MINI_H_DP) + dp(6)).toFloat(); val bbm = (slotBottom - dp(6)).toFloat()
        if (bb.barTop != bt || bb.barBottom != bbm) { bb.barTop = bt; bb.barBottom = bbm; bb.invalidate() }
    }
    private var liftSig = Int.MIN_VALUE
    private var topInfoView: View? = null
    private var queueScrollView: ScrollView? = null
    private var queueSectionBasePx = 0
    /**
     * Hifi 3.0 simplified 15: the queue list reaches down to the bottom of the screen like the Album list does: the section grows by the dock paddings (10dp) + the
     * navigation bar and gives the same room back as a negative bottom margin, so nothing above it moves. The bottom fade runs from 24dp above the old bottom edge to the
     * MIDDLE of the navigation bar (as on the Album tab, Hifi 1.81); the last row can be scrolled clear of the fade.
     */
    private fun updateQueueExtent() {
        val section = queueSectionView ?: return   // the placeholder in the Now Playing dock: same size as before, the real section is drawn above it
        val lp = section.layoutParams as? LinearLayout.LayoutParams ?: return
        if (lp.height != queueSectionBasePx + dp(12) || lp.bottomMargin != 0) {   // simplified 141b: the placeholder sits between the progress and the controls: no overlap with the bar any more   // simplified 144: +12dp at the bottom
            lp.height = queueSectionBasePx + dp(12); lp.bottomMargin = 0
            section.layoutParams = lp
        }
        // the real (only) queue section, over both pages
        val s2 = queueSectionView2; val h2 = queueMiniHost
        if (s2 != null && h2 != null) {
            val lp2 = s2.layoutParams as? FrameLayout.LayoutParams
            if (lp2 != null && lp2.height != queueHostHeight() + dp(4)) { lp2.height = queueHostHeight() + dp(4); s2.layoutParams = lp2 }
            val hl = h2.layoutParams as? FrameLayout.LayoutParams
            if (hl != null && hl.height != queueHostHeight()) { hl.height = queueHostHeight(); h2.layoutParams = hl }
            queueScrollHost?.configureFade(true, dp(4) + dp(28), dp(4))   // simplified 103: the fade (28dp) ends 4dp above the outline of the mini bar; nothing of the list shows around or under the bar   // simplified 96: back to the old cut down to the bottom edge; the bar's solid panel covers the rest   // simplified 51: gone exactly at the bottom edge of the screen (the section reaches 4dp below it), not at the middle of the navigation bar
            if (::queueRows.isInitialized) queueRows.setPadding(0, 0, 0, dp(36))
            updateHandlerLift()   // simplified 78: mini player + album list end above the handler row (the lift is measured)
        }
    }

    /** simplified 113: the front Clear shows on Now Playing when something waits after the playing track. */
    private fun syncFrontClear() {
        val b = frontClearBtn ?: return
        b.visibility = if (playbackOrder.size > 1) View.VISIBLE else View.INVISIBLE   // simplified 176: INVISIBLE keeps previous / next where they are
    }

    /** simplified 176: the empty-queue marker lives on its own layer behind the controls (outside the list, so no fade cuts it): from the top of the list window down to the bottom of the play box. */
    private fun syncEmptyArea() {
        val ov = emptyAreaView ?: return
        val onPlayer = currentPage == "player"
        val empty = playbackQueue.none { it in tracks.indices }
        ov.visibility = if (empty && onPlayer) View.VISIBLE else View.GONE
        if (::queueRows.isInitialized) for (i in 0 until queueRows.childCount) queueRows.getChildAt(i).let { if (it.tag == "emptyHint") it.visibility = if (onPlayer) View.GONE else View.VISIBLE }
        if (ov.visibility != View.VISIBLE) return
        val stg = queueContentStageRef; val pb = playBoxView; val lst = queueScrollHost
        if (stg == null || pb == null || lst == null || stg.height <= 0 || pb.height <= 0 || lst.height <= 0) return
        val a = IntArray(2); val b = IntArray(2); val c = IntArray(2)
        pb.getLocationOnScreen(a); stg.getLocationOnScreen(b); lst.getLocationOnScreen(c)
        val gap = dp(17)   // simplified 178: measured on the screen: play box bottom -> mini bar cover top = 17dp, so the area ends 17dp above the play box
        val top = c[1] - b[1]; val h = (a[1] - b[1] - gap) - top
        if (h <= 0) return
        val lp = ov.layoutParams as FrameLayout.LayoutParams
        if (lp.topMargin != top || lp.height != h) { lp.topMargin = top; lp.height = h; ov.layoutParams = lp }
    }

    private fun restyleClearButtons() {
        for (b in clearButtons) { (b as? TextView)?.setTextColor(accentColor); (b as? ImageView)?.setColorFilter(accentColor) }   // simplified 181: the x has the accent colour like previous / next
        for (b in clearButtons) b.background = RippleDrawable(rippleTint(0x30),
            GradientDrawable().apply { shape = if (UiMode.classic) GradientDrawable.RECTANGLE else GradientDrawable.OVAL; setColor(selectedHighlight()) },   // simplified 182: the see-through colour of the playing track
            GradientDrawable().apply { shape = if (UiMode.classic) GradientDrawable.RECTANGLE else GradientDrawable.OVAL; setColor(Color.BLACK) }).also { if (UiMode.classic) it.radius = dp(60) }   // simplified 176: round box, plain round ripple
    }

    private var rowRemoving = false
    private var enterUntil = 0L
    private var enterPending = false
    private var enterFresh = 0
    private val enterPreDraw = object : android.view.ViewTreeObserver.OnPreDrawListener {
        override fun onPreDraw(): Boolean {
            if (!enterPending) { queueRows.viewTreeObserver.removeOnPreDrawListener(this); return true }
            if (!queueRows.isShown || queueRows.width <= 0 || queuePlayingMarks.isEmpty()) return true
            enterPending = false
            queueRows.viewTreeObserver.removeOnPreDrawListener(this)
            val w = resources.displayMetrics.widthPixels.toFloat()
            val from = (queuePlayingMarks.size - enterFresh).coerceAtLeast(0)
            val step = minOf(30L, 300L / queuePlayingMarks.drop(from).take(14).size.coerceAtLeast(1))
            queuePlayingMarks.forEachIndexed { i0, m ->
                if (i0 < from) return@forEachIndexed
                val i = i0 - from
                val d = minOf(i, 14) * step
                if (i < 14) m.row.translationX = w
                m.row.alpha = 0f
                m.row.animate().translationX(0f).alpha(1f).setStartDelay(d).setDuration(360).setInterpolator(SOFT_LAND).start()
            }
            return true
        }
    }
    private var lastRenderedQueue: List<Int>? = null   // simplified 183: to tell which rows are new (they slide in)
    private var clearAnimating = false
    /** simplified 179: Clear queue = every row slides out to the right one after the other (like "clear all" of the notifications), then the list is emptied. */
    private fun clearQueueNow() {
        if (clearAnimating) return
        val rows = if (::queueRows.isInitialized) (0 until queueRows.childCount).map { queueRows.getChildAt(it) }.filter { it.tag != "emptyHint" } else emptyList()
        if (rows.isEmpty()) { clearQueueDone(); return }
        clearAnimating = true
        val step = minOf(30L, 250L / rows.size)
        rows.forEachIndexed { i, r -> r.animate().translationX(queueRows.width.toFloat()).alpha(0f).setStartDelay(i * step).setDuration(180).setInterpolator(SOFT_LAND).start() }
        handler.postDelayed({ clearAnimating = false; clearQueueDone() }, (rows.size - 1) * step + 200)
    }

    private fun clearQueueDone() {
        playbackQueue = emptyList()
        playbackOrder = if (currentIndex in tracks.indices) listOf(currentIndex) else emptyList()
        persistQueueState()
        renderQueueRows()
        Toast.makeText(this, "Queue cleared.", Toast.LENGTH_SHORT).show()
    }










    /** simplified 97: the solid blurred fill of the mini bar: the app backdrop (held still, full stage size) shown ONLY inside the rounded shape of the bar's outline; around and below it the lists stay visible. */
    private inner class BarBackdropView(context: Context) : View(context) {
        var barTop = 0f
        var barBottom = 0f
        private val erase = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT); color = -0x1000000 }
        private val rect = android.graphics.RectF()
        private val outside = android.graphics.Path()
        override fun draw(canvas: android.graphics.Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            if (h <= 0f || barBottom <= barTop) return
            val save = canvas.saveLayer(0f, 0f, w, h, null)
            super.draw(canvas)
            rect.set(dp(18).toFloat(), barTop, w - dp(18), barBottom)
            outside.reset(); outside.fillType = android.graphics.Path.FillType.EVEN_ODD
            outside.addRect(0f, 0f, w, h, android.graphics.Path.Direction.CW)
            outside.addRoundRect(rect, dp(16).toFloat(), dp(16).toFloat(), android.graphics.Path.Direction.CW)
            canvas.drawPath(outside, erase)   // everything outside the bar's rounded shape is erased
            canvas.restoreToCount(save)
        }
        override fun onTouchEvent(event: MotionEvent): Boolean = event.y >= barTop && event.y <= barBottom && event.x >= dp(18) && event.x <= width - dp(18)
    }
    private var barBackdrop: BarBackdropView? = null
    private var albumPopup: FrameLayout? = null     // simplified 98: the opened album is a floating rounded window above the mini bar
    private var albumPopupBg: View? = null
    private var albumScrim: View? = null

    /** simplified 98: the floating album window: its content is clipped to the rounded shape of the outline (16dp from the sides, 6dp from the top and bottom, radius 16). */
    private inner class AlbumPopupView(context: Context) : FrameLayout(context) {
        private val shape = android.graphics.Path()
        private val r = android.graphics.RectF()
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.x < dp(18) || ev.x > width - dp(18) || ev.y < dp(8) || ev.y > height - dp(8)) {   // simplified 99: outside the rounded window = Back
                if (ev.actionMasked == MotionEvent.ACTION_UP) slideToPage("player", slideX = -1)
                return true
            }
            return super.dispatchTouchEvent(ev)
        }
        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            r.set(dp(18).toFloat(), dp(8).toFloat(), width - dp(18).toFloat(), height - dp(8).toFloat())
            shape.reset(); shape.addRoundRect(r, dp(16).toFloat(), dp(16).toFloat(), android.graphics.Path.Direction.CW)
            val n = canvas.save()
            canvas.clipPath(shape)
            super.dispatchDraw(canvas)
            canvas.restoreToCount(n)
        }
    }

    private fun openAlbumPopup() {
        val p = albumPopup
        val token = ++pageAnimToken
        pageContentView?.animate()?.cancel()
        show("library")
        updateBarBackdrop()
        if (p == null) return
        p.animate().cancel()
        p.pivotX = resources.displayMetrics.widthPixels / 2f; p.pivotY = resources.displayMetrics.heightPixels * 0.9f
        p.alpha = 0f; p.scaleX = 0.9f; p.scaleY = 0.9f; p.translationY = dp(40).toFloat()
        p.animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(260L).setInterpolator(android.view.animation.OvershootInterpolator(0.7f)).start()
    }

    private fun closeAlbumPopup() {
        val p = albumPopup
        val token = ++pageAnimToken
        if (p == null || currentPage != "library") { show("player"); return }
        p.animate().cancel()
        p.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).translationY(dp(28).toFloat()).setDuration(150L).setInterpolator(android.view.animation.AccelerateInterpolator())
            .withEndAction {
                if (token != pageAnimToken) return@withEndAction
                show("player")
                p.alpha = 1f; p.scaleX = 1f; p.scaleY = 1f; p.translationY = 0f
            }.start()
    }





    private var queueScrollHost: EdgeCutLayout? = null   // simplified 14: the queue list under the Now Playing controls
    private var playerTitleRow: View? = null
    private var playerCoverView: NowPlayingCoverView? = null   // Hifi 1.43: the clear cover behind the Now Playing page (and its header)
    private var playerCoverBitmap: android.graphics.Bitmap? = null
    // Hifi 2.73 classic 119: the Album grid is kept alive while an album page is open (no rebuild when coming back), and the grouping / ordering is computed once per library
    private var gridCacheView: LinearLayout? = null
    private var gridCacheTracks: List<Track>? = null
    private var gridCacheLight = false
    private var gridCacheClassic = false
    private val gridCacheDots = ArrayList<View>()
    private var groupCacheTracks: List<Track>? = null
    private var groupCacheGrouped: Map<String, List<IndexedValue<Track>>> = emptyMap()
    private var groupCacheAlbums: List<String> = emptyList()
    private var groupCacheNames: Map<String, Pair<String, String>> = emptyMap()
    private val albumDots = ArrayList<View>()   // Hifi 2.73 classic 89: the 3-dot buttons of the Album grid (round touch area, centred on the marks, reaching ~10dp beyond the cell edge)
    private var classicCoverBox: ImageView? = null   // Hifi 2.61: Classic only: rounded square cover (in colour) in the free space above the title
    private var hiResLogoView: ImageView? = null      // Hifi 1.44: Hi-Res logo above the queue button
    private var queueButton: ImageView? = null      // Hifi 1.37: the 3-line queue button next to the title
    private var queueDialog: AlertDialog? = null     // Hifi 1.37: the queue is a floating window
    private var bottomInsetPx = 0   // Hifi 1.18: real navigation-bar height, kept for the docked mini player
    private lateinit var albumRows: LinearLayout
    private val audioManager by lazy { getSystemService(AUDIO_SERVICE) as AudioManager }
    private val handler = Handler(Looper.getMainLooper())
    private var lastDepthVerdict = 0
    private var lastChecksumSerial = 0
    private val ticker = object : Runnable {
        override fun run() {
            // Keep frame-time work low on older devices: update playback position only.
            // Audio route inspection is event-driven elsewhere, not polled every half-second.
            // Build 1.65: the real-24-bit check needs a few seconds of audio; refresh the info line when its answer changes.
            val depthNow = DirectOutputState.depthVerdict()
            if (depthNow != lastDepthVerdict) { lastDepthVerdict = depthNow; refreshAudioInfo() }
            // Hifi 1.24: a whole track went through the MD5 check -> show the verdict once and keep it in the status line.
            val sumNow = DirectOutputState.checksumSerial
            if (sumNow != lastChecksumSerial) {
                lastChecksumSerial = sumNow
                refreshAudioInfo()   // the green / orange label follows the verdict; the details are in LOG AUDIO PATH (Hifi 1.40)
            }
            if (DirectOutputState.strictStopText.isNotEmpty()) {   // Hifi 1.29 / 1.34: a strict stop (check mismatch, another app took the audio)
                statusView.text = DirectOutputState.strictStopText
                DirectOutputState.strictStopText = ""
                pendingAutoplay = false
                syncPlaybackIcon(false)
            }
            if (prepared) player?.let { p ->
                persistPlaybackState(force = false)
                if (!seeking) {
                    val pos = try { p.currentPosition.toInt() } catch (_: Exception) { 0 }
                    if (seek.max != durationMs.coerceAtLeast(1)) seek.max = durationMs.coerceAtLeast(1)
                    if (!seeking && seek.progress != pos) seek.progress = pos.coerceIn(0, seek.max)
                    val label = time(pos)
                    if (elapsed.text.toString() != label) elapsed.text = label
                    val widgetNow = System.currentTimeMillis()
                    if (p.isPlaying && widgetNow - lastWidgetProgressUpdateAtMs >= 1000L) {
                        lastWidgetProgressUpdateAtMs = widgetNow
                        G6Widgets.refreshProgress(this@MainActivity, pos, durationMs)
                    }
                }
            }
            if (UiMode.tint) playerCoverView?.invalidate()   // Simplified Fusion 25: a seek or a restored position turns the disc while paused too
            handler.postDelayed(this, 350)
        }
    }
    private val wiredDisconnectCheck = Runnable {
        // AudioDeviceCallback can arrive before Android finishes updating its device list.
        // Recheck after a short debounce so a transient route handoff does not pause playback.
        val outputs = try { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) }
            catch (_: Exception) { emptyArray<AudioDeviceInfo>() }
        val wiredStillConnected = outputs.any {
            it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
        }
        if (!wiredStillConnected) {
            val p = player
            val wasScheduledToPlay = pendingAutoplay || p?.playWhenReady == true || p?.isPlaying == true
            if (wasScheduledToPlay) {
                pendingAutoplay = false
                PauseWatch.mark("PAUSE: JACK UNPLUGGED", "the wired headset was reported as disconnected")
                try { p?.pause() } catch (e: Exception) {
                    recordDiagnostic("WIRED_UNPLUG_PAUSE_FAILED", e)
                }
                syncPlaybackIcon(false)
                statusView.text = "Playback paused • headphone jack disconnected"
                recordDiagnostic("WIRED_UNPLUG_PLAYBACK_STOPPED action=pause preventSpeakerFallback=true")
                // Player.Listener publishes the paused state; do not rebuild the notification twice.
            }
        } else {
            recordDiagnostic("WIRED_UNPLUG_CHECK_CANCELLED wiredDeviceStillConnected=true")
        }
    }
    private var routeCheckFirstDemoted = false
    private fun checkRouteAfterPlug(second: Boolean) {
        try {
            val p = player
            val playing = p != null && p.playWhenReady && p.isPlaying
            val demoted = if (playing) DirectAudioOutput.liveRouteIfDemoted() else null
            if (!second) {
                routeCheckFirstDemoted = demoted != null
                if (demoted != null) recordDiagnostic("ROUTE_CHECK_AFTER_PLUG first=demoted route=$demoted")
                return
            }
            if (demoted != null && routeCheckFirstDemoted) {
                DirectOutputState.log("Route left DIRECT after the headset was plugged in: $demoted")
                PauseWatch.mark("PAUSE: ROUTE LEFT DIRECT", "after the headset was plugged in the track sits on a mixer thread: $demoted")
                try { p?.pause() } catch (e: Exception) { recordDiagnostic("ROUTE_CHECK_PAUSE_FAILED", e) }
                syncPlaybackIcon(false)
                statusView.text = "Playback paused • output left DIRECT, press play"
            } else if (routeCheckFirstDemoted) {
                recordDiagnostic("ROUTE_CHECK_AFTER_PLUG recovered=true")
            }
            routeCheckFirstDemoted = false
        } catch (_: Throwable) { }
    }
    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            val details = addedDevices.joinToString { describe(it) }
            recordDiagnostic("AUDIO_DEVICE_ADDED devices=" + details)
            val wiredAdded = addedDevices.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            }
            // A speaker-added event can accompany jack removal; it must not cancel the stop check.
            if (wiredAdded) {
                handler.removeCallbacks(wiredDisconnectCheck)
                // Hifi 2026-11-24: the info line said "NOT BIT-PERFECT • speaker" until the next pause/play because nothing refreshed it
                // when the headset was plugged in while playing (the dump showed the DIRECT track on the headphone all the time).
                handler.postDelayed({ try { refreshAudioInfo() } catch (_: Throwable) { } }, 400L)
                // Hifi 2.73 classic 130: the DIRECT track is only checked when it is opened. After a headset is plugged in while music plays, the route is
                // read again: still on DIRECT = nothing happens; on a mixer thread twice (0.4 s and 1.5 s after the plug) = pause with a log line.
                handler.postDelayed({ checkRouteAfterPlug(false) }, 400L)
                handler.postDelayed({ checkRouteAfterPlug(true) }, 1500L)
            }
        }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            val details = removedDevices.joinToString { describe(it) }
            recordDiagnostic("AUDIO_DEVICE_REMOVED devices=" + details)
            val wiredRemoved = removedDevices.any {
                it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
            }
            if (wiredRemoved) {
                recordDiagnostic("WIRED_UNPLUG_DETECTED debounceMs=120 action=verify-then-pause")
                handler.removeCallbacks(wiredDisconnectCheck)
                handler.postDelayed(wiredDisconnectCheck, 120L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Build 3.17: one launcher entry only; the theme comes from the saved preference (starting window is disabled).
        UiMode.refresh(this)
        val savedLightTheme = if (UiMode.classic) !UiMode.black else false   // Fusion: WHITE = light only; BLACK, BLUR and TINT (Simplified Fusion 31) = dark only
        setTheme(if (savedLightTheme) R.style.Theme_G6HiFiPlayer else R.style.Theme_G6HiFiPlayer_Dark)
        super.onCreate(savedInstanceState)
        // Hifi 3.0 simplified 13: a crash is written to a plain text file (Android/data/<app id>/files/crash.txt, readable with the file manager) before the app closes
        try {
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            val crashFile = java.io.File(getExternalFilesDir(null) ?: filesDir, "crash.txt")
            Thread.setDefaultUncaughtExceptionHandler { t, e ->
                try {
                    val sw = java.io.StringWriter(); e.printStackTrace(java.io.PrintWriter(sw))
                    crashFile.writeText(java.util.Date().toString() + "  thread=" + t.name + "\n" + sw.toString())
                } catch (_: Throwable) {}
                previous?.uncaughtException(t, e)
            }
        } catch (_: Throwable) {}
        AudioPathLog.init(this)   // Hifi 1.40
        lightTheme = savedLightTheme
        classicUi = false   // Hifi 3.0 blur 3: the Blur (Adaptive) look
        UiIcons.refresh(this)
        getPreferences(MODE_PRIVATE).let { BackdropBlur.restoreTint(it.getFloat("classic_tint_h", 0f), it.getFloat("classic_tint_k", 0f)) }   // Hifi 2.73 classic 14: first frame already has the last cover tint
        albumGridColumns = 2   // Hifi 2.73 classic 34 / 2.89: the column option is gone
        libraryNeedsFolder = getPreferences(MODE_PRIVATE).getString("music_tree_uri", null) == null
        autoNextAlbum = getPreferences(MODE_PRIVATE).getBoolean("auto_next_album", true)
        playerSurface = if (lightTheme) LIGHT_SURFACE else DARK_SURFACE
        playerInk = if (lightTheme) Color.BLACK else Color.WHITE
        // Fully transparent status bar; icon colour follows the page ink.
        applySystemBars()
        activeInstance?.let { previous ->
            previous.player?.let { oldPlayer -> previous.playerListener?.let { oldPlayer.removeListener(it) } }
            previous.playerListener = null
        }
        activeInstance = this
        pruneArtworkDiskCache()
        PlaybackKeepAliveService.setPlaybackStoppedCallback { MainActivity.onServicePlaybackStopped() }
        player = PlaybackKeepAliveService.existingPlayer()
        getPreferences(MODE_PRIVATE).getString("diagnostic_events", "")?.split("\n\n")?.filter { it.isNotBlank() }?.takeLast(300)?.let { synchronized(diagnosticEvents) { diagnosticEvents.addAll(it) } }
        volumeControlStream = AudioManager.STREAM_MUSIC   // Hifi 1.34: the volume keys always move the music volume, never the ringer
        buildUi(); audioManager.registerAudioDeviceCallback(deviceCallback, handler)
        PlaybackKeepAliveService.armExclusive(this) // Build 1.67: exclusive mode is always on; it follows the headphone jack
        createNotificationChannel()
        createMediaSession()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 303)
        refreshAudioInfo(); handler.post(ticker)
        getPreferences(MODE_PRIVATE).getString("music_tree_uri", null)?.let { savedTree ->
            restoreOrScanLibrary(Uri.parse(savedTree))
        }
    }

    private fun buildUi() {
        buildingUi = true
        // Hifi 2.20: the last blurred cover is saved on disk (about 96 px), so the splash and the player draw the real backdrop from the first frame.
        if (!startupSplashShown && darkBackdropBitmap == null) {
            try {
                val f = java.io.File(filesDir, "last_backdrop.png")
                if (f.isFile) darkBackdropBitmap = BitmapFactory.decodeFile(f.absolutePath)
            } catch (_: Throwable) { }
        }
        // Build 3.01: newly-created Now Playing artwork needs its Hi-Res foreground rebound after a theme rebuild.
        hiResBadgeShown = false
        darkDrawables.clear()
        // Classic theme: the page is transparent and the softened cover is drawn behind it (see DarkBackdropDrawable).
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.TRANSPARENT) }
        pageRoot = root
        val scroll = ScrollView(this).apply { clipToPadding = false; isFillViewport = true; overScrollMode = View.OVER_SCROLL_NEVER }
        pageScroll = scroll
        // Hifi 1.9: remember where the Album list was, so Back from an opened album (or returning from Now Playing) lands there.
        scroll.setOnScrollChangeListener { _, _, y, _, _ ->
            if (currentPage == "library" && !restoringScroll) { if (selectedAlbum == null) listScrollY = y else albumPageScrollY = y }
        }
        // Build 1.55: Now Playing is exactly as tall as the visible page, so the controls dock always sits at the bottom
        // (Adaptive and Classic). The old fixed "screen height - 150dp" guess could leave the dock at the top in Classic.
        scroll.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
            val viewport = bottom - top - scroll.paddingBottom
            if (viewport > 0 && ::playerPanel.isInitialized && playerPanel.minimumHeight != viewport) {
                playerPanel.minimumHeight = viewport
                playerPanel.requestLayout()
            }
        }
        val statusBarInset = resources.getIdentifier("status_bar_height", "dimen", "android").let { id -> if (id > 0) resources.getDimensionPixelSize(id) else dp(24) }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, 0) }
        playerPanel = TouchFrameLayout(this).apply {
            // Keep Now Playing swipe gestures on the artwork surface without stealing control touches.
            minimumHeight = (resources.displayMetrics.heightPixels - dp(150)).coerceAtLeast(dp(500))
        }
        // Hifi 2.73 classic 89: the 3-dot buttons of the Album grid react 10dp beyond their drawn area to the right as well (also over the page margin and the gap between albums);
        // the panel catches such a touch before the cells do and hands the whole gesture to the dots. Nothing is drawn differently.
        libraryPanel = object : LinearLayout(this) {
            private var dotsTarget: View? = null
            override fun onInterceptTouchEvent(ev: android.view.MotionEvent): Boolean {
                if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN && selectedAlbum == null) {
                    val loc = IntArray(2)
                    val hit = albumDots.firstOrNull { d ->
                        if (!d.isShown) return@firstOrNull false
                        d.getLocationOnScreen(loc)
                        ev.rawX >= loc[0] && ev.rawX <= loc[0] + d.width - dp(8) && ev.rawY >= loc[1] && ev.rawY <= loc[1] + d.height
                    }
                    if (hit != null) { dotsTarget = hit; return true }
                }
                return super.onInterceptTouchEvent(ev)
            }
            override fun onTouchEvent(ev: android.view.MotionEvent): Boolean {
                val target = dotsTarget ?: return super.onTouchEvent(ev)
                val loc = IntArray(2)
                target.getLocationOnScreen(loc)
                val copy = android.view.MotionEvent.obtain(ev)
                copy.setLocation((ev.rawX - loc[0]).coerceIn(0f, (target.width - 1).toFloat()), (ev.rawY - loc[1]).coerceIn(0f, (target.height - 1).toFloat()))
                target.dispatchTouchEvent(copy)
                copy.recycle()
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) dotsTarget = null
                return true
            }
        }.apply { orientation = LinearLayout.VERTICAL }
        songsPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        settingsPanel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        makePlayerPanel(); makeLibraryPanel(); makeSongsPanel(); makeMiniPlayer()
        if (::queueRows.isInitialized) renderQueueRows()   // Hifi 3.0 simplified 17: a theme change rebuilds the UI; refill the new queue list (a single chosen track was missing)
        songsPanel.setPadding(dp(18), statusBarInset + dp(8), dp(18), dp(8))
        settingsPanel.setPadding(0, statusBarInset + dp(6), 0, dp(8))
        val scanCard = card()
        scanCard.addView(text("MUSIC LIBRARY SCAN", 12f, MUTED, true))
        val scanButtons = buttonArea(false)
        scanButtons.addView(action("CHOOSE MUSIC FOLDER", true) { pickFolder() }, LinearLayout.LayoutParams(-1, dp(46)))
        scanCard.addView(scanButtons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        librarySummary = text("No folder has been scanned yet.", 12f, MUTED, false).apply { setPadding(0, dp(10), 0, 0) }
        scanCard.addView(librarySummary)
        settingsPanel.addView(scanCard)
        // Build 3.00: Light mirrors Dark composition; only backdrop veil and ink/surface palette invert.
        val themeCard = card()
        themeCard.addView(text("THEME", 12f, MUTED, true))
        val themeButtons = buttonArea()
        fillThemeButtons(themeButtons)
        themeCard.addView(themeButtons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })
        themeCard.addView(text("Classic look: plain theme colour with the cover in soft grey at the top. Accent comes from the cover.", 11f, MUTED, false).apply { setPadding(0, dp(8), 0, 0) })
        settingsPanel.addView(themeCard)
        // Build 1.44: Setting shows only the folder scan and the column option. The audio/file info panels
        // are still created (other code updates their text) but are no longer attached to the screen.
        content.addView(playerPanel)   // simplified 98: the album page lives in the floating album window (see the stage)
        // Hifi 1.44b: the Hi-Res logo hangs above the title row, so no ancestor may cut it (this was the clipped top edge in 1.44).
        content.clipChildren = false; content.clipToPadding = false; playerPanel.clipChildren = false; playerPanel.clipToPadding = false
        scroll.clipChildren = false; scroll.clipToPadding = false
        scroll.addView(content)
        pageContentView = content
        // Queue overlay is a sibling of the page scroll, not nested inside Now Playing.
        // This gives its internal ScrollView independent gesture ownership and stable height.
        val contentStage = FrameLayout(this).apply { clipChildren = false; clipToPadding = false }
        val fadeHost = EdgeCutLayout(this)
        fadeHost.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        scrollFadeHost = fadeHost
        // simplified 176: the empty-queue marker: behind the page (so the controls draw over it), outside the list (no fade cuts it)
        emptyAreaView = FrameLayout(this).apply {
            visibility = View.GONE
            themed { background = shape(selectedHighlight(), 16) }   // simplified 177: the see-through colour of the playing track
            addView(text("Drag an album here", 13f, MUTED, false).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-1, -1))
        }
        contentStage.addView(emptyAreaView, FrameLayout.LayoutParams(-1, dp(100), Gravity.TOP).apply { leftMargin = dp(22); rightMargin = dp(22) })
        contentStage.addView(fadeHost, FrameLayout.LayoutParams(-1, -1))
        queueContentStageRef = contentStage
        contentStage.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateBarBackdrop() }
        queueMiniHost?.let { contentStage.addView(it, FrameLayout.LayoutParams(-1, queueHostHeight(), Gravity.BOTTOM)) }
        barBackdrop = BarBackdropView(this).apply { background = newDarkDrawable().also { if (UiMode.classic) { it.classicBitmap = null; it.plain = true } }; visibility = View.GONE }   // simplified 96
        // simplified 104: the mini player is not on the screen any more (hidden since 98); the bar and its panel live in the stage, above the full queue page (see below)
        // simplified 98: the album window (above the queue, under the bar): scrim (a tap outside closes), the window: backdrop fill + scroll with the album page + the 1.5dp outline
        run {
            val scrim = View(this).apply { visibility = View.GONE; isClickable = true; setOnClickListener { slideToPage("player", slideX = -1) } }
            albumScrim = scrim
            val popup = AlbumPopupView(this).apply { visibility = View.GONE; isClickable = true }
            val bg = View(this).apply { background = newDarkDrawable().also { d -> if (UiMode.classic) { d.classicBitmap = null; d.plain = true } else d.windowColor = { floatingColor() } } }
            albumPopupBg = bg
            popup.addView(bg, FrameLayout.LayoutParams(dp(100), dp(100)))
            val ps = ScrollView(this).apply { clipToPadding = false; overScrollMode = View.OVER_SCROLL_NEVER; isVerticalScrollBarEnabled = false }
            ps.addView(libraryPanel, ViewGroup.LayoutParams(-1, -2))
            ps.setOnScrollChangeListener { _, _, y, _, _ -> if (currentPage == "library" && !restoringScroll && selectedAlbum != null) albumPageScrollY = y }
            popup.addView(ps, FrameLayout.LayoutParams(-1, -1).apply { leftMargin = dp(18); rightMargin = dp(18); topMargin = dp(8); bottomMargin = dp(8) })
            pageScroll = ps
            // simplified 158: the album window has no outline (0dp)

            albumPopup = popup
        }
        albumStrip?.let { (it.parent as? ViewGroup)?.removeView(it) }   // simplified 104: added to the stage below
        root.addView(makeHeaderBar(statusBarInset), LinearLayout.LayoutParams(-1, statusBarInset + dp(HEADER_H_DP)))
        root.addView(contentStage, LinearLayout.LayoutParams(-1, 0, 1f))
        val stage = FrameLayout(this).apply { setBackgroundColor(if (lightTheme) LIGHT_SURFACE else DARK_SURFACE) }
        stage.addView(View(this).apply { background = newDarkDrawable().also { it.topEase = true } }, FrameLayout.LayoutParams(-1, -1))
        // Hifi 1.43: Now Playing only: the cover itself, sharp, fills the top half of the screen behind the header and fades into the blurred backdrop.
        val coverView = NowPlayingCoverView(this).apply { light = lightTheme; bitmap = playerCoverBitmap; visibility = View.GONE }
        playerCoverView = coverView
        coverView.topInset = 0
        coverView.limitTop = statusBarInset   // simplified 127: the rounded cover starts 10dp under the status bar (same gap as the mini bar above the navigation bar)
        coverView.barLineProvider = {
            // Simplified Fusion 14: the progress bar moved down; the cover (and the info line under it) keeps its place, measured from the top of the queue
            val q = queueSectionView
            if (q == null || q.height <= 0) null else { val a = IntArray(2); val c = IntArray(2); q.getLocationInWindow(a); coverView.getLocationInWindow(c); a[1] - c[1] - dp(4) }
        }
        coverView.infoBaselineProvider = { if (!::audioInfoInline.isInitialized) null else audioInfoInline.baseline.takeIf { it > 0 } }
        coverView.surfaceProvider = { veilSurface() }
        coverView.hiRes = isHiResNow()
        coverView.durationProvider = { durationMs }
        coverView.positionProvider = { try { val p = player; if (p == null || durationMs <= 0) 0f else p.currentPosition.toFloat() / durationMs } catch (_: Exception) { 0f } }
        coverView.setPlaying(try { player?.isPlaying == true } catch (_: Exception) { false })
        coverView.post { playerBottomDock?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> coverView.invalidate() }; coverView.invalidate() }
        stage.addView(coverView, FrameLayout.LayoutParams(-1, -1))
        queueStageRef = stage
        installAlbumDrop(stage)
        stage.addView(root, FrameLayout.LayoutParams(-1, -1))
        pendingLogDots?.let { d -> stage.addView(d, stage.indexOfChild(root) + 1, FrameLayout.LayoutParams(dp(40), dp(44), Gravity.END or Gravity.TOP).apply { rightMargin = dp(SEEK_SIDE_PAD_DP) - dp(19); topMargin = dp(2) }) }
        // simplified 99: the album window reaches up to the status bar (it lives in the stage above the page, not in the content area); a tap outside it = Back
        // simplified 104: order in the stage: page, full queue page, the mini bar (panel + bar: it stays in front of the full queue page), then the album window (scrim + window: above the bar as before)
        barBackdrop?.let { stage.addView(it, FrameLayout.LayoutParams(-1, -1, Gravity.TOP)) }
        albumStrip?.let { stage.addView(it, FrameLayout.LayoutParams(-1, dp(MINI_H_DP), Gravity.BOTTOM).apply { bottomMargin = bottomInsetPx }) }   // simplified 95: the Now Playing box: bottom, in front of everything
        albumScrim?.let { stage.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        albumPopup?.let { stage.addView(it, FrameLayout.LayoutParams(-1, -1).apply { topMargin = statusBarInset + dp(4); bottomMargin = bottomInsetPx + dp(MINI_H_DP) }) }
        // Build 1.55: in Classic the page draws behind the (transparent) Android navigation bar; the app's own bottom bar
        // is lifted by the real bar height so its buttons stay tappable.
        stage.setOnApplyWindowInsetsListener { _, insets ->
            val bottomInset = insets.systemWindowInsetBottom
            // Hifi 1.5: the page runs down to the real navigation bar; the inset is only padding inside the scroller and queue.
            bottomInsetPx = (bottomInset - dp(4)).coerceAtLeast(0)   // simplified 128 (gap 12dp; 127 was 10dp): the mini bar (and everything tied to it) 6dp lower: gap under it 16 -> 10dp, like the gap above the cover
            if (scroll.paddingBottom != bottomInset) scroll.setPadding(0, 0, 0, bottomInset)
            updateBottomFade()
            updateQueueExtent()
            insets
        }
        var startupSplash: FrameLayout? = null
        var splashLogo: View? = null
        if (!startupSplashShown) {
            // Hifi 2.19: the splash is only the Hifi wave logo (white in Dark, dark in Light) over the SAME backdrop as the player (blurred last cover +
            // veil; it follows the player's backdrop updates, so it is the real background). The logo fades out and the controls appear on the unchanged background.
            val splash = FrameLayout(this).apply {
                background = newDarkDrawable()
                isClickable = true
                isFocusable = true
            }
            val splashLogoSide = (resources.displayMetrics.widthPixels * 1.12f).toInt()
            // Hifi 2.52: the splash is the new five-bar logo with "HIFI" under it (rounded letters, wide spacing), a single colour that follows the theme.
            val splashInk = if (lightTheme) 0xFF111114.toInt() else Color.WHITE
            val logo = ImageView(this).apply {
                setImageResource(R.drawable.ic_splash_wave)
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Hifi"
                setColorFilter(splashInk, android.graphics.PorterDuff.Mode.SRC_IN)   // Hifi 2.52: one colour = the theme ink (white in Dark, near-black in Light)
            }
            val logoGroup = FrameLayout(this)
            logoGroup.addView(logo, FrameLayout.LayoutParams(splashLogoSide, splashLogoSide, Gravity.CENTER))
            splashLogo = logoGroup
            splash.addView(logoGroup, FrameLayout.LayoutParams(-1, -1))
            stage.addView(splash, FrameLayout.LayoutParams(-1, -1))
            startupSplashShown = true
            startupSplash = splash
            startupSplashView = splash
        }
        setContentView(stage)
        startupSplash?.let { splash ->
            // Start the ~2-second minimum after the first frame is ready, then fade smoothly.
            stage.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (stage.viewTreeObserver.isAlive) stage.viewTreeObserver.removeOnPreDrawListener(this)
                    handler.postDelayed({
                        if (!isFinishing && !isDestroyed && splash.parent === stage) {
                            // Hifi 2.53: simple fade (no blur, no spread, no growing): the logo fades out, then the splash layer (same backdrop as the player) dissolves.
                            val ease = android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f)
                            splashLogo?.animate()
                                ?.alpha(0f)
                                ?.setDuration(300L)
                                ?.setInterpolator(ease)
                                ?.start()
                            splash.animate()
                                .alpha(0f)
                                .setStartDelay(80L)
                                .setDuration(420L)
                                .setInterpolator(ease)
                                .withEndAction { if (splash.parent === stage) stage.removeView(splash); startupSplashView = null }
                                .start()
                        }
                    }, 700L)
                    return true
                }
            })
        }
        stage.requestApplyInsets()
        buildingUi = false
        show("player"); renderLibrary(); restoreNowPlayingMetadata(); updateHiResBadges()
        warmUpArtwork()
    }

    /**
     * Hifi 2.73 classic 91: warm-up at start. While the splash / Now Playing shows, the saved thumbnails of the first albums are read from disk into the
     * memory cache (and the cover of the current track is decoded once), so the first switch to Albums does not have to read them while it fades in.
     * Runs on the artwork threads, never on the UI thread; it only fills caches, nothing is drawn.
     */
    private fun warmUpArtwork() {
        val list = tracks
        if (list.isEmpty()) return
        val firsts = list.distinctBy { it.folder }.take(16)
        val current = list.getOrNull(currentIndex)
        artworkExecutor.execute {
            try {
                for (t in firsts) {
                    if (isFinishing) return@execute
                    val key = "thumb:" + t.uri.toString()
                    if (bitmapArtworkCache.get(key) == null) loadThumbFromDisk(t)?.let { bitmapArtworkCache.put(key, it) }
                }
                current?.let { decodePlayerArtwork(it) }
            } catch (_: Throwable) { }
        }
    }


    /**
     * Rebind the selected track to newly-created Now Playing views after a UI/theme rebuild.
     * buildUi() recreates TextViews, so the live player can keep playing while its metadata
     * would otherwise be left blank.
     */
    private fun restoreNowPlayingMetadata() {
        if (!::titleView.isInitialized || !::artistView.isInitialized || !::albumView.isInitialized ||
            !::seek.isInitialized || !::elapsed.isInitialized || !::duration.isInitialized) return
        if (currentIndex !in tracks.indices) {
            if (player == null) {
                titleView.text = "Nothing playing"
                artistView.text = ""
                albumView.text = ""
                elapsed.text = "0:00"
                duration.text = "0:00"
                seek.max = 1
                seek.progress = 0
            }
            return
        }
        val track = tracks[currentIndex]
        titleView.text = track.title
        artistView.text = track.artist
        albumView.text = track.album
        updateAlbumStrip()
        val position = try { player?.currentPosition?.toInt()?.coerceAtLeast(0) ?: 0 } catch (_: Exception) { 0 }
        val liveDuration = try {
            player?.duration?.takeIf { it > 0L && it <= Int.MAX_VALUE }?.toInt()
        } catch (_: Exception) { null }
        if (liveDuration != null) durationMs = liveDuration
        seek.max = durationMs.coerceAtLeast(1)
        seek.progress = position.coerceIn(0, seek.max)
        elapsed.text = time(position)
        duration.text = time(durationMs)
        syncPlaybackIcon()
        loadArtwork(track)
    }


    /** Common typography, weight, theme-aware color and left edge for every page header. */
    private fun pageHeader(label: String, leftInsetDp: Int = 4) = text(
        label, 18f, WHITE, true
    ).apply {
        typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        setPadding(dp(leftInsetDp), 0, dp(8), 0)
    }

    /**
     * Explicit rounded progress track. The native SeekBar's minimumHeight does not change
     * its thin drawable on Android 9, and a custom ClipDrawable previously failed to render.
     */
    private class RoundedProgressDrawable(
        private val trackColor: Int,
        private val playedColor: Int,
        private val thicknessPx: Int,
        private val endColor: Int? = null   // Hifi 2.73 classic 19: played part = gradient from playedColor (pure theme colour) to this vivid cover colour
    ) : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val rect = android.graphics.RectF()

        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val thickness = thicknessPx.coerceAtLeast(1).coerceAtMost(b.height())
            val top = b.top + (b.height() - thickness) / 2f
            val bottom = top + thickness
            val radius = if (classicUi || UiMode.classic) 0f else thickness / 2f   // Hifi 2.72: flat square progress bar in Classic
            rect.set(b.left.toFloat(), top, b.right.toFloat(), bottom)
            paint.color = trackColor
            paint.alpha = android.graphics.Color.alpha(trackColor)
            canvas.drawRoundRect(rect, radius, radius, paint)
            val fraction = level.coerceIn(0, 10000) / 10000f
            val playedRight = b.left + b.width() * fraction
            if (playedRight > b.left) {
                rect.set(b.left.toFloat(), top, playedRight, bottom)
                paint.color = playedColor
                paint.alpha = android.graphics.Color.alpha(playedColor)
                if (endColor != null && playedRight - b.left > 1f) paint.shader = android.graphics.LinearGradient(b.left.toFloat(), 0f, playedRight, 0f, playedColor, endColor, android.graphics.Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, radius, radius, paint)
                paint.shader = null
            }
        }

        override fun onLevelChange(level: Int): Boolean {
            invalidateSelf()
            return true
        }

        override fun setAlpha(alpha: Int) { paint.alpha = alpha.coerceIn(0, 255); invalidateSelf() }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { paint.colorFilter = colorFilter; invalidateSelf() }
        @Suppress("DEPRECATION")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        override fun getIntrinsicHeight(): Int = thicknessPx
        override fun getIntrinsicWidth(): Int = -1
    }

    private fun makePlayerPanel() {
        // Build 2.0: Dark theme only. The page backdrop is shared (see DarkBackdropDrawable); Now Playing shows the cover in a small box.
        playerPanel.setBackgroundColor(Color.TRANSPARENT)

        artPlaceholder = text("", 22f, WHITE, true).apply {   // build 192: the big "NO MUSIC PLAYING" is gone, only "Nothing playing" (title) is left
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(20), dp(20), dp(220))
            themed { background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT) }
        }

        // Hifi 1.4: the header bar sits above the page, so the page itself needs no status-bar inset.
        val topInset = dp(4)
        // The "no cover" / "no music" label sits in the middle of the page above the controls.
        playerPanel.addView(artPlaceholder, FrameLayout.LayoutParams(-1, -1))

        // Build 1.44: no status-bar scrim. The system bar is fully transparent and the pages show their own surface.

        // Build 2.0: two single-line rows. Each one scrolls sideways (marquee) when it is wider than the screen.
        audioInfoInline = text("FLAC • — kHz → — kHz", 10f, MUTED, false).apply {
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END   // simplified 22: a too long line ends with ... instead of scrolling
            setPadding(0, 0, 0, 0)
            visibility = View.VISIBLE
        }
        audioStatusInline = text("BIT-PERFECT NOT CONFIRMED", 10f, MUTED, false).apply {
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.MARQUEE
            marqueeRepeatLimit = -1
            isSelected = true
            setPadding(0, 0, 0, dp(4))
            visibility = View.VISIBLE
        }
        // simplified 20: the audio path log opens with a single touch on the three dots at the top right (under the Hi-Res logo), no long press any more.
        // Hifi 1.41: the title is always exactly one line (a long title is cut with "..." at the queue button), the same padding as when a track
        // starts, and the artist is one line too, so the cover size and the positions of title, queue button and the rest never move.
        titleView = text("", 19f, WHITE, true).apply {
            setPadding(0, dp(2), 0, dp(1))
            // (no isSingleLine = false here: that call resets maxLines to "unlimited", which let long titles take 2+ lines in 1.37 - 1.41)
            minLines = 1; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            gravity = if (classicUi) Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL else Gravity.CENTER_VERTICAL or Gravity.START
            if (classicUi) textAlignment = View.TEXT_ALIGNMENT_CENTER
            background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }
        artistView = text("", 15f, MUTED, false).apply {
            minLines = 1; maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            if (classicUi) { gravity = Gravity.CENTER_HORIZONTAL; textAlignment = View.TEXT_ALIGNMENT_CENTER }
        }
        albumView = text("", 13f, MUTED, false).apply {
            setPadding(0, dp(2), 0, 0); maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            if (classicUi) { gravity = Gravity.CENTER_HORIZONTAL; textAlignment = View.TEXT_ALIGNMENT_CENTER }
        }
        // Hifi 1.48: the Hi-Res logo (24-bit tracks) sits on the right, level with the title / artist / album block (centred on its height); the text
        // always leaves room for it, so the lines never shift. The queue button moved to the bottom centre, below the info lines.
        val LOGO_DROP_DP = 6   // simplified 41: the title text starts ~8dp below its view top (padding + font space); logo and dots were at 2dp
        val logoSide = (resources.displayMetrics.widthPixels * 0.09f).toInt()
        val metadata = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(SEEK_SIDE_PAD_DP), 0, dp(SEEK_SIDE_PAD_DP) + (if (classicUi) 0 else logoSide + dp(10)), 0)
        }
        // Hifi 3.0 simplified 14: the theme icon and the queue icon are gone (the theme follows the cover; the queue is the list under the controls). Only the album icon is left.
        val albumIcon = ImageView(this).apply {
            setImageResource(UiIcons.pick(R.drawable.ic_row_album))
            imageTintList = ColorStateList.valueOf(ICON_SOFT)
            scaleType = ImageView.ScaleType.FIT_CENTER
            scaleY = -1f   // Hifi 3.0 blur 5: the rounded Blur icon is flipped as before (Hifi 2.70: Classic icon is already drawn the right way (no flip); Adaptive keeps the flip. Hifi 2.49: flipped top-bottom once, so the diagonal runs bottom-left to top-right like the stacked covers in the Album tab
        }
        albumIconView = albumIcon
        val albumBtn = FrameLayout(this).apply {
            contentDescription = "Albums"
            isClickable = true; isFocusable = true
            setOnClickListener { slideToPage("library", slideX = 1) }   // Hifi 2.73 classic 117: Now Playing -> album slides left (the album comes in from the right)
            circleRipple()
            addView(albumIcon, FrameLayout.LayoutParams(dp(21), dp(21), Gravity.CENTER))
        }
        val titleRow = FrameLayout(this)
        playerTitleRow = titleRow
        titleRow.addView(titleView, FrameLayout.LayoutParams(-1, -2))
        val hiResLogo = ImageView(this).apply {
            setImageResource(R.drawable.hires_logo)
            scaleType = ImageView.ScaleType.FIT_END
            contentDescription = "Hi-Res audio"
            visibility = View.GONE
        }
        hiResLogoView = hiResLogo
        metadata.addView(titleRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(3) })
        metadata.addView(artistView, LinearLayout.LayoutParams(-1, -2))
        metadata.addView(albumView, LinearLayout.LayoutParams(-1, -2))
        val metaFrame = FrameLayout(this)
        metaFrame.addView(metadata, FrameLayout.LayoutParams(-1, -2))
        // simplified 20: the log button (three dots, same design as the Album tab) sits UNDER the Hi-Res logo layer, at the same place: hidden while the logo shows, visible without it.
        val logDots = ImageView(this).apply {
            setImageResource(R.drawable.ic_more_vert)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(18), dp(14), dp(19), dp(15))   // simplified 23: like the Album tab: the 3 x 15dp dots are CENTRED in the 40 x 44dp box (touch area + ripple centred on the icon)
            themed { setColorFilter(if (UiMode.classic) ICON_SOFT else MUTED) }
            circleRipple()
            contentDescription = "Audio path log"
            isClickable = true; isFocusable = true
            setOnClickListener { openSettingsWindow(audioInfoInline) }
        }
        pendingLogDots = logDots   // simplified 148: the three dots sit at the top right corner of the Now Playing page (added to the panel below)
        metaFrame.clipChildren = false; metaFrame.clipToPadding = false
        metaFrame.addView(hiResLogo, FrameLayout.LayoutParams(logoSide, logoSide, Gravity.END or Gravity.TOP).apply { rightMargin = dp(SEEK_SIDE_PAD_DP); topMargin = dp(2) + dp(LOGO_DROP_DP) })   // simplified 41: lowered so its top meets the top of the title letters; Hifi 1.49: top level with the title

        val times = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(SEEK_SIDE_PAD_DP), 0, dp(SEEK_SIDE_PAD_DP), 0)
        }
        elapsed = text("0:00", 10f, MUTED, false)
        duration = text("0:00", 10f, MUTED, false)
        // Hifi 3.0 simplified 20: ONE info line between the two counters: verdict (BIT-PERFECT or not) - source rate - output (headset / speaker).
        times.addView(elapsed, LinearLayout.LayoutParams(-2, -2))
        times.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))   // Simplified Fusion 11: the info line moved above the bar
        times.addView(duration, LinearLayout.LayoutParams(-2, -2))

        seek = SeekBar(this).apply {
            // Keep Android's native SeekBar drawable: it renders the played segment reliably on API 28.
            // The previous custom ClipDrawable made the Now Playing progress invisible.
            max = durationMs.coerceAtLeast(1)
            progress = (player?.currentPosition?.toInt() ?: 0).coerceIn(0, max)
            // Hifi 1.43: no thumb; the track and played segment share the same rounded path, now 4dp thick (was 2dp).
            progressDrawable = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, progressStart, dp(PROGRESS_THICKNESS_DP), progressEnd)
            thumb = null
            thumbOffset = 0
            splitTrack = false
            background = null; foreground = null   // simplified 25: the bar itself never draws a press circle
            minimumHeight = dp(28)
            setPadding(dp(SEEK_SIDE_PAD_DP), 0, dp(SEEK_SIDE_PAD_DP), 0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) elapsed.text = time(value)
                }
                override fun onStartTrackingTouch(bar: SeekBar?) { seeking = true }
                override fun onStopTrackingTouch(bar: SeekBar?) {
                    if (prepared && bar != null) player?.seekTo(bar.progress.coerceIn(0, durationMs).toLong())
                    seeking = false
                }
            })
        }

        val transport = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(DOCK_SIDE_PAD_DP), dp(6), dp(DOCK_SIDE_PAD_DP), dp(6))
        }
        // Build 2.11: hit areas are back to the Build 2.8 sizes (52dp / 60dp) so every position is the same as in 2.8, but the
        // icon itself now fills the whole area (FIT_CENTER, no padding). Before, CENTER_INSIDE kept the 24dp vector at 24dp
        // whatever the area was, so Builds 2.9 and 2.10 only enlarged the invisible area.
        // Build 2.13: all three icons shrink together. Play/pause: 60dp area - 2*11dp = 38dp icon (was 42dp in 2.12). Previous/Next:
        // 52dp area - 2*10dp = 32dp icon (were 52dp in 2.12, so only Play had changed). The hit areas stay 60dp / 52dp, so the
        // centres (positions) do not move; the difference is only padding around the icons.
        // simplified 148: only play / pause is left. Its button is a round box (cover size) at the right; paused = plain box, playing = the box grows to the left with a soft fade
        prevView = transportButton(UiIcons.pick(R.drawable.ic_previous_24), "Previous", SIDE_ICON_PAD_DP) { playPrevious() }
        nextView = transportButton(UiIcons.pick(R.drawable.ic_next_24), "Next", SIDE_ICON_PAD_DP) { playNext() }
        playView = transportButton(UiIcons.pick(R.drawable.ic_play_24), "Play or pause", 16) { togglePlayback() }
        playBoxView = PlayBoxView(this) { playBoxColor() }
        syncPlaybackIcon()
        transport.clipChildren = false

        val bottomDock = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(DOCK_TOP_PAD_DP), 0, dp(6))
            clipChildren = false; clipToPadding = false   // Hifi 1.44: the Hi-Res logo hangs above the title row
        }
        playerBottomDock = bottomDock
        // Build 1.66: measured positions of the control dock, so Classic and Adaptive can be compared from the diagnostics.
        var lastDockLog = Int.MIN_VALUE
        bottomDock.addOnLayoutChangeListener { v, _, top, _, bottom, _, _, _, _ ->
            if (kotlin.math.abs(top - lastDockLog) > 2) {
                lastDockLog = top
                val loc = IntArray(2); v.getLocationOnScreen(loc)
                val seekLoc = IntArray(2); seek.getLocationOnScreen(seekLoc)
                recordDiagnostic("DOCK_LAYOUT theme=dark" +
                    " dockTopOnScreen=" + loc[1] + " dockHeight=" + (bottom - top) + " seekTopOnScreen=" + seekLoc[1] +
                    " panelMinHeight=" + playerPanel.minimumHeight + " rootPaddingBottom=" + (pageRoot?.paddingBottom ?: -1) +
                    " screenHeight=" + resources.displayMetrics.heightPixels)
            }
        }
        // Track details and transport controls stay together; diagnostics remain below the controls.
        // Build 2.7: even, slightly larger gaps: cover - title/artist - progress - controls - info.
        // Hifi 3.0 simplified 12: new order: title block - progress - INFO lines - controls - icon row. Title, Hi-Res logo and progress ride up by the height of the info
        // lines; the gap between the title block and the progress (time labels) is 12dp smaller (26 -> 14dp); the controls and the icon row stay exactly where they were:
        // an empty spacer as tall as the old info block (measured here) takes the place the info lines had under the controls.
        val infoSpec = View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels - 2 * dp(DOCK_SIDE_PAD_DP), View.MeasureSpec.EXACTLY)
        val unspec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        // simplified 13: the measuring must never be able to stop the app from starting; any problem = a fixed 46dp block (about the measured size)
        val oldInfoBlockPx = try {
            audioInfoInline.measure(infoSpec, unspec); audioStatusInline.measure(infoSpec, unspec)
            (dp(10) + audioInfoInline.measuredHeight + audioStatusInline.measuredHeight + dp(2)).coerceIn(dp(30), dp(70))
        } catch (_: Throwable) { dp(46) }
        // Hifi 3.0 simplified 16: ONE reference gap G = 20dp (title block -> progress, progress -> controls, controls -> queue); the progress is 6dp lower than before (14 -> 20dp).
        // The info lines left the dock (they sit at the top of the page now), the title block stays exactly where it was: the freed room goes to the controls (up) and the queue (taller).
        val gapG = dp(20)
        // Hifi 3.0 simplified 24: the touch zone of the progress bar is big: it reaches up over the gap above (22dp) and down over the counters / info row (18dp); the bar is drawn
        // exactly where it was (the zone's negative margins cancel its padding). A touch anywhere in the zone drives the bar like a touch on the line: the bar follows the finger.
        val zoneUp = dp(12); val zoneDown = dp(18)   // Simplified Fusion 14: shorter upwards, so the zone does not reach into the buttons above
        val seekZone = FrameLayout(this).also { seekZoneRef = it }.apply {
            setPadding(0, zoneUp, 0, zoneDown)
            clipChildren = false; clipToPadding = false
            addView(seek, FrameLayout.LayoutParams(-1, -2))
            setOnTouchListener { _, ev ->
                val copy = android.view.MotionEvent.obtain(ev)
                copy.setLocation(ev.x - seek.left, seek.height / 2f)
                if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
                val handled = seek.dispatchTouchEvent(copy)
                copy.recycle()
                handled || ev.actionMasked != android.view.MotionEvent.ACTION_DOWN || true
            }
        }
        // simplified 52: the album button (it left the queue header) sits at the right end of the controls row; it belongs to the Now Playing page, not to the queue group
        val transportFrame = FrameLayout(this).apply {
            clipChildren = false; clipToPadding = false
            minimumHeight = dp(TRANSPORT_PLAY_DP) + dp(12)
            addView(playBoxView, FrameLayout.LayoutParams(-1, dp(PLAY_BOX_DP), Gravity.CENTER_VERTICAL))
            addView(playView, FrameLayout.LayoutParams(dp(PLAY_BOX_DP), dp(PLAY_BOX_DP), Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(SEEK_SIDE_PAD_DP) })
            // simplified 176: left of the play box: Clear queue (round x), previous, next (the icons of the older builds)
            clearButtons.clear()
            val clearBtn: View = if (UiMode.classic) ImageView(this@MainActivity).apply {
                setImageResource(R.drawable.ic_x); scaleType = ImageView.ScaleType.FIT_CENTER
                setPadding(dp(15), dp(15), dp(15), dp(15)); setColorFilter(accentColor)
                isClickable = true; isFocusable = true; contentDescription = "Clear queue list"
                setOnClickListener { if (playbackOrder.size > 1) clearQueueNow() }
            } else text("×", 26f, accentColor, true).apply { gravity = Gravity.CENTER; isClickable = true; isFocusable = true; setOnClickListener { if (playbackOrder.size > 1) clearQueueNow() }; contentDescription = "Clear queue list"; setPadding(0, 0, 0, dp(2)) }
            clearButtons.add(clearBtn); frontClearBtn = clearBtn
            restyleClearButtons()
            val leftRow = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; clipChildren = false }
            leftRow.addView(clearBtn, LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(2) })
            for (v in listOf(prevView, nextView)) { (v.parent as? ViewGroup)?.removeView(v); leftRow.addView(v, LinearLayout.LayoutParams(dp(44), dp(44))) }
            addView(leftRow, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL).apply { leftMargin = dp(SEEK_SIDE_PAD_DP) })
        }
        // simplified 141b: the controls moved BELOW the queue list (added after the queue placeholder, see below)   // simplified 51: 8dp higher than 50 (middle between info and Clear); simplified 50: controls 10dp lower (same as the queue content); simplified 47: counters -> controls 18dp (46: 16); simplified 46: counters -> controls 16dp (45: 14); simplified 45: counters -> controls 12 -> 14dp (controls 2dp lower, title group stays)   // simplified 26: counters -> controls = 12dp (22: 14dp)   // the bar has a 1dp bottom margin: the gap under the bar = G
        // simplified 82: the albums box of Now Playing: the same round outline box as the mini player of the Albums tab, in the same place (right above the queue handler)
        makeAlbumStrip()   // simplified 95: the box lives at the bottom of the stage (see the stage); here an empty slot keeps title and controls where they are
        // Hifi 3.0 simplified 14: the queue lives under the controls, in the room the info lines and the icon row had (same height, so nothing above moves):
        // header "Queue" (left), "Clear" and the album button (right), under it the same rows as the song list; top = plain cut under the header, bottom = soft fade like the Album tab.
        // simplified 49: there is ONE queue section for the whole app (see makeAlbumQueueHost): it lives above both pages, so no page effect (fade, slide) touches it. Here only an empty
        // placeholder of the same size keeps the title group and the controls exactly where they were.
        // simplified 171: the pill now sits at the very end of the queue list (added in renderQueueRows), no longer in the controls row
        // simplified 58: the pill (the handler of Now Playing) lives in the page, in the old place: 10dp from the section top; the universal list is drawn above the rest of this area
        queueSectionView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false   // simplified 69: the real cause of the cut More album: the padding box clipped the top of the handler row
            setPadding(dp(SEEK_SIDE_PAD_DP), dp(QUEUE_DROP_DP), dp(SEEK_SIDE_PAD_DP), 0)
        }
        // simplified 78: the handler row is part of the universal queue (added to the stage in the same place as the list)
        val liftListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateHandlerLift() }
        queueSectionView!!.addOnLayoutChangeListener(liftListener)
        handler.post { queueMiniHost?.addOnLayoutChangeListener(liftListener) }
        // height: keeps the title block where it was in build 15 (derived: old queue 54dp + info block, minus the three G gaps and the shorter info -> 2 x info block + 24dp)
        queueSectionBasePx = 2 * oldInfoBlockPx + dp(24) + dp(5) - dp(CONTROL_DROP_DP) - dp(QUEUE_SHRINK_DP) + dp(GROUP_RISE_DP)   // simplified 59: queue area 4dp smaller (its top comes down, the bottom stays): title, controls and the pill follow it down by 4dp, the list top and the Albums tab mini player follow too; simplified 51: controls 8dp higher than 50 (the real section keeps its size, see realQueueBase); simplified 50: -10dp (controls lower; the real section keeps its old size, see realQueueBase)   // simplified 47: -2dp more (controls and queue 2dp lower, bottom stays); simplified 46: -2dp more (controls and queue 2dp lower, bottom stays); simplified 45: -4dp (controls 2dp lower + queue gap 2dp more = queue top 4dp lower, bottom stays; the title group does not move)   // simplified 26: +4dp (both gaps 14 -> 12: the progress stays, controls and queue rise); simplified 22: +2dp more (controls -> queue 16 -> 14, the controls stay put); simplified 18: +7dp = the room the two gaps lost (19->16, 20->16), so the title block stays where it was
        bottomDock.addView(queueSectionView, LinearLayout.LayoutParams(-1, queueSectionBasePx + dp(12)).apply { topMargin = dp(16) })   // simplified 83: 9 -> 4.5dp (the same place as the mini player above the handler)   // simplified 82: the albums box sits between the controls and the queue; its bottom is 9dp above the queue top (as the mini player on the Albums tab)   // simplified 45: controls -> queue 12 -> 14dp
        bottomDock.addView(transportFrame, LinearLayout.LayoutParams(-1, -2).apply { topMargin = (2.5f * resources.displayMetrics.density).toInt() })   // simplified 173: 10.5 -> 2.5dp (queue and everything above move 8dp down, the covers grow by 8dp); simplified 144: 22.5 -> 10.5 (the queue placeholder is 12dp longer, controls stay)   // simplified 143: controls 26dp lower (gap to the bar was too big), the queue 11.5dp lower   // simplified 141b: order = progress, queue (with its fade), controls, mini bar
        // Simplified Fusion 14: the progress bar and its counters sit under the controls, above the mini bar; queue and controls rise by the same room (33dp)
        bottomDock.addView(seekZone, LinearLayout.LayoutParams(-1, -2).apply { topMargin = -dp(8); bottomMargin = dp(1) - zoneDown })
        bottomDock.addView(times, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        bottomDock.addView(View(this), LinearLayout.LayoutParams(-1, dp(MINI_H_DP)).apply { topMargin = -dp(16) })
        updateQueueExtent()

        // Hifi 1.43: no album art box: the cover is the clear top of the page backdrop (see NowPlayingCoverView); only the controls column is left.
        val stack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, topInset, 0, 0)
            clipChildren = false; clipToPadding = false   // Hifi 1.44: the Hi-Res logo hangs above the title row
        }
        // Build 2.1: the column sits lower on the page (anchored to the bottom) with a larger gap under the cover.
        stack.setPadding(0, topInset, 0, dp(STACK_BOTTOM_PAD_DP))
        stack.addView(bottomDock, LinearLayout.LayoutParams(-1, -2))
        playerPanel.addView(stack, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM))
        // Simplified Fusion 12: the bit-perfect line hangs right under the cover (measured from the cover itself, not from the progress bar)
        playerPanel.addView(audioInfoInline, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { leftMargin = dp(SEEK_SIDE_PAD_DP); rightMargin = dp(SEEK_SIDE_PAD_DP) })
        if (!UiMode.classic && !UiMode.tint) {   // Simplified Fusion 15: BLUR: the line starts at the left side gap
            audioInfoInline.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            audioInfoInline.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            (audioInfoInline.layoutParams as FrameLayout.LayoutParams).rightMargin = dp(SEEK_SIDE_PAD_DP + 38)
        }
        if (UiMode.tint) {   // Simplified Fusion 17: TINT: two lines at the right
            audioInfoInline.isSingleLine = false
            audioInfoInline.maxLines = 2
            audioInfoInline.gravity = Gravity.END
            audioInfoInline.textAlignment = View.TEXT_ALIGNMENT_VIEW_END
            audioInfoInline.setLineSpacing(dp(3).toFloat(), 1f)
        }
        run {
            fun place() {
                val cv = playerCoverView ?: return
                val bottom = cv.coverBottom() ?: return
                val c = IntArray(2); val i = IntArray(2); cv.getLocationInWindow(c); audioInfoInline.getLocationInWindow(i)
                val above = if (UiMode.tint) audioInfoInline.lineHeight * (audioInfoInline.lineCount - 1).coerceAtLeast(0) else 0
                val move = c[1] + bottom + dp(INFO_UNDER_COVER_DP) - above - i[1]
                if (kotlin.math.abs(move) >= 1f) audioInfoInline.translationY += move
                cv.invalidate()
            }
            val again = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> audioInfoInline.post { place() } }
            audioInfoInline.addOnLayoutChangeListener(again)
            playerPanel.addOnLayoutChangeListener(again)
            playerPanel.post { playerCoverView?.addOnLayoutChangeListener(again); playerBottomDock?.addOnLayoutChangeListener(again); place() }
        }
        // Simplified Fusion 3: the three dots stand alone in the free column right of the second cover, not on top of any cover
        run {
            val logI = pendingLogDots
            fun align() {
                val cv = playerCoverView
                val st = queueStageRef; if (logI == null || cv == null || st == null || st.height <= 0 || logI.width <= 0) return
                val spot = cv.dotsSpot() ?: return
                val a = IntArray(2); val c = IntArray(2); cv.getLocationInWindow(a); st.getLocationInWindow(c)
                logI.translationX = (a[0] - c[0]) + spot.x - (logI.left + logI.width / 2f)
                logI.translationY = (a[1] - c[1]) + spot.y - (logI.top + logI.height / 2f)
            }
            logI?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> align() }
            playerPanel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> align() }
            playerPanel.post { align(); playerCoverView?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> align() }; playerBottomDock?.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> align() } }
        }
        // Hifi 2.61 (as 2.59): Classic: rounded square cover in colour in the free space between the header and the info block. The info block
        // is bottom anchored and not touched, so title, progress and controls stay where they are; the cover only takes the room that is left.
        val classicCover = ClassicCoverView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Album cover"
            radiusPx = 0f   // Hifi 2.67b: no rounded corners on covers (square)
            alpha = 0f
            visibility = View.INVISIBLE
        }
        classicCoverBox = classicCover
        classicSide = 0
        playerPanel.addView(classicCover, FrameLayout.LayoutParams(dp(100), dp(100), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        stack.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ ->
            val dockTop = top + dp(DOCK_TOP_PAD_DP)
            // Hifi 2.73 classic 5 (fixed in 6): bigger than 2.73 classic 4 on every screen: less room kept above the title (12dp instead of 26dp,
            // the Hi-Res badge is on the cover now), the title block sits 13dp lower, and the side gap is 16dp instead of 20dp.
            val free = dockTop - dp(12)
            val side0 = minOf(playerPanel.width - dp(32), free - dp(4)).coerceAtLeast(0)
            val lp = classicCover.layoutParams as FrameLayout.LayoutParams
            // Hifi 2.73 classic 9: the cover rides COVER_RAISE_DP higher. The room above it is limited (it must not slide under the status bar), so
            // where that room runs out the rest of the lift is taken from the cover itself (its bottom edge still rises by the full amount).
            val slack = ((free - side0) / 2).coerceAtLeast(0)
            val raise = minOf(slack, dp(COVER_RAISE_DP_OLD)) + dp(COVER_RAISE_STEP_DP)   // = what classic 8 really lifted (limited by the room) + 12dp more
            val side = (side0 - (raise - slack).coerceAtLeast(0)).coerceAtLeast(0)
            val topMargin = (slack - raise).coerceAtLeast(0)
            if (lp.width != side || lp.height != side || lp.topMargin != topMargin) {
                lp.width = side; lp.height = side; lp.topMargin = topMargin
                classicCover.layoutParams = lp
            }
            if (side > 0 && classicSide != side) { classicSide = side; revealClassicCover() }
        }
        updateClassicCover()
        statusView = text("Choose a music folder or audio file to begin.", 14f, WHITE, false)
        // The no-track state is represented by the accent-colored artwork area, not the title field.
        // The views were just rebuilt: paint them with the current surface (default colour until a cover arrives).
        appliedPlayerSurface = null; appliedInkSig = null
        applyPlayerPalette(playerSurface)
    }

    /** Dominant colour of a cover: the most common colour family, counting saturated pixels more than greys. */
    private fun dominantArtworkColor(bitmap: android.graphics.Bitmap): Int {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0 || bitmap.isRecycled) return DEFAULT_ACCENT
        val stepX = (w / 32).coerceAtLeast(1)
        val stepY = (h / 32).coerceAtLeast(1)
        val weightSum = FloatArray(4096)
        val rSum = FloatArray(4096)
        val gSum = FloatArray(4096)
        val bSum = FloatArray(4096)
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.alpha(pixel) >= 128) {
                    val r = Color.red(pixel)
                    val g = Color.green(pixel)
                    val b = Color.blue(pixel)
                    val mx = maxOf(r, g, b)
                    val mn = minOf(r, g, b)
                    val saturation = if (mx == 0) 0f else (mx - mn) / mx.toFloat()
                    val weight = 0.25f + saturation
                    val bucket = ((r shr 4) shl 8) or ((g shr 4) shl 4) or (b shr 4)
                    weightSum[bucket] += weight
                    rSum[bucket] += r * weight
                    gSum[bucket] += g * weight
                    bSum[bucket] += b * weight
                }
                x += stepX
            }
            y += stepY
        }
        var best = -1
        var bestWeight = 0f
        for (i in 0 until 4096) {
            if (weightSum[i] > bestWeight) { bestWeight = weightSum[i]; best = i }
        }
        if (best < 0) return DEFAULT_ACCENT
        return Color.rgb(
            (rSum[best] / bestWeight).toInt().coerceIn(0, 255),
            (gSum[best] / bestWeight).toInt().coerceIn(0, 255),
            (bSum[best] / bestWeight).toInt().coerceIn(0, 255)
        )
    }

    /** Dominant colour of a cover, remembered by track so a repeat play does not sample the bitmap again. */
    private fun dominantColorFor(key: String?, bitmap: android.graphics.Bitmap, remember: Boolean): Int {
        if (key != null) dominantColorCache[key]?.let { return it }
        val color = dominantArtworkColor(bitmap)
        if (key != null && remember) {
            if (dominantColorCache.size > 400) dominantColorCache.clear()
            dominantColorCache[key] = color
        }
        return color
    }

    /**
     * Same light/dark rule as the Android media notification (ContrastColorUtil.isColorLight):
     * the surface counts as light only when its luminance is above 0.5; then the ink is near-black,
     * otherwise white. Mid-tone covers therefore get white ink, like the notification.
     */

    private fun withAlpha(color: Int, alpha: Int): Int = (color and 0x00FFFFFF) or (alpha.coerceIn(0, 255) shl 24)

    private fun mixColors(from: Int, to: Int, fraction: Float): Int {
        fun ch(a: Int, b: Int) = (a + (b - a) * fraction).toInt().coerceIn(0, 255)
        return Color.rgb(ch(Color.red(from), Color.red(to)), ch(Color.green(from), Color.green(to)), ch(Color.blue(from), Color.blue(to)))
    }

    /** Runs [block] now and again whenever the page palette changes (see [retintPages]). */
    private fun <T : View> T.themed(block: T.() -> Unit): T {
        block()
        @Suppress("UNCHECKED_CAST")
        val stored: (View) -> Unit = { v -> (v as T).block() }
        themers.getOrPut(this) { mutableListOf() }.add(stored)
        return this
    }

    /**
     * Hifi 2.73 classic 69: the one soft touch feedback of the app (same softness as the mini player's play button): a round ripple for icons
     * (radius = half of the smaller side, centred) and a full-width rounded ripple on rows / text areas. Colours follow the accent.
     */
    /** Hifi 2.73 classic 70: ripple colour = accent; the Light theme needs about twice the strength to be seen on the light surfaces. */
    private fun rippleTint(alpha: Int): ColorStateList =
        ColorStateList.valueOf(withAlpha(accentColor, if (lightTheme) (alpha * 2).coerceAtMost(0x70) else alpha))
    private fun View.circleRipple(alpha: Int = 0x1A): View {
        fun make() {
            // a bounded ripple with a centred round mask: always a clean circle, whatever the touch point, never cut by the view or its parent
            val d = minOf(width, height) - dp(2)
            val mask = if (d > 0) {
                val oval = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Color.WHITE) }
                var il = ((width - d) / 2).coerceAtLeast(0); var iv = ((height - d) / 2).coerceAtLeast(0); var ir = il; var ib = iv
                // simplified 153: on a text glyph ("+" / "x") the circle is centred on the glyph itself (it sits off the middle of its box: right aligned, lifted by the baseline), not on the box
                val tv = this as? android.widget.TextView
                val lay = tv?.layout
                if (tv != null && lay != null && tv.text.isNotEmpty() && lay.lineCount > 0) {
                    val bounds = android.graphics.Rect()
                    tv.paint.getTextBounds(tv.text.toString(), 0, tv.text.length, bounds)
                    val cx = tv.compoundPaddingLeft + lay.getLineLeft(0) + lay.getLineWidth(0) / 2f
                    val cy = tv.baseline + (bounds.top + bounds.bottom) / 2f
                    val rad = minOf(d / 2f, cx, width - cx, cy, height - cy).coerceAtLeast(1f)
                    il = (cx - rad).toInt(); ir = (width - cx - rad).toInt(); iv = (cy - rad).toInt(); ib = (height - cy - rad).toInt()
                }
                android.graphics.drawable.InsetDrawable(oval, il, iv, ir, ib)
            } else null
            // the inset mask reports its insets as padding, and setting a background applies that padding to the view: keep the view's own padding
            // (it is what sizes the icon inside the button), otherwise the icons grow.
            val pl = paddingLeft; val pt = paddingTop; val pr = paddingRight; val pb = paddingBottom
            // Hifi 2.73 classic 73: bare icons (controls, dock, + and x) use the same strength in Light as in Dark (no Light doubling): the Light strength was too much for them
            // Hifi 2.73 classic 76: in Light the accent reads stronger on bare icons, so they get 6% (0x0F); Dark keeps its value
            background = RippleDrawable(ColorStateList.valueOf(withAlpha(accentColor, if (lightTheme) 0x0D else 0x1F)), null, mask)   // Hifi 2.73 classic 77: bare icons: Dark 12%, Light 5%
            setPadding(pl, pt, pr, pb)
        }
        themed { make() }
        addOnLayoutChangeListener { v, l, t, r, b, ol, ot, orr, ob -> if ((r - l) != (orr - ol) || (b - t) != (ob - ot)) make() }
        return this
    }
    private fun View.rowRipple(radiusDp: Int = 0, alpha: Int = 0x1A, insetDp: Int = 0, fade: Boolean = false): View {
        // simplified 141: list rows: the ripple is as short as the highlight (insetDp on each side)
        // simplified 169: fade = the ripple is masked by the same left / right fade as the selected-track highlight
        themed {
            foreground = if (fade) android.graphics.drawable.InsetDrawable(RippleDrawable(rippleTint(alpha), null, EdgeFadeHighlightDrawable(Color.WHITE)), dp(insetDp), 0, dp(insetDp), 0)
            else if (insetDp > 0) android.graphics.drawable.InsetDrawable(RippleDrawable(rippleTint(alpha), null, shape(Color.WHITE, radiusDp)), dp(insetDp), 0, dp(insetDp), 0) else RippleDrawable(rippleTint(alpha), null, shape(Color.WHITE, radiusDp))
        }
        return this
    }

    /** Re-applies every themed colour (backgrounds, ripples, text) of the pages that are built. */
    private fun isUnderPlayer(v: View): Boolean {
        var p: View? = v
        while (p != null) { if (p === playerPanel) return true; p = p.parent as? View }
        return false
    }
    /** Hifi 2.73 classic 120: [part] 0 = every view, 1 = every view outside Now Playing (done while Now Playing is idle), 2 = Now Playing's own views (done when it is left). */
    private fun retintPages(part: Int = 0) {
        if (part != 2) tabsPaletteDirty = false
        playerRetintPending = part == 1
        val snapshot = themers.entries.map { it.key to it.value.toList() }
        for ((view, blocks) in snapshot) {
            if (!view.isAttachedToWindow) continue
            if (part != 0) { val inPlayer = isUnderPlayer(view); if ((part == 1) == inPlayer) continue }
            blocks.forEach { it(view) }
        }
        if (part != 2 && gridCacheView?.isAttachedToWindow == true) gridCachePalette = paletteVersion
        updateAlbumPlayingMarks(try { player?.isPlaying == true } catch (_: Exception) { false })   // simplified 10: "+" / number colours in the lists follow the new palette
        albumStripCovers?.let { st -> st.checkAndRefresh("retint", true); st.postDelayed({ st.refresh() }, 250L) }   // simplified 102: look first, refresh at once and again after the retint has settled
    }
    /** Heavy re-tint work must not run at the moment a page has just faded out (it froze the last frame): do it a little after the palette changed, while Now Playing sits still. */
    private fun scheduleIdleRetint() {
        paletteVersion++
        handler.postDelayed({ if (tabsPaletteDirty && currentPage == "player") retintPages(1) }, 900L)
    }

    /** Status/navigation bars follow the page surface so no black strip is left at the bottom. */
    private fun applySystemBars() {
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
            (if (lightTheme) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0)
    }

    /**
     * Hifi 2.1: switches the accent (progress, playing marks, ripples, play icon of the mini player) and the dark window colour to the ones of the
     * cover. Pages that are built are re-tinted at once (or when Now Playing is left). Light keeps the old purple and surfaces.
     */

    private fun applyAccent(result: AlbumAccent.Result) {
        if (BackdropBlur.setTintFromCoverDark(result.dark)) {   // Hifi 2.73 classic 14: backgrounds follow the cover tint
            val (th, tk) = BackdropBlur.tintState()
            getPreferences(MODE_PRIVATE).edit().putFloat("classic_tint_h", th).putFloat("classic_tint_k", tk).apply()
            darkDrawables.forEach { it.invalidateSelf() }
            tabsPaletteDirty = true
            scheduleIdleRetint()
        }
        if (result.accent == albumAccent && result.dark == albumDark && result.lightAccent == albumAccentLight && result.lightTint == albumTint) return
        albumAccent = result.accent
        albumDark = result.dark
        albumAccentLight = result.lightAccent
        albumTint = result.lightTint
        darkDrawables.forEach { it.veil = backdropVeil() }
        if (::prevView.isInitialized) prevView.imageTintList = ColorStateList.valueOf(accentColor)   // Hifi 2.31
        if (::nextView.isInitialized) nextView.imageTintList = ColorStateList.valueOf(accentColor)
        if (::playView.isInitialized) { playView.imageTintList = ColorStateList.valueOf(playBoxInk()); playBoxView?.invalidate() }
        if (::seek.isInitialized) {
            seek.progressDrawable = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, progressStart, dp(PROGRESS_THICKNESS_DP), progressEnd)
            seek.invalidate()
        }
        updateAlbumPlayingMarks(try { player?.isPlaying == true } catch (_: Exception) { false })
        restyleClearButtons()   // simplified 36: the Clear buttons follow every accent / cover change
        if (buildingUi) return
        if (currentPage == "player") { tabsPaletteDirty = true; scheduleIdleRetint() } else { paletteVersion++; retintPages() }
    }

    /** Dark theme palette: black page, white and grey text, accent from the cover (Hifi 2.1). Only the backdrop follows the cover. */
    private fun applyPlayerPalette(@Suppress("UNUSED_PARAMETER") requestedSurface: Int) {
        if (!::playerBottomDock.isInitialized) return
        restyleClearButtons()   // simplified 36: before the 'already applied' gate: LINE follows the cover colours, which the gate does not see
        val targetSurface = if (lightTheme) LIGHT_SURFACE else DARK_SURFACE
        val inkSig = MUTED * 31 + ICON_SOFT   // simplified 9: the secondary colours now change with the cover, so they are part of the "already applied" check
        if (appliedPlayerSurface == targetSurface && appliedInkSig == inkSig) return
        appliedPlayerSurface = targetSurface
        appliedInkSig = inkSig
        playerSurface = targetSurface
        playerInk = if (lightTheme) Color.BLACK else Color.WHITE
        val ink = playerInk
        val inkMuted = MUTED
        playerBottomDock.background = null
        pageRoot?.setBackgroundColor(Color.TRANSPARENT)
        applySystemBars()
        if (::titleView.isInitialized) titleView.setTextColor(ink)
        if (::artistView.isInitialized) artistView.setTextColor(inkMuted)
        if (::albumView.isInitialized) albumView.setTextColor(inkMuted)
        if (::elapsed.isInitialized) elapsed.setTextColor(inkMuted)
        if (::duration.isInitialized) duration.setTextColor(inkMuted)
        if (::audioInfoInline.isInitialized) audioInfoInline.setTextColor(inkMuted)
        if (::audioStatusInline.isInitialized) audioStatusInline.setTextColor(inkMuted)
        refreshAudioInfo()   // Hifi 2.57: re-colour the verdict / grey spans for the new theme
        if (::prevView.isInitialized) prevView.imageTintList = ColorStateList.valueOf(accentColor)   // Hifi 2.31: accent
        if (::nextView.isInitialized) nextView.imageTintList = ColorStateList.valueOf(accentColor)
        if (::playView.isInitialized) { playView.imageTintList = ColorStateList.valueOf(playBoxInk()); playBoxView?.invalidate() }
        queueButton?.imageTintList = ColorStateList.valueOf(ICON_SOFT)   // Hifi 2.31: a little less dense than the text grey
        themeIconView?.imageTintList = ColorStateList.valueOf(ICON_SOFT)
        albumIconView?.imageTintList = ColorStateList.valueOf(ICON_SOFT)
        queueFullAlbumIcon?.imageTintList = ColorStateList.valueOf(ICON_SOFT)
        if (::seek.isInitialized) {
            // Hifi 1.43: no thumb in both themes; only the rounded progress track is visible.
            seek.progressDrawable = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, progressStart, dp(PROGRESS_THICKNESS_DP), progressEnd)
            seek.invalidate()
        }
        // Hifi 2.73 classic 69: the glow of the controls is gone; the round ripple recolours itself with the theme.
        if (::playView.isInitialized) syncPlaybackIcon()
        // The bottom bar and the system bars change at once; the lists are repainted only when a tab is visible.
        if (buildingUi) return
        if (currentPage == "player") { tabsPaletteDirty = true; scheduleIdleRetint() } else { paletteVersion++; retintPages() }
    }

    private fun makeLibraryPanel() {
        val inset = resources.getIdentifier("status_bar_height", "dimen", "android").let { id -> if (id > 0) resources.getDimensionPixelSize(id) else dp(24) }
        // Match the inner horizontal content edge used by the Queue card (16dp).
        libraryPanel.setPadding(dp(4), dp(12), dp(4), dp(7))   // Hifi 1.36: 112 -> 88dp, the last row rests just above the mini player card (inside the soft fade)
        // Hifi 2.4: the "No folder has been scanned yet" / "N tracks" line is gone from the page (kept hidden for the code that sets its text);
        // the scan progress now lives in the header, to the right of the "Album" title (see makeHeaderBar).
        albumScanSummary = text("", 12f, MUTED, false).apply { visibility = View.GONE }
        albumRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(2), 0, 0) }
        libraryPanel.addView(albumRows, LinearLayout.LayoutParams(-1, -2))
    }



    /** Dark and Light share identical geometry; switching rebuilds the UI, never the player. */
    private fun fillThemeButtons(container: LinearLayout) {
        container.removeAllViews()
        container.addView(action("DARK", !lightTheme) { setLightTheme(false) }, LinearLayout.LayoutParams(0, dp(40), 1f))
        container.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        container.addView(action("LIGHT", lightTheme) { setLightTheme(true) }, LinearLayout.LayoutParams(0, dp(40), 1f))
    }

    private var themeAnimating = false

    /**
     * Hifi 2.14: theme switch from the icon: a snapshot of the old screen stays on top while the new theme is built underneath, then a circle
     * opens at the icon and grows over the whole screen (the new theme shows inside it); the new icon spins in. Falls back to a plain switch
     * when the snapshot cannot be made.
     */
    private fun switchThemeAnimated(enabled: Boolean, originView: View?) {
        if (lightTheme == enabled || themeAnimating) return
        val decor = window.decorView as? android.view.ViewGroup
        val w = decor?.width ?: 0
        val h = decor?.height ?: 0
        if (decor == null || w <= 0 || h <= 0 || originView == null) { setLightTheme(enabled); return }
        val shot = try {
            android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { decor.draw(android.graphics.Canvas(it)) }
        } catch (_: Throwable) { null }
        if (shot == null) { setLightTheme(enabled); return }
        val loc = IntArray(2)
        originView.getLocationInWindow(loc)
        val cx = loc[0] + originView.width / 2f
        val cy = loc[1] + originView.height / 2f
        val maxR = Math.hypot(maxOf(cx, w - cx).toDouble(), maxOf(cy, h - cy).toDouble()).toFloat()
        themeAnimating = true
        val overlay = object : View(this) {
            var radius = 0f
            private val path = android.graphics.Path()
            override fun onDraw(canvas: android.graphics.Canvas) {
                path.reset()
                path.addCircle(cx, cy, radius, android.graphics.Path.Direction.CW)
                canvas.save()
                canvas.clipOutPath(path)
                canvas.drawBitmap(shot, 0f, 0f, null)
                canvas.restore()
            }
        }
        overlay.isClickable = true
        decor.addView(overlay, android.view.ViewGroup.LayoutParams(-1, -1))
        setLightTheme(enabled)
        themeIconView?.let { icon ->
            icon.rotation = -200f; icon.scaleX = 0.3f; icon.scaleY = 0.3f
            icon.animate().rotation(0f).scaleX(1f).scaleY(1f).setStartDelay(70).setDuration(260)
                .setInterpolator(SOFT_LAND).start()
        }
        val anim = android.animation.ValueAnimator.ofFloat(0f, maxR)
        anim.duration = 320
        anim.interpolator = SOFT_LAND
        anim.addUpdateListener { overlay.radius = it.animatedValue as Float; overlay.invalidate() }
        anim.addListener(object : android.animation.AnimatorListenerAdapter() {
            private fun finish() {
                decor.removeView(overlay)
                shot.recycle()
                themeAnimating = false
            }
            override fun onAnimationEnd(animation: android.animation.Animator) = finish()
            override fun onAnimationCancel(animation: android.animation.Animator) = finish()
        })
        overlay.post { anim.start() }
    }

    /** Hifi 2.58: Adaptive (blurred cover backdrop) or Classic (no blur at all, also in the Blur widgets); both keep Dark and Light. */
    private var classicSide = 0

    /** Hifi 2.62: the Classic cover comes in softly (fade + a short slide up, like the mini player) once its size is known; never a jump. */
    private fun revealClassicCover() {
        val box = classicCoverBox ?: return
        if (!classicUi || playerCoverBitmap == null || classicSide <= 0 || box.visibility == View.VISIBLE && box.alpha >= 1f) return
        box.animate().cancel()
        if (!firstCoverRevealDone) {   // Hifi 2.73 classic 123: the very first cover of a start never slides: at once under the splash, or a plain fade if the splash is already gone
            firstCoverRevealDone = true
            if (startupSplashView?.parent != null) { box.translationY = 0f; box.alpha = 1f; box.visibility = View.VISIBLE; return }
            if (box.visibility != View.VISIBLE) { box.alpha = 0f; box.translationY = 0f; box.visibility = View.VISIBLE }
            box.animate().alpha(1f).setDuration(200L).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
            return
        }
        if (box.visibility != View.VISIBLE) { box.alpha = 0f; box.translationY = dp(28).toFloat(); box.visibility = View.VISIBLE }
        box.animate().alpha(1f).translationY(0f).setDuration(280L).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
    }

    private fun updateClassicCover() {
        val box = classicCoverBox ?: return
        val bmp = playerCoverBitmap?.takeIf { !it.isRecycled }
        if (classicUi && bmp != null) {
            box.setImageBitmap(bmp)
            box.foreground = if (isHiResNow()) HiResBadgeDrawable(this) else null
            revealClassicCover()   // waits for the first layout when the size is not known yet
        } else {
            box.animate().cancel()
            box.setImageDrawable(null); box.alpha = 0f; box.visibility = View.INVISIBLE
        }
    }

    /** Hifi 2.62: cover with its rounded corners drawn by the view itself (clip path), so it is never square, not even for a frame. */
    private class ClassicCoverView(context: Context) : ImageView(context) {
        var radiusPx = 0f
        var badge: android.graphics.drawable.Drawable? = null   // simplified 104: the Hi-Res logo of the mini bar covers (drawn by the cover, so the ripple foreground stays)
        private val clip = android.graphics.Path()
        override fun onDraw(canvas: android.graphics.Canvas) {
            clip.reset()
            clip.addRoundRect(android.graphics.RectF(0f, 0f, width.toFloat(), height.toFloat()), radiusPx, radiusPx, android.graphics.Path.Direction.CW)
            val save = canvas.save()
            canvas.clipPath(clip)
            super.onDraw(canvas)
            badge?.let { b -> b.setBounds(0, 0, width, height); b.draw(canvas) }
            canvas.restoreToCount(save)
        }
    }

    /**
     * Hifi 3.0 simplified 2: adaptive veil, better reading. One limit at 0.50 (no dead band, no "keep the last mode"). The mean brightness of the
     * blurred cover ignores near-black samples (brightness < 0.12) so a big black picture on a cream / pastel cover no longer pulls it dark;
     * if less than 15% of the cover is not black the plain mean is used. No cover = unchanged. The switch is delayed 260 ms (the track change
     * animation finishes first) and the target is read again when the delay ends, so two quick tracks end in one switch at most.
     */
    private var themeSwitchPending = false

    /** Hifi 3.0 simplified 5: Light (black ink) or Dark (white ink) by contrast against the dominant colour of the cover = the colour of the veil. */
    private fun coverWantsLight(): Boolean? {
        val dom = BackdropBlur.dominantColor(darkBackdropBitmap) ?: return null
        return BackdropBlur.prefersDarkInk(dom)
    }

    private fun adaptThemeToCover() {
        return   // Simplified Fusion 31: no mode follows the cover into Light any more (WHITE light, the other three dark)
        @Suppress("UNREACHABLE_CODE") val want = coverWantsLight() ?: return
        if (want == lightTheme || themeSwitchPending) return
        themeSwitchPending = true
        window.decorView.postDelayed({
            themeSwitchPending = false
            val now = coverWantsLight() ?: return@postDelayed
            if (!isFinishing && !themeAnimating && now != lightTheme) crossfadeTheme(now)
        }, 60L)
    }

    /** Hifi 3.0 simplified 2: the old screen stays on top as a picture while the new theme is built underneath, then fades out (260 ms). */
    private fun crossfadeTheme(enabled: Boolean) {
        val decor = window.decorView as? android.view.ViewGroup
        val w = decor?.width ?: 0
        val h = decor?.height ?: 0
        val shot = if (decor == null || w <= 0 || h <= 0) null else try {
            android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { decor.draw(android.graphics.Canvas(it)) }
        } catch (_: Throwable) { null }
        if (decor == null || shot == null) { setLightTheme(enabled); return }
        themeAnimating = true
        val overlay = ImageView(this).apply { setImageBitmap(shot); isClickable = true }
        decor.addView(overlay, android.view.ViewGroup.LayoutParams(-1, -1))
        setLightTheme(enabled)
        // simplified 3: the fade starts only after the new UI has drawn its first frame (the rebuild used to eat the first frames of the fade), and is a little longer
        overlay.post {
            decor.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    decor.viewTreeObserver.removeOnPreDrawListener(this)
                    overlay.animate().alpha(0f).setStartDelay(20L).setDuration(220L).setInterpolator(SOFT_LAND)
                        .withEndAction { decor.removeView(overlay); shot.recycle(); themeAnimating = false }
                        .start()
                    return true
                }
            })
            decor.invalidate()
        }
    }

    private fun setLightTheme(enabled: Boolean) {
        if (lightTheme == enabled) return
        lightTheme = enabled
        getPreferences(MODE_PRIVATE).edit().putBoolean("light_theme", enabled).apply()
        appliedPlayerSurface = null; appliedInkSig = null
        playerSurface = if (enabled) LIGHT_SURFACE else DARK_SURFACE
        playerInk = if (enabled) Color.BLACK else Color.WHITE
        applySystemBars()
        val keepPage = currentPage   // Hifi 3.0 simplified 3: buildUi always ends on Now Playing; the page the user was on (album grid / opened album) comes back at once, under the cover picture
        buildUi()
        if (keepPage != "player") show(keepPage)
        G6Widgets.renderAll(this)
    }

    /** Cover for the Classic backdrop: scaled to ~96 px and box-blurred (see [BackdropBlur], shared with the blur widget). */
    private fun softCoverForBackdrop(source: android.graphics.Bitmap): android.graphics.Bitmap? = BackdropBlur.soft(source)

    /** Hifi 2.20: keeps the last blurred cover for the next start (small PNG, written off the main thread; removed when the track has no cover). */
    private fun saveBackdropToDisk(bitmap: android.graphics.Bitmap?) {
        val copy = try { bitmap?.takeIf { !it.isRecycled }?.copy(android.graphics.Bitmap.Config.ARGB_8888, false) } catch (_: Throwable) { null }
        val file = java.io.File(filesDir, "last_backdrop.png")
        Thread {
            try {
                if (copy == null) file.delete()
                else java.io.FileOutputStream(file).use { copy.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            } catch (_: Throwable) { }
        }.start()
    }

    private fun newDarkDrawable(): DarkBackdropDrawable =
        DarkBackdropDrawable(lightTheme).also { it.bitmap = darkBackdropBitmap; it.classicBitmap = playerCoverBitmap; it.veil = backdropVeil(); darkDrawables.add(it) }

    /** Called with the cover that is on screen (or null when the track has none); repaints every Classic backdrop. */
    private fun updateDarkBackdrop(source: android.graphics.Bitmap?) {
        if (source != null && source === darkBackdropSource?.get() && darkBackdropBitmap != null) return
        darkBackdropSource = source?.let { java.lang.ref.WeakReference(it) }
        darkBackdropBitmap = source?.let { softCoverForBackdrop(it) }
        darkDrawables.forEach { it.bitmap = darkBackdropBitmap; if (!it.plain) it.classicBitmap = source }
        saveBackdropToDisk(darkBackdropBitmap)
    }

    /**
     * Classic theme page background: the softened cover filling the screen (centre-crop), a black veil so the
     * page reads as "semi black".
     */
    private class DarkBackdropDrawable(private val light: Boolean) : android.graphics.drawable.Drawable() {
        var bitmap: android.graphics.Bitmap? = null
            set(value) { field = value; tintedVeil = BackdropBlur.veilColor(value, light); invalidateSelf() }
        private var tintedVeil = if (light) 0xD0FFFFFF.toInt() else 0xD0000000.toInt()   // Hifi 2.50: neutral, tinted by the cover only when it is colourful   // Hifi 2.8: Light veil is stronger over a mostly black cover
        var veil: Int = 0xB3000000.toInt()
            set(value) { field = value; invalidateSelf() }
        private val bitmapPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        private val veilPaint = android.graphics.Paint()
        var topEase = false
        var windowColor: (() -> Int)? = null   // TINT: the album window sits one step off the page colour
        /** Simplified Fusion 23: CLASSIC windows (album window, bar panel) are only the plain theme colour: no second cover band on top of the page's own one. */
        var plain = false
        var classicBitmap: android.graphics.Bitmap? = null   // CLASSIC: the grey cover band
            set(value) { field = value; invalidateSelf() }
        private val classicMask = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        private val gradientPaint = android.graphics.Paint()
        private val srcRect = android.graphics.Rect()

        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            if (UiMode.classic) {
                canvas.drawColor(if (light) Color.WHITE else Color.BLACK)
                if (!plain) classicBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }?.let { bmp ->
                    val w = b.width().toFloat(); val top = b.top.toFloat()
                    val bandH = (b.height() * CLASSIC_BAND_FRACTION).coerceAtLeast(w)
                    val bottom = top + bandH
                    val k = maxOf(w / bmp.width, bandH / bmp.height)
                    val sw = (w / k).toInt().coerceIn(1, bmp.width); val sh = (bandH / k).toInt().coerceIn(1, bmp.height)
                    val sx = (bmp.width - sw) / 2; val sy = (bmp.height - sh) / 2
                    val save = canvas.saveLayer(b.left.toFloat(), top, b.left + w, bottom, null)
                    bitmapPaint.colorFilter = BackdropBlur.classicTone(light, 0.75f, 1.0f, 0.0f, 0.24f)
                    canvas.drawBitmap(bmp, android.graphics.Rect(sx, sy, sx + sw, sy + sh), android.graphics.RectF(b.left.toFloat(), top, b.left + w, bottom), bitmapPaint)
                    bitmapPaint.colorFilter = null
                    classicMask.shader = BackdropBlur.fadeShader(top, bottom, NowPlayingCoverView.BOTTOM_FADE)
                    canvas.drawRect(b.left.toFloat(), top, b.left + w, bottom, classicMask)
                    canvas.restoreToCount(save)
                }
                return
            }
            if (UiMode.tint && bitmap?.isRecycled == false) {   // TINT: flat surface + soft oval gradient, no blur
                windowColor?.let { canvas.drawColor(it()); return }
                canvas.drawColor(tintedVeil)
                gradientPaint.shader = BackdropBlur.tintGradient(b.left.toFloat(), b.top.toFloat(), b.width().toFloat(), b.height().toFloat(), tintedVeil, light, false)
                canvas.drawRect(b, gradientPaint)
                return
            }
            canvas.drawColor(if (light) LIGHT_SURFACE else DARK_SURFACE)
            bitmap?.takeIf { !it.isRecycled }?.let { bmp ->
                val scale = maxOf(b.width() / bmp.width.toFloat(), b.height() / bmp.height.toFloat())
                val sw = (b.width() / scale).toInt().coerceIn(1, bmp.width)
                val sh = (b.height() / scale).toInt().coerceIn(1, bmp.height)
                val sx = (bmp.width - sw) / 2
                val sy = (bmp.height - sh) / 2
                srcRect.set(sx, sy, sx + sw, sy + sh)
                canvas.drawBitmap(bmp, srcRect, b, bitmapPaint)
            }
            if (false && topEase) {   // Simplified Fusion 35: the cover fills the top now, so the Blur page is one veil layer without the 50 % top half
                // simplified 131: the upper half of the page background carries 50% less veil (the blurred cover shows through more); a smooth blend between 40% and 60% of the height, the lower half is unchanged
                val rgb = tintedVeil and 0x00FFFFFF; val al = tintedVeil ushr 24
                val low = ((al * 0.5f).toInt() shl 24) or rgb
                veilPaint.shader = android.graphics.LinearGradient(0f, b.top.toFloat(), 0f, b.bottom.toFloat(), intArrayOf(low, low, tintedVeil, tintedVeil), floatArrayOf(0f, 0.4f, 0.6f, 1f), android.graphics.Shader.TileMode.CLAMP)
                canvas.drawRect(b, veilPaint)
            } else
            canvas.drawColor(tintedVeil)   // Hifi 1.53: veil 60% -> 70%; Hifi 1.36: veil 50% -> 60% (still one flat layer, no gradient)
        }

        override fun setAlpha(alpha: Int) { }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { }
        @Suppress("DEPRECATION")
        override fun getOpacity(): Int = android.graphics.PixelFormat.OPAQUE
    }

    /**
     * Hifi 1.44: the Now Playing cover is the whole picture, fitted to the full screen width (no left/right cut), sitting right above the title row.
     * It is sharp and plain (no veil, no extra layer). Its top and bottom edges fade completely into the blurred backdrop behind it, so the blur
     * closes both edges exactly; whatever room is left above it (status bar / header) is the blur too. The bottom fade ends at the top of
     * the title row (the header gap is ignored); the Hi-Res logo and queue button are drawn in front of it.
     */
    /** simplified 148: the box behind the play / pause icon. Paused = round box; playing = it grows to the left and fades out (transparent at the left end). */
    private inner class PlayBoxView(context: Context, private val accentOf: () -> Int) : View(context) {
        private var progress = 0f
        private var anim: android.animation.ValueAnimator? = null
        private var target = false
        private var inited = false
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val rect = android.graphics.RectF()
        private val boxPath = android.graphics.Path()
        fun setPlaying(playing: Boolean) {
            if (inited && playing == target) { invalidate(); return }
            target = playing
            anim?.cancel()
            val to = if (playing) 1f else 0f
            if (!inited || !isAttachedToWindow) { inited = true; progress = to; invalidate(); return }
            anim = android.animation.ValueAnimator.ofFloat(progress, to).apply {
                duration = 260
                interpolator = SOFT_LAND
                addUpdateListener { progress = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        override fun onDraw(canvas: android.graphics.Canvas) {
            val d = resources.displayMetrics.density
            val h = height.toFloat(); val w = width.toFloat()
            if (h <= 0f || w <= 0f) return
            val rightEdge = w - SEEK_SIDE_PAD_DP * d
            val maxLen = minOf(w * 0.56f, rightEdge - (SEEK_SIDE_PAD_DP + 42 + 2 + 88 + 8) * d)   // simplified 176: stops right of the clear / previous / next icons   // simplified 169: back to the earlier length
            val len = h + (maxLen - h).coerceAtLeast(0f) * progress
            val left = rightEdge - len
            val a = accentOf()
            val full = a or (0xFF shl 24)   // simplified 157: solid accent of the cover (no transparency)
            rect.set(left, 0f, rightEdge, h)
            // the square at the right end stays solid; the extension fades from solid (near the square) to transparent (left end)
            val startCol = (a and 0x00FFFFFF) or (((0xFF * (1f - progress)).toInt()) shl 24)
            paint.shader = android.graphics.LinearGradient(left, 0f, rightEdge - h * 0.4f, 0f, startCol, a or (0xFF shl 24), android.graphics.Shader.TileMode.CLAMP)
            // simplified 169: the right corners stay round; the left corners flatten while the box grows (paused = round on every side), so the fade has no rounded end
            val rr = if (UiMode.classic) h / 2f else 16f * d; val rl = rr * (1f - progress)   // CLASSIC: a circle at rest
            boxPath.reset(); boxPath.addRoundRect(rect, floatArrayOf(rl, rl, rr, rr, rr, rr, rl, rl), android.graphics.Path.Direction.CW)
            canvas.drawPath(boxPath, paint)
        }
    }

    private class NowPlayingCoverView(context: Context) : View(context) {
        var topInset = 0
        var light = false   // Hifi 2.60: Classic tone of the cover
        var bitmap: android.graphics.Bitmap? = null
            set(value) { field = value; invalidate() }
        /** simplified 126: Now Playing cover = a rounded picture (no fade) under [limitTop] and above the progress bar ([barLineProvider]: the line of the bar, in this view's own coordinates). */
        var limitTop = 0
        var barLineProvider: (() -> Int?)? = null
        var infoBaselineProvider: (() -> Int?)? = null
        var hiRes = false
            set(value) { field = value; invalidate() }
        private val badge by lazy { HiResBadgeDrawable(context) }
        private val clipPath = android.graphics.Path()
        private val srcSquare = android.graphics.Rect()
        private val dstRect = android.graphics.RectF()
        private val bitmapPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)

        // Simplified Fusion 24: playing / pause animation of the main cover
        private var playing = false
        private var flyTarget = 0f      // CLASSIC: 0 = paused (close to the page), 1 = playing (flies up a little)
        private var fly = 0f
        /** Simplified Fusion 25: TINT: the disc angle follows the song position (0..1 of the track = one turn), so it is right after closing the app, a seek or a theme change. */
        var positionProvider: (() -> Float)? = null
        var durationProvider: (() -> Int)? = null
        private var lastFrame = 0L
        private var inited = false
        private val flyAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 520L
            interpolator = android.view.animation.DecelerateInterpolator(1.6f)
        }
        private val pauseLater = Runnable { setFlyTarget(0f) }
        private val frame = Runnable { tick() }

        fun setPlaying(value: Boolean) {
            val first = !inited; inited = true
            playing = value
            removeCallbacks(pauseLater)
            if (first) { flyTarget = if (value) 1f else 0f; fly = flyTarget }
            else if (value) setFlyTarget(1f) else postDelayed(pauseLater, 350L)   // a short gap between two tracks does not drop the cover
            startSpin()
            invalidate()
        }

        private fun setFlyTarget(t: Float) {
            if (flyTarget == t) return
            flyTarget = t
            val from = fly
            flyAnim.cancel()
            flyAnim.removeAllUpdateListeners()
            val blurLook = !UiMode.classic && !UiMode.tint   // Simplified Fusion 32: the Blur fade is slower and the same speed both ways
            flyAnim.duration = if (blurLook) 1100L else 520L
            flyAnim.interpolator = if (blurLook) android.view.animation.AccelerateDecelerateInterpolator() else android.view.animation.DecelerateInterpolator(1.6f)
            flyAnim.addUpdateListener { fly = from + (flyTarget - from) * (it.animatedValue as Float); invalidate() }
            flyAnim.start()
        }

        private fun startSpin() {
            if (!UiMode.tint || !playing || !isAttachedToWindow || visibility != VISIBLE || windowVisibility != VISIBLE) return
            if (lastFrame == 0L) { lastFrame = android.os.SystemClock.uptimeMillis(); postOnAnimation(frame) }
        }

        private fun tick() {
            if (!UiMode.tint || !playing || !isAttachedToWindow || visibility != VISIBLE || windowVisibility != VISIBLE) { lastFrame = 0L; return }
            val now = android.os.SystemClock.uptimeMillis()
            lastFrame = now
            invalidate()
            // Simplified Fusion 36: redraw only when the rim of the disc has moved about one pixel: a long track turns slowly, so it needs far fewer redraws (about 18 a second for 4 minutes, 7 for 10)
            val dur = (durationProvider?.invoke() ?: 0).coerceAtLeast(1)
            val rimPx = (width * 0.611f).coerceAtLeast(100f)
            val gap = ((57.3f / rimPx) / (360f / dur)).toLong().coerceIn(40L, 250L)
            postDelayed(frame, gap)
        }

        override fun onAttachedToWindow() { super.onAttachedToWindow(); startSpin() }
        override fun onDetachedFromWindow() { removeCallbacks(frame); removeCallbacks(pauseLater); lastFrame = 0L; flyAnim.cancel(); super.onDetachedFromWindow() }
        /** Simplified Fusion 28: nothing is drawn while the app is in the background or the screen is off, so the loop stops there (music keeps playing). */
        override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); if (visibility == VISIBLE) startSpin() else { removeCallbacks(frame); lastFrame = 0L } }
        override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView, visibility); if (visibility == VISIBLE) startSpin() else lastFrame = 0L }

        /**
         * Simplified Fusion 11: one static cover, 80 % of the size of Fusion 10, in the middle of the screen width and of the room
         * between the status bar and the info line above the progress bar.
         */
        private fun coverRect(): android.graphics.RectF? {
            val barLine = barLineProvider?.invoke()?.toFloat() ?: return null
            val d = resources.displayMetrics.density
            val areaTop = limitTop + 12f * d
            val areaBottom = barLine - COVER_BAR_GAP_DP * d
            val availH = areaBottom - areaTop
            if (availH < 40f * d || width <= 0) return null
            val base = minOf(availH, width - (22f + DOTS_COLUMN_DP) * d) * COVER_SCALE
            val bottom = areaTop + (availH + base) / 2f   // Simplified Fusion 13: the bottom edge stays where it was in 12, the cover grows upwards
            val side = base * COVER_GROW
            val left = (width - side) / 2f
            dstRect.set(left, bottom - side, left + side, bottom)
            return dstRect
        }

        fun coverBottom(): Float? = coverRect()?.bottom

        private val fullPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        private val maskPaint = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        private var maskHeight = 0f
        private var maskFade = 0f
        private val badgeRect = android.graphics.Rect()

        /** BLUR: the cover of Hifi Simplified (up to build 125): the whole picture across the screen from the very top, its lower 40 % fading softly into the blur. */
        private fun drawFullCover(canvas: android.graphics.Canvas, bmp: android.graphics.Bitmap) {
            val w = width.toFloat()
            if (w <= 0f || height <= 0) return
            val coverH = w * bmp.height / bmp.width
            val save = canvas.saveLayer(0f, 0f, w, coverH, null)
            dstRect.set(0f, 0f, w, coverH)
            canvas.drawBitmap(bmp, null, dstRect, fullPaint)
            // Simplified Fusion 29: paused = the fade reaches up to the middle of the cover, playing = the fade sinks to the usual 40 %
            val fade = PAUSED_FADE + (BOTTOM_FADE - PAUSED_FADE) * fly
            if (maskHeight != coverH || maskFade != fade) { maskPaint.shader = BackdropBlur.fadeShader(0f, coverH, fade); maskHeight = coverH; maskFade = fade }
            canvas.drawRect(0f, 0f, w, coverH, maskPaint)
            canvas.restoreToCount(save)
            if (hiRes) {   // Simplified Fusion 16: right edge on the 22dp side gap, bottom level with the text of the info line
                val under = coverRect()?.bottom ?: return
                val d = resources.displayMetrics.density
                val textBottom = under + INFO_UNDER_COVER_DP * d + (infoBaselineProvider?.invoke() ?: return)
                val box = w * 0.7f; val inset = box * 0.04f   // the badge draws itself this far inside its bounds (same size as in 15)
                val right = w - 22f * d + inset
                badgeRect.set((right - box).toInt(), 0, Math.round(right), Math.round(textBottom + inset))
                badge.bounds = badgeRect
                badge.draw(canvas)
            }
        }

        private val discPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
        private val ringPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val discShadowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
        private val sheenPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
        private val discPath = android.graphics.Path()
        private val discShadowPath = android.graphics.Path()
        private val discMatrix = android.graphics.Matrix()
        private var discBitmap: android.graphics.Bitmap? = null
        private var discKey = 0f

        /**
         * TINT: the cover as a CD (his mockup): a large disc that runs off the top and the left of the screen, hole with its stacking ring
         * at the upper left, a thin line inside the rim, a faint sheen and a soft shadow. Its bottom is level with the bottom of the info block.
         */
        private fun drawDisc(canvas: android.graphics.Canvas, bmp: android.graphics.Bitmap, coverBottom: Float) {
            val d = resources.displayMetrics.density
            val w = width.toFloat()
            // Simplified Fusion 18: 5dp smaller round the same centre (the hole stays), so the bottom is level with the text of the info line
            val full = w * 0.611f
            val radius = full - 5f * d
            val cx = w * 0.2475f; val cy = coverBottom + 32f * d - full
            val bottom = cy + radius
            val hole = 44f * d           // Simplified Fusion 19: the black spindle clamp (was a 54dp see-through hole)
            val clear = 62f * d          // clear plastic up to the stacking ring
            val hub = 80f * d            // mirror band up to where the print starts
            val key = bottom * 10000f + w
            if (discBitmap !== bmp || discKey != key) {
                discBitmap = bmp; discKey = key
                // the whole picture sits on the visible part of the disc (screen top to disc bottom, ending at the disc's right edge)
                val sq = minOf(bmp.width, bmp.height)
                // Simplified Fusion 26: the picture is centred on the disc centre (the square of the cover = the disc's bounding square), so it turns round its own middle
                val k = 2f * radius / sq
                discMatrix.reset()
                discMatrix.setTranslate(-(bmp.width - sq) / 2f, -(bmp.height - sq) / 2f)
                discMatrix.postScale(k, k)
                discMatrix.postTranslate(cx - radius, cy - radius)
                discPaint.shader = android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP).apply { setLocalMatrix(discMatrix) }
                discPath.reset(); discPath.fillType = android.graphics.Path.FillType.EVEN_ODD
                discPath.addCircle(cx, cy, radius, android.graphics.Path.Direction.CW)
                discPath.addCircle(cx, cy, hole, android.graphics.Path.Direction.CW)
                val outer = radius + 24f * d; val sy = cy + 5f * d
                discShadowPaint.shader = android.graphics.RadialGradient(cx, sy, outer, intArrayOf(0x47000000, 0x47000000, 0x1A000000, 0),
                    floatArrayOf(0f, (radius - 6f * d) / outer, (radius + 9f * d) / outer, 1f), android.graphics.Shader.TileMode.CLAMP)
                discShadowPath.reset(); discShadowPath.fillType = android.graphics.Path.FillType.EVEN_ODD
                discShadowPath.addCircle(cx, sy, outer, android.graphics.Path.Direction.CW)
                discShadowPath.addCircle(cx, cy, radius - 8f * d, android.graphics.Path.Direction.CW)
                val clearR = 62f * d; val hubR = 80f * d
                hubSheenPaint.style = android.graphics.Paint.Style.STROKE; hubSheenPaint.strokeWidth = hubR - clearR
                hubSheenPath.reset(); hubSheenPath.addCircle(cx, cy, (clearR + hubR) / 2f, android.graphics.Path.Direction.CW)
                hubSheenPaint.shader = android.graphics.SweepGradient(cx, cy,
                    intArrayOf(0x0DFFFFFF, 0x73FFFFFF, 0x0DFFFFFF, 0x1A000000, 0x0DFFFFFF, 0x59FFFFFF, 0x0DFFFFFF, 0x1A000000, 0x0DFFFFFF),
                    floatArrayOf(0f, 0.11f, 0.22f, 0.36f, 0.50f, 0.61f, 0.72f, 0.86f, 1f))
                knobColor = 0
                sheenPaint.shader = android.graphics.SweepGradient(cx, cy,
                    intArrayOf(0, 0x26FFFFFF, 0, 0, 0x1AFFFFFF, 0, 0),
                    floatArrayOf(0f, 0.09f, 0.20f, 0.52f, 0.62f, 0.72f, 1f))
            }
            canvas.drawPath(discShadowPath, discShadowPaint)
            val turn = canvas.save()
            canvas.rotate((positionProvider?.invoke() ?: 0f).coerceIn(0f, 1f) * 360f, cx, cy)   // only the picture turns, light / shadow / spindle stay
            canvas.drawPath(discPath, discPaint)
            canvas.restoreToCount(turn)
            canvas.drawPath(discPath, sheenPaint)
            ringPaint.style = android.graphics.Paint.Style.STROKE
            fun ring(r: Float, width: Float, color: Int) { ringPaint.strokeWidth = width; ringPaint.color = color; canvas.drawCircle(cx, cy, r, ringPaint) }
            ring((clear + hub) / 2f, hub - clear, 0x4DE6E9EE)        // mirror band
            ring((hole + clear) / 2f, clear - hole, 0x2EFFFFFF)      // clear plastic
            ring(hub, 1f * d, 0x80FFFFFF.toInt())
            ring(clear, 2f * d, 0x66FFFFFF)                          // stacking ring
            ring(clear + 1.5f * d, 1f * d, 0x40000000)
            canvas.drawPath(hubSheenPath, hubSheenPaint)             // the light caught by the mirror band (spins round the spindle)
            drawSpindle(canvas, cx, cy, hole, d)
            ring(radius - 7f * d, 2f * d, 0x40FFFFFF)                // line inside the rim
            ring(radius - 0.5f * d, 1f * d, 0x66000000)
            if (hiRes) {   // on the right, above the two info lines
                val box = w * 0.7f; val inset = box * 0.04f
                val right = w - 22f * d + inset
                badgeRect.set((right - box).toInt(), 0, Math.round(right), Math.round(coverBottom - 8f * d + inset))
                badge.bounds = badgeRect
                badge.draw(canvas)
            }
        }

        private val hubSheenPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
        private val hubSheenPath = android.graphics.Path()
        private val knobPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
        private val spindlePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)

        /** The page colour (it follows the cover): the spindle is tinted with it so it belongs to the page. */
        var surfaceProvider: (() -> Int)? = null
        private var knobColor = 0
        private var knobCentre = 0f

        private val groovePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.DITHER_FLAG)
        private val groovePath = android.graphics.Path()

        /**
         * Simplified Fusion 21: ONE spindle for the dark and the light theme (the dark one): only the hue comes from the page colour, the
         * brightness and the strength of the tint are fixed. Brushed metal cap, fine circular grooves and two soft light streaks like on a CD.
         */
        private fun drawSpindle(canvas: android.graphics.Canvas, cx: Float, cy: Float, r: Float, d: Float) {
            val surface = (surfaceProvider?.invoke() ?: 0xFF303030.toInt()) or 0xFF000000.toInt()
            val hsv = FloatArray(3); Color.colorToHSV(surface, hsv)
            val hue = hsv[0]
            val tint = if (hsv[1] < 0.04f) 0f else 0.24f   // a grey cover stays neutral
            fun shade(value: Float, strength: Float = tint) = Color.HSVToColor(floatArrayOf(hue, strength, value))
            val deep = shade(0.14f)
            val key = shade(0.5f)
            if (knobColor != key || knobCentre != cy) {
                knobColor = key; knobCentre = cy
                val lo = shade(0.34f); val mid = shade(0.50f, tint * 0.8f); val hi = shade(0.76f, tint * 0.5f)
                knobPaint.shader = android.graphics.SweepGradient(cx, cy, intArrayOf(mid, hi, lo, mid, hi, lo, mid),
                    floatArrayOf(0f, 0.12f, 0.31f, 0.50f, 0.62f, 0.81f, 1f))
                groovePaint.style = android.graphics.Paint.Style.STROKE; groovePaint.strokeWidth = r - 20f * d
                groovePaint.shader = android.graphics.SweepGradient(cx, cy,
                    intArrayOf(0x05FFFFFF, 0x4DFFFFFF, 0x05FFFFFF, 0x05FFFFFF, 0x4DFFFFFF, 0x05FFFFFF, 0x05FFFFFF),
                    floatArrayOf(0f, 0.12f, 0.26f, 0.50f, 0.62f, 0.76f, 1f))
                groovePath.reset(); groovePath.addCircle(cx, cy, (r + 20f * d) / 2f, android.graphics.Path.Direction.CW)
            }
            val p = spindlePaint
            fun dot(radius: Float, color: Int) { p.style = android.graphics.Paint.Style.FILL; p.color = color; canvas.drawCircle(cx, cy, radius, p) }
            fun line(radius: Float, width: Float, color: Int) { p.style = android.graphics.Paint.Style.STROKE; p.strokeWidth = width; p.color = color; canvas.drawCircle(cx, cy, radius, p) }
            dot(r, deep)
            canvas.drawPath(groovePath, groovePaint)                       // light on the clamp
            var g = 23f
            while (g < 42f) { line(g * d, 0.6f * d, 0x17FFFFFF); g += 3f }  // circular grooves
            line(r - 0.5f * d, 1f * d, 0x59FFFFFF)
            canvas.drawCircle(cx, cy, 20f * d, knobPaint)
            for (ring in floatArrayOf(8.5f, 11.5f, 14.5f, 17.5f)) { line(ring * d, 0.5f * d, 0x2E000000); line((ring + 0.8f) * d, 0.5f * d, 0x2EFFFFFF) }
            line(20f * d, 1f * d, 0x66000000)
            dot(5f * d, deep)
            line(5.5f * d, 0.6f * d, 0x66FFFFFF)
        }

        private var shadowBitmap: android.graphics.Bitmap? = null
        private var shadowSide = 0
        private val shadowPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG)
        private val shadowDest = android.graphics.RectF()

        /** Hifi Fusion Classic drop shadow: blurred once into a quarter-size bitmap (mask filters do not work on the hardware canvas). */
        private fun drawShadow(canvas: android.graphics.Canvas, cover: android.graphics.RectF) {
            val pad = SHADOW_DP * resources.displayMetrics.density
            val full = (cover.width() + 2f * pad).toInt()
            val w = full / 4
            if (w <= 0) return
            var bmp = shadowBitmap
            if (bmp == null || shadowSide != full) {
                val unit = pad / 4f / 32f   // 1dp of the design, in bitmap pixels
                val p = pad / 4f
                bmp = android.graphics.Bitmap.createBitmap(w, w, android.graphics.Bitmap.Config.ARGB_8888)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0x66 shl 24   // Classic is always white
                    maskFilter = android.graphics.BlurMaskFilter((16f * unit).coerceAtLeast(1f), android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
                android.graphics.Canvas(bmp).drawRect(p + 8f * unit, p + 18f * unit, w - p - 8f * unit, w - p + 8f * unit, paint)
                shadowBitmap = bmp; shadowSide = full
            }
            val s = 0.62f + 0.38f * fly   // paused: a tight shadow close to the page
            val p2 = pad * s
            shadowDest.set(cover.left - p2, cover.top - p2, cover.right + p2, cover.bottom + p2)
            shadowPaint.alpha = (255 * (0.7f + 0.3f * fly)).toInt()
            canvas.drawBitmap(bmp, null, shadowDest, shadowPaint)
        }

        /** Centre of the three dots, in this view's coordinates: where they were with the Fusion 10 cover (right column, 54dp under its top). */
        fun dotsSpot(): android.graphics.PointF? {
            val barLine = barLineProvider?.invoke()?.toFloat() ?: return null
            val d = resources.displayMetrics.density
            val areaBottom = barLine - COVER_BAR_GAP_DP * d
            val availH = areaBottom - (limitTop + 12f * d)
            if (availH < 40f * d || width <= 0) return null
            val fullSide = minOf(availH, width - (22f + DOTS_COLUMN_DP) * d)
            return android.graphics.PointF(width - 22f * d, areaBottom - fullSide + 54f * d)
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            if (classicUi) return   // Hifi 2.61: in Classic the page backdrop draws this (grey) cover, the same on every page
            val bmp = bitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 } ?: return
            if (!UiMode.classic && !UiMode.tint) { drawFullCover(canvas, bmp); return }   // Simplified Fusion 15: BLUR
            val rect = coverRect() ?: return
            if (UiMode.tint) { drawDisc(canvas, bmp, rect.bottom); return }   // Simplified Fusion 17: TINT
            val r = if (UiMode.classic) 0f else 16f * resources.displayMetrics.density   // Simplified Fusion 4: rounded in BLUR / TINT, flat in CLASSIC
            // always a SQUARE (the picture is cropped in the middle, like every other cover)
            val sq = minOf(bmp.width, bmp.height)
            val sx = (bmp.width - sq) / 2; val sy = (bmp.height - sq) / 2
            srcSquare.set(sx, sy, sx + sq, sy + sq)
            if (UiMode.classic) {   // Simplified Fusion 24: playing = 4dp bigger (upwards only, the bottom edge stays) with a wider, stronger shadow
                val e = fly * 4f * resources.displayMetrics.density
                rect.set(rect.left - e / 2f, rect.top - e, rect.right + e / 2f, rect.bottom)
                drawShadow(canvas, rect)
            }
            val save = canvas.save()
            clipPath.reset(); clipPath.addRoundRect(rect, r, r, android.graphics.Path.Direction.CW)
            canvas.clipPath(clipPath)
            canvas.drawBitmap(bmp, srcSquare, rect, bitmapPaint)
            if (hiRes) {
                badge.setBounds(rect.left.toInt(), rect.top.toInt(), rect.right.toInt(), rect.bottom.toInt())
                badge.draw(canvas)
            }
            canvas.restoreToCount(save)
        }

        companion object {
            const val PAUSED_FADE = 0.88f  // BLUR, paused: share of the cover height the fade takes
            const val BOTTOM_FADE = 0.40f  // share of the cover height used to fade its bottom into the blur
            private const val COVER_BAR_GAP_DP = 23f   // the gap of Simplified 209: progress bar 23dp under the cover
            private const val DOTS_COLUMN_DP = 38f     // room kept at the right of the cover for the three dots
            private const val COVER_SCALE = 0.8f
            private const val COVER_GROW = 1.08f
            private const val SHADOW_DP = 32f           // CLASSIC: room around the cover for its drop shadow (as in Hifi Fusion Classic)
        }
    }

    /** The 2/3 column buttons shown in Setting. Changing the choice repaints only the buttons and the album grid. */
    private fun fillColumnButtons(container: LinearLayout) {
        container.removeAllViews()
        container.addView(action("2 COLUMNS", albumGridColumns == 2) { setAlbumColumns(2, container) }, LinearLayout.LayoutParams(0, dp(40), 1f))
        container.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
        container.addView(action("3 COLUMNS", albumGridColumns == 3) { setAlbumColumns(3, container) }, LinearLayout.LayoutParams(0, dp(40), 1f))
    }

    private fun setAlbumColumns(columns: Int, container: LinearLayout) {
        if (albumGridColumns == columns) return
        albumGridColumns = columns
        getPreferences(MODE_PRIVATE).edit().putInt("album_grid_columns", columns).apply()
        fillColumnButtons(container)
        renderLibrary()
    }

    private fun makeSongsPanel() {
        val heading = flatSection().apply { setPadding(0, 0, 0, dp(12)) }
         songSearchInput = EditText(this).apply {
            hint = "Search songs, artists, albums"
            textSize = 14f
            themed { setTextColor(WHITE); setHintTextColor(MUTED); background = shape(LINE, 14) }
            setSingleLine(true)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            setText(songSearchQuery)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(text: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(text: CharSequence?, start: Int, before: Int, count: Int) {
                    songSearchQuery = text?.toString().orEmpty()
                    renderSongs()
                }
                override fun afterTextChanged(text: android.text.Editable?) {}
            })
        }
        heading.addView(songSearchInput, LinearLayout.LayoutParams(-1, dp(46)).apply { bottomMargin = dp(8) })
        songRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(4), 0, dp(8)) }
        heading.addView(songRows)
        songsPanel.addView(heading)
    }

    /** Hifi 1.38: builds the Album mini player and the (empty) queue row list; the queue itself is the floating window of openQueueWindow(). */
    /**
     * simplified 87: the round outline of the mini bar (1.5dp line, 16dp from the screen edges, 6dp from the top and bottom of its 80dp card) that fades out over 25% of its width at one end:
     * on Now Playing at the RIGHT end, on the Albums tab at the LEFT end: so the bar looks cut off at the side where the other page continues it.
     */
    private inner class FadedOutlineDrawable(private val fadeRight: Boolean, lineColor: Int) : android.graphics.drawable.Drawable() {
        private val strokePx = (1.5f * resources.displayMetrics.density).coerceAtLeast(1f)
        fun setLine(c: Int) { if (paint.color != c) { paint.color = c; invalidateSelf() } }   // simplified 101: a palette change only changes the colour of the line
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE; strokeWidth = strokePx; color = lineColor }
        private val maskPaint = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        private val rect = android.graphics.RectF()
        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            val h = strokePx / 2f
            rect.set(b.left + dp(18) + h, b.top + dp(8) + h, b.right - dp(18) - h, b.bottom - dp(8) - h)
            canvas.drawRoundRect(rect, dp(16).toFloat(), dp(16).toFloat(), paint)   // simplified 95: the full outline (no fade out at an end any more)
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    /** simplified 111: the lifted cover is drawn 18% bigger under the finger (an icon picked up on the home screen). */
    private inner class LiftedCoverShadow(v: View) : View.DragShadowBuilder(v) {
        private val scale = 1.18f
        override fun onProvideShadowMetrics(size: android.graphics.Point, touch: android.graphics.Point) {
            val w = (view.width * scale).toInt(); val h = (view.height * scale).toInt()
            size.set(w, h); touch.set(w / 2, h / 2)
        }
        override fun onDrawShadow(canvas: android.graphics.Canvas) {
            canvas.scale(scale, scale)
            view.draw(canvas)
        }
    }

    private class DragAlbum(val indices: List<Int>, val key: String, val name: String, val artist: String)
    private var dragAlbum: DragAlbum? = null
    private var dropAccepted = false
    private var pendingDrop: (() -> Unit)? = null

    /** simplified 109: the drop zone of a lifted album cover: the full queue window when it is open, else the queue box of Now Playing (from its outline top down to the mini bar). */
    private fun queueDropZone(y: Float): Boolean {
        val st = queueStageRef ?: return false
        return y >= st.height - frontZoneTopPx && y <= st.height - queueHostBottomPx
    }

    private fun installAlbumDrop(stage: View) {
        stage.setOnDragListener { _, ev ->
            when (ev.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> dragAlbum != null
                android.view.DragEvent.ACTION_DRAG_LOCATION, android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                    val over = queueDropZone(ev.y)
                    val a = if (over) 0.55f else 1f
                    queueMiniHost?.let { if (it.alpha != a) it.alpha = a }   // the queue dims a little while the cover is over it
                    true
                }
                android.view.DragEvent.ACTION_DRAG_EXITED -> { queueMiniHost?.alpha = 1f; true }
                android.view.DragEvent.ACTION_DROP -> {
                    queueMiniHost?.alpha = 1f
                    val d = dragAlbum
                    if (d != null && queueDropZone(ev.y)) {
                        dropAccepted = true
                        // simplified 110: nothing waits in the queue: the album plays at once; otherwise it is added at the end
                        if (playbackQueue.isEmpty() || playbackOrder.size <= 1) pendingDrop = { playTrackAt(d.indices.first(), true, d.indices, true) }   // simplified 151: only the playing track in the list (no Clear shown) = it is replaced by the dropped album, which starts at once
                        else addAlbumToQueue(d.indices, d.key, "", d.name, d.artist)
                        true
                    } else false
                }
                android.view.DragEvent.ACTION_DRAG_ENDED -> { queueMiniHost?.alpha = 1f; dragAlbum = null; albumStripCovers?.putBack(); pendingDrop?.let { pendingDrop = null; handler.post(it) }; true }
                else -> true
            }
        }
    }

    private var albumStrip: LinearLayout? = null
    private var albumStripCovers: AlbumStripScroller? = null
    private var albumStripSig: String? = null
    private var albumStripFolder: String? = null
    private var albumStripMore: View? = null
    private var albumStripHint: TextView? = null

    /**
     * simplified 86: the covers of the Now Playing box scroll sideways by the finger (free, no snapping). A cover that reaches the left end does not leave: it STAYS at the first cover's
     * place and piles up there (smaller and fainter the deeper it lies, like the cards of the iOS app switcher); the next cover slides over it. The covers pass UNDER the half tile on the right.
     * Pulled past the right end (the last cover next to the tile) or the left end, the row springs back to the regular grid spacing.
     */
    private inner class AlbumStripScroller(ctx: Context) : FrameLayout(ctx) {
        private val pitch = dp(66)        // Simplified Fusion 7: gap between the albums 9dp (cover 57 + 9; was 6dp)
        private val pitchOld = dp(69)        // cover 52dp + gap 12dp (simplified 103: mini bar +10%: covers 47 -> 52dp)
        private val coverW = dp(57)   // simplified 113: mini bar +10% again (covers 52 -> 57dp, bar 81 -> 89dp)
        private var count = 0
        private var factory: ((Int) -> View)? = null
        private val live = java.util.TreeMap<Int, View>()   // simplified 93: only the covers near the screen exist (the row holds ALL albums)
        private var scrollPx = 0f
        private var maxScroll = 0
        private val scroller = android.widget.OverScroller(ctx)
        private var vt: android.view.VelocityTracker? = null
        private var downX = 0f; private var downY = 0f; private var lastX = 0f
        private var dragging = false
        private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop
        private val minFling = android.view.ViewConfiguration.get(ctx).scaledMinimumFlingVelocity
        private val tick = object : Runnable {
            override fun run() {
                if (scroller.computeScrollOffset()) { scrollPx = scroller.currX.toFloat(); place(); postOnAnimation(this) }
            }
        }

        // simplified 110: a lifted cover leaves its place: the covers after it close the gap (and open it again when the cover is put back), like an icon of the home screen
        private var hiddenIdx = -1
        private var hideP = 0f
        private var hideAnim: android.animation.ValueAnimator? = null
        private fun slot(i: Int): Float = if (hiddenIdx in 0 until i) i - hideP else i.toFloat()
        fun indexOfCover(v: View): Int = live.entries.firstOrNull { it.value === v }?.key ?: -1
        fun liftCover(i: Int) {
            hideAnim?.cancel()
            hiddenIdx = i; hideP = 0f
            hideAnim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 220L; interpolator = SOFT_LAND
                addUpdateListener { hideP = it.animatedValue as Float; recompute(); place() }
                start()
            }
            place()
        }
        /** the lifted cover was not dropped on the queue: the covers open the gap again and the cover comes back to its place. */
        fun putBack() {
            if (hiddenIdx < 0) return
            hideAnim?.cancel()
            val from = hideP
            hideAnim = android.animation.ValueAnimator.ofFloat(from, 0f).apply {
                duration = 220L; interpolator = SOFT_LAND
                addUpdateListener { hideP = it.animatedValue as Float; recompute(); place() }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(a: android.animation.Animator) {
                        val h = hiddenIdx; hiddenIdx = -1; hideP = 0f; recompute(); place()
                        live[h]?.let { v -> v.alpha = 0f; v.animate().alpha(1f).setDuration(120L).start() }
                    }
                })
                start()
            }
        }
        private fun resetHidden() { hideAnim?.cancel(); hiddenIdx = -1; hideP = 0f }

        /** Simplified Fusion 5: a "<" stands at the right, its right end on the 22dp side gap; the covers fade out softly before it and come out of that fade. */
        private val arrowW = 6f * resources.displayMetrics.density
        private val arrowH = 10f * resources.displayMetrics.density
        private val cutPx = dp(34)    // from the right edge: the covers are fully gone here (22dp gap + 6dp arrow + 6dp of air)
        private val fadeLen = dp(32)  // Simplified Fusion 6: soft fade to the left of that point (was a straight cut)
        private val fadePaint = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        private val arrowPath = android.graphics.Path()
        private val arrowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { style = android.graphics.Paint.Style.STROKE }
        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            if (count <= 0) { super.dispatchDraw(canvas); return }   // no albums yet: only the text
            val w = width.toFloat(); val h = height.toFloat()
            val save = canvas.saveLayer(0f, 0f, w, h, null)
            super.dispatchDraw(canvas)
            // ease in / ease out, fully clear from [end] to the screen edge
            val end = w - cutPx
            fadePaint.shader = android.graphics.LinearGradient(end - fadeLen, 0f, end, 0f, intArrayOf(-1, 0xD7FFFFFF.toInt(), 0x80FFFFFF.toInt(), 0x28FFFFFF, 0), floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRect(end - fadeLen, 0f, w, h, fadePaint)
            canvas.restoreToCount(save)
            // BLUR / TINT: a bit bold with round ends; CLASSIC: thinner and flat
            val d = resources.displayMetrics.density
            val round = !UiMode.classic
            arrowPaint.color = ICON_SOFT
            arrowPaint.strokeWidth = (if (round) 2.2f else 1.4f) * d
            arrowPaint.strokeCap = if (round) android.graphics.Paint.Cap.ROUND else android.graphics.Paint.Cap.BUTT
            arrowPaint.strokeJoin = if (round) android.graphics.Paint.Join.ROUND else android.graphics.Paint.Join.MITER
            val right = w - dp(22) - (if (round) arrowPaint.strokeWidth / 2f else 0f)
            val cy = h / 2f
            arrowPath.reset()
            arrowPath.moveTo(right, cy - arrowH / 2f)
            arrowPath.lineTo(right - arrowW, cy)
            arrowPath.lineTo(right, cy + arrowH / 2f)
            canvas.drawPath(arrowPath, arrowPaint)
        }

        fun setItems(n: Int, keepScroll: Boolean = false, make: (Int) -> View) {
            val keep = if (keepScroll) scrollPx else 0f
            scroller.abortAnimation()
            for (v in live.values) removeView(v)
            live.clear()
            resetHidden()
            count = n; factory = make; scrollPx = keep
            recompute(); scrollPx = scrollPx.coerceIn(0f, maxScroll.toFloat()); place()
        }

        override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); recompute(); place() }
        // simplified 100: after every layout pass (a retint re-sets the padding/background of the box ~1s after an album change) and every (re)attach the covers are placed and repainted again
        override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(changed, l, t, r, b); if (scroller.isFinished) place() }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); refresh() }
        override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); if (isVisible) refresh() }
        /**
         * simplified 102: a slide of the finger always brought the covers back, a plain invalidate (build 100/101) never did: the slide changes the PROPERTIES of the covers (translation).
         * So a refresh now (1) makes the covers new (fresh views, fresh draw state; the bitmaps come from the cache at once) unless the row is moving or touched, and (2) really changes
         * the translation of every cover and of the row itself (0.5 px and back inside the same frame, nothing visible).
         */
        fun refresh(hard: Boolean = true) {
            recompute()
            if (hard && scroller.isFinished && !dragging) {
                for (v in live.values) removeView(v)
                live.clear()
            }
            place()
            for (v in live.values) { val t = v.translationX; v.translationX = t + 0.5f; v.translationX = t; v.invalidate() }
            val st = translationX; translationX = st + 0.5f; translationX = st
            invalidate()
        }

        /** simplified 102: look first (the state a vanished row is in), then refresh. */
        var lastTouchMs = 0L
        fun checkAndRefresh(tag: String, late: Boolean) {
            // simplified 135: a hard refresh re-makes the covers: never while a finger is on the row, a cover is lifted or a drag runs (it cancelled the touch and hold right after a Clear)
            if (hiddenIdx >= 0 || dragAlbum != null || android.os.SystemClock.uptimeMillis() - lastTouchMs < 1500L) return
            refresh()
        }

        private fun recompute() {
            val eff = if (hiddenIdx >= 0) count - hideP else count.toFloat()
            maxScroll = if (count == 0 || width <= 0) 0 else (((eff - 1f) * pitch).toInt() + coverW - (width - cutPx - fadeLen)).coerceAtLeast(0)
            if (scrollPx > maxScroll && scroller.isFinished && !dragging) scrollPx = maxScroll.toFloat()
        }

        /** The covers are placed by translation: a cover at the left end stays at x = 0 and sinks into the pile. */
        private fun place() {
            val make = factory
            if (make != null && count > 0 && width > 0) {
                // the covers that can be seen: the pile at the left (it fades out after about 3 covers) up to the right edge; two more on each side stay ready
                val lo = (Math.floor((scrollPx / pitch - 3.5f).toDouble()).toInt() - 1).coerceAtLeast(0)
                val hi = (Math.ceil(((scrollPx + width) / pitch).toDouble()).toInt() + 1).coerceAtMost(count - 1)
                val gone = live.keys.filter { it < lo || it > hi }
                for (k in gone) { live.remove(k)?.let { removeView(it) } }
                for (i in lo..hi) {
                    if (live.containsKey(i)) continue
                    val v = make(i)
                    val pos = live.headMap(i).size   // covers stay sorted by number (later = on top); the arrow is the last child
                    addView(v, pos, FrameLayout.LayoutParams(dp(57), dp(57), Gravity.START or Gravity.CENTER_VERTICAL))
                    live[i] = v
                }
            }
            for ((i, v) in live) {
                if (i == hiddenIdx) { v.visibility = View.INVISIBLE; continue }   // the lifted cover: its picture is the drag shadow now
                val p = slot(i) * pitch - scrollPx
                if (p >= 0f) { v.translationX = p; v.scaleX = 1f; v.scaleY = 1f; v.alpha = 1f; v.visibility = View.VISIBLE }
                else {
                    val d = (-p / pitch)
                    v.translationX = 0f
                    val sc = 1f - 0.07f * minOf(d, 3f)
                    v.scaleX = sc; v.scaleY = sc
                    v.alpha = (1f - 0.3f * d).coerceIn(0f, 1f)
                    v.visibility = if (v.alpha <= 0.02f) View.INVISIBLE else View.VISIBLE   // no touches on what has sunk out of sight
                }
            }
        }

        override fun onInterceptTouchEvent(e: MotionEvent): Boolean {
            lastTouchMs = android.os.SystemClock.uptimeMillis()
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x; downY = e.y; lastX = e.x; dragging = false
                    if (count > 0 && e.x > width - cutPx) return true
                    vt?.recycle(); vt = android.view.VelocityTracker.obtain(); vt?.addMovement(e)
                    if (!scroller.isFinished) { scroller.abortAnimation(); dragging = true; parent?.requestDisallowInterceptTouchEvent(true) }   // a touch stops a running glide and grabs the row
                }
                MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(e)
                    if (!dragging && maxScroll > 0 && kotlin.math.abs(e.x - downX) > slop && kotlin.math.abs(e.x - downX) > kotlin.math.abs(e.y - downY)) {
                        dragging = true; lastX = e.x; parent?.requestDisallowInterceptTouchEvent(true)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { if (!dragging) { vt?.recycle(); vt = null } }
            }
            return dragging
        }

        override fun onTouchEvent(e: MotionEvent): Boolean {
            if (vt == null) vt = android.view.VelocityTracker.obtain()
            if (e.actionMasked != MotionEvent.ACTION_DOWN) vt?.addMovement(e) else { vt?.clear(); vt?.addMovement(e); downX = e.x; downY = e.y; lastX = e.x }
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> return true
                MotionEvent.ACTION_MOVE -> {
                    if (!dragging && maxScroll > 0 && kotlin.math.abs(e.x - downX) > slop && kotlin.math.abs(e.x - downX) > kotlin.math.abs(e.y - downY)) { dragging = true; lastX = e.x; parent?.requestDisallowInterceptTouchEvent(true) }
                    if (dragging) {
                        val dx = e.x - lastX; lastX = e.x
                        val out = scrollPx < 0f || scrollPx > maxScroll
                        scrollPx -= if (out) dx * 0.4f else dx   // beyond an end the row follows the finger only a little (rubber band)
                        place()
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        vt?.computeCurrentVelocity(1000)
                        val vx = vt?.xVelocity ?: 0f
                        val x = scrollPx.toInt()
                        if (scrollPx < 0f || scrollPx > maxScroll) scroller.springBack(x, 0, 0, maxScroll, 0, 0)
                        else if (kotlin.math.abs(vx) > minFling) scroller.fling(x, 0, (-vx).toInt(), 0, 0, maxScroll, 0, 0, dp(36), 0)
                        else scroller.abortAnimation()
                        postOnAnimation(tick)
                    } else (parent as? View)?.performClick()   // a tap on the empty part of the row = a tap on the box
                    dragging = false; vt?.recycle(); vt = null
                }
                MotionEvent.ACTION_CANCEL -> {
                    if (dragging) {
                        val x = scrollPx.toInt()
                        if (scrollPx < 0f || scrollPx > maxScroll) { scroller.springBack(x, 0, 0, maxScroll, 0, 0); postOnAnimation(tick) }
                    }
                    dragging = false; vt?.recycle(); vt = null
                }
            }
            return true
        }
    }

    /** simplified 82: the box of Now Playing: the mini player's round outline, inside it a few album covers (52dp, as the mini player cover) and a "more" tile on the right. */
    private fun makeAlbumStrip(): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            // simplified 101: the background and the padding are set ONCE; the palette retint (~0.9s after an album change) only recolours the outline (before, it replaced the background and the padding of the
            // box, and the covers vanished visually until a finger moved the row)
            background = RippleDrawable(rippleTint(0x0E), null, shape(0xFFFFFFFF.toInt(), 16))   // simplified 109: the bar has no outline (0dp)
            setPadding(dp(22), dp(16), 0, dp(16))   // classic 23: first album 22dp from the left (level with the title, symmetric with the gaps); classic 22: no right padding, the row reaches the screen edge. after the background (the drawable would replace the padding); simplified 103: the row reaches the outline's right edge (16dp), the covers fade out there
            setOnTouchListener { _, _ -> true }   // simplified 95: the box is in front of the queue: its empty area must not pass touches to the rows behind it
            contentDescription = "Albums"   // simplified 93: the Album tab is gone: the box itself has no touch function (only the covers)
        }
        val strip = AlbumStripScroller(this)
        albumStripCovers = strip
        card.addView(strip, LinearLayout.LayoutParams(-1, dp(57)))
        albumStripMore = null   // simplified 103: the arrow tile is gone (it had no function)
        albumStripHint = text("", 12f, MUTED, false).apply { gravity = Gravity.CENTER_VERTICAL; maxLines = 2 }   // simplified 94: the long first-start text lives inside the mini bar
        albumStrip = card
        albumStripSig = null
        card.post { updateAlbumStrip() }
        return card
    }

    /** simplified 82/86: fills the box (up to 8 albums): see the rule in the code. */
    private fun updateAlbumStrip() {
        val strip = albumStripCovers ?: return
        if (tracks.isNotEmpty() && groupCacheTracks !== tracks) {
            val g = tracks.withIndex().groupBy { it.value.folder }
            val (a, n) = albumOrder(g.mapValues { e -> e.value.map { it.value } })
            groupCacheGrouped = g; groupCacheAlbums = a; groupCacheNames = n; groupCacheTracks = tracks
        }
        val cur = tracks.getOrNull(currentIndex)
        val sig = (cur?.folder ?: "none") + "|" + System.identityHashCode(tracks) + "|" + playbackOrder.hashCode() + "|" + autoNextAlbum + "|" + libraryNeedsFolder   // simplified 93: not the track number, so the row does not jump back to the start at every new song of the same album
        if (sig == albumStripSig) return
        albumStripSig = sig
        fun ensureMore() { }   // simplified 103: no arrow tile
        val hint = albumStripHint
        if (tracks.isEmpty()) {
            // simplified 94: no music yet: the long text sits in the mini bar (a tap opens the folder choice); no arrow then
            strip.setItems(0) { View(this) }
            ensureMore()
            albumStripMore?.visibility = View.INVISIBLE
            if (hint != null) {
                hint.text = if (libraryNeedsFolder) "No music yet. Tap here to choose the folder that holds your music." else "Loading your music..."
                hint.isClickable = libraryNeedsFolder
                hint.setOnClickListener(if (libraryNeedsFolder) View.OnClickListener { pickFolder() } else null)
                if (hint.parent !== strip) { (hint.parent as? ViewGroup)?.removeView(hint); strip.addView(hint, 0, FrameLayout.LayoutParams(-1, -1).apply { rightMargin = dp(10) }) }
            }
            return
        }
        if (hint != null && hint.parent === strip) strip.removeView(hint)
        albumStripMore?.visibility = View.VISIBLE
        val names = groupCacheNames
        val grouped = groupCacheGrouped
        val curFolder = cur?.folder.orEmpty()   // simplified 93: with no track chosen yet the row still holds every album (it is the only way to the albums)
        val artist = if (cur == null) "" else names[cur.folder]?.first.orEmpty().ifBlank { cur.artist }.trim()
        val rest = groupCacheAlbums.filter { it != curFolder }
        val sameArtist = if (artist.isBlank()) emptyList() else rest.filter { names[it]?.first.orEmpty().trim().equals(artist, true) }
        val suggestions = rest.sortedBy { (it + curFolder).hashCode() }
        // the rule of the box: 1) the album that plays by itself when this one ends (queued by the user, or the next album of the grid when "Play album" was used),
        // 2) one more album of the same artist (if there is one), 3) suggestions for the next two places (all three when there is no artist album);
        // then (simplified 93, the Album tab is gone: the row holds EVERY album) the other albums of the artist, then all the other albums, the playing album last
        val picks = ArrayList<String>()
        if (cur != null) run {
            val at = playbackOrder.indexOf(currentIndex).coerceAtLeast(0)
            val queued = playbackOrder.drop(at + 1).firstNotNullOfOrNull { i -> tracks.getOrNull(i)?.folder?.takeIf { it != cur.folder } }
            val next = queued ?: if (autoNextAlbum) groupCacheAlbums.indexOf(cur.folder).let { pos -> if (pos >= 0) groupCacheAlbums.getOrNull(pos + 1) else null } else null
            if (next != null && next != cur.folder) picks.add(next)
        }
        sameArtist.firstOrNull { it !in picks }?.let { picks.add(it) }
        for (k in suggestions) { if (picks.size >= 4) break; if (k !in picks) picks.add(k) }
        for (k in sameArtist) { if (k !in picks) picks.add(k) }
        for (k in suggestions) { if (k !in picks) picks.add(k) }
        if (cur != null) picks.add(cur.folder)
        // simplified 112: an album that is lined up as a FULL album (its tracks sit together in the play order: "Play album" or an album added to the queue, the playing one too) leaves the bar;
        // single tracks and shuffled play do not hide anything. It comes back when the queue is cleared / replaced.
        if (playbackOrder.isNotEmpty()) {
            val posOf = HashMap<Int, Int>(playbackOrder.size * 2)
            for ((pos, ix) in playbackOrder.withIndex()) if (!posOf.containsKey(ix)) posOf[ix] = pos
            picks.removeAll { k ->
                val ents = grouped[k].orEmpty()
                val ps = ents.map { posOf[it.index] ?: -1 }
                ents.isNotEmpty() && ents.size >= 2 && ps.none { it < 0 } && (ps.maxOrNull() ?: 0) - (ps.minOrNull() ?: 0) == ents.size - 1
            }
        }
        fun makeCell(key: String): View {
            val entries = grouped[key].orEmpty()
            val first = entries.firstOrNull()?.value ?: return View(this)
            val (namedArtist, namedAlbum) = names[key] ?: ("" to key)
            val rowIndices = entries.sortedWith(compareBy<IndexedValue<Track>> { it.value.trackNumber }.thenBy { it.value.title.lowercase(Locale.ROOT) }).map { it.index }
            val hiRes = entries.any { (it.value.bitDepth ?: 0) >= 24 }
            val cell = ClassicCoverView(this).apply {
                if (hiRes) badge = HiResBadgeDrawable(this@MainActivity, dp(12).toFloat(), circle = UiMode.tint)   // simplified 104: Hi-Res logo on the cover (24-bit tracks), same as the grid
                radiusPx = dp(miniCoverR()).toFloat()   // Simplified Fusion 5: circle in TINT, rounded in BLUR, flat in CLASSIC   // simplified 150: 7 -> 10dp; simplified 102: the rounded corners are drawn by the cover itself (no clipToOutline on a cover that is moved by translation)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(ART, miniCoverR())
                foreground = RippleDrawable(rippleTint(0x25), null, shape(0xFFFFFFFF.toInt(), miniCoverR()))
                isClickable = true; isFocusable = true
                contentDescription = "Open album " + albumLabel(namedArtist, namedAlbum)
                setOnClickListener {
                    albumBackStack.clear()
                    selectedAlbum = key
                    albumPageScrollY = 0
                    renderLibrary()
                    slideToPage("library", slideX = 1)   // straight into that album's songs
                }
                setOnLongClickListener { v ->   // simplified 109: touch and hold lifts the cover (like an icon on the home screen); drop it on the queue = add the album to the queue
                    dragAlbum = DragAlbum(rowIndices, key, namedAlbum.ifBlank { key }, namedArtist)
                    dropAccepted = false
                    v.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS)
                    val data = android.content.ClipData.newPlainText("album", key)
                    val started = if (android.os.Build.VERSION.SDK_INT >= 24) v.startDragAndDrop(data, LiftedCoverShadow(v), null, 0) else false
                    if (!started) dragAlbum = null
                    else albumStripCovers?.let { st -> val ix = st.indexOfCover(v); if (ix >= 0) st.liftCover(ix) }
                    true
                }
            }
            loadArtworkInto(cell, first)
            return cell
        }
        prefetchThumbs(picks.take(40).mapNotNull { k -> grouped[k]?.firstOrNull()?.value })   // simplified 99: the covers of the box are decoded ahead on their own thread
        val keepScroll = albumStripFolder == curFolder && albumStripFolder != null   // simplified 111: a queue change (a cover dropped on the queue) keeps the row where it is
        albumStripFolder = curFolder
        strip.setItems(picks.size, keepScroll) { i -> makeCell(picks[i]) }
        ensureMore()
        // simplified 100: the retint that follows an album change (~0.9s later) made the covers vanish until a finger moved the row: repaint after it
        for (d in longArrayOf(400L, 1100L, 1800L, 3000L, 5000L)) strip.postDelayed({ strip.checkAndRefresh("+" + d + " ms", d >= 1800L) }, d)   // simplified 102: look, then refresh
    }

    /** simplified 105: only the queue list host is built here (the old mini player card is gone). */
    private fun makeMiniPlayer() {
        queueRowsSig = Int.MIN_VALUE
        queueMiniHost = makeAlbumQueueHost()
    }

    /**
     * simplified 48: the Album tab's bottom area = the queue section of Now Playing again (header Clear + album button, the same rows, the same height and bottom fade).
     * The album list ends above it with a short soft fade; a swipe up on its header row pulls the full queue page (origin 1).
     */
    private fun makeAlbumQueueHost(): FrameLayout {
        val section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, 0, 0)   // simplified 155: the list is full width; every row keeps its own 22dp side gap, so a ripple can reach into the gap (a child cannot draw outside its parent)   // simplified 130: 22dp like the windows (18 + 4); simplified 118: the rows start 28dp from the screen edge here, in the full queue window (16 + 12) and in the album window (16 + 12): one look for every list
        }
        // simplified 58: the ONE universal piece of the queue is only its LIST; the handler (pill on Now Playing, mini player on the Albums tab) belongs to each page
        val list = EdgeCutLayout(this)
        queueScrollHost = list
        section.addView(list, LinearLayout.LayoutParams(-1, 0, 1f))
        queueSectionView2 = section
        val rows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, dp(12)) }
        queueRows = rows
        val scroll = ScrollView(this).apply {
            clipToPadding = false
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = false
            addView(rows, ViewGroup.LayoutParams(-1, -2))
        }
        queueScrollView = scroll
        scroll.setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_DOWN) queueScrollAnim?.cancel(); false }
        list.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        return FrameLayout(this).apply {
            clipChildren = false; clipToPadding = false
            visibility = View.GONE
            addView(section, FrameLayout.LayoutParams(-1, realQueueBase() + dp(10) + bottomInsetPx - dp(LIST_TOP_DP)))
        }
    }

    private fun updateQueueMiniPlayer() { updateAlbumStrip() }

    private fun pickFolder() {
        startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }, REQUEST_FOLDER)
    }

    @Deprecated("Kept for Android 9 compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        val uri = data.data!!
        if (requestCode == REQUEST_FOLDER) {
            try {
                val flag = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
                if (flag != 0) contentResolver.takePersistableUriPermission(uri, flag)
            } catch (_: Exception) { }
            getPreferences(MODE_PRIVATE).edit().putString("music_tree_uri", uri.toString()).apply()
            try { File(cacheDir, "library-cache.json").delete() } catch (_: Exception) { }
            visibleTrackLimit = 80
            scanMusicFolder(uri); if (tracks.isEmpty()) show("library"); return
        }
    }


    private fun recordDiagnostic(event: String, error: Throwable? = null) {
        val timestamp = System.currentTimeMillis()
        val detail = buildString {
            append(timestamp).append(" [").append(Thread.currentThread().name).append("] ").append(event)
            if (error != null) append("\n").append(android.util.Log.getStackTraceString(error))
        }
        val snapshot = synchronized(diagnosticEvents) {
            diagnosticEvents.add(detail)
            while (diagnosticEvents.size > 300) diagnosticEvents.removeAt(0)
            diagnosticEvents.joinToString("\n\n").takeLast(30000)
        }
        try { getPreferences(MODE_PRIVATE).edit().putString("diagnostic_events", snapshot).apply() } catch (_: Exception) { }
        if (error == null) android.util.Log.i("G6HiFiPlayer", event) else android.util.Log.e("G6HiFiPlayer", event, error)
    }

    private fun restoreOrScanLibrary(treeUri: Uri) {
        Thread({
            var cached: List<Track>? = null
            try {
                val cacheFile = File(cacheDir, "library-cache.json")
                if (cacheFile.isFile) {
                    val root = org.json.JSONObject(cacheFile.readText(Charsets.UTF_8))
                    // Build 1.44: a library saved by an older build is scanned again once, so folder pictures are found.
                    if (root.optString("treeUri") == treeUri.toString() && root.optInt("cacheVersion", 0) == LIBRARY_CACHE_VERSION) {
                        val array = root.getJSONArray("tracks")
                        val list = ArrayList<Track>(array.length())
                        for (i in 0 until array.length()) {
                            val item = array.getJSONObject(i)
                            val coverText = item.optString("coverUri", "")
                            val (cachedArtist, cachedAlbum) = cleanArtistAlbum(item.optString("artist", ""), item.optString("album", "Unknown album"))
                            list.add(Track(
                                Uri.parse(item.getString("uri")),
                                item.optString("title", "Local audio"),
                                cachedArtist,
                                cachedAlbum,
                                coverText.takeIf { it.isNotBlank() }?.let { Uri.parse(it) },
                                item.optInt("trackNumber", Int.MAX_VALUE),
                                if (item.has("year")) item.optString("year", "") else null,
                                item.optInt("bitDepth", 0).takeIf { it > 0 },
                                item.optInt("sampleRate", 0).takeIf { it > 0 }
                            ))
                        }
                        if (list.isNotEmpty()) cached = list
                    }
                }
            } catch (e: Exception) {
                recordDiagnostic("LIBRARY_CACHE_READ_FAILED", e)
            }
            cached?.let { prewarmAlbumThumbs(it) }
            handler.post {
                val library = cached
                if (library != null) {
                    tracks = library
                    currentIndex = -1
                    selectedAlbum = null; albumBackStack.clear()
                    playbackQueue = emptyList()
                    playbackOrder = emptyList()
                    renderLibrary()
                    librarySummary.text = library.size.toString() + " tracks • local cache"
                    statusView.text = "Library restored from cache • " + library.size + " tracks."
                    recordDiagnostic("LIBRARY_CACHE_RESTORED tracks=" + library.size)
                    restoreLastPlayback(library)
                    // Build 2.2: the saved library is already on screen; check the folder for changes quietly.
                    backgroundRefreshLibrary(treeUri)
                } else {
                    scanMusicFolder(treeUri)
                }
            }
        }, "g6-library-cache").start()
    }

    private fun restoreLastPlayback(library: List<Track>) {
        if (lastPlaybackRestoreAttempted || library.isEmpty()) return
        val live = player ?: PlaybackKeepAliveService.existingPlayer()
        if (live != null && live.mediaItemCount > 0) {
            val restoredOrder = (0 until live.mediaItemCount).mapNotNull { position ->
                val item = live.getMediaItemAt(position)
                val uri = item.localConfiguration?.uri
                library.indexOfFirst { it.uri == uri || it.uri.toString() == item.mediaId }.takeIf { it >= 0 }
            }
            val currentItem = live.currentMediaItem
            val currentUri = currentItem?.localConfiguration?.uri
            val restoredIndex = library.indexOfFirst { it.uri == currentUri || it.uri.toString() == currentItem?.mediaId }
            if (restoredIndex >= 0) {
                lastPlaybackRestoreAttempted = true
                playbackOrder = restoredOrder.ifEmpty { listOf(restoredIndex) }
                // The service kept the player alive, but the queue the user built (every added album) is only in the saved state.
                playbackQueue = readSavedQueueState(library)?.queue ?: playbackOrder.toList()
                currentIndex = restoredIndex
                player = live
                notificationDismissed = false
                val activeTrack = library[restoredIndex]
                titleView.text = activeTrack.title
                artistView.text = activeTrack.artist
                albumView.text = activeTrack.album
                pendingAutoplay = false
                prepared = live.playbackState == Player.STATE_READY
                attachPlaybackListener(live, activeTrack)
                showMetadata(activeTrack.uri, activeTrack)
                loadArtwork(activeTrack)
                if (::queueRows.isInitialized) renderQueueRows()   // a restarted screen takes over the running player: draw the queue again
                updateAlbumStrip()
                syncPlaybackIcon(live.isPlaying)
                if (prepared) {
                    durationMs = live.duration.takeIf { it > 0L && it <= Int.MAX_VALUE }?.toInt() ?: 0
                    duration.text = time(durationMs)
                    seek.max = durationMs.coerceAtLeast(1)
                    playView.isEnabled = true
                }
                recordDiagnostic("SERVICE_PLAYER_REATTACHED index=" + restoredIndex + " queue=" + playbackOrder.size + " playing=" + live.isPlaying + " positionMs=" + live.currentPosition)
                return
            }
        }
        val prefs = getPreferences(MODE_PRIVATE)
        val savedUri = prefs.getString(KEY_LAST_TRACK_URI, null)?.takeIf { it.isNotBlank() } ?: return
        val index = library.indexOfFirst { it.uri.toString() == savedUri }
        if (index < 0) {
            recordDiagnostic("LAST_PLAYBACK_RESTORE_TRACK_NOT_FOUND uri=$savedUri tracks=${library.size}")
            return
        }
        lastPlaybackRestoreAttempted = true
        pendingRestorePositionMs = prefs.getLong(KEY_LAST_POSITION_MS, 0L).coerceAtLeast(0L)
        val savedQueue = readSavedQueueState(library)
        if (savedQueue != null && index in savedQueue.order) {
            recordDiagnostic("LAST_PLAYBACK_RESTORE_START index=$index positionMs=${pendingRestorePositionMs} queue=${savedQueue.queue.size} order=${savedQueue.order.size}")
            playTrackAt(index, autoplay = false, queue = savedQueue.order)
            // playTrackAt makes the visible queue equal to the play order; put back what the user had
            // (for example an emptied queue, or queued albums shown while the order is shorter).
            playbackQueue = savedQueue.queue
            if (::queueRows.isInitialized) renderQueueRows()
            persistQueueState()
            return
        }
        recordDiagnostic("LAST_PLAYBACK_RESTORE_START index=$index positionMs=${pendingRestorePositionMs}")
        playTrackAt(index, autoplay = false)
    }

    // ---- Queue persistence -------------------------------------------------------------------------
    // Only the last track and its position used to be saved, so after "Close" or a process restart the
    // queue was rebuilt from that one track's album and every other queued album was lost. The queue
    // (display list) and the play order are now saved as track URIs, which stay valid when the library
    // is rescanned and its indices change.
    private class SavedQueue(val queue: List<Int>, val order: List<Int>)
    private val queueStateExecutor = Executors.newSingleThreadExecutor()
    private val queueStateFile get() = File(filesDir, "playback_queue.json")

    private fun persistQueueState() {
        val queueUris = playbackQueue.mapNotNull { tracks.getOrNull(it)?.uri?.toString() }
        val orderUris = playbackOrder.mapNotNull { tracks.getOrNull(it)?.uri?.toString() }
        try {
            queueStateExecutor.execute {
                try {
                    val root = org.json.JSONObject()
                        .put("queue", org.json.JSONArray(queueUris))
                        .put("order", org.json.JSONArray(orderUris))
                    val file = queueStateFile
                    val temporary = File(filesDir, "playback_queue.json.tmp")
                    temporary.writeText(root.toString(), Charsets.UTF_8)
                    if (!temporary.renameTo(file)) { file.writeText(root.toString(), Charsets.UTF_8); temporary.delete() }
                } catch (e: Exception) { recordDiagnostic("QUEUE_STATE_WRITE_FAILED", e) }
            }
        } catch (_: java.util.concurrent.RejectedExecutionException) { }
    }

    /** Saved queue mapped onto [library] indices; tracks that no longer exist are dropped. Null = nothing saved. */
    private fun readSavedQueueState(library: List<Track>): SavedQueue? {
        val file = queueStateFile
        if (!file.exists()) return null
        return try {
            val root = org.json.JSONObject(file.readText(Charsets.UTF_8))
            val byUri = HashMap<String, Int>(library.size * 2)
            library.forEachIndexed { i, t -> byUri[t.uri.toString()] = i }
            fun mapped(name: String): List<Int> {
                val array = root.optJSONArray(name) ?: return emptyList()
                val out = ArrayList<Int>(array.length())
                for (i in 0 until array.length()) byUri[array.optString(i)]?.let { out.add(it) }
                return out
            }
            SavedQueue(mapped("queue"), mapped("order"))
        } catch (e: Exception) { recordDiagnostic("QUEUE_STATE_READ_FAILED", e); null }
    }

    /** Keep the queue and play order pointing at the same tracks after the library list was replaced. */
    private fun remapPlaybackLists(oldTracks: List<Track>, newTracks: List<Track>) {
        val byUri = HashMap<String, Int>(newTracks.size * 2)
        newTracks.forEachIndexed { i, t -> byUri[t.uri.toString()] = i }
        fun remap(list: List<Int>): List<Int> =
            list.mapNotNull { oldIndex -> oldTracks.getOrNull(oldIndex)?.uri?.toString()?.let { byUri[it] } }
        playbackQueue = remap(playbackQueue)
        playbackOrder = remap(playbackOrder)
    }

    private fun persistPlaybackState(force: Boolean) {
        val index = currentIndex
        if (index !in tracks.indices) return
        val now = System.currentTimeMillis()
        if (!force && now - lastPlaybackPersistAtMs < 1500L) return
        lastPlaybackPersistAtMs = now
        val position = try { player?.currentPosition?.coerceAtLeast(0L) ?: 0L } catch (_: Exception) { 0L }
        try {
            getPreferences(MODE_PRIVATE).edit()
                .putString(KEY_LAST_TRACK_URI, tracks[index].uri.toString())
                .putLong(KEY_LAST_POSITION_MS, position)
                .apply()
        } catch (e: Exception) {
            recordDiagnostic("LAST_PLAYBACK_PERSIST_FAILED", e)
        }
    }

    private fun saveLibraryCache(treeUri: Uri, library: List<Track>) {
        try {
            val array = org.json.JSONArray()
            library.forEach { track ->
                array.put(org.json.JSONObject()
                    .put("uri", track.uri.toString())
                    .put("title", track.title)
                    .put("artist", track.artist)
                    .put("album", track.album)
                    .put("coverUri", track.coverUri?.toString() ?: "")
                    .put("trackNumber", track.trackNumber)
                    .apply {
                        track.year?.let { put("year", it) }
                        track.bitDepth?.let { put("bitDepth", it) }
                        track.sampleRate?.let { put("sampleRate", it) }
                    })
            }
            val root = org.json.JSONObject().put("cacheVersion", LIBRARY_CACHE_VERSION).put("treeUri", treeUri.toString()).put("tracks", array)
            val file = File(cacheDir, "library-cache.json")
            val temporary = File(cacheDir, "library-cache.json.tmp")
            temporary.writeText(root.toString(), Charsets.UTF_8)
            if (!temporary.renameTo(file)) {
                file.writeText(root.toString(), Charsets.UTF_8)
                temporary.delete()
            }
            recordDiagnostic("LIBRARY_CACHE_SAVED tracks=" + library.size)
        } catch (e: Exception) {
            recordDiagnostic("LIBRARY_CACHE_WRITE_FAILED", e)
        }
    }

    private fun scanMusicFolder(uri: Uri) {
        // Scanning is a library workflow: move to Albums first so progress and newly found art are visible.
        if (tracks.isEmpty()) show("library")   // simplified 93: with the Album tab gone, a rescan of an existing library stays where the user is
        scanGeneration++
        libraryNeedsFolder = false
        recordDiagnostic("SCAN_START uri=$uri")
        librarySummary.text = "Scanning folders and subfolders…"
        albumScanSummary.text = "Scanning folders and subfolders…"
        statusView.text = "Scanning music library…"
        scanProgress.visibility = View.VISIBLE; scanProgressText.visibility = View.VISIBLE
        updateHeaderHeight()
        scanProgressText.text = "Starting scan…"
        Thread {
            val found = mutableListOf<Track>()
            val count = intArrayOf(0)
            var error: String? = null
            try { DocumentFile.fromTreeUri(this, uri)?.let { scanDirectory(it, found, mutableMapOf(), 0, count) } }
            catch (e: Exception) { error = e.javaClass.simpleName + ": " + (e.message ?: "akses ditolak"); recordDiagnostic("SCAN_FAILED uri=$uri", e) }
            recordDiagnostic("SCAN_ENUMERATION_COMPLETE found=${found.size} processed=${count[0]} error=${error ?: "none"}")
            val sorted = synchronized(found) { found.toList() }.sortedWith(compareBy<Track> { it.folder.lowercase(Locale.ROOT) }.thenBy { it.trackNumber }.thenBy { it.title.lowercase(Locale.ROOT) })
            prewarmAlbumThumbs(sorted)
            handler.post {
                // A rescan used to wipe the queue and the current track. Carry both over by track URI.
                val previousCurrentUri = tracks.getOrNull(currentIndex)?.uri
                remapPlaybackLists(tracks, sorted)
                tracks = sorted
                currentIndex = previousCurrentUri?.let { u -> sorted.indexOfFirst { it.uri == u } } ?: -1
                selectedAlbum = null; albumBackStack.clear()
                libraryNeedsFolder = sorted.isEmpty()
                // Tracks marked "no cover" earlier get another chance now that the folders were read again.
                noArtworkTracks.clear()
                Thread({ saveLibraryCache(uri, sorted) }, "g6-library-cache-save").start()
                try { renderLibrary() } catch (e: Throwable) {
                    recordDiagnostic("LIBRARY_RENDER_FAILED tracks=${sorted.size}", e)
                    librarySummary.text = "Found ${sorted.size} tracks, but the library view could not be rendered. Diagnostic log is available."
                    statusView.text = "Failed to render library: " + e.javaClass.simpleName
                }
                scanProgress.visibility = View.GONE; scanProgressText.visibility = View.GONE
                updateHeaderHeight()
                librarySummary.text = when {
                    error != null -> "Failed to scan folder: " + error
                    sorted.isEmpty() -> "No audio files found. Choose a Music folder containing tracks."
                    else -> sorted.size.toString() + " tracks • " + sorted.map { it.folder }.distinct().size + " albums found"
                }
                albumScanSummary.text = librarySummary.text
                statusView.text = if (sorted.isEmpty()) "The library is empty. Check the selected folder." else "Library ready • " + sorted.size + " tracks."
                if (sorted.isNotEmpty()) restoreLastPlayback(sorted)
            }
        }.start()
    }

    private fun scanDirectory(dir: DocumentFile, output: MutableList<Track>, covers: MutableMap<String, Uri?>, depth: Int, count: IntArray, known: Map<String, Track>? = null) {
        if (depth > 12) return
        val children = try { dir.listFiles() } catch (_: Exception) { emptyArray() }
        for (file in children) try {
            if (file.isDirectory) scanDirectory(file, output, covers, depth + 1, count, known)
            else if (isAudioFile(file)) {
                val key = dir.uri.toString()
                if (!covers.containsKey(key)) covers[key] = findCover(dir)
                // Build 2.2: a file already in the saved library keeps its saved tags (no tag reading again); only its folder picture is refreshed.
                val prior = known?.get(file.uri.toString())?.takeIf { it.year != null && it.artist.isNotBlank() }   // Hifi 2.34: tracks without an artist are read again (folder-name fallback) // Build 2.4: entries without a year are read again once
                synchronized(output) { output.add(if (prior != null) prior.copy(coverUri = covers[key]) else readTrack(file.uri, covers[key], dir.name)) }
                count[0]++
                if (known == null && (count[0] == 1 || count[0] % 50 == 0)) {
                    val processedCount = count[0]
                    val folderName = dir.name ?: "folder"
                    handler.post {
                        if (scanProgress.visibility == View.VISIBLE) {
                            scanProgressText.text = "Found " + processedCount + " tracks • scanning " + folderName + "…"
                            // Publish modest batches so albums and their artwork appear during the scan,
                            // without rebuilding the grid for every single file on older devices.
                            val partial = synchronized(output) { output.toList() }
                            if (partial.isNotEmpty()) {
                                val previousUri = tracks.getOrNull(currentIndex)?.uri
                                val previousTracks = tracks
                                tracks = partial.sortedWith(compareBy<Track> { it.folder.lowercase(Locale.ROOT) }.thenBy { it.trackNumber }.thenBy { it.title.lowercase(Locale.ROOT) })
                                currentIndex = previousUri?.let { uri -> tracks.indexOfFirst { it.uri == uri } } ?: -1
                                remapPlaybackLists(previousTracks, tracks)
                                renderLibrary(true)
                                albumScanSummary.text = tracks.size.toString() + " tracks found so far • " + tracks.map { it.folder }.distinct().size + " albums"
                                librarySummary.text = albumScanSummary.text
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) { recordDiagnostic("SCAN_ENTRY_FAILED name=${file.name} uri=${file.uri}", e) }
    }
    private fun isAudioFile(file: DocumentFile): Boolean {
        val name = file.name?.lowercase(Locale.ROOT) ?: return file.type?.startsWith("audio/") == true
        return file.type?.startsWith("audio/") == true || name.substringAfterLast('.', "") in AUDIO_EXTENSIONS
    }
    private fun findCover(dir: DocumentFile): Uri? {
        val files = try { dir.listFiles().filter { !it.isDirectory } } catch (_: Exception) { emptyList() }
        // Build 1.44: any jpg/jpeg/png/webp in the track's own folder counts. Hidden files (e.g. "._cover.jpg"
        // left by a Mac copy of the album) are not real pictures and are skipped.
        val images = files.filter {
            val n = it.name?.lowercase(Locale.ROOT) ?: ""
            !n.startsWith(".") && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp"))
        }.sortedBy { it.name?.lowercase(Locale.ROOT) ?: "" }
        val preferred = listOf("cover", "folder", "front", "album", "artwork", "albumart")
        for (prefix in preferred) {
            images.firstOrNull { it.name?.substringBeforeLast('.')?.lowercase(Locale.ROOT) == prefix }?.let { return it.uri }
        }
        images.firstOrNull { f -> val n = f.name?.lowercase(Locale.ROOT) ?: ""; preferred.any { n.contains(it) } }?.let { return it.uri }
        return images.firstOrNull()?.uri
    }
    private fun readTrack(uri: Uri, coverUri: Uri?, folderName: String?): Track {
        val r = MediaMetadataRetriever()
        var title = uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "Local audio"
        var artist = ""; var album = folderName ?: "Unknown album"; var trackNumber = Int.MAX_VALUE
        var albumTagged = false
        var year = ""
        try {
            r.setDataSource(this, uri)
            fun meta(key: Int) = r.extractMetadata(key)?.takeIf { it.isNotBlank() }
            title = meta(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: title
            artist = meta(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: artist
            meta(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.let { album = it; albumTagged = true }
            trackNumber = meta(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER)?.substringBefore("/")?.toIntOrNull() ?: Int.MAX_VALUE
            year = WavTagReader.yearOf(meta(MediaMetadataRetriever.METADATA_KEY_YEAR)) ?: WavTagReader.yearOf(meta(MediaMetadataRetriever.METADATA_KEY_DATE)) ?: ""
        } catch (_: Exception) { } finally { try { r.release() } catch (_: Exception) { } }
        // Build 1.45: MediaMetadataRetriever returns no tags for most WAV files; read the LIST/INFO and ID3 chunks ourselves.
        if (WavTagReader.isWavName(uri.lastPathSegment)) {
            WavTagReader.read(this, uri, wantPicture = false)?.let { wav ->
                wav.title?.let { title = it }
                wav.artist?.let { artist = it }
                wav.album?.let { album = it; albumTagged = true }
                wav.trackNumber?.let { trackNumber = it }
                wav.year?.let { year = it }
            }
        }
        // Hifi 2.34: no artist in the tags -> the album folder name ("Artist - Album") gives it; an untagged album takes the
        // album part of the folder name. A folder name that starts with the artist never doubles it in the album.
        if (artist.isBlank()) {
            val cut = folderName?.indexOf(" - ") ?: -1
            if (folderName != null && cut > 0 && cut + 3 < folderName.length) {
                artist = folderName.substring(0, cut).trim()
                if (!albumTagged) album = folderName.substring(cut + 3).trim()
            }
        }
        if (!albumTagged && artist.isNotBlank() && album.startsWith("$artist - ", true)) album = album.substring(artist.length + 3).trim()
        // AudioSniffer currently identifies integer bit depth for FLAC/WAV; skip unrelated formats during a large library scan.
        val extension = uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)
        val sniffed = if (extension == "flac" || extension == "wav" || extension == "wave" || extension == "m4a" || extension == "mp4" || extension == "alac") AudioSniffer.sniff(this, uri) else null
        return Track(uri, title, artist, album, coverUri, trackNumber, year, sniffed?.bits, sniffed?.sampleRate?.takeIf { it > 0 })
    }

    /** Hifi 2.73 classic 82: a rebuild done in the background (library re-scan) keeps the page where it was instead of jumping to the top. */
    private fun renderLibrary(keepScroll: Boolean) {
        val sv = pageScroll
        val y = if (keepScroll && sv != null) sv.scrollY else 0
        renderLibrary()
        if (keepScroll && sv != null && y > 0) {
            restoringScroll = true
            sv.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    if (sv.viewTreeObserver.isAlive) sv.viewTreeObserver.removeOnPreDrawListener(this)
                    sv.scrollTo(0, y)
                    restoringScroll = false
                    return true
                }
            })
        }
    }

    private fun renderLibrary() {
        if (!::albumRows.isInitialized) return
        updateHeaderBack()
        updateAlbumStrip()   // simplified 93: the albums row of Now Playing follows the library (a scan, a cache load)
        albumPlayingMarks.clear()
        albumRows.removeAllViews()
        if (tracks.isEmpty()) {
            if (libraryNeedsFolder) {
                val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(8), dp(80), dp(8), dp(24)) }
                box.addView(text("No music to play yet", 16f, WHITE, true).apply { gravity = Gravity.CENTER })
                box.addView(text("Choose the folder that holds your music. It is scanned automatically from then on.", 13f, MUTED, false).apply { gravity = Gravity.CENTER; setPadding(0, dp(8), 0, dp(18)) })
                box.addView(action("CHOOSE MUSIC FOLDER", true) { pickFolder() }, LinearLayout.LayoutParams(-1, dp(46)))
                albumRows.addView(box, LinearLayout.LayoutParams(-1, -2))
            }
            return
        }

        // Group once per render; selected album rows are shown before the grid so tapping a
        // cover immediately reveals its tracks instead of appending them below the entire library.
        if (groupCacheTracks !== tracks) {   // Hifi 2.73 classic 119: grouping + ordering once per library (tracks is always replaced as a whole)
            val g = tracks.withIndex().groupBy { it.value.folder }   // Hifi 2.34: one folder = one album
            val (a, n) = albumOrder(g.mapValues { e -> e.value.map { it.value } })
            groupCacheGrouped = g; groupCacheAlbums = a; groupCacheNames = n; groupCacheTracks = tracks
        }
        val groupedAlbums = groupCacheGrouped
        val albums = groupCacheAlbums
        val albumNames = groupCacheNames

        // Hifi 2.73 classic 34: the Album tab is a LIST: small cover (the size of a 3-column grid cover) with the album title and the artist beside it.
        // Tapping an album opens PLAY ALBUM / ADD TO QUEUE and the track list under that row (rows below slide down); no dim.
        val openAlbum = selectedAlbum?.takeIf { a -> albums.any { it == a } }
        if (openAlbum == null) selectedAlbum = null
        // Hifi 2.73 classic 78: tapping a cover opens the old album PAGE (as in classic 29, no slide-down list): a big cover (window width, HI-RES badge), the title,
        // PLAY ALBUM / ADD TO QUEUE and the tracks. No "more albums", no header; the system Back returns to the grid at its old scroll.
        if (openAlbum != null) {
            albumRows.clipChildren = true; albumRows.clipToPadding = true; libraryPanel.clipChildren = true; libraryPanel.clipToPadding = true   // Hifi 2.73 classic 90: only the grid needs unclipped parents (the 3-dot ripple)
            val album = openAlbum
            val entries = groupedAlbums[album].orEmpty().sortedWith(compareBy<IndexedValue<Track>> { it.value.trackNumber }.thenBy { it.value.title.lowercase(Locale.ROOT) })
            val albumArtist = entries.groupingBy { it.value.artist }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            val queueIndices = entries.map { it.index }
            val pageW = if (albumRows.width > 0) albumRows.width else resources.displayMetrics.widthPixels - dp(32)
            val gridCover = (((resources.displayMetrics.widthPixels - dp(32)) - dp(14)) / 2 - dp(6)) * 13 / 10 * 8 / 10   // simplified 98: 20% smaller (the window is narrower than the page was)   // Hifi 2.73 classic 82: the grid cover size + 30% (classic 80/81: exactly the grid size)
            val bigCover = ImageView(this).apply {
                clipToOutline = true; outlineProvider = android.view.ViewOutlineProvider.BOUNDS
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(ART, coverR(14))
                roundCorners(coverR(14))   // Simplified Fusion 4: rounded again in BLUR / TINT
                contentDescription = "Artwork $album"
            }
            applyAlbumHiResBadge(bigCover, entries.map { it.value })
            albumRows.addView(bigCover, LinearLayout.LayoutParams(gridCover, gridCover).apply { topMargin = dp(4); gravity = Gravity.CENTER_HORIZONTAL })
            entries.firstOrNull()?.value?.let { first ->
                loadArtworkInto(bigCover, first)
                val tag = bigCover.tag
                artworkExecutor.execute {
                    val full = decodePlayerArtwork(first)
                    if (full != null) handler.post { if (bigCover.tag == tag) bigCover.setImageBitmap(full) }
                }
            }
            albumRows.addView(albumLabelView(albumNames[album]?.first.orEmpty(), albumNames[album]?.second ?: album, 18f, 2, true).apply {
                setLines(0); maxLines = 2
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(8), dp(12), dp(8), 0)
            }, LinearLayout.LayoutParams(-1, -2))
            albumRows.addView(text(entries.size.toString() + (if (entries.size == 1) " track" else " tracks"), 12f, MUTED, false).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(8), 0, dp(8), dp(12))
            }, LinearLayout.LayoutParams(-1, -2))
            // simplified 114: no Play album / Add to queue buttons in the album window: a cover is lifted from the mini bar to the queue instead
            entries.forEachIndexed { position, entry -> addNumberedTrackRow(albumRows, entry, position + 1, albumArtist, queueIndices) }
            updateAlbumPlayingMarks(try { player?.isPlaying == true } catch (_: Exception) { false })
            librarySummary.text = tracks.size.toString() + " tracks • " + albums.size + " albums"
            return
        }
        // Hifi 2.73 classic 81: the OLD 2-column grid of classic 29 again (square cover, centred "Artist - Album" label of two lines, no title block);
        // only the gap between the left and right album is wider (14dp margins + 6dp padding = 20dp, was 12dp), the page edges are unchanged, so the covers are a little smaller.
        // The 3 marks (Play album / Add album to queue) sit at the right end of the label; classic 83: no long press any more.
        val midMargin = dp(7)
        var gridRow: LinearLayout? = null
        albumDots.clear()
        albumRows.clipChildren = false; albumRows.clipToPadding = false; libraryPanel.clipChildren = false; libraryPanel.clipToPadding = false
        val kept = gridCacheView
        if (kept != null && gridCacheTracks === tracks && gridCacheLight == lightTheme && gridCacheClassic == classicUi && gridCachePalette == paletteVersion) {
            (kept.parent as? ViewGroup)?.removeView(kept)
            albumRows.addView(kept, LinearLayout.LayoutParams(-1, -2))   // Hifi 2.73 classic 119: the same grid as before, nothing is rebuilt
            albumDots.addAll(gridCacheDots)
            librarySummary.text = tracks.size.toString() + " tracks • " + albums.size + " albums"
            return
        }
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; clipChildren = false; clipToPadding = false }
        albums.forEachIndexed { position, album ->
            val entries = groupedAlbums[album].orEmpty()
            val (namedArtist, namedAlbum) = albumNames[album] ?: ("" to album)
            if (position % 2 == 0) {
                gridRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
                grid.addView(gridRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
            }
            val row = gridRow!!
            val rowIndices = entries.sortedWith(compareBy<IndexedValue<Track>> { it.value.trackNumber }.thenBy { it.value.title.lowercase(Locale.ROOT) }).map { it.index }
            val openOptions = { anchor: View ->
                showAlbumOptions(namedAlbum.ifBlank { album }, rowIndices, anchor, albumLabel(namedArtist, namedAlbum.ifBlank { album }), null, emptyList()) {
                    addAlbumToQueue(rowIndices, album, "", namedAlbum.ifBlank { album }, namedArtist)
                }
            }
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(3), dp(4), dp(3), dp(7))
                themed { background = RippleDrawable(rippleTint(0x25), shape(Color.TRANSPARENT, 12), null) }
                isClickable = true
                isFocusable = true
                contentDescription = "Open songs in album " + albumLabel(namedArtist, namedAlbum)
                setOnClickListener {
                    albumBackStack.clear()
                    swapAlbumView(true) {
                        selectedAlbum = album
                        albumPageScrollY = 0
                        renderLibrary()
                        scrollLibraryToTop()
                    }
                }
            }
            val cover = object : ImageView(this) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(widthMeasureSpec, widthMeasureSpec)
            }.apply {
                clipToOutline = true; outlineProvider = android.view.ViewOutlineProvider.BOUNDS   // Hifi 2.73 classic 90: a centre-cropped cover never draws outside its square, whatever the parents clip
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(ART, coverR(14))
                roundCorners(coverR(14))   // Simplified Fusion 4: rounded again in BLUR / TINT
                contentDescription = "Artwork $album"
            }
            applyAlbumHiResBadge(cover, entries.map { it.value })
            cell.addView(cover, LinearLayout.LayoutParams(-1, -2))
            val dots = ImageView(this).apply {
                setImageResource(R.drawable.ic_more_vert)
                scaleType = ImageView.ScaleType.FIT_CENTER
                // Hifi 2.73 classic 89: the button is 40 x 44dp and CENTRED on the 3 marks (the marks keep their place and size: a 3 x 15dp box), so the ripple is a perfect circle
                // (38dp) around them; the touch area reaches ~10dp beyond the cell edge to the right and ~20dp to the left. Nothing else is drawn differently.
                val padSide = dp(40) - dp(3)
                setPadding(padSide / 2, dp(14), padSide - padSide / 2, dp(15))
                themed { setColorFilter(MUTED) }
                circleRipple()
                contentDescription = "Options for album " + albumLabel(namedArtist, namedAlbum)
                isClickable = true; isFocusable = true
                setOnClickListener { openOptions(this) }
            }
            val labelRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            labelRow.addView(albumLabelView(namedArtist, namedAlbum, 12f, 2, false).apply {
                setPadding(dp(2), dp(7), dp(2), dp(2))
                gravity = Gravity.CENTER_HORIZONTAL
            }, LinearLayout.LayoutParams(0, -2, 1f))
            labelRow.addView(dots, LinearLayout.LayoutParams(dp(40), dp(44)).apply {
                rightMargin = -(dp(20) - dp(3) / 2)   // the marks' centre stays 1.5dp inside the label row's right edge
                leftMargin = -dp(22) - rightMargin    // the button takes only 18dp of layout space, like before, so the label keeps its width
            })
            albumDots.add(dots)
            for (g in listOf<ViewGroup>(labelRow, cell, row)) { g.clipChildren = false; g.clipToPadding = false }   // the ripple may reach into the gap / page margin
            cell.addView(labelRow, LinearLayout.LayoutParams(-1, -2))
            row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f).apply { if (position % 2 == 0) rightMargin = midMargin else leftMargin = midMargin })
            entries.firstOrNull()?.let { loadArtworkInto(cover, it.value) }
        }
        // an odd last row keeps the same cover size: an empty cell of the same weight
        if (albums.size % 2 == 1) gridRow?.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f).apply { leftMargin = midMargin })
        albumRows.addView(grid, LinearLayout.LayoutParams(-1, -2))
        gridCacheView = grid; gridCachePalette = paletteVersion; gridCacheTracks = tracks; gridCacheLight = lightTheme; gridCacheClassic = classicUi
        gridCacheDots.clear(); gridCacheDots.addAll(albumDots)
        librarySummary.text = tracks.size.toString() + " tracks • " + albums.size + " albums"
    }

    /** Hifi 2.34: old saved libraries: "Artist unavailable" becomes "", an album that is a folder name "Artist - Album" is split. */
    private fun cleanArtistAlbum(artistIn: String, albumIn: String): Pair<String, String> {
        var artist = artistIn.trim()
        var album = albumIn
        if (artist.equals("Artist unavailable", true) || artist.equals("Unknown artist", true)) artist = ""
        val cut = album.indexOf(" - ")
        if (artist.isBlank() && cut > 0 && cut + 3 < album.length) {
            artist = album.substring(0, cut).trim(); album = album.substring(cut + 3).trim()
        } else if (artist.isNotBlank() && album.startsWith("$artist - ", true)) {
            album = album.substring(artist.length + 3).trim()
        }
        return artist to album
    }

    /** Hifi 2.34: the one name shown for an album everywhere in the Album tab: "Artist - Album" (just the album without an artist). */
    private fun albumLabel(artist: String, album: String) = if (artist.isBlank()) album else "$artist - $album"

    /** Hifi 2.34: a regular-weight "Artist - Album" label, artist in solid ink and album in grey (or all solid). Follows the theme. */
    private fun albumLabelView(artist: String, album: String, size: Float, lines: Int, allSolid: Boolean) = text("", size, WHITE, false).apply {
        setLines(lines)
        ellipsize = android.text.TextUtils.TruncateAt.END
        themed {
            val label = albumLabel(artist, album)
            val sb = android.text.SpannableStringBuilder(label)
            if (!allSolid && artist.isNotBlank()) {
                sb.setSpan(android.text.style.ForegroundColorSpan(WHITE), 0, artist.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(android.text.style.ForegroundColorSpan(MUTED), artist.length, label.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            text = sb
            setTextColor(if (allSolid) WHITE else MUTED)
        }
    }

    /**
     * Hifi 2.34: artist + album as the grid shows them. The artist is the tag of most tracks; when the tags have no
     * artist the album folder name (always "Artist - Album") is split instead, so "Artist unavailable" never shows.
     * Returns artist to album; artist is "" when neither source has one.
     */
    private fun albumDisplayNames(folderKey: String, entries: List<Track>): Pair<String, String> {
        val artist = entries.map { it.artist.trim() }.filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
        val album = entries.map { it.album.trim() }.filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
            ?: Uri.decode(folderKey.substringAfterLast("%2F").substringAfterLast('/'))
        return artist to album
    }

    /** Hifi 2.33: album grid order = artist A-Z, then album A-Z; albums without an artist go last. */
    private fun albumOrder(grouped: Map<String, List<Track>>): Pair<List<String>, Map<String, Pair<String, String>>> {
        val names = grouped.mapValues { albumDisplayNames(it.key, it.value) }
        val ordered = grouped.keys.sortedWith(
            compareBy<String> { names[it]!!.first.isBlank() }
                .thenBy { names[it]!!.first.lowercase(Locale.ROOT) }
                .thenBy { names[it]!!.second.lowercase(Locale.ROOT) }
        )
        return ordered to names
    }

    private fun renderSongs() {
        if (!::songRows.isInitialized) return
        songRows.removeAllViews()
        if (tracks.isEmpty()) {
            songRows.addView(text("No songs yet. Scan your music folder in Settings.", 13f, MUTED, false))
            return
        }
        val query = songSearchQuery.trim().lowercase(Locale.ROOT)
        val filtered = tracks.withIndex().filter { (_, track) ->
            query.isEmpty() || track.title.lowercase(Locale.ROOT).contains(query) ||
                track.artist.lowercase(Locale.ROOT).contains(query) || track.album.lowercase(Locale.ROOT).contains(query)
        }
        if (filtered.isEmpty()) {
            songRows.addView(text("No songs match the search.", 13f, MUTED, false).apply { setPadding(dp(4), dp(12), dp(4), dp(12)) })
            return
        }
        val grouped = filtered.groupBy { it.value.album }
        grouped.keys.sortedBy { it.lowercase(Locale.ROOT) }.forEach { album ->
            val entries = grouped[album].orEmpty().sortedWith(
                compareBy<IndexedValue<Track>> { it.value.trackNumber }.thenBy { it.value.title.lowercase(Locale.ROOT) }
            )
            val heading = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(12), dp(4), dp(6))
            }
            heading.addView(text(album, 14f, WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
            heading.addView(text(entries.size.toString(), 11f, MUTED, false))
            songRows.addView(heading)
            entries.forEach { entry -> addLibraryTrackRow(songRows, entry, false, entries.map { it.index }) }
        }
    }
    private fun addLibraryTrackRow(parent: LinearLayout, entry: IndexedValue<Track>, nested: Boolean, queueIndices: List<Int>) {
        val t = entry.value
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(if (nested) 18 else 8), dp(6), dp(8), dp(6))   // classic 25: album list rows -4dp (padding 8 -> 6dp)
            themed { setRowHighlight(this, if (entry.index == currentIndex) selectedHighlight() else Color.TRANSPARENT) }
            isClickable = true
            isFocusable = true
            rowRipple(insetDp = 8)
        }
        val cover = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; themed { background = shape(ART, coverR(8)) }; roundCorners(coverR(8)) }
        applyTrackHiResBadge(cover, t)
        row.addView(cover, LinearLayout.LayoutParams(dp(54), dp(54)))
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(4), 0)
        }
        details.addView(text(t.title, 12f, WHITE, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        details.addView(text(listOf(t.artist, t.album).filter { it.isNotBlank() }.joinToString(" • "), 12f, MUTED, false).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
        val addQueue: View = if (UiMode.classic) iconImageAction(R.drawable.ic_plus) { addToQueue(entry.index) }.apply { contentDescription = "Add ${t.title} to queue" } else iconAction("+") { addToQueue(entry.index) }.apply { textSize = 22f; setTextColor(ACTION_GREY); contentDescription = "Add ${t.title} to queue" }
        row.addView(addQueue, LinearLayout.LayoutParams(dp(40), dp(44)))
        row.setOnClickListener {
            val albumOrder = tracks.withIndex().filter { it.value.folder == t.folder }.map { it.index }
            playTrackAt(entry.index, true, albumOrder.ifEmpty { queueIndices })
            showPlayerAnimated()
        }
        parent.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })
        loadArtworkInto(cover, t)
    }
    /** Build 2.3/2.4: one song of the opened album: number, title, a grey line with file type + year (+ artist when it differs), playing bars on the right. */
    private class AlbumRowMark(val index: Int, val row: View, val number: TextView, val title: TextView, val bars: EqualizerView, val action: View? = null, val occurrence: Int = -1)
    private val albumPlayingMarks = ArrayList<AlbumRowMark>()
    /** Build 2.5: the queue list uses the same row design as the album list, so it has its own playing marks. */
    private val queuePlayingMarks = ArrayList<AlbumRowMark>()

    private fun updateAlbumPlayingMarks(playing: Boolean) {
        if (albumPlayingMarks.isEmpty() && queuePlayingMarks.isEmpty()) return
        // Hifi 2.73 classic 64: a track queued twice lights up only on the row that is really playing (k-th occurrence in the live playlist)
        var curOcc = 0
        if (currentIndex in tracks.indices) {
            val p = player
            if (p != null) {
                val uri = tracks[currentIndex].uri.toString()
                for (i in 0 until minOf(p.currentMediaItemIndex, p.mediaItemCount)) if (p.getMediaItemAt(i).mediaId == uri) curOcc++
            }
        }
        (albumPlayingMarks + queuePlayingMarks).forEach { m ->
            val current = currentIndex >= 0 && m.index == currentIndex && (m.occurrence < 0 || m.occurrence == curOcc)
            m.bars.visibility = if (current) View.VISIBLE else View.INVISIBLE
            m.bars.setBarColor(accentColor)
            m.bars.playing = current && playing
            m.title.setTextColor(if (current) accentColor else WHITE)
            m.number.setTextColor(if (current) accentColor else MUTED)
            // Build 2.10: the queue's "x" is grey except on the selected track, where it keeps the accent.
            (m.action as? ImageView)?.setColorFilter(if (current) accentColor else ACTION_GREY)
            (m.action as? TextView)?.setTextColor(if (current) accentColor else ACTION_GREY)
            if (queuePlayingMarks.contains(m)) {
                val pl = m.row.paddingLeft; val pt = m.row.paddingTop; val pr = m.row.paddingRight; val pb = m.row.paddingBottom
                m.row.background = android.graphics.drawable.InsetDrawable(EdgeFadeHighlightDrawable(if (current) selectedHighlight() else Color.TRANSPARENT), dp(22), 0, dp(22), 0)
                m.row.setPadding(pl, pt, pr, pb)   // the inset drawable reports its insets as padding: keep the row's own
            }   // simplified 146: the queue highlight fades out left and right
            else setRowHighlight(m.row, if (current) selectedHighlight() else Color.TRANSPARENT)   // simplified 139: the highlight is 8dp shorter on each side (the text stays where it is)
        }
        scrollQueueToPlaying()
    }

    /** Hifi 3.0 simplified 19: "FLAC 44kHz" (just a space between format and rate; 44.1 -> 44, 88.2 -> 88, 176.4 -> 176). */
    private fun formatRate(type: String, rate: Int?): String {
        val k = if (rate != null && rate >= 1000) String.format(Locale.US, "%.1f", rate / 1000f) + " kHz" else ""
        return listOf(type, k).filter { it.isNotBlank() }.joinToString(" ")
    }

    private var queueScrollKey = 0
    private var queueScrollAnim: android.animation.ValueAnimator? = null

    /** Hifi 3.0 simplified 34: the playing track glides to the top of the small queue with a soft ease-out (longer for a longer way); a touch on the list stops it at once. */
    private fun smoothQueueScroll(sv: ScrollView, target: Int) {
        queueScrollAnim?.cancel()
        val from = sv.scrollY
        if (from == target) return
        queueScrollAnim = android.animation.ValueAnimator.ofInt(from, target).apply {
            duration = COVER_MAIN_MS
            interpolator = COVER_EASE
            addUpdateListener { sv.scrollTo(0, it.animatedValue as Int) }
            start()
        }
    }
    /** Hifi 3.0 simplified 18: the playing track of the queue always moves to the top of the list (once per track change, not on pause/play). */
    /** Simplified Fusion 10: no title under the cover any more, so the small queue starts at the PLAYING track (first place, whole). */
    private fun queueScrollTarget(row: View): Int = row.top

    /** simplified 156: a short list (2-3 songs) could not scroll far enough, so the playing track ended up half cut at the top. The playing track is then shown WHOLE at the main place (the top), like a single track: the list gets the room below it it needs. */
    private fun queueScrollTargetFit(row: View): Int {
        val rows = row.parent as? LinearLayout ?: return queueScrollTarget(row)
        val vp = queueScrollView?.height ?: 0
        if (vp <= 0) return queueScrollTarget(row)
        val base = dp(36)
        val contentBottom = rows.height - rows.paddingBottom
        val want = queueScrollTarget(row)
        val t = if (want <= contentBottom + base - vp) want else row.top
        val needPad = (vp - (contentBottom - t)).coerceAtLeast(base)
        if (rows.paddingBottom != needPad) rows.setPadding(0, 0, 0, needPad)   // simplified 182: the caller waits for the layout before it scrolls (no second glide)
        return t
    }

    private fun scrollQueueToPlaying() {
        val sv = queueScrollView ?: return
        val m = queuePlayingMarks.firstOrNull { it.index == currentIndex && it.bars.visibility == View.VISIBLE } ?: return
        val key = queuePlayingMarks.size * 31 + queuePlayingMarks.indexOf(m) * 1009 + currentIndex
        if (key == queueScrollKey) return
        queueScrollKey = key
        sv.post {
            try {
                val rows = m.row.parent as? LinearLayout
                val padBefore = rows?.paddingBottom ?: 0
                val t = queueScrollTargetFit(m.row)
                if (rows != null && rows.paddingBottom != padBefore) {
                    // simplified 182: the bottom room grew: scroll only after the layout knows it (one glide, not up to the end and then again)
                    sv.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                        override fun onPreDraw(): Boolean { sv.viewTreeObserver.removeOnPreDrawListener(this); smoothQueueScroll(sv, queueScrollTargetFit(m.row)); return true }
                    })
                } else smoothQueueScroll(sv, t)
            } catch (_: Throwable) {}
        }   // simplified 56: the small queue starts at the NEXT song (the list itself is complete; the end / a single track just show what is there)
    }

    /** simplified 48: when the Album tab shows, its queue is laid out first, then the playing track is put at the top at once (before the first frame). */
    private fun alignQueue(host: View?, sv: ScrollView?, rows: ViewGroup?) {
        if (host == null || sv == null || rows == null) return
        host.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                host.viewTreeObserver.removeOnPreDrawListener(this)
                val mk = queuePlayingMarks.firstOrNull { it.row.parent === rows && it.index == currentIndex && it.bars.visibility == View.VISIBLE }
                val tt = if (mk != null) queueScrollTargetFit(mk.row) else 0
                sv.scrollTo(0, tt); sv.post { sv.scrollTo(0, tt) }
                return true
            }
        })
    }

    private fun addNumberedTrackRow(parent: LinearLayout, entry: IndexedValue<Track>, number: Int, albumArtist: String, queueIndices: List<Int>) {
        val t = entry.value
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(5), dp(4), dp(5))
            isClickable = true
            isFocusable = true
            rowRipple(insetDp = 8)
        }
        val numberView = text(number.toString(), 13f, MUTED, false).apply { gravity = Gravity.CENTER }
        row.addView(numberView, LinearLayout.LayoutParams(dp(34), -2))
        val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), 0, dp(4), 0) }
        val titleView = text(t.title, 13f, WHITE, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        details.addView(titleView)
        // File type from the file name, year from the ID tag; both are left out when the file does not have them.
        val fileType = t.uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }?.uppercase(Locale.ROOT).orEmpty()
        val parts = listOf(formatRate(fileType, t.sampleRate), t.year.orEmpty(), if (t.artist.isNotBlank() && t.artist != albumArtist) t.artist else "").filter { it.isNotBlank() }
        if (parts.isNotEmpty()) {
            details.addView(text(parts.joinToString(" • "), 11f, MUTED, false).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
        }
        row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
        val bars = EqualizerView(this, accentColor).apply { visibility = View.INVISIBLE }
        row.addView(bars, LinearLayout.LayoutParams(dp(16), dp(14)).apply { rightMargin = dp(2) })
        val addQueue: View = if (UiMode.classic) iconImageAction(R.drawable.ic_plus) { addToQueue(entry.index) }.apply { contentDescription = "Add ${t.title} to queue" } else iconAction("+") { addToQueue(entry.index) }.apply { textSize = 22f; setTextColor(ACTION_GREY); contentDescription = "Add ${t.title} to queue" }
        row.addView(addQueue, LinearLayout.LayoutParams(dp(40), dp(36)))
        val rowHook = trackRowHook
        row.setOnClickListener {
            rowHook?.invoke()
            // Hifi 2.73 classic 61: one tapped track plays alone (queue = that track only), stays in the list, and stops at its end (no next album).
            playTrackAt(entry.index, true, listOf(entry.index), false)
            closeAlbumPopup()   // simplified 184: choosing one song closes the album window downwards and shows the player
        }
        parent.addView(row, LinearLayout.LayoutParams(-1, -2))
        albumPlayingMarks.add(AlbumRowMark(entry.index, row, numberView, titleView, bars))
    }



    /** The album pages live inside the page ScrollView; after opening another album it must start at the top. */
    /** Puts the Album list back where it was (after layout, so the saved offset is not clamped by the old content height). */
    private fun restoreListScroll() {
        val sv = pageScroll ?: return
        val y = if (selectedAlbum != null) albumPageScrollY else listScrollY
        restoringScroll = true
        sv.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                if (sv.viewTreeObserver.isAlive) sv.viewTreeObserver.removeOnPreDrawListener(this)
                sv.scrollTo(0, y)
                restoringScroll = false
                return true
            }
        })
        sv.invalidate()
    }

    private fun scrollLibraryToTop() {
        libraryPanel.post {
            var v: View? = libraryPanel
            while (v != null && v !is ScrollView) v = v.parent as? View
            (v as? ScrollView)?.scrollTo(0, 0)
        }
    }






    /**
     * Build 3.23: when the last track of the playlist is the one playing, the next album (alphabetical, same order as the
     * Albums list) is appended to the live Media3 playlist so playback continues gapless into it. Albums the user queued but
     * that are not in the live playlist yet are appended first. Returns the index of the first appended item, or -1.
     */
    private fun ensureNextAlbumQueued(exo: ExoPlayer): Int {
        try {
            val count = exo.mediaItemCount
            if (count == 0 || tracks.isEmpty() || exo.currentMediaItemIndex != count - 1) return -1
            val byUri = HashMap<String, Int>(tracks.size * 2)
            tracks.forEachIndexed { i, t -> byUri[t.uri.toString()] = i }
            val inPlayer = (0 until count).mapNotNull { i -> byUri[exo.getMediaItemAt(i).mediaId] }
            val inPlayerSet = inPlayer.toHashSet()
            // Hifi 2.73 classic 63: the same track can be queued twice: count occurrences instead of using a set
            val playerCounts = HashMap<Int, Int>()
            inPlayer.forEach { playerCounts[it] = (playerCounts[it] ?: 0) + 1 }
            val seen = HashMap<Int, Int>()
            val pending = playbackOrder.filter { i ->
                if (i !in tracks.indices) return@filter false
                val n = seen[i] ?: 0
                seen[i] = n + 1
                n >= (playerCounts[i] ?: 0)
            }
            val toAdd: List<Int>
            val queuedByUser = pending.isNotEmpty()
            if (queuedByUser) {
                toAdd = pending
            } else {
                if (!autoNextAlbum) return -1   // a single track was played: nothing follows unless the user queued something
                val lastAlbum = tracks.getOrNull(inPlayer.lastOrNull() ?: return -1)?.folder ?: return -1
                val albums = albumOrder(tracks.groupBy { it.folder }).first   // Hifi 2.34: same order as the Album grid (artist A-Z, album A-Z)
                val position = albums.indexOf(lastAlbum)
                if (position < 0 || position + 1 >= albums.size) return -1
                val nextAlbum = albums[position + 1]
                toAdd = tracks.withIndex()
                    .filter { it.value.folder == nextAlbum && it.index !in inPlayerSet }
                    .sortedWith(compareBy<IndexedValue<Track>> { it.value.trackNumber }.thenBy { it.value.title.lowercase(Locale.ROOT) })
                    .map { it.index }
            }
            if (toAdd.isEmpty()) return -1
            val items = toAdd.map { trackIndex ->
                val itemTrack = tracks[trackIndex]
                MediaItem.Builder()
                    .setMediaId(itemTrack.uri.toString())
                    .setUri(itemTrack.uri)
                    .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(itemTrack.title)
                        .setArtist(itemTrack.artist)
                        .setAlbumTitle(itemTrack.album)
                        .build())
                    .build()
            }
            exo.addMediaItems(items)
            playbackOrder = inPlayer + toAdd
            if (!queuedByUser) playbackQueue = playbackOrder.toList()
            persistQueueState()
            if (::queueRows.isInitialized) renderQueueRows()
            recordDiagnostic("AUTO_NEXT_ALBUM_QUEUED album=" + tracks[toAdd.first()].album + " tracks=" + toAdd.size + " userQueued=" + queuedByUser + " playlist=" + playbackOrder.size)
            return count
        } catch (e: Exception) {
            recordDiagnostic("AUTO_NEXT_ALBUM_FAILED", e)
            return -1
        }
    }

    private fun attachPlaybackListener(exo: ExoPlayer, initialTrack: Track) {
        playerListener?.let { try { exo.removeListener(it) } catch (_: Exception) { } }
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val uri = mediaItem?.localConfiguration?.uri
                val mediaId = mediaItem?.mediaId
                val itemPosition = playbackOrder.indexOfFirst { index ->
                    tracks.getOrNull(index)?.let { it.uri == uri || it.uri.toString() == mediaId } == true
                }
                if (itemPosition >= 0) {
                    currentIndex = playbackOrder[itemPosition]
                    updateAlbumPlayingMarks(try { exo.isPlaying } catch (_: Exception) { false })
                    val activeTrack = tracks.getOrNull(currentIndex) ?: return
                    notificationDismissed = false
                    earlyCoverSweep(activeTrack)
                    titleView.text = activeTrack.title
                    artistView.text = activeTrack.artist
                    albumView.text = activeTrack.album
                    strictBlocked = false
                    sourceRate = null
                    sourceBits = null; sourceFormat = null
                    sourceBitrate = null
                    updateHiResBadges()
                    DirectOutputState.resetDepthCheck() // Build 1.66: a new track gets a new real-24-bit check
                    DirectOutputState.expected = null    // Hifi 1.24: the MD5 of this track is set again once its header was read
                    showMetadata(activeTrack.uri, activeTrack)
                    loadArtwork(activeTrack)
                    if (::queueRows.isInitialized) renderQueueRows()
                    recordDiagnostic("GAPLESS_MEDIA_ITEM_TRANSITION index=" + currentIndex + " playlistIndex=" + itemPosition + " reason=" + reason)
                    ensureNextAlbumQueued(exo) // Build 3.23: last track of the playlist -> line up the next album
                    if (exo.playbackState == Player.STATE_READY) {
                        prepared = true
                        durationMs = exo.duration.takeIf { it > 0L && it <= Int.MAX_VALUE }?.toInt() ?: 0
                        duration.text = time(durationMs)
                        seek.max = durationMs.coerceAtLeast(1)
                        updatePlaybackNotification(exo.isPlaying)
                    }
                }
            }
            override fun onPlaybackStateChanged(state: Int) {
                when (state) {
                    Player.STATE_READY -> {
                        prepared = true
                        val activeTrack = tracks.getOrNull(currentIndex) ?: initialTrack
                        durationMs = exo.duration.takeIf { it > 0L && it <= Int.MAX_VALUE }?.toInt() ?: 0
                        seek.max = durationMs.coerceAtLeast(1)
                        duration.text = time(durationMs)
                        pendingRestorePositionMs?.let { savedPosition ->
                            val bounded = if (durationMs > 0) savedPosition.coerceAtMost(durationMs.toLong()) else savedPosition
                            try { exo.seekTo(bounded) } catch (e: Exception) { recordDiagnostic("LAST_PLAYBACK_SEEK_RESTORE_FAILED positionMs=" + bounded, e) }
                            pendingRestorePositionMs = null
                            recordDiagnostic("LAST_PLAYBACK_RESTORE_POSITION_APPLIED positionMs=" + bounded + " durationMs=" + durationMs)
                        }
                        playView.isEnabled = true
                        if (!strictBlocked) {
                            statusView.text = if (exo.isPlaying || (pendingAutoplay && exo.playWhenReady)) "Playing • " + activeTrack.title
                                else "Ready • Media3/ExoPlayer • " + (sourceRate?.let { "%.1f kHz".format(Locale.US, it / 1000f) } ?: "source sample rate unknown")
                        }
                        if (pendingAutoplay && !strictBlocked) exo.play()
                        pendingAutoplay = false
                        mediaSession?.isActive = true
                        refreshAudioInfo()
                        ensureNextAlbumQueued(exo) // Build 3.23: also covers a one-album queue or a restored last track
                        updatePlaybackNotification(exo.isPlaying)
                    }
                    Player.STATE_ENDED -> {
                        // Build 3.23: if the playlist finished without the next album lined up, start it now.
                        val firstNew = ensureNextAlbumQueued(exo)
                        if (firstNew >= 0) {
                            exo.seekTo(firstNew, 0L)
                            exo.play()
                            return
                        }
                        syncPlaybackIcon(false)
                        statusView.text = "Album/queue finished."
                        refreshAudioInfo()
                        updatePlaybackNotification(false)
                    }
                }
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && strictBlocked) { PauseWatch.markUser(); try { exo.pause() } catch (_: Exception) { }; return }   // Hifi 1.29
                if (prepared) {
                    if (isPlaying) notificationDismissed = false
                    syncPlaybackIcon(isPlaying)
                    refreshAudioInfo()
                    updatePlaybackNotification(isPlaying)
                }
            }
            // Hifi 1.29 strict mode: only FLAC, ALAC and WAV have a renderer. If the file's audio track has none, nothing may play.
            override fun onTracksChanged(trackInfo: androidx.media3.common.Tracks) {
                if (trackInfo.groups.isNotEmpty() && !trackInfo.isTypeSelected(androidx.media3.common.C.TRACK_TYPE_AUDIO)) {
                    strictBlocked = true
                    PauseWatch.markUser()
                    try { exo.pause() } catch (_: Exception) { }
                    val mime = trackInfo.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO }
                        ?.let { g -> try { g.getTrackFormat(0).sampleMimeType } catch (_: Exception) { null } }
                    val title = this@MainActivity.tracks.getOrNull(currentIndex)?.title ?: ""
                    statusView.text = "Not supported (strict mode: FLAC, ALAC, WAV only)" + (mime?.let { " • $it" } ?: "") + (if (title.isNotEmpty()) "\n$title" else "")
                    try { Toast.makeText(this@MainActivity, "Not played: only FLAC, ALAC and WAV are supported" + (mime?.let { "\n($it)" } ?: ""), Toast.LENGTH_LONG).show() } catch (_: Exception) { }
                    recordDiagnostic("STRICT_UNSUPPORTED mime=" + mime)
                    AudioPathLog.add(AudioPathLog.KIND_ERROR, "NOT PLAYED", title.ifEmpty { "Unknown track" }, "strict mode: FLAC, ALAC and WAV only" + (mime?.let { " • $it" } ?: ""))
                    syncPlaybackIcon(false)
                    refreshAudioInfo()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                // Build 1.61: there is no second decoder and no second output. A failure is reported as it is.
                playView.isEnabled = true
                val chain = generateSequence<Throwable>(error) { it.cause }.mapNotNull { it.message?.takeIf { m -> m.isNotBlank() } }.distinct().take(3).toList()
                val detail = chain.joinToString(" ← ").ifEmpty { "unsupported format" }
                val recent = DirectOutputState.historyText().lines().takeLast(3).joinToString("\n") { it.substringAfter(" | ") }
                statusView.text = "Playback failed • " + error.errorCodeName + ": " + detail + (if (recent.isNotBlank()) "\n" + recent else "")
                recordDiagnostic("PLAYBACK_ERROR code=" + error.errorCodeName + " detail=" + detail, error)
                AudioPathLog.add(AudioPathLog.KIND_ERROR, "PLAYBACK ERROR", this@MainActivity.tracks.getOrNull(currentIndex)?.title ?: "Unknown track", error.errorCodeName + ": " + detail)
                refreshAudioInfo()
            }
        }
        playerListener = listener
        exo.addListener(listener)
    }

    private fun playTrackAt(index: Int, autoplay: Boolean, queue: List<Int>? = null, asAlbum: Boolean? = null, startAt: Int? = null) {
        if (index !in tracks.indices) return
        if (asAlbum != null) {   // Hifi 2.73 classic 61: only "Play album" lines up the next album at the end; one track does not
            autoNextAlbum = asAlbum
            try { getPreferences(MODE_PRIVATE).edit().putBoolean("auto_next_album", asAlbum).apply() } catch (_: Exception) { }
        }
        startPlaybackKeepAlive()
        val requestedOrder = queue?.filter { it in tracks.indices }.orEmpty()   // Hifi 2.73 classic 63: a queue may hold the same track more than once
        if (requestedOrder.isNotEmpty() && index in requestedOrder) {
            playbackOrder = requestedOrder
            playbackQueue = requestedOrder
        } else if (playbackOrder.isEmpty() || index !in playbackOrder) {
            val albumOrder = tracks.withIndex().filter { it.value.folder == tracks[index].folder }.map { it.index }
            playbackOrder = albumOrder.ifEmpty { listOf(index) }
            playbackQueue = playbackOrder
        }
        if (index !in playbackOrder) {
            playbackOrder = listOf(index)
            playbackQueue = playbackOrder
        }
        persistPlaybackState(force = true)
        persistQueueState()
        currentIndex = index
        notificationDismissed = false
        earlyCoverSweep(tracks[index])
        if (::queueRows.isInitialized) renderQueueRows()
        val track = tracks[index]
        pendingAutoplay = autoplay
        prepared = false
        sourceRate = null
        sourceBits = null; sourceFormat = null
        sourceBitrate = null
        updateHiResBadges()
        durationMs = 0
        titleView.text = track.title
        titleView.background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        titleView.gravity = (if (classicUi) Gravity.CENTER_HORIZONTAL else Gravity.START) or Gravity.CENTER_VERTICAL
        titleView.setPadding(0, dp(2), 0, dp(1))
        artistView.text = track.artist
        albumView.text = track.album
        updateAlbumStrip()
        elapsed.text = "0:00"
        duration.text = "0:00"
        seek.progress = 0
        seek.max = 1
        playView.isEnabled = false
        syncPlaybackIcon(false)
        statusView.text = "Loading with the Media3 engine: " + track.title + "…"
        showMetadata(track.uri, track)
        loadArtwork(track)
        try {
            val exo = PlaybackKeepAliveService.getOrCreatePlayer(applicationContext)
            player = exo
            exo.setHandleAudioBecomingNoisy(true)
            attachPlaybackListener(exo, track)
            val items = playbackOrder.map { trackIndex ->
                val itemTrack = tracks[trackIndex]
                MediaItem.Builder()
                    .setMediaId(itemTrack.uri.toString())
                    .setUri(itemTrack.uri)
                    .setMediaMetadata(androidx.media3.common.MediaMetadata.Builder()
                        .setTitle(itemTrack.title)
                        .setArtist(itemTrack.artist)
                        .setAlbumTitle(itemTrack.album)
                        .build())
                    .build()
            }
            val startPosition = (startAt?.takeIf { it in playbackOrder.indices && playbackOrder[it] == index } ?: playbackOrder.indexOf(index)).coerceAtLeast(0)
            exo.setMediaItems(items, startPosition, 0L)
            exo.prepare()
            recordDiagnostic("PLAYBACK_QUEUE_SUBMITTED serviceOwned=true items=" + items.size + " startIndex=" + startPosition + " gapless=Media3-playlist")
        } catch (e: Exception) {
            playView.isEnabled = true
            statusView.text = "Unable to open file: " + e.message
            recordDiagnostic("MEDIA3_INITIALIZATION_FAILED", e)
        }
    }
    private fun playPrevious() {
        val p = player
        if (tracks.isEmpty() || p == null || p.mediaItemCount == 0) {
            statusView.text = "Choose a folder or audio file first."
            return
        }
        PlaybackKeepAliveService.dispatchAction(applicationContext, "previous")
    }
    private fun playNext() {
        val p = player
        if (tracks.isEmpty() || p == null || p.mediaItemCount == 0) {
            statusView.text = "Choose a folder or audio file first."
            return
        }
        PlaybackKeepAliveService.dispatchAction(applicationContext, "next")
    }
    /** simplified 157: the play box is the solid accent of the cover: its icon is dark on a light accent, white on a dark one. */
    /** simplified 162: the play box takes the most vivid colour of the cover (the same vivid colour as the Classic progress bar: saturation 0.88, lightness 0.62 dark / 0.45 light); a grey cover keeps the normal accent. */
    private fun playBoxColor(): Int = if (UiMode.classic) mixColors(AlbumAccent.vivid(albumDark, lightTheme) ?: 0xFF808080.toInt(), if (lightTheme) Color.WHITE else Color.BLACK, if (lightTheme) 0.5f else 0.45f) or 0xFF000000.toInt()   // Light: lightened, Dark: darkened, so it never clashes with the icon
        else if (UiMode.tint) (progressEnd ?: accentColor) or 0xFF000000.toInt() else (AlbumAccent.vivid(albumDark, lightTheme) ?: accentColor) or 0xFF000000.toInt()
    /** simplified 166: the icon follows the theme (dark in a light theme, light in a dark one); only a cover with no colour (grey / black and white) whose box is close to that icon colour gets a contrast icon. */
    private fun playBoxInk(): Int {
        val box = playBoxColor(); val ink = accentColor
        if (UiMode.classic) return ink
        if (UiMode.tint && BackdropBlur.contrast(ink, box) < 2.5) return if (BackdropBlur.contrast(Color.WHITE, box) >= BackdropBlur.contrast(0xFF101014.toInt(), box)) Color.WHITE else 0xFF101014.toInt()
        fun lum(c: Int) = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0
        return if (AlbumAccent.vivid(albumDark, lightTheme) == null && Math.abs(lum(box) - lum(ink)) < 0.4) (if (lum(box) > 0.55) 0xFF101014.toInt() else Color.WHITE) else ink
    }

    private fun syncPlaybackIcon(isPlaying: Boolean? = null) {
        if (!::playView.isInitialized) return
        val playing = isPlaying ?: try { player?.isPlaying == true } catch (_: Exception) { false }
        updateAlbumPlayingMarks(playing)
        playView.setImageResource(if (playing) UiIcons.pick(R.drawable.ic_pause_24) else UiIcons.pick(R.drawable.ic_play_24))
        playView.contentDescription = if (playing) "Pause" else "Play"
        playView.imageTintList = ColorStateList.valueOf(playBoxInk())   // simplified 157
        playBoxView?.setPlaying(playing)
        playBoxView?.invalidate()
        playerCoverView?.setPlaying(playing)
    }

    /** Build 2.9: white icon button with a soft glow on touch and a tiny press (scale down, smooth return). */
    private fun transportButton(iconRes: Int, description: String, paddingDp: Int, click: () -> Unit) = ImageView(this).apply {
        setImageResource(iconRes)
        imageTintList = ColorStateList.valueOf(accentColor)   // Hifi 2.31: controls use the accent like the mini player
        contentDescription = description
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(dp(paddingDp), dp(paddingDp), dp(paddingDp), dp(paddingDp))
        circleRipple()
        isClickable = true; isFocusable = true
        setOnClickListener { click() }
        setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(90).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    v.animate().cancel()
                    v.animate().scaleX(1f).scaleY(1f).setDuration(160)
                        .setInterpolator(SOFT_LAND).start()
                }
            }
            false
        }
    }

    private fun startPlaybackKeepAlive() {
        val serviceIntent = Intent(this, PlaybackKeepAliveService::class.java).setAction(PlaybackKeepAliveService.ACTION_START)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
            else startService(serviceIntent)
            recordDiagnostic("PLAYBACK_SERVICE_START_REQUESTED foreground=true")
        } catch (e: Exception) {
            recordDiagnostic("PLAYBACK_SERVICE_START_FAILED", e)
        }
    }

    private fun togglePlayback() {
        val p = player
        if (p == null || !prepared) { statusView.text = "Choose a track from the library first."; return }
        // The service is the sole transport-command owner. Player.Listener updates the UI.
        notificationDismissed = false
        // A bounce or double tap within 150 ms is ignored here and in the service; accepting it would
        // pause and resume at once and leave the user unsure which state the player is in.
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastToggleTapAtMs < 150L) return
        lastToggleTapAtMs = now
        // Flip the icon on the tap itself instead of waiting for the player callback, so the button
        // visibly reacts at once and a second tap is not triggered by "nothing happened".
        val willPlay = !(try { p.isPlaying || p.playWhenReady } catch (_: Exception) { false })
        syncPlaybackIcon(willPlay)
        PlaybackKeepAliveService.dispatchAction(applicationContext, "toggle")
        // Safety net: if the command was dropped (for example a notification tap just before), show the real state.
        handler.removeCallbacks(resyncPlaybackIcon)
        handler.postDelayed(resyncPlaybackIcon, 350L)
    }

    private var lastToggleTapAtMs = 0L
    private val resyncPlaybackIcon = Runnable {
        if (!isFinishing) syncPlaybackIcon(try { player?.let { it.isPlaying || it.playWhenReady } == true } catch (_: Exception) { false })
    }

    private fun showMetadata(uri: Uri, t: Track) {
        // SAF/MediaMetadataRetriever/MediaExtractor may block on slow storage. Never run them on the UI thread,
        // otherwise the artwork bitmap cannot be displayed even when its background task has already finished.
        // Give the cover decode a head start on the same storage: the technical details are only
        // needed for the audio-info text, so they start 250 ms later.
        handler.postDelayed({ if (!isFinishing) metadataExecutor.execute { readFileMetadata(uri, t) } }, 250L)
    }

    /** Build 2.0: short file type for the info row (FLAC / WAV / M4A ...), from the container and track MIME types. */
    private fun fileTypeLabel(containerMime: String, trackMime: String): String? {
        val m = (containerMime + " " + trackMime).lowercase(Locale.ROOT)
        return when {
            m.contains("flac") -> "FLAC"
            m.contains("wav") || m.contains("audio/raw") || m.contains("x-wav") -> "WAV"
            m.contains("alac") -> "M4A"
            m.contains("mp4") || m.contains("m4a") || m.contains("aac") || m.contains("mp4a") -> "M4A"
            m.contains("mpeg") || m.contains("mp3") -> "MP3"
            m.contains("ogg") || m.contains("vorbis") || m.contains("opus") -> "OGG"
            m.contains("aiff") -> "AIFF"
            else -> null
        }
    }

    private fun readFileMetadata(uri: Uri, t: Track) {
        run {
            val r = MediaMetadataRetriever()
            var fileDuration = "Unavailable"; var mime = "Unavailable"; var bitrate = "Unavailable"
            try {
                r.setDataSource(this@MainActivity, uri)
                fileDuration = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: fileDuration
                mime = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: mime
                bitrate = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE) ?: bitrate
            } catch (_: Exception) { } finally { try { r.release() } catch (_: Exception) { } }
            var rate = "Unavailable"; var channels = "Unavailable"; var trackMime = mime
            val extractor = MediaExtractor()
            try {
                extractor.setDataSource(this@MainActivity, uri, null)
                for (i in 0 until extractor.trackCount) {
                    val f = extractor.getTrackFormat(i)
                    val type = if (f.containsKey(MediaFormat.KEY_MIME)) f.getString(MediaFormat.KEY_MIME) else null
                    if (type?.startsWith("audio/") == true) {
                        trackMime = type
                        if (f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE).toString()
                        if (f.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT).toString()
                        if (f.containsKey(MediaFormat.KEY_BIT_RATE)) bitrate = f.getInteger(MediaFormat.KEY_BIT_RATE).toString()
                        break
                    }
                }
            } catch (_: Exception) { } finally { try { extractor.release() } catch (_: Exception) { } }
            val parsedRate = rate.toIntOrNull()
            val parsedBitrate = bitrate.toIntOrNull()
            val typeName = fileTypeLabel(mime, trackMime)
            val sniffed = AudioSniffer.sniff(this@MainActivity, uri)
            handler.post {
                if (isFinishing || tracks.getOrNull(currentIndex)?.uri != uri) return@post
                sourceRate = parsedRate
                sourceBitrate = parsedBitrate
                sourceBits = sniffed?.bits
                sourceFormat = typeName
                refreshAudioInfo()
            }
            // Hifi 1.24: what the MD5 check has to reproduce for this track (FLAC: MD5 in the header; WAV: MD5 of the data chunk).
            val expected = try { AudioSniffer.expectedFor(this@MainActivity, uri, sniffed, uri.lastPathSegment?.substringAfterLast('/') ?: t.title) } catch (_: Throwable) { null }
            handler.post {
                if (!isFinishing && tracks.getOrNull(currentIndex)?.uri == uri) DirectOutputState.expected = expected
            }
        }
    }

    private fun decodeArtwork(
        bytes: ByteArray,
        maxDimension: Int = 1200,
        config: android.graphics.Bitmap.Config = android.graphics.Bitmap.Config.ARGB_8888
    ): android.graphics.Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample.coerceAtLeast(1); inPreferredConfig = config }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
    }

    /**
     * Hifi 1.15: decodes so that the longest side is exactly [targetMax] (never upscaled). [decodeArtwork] only halves by powers of two,
     * so a 1400 px cover became 175 px for a 320 px target. Here the largest power-of-two sample that stays >= target is used,
     * then the result is scaled down smoothly to the exact size.
     */
    private fun decodeArtworkExact(
        bytes: ByteArray,
        targetMax: Int,
        config: android.graphics.Bitmap.Config = android.graphics.Bitmap.Config.ARGB_8888
    ): android.graphics.Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longest / (sample * 2) >= targetMax) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = config }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val decodedLongest = maxOf(decoded.width, decoded.height)
        if (decodedLongest <= targetMax) return decoded
        val ratio = targetMax.toFloat() / decodedLongest
        val scaled = android.graphics.Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * ratio).toInt().coerceAtLeast(1),
            (decoded.height * ratio).toInt().coerceAtLeast(1),
            true
        )
        if (scaled !== decoded) decoded.recycle()
        return scaled
    }

    /** Cheap check (bounds only, no pixels) that the bytes really are a decodable picture. */
    private fun looksLikeImage(bytes: ByteArray): Boolean = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        bounds.outWidth > 0 && bounds.outHeight > 0
    } catch (_: Throwable) { false }

    private fun readArtworkBytes(track: Track): ByteArray? {
        val key = track.uri.toString()
        synchronized(artworkBytesCache) { artworkBytesCache[key]?.let { return it } }
        var bytes: ByteArray? = null
        val retriever = MediaMetadataRetriever()
        try { retriever.setDataSource(this@MainActivity, track.uri); bytes = retriever.embeddedPicture }
        catch (_: Exception) { }
        finally { try { retriever.release() } catch (_: Exception) { } }
        // Build 1.44: a cover embedded in the file wins; when there is none (WAV usually has none) or it cannot
        // be read as a picture, the jpg/png found in the track's folder is used instead.
        if (bytes != null && !looksLikeImage(bytes!!)) bytes = null
        // Build 1.45: WAV keeps its cover in an ID3 chunk, which MediaMetadataRetriever does not read.
        if (bytes == null && WavTagReader.isWavName(track.uri.lastPathSegment)) {
            bytes = WavTagReader.read(this@MainActivity, track.uri, wantPicture = true)?.picture
            if (bytes != null && !looksLikeImage(bytes!!)) bytes = null
        }
        if (bytes == null && track.coverUri != null) {
            try { contentResolver.openInputStream(track.coverUri)?.use { bytes = it.readBytes() } } catch (_: Exception) { }
            if (bytes != null && !looksLikeImage(bytes!!)) bytes = null
        }
        // Keep the in-memory cache bounded; exceptionally large embedded covers are not retained.
        if (bytes != null && bytes!!.size <= 8 * 1024 * 1024) synchronized(artworkBytesCache) {
            artworkBytesCache[key] = bytes!!
            // Bound by total bytes, not only entry count: 24 large embedded covers could
            // otherwise retain close to 192 MB on the LG G6 before bitmap memory is counted.
            var cachedBytes = artworkBytesCache.values.sumOf { it.size.toLong() }
            while (artworkBytesCache.isNotEmpty() && cachedBytes > 16L * 1024L * 1024L) {
                val oldestKey = artworkBytesCache.keys.iterator().next()
                cachedBytes -= artworkBytesCache.remove(oldestKey)?.size?.toLong() ?: 0L
            }
        }
        return bytes
    }

    private val stripExecutor = Executors.newSingleThreadExecutor()
    private var stripPrefetchToken = 0
    /** simplified 99: the albums box is the only way to the albums, so its covers must be ready: they are decoded (disk thumbnail or the file) ahead, on a thread of their own, so a changed album order shows its covers at once. */
    private fun prefetchThumbs(list: List<Track>) {
        val token = ++stripPrefetchToken
        stripExecutor.execute {
            for (t in list) {
                if (token != stripPrefetchToken) return@execute
                try {
                    val key = "thumb:" + t.uri.toString()
                    if (bitmapArtworkCache.get(key) != null || thumbNoneMarker(t).exists()) continue
                    loadThumbFromDisk(t) ?: (readArtworkBytes(t)?.let { decodeArtworkExact(it, THUMB_PX, android.graphics.Bitmap.Config.ARGB_8888) }
                        ?.also { bitmapArtworkCache.put(key, it); saveThumbToDisk(t, it) }
                        ?: run { try { thumbNoneMarker(t).createNewFile() } catch (_: Exception) { }; null })
                } catch (_: Throwable) { }
            }
        }
    }

    private fun loadArtworkInto(target: ImageView, track: Track) {
        val key = "thumb:" + track.uri.toString()
        // Tag each rebuilt view so stale asynchronous results cannot paint the wrong album.
        target.setTag(key)
        val cached = bitmapArtworkCache.get(key)
        if (cached != null && !cached.isRecycled) {
            target.setImageBitmap(cached)
            return
        }
        // Build 2.2: a cover found to be missing is remembered on disk, so no file is opened for it at every start.
        if (thumbNoneMarker(track).exists()) return

        // A grid rebuild can request the same album artwork several times before the first
        // decode finishes. Join the existing request instead of queuing duplicate MediaMetadataRetriever
        // work; every still-valid target receives the result.
        synchronized(artworkTargetsInFlight) {
            val waiting = artworkTargetsInFlight[key]
            if (waiting != null) {
                waiting.add(java.lang.ref.WeakReference(target))
                return
            }
            artworkTargetsInFlight[key] = mutableListOf(java.lang.ref.WeakReference(target))
        }
        artworkExecutor.execute {
            val bitmap = bitmapArtworkCache.get(key) ?: loadThumbFromDisk(track) ?: (readArtworkBytes(track)
                ?.let { decodeArtworkExact(it, THUMB_PX, android.graphics.Bitmap.Config.ARGB_8888) }
                ?.also { bitmapArtworkCache.put(key, it); saveThumbToDisk(track, it) }
                ?: run { try { thumbNoneMarker(track).createNewFile() } catch (_: Exception) { }; null })
            handler.post {
                val targets = synchronized(artworkTargetsInFlight) {
                    artworkTargetsInFlight.remove(key).orEmpty().toList()
                }
                if (bitmap != null && !isFinishing) {
                    targets.forEach { ref ->
                        val view = ref.get()
                        if (view != null && view.getTag() == key) view.setImageBitmap(bitmap)
                    }
                }
            }
        }
    }

    private fun thumbDiskFile(t: Track): File {
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest((t.uri.toString() + "|" + (t.coverUri?.toString() ?: "") + "|thumb" + LIBRARY_CACHE_VERSION).toByteArray())
        return File(thumbDiskDir, digest.joinToString("") { "%02x".format(it) } + ".jpg")
    }
    private fun thumbNoneMarker(t: Track): File = File(thumbDiskFile(t).path + ".none")

    /** Reads the saved 512 px cover of a track from disk (a few ms) and puts it in the memory cache. */
    private fun loadThumbFromDisk(t: Track): android.graphics.Bitmap? {
        return try {
            val file = thumbDiskFile(t)
            if (file.length() <= 0L) return null
            val options = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888 }
            BitmapFactory.decodeFile(file.path, options)?.also { bitmapArtworkCache.put("thumb:" + t.uri.toString(), it) }
        } catch (_: Throwable) { null }
    }

    private fun saveThumbToDisk(t: Track, bitmap: android.graphics.Bitmap) {
        try {
            val file = thumbDiskFile(t)
            val temporary = File(file.path + ".tmp")
            java.io.FileOutputStream(temporary).use { bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, it) }
            if (!temporary.renameTo(file)) temporary.delete()
        } catch (_: Throwable) { }
    }

    /** Loads the grid cover of every album from disk into memory, so the grid paints at once with no loading. Call off the UI thread. */
    private fun prewarmAlbumThumbs(library: List<Track>) {
        // Hifi 1.15: thumbnails are bigger now, so only the first albums of the (alphabetical) grid are loaded up front.
        val firstTrackOfAlbum = LinkedHashMap<String, Track>()
        for (t in library) if (!firstTrackOfAlbum.containsKey(t.folder)) firstTrackOfAlbum[t.folder] = t
        val (order, _) = albumOrder(library.groupBy { it.folder })   // Hifi 2.33: same order as the grid
        val firstAlbums = order.take(PREWARM_ALBUMS).mapNotNull { name -> firstTrackOfAlbum[name]?.let { name to it } }
        for ((_, t) in firstAlbums) {
            if (bitmapArtworkCache.get("thumb:" + t.uri.toString()) == null) loadThumbFromDisk(t)
        }
    }

    /**
     * Build 2.2: runs after the saved library is shown. Reads the folder quietly in the background (no page change,
     * no progress bar), reuses the saved tag data of files already known, and updates the lists only if something changed.
     */
    private fun backgroundRefreshLibrary(treeUri: Uri) {
        if (backgroundScanRunning) return
        backgroundScanRunning = true
        lastBackgroundScanAt = System.currentTimeMillis()
        val generation = scanGeneration
        val known = HashMap<String, Track>().apply { tracks.forEach { put(it.uri.toString(), it) } }
        recordDiagnostic("BG_SCAN_START known=" + known.size)
        Thread({
            try {
                val found = mutableListOf<Track>()
                val count = intArrayOf(0)
                var failed = false
                try { DocumentFile.fromTreeUri(this, treeUri)?.let { scanDirectory(it, found, mutableMapOf(), 0, count, known) } }
                catch (e: Exception) { failed = true; recordDiagnostic("BG_SCAN_FAILED", e) }
                // A failed or empty read never replaces a good saved library.
                if (failed) return@Thread
                if (found.isEmpty()) {
                    // Hifi 2.73 classic 60: the folder no longer holds songs (moved / deleted): offer the folder picker, but never wipe anything while music is playing.
                    handler.post {
                        if (isFinishing || generation != scanGeneration) return@post
                        val playing = try { player?.isPlaying == true } catch (_: Exception) { false }
                        if (!playing && tracks.isNotEmpty()) { tracks = emptyList(); currentIndex = -1; libraryNeedsFolder = true; renderLibrary() }
                    }
                    return@Thread
                }
                val sorted = synchronized(found) { found.toList() }.sortedWith(compareBy<Track> { it.folder.lowercase(Locale.ROOT) }.thenBy { it.trackNumber }.thenBy { it.title.lowercase(Locale.ROOT) })
                val oldSignature = tracks.map { it.uri.toString() + "|" + (it.coverUri?.toString() ?: "") }.toSet()
                val newSignature = sorted.map { it.uri.toString() + "|" + (it.coverUri?.toString() ?: "") }.toSet()
                if (oldSignature == newSignature) { recordDiagnostic("BG_SCAN_NO_CHANGE tracks=" + sorted.size); return@Thread }
                prewarmAlbumThumbs(sorted)
                handler.post {
                    if (isFinishing || generation != scanGeneration) return@post
                    val previousCurrentUri = tracks.getOrNull(currentIndex)?.uri
                    remapPlaybackLists(tracks, sorted)
                    tracks = sorted
                    currentIndex = previousCurrentUri?.let { u -> sorted.indexOfFirst { it.uri == u } } ?: -1
                    noArtworkTracks.clear()
                    Thread({ saveLibraryCache(treeUri, sorted) }, "g6-library-cache-save").start()
                    try { renderLibrary(true) } catch (e: Throwable) { recordDiagnostic("BG_LIBRARY_RENDER_FAILED", e) }
                    librarySummary.text = sorted.size.toString() + " tracks • " + sorted.map { it.folder }.distinct().size + " albums"
                    albumScanSummary.text = librarySummary.text
                    recordDiagnostic("BG_SCAN_UPDATED tracks=" + sorted.size)
                }
            } finally { backgroundScanRunning = false }
        }, "g6-library-bgscan").apply { priority = Thread.MIN_PRIORITY }.start()
    }

    override fun onStart() {
        super.onStart()
        PlaybackKeepAliveService.setUiVisible(true)   // Blur 13: auto close never runs while the app is on screen with nothing loaded
        // Build 2.4: the takeover notification is gone after Close; opening the player again arms it again.
        if (!isFinishing) PlaybackKeepAliveService.armExclusive(this)
        // Coming back to the app later also checks the folder again (at most once per minute).
        if (tracks.isNotEmpty() && System.currentTimeMillis() - lastBackgroundScanAt > 60_000L) {
            getPreferences(MODE_PRIVATE).getString("music_tree_uri", null)?.let { backgroundRefreshLibrary(Uri.parse(it)) }
        }
    }

    /** simplified 203: called at the very start of a track change, from a cover that is already cached: colour + Light/Dark switch first, so queue, covers and sweep all start on the same frame. */
    private fun earlyCoverSweep(t: Track) {
        if (currentPage != "player") return
        val key = t.uri.toString()
        val bmp = playerArtworkCache.get(key)?.takeIf { !it.isRecycled } ?: return
        wipeToCover(bmp) { applyPlayerArtwork(bmp, false, key) }
    }

    private fun showPlayerArtwork(bitmap: android.graphics.Bitmap?, provisional: Boolean = false, key: String? = null) {
        if (bitmap != null && !isFinishing && wipeToCover(bitmap) { applyPlayerArtwork(bitmap, provisional, key) }) return
        applyPlayerArtwork(bitmap, provisional, key)
    }

    /**
     * simplified 202: when the new cover changes the page colour (or Light / Dark), the old screen stays on top as a picture and is swept away from right to
     * left with a soft edge. The sweep takes the place of the cover slide. False = no colour change (or not a moment for it): the normal path runs.
     */
    private fun wipeToCover(bitmap: android.graphics.Bitmap, show: () -> Unit): Boolean {
        if (true) return false   // Simplified Fusion 36: no sweep on a cover change in any mode (the normal cover slide runs)
        if (themeAnimating || isDestroyed || startupSplashView?.parent != null || darkBackdropBitmap == null) return false
        if (darkBackdropSource?.get() === bitmap) return false
        val decor = window.decorView as? android.view.ViewGroup ?: return false
        val w = decor.width; val h = decor.height
        if (w <= 0 || h <= 0 || decor.windowVisibility != View.VISIBLE) return false
        val soft = softCoverForBackdrop(bitmap) ?: return false
        val newLight = if (UiMode.classic) !UiMode.black else false   // Simplified Fusion 31: BLUR / TINT always dark
        // CLASSIC stays white: the sweep follows the change of the cover's own colour
        val next = if (UiMode.classic) BackdropBlur.dominantColor(soft) ?: return false else BackdropBlur.surfaceColor(soft, newLight) ?: return false
        val old = if (UiMode.classic) BackdropBlur.dominantColor(darkBackdropBitmap) ?: return false else veilSurface()
        val distance = Math.abs(Color.red(old) - Color.red(next)) + Math.abs(Color.green(old) - Color.green(next)) + Math.abs(Color.blue(old) - Color.blue(next))
        if (newLight == lightTheme && distance <= 24) return false
        val shot = try {
            android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888).also { decor.draw(android.graphics.Canvas(it)) }
        } catch (_: Throwable) { return false }
        themeAnimating = true
        val overlay = WipeView(this, shot, resources.displayMetrics.density * (if (UiMode.tint) 56f else 120f)).apply { isClickable = true }
        decor.addView(overlay, android.view.ViewGroup.LayoutParams(-1, -1))
        show()
        var finished = false
        var started = false
        fun endSweep() {
            if (finished) return
            finished = true
            decor.removeView(overlay)
            themeAnimating = false
            adaptThemeToCover()   // another song may have arrived during the sweep
        }
        // simplified 203: everything that changes colour happens now, at the start of the event (before the queue / covers are drawn); the rest of the event then runs on the new screen
        run {
            if (newLight != lightTheme) setLightTheme(newLight)
            else if (tabsPaletteDirty && currentPage == "player") retintPages(1)
            decor.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    decor.viewTreeObserver.removeOnPreDrawListener(this)
                    if (started) return true
                    started = true
                    overlay.postOnAnimation {
                        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                            duration = 420L
                            interpolator = COVER_EASE
                            addUpdateListener { overlay.progress = it.animatedValue as Float; overlay.invalidate() }
                            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(a: android.animation.Animator) { endSweep() } })
                            start()
                        }
                    }
                    return true
                }
            })
            decor.invalidate()
        }
        handler.postDelayed({ endSweep() }, 1800L)   // safety: the picture never stays
        return true
    }

    /** The picture of the old screen: whole left of the moving edge, fading out over [feather] px, gone right of it. Drawn in strips (no off-screen layer). */
    private class WipeView(context: Context, private val shot: android.graphics.Bitmap, private val feather: Float) : View(context) {
        var progress = 0f
        private val paint = Paint()
        private val src = android.graphics.Rect()
        override fun onDraw(canvas: android.graphics.Canvas) {
            val w = shot.width; val h = shot.height
            val edge = (w - (w + feather) * progress).toInt()   // left end of the soft zone: from the right border to just past the left border
            paint.alpha = 255
            if (edge > 0) { src.set(0, 0, minOf(edge, w), h); canvas.drawBitmap(shot, src, src, paint) }
            val steps = 16
            for (i in 0 until steps) {
                val a = (edge + feather * i / steps).toInt().coerceIn(0, w)
                val b = (edge + feather * (i + 1) / steps).toInt().coerceIn(0, w)
                if (b <= a) continue
                paint.alpha = 255 - (255 * (i + 1) / (steps + 1))
                src.set(a, 0, b, h); canvas.drawBitmap(shot, src, src, paint)
            }
        }
    }

    /** The cover is applied: backdrop, accent, palette (provisional = a low-resolution stand-in, no notification/widget refresh). */
    private fun applyPlayerArtwork(bitmap: android.graphics.Bitmap?, provisional: Boolean, key: String?) {
        if (bitmap != null && !isFinishing) {
            playerCoverBitmap = bitmap; playerCoverView?.bitmap = bitmap; artPlaceholder.visibility = View.GONE
            updateClassicCover()
                        // Classic theme: the cover is softened and darkened behind every page instead of recolouring them.
            updateDarkBackdrop(bitmap)
            applyAccent(key?.let { accentCache[it] } ?: AlbumAccent.from(bitmap))   // Hifi 2.1
            // Colour comes from the cover that is on screen. A provisional thumbnail is sampled but not remembered.
            applyPlayerPalette(DARK_SURFACE)
            if (provisional) return
            adaptThemeToCover()
            if (prepared) updatePlaybackNotification(try { player?.isPlaying == true } catch (_: Exception) { false })
        } else {
            playerCoverBitmap = null; playerCoverView?.bitmap = null; updateClassicCover(); artPlaceholder.visibility = View.VISIBLE; artPlaceholder.text = "NO COVER ART"; artPlaceholder.background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            updateDarkBackdrop(null)
            applyAccent(AlbumAccent.NEUTRAL)   // Hifi 2.1: no cover = white accent
            applyPlayerPalette(DARK_SURFACE)
        }
    }

    private fun artworkDiskFile(t: Track): File {
        // Build 1.44: the folder picture is part of the key, so a track that was cached as "no cover"
        // before its folder picture was found gets a fresh lookup.
        // Build 1.45: the key also carries the cache version, so covers cached as "none" before the WAV tag reader existed are tried again.
        val digest = java.security.MessageDigest.getInstance("SHA-1").digest((t.uri.toString() + "|" + (t.coverUri?.toString() ?: "") + "|v" + LIBRARY_CACHE_VERSION + "|np" + NOW_PLAYING_COVER_PX).toByteArray())   // Hifi 1.44: bigger covers get their own cache files
        return File(artworkDiskDir, digest.joinToString("") { "%02x".format(it) } + ".jpg")
    }

    /** Remove the oldest cached covers once the on-disk cache passes ~96 MB. Runs once, in the background. */
    private fun pruneArtworkDiskCache() {
        artworkBackgroundExecutor.execute {
            try {
                val files = artworkDiskDir.listFiles()?.filter { it.isFile } ?: return@execute
                var total = files.sumOf { it.length() }
                val limit = 96L * 1024L * 1024L
                if (total <= limit) return@execute
                for (f in files.sortedBy { it.lastModified() }) {
                    if (total <= limit * 3 / 4) break
                    total -= f.length()
                    f.delete()
                }
            } catch (_: Throwable) { }
        }
    }

    /** Small cover for the notification, lock screen and MediaSession; created off the UI thread when possible. */
    private fun notificationArtworkFor(track: Track, full: android.graphics.Bitmap?, badge: Boolean = true): android.graphics.Bitmap? {
        if (full == null || full.isRecycled) return null
        // Build 2.16: a 24-bit track gets the Hi-Res badge on the notification / lock screen cover.
        // Build 2.17: the widgets get the plain cover (badge = false) and draw the badge themselves after cropping (round cover on the 2x2).
        val hires = badge && isHiResNow() && tracks.getOrNull(currentIndex)?.uri == track.uri
        val key = track.uri.toString() + if (hires) "|hires" else ""
        notificationArtworkCache.get(key)?.let { if (!it.isRecycled) return it }
        val longest = maxOf(full.width, full.height).coerceAtLeast(1)
        var small = if (longest <= 512) full else {
            val ratio = 512f / longest
            android.graphics.Bitmap.createScaledBitmap(full, (full.width * ratio).toInt().coerceAtLeast(1), (full.height * ratio).toInt().coerceAtLeast(1), true)
        }
        if (hires) {
            try {
                val copy = small.copy(android.graphics.Bitmap.Config.ARGB_8888, true)
                if (copy != null) {
                    val badge = HiResBadgeDrawable(this)
                    badge.setBounds(0, 0, copy.width, copy.height)
                    badge.draw(android.graphics.Canvas(copy))
                    small = copy
                }
            } catch (_: Throwable) { }
        }
        notificationArtworkCache.put(key, small)
        return small
    }

    private fun decodePlayerArtwork(t: Track): android.graphics.Bitmap? {
        val key = t.uri.toString()
        playerArtworkCache.get(key)?.let { if (!it.isRecycled) return it }
        if (noArtworkTracks.contains(key)) return null
        // The prefetch and the on-screen request can ask for the same track at the same moment:
        // let the second one wait for the first instead of reading the file twice.
        synchronized(artworkDecodeLocks.getOrPut(key) { Any() }) {
            playerArtworkCache.get(key)?.let { if (!it.isRecycled) return it }
            if (noArtworkTracks.contains(key)) return null
            val diskFile = artworkDiskFile(t)
            val noneMarker = File(diskFile.path + ".none")
            var bitmap: android.graphics.Bitmap? = null
            if (diskFile.length() > 0L) {
                // Fast path: the cover was already extracted on an earlier play (JPEG on app cache storage).
                bitmap = try {
                    BitmapFactory.decodeFile(diskFile.path, BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888 })
                } catch (_: Throwable) { null }
                if (bitmap == null) diskFile.delete()
            } else if (noneMarker.exists()) {
                noArtworkTracks.add(key)
                return null
            }
            if (bitmap == null) {
                // Hifi 1.44: the cover is now the clear top of the Now Playing page (zoomed to the screen), so it keeps up to 2400 px
                // (it was 1200 px, and the old power-of-two halving could leave a big cover at only 600 - 750 px). Never upscaled.
                bitmap = readArtworkBytes(t)?.let { decodeArtworkExact(it, NOW_PLAYING_COVER_PX, android.graphics.Bitmap.Config.ARGB_8888) }
                if (bitmap == null) {
                    noArtworkTracks.add(key)
                    try { noneMarker.createNewFile() } catch (_: Throwable) { }
                    return null
                }
                val toSave: android.graphics.Bitmap = bitmap
                artworkBackgroundExecutor.execute {
                    try {
                        val tmp = File(diskFile.path + ".tmp")
                        tmp.outputStream().use { out -> toSave.compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out) }
                        if (!tmp.renameTo(diskFile)) tmp.delete()
                    } catch (_: Throwable) { }
                }
            }
            val result: android.graphics.Bitmap = bitmap ?: return null
            playerArtworkCache.put(key, result)
            // Dominant colour is worked out here, off the UI thread, together with the cover itself.
            dominantColorFor(key, result, remember = true)
            if (accentCache.size > 400) accentCache.clear()
            accentCache.getOrPut(key) { AlbumAccent.from(result) }
            notificationArtworkFor(t, result)
            return result
        }
    }

    /** Warm the cache for neighbouring tracks so the next skip shows its cover immediately. */
    private fun prefetchNeighbourArtwork() {
        val order = playbackOrder
        if (order.isEmpty()) return
        val pos = order.indexOf(currentIndex).takeIf { it >= 0 } ?: return
        val neighbours = listOfNotNull(order.getOrNull(pos + 1), order.getOrNull(pos - 1), order.getOrNull(pos + 2))
            .mapNotNull { tracks.getOrNull(it) }
        if (neighbours.isEmpty()) return
        // A newer request (the user skipped again) cancels the remaining work of the older one.
        val myToken = ++prefetchToken
        artworkBackgroundExecutor.execute {
            for (n in neighbours) {
                if (myToken != prefetchToken) break
                try { decodePlayerArtwork(n) } catch (_: Throwable) { }
            }
        }
    }

    /** simplified 148: the cover of the track that plays after this one (first in the queue, else the next of the playing list) peeks out at the right of the main cover. */
    private fun loadArtwork(t: Track) {
        val token = ++artToken
        val key = t.uri.toString()
        // Cache hit: swap the cover on the same frame, no hide/placeholder flash and no thread hop.
        val cached = playerArtworkCache.get(key)
        if (cached != null && !cached.isRecycled) {
            showPlayerArtwork(cached, key = key)
            prefetchNeighbourArtwork()
            return
        }
        if (noArtworkTracks.contains(key)) {
            showPlayerArtwork(null)
            prefetchNeighbourArtwork()
            return
        }
        // Cache miss: never blank the screen. Show the library thumbnail right away if it is already
        // decoded; otherwise the previous cover stays until the new one is ready.
        bitmapArtworkCache.get("thumb:$key")?.takeIf { !it.isRecycled }?.let { showPlayerArtwork(it, provisional = true) }
        // Dedicated executor means library thumbnails can never block Now Playing artwork.
        playbackArtworkExecutor.execute {
            // The user already skipped past this track: do not spend I/O on it.
            if (token != artToken) return@execute
            val bitmap = decodePlayerArtwork(t)
            handler.post {
                if (token != artToken) return@post
                showPlayerArtwork(bitmap, key = key)
                prefetchNeighbourArtwork()
            }
        }
    }



    /** Build 2.16: the playing track is 24-bit (or more) = hi-res. */
    /** Prefer the live header read, but use the scan cache immediately while a new track is preparing. */
    private fun isHiResNow(): Boolean = ((sourceBits ?: tracks.getOrNull(currentIndex)?.bitDepth) ?: 0) >= 24
    private var hiResBadgeShown = false

    /** Build 2.31: the cached source depth keeps the badge stable across 24-bit track changes and visible before playback prepares. */
    private fun updateHiResBadges() {
        val hires = isHiResNow()
        if (hires == hiResBadgeShown) return
        hiResBadgeShown = hires
        hiResLogoView?.visibility = View.GONE   // simplified 126: the Hi-Res logo is drawn on the cover now (not above the three dots)
        playerCoverView?.hiRes = hires
        if (classicUi) classicCoverBox?.foreground = if (hires) HiResBadgeDrawable(this) else null
        if (prepared) updatePlaybackNotification(try { player?.isPlaying == true } catch (_: Exception) { false })
    }

    /** Build 2.31: persistent badge for each cached album/track cover, independent of the currently playing song. */
    private fun applyTrackHiResBadge(target: ImageView, track: Track) {
        target.foreground = if ((track.bitDepth ?: 0) >= 24) HiResBadgeDrawable(this) else null
    }

    private fun applyAlbumHiResBadge(target: ImageView, albumTracks: List<Track>) {
        target.foreground = if (albumTracks.any { (it.bitDepth ?: 0) >= 24 }) HiResBadgeDrawable(this) else null
    }

    /**
     * Build 1.61: the info line under the progress bar. It says what really reaches the native DIRECT output:
     * the source (rate / bit depth read from the file header) and the PCM that the decoder handed to the output.
     * BIT-PERFECT is only shown when the output is the DIRECT track, the rate is unchanged and the depth is not reduced.
     */
    private fun refreshAudioInfo() {
        updateHiResBadges()
        if (!::audioInfoInline.isInitialized || !::audioStatusInline.isInitialized) return
        val srcRate = sourceRate
        val srcBits = sourceBits
        val sourceKhz = srcRate?.let { String.format(Locale.US, "%.1f", it / 1000f) } ?: "?"
        val bitsLabel = srcBits?.let { " / $it-bit" } ?: ""
        val direct = prepared && player != null && DirectOutputState.active
        val jack = wiredJackConnected()
        val device = if (jack) "headset" else "speaker"
        // Hifi 2.57: Light uses deeper green / orange (the bright Dark ones had almost no contrast on the pale Light backdrop);
        // the grey part (headset / speaker) is the same MUTED grey as the rest of the info text in both themes (it was the Dark grey in Light).
        val green = readableSignal(if (lightTheme) 0xFF1FBF63.toInt() else 0xFF5BD98C.toInt(), 4.5)   // Hifi 2.73 classic 21 base colours; simplified 9: moved until they read on the veil
        val orange = readableSignal(0xFFFFA040.toInt(), 4.5)   // same orange as the unmatched rows of LOG AUDIO PATH (base); simplified 9: moved until it reads on the veil
        val grey = MUTED
        // Build 2.0: row 1 = file type + source -> output (no headset / speaker here).
        // Row 2 = route verdict + headset / speaker + a grey note about the data. Both rows are one line and scroll when too long.
        val typeLabel = sourceFormat?.let { "$it • " } ?: ""
        val formatLine: String
        var verdict: String
        var note = ""
        val color: Int
        if (!direct) {
            formatLine = "$typeLabel$sourceKhz kHz$bitsLabel"
            verdict = "● DIRECT OUTPUT NOT ACTIVE"
            color = orange
        } else {
            val outRate = DirectOutputState.rate
            val outKhz = String.format(Locale.US, "%.1f", outRate / 1000f)
            formatLine = "$typeLabel$sourceKhz kHz$bitsLabel → $outKhz kHz"
            // The green label is about the ROUTE only (same as the adb dump): DIRECT flag, not the mixer thread,
            // headphone jack. What the samples contain is a separate grey note, never an orange failure.
            val routeDirect = DirectOutputState.routeIsDirect()
            when {
                srcRate != null && srcRate != outRate -> { verdict = "● SAMPLE RATE CHANGED"; color = orange }
                srcBits != null && DirectOutputState.inputBits < srcBits -> { verdict = "● DEPTH REDUCED TO ${DirectOutputState.inputBits}-BIT"; color = orange }
                routeDirect == false -> { verdict = "● NOT ON THE DIRECT THREAD (MIXER)"; color = orange }
                !jack -> { verdict = "● NOT BIT-PERFECT"; color = orange }
                srcBits != null -> {
                    // Hifi 1.27: the label now follows the DATA as well as the route. The MD5 verdict of THIS track is
                    // authoritative: DIFFERENT -> orange, MATCH -> green (also for a genuine 16-bit recording in a 24-bit
                    // file, whose low byte is legitimately empty). Without a verdict yet (or for formats that cannot be
                    // checked) a 24-bit file whose low 8 bits stay empty is NOT shown as bit-perfect.
                    val checkResult = DirectOutputState.checksumResult
                    when {
                        checkResult == DirectOutputState.CHECK_DIFFERENT -> { verdict = "● DATA DIFFERS FROM FILE"; color = orange }
                        checkResult == DirectOutputState.CHECK_MATCH -> { verdict = "● BIT-PERFECT"; color = green }
                        srcBits > 16 && DirectOutputState.depthVerdict() == 2 -> { verdict = "● LOW 8 BITS EMPTY"; color = orange }
                        else -> { verdict = "● BIT-PERFECT"; color = green }
                    }
                }
                else -> { verdict = "● NATIVE DIRECT • 24-bit packed"; color = green }
            }
        }
        // Hifi 1.40: the MD5 verdict is no longer written here (it went by too fast); see LOG AUDIO PATH in the Setting window.
        val tail = " • $device$note"
        val status = android.text.SpannableString(verdict + tail)
        status.setSpan(android.text.style.ForegroundColorSpan(color), 0, verdict.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        status.setSpan(android.text.style.ForegroundColorSpan(grey), verdict.length, status.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        // simplified 20: one line = verdict (BIT-PERFECT or NOT BIT-PERFECT, coloured) • source rate (→ output rate when it differs) • headset / speaker.
        val shortVerdict = if (color == green) "● BIT-PERFECT" else "● NOT BIT-PERFECT"
        val outRateNow = if (direct) DirectOutputState.rate else 0
        val rateText = if (direct && srcRate != null && outRateNow != srcRate) sourceKhz + " → " + String.format(Locale.US, "%.1f", outRateNow / 1000f) + " kHz" else "$sourceKhz kHz"
        val oneLine = android.text.SpannableString(shortVerdict + (if (UiMode.tint) "\n• " else " • ") + rateText + " • " + (if (jack) "Headset" else "Speaker"))
        oneLine.setSpan(android.text.style.ForegroundColorSpan(color), 0, shortVerdict.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        oneLine.setSpan(android.text.style.ForegroundColorSpan(grey), shortVerdict.length, oneLine.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        audioInfoInline.text = oneLine
        // simplified 21: audioStatusInline is no longer on screen (no layout params), setText on it crashed at start; it is not written any more
        audioInfoInline.isSelected = true
        audioStatusInline.isSelected = true
    }

    /** Build 1.66: is a wired headphone / jack output connected right now? */
    private fun wiredJackConnected(): Boolean {
        val outputs = try { audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS) } catch (_: Exception) { return true }
        return outputs.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Music playback", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Playback controls and information"
                setShowBadge(false)
            }
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(channel)
        }
    }
    private fun createMediaSession() {
        // The playback service owns the session and all transport callbacks.
        mediaSession = PlaybackKeepAliveService.getOrCreateMediaSession(applicationContext)
    }
    private fun updatePlaybackNotification(isPlaying: Boolean) {
        if (notificationDismissed || !prepared || currentIndex !in tracks.indices) return
        val track = tracks[currentIndex]
        // Cover of THIS track from the caches (never whatever the ImageView still shows), at 512 px at most.
        val trackKey = track.uri.toString()
        val fullCover = playerArtworkCache.get(trackKey)?.takeIf { !it.isRecycled }
        val cover: android.graphics.Bitmap? = if (fullCover != null) notificationArtworkFor(track, fullCover)
            else bitmapArtworkCache.get("thumb:$trackKey")?.takeIf { !it.isRecycled }
        // Build 2.17: widgets get the cover without the badge; the widget code draws it on its own crop.
        val widgetBitmap = if (fullCover != null) notificationArtworkFor(track, fullCover, badge = false) else cover
        val widgetHiRes = isHiResNow()
        val widgetContext = applicationContext
        val widgetTitle = track.title
        val widgetArtist = track.artist
        val widgetAlbum = track.album
        val widgetPosition = try { player?.currentPosition?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0 } catch (_: Exception) { 0 }
        val widgetDuration = try { player?.duration?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: 0 } catch (_: Exception) { 0 }
        // Widget rendering may write artwork to disk and rebuild RemoteViews. Serialize it away
        // from the UI thread so a notification Play/Pause tap does not wait on file I/O.
        try {
            notificationWidgetExecutor.execute {
                try {
                    G6Widgets.refresh(
                        widgetContext, widgetTitle, widgetArtist, widgetAlbum, isPlaying,
                        widgetBitmap, widgetPosition, widgetDuration, widgetHiRes
                    )
                } catch (e: Exception) {
                    android.util.Log.w("G6HiFiPlayer", "Async widget refresh failed", e)
                }
            }
        } catch (e: java.util.concurrent.RejectedExecutionException) {
            android.util.Log.w("G6HiFiPlayer", "Widget refresh skipped during shutdown")
        }
        // Avoid rebuilding and persisting the full diagnostic event snapshot for every toggle.
        android.util.Log.d("G6HiFiPlayer", "NOTIFICATION_UPDATE playing=" + isPlaying + " title=" + track.title)
        val session = mediaSession
        // Track metadata does not change during Play/Pause. Avoid rebuilding the metadata
        // bundle and copying artwork on every notification tap.
        val metadataKey = track.uri.toString() + ":" + (cover?.let { System.identityHashCode(it) } ?: 0)
        if (metadataKey != lastNotificationMetadataKey) {
            val metadata = MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM, track.album)
                .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs.toLong())
            // Publish the real album cover to MediaSession; Android may apply its own lock-screen blur.
            if (cover != null && !cover.isRecycled) {
                metadata.putBitmap(MediaMetadata.METADATA_KEY_ART, cover)
                metadata.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, cover)
                metadata.putBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON, cover)
            }
            session?.setMetadata(metadata.build())
            lastNotificationMetadataKey = metadataKey
        }
        // The playback service is the single owner of the notification and of the playback state.
        // It rebuilds the notification once (coalesced) from the player and the metadata above, so the
        // Activity and the service no longer post two competing notifications for every event.
        PlaybackKeepAliveService.requestNotificationRefresh()
    }
    private fun stopAndDismissPlayback() {
        pendingAutoplay = false
        prepared = false
        seeking = false
        try { PlaybackKeepAliveService.stopPlayback(this) } catch (_: Exception) { }
        playerListener?.let { listener -> player?.let { p -> try { p.removeListener(listener) } catch (_: Exception) { } } }
        playerListener = null
        player = null
        currentIndex = -1
        sourceRate = null
        sourceBits = null; sourceFormat = null
        sourceBitrate = null
        durationMs = 0
        playView.isEnabled = false
        syncPlaybackIcon(false)
        titleView.text = "Nothing playing"
        artistView.text = ""
        albumView.text = ""
        elapsed.text = "0:00"
        duration.text = "0:00"
        seek.progress = 0
        seek.max = 1
        statusView.text = "Playback stopped."
        try {
            mediaSession?.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_STOPPED, 0L, 0f).setActions(0L).build())
            mediaSession?.isActive = false
        } catch (_: Exception) { }
        try { stopService(Intent(this, PlaybackKeepAliveService::class.java)) } catch (_: Exception) { }
        try { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(NOTIFICATION_ID) } catch (_: Exception) { }
        try { G6Widgets.refresh(this, "", "", "", false, null, 0, 0) } catch (_: Exception) { }
        refreshAudioInfo()
        recordDiagnostic("PLAYER_CLOSE playback=stopped player=released mediaSession=inactive foregroundService=stopped")
    }

    private fun resetPlaybackUiAfterServiceStop() {
        pendingAutoplay = false
        prepared = false
        seeking = false
        playerListener?.let { listener -> player?.let { p -> try { p.removeListener(listener) } catch (_: Exception) { } } }
        playerListener = null
        player = null
        currentIndex = -1
        sourceRate = null
        sourceBits = null; sourceFormat = null
        sourceBitrate = null
        durationMs = 0
        if (::playView.isInitialized) {
            playView.isEnabled = false
            syncPlaybackIcon(false)
        }
        if (::titleView.isInitialized) titleView.text = "Nothing playing"
        if (::artistView.isInitialized) artistView.text = ""
        if (::albumView.isInitialized) albumView.text = ""
        if (::elapsed.isInitialized) elapsed.text = "0:00"
        if (::duration.isInitialized) duration.text = "0:00"
        if (::seek.isInitialized) { seek.progress = 0; seek.max = 1 }
        if (::statusView.isInitialized) statusView.text = "Playback stopped."
        mediaSession = null
    }

    private fun handleNotificationAction(action: String) {
        when (action) {
            "previous" -> { notificationDismissed = false; playPrevious() }
            "next" -> { notificationDismissed = false; playNext() }
            "toggle" -> {
                notificationDismissed = false
                // Player.Listener owns notification publication to avoid duplicate, laggy updates.
                togglePlayback()
            }
            "close", "dismiss" -> {
                notificationDismissed = true
                stopAndDismissPlayback()
                try { finishAndRemoveTask() } catch (_: Exception) { finish() }
            }
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra("g6_open_player", false)) show("player")
        intent.getStringExtra("notification_action")?.let { handleNotificationAction(it) }
    }



    private fun show(which0: String) {
        val which = if (which0 == "library" && selectedAlbum == null) "player" else which0   // simplified 98: the album window exists only with an opened album
        val previousPage = currentPage
        currentPage = which
        if (::headerTitle.isInitialized) headerTitle.text = ""   // Hifi 1.51: no "Now Playing" title on Now Playing (the icons stay)
        headerGear?.visibility = View.GONE   // Hifi 2.73 classic 60: the gear (MD5 log) is hidden for now
        updateHeaderHeight()
        updateHeaderBack()
        val queueShown = which == "player" || which == "library"   // simplified 105: the album window is part of Now Playing: the queue (handler + list) stays under it
        val wasQueueShown = previousPage == "player"
        albumStrip?.visibility = if (which == "player" || which == "library") View.VISIBLE else View.GONE
        albumPopup?.visibility = if (which == "library") View.VISIBLE else View.GONE
        albumScrim?.visibility = if (which == "library") View.VISIBLE else View.GONE
        barBackdrop?.visibility = if (which == "player" || which == "library") View.VISIBLE else View.GONE
        handler.post { updateBarBackdrop() }
        syncFrontClear()
        queueMiniHost?.visibility = if (queueShown) View.VISIBLE else View.GONE   // simplified 49: the one queue section lives on Now Playing and Albums only
        if (queueShown && !wasQueueShown) alignQueue(queueMiniHost, queueScrollView, if (::queueRows.isInitialized) queueRows else null)   // back from another tab: the playing track at the top
        if (which == "library" && previousPage != "library") restoreListScroll()
        // All pages share the cover-coloured surface; the system bars follow it.
        applySystemBars()
        if (which != "player" && tabsPaletteDirty) retintPages() else if (which != "player" && playerRetintPending) retintPages(2)
        playerPanel.visibility = if (which == "player" || which == "library") View.VISIBLE else View.GONE
        playerCoverView?.visibility = if (which == "player" || which == "library") View.VISIBLE else View.GONE
        (if (which == "player" || which == "library") View.VISIBLE else View.GONE).let { v -> pendingLogDots?.visibility = v }   // simplified 215: the header icons live in the stage (not in the page that cut them)
        libraryPanel.visibility = if (which == "library") View.VISIBLE else View.GONE
        songsPanel.visibility = if (which == "songs") View.VISIBLE else View.GONE
        settingsPanel.visibility = if (which == "settings" || which == "audio" || which == "file") View.VISIBLE else View.GONE
        updateBottomFade()
    }

    /**
     * Hifi 1.38: Album: the list fades softly (as in 1.20) only behind the mini player card, toward the page backdrop: starts 24dp above
     * the card; Hifi 1.80: the fade keeps going under the card and through the navigation-bar area, fully gone at the middle of the navigation bar (Hifi 1.81; 1.80: bottom edge). The top is a plain cut under the header.
     * Distances are measured from the bottom of the screen.
     */
    private fun updateBottomFade() {
        // simplified 48: the album list ends above the queue section: a short soft fade (18dp) that is gone exactly at the top edge of the section
        val hostH = albumQueueHostHeight() + handlerLiftPx() + dp(MINI_H_DP)   // simplified 55: the album list ends above the mini player (simplified 78: and above the handler row)
        scrollFadeHost?.configureFade(false, 0, 0)   // simplified 97: the album list runs behind the mini player down to the middle of the navigation bar (soft fade, as Hifi 1.81)   // simplified 49: a plain cut (no fade) right above the queue   // Hifi 1.81: fully gone at the middle of the navigation bar (1.80: at the bottom edge; 1.79: middle of the mini player card)
    }

    private fun selectedHighlight(): Int = withAlpha(accentColor, 0x33)

    /** simplified 139: the row highlight, 8dp shorter on each side. An InsetDrawable reports a padding, which would replace the row's own padding, so the padding is put back. */
    /** simplified 146: highlight of the queue (not floating): no box around the row; the colour is full in the middle and fades out towards the left and right gap. */
    private inner class EdgeFadeHighlightDrawable(private val color: Int) : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val rect = android.graphics.RectF()
        override fun draw(canvas: android.graphics.Canvas) {
            val a = color ushr 24
            if (a == 0) return
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            val rgb = color and 0x00FFFFFF
            fun c(f: Float) = ((a * f).toInt() shl 24) or rgb
            paint.shader = android.graphics.LinearGradient(b.left.toFloat(), 0f, b.right.toFloat(), 0f,
                intArrayOf(c(0f), c(0.3f), c(1f), c(1f), c(0.3f), c(0f)), floatArrayOf(0f, 0.08f, 0.24f, 0.76f, 0.92f, 1f), android.graphics.Shader.TileMode.CLAMP)
            rect.set(b)
            canvas.drawRoundRect(rect, dp(10).toFloat(), dp(10).toFloat(), paint)
        }
        override fun setAlpha(alpha: Int) { }
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) { }
        @Suppress("DEPRECATION")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private fun setRowHighlight(row: View, color: Int, insetDp: Int = 8) {
        val l = row.paddingLeft; val t = row.paddingTop; val r = row.paddingRight; val b = row.paddingBottom
        row.background = android.graphics.drawable.InsetDrawable(shape(color, 12), dp(insetDp), 0, dp(insetDp), 0)
        row.setPadding(l, t, r, b)
    }

    /** Hifi 3.0 blur 5: Blur's own text glyph buttons ("+" and "x") in the lists. */
    /** CLASSIC: the Classic "+" / "x" pictures instead of text glyphs. */
    private fun iconImageAction(icon: Int, padH: Int = dp(14) + halfDp(), click: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(padH, dp(10), padH, dp(10))
        circleRipple()
        setColorFilter(ACTION_GREY)
        isClickable = true; isFocusable = true; setOnClickListener { click() }
    }
    private fun iconAction(label: String, click: () -> Unit) = text(label, 20f, WHITE, true).apply {
        gravity = Gravity.CENTER
        circleRipple()
        isClickable = true; isFocusable = true; setOnClickListener { click() }
    }
    private fun addToQueue(index: Int) {
        if (index !in tracks.indices) return
        // Hifi 2.73 classic 62: "+" on a track adds only that track (it used to add its whole album); the page stays, a toast confirms.
        playbackQueue = playbackQueue + index   // Hifi 2.73 classic 63: the same track may be queued several times
        // The visible queue and the sequence used by STATE_ENDED/Next must be identical.
        playbackOrder = playbackQueue.toList()
        persistQueueState()
        renderQueueRows()
        recordDiagnostic("QUEUE_TRACK_ADDED track=${tracks[index].title} queueSize=${playbackOrder.size}")
        val t = tracks[index]
        Toast.makeText(this, t.title + (if (t.artist.isBlank()) "" else " - " + t.artist) + " added to queue", Toast.LENGTH_SHORT).show()
    }

    private fun addAlbumToQueue(indices: List<Int>, album: String, unused: String = "", albumName: String = album, artistName: String = "") {
        val valid = indices.filter { it in tracks.indices }.distinct()
        if (valid.isEmpty()) return
        playbackQueue = playbackQueue + valid   // Hifi 2.73 classic 63: duplicates allowed
        // Keep queue display and playback traversal in sync; otherwise playback can stop at
        // the end of the original album even though another album is visibly queued.
        playbackOrder = playbackQueue.toList()
        persistQueueState()
        renderQueueRows()
        recordDiagnostic("QUEUE_ALBUM_ADDED album=$album tracks=${valid.size} queueSize=${playbackOrder.size}")
        // Hifi 2.73 classic 39: short toast: "Album - Artist added to queue"
        Toast.makeText(this, (if (artistName.isBlank()) albumName else "$albumName - $artistName") + " added to queue", Toast.LENGTH_SHORT).show()
    }

    private fun renderQueueRows() {
        if (!::queueRows.isInitialized) return
        updateQueueMiniPlayer()
        syncFrontClear()
        queueRowsSig = playbackQueue.hashCode() * 31 + tracks.size * 7 + currentIndex
        restyleClearButtons()
        queueRows.removeAllViews()
        queuePlayingMarks.clear()
        val targets = listOf(queueRows)   // simplified 145: there is only one queue list now
        val queue = playbackQueue.filter { it in tracks.indices }
        val prevQ = lastRenderedQueue; lastRenderedQueue = queue
        if (queue.isEmpty()) {
            // simplified 147: empty queue = one centred hint in the middle of the queue area (the drop zone)
            // simplified 171: the empty list is marked by a rounded area (theme background like the other cards) with the hint in its middle; it goes away when the list is filled
            for (c in targets) c.addView(text("Drag an album here", 13f, MUTED, false).apply { tag = "emptyHint"; visibility = if (currentPage == "player") View.GONE else View.VISIBLE; gravity = Gravity.CENTER; themed { background = shape(selectedHighlight(), 16) } }, LinearLayout.LayoutParams(-1, queueHostHeight() - dp(36)).apply { leftMargin = dp(22); rightMargin = dp(22) })   // simplified 172: the area ends above the bottom fade of the list (36dp), so its bottom corners are whole, not cut
            return
        }
        for (container in targets) queue.forEachIndexed { position, trackIndex ->
            val track = tracks[trackIndex]
            // Build 2.5: same row as the opened-album list (size, spacing, playing highlight and bars), text only, "x" instead of "+".
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(22), dp(3), if (UiMode.classic) dp(13) else dp(22), dp(3))   // simplified 190: row height -4dp (5 -> 3dp); simplified 155: the 22dp gap is the row's own padding now (the list is full width); simplified 146: the text of the queue fills the whole side gap (the queue is not a floating window any more)
                isClickable = true
                isFocusable = true
                rowRipple(insetDp = 22, fade = true)   // simplified 169: the ripple fades left and right like the highlight
                setOnClickListener { playTrackAt(trackIndex, true, playbackQueue, null, position); queueDialog?.dismiss(); if (currentPage != "player" && currentPage != "library") showPlayerAnimated() }   // Hifi 1.37: back to Now Playing at once (simplified 48: not from the Album tab, its queue plays in place)
            }
            val numberView = text((position + 1).toString(), 13f, MUTED, false).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL }   // simplified 146: the number starts at the left gap
            row.addView(numberView, LinearLayout.LayoutParams(dp(27), -2))   // simplified 171: 34 -> 27dp, the title sits closer to the number
            val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), 0, dp(4), 0) }
            val titleView = text(track.title, 13f, WHITE, true).apply {
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            }
            details.addView(titleView)
            val fileType = track.uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }?.uppercase(Locale.ROOT).orEmpty()
            val parts = listOf(formatRate(fileType, track.sampleRate), track.year.orEmpty(), track.artist).filter { it.isNotBlank() }
            if (parts.isNotEmpty()) {
                details.addView(text(parts.joinToString(" • "), 11f, MUTED, false).apply {
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                })
            }
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            val bars = EqualizerView(this, accentColor).apply { visibility = View.INVISIBLE }
            row.addView(bars, LinearLayout.LayoutParams(dp(16), dp(14)).apply { rightMargin = dp(2) })
            val doRemove: () -> Unit = {
                if (trackIndex == currentIndex && queue.indexOf(currentIndex) == position) Toast.makeText(this, "The currently playing track cannot be removed from the active queue.", Toast.LENGTH_SHORT).show()
                else if (!rowRemoving) {   // Hifi 2.73 classic 63: only this row
                    // simplified 179: like a notification: the row slides out to the right, then the rows below move up
                    rowRemoving = true
                    row.animate().translationX(row.width.toFloat()).alpha(0f).setDuration(160).setInterpolator(SOFT_LAND).withEndAction {
                        val h0 = row.height
                        android.animation.ValueAnimator.ofInt(h0, 0).apply {
                            duration = 140; interpolator = SOFT_LAND
                            addUpdateListener { va -> row.layoutParams = row.layoutParams.also { it.height = va.animatedValue as Int } }
                            addListener(object : android.animation.AnimatorListenerAdapter() { override fun onAnimationEnd(an: android.animation.Animator) {
                                rowRemoving = false
                                playbackQueue = queue.toMutableList().also { it.removeAt(position) }; playbackOrder = playbackQueue; persistQueueState(); renderQueueRows()
                            } })
                            start()
                        }
                    }.start()
                }
            }
            val remove: View = if (UiMode.classic) iconImageAction(R.drawable.ic_x, dp(9)) { doRemove() }.apply { setColorFilter(if (trackIndex == currentIndex) accentColor else ACTION_GREY); contentDescription = "Remove ${track.title} from queue" }
                else iconAction("×") { doRemove() }.apply { textSize = 22f; setTextColor(if (trackIndex == currentIndex) accentColor else ACTION_GREY); contentDescription = "Remove ${track.title} from queue"; gravity = Gravity.END or Gravity.CENTER_VERTICAL; setPadding(0, 0, 0, 0) }
            row.addView(remove, LinearLayout.LayoutParams(if (UiMode.classic) dp(28) else dp(32), dp(36)))
            // simplified 180: swipe a row to the right = remove it (same as the x); the row follows the finger, past 35% of the width (or a quick flick) it goes
            run {
                var dx0 = 0f; var dy0 = 0f; var drag = false; var t0 = 0L
                val slop = android.view.ViewConfiguration.get(this).scaledTouchSlop
                row.setOnTouchListener { v, e ->
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> { dx0 = e.rawX; dy0 = e.rawY; drag = false; t0 = e.eventTime; false }
                        MotionEvent.ACTION_MOVE -> {
                            val dx = e.rawX - dx0; val dy = e.rawY - dy0
                            if (!drag && !rowRemoving && dx > slop && dx > Math.abs(dy) * 1.5f) {
                                drag = true; v.parent?.requestDisallowInterceptTouchEvent(true); v.isPressed = false
                            }
                            if (drag) { v.translationX = dx.coerceAtLeast(0f); v.alpha = (1f - dx / v.width).coerceIn(0.2f, 1f) }
                            drag
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (!drag) false else {
                                val dx = e.rawX - dx0; val fast = dx / (e.eventTime - t0).coerceAtLeast(1L) > 1.2f
                                drag = false
                                if (e.actionMasked == MotionEvent.ACTION_UP && (dx > v.width * 0.35f || (fast && dx > dp(40)))) doRemove()
                                if (rowRemoving.not()) v.animate().translationX(0f).alpha(1f).setDuration(180).setInterpolator(SOFT_LAND).start()
                                true
                            }
                        }
                        else -> false
                    }
                }
            }
            container.addView(row, LinearLayout.LayoutParams(-1, -2))
            queuePlayingMarks.add(AlbumRowMark(trackIndex, row, numberView, titleView, bars, remove, queue.subList(0, position).count { it == trackIndex }))
        }
        syncFrontClear()
        syncEmptyArea()
        queueScrollKey = 0   // simplified 182: reset BEFORE the marks update, so that update glides once (it used to run twice)
        updateAlbumPlayingMarks(try { player?.isPlaying == true } catch (_: Exception) { false })
        // simplified 16: a short queue (a single chosen track) always starts at the top, and the render is written to the log (long press on the info lines) to find out why a single track did not show
        // simplified 183: added songs / album slide in from the right (the reverse of the delete), one after the other
        // simplified 184: only when the queue was EMPTY (adding to a filled queue has the toast and no motion); a second render right after (play starts) repeats the motion, else it would be lost
        val nowMs = System.currentTimeMillis()
        // simplified 187: also while only 1-2 rows are in the list (empty slots below): the NEW rows (the last ones) slide in, e.g. an album added or the next album queued by itself
        // simplified 188: what counts is how many songs are still WAITING after the playing one (the list keeps the whole album): 0-2 left = empty slots below the preview
        val waiting = if (prevQ == null) 99 else (prevQ.size - 1 - prevQ.lastIndexOf(currentIndex)).coerceAtLeast(0).let { if (prevQ.lastIndexOf(currentIndex) < 0) 0 else it }
        val firstAdd = prevQ != null && queue.size > prevQ.size && waiting <= 2
        if (firstAdd) { enterFresh = queue.size - prevQ!!.size; enterUntil = nowMs + 900 }
        if (firstAdd || (prevQ != null && queue == prevQ && queue.isNotEmpty() && nowMs < enterUntil)) {
            // simplified 185: the motion starts from a pre-draw hook on the list (the rows are really laid out and on the screen then); it was started inside the render before and got lost
            enterPending = true
            queueRows.viewTreeObserver.removeOnPreDrawListener(enterPreDraw)
            queueRows.viewTreeObserver.addOnPreDrawListener(enterPreDraw)
        }
        queueScrollView?.post { if (queue.size <= 3 && queueScrollAnim?.isRunning != true) queueScrollView?.scrollTo(0, 0) }   // simplified 182: never jump to the top while the glide to the playing track runs
        recordDiagnostic("QUEUE_RENDER rows=" + queue.size + " current=" + currentIndex + " host=" + (queueScrollHost?.width ?: -1) + "x" + (queueScrollHost?.height ?: -1) + " list=" + queueRows.childCount)
    }
    /**
     * Hifi 1.37: the queue is a floating window like Setting and the album options: same background and corners (floatingBackground), same width
     * (screen minus 16dp each side), 80% of the screen height. Tapping a track plays it and closes the window (back on Now Playing); tapping outside
     * or Back closes it too. No mini player here. The rows are the same ones as before (renderQueueRows), moved into this window while it is open.
     */
    /**
     * Hifi 2.16: the pop-in of every floating window (queue, Setting, long-press album): it grows from 88% to full size while fading in
     * (220 ms, decelerating), around the icon / card that opened it; the exit is the short shrink + fade of [R.style.G6WindowAnim].
     * Call right after dialog.show() with the dialog's panel, which must have been set INVISIBLE before show().
     */
    private fun popIn(panel: View, anchor: View?) {
        panel.post {
            try {
                panel.alpha = 0f
                panel.visibility = View.VISIBLE
                var px = panel.width / 2f
                var py = panel.height / 2f
                if (anchor != null && panel.width > 0) {
                    val pl = IntArray(2); panel.getLocationOnScreen(pl)
                    val al = IntArray(2); anchor.getLocationOnScreen(al)
                    px = (al[0] + anchor.width / 2f - pl[0]).coerceIn(0f, panel.width.toFloat())
                    py = (al[1] + anchor.height / 2f - pl[1]).coerceIn(0f, panel.height.toFloat())
                }
                panel.pivotX = px; panel.pivotY = py
                panel.scaleX = 0.88f; panel.scaleY = 0.88f
                panel.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(180L)
                    .setInterpolator(DecelerateInterpolator(1.6f)).start()
            } catch (_: Throwable) {
                panel.alpha = 1f; panel.scaleX = 1f; panel.scaleY = 1f; panel.visibility = View.VISIBLE
            }
        }
    }

    private fun openQueueWindow() {
        if (!::queueRows.isInitialized || queueDialog?.isShowing == true) return
        val dialog = AlertDialog.Builder(this).create()
        val windowH = (resources.displayMetrics.heightPixels * 0.8f).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
            minimumWidth = floatingWindowWidth()
            minimumHeight = windowH
            background = floatingBackground()
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(text("PLAYBACK QUEUE", 12f, MUTED, true).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), 0, 0, 0) },
            LinearLayout.LayoutParams(0, dp(38), 1f))
        header.addView(action("CLEAR", false) {
            playbackQueue = emptyList()
            playbackOrder = if (currentIndex in tracks.indices) listOf(currentIndex) else emptyList()
            persistQueueState()
            renderQueueRows()
            Toast.makeText(this, "Queue cleared.", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(dp(82), dp(36)))
        panel.addView(header, LinearLayout.LayoutParams(-1, -2))
        (queueRows.parent as? ViewGroup)?.removeView(queueRows)
        renderQueueRows()
        val scroll = ScrollView(this).apply {
            clipToPadding = false
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = true
            addView(queueRows, ViewGroup.LayoutParams(-1, -2))
        }
        panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(10) })   // Hifi 2.73 classic 64: more room under CLEAR
        dialog.setView(panel)
        dialog.setOnDismissListener {
            (queueRows.parent as? ViewGroup)?.removeView(queueRows)
            if (queueDialog === dialog) queueDialog = null
        }
        queueDialog = dialog
        panel.visibility = View.INVISIBLE
        dialog.window?.setWindowAnimations(R.style.G6WindowAnim)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(floatingWindowWidth(), windowH)
        dialog.window?.setDimAmount(0.55f)
        popIn(panel, queueButton)
    }

    private fun showAlbumOptions(album: String, indices: List<Int>, anchor: View? = null, label: String = album, allIndices: List<Int>? = null,
                                 others: List<Triple<String, String, Track>> = emptyList(), onAddToQueue: (() -> Unit)? = null) {
        val dialog = AlertDialog.Builder(this).create()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(14))
            minimumWidth = floatingWindowWidth()
            background = floatingBackground()
        }
        panel.addView(text(label, 18f, WHITE, false).apply {   // Hifi 2.34: regular weight like every other name
            setPadding(dp(2), dp(2), dp(2), dp(14)); maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
        fun option(icon: Int, label: String, onClick: () -> Unit) {
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(14), 0, dp(10), 0)
                // simplified 42: the same rounded icon family as the player (filled rounded triangle like the play button; "+" = the "x" turned 45 degrees, same stroke)
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(if (UiMode.classic) (if (icon == R.drawable.ic_play_outline) icon else R.drawable.ic_plus) else if (icon == R.drawable.ic_play_outline) R.drawable.ic_play_s else R.drawable.ic_plus_24)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setColorFilter(WHITE); themed { setColorFilter(WHITE) }
                }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(10) })   // simplified 44: 22 -> 16dp (close to the old text glyph)
                addView(text(label, 14f, WHITE, true))
                background = RippleDrawable(rippleTint(0x30), shape(LINE, 14), null)   // 2.3: same colour as the unselected buttons in Setting
                isClickable = true; isFocusable = true
                setOnClickListener { dialog.dismiss(); onClick() }
            }
            panel.addView(item, LinearLayout.LayoutParams(-1, dp(50)).apply { bottomMargin = dp(8) })
        }
        // Hifi 2.41: "Play album" (the album the press is on); for a stack of several albums an extra "Play entire album"
        // plays every album of that artist in grid order.
        option(R.drawable.ic_play_outline, "Play album") {
            if (indices.isNotEmpty()) { playTrackAt(indices.first(), true, indices, true); showPlayerAnimated() }
        }
        if (allIndices != null && allIndices.isNotEmpty()) {
            option(R.drawable.ic_play_outline, "Play entire album") { playTrackAt(allIndices.first(), true, allIndices, true); showPlayerAnimated() }
        }
        option(R.drawable.ic_plus_24, "Add to queue") { if (onAddToQueue != null) onAddToQueue() else addAlbumToQueue(indices, album) }
        // Hifi 2.42: the artist's other albums as mini covers, 3 per row with the same left/right edges as the buttons; more
        // than 3 simply add rows (the window grows, it never scrolls). Tapping one opens that album directly, so Back goes
        // straight to the grid.
        if (others.isNotEmpty()) {
            // Hifi 2.43: fixed pixel sizes (not weights), so 1 or 2 albums keep the size of a 3-wide row instead of stretching;
            // a wider gap between the covers, the outer edges stay on the button edges.
            val gap = dp(14)
            val inner = floatingWindowWidth() - dp(40)
            val cellWidth = (inner - 2 * gap) / 3
            others.chunked(3).forEachIndexed { rowIndex, rowItems ->
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.TOP }
                for (slot in rowItems.indices) {
                    val item = rowItems[slot]
                    val lp = LinearLayout.LayoutParams(cellWidth, -2).apply { if (slot > 0) leftMargin = gap }
                    val (key, name, firstTrack) = item
                    val cell = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        isClickable = true; isFocusable = true
                        contentDescription = "Open album $name"
                        setOnClickListener {
                            dialog.dismiss()
                            albumBackStack.clear()
                            selectedAlbum = key
                            renderLibrary()
                            show("library")
                            scrollLibraryToTop()
                        }
                    }
                    val mini = object : ImageView(this) {
                        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(widthMeasureSpec, widthMeasureSpec)
                    }.apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = shape(ART, coverR(11))
                        roundCorners(coverR(11))   // Simplified Fusion 4: rounded again in BLUR / TINT
                    }
                    cell.addView(mini, LinearLayout.LayoutParams(cellWidth, cellWidth))
                    cell.addView(text(name, 10f, MUTED, false).apply {
                        setLines(1)
                        ellipsize = android.text.TextUtils.TruncateAt.END
                        gravity = Gravity.CENTER_HORIZONTAL
                        setPadding(dp(1), dp(4), dp(1), 0)
                    }, LinearLayout.LayoutParams(-1, -2))
                    row.addView(cell, lp)
                    loadArtworkInto(mini, firstTrack)
                }
                panel.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = if (rowIndex == 0) dp(6) else dp(8) })
            }
        }
        dialog.setView(panel)
        panel.visibility = View.INVISIBLE
        dialog.window?.setWindowAnimations(R.style.G6WindowAnim)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(floatingWindowWidth(), WindowManager.LayoutParams.WRAP_CONTENT)
        dialog.window?.setDimAmount(0.55f)
        popIn(panel, anchor)
    }

    private fun flatSection() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(0, dp(12), 0, dp(12)); setBackgroundColor(Color.TRANSPARENT)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) }
    }
    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(12), dp(16), dp(12)); setBackgroundColor(Color.TRANSPARENT)
        layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) }
    }
    /** Build 2.0: in Setting only the button areas keep the dark rounded rectangle; descriptions sit on the plain page. */
    private fun buttonArea(horizontal: Boolean = true) = LinearLayout(this).apply {
        orientation = if (horizontal) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        // Build 2.1: no dark rectangle behind the buttons either; the buttons sit directly on the page.
        setPadding(0, 0, 0, 0)
        setBackgroundColor(Color.TRANSPARENT)
    }
    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        // Text drawn in the page ink / muted ink follows the cover palette.
        if (color == WHITE) themed { setTextColor(WHITE) } else if (color == MUTED) themed { setTextColor(MUTED) }
        typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        setLineSpacing(dp(2).toFloat(), 1f)
    }
    private fun action(label: String, primary: Boolean, click: () -> Unit) = text(label, 11f, if (primary) BG else WHITE, true).apply {
        gravity = Gravity.CENTER
        themed {
            setTextColor(if (primary) BG else WHITE)
            background = RippleDrawable(rippleTint(0x30), shape(if (primary) withAlpha(accentColor, 0xCC) else LINE, 14), null)
        }
        isClickable = true; isFocusable = true; setOnClickListener { click() }
    }
    private fun backArrowDrawable(): android.graphics.drawable.Drawable {
        val d = dp(40)
        val bmp = Bitmap.createBitmap(d, d, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = dp(2).toFloat()
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val path = android.graphics.Path().apply {
            moveTo(d * 0.58f, d * 0.33f); lineTo(d * 0.42f, d * 0.50f); lineTo(d * 0.58f, d * 0.67f)   // Hifi 2.73 classic 25 / 2.80: smaller, about the size of the header title text
        }
        c.drawPath(path, paint)
        return android.graphics.drawable.BitmapDrawable(resources, bmp)
    }
    /** Simplified Fusion 4: cover corner radius (dp): the radii used before the covers went flat; CLASSIC stays flat. */
    private fun miniCoverR() = if (UiMode.tint) MINI_H_DP else coverR(10)

    private fun coverR(radiusDp: Int) = if (UiMode.classic) 0 else radiusDp

    private fun shape(color: Int, radius: Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }

    /** Build 2.4: clips a view (an album cover) to rounded corners, whatever its background is. */
    /** Hifi 2.68: covers are square in Classic only. */
    private fun View.roundCorners(radiusDp: Int) {
        clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: android.graphics.Outline) {
                outline.setRoundRect(0, 0, view.width, view.height, dp(radiusDp).toFloat())
            }
        }
    }
    private fun describe(d: AudioDeviceInfo) = deviceName(d) + " (" + deviceType(d.type) + ", type=" + d.type + ", id=" + d.id + ")"
    private fun deviceName(d: AudioDeviceInfo) = d.productName?.toString()?.takeIf { it.isNotBlank() } ?: "Audio device"
    private fun deviceType(type: Int) = when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "earpiece"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "speaker internal"
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> "wired headset"
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "wired headphones"
        AudioDeviceInfo.TYPE_USB_DEVICE -> "USB audio"
        AudioDeviceInfo.TYPE_USB_HEADSET -> "USB headset"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "Bluetooth SCO"
        else -> "other device"
    }
    private fun time(ms: Int): String {
        val s = ms.coerceAtLeast(0) / 1000
        return String.format(Locale.getDefault(), "%d:%02d", s / 60, s % 60)
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
    /** Hifi 2.73 classic 122: half a dp in pixels; used as padding on both sides so a plus / x icon becomes 1 dp smaller (the layout and the text beside it stay where they are). */
    private fun halfDp() = Math.round(resources.displayMetrics.density * 0.5f)

    /**
     * Hifi 1.35: ONE background for every floating window (Setting, long-press on an album) and for the mini player card: the page surface
     * mixed 12% toward the ink colour, solid, 24dp corners. It follows the theme because callers re-apply it through themed {}.
     */
    /**
     * Hifi 3.0 simplified 10: ONE rule for every floating window and the mini player: the page colour (veil = dominant cover colour) with [FLOAT_ACCENT] of the
     * accent colour mixed in, opaque. A soft step away from the background in both themes (was: Dark = darkened cover colour, Light = pastel / grey mix, which was
     * sometimes much stronger than the page and sometimes the same as it).
     */
    private fun floatingColor(): Int = if (UiMode.classic) (if (lightTheme) mixColors(Color.WHITE, Color.BLACK, 0.12f) or 0xFF000000.toInt() else BackdropBlur.windowDark()) else mixColors(veilSurface(), accentColor, FLOAT_ACCENT) or 0xFF000000.toInt()
    private fun floatingBackground() = shape(floatingColor(), 16)

    /** Hifi 1.23: floating windows (Setting, long-press on an album) are as wide as the mini player card: screen minus 16dp on each side. */
    private fun floatingWindowWidth() = resources.displayMetrics.widthPixels - dp(32)

    /** Hifi 1.5: header row above the page: title on the left; Album shows the gear. Hifi 2.0: the dark/light icons on Now Playing are removed. */
    private fun makeHeaderBar(statusInset: Int): FrameLayout {
        // The bar's own top padding is the status-bar inset; children are NOT offset again (that clipped them in 1.4).
        val bar = FrameLayout(this).apply { setPadding(0, statusInset, 0, 0); setBackgroundColor(Color.TRANSPARENT) }
        headerBar = bar; headerInset = statusInset
        headerTitle = pageHeader("Now Playing", 20).apply { textSize = 20f }
        // Hifi 2.4: scan progress (small text + thin bar) to the right of the title, as long as the space up to the settings icon.
        scanProgressText = text("", 10f, MUTED, false).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; visibility = View.GONE
        }
        scanProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = true; visibility = View.GONE
            progressTintList = ColorStateList.valueOf(accentColor)
            themed {
                progressTintList = ColorStateList.valueOf(accentColor)
                progressBackgroundTintList = ColorStateList.valueOf(withAlpha(accentColor, 0x40))
            }
        }
        val scanBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            addView(scanProgressText, LinearLayout.LayoutParams(-1, -2))
            addView(scanProgress, LinearLayout.LayoutParams(-1, dp(3)).apply { topMargin = dp(3) })
        }
        val titleRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        // Hifi 2.73 classic 25 / 2.80: back arrow of an opened album sits here, level with the "Album" title (only visible while an album is open)
        headerBack = ImageView(this).apply {
            setImageDrawable(backArrowDrawable())
            scaleType = ImageView.ScaleType.CENTER
            isClickable = true; isFocusable = true
            contentDescription = "Back to albums"
            visibility = View.GONE
            themed {
                imageTintList = ColorStateList.valueOf(WHITE)
                background = RippleDrawable(rippleTint(0x30), null, shape(Color.WHITE, 15))
            }
            setOnClickListener { goBackFromAlbum() }
        }
        titleRow.addView(headerBack, LinearLayout.LayoutParams(dp(34), dp(HEADER_H_DP)).apply { leftMargin = dp(8) })
        titleRow.addView(headerTitle, LinearLayout.LayoutParams(-2, dp(HEADER_H_DP)))
        titleRow.addView(scanBox, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(12) })
        bar.addView(titleRow, FrameLayout.LayoutParams(-1, dp(HEADER_H_DP), Gravity.START or Gravity.TOP).apply { rightMargin = dp(HEADER_H_DP) + dp(8) })
        val gear = ImageView(this).apply {
            setImageResource(UiIcons.pick(R.drawable.ic_gear))   // Hifi 2.19: his own gear icon (alpha mask, tinted)
            contentDescription = "Settings"
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(dp(12), dp(12), dp(12), dp(12))   // Hifi 2.20: a little smaller (was 10dp)
            themed {
                imageTintList = ColorStateList.valueOf(ICON_SOFT)
                background = RippleDrawable(rippleTint(0x30), null, shape(Color.WHITE, 15))
            }
            isClickable = true; isFocusable = true
            setOnClickListener { openSettingsWindow() }
            visibility = View.GONE
        }
        headerGear = gear
        bar.addView(gear, FrameLayout.LayoutParams(dp(HEADER_H_DP), dp(HEADER_H_DP), Gravity.END or Gravity.TOP).apply { rightMargin = dp(8) })
        return bar
    }

    /** Hifi 1.4: floating settings window (Album page only: folder scan, columns, audio path log). Hifi 2.0: the Now Playing theme icons are gone. */
    /**
     * Hifi 1.41: LOG AUDIO PATH: the last 50 tracks (newest first), ONE line each: the track name on the left, cut with "..." where the result
     * starts, and the result on the right (MD5 MATCH, MD5 DIFFERENT, NOT PLAYED ...). Normal lines use the regular text colour; DIFFERENT / not
     * comparable are orange, refused files and errors are red. (The time and the details are still saved with every entry.)
     */
    private fun audioPathLogView(): View {
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val entries = AudioPathLog.snapshot()
        if (entries.isEmpty()) {
            list.addView(text("No tracks logged yet. Play a FLAC, ALAC or WAV track.", 12f, MUTED, false))
        }
        for (e in entries) {
            val warn = when (e.kind) { AudioPathLog.KIND_ERROR -> 0xFFFF5252.toInt(); AudioPathLog.KIND_UNMATCH -> 0xFFFFA040.toInt(); else -> 0 }
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(6), 0, dp(6)) }
            val name = text(e.name, 12f, WHITE, false).apply {
                maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
                if (warn != 0) setTextColor(warn)
            }
            val result = text(e.head, 12f, WHITE, true).apply {
                maxLines = 1; gravity = Gravity.END; setPadding(dp(10), 0, 0, 0)
                if (warn != 0) setTextColor(warn)
            }
            row.addView(name, LinearLayout.LayoutParams(0, -2, 1f))
            row.addView(result, LinearLayout.LayoutParams(-2, -2))
            list.addView(row, LinearLayout.LayoutParams(-1, -2))
            // Hifi 2.45: tap a line to read its details (the reason / decoder / format) under it, tap again to hide them
            if (e.detail.isNotBlank()) {
                val more = text(e.detail, 11f, MUTED, false).apply { visibility = View.GONE; setPadding(0, 0, 0, dp(6)) }
                list.addView(more, LinearLayout.LayoutParams(-1, -2))
                row.isClickable = true
                row.rowRipple()
                row.setOnClickListener { more.visibility = if (more.visibility == View.GONE) View.VISIBLE else View.GONE }
            }
        }
        return ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            addView(list, ViewGroup.LayoutParams(-1, -2))
        }
    }

    /** Hifi 2.73 classic 60: the window of the (hidden) gear shows only the audio path log, same size and position as the queue window (80% height, centred). */
    private fun openSettingsWindow(anchor: View? = null) {
        val dialog = AlertDialog.Builder(this).create()
        val windowH = (resources.displayMetrics.heightPixels * 0.8f).toInt()
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(10), dp(16), dp(8))
            minimumWidth = floatingWindowWidth()
            minimumHeight = windowH
            background = floatingBackground()
        }
        // Fusion: the three looks; a change restarts the app (playback stays paused at the same spot)
        panel.addView(text("MODE", 12f, MUTED, true).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), 0, 0, 0) },
            LinearLayout.LayoutParams(-1, dp(38)))
        // Simplified Fusion 22: four looks in two rows: BLUR | TINT, then WHITE (Classic) | BLACK (Classic dark)
        val modes = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listOf(listOf("BLUR" to UiMode.BLUR, "TINT" to UiMode.TINT), listOf("WHITE" to UiMode.CLASSIC, "BLACK" to UiMode.BLACK)).forEachIndexed { rowNo, pair ->
            val line = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { col, (label, n) ->
                if (col > 0) line.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
                line.addView(action(label, UiMode.mode == n) {
                    if (UiMode.mode != n) {
                        getPreferences(MODE_PRIVATE).edit().putInt(UiMode.KEY, n).commit()
                        UiMode.mode = n
                        dialog.dismiss()
                        restartApp()
                    }
                }, LinearLayout.LayoutParams(0, dp(40), 1f))
            }
            modes.addView(line, LinearLayout.LayoutParams(-1, -2).apply { if (rowNo > 0) topMargin = dp(8) })
        }
        panel.addView(modes, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        panel.addView(text("LOG AUDIO PATH", 12f, MUTED, true).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), 0, 0, 0) },
            LinearLayout.LayoutParams(-1, dp(38)))
        panel.addView(audioPathLogView(), LinearLayout.LayoutParams(-1, 0, 1f))
        dialog.setView(panel)
        panel.visibility = View.INVISIBLE
        dialog.window?.setWindowAnimations(R.style.G6WindowAnim)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(floatingWindowWidth(), windowH)
        dialog.window?.setDimAmount(0.55f)
        popIn(panel, anchor)
    }

    /** simplified 201: full restart: save the track, position and queue, release the player, then start a new process (it comes back paused). */
    private fun restartApp() {
        try { player?.pause() } catch (_: Exception) { }
        persistPlaybackState(force = true)
        persistQueueState()
        handler.removeCallbacks(ticker)
        try { queueStateExecutor.shutdown(); queueStateExecutor.awaitTermination(1, java.util.concurrent.TimeUnit.SECONDS) } catch (_: Exception) { }
        getPreferences(MODE_PRIVATE).edit().commit()
        getSharedPreferences("g6_widgets", MODE_PRIVATE).edit().remove("widget_render_version").commit()   // the widgets are drawn anew in the new look
        playerListener?.let { l -> try { player?.removeListener(l) } catch (_: Exception) { } }
        playerListener = null
        player = null
        currentIndex = -1   // nothing may be saved again from here on (the player is gone, its position would read 0)
        PlaybackKeepAliveService.setPlaybackStoppedCallback { }   // the normal "closed" path would close the window instead of restarting it
        try { startService(Intent(this, PlaybackKeepAliveService::class.java).setAction(PlaybackKeepAliveService.ACTION_EXIT)) } catch (_: Exception) { }
        try { G6Widgets.renderAll(this) } catch (_: Exception) { }
        val app = applicationContext
        handler.postDelayed({
            app.startActivity(Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
            Runtime.getRuntime().exit(0)
        }, 800L)
    }

    /** Album -> Now Playing (tapping the mini player, Back, play actions): a quick fade (Hifi 2.15; the sideways slide and the swipe gesture are gone). */
    private fun showPlayerAnimated() = slidePageTo(false)

    /**
     * Hifi 2.15: page change = fade out (100 ms) -> switch -> fade in (160 ms). The only motion kept is the mini player of the Album page: it
     * rises from the bottom with a soft overshoot when the Album opens and sinks when Now Playing comes back.
     */
    private fun slidePageTo(toLibrary: Boolean) = slideToPage(if (toLibrary) "library" else "player")

    /** Hifi 2.73 classic 90: every tab change (Albums / Setting included) fades the same way, not only Now Playing <-> Albums. */
    private fun slideToPage(target: String, slideUp: Boolean = false, slideX: Int = 0) {
        if (target == "library" && selectedAlbum == null) { slideToPage("player", slideUp, slideX); return }
        if (target == "library" && currentPage == "player") { openAlbumPopup(); return }
        if (target == "player" && currentPage == "library") { closeAlbumPopup(); return }
        if (target == "library" && currentPage == "library") { show("library"); scrollLibraryToTop(); return }   // another album in the open window: the content is swapped, back at the top
        val v = pageContentView
        val token = ++pageAnimToken
        v?.animate()?.cancel()
        playerCoverView?.animate()?.cancel()
        v?.let { it.translationX = 0f; it.alpha = 1f; it.translationY = 0f }
        playerCoverView?.alpha = 1f
        val npViews = listOfNotNull<View>(albumStrip, queueMiniHost)   // simplified 95: box + queue fade with the page change
        npViews.forEach { it.animate().cancel(); it.alpha = 1f }
        if (v == null || currentPage == target) { show(target); return }
        if (currentPage == "player") npViews.forEach { it.animate().alpha(0f).setDuration(70L).start() }   // simplified 55: only the mini player moves with the page change, the queue below it never does
        // Hifi 2.73 classic 107 (UAPP style): a short simple fade out and a soft fade in, everything the cover touches (page, cover backdrop, mini player) on the same clock and as one layer
        playerCoverView?.animate()?.alpha(0f)?.setDuration(70L)?.setInterpolator(android.view.animation.LinearInterpolator())?.start()   // Hifi 2.73 classic 109: no withLayer (the layer build ate the first frames, so the fade looked like a jump); 110 ms linear, clearly visible
        v.animate().alpha(0f).setDuration(70L).setInterpolator(android.view.animation.LinearInterpolator()).withEndAction {
            if (token != pageAnimToken) return@withEndAction
            show(target)
            v.alpha = 0f
            if (slideUp) { v.translationY = dp(28).toFloat(); v.animate().translationY(0f).setDuration(160L).setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start() }   // Hifi 2.73 classic 114: Now Playing slides up 28 dp while it fades in (only after touching the mini player)
            if (slideX != 0) { v.translationX = slideX * dp(28).toFloat(); v.animate().translationX(0f).setDuration(160L).setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start() }   // Hifi 2.73 classic 117
            val easeIn = android.view.animation.DecelerateInterpolator(1.4f)
            playerCoverView?.let { it.alpha = 0f; it.animate().alpha(1f).setDuration(160L).setInterpolator(easeIn).start() }
            v.animate().alpha(1f).setDuration(160L).setInterpolator(easeIn).start()
            if (target == "player") npViews.forEach { it.alpha = 0f; it.animate().alpha(1f).setDuration(160L).setInterpolator(easeIn).start() }
        }.start()
    }

    /** The Album mini player comes up from the bottom edge with a soft overshoot (as in 1.17). */
    /** Hifi 2.37: Back inside the Album tab goes one step back: the album opened before this one, or the grid at its old scroll. */
    /** Hifi 2.73 classic 25 / 2.80: the back arrow lives in the fixed header bar while an album is open; the "Album" title then sits right after it. */
    /** Hifi 2.73 classic 60: the Album page has no header (the covers start right under the status bar); the bar only opens while the folder scan shows its progress. */
    private fun updateHeaderHeight() {
        val bar = headerBar ?: return
        val scanning = ::scanProgress.isInitialized && scanProgress.visibility == View.VISIBLE
        val h = headerInset + dp(HEADER_H_DP)   // simplified 98: the same header on Now Playing and behind the album window
        val lp = bar.layoutParams ?: return
        if (lp.height != h) { lp.height = h; bar.layoutParams = lp }
    }
    private fun updateHeaderBack() {
        val open = false   // Hifi 2.73 classic 34 / 2.89: no album page, no back arrow
        headerBack?.visibility = if (open) View.VISIBLE else View.GONE
        if (::headerTitle.isInitialized) headerTitle.setPadding(dp(if (open) 0 else 20), 0, dp(8), 0)
    }

    /**
     * Hifi 2.73 classic 90: grid <-> album page uses the same quick fade as the page changes (fade out 100 ms -> switch -> fade in 160 ms).
     * [animate] = false switches at once (Play album: the page is already behind Now Playing).
     */
    private fun swapAlbumView(animate: Boolean, switch: () -> Unit) {
        val v = albumRows
        v.animate().cancel()
        v.scaleX = 1f; v.scaleY = 1f; v.translationX = 0f; v.translationY = 0f
        val token = ++albumSwapToken
        if (!animate || currentPage != "library" || !v.isShown) { v.alpha = 1f; switch(); return }
        // Hifi 2.73 classic 113: same timing as the page changes (out 70 ms, in 160 ms decelerate). Opening an album: the new page slides in 28 dp from the right while it fades in;
        // closing: the album page fades out and shrinks slightly towards the centre (0.96). No band fade, no cover special case.
        val wasOpen = selectedAlbum != null
        // Hifi 2.73 classic 115: closing an album = the floating window exit (140 ms, accelerating, shrink to 0.92 + fade); opening keeps 70 ms
        val out = if (wasOpen) v.animate().alpha(0f).translationY(dp(56).toFloat()).setDuration(140L).setInterpolator(android.view.animation.AccelerateInterpolator())   // Hifi 2.73 classic 118: closing an album = slides down 56 dp while fading out, 140 ms again (no shrink)
                  else v.animate().alpha(0f).setDuration(70L).setInterpolator(android.view.animation.LinearInterpolator())
        out.withEndAction {
            if (token != albumSwapToken) { v.alpha = 1f; v.scaleX = 1f; v.scaleY = 1f; v.translationY = 0f; return@withEndAction }
            switch()
            val opened = !wasOpen && selectedAlbum != null
            v.alpha = 0f
            v.translationX = 0f; v.translationY = 0f
            if (opened) {   // Hifi 2.73 classic 116: opening = the reverse of closing: grows from 0.92 to full size while fading in, slowing down at the end (180 ms, as the floating windows open)
                v.scaleX = 1f; v.scaleY = 1f   // Hifi 2.73 classic 121: a soft plain fade, no zoom any more
                v.animate().alpha(1f).setDuration(180L).setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
            } else {
                v.scaleX = 1f; v.scaleY = 1f
                v.animate().alpha(1f).setDuration(160L).setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
            }
        }.start()
    }

    private fun goBackFromAlbum(animate: Boolean = true) {
        swapAlbumView(animate) {
            if (albumBackStack.isNotEmpty()) {
                selectedAlbum = albumBackStack.removeAt(albumBackStack.size - 1)
                renderLibrary()
                scrollLibraryToTop()
            } else {
                selectedAlbum = null
                renderLibrary()
                restoreListScroll()
            }
        }
    }

    override fun onBackPressed() {
        if (currentPage == "library" && selectedAlbum != null) {
            if (albumBackStack.isEmpty()) {   // simplified 93: albums are only opened from the Now Playing box (no Album tab): Back returns straight to Now Playing
                slideToPage("player", slideX = -1)
                return
            }
            goBackFromAlbum()   // albums opened from inside an album (other albums of the artist): Back goes to the previous album first
            return
        }
        if (currentPage != "player") {
            slideToPage("player", slideX = -1)   // Hifi 2.73 classic 117: album -> Now Playing by Back slides right (Now Playing comes in from the left)
            return
        }
        // Build 2.8: Back on the Now Playing page only sends the app to the background (like Home).
        // It used to run the "close" action, which stopped the music and removed the task. The real
        // close stays on the "Close player" button of the notification.
        try { moveTaskToBack(true) } catch (_: Exception) { }
    }

    /**
     * Hifi 1.38: the Album list sits in this layout. Its content is clipped at the top edge (the spacer under the header) and fades softly toward
     * the page backdrop behind the mini player, as in 1.20: full strength [fadeFull] px above the bottom edge, gone at [fadeGone] px. Only that
     * band goes through an offscreen layer.
     */
    private inner class EdgeCutLayout(context: Context) : FrameLayout(context) {
        private var fadeOn = false
        private var fadeFull = 0
        private var fadeGone = 0
        /** simplified 31: the fade band can be held still on the screen while the view itself is moved down by [fadeShift] px (the sliding queue page). */
        var fadeShift = 0
        private val maskPaint = android.graphics.Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
        }

        /** simplified 123: soft bottom edge drawn with ONE layer over the whole view (no seam): the last [softBand] px fade out towards the bottom edge. */
        private var softBand = 0
        fun configureSoft(band: Int) { if (softBand != band) { softBand = band; invalidate() } }

        private var cutOn = false
        private var cutPx = 0
        private val holePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT); color = 0xFF000000.toInt()
        }
        private val cutPath = android.graphics.Path()
        private val cutHole = android.graphics.Path()

        fun configureFade(enabled: Boolean, full: Int, gone: Int) {
            val g = gone.coerceAtMost(full - dp(8))
            if (fadeOn == enabled && fadeFull == full && fadeGone == g && !cutOn) return
            cutOn = false
            fadeOn = enabled; fadeFull = full; fadeGone = g
            invalidate()
        }

        /** simplified 49: everything below [fromBottom] px above the bottom edge is cut away at once (no fade). */
        fun configureCut(enabled: Boolean, fromBottom: Int) {
            if (cutOn == enabled && cutPx == fromBottom && !fadeOn) return
            fadeOn = false
            cutOn = enabled; cutPx = fromBottom
            invalidate()
        }

        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            if (cutOn) {
                // simplified 81: the cut goes INWARD: the list is cut by the shape of the mini player outline grown by its 6dp gap (rounded rectangle, 10dp from the sides, radius 16+6dp),
                // so the cut edge follows the outline's top corners (concentric) instead of bulging outward (80)
                // simplified 90: the cut lies ON the outline itself (the middle of its 1.5dp line: gap = -0.75dp), not 6dp outside it; the outline top is 6dp under the top of the card
                val gap = -0.75f * resources.displayMetrics.density; val side = dp(16).toFloat() - gap; val r = dp(16).toFloat() + gap
                val top = (h - cutPx + dp(6).toFloat() - gap).coerceAtLeast(0f)
                // simplified 92: NOT a clip path any more (clipPath with a path difference left a band where the text of one row was not drawn, on this phone); the list is drawn into a layer and the
                // rounded hole is erased from it (DST_OUT), which also gives a smooth (anti-aliased) edge
                cutHole.reset()
                cutHole.addRoundRect(android.graphics.RectF(side, top, w - side, h + r), r, r, android.graphics.Path.Direction.CW)
                val layer = canvas.saveLayer(0f, 0f, w, h, null)
                super.dispatchDraw(canvas)
                canvas.drawPath(cutHole, holePaint)
                canvas.restoreToCount(layer)
                return
            }
            if (softBand > 0 && !fadeOn) {
                val layer = canvas.saveLayer(0f, 0f, w, h, null)
                super.dispatchDraw(canvas)
                val top = (h - softBand).coerceAtLeast(0f)
                maskPaint.shader = android.graphics.LinearGradient(0f, top, 0f, h,
                    intArrayOf(0x00000000, 0x80000000.toInt(), -0x1000000), floatArrayOf(0f, 0.4f, 1f), android.graphics.Shader.TileMode.CLAMP)
                canvas.drawRect(0f, top, w, h, maskPaint)
                canvas.restoreToCount(layer)
                return
            }
            val bandTop = h - fadeFull - fadeShift
            if (!fadeOn || bandTop <= 0f || bandTop >= h) { super.dispatchDraw(canvas); return }
            val bandEnd = h - fadeGone - fadeShift
            canvas.save()
            canvas.clipRect(0f, 0f, w, bandTop)
            super.dispatchDraw(canvas)
            canvas.restore()
            val save = canvas.saveLayer(0f, bandTop, w, h, null)
            canvas.clipRect(0f, bandTop, w, h)
            super.dispatchDraw(canvas)
            maskPaint.shader = android.graphics.LinearGradient(
                0f, bandTop, 0f, bandEnd,
                intArrayOf(0x00000000, 0x80000000.toInt(), -0x1000000), floatArrayOf(0f, 0.4f, 1f),
                android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, bandTop, w, h, maskPaint)
            canvas.restoreToCount(save)
        }
    }

    /** Now Playing panel: keeps the parent scroller from stealing its touches (same behaviour as before, without the unused swipe callbacks). */
    private inner class TouchFrameLayout(context: Context) : FrameLayout(context) {
        init { isClickable = true }

        // Hifi 3.0 simplified 25: a touch on an empty spot of Now Playing presses this (clickable) panel; Android then passes the pressed state to every non-clickable child, which made the
        // progress bar flash a grey circle at its left end. The panel no longer hands its pressed state down (the buttons keep their own).
        override fun dispatchSetPressed(pressed: Boolean) { }

        override fun dispatchTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) parent?.requestDisallowInterceptTouchEvent(true)
            val handled = super.dispatchTouchEvent(event)
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
            return handled
        }
    }

    // simplified 84: the page swipes (left / right) are gone: the box, the mini player and Back handle the page changes by touch

    override fun onStop() {
        persistPlaybackState(force = true)
        PlaybackKeepAliveService.setUiVisible(false)
        super.onStop()
    }

    override fun onDestroy() {
        persistPlaybackState(force = true)
        handler.removeCallbacks(ticker)

        // Removing the task can destroy the Activity while the foreground playback session
        // must continue. Keep the live owner, MediaSession and
        // player intact until explicit Close or a task removal while playback is inactive.
        playerListener?.let { listener -> player?.let { p -> try { p.removeListener(listener) } catch (_: Exception) { } } }
        playerListener = null
        val keepPlaybackAlive = player?.let { it.isPlaying || it.playWhenReady } == true
        if (keepPlaybackAlive) {
            try { audioManager.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) { }
            handler.removeCallbacks(wiredDisconnectCheck)
                if (activeInstance === this) activeInstance = null
            mediaSession = null
            recordDiagnostic("ACTIVITY_DESTROYED playback=retained serviceOwnsPlayer=true mediaSession=service-owned")
            super.onDestroy()
            return
        }

        try { audioManager.unregisterAudioDeviceCallback(deviceCallback) } catch (_: Exception) { }
        handler.removeCallbacks(wiredDisconnectCheck)
        notificationWidgetExecutor.shutdown()
        // PlaybackKeepAliveService owns the ExoPlayer; Activity teardown never releases it.
        // The service, not this Activity, owns the MediaSession and foreground notification.
        mediaSession = null
        if (activeInstance === this) activeInstance = null
        player = null
        super.onDestroy()
    }
    companion object {
        private const val CHANNEL_ID = "g6_hifi_playback"
        private const val NOTIFICATION_ID = 6106
        private const val KEY_LAST_TRACK_URI = "last_playback_track_uri"
        private const val KEY_LAST_POSITION_MS = "last_playback_position_ms"
        private var activeInstance: MainActivity? = null

        /**
         * Returns true when a Recent Apps dismissal must not tear down an active playback
         * session. A paused/inactive session may be closed with the task.
         */
        @JvmStatic fun handleRecentTaskRemoval(): Boolean {
            val activity = activeInstance ?: return false
            val active = try {
                activity.player?.let { it.isPlaying || it.playWhenReady } == true
            } catch (_: Exception) { false }
            if (active) {
                activity.recordDiagnostic("RECENTS_TASK_REMOVED playback=kept-alive foreground-service=retained")
                return true
            }
            activity.recordDiagnostic("RECENTS_TASK_REMOVED playback=inactive action=close-session")
            activity.stopAndDismissPlayback()
            return false
        }

        @JvmStatic fun notificationAction(action: String) {
            // Compatibility entry point for widget/legacy callers; dispatch directly to service.
            PlaybackKeepAliveService.dispatchAction(activeInstance?.applicationContext, action)
        }

        @JvmStatic fun onServicePlaybackStopped() {
            val activity = activeInstance ?: return
            activity.runOnUiThread {
                if (!activity.isFinishing && !activity.isDestroyed) {
                    activity.resetPlaybackUiAfterServiceStop()
                    try { activity.finishAndRemoveTask() } catch (_: Exception) { activity.finish() }
                }
            }
        }
        private const val REQUEST_FOLDER = 1002
        /** Bump when the scan changes what it stores, so an older saved library is scanned again once. */
        private const val LIBRARY_CACHE_VERSION = 148
        /** Hifi 1.44: longest side of the Now Playing cover (1200 before). */
        private const val NOW_PLAYING_COVER_PX = 1440
        private const val DEFAULT_ACCENT = 0xFF6662C6.toInt()
        // Build 2.3: cover as wide as the progress bar; side padding of the bar, space under the controls, smallest gap around the cover.
        private const val SEEK_SIDE_PAD_DP = 22   // Hifi 1.50: 30 -> 20dp: title block and progress bar use the same side gap as the header and the Album content
        private const val DOCK_SIDE_PAD_DP = 30   // transport buttons and info lines keep their old 30dp so they do not move
        private const val HEADER_H_DP = 42
        private const val CLASSIC_BAND_FRACTION = 0.64f   // Hifi 2.73 classic 13: grey cover band height as a share of the page height (reaches the progress bar)
        private const val COVER_RAISE_DP_OLD = 18   // classic 8 lift
        private const val COVER_RAISE_STEP_DP = 12   // Hifi 2.73 classic 9: 12dp more lift on top of classic 8
        private const val META_RAISE_DP = 16   // Hifi 2.73 classic 5: title block 13dp lower (was 16)   // Hifi 1.50: how much higher title / artist / album / logo sit above the progress bar
        private const val GROUP_RISE_DP = 22   // simplified 104: the controls (28 -> 14dp under the counters) and the queue group (list + handler + arrow) rise by this much; the title group stays
        private const val STACK_BOTTOM_PAD_DP = 0   // simplified 35: 4 -> 0 = the whole Now Playing column (title, Hi-Res, dots, progress, controls, queue) 4dp lower; the cover stays
        /** Build 2.7: gap between the Now Playing blocks, space above the title, and the grey of the progress track. */
        private const val DOCK_GAP_DP = 14
        private const val DOCK_TOP_PAD_DP = 14
        private const val FLOAT_ACCENT = 0.14f   // simplified 10: share of the accent colour in the window / mini player colour; raise for a stronger step, lower for softer
        private const val DARK_PROGRESS_TRACK = 0x2EFFFFFF   // Hifi 2.5: unplayed progress = white at 18% (only the progress bar; other surfaces unchanged)
        /** Build 3.01: unplayed progress track for the Light theme only. */
        private const val LIGHT_PROGRESS_TRACK_GREY = 0x2E000000   // Hifi 2.6: mirror of the Dark track (white 18%): black 18%
        /** Hifi 1.43: progress track thickness (2dp before; 4dp = bolder). */
        private const val PROGRESS_THICKNESS_DP = 4
        /** Build 2.10: grey of the "+" / "x" buttons in the lists. Build 2.11: the gap above the progress times and the transport hit areas are back to the Build 2.8 values. */
        private const val PROGRESS_TOP_GAP_DP = DOCK_GAP_DP
        private const val TRANSPORT_SIDE_DP = 56   // Hifi 1.52: 52 -> 56 (icon 32 -> 36dp)
        private const val PLAY_BOX_DP = 57   // simplified 148: the play box = the size of the mini bar cover
        private const val TRANSPORT_PLAY_DP = 66   // Hifi 1.52: 60 -> 66 (icon 38 -> 44dp)
        /** Build 2.13: padding around the play/pause icon inside its 60dp area -> icon 38dp (2.12: 9dp -> 42dp; 2.11: 0 -> 60dp). */
        private const val PLAY_ICON_PAD_DP = 11
        /** Build 2.13: padding around the previous/next icons inside their 52dp area -> icon 32dp (2.12 and 2.11: 0 -> 52dp). */
        private const val SIDE_ICON_PAD_DP = 10
        /** Build 2.12: how far the touch glow reaches beyond the button edge (the transport row has 6dp spare above and below). */
        /** Build 2.15: glow size factor (1.0 = size of 2.14). */
        /** Build 2.3: size of the cover on the opened-album page (share of the screen width). */
        private const val THUMB_PX = 512
        private const val PREWARM_ALBUMS = 48
        /** Classic theme page colour (the original black). */
        private val DARK_SURFACE get() = 0xFF000000.toInt()   // Hifi 2.73 classic 14: Classic Dark base with the thin tint of the cover
        /** Hifi 2.58: Classic UI = no blur anywhere (plain theme surface behind the pages, flat Blur widgets). Adaptive (default) = blurred cover backdrop. */
        @Volatile private var classicUi = false
        private val LIGHT_SURFACE get() = if (UiMode.classic) 0xFFFFFFFF.toInt() else 0xFFF8F8FC.toInt()   // Hifi 2.73 classic 14: Light base with the thin tint of the cover
        private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "aiff", "aif", "ape", "dsf", "dff", "wma", "3gp", "amr")
    }
}