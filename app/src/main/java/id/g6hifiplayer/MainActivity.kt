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
                                  /** ported from simplified 19: source sample rate in Hz, cached during the scan. */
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
    private val progressEnd: Int? get() = if (UiMode.mono) AlbumAccent.vivid(albumDark, lightTheme) else if (UiMode.round) AlbumAccent.vivid(albumDark, lightTheme)?.let { BackdropBlur.standOut(it, tintDeep(), lightTheme) } else null
    /** Hifi Fusion II 12 (as Simplified Fusion 43): BLUR accents are white; only the playing track (marks, bars, highlight in the lists) keeps the cover accent. */
    private val albumIconTint get() = if (UiMode.mono) ICON_SOFT else accentColor   // Fusion II 89: Blur / Tint album icon = colour of the player controls
    private val playIconTint get() = accentColor   // Fusion II 88: back to the accent for every mode
    private val trackAccent get() = if (UiMode.mono || UiMode.round) accentColor else (if (lightTheme) albumAccentLight else albumAccent)
    private val accentColor get() = if (!UiMode.mono && !UiMode.round) Color.WHITE else if (UiMode.mono) (if (lightTheme) Color.BLACK else Color.WHITE) else if (UiMode.round) BackdropBlur.standOut(if (lightTheme) albumAccentLight else albumAccent, tintDeep(), lightTheme) else if (lightTheme) albumAccentLight else albumAccent
    private val accentCache = java.util.concurrent.ConcurrentHashMap<String, AlbumAccent.Result>()
    // Now Playing look (Build 1.41): the surface is the dominant colour of the cover, the ink is the
    // text/button colour with the best contrast on it. This is the default ("Adaptive" in Setting).
    private var playerSurface = DEFAULT_ACCENT
    private var playerInk = Color.WHITE
    private var appliedPlayerSurface: Int? = null
    private val dominantColorCache = java.util.concurrent.ConcurrentHashMap<String, Int>()
    // Build 1.45 Classic theme: the cover, softened and darkened, behind every page; purple accent, white and grey text.
    private var classicStartBitmap: android.graphics.Bitmap? = null   // Classic: last cover from disk for the first frame
    private var darkBackdropBitmap: android.graphics.Bitmap? = null   // Hifi 3.0 blur 3: the blurred cover behind every page
    private var darkBackdropSource: java.lang.ref.WeakReference<android.graphics.Bitmap>? = null
    private val darkDrawables = mutableListOf<DarkBackdropDrawable>()
    /** True when the surface is light and the ink is dark (drives the status/navigation bar icon style). */
    private var lightTheme = false
    // Build 3.08: show the startup splash only on the Activity's first creation, not on theme rebuilds.
    private var startupSplashShown = false
    private var startupSplashView: FrameLayout? = null   // Hifi 2.73 classic 123: while the splash is on screen the Now Playing cover is placed at once (no fade / slide-up under the dissolving splash)
    private var firstCoverRevealDone = false
    private val BG get() = if (lightTheme) LIGHT_SURFACE else playerSurface
    // Hifi 2.2: the dark greys follow the darkened accent of the cover (the old greys stay for covers without colour / no cover).
    private val hasAlbumTint get() = !UiMode.mono && if (lightTheme) albumTint != AlbumAccent.DEFAULT_LIGHT_TINT else albumDark != AlbumAccent.DEFAULT_DARK
    private val CARD get() = if (lightTheme) (if (hasAlbumTint) withAlpha(albumTint, 0xCC) else 0xCCFFFFFF.toInt()) else if (hasAlbumTint) withAlpha(mixColors(albumDark, Color.BLACK, 0.35f), 0xCC) else 0xCC101014.toInt()
    private val ART get() = if (lightTheme) (if (hasAlbumTint) mixColors(albumTint, Color.BLACK, 0.06f) or 0xFF000000.toInt() else if (UiMode.mono) 0xFFE9E9E9.toInt() else 0xFFE9E9F0.toInt()) else if (hasAlbumTint) mixColors(albumDark, Color.BLACK, 0.20f) or 0xFF000000.toInt() else if (UiMode.mono) 0xFF191919.toInt() else 0xFF181820.toInt()
    private val LINE get() = if (lightTheme) (if (hasAlbumTint) 0x1F000000 else if (UiMode.mono) 0x1A000000 else 0xCCE1E1EC.toInt()) else if (hasAlbumTint) withAlpha(mixColors(albumDark, Color.WHITE, 0.10f), 0xCC) else if (UiMode.mono) 0xCC292929.toInt() else 0xCC292932.toInt()
    /**
     * Veil over the blurred cover. Hifi 2.22: neutral in both themes (black 70% in Dark, white in Light; Light adds [BackdropBlur.lightVeilAlpha] over a black cover),
     * never the accent colour: the cover colour shows only in the blur itself, the accent only in surfaces, buttons and progress.
     */
    private fun backdropVeil(): Int = if (lightTheme) 0xD0FFFFFF.toInt() else 0xD0000000.toInt()
    private val WHITE get() = if (lightTheme) (if (UiMode.mono) Color.BLACK else 0xFF171720.toInt()) else playerInk
    // Hifi 1.22: Light grey text 0xFF686875 -> 0xFF484855 (darker). Dark is unchanged (0xFFA4A4B2).
    // Classic = pure black / white icons; Blur and Round = the soft bluish grey
    private val ICON_SOFT get() = if (UiMode.mode == UiMode.CLASSIC) (if (lightTheme) Color.BLACK else Color.WHITE) else if (UiMode.round) readableInk(0.65f, 3.0) else if (lightTheme) 0xFF60606D.toInt() else 0xFF93939F.toInt()
    private val MUTED get() = if (UiMode.mono) (if (lightTheme) 0xFF484848.toInt() else 0xFFA5A5A5.toInt()) else if (UiMode.round) readableInk(0.75f, 4.5) else if (lightTheme) 0xFF484855.toInt() else 0xFFA4A4B2.toInt()
    /** Build 2.10: grey of the "+" / "x" buttons in the lists; TINT treats them like the icons. */
    private val ACTION_GREY get() = if (UiMode.mono) 0xFF8E8E8E.toInt() else if (UiMode.round) ICON_SOFT else 0xFF8E8E98.toInt()
    private var veilCacheFor: android.graphics.Bitmap? = null
    private var veilCache = 0
    private var veilCacheLight = false
    /** TINT: the flat colour behind the text (white / black when there is no cover). */
    private fun veilSurface(): Int {
        val b = darkBackdropBitmap
        if (veilCache == 0 || b !== veilCacheFor || lightTheme != veilCacheLight) {
            veilCacheFor = b; veilCacheLight = lightTheme
            veilCache = BackdropBlur.surfaceColor(b, lightTheme) ?: if (lightTheme) Color.WHITE else Color.BLACK
        }
        return veilCache
    }
    /** TINT: the strongest end of the background gradient; text and controls are checked against it, so they read over the whole page. */
    private fun tintDeep(): Int = BackdropBlur.gradientEnd(veilSurface(), lightTheme)
    private fun readableInk(frac: Float, minContrast: Double): Int = BackdropBlur.readableInk(tintDeep(), lightTheme, frac, minContrast)
    /** A fixed signal colour (verdict green / orange) moved towards black (Light) or white (Dark) until it reads on the TINT surface. */
    private fun readableSignal(base: Int): Int {
        if (!UiMode.round) return base
        val bg = tintDeep()
        var f = 0f; var out = base
        while (BackdropBlur.contrast(out, bg) < 4.5 && f < 0.8f) { f += 0.05f; out = BackdropBlur.softWindow(base, if (lightTheme) Color.BLACK else Color.WHITE, f) }
        return out
    }
    private var accentVeil = 0
    private var appliedInkSig = 0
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
    private var sourceFormat: String? = null
    private lateinit var playerPanel: FrameLayout
    private lateinit var libraryPanel: LinearLayout
    private lateinit var songsPanel: LinearLayout
    private lateinit var songRows: LinearLayout
    private lateinit var songSearchInput: EditText
    private var songSearchQuery = ""
    private lateinit var settingsPanel: LinearLayout
    private lateinit var queueStage: QueueStageView   // Fusion II 34: the queue picture at the place of the old title block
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
    private var albumIconView: ImageView? = null
    private var queueTitleView: TextView? = null
    private var queueSection: EdgeCutLayout? = null
    private var coverBottomInPanel = 0   // Hifi Fusion II: bottom edge of the cover / CD in the Now Playing panel (the info line hangs under it)
    private var queueRowsSig = Int.MIN_VALUE
    private var pageScroll: ScrollView? = null
    private var listScrollY = 0
    private var albumSwapToken = 0   // Hifi 2.73 classic 90: cancels an unfinished grid <-> album fade
    private var albumPageScrollY = 0   // Hifi 2.73 classic 82: where the opened album page was, so it stays there after Now Playing
    private var restoringScroll = false
    private var queueMiniHost: FrameLayout? = null
    private var scrollFadeHost: EdgeCutLayout? = null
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
    private val coverFly = CoverFly()   // Hifi Fusion 26: play / pause state of the main cover (all modes)
    private var classicCoverBox: ImageView? = null   // Hifi 2.61: Classic only: rounded square cover (in colour) in the free space above the title
    private var queueLogButton: ImageView? = null   // Hifi Fusion II: list icon of the queue header = audio path log + mode window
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
                handler.postDelayed({ AuxMode.apply() }, 300L)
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
        val savedLightTheme = UiMode.light   // Hifi Fusion II: no theme choice: WHITE = light, every other look is dark
        setTheme(if (savedLightTheme) R.style.Theme_G6HiFiPlayer else R.style.Theme_G6HiFiPlayer_Dark)
        super.onCreate(savedInstanceState)
        AuxMode.init(this)
        // ported from Hifi 3.0 simplified 13: a crash is written to a plain text file (Android/data/<app id>/files/crash.txt, readable with the file manager) before the app closes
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
        UiIcons.refresh(this)
        classicUi = UiMode.classic   // Fusion: the saved mode
        getPreferences(MODE_PRIVATE).let { BackdropBlur.restoreTint(it.getFloat("classic_tint_h", 0f), it.getFloat("classic_tint_k", 0f), it.getFloat("classic_tint_v", 0f)) }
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
        if (UiMode.mono && !startupSplashShown && classicStartBitmap == null) {
            try {
                val c = java.io.File(filesDir, "last_cover.jpg")
                if (playerCoverBitmap == null && c.isFile) classicStartBitmap = BitmapFactory.decodeFile(c.absolutePath)
            } catch (_: Throwable) { }
        }
        if (!UiMode.mono && !startupSplashShown && darkBackdropBitmap == null) {
            try {
                val f = java.io.File(filesDir, "last_backdrop.png")
                if (f.isFile) darkBackdropBitmap = BitmapFactory.decodeFile(f.absolutePath)
            } catch (_: Throwable) { }
        }
        // Build 3.01: newly-created Now Playing artwork needs its Hi-Res foreground rebound after a theme rebuild.
        hiResBadgeShown = false
        darkDrawables.clear()
        // Classic theme: the page is transparent and the softened cover is drawn behind it (see DarkBackdropDrawable).
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.TRANSPARENT); clipChildren = false; clipToPadding = false }   // Fusion II 62: the ripple of the three dots (4dp below the header bar) is no longer cut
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
        // Hifi Fusion II 6: the queue hangs out under the page (through the navigation bar). A fading page is drawn into a layer that is cut at the page edge,
        // which cut the queue at the navbar during the page animations; without the layer the alpha is applied to each child and nothing is cut.
        val content = object : LinearLayout(this) { override fun hasOverlappingRendering() = false }.apply { orientation = LinearLayout.VERTICAL; setPadding(0, 0, 0, 0) }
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
        makeQueueRows(); makePlayerPanel(); makeLibraryPanel(); makeSongsPanel(); makeMiniPlayer()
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
        // Build 1.44: Setting shows only the folder scan and the column option. The audio/file info panels
        // are still created (other code updates their text) but are no longer attached to the screen.
        content.addView(playerPanel); content.addView(libraryPanel)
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
        queueMiniHost?.let { contentStage.addView(it, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM)) }
        root.addView(makeHeaderBar(statusBarInset), LinearLayout.LayoutParams(-1, statusBarInset + dp(HEADER_H_DP)))
        root.addView(contentStage, LinearLayout.LayoutParams(-1, 0, 1f))
        val stage = FrameLayout(this).apply { setBackgroundColor(if (lightTheme) LIGHT_SURFACE else DARK_SURFACE) }
        stage.addView(View(this).apply { background = newDarkDrawable() }, FrameLayout.LayoutParams(-1, -1))
        // Hifi 1.43: Now Playing only: the cover itself, sharp, fills the top half of the screen behind the header and fades into the blurred backdrop.
        val coverView = NowPlayingCoverView(this).apply { light = lightTheme; bitmap = playerCoverBitmap; visibility = View.GONE }
        playerCoverView = coverView
        coverView.topInset = 0   // Hifi 1.49: cover and fade go up to the very top edge (behind the status bar)
        coverView.coverFly = coverFly
        coverView.infoTopProvider = {
            if (!::audioInfoInline.isInitialized || audioInfoInline.height <= 0) null else {
                (layoutTopInRoot(audioInfoInline) - layoutTopInRoot(coverView)).toFloat()   // Fusion II 44: LAYOUT places (no page slide / translation), so a paused page never keeps a shifted logo
            }
        }
        coverView.infoTextBottomProvider = {
            if (!::audioInfoInline.isInitialized || audioInfoInline.height <= 0) null else {
                (layoutTopInRoot(audioInfoInline) - layoutTopInRoot(coverView)).toFloat() + audioInfoInline.baseline + dp(3)
            }
        }
        coverView.positionProvider = { try { player?.currentPosition?.toFloat() ?: 0f } catch (_: Exception) { 0f } }
        coverView.surfaceProvider = { veilSurface() }   // Hifi Fusion 25: wired here (the cover box is built earlier than this view, so it is read at draw time)
        coverView.discState = {
            // Hifi Fusion 31: TINT disc and CLASSIC square are drawn here (the page cover view, which never slides), at the place of the cover box in the
            // LAYOUT (tops / lefts of its parents; no slide, translation or reveal of a page), so they stay put when you come back from the Album page or change theme.
            val box = classicCoverBox
            val held = coverGeom
            if (!UiMode.classic) null else if (held != null) held.copyOf().also { it[8] = if (lightTheme) 0x66.toFloat() else 0xA6.toFloat() } else if (box == null || classicSide <= 0 || box.width <= 0) null else {
                var x = 0f; var y = 0f; var cur: View = box; var ok = true
                while (cur !== stage) { val p = cur.parent as? View; if (p == null) { ok = false; break }; x += cur.left - p.scrollX; y += cur.top - (if (p === pageScroll) 0 else p.scrollY); cur = p }
                if (!ok) null else {
                    val halo = if (UiMode.mono) dp(CLASSIC_SHADOW_DP).toFloat() else 0f
                    floatArrayOf(y + box.height, 1f, 0f, box.width - 2f * halo, x, y, x + box.width, (box as? ClassicCoverView)?.radiusPx ?: 0f, if (lightTheme) 0x66.toFloat() else 0xA6.toFloat(), halo)
                }
            }
        }
        stage.addView(coverView, FrameLayout.LayoutParams(-1, -1))
        stage.addView(root, FrameLayout.LayoutParams(-1, -1))
        // Build 1.55: in Classic the page draws behind the (transparent) Android navigation bar; the app's own bottom bar
        // is lifted by the real bar height so its buttons stay tappable.
        stage.setOnApplyWindowInsetsListener { _, insets ->
            val bottomInset = insets.systemWindowInsetBottom
            // Hifi 1.5: the page runs down to the real navigation bar; the inset is only padding inside the scroller and queue.
            bottomInsetPx = bottomInset
            if (scroll.paddingBottom != bottomInset) scroll.setPadding(0, 0, 0, bottomInset)
            queueMiniHost?.let { if (it.paddingBottom != bottomInset + dp(8)) it.setPadding(dp(16), 0, dp(16), bottomInset + dp(8)) }
            updateBottomFade()
            playerPanel.post { relayoutQueue() }   // the section reaches down through the navigation bar: its height and the end of the list follow the real inset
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
            val radius = if (UiIcons.classic) 0f else thickness / 2f   // Hifi 2.72: flat square progress bar in Classic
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
        // Hifi Fusion II (as Simplified Fusion): ONE info line under the cover (BLUR: left, WHITE / BLACK: centred, TINT: two lines at the right); it is placed from the cover (see placeInfo).
        audioInfoInline = text("● NOT BIT-PERFECT • — kHz • Speaker", 10f, MUTED, false).apply {
            isSingleLine = true
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            ellipsize = android.text.TextUtils.TruncateAt.MARQUEE
            marqueeRepeatLimit = -1
            isSelected = true
            visibility = View.VISIBLE
        }
        // Fusion II 101: no long press on the info line any more (Setting opens from the three dots).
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
        val metadata = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(SEEK_SIDE_PAD_DP), 0, dp(SEEK_SIDE_PAD_DP), 0)
        }
        val titleRow = FrameLayout(this)
        playerTitleRow = titleRow
        titleRow.addView(titleView, FrameLayout.LayoutParams(-1, -2))
        metadata.addView(titleRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(3) })
        metadata.addView(artistView, LinearLayout.LayoutParams(-1, -2))
        metadata.addView(albumView, LinearLayout.LayoutParams(-1, -2))
        val metaFrame = FrameLayout(this)
        metaFrame.addView(metadata, FrameLayout.LayoutParams(-1, -2))

        val times = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(SEEK_SIDE_PAD_DP), 0, dp(SEEK_SIDE_PAD_DP), 0)
        }
        elapsed = text("0:00", 11f, MUTED, false)
        duration = text("0:00", 11f, MUTED, false)
        times.addView(elapsed, LinearLayout.LayoutParams(0, -2, 1f))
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
            background = null; foreground = null   // Hifi 3.0 blur 18 (from simplified 25): the bar itself never draws a press circle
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
        playView = transportButton(UiIcons.pick(R.drawable.ic_play_24), "Play or pause", if (UiIcons.classic) PLAY_ICON_PAD_DP_CLASSIC else PLAY_ICON_PAD_DP + 2) { togglePlayback() }   // Fusion II 87: icon 42dp -> Classic 40dp, Blur/Tint 38dp
        if (UiIcons.classic) playView.setPadding(dp(PLAY_ICON_PAD_DP_CLASSIC + 4), dp(PLAY_ICON_PAD_DP_CLASSIC), dp(PLAY_ICON_PAD_DP_CLASSIC - 4), dp(PLAY_ICON_PAD_DP_CLASSIC))   // Fusion II 91: Classic play icon 4dp to the right in total (90: 2dp), same size
        nextView = transportButton(UiIcons.pick(R.drawable.ic_next_24), "Next", SIDE_ICON_PAD_DP) { playNext() }
        syncPlaybackIcon()
        transport.clipChildren = false
        transport.clipToPadding = false   // Fusion II 79: the round background of the play button (76dp, 5dp beyond the row) is no longer cut flat at the top and bottom
        transport.addView(android.widget.Space(this), LinearLayout.LayoutParams(0, 1, 1.3f))
        transport.addView(prevView, LinearLayout.LayoutParams(dp(TRANSPORT_SIDE_DP), dp(TRANSPORT_SIDE_DP)))
        transport.addView(android.widget.Space(this), LinearLayout.LayoutParams(0, 1, if (UiIcons.classic) 0.8f else 0.5f))   // Hifi 2.71: wider gap between prev / play / next in Classic
        // Fusion II 78: the play button is 76dp (the round background 40% bigger: 54 -> 76dp) with a negative margin of 5dp all around, so the row keeps its height and the places of prev / next
        if (UiIcons.classic) transport.addView(playView, LinearLayout.LayoutParams(dp(TRANSPORT_PLAY_DP), dp(TRANSPORT_PLAY_DP)))   // Fusion II 88: Classic back to the plain 66dp play button, 44dp icon, no background circle
        else transport.addView(playView, LinearLayout.LayoutParams(dp(TRANSPORT_PLAY_DP + 10), dp(TRANSPORT_PLAY_DP + 10)).apply { setMargins(-dp(5), -dp(5), -dp(5), -dp(5)) })
        transport.addView(android.widget.Space(this), LinearLayout.LayoutParams(0, 1, if (UiIcons.classic) 0.8f else 0.5f))   // Hifi 2.71: wider gap between prev / play / next in Classic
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
        // Fusion II 65: new order from the top: info, PROGRESS, QUEUE (with x and expand arrow), CONTROLS, covers. The dock layout itself stays as it was (so its height, the cover and everything below do
        // not move); progress and controls are shifted from their layout places by fixed amounts (estimated from the screenshot of 63: about 28dp between info, progress, queue, controls and covers),
        // and the queue picture with its x and arrow is lowered by STAGE_DOWN_DP in placeQueue.
        bottomDock.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            if (times.height > 0 && seek.height > 0 && transport.height > 0) {
                val tp = -dp(PROGRESS_UP_DP).toFloat()
                val tc = dp(CONTROLS_DOWN2_DP).toFloat()
                if (transport.translationY != tc) transport.translationY = tc
                if (times.translationY != tp) times.translationY = tp
                if (seek.translationY != tp) seek.translationY = tp
                // Fusion II 86: the three dots sit as far below the top as the play circle sits above the navigation bar (measured, so it follows every screen)
                headerGear?.let { g ->
                    // Fusion II 96: measured from LAYOUT positions only (no translations: a page that is sliding / fading made the old measure jump and the dots got stuck at a wrong place),
                    // and never lower than the header bar itself (a button outside its parent's bounds cannot be touched)
                    val root = playerPanel.rootView
                    val bar = g.parent as? View
                    if (root.height > 0 && bar != null && bar.height > 0) {
                        var y = 0; var v: View = playView
                        while (v !== root) { y += v.top; v = (v.parent as? View) ?: break }
                        val circleBottom = y + transport.translationY + playView.height / 2f + dp(62) / 2f
                        val gap = root.height - bottomInsetPx - circleBottom
                        val maxTop = maxOf(dp(12), minOf(dp(60), bar.height - dp(34)))
                        val want = (gap - dp(5)).toInt().coerceIn(dp(12), maxTop)
                        val lp = g.layoutParams as? FrameLayout.LayoutParams
                        if (lp != null && kotlin.math.abs(lp.topMargin - want) > 1) { lp.topMargin = want; g.layoutParams = lp }
                    }
                }
            }
        }
        // Track details and transport controls stay together; diagnostics remain below the controls.
        metaFrame.visibility = View.INVISIBLE   // Fusion II 34: the title block is gone (the playing track is the big first row of the queue picture); it only keeps its place for the layout
        bottomDock.addView(metaFrame, LinearLayout.LayoutParams(-1, -2))
        // Build 2.7: even, slightly larger gaps: cover - title/artist - progress - controls - info.
        bottomDock.addView(times, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(PROGRESS_TOP_GAP_DP) + dp(META_RAISE_DP) - dp(4) + dp(STAGE_EXTRA_DP) - dp(RAISE_DP) })   // Hifi 1.50: extra gap = title block rides up, progress and below stay
        bottomDock.addView(seek, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4); bottomMargin = dp(1) })   // Hifi 1.51: time labels 4dp higher above the bar (title block, bar and below unchanged)
        bottomDock.addView(transport, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(DOCK_GAP_DP - 2) + dp(CONTROLS_DOWN_DP) - dp(CTRL_UP_DP) })   // Fusion II 27: the controls sit 10dp lower, in the middle between the progress bar and the queue (all modes)
        // Hifi Fusion II: the room the two info lines and the theme / queue / album row had under the controls stays empty here (measured, so title, progress and controls do
        // not move); the queue section of the page (header + list) is drawn over it and runs on down to the bottom of the screen, see queueSection below.
        val probeInfo = text("X", 10f, MUTED, false).apply { isSingleLine = true; setPadding(0, dp(2), 0, 0) }
        val probeStatus = text("X", 10f, MUTED, false).apply { isSingleLine = true; setPadding(0, 0, 0, dp(4)) }
        val probeSpec = View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.widthPixels - 2 * dp(DOCK_SIDE_PAD_DP), View.MeasureSpec.EXACTLY)
        val probeFree = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        val oldInfoBlockPx = try {
            probeInfo.measure(probeSpec, probeFree); probeStatus.measure(probeSpec, probeFree)
            dp(10) + probeInfo.measuredHeight + probeStatus.measuredHeight + dp(2) + dp(14) + dp(40)
        } catch (_: Throwable) { dp(10 + 16 + 18 + 2 + 14 + 40) }
        val queueSpacer = View(this)
        bottomDock.addView(queueSpacer, LinearLayout.LayoutParams(-1, (oldInfoBlockPx - dp(CONTROLS_DOWN_DP) - dp(STAGE_EXTRA_DP) + dp(RAISE_DP) + dp(CTRL_UP_DP)).coerceAtLeast(0)))   // Fusion II 27: what the controls moved down is taken from here, so the dock keeps its height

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
        // Hifi Fusion II: the bit-perfect line hangs right under the cover (BLUR: left, WHITE / BLACK: centred, TINT: two lines at the right)
        playerPanel.addView(audioInfoInline, FrameLayout.LayoutParams(-1, -2, Gravity.TOP).apply { leftMargin = dp(SEEK_SIDE_PAD_DP); rightMargin = dp(SEEK_SIDE_PAD_DP) })
        if (!UiMode.classic) {
            audioInfoInline.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            audioInfoInline.textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        }
        if (UiMode.round) {
            audioInfoInline.isSingleLine = false
            audioInfoInline.maxLines = 2
            audioInfoInline.ellipsize = null
            audioInfoInline.gravity = Gravity.END
            audioInfoInline.textAlignment = View.TEXT_ALIGNMENT_VIEW_END
            audioInfoInline.setLineSpacing(dp(3).toFloat(), 1f)
        }
        audioInfoInline.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> audioInfoInline.post { placeInfo() } }
        // Hifi Fusion II: the queue section = header ("Queue" + list icon + album icon) and the list of the NEXT tracks. It starts where the old info lines were and
        // runs down to the very bottom of the screen (through the navigation bar), the list fading out softly toward the bottom edge.
        val queueIcon = ImageView(this).apply {
            setImageResource(UiIcons.pick(R.drawable.ic_row_queue))
            imageTintList = ColorStateList.valueOf(ICON_SOFT)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        queueLogButton = queueIcon
        val queueBtn = FrameLayout(this).apply {
            contentDescription = "Audio path log and mode"
            isClickable = true; isFocusable = true
            setOnClickListener { openSettingsWindow(queueIcon) }
            circleRipple()
            addView(queueIcon, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
        }
        val albumIcon = ImageView(this).apply {
            setImageResource(UiIcons.pick(R.drawable.ic_row_album))
            imageTintList = ColorStateList.valueOf(albumIconTint)
            scaleType = ImageView.ScaleType.FIT_CENTER
            scaleY = if (UiIcons.classic) 1f else -1f   // the rounded Blur icon is flipped as before; the Classic icon is already drawn the right way
        }
        albumIconView = albumIcon
        val albumBtn = FrameLayout(this).apply {
            contentDescription = "Albums"
            isClickable = true; isFocusable = true
            setOnClickListener { slideToPage("library", slideX = 1) }
            // Fusion II 66: the album icon is the 5th slot of the cover row: the same size and shape as a cover (Blur rounded, White / Black square, Tint circle), with the soft translucent
            // background of the selected track (selectedHighlight); the ripple has the same shape
            themed { background = android.graphics.drawable.RippleDrawable(rippleTint(0x30), shape(selectedHighlight(), coverR(9)), shape(Color.WHITE, coverR(9))) }
            addView(albumIcon, FrameLayout.LayoutParams(dp(18), dp(18), Gravity.CENTER))
        }
        queueTitleView = text("Queue", 13f, MUTED, false).apply { gravity = Gravity.CENTER_VERTICAL }
        val queueHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(SEEK_SIDE_PAD_DP), 0, dp(SEEK_SIDE_PAD_DP) - dp(11), 0)
            addView(android.widget.Space(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
        }
        // Fusion II 34: the queue header (Queue, x, list icon, album icon) is a section of its own at the bottom; the list itself is the queue picture at the place of the old title block.
        val qs = EdgeCutLayout(this).apply { clipChildren = false; clipToPadding = false }
        qs.addView(queueHeader, FrameLayout.LayoutParams(-1, -1))
        queueSection = qs
        playerPanel.addView(qs, FrameLayout.LayoutParams(-1, dp(QUEUE_HEADER_DP), Gravity.TOP))
        playerPanel.addView(queueStage, FrameLayout.LayoutParams(-1, dp(STAGE_H_DP), Gravity.TOP))
        // Fusion II 39: clear queue = ONLY the x (the same x as the rows of each mode), round ripple, no background, in an overlay of its own in front of the picture:
        // at the right side gap, level with the big title; the big title is shortened with "..." before it reaches the x (see QueueStageView.drawRow)
        val groupTint = { ICON_SOFT }   // Fusion II 57: the x and the arrow take the colour of the album icon (ICON_SOFT, also after a palette change). Fusion II 54: the x and the arrow always have the SAME colour (white in Blur / Tint, grey in Classic), also after a palette change
        val clearChip = removeButton { onClearChip() }.apply { themed { tintAction(this, groupTint()) }; tintAction(this, groupTint()); contentDescription = "Clear queue list" }
        queueClearBtn = clearChip
        playerPanel.addView(clearChip, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP or Gravity.END))
        // Fusion II 47: up arrow under the clear x = opens the whole queue as a floating window (the old Hifi queue window, ported); an overlay of its own, like the x
        val queueArrow = ImageView(this).apply {
            setImageResource(UiIcons.pick(R.drawable.ic_chevron_up))
            scaleType = ImageView.ScaleType.CENTER
            // Fusion II 53: the arrow takes the colour the x really has: Blur / Tint = the x is a white glyph, Classic (White / Black) = the grey x image
            val arrowTint = groupTint
            themed { imageTintList = ColorStateList.valueOf(arrowTint()) }
            imageTintList = ColorStateList.valueOf(arrowTint())
            circleRipple()
            isClickable = true; isFocusable = true
            contentDescription = "Open the queue"
            setOnClickListener { openQueueFloat(this) }
        }
        playerPanel.addView(queueArrow, FrameLayout.LayoutParams(dp(40), dp(40), Gravity.TOP or Gravity.END))
        // Fusion II 40/47: four small covers under the controls (hold = album options): playing track, next, and the one after it. Blur = rounded, Classic (White/Black) = flat square, Tint = circle.
        // Fusion II 55: the covers are ONE strip of all suggested albums that follows the finger smoothly, but always comes to rest on whole albums (4 visible, snap per album)
        val coverRow = CoverStrip(this, dp(COVER_TRIO_DP + 16), 3) { loadVisibleCovers() }.apply { isClickable = false; isFocusable = false }
        queueCoverStrip = coverRow
        playerPanel.addView(coverRow, FrameLayout.LayoutParams(dp(3 * COVER_TRIO_DP + 2 * 16), dp(COVER_TRIO_DP), Gravity.TOP or Gravity.CENTER_HORIZONTAL))   // Fusion II 72: 3 album covers (146dp window) + the album slot = 4 slots
        // Fusion II 48: the Album icon sits to the right of the four covers (same 16dp gap); the covers stay centred
        playerPanel.addView(albumBtn, FrameLayout.LayoutParams(dp(COVER_TRIO_DP), dp(COVER_TRIO_DP), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        // Fusion II 66: five slots of 38dp with 16dp gaps (254dp) centred on the screen: the 4 covers (200dp window) are 27dp left of the centre, the album slot 108dp right of it
        coverRow.translationX = -dp((COVER_TRIO_DP + 16) / 2).toFloat()
        albumBtn.translationX = dp((4 * COVER_TRIO_DP + 3 * 16) / 2 - COVER_TRIO_DP / 2).toFloat()   // Fusion II 72: four slots of 38dp / 16dp gaps (200dp) centred: covers window 27dp left of the centre, album slot 81dp right of it
        fun placeQueue() {
            val pw = playerPanel
            if (queueSpacer.height <= 0 || pw.height <= 0 || metaFrame.height <= 0) return
            var y = 0; var cur: View = queueSpacer
            while (cur !== pw) { y += cur.top; cur = cur.parent as? View ?: return }
            val top = y + dp(22) - dp(CONTROLS_DOWN_DP) - dp(HEADER_UP_DP) + dp(RAISE_DP) + dp(CTRL_UP_DP)   // the header: as before, but the spacer moved down with progress + controls
            val lp = qs.layoutParams as FrameLayout.LayoutParams
            run {   // Fusion II 40: centred between the play icon and the icon row
                var ty = 0; var tv: View = transport
                while (tv !== pw) { ty += tv.top; tv = tv.parent as? View ?: return }
                val playBottom = ty + transport.height / 2 + dp(16) + dp(15)   // II-41: progress + controls rose 15dp more, the covers stay
                val cTop = top + dp(27) - dp(COVER_TRIO_DP) - dp(7) - dp(8) - dp(COVERS_UP_DP)   // Fusion II 70: the cover row (4 covers + album slot) and the controls swap places: covers up   // Fusion II 46: covers 8dp higher   // Fusion II 43: bottom of the covers level with the bottom of the album icon
                val lr = coverRow.layoutParams as FrameLayout.LayoutParams
                if (lr.topMargin != cTop || lr.bottomMargin != -dp(COVER_TRIO_DP)) { lr.topMargin = cTop; lr.bottomMargin = -dp(COVER_TRIO_DP); coverRow.layoutParams = lr }
                val lb = albumBtn.layoutParams as FrameLayout.LayoutParams
                val abTop = cTop
                if (lb.topMargin != abTop || lb.bottomMargin != -dp(COVER_TRIO_DP)) { lb.topMargin = abTop; lb.bottomMargin = -dp(COVER_TRIO_DP); albumBtn.layoutParams = lb }
            }
            // Fusion II 38: the three overlays (header, picture, button) must NEVER make the panel taller: a negative bottom margin of their own height keeps their size out of the panel's height
            // (in 37 the header reached below the dock, the panel grew, the dock moved down, the header followed: everything crept down)
            if (lp.topMargin != top || lp.height != dp(QUEUE_HEADER_DP) || lp.bottomMargin != -dp(QUEUE_HEADER_DP)) { lp.topMargin = top; lp.height = dp(QUEUE_HEADER_DP); lp.bottomMargin = -dp(QUEUE_HEADER_DP); qs.layoutParams = lp }
            // the picture: from the top of the old title block, down to just above the progress labels
            var ym = 0; cur = metaFrame
            while (cur !== pw) { ym += cur.top; cur = cur.parent as? View ?: return }
            val hs = dp(STAGE_H_DP)
            ym += dp(STAGE_DOWN_DP)   // Fusion II 65: the queue (picture, x, arrow) sits under the progress
            val ls = queueStage.layoutParams as FrameLayout.LayoutParams
            if (ls.topMargin != ym || ls.height != hs || ls.bottomMargin != -hs) { ls.topMargin = ym; ls.height = hs; ls.bottomMargin = -hs; queueStage.layoutParams = ls }
            val la = queueArrow.layoutParams as FrameLayout.LayoutParams   // Fusion II 50: the same 40dp box and the same right edge as the x (one group), 32dp lower
            val arTop = ym + dp(13) - dp(20) + dp(32)
            val arRight = dp(SEEK_SIDE_PAD_DP) - dp(14)
            if (la.topMargin != arTop || la.rightMargin != arRight || la.bottomMargin != -dp(40)) { la.topMargin = arTop; la.rightMargin = arRight; la.bottomMargin = -dp(40); queueArrow.layoutParams = la }
            val lc = clearChip.layoutParams as FrameLayout.LayoutParams
            val btnTop = ym + dp(13) - dp(20)                        // centre of the x = centre of the big title line
            val btnRight = dp(SEEK_SIDE_PAD_DP) - dp(14)             // the picture of the x ends at the right side gap
            if (lc.topMargin != btnTop || lc.rightMargin != btnRight || lc.bottomMargin != -dp(40)) { lc.topMargin = btnTop; lc.rightMargin = btnRight; lc.bottomMargin = -dp(40); clearChip.layoutParams = lc }
        }
        relayoutQueue = { placeQueue() }
        queueSpacer.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> queueSpacer.post { placeQueue() } }
        metaFrame.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> metaFrame.post { placeQueue() } }
        playerPanel.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> playerPanel.post { placeQueue() } }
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
        if (UiMode.mono) {   // Fusion 20: Classic: soft black drop shadow under the Now Playing cover
            val pad = dp(CLASSIC_SHADOW_DP)
            classicCover.shadowPx = pad
            classicCover.shadowAlpha = { if (lightTheme) 0x66 else 0xA6 }
            classicCover.setPadding(pad, pad, pad, pad)
            classicCover.cropToPadding = true
            classicCover.coverFly = coverFly
        }
        classicSide = 0
        playerPanel.addView(classicCover, FrameLayout.LayoutParams(dp(100), dp(100), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        stack.addOnLayoutChangeListener { _, _, top, _, _, _, _, _, _ ->
            val dockTop = top + dp(DOCK_TOP_PAD_DP)
            // Hifi 2.73 classic 5 (fixed in 6): bigger than 2.73 classic 4 on every screen: less room kept above the title (12dp instead of 26dp,
            // the Hi-Res badge is on the cover now), the title block sits 13dp lower, and the side gap is 16dp instead of 20dp.
            val free = dockTop - dp(12) - (if (UiMode.round) 0 else dp(INFO_BLOCK_DP))   // Hifi Fusion II: the bit-perfect line hangs between the cover and the title (TINT: it stands beside the CD, so the CD keeps its place)
            val side0 = minOf(playerPanel.width - dp(32), free - dp(4)).coerceAtLeast(0)
            val lp = classicCover.layoutParams as FrameLayout.LayoutParams
            // Hifi 2.73 classic 9: the cover rides COVER_RAISE_DP higher. The room above it is limited (it must not slide under the status bar), so
            // where that room runs out the rest of the lift is taken from the cover itself (its bottom edge still rises by the full amount).
            val slack = ((free - side0) / 2).coerceAtLeast(0)
            val raise = minOf(slack, dp(COVER_RAISE_DP_OLD)) + (if (UiMode.round) dp(COVER_RAISE_STEP_DP) else 0)   // = what classic 8 really lifted (limited by the room) + 12dp more
            val side = (side0 - (raise - slack).coerceAtLeast(0)).coerceAtLeast(0)
            val topMargin = (slack - raise).coerceAtLeast(0)
            val halo = if (side <= 0) 0 else if (UiMode.mono) dp(CLASSIC_SHADOW_DP) else 0   // the view is larger than the cover by the shadow
            val viewSide = side + 2 * halo
            val viewTop = topMargin - halo
            if (lp.width != viewSide || lp.height != viewSide || lp.topMargin != viewTop) {
                lp.width = viewSide; lp.height = viewSide; lp.topMargin = viewTop
                classicCover.layoutParams = lp
            }
            val gridSide = ((playerPanel.width - dp(32) - dp(14)) / 2 - dp(6)).coerceAtLeast(dp(40))
            val wantR = if (UiIcons.classic) 0f else side * dp(10).toFloat() / gridSide
            if (classicCover.radiusPx != wantR) { classicCover.radiusPx = wantR; classicCover.invalidate() }
            coverBottomInPanel = viewTop + viewSide - halo
            audioInfoInline.post { placeInfo() }
            if (side > 0 && classicSide != side) { classicSide = side; revealClassicCover() }
            // Hifi Fusion 32: keep the geometry only when the page is settled: the panel height already matches the scroller (no pending correction pass)
            val sc = pageScroll
            val stageV = playerCoverView?.parent as? View
            if (side > 0 && sc != null && stageV != null && sc.height > 0 && playerPanel.width > 0 && playerPanel.isShown &&
                playerPanel.minimumHeight == sc.height - sc.paddingBottom) {
                var x = (playerPanel.width - viewSide) / 2f; var y = viewTop.toFloat(); var cur: View = playerPanel; var ok = true
                while (cur !== stageV) { val p = cur.parent as? View; if (p == null) { ok = false; break }; x += cur.left - p.scrollX; y += cur.top - (if (p === pageScroll) 0 else p.scrollY); cur = p }   // Hifi Fusion II 11: the scroll of the page scroller (left over from the Album page) is not part of the cover place
                if (ok) coverGeom = floatArrayOf(y + viewSide, 1f, 0f, side.toFloat(), x, y, x + viewSide, wantR, if (lightTheme) 0x66.toFloat() else 0xA6.toFloat(), halo.toFloat())
            }
            playerCoverView?.let { cv -> cv.post { cv.invalidate() } }   // Hifi Fusion 31
        }
        updateClassicCover()
        statusView = text("Choose a music folder or audio file to begin.", 14f, WHITE, false)
        // The no-track state is represented by the accent-colored artwork area, not the title field.
        // The views were just rebuilt: paint them with the current surface (default colour until a cover arrives).
        appliedPlayerSurface = null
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
    private var playBgRefresh: (() -> Unit)? = null   // Fusion II 83: re-draws the play background when the cover palette changes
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
            // Fusion II 77: the play button gets a soft round background (54dp circle, accent at 15%) behind its icon; the other buttons stay bare
            val fill = if (::playView.isInitialized && this === playView && !UiIcons.classic) {
                playBgRefresh = { make() }   // Fusion II 84: registered here, because playView is not assigned yet when circleRipple() first runs
                val fd = dp(62)   // Fusion II 85: 5% smaller (65 -> 62)   // Fusion II 80: circle 15% smaller than the 76dp of 78 (inside the 76dp play button)
                val fi = ((width - fd) / 2).coerceAtLeast(0); val fv = ((height - fd) / 2).coerceAtLeast(0)
                android.graphics.drawable.InsetDrawable(android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    if (UiMode.mono && !lightTheme) {
                        // Fusion II 81: Classic Black = circle in the progress accent gradient (deepened start so the white icon stays readable)
                        val end = progressEnd ?: accentColor
                        orientation = android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT
                        colors = intArrayOf(Color.WHITE, end or 0xFF000000.toInt())   // Fusion II 82: same as the progress bar (white -> vivid), black icon
                    } else if (UiMode.mono) setColor(Color.BLACK)   // Classic White: solid black circle
                    else setColor(withAlpha(accentColor, 0x26))
                }, fi, fv, fi, fv)
            } else null
            background = RippleDrawable(ColorStateList.valueOf(withAlpha(accentColor, if (lightTheme) 0x0D else 0x1F)), fill, mask)   // Hifi 2.73 classic 77: bare icons: Dark 12%, Light 5%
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
        if (BackdropBlur.setTintFromCoverDark(result.tint)) {   // Hifi 2.73 classic 14: backgrounds follow the cover tint
            val (th, tk) = BackdropBlur.tintState()
            getPreferences(MODE_PRIVATE).edit().putFloat("classic_tint_h", th).putFloat("classic_tint_k", tk).putFloat("classic_tint_v", BackdropBlur.vividState()).apply()
            darkDrawables.forEach { it.invalidateSelf() }
            tabsPaletteDirty = true
            scheduleIdleRetint()
        }
        val veilNow = if (UiMode.round) veilSurface() else 0   // TINT: the text colours follow the surface, also when the accent stays the same
        if (result.accent == albumAccent && result.dark == albumDark && result.lightAccent == albumAccentLight && result.lightTint == albumTint && veilNow == accentVeil) return
        accentVeil = veilNow
        classicCoverBox?.let { box -> box.post { box.invalidate() } }
        playerCoverView?.let { cv -> cv.post { cv.invalidate() } }
        if (::queueMiniArt.isInitialized) queueMiniArt.post { queueMiniArt.invalidate() }
        albumAccent = result.accent
        albumDark = result.dark
        albumAccentLight = result.lightAccent
        albumTint = result.lightTint
        darkDrawables.forEach { it.veil = backdropVeil() }
        if (::prevView.isInitialized) prevView.imageTintList = ColorStateList.valueOf(accentColor)   // Hifi 2.31
        playBgRefresh?.invoke()
        if (::nextView.isInitialized) nextView.imageTintList = ColorStateList.valueOf(accentColor)
        if (::playView.isInitialized) playView.imageTintList = ColorStateList.valueOf(playIconTint)
        if (::seek.isInitialized) {
            seek.progressDrawable = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, accentColor, dp(PROGRESS_THICKNESS_DP), progressEnd)
            seek.invalidate()
        }
        if (::queueMiniProgress.isInitialized) { val m = queueMiniProgress.max; val pr = queueMiniProgress.progress; queueMiniProgress.progressDrawable = miniProgressDrawable(); queueMiniProgress.max = m; queueMiniProgress.progress = pr }
        updateAlbumPlayingMarks(try { player?.isPlaying == true } catch (_: Exception) { false })
        if (buildingUi) return
        if (UiMode.round) applyPlayerPalette(playerSurface)
        if (currentPage == "player") { tabsPaletteDirty = true; scheduleIdleRetint() } else { paletteVersion++; retintPages() }
    }

    /** Dark theme palette: black page, white and grey text, accent from the cover (Hifi 2.1). Only the backdrop follows the cover. */
    private fun applyPlayerPalette(@Suppress("UNUSED_PARAMETER") requestedSurface: Int) {
        if (!::playerBottomDock.isInitialized) return
        val targetSurface = if (lightTheme) LIGHT_SURFACE else DARK_SURFACE
        val inkSig = MUTED * 31 + ICON_SOFT   // TINT: the secondary colours change with the cover
        if (appliedPlayerSurface == targetSurface && appliedInkSig == inkSig) return
        appliedPlayerSurface = targetSurface
        appliedInkSig = inkSig
        classicCoverBox?.invalidate(); playerCoverView?.invalidate()
        if (::queueMiniArt.isInitialized) queueMiniArt.invalidate()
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
        refreshAudioInfo()   // Hifi 2.57: re-colour the verdict / grey spans for the new theme
        if (::prevView.isInitialized) prevView.imageTintList = ColorStateList.valueOf(accentColor)   // Hifi 2.31: accent
        if (::nextView.isInitialized) nextView.imageTintList = ColorStateList.valueOf(accentColor)
        if (::playView.isInitialized) playView.imageTintList = ColorStateList.valueOf(playIconTint)
        queueLogButton?.imageTintList = ColorStateList.valueOf(ICON_SOFT)   // Hifi 2.31: a little less dense than the text grey
        queueTitleView?.setTextColor(inkMuted)
        albumIconView?.imageTintList = ColorStateList.valueOf(albumIconTint)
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



    /** Hifi 2.58: Adaptive (blurred cover backdrop) or Classic (no blur at all, also in the Blur widgets); both keep Dark and Light. */
    private var classicSide = 0
    /** Hifi Fusion 32: last SETTLED geometry of the Classic / Tint cover (in the stage); layout passes in between (page change, header, insets) never move it. */
    private var coverGeom: FloatArray? = null
    private fun coverBadge(): android.graphics.drawable.Drawable =
        if (UiMode.mono) android.graphics.drawable.InsetDrawable(HiResBadgeDrawable(this), dp(CLASSIC_SHADOW_DP)) else HiResBadgeDrawable(this)

    /** Hifi Fusion 32: the cover box is only a layout placeholder now (the cover itself is drawn by the page cover view); nothing slides or fades any more. */
    private fun revealClassicCover() {
        val box = classicCoverBox ?: return
        if (!classicUi || playerCoverBitmap == null || classicSide <= 0) return
        firstCoverRevealDone = true
        box.animate().cancel()
        box.translationY = 0f; box.alpha = 1f; box.visibility = View.VISIBLE
        playerCoverView?.invalidate()
    }

    /** Fusion II 44: y of a view from its layout (tops and parent scrolls only; no translation of a sliding page). */
    private fun layoutTopInRoot(v: View): Int {
        var y = 0; var cur: View = v
        while (true) { y += cur.top; val p = cur.parent as? View ?: break; y -= p.scrollY; cur = p }
        return y
    }

    /** Hifi Fusion II: the info line 14dp under the cover; TINT: two lines at the right, the last one level with the bottom of the CD. */
    private fun placeInfo() {
        if (!::audioInfoInline.isInitialized || coverBottomInPanel <= 0) return
        val lp = audioInfoInline.layoutParams as? FrameLayout.LayoutParams ?: return
        val want = if (UiMode.round) coverBottomInPanel - (audioInfoInline.height.takeIf { it > 0 } ?: (audioInfoInline.lineHeight * 2)) + dp(2) + dp(18)   // Fusion II 43: the last Tint line sits level with the single info line of the other modes
                   else coverBottomInPanel + dp(INFO_UNDER_COVER_DP)
        if (lp.topMargin != want) { lp.topMargin = want; audioInfoInline.layoutParams = lp }
        playerCoverView?.let { cv -> cv.post { cv.invalidate() } }
    }

    private fun updateClassicCover() {
        val box = classicCoverBox ?: return
        val bmp = playerCoverBitmap?.takeIf { !it.isRecycled }
        if (classicUi && bmp != null) {
            box.setImageDrawable(null); box.foreground = null   // Hifi Fusion 31: the cover (CD or square) is drawn in the page cover view, which never slides
            playerCoverView?.hiRes = isHiResNow(); playerCoverView?.invalidate()
            revealClassicCover()   // waits for the first layout when the size is not known yet
        } else {
            box.animate().cancel()
            box.setImageDrawable(null); box.alpha = 0f; box.visibility = View.INVISIBLE; playerCoverView?.invalidate()
        }
    }

    /** Hifi 2.62: cover with its rounded corners drawn by the view itself (clip path), so it is never square, not even for a frame. */
    private class ClassicCoverView(context: Context) : ImageView(context) {
        var radiusPx = 0f
        var shadowPx = 0   // Fusion 20: > 0 = the (square) cover sits inside this margin with a drop shadow below it
        var shadowAlpha: (() -> Int)? = null
        var coverFly: CoverFly? = null   // Hifi Fusion 26: CLASSIC: playing = 4dp bigger upwards (bottom edge fixed) with a wider, stronger shadow
        private val flyListener: () -> Unit = { invalidate() }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); coverFly?.add(flyListener) }
        override fun onDetachedFromWindow() { coverFly?.remove(flyListener); super.onDetachedFromWindow() }
        private var shadowBitmap: android.graphics.Bitmap? = null
        private var shadowKey = 0L
        private val shadowPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG)
        private val shadowDest = android.graphics.Rect()

        /** Blur is drawn once into a quarter-size bitmap (mask filters do not work on the hardware canvas). */
        private fun drawShadow(canvas: android.graphics.Canvas) {
            val alpha = shadowAlpha?.invoke() ?: return
            val w = width / 4; val h = height / 4
            if (w <= 0 || h <= 0) return
            val key = (width.toLong() shl 32) or (height.toLong() shl 8) or alpha.toLong()
            var bmp = shadowBitmap
            if (bmp == null || key != shadowKey) {
                val unit = shadowPx / 4f / 32f   // 1dp of the design, in bitmap pixels
                val p = shadowPx / 4f
                bmp = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = alpha shl 24
                    maskFilter = android.graphics.BlurMaskFilter((16f * unit).coerceAtLeast(1f), android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
                android.graphics.Canvas(bmp).drawRect(p + 8f * unit, p + 18f * unit, w - p - 8f * unit, h - p + 8f * unit, paint)
                shadowBitmap = bmp; shadowKey = key
            }
            val fly = coverFly?.fly ?: 1f
            val e = (fly * 6f * resources.displayMetrics.density).toInt()
            val pad = shadowPx * (0.62f + 0.38f * fly)   // paused: a tight shadow close to the page
            shadowDest.set(Math.round(shadowPx - e / 2f - pad), Math.round(shadowPx - e - pad), Math.round(width - shadowPx + e / 2f + pad), Math.round(height - shadowPx + pad))
            shadowPaint.alpha = (255 * (0.7f + 0.3f * fly)).toInt()
            canvas.drawBitmap(bmp, null, shadowDest, shadowPaint)
        }

        /** Hifi Fusion 26/27: the picture (and the Hi-Res logo) grow upwards round the bottom edge of the cover. */
        private fun growCanvas(canvas: android.graphics.Canvas) {
            if (shadowPx <= 0) return
            val side = (width - 2 * shadowPx).toFloat()
            val e = (coverFly?.fly ?: 1f) * 6f * resources.displayMetrics.density
            if (side > 0f && e > 0f) { val sc = (side + e) / side; canvas.scale(sc, sc, width / 2f, (height - shadowPx).toFloat()) }
        }
        override fun onDrawForeground(canvas: android.graphics.Canvas) {
            val save = canvas.save()
            growCanvas(canvas)
            super.onDrawForeground(canvas)
            canvas.restoreToCount(save)
        }

        private val clip = android.graphics.Path()
        override fun onDraw(canvas: android.graphics.Canvas) {
            if (shadowPx > 0 && drawable != null) drawShadow(canvas)
            clip.reset()
            clip.addRoundRect(android.graphics.RectF(shadowPx.toFloat(), shadowPx.toFloat(), (width - shadowPx).toFloat(), (height - shadowPx).toFloat()), radiusPx, radiusPx, android.graphics.Path.Direction.CW)
            val save = canvas.save()
            growCanvas(canvas)
            canvas.clipPath(clip)
            super.onDraw(canvas)
            canvas.restoreToCount(save)
        }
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
        DarkBackdropDrawable(lightTheme).also {
            if (UiMode.mono) it.classicBitmap = playerCoverBitmap ?: classicStartBitmap else { it.bitmap = darkBackdropBitmap; it.veil = backdropVeil() }
            darkDrawables.add(it)
        }

    /** Called with the cover that is on screen (or null when the track has none); repaints every Classic backdrop. */
    private fun updateDarkBackdrop(source: android.graphics.Bitmap?) {
        if (UiMode.mono) {
            if (source != null && source === darkBackdropSource?.get()) return
            darkBackdropSource = source?.let { java.lang.ref.WeakReference(it) }
            saveClassicCoverToDisk(source)
            return
        }
        if (source != null && source === darkBackdropSource?.get() && darkBackdropBitmap != null) return
        darkBackdropSource = source?.let { java.lang.ref.WeakReference(it) }
        darkBackdropBitmap = source?.let { softCoverForBackdrop(it) }
        darkDrawables.forEach { it.bitmap = darkBackdropBitmap }
        saveBackdropToDisk(darkBackdropBitmap)
    }

    /** Hifi 2.67: keeps the last cover (max 900 px, JPEG) for the next start, written off the main thread; removed when the track has no cover. */
    private fun saveClassicCoverToDisk(source: android.graphics.Bitmap?) {
        val small = try {
            source?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }?.let { b ->
                val k = minOf(1f, 900f / maxOf(b.width, b.height))
                android.graphics.Bitmap.createScaledBitmap(b, maxOf(1, (b.width * k).toInt()), maxOf(1, (b.height * k).toInt()), true)
            }
        } catch (_: Throwable) { null }
        val file = java.io.File(filesDir, "last_cover.jpg")
        Thread {
            try {
                if (small == null) file.delete()
                else java.io.FileOutputStream(file).use { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 88, it) }
            } catch (_: Throwable) { }
        }.start()
    }

    /**
     * Classic theme page background: the softened cover filling the screen (centre-crop), a black veil so the
     * page reads as "semi black".
     */
    private class DarkBackdropDrawable(private val light: Boolean) : android.graphics.drawable.Drawable() {
        var bitmap: android.graphics.Bitmap? = null
            set(value) { field = value; tintedVeil = BackdropBlur.veilColor(value, light); invalidateSelf() }
        private var tintedVeil = if (light) 0xD0FFFFFF.toInt() else 0xD0000000.toInt()   // Hifi 2.50: neutral, tinted by the cover only when it is colourful   // Hifi 2.8: Light veil is stronger over a mostly black cover
        var classicBitmap: android.graphics.Bitmap? = null
            set(value) { field = value; invalidateSelf() }
        private val classicMask = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_IN) }
        var veil: Int = 0xB3000000.toInt()
            set(value) { field = value; invalidateSelf() }
        private val bitmapPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        private val srcRect = android.graphics.Rect()
        private val gradientPaint = android.graphics.Paint(android.graphics.Paint.DITHER_FLAG)
        private var gradientKey = 0L

        override fun draw(canvas: android.graphics.Canvas) {
            val b = bounds
            if (b.width() <= 0 || b.height() <= 0) return
            if (UiMode.mono) {   // Hifi 2.61: Classic = solid theme colour; the colourless cover with the Now Playing fade sits at the top of every page
                canvas.drawColor(if (light) BackdropBlur.CLASSIC_LIGHT else BackdropBlur.CLASSIC_DARK)
                classicBitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 }?.let { bmp ->
                    val w = b.width().toFloat()
                    val top = b.top.toFloat()
                    // Hifi 2.73 classic 13: bigger cover band: it reaches down to the top of the progress bar (CLASSIC_BAND_FRACTION of the page height)
                    // instead of one screen width; the cover is scaled up (centre-crop) and the fade (same share of the band) ends at the progress.
                    val bandH = (b.height() * CLASSIC_BAND_FRACTION).coerceAtLeast(w)
                    val bottom = top + bandH
                    val k = maxOf(w / bmp.width, bandH / bmp.height)
                    val sw = (w / k).toInt().coerceIn(1, bmp.width); val sh = (bandH / k).toInt().coerceIn(1, bmp.height)
                    val sx = (bmp.width - sw) / 2; val sy = (bmp.height - sh) / 2
                    val save = canvas.saveLayer(b.left.toFloat(), top, b.left + w, bottom, null)
                    bitmapPaint.colorFilter = bandTone(light)
                    canvas.drawBitmap(bmp, android.graphics.Rect(sx, sy, sx + sw, sy + sh), android.graphics.RectF(b.left.toFloat(), top, b.left + w, bottom), bitmapPaint)
                    bitmapPaint.colorFilter = null
                    classicMask.shader = BackdropBlur.fadeShader(top, bottom, NowPlayingCoverView.BOTTOM_FADE)
                    canvas.drawRect(b.left.toFloat(), top, b.left + w, bottom, classicMask)
                    canvas.restoreToCount(save)
                }
            }
            if (UiMode.mono) return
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
            if (UiMode.round && bitmap?.isRecycled == false) {   // Fusion 8: TINT = surface on top, darkened / lightened accent at the bottom
                val key = (tintedVeil.toLong() shl 32) or ((b.width() and 0xFFFF).toLong() shl 16) or (b.height() and 0xFFFF).toLong()
                if (key != gradientKey) { gradientKey = key; gradientPaint.shader = BackdropBlur.tintGradient(b.left.toFloat(), b.top.toFloat(), b.width().toFloat(), b.height().toFloat(), tintedVeil, light, false) }
                canvas.drawRect(b, gradientPaint)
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

        var hiRes = false
        /** Hifi Fusion II: y of the bottom of the info text, in this view's coordinates (BLUR puts the Hi-Res logo level with it). */
        var infoTextBottomProvider: (() -> Float?)? = null
        var infoTopProvider: (() -> Float?)? = null   // TINT: the Hi-Res logo sits above the two info lines
        // Hifi Fusion 26: play / pause animation (state in the activity: CoverFly)
        var coverFly: CoverFly? = null
        var positionProvider: (() -> Float)? = null
        private var lastFrame = 0L
        private val flyListener: () -> Unit = { startSpin(); invalidate() }
        private val frame = Runnable { tick() }
        private fun spinWanted() = UiMode.round && coverFly?.playing == true && isAttachedToWindow && visibility == VISIBLE && windowVisibility == VISIBLE
        private fun startSpin() { if (spinWanted() && lastFrame == 0L) { lastFrame = android.os.SystemClock.uptimeMillis(); postOnAnimation(frame) } }
        private fun tick() {
            if (!spinWanted()) { lastFrame = 0L; return }
            lastFrame = android.os.SystemClock.uptimeMillis()
            invalidate()
            postDelayed(frame, 50L)   // Fusion 29: ~20 redraws a second, so the slow turn is smoother
        }
        override fun onAttachedToWindow() { super.onAttachedToWindow(); coverFly?.add(flyListener); startSpin() }
        override fun onDetachedFromWindow() { coverFly?.remove(flyListener); removeCallbacks(frame); lastFrame = 0L; super.onDetachedFromWindow() }
        override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); if (visibility == VISIBLE) startSpin() else { removeCallbacks(frame); lastFrame = 0L } }
        override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView, visibility); if (visibility == VISIBLE) startSpin() else { removeCallbacks(frame); lastFrame = 0L } }
        /** [bottom of the cover box, alpha, translationY, side] in this view's coordinates (Tint only); null = nothing to draw. */
        var discState: (() -> FloatArray?)? = null
        private val badge = HiResBadgeDrawable(context)
        private val badgeRect = android.graphics.Rect()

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
        private fun drawDisc(canvas: android.graphics.Canvas, bmp: android.graphics.Bitmap, coverBottom: Float, coverSide: Float) {
            val d = resources.displayMetrics.density
            val w = width.toFloat()
            // Simplified Fusion 18: 5dp smaller round the same centre (the hole stays), so the bottom is level with the text of the info line
            val full = w * 0.611f
            val radius = full - 5f * d
            val cx = w * 0.2475f
            val bottom = coverBottom   // Hifi Fusion 23: the disc ends exactly where the square cover used to end (above the title)
            val cy = bottom - radius
            val hole = 44f * d           // Simplified Fusion 19: the black spindle clamp (was a 54dp see-through hole)
            val clear = 62f * d          // clear plastic up to the stacking ring
            val hub = 80f * d            // mirror band up to where the print starts
            val key = bottom * 10000f + w
            if (discBitmap !== bmp || discKey != key) {
                discBitmap = bmp; discKey = key
                // the whole picture sits on the visible part of the disc (screen top to disc bottom, ending at the disc's right edge)
                val sq = minOf(bmp.width, bmp.height)
                val k = 2f * radius / sq   // Hifi Fusion 26: the picture is centred on the disc centre, so it turns round its own middle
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
            canvas.rotate((((positionProvider?.invoke() ?: 0f).toLong() % SPIN_MS).toFloat() / SPIN_MS) * 360f, cx, cy)   // one fixed speed, taken from the song position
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
            if (hiRes) {   // Hifi Fusion 23: same height as on the square cover (bottom-right of its box), right edge on the 20dp side gap
                val box = w * 0.7f; val inset = box * 0.04f   // as Simplified Fusion: on the right, above the two info lines
                val right = w - SEEK_SIDE_PAD_DP * d + inset
                badgeRect.set(Math.round(right - box), 0, Math.round(right), Math.round((infoTopProvider?.invoke() ?: (coverBottom - 8f * d)) - 6f * d + inset))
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


        private val squarePaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)
        private val squareClip = android.graphics.Path()
        private val srcSq = android.graphics.Rect()
        private val dstSq = android.graphics.RectF()
        private val sqShadowPaint = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG or android.graphics.Paint.DITHER_FLAG)
        private val sqShadowDest = android.graphics.RectF()
        private var sqShadow: android.graphics.Bitmap? = null
        private var sqShadowKey = 0L

        /** Hifi Fusion 31: CLASSIC cover (square, drop shadow, play / pause growth, Hi-Res logo) drawn in the page cover view. */
        private fun drawSquare(canvas: android.graphics.Canvas, bmp: android.graphics.Bitmap, st: FloatArray) {
            val d = resources.displayMetrics.density
            val halo = st[9]
            val l = st[4] + halo; val t = st[5] + halo; val r = st[6] - halo; val b = st[0] - halo
            val side = r - l
            if (side <= 0f) return
            val fly = coverFly?.fly ?: 1f
            val e = fly * 6f * d
            if (halo > 0f) {   // soft shadow, blurred once into a quarter-size bitmap (mask filters do not work on the hardware canvas)
                val full = (side + 2f * halo).toInt()
                val w = full / 4
                if (w > 0) {
                    val key = (full.toLong() shl 16) or st[8].toLong()
                    var sb = sqShadow
                    if (sb == null || key != sqShadowKey) {
                        val unit = halo / 4f / 32f; val p = halo / 4f
                        sb = android.graphics.Bitmap.createBitmap(w, w, android.graphics.Bitmap.Config.ARGB_8888)
                        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = st[8].toInt() shl 24
                            maskFilter = android.graphics.BlurMaskFilter((16f * unit).coerceAtLeast(1f), android.graphics.BlurMaskFilter.Blur.NORMAL)
                        }
                        android.graphics.Canvas(sb).drawRect(p + 8f * unit, p + 18f * unit, w - p - 8f * unit, w - p + 8f * unit, paint)
                        sqShadow = sb; sqShadowKey = key
                    }
                    val pad = halo * (0.62f + 0.38f * fly)   // paused: a tight shadow close to the page
                    sqShadowDest.set(l - e / 2f - pad, t - e - pad, r + e / 2f + pad, b + pad)
                    sqShadowPaint.alpha = (255 * (0.7f + 0.3f * fly)).toInt()
                    canvas.drawBitmap(sb, null, sqShadowDest, sqShadowPaint)
                }
            }
            dstSq.set(l - e / 2f, t - e, r + e / 2f, b)   // playing = bigger upwards, the bottom edge stays
            val sq = minOf(bmp.width, bmp.height)
            srcSq.set((bmp.width - sq) / 2, (bmp.height - sq) / 2, (bmp.width - sq) / 2 + sq, (bmp.height - sq) / 2 + sq)
            val rad = st[7]
            val save = canvas.save()
            squareClip.reset(); squareClip.addRoundRect(dstSq, rad, rad, android.graphics.Path.Direction.CW)
            canvas.clipPath(squareClip)
            canvas.drawBitmap(bmp, srcSq, dstSq, squarePaint)
            if (hiRes) {
                badge.setBounds(Math.round(dstSq.left), Math.round(dstSq.top), Math.round(dstSq.right), Math.round(dstSq.bottom))
                badge.draw(canvas)
            }
            canvas.restoreToCount(save)
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            if (UiMode.classic) {   // Hifi Fusion 23: TINT = the cover as a CD (from Simplified Fusion); Fusion 31: CLASSIC square drawn here too
                val bmp = bitmap?.takeIf { !it.isRecycled && it.width > 0 && it.height > 0 } ?: return
                val st = discState?.invoke() ?: return
                if (st[3] <= 0f) return
                if (UiMode.mono) { drawSquare(canvas, bmp, st); return }
                val save = if (st[1] < 0.99f) canvas.saveLayerAlpha(0f, 0f, width.toFloat(), height.toFloat(), (st[1] * 255f).toInt().coerceIn(0, 255)) else canvas.save()
                canvas.translate(0f, st[2])
                drawDisc(canvas, bmp, st[0], st[3])
                canvas.restoreToCount(save)
                return
            }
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
            bitmapPaint.colorFilter = if (classicUi) bandTone(light) else null
            canvas.drawBitmap(bmp, null, dstRect, bitmapPaint)
            // Hifi 1.46: much softer fade: it starts earlier (the lower 50% of the cover) and follows a smootherstep curve with many stops,
            // so there is no visible start or end of the gradient.
            val fadeNow = PAUSED_FADE + (BOTTOM_FADE - PAUSED_FADE) * (coverFly?.fly ?: 1f)   // Hifi Fusion 26: paused = the fade reaches up to the cover's upper part
            val start = 1f - fadeNow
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
            if (hiRes) {   // Hifi Fusion II (Simplified Fusion 16): right edge on the side gap, bottom level with the text of the info line
                val textBottom = infoTextBottomProvider?.invoke() ?: return
                val d = resources.displayMetrics.density
                val box = w * 0.7f; val inset = box * 0.04f
                val right = w - SEEK_SIDE_PAD_DP * d + inset
                badgeRect.set(Math.round(right - box), 0, Math.round(right), Math.round(textBottom + inset))
                badge.bounds = badgeRect
                badge.draw(canvas)
            }
        }

        companion object {
            const val BOTTOM_FADE = 0.40f  // share of the cover height used to fade its bottom into the blur
            const val PAUSED_FADE = 0.88f  // BLUR, paused
            private const val SPIN_MS = 200000L   // TINT: one turn of the disc per ~3.3 minutes (Fusion 27: a little faster than the 5 minutes of Simplified Fusion)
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

    /** Fusion II 55: horizontal strip that follows the finger smoothly and then always settles on whole cells (snap per album); a flick moves at most one page (4 cells). */
/** Fusion II 58: an ImageView that, in TINT, draws its picture as a circle itself (centre-crop, anti-aliased) without clipping the view, so a badge in the corner of the box stays visible. Other modes: plain ImageView. */
private open class CircleArt(context: Context) : ImageView(context) {
    private val circle = UiMode.round
    private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    private val m = android.graphics.Matrix()
    private var shaderFor: android.graphics.Bitmap? = null
    private var shader: android.graphics.BitmapShader? = null
    override fun onDraw(canvas: android.graphics.Canvas) {
        val bmp = (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
        if (!circle || bmp == null || bmp.isRecycled || width <= 0 || height <= 0) { super.onDraw(canvas); return }
        if (shaderFor !== bmp) { shader = android.graphics.BitmapShader(bmp, android.graphics.Shader.TileMode.CLAMP, android.graphics.Shader.TileMode.CLAMP); shaderFor = bmp }
        val s = maxOf(width.toFloat() / bmp.width, height.toFloat() / bmp.height)
        m.setScale(s, s); m.postTranslate((width - bmp.width * s) / 2f, (height - bmp.height * s) / 2f)
        shader!!.setLocalMatrix(m)
        paint.shader = shader
        canvas.drawCircle(width / 2f, height / 2f, minOf(width, height) / 2f, paint)
    }
}

private class CoverStrip(context: Context, private val cell: Int, private val visibleCells: Int, private val onMoved: () -> Unit) : android.widget.HorizontalScrollView(context) {
    private var vt: android.view.VelocityTracker? = null
    private var anim: android.animation.ValueAnimator? = null
    init {
        overScrollMode = OVER_SCROLL_NEVER
        isHorizontalScrollBarEnabled = false
        isHorizontalFadingEdgeEnabled = false   // Fusion II 56: flat cut at the edges (no fade)
        addView(LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }, ViewGroup.LayoutParams(-2, -1))
    }
    // Fusion II 56: the strip is cut flat at its own 4-cover window (without padding a scroll view does not clip, so the hidden covers showed over the whole width)
    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { super.onSizeChanged(w, h, oldw, oldh); clipBounds = android.graphics.Rect(0, 0, w, h) }
    override fun fling(velocityX: Int) { /* no free fling: the snap below decides where it stops */ }
    override fun onScrollChanged(l: Int, t: Int, oldl: Int, oldt: Int) { super.onScrollChanged(l, t, oldl, oldt); onMoved() }
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN) { anim?.cancel(); vt?.recycle(); vt = android.view.VelocityTracker.obtain() }
        vt?.addMovement(ev)
        val r = super.dispatchTouchEvent(ev)
        if (ev.actionMasked == android.view.MotionEvent.ACTION_UP || ev.actionMasked == android.view.MotionEvent.ACTION_CANCEL) {
            vt?.computeCurrentVelocity(1000)
            snap(vt?.xVelocity ?: 0f)
            vt?.recycle(); vt = null
        }
        return r
    }
    private fun snap(vx: Float) {
        val count = (getChildAt(0) as? LinearLayout)?.childCount ?: 0
        val maxIndex = maxOf(0, count - visibleCells)
        val base = Math.round(scrollX / cell.toFloat())
        val projected = (scrollX - vx * 0.10f) / cell
        val target = Math.round(projected).coerceIn(base - visibleCells, base + visibleCells).coerceIn(0, maxIndex)
        val to = target * cell
        if (to == scrollX) return
        anim?.cancel()
        anim = android.animation.ValueAnimator.ofInt(scrollX, to).apply {
            duration = (320 + 70 * Math.abs(target - base)).toLong().coerceAtMost(620L)   // Fusion II 56: a little longer and softer
            interpolator = android.view.animation.PathInterpolator(0.2f, 0.7f, 0.15f, 1f)    // quick start (takes over from the finger), very soft landing
            addUpdateListener { scrollTo(it.animatedValue as Int, 0) }
            start()
        }
    }
}

private class QueueStageRow(val title: String, val info: String, val artist: String, val album: String)

    /**
     * Hifi Fusion II 34: the queue as ONE picture at the place of the old title block. The playing track is the big first row (title / artist / album, as big as the
     * old title block), the next tracks follow directly under it, small, fading out toward the progress bar. Fusion II 110: the picture can be dragged (snaps per row) and a row tapped to play it. When the playing track
     * changes, p moves (700 ms, Simplified ease): the row that was playing shrinks and slides up out of the picture, the next row grows into the big place.
     * Blur: left, level with the word Queue; Tint / White / Black: centred.
     */
    private inner class QueueStageView(context: Context) : View(context) {
        private var rows: List<QueueStageRow> = emptyList()
        private var p = 0f              // the row that is "playing" in the picture (a fraction while it glides)
        private var playing = -1
        private var glide: android.animation.ValueAnimator? = null
        private var glideGoal = Float.NaN
        private var clearMs = -1f
        private var clearAnim: android.animation.ValueAnimator? = null
        private val paint = android.text.TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        private val fadePaint = android.graphics.Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT) }
        private val boldFace = Typeface.create("sans-serif", Typeface.BOLD)
        private val normalFace = Typeface.create("sans-serif", Typeface.NORMAL)
        private val dens get() = resources.displayMetrics.density
        private val spx get() = resources.displayMetrics.scaledDensity

        // Fusion II 110: s = the row at the top of the picture (a fraction while dragged / gliding); p stays the playing row (it alone gives the size and the gap)
        private var s = 0f
        var onPick: (Int) -> Unit = { }
        private var scrollAnim: android.animation.ValueAnimator? = null
        private var vt: android.view.VelocityTracker? = null
        private var downX = 0f
        private var downY = 0f
        private var lastY = 0f
        private var downTop = 0f
        private var dragging = false
        private var moving = false      // the finger caught a moving list: the lift is not a tap
        private var touching = false
        private val hits = ArrayList<Triple<Int, Float, Float>>()
        private val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
        private val goHome = Runnable { if (playing >= 0) scrollSmooth(playing.toFloat(), 620L) }

        init { isFocusable = false }

        private fun weightOf(j: Int) = maxOf(0f, 1f - Math.abs(j - p))
        private fun gap(): Float = dp(STAGE_GAP_DP).toFloat()
        private fun step(k: Int): Float = rowH(weightOf(k)) + gap() * (weightOf(k) + weightOf(k + 1))
        private fun maxTop(): Float = maxOf(rows.size - 2, playing, 0).toFloat()

        private fun scrollSmooth(to: Float, ms: Long) {
            scrollAnim?.cancel()
            if (s == to) return
            scrollAnim = android.animation.ValueAnimator.ofFloat(s, to).apply {
                duration = ms
                interpolator = android.view.animation.PathInterpolator(0.2f, 0.7f, 0.15f, 1f)   // as the mini cover strip
                addUpdateListener { s = it.animatedValue as Float; invalidate() }
                start()
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (rows.isEmpty()) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (clearMs >= 0f) return false
                    parent?.requestDisallowInterceptTouchEvent(true)
                    removeCallbacks(goHome)
                    moving = scrollAnim?.isRunning == true || glide?.isRunning == true
                    scrollAnim?.cancel()
                    if (glide?.isRunning == true) { glide?.cancel(); p = glideGoal }
                    touching = true; dragging = false
                    downX = event.x; downY = event.y; lastY = event.y
                    if (s < 0f) s = 0f
                    downTop = s
                    vt?.recycle(); vt = android.view.VelocityTracker.obtain(); vt?.addMovement(event)
                    invalidate()
                }
                MotionEvent.ACTION_MOVE -> {
                    vt?.addMovement(event)
                    if (!dragging && Math.abs(event.y - downY) > slop) { dragging = true; lastY = event.y }
                    if (dragging) {
                        val dy = event.y - lastY
                        lastY = event.y
                        s = (s - dy / step(Math.floor(s.toDouble()).toInt())).coerceIn(0f, maxTop())
                        invalidate()
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    touching = false
                    vt?.addMovement(event)
                    vt?.computeCurrentVelocity(1000)
                    val vy = vt?.yVelocity ?: 0f
                    vt?.recycle(); vt = null
                    val tap = event.actionMasked == MotionEvent.ACTION_UP && !dragging && !moving &&
                        Math.abs(event.x - downX) <= slop && Math.abs(event.y - downY) <= slop
                    val hit = if (tap) hits.firstOrNull { event.y >= it.second && event.y < it.third }?.first else null
                    if (hit != null && hit != playing) { performClick(); onPick(hit) }
                    else if (hit != null) { if (playing >= 0) scrollSmooth(playing.toFloat(), 450L) }
                    else {
                        val projected = s - (if (dragging) vy * 0.10f / step(Math.floor(s.toDouble()).toInt()) else 0f)
                        val base = Math.round(downTop)
                        val target = Math.round(projected).coerceIn(base - 3, base + 3).coerceIn(0, maxTop().toInt())
                        scrollSmooth(target.toFloat(), (320L + 70L * Math.abs(target - base)).coerceAtMost(620L))
                        if (playing >= 0 && target != playing) postDelayed(goHome, 5000L)
                    }
                }
            }
            return true
        }

        override fun performClick(): Boolean = super.performClick()

        override fun onDetachedFromWindow() { removeCallbacks(goHome); super.onDetachedFromWindow() }

        fun setData(newRows: List<QueueStageRow>, newPlaying: Int, snap: Boolean) {
            val changed = newPlaying != playing || newRows.size != rows.size
            rows = newRows
            playing = newPlaying
            val goal = if (newPlaying < 0) -1f else newPlaying.toFloat()
            if (snap || newPlaying < 0) { removeCallbacks(goHome); scrollAnim?.cancel(); glide?.cancel(); glideGoal = goal; p = goal; s = goal; invalidate(); return }
            if (glide?.isRunning == true && glideGoal == goal) { invalidate(); return }
            if (p == goal && !changed) { glideGoal = goal; s = s.coerceAtMost(maxTop()); invalidate(); return }   // the user may be looking further down
            val last = (newRows.size - 1).coerceAtLeast(0).toFloat()
            val from = p.coerceIn(0f, last)
            val fromTop = s.coerceIn(0f, last)
            removeCallbacks(goHome)
            scrollAnim?.cancel()
            glide?.cancel()
            glideGoal = goal
            if (touching) { dragging = true; downTop = goal }
            glide = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 700L
                interpolator = android.view.animation.PathInterpolator(0.3f, 0.4f, 0.2f, 1f)
                addUpdateListener { val t = it.animatedValue as Float; p = from + (goal - from) * t; s = fromTop + (goal - fromTop) * t; invalidate() }
                start()
            }
        }

        /** the rows after the playing one slide out to the right, one after the other; then [done] */
        fun playClear(done: () -> Unit) {
            val after = rows.size - 1 - playing
            if (playing < 0 || after <= 0) { done(); return }
            val shown = minOf(after, 6)
            val total = (shown - 1) * 30f + 180f
            clearAnim?.cancel()
            clearAnim = android.animation.ValueAnimator.ofFloat(0f, total).apply {
                duration = total.toLong() + 20L
                interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener { clearMs = it.animatedValue as Float; invalidate() }
                addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) { clearMs = -1f; done() }
                })
                start()
            }
        }

        private fun lineH(bold: Boolean, sizeSp: Float): Float {
            paint.typeface = if (bold) boldFace else normalFace
            paint.textSize = sizeSp * spx
            val fm = paint.fontMetrics
            return fm.descent - fm.ascent
        }

        /** Fusion II 68: every row is drawn at ONE size (title 13sp, info line 9.5sp) and only scaled: the playing row (w = 1) is 1.3 x, all the others (w = 0) 1 x, same zoom for every row below it. */
        private fun rowScale(w: Float) = 1f + 0.3f * w
        private fun baseRowH(): Float = 4f * dens + lineH(true, 13f) + 1f * dens + lineH(false, 9.5f) + 5f * dens
        private fun rowH(w: Float): Float = baseRowH() * rowScale(w)

        private fun put(c: android.graphics.Canvas, str: String, x: Float, base: Float, avail: Float, color: Int, a: Float) {
            if (a <= 0.01f || str.isEmpty()) return
            paint.textAlign = if (UiMode.classic) android.graphics.Paint.Align.CENTER else android.graphics.Paint.Align.LEFT
            paint.color = color
            paint.alpha = (Color.alpha(color) * a.coerceIn(0f, 1f)).toInt()
            val t = android.text.TextUtils.ellipsize(str, paint, avail, android.text.TextUtils.TruncateAt.END)
            c.drawText(t, 0, t.length, x, base, paint)
        }

        private fun drawRow(c: android.graphics.Canvas, r: QueueStageRow, y: Float, w: Float, x: Float, avail: Float, a: Float) {
            val d = dens
            // Fusion II 68: lyrics-like: the other rows are grey (the second colour), the playing row is white and bigger. The text is always shortened for the BIGGEST size (never under the clear x / arrow),
            // so it does not change while the row grows or shrinks: the picture is only scaled, nothing is re-measured per frame.
            val reserve = dp(36).toFloat()
            val availBase = (avail - (if (UiMode.classic) 2f else 1f) * reserve) / rowScale(1f)
            c.save(); c.translate(x, y); c.scale(rowScale(w), rowScale(w))
            var cy = 4f * d
            paint.typeface = boldFace; paint.textSize = 13f * spx
            var fm = paint.fontMetrics
            put(c, r.title, 0f, cy - fm.ascent, availBase, mixColors(MUTED, WHITE, w), a)
            cy += (fm.descent - fm.ascent) + 1f * d
            paint.typeface = normalFace; paint.textSize = 9.5f * spx
            fm = paint.fontMetrics
            put(c, r.info, 0f, cy - fm.ascent, availBase, MUTED, a * (0.7f + 0.3f * w))
            c.restore()
        }

        override fun onDraw(canvas: android.graphics.Canvas) {
            val wd = width.toFloat(); val ht = height.toFloat()
            val d = dens
            val side = dp(SEEK_SIDE_PAD_DP).toFloat()
            val avail = wd - 2f * side
            val x = if (UiMode.classic) wd / 2f else side
            if (rows.isEmpty()) {
                paint.typeface = normalFace; paint.textSize = 13f * spx
                put(canvas, "The queue is empty. Add an album from the Albums page.", x, 8f * d - paint.fontMetrics.ascent, avail, MUTED, 1f)
                return
            }
            val n = rows.size
            val layer = canvas.saveLayer(0f, 0f, wd, ht, null)
            val top = s
            val k = Math.floor(top.toDouble()).toInt()
            val f = top - k
            var i = maxOf(k, 0)
            var y = if (k >= 0) -f * step(k) else 0f
            hits.clear()
            var bigIndex = -1
            var bigY = 0f
            var bigX = 0f
            var bigA = 1f
            while (i < n && y < ht) {
                val wi = weightOf(i)
                val h = rowH(wi)
                var a = 1f
                if (i == k && k >= 0 && f > 0f) a *= (1f - f)                  // the row leaving at the top fades
                var dx = 0f
                if (clearMs >= 0f && i > playing && playing >= 0) {
                    val t = ((clearMs - (i - playing - 1) * 30f) / 180f).coerceIn(0f, 1f)
                    val e = 1f - (1f - t) * (1f - t)
                    dx = e * wd; a *= (1f - e)
                }
                if (a > 0.3f) hits.add(Triple(i, y - gap() * wi, y + h + gap() * wi))
                if (i == playing && y > 1f) { bigIndex = i; bigY = y; bigX = dx; bigA = a }   // below the top: drawn after the fade, so it stays clear
                else {
                    canvas.save(); canvas.translate(dx, 0f)
                    drawRow(canvas, rows[i], y, wi, x, avail, a)
                    canvas.restore()
                }
                y += h + gap() * (wi + weightOf(i + 1))
                i++
            }
            // Fusion II 37: the bottom of the picture fades out softly (the 3rd row is half in the fade)
            val fade = dp(44).toFloat()
            fadePaint.shader = android.graphics.LinearGradient(0f, ht - fade, 0f, ht, intArrayOf(0x00000000, 0x80000000.toInt(), -0x1000000), floatArrayOf(0f, 0.4f, 1f), android.graphics.Shader.TileMode.CLAMP)
            canvas.drawRect(0f, ht - fade, wd, ht, fadePaint)
            canvas.restoreToCount(layer)
            if (bigIndex >= 0) {
                val h = rowH(weightOf(bigIndex))
                canvas.save(); canvas.translate(bigX, 0f)
                drawRow(canvas, rows[bigIndex], bigY, weightOf(bigIndex), x, avail, bigA * ((ht - bigY) / h).coerceIn(0f, 1f))
                canvas.restore()
            }
        }
    }

    /** Hifi Fusion II: the (empty) list of the queue rows; it lives in the queue section at the bottom of Now Playing (see makePlayerPanel). */
    private fun makeQueueRows() {
        queueRowsSig = Int.MIN_VALUE
        queueStage = QueueStageView(this)
        queueStage.onPick = { position ->
            val queue = playbackQueue.filter { it in tracks.indices }
            if (position in queue.indices) playTrackAt(queue[position], true, playbackQueue, null, position)
        }
    }

    /** Hifi 1.38: builds the Album mini player (one unit with the Album tab). */
    private fun makeMiniPlayer() {
        val mini = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            // Hifi 1.36: same background as the floating windows (Setting, album options), 12dp corners; the Album list fades softly behind it (as in 1.20).
            themed { background = RippleDrawable(rippleTint(0x0E), floatingBackground(), null) }   // Hifi 2.73 classic 12: very faint touch ripple on the mini player card (was 0x30)
            isClickable = true
            isFocusable = true
            setOnClickListener { slideToPage("player", true) }   // Hifi 2.73 classic 114: touching the mini player brings Now Playing in sliding up
        }
        queueMiniArt = CircleArt(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            themed { background = shape(ART, coverR(8)) }
            roundCorners(coverR(8))
            contentDescription = "Currently playing artwork"
        }
        mini.addView(queueMiniArt, LinearLayout.LayoutParams(dp(52), dp(52)))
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
        miniInfo.addView(queueMiniProgress, LinearLayout.LayoutParams(-1, dp(if (UiIcons.classic) 2 else 3)).apply { topMargin = dp(7) })
        mini.addView(miniInfo, LinearLayout.LayoutParams(0, -2, 1f))
        queueMiniPlayView = ImageView(this).apply {
            setPadding(dp(8), dp(8), dp(8), dp(8))
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            themed { imageTintList = ColorStateList.valueOf(accentColor) }
            setImageResource(if (player?.isPlaying == true) UiIcons.pick(R.drawable.ic_pause_s) else UiIcons.pick(R.drawable.ic_play_s))
            contentDescription = if (player?.isPlaying == true) "Pause" else "Play"
            isClickable = true
            isFocusable = true
            themed { background = RippleDrawable(rippleTint(0x1A), shape(Color.TRANSPARENT, 15), null) }   // Hifi 2.73 classic 12: faint (was 0x55)
            setOnClickListener { togglePlayback() }
        }
        mini.addView(queueMiniPlayView, LinearLayout.LayoutParams(dp(44), dp(48)))
        // The mini player lives on the Album page, at the bottom (see show()).
        queueMiniHost = FrameLayout(this).apply {
            setPadding(dp(16), 0, dp(16), bottomInsetPx + dp(8))
            visibility = View.GONE
            addView(mini, FrameLayout.LayoutParams(-1, -2))
            addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop) post { updateBottomFade() }
            }
        }
        updateQueueMiniPlayer()
    }

    /** Hifi 1.36: the mini player is not part of the queue view any more, so the queue has no animation for it (kept as an empty hook). */
    @Suppress("UNUSED_PARAMETER")
    private fun updateQueueMiniPlayer() {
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
            scanMusicFolder(uri); show("library"); return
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
            if (::queueStage.isInitialized) renderQueueRows()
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
        show("library")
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
        // Fusion II 106: the album page ends 40dp above the real mini player, so a short album (5 tracks) can be scrolled clear of it; the grid keeps 88dp
        val miniRoom = queueMiniHost?.height?.takeIf { it > bottomInsetPx }?.minus(bottomInsetPx) ?: dp(76)
        libraryPanel.setPadding(dp(16), dp(5), dp(16), if (openAlbum != null) miniRoom + dp(40) else dp(88))
        if (openAlbum != null) {
            albumRows.clipChildren = true; albumRows.clipToPadding = true; libraryPanel.clipChildren = true; libraryPanel.clipToPadding = true   // Hifi 2.73 classic 90: only the grid needs unclipped parents (the 3-dot ripple)
            val album = openAlbum
            val entries = groupedAlbums[album].orEmpty().sortedWith(compareBy<IndexedValue<Track>> { it.value.trackNumber }.thenBy { it.value.title.lowercase(Locale.ROOT) })
            val albumArtist = entries.groupingBy { it.value.artist }.eachCount().maxByOrNull { it.value }?.key.orEmpty()
            val queueIndices = entries.map { it.index }
            val pageW = if (albumRows.width > 0) albumRows.width else resources.displayMetrics.widthPixels - dp(32)
            val gridCover = ((pageW - dp(14)) / 2 - dp(6)) * 13 / 10   // Hifi 2.73 classic 82: the grid cover size + 30% (classic 80/81: exactly the grid size)
            val bigCover = CircleArt(this).apply {
                clipToOutline = true; outlineProvider = android.view.ViewOutlineProvider.BOUNDS
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(ART, coverR(10))
                roundCorners(coverR(10))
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
                    handler.postDelayed({ goBackFromAlbum(false) }, 130L)   // the grid is back once Now Playing is up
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
            val cover = object : CircleArt(this) {
                override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(widthMeasureSpec, widthMeasureSpec)
            }.apply {
                clipToOutline = true; outlineProvider = android.view.ViewOutlineProvider.BOUNDS   // Hifi 2.73 classic 90: a centre-cropped cover never draws outside its square, whatever the parents clip
                scaleType = ImageView.ScaleType.CENTER_CROP
                background = shape(ART, coverR(10))
                roundCorners(coverR(10))
                contentDescription = "Artwork $album"
            }
            applyAlbumHiResBadge(cover, entries.map { it.value })
            cell.addView(cover, LinearLayout.LayoutParams(-1, -2))
            val dots = ImageView(this).apply {
                setImageResource(UiIcons.pick(R.drawable.ic_more_vert))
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
        val cover = CircleArt(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; themed { background = shape(ART, coverR(8)) } }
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
        val addQueue = plusButton { addToQueue(entry.index) }.apply { contentDescription = "Add ${t.title} to queue" }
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
            m.bars.setBarColor(trackAccent)
            m.bars.playing = current && playing
            m.title.setTextColor(if (current) trackAccent else WHITE)
            m.number.setTextColor(if (current) trackAccent else MUTED)
            // Build 2.10: the queue's "x" is grey except on the selected track, where it keeps the accent.
            m.action?.let { tintAction(it, if (current) trackAccent else ACTION_GREY) }
            m.row.background = shape(if (current) selectedHighlight() else Color.TRANSPARENT, 12)
        }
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
        val bars = EqualizerView(this, trackAccent).apply { visibility = View.INVISIBLE }
        row.addView(bars, LinearLayout.LayoutParams(dp(16), dp(14)).apply { rightMargin = dp(2) })
        val addQueue = plusButton { addToQueue(entry.index) }.apply { contentDescription = "Add ${t.title} to queue" }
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
            if (::queueStage.isInitialized) renderQueueRows()
            recordDiagnostic("AUTO_NEXT_ALBUM_QUEUED album=" + tracks[toAdd.first()].album + " tracks=" + toAdd.size + " userQueued=" + queuedByUser + " playlist=" + playbackOrder.size)
            return count
        } catch (e: Exception) {
            recordDiagnostic("AUTO_NEXT_ALBUM_FAILED", e)
            return -1
        }
    }

    /** Hifi Fusion II 13: the queue list = the live playlist. Returns true when the list was rebuilt from it. */
    private fun syncOrderFromPlayer(exo: ExoPlayer): Boolean {
        return try {
            val byUri = HashMap<String, Int>(tracks.size * 2)
            tracks.forEachIndexed { i, t -> byUri[t.uri.toString()] = i }
            val inPlayer = (0 until exo.mediaItemCount).mapNotNull { i -> byUri[exo.getMediaItemAt(i).mediaId] }
            if (inPlayer.isEmpty() || inPlayer == playbackOrder) false else {
                playbackOrder = inPlayer
                playbackQueue = inPlayer.toList()
                persistQueueState()
                if (::queueStage.isInitialized) renderQueueRows()
                recordDiagnostic("QUEUE_RESYNC_FROM_PLAYER size=" + inPlayer.size)
                true
            }
        } catch (e: Exception) { false }
    }

    private fun attachPlaybackListener(exo: ExoPlayer, initialTrack: Track) {
        playerListener?.let { try { exo.removeListener(it) } catch (_: Exception) { } }
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val uri = mediaItem?.localConfiguration?.uri
                val mediaId = mediaItem?.mediaId
                fun positionInOrder() = playbackOrder.indexOfFirst { index ->
                    tracks.getOrNull(index)?.let { it.uri == uri || it.uri.toString() == mediaId } == true
                }
                var itemPosition = positionInOrder()
                if (itemPosition < 0 && syncOrderFromPlayer(exo)) itemPosition = positionInOrder()   // a track that plays but is not in the list: the list is rebuilt from the live playlist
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
                    if (::queueStage.isInitialized) renderQueueRows()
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
        if (::queueStage.isInitialized) renderQueueRows()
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
        val wait = AuxMode.lockSeconds()
        if (wait > 0) {
            playView.setImageDrawable(countIcon(wait))
            playView.contentDescription = "Changing DAC mode, $wait seconds"
            playView.imageTintList = ColorStateList.valueOf(playIconTint)
            return
        }
        val playing = isPlaying ?: try { player?.isPlaying == true } catch (_: Exception) { false }
        updateAlbumPlayingMarks(playing)
        playView.setImageResource(if (playing) UiIcons.pick(R.drawable.ic_pause_24) else UiIcons.pick(R.drawable.ic_play_24))
        if (UiIcons.classic) {   // Fusion II 99: Classic: only the PLAY triangle sits 4dp to the right (optical centre); the PAUSE bars stay exactly centred
            val c = PLAY_ICON_PAD_DP_CLASSIC
            val shift = if (playing) 0 else 4
            if (playView.paddingLeft != dp(c + shift)) playView.setPadding(dp(c + shift), dp(c), dp(c - shift), dp(c))
        }
        playView.contentDescription = if (playing) "Pause" else "Play"
        playView.imageTintList = ColorStateList.valueOf(playIconTint)   // Hifi 2.31
        coverFly.setPlaying(playing)   // Hifi Fusion 26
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

    /** Fusion II 105: the seconds left of a DAC mode change, shown in place of the play icon. */
    private fun countIcon(n: Int): android.graphics.drawable.Drawable {
        val bitmap = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 72f; textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true
        }
        android.graphics.Canvas(bitmap).drawText(n.toString(), 48f, 48f - (paint.ascent() + paint.descent()) / 2f, paint)
        return android.graphics.drawable.BitmapDrawable(resources, bitmap)
    }

    private val dacCountdown = object : Runnable {
        override fun run() {
            syncPlaybackIcon()
            if (AuxMode.lockSeconds() > 0) handler.postDelayed(this, 200L)
        }
    }

    private fun togglePlayback() {
        val wait = AuxMode.lockSeconds()
        if (wait > 0) {
            android.widget.Toast.makeText(this, "Changing DAC mode: wait $wait s", android.widget.Toast.LENGTH_SHORT).show()
            return
        }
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
            classicStartBitmap = null
            if (UiMode.mono) darkDrawables.forEach { it.classicBitmap = bitmap }
            updateClassicCover()
                        // Classic theme: the cover is softened and darkened behind every page instead of recolouring them.
            updateDarkBackdrop(bitmap)
            applyAccent(key?.let { accentCache[it] } ?: AlbumAccent.from(bitmap))   // Hifi 2.1
            // Colour comes from the cover that is on screen. A provisional thumbnail is sampled but not remembered.
            applyPlayerPalette(DARK_SURFACE)
            if (provisional) return
            if (prepared) updatePlaybackNotification(try { player?.isPlaying == true } catch (_: Exception) { false })
        } else {
            playerCoverBitmap = null; playerCoverView?.bitmap = null; classicStartBitmap = null; darkDrawables.forEach { it.classicBitmap = null }; updateClassicCover(); artPlaceholder.visibility = View.VISIBLE; artPlaceholder.text = "NO COVER ART"; artPlaceholder.background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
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
        playerCoverView?.let { it.hiRes = hires; it.invalidate() }
        if (::queueMiniArt.isInitialized) queueMiniArt.foreground = if (hires) HiResBadgeDrawable(this, dp(11).toFloat(), flush = UiMode.round) else null
        if (prepared) updatePlaybackNotification(try { player?.isPlaying == true } catch (_: Exception) { false })
    }

    /** Build 2.31: persistent badge for each cached album/track cover, independent of the currently playing song. */
    private fun applyTrackHiResBadge(target: ImageView, track: Track) {
        target.foreground = if ((track.bitDepth ?: 0) >= 24) HiResBadgeDrawable(this, flush = UiMode.round) else null
    }

    private fun applyAlbumHiResBadge(target: ImageView, albumTracks: List<Track>) {
        target.foreground = if (albumTracks.any { (it.bitDepth ?: 0) >= 24 }) HiResBadgeDrawable(this, flush = UiMode.round) else null
    }

    /**
     * Build 1.61: the info line under the progress bar. It says what really reaches the native DIRECT output:
     * the source (rate / bit depth read from the file header) and the PCM that the decoder handed to the output.
     * BIT-PERFECT is only shown when the output is the DIRECT track, the rate is unchanged and the depth is not reduced.
     */
    private fun refreshAudioInfo() {
        updateHiResBadges()
        if (!::audioInfoInline.isInitialized) return
        val srcRate = sourceRate
        val srcBits = sourceBits
        val sourceKhz = srcRate?.let { String.format(Locale.US, "%.1f", it / 1000f) } ?: "?"
        val direct = prepared && player != null && DirectOutputState.active
        val jack = wiredJackConnected()
        // Hifi 2.57: Light uses deeper green / orange (the bright Dark ones had almost no contrast on the pale Light backdrop);
        // the grey part (headset / speaker) is the same MUTED grey as the rest of the info text in both themes (it was the Dark grey in Light).
        val green = readableSignal(if (lightTheme) 0xFF1FBF63.toInt() else 0xFF5BD98C.toInt())   // Hifi 2.73 classic 21: Light green a bit more vivid (5BD98C was too pale on pure white); Dark unchanged
        val orange = readableSignal(0xFFFFA040.toInt())   // same orange as the unmatched rows of LOG AUDIO PATH
        val grey = MUTED
        // Build 2.0: row 1 = file type + source -> output (no headset / speaker here).
        // Row 2 = route verdict + headset / speaker + a grey note about the data. Both rows are one line and scroll when too long.
        var verdict: String
        val color: Int
        if (!direct) {
            verdict = "● DIRECT OUTPUT NOT ACTIVE"
            color = orange
        } else {
            val outRate = DirectOutputState.rate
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
        // Hifi Fusion II (as Simplified): ONE line = verdict (BIT-PERFECT or NOT BIT-PERFECT, coloured) • source rate (→ output rate when it differs) • headset / speaker.
        // The MD5 verdict is in the audio path log (list icon of the queue header).
        // Fusion II 107: on the G6 jack, LG's audio HAL sends the 44.1 kHz family to the DAC at the 48 kHz family rate (seen in the HAL log:
        // 44.1 -> 48, 88.2 -> 96), although the Android side is DIRECT at the source rate. So it is not called bit-perfect.
        val halRate = if (direct && jack && srcRate != null && srcRate >= 44100 && srcRate % 11025 == 0) srcRate / 147 * 160 else 0
        val shortVerdict = if (halRate != 0 && color == green) "● DIRECT" else if (color == green) "● BIT-PERFECT" else "● NOT BIT-PERFECT"
        val verdictColor = if (halRate != 0 && color == green) readableSignal(if (lightTheme) 0xFF1E88E5.toInt() else 0xFF6EC6FF.toInt()) else color   // Fusion II 108: DIRECT = light blue (deeper on the light theme)
        // Fusion II 109: every verdict shows "source -> output". Jack + DIRECT: the DAC rate (44.1 family converted by the HAL, others unchanged).
        // Built-in speaker or not DIRECT: the phone runs at 48 kHz. Bluetooth / USB: the app cannot know the rate, so only the source is shown.
        val external = !jack && try {
            audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET
            }
        } catch (_: Exception) { false }
        val outRateNow = when {
            srcRate == null || external -> 0
            halRate != 0 -> halRate
            jack && direct -> DirectOutputState.rate
            else -> 48000
        }
        val rateText = if (outRateNow > 0) sourceKhz + " → " + String.format(Locale.US, "%.1f", outRateNow / 1000f) + " kHz" else "$sourceKhz kHz"
        val oneLine = android.text.SpannableString(shortVerdict + (if (UiMode.round) "\n• " else " • ") + rateText + " • " + (if (!jack) "Speaker" else when (AuxMode.mode(this)) { AuxMode.AUX -> "AUX"; AuxMode.HIGH -> "HIGH-Z"; else -> "Headset" }))
        oneLine.setSpan(android.text.style.ForegroundColorSpan(verdictColor), 0, shortVerdict.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        oneLine.setSpan(android.text.style.ForegroundColorSpan(grey), shortVerdict.length, oneLine.length, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        audioInfoInline.text = oneLine
        audioInfoInline.isSelected = true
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



    private fun show(which: String) {
        val previousPage = currentPage
        currentPage = which
        if (::headerTitle.isInitialized) headerTitle.text = ""   // Hifi 1.51: no "Now Playing" title on Now Playing (the icons stay)
        headerGear?.visibility = if (which == "player") View.VISIBLE else View.GONE   // Fusion II 45: the three dots (Setting) belong to Now Playing only
        updateHeaderHeight()
        updateHeaderBack()
        if (which == "library" && previousPage != "library") restoreListScroll()
        // All pages share the cover-coloured surface; the system bars follow it.
        applySystemBars()
        if (which != "player" && tabsPaletteDirty) retintPages() else if (which != "player" && playerRetintPending) retintPages(2)
        playerPanel.visibility = if (which == "player") View.VISIBLE else View.GONE
        playerCoverView?.visibility = if (which == "player") View.VISIBLE else View.GONE
        libraryPanel.visibility = if (which == "library") View.VISIBLE else View.GONE
        queueMiniHost?.visibility = if (which == "library") View.VISIBLE else View.GONE   // the mini player only lives on Album
        songsPanel.visibility = if (which == "songs") View.VISIBLE else View.GONE
        settingsPanel.visibility = if (which == "settings" || which == "audio" || which == "file") View.VISIBLE else View.GONE
        updateBottomFade()
    }

    private fun miniProgressDrawable() = RoundedProgressDrawable(if (lightTheme) LIGHT_PROGRESS_TRACK_GREY else DARK_PROGRESS_TRACK, accentColor, dp(if (UiIcons.classic) 2 else 3), progressEnd)

    /**
     * Hifi 1.38: Album: the list fades softly (as in 1.20) only behind the mini player card, toward the page backdrop: starts 24dp above
     * the card; Hifi 1.80: the fade keeps going under the card and through the navigation-bar area, fully gone at the middle of the navigation bar (Hifi 1.81; 1.80: bottom edge). The top is a plain cut under the header.
     * Distances are measured from the bottom of the screen.
     */
    private fun updateBottomFade() {
        val hostH = queueMiniHost?.height?.takeIf { it > 0 } ?: (dp(76) + bottomInsetPx)
        scrollFadeHost?.configureFade(currentPage == "library", hostH + dp(24), bottomInsetPx / 2)   // Hifi 1.81: fully gone at the middle of the navigation bar (1.80: at the bottom edge; 1.79: middle of the mini player card)
    }

    private fun selectedHighlight(): Int = withAlpha(trackAccent, 0x33)

    /** Hifi 3.0 blur 5: Blur's own text glyph buttons ("+" and "x") in the lists. */
    private fun iconAction(label: String, click: () -> Unit) = text(label, 20f, WHITE, true).apply {
        gravity = Gravity.CENTER
        circleRipple()
        isClickable = true; isFocusable = true; setOnClickListener { click() }
    }
    /** Hifi 2.73 classic 48: icon button using one of the user's own icons (add to queue "+", queue remove "x"). */
    private fun iconImageAction(icon: Int, click: () -> Unit) = ImageView(this).apply {
        setImageResource(icon)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(dp(14) + halfDp(), dp(10), dp(14) + halfDp(), dp(10))   // Hifi 2.73 classic 122: plus and x 1 dp smaller (track rows, queue)
        circleRipple()
        setColorFilter(ACTION_GREY)
        isClickable = true; isFocusable = true; setOnClickListener { click() }
    }
    /** Fusion 3: "+" / "x" = Classic's own icon pictures in Classic mode, Blur's text glyphs otherwise. */
    private fun plusButton(click: () -> Unit): View = if (UiIcons.classic) iconImageAction(R.drawable.ic_plus, click)
        else iconAction("+", click).apply { textSize = 22f; setTextColor(ACTION_GREY) }
    private fun removeButton(click: () -> Unit): View = if (UiIcons.classic) iconImageAction(R.drawable.ic_x, click)
        else iconAction("×", click).apply { textSize = 22f }
    private fun tintAction(v: View, colour: Int) { if (v is ImageView) v.setColorFilter(colour) else (v as? TextView)?.setTextColor(colour) }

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

    private var queueClearBtn: View? = null
    private var suggestKey = ""
    private var suggestAll: List<Int> = emptyList()   // Fusion II 52: ALL other albums (first track of each), in the stable pseudo-random order; the covers show 4 of them per page
    private var queueCoverStrip: CoverStrip? = null
    private var coverCells: List<ImageView> = emptyList()
    private var coverLoaded = BooleanArray(0)
    private var clearAnimating = false
    private fun onClearChip() {
        val n = playbackQueue.count { it in tracks.indices }
        if (n <= 1) Toast.makeText(this, "Nothing to clear.", Toast.LENGTH_SHORT).show() else clearQueueNow()
    }
    /** Fusion II 34: clear the queue list: the next rows slide out to the right one after the other, then the list is emptied; the playing track stays. */
    private fun clearQueueNow() {
        if (clearAnimating || !::queueStage.isInitialized) return
        clearAnimating = true
        queueStage.playClear { clearAnimating = false; clearQueueDone() }
    }

    private fun clearQueueDone() {
        playbackQueue = if (currentIndex in tracks.indices) listOf(currentIndex) else emptyList()
        playbackOrder = playbackQueue
        // the live playlist must hold the same: otherwise the old tracks keep playing without being in the list
        try {
            player?.let { exo ->
                val cur = exo.currentMediaItemIndex
                if (cur in 0 until exo.mediaItemCount) {
                    if (cur + 1 < exo.mediaItemCount) exo.removeMediaItems(cur + 1, exo.mediaItemCount)
                    if (cur > 0) exo.removeMediaItems(0, cur)
                }
            }
        } catch (e: Exception) { recordDiagnostic("QUEUE_CLEAR_PLAYLIST_FAILED", e) }
        persistQueueState()
        renderQueueRows(snap = true)
        Toast.makeText(this, "Queue cleared.", Toast.LENGTH_SHORT).show()
    }

    private var relayoutQueue: () -> Unit = { }

    /** Hifi Fusion II: position of the playing track in the queue (the k-th occurrence when a track is queued twice), -1 when it is not in it. */
    private fun playingQueuePos(queue: List<Int>): Int {
        if (currentIndex !in tracks.indices) return -1
        var occ = 0
        val p = player
        if (p != null) {
            val uri = tracks[currentIndex].uri.toString()
            for (i in 0 until minOf(p.currentMediaItemIndex, p.mediaItemCount)) if (p.getMediaItemAt(i).mediaId == uri) occ++
        }
        val hits = queue.indices.filter { queue[it] == currentIndex }
        if (hits.isEmpty()) return -1
        return hits[occ.coerceAtMost(hits.size - 1)]
    }

    /** Hifi Fusion II: the whole queue; the playing track sits just above the top cut (the title above already shows it); a new track makes the list glide up (Simplified). */

    /** Fusion II 55: one cover cell (hold = the Album options window, a tap does nothing). Shape: Blur rounded, Classic square, Tint circle. */
    private fun makeCoverCell(n: Int): ImageView = CircleArt(this).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        isClickable = true; isFocusable = false; isHapticFeedbackEnabled = false
        setOnLongClickListener {
            val ti = suggestAll.getOrNull(n)
            if (ti != null && ti in tracks.indices) {
                val t = tracks[ti]
                val idx = tracks.indices.filter { tracks[it].folder == t.folder }
                val albumName = t.album.orEmpty().ifBlank { t.folder }
                val artistName = t.artist.orEmpty()
                showAlbumOptions(t.folder, idx, this, albumLabel(artistName, albumName), aboveAnchor = true, onAddToQueue = { addAlbumToQueue(idx, t.folder, "", albumName, artistName) })
            }
            true
        }
        if (UiMode.round) background = shape(LINE, 999) else setBackgroundColor(LINE)
        clipToOutline = !UiMode.round   // TINT: CircleArt draws the circle itself, so the dot in the corner stays
        // Fusion II 58 (all modes): Fusion II 59: the Hi-Res logo (Fusion II 61: no minimum size = 12% of the cover width, the same proportion as the logo on the 4x2 widget cover) in its usual place: flush in the corner of the box in Tint, normal margin in Blur / Classic
        suggestAll.getOrNull(n)?.let { ti -> tracks.getOrNull(ti)?.folder }?.let { f -> if (f in hiResFolders()) foreground = HiResBadgeDrawable(this@MainActivity, flush = UiMode.round, extraMarginPx = if (UiMode.classic) 0f else dp(2).toFloat()) }   // Fusion II 62: BLUR = the logo moves 2dp inward, out of the rounded corner of the small cover
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) {
                when {
                    UiMode.round -> o.setOval(0, 0, v.width, v.height)
                    UiMode.classic -> o.setRect(0, 0, v.width, v.height)
                    else -> o.setRoundRect(0, 0, v.width, v.height, dp(9).toFloat())
                }
            }
        }
    }

    private var hiResFoldersCache: Set<String>? = null
    private var hiResFoldersFor = -1
    private fun hiResFolders(): Set<String> {
        if (hiResFoldersFor != tracks.size || hiResFoldersCache == null) { hiResFoldersCache = tracks.filter { (it.bitDepth ?: 0) >= 24 }.map { it.folder }.toSet(); hiResFoldersFor = tracks.size }
        return hiResFoldersCache!!
    }

    /** Fusion II 55: builds the strip for the current suggestion list (new playing album = new list, back at the start). */
    private fun rebuildCoverCells() {
        val strip = queueCoverStrip ?: return
        val box = strip.getChildAt(0) as? LinearLayout ?: return
        box.removeAllViews()
        coverCells = suggestAll.indices.map { n -> makeCoverCell(n).also { box.addView(it, LinearLayout.LayoutParams(dp(COVER_TRIO_DP), dp(COVER_TRIO_DP)).apply { rightMargin = dp(16) }) } }
        coverLoaded = BooleanArray(suggestAll.size)
        strip.scrollTo(0, 0)
        loadVisibleCovers()
    }

    /** Fusion II 55: only the covers near the visible window get their picture (the list can hold hundreds of albums). */
    private fun loadVisibleCovers() {
        val strip = queueCoverStrip ?: return
        val first = strip.scrollX / dp(COVER_TRIO_DP + 16)
        for (n in maxOf(0, first - 1)..minOf(suggestAll.size - 1, first + 6)) {
            if (coverLoaded[n]) continue
            val ti = suggestAll[n]
            if (ti in tracks.indices) { loadArtworkInto(coverCells[n], tracks[ti]); coverLoaded[n] = true }
        }
    }

    private fun renderQueueRows(snap: Boolean = false) {
        if (!::queueStage.isInitialized) return
        updateQueueMiniPlayer()
        queueRowsSig = playbackQueue.hashCode() * 31 + tracks.size * 7 + currentIndex
        val queue = playbackQueue.filter { it in tracks.indices }
        val playingPos = playingQueuePos(queue)
        val rows = queue.map { trackIndex ->
            val track = tracks[trackIndex]
            val fileType = track.uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }?.uppercase(Locale.ROOT).orEmpty()
            val parts = listOf(formatRate(fileType, track.sampleRate), track.year.orEmpty(), track.artist).filter { it.isNotBlank() }
            QueueStageRow(track.title, parts.joinToString(" • "), track.artist.orEmpty(), track.album.orEmpty())
        }
        queueStage.setData(rows, playingPos, snap)
        // Fusion II 45: the three small covers = suggestions of OTHER albums (never the playing album); stable for one album, different for the next
        run {
            val curFolder = tracks.getOrNull(currentIndex)?.folder
            val key = (curFolder ?: "") + "|" + tracks.size
            if (key != suggestKey) {
                suggestKey = key
                val firstOf = LinkedHashMap<String, Int>()
                for ((i, t) in tracks.withIndex()) if (!firstOf.containsKey(t.folder)) firstOf[t.folder] = i
                suggestAll = firstOf.filterKeys { it != curFolder }.values.toList().shuffled(java.util.Random((curFolder ?: "").hashCode().toLong()))
                rebuildCoverCells()
            }
        }
    }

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



    /** Fusion II 47: the whole queue as a floating window (ported from the old Hifi queue window): tap a row = play it, x = remove, CLEAR = clear all; opens with the up arrow under the clear x. */
    private var queueFloatDialog: AlertDialog? = null
    private fun openQueueFloat(anchor: View?) {
        if (queueFloatDialog?.isShowing == true) return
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
        header.addView(text("PLAYBACK QUEUE", 12f, MUTED, true).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), 0, 0, 0) }, LinearLayout.LayoutParams(0, dp(38), 1f))
        header.addView(action("CLEAR", false) { dialog.dismiss(); onClearChip() }, LinearLayout.LayoutParams(dp(82), dp(36)))
        panel.addView(header, LinearLayout.LayoutParams(-1, -2))
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            clipToPadding = false; isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            isVerticalScrollBarEnabled = true
            addView(box, ViewGroup.LayoutParams(-1, -2))
        }
        panel.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(10) })
        var lastSig = Int.MIN_VALUE
        var playingRowView: View? = null
        fun fill() {
            box.removeAllViews()
            queuePlayingMarks.clear()
            playingRowView = null
            val queue = playbackQueue.filter { it in tracks.indices }
            if (queue.isEmpty()) { box.addView(text("The queue is empty. Add an album from the Albums tab.", 13f, MUTED, false)); return }
            val playingPos = playingQueuePos(queue)
            for (position in queue.indices) {
                val trackIndex = queue[position]
                val track = tracks[trackIndex]
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(5), dp(4), dp(5))
                    isClickable = true; isFocusable = true
                    rowRipple()
                    setOnClickListener { dialog.dismiss(); playTrackAt(trackIndex, true, playbackQueue, null, position); if (currentPage != "player") showPlayerAnimated() }
                }
                val numberView = text((position + 1).toString(), 13f, MUTED, false).apply { gravity = Gravity.CENTER }
                row.addView(numberView, LinearLayout.LayoutParams(dp(34), -2))
                val details = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), 0, dp(4), 0) }
                val titleView = text(track.title, 13f, WHITE, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }
                details.addView(titleView)
                val fileType = track.uri.lastPathSegment?.substringAfterLast('.', "")?.takeIf { it.length in 2..5 }?.uppercase(Locale.ROOT).orEmpty()
                val parts = listOf(formatRate(fileType, track.sampleRate), track.year.orEmpty(), track.artist).filter { it.isNotBlank() }
                if (parts.isNotEmpty()) details.addView(text(parts.joinToString(" • "), 11f, MUTED, false).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
                row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
                val bars = EqualizerView(this, trackAccent).apply { visibility = View.INVISIBLE }
                row.addView(bars, LinearLayout.LayoutParams(dp(16), dp(14)).apply { rightMargin = dp(2) })
                val remove = removeButton {
                    if (position == playingPos) Toast.makeText(this, "The currently playing track cannot be removed from the active queue.", Toast.LENGTH_SHORT).show()
                    else { playbackQueue = queue.toMutableList().also { it.removeAt(position) }; playbackOrder = playbackQueue; persistQueueState(); lastSig = Int.MIN_VALUE; renderQueueRows() }
                }.apply { tintAction(this, ACTION_GREY); contentDescription = "Remove ${track.title} from queue" }
                row.addView(remove, LinearLayout.LayoutParams(dp(40), dp(36)))
                box.addView(row, LinearLayout.LayoutParams(-1, -2))
                queuePlayingMarks.add(AlbumRowMark(trackIndex, row, numberView, titleView, bars, remove, queue.subList(0, position).count { it == trackIndex }))
                if (position == playingPos) playingRowView = row
            }
            updateAlbumPlayingMarks(try { player?.isPlaying == true } catch (_: Exception) { false })
        }
        // the playing track always stands at the TOP of the window (the list has room below its end for that); a new track makes the list glide there (700 ms, the Simplified ease)
        box.setPadding(0, 0, 0, dp(6))   // Fusion II 51: the list ends at its last track (no extra room); the playing track stands at the top whenever the list is long enough
        var scrollAnim: android.animation.ValueAnimator? = null
        fun goToPlaying(animate: Boolean) {
            scroll.post {
                val target = (playingRowView?.top ?: 0).minus(dp(2)).coerceIn(0, maxOf(0, box.height - scroll.height))
                scrollAnim?.cancel()
                if (!animate || Math.abs(scroll.scrollY - target) < dp(4)) { scroll.scrollTo(0, target); return@post }
                scrollAnim = android.animation.ValueAnimator.ofInt(scroll.scrollY, target).apply {
                    duration = 700L; interpolator = android.view.animation.PathInterpolator(0.3f, 0.4f, 0.2f, 1f)
                    addUpdateListener { scroll.scrollTo(0, it.animatedValue as Int) }
                    start()
                }
            }
        }
        val watch = object : Runnable {
            override fun run() {
                if (!dialog.isShowing) return
                val q = playbackQueue.filter { it in tracks.indices }
                val sig = q.hashCode() * 31 + currentIndex * 7 + playingQueuePos(q)
                if (sig != lastSig) { val first = lastSig == Int.MIN_VALUE; lastSig = sig; fill(); goToPlaying(!first && scroll.scrollY > 0) }
                handler.postDelayed(this, 400L)
            }
        }
        lastSig = playbackQueue.filter { it in tracks.indices }.let { q -> q.hashCode() * 31 + currentIndex * 7 + playingQueuePos(q) }
        fill(); goToPlaying(false)
        dialog.setView(panel)
        dialog.setOnDismissListener { queuePlayingMarks.clear(); handler.removeCallbacks(watch); if (queueFloatDialog === dialog) queueFloatDialog = null }
        queueFloatDialog = dialog
        panel.visibility = View.INVISIBLE
        dialog.window?.setWindowAnimations(R.style.G6WindowAnim)
        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setLayout(floatingWindowWidth(), windowH)
        dialog.window?.setDimAmount(0.55f)
        popIn(panel, anchor)
        handler.postDelayed(watch, 400L)
    }

    private fun showAlbumOptions(album: String, indices: List<Int>, anchor: View? = null, label: String = album, allIndices: List<Int>? = null,
                                 others: List<Triple<String, String, Track>> = emptyList(), aboveAnchor: Boolean = false, onAddToQueue: (() -> Unit)? = null) {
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
                if (UiIcons.classic) {   // Classic's own icons and sizes
                    val pic = if (icon == R.drawable.ic_play_outline) R.drawable.ic_play_outline else R.drawable.ic_plus
                    addView(ImageView(this@MainActivity).apply { setImageResource(pic); setColorFilter(WHITE); scaleType = ImageView.ScaleType.FIT_CENTER; if (pic == R.drawable.ic_plus) setPadding(halfDp(), halfDp(), halfDp(), halfDp()) }, LinearLayout.LayoutParams(dp(14), dp(14)))
                    addView(text(label, 14f, WHITE, true).apply { setPadding(dp(12), 0, 0, 0) })
                } else {
                    // ported from simplified 42/44: the rounded icon family of the player (filled rounded triangle like the play button; "+" = the "x" turned 45 degrees, same stroke), 16dp
                    addView(ImageView(this@MainActivity).apply {
                        setImageResource(if (icon == R.drawable.ic_play_outline) R.drawable.ic_play_s else R.drawable.ic_plus_24)
                        scaleType = ImageView.ScaleType.FIT_CENTER
                        setColorFilter(WHITE); themed { setColorFilter(WHITE) }
                    }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(10) })
                    addView(text(label, 14f, WHITE, true))
                }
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
                    val mini = object : CircleArt(this) {
                        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) = super.onMeasure(widthMeasureSpec, widthMeasureSpec)
                    }.apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = shape(ART, coverR(8))
                        roundCorners(coverR(8))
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
        if (aboveAnchor && anchor != null) {   // Fusion II 49: held cover = the window stands just above the cover row (bottom edge 24dp over the cover), not in the middle of the screen
            val loc = IntArray(2); anchor.getLocationOnScreen(loc)
            dialog.window?.let { w ->
                w.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                val at = w.attributes; at.y = resources.displayMetrics.heightPixels - loc[1] + dp(24); w.attributes = at   // rough place first, corrected by the real size below
            }
            panel.post { panel.post {
                val pl = IntArray(2); panel.getLocationOnScreen(pl)
                val delta = (pl[1] + panel.height) - (loc[1] - dp(24))
                if (Math.abs(delta) > dp(2)) dialog.window?.let { w -> val at = w.attributes; at.y += delta; w.attributes = at }
            } }
        }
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
            background = RippleDrawable(rippleTint(0x30), shape(if (primary) withAlpha(trackAccent, 0xCC) else LINE, 14), null)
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
            if (UiIcons.classic) {
                val pic = if (primary) R.drawable.ic_play_outline else R.drawable.ic_plus
                addView(ImageView(this@MainActivity).apply { setImageResource(pic); setColorFilter(WHITE); scaleType = ImageView.ScaleType.FIT_CENTER; if (!primary) setPadding(halfDp(), halfDp(), halfDp(), halfDp()) }, LinearLayout.LayoutParams(dp(13), dp(13)))
                addView(text(label, 13f, WHITE, true).apply { setPadding(dp(12), 0, 0, 0) })
            } else {
                // ported from simplified 44: same rounded icons as the options window (play triangle / plus = turned x), 16dp
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(if (primary) R.drawable.ic_play_s else R.drawable.ic_plus_24)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setColorFilter(WHITE); themed { setColorFilter(WHITE) }
                }, LinearLayout.LayoutParams(dp(16), dp(16)).apply { rightMargin = dp(10) })
                addView(text(label, 14f, WHITE, true))
            }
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
    /** Fusion 4: Classic mode = square covers (as Classic); Blur and Tint keep the rounded ones. */
    private fun coverR(radiusDp: Int) = if (UiIcons.classic) 0 else if (UiMode.round) 999 else radiusDp   // Fusion II 58: TINT = circle covers (999 = more than half, the drawable clamps it)
    private fun View.roundCorners(radiusDp: Int) {
        if (UiMode.round) { clipToOutline = false; return }   // Fusion II 58: TINT covers are drawn as circles by CircleArt itself, so the Hi-Res logo in the corner is not cut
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
    /** ported from simplified 22: "FLAC 44.1 kHz" (format, then the rate; the scan stores the rate once, so a saved library is scanned again one time). */
    private fun formatRate(type: String, rate: Int?): String {
        val k = if (rate != null && rate >= 1000) String.format(Locale.US, "%.1f", rate / 1000f) + " kHz" else ""
        return listOf(type, k).filter { it.isNotBlank() }.joinToString(" ")
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density + .5f).toInt()
    /** Hifi 2.73 classic 122: half a dp in pixels; used as padding on both sides so a plus / x icon becomes 1 dp smaller (the layout and the text beside it stay where they are). */
    private fun halfDp() = Math.round(resources.displayMetrics.density * 0.5f)

    /**
     * Hifi 1.35: ONE background for every floating window (Setting, long-press on an album) and for the mini player card: the page surface
     * mixed 12% toward the ink colour, solid, 24dp corners. It follows the theme because callers re-apply it through themed {}.
     */
    /**
     * Hifi 3.0 blur 18 (rule from simplified 10): ONE soft colour for every floating window, the album page buttons and the mini player = the page colour (the veil over the
     * blurred cover, opaque) with [FLOAT_ACCENT] of the accent colour mixed in. A gentle step away from the background in both themes (was: Dark = the darkened cover colour, Light =
     * a pastel of it, which was sometimes much stronger than the page and sometimes the same).
     */
    private var floatCacheBitmap: android.graphics.Bitmap? = null
    private var floatCacheLight = false
    private var floatCacheVeil = 0
    private fun pageVeilOpaque(): Int {
        val b = darkBackdropBitmap
        if (b !== floatCacheBitmap || floatCacheLight != lightTheme || floatCacheVeil == 0) {
            floatCacheBitmap = b; floatCacheLight = lightTheme
            floatCacheVeil = BackdropBlur.veilColor(b, lightTheme) or 0xFF000000.toInt()
        }
        return floatCacheVeil
    }
    private fun floatingColor(): Int = if (UiMode.round) mixColors(veilSurface(), accentColor, 0.14f) or 0xFF000000.toInt() else if (UiMode.mono) (if (lightTheme) mixColors(playerSurface, playerInk, 0.12f) else BackdropBlur.windowDark()) else mixColors(pageVeilOpaque(), accentColor, FLOAT_ACCENT) or 0xFF000000.toInt()
    private fun floatingBackground() = shape(floatingColor(), 16)

    /** Hifi 1.23: floating windows (Setting, long-press on an album) are as wide as the mini player card: screen minus 16dp on each side. */
    private fun floatingWindowWidth() = resources.displayMetrics.widthPixels - dp(32)

    /** Hifi 1.5: header row above the page: title on the left; Album shows the gear. Hifi 2.0: the dark/light icons on Now Playing are removed. */
    private fun makeHeaderBar(statusInset: Int): FrameLayout {
        // The bar's own top padding is the status-bar inset; children are NOT offset again (that clipped them in 1.4).
        val bar = FrameLayout(this).apply { setPadding(0, statusInset, 0, 0); setBackgroundColor(Color.TRANSPARENT); clipChildren = false; clipToPadding = false }
        headerBar = bar; headerInset = statusInset
        bar.translationZ = dp(1).toFloat()   // Fusion II 62: drawn above the page under it, so the lower edge of the dots ripple is not covered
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
            setImageResource(UiIcons.pick(R.drawable.ic_more_vert))   // Fusion II 45: Setting = the three dots of Simplified Fusion (round for Blur / Tint, square for the Classic looks), top right of Now Playing
            contentDescription = "Setting"
            scaleType = ImageView.ScaleType.CENTER
            themed { imageTintList = ColorStateList.valueOf(WHITE) }
            circleRipple()
            isClickable = true; isFocusable = true
            setOnClickListener { openSettingsWindow(this) }
            visibility = View.GONE
        }
        headerGear = gear
        bar.addView(gear, FrameLayout.LayoutParams(dp(34), dp(34), Gravity.END or Gravity.TOP).apply { rightMargin = dp(SEEK_SIDE_PAD_DP) - dp(15); topMargin = dp(12) })   // Fusion II 46: the dots 8dp lower (centre 21 -> 29dp under the status bar)   // the three marks end on the 20dp side gap of the player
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
        // Hifi Fusion II: the four looks in two rows: BLUR | TINT, then WHITE (Classic) | BLACK (Classic dark); a change restarts the app (playback stays paused at the same spot)
        panel.addView(text("THEME", 12f, MUTED, true).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), 0, 0, 0) },
            LinearLayout.LayoutParams(-1, dp(38)))
        val modes = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        listOf(listOf("BLUR" to UiMode.BLUR, "TINT" to UiMode.ROUND), listOf("WHITE" to UiMode.CLASSIC, "BLACK" to UiMode.BLACK)).forEachIndexed { rowNo, pair ->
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
        // Fusion II 101 / 102: pick the Quad DAC path, weakest to strongest: the phone's own detection, AUX (HeadsetState 3), high impedance (2)
        panel.addView(text("DAC MODE", 12f, MUTED, true).apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(4), 0, 0, 0) },
            LinearLayout.LayoutParams(-1, dp(38)))
        val dac = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("NORMAL" to AuxMode.NORMAL, "AUX" to AuxMode.AUX, "HIGH-Z" to AuxMode.HIGH).forEachIndexed { col, (label, m) ->
            if (col > 0) dac.addView(View(this), LinearLayout.LayoutParams(dp(8), 1))
            dac.addView(action(label, AuxMode.mode(this) == m) {
                val from = AuxMode.mode(this)
                if (from != m) {
                    // Fusion II 103: the headphone volume can only be lowered while the headset is in, so no stronger mode without it
                    if (AuxMode.isStronger(from, m) && !AuxMode.wiredConnected(this)) {
                        android.widget.Toast.makeText(this, "Plug in the headset first, then choose $label", android.widget.Toast.LENGTH_LONG).show()
                        return@action
                    }
                    // Fusion II 102: the output level changes with the mode, so playback is paused first and started again by hand
                    player?.let { p -> if (p.playWhenReady) { PauseWatch.markUser(); try { p.pause() } catch (_: Exception) { }; syncPlaybackIcon(false) } }
                    val volume = AuxMode.lowerVolume(this, from, m)   // turned down BEFORE the stronger path is switched on
                    AuxMode.set(this, m)
                    refreshAudioInfo()
                    handler.removeCallbacks(dacCountdown)
                    handler.post(dacCountdown)
                    dialog.dismiss()
                    android.widget.Toast.makeText(this, if (volume != null) "$label: volume $volume. Wait 5 s" else "$label selected. Wait 5 s", android.widget.Toast.LENGTH_LONG).show()
                }
            }, LinearLayout.LayoutParams(0, dp(40), 1f))
        }
        panel.addView(dac, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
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
        val toLibrary = target == "library"
        val v = pageContentView
        val token = ++pageAnimToken
        v?.animate()?.cancel()
        queueMiniHost?.animate()?.cancel()
        playerCoverView?.animate()?.cancel()
        v?.let { it.translationX = 0f; it.alpha = 1f; it.translationY = 0f }
        playerCoverView?.alpha = 1f
        queueMiniHost?.let { it.translationY = 0f; it.alpha = 1f }
        if (v == null || currentPage == target) { show(target); return }
        val mini = queueMiniHost
        if (currentPage == "library" && target != "library" && mini != null && mini.visibility == View.VISIBLE) {
            mini.animate().translationY(mini.height.toFloat()).alpha(0f).setDuration(90L).setInterpolator(android.view.animation.AccelerateInterpolator(1.2f)).start()   // Hifi 2.73 classic 123: the mini player sinks again (92) while it fades; // Hifi 2.73 classic 113: one timing for all cover-area changes: out 70 ms, in 160 ms   // Hifi 2.73 classic 108 (was 50): the mini player just fades with the page (no slide that lingers)
        }
        // Hifi 2.73 classic 107 (UAPP style): a short simple fade out and a soft fade in, everything the cover touches (page, cover backdrop, mini player) on the same clock and as one layer
        playerCoverView?.animate()?.alpha(0f)?.setDuration(70L)?.setInterpolator(android.view.animation.LinearInterpolator())?.start()   // Hifi 2.73 classic 109: no withLayer (the layer build ate the first frames, so the fade looked like a jump); 110 ms linear, clearly visible
        v.animate().alpha(0f).setDuration(70L).setInterpolator(android.view.animation.LinearInterpolator()).withEndAction {
            if (token != pageAnimToken) return@withEndAction
            show(target)
            mini?.animate()?.cancel()
            mini?.let { it.translationY = 0f; it.alpha = 1f }
            v.alpha = 0f
            if (slideUp) { v.translationY = dp(28).toFloat(); v.animate().translationY(0f).setDuration(160L).setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start() }   // Hifi 2.73 classic 114: Now Playing slides up 28 dp while it fades in (only after touching the mini player)
            if (slideX != 0) { v.translationX = slideX * dp(28).toFloat(); v.animate().translationX(0f).setDuration(160L).setInterpolator(android.view.animation.DecelerateInterpolator(1.4f)).start() }   // Hifi 2.73 classic 117
            val easeIn = android.view.animation.DecelerateInterpolator(1.4f)
            playerCoverView?.let { it.alpha = 0f; it.animate().alpha(1f).setDuration(160L).setInterpolator(easeIn).start() }
            if (toLibrary) riseMini(token)
            v.animate().alpha(1f).setDuration(160L).setInterpolator(easeIn).start()
        }.start()
    }

    /** The Album mini player comes up from the bottom edge with a soft overshoot (as in 1.17). */
    private fun riseMini(token: Int) {
        val m = queueMiniHost ?: return
        val from = (m.height.takeIf { it > 0 } ?: dp(90)).toFloat()
        val bounce = android.view.animation.OvershootInterpolator(1.15f)
        m.translationY = from; m.alpha = 0f
        android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 380L
            interpolator = android.view.animation.LinearInterpolator()
            addUpdateListener { a ->
                if (token != pageAnimToken) { cancel(); return@addUpdateListener }
                val t = a.animatedValue as Float
                m.translationY = from * (1f - bounce.getInterpolation(t))
                m.alpha = (t / 0.3f).coerceIn(0f, 1f)
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    if (token == pageAnimToken) { m.translationY = 0f; m.alpha = 1f }
                }
            })
            start()
        }
    }


    /** Hifi 2.37: Back inside the Album tab goes one step back: the album opened before this one, or the grid at its old scroll. */
    /** Hifi 2.73 classic 25 / 2.80: the back arrow lives in the fixed header bar while an album is open; the "Album" title then sits right after it. */
    /** Hifi 2.73 classic 60: the Album page has no header (the covers start right under the status bar); the bar only opens while the folder scan shows its progress. */
    private fun updateHeaderHeight() {
        val bar = headerBar ?: return
        val scanning = ::scanProgress.isInitialized && scanProgress.visibility == View.VISIBLE
        val h = headerInset + if (currentPage == "library" && !scanning) 0 else dp(HEADER_H_DP)
        val lp = bar.layoutParams ?: return
        if (lp.height != h) { lp.height = h; bar.layoutParams = lp }
        // Hifi Fusion 32: Now Playing is exactly as tall as the page under the (taller) Now Playing header from the FIRST layout pass; it used to be corrected one
        // pass later (scroll listener), and that pass showed a taller stack and a bigger cover for a frame after coming back from Album.
        if (currentPage == "player" && ::playerPanel.isInitialized) {
            val sc = pageScroll; val r = pageRoot
            if (sc != null && r != null && r.height > 0) {
                val v = r.height - h - sc.paddingBottom
                if (v > 0 && playerPanel.minimumHeight != v) playerPanel.minimumHeight = v
            }
        }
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
            goBackFromAlbum()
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
        private val maskPaint = android.graphics.Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.DST_OUT)
        }

        fun configureFade(enabled: Boolean, full: Int, gone: Int) {
            val g = gone.coerceAtMost(full - dp(8))
            if (fadeOn == enabled && fadeFull == full && fadeGone == g) return
            fadeOn = enabled; fadeFull = full; fadeGone = g
            invalidate()
        }

        override fun dispatchDraw(canvas: android.graphics.Canvas) {
            val w = width.toFloat(); val h = height.toFloat()
            val bandTop = h - fadeFull
            if (!fadeOn || bandTop <= 0f || bandTop >= h) { super.dispatchDraw(canvas); return }
            val bandEnd = h - fadeGone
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

        // Hifi 3.0 blur 18 (from simplified 25): a touch on an empty spot presses this (clickable) panel; Android then hands the pressed state to every non-clickable child, which made the progress bar flash a grey circle at its left end. The panel no longer passes it down (buttons keep their own).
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

    /** simplified 201: full restart: save the track, position and queue, release the player, then start a new process (it comes back paused). */
    private fun restartApp() {
        // The system keeps a screenshot of the last screen and shows it as the first frame of the new start (old look, e.g. square cover instead of the CD).
        // So: no screenshot may be taken (FLAG_SECURE) and the screen is covered with the plain window colour before the new process starts.
        try { window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) } catch (_: Exception) { }
        try {
            UiMode.refresh(this)
            val plain = View(this).apply { setBackgroundColor(if (UiMode.light) Color.WHITE else 0xFF101014.toInt()); isClickable = true; elevation = 1000f }
            addContentView(plain, ViewGroup.LayoutParams(-1, -1))
        } catch (_: Exception) { }
        try { player?.pause() } catch (_: Exception) { }
        persistPlaybackState(force = true)
        persistQueueState()
        handler.removeCallbacks(ticker)
        try { queueStateExecutor.shutdown(); queueStateExecutor.awaitTermination(1, java.util.concurrent.TimeUnit.SECONDS) } catch (_: Exception) { }
        java.io.File(filesDir, "last_cover.jpg").delete(); java.io.File(filesDir, "last_backdrop.png").delete()   // no old picture of the other look on the first frame
        getPreferences(MODE_PRIVATE).edit().commit()
        getSharedPreferences("g6_widgets", MODE_PRIVATE).edit().remove("widget_render_version").remove("accent").remove("accent_tint_cover").commit()   // the widgets pick the colours and draw anew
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
        private const val INFO_UNDER_COVER_DP = 14   // Simplified Fusion: gap between the cover and the info line
        private const val INFO_BLOCK_DP = 22   // room taken from the cover for the info line (the extra 12dp lift of Fusion is not used any more, so the cover is only 10dp smaller than in Fusion)
        private const val QUEUE_HEADER_DP = 30
        private const val STAGE_EXTRA_DP = 72   // Fusion II 34: how much taller the queue picture is than the old title block (progress + controls moved down by it)
        private const val STAGE_GAP_DP = 6   // Fusion II 110: extra space above and below the playing row
        private const val STAGE_H_DP = 109        // Fusion II 37: height of the queue picture: the 3rd row is cut in half by the bottom fade
        private const val CHIP_GAP_UP_DP = 8      // gap between the picture and the "Queue x" button
        private const val CHIP_H_DP = 32
        private const val CTRL_UP_DP = 8           // Fusion II 46: the controls 8dp higher (progress, queue and icon row stay)
        private const val RAISE_DP = 43            // Fusion II 40: progress + controls this much higher (queue and the icon row stay)
        private const val COVER_TRIO_DP = 38       // Fusion II 40: size of the three small covers (a little bigger than the play icon)
        private const val HEADER_UP_DP = 14       // the icon row at the bottom: only 10dp lower than in 36 (progress + controls moved 24dp)
        private const val COVERS_UP_DP = 95   // Fusion II 70: distance between the centre of the controls and the centre of the cover row (about 255px on the screenshot of 66), estimate
        private const val PROGRESS_UP_DP = 112   // Fusion II 65: progress up from its layout place (to just under the info), estimate from the screenshot of 63
        private const val CONTROLS_DOWN2_DP = 10 + 71 - 6 - 8   // Fusion II 65: controls down from their layout place (under the queue), estimate
        private const val STAGE_DOWN_DP = 37   // Fusion II 65: the queue picture (and its x / arrow) moves down under the progress, estimate
        private const val CONTROLS_DOWN_DP = 10   // Fusion II 27: how far the controls moved down (the queue stays)
        private const val QUEUE_ROW_DP = 48
        private const val SEEK_SIDE_PAD_DP = 20   // Hifi 1.50: 30 -> 20dp: title block and progress bar use the same side gap as the header and the Album content
        private const val DOCK_SIDE_PAD_DP = 30   // transport buttons and info lines keep their old 30dp so they do not move
        private const val HEADER_H_DP = 42
        private const val CLASSIC_BAND_FRACTION = 0.64f   // Hifi 2.73 classic 13: grey cover band height as a share of the page height (reaches the progress bar)
        private const val COVER_RAISE_DP_OLD = 18   // classic 8 lift
        private const val COVER_RAISE_STEP_DP = 12   // Hifi 2.73 classic 9: 12dp more lift on top of classic 8
        private val META_RAISE_DP get() = 3   // Fusion II 42: every mode follows Classic (Blur was 16: its title / queue top and info line sat 13dp higher)  //   // Hifi 2.73 classic 5: title block 13dp lower (was 16)   // Hifi 1.50: how much higher title / artist / album / logo sit above the progress bar
        private const val STACK_BOTTOM_PAD_DP = 4
        /** Fusion 20: Classic: room around the Now Playing cover for its drop shadow. */
        private const val CLASSIC_SHADOW_DP = 32
        /** Build 2.7: gap between the Now Playing blocks, space above the title, and the grey of the progress track. */
        private const val DOCK_GAP_DP = 14
        private const val DOCK_TOP_PAD_DP = 14
        private const val DARK_PROGRESS_TRACK = 0x2EFFFFFF   // Hifi 2.5: unplayed progress = white at 18% (only the progress bar; other surfaces unchanged)
        /** Build 3.01: unplayed progress track for the Light theme only. */
        private const val LIGHT_PROGRESS_TRACK_GREY = 0x2E000000   // Hifi 2.6: mirror of the Dark track (white 18%): black 18%
        /** Hifi 1.43: progress track thickness (2dp before; 4dp = bolder). */
        private val PROGRESS_THICKNESS_DP get() = if (UiIcons.classic) 3 else 4
        /** Build 2.11: the gap above the progress times and the transport hit areas are back to the Build 2.8 values. */
        private const val PROGRESS_TOP_GAP_DP = DOCK_GAP_DP
        private const val TRANSPORT_SIDE_DP = 56   // Hifi 1.52: 52 -> 56 (icon 32 -> 36dp)
        private const val TRANSPORT_PLAY_DP = 66   // Hifi 1.52: 60 -> 66 (icon 38 -> 44dp)
        /** Build 2.13: padding around the play/pause icon inside its 60dp area -> icon 38dp (2.12: 9dp -> 42dp; 2.11: 0 -> 60dp). */
        private const val PLAY_ICON_PAD_DP = 17
        private const val PLAY_ICON_PAD_DP_CLASSIC = 9   // Fusion II 89: 11 -> 9 (icon 44 -> 48dp). Fusion II 88: Fusion II 88: the original Classic play icon (44dp in a 66dp button)
        /** Build 2.13: padding around the previous/next icons inside their 52dp area -> icon 32dp (2.12 and 2.11: 0 -> 52dp). */
        private const val SIDE_ICON_PAD_DP = 13   // Fusion II 69: prev / next icons 36 -> 30dp inside the same 56dp touch area (was 10)
        /** Build 2.12: how far the touch glow reaches beyond the button edge (the transport row has 6dp spare above and below). */
        /** Build 2.15: glow size factor (1.0 = size of 2.14). */
        /** Build 2.3: size of the cover on the opened-album page (share of the screen width). */
        private const val FLOAT_ACCENT = 0.28f   // Hifi 3.0 blur 18 (from simplified 10): share of the accent colour in the window / button / mini player colour; raise for a stronger step, lower for softer
        private const val THUMB_PX = 512
        private const val PREWARM_ALBUMS = 48
        /** Classic theme page colour (the original black). */
        private val DARK_SURFACE get() = if (UiMode.mono) BackdropBlur.CLASSIC_DARK else 0xFF000000.toInt()
        /** Hifi 2.58: Classic UI = no blur anywhere (plain theme surface behind the pages, flat Blur widgets). Adaptive (default) = blurred cover backdrop. */
        @Volatile private var classicUi = false
        private val LIGHT_SURFACE get() = if (UiMode.mono) BackdropBlur.CLASSIC_LIGHT else 0xFFF8F8FC.toInt()
        /** Grey cover band: Round uses its own, slightly different strength. */
        private fun bandTone(light: Boolean) = if (UiMode.round) BackdropBlur.classicTone(light, 0.75f, 0.97f, 0.07f, 0.28f) else BackdropBlur.classicTone(light, 0.75f, 1.0f, 0.0f, 0.24f)
        private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "opus", "aiff", "aif", "ape", "dsf", "dff", "wma", "3gp", "amr")
    }
}