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
    private val progressEnd: Int? get() = null   // Hifi 3.0 blur 3: Blur has no gradient on the progress
    private val accentColor get() = if (lightTheme) albumAccentLight else albumAccent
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
    private val hasAlbumTint get() = if (lightTheme) albumTint != AlbumAccent.DEFAULT_LIGHT_TINT else albumDark != AlbumAccent.DEFAULT_DARK
    private val CARD get() = if (lightTheme) (if (hasAlbumTint) withAlpha(albumTint, 0xCC) else 0xCCFFFFFF.toInt()) else if (hasAlbumTint) withAlpha(mixColors(albumDark, Color.BLACK, 0.35f), 0xCC) else 0xCC101014.toInt()
    private val ART get() = if (lightTheme) (if (hasAlbumTint) mixColors(albumTint, Color.BLACK, 0.06f) or 0xFF000000.toInt() else 0xFFE9E9F0.toInt()) else if (hasAlbumTint) mixColors(albumDark, Color.BLACK, 0.20f) or 0xFF000000.toInt() else 0xFF181820.toInt()
    private val LINE get() = if (lightTheme) (if (hasAlbumTint) 0x1F000000 else 0xCCE1E1EC.toInt()) else if (hasAlbumTint) withAlpha(mixColors(albumDark, Color.WHITE, 0.10f), 0xCC) else 0xCC292932.toInt()
    /**
     * Veil over the blurred cover. Hifi 2.22: neutral in both themes (black 70% in Dark, white in Light; Light adds [BackdropBlur.lightVeilAlpha] over a black cover),
     * never the accent colour: the cover colour shows only in the blur itself, the accent only in surfaces, buttons and progress.
     */
    private fun backdropVeil(): Int = if (lightTheme) 0xD0FFFFFF.toInt() else 0xD0000000.toInt()
    private val WHITE get() = if (lightTheme) 0xFF171720.toInt() else playerInk
    // Hifi 1.22: Light grey text 0xFF686875 -> 0xFF484855 (darker). Dark is unchanged (0xFFA4A4B2).
    // Hifi 3.0 simplified 9: secondary text and icons are no longer fixed greys (they were made for a neutral surface and turned unreadable on a coloured veil).
    // They are the main ink (white / near-black) mixed into the veil colour: text 75%, icons 65%, pushed towards the full ink until the WCAG contrast against
    // the veil colour reaches 4.5 (text) / 3.0 (icons).
    private val ICON_SOFT get() = readableInk(0.65f, 3.0)
    private val MUTED get() = readableInk(0.75f, 4.5)
    /** Hifi 3.0 simplified 10: the "+" / "x" buttons in the lists have no background, so they are treated exactly like the icons (was a fixed grey 8E8E98). */
    private val ACTION_GREY get() = ICON_SOFT
    private var veilCacheFor: android.graphics.Bitmap? = null
    private var veilCache = 0
    /** The colour behind the text = the dominant cover colour (the veil, 75% over the blur); white / black when there is no cover. */
    private fun veilSurface(): Int {
        val b = darkBackdropBitmap
        if (b !== veilCacheFor) { veilCacheFor = b; veilCache = BackdropBlur.dominantColor(b) ?: 0 }
        return if (veilCache == 0) (if (lightTheme) Color.WHITE else Color.BLACK) else veilCache
    }
    private fun readableInk(frac: Float, minContrast: Double): Int {
        val bg = veilSurface()
        val ink = if (lightTheme) 0xFF171720.toInt() else Color.WHITE
        var f = frac
        var c = mixColors(bg, ink, f)
        while (BackdropBlur.contrast(c, bg) < minContrast && f < 1f) { f = minOf(1f, f + 0.05f); c = mixColors(bg, ink, f) }
        return c or 0xFF000000.toInt()
    }
    /** A fixed signal colour (verdict green / orange) moved towards black (Light) or white (Dark) until it reads on the veil (up to contrast [minContrast]). */
    private fun readableSignal(base: Int, minContrast: Double): Int {
        val bg = veilSurface()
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
    private lateinit var queueFullRows: LinearLayout
    private var queueFullOverlay: FrameLayout? = null
    private var queueFullHost: EdgeCutLayout? = null
    private var queueFullScroll: QueueFullScrollView? = null
    private var queueProgress = 0f
    private var queueOrigin = 0   // 0 = opened from Now Playing, 1 = pulled up from the mini player of the Album tab
    private var queueSheetBg: SheetBackdropView? = null
    private var queueStageRef: View? = null
    private var queueContentStageRef: View? = null
    private var queueAnimator: android.animation.ValueAnimator? = null
    private lateinit var queueMiniArt: ImageView
    private lateinit var queueMiniTitle: TextView
    private lateinit var queueMiniArtist: TextView
    private lateinit var queueMiniProgress: ProgressBar
    private lateinit var queueMiniPlayView: ImageView
    private var currentPage = "player"
    private lateinit var titleView: TextView
    private lateinit var artistView: TextView
    private lateinit var albumView: TextView
    private lateinit var playView: ImageView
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
    private var queueMiniAlbumIcon: ImageView? = null
    private var queueMiniCard: View? = null         // simplified 55: the mini player on the Albums tab (above the queue; no background; handler for the slide up; a tap goes back to Now Playing)
    private val ALBUM_STRIP_GAP_DP = 9   // simplified 82
    private val MINI_H_DP = 81                  // simplified 88: 80 -> 66 (outline 68 -> 54dp, about 20% lower): art 42 + 12 + 12 (6dp gap + 6dp padding above and below the outline card); simplified 80: art 52 + 14 + 14
    private var lastQueueCurrent = -1
    private val FULL_LIST_DROP_DP = 15   // simplified 57: on the full page the list sits 10dp lower (air under the Clear button); at p = 0 it coincides with the small queue
    private var openingPhase = false
    private var openBase = 0
    private var openDelta = 0
    private var albumBackBtn: View? = null          // simplified 52: the album tab's button back to Now Playing (floats above the queue, NOT part of it)
    private var fullClearBtn: View? = null          // simplified 52: Clear exists only on the full queue page
    private val queueArrowIcons = ArrayList<ImageView>()
    private val queueAlbumIcons = ArrayList<TextView>()   // simplified 62: the album icons of the queue handler rows (retinted with the palette)
    private val queuePills = ArrayList<View>()      // simplified 52: the pill handles of the queue headers
    /** simplified 48: height of the Album tab's queue host = the Now Playing queue section from its top to the screen bottom (the section itself reaches 4dp below, like on Now Playing). */
    /** simplified 58: from the old section top to the top of the LIST (pad 10 + handle row 11 + gap 10): the universal queue is only the list now; handlers belong to the pages. */
    private val LIST_TOP_DP = 26   // simplified 85: 31 -> 26: the list rises 5dp towards the handler (the full page keeps its look: see FULL_LIST_DROP_DP and its list margin)
    /** simplified 95: the mini bar (box / mini player) sits at the bottom, above the navigation bar, in front of everything. Its outline top (from the screen bottom), and the real queue host: ONE next-song row above the bar, the rest runs behind it and fades. */
    private val QUEUE_ABOVE_BAR_DP = 46 + GROUP_RISE_DP
    private fun barOutlineTopPx() = bottomInsetPx + dp(MINI_H_DP) - dp(6)
    private fun queueHostHeight() = barOutlineTopPx() + dp(QUEUE_ABOVE_BAR_DP)
    private fun albumQueueHostHeight() = realQueueBase() + dp(6) + bottomInsetPx - dp(LIST_TOP_DP)
    /** simplified 50: the content of the queue (header + list) sits QUEUE_DROP_DP lower inside the section, the cut above it stays; the controls came down by the same amount, so the placeholder in the dock is that much shorter. */
    private val QUEUE_DROP_DP = 10
    private val HANDLE_TOUCH_DP = 20         // simplified 54: the touch zone of the handle = 20dp (the 4dp pill + 8dp above and below); it overlaps the empty gaps around the row, nothing moves
    /** Layout params of the handle row: 20dp tall, pulled back by the 9dp extra so the visible row stays 11dp and the pill keeps its place. */
    private fun handleRowParams(upOnly: Boolean = false): LinearLayout.LayoutParams {
        val extra = dp(HANDLE_TOUCH_DP) - dp(HANDLE_ROW_DP)
        // simplified 66: on Now Playing the zone grows only UPWARD (the list below is drawn over anything that goes under the row, which cut the More album ripple)
        if (upOnly) return LinearLayout.LayoutParams(-1, dp(HANDLE_TOUCH_DP) + dp(HANDLE_UP_DP) + dp(3)).apply { topMargin = -(extra / 2) - dp(HANDLE_UP_DP); bottomMargin = -(extra - extra / 2) - dp(3) }   // simplified 71: +3dp at the bottom so the 25dp More album pill is touchable all over (layout unchanged)   // simplified 68: the same 20dp zone as 65 plus HANDLE_UP_DP of invisible touch area ABOVE it
        return LinearLayout.LayoutParams(-1, dp(HANDLE_TOUCH_DP)).apply { topMargin = -(extra / 2); bottomMargin = -(extra - extra / 2) }
    }
    private val HANDLE_UP_DP = 12   // simplified 68: extra invisible touch area above the handler zone on Now Playing
    private val CONTROL_UP_DP = 4 + GROUP_RISE_DP   // simplified 72: controls 4dp higher: the title group, More album and the list stay exactly where they were (the 4dp go to the gap below the controls)
    private val QUEUE_SHRINK_DP = 30   // simplified 79: queue group (list + handler row + arrow) 10dp lower: the queue area is 10dp smaller, its bottom stays, everything above follows (Android 9 has no gesture area at the bottom)   // simplified 61: 8 -> 12 (another 4dp); 60: 8, 59: 4; was simplified 60: 4 -> 8 (another 4dp); 59: 4
    private val HANDLE_ROW_DP = 11          // simplified 53: the handle row of the queue = a third of the old 34dp
    private val SECTION_SHRINK_DP = 34 - 11   // the freed 23dp: the cut above the queue moves down by this much (the list itself stays where it is)
    private val CONTROL_DROP_DP = 14   // simplified 53: controls 12dp lower than 51 (half of the way the queue top came down); 51: 2dp; simplified 51: the controls are only 2dp lower than in 49 (50: 10dp): they sit in the middle between the info line and the Clear row
    private fun realQueueBase() = queueSectionBasePx + dp(CONTROL_DROP_DP) - dp(SECTION_SHRINK_DP)
    private var scrollFadeHost: EdgeCutLayout? = null
    private var queueSectionView: View? = null
    private var universalHandler: View? = null   // simplified 78: the handler row (arrow + "List queue") belongs to the universal queue: it shows on both pages, right above the list
    private var handlerLiftDTop = 0               // px: top of the list minus the centre of the handler text, measured on Now Playing
    /** simplified 78: how far above the top of the list the mini player's bottom edge sits (the mini player rises by the handler row). */
    private fun handlerLiftPx() = handlerLiftDTop + dp(22) + dp(2) - dp(4)   // simplified 83: the mini player / box sit 4dp closer to the handler
    private fun updateHandlerLift() {
        val h = universalHandler ?: return
        val sec = queueSectionView; val host = queueMiniHost; val pc = pageContentView
        if (sec != null && host != null && sec.height > 0 && host.height > 0 && currentPage == "player" && queueProgress <= 0.001f && (pc == null || (pc.translationX == 0f && pc.alpha >= 0.99f))) {
            val a = IntArray(2); val b = IntArray(2)
            sec.getLocationOnScreen(a)
            val stg = queueContentStageRef; if (stg == null) return
            stg.getLocationOnScreen(b); b[1] = b[1] + stg.height - albumQueueHostHeight()   // simplified 95: measured against the OLD list top (the host itself moved up)
            // where the text of the old front handler sat: section top + 10dp drop - half of the touch extra + 10dp (centre of the 20dp zone)
            val centre = a[1] + dp(QUEUE_DROP_DP) - (dp(HANDLE_TOUCH_DP) - dp(HANDLE_ROW_DP)) / 2 + dp(10)
            val d = b[1] - centre
            if (d in -dp(80)..dp(80)) handlerLiftDTop = d
        }
        updateBarBackdrop()
        val hostH = queueHostHeight()
        (h.layoutParams as? FrameLayout.LayoutParams)?.let { lp -> val want = hostH + handlerLiftDTop - dp(13); if (lp.bottomMargin != want) { lp.bottomMargin = want; h.layoutParams = lp } }
        for (bar in listOfNotNull<View>(queueMiniCard, albumStrip)) (bar.layoutParams as? FrameLayout.LayoutParams)?.let { bl -> if (bl.bottomMargin != bottomInsetPx) { bl.bottomMargin = bottomInsetPx; bar.layoutParams = bl } }   // simplified 95
        val sig = hostH * 1000 + handlerLiftDTop
        if (sig != liftSig) {
            liftSig = sig
            if (::libraryPanel.isInitialized) libraryPanel.setPadding(dp(12), dp(5), dp(12), dp(16))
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
        val extra = dp(10) + bottomInsetPx
        val lp = section.layoutParams as? LinearLayout.LayoutParams ?: return
        if (lp.height != queueSectionBasePx + extra || lp.bottomMargin != -extra) {
            lp.height = queueSectionBasePx + extra; lp.bottomMargin = -extra
            section.layoutParams = lp
        }
        // the real (only) queue section, over both pages
        val s2 = queueSectionView2; val h2 = queueMiniHost
        if (s2 != null && h2 != null) {
            val lp2 = s2.layoutParams as? FrameLayout.LayoutParams
            if (lp2 != null && lp2.height != queueHostHeight() + dp(4)) { lp2.height = queueHostHeight() + dp(4); s2.layoutParams = lp2 }
            val hl = h2.layoutParams as? FrameLayout.LayoutParams
            if (hl != null && hl.height != queueHostHeight()) { hl.height = queueHostHeight(); h2.layoutParams = hl }
            queueScrollHost?.configureFade(true, barOutlineTopPx() + dp(4) + dp(28), barOutlineTopPx() + dp(4))   // simplified 103: the fade (28dp) ends 4dp above the outline of the mini bar; nothing of the list shows around or under the bar   // simplified 96: back to the old cut down to the bottom edge; the bar's solid panel covers the rest   // simplified 51: gone exactly at the bottom edge of the screen (the section reaches 4dp below it), not at the middle of the navigation bar
            if (::queueRows.isInitialized) queueRows.setPadding(0, 0, 0, barOutlineTopPx() + dp(36))
            updateHandlerLift()   // simplified 78: mini player + album list end above the handler row (the lift is measured)
        }
    }
    /**
     * simplified 52: the header row of the queue = ONLY a pill (the handle of the swipe up / down; no Clear, no album icon). The row keeps its old size (34dp), so the list stays where it is.
     * On the full queue page (withClear) the Clear button sits at the left; it fades in only when the page is (nearly) full.
     */
    private fun makeQueueHeader(withClear: Boolean, onAlbum: () -> Unit): QueueDragRow {
        val upZone = !withClear   // simplified 69: the front header has HANDLE_UP_DP of invisible touch area above the 20dp zone
        val header = QueueDragRow(this, 0).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val frame = FrameLayout(this)
        // simplified 63: texts instead of the icon: "List queue" at the left (always, no touch), "More album" at the right (transparent, rounded ripple; only on the small queue of Now Playing)
        val left = text("List queue", 11f, ICON_SOFT, false).apply { gravity = Gravity.CENTER_VERTICAL }
        queueAlbumIcons.add(left)
        if (!withClear) left.visibility = View.GONE   // simplified 64: hidden on the front (Now Playing), kept on the full page
        frame.addView(left, FrameLayout.LayoutParams(-2, -1, Gravity.START or Gravity.CENTER_VERTICAL))
        if (!withClear) {
            // simplified 73: a small "swipe up" hint at the left of the handler row: the arrow floats up a few dp while it fades in and out, in a loop (like the home screen slide-up hint)
            val hint = object : ImageView(this) {
                private var anim: android.animation.ValueAnimator? = null
                override fun onAttachedToWindow() {
                    super.onAttachedToWindow()
                    anim?.cancel()
                    anim = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                        duration = 3000L; repeatCount = android.animation.ValueAnimator.INFINITE
                        interpolator = android.view.animation.LinearInterpolator()
                        addUpdateListener { a ->
                            val t = a.animatedValue as Float
                            translationY = dp(1) - dp(6) * t   // from +1dp (low) up to -5dp (high)
                            alpha = if (t < 0.3f) t / 0.3f else if (t < 0.6f) 1f else (1f - t) / 0.4f
                        }
                        start()
                    }
                }
                override fun onDetachedFromWindow() { anim?.cancel(); anim = null; super.onDetachedFromWindow() }
            }.apply {
                setImageResource(R.drawable.ic_chevron_up_24)
                imageTintList = ColorStateList.valueOf(ICON_SOFT)
                scaleType = ImageView.ScaleType.FIT_CENTER
                alpha = 0f
            }
            queueArrowIcons.add(hint)
            // simplified 77: the arrow moved UP (smaller, 14dp) and "List queue" sits centred under it, where the arrow was
            frame.addView(hint, FrameLayout.LayoutParams(dp(14), dp(14), Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = dp(HANDLE_UP_DP) + dp(3) - dp(14) })
            val centreLabel = text("List queue", 11f, ICON_SOFT, false).apply { gravity = Gravity.CENTER }
            queueAlbumIcons.add(centreLabel)
            frame.addView(centreLabel, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = dp(HANDLE_UP_DP) + dp(10) - dp(7) })   // simplified 74: arrow in the middle, twice as slow (3s)
        }
        header.clipChildren = false; frame.clipChildren = false
        header.addView(frame, LinearLayout.LayoutParams(-1, -1))
        return header
    }

    private fun restyleClearButtons() {
        for (b in clearButtons) b.background = RippleDrawable(rippleTint(0x30), shape(LINE, 14), null)
    }

    private fun clearQueueNow() {
        playbackQueue = emptyList()
        playbackOrder = if (currentIndex in tracks.indices) listOf(currentIndex) else emptyList()
        persistQueueState()
        renderQueueRows()
        Toast.makeText(this, "Queue cleared.", Toast.LENGTH_SHORT).show()
    }

    /** Hifi 3.0 simplified 27: the full queue page: header "Queue" (left) + Clear (right), the list from the top down to the soft bottom fade of the Album tab. */
    private fun makeQueueFull() {
        queueFullRows = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val overlay = FrameLayout(this).apply { visibility = View.INVISIBLE; alpha = 1f; isClickable = true }
        val sheetBg = SheetBackdropView(this).apply { background = newDarkDrawable() }   // the app backdrop, held still while the sheet moves
        queueSheetBg = sheetBg
        overlay.addView(sheetBg, FrameLayout.LayoutParams(-1, -1))
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(SEEK_SIDE_PAD_DP), dp(10), dp(SEEK_SIDE_PAD_DP), 0) }   // simplified 53: 6 -> 10dp (room for Clear above the handle row)
        val header = makeQueueHeader(true) { animateQueue(0f); handler.postDelayed({ if (currentPage != "library" && queueProgress <= 0.001f) slideToPage("library", slideX = 1) }, 260L) }   // simplified 62: same icon as the small queue (nothing jumps while sliding); touching it closes the page and goes to the Albums tab; simplified 52: pill in the middle (same place as the small queue), Clear at the left only when the page is full
        col.addView(header, handleRowParams())
        val host = EdgeCutLayout(this)
        val scroll = QueueFullScrollView(this).apply {
            clipToPadding = false
            overScrollMode = View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(queueFullRows, ViewGroup.LayoutParams(-1, -2))
        }
        host.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        col.addView(host, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(5) })   // simplified 85: 10 -> 5dp (with LIST_TOP_DP 26); the drop below makes up the difference at p = 1
        overlay.addView(col, FrameLayout.LayoutParams(-1, -1))
        // simplified 53: Clear is a child of the page itself (the 11dp handle row is too low for it): at the left, level with the handle, only visible when the page is full
        val clear = action("Clear", false) { if (queueProgress > 0.9f) clearQueueNow() }.also { clearButtons.add(it) }
        clear.alpha = 0f
        fullClearBtn = clear
        overlay.addView(clear, FrameLayout.LayoutParams(dp(70), dp(30), Gravity.TOP or Gravity.END).apply { rightMargin = dp(SEEK_SIDE_PAD_DP); topMargin = dp(1) })   // simplified 62: Clear at the RIGHT
        queueFullOverlay = overlay; queueFullHost = host; queueFullScroll = scroll
        queueProgress = 0f
        updateQueueFullFade()
    }

    private fun updateQueueFullFade() {
        // the same fade as the Album tab (full strength mini-player-height + 24dp above the bottom, gone at the middle of the navigation bar); the last row can scroll clear of it
        applyQueueFullFade()
        if (::queueFullRows.isInitialized) queueFullRows.setPadding(0, 0, 0, barOutlineTopPx() + dp(36))   // simplified 104: same end as the small queue (above the bar)   // simplified 33: exactly the end of the small queue (updateQueueExtent)
    }

    /** The fade of the queue page stays where the fade of the small queue is at p = 0 (same strength, held on the screen) and grows into the Album tab's fade at p = 1. */
    /** The page starts 20dp above the content area (over the empty header bar): its top proportions match the other pages. */
    private fun placeQueueOverlay() {
        val it = queueFullOverlay ?: return
        // simplified 39: always the Now Playing position (status bar + header bar - 20dp), whatever page the page was pulled up from: the Album tab has no header bar, so measuring the
        // content area there put the queue page against the status bar
        val lp = it.layoutParams as FrameLayout.LayoutParams
        val want = (headerInset + dp(HEADER_H_DP) - dp(20)).coerceAtLeast(0)
        if (lp.topMargin != want) { lp.topMargin = want; it.layoutParams = lp }
    }

    private fun applyQueueFullFade() {
        val host = queueFullHost ?: return
        val small = dp(34) + bottomInsetPx
        val album = small   // simplified 33: the page keeps the fade of the small queue (the last rows read clearly)
        host.fadeShift = (queueFullOverlay?.translationY ?: 0f).toInt()
        host.configureFade(true, barOutlineTopPx() + dp(4) + dp(28), barOutlineTopPx() + dp(4))   // simplified 104: the bar stays in front of the page: the fade ends 4dp above its outline (same as the small queue)   // simplified 51: gone at the bottom edge of the screen
        host.invalidate()
    }

    /** Distance (px) the queue page travels: from its header on the Clear row of Now Playing up to the top of the page. */
    private fun queueOffsetPx(): Float {
        val section = queueSectionView2; val ov = queueFullOverlay   // simplified 48: from the Album tab the page starts on the Clear row of ITS queue section, like on Now Playing
        val stage = ov?.parent as? View
        if (section == null || stage == null) return dp(300).toFloat()
        val loc = IntArray(2); val ploc = IntArray(2)
        section.getLocationOnScreen(loc); stage.getLocationOnScreen(ploc)
        val topMargin = (ov.layoutParams as? FrameLayout.LayoutParams)?.topMargin ?: 0
        return (loc[1] - ploc[1] - topMargin - dp(LIST_TOP_DP)).coerceAtLeast(dp(100)).toFloat()   // simplified 58: the section is the list only; the page's list starts LIST_TOP_DP under its own top (pad + handle row + gap)
    }

    /** p = 0: Now Playing, p = 1: the full queue. Everything follows p (the finger while dragging): Now Playing and its cover fade out, the queue page fades in and rises a little. */
    private fun setQueueProgress(p: Float) {
        val v = p.coerceIn(0f, 1f)
        val wasHidden = queueProgress <= 0.001f
        val wasFull = queueProgress >= 0.999f
        queueProgress = v
        queueFullOverlay?.let {
            placeQueueOverlay()
            it.visibility = if (v > 0.001f) View.VISIBLE else View.INVISIBLE   // INVISIBLE (not GONE): it stays laid out, so its scroll position can be set before it shows
            // simplified 29: 1:1 with the finger: the page header travels exactly the distance between the Clear row and the top (the drag uses the same distance); the page is a SOLID sheet
            // (no alpha): it carries the app backdrop with it (kept still, see queueSheetBg) so it covers Now Playing and the fading cover behind it instead of stacking on them.
            it.alpha = 1f
            val off = queueOffsetPx()
            it.translationY = (1f - v) * off
            queueMiniHost?.let { m ->
                // simplified 48: the Album tab's queue section fades with the page like the Now Playing section does (the album list fades with scrollFadeHost)
                m.animate().cancel()
                m.translationY = 0f
                m.alpha = 1f - v
                queueMiniCard?.let { c -> c.animate().cancel(); c.translationY = 0f; c.alpha = 1f - v }
                universalHandler?.alpha = 1f - v   // simplified 78: the handler row fades with the rest while the full page rises
            }
            queueSheetBg?.let { bg ->
                bg.translationY = -it.translationY
                val st = queueStageRef; val ps = it.parent as? View
                if (st != null && ps != null && st.height > 0) {
                    val a = IntArray(2); val b = IntArray(2)
                    st.getLocationOnScreen(a); ps.getLocationOnScreen(b)
                    val lp = bg.layoutParams as FrameLayout.LayoutParams
                    val top = (a[1] - b[1]) - ((it.layoutParams as? FrameLayout.LayoutParams)?.topMargin ?: 0)   // simplified 33: the page sits in the stage, 'topMargin' below its top
                    if (lp.height != st.height || lp.topMargin != top || lp.width != st.width) { lp.height = st.height; lp.width = st.width; lp.topMargin = top; bg.layoutParams = lp }
                    // the top edge of the sheet in the coordinates of the (still) backdrop; the edge is feathered, not cut
                    bg.edgeY = it.translationY - lp.topMargin
                    bg.invalidate()
                }
            }
        }
        scrollFadeHost?.alpha = 1f - v
        fullClearBtn?.alpha = ((v - 0.6f) / 0.4f).coerceIn(0f, 1f)   // simplified 52: Clear appears only with the full page
        queueFullHost?.let { h ->
            val lp = h.layoutParams as? LinearLayout.LayoutParams
            val want = dp(5) + (dp(FULL_LIST_DROP_DP) * v).toInt()
            if (lp != null && lp.topMargin != want) { lp.topMargin = want; h.layoutParams = lp }
        }
        playerCoverView?.alpha = 1f - v
        applyQueueFullFade()
        // the two lists always show the same rows at the same place: opening copies the scroll position of the small queue into the page, closing copies it back
        val smallScroll = queueScrollView   // simplified 49: one queue list for both starting points
        if (wasHidden && v > 0.001f) {
            // simplified 56: the small queue hides the playing row just above its top; the page shows it as before (playing track at the top): while it rises, its list slides down by that row
            val sy = smallScroll?.scrollY ?: 0
            val mk = queuePlayingMarks.firstOrNull { it.row.parent === queueRows && it.index == currentIndex && it.bars.visibility == View.VISIBLE }
            openBase = sy; openDelta = if (mk != null) (sy - mk.row.top).coerceIn(0, sy) else 0; openingPhase = true
            queueFullScroll?.scrollTo(0, sy)
        }
        if (openingPhase) {
            queueFullScroll?.scrollTo(0, (openBase - openDelta * v).toInt())
            if (v >= 0.999f || v <= 0.001f) openingPhase = false
        }
        if (wasFull && v < 0.999f) { queueScrollAnim?.cancel(); smallScroll?.scrollTo(0, queueFullScroll?.scrollY ?: 0) }
        // back on Now Playing / the Album tab: the playing track glides to the top again (same as on a track change)
        if (v <= 0.001f && !wasHidden) handler.postDelayed({ if (queueProgress <= 0.001f) { queueScrollKey = 0; scrollQueueToPlaying() } }, 60L)
    }

    private fun animateQueue(target: Float) {
        queueAnimator?.cancel()
        val from = queueProgress
        if (from == target) { setQueueProgress(target); return }
        queueAnimator = android.animation.ValueAnimator.ofFloat(from, target).apply {
            duration = (300 * kotlin.math.abs(target - from)).toLong().coerceAtLeast(120L)
            interpolator = android.view.animation.DecelerateInterpolator(1.4f)
            addUpdateListener { setQueueProgress(it.animatedValue as Float) }
            start()
        }
    }

    /** simplified 32: the still backdrop of the queue page; everything above the page's top edge is erased and the edge itself fades in over [band] px (a soft top edge instead of a hard cut). */
    private inner class SheetBackdropView(context: Context) : View(context) {
        var edgeY = 0f
        private val band = dp(40).toFloat()
        private val maskPaint = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) }
        override fun draw(canvas: android.graphics.Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            if (h <= 0f || edgeY + band <= 0f) { super.draw(canvas); return }
            val save = canvas.saveLayer(0f, 0f, w, h, null)
            super.draw(canvas)
            maskPaint.shader = android.graphics.LinearGradient(0f, edgeY, 0f, edgeY + band, intArrayOf(-0x1000000, 0x00000000), null, android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, (edgeY + band).coerceAtMost(h), maskPaint)
            canvas.restoreToCount(save)
        }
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
            rect.set(dp(16).toFloat(), barTop, w - dp(16), barBottom)
            outside.reset(); outside.fillType = android.graphics.Path.FillType.EVEN_ODD
            outside.addRect(0f, 0f, w, h, android.graphics.Path.Direction.CW)
            outside.addRoundRect(rect, dp(16).toFloat(), dp(16).toFloat(), android.graphics.Path.Direction.CW)
            canvas.drawPath(outside, erase)   // everything outside the bar's rounded shape is erased
            canvas.restoreToCount(save)
        }
        override fun onTouchEvent(event: MotionEvent): Boolean = event.y >= barTop && event.y <= barBottom && event.x >= dp(16) && event.x <= width - dp(16)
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
            if (ev.x < dp(16) || ev.x > width - dp(16) || ev.y < dp(6) || ev.y > height - dp(6)) {   // simplified 99: outside the rounded window = Back
                if (ev.actionMasked == MotionEvent.ACTION_UP) slideToPage("player", slideX = -1)
                return true
            }
            return super.dispatchTouchEvent(ev)
        }
        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            r.set(dp(16).toFloat(), dp(6).toFloat(), width - dp(16).toFloat(), height - dp(6).toFloat())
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
        // the queue under the window fades out with it (the queue lives only on Now Playing)
        listOfNotNull<View>(queueMiniHost, universalHandler).forEach { v -> v.visibility = View.VISIBLE; v.animate().cancel(); v.alpha = 1f; v.animate().alpha(0f).setDuration(180L).withEndAction { if (token == pageAnimToken) { v.visibility = View.GONE; v.alpha = 1f } }.start() }
    }

    private fun closeAlbumPopup() {
        val p = albumPopup
        val token = ++pageAnimToken
        if (p == null || currentPage != "library") { show("player"); return }
        listOfNotNull<View>(queueMiniHost, universalHandler).forEach { v -> v.animate().cancel(); v.alpha = 0f; v.visibility = View.VISIBLE; v.animate().alpha(1f).setDuration(150L).start() }
        p.animate().cancel()
        p.animate().alpha(0f).scaleX(0.94f).scaleY(0.94f).translationY(dp(28).toFloat()).setDuration(150L).setInterpolator(android.view.animation.AccelerateInterpolator())
            .withEndAction {
                if (token != pageAnimToken) return@withEndAction
                show("player")
                p.alpha = 1f; p.scaleX = 1f; p.scaleY = 1f; p.translationY = 0f
            }.start()
    }

    /** simplified 37: closing the full queue is as easy as a short pull: a fling down, or 56dp, or a quick 16dp flick (opening keeps its own rule). */
    private fun shouldCloseQueue(vDown: Float, draggedPx: Float, durationMs: Long): Boolean =
        vDown > 350f || draggedPx > dp(56) || (draggedPx > dp(16) && durationMs < 400L)

    /** simplified 36: the list of the full queue page; at its very top a pull down takes the whole page down with the finger (the list is pulled down, the page closes), as the swipe on the header does. */
    private inner class QueueFullScrollView(context: Context) : ScrollView(context) {
        private var downX = 0f
        private var downY = 0f
        private var takeY = 0f
        private var takeover = false
        private var startedAtTop = false   // simplified 40: only a pull that BEGINS with the list already at its top closes the page
        private var takeTime = 0L
        private var tracker: android.view.VelocityTracker? = null
        private val slop = minOf(android.view.ViewConfiguration.get(context).scaledTouchSlop, dp(6))   // simplified 37: a pull down starts sooner
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; takeover = false; startedAtTop = scrollY <= 0
                    tracker?.recycle(); tracker = android.view.VelocityTracker.obtain(); tracker?.addMovement(ev)
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    if (takeover) { setQueueProgress(1f - (ev.rawY - takeY) / queueOffsetPx()); return true }
                    if (scrollY > 0) { downX = ev.rawX; downY = ev.rawY; startedAtTop = false }   // the list moved in this touch: reaching the top ends the scroll there, the NEXT pull closes
                    else if (startedAtTop) {
                        val dy = ev.rawY - downY
                        if (dy > slop && dy > kotlin.math.abs(ev.rawX - downX) * 1.2f) {
                            takeover = true; takeY = ev.rawY; takeTime = ev.eventTime
                            queueAnimator?.cancel()
                            val c = MotionEvent.obtain(ev); c.action = MotionEvent.ACTION_CANCEL
                            super.dispatchTouchEvent(c); c.recycle()
                            parent?.requestDisallowInterceptTouchEvent(true)
                            return true
                        }
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> if (takeover) {
                    tracker?.computeCurrentVelocity(1000)
                    val vDown = tracker?.yVelocity ?: 0f
                    animateQueue(if (shouldCloseQueue(vDown, ev.rawY - takeY, ev.eventTime - takeTime)) 0f else 1f)
                    takeover = false
                    tracker?.recycle(); tracker = null
                    return true
                }
            }
            return super.dispatchTouchEvent(ev)
        }
    }

    /** The row that opens (swipe up on the Clear / album row of Now Playing) and closes (swipe down on the header of the full queue) the full queue; taps still reach the buttons in it. */
    private inner class QueueDragRow(context: Context, origin: Int = 0) : LinearLayout(context) {
        private val gesture = QueueGesture(this, origin)   // simplified 48: origin 1 = the same row on the Album tab
        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = gesture.intercept(ev)
        override fun onTouchEvent(ev: MotionEvent): Boolean = gesture.touch(ev)
    }

    /** simplified 38: the mini player of the Album tab: a swipe up on it pulls the queue page up (the mini player rides up with it and fades away); taps still reach its buttons. */
    private inner class MiniDragHost(context: Context) : FrameLayout(context) {
        private val gesture = QueueGesture(this, 1)
        override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = false   // simplified 95: no queue on the album page
        override fun onTouchEvent(ev: MotionEvent): Boolean = false
    }

    /** One drag logic for both starting points: origin 0 = the Clear / album row of Now Playing, 1 = the mini player of the Album tab. */
    private inner class QueueGesture(private val host: ViewGroup, private val origin: Int) {
        private var downX = 0f
        private var downY = 0f
        private var base = 0f
        private var dragging = false
        private var downTime = 0L
        private var lastY = 0f
        private var tracker: android.view.VelocityTracker? = null
        private val slop = android.view.ViewConfiguration.get(host.context).scaledTouchSlop

        private fun begin(ev: MotionEvent) {
            downX = ev.rawX; downY = ev.rawY; lastY = ev.rawY; downTime = ev.eventTime; dragging = false
            queueAnimator?.cancel()
            if (queueProgress <= 0.001f) queueOrigin = if (currentPage == "library") 1 else origin   // simplified 49: one header row for both pages: the page decides where the full queue came from
            base = queueProgress
            tracker?.recycle(); tracker = android.view.VelocityTracker.obtain(); tracker?.addMovement(ev)
        }
        private fun move(ev: MotionEvent): Boolean {
            tracker?.addMovement(ev)
            lastY = ev.rawY
            val up = downY - ev.rawY
            if (!dragging) {
                val wantUp = base < 0.5f
                val dir = if (wantUp) up else -up
                if (dir > slop && dir > kotlin.math.abs(ev.rawX - downX) * 1.2f) { dragging = true; host.parent?.requestDisallowInterceptTouchEvent(true) }
            }
            if (dragging) setQueueProgress(base + up / queueOffsetPx())
            return dragging
        }
        private fun finish(cancel: Boolean) {
            if (dragging) {
                tracker?.computeCurrentVelocity(1000)
                val vUp = -(tracker?.yVelocity ?: 0f)
                val span = android.os.SystemClock.uptimeMillis() - downTime
                val target = when {
                    cancel -> if (queueProgress > 0.5f) 1f else 0f
                    base >= 0.5f -> if (shouldCloseQueue(-vUp, lastY - downY, span)) 0f else 1f   // closing: as easy as a short pull
                    queueOrigin == 1 -> if (shouldCloseQueue(vUp, downY - lastY, span)) 1f else 0f   // from the mini player: the same easy rule upward
                    vUp > 900f -> 1f
                    vUp < -900f -> 0f
                    else -> if (queueProgress > 0.4f) 1f else 0f
                }
                animateQueue(target)
            }
            dragging = false
            tracker?.recycle(); tracker = null
        }
        fun intercept(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(ev)
                MotionEvent.ACTION_MOVE -> if (move(ev)) return true
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finish(ev.actionMasked == MotionEvent.ACTION_CANCEL)
            }
            return false
        }
        fun touch(ev: MotionEvent): Boolean {
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> begin(ev)
                MotionEvent.ACTION_MOVE -> move(ev)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> finish(ev.actionMasked == MotionEvent.ACTION_CANCEL)
            }
            return true
        }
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
                    if (::queueMiniProgress.isInitialized) {
                        if (queueMiniProgress.max != durationMs.coerceAtLeast(1)) queueMiniProgress.max = durationMs.coerceAtLeast(1)
                        queueMiniProgress.progress = pos.coerceIn(0, queueMiniProgress.max)
                    }
                    val label = time(pos)
                    if (elapsed.text.toString() != label) elapsed.text = label
                    val widgetNow = System.currentTimeMillis()
                    if (p.isPlaying && widgetNow - lastWidgetProgressUpdateAtMs >= 1000L) {
                        lastWidgetProgressUpdateAtMs = widgetNow
                        G6Widgets.refreshProgress(this@MainActivity, pos, durationMs)
                    }
                }
            }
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
        val savedLightTheme = getPreferences(MODE_PRIVATE).getBoolean("light_theme", true)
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
        makeQueueFull()
        if (::queueRows.isInitialized) renderQueueRows()   // Hifi 3.0 simplified 17: a theme change rebuilds the UI; refill the new queue list (a single chosen track was missing)
        songsPanel.setPadding(dp(16), statusBarInset + dp(6), dp(16), dp(8))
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
        contentStage.addView(fadeHost, FrameLayout.LayoutParams(-1, -1))
        queueContentStageRef = contentStage
        contentStage.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placeQueueOverlay(); updateBarBackdrop() }
        queueMiniHost?.let { contentStage.addView(it, FrameLayout.LayoutParams(-1, queueHostHeight(), Gravity.BOTTOM)) }
        barBackdrop = BarBackdropView(this).apply { background = newDarkDrawable(); visibility = View.GONE }   // simplified 96
        // simplified 104: the mini player is not on the screen any more (hidden since 98); the bar and its panel live in the stage, above the full queue page (see below)
        universalHandler?.let { contentStage.addView(it, FrameLayout.LayoutParams(-1, dp(HANDLE_TOUCH_DP) + dp(HANDLE_UP_DP) + dp(3), Gravity.BOTTOM).apply { bottomMargin = queueHostHeight() - dp(13) }) }
        // simplified 98: the album window (above the queue, under the bar): scrim (a tap outside closes), the window: backdrop fill + scroll with the album page + the 1.5dp outline
        run {
            val scrim = View(this).apply { visibility = View.GONE; isClickable = true; setOnClickListener { slideToPage("player", slideX = -1) } }
            albumScrim = scrim
            val popup = AlbumPopupView(this).apply { visibility = View.GONE; isClickable = true }
            val bg = View(this).apply { background = newDarkDrawable() }
            albumPopupBg = bg
            popup.addView(bg, FrameLayout.LayoutParams(dp(100), dp(100)))
            val ps = ScrollView(this).apply { clipToPadding = false; overScrollMode = View.OVER_SCROLL_NEVER; isVerticalScrollBarEnabled = false }
            ps.addView(libraryPanel, ViewGroup.LayoutParams(-1, -2))
            ps.setOnScrollChangeListener { _, _, y, _, _ -> if (currentPage == "library" && !restoringScroll && selectedAlbum != null) albumPageScrollY = y }
            popup.addView(ps, FrameLayout.LayoutParams(-1, -1).apply { leftMargin = dp(16); rightMargin = dp(16); topMargin = dp(6); bottomMargin = dp(6) })
            pageScroll = ps
            val outline = View(this).apply { themed { background = FadedOutlineDrawable(false, (ICON_SOFT and 0x00FFFFFF) or 0x59000000) } }
            popup.addView(outline, FrameLayout.LayoutParams(-1, -1))
            albumPopup = popup
        }
        albumStrip?.let { (it.parent as? ViewGroup)?.removeView(it) }   // simplified 104: added to the stage below
        root.addView(makeHeaderBar(statusBarInset), LinearLayout.LayoutParams(-1, statusBarInset + dp(HEADER_H_DP)))
        root.addView(contentStage, LinearLayout.LayoutParams(-1, 0, 1f))
        val stage = FrameLayout(this).apply { setBackgroundColor(if (lightTheme) LIGHT_SURFACE else DARK_SURFACE) }
        stage.addView(View(this).apply { background = newDarkDrawable() }, FrameLayout.LayoutParams(-1, -1))
        // Hifi 1.43: Now Playing only: the cover itself, sharp, fills the top half of the screen behind the header and fades into the blurred backdrop.
        val coverView = NowPlayingCoverView(this).apply { light = lightTheme; bitmap = playerCoverBitmap; visibility = View.GONE }
        playerCoverView = coverView
        coverView.topInset = 0   // Hifi 1.49: cover and fade go up to the very top edge (behind the status bar)
        stage.addView(coverView, FrameLayout.LayoutParams(-1, -1))
        queueStageRef = stage
        stage.addView(root, FrameLayout.LayoutParams(-1, -1))
        // simplified 99: the album window reaches up to the status bar (it lives in the stage above the page, not in the content area); a tap outside it = Back
        // simplified 104: order in the stage: page, full queue page, the mini bar (panel + bar: it stays in front of the full queue page), then the album window (scrim + window: above the bar as before)
        queueFullOverlay?.let { stage.addView(it, FrameLayout.LayoutParams(-1, -1)) }   // simplified 33: over the page AND the (empty) header bar so its top can sit 20dp higher
        barBackdrop?.let { stage.addView(it, FrameLayout.LayoutParams(-1, -1, Gravity.TOP)) }
        albumStrip?.let { stage.addView(it, FrameLayout.LayoutParams(-1, dp(MINI_H_DP), Gravity.BOTTOM).apply { bottomMargin = bottomInsetPx }) }   // simplified 95: the Now Playing box: bottom, in front of everything
        albumScrim?.let { stage.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        albumPopup?.let { stage.addView(it, FrameLayout.LayoutParams(-1, -1).apply { topMargin = (statusBarInset - dp(2)).coerceAtLeast(0); bottomMargin = bottomInsetPx + dp(MINI_H_DP) }) }
        // Build 1.55: in Classic the page draws behind the (transparent) Android navigation bar; the app's own bottom bar
        // is lifted by the real bar height so its buttons stay tappable.
        stage.setOnApplyWindowInsetsListener { _, insets ->
            val bottomInset = insets.systemWindowInsetBottom
            // Hifi 1.5: the page runs down to the real navigation bar; the inset is only padding inside the scroller and queue.
            bottomInsetPx = bottomInset
            if (scroll.paddingBottom != bottomInset) scroll.setPadding(0, 0, 0, bottomInset)
            updateBottomFade()
            updateQueueExtent()
            updateQueueFullFade()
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
                                ?.setDuration(440L)
                                ?.setInterpolator(ease)
                                ?.start()
                            splash.animate()
                                .alpha(0f)
                                .setStartDelay(120L)
                                .setDuration(560L)
                                .setInterpolator(ease)
                                .withEndAction { if (splash.parent === stage) stage.removeView(splash); startupSplashView = null }
                                .start()
                        }
                    }, 1500L)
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
            val radius = if (classicUi) 0f else thickness / 2f   // Hifi 2.72: flat square progress bar in Classic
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

        artPlaceholder = text("NO MUSIC PLAYING", 22f, WHITE, true).apply {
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
            themed { setColorFilter(MUTED) }
            circleRipple()
            contentDescription = "Audio path log"
            isClickable = true; isFocusable = true
            setOnClickListener { openSettingsWindow(audioInfoInline) }
        }
        metaFrame.addView(logDots, FrameLayout.LayoutParams(dp(40), dp(44), Gravity.END or Gravity.TOP).apply { rightMargin = dp(SEEK_SIDE_PAD_DP) - dp(19); topMargin = dp(2) - dp(14) + dp(LOGO_DROP_DP) })   // simplified 23: the dots' top right corner = the logo's top right corner; the box reaches out over the gap / above (parents do not clip)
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
        times.addView(audioInfoInline, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8); rightMargin = dp(8) })
        times.addView(duration, LinearLayout.LayoutParams(-2, -2))

        seek = SeekBar(this).apply {
            // Keep Android's native SeekBar drawable: it renders the played segment reliably on API 28.
            // The previous custom ClipDrawable made the Now Playing progress invisible.
            max = durationMs.coerceAtLeast(1)
            progress = (player?.currentPosition?.toInt() ?: 0).coerceIn(0, max)
            // Hifi 1.43: no thumb; the track and played segment share the same rounded path, now 4dp thick (was 2dp).
            progressDrawable = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, accentColor, dp(PROGRESS_THICKNESS_DP), progressEnd)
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
        prevView = transportButton(UiIcons.pick(R.drawable.ic_previous_24), "Previous", SIDE_ICON_PAD_DP) { playPrevious() }
        playView = transportButton(UiIcons.pick(R.drawable.ic_play_24), "Play or pause", PLAY_ICON_PAD_DP) { togglePlayback() }
        nextView = transportButton(UiIcons.pick(R.drawable.ic_next_24), "Next", SIDE_ICON_PAD_DP) { playNext() }
        syncPlaybackIcon()
        transport.clipChildren = false
        transport.addView(android.widget.Space(this), LinearLayout.LayoutParams(0, 1, 1.3f))
        transport.addView(prevView, LinearLayout.LayoutParams(dp(TRANSPORT_SIDE_DP), dp(TRANSPORT_SIDE_DP)))
        transport.addView(android.widget.Space(this), LinearLayout.LayoutParams(0, 1, if (classicUi) 0.8f else 0.5f))   // Hifi 2.71: wider gap between prev / play / next in Classic
        transport.addView(playView, LinearLayout.LayoutParams(dp(TRANSPORT_PLAY_DP), dp(TRANSPORT_PLAY_DP)))
        transport.addView(android.widget.Space(this), LinearLayout.LayoutParams(0, 1, if (classicUi) 0.8f else 0.5f))   // Hifi 2.71: wider gap between prev / play / next in Classic
        transport.addView(nextView, LinearLayout.LayoutParams(dp(TRANSPORT_SIDE_DP), dp(TRANSPORT_SIDE_DP)))
        transport.addView(android.widget.Space(this), LinearLayout.LayoutParams(0, 1, 1.3f))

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
        bottomDock.addView(metaFrame, LinearLayout.LayoutParams(-1, -2))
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
        val zoneUp = dp(22); val zoneDown = dp(18)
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
        bottomDock.addView(seekZone, LinearLayout.LayoutParams(-1, -2).apply { topMargin = gapG + dp(2) - zoneUp; bottomMargin = dp(1) - zoneDown })   // simplified 22: progress 2dp lower (title and controls stay); Hifi 3.0 simplified 17: the counters moved UNDER the bar
        bottomDock.addView(times, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })   // Hifi 1.51: time labels 4dp higher above the bar (title block, bar and below unchanged)
        // simplified 52: the album button (it left the queue header) sits at the right end of the controls row; it belongs to the Now Playing page, not to the queue group
        val transportFrame = FrameLayout(this).apply {
            clipChildren = false; clipToPadding = false
            addView(transport, FrameLayout.LayoutParams(-1, -2))
        }
        bottomDock.addView(transportFrame, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(18) + dp(CONTROL_DROP_DP) - dp(CONTROL_UP_DP) })   // simplified 51: 8dp higher than 50 (middle between info and Clear); simplified 50: controls 10dp lower (same as the queue content); simplified 47: counters -> controls 18dp (46: 16); simplified 46: counters -> controls 16dp (45: 14); simplified 45: counters -> controls 12 -> 14dp (controls 2dp lower, title group stays)   // simplified 26: counters -> controls = 12dp (22: 14dp)   // the bar has a 1dp bottom margin: the gap under the bar = G
        // simplified 82: the albums box of Now Playing: the same round outline box as the mini player of the Albums tab, in the same place (right above the queue handler)
        makeAlbumStrip()   // simplified 95: the box lives at the bottom of the stage (see the stage); here an empty slot keeps title and controls where they are
        bottomDock.addView(View(this), LinearLayout.LayoutParams(-1, dp(MINI_H_DP)))
        // Hifi 3.0 simplified 14: the queue lives under the controls, in the room the info lines and the icon row had (same height, so nothing above moves):
        // header "Queue" (left), "Clear" and the album button (right), under it the same rows as the song list; top = plain cut under the header, bottom = soft fade like the Album tab.
        // simplified 49: there is ONE queue section for the whole app (see makeAlbumQueueHost): it lives above both pages, so no page effect (fade, slide) touches it. Here only an empty
        // placeholder of the same size keeps the title group and the controls exactly where they were.
        clearButtons.clear(); queuePills.clear(); queueAlbumIcons.clear(); queueArrowIcons.clear()
        // simplified 58: the pill (the handler of Now Playing) lives in the page, in the old place: 10dp from the section top; the universal list is drawn above the rest of this area
        queueSectionView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false   // simplified 69: the real cause of the cut More album: the padding box clipped the top of the handler row
            setPadding(dp(SEEK_SIDE_PAD_DP), dp(QUEUE_DROP_DP), dp(SEEK_SIDE_PAD_DP), 0)
        }
        // simplified 78: the handler row is part of the universal queue (added to the stage in the same place as the list)
        universalHandler = makeQueueHeader(false) { }.apply { setPadding(dp(SEEK_SIDE_PAD_DP), 0, dp(SEEK_SIDE_PAD_DP), 0) }
        val liftListener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updateHandlerLift() }
        queueSectionView!!.addOnLayoutChangeListener(liftListener)
        handler.post { queueMiniHost?.addOnLayoutChangeListener(liftListener) }
        // height: keeps the title block where it was in build 15 (derived: old queue 54dp + info block, minus the three G gaps and the shorter info -> 2 x info block + 24dp)
        queueSectionBasePx = 2 * oldInfoBlockPx + dp(24) + dp(5) - dp(CONTROL_DROP_DP) - dp(QUEUE_SHRINK_DP) + dp(GROUP_RISE_DP)   // simplified 59: queue area 4dp smaller (its top comes down, the bottom stays): title, controls and the pill follow it down by 4dp, the list top and the Albums tab mini player follow too; simplified 51: controls 8dp higher than 50 (the real section keeps its size, see realQueueBase); simplified 50: -10dp (controls lower; the real section keeps its old size, see realQueueBase)   // simplified 47: -2dp more (controls and queue 2dp lower, bottom stays); simplified 46: -2dp more (controls and queue 2dp lower, bottom stays); simplified 45: -4dp (controls 2dp lower + queue gap 2dp more = queue top 4dp lower, bottom stays; the title group does not move)   // simplified 26: +4dp (both gaps 14 -> 12: the progress stays, controls and queue rise); simplified 22: +2dp more (controls -> queue 16 -> 14, the controls stay put); simplified 18: +7dp = the room the two gaps lost (19->16, 20->16), so the title block stays where it was
        bottomDock.addView(queueSectionView, LinearLayout.LayoutParams(-1, queueSectionBasePx).apply { topMargin = (4.5f * resources.displayMetrics.density).toInt() })   // simplified 83: 9 -> 4.5dp (the same place as the mini player above the handler)   // simplified 82: the albums box sits between the controls and the queue; its bottom is 9dp above the queue top (as the mini player on the Albums tab)   // simplified 45: controls -> queue 12 -> 14dp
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
                val ih = ((width - d) / 2).coerceAtLeast(0); val iv = ((height - d) / 2).coerceAtLeast(0)
                android.graphics.drawable.InsetDrawable(oval, ih, iv, ih, iv)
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
    private fun View.rowRipple(radiusDp: Int = 8, alpha: Int = 0x1A): View {
        themed { foreground = RippleDrawable(rippleTint(alpha), null, shape(Color.WHITE, radiusDp)) }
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
    private fun miniProgressDrawable() = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, accentColor, dp(3), progressEnd)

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
        if (::playView.isInitialized) playView.imageTintList = ColorStateList.valueOf(accentColor)
        if (::seek.isInitialized) {
            seek.progressDrawable = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, accentColor, dp(PROGRESS_THICKNESS_DP), progressEnd)
            seek.invalidate()
        }
        if (::queueMiniProgress.isInitialized) { val m = queueMiniProgress.max; val pr = queueMiniProgress.progress; queueMiniProgress.progressDrawable = miniProgressDrawable(); queueMiniProgress.max = m; queueMiniProgress.progress = pr }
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
        if (::playView.isInitialized) playView.imageTintList = ColorStateList.valueOf(accentColor)
        queueButton?.imageTintList = ColorStateList.valueOf(ICON_SOFT)   // Hifi 2.31: a little less dense than the text grey
        themeIconView?.imageTintList = ColorStateList.valueOf(ICON_SOFT)
        albumIconView?.imageTintList = ColorStateList.valueOf(ICON_SOFT)
        queueFullAlbumIcon?.imageTintList = ColorStateList.valueOf(ICON_SOFT)
        queueMiniAlbumIcon?.imageTintList = ColorStateList.valueOf(ICON_SOFT)
        for (pill in queuePills) pill.background = shape(ICON_SOFT, 2)
        for (ic in queueAlbumIcons) ic.setTextColor(ICON_SOFT)
        for (ic in queueArrowIcons) ic.imageTintList = ColorStateList.valueOf(ICON_SOFT)
        if (::seek.isInitialized) {
            // Hifi 1.43: no thumb in both themes; only the rounded progress track is visible.
            seek.progressDrawable = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, accentColor, dp(PROGRESS_THICKNESS_DP), progressEnd)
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
        libraryPanel.setPadding(dp(16), dp(5), dp(16), dp(88))   // Hifi 1.36: 112 -> 88dp, the last row rests just above the mini player card (inside the soft fade)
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
            icon.animate().rotation(0f).scaleX(1f).scaleY(1f).setStartDelay(100).setDuration(360)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).start()
        }
        val anim = android.animation.ValueAnimator.ofFloat(0f, maxR)
        anim.duration = 440
        anim.interpolator = android.view.animation.AccelerateDecelerateInterpolator()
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
        val want = coverWantsLight() ?: return
        if (want == lightTheme || themeSwitchPending) return
        themeSwitchPending = true
        window.decorView.postDelayed({
            themeSwitchPending = false
            val now = coverWantsLight() ?: return@postDelayed
            if (!isFinishing && !themeAnimating && now != lightTheme) crossfadeTheme(now)
        }, 260L)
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
                    overlay.animate().alpha(0f).setStartDelay(60L).setDuration(340L).setInterpolator(android.view.animation.DecelerateInterpolator(1.4f))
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
        DarkBackdropDrawable(lightTheme).also { it.bitmap = darkBackdropBitmap; it.veil = backdropVeil(); darkDrawables.add(it) }

    /** Called with the cover that is on screen (or null when the track has none); repaints every Classic backdrop. */
    private fun updateDarkBackdrop(source: android.graphics.Bitmap?) {
        if (source != null && source === darkBackdropSource?.get() && darkBackdropBitmap != null) return
        darkBackdropSource = source?.let { java.lang.ref.WeakReference(it) }
        darkBackdropBitmap = source?.let { softCoverForBackdrop(it) }
        darkDrawables.forEach { it.bitmap = darkBackdropBitmap }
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
        private val srcRect = android.graphics.Rect()

        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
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
    private class NowPlayingCoverView(context: Context) : View(context) {
        var topInset = 0
        var light = false   // Hifi 2.60: Classic tone of the cover
        var bitmap: android.graphics.Bitmap? = null
            set(value) { field = value; invalidate() }
        private val bitmapPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        private val maskPaint = android.graphics.Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN)
        }
        private val dstRect = android.graphics.RectF()

        override fun onDraw(canvas: android.graphics.Canvas) {
            if (classicUi) return   // Hifi 2.61: in Classic the page backdrop draws this (grey) cover, the same on every page
            val bmp = bitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 } ?: return
            val w = width.toFloat(); val viewH = height.toFloat()
            if (w <= 0f || viewH <= 0f) return
            val coverH = w * bmp.height / bmp.width          // whole picture, fitted to the width
            val top = topInset.toFloat()                     // Hifi 1.46: starts under the status bar (hard cut, the status bar shows the plain backdrop)
            val bottom = top + coverH
            val save = canvas.saveLayer(0f, top, w, bottom, null)
            dstRect.set(0f, top, w, bottom)
            // Hifi 2.60: Classic = the cover without colour, in a light grey band (Light) or a dark grey band (Dark); the fade stays the same
            bitmapPaint.colorFilter = if (classicUi) BackdropBlur.classicTone(light, 0.75f, 1.0f, 0.0f, 0.24f) else null
            canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
            // Hifi 1.46: much softer fade: it starts earlier (the lower 50% of the cover) and follows a smootherstep curve with many stops,
            // so there is no visible start or end of the gradient.
            val start = 1f - BOTTOM_FADE
            val n = 16
            val colors = IntArray(n + 2); val pos = FloatArray(n + 2)
            colors[0] = -0x1000000; pos[0] = 0f
            for (i in 0..n) {
                val t = i / n.toFloat()
                val sm = t * t * t * (t * (t * 6f - 15f) + 10f)
                colors[i + 1] = (Math.round(255f * (1f - sm)) shl 24)
                pos[i + 1] = start + (1f - start) * t
            }
            pos[0] = 0f
            maskPaint.shader = android.graphics.LinearGradient(
                0f, top, 0f, bottom, colors, pos, android.graphics.Shader.TileMode.CLAMP
            )
            canvas.drawRect(0f, top, w, bottom, maskPaint)
            canvas.restoreToCount(save)
        }

        companion object {
            const val BOTTOM_FADE = 0.40f  // share of the cover height used to fade its bottom into the blur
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
            rect.set(b.left + dp(16) + h, b.top + dp(6) + h, b.right - dp(16) - h, b.bottom - dp(6) - h)
            canvas.drawRoundRect(rect, dp(16).toFloat(), dp(16).toFloat(), paint)   // simplified 95: the full outline (no fade out at an end any more)
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
        @Suppress("OVERRIDE_DEPRECATION")
        override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
    }

    private var albumStrip: LinearLayout? = null
    private var albumStripCovers: AlbumStripScroller? = null
    private var albumStripSig: String? = null
    private var albumStripMore: View? = null
    private var albumStripHint: TextView? = null

    /**
     * simplified 86: the covers of the Now Playing box scroll sideways by the finger (free, no snapping). A cover that reaches the left end does not leave: it STAYS at the first cover's
     * place and piles up there (smaller and fainter the deeper it lies, like the cards of the iOS app switcher); the next cover slides over it. The covers pass UNDER the half tile on the right.
     * Pulled past the right end (the last cover next to the tile) or the left end, the row springs back to the regular grid spacing.
     */
    private inner class AlbumStripScroller(ctx: Context) : FrameLayout(ctx) {
        private val pitch = dp(64)        // cover 52dp + gap 12dp (simplified 103: mini bar +10%: covers 47 -> 52dp)
        private val coverW = dp(52)
        private val fadeLen = dp(20)   // simplified 103: no arrow tile any more: the covers fade out over 20dp (was 12) and are gone exactly at the right edge of the rounded bar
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

        private var skipTile = false
        private val maskPaint = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        override fun drawChild(canvas: android.graphics.Canvas, child: View, drawingTime: Long): Boolean {
            if (skipTile && child === albumStripMore) return false
            return super.drawChild(canvas, child, drawingTime)
        }
        /** simplified 87: the covers end in a flat, soft fade (12dp = the gap) right before the arrow; the arrow itself is drawn on top, unmasked. */
        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val layer = canvas.saveLayer(0f, 0f, w, h, null)
            skipTile = true
            super.dispatchDraw(canvas)
            skipTile = false
            val end = w
            // a smooth (ease in / ease out) fade instead of a straight ramp
            maskPaint.shader = android.graphics.LinearGradient(end - fadeLen, 0f, end, 0f, intArrayOf(-1, 0xD7FFFFFF.toInt(), 0x80FFFFFF.toInt(), 0x28FFFFFF, 0), floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, maskPaint)
            canvas.restoreToCount(layer)
            albumStripMore?.let { m -> if (m.parent === this) super.drawChild(canvas, m, getDrawingTime()) }
        }

        fun setItems(n: Int, make: (Int) -> View) {
            scroller.abortAnimation()
            for (v in live.values) removeView(v)
            live.clear()
            count = n; factory = make; scrollPx = 0f
            recompute(); place()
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

        /** simplified 102: what is wrong with the row right now (null = nothing); written to LOG AUDIO PATH as "STRIP ODD" so a vanished row can be explained from the phone. */
        fun oddness(late: Boolean): String? {
            val bad = ArrayList<String>()
            if (width <= 0 || height <= 0) bad.add("row size " + width + "x" + height)
            if (!isShown) bad.add("row not shown")
            if (alpha < 0.99f) bad.add("row alpha " + alpha)
            (parent as? View)?.let { c -> if (c.alpha < 0.99f) bad.add("box alpha " + c.alpha); if (c.visibility != View.VISIBLE) bad.add("box visibility " + c.visibility) }
            if (count > 0 && live.isEmpty() && width > 0) bad.add("no covers (albums " + count + ")")
            var kids = 0
            for (i in 0 until childCount) { val c = getChildAt(i); if (c !== albumStripMore && c !== albumStripHint) kids++ }
            if (kids != live.size) bad.add("children " + kids + " live " + live.size)
            for ((i, v) in live) {
                val p = i * pitch - scrollPx
                if (p < 0f || p > width) continue
                val d = (v as? ImageView)?.drawable
                if (v.width <= 0 || v.height <= 0) bad.add("#" + i + " size " + v.width + "x" + v.height)
                if (v.alpha < 0.99f) bad.add("#" + i + " alpha " + v.alpha)
                if (v.visibility != View.VISIBLE) bad.add("#" + i + " visibility " + v.visibility)
                if (d == null) { if (late) bad.add("#" + i + " no picture") }
                else if ((d as? android.graphics.drawable.BitmapDrawable)?.bitmap?.isRecycled == true) bad.add("#" + i + " picture recycled")
            }
            return if (bad.isEmpty()) null else bad.joinToString("; ")
        }

        /** simplified 102: look first (the state a vanished row is in), then refresh. */
        fun checkAndRefresh(tag: String, late: Boolean) {
            try { oddness(late)?.let { AudioPathLog.addOnce(AudioPathLog.KIND_ERROR, "STRIP ODD", "Mini bar covers " + tag, it) } } catch (_: Throwable) { }
            refresh()
        }

        private fun recompute() {
            maxScroll = if (count == 0 || width <= 0) 0 else ((count - 1) * pitch + coverW - (width - fadeLen)).coerceAtLeast(0)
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
                    addView(v, pos, FrameLayout.LayoutParams(dp(52), dp(52), Gravity.START or Gravity.CENTER_VERTICAL))
                    live[i] = v
                }
            }
            for ((i, v) in live) {
                val p = i * pitch - scrollPx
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
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x; downY = e.y; lastX = e.x; dragging = false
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
            val inset = FadedOutlineDrawable(true, (ICON_SOFT and 0x00FFFFFF) or 0x59000000)
            background = RippleDrawable(rippleTint(0x0E), inset, shape(0xFFFFFFFF.toInt(), 16))
            setPadding(dp(26), dp(14), dp(16), dp(14))   // after the background (the drawable would replace the padding); simplified 103: the row reaches the outline's right edge (16dp), the covers fade out there
            themed { inset.setLine((ICON_SOFT and 0x00FFFFFF) or 0x59000000) }
            setOnTouchListener { _, _ -> true }   // simplified 95: the box is in front of the queue: its empty area must not pass touches to the rows behind it
            contentDescription = "Albums"   // simplified 93: the Album tab is gone: the box itself has no touch function (only the covers)
        }
        val strip = AlbumStripScroller(this)
        albumStripCovers = strip
        card.addView(strip, LinearLayout.LayoutParams(-1, dp(52)))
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
        fun makeCell(key: String): View {
            val entries = grouped[key].orEmpty()
            val first = entries.firstOrNull()?.value ?: return View(this)
            val (namedArtist, namedAlbum) = names[key] ?: ("" to key)
            val rowIndices = entries.sortedWith(compareBy<IndexedValue<Track>> { it.value.trackNumber }.thenBy { it.value.title.lowercase(Locale.ROOT) }).map { it.index }
            val hiRes = entries.any { (it.value.bitDepth ?: 0) >= 24 }
            val cell = ClassicCoverView(this).apply {
                if (hiRes) badge = HiResBadgeDrawable(this@MainActivity, dp(11).toFloat())   // simplified 104: Hi-Res logo on the cover (24-bit tracks), same as the grid
                radiusPx = dp(6).toFloat()   // simplified 102: the rounded corners are drawn by the cover itself (no clipToOutline on a cover that is moved by translation)
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(ART, 6)
                foreground = RippleDrawable(rippleTint(0x25), null, shape(0xFFFFFFFF.toInt(), 6))
                isClickable = true; isFocusable = true
                contentDescription = "Open album " + albumLabel(namedArtist, namedAlbum)
                setOnClickListener {
                    albumBackStack.clear()
                    selectedAlbum = key
                    albumPageScrollY = 0
                    renderLibrary()
                    slideToPage("library", slideX = 1)   // straight into that album's songs
                }
                setOnLongClickListener {   // the same options as the three dots of the album grid
                    showAlbumOptions(namedAlbum.ifBlank { key }, rowIndices, this, albumLabel(namedArtist, namedAlbum.ifBlank { key }), null, emptyList()) {
                        addAlbumToQueue(rowIndices, key, "", namedAlbum.ifBlank { key }, namedArtist)
                    }
                    true
                }
            }
            loadArtworkInto(cell, first)
            return cell
        }
        prefetchThumbs(picks.take(40).mapNotNull { k -> grouped[k]?.firstOrNull()?.value })   // simplified 99: the covers of the box are decoded ahead on their own thread
        strip.setItems(picks.size) { i -> makeCell(picks[i]) }
        ensureMore()
        // simplified 100: the retint that follows an album change (~0.9s later) made the covers vanish until a finger moved the row: repaint after it
        for (d in longArrayOf(400L, 1100L, 1800L, 3000L, 5000L)) strip.postDelayed({ strip.checkAndRefresh("+" + d + " ms", d >= 1800L) }, d)   // simplified 102: look, then refresh
    }

    private fun makeMiniPlayer() {
        val mini = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(26), dp(8), dp(26), dp(8))   // simplified 79: right = left = the old card padding (16dp margin + 10dp; was 22 on the right); simplified 78: the content sits INSIDE the outline with the old card padding (16dp card margin + 10dp)
            // Hifi 1.36: same background as the floating windows (Setting, album options), 12dp corners; the Album list fades softly behind it (as in 1.20).
            themed {
                // simplified 77: the card is back as an OUTLINE only (no fill): rounded square, 2.4dp line (simplified 78: twice as thick) in the soft icon colour (35%), inset 16dp from the screen edges as the old card; faint touch ripple inside
                val inset = FadedOutlineDrawable(false, (ICON_SOFT and 0x00FFFFFF) or 0x59000000)   // simplified 87: the line of the mini player fades out at its LEFT end (25%)
                background = RippleDrawable(rippleTint(0x0E), inset, shape(0xFFFFFFFF.toInt(), 16))
                // simplified 80: a background brings its own padding (the 16dp inset) and REPLACED the padding of the card: that was why the content touched the outline; the padding is set again after it
                setPadding(dp(26), dp(12), dp(26), dp(12))
            }
            isClickable = true
            isFocusable = true
            setOnClickListener { slideToPage("player", slideX = -1) }   // simplified 65: only one motion: album <-> Now Playing slides sideways (no slide up)
            //   // Hifi 2.73 classic 114: touching the mini player brings Now Playing in sliding up
        }
        queueMiniArt = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            themed { background = shape(ART, 6) }
            roundCorners(6)
            contentDescription = "Currently playing artwork"
        }
        mini.addView(queueMiniArt, LinearLayout.LayoutParams(dp(52), dp(52)))   // simplified 88: 52 -> 42dp
        val miniInfo = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, dp(8), 0)
        }
        queueMiniTitle = text("Nothing playing", 13f, WHITE, true).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        queueMiniArtist = text("", 11f, MUTED, false).apply {
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        queueMiniProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1
            progress = 0
            themed { progressDrawable = miniProgressDrawable() }
        }
        miniInfo.addView(queueMiniTitle)
        miniInfo.addView(queueMiniArtist, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(2) })
        miniInfo.addView(queueMiniProgress, LinearLayout.LayoutParams(-1, dp(3)).apply { topMargin = dp(6) })
        mini.addView(miniInfo, LinearLayout.LayoutParams(0, -2, 1f))
        queueMiniPlayView = ImageView(this).apply {
            setPadding(dp(6), dp(6), dp(6), dp(6))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            themed { imageTintList = ColorStateList.valueOf(accentColor) }
            setImageResource(if (player?.isPlaying == true) UiIcons.pick(R.drawable.ic_pause_s) else UiIcons.pick(R.drawable.ic_play_s))
            contentDescription = if (player?.isPlaying == true) "Pause" else "Play"
            isClickable = true
            isFocusable = true
            themed { background = RippleDrawable(rippleTint(0x1A), shape(Color.TRANSPARENT, 15), null) }   // Hifi 2.73 classic 12: faint (was 0x55)
            setOnClickListener { togglePlayback() }
        }
        mini.addView(queueMiniPlayView, LinearLayout.LayoutParams(dp(44), dp(48)))   // simplified 88: 44x48 -> 36x40 (the progress gets longer)
        queueRowsSig = Int.MIN_VALUE
        // The rows of the queue window: they are moved into the floating window while it is open (see openQueueWindow).
        // The mini player lives on the Album page, at the bottom (see show()).
        // simplified 55: the mini player of the Albums tab sits right above the queue (no card background): the handler for the slide up (MiniDragHost) and a tap brings Now Playing back
        queueMiniCard = MiniDragHost(this).apply {
            visibility = View.GONE
            addView(mini, FrameLayout.LayoutParams(-1, dp(MINI_H_DP)))
        }
        queueMiniHost = makeAlbumQueueHost()   // simplified 48: the mini player card is replaced by a second queue section (the card itself is built but no longer shown)
    }

    /**
     * simplified 48: the Album tab's bottom area = the queue section of Now Playing again (header Clear + album button, the same rows, the same height and bottom fade).
     * The album list ends above it with a short soft fade; a swipe up on its header row pulls the full queue page (origin 1).
     */
    private fun makeAlbumQueueHost(): FrameLayout {
        val section = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(SEEK_SIDE_PAD_DP), 0, dp(SEEK_SIDE_PAD_DP), 0)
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

    /** Hifi 1.36: the mini player is not part of the queue view any more, so the queue has no animation for it (kept as an empty hook). */
    @Suppress("UNUSED_PARAMETER")
    private fun updateQueueMiniPlayer() {
        updateAlbumStrip()
        if (!::queueMiniTitle.isInitialized) return
        if (currentIndex !in tracks.indices) {
            queueMiniTitle.text = "Nothing playing"
            queueMiniArtist.text = "Choose a track to begin"
            queueMiniArt.setImageDrawable(null)
            queueMiniProgress.max = 1
            queueMiniProgress.progress = 0
            return
        }
        val track = tracks[currentIndex]
        queueMiniTitle.text = track.title
        queueMiniArtist.text = track.artist
        val total = try { player?.duration?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt() ?: durationMs } catch (_: Exception) { durationMs }
        queueMiniProgress.max = total.coerceAtLeast(1)
        queueMiniProgress.progress = try { player?.currentPosition?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()?.coerceIn(0, queueMiniProgress.max) ?: 0 } catch (_: Exception) { 0 }
        loadArtworkInto(queueMiniArt, track)
    }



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
                background = shape(ART, 10)
                roundCorners(10)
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
            val albumActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(4), 0, dp(4), dp(10)) }
            albumActions.addView(flatAction("Play album", true) {
                if (queueIndices.isNotEmpty()) {
                    playTrackAt(queueIndices.first(), true, queueIndices, true); showPlayerAnimated()
                    handler.postDelayed({ goBackFromAlbum(false) }, 330L)   // simplified 98: after the window has closed
                }
            }, LinearLayout.LayoutParams(0, dp(50), 1f))
            albumActions.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
            albumActions.addView(flatAction("Add to queue", false) {
                addAlbumToQueue(queueIndices, album, "", albumNames[album]?.second ?: album, albumArtist)
            }, LinearLayout.LayoutParams(0, dp(50), 1f))
            albumRows.addView(albumActions, LinearLayout.LayoutParams(-1, -2))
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
                background = shape(ART, 10)
                roundCorners(10)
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
            setPadding(dp(if (nested) 18 else 8), dp(8), dp(8), dp(8))
            themed { background = shape(if (entry.index == currentIndex) selectedHighlight() else Color.TRANSPARENT, 12) }
            isClickable = true
            isFocusable = true
            rowRipple()
        }
        val cover = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; themed { background = shape(ART, 8) } }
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
        val addQueue = iconAction("+") { addToQueue(entry.index) }.apply { textSize = 22f; setTextColor(ACTION_GREY); contentDescription = "Add ${t.title} to queue" }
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
    private class AlbumRowMark(val index: Int, val row: View, val number: TextView, val title: TextView, val bars: EqualizerView, val action: TextView? = null, val occurrence: Int = -1)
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
            m.action?.setTextColor(if (current) accentColor else ACTION_GREY)
            m.row.background = shape(if (current) selectedHighlight() else Color.TRANSPARENT, 12)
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
            duration = (360f + kotlin.math.abs(target - from) * 0.22f).coerceAtMost(760f).toLong()
            interpolator = android.view.animation.PathInterpolator(0.22f, 0.61f, 0.36f, 1f)
            addUpdateListener { sv.scrollTo(0, it.animatedValue as Int) }
            start()
        }
    }
    /** Hifi 3.0 simplified 18: the playing track of the queue always moves to the top of the list (once per track change, not on pause/play). */
    /** simplified 91: the small queue starts at the NEXT song (the row under the playing one); when there is no next song (a single track, or the last one) the playing row itself stays at the top, whole, not cut. */
    private fun queueScrollTarget(row: View): Int {
        val parent = row.parent as? ViewGroup
        val hasNext = parent != null && parent.indexOfChild(row) < parent.childCount - 1
        return if (hasNext) row.top + row.height else row.top
    }

    private fun scrollQueueToPlaying() {
        val sv = queueScrollView ?: return
        val m = queuePlayingMarks.firstOrNull { it.index == currentIndex && it.bars.visibility == View.VISIBLE } ?: return
        val key = queuePlayingMarks.size * 31 + queuePlayingMarks.indexOf(m) * 1009 + currentIndex
        if (key == queueScrollKey) return
        queueScrollKey = key
        sv.post { try { smoothQueueScroll(sv, queueScrollTarget(m.row)) } catch (_: Throwable) {} }   // simplified 56: the small queue starts at the NEXT song (the list itself is complete; the end / a single track just show what is there)
    }

    /** simplified 48: when the Album tab shows, its queue is laid out first, then the playing track is put at the top at once (before the first frame). */
    private fun alignQueue(host: View?, sv: ScrollView?, rows: ViewGroup?) {
        if (host == null || sv == null || rows == null) return
        host.viewTreeObserver.addOnPreDrawListener(object : android.view.ViewTreeObserver.OnPreDrawListener {
            override fun onPreDraw(): Boolean {
                host.viewTreeObserver.removeOnPreDrawListener(this)
                val mk = queuePlayingMarks.firstOrNull { it.row.parent === rows && it.index == currentIndex && it.bars.visibility == View.VISIBLE }
                sv.scrollTo(0, if (mk != null) queueScrollTarget(mk.row) else 0)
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
            rowRipple()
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
        val addQueue = iconAction("+") { addToQueue(entry.index) }.apply { textSize = 22f; setTextColor(ACTION_GREY); contentDescription = "Add ${t.title} to queue" }
        row.addView(addQueue, LinearLayout.LayoutParams(dp(40), dp(36)))
        val rowHook = trackRowHook
        row.setOnClickListener {
            rowHook?.invoke()
            // Hifi 2.73 classic 61: one tapped track plays alone (queue = that track only), stays in the list, and stops at its end (no next album).
            playTrackAt(entry.index, true, listOf(entry.index), false)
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
    private fun syncPlaybackIcon(isPlaying: Boolean? = null) {
        if (!::playView.isInitialized) return
        val playing = isPlaying ?: try { player?.isPlaying == true } catch (_: Exception) { false }
        updateAlbumPlayingMarks(playing)
        playView.setImageResource(if (playing) UiIcons.pick(R.drawable.ic_pause_24) else UiIcons.pick(R.drawable.ic_play_24))
        playView.contentDescription = if (playing) "Pause" else "Play"
        playView.imageTintList = ColorStateList.valueOf(accentColor)   // Hifi 2.31
        if (::queueMiniPlayView.isInitialized) {
            queueMiniPlayView.setImageResource(if (playing) UiIcons.pick(R.drawable.ic_pause_s) else UiIcons.pick(R.drawable.ic_play_s))
            queueMiniPlayView.contentDescription = if (playing) "Pause" else "Play"
            queueMiniPlayView.imageTintList = ColorStateList.valueOf(accentColor)
        }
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
                    v.animate().scaleX(1f).scaleY(1f).setDuration(240)
                        .setInterpolator(DecelerateInterpolator(1.4f)).start()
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

    /**
     * [provisional] = a low-resolution stand-in (library thumbnail) shown while the full cover decodes.
     * It must not trigger a notification/widget refresh; the real cover does that when it arrives.
     */
    private fun showPlayerArtwork(bitmap: android.graphics.Bitmap?, provisional: Boolean = false, key: String? = null) {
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
        hiResLogoView?.visibility = if (hires && !classicUi) View.VISIBLE else View.GONE
        if (classicUi) classicCoverBox?.foreground = if (hires) HiResBadgeDrawable(this) else null
        if (::queueMiniArt.isInitialized) queueMiniArt.foreground = if (hires) HiResBadgeDrawable(this, dp(11).toFloat()) else null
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
        val oneLine = android.text.SpannableString(shortVerdict + " • " + rateText + " • " + (if (jack) "Headset" else "Speaker"))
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
        if (queueProgress > 0f && ((queueOrigin == 0 && which != "player") || (queueOrigin == 1 && which != "library"))) { queueAnimator?.cancel(); setQueueProgress(0f) }   // simplified 27
        if (::headerTitle.isInitialized) headerTitle.text = ""   // Hifi 1.51: no "Now Playing" title on Now Playing (the icons stay)
        headerGear?.visibility = View.GONE   // Hifi 2.73 classic 60: the gear (MD5 log) is hidden for now
        updateHeaderHeight()
        updateHeaderBack()
        val queueShown = which == "player"   // simplified 95: the queue (handler + list) and the box exist only on Now Playing
        val wasQueueShown = previousPage == "player"
        queueMiniCard?.visibility = View.GONE   // simplified 98: the window sits above the box; no mini player
        albumStrip?.visibility = if (which == "player" || which == "library") View.VISIBLE else View.GONE
        albumPopup?.visibility = if (which == "library") View.VISIBLE else View.GONE
        albumScrim?.visibility = if (which == "library") View.VISIBLE else View.GONE
        barBackdrop?.visibility = if (which == "player" || which == "library") View.VISIBLE else View.GONE
        handler.post { updateBarBackdrop() }
        universalHandler?.visibility = if (queueShown) View.VISIBLE else View.GONE
        queueMiniHost?.visibility = if (queueShown) View.VISIBLE else View.GONE   // simplified 49: the one queue section lives on Now Playing and Albums only
        if (queueShown && !wasQueueShown && queueProgress <= 0.001f) alignQueue(queueMiniHost, queueScrollView, if (::queueRows.isInitialized) queueRows else null)   // back from another tab: the playing track at the top
        if (which == "library" && previousPage != "library") restoreListScroll()
        // All pages share the cover-coloured surface; the system bars follow it.
        applySystemBars()
        if (which != "player" && tabsPaletteDirty) retintPages() else if (which != "player" && playerRetintPending) retintPages(2)
        playerPanel.visibility = if (which == "player" || which == "library") View.VISIBLE else View.GONE
        playerCoverView?.visibility = if (which == "player" || which == "library") View.VISIBLE else View.GONE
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

    /** Hifi 3.0 blur 5: Blur's own text glyph buttons ("+" and "x") in the lists. */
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
        queueRowsSig = playbackQueue.hashCode() * 31 + tracks.size * 7 + currentIndex
        restyleClearButtons()
        queueRows.removeAllViews()
        if (::queueFullRows.isInitialized) queueFullRows.removeAllViews()
        queuePlayingMarks.clear()
        val targets = listOfNotNull(queueRows, if (::queueFullRows.isInitialized) queueFullRows else null)   // simplified 27: the small list and the full page get the same rows
        val queue = playbackQueue.filter { it in tracks.indices }
        if (queue.isEmpty()) { for (c in targets) c.addView(text("The queue is empty. Add an album from the Albums tab.", 13f, MUTED, false)); return }
        for (container in targets) queue.forEachIndexed { position, trackIndex ->
            val track = tracks[trackIndex]
            // Build 2.5: same row as the opened-album list (size, spacing, playing highlight and bars), text only, "x" instead of "+".
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(4), dp(5), dp(4), dp(5))
                isClickable = true
                isFocusable = true
                rowRipple()
                setOnClickListener { playTrackAt(trackIndex, true, playbackQueue, null, position); queueDialog?.dismiss(); if (currentPage != "player" && currentPage != "library") showPlayerAnimated() }   // Hifi 1.37: back to Now Playing at once (simplified 48: not from the Album tab, its queue plays in place)
            }
            val numberView = text((position + 1).toString(), 13f, MUTED, false).apply { gravity = Gravity.CENTER }
            row.addView(numberView, LinearLayout.LayoutParams(dp(34), -2))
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
            val remove = iconAction("×") {
                if (trackIndex == currentIndex && queue.indexOf(currentIndex) == position) Toast.makeText(this, "The currently playing track cannot be removed from the active queue.", Toast.LENGTH_SHORT).show()
                else { playbackQueue = queue.toMutableList().also { it.removeAt(position) }; playbackOrder = playbackQueue; persistQueueState(); renderQueueRows() }   // Hifi 2.73 classic 63: only this row
            }.apply { textSize = 22f; setTextColor(if (trackIndex == currentIndex) accentColor else ACTION_GREY); contentDescription = "Remove ${track.title} from queue" }
            row.addView(remove, LinearLayout.LayoutParams(dp(40), dp(36)))
            container.addView(row, LinearLayout.LayoutParams(-1, -2))
            queuePlayingMarks.add(AlbumRowMark(trackIndex, row, numberView, titleView, bars, remove, queue.subList(0, position).count { it == trackIndex }))
        }
        updateAlbumPlayingMarks(try { player?.isPlaying == true } catch (_: Exception) { false })
        // simplified 16: a short queue (a single chosen track) always starts at the top, and the render is written to the log (long press on the info lines) to find out why a single track did not show
        queueScrollKey = 0; queueScrollView?.post { if (queue.size <= 3) queueScrollView?.scrollTo(0, 0) }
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
                    setImageResource(if (icon == R.drawable.ic_play_outline) R.drawable.ic_play_s else R.drawable.ic_plus_24)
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
                        background = shape(ART, 8)
                        roundCorners(8)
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
    /** Build 2.2: album page buttons without a background box: larger text, accent colour for the main one. */
    /** Hifi 2.73 classic 85/86: the same icon (14dp), text (14sp bold, 12dp gap), height (50dp) and corners as the options in the 3-dot window; two equal halves, content centred, solid floating-window colour, ripple. */
    private fun flatAction(label: String, primary: Boolean, click: () -> Unit): View {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(10), 0, dp(10), 0)
            themed { background = RippleDrawable(rippleTint(0x30), shape(floatingColor(), 14), null) }   // Hifi 2.73 classic 86: solid floating-window colour, same 9dp corners as the 3-dot options
            // simplified 44: same rounded icons as the options window (play triangle / plus = turned x), 16dp
            addView(ImageView(this@MainActivity).apply {
                setImageResource(if (primary) R.drawable.ic_play_s else R.drawable.ic_plus_24)
                scaleType = ImageView.ScaleType.FIT_CENTER
                setColorFilter(WHITE); themed { setColorFilter(WHITE) }
            }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(10) })
            addView(text(label, 14f, WHITE, true))
            isClickable = true; isFocusable = true
            contentDescription = label
            setOnClickListener { click() }
        }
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
    private fun floatingColor(): Int = mixColors(veilSurface(), accentColor, FLOAT_ACCENT) or 0xFF000000.toInt()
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
        val toLibrary = target == "library"
        val v = pageContentView
        val token = ++pageAnimToken
        v?.animate()?.cancel()
        playerCoverView?.animate()?.cancel()
        v?.let { it.translationX = 0f; it.alpha = 1f; it.translationY = 0f }
        playerCoverView?.alpha = 1f
        queueMiniCard?.animate()?.cancel()
        queueMiniCard?.let { it.translationY = 0f; it.translationX = 0f; it.alpha = 1f }
        val npViews = listOfNotNull<View>(albumStrip, queueMiniHost, universalHandler)   // simplified 95: box + queue fade with the page change
        npViews.forEach { it.animate().cancel(); it.alpha = 1f }
        if (v == null || currentPage == target) { show(target); return }
        if (currentPage == "library") queueMiniCard?.animate()?.alpha(0f)?.setDuration(70L)?.start()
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
            if (toLibrary) riseMini()
            if (target == "player") npViews.forEach { it.alpha = 0f; it.animate().alpha(1f).setDuration(160L).setInterpolator(easeIn).start() }
        }.start()
    }

    /** simplified 55: the mini player comes up from below and fades in (the old Albums-tab entrance); the queue under it stays still. */
    private fun riseMini() {
        val m = queueMiniCard ?: return
        m.translationX = dp(28).toFloat(); m.alpha = 0f   // simplified 65: the mini player slides in from the right with the page
        m.animate().translationX(0f).alpha(1f).setDuration(220L).setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start()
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
        if (queueProgress > 0.001f) { animateQueue(0f); return }   // simplified 27: Back closes the full queue first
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
        private const val SEEK_SIDE_PAD_DP = 20   // Hifi 1.50: 30 -> 20dp: title block and progress bar use the same side gap as the header and the Album content
        private const val DOCK_SIDE_PAD_DP = 30   // transport buttons and info lines keep their old 30dp so they do not move
        private const val HEADER_H_DP = 42
        private const val CLASSIC_BAND_FRACTION = 0.64f   // Hifi 2.73 classic 13: grey cover band height as a share of the page height (reaches the progress bar)
        private const val COVER_RAISE_DP_OLD = 18   // classic 8 lift
        private const val COVER_RAISE_STEP_DP = 12   // Hifi 2.73 classic 9: 12dp more lift on top of classic 8
        private const val META_RAISE_DP = 16   // Hifi 2.73 classic 5: title block 13dp lower (was 16)   // Hifi 1.50: how much higher title / artist / album / logo sit above the progress bar
        private const val GROUP_RISE_DP = 14   // simplified 104: the controls (28 -> 14dp under the counters) and the queue group (list + handler + arrow) rise by this much; the title group stays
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
        private val LIGHT_SURFACE get() = 0xFFF8F8FC.toInt()   // Hifi 2.73 classic 14: Light base with the thin tint of the cover
        private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "aiff", "aif", "ape", "dsf", "dff", "wma", "3gp", "amr")
    }
}