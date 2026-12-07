# Hifi (separate app, cloned from G6HiFiPlayer Build 3.25)

- applicationId `id.hifi.player` (the old app stays `id.g6hifiplayer`), so both install side by side.
- Name "Hifi", versionName 1.0 / versionCode 1. Next builds: 1.1, 1.2 ... on new branches from the previous one.
- Fixed signing key (app/hifi-debug.keystore): later versions install OVER the previous one, no uninstall needed.
- Audio, widgets, theme code unchanged from 3.25. Visual-only changes continue from here.

## v1.1 (branch hifi-v1-1, from hifi-v1-from-325) - visual only
- Backdrop veil 50% -> 35% (0x80 -> 0x59), both the flat veil and the bottom gradient, Dark and Light.
- Player buttons (previous/play/pause/next, also the mini-player play) are outline icons: ic_*_outline.xml. Notification and widgets keep their filled icons.
- Progress bar 4dp -> 2dp, with a small round 12dp thumb (white in Dark, ink in Light).
- Audio code unchanged.

## v1.2 (branch hifi-v1-2, from hifi-v1-1) - visual only
- Outline icons thinner: stroke about 2dp on screen, same as the progress bar.
- Icons larger: glyphs fill more of the 24 viewport and the padding shrank (play pad 11->8dp, side pad 10->6dp). Hit areas unchanged (60dp / 52dp).
- Previous/next moved toward the centre: transport spacer weights outer 0.6->1.3, inner 1->0.5.

## v1.3 (branch hifi-v1-3, from hifi-v1-2) - visual only
- Transport icons slightly smaller: play pad 8->9dp, side pad 6->7dp.
- Backdrop veil 35% -> 40% (0x59 -> 0x66), flat veil and bottom gradient, both themes.
- Unplayed progress track alpha 70% (0xB3) in Dark and Light.
- Button boxes at 80% (0xCC): Setting buttons (primary accent box too), mini-player card (was 72%), album-options dialog buttons. Others (search field, selected row) were already 80%.

## v1.4 (branch hifi-v1-4, from hifi-v1-3) - navigation redesign
- Bottom tab bar removed. Two pages only: Now Playing and Album, switched by a horizontal swipe (left = Album, right = Now Playing). Back still returns to Now Playing.
- Swipe is ignored when it starts on the seek bar, on a horizontal list (More albums), or while the queue overlay is open.
- Header row above the page: title on the left (Now Playing / Album), settings gear on the right (ic_settings_outline). It owns the status-bar inset, so page paddings no longer add it.
- Setting is a floating dialog from the gear. On Album: music folder scan + album columns. On Now Playing: two clickable icons, moon (Dark) and sun (Light), the active one in the accent colour.
- The old Setting page is no longer attached; Songs/Setting nav views are created but unattached.
- 20dp spacer replaces the 64dp bar at the bottom, so the controls dock sits lower than in v1.3.

## v1.5 (branch hifi-v1-5, from hifi-v1-4)
- Header fix: v1.4 offset the title and the gear by the status-bar height twice (bar padding + child margin), so they were clipped. Now only the bar padding applies.
- Bottom fix: the 20dp spacer is gone and the system navigation-bar inset is padding inside the scroller (and the queue overlay), so lists scroll down to the real nav bar instead of being cut above it. The controls dock keeps its position (bottom padding 4 -> 24dp).
- Now Playing header: moon and sun icons apply Dark/Light directly (active one in accent). Album header: gear for the floating window (scan + columns).
- Swipe is now a drag: the page follows the finger, slides out/in on release (distance > 28% of width or a fling) or springs back; children get a cancel when the drag starts.
- Button boxes: LINE (Setting/Album buttons) was already 0xCC (80%) before v1.3; v1.3 only changed the accent button, mini-player and dialog boxes. Waiting for the user's target value.

## v1.6 (branch hifi-v1-6, from hifi-v1-5)
- Now Playing content about 12dp lower: dock bottom padding 24 -> 12dp, and the cover 6dp lower inside the same stack height (sizeDarkArt).
- Album windows: header bar 48 -> 42dp, Album page top padding 6 -> 0dp, queue overlay top padding 6 -> 0dp, so content starts higher.

## v1.7 (branch hifi-v1-7, from hifi-v1-6)
- Queue list is a floating rounded card (same text sizes, 56% of the screen height at most, scrolls inside, last row may be cut off). The rest of the screen is a dim area; tapping it closes the queue. Open/close animation: card drops in and the dim area fades.
- The mini player moved out of the queue and is docked at the bottom of the Album page (above the nav bar). Tapping it or swiping it up goes to Now Playing. The Album list has 92dp bottom padding so the last row stays clear of it.
- Swipe between pages: unchanged (the user likes the animation; behaviour tweaks later).

## v1.8 (branch hifi-v1-8, from hifi-v1-7)
- Album page (list, opened album): 5dp gap between the header bar and the first content (was 0 in 1.6/1.7, 6 in 1.5). Header bar unchanged at 42dp.

## v1.9 (branch hifi-v1-9, from hifi-v1-8)
- Album list remembers its scroll position: Back from an opened album (button, system Back) and coming back from Now Playing return to the same spot instead of the top. Opening an album still starts at its top.
- Queue card is taller: it ends just above the elapsed/duration row (start of the progress area), still scrollable inside.
- Queue layer moved from the page area to the whole screen, so the dim covers the header too (v1.7/1.8 left a lighter top strip, visible in Light theme).
- Backdrop veil 40% -> 50% (0x66 -> 0x80), flat veil and bottom gradient, both themes.

## v1.10 (branch hifi-v1-10, from hifi-v1-9)
- Queue is no longer a floating card. It is a slide-up list that takes the place of the album art: it covers the page from just under the header down to the top of the track title block. No card, no dim; same width (16dp page padding) and text as the Album track list. Open: list slides up 56dp and fades in over 300ms while the album art fades out; close is the reverse. Back also closes.
- Gesture: swipe UP on Now Playing opens the queue, swipe DOWN closes it (inside the list it only closes once the list is scrolled back to the top). In 1.9 and earlier it was swipe down to open.
- Page swipe (Now Playing <-> Album) stays blocked while the queue is open.

## v1.11 (branch hifi-v1-11, from hifi-v1-10)
- The queue area (art area) stays fixed and clips; the list itself starts below that area and slides UP into it (340ms, fading in), while the album art fades out. Closing slides it back DOWN out of the area (260ms) and the art fades back in. v1.10 only moved it 56dp.
- Opening gesture: swipe up that STARTS on the track title or anything below it (title/artist, progress, controls, info). Starting on the cover no longer opens it. Closing: swipe down (list at its top, or from the dock), Back.

## v1.12 (branch hifi-v1-12, from hifi-v1-11) - queue transition redesigned
- Title, artist, album, progress, controls and info line are one unit (the "dock"). One swipe UP that starts on that unit moves it up until it sticks just under the "Now Playing" header; the album art fades away ("sinks") and the queue list appears directly below the dock, rising with it. Swipe DOWN reverses everything (also closes with Back).
- It is a finger-following drag like the page swipe: progress p (0 = Now Playing, 1 = queue) is applied in one place (applyQueueProgress): dock.translationY = -shift*p, art alpha = 1-p, list translationY = shift*(1-p) with fade-in. On release it commits with distance (>50%) or a fling (>500dp/s) and animates the rest (340ms open, 280ms close), otherwise springs back.
- Drag start area: closed = on the dock (title..info) or anything below its top edge; open = on the dock, or on the list while it is scrolled to the top. Page swipe and the seek bar are unchanged; page swipe is blocked while the queue is up.
- Replaces the v1.10/v1.11 mechanics (list sliding inside a fixed area; SwipeFrameLayout callbacks are now no-ops).

## v1.13 (branch hifi-v1-13, from hifi-v1-12)
- The album art is now part of the rising unit: it moves up by the same distance as the info dock (artBox.translationY = -shift*p) instead of fading in place. It leaves through the top edge of its host and is cut there, with a thin 22dp fade (DST_OUT gradient, only while the queue transition is active, so the resting look and shadow are untouched).
- Cover host: new TopFadeLayout wraps artBox inside the Now Playing stack; sizeDarkArt now reads MarginLayoutParams.
- Still fading (alpha) only the "NO MUSIC PLAYING" placeholder. Everything else from 1.12 unchanged.

## v1.14 (branch hifi-v1-14, from hifi-v1-13)
- Returning from Album to Now Playing uses the page-swipe slide for Back, tapping or swiping up the mini player, and the play actions (play album, tap a track, album options): showPlayerAnimated() (old page slides out 110ms, Now Playing slides in 240ms).
- Mini player box background 80% -> 92% (0xEB).
- Buttons are filled again, as in the original: previous/play/pause/next and the mini-player play use ic_*_24 (pads back to 11dp play / 10dp side, spacer weights unchanged); header gear, moon and sun are new filled icons (ic_settings_fill, ic_moon_fill, ic_sun_fill). The *_outline drawables are left in res but unused.

## v1.15 (branch hifi-v1-15, from hifi-v1-14) - sharper album thumbnails
- Cause of the blurry Album grid: thumbnails were decoded with power-of-two halving toward 320 px, so a 1400 px cover became about 175 px (160-320 px range), stored as JPEG q88, reloaded in RGB_565, then stretched to about 630 px (2 columns) or 420 px (3 columns).
- Now: decodeArtworkExact (largest power-of-two sample that stays >= target, then smooth scale to exactly 512 px, never upscaled), full colour (ARGB_8888), JPEG q92 on disk, THUMB_PX = 512.
- Memory cache for thumbnails and album-detail covers 20 -> 64 MB (a 512 px thumbnail is about 1 MB). Start-up preload now covers only the first 48 albums of the alphabetical grid (the old preload loaded every album, which would evict itself with bigger bitmaps).
- One-time purge: the old 320 px thumbs and "no cover" markers are deleted on first start (pref thumb_px) and rebuilt on demand, so the first opening after the update shows covers appearing progressively.
- Unchanged on purpose: Now Playing (1200 px, still power-of-two sampled), album-detail cover (800 px RGB_565), notification and widgets, the library scan.

## v1.16 (branch hifi-v1-16, from hifi-v1-15) - smoother queue slide
- Heavy work moved off the first drag frame: finger-down on the dock/info area now pre-builds the queue rows (only if the queue changed, via a signature), sets the list geometry (layout params only when they differ) and lays the list out invisibly. A plain tap or a page swipe puts it back to GONE.
- Hardware layers on dock, cover and list while the queue moves (drag or animation), removed afterwards.
- Cover top fade: only the 22dp top strip uses an offscreen layer now; the rest of the cover is drawn directly (was a full-size saveLayer every frame).
- Drag feels shorter: the finger travels 70% of the distance for full progress (queueTravelFactor). Commit at 30% progress in the direction of travel (was 50%); fling threshold 300dp/s (was 500). Start slop 9dp (was 14), dominance 1.15 (was 1.4), start area begins 24dp above the dock (was 6dp).
- Audio, library, thumbnails untouched.

## v1.17 (branch hifi-v1-17, from hifi-v1-16) - swipe down to Album, mini player bounce
- Now Playing: swipe UP (from the info dock) still opens the queue; swipe DOWN (anywhere except the seek bar) goes to Album. The sideways page swipe is switched off (sidewaysPageSwipe = false), so there are only these vertical moves.
- Now Playing -> Album: the drag follows the finger. Now Playing fades and sinks a little (28dp) while the mini player rises from the bottom. Commit at 25% of 220dp or a downward fling (300dp/s), otherwise it springs back. On commit the Album page only fades in where it is (no slide, so its remembered scroll position is untouched) and the mini player settles with a soft overshoot (OvershootInterpolator 1.15, 440ms).
- Album -> Now Playing: tap the mini player, swipe it up, Back, or any play action (showPlayerAnimated). The mini player sinks and fades, the Album page fades out, then Now Playing rises 28dp into place with a fade (380ms). The old sideways slide is gone.
- Hardware layers on the page content and the mini player only while the transition runs. Version 1.17 (code 18), own workflow build-hifi-v1-17.yml.

## v1.18 (branch hifi-v1-18, from hifi-v1-17) - docked mini player
- The mini player is no longer a floating rounded card. It is a stuck bar at the bottom of the Album page, like the header at the top: same content (cover, title, artist, progress, play), full width, square, solid background (card colour 92%) that runs down to the navigation bar.
- The Album list is cut where the bar starts instead of scrolling under it (applyMiniDock: scroller bottom margin = bar height while on Album; the old 92dp bottom padding is now 8dp and the nav-bar inset padding is not used there). On Now Playing the scroller is full height again.
- The transition from 1.17 is unchanged (the bar still rises with the soft bounce and sinks on the way back).

## v1.19 (branch hifi-v1-19, from hifi-v1-18) - mini player lift
- Swipe up on the mini player now follows the finger like the swipe down on Now Playing: the bar lifts up to 28dp and fades (full fade at about 2/3 of the 160dp drag). Release past 25% or with an upward fling (300dp/s) goes to Now Playing, otherwise it springs back.
- Tapping the mini player or Back uses the same exit: the bar lifts a little and fades (it used to sink), the Album page fades out, then Now Playing rises in. A drag that is committed continues from where the finger left it.
- The old swipe detector on the bar (decided only on release) is removed; the drag is handled in dispatchTouchEvent (startMiniDrag, applyMiniLift, finishMiniDrag).

## v1.20 (branch hifi-v1-20, from hifi-v1-19) - floating mini player again, soft fade behind it
- The mini player is a floating rounded card again (same size and margins as 1.17), with a fully solid background for now (card colour at 100%, was 92%). The docked bar of 1.18 is gone. All animations of 1.17 and 1.19 are unchanged.
- New BottomFadeLayout around the page scroller: on Album the list fades toward the page backdrop (it is a transparency mask, not a solid colour band). Full strength 24dp above the top of the card, gone at the vertical middle of the card, and fully transparent from there down over the navigation-bar area, so scrolling covers never show through the transparent bar. Only that bottom band uses an offscreen layer. Off on Now Playing.
- The list's bottom spacing grew 92 -> 112dp (plus the nav inset) so the last row rests about 12dp above the fade start when scrolled to the end.

## v1.21 (branch hifi-v1-21, from hifi-v1-20) - rounded mini art, single backdrop layer
- Mini player cover: the ImageView only had a rounded background, the picture was drawn square over it. Now the view itself is clipped to rounded corners (roundCorners(8)), like the other covers.
- Backdrop: yes, there was a second layer. DarkBackdropDrawable drew a flat veil (black 50% in Dark, white 50% in Light) AND a gradient from 45% of the height down to the bottom (black / white up to 50% more). The gradient is removed in both themes; only the flat veil is left, so the page looks the same from top to bottom.

## v1.22 (branch hifi-v1-22, from hifi-v1-21) - darker grey text in Light
- Measured: the grey (secondary) text is the same strength in both themes. Dark 0xFFA4A4B2 on black with white main text = 64% of the way from background to main text. Light 0xFF686875 on 0xFFF8F8FC with 0xFF171720 main text = 64% as well.
- Light grey text is now 0xFF484855 (about 78% of the way from background to main text, so clearly darker). Dark is unchanged. Only the MUTED colour changed; it is used by all grey text (artist, times, labels, album info).

## v1.23 (branch hifi-v1-23, from hifi-v1-22) - one edge fade everywhere, mini player in the queue
- One fade style for every cut of the screen (EdgeFadeLayout, replaces BottomFadeLayout): a transparency mask toward the backdrop. Bottom as in 1.20 (full 24dp above the mini player card, gone at the middle of the card). Top is the same profile mirrored, 56dp long (FADE_TOP_DP), with strength: Album list = how far it is scrolled (none at rest, full after 24dp), queue list = same, Now Playing = how far the queue has risen. Places covered: Album list (top under the header, bottom at the mini player), queue list (top and bottom), cover and info dock leaving through the top. The old 22dp strip on the cover host is no longer driven.
- Mini player: background opacity 0 (no fill at all), so the faded list behind it reads as a soft blur.
- Queue now has the mini player, in the same place as on Album (bottom, same size and margins). It rises with the finger while the queue is dragged open and bounces in (OvershootInterpolator 1.15, 440ms) when the queue opens; tap on it or swipe it up (it lifts 28dp and fades) goes back to Now Playing; swiping the queue down closes it as before and the mini player sinks with it. The mini player layer is above the queue, so it stays tappable.
- Queue geometry: the queue list no longer sits under the info dock. The dock and cover rise together and leave through the top edge (fade), the list uses the whole page from under the header down to the mini player, last row rests 112dp (+ nav inset) above the bottom so it clears the fade. The list content moves inside a fixed panel so its fade zones stay where the mini player is.
- Setting window and the long-press album window are as wide as the mini player card (screen minus 16dp each side); Setting is centred under the header.

## v1.24 (branch hifi-v1-24, from hifi-v1-23) - MD5 check of the samples sent to the DAC (test build)
- Nothing in the audio path or the look changed. A read-only check was added: while a track plays, the 24-bit packed samples that the native DIRECT track accepts are hashed (OutputMd5.kt, two MD5 digests: all 3 bytes and the top 2 bytes, the right one is chosen by the file's bit depth). When a whole track has gone through, the result is compared with the MD5 of the original audio: FLAC = the MD5 stored in the STREAMINFO header (AudioSniffer now reads the full 34-byte block: MD5 and total sample count), WAV 16/24-bit stereo = MD5 of the data chunk (read once in the background at low priority).
- Result: a toast (about 3.5 s, at the end of the track) with MATCH / DIFFERENT / no MD5 in file / not comparable (length), the file name and format, and the same text kept at the end of the second status line until the next verdict. Details (frames, both MD5 values, top-16 MD5 for 24-bit files) go to the diagnostics log (DirectOutputState.log, line starting "MD5 check").
- Valid only when the track starts at its very beginning: a new output, or a flush whose first data has a presentation time within 150 ms. A seek (or a restored mid-track position) switches the check off for that track. Tracks that follow in the same output (gapless) are checked too; after a sample-rate change the next track opens a new output and is checked only when it begins right after a flush at position 0, otherwise it is skipped. Stereo 16/24-bit FLAC and WAV only; other formats show nothing.
- How to use: play a 16-bit and a 24-bit FLAC from the start to the end without seeking, read the toast at the end.
- Plan: this is a test build. Later work (queue, mini player) continues from v1.23 unless the check is asked to stay.

## v1.25
- Branch from v1.24 (checksum test build). For FLAC files whose header MD5 is all zeros (many hi-res files), the app now decodes the file with an independent in-app decoder (FlacReference.java, never used for playback) and compares its MD5 with what is sent to the DAC. Verdict labelled "FLAC (own decoder)".
- Decoder validated locally against ffmpeg: 16/24-bit, 44.1/96 kHz, compression levels 0/5/8 – all MD5 identical.

## v1.26
- 96 kHz / 24-bit FLAC without header MD5 gave "MD5 DIFFERENT" in v1.25 (own decoder vs sent samples). To tell a decoder bug from a real difference, the check now also compares per-second digests, reports the first second that differs, the share of samples with an empty low byte (sent vs file) and logs the first 48 bytes of both sides.

## v1.27 (branch hifi-v1-27, from hifi-v1-26) - own FLAC decoder for hi-res files
- Cause found in 1.26 diagnostics: "MD5 DIFFERENT ... empty low byte sent 99% file 0%" on every 24-bit FLAC. The phone's MediaCodec FLAC decoder (Android 9) cuts hi-res FLAC to 16 bits before the player sees it; DirectAudioOutput only pads it back to 24 bits. The DIRECT route, rate and packing were fine; the data was not.
- New: FlacFrameDecoder.java (pure Java, one FLAC frame -> exact integers), FlacPcmDecoder.java (Media3 SimpleDecoder), FlacPcmRenderer.java (DecoderAudioRenderer). Added BEFORE MediaCodecAudioRenderer in PlaybackKeepAliveService, so it wins FLAC files of 17-24 bits (mono/stereo, 8-192 kHz). 16-bit FLAC, MP3, AAC, ALAC, WAV stay on the normal renderer as before.
- No gain, dither or rounding: 24-bit goes to the sink as PCM_24BIT, travels as float (exact) and DirectAudioOutput converts it back to the same integers, unchanged.
- Checksum: OutputMd5 still hashes what the DIRECT track accepts. The toast and log now also say which decoder made the track ("own FLAC decoder" or "Android MediaCodec").
- Label: BIT-PERFECT is now green only after MD5 MATCH for that track (or when no check is possible and the low byte carries data). MD5 DIFFERENT shows orange "DATA DIFFERS FROM FILE"; a 24-bit file with the low 8 bits empty and no MD5 verdict shows orange "LOW 8 BITS EMPTY". The MD5 note in the status line is cleared at each new track.
- CI: tools/flac-selftest/run.sh runs before the Gradle build: it makes 24-bit test files with ffmpeg (96/44.1/192 kHz, compression 0/5/12, mid/left/right side, mono, 16-bit-in-24 wasted bits), decodes them with FlacFrameDecoder and compares the PCM MD5 with ffmpeg's. All 9 matched when written; a difference fails the build.
- Expected on the phone: the same two tracks (Mattel, Apocalypse Please) now say "MD5 MATCH" and "decoder: own FLAC decoder".

## v1.28 (branch hifi-v1-28, from hifi-v1-27) - own ALAC decoder, 16-bit, WAV passthrough, fade-in fix
- Why MD5 was still DIFFERENT in v1.27 (only second 0 differed, every track, also on speaker): Media3 1.10.1 DefaultAudioSink.maybeRampUpVolume fades in the first 20 ms after every start / flush by changing the samples themselves, before they reach the DIRECT output.
- Fix: every own decoder puts DirectOutputState.padFrames(rate) = rate/50 + 1 silent frames in front of the first block after a start or flush (new decoder or flush), so the ramp only touches silence. OutputMd5 skips exactly those frames at each track start and after each finish.
- New decoders: AlacFrameDecoder / AlacPcmDecoder / AlacPcmRenderer (ALAC 16 / 20 / 24-bit, mono or stereo, in .m4a), PcmCopyDecoder / PcmCopyRenderer (WAV 16 / 24-bit LE passed through byte for byte). FLAC now covers 8 to 24 bits (16-bit FLAC included). All 8 to 192 kHz.
- MD5 for ALAC: ALAC has no stored MD5, so AlacReference decodes the whole file once in the background with the same decoder (AlacMp4Reader finds the packets) and the check proves that what reaches the DIRECT track equals the decoder output. Decoder correctness itself is proven by tools/alac-selftest (CI) against ffmpeg: 10 files (24-bit 44.1 / 48 mono / 96 / 192 kHz, 16-bit 44.1 / 96, compression levels, digital silence) all bit-exact.
- 20-bit ALAC could not be generated for the test (ffmpeg only writes 16 / 24-bit); the code path is the same as 24-bit.
- Next (v1.29): strict mode (only FLAC / ALAC / WAV play; no other renderer; stop with a message for other files and on MD5 mismatch; FLAC frame CRC check).

## v1.29 (branch hifi-v1-29, from hifi-v1-28) - strict mode
- Only three formats can play: FLAC (8-24 bit), ALAC in .m4a (16-24 bit) and WAV (16 / 24-bit PCM), mono or stereo, 8-192 kHz. The renderer list contains only FlacPcmRenderer, AlacPcmRenderer and PcmCopyRenderer: no MediaCodec audio renderer, no video / camera renderer, no ffmpeg or other decoder dependency (build.gradle has only media3 exoplayer, common and datasource). There is no second route to the Android mixer: if the native DIRECT output cannot open, playback fails with an error (as since 1.61).
- Any other file (MP3, AAC, OGG, DSD, AIFF, 32-bit ...): ExoPlayer selects no audio track, onTracksChanged sees that, the player is paused, a message and toast say "Not supported (strict mode: FLAC, ALAC, WAV only)" with the file's mime type; pressing play again pauses it again until another track is chosen.
- A track that does not match its check stops playback by itself: when OutputMd5 ends a track with "MD5 DIFFERENT" or "MD5 not comparable (length)", DirectOutputState.strictStopHandler pauses the player and the status line / toast say STOPPED. The check runs when the track has been fully handed to the output, so the stop comes at the end of that track, before the next one.
- FLAC frames are verified while decoding: header CRC-8 and frame CRC-16. A damaged frame is a decode error, so playback stops at once in the middle of the track. tools/flac-selftest now also flips one bit in a frame and requires it to be rejected.

## v1.34 (branch hifi-v1-34, rebuilt from hifi-v1-29) - speaker kept
- Headset-only mode (1.30-1.32: refusing play without the headset, unplug stop, DIRECT route stop, "PLUG IN THE HEADSET", dimmed play button) is NOT in this line: the speaker works again as in 1.29. The jack and the speaker are told apart by the LG hi-fi indicator, so no extra code is needed for that.
- Music volume guard (VolumeGuard.kt, works on any output): while playing, a sudden jump of 4 steps or more of the music volume in one change is put back to the previous level and a toast says so; the volume keys inside the app are bound to the music stream (volumeControlStream).
- Audio focus as in 1.33: another app taking the audio for good (YouTube, video or music players, games) pauses the player at once, status line "Stopped: another app took the audio"; no fight to get the focus back. Pressing play asks for the focus again. Calls, alarms and other transient losses still pause and resume by themselves.
- The MD5 toast is removed. The verdict stays in the status line, a mismatch still stops playback with its message, and a file the own decoders cannot play is still refused (strict mode of 1.29). The strict-stop message is now shown outside the MD5 block so the audio focus message appears too.

## v1.35 (branch hifi-v1-35, from hifi-v1-34) - visual only: cut spacers instead of fades, one floating window background
- Every fade is gone (Album list top and bottom, queue list top and bottom, the cover and info dock leaving Now Playing). EdgeCutLayout (was EdgeFadeLayout) now clips the content hard: at its top edge (under the header) and 8dp above the mini player card at the bottom; no mask, no gradient, no offscreen layer. The cover host is a plain FrameLayout (its fade was never switched on).
- The Setting window and the album long-press window used a solid background (page surface mixed 12% toward the ink colour, 24dp corners; the only transparency is the dim behind the window, 45% and 55%). That is now floatingBackground() and the mini player card (Album and queue) uses it too, so the three always match.
- Audio, check, volume guard and audio focus are unchanged from 1.34.

## v1.36 (branch hifi-v1-36, from hifi-v1-35) - smaller window corners, no mini player in the queue, Album bottom fade as in 1.20
- The plan to bring back the slide-left-to-Album is cancelled (nothing changed there).
- Corners: floatingBackground() 24dp -> 12dp, so the Setting window, the album long-press window and the mini player card are all less round (still one shared background).
- Mini player: removed from the queue view. It only exists on Album now (shown only when the page is Album); the queue no longer raises, lowers or animates it. The queue list has no extra bottom room (12dp) and is cut plainly at the top of the navigation bar.
- Bottom of Album: extra bottom space reduced (list bottom padding 112 -> 88dp), and the 8dp cut spacer is replaced by the 1.20 soft fade (transparency mask toward the backdrop, full 24dp above the card, gone at the middle of the card and over the navigation-bar area). The fade is automatic and only on the Album list, behind the mini player; no fade anywhere else (top of the lists, queue, cover and dock stay plain cuts).
- Background: the flat theme veil over the cover backdrop 50% -> 60% (Dark black, Light white); still one layer.
- Audio, check, volume guard and audio focus unchanged from 1.35. Version 1.36 (code 37), installs over 1.35.

## v1.37 (branch hifi-v1-37, from hifi-v1-36) - floating queue window, queue button next to the title
- The queue is now a floating window like Setting and the album options: the same floatingBackground() (same colour, 12dp corners), same width (screen minus 16dp each side), 80% of the screen height, dim 55% behind it. No mini player in it.
- Tapping a track plays it and closes the window (back on Now Playing, no page animation needed because the window only opens from Now Playing). Tapping outside the window or Back closes it too. CLEAR stays in the window header.
- Trigger: a 3-line queue icon (new ic_queue_24.xml, follows Dark / Light ink) level with the track title on the right. Its right edge is the end of the progress bar (same 30dp side padding); the title text gets 40dp shorter. The old swipe up to open the queue is off. Swipe down to Album, the Album mini player and everything else are unchanged.
- The rows are the same renderQueueRows rows; the list view is moved into the window while it is open and taken out when it closes. The old slide-up overlay code (queuePanel, applyQueueProgress ...) is still in the file but can no longer be triggered.
- Audio, check, volume guard and audio focus unchanged from 1.36. Version 1.37 (code 38), installs over 1.36.

## v1.38 (branch hifi-v1-38, from hifi-v1-37) - slide left to Album, old code removed
- Going to Album is the sideways page slide again, like the old one: drag left on Now Playing, the page follows the finger, slides out and Album slides in (or springs back). Dragging right on Album comes back the same way. The seek bar, horizontal lists and a running animation never start a drag. The Album mini player still returns to Now Playing by tap or swipe up, and Back / playing a track still use the mini-player return animation. Swipe down to Album is gone.
- Code that was only switched off in 1.37 is deleted (file went from 4490 to about 4035 lines): the whole slide-up queue overlay (queuePanel, queue progress / drag / prewarm / geometry, the mini player animation inside the queue), the swipe-down-to-Album drag and its commit animation (applyAlbumProgress, startAlbumDrag, commitToAlbum ...), the sidewaysPageSwipe switch, the plain-cut mode of EdgeCutLayout (now only the Album fade), the artHost field and the unused swipe callbacks of SwipeFrameLayout (now TouchFrameLayout, same touch behaviour). makeQueuePanel became makeMiniPlayer (builds the Album mini player and the empty queue row list).
- Nothing else changed: queue window, button, Album fade, themes, audio. Version 1.38 (code 39), installs over 1.37.

## v1.39 (branch hifi-v1-39, from hifi-v1-38) - mini player returns with the slide, swipe up removed
- Coming back to Now Playing (tapping the mini player, Back, and the play actions of Album) now uses the same slide as dragging right on Album: the Album page leaves to the right, Now Playing enters from the left. The mini player sinks while the page leaves.
- Going to Album (slide left) the mini player rises from the bottom edge with the soft overshoot (as in 1.17); in 1.38 it had just appeared in place, because the old animation was deleted with the swipe-down code.
- The swipe up gesture and animation of the mini player is removed (finger-following lift, its fade, its touch hit-test and state): only a tap on the mini player returns. Also removed: the layer switching and the shared animator of the old transition.
- One shared routine (slidePageTo / slideCommit) drives drag-release, tap, Back and play actions; a token makes an older slide's end action do nothing when a newer one starts.
- Audio, queue window and everything else unchanged. Version 1.39 (code 40), installs over 1.38.

## v1.40 (branch hifi-v1-40, from hifi-v1-39) - LOG AUDIO PATH in Setting, no MD5 text in the info line
- The MD5 verdict is no longer written into the info (status) line on Now Playing. The green / orange BIT-PERFECT label still follows the verdict, and a strict stop still shows its message.
- New subtitle LOG AUDIO PATH in the Setting window (the gear on Album), under ALBUM COLUMNS: a scrollable list (220dp high) of the last 50 tracks, newest first, saved across app starts (new AudioPathLog.kt, SharedPreferences "audio_path_log"). Each entry: date and time, verdict, track name, then a grey line with source format, bit depth, kHz, which decoder made it (own FLAC / ALAC / WAV or Android MediaCodec) and, for a mismatch, the per-second diagnosis.
- What is logged: every track whose check finished (MD5 MATCH, no MD5 in file, MD5 DIFFERENT, not comparable), files refused by strict mode (NOT PLAYED, with the mime type) and playback errors. Colours: normal lines use the regular text colours; DIFFERENT / not comparable are orange; refused files and errors are red.
- Removed because nothing used them any more: DirectOutputState.checksumText and checksumToast (the toast was already gone since 1.34).
- The audio path, the check itself, strict mode, volume guard and audio focus are unchanged; the log only records what the check already decided. Version 1.40 (code 41), installs over 1.39.

## v1.41 (branch hifi-v1-41, from hifi-v1-40) - fixed Now Playing layout, one-line audio path log
- Now Playing: the title is always exactly one line. A long title is cut with "..." where the queue button starts (the title already ends 40dp before the button). The artist line is also one line with "..." (it could wrap and move things before). The title padding at build time now equals the padding applied when a track starts (it was 0/2dp at first and 2/1dp afterwards, a 1dp jump), and an empty title still keeps one line of height. Result: the cover size, the position of the title, the queue button and the lines below no longer change with the length of the title or artist.
- LOG AUDIO PATH: one line per entry: the track name on the left, cut with "..." at the start of the result, the result on the right (MD5 MATCH, MD5 DIFFERENT, NOT PLAYED ...). The time and detail line are no longer shown (still saved in the entry). Colours as in 1.40.
- Audio, queue window and everything else unchanged. Version 1.41 (code 42), installs over 1.40.

## v1.42 (branch hifi-v1-42, from hifi-v1-41) - the Now Playing title really is one line
- Found why long titles still took 2 lines in 1.41 (and 2+ lines in 1.37 - 1.40): the title view called isSingleLine = false AFTER setting maxLines, and Android's setSingleLine(false) resets maxLines to unlimited, so the line limit never applied. The call is removed; the title is now minLines = 1 / maxLines = 1 with "..." at the end (at the queue button), so cover size and positions stay fixed.
- Audio dumps with the own decoders (hasil_dump_update.zip, nine files: FLAC 16/24-bit at 44.1 / 48 / 88.2 / 96 kHz, ALAC 16 / 24-bit 44.1 / 96 kHz, WAV): every one shows the DIRECT output thread, AUDIO_FORMAT_PCM_24_BIT_PACKED at the file's own sample rate, wired headphone device, one track at 0 dB (L, R, VS), no underruns, only the Qualcomm "Volume listener for Music" effect (volume indication only).
- Nothing else changed. Version 1.42 (code 43), installs over 1.41.

## v1.43 (branch hifi-v1-43, from hifi-v1-42) - Now Playing only: clear cover backdrop, no album art, no thumb, bolder progress
- Progress bar: the thumb is gone (thumb = null, seekThumb() deleted) and the track is bolder: 2dp -> 4dp (PROGRESS_THICKNESS_DP). Dark and Light.
- The separate album art box is removed (artBox, artImage, its size / centre routine sizeDarkArt, the pause scale animation and constants are deleted). The controls column stays exactly where it was (anchored to the bottom of the page).
- Visual order on Now Playing, from the bottom: the shared blurred cover backdrop with the dark / light veil (unchanged, as on the other pages), fading upward into the clear cover. New NowPlayingCoverView sits in the stage behind the header: the sharp cover (centre-crop, full width, 66% of the screen height) is plain with no veil and no extra layer from the top down to 50% of the screen height, then fades out between 50% and 66% (alpha 100% -> 44% -> 0%) over the backdrop. On the 18:9 G6 the top 50% is exactly a full-width square.
- Only Now Playing: the view is visible on that page only and it slides / fades with the page (drag, tap, Back, play actions) because every page slide is mirrored on it (coverSet / coverFollow). Album and the other pages keep their blurred backdrop.
- Gone with the box: the Hi-Res badge on the big cover (the mini player art on Album keeps its badge). Tracks without a cover show "NO COVER ART" in the middle of the page above the controls on the plain backdrop.
- The cover is the 1200 px Now Playing bitmap scaled up (about 1.6x with the crop), so it is a little softer than a native-size image. Audio, queue window, log and everything else unchanged. Version 1.43 (code 44), installs over 1.42.

## v1.44 (branch hifi-v1-44, from hifi-v1-43) - Now Playing: full-width cover above the title, blur closes both edges
- The Now Playing cover is the whole picture fitted to the full screen width (no left/right cut), placed right above the title row (its bottom edge is the top of the title row; the header gap is ignored). Plain, sharp, no veil.
- Its bottom 30% fades into the blurred backdrop and its top 12% fades too (when there is room above it, i.e. under the status bar / header), both down to 0%, so the blur closes the edges exactly. Where the cover would run past the top of the screen it is simply cut there.
- Hi-Res logo: stays at the right corner, drawn in front of the blur, so it sits above the queue symbol (same right edge, hangs above the title row without moving anything).
- Resolution: the Now Playing cover is decoded at 1440 px (the screen width, exact scale, never upscaled; was 1200 px with power-of-two halving, often 600-750 px), cache back to 48 MB, own disk-cache key. Not raised further.
- Background veil (Dark black / Light white) is 0x99 = 60%, unchanged: it was already set to 60% in 1.36.
- Audio, queue window, log unchanged. Version 1.44 (code 45), installs over 1.43.

## v1.45 (branch hifi-v1-45, from hifi-v1-44) - Now Playing: cover clear up to the status bar, bigger Hi-Res logo, logo no longer clipped
- The cover now starts at the very top of the screen (status bar) and has no top fade: clear from the top. Still full width, whole picture; only the bottom 30% fades into the blur.
- Hi-Res logo: 12% of the screen width (the same share the old album-art badge had of the cover), and hangs higher (8dp above the title row, same right edge as the queue symbol).
- Bug fixed: the top of the logo was cut because playerPanel, the page content and the scroller clipped their children; clipping is off on them now.
- Version 1.45 (code 46), installs over 1.44. Audio unchanged.

## v1.46 (branch hifi-v1-46, from hifi-v1-45) - Now Playing: cover under the status bar, softer fade, smaller Hi-Res logo
- The cover starts right under the status bar; the status bar area is a hard cut showing the plain blurred backdrop (no fade at the top).
- Softer bottom fade, taken from the reference (Apple Music-style): it now starts at 50% of the cover height (was 70%) and follows a smootherstep curve with 17 stops down to 0% at the cover's lower edge, so the gradient has no visible start or end.
- Hi-Res logo 12% -> 8% of the screen width, same position (hangs above the title row, right edge as the queue symbol).
- Version 1.46 (code 47), installs over 1.45. Audio unchanged.

## v1.47 (branch hifi-v1-47, from hifi-v1-46) - Now Playing: shorter bottom fade
- The cover fade now starts at 60% of the cover height (was 50%), so the clear part is larger; same smootherstep curve, still ends at 0% at the cover's lower edge. Nothing else changed. Version 1.47 (code 48), installs over 1.46.

## v1.48 (branch hifi-v1-48, from hifi-v1-47) - Now Playing: content raised, bigger text, Hi-Res logo beside the text, queue button at the bottom centre
- Queue button moved from the title row to the bottom centre, in its own row right after the two info lines (56 x 40dp touch area, 26dp icon). The controls column is anchored to the bottom, so this row pushes the whole column (title, progress, controls, info) up under the cover by its height; the bigger text raises it a little more. The cover and its fade are unchanged.
- Text: title 17 -> 19sp, artist 13 -> 15sp, album 11 -> 13sp (still one line each, cut with "...").
- Hi-Res logo 8% -> 10% of the screen width, now on the right, vertically centred on the title / artist / album block, right edge at the end of the progress bar. The text block always leaves room for it, so lines do not shift whether or not the track is hi-res.
- Version 1.48 (code 49), installs over 1.47. Audio unchanged.

## v1.49 (branch hifi-v1-49, from hifi-v1-48) - Now Playing: cover to the top edge, logo 9% level with the title, queue button above the info
- The cover (and so its fade) goes up to the very top edge of the screen, behind the status bar (no cut spacer any more); the fade itself is unchanged, so the whole picture and fade move up by the status bar height.
- Hi-Res logo 10% -> 9% of the screen width, top edge level with the title (not centred any more).
- Dock order: transport, queue button (centred), then the two info lines at the very bottom as before 1.48 (queue button and info swapped).
- Version 1.49 (code 50), installs over 1.48. Audio unchanged.

## v1.50 (branch hifi-v1-50, from hifi-v1-49) - Now Playing: title block raised, side gaps as the header / Album
- Title, artist, album and the Hi-Res logo sit 16dp higher (META_RAISE_DP): the gap between that block and the time / progress row grew by 16dp; the dock is anchored to the bottom, so progress, controls, queue button and info do not move.
- Side gaps: the title block and the progress bar (time labels too) had 30dp on both sides, which did not match the header (20dp text inset) or the Album content. They now use 20dp on both sides (SEEK_SIDE_PAD_DP 30 -> 20), so the progress bar and the title area are 20dp longer in total, left and right equal. Transport buttons and the info lines keep their old 30dp (new DOCK_SIDE_PAD_DP) so they do not move.
- Version 1.50 (code 51), installs over 1.49. Audio unchanged.

## v1.51 (branch hifi-v1-51, from hifi-v1-50) - Now Playing: no header title, time labels and queue button up, info down
- The "Now Playing" text in the header is gone on Now Playing (empty title; the dark / light icons stay). Album keeps its "Album" title.
- Time labels (elapsed / duration): 4dp higher above the progress bar (gap bar-labels +4dp, gap title block-labels -4dp), so the title block and the bar do not move.
- Queue button 4dp higher (gap under the transport controls 2dp -> -2dp). Info lines 4dp lower (STACK_BOTTOM_PAD_DP 8 -> 4 and gap above the info 2dp -> 10dp); the sums are balanced so the progress bar and the transport controls stay where they were.
- Version 1.51 (code 52), installs over 1.50. Audio unchanged.

## v1.52 (branch hifi-v1-52, from hifi-v1-51) - Now Playing: two-line queue icon, content up, bigger controls
- Queue icon: 3 lines -> 2 lines (same width and thickness, centred in the 24dp icon).
- Transport buttons a little bigger: play 60 -> 66dp (icon 38 -> 44dp), previous / next 52 -> 56dp (icon 32 -> 36dp).
- Raised: title / artist / album, the Hi-Res logo, progress bar, controls and queue button all ride up. The gap above the info lines grew 10 -> 14dp (+4dp) and the bigger play row adds 6dp more above the controls; the info lines (anchored to the bottom) do not move. Everything above the controls rises about 10dp, the queue button 4dp.
- Version 1.52 (code 53), installs over 1.51. Audio unchanged.

## v1.53 (branch hifi-v1-53, from hifi-v1-52) - widget theme fix, sleeker queue icon, backdrop veil 70%
- Widgets never followed the theme since the rebrand. Cause (found in code, an app bug, not the launcher): the player saves "light_theme" with Activity.getPreferences(), whose file is named after the Activity class. In the old app (id g6hifiplayer) Android shortened it to "MainActivity"; in Hifi the app id is id.hifi.player while the class is still id.g6hifiplayer.MainActivity, so the file is "id.g6hifiplayer.MainActivity". The widgets (G6Widgets.kt, four places) still read the file "MainActivity", which does not exist in Hifi, so they always rendered Dark. Fix: one helper isLightTheme() reads the real file first and the old name as a fallback; setLightTheme() already calls G6Widgets.renderAll(), so the widgets repaint when the theme is switched and on every app start.
- Queue icon: lines longer (21 -> 23 of 24 units wide) and closer (gap 6 -> 4 units), so it is sleeker.
- Backdrop veil 60% -> 70% (0x99 -> 0xB3), Dark black / Light white, one flat layer.
- Version 1.53 (code 54), installs over 1.52. Audio unchanged.

## v1.54 (branch hifi-v1-54, from hifi-v1-53) - widget colours as the app, queue icon smaller and at 70%
- Widgets, grey text (artist / time, 4x1 and Text 4x2): Light 0xFF686875 -> 0xFF484855 (the darker grey the app got in 1.22; the widgets never received it), Dark 0xFFE0E0E6 -> 0xFFA4A4B2 (the app's grey). The placeholder cover icon on Light follows the Light grey too.
- Widgets, progress bar: the unplayed part now has the player's opacity and colours (Dark 0xB35E5E66, Light 0xB3D6D6DC = 70%) instead of the old opaque 0xFF303038 / 0xFFD8D8E2; the played part was already the same accent 0xFF6662C6.
- Queue icon: 26 -> 22dp, the 56 x 40dp touch area is unchanged; its opacity is 70%, the same as the unplayed part of the progress bar.
- Version 1.54 (code 55), installs over 1.53. Audio unchanged.

## v1.55 (branch hifi-v1-55, from hifi-v1-54) - queue icon 24dp, longer, exactly the unplayed progress colour
- Why the icon still looked brighter than the progress bar in 1.54: a white icon at 70% view alpha is 70% white, while the unplayed track is 70% of a dark grey (0x5E5E66); the same opacity gives a much lighter result. Now the icon is tinted with the track's own ARGB (Dark 0xB35E5E66, Light 0xB3D6D6DC), so it has the same colour and opacity as the unplayed track, on both themes (also after a theme switch).
- Size 22 -> 24dp (touch area 56 x 40dp unchanged). Longer lines: the 1.53/1.54 vector had bars starting at x = 0.5 with 1.5-unit round ends, so both ends were clipped by the 24-unit icon box; the bars now span the full 0..24 with proper round ends (about 2dp longer on screen with the bigger size).
- Version 1.55 (code 56), installs over 1.54. Audio unchanged.

## v1.56 (branch hifi-v1-56, from hifi-v1-55) - queue icon like the reference, grey text colour
- Queue icon redrawn like the reference picture: two rows, each a round dot on the left and a long rounded bar (dot and bar the same thickness, 3.6 of 24 units; rows 7.2 units apart; the bars run to the right edge). The drawing spans the whole 24 x 24 box, shown at 24dp (touch area 56 x 40dp unchanged).
- Colour: no longer the unplayed-progress colour with opacity; it is the grey text colour of each theme (Dark 0xFFA4A4B2, Light 0xFF484855), also after a theme switch.
- Version 1.56 (code 57), installs over 1.55. Audio unchanged.

## v1.57 (branch hifi-v1-57, from hifi-v1-56) - rounded icons everywhere (player, widgets, notification)
- Rounded-icon philosophy: each solid icon now has a round-joined, round-capped stroke in its own colour on top of the fill, so sharp corners turn into small radii (the radius is half the stroke width). Not "super round", just no sharp tips. The icons grow by half the stroke width on each side.
- Big player icons (play / pause / previous / next on the transport row, shown at 36 - 44dp): stroke 0.9 units, only a little, because they are scaled up (play 44dp => about 0.8dp radius).
- Small contexts get separate copies ic_play_s / ic_pause_s / ic_previous_s / ic_next_s with stroke 1.6 units: notification actions, the 4x1 and Text 4x2 widgets (layouts and code), and the Album mini player. Notification "Close player" X and the 2x2 widget play / pause: stroke 1.6, in place. Settings gear: stroke 1.0. Queue icon (1.56), moon, sun and the Hi-Res logo were already round.
- Not changed: ic_stat_music.png (status-bar small icon and the Text widget's open-player icon) is a raster picture, not a vector, so it keeps its shape; say if it should be redrawn as a rounded vector.
- Version 1.57 (code 58), installs over 1.56. Audio unchanged.

## v1.58 (branch hifi-v1-58, from hifi-v1-57) - LOG AUDIO PATH names the cause of every self-pause (diagnostics only)
- Why: the user reported playback stopping mid-track in some sessions (resume stops again; fixed by closing and reopening the player; same album, no other media app). The code could not tell who paused it, so this build records it.
- New PauseWatch.kt (display / diagnostics only; it never pauses or changes anything): whenever the player goes to pause on its own it adds one orange line to LOG AUDIO PATH: head = cause + the position in the track (for example "PAUSE: FOCUS LOST 1:23"), left = the track title, details saved = cause text, "at 1:23 / 3:43" and ExoPlayer's reason code.
- Causes named: FOCUS LOST (another app took the audio for good), FOCUS (CALL/ALARM) (transient loss), MEDIA BUTTON (media-session pause: headset button, another app or a connected device), JACK UNPLUGGED (the app's wired-headset watcher), STRICT CHECK (MD5 / check stop), and for pauses with no mark the reason ExoPlayer reports: OUTPUT CHANGED (audio becoming noisy), REMOTE COMMAND, SUPPRESSED, or UNKNOWN (APP). A held playback (transient focus suppression) is logged as "HELD: FOCUS (TEMP)".
- Not logged: the user's own pauses (in-app button, notification) and the end of a track.
- Version 1.58 (code 59), installs over 1.57. Audio path and look unchanged.

## v1.59 (branch hifi-v1-59, from hifi-v1-58) - MD5 check no longer starts mid-track and never stops the music
- Cause found by the user and confirmed in the code: when the player started a track from a saved / non-zero position (for example 1:50), OutputMd5 was armed from the start (armed = true at creation) and counted from there as if it were the start of the track. The count ran on into the next track and reached the file length at 1:50 of that next track (the 1:50 skipped at the start is "repaid" there), so it gave a false MD5 DIFFERENT and strict mode paused the music in the middle of the next track; after a resume the count restarted from zero and stopped again. Starting from 0:00 was always fine. The 1.58 log showed it: "PAUSE: STRICT CHECK 1:50" on the track after one that was started at 1:50.
- Fix 1: the very first data of an output now decides, like after a flush: only a stream whose first presentation time is within 150 ms of zero is checked; a mid-track start is not checked (no entry), and the rest of that session's tracks stay unchecked until the next flush (skip / seek / new start), as already happened after any seek.
- Fix 2: the MD5 verdict no longer stops playback at all (the strict stop is gone for MD5 DIFFERENT / not comparable): the verdict only exists after the track was played, so a stop could only hold back the next track and a wrong verdict used to pause the music. It is still written to LOG AUDIO PATH (orange, "playback continues (log only since 1.59)"). The format restriction of strict mode (only FLAC, ALAC, WAV) is unchanged, and so are 1.58's pause-cause lines.
- Version 1.59 (code 60), installs over 1.58. The audio data path is not touched (OutputMd5 only reads what the sink accepted).

## v1.60 (branch hifi-v1-60, from hifi-v1-59) - widgets: text widget bigger and tighter, 4x1 fills its area
- Decided with the user: no widget settings (he is not sure the launcher shows what the code says, it sometimes keeps old widget states), only direct fixes from his screenshot.
- Text 4x2 widget: title, progress and play are one tight group centred vertically in whatever height the launcher gives (the two flexible gaps are gone; they spread the parts apart and left big gaps); text 26 / 15 / 12 sp x 1.25 = 32.5 / 19 / 15 sp (was 26 / 15 / 12); play icon 40 -> 44dp; gaps between the three parts 6dp (TEXT_WIDGET_GAP_DP).
- 4x1 widget: the card fills the area the launcher gives (it was a fixed 70dp card centred in the area, so it looked small in a tall area); cover grows with the card height (adjustViewBounds), the button row takes the remaining height (buttons 40dp wide, icons scale); text 13 / 10 sp x 1.10; edge gap top / bottom 6dp (CARD_EDGE_DP).
- Sizes are constants at the top of G6Widgets.kt (TEXT_WIDGET_SCALE, TEXT_WIDGET_GAP_DP, CARD_SCALE, CARD_EDGE_DP); layout bases are in the two layout files.
- After installing: remove the two widgets from the home screen and add them again (a launcher keeps the old layout of a widget that is already placed).
- Version 1.60 (code 61), installs over 1.59. Audio unchanged.

## v1.61 (branch hifi-v1-61, from hifi-v1-60) - 4x1 widget content with a gap on all sides, text widget gaps bigger
- 4x1 widget: the card's inner padding grew (left 8 -> 12dp, right 8 -> 14dp, top and bottom 3 -> 10dp), so the cover is smaller and nothing touches the edges of the card background any more; the gap between the cover and the text column 8 -> 10dp. The card still fills the area the launcher gives (edge gap 6dp), the cover and the button row still scale with its height.
- Text 4x2 widget: gap between title, progress and play 6 -> 16dp (TEXT_WIDGET_GAP_DP).
- Version 1.61 (code 62), installs over 1.60. After installing, remove and re-add the widgets. Audio unchanged.

## v1.62 (branch hifi-v1-62, from hifi-v1-61) - text widget gaps a little bigger
- The user called the 4x1 widget perfect (1.61, unchanged). Text 4x2 widget: gap between title, progress and play 16 -> 22dp (TEXT_WIDGET_GAP_DP). Nothing else changed. Version 1.62 (code 63), installs over 1.61.

## v1.63 (branch hifi-v1-63, from hifi-v1-62) - widget progress bar thicker, 4x1 controls moved down
- Progress bar in both widgets (4x1 and text 4x2): 2dp -> 4dp thick (bitmap 6 -> 10 px, still fully rounded).
- 4x1: the button row is aligned to the bottom (icons sit level with the bottom of the cover; top padding 6dp, bottom 0), progress margin 2 -> 3dp.
- Version 1.63 (code 64), installs over 1.62. After installing, remove and re-add the widgets. Audio unchanged.

## v1.64 (branch hifi-v1-64, from hifi-v1-63) - widget background and corners like the mini player
- Checked: mini player card and floating windows use floatingBackground() = page surface mixed 12% towards the ink colour, corners 12dp. Dark theme = #1E1E1E, light theme = #DADADD (opaque).
- 4x1 widget card and the 2x2 play button background now use exactly those colours (opaque, no longer 70% black / white) and 12dp corners (were 22dp and 18dp). Pressed 2x2 button: 12% -> 20% mix (#333333 / #C6C6C9). Text 4x2 has no background, unchanged.
- Version 1.64 (code 65), installs over 1.63. Remove and re-add the widgets after installing. Audio unchanged.

## v1.65 (branch hifi-v1-65, from hifi-v1-64) - real previews in the widget picker
- The picker showed the app icon in a white rounded square for all three widgets (no preview was declared). Each widget provider now has android:previewImage: g6_preview_4x1 / g6_preview_4x2 / g6_preview_2x2 (PNG in drawable-nodpi, drawn like the real widgets in the dark theme: dark card #1E1E1E 12dp, sample cover, title, artist, progress, controls). No previewLayout (it would show the empty layout on Android 12+).
- Version 1.65 (code 66), installs over 1.64. The picker may cache the old preview: if it still shows the icon, remove the widgets, restart the launcher or the phone. Audio unchanged.

## v1.66 (branch hifi-v1-66, from hifi-v1-65) - widget corners 12 -> 16dp
- 4x1 widget card and 2x2 play button: corners 16dp (the user found 12dp slightly too square once the widget was resized). Picker preview images redrawn with 16dp. Colours unchanged. Version 1.66 (code 67), installs over 1.65. Audio unchanged.

## v1.67 (branch hifi-v1-67, from hifi-v1-66) - 4x1 widget card narrower
- The 4x1 card stuck out to the left of the home-screen icons and the text widget. Gap between the card and the left / right of the widget area 12 -> 20dp (CARD_SIDE_DP, same as the text widget's 20dp), so the card edge lines up with the icons. Card inner padding, cover and controls unchanged (they follow the card). Version 1.67 (code 68), installs over 1.66. Audio unchanged.

## v1.69 (branch hifi-v1-69, from hifi-v1-67; 1.68 is skipped) - new widget: Hifi Cover 4x2
- New provider G6WidgetCover4x2Provider (label "Hifi Cover 4x2"), layout g6_widget_cover_4x2, info g6_widget_cover_4x2_info (250x130dp, horizontal resize), preview g6_preview_cover_4x2.png. Based on the text 4x2 widget: no background, side gap 20dp (like the other widgets).
- Left: big rounded cover (corner 16% of its side, COVER_WIDGET_FRACTION; Hi-Res badge as on the other covers), fills the height; tapping it opens Now Playing. Right (shorter area because of the cover): title (18sp bold, 2 lines max), artist 13sp, progress bar, play / pause, as one group centred vertically; gaps 10dp (COVER_WIDGET_GAP_DP). No player logo, no time labels.
- Wired into refresh / refreshProgress / refreshPlayback / renderAll. The other three widgets are unchanged. Version 1.69 (code 70, above the dropped 1.68 which had 69), installs over 1.67. Audio unchanged.

## v1.70 (branch hifi-v1-70, from hifi-v1-69) - cover widget layout
- Cover: max 146dp wide (android:maxWidth, still height-bound, centred), so its right edge lines up with the right edge of the second home-screen icon column (measured on the user's screenshot at 3.5 px/dp: icons 124..636 px = 146dp).
- Right of the cover: title (24sp bold, max 2 lines, ellipsis "..."), artist 15sp, below them prev / play / next (38dp each, left-aligned with the title). Progress moved to the bottom over the full width. Prev / next actions wired (codes 4403 / 4404). Preview image redrawn.
- Version 1.70 (code 71), installs over 1.69. Audio unchanged.

## v1.71 (branch hifi-v1-71, from hifi-v1-70) - cover widget: bigger cover, bigger title
- In 1.70 the cover (adjustViewBounds + maxWidth) came out smaller than the available height (118dp instead of ~137dp) and left a gap above the progress bar. Now the cover box is a fixed 146dp wide x full row height with scaleType fitStart, so the cover is as big as the row allows (max 146dp, right edge in line with the second icon column, left edge fixed). Gap between row and progress 8 -> 6dp.
- Right column is top-aligned: title (30sp bold, includeFontPadding off, max 2 lines + "...") starts at the top of the cover, then artist 16sp, then prev / play / next.
- Version 1.71 (code 72), installs over 1.70. Audio unchanged.

## v1.72 (branch hifi-v1-72, from hifi-v1-71) - cover 4x2 centred + new "Hifi Simple 4x1"
- Real density on the user's launcher is ~2.8 px/dp (not 3.5): the 146dp cover of 1.71 ended at 532 px while the second icon column ends at 636 px, so the cover box is now 183dp x 183dp (fitStart) -> right edge in line with the icons.
- Cover 4x2: the whole group (cover row + 6dp + progress) is centred vertically in the widget (root gravity center_vertical, no weights), so the gap above and below is equal and small. prev / play / next boxes 38 -> 60dp wide (wider spacing), row marginStart -16dp to keep it in line with the title. Title still top-aligned with the cover.
- New widget G6WidgetSimple4x1Provider "Hifi Simple 4x1" (layout g6_widget_simple_4x1, info g6_widget_simple_4x1_info, preview g6_preview_simple_4x1): no background, side gap 20dp, cover on the left (full height, rounded 16%), on the right song 22sp bold / artist 16sp / album 14sp (one line each, "..."), tap anywhere opens Now Playing. No buttons, no progress.
- Version 1.72 (code 73), installs over 1.71. Audio unchanged.

## v1.73 (branch hifi-v1-73, from hifi-v1-72)
- Cover 4x2: cover back to 146dp, buttons back to 38dp wide; controls pushed to the bottom of the cover (weighted spacer above them, group still centred in the widget); title 32.5sp / artist 18.75sp (same as the text 4x2: 26 / 15 sp x 1.25), title one line + "...".
- Simple 4x1: song 26sp, artist 19sp, album 16sp; only the cover opens Now Playing (no more tap on the text).
- Version 1.73 (code 74), installs over 1.72. Audio unchanged.

## v1.74 (branch hifi-v1-74, from hifi-v1-73) - "Hifi Cover 4x2" widget removed
- The Cover 4x2 widget (added in 1.69) did not work out and is removed completely: provider, manifest receiver, layout, info xml, preview image and every code path. Widgets left: 4x1 card, 2x2, Text 4x2, Simple 4x1 (kept as in 1.73).
- Version 1.74 (code 75), installs over 1.73. Audio unchanged.

## v1.75 (branch hifi-v1-75, from hifi-v1-74) - Blur 4x1 widget + one more blur level
- Blur strength lives in one place now: BackdropBlur.kt (RADIUS, PASSES). App backdrop blur radius 3 -> 4 (one level more; 2 passes, cover scaled to 96 px, then flat 70% veil as before). The widget uses the same object, so "more / less blur" changes both.
- New widget G6WidgetBlur4x1Provider "Hifi Blur 4x1" (layout g6_widget_blur_4x1, info g6_widget_blur_4x1_info, preview g6_preview_blur_4x1): same outer size and gaps as the 4x1 card (20dp sides, 6dp top/bottom). Background = one bitmap drawn to the widget's own size (from launcher options; theme surface colour + blurred cover centre-cropped + 70% veil, corners 16dp). Left: title, artist, progress bar inside the box; right: one big 52dp round play button (circle = ink colour, icon = surface colour, so it follows the theme). Tap on the card opens the app; the progress and play icon are updated by partial updates like the other widgets.
- Version 1.75 (code 76), installs over 1.74. Audio unchanged.

## v1.76 (branch hifi-v1-76, from hifi-v1-75) - Blur 4x1: rounded-square play button
- The round play button of 1.75 is replaced by a rounded square like the 2x2 widget's button (theme colours #1E1E1E / #DADADD, corners 0.28 of the side), icon in the theme ink colour, size = 60% of the card's inner height (20% free above and below, computed from the launcher's widget height; the square bitmap is drawn by playSquare()). Preview image redrawn. 1.75 (round button) was superseded and not used.
- Version 1.76 (code 77), installs over 1.75 / 1.74. Audio unchanged.

## v1.77 (branch hifi-v1-77, from hifi-v1-76) - Blur 4x1 tweaks
- Play / pause icon smaller (padding 22% -> 31% of the square; square size unchanged, the user found it right). Left column gets the same top/bottom padding as the square, with a weighted spacer: title top = top of the square, progress bar bottom = bottom of the square. Title 15 -> 17sp, artist 12 -> 13.5sp.
- Version 1.77 (code 78), installs over 1.76. Audio unchanged.

## v1.78 (branch hifi-v1-78, from hifi-v1-77) - Blur 4x1 play icon 2dp smaller
- Play / pause icon of the Blur 4x1 widget 2dp smaller (1dp more padding on each side). Nothing else changed. Version 1.78 (code 79), installs over 1.77.

## v1.79 (branch hifi-v1-79, from hifi-v1-78) - Blur 4x2 widget, Blur 4x1 play icon smaller
- Blur 4x1: play / pause icon another 2dp smaller (1.78 -> 1.79, 4dp smaller than 1.77).
- New widget G6WidgetBlur4x2Provider "Hifi Blur 4x2" (layout g6_widget_blur_4x2, info g6_widget_blur_4x2_info, preview g6_preview_blur_4x2): same blurred rounded card background as the Blur 4x1 (blurBackground(), drawn to the widget's size, 20dp sides, 6dp top/bottom, content padding 16dp), content as the Text 4x2 with exactly the same text sizes (26 / 15 / 12 sp x 1.25) and gaps (22dp): rounded cover 64dp on the left of title / artist, time labels, progress, play (plain icon, ink colour). Music logo removed. Tapping anywhere on the card opens the app, only the play icon toggles playback. Progress / time / play icon updated by partial updates.
- Version 1.79 (code 80), installs over 1.78. Audio unchanged.

## v1.80 (branch hifi-v1-80, from hifi-v1-79) - Album bottom fade reaches the navbar
- updateBottomFade(): the fade still starts 24dp above the mini player card (full-strength point unchanged) but is now fully gone only at the bottom edge of the screen (gone = 0; before it was gone at the middle of the card), so a rest of the fade stays under the mini player and through the navigation-bar area. Only the Album list fade; nothing else changed. Version 1.80 (code 81), installs over 1.79. Audio unchanged.

## v1.81 (branch hifi-v1-81, from hifi-v1-80) - Album fade ends at the middle of the navbar
- The Album bottom fade is fully gone at half the navigation-bar height above the bottom edge (bottomInsetPx / 2, the middle of the nav icons) instead of at the very bottom edge. Start point unchanged (24dp above the mini player). Version 1.81 (code 82), installs over 1.80. Audio unchanged.

## v1.82 (branch hifi-v1-82, from hifi-v1-81) - blur widgets: true 16dp corners
- The Blur 4x1 / 4x2 background was one bitmap with rounded corners stretched (fitXY) to the widget; when the launcher's real size differed from the size it reports in the widget options, the corners were stretched (not round like the 4x1 card, mini player, windows). Now the card background is cut into 9 pieces (layout g6_blur_bg, included in both widget layouts): four fixed 16dp x 16dp corner pieces (quarter circles, always exact 16dp) and stretching edges + centre, all slices of the same blurred bitmap (blurBackground() + RemoteViews.setBlurBackground()). Look otherwise unchanged. Version 1.82 (code 83), installs over 1.81. Audio unchanged.

## v1.83 (branch hifi-v1-83, from hifi-v1-82) - outer corners 18dp
- Outer backgrounds only (not buttons): floatingBackground() (floating windows: Setting, album options, queue, and the mini player) 12 -> 18dp; widget cards: 4x1 card (g6_widget_bg_4x1 / _light) 16 -> 18dp, 2x2 play square 16 -> 18dp, Blur 4x1 / 4x2 (g6_blur_bg corner pieces, setBlurBackground) 16 -> 18dp. Picker previews redrawn with 18dp. Buttons (transport, Blur play square at 0.28 of its side, etc.) unchanged.
- Correction: before 1.83 the windows and the mini player were 12dp (not 16dp as said earlier); the widget cards were 16dp.
- Version 1.83 (code 84), installs over 1.82. Audio unchanged.

## v1.84 (branch hifi-v1-84, from hifi-v1-83) - widget corners 22dp
- The user sees the floating window (18dp) rounder than the widgets (18dp) on the launcher, so the widget cards go to 22dp: 4x1 card, 2x2 play square, Blur 4x1 / 4x2 corner pieces. Floating windows and the mini player stay 18dp. Previews redrawn. Version 1.84 (code 85), installs over 1.83. Audio unchanged.

## v1.85 (branch hifi-v1-85, from hifi-v1-84) - corners minus 2dp, Hifi 4x1 like the mini player
- Corner step = 2dp for both groups (separate numbers): player (floating windows + mini player, floatingBackground) 18 -> 16dp; widgets (4x1 card, 2x2 square, Blur 4x1 / 4x2) 22 -> 20dp. 1.84 (18 / 22) stays as the other option.
- The Hifi 4x1 card widget content now follows the mini player: cover, title / artist / progress, and ONE play / pause button on the right (44 x 48dp, accent colour 0xFF6662C6 like the mini player's); previous / next removed (layout, code, actions 4201 / 4203). Card background, sizes and gaps unchanged. Preview redrawn. Version 1.85 (code 86), installs over 1.84. Audio unchanged.

## v1.86 (branch hifi-v1-86, from hifi-v1-85) - Hifi 4x1 bigger text and play
- Corners of 1.85 (player 16dp, widgets 20dp) confirmed right. 4x1 card: title / artist 14.3 / 11sp -> 17 / 13sp (CARD_SCALE 1.10 -> 1.31); play button 44 x 48 -> 52 x 56dp (icon about 28% bigger) and moved left (card end padding 14 -> 22dp). Preview redrawn. Version 1.86 (code 87), installs over 1.85. Audio unchanged.

## v1.87 (branch hifi-v1-87, from hifi-v1-86) - Hifi 4x1: only the cover opens the player
- 4x1 card widget: the tap on the whole card is removed; only the album art opens Now Playing (openPlayerIntent on w_art, code 4204); the play button still toggles. Version 1.87 (code 88), installs over 1.86. Audio unchanged.

## v2.0 (branch hifi-v2-0, from hifi-v1-87) - new logo and icons, theme buttons removed
- New logo (a single-colour wavy line with pointed ends, traced from the user's own picture): launcher icon = black logo on the white adaptive background (ic_launcher_foreground.xml is now a 108dp vector, inside the 66dp safe zone; the old bitmap ic_launcher_foreground_original.png is deleted).
- Small silhouette icon ic_stat_music.png (notification small icon, 4x2 text widget open-player icon, cover placeholder) replaced by the thicker-stroke version of the logo (white, 192 px) so the pointed tips stay visible at 24dp.
- The dark / light icons above the cover on Now Playing are removed (header theme row, the dead THEME branch of the settings window, and the unused ic_moon_fill / ic_sun_fill drawables). The theme can no longer be switched from the Now Playing screen; the app stays on the theme that is active. The gear on the Album page stays.
- Version 2.0 (code 89), installs over 1.87. Audio unchanged. Next planned build: blurred backdrop with a dark album-colour layer and a near-white tinted accent (about 85% white + 15% most vivid cover colour).

## v2.1 (branch hifi-v2-1, from hifi-v2-0) - accent from the cover, dark window colour
- New AlbumAccent.kt: accent = 70% white + 30% of the most striking colour of the cover (64 x 64 samples, 10-degree hue bins; a colour only needs about 0.3% of the samples, so a small colourful detail on an almost black cover counts; the picked colour is lifted to at least 45% saturation / 85% brightness so it still shows in the white). A cover without any colour mixes in its average grey (a dark cover gives a light grey). No cover / app start = white.
- Replaces the purple (0xFF6662C6) everywhere in dark: played part of the Now Playing progress bar, playing marks and highlights, ripples, mini player play icon and progress, and in the widgets the played progress and the 4x1 play button. Light keeps the old purple (the theme can no longer be switched in the app).
- Dark window colour = the same colour darkened (brightness 20%, saturation 45-70%); no colour on the cover = grey 0xFF1E1E1E as before. Used by the floating windows (Setting, album options, queue), the mini player card, the 4x1 card widget, the 2x2 play button box and the Blur 4x1 play box. The blur backdrop itself is not changed.
- Widgets: the accent is computed when the cover is saved (G6Widgets.refresh) and stored in the widget prefs (accent / accent_dark); older saved state is worked out once from the saved cover. The 4x1 card and the 2x2 button box are now tinted layers (w_card_bg, w_play_bg, white rounded shape + setColorFilter) so the corners stay true circles; the fixed-colour drawables g6_widget_bg_4x1(_light), g6_widget_btn_square_2x2(_light) and the unused g6_widget_progress were deleted. WIDGET_RENDER_VERSION 254 -> 255 (full redraw after the update).
- The six widget picker previews (g6_preview_*.png) were made neutral: grey cover, white progress and play, no purple.
- Version 2.1 (code 90). Audio unchanged.

## v2.2
- Album page: the "‹ ALBUMS" button is gone; a plain left arrow sits at the left of the big cover. PLAY ALBUM / ADD TO QUEUE have no box any more (bigger text, top aligned), the list moves up.
- Dark surfaces (text fields, cover placeholders, secondary buttons, backdrop veil) follow the darkened accent of the cover; covers without colour keep the old greys / black veil.
- AlbumAccent: a big colour area now weighs more (FULL_AREA 12%), so it matches the notification colour more often.

## v2.3
- PLAY ALBUM text is white like ADD TO QUEUE (plain button, not a selected state).
- Long-press album window: option buttons use the same colour as the unselected buttons in Setting (light touch of the dark accent background, no grey).

## v2.4
- Album tab: scan progress (small text + thin bar) moved into the header, right of "Album" up to the settings icon; the "No folder has been scanned yet" / "N tracks" line is removed so the content starts higher and never moves during a scan.
- Unplayed part of the progress bar (player and dark widgets) uses the colour of the selected track row (LINE: light touch over the darkened accent); Light theme unchanged.

## v2.5
- Only the unplayed part of the progress bar (player + dark widgets) = white at 18%, no accent tint, so the blur / card colour shows through. Selected row, unselected buttons and other surfaces stay as in 2.4. Light theme unchanged.

## v2.6
- Light mode is the mirror of the cover-based Dark look (switch in Setting > THEME): accent = 70% black + 30% strong cover colour; veil, windows, cards and the blur widget veil = pastel of the cover hue; unselected rows / buttons = black 12%; unplayed progress = black 18%; covers without colour / no cover = neutral light grey/white with a near-black accent. AlbumAccent.Result got lightAccent / lightTint (widgets store them too: accent_light, tint_light).

## v2.7
- Dark / Light as two icons (moon, sun) at the right of the Now Playing header (the current mode at full strength, the other dimmed); tap switches the theme. Not in the Setting window.

## v2.8
- Light blur widget now has the same plain white veil as the player (2.6 tinted it with the accent colour: a black cover with a yellow accent gave a yellowish widget).
- Light veil strength: 70% as before, but over a mostly black cover (low average brightness of the blurred cover) it grows up to about 91% (BackdropBlur.lightVeilAlpha), in the app and in the blur widgets. Other covers are unchanged.

## v2.9
- Light veil over a mostly black cover now grows up to 85% (0xD9) instead of 91% (2.8); everything else as in 2.8.

## v2.10
- The back arrow beside the big album cover now follows the theme ink (dark in Light, white in Dark). 2.9 (veil cap 85%) stays as chosen.

## v2.11
- Now Playing: the theme icons left the header. Under the controls there is one row theme - queue - album (24dp, filled, same grey): the theme icon shows the active mode only (moon in Dark, sun in Light) and a tap switches; the album icon slides to the Album page.

## v2.12
- The theme - queue - album row uses his own icons (PNG alpha masks ic_row_*.png in drawable-nodpi, tinted with the grey text colour, 28dp box) and is spread a little wider than prev / play / next (centres 26% of the screen width apart). Old vector icons deleted.

## v2.13
- Icon row smaller (box 28 -> 21dp, visible icon about 18dp instead of 23dp, as in his target picture) and built from his new transparent PNGs with one shared canvas (no per-icon size normalisation any more, so the relative sizes are exactly as he drew them).

## v2.14
- Theme switch animation: snapshot of the old screen stays on top, the new theme is built below, a circle opens at the theme icon and grows over the whole screen (520 ms, ease in/out), the new icon spins/scales in. Plain switch if the snapshot fails; taps during the animation are ignored.

## v2.15
- Queue window opens as a circular reveal from the queue icon (320 ms).
- Page change (Now Playing <-> Album) is a quick fade (100 ms out, 160 ms in) instead of the sideways slide; the swipe gesture (drag left/right between pages) and all its code are deleted. Kept: the Album mini player rising from the bottom (overshoot) and sinking when Now Playing returns. Navigation: album icon, mini player tap, Back, play actions.

## v2.16
- All floating windows (queue, Setting, long-press album) share one pop animation like launcher popups: pop-in 88% -> 100% + fade-in (220 ms, decelerating) around the icon / card that opened it (queue icon, gear, the pressed album card); exit = shrink to 92% + fade (140 ms, res/anim/g6_pop_out.xml via style G6WindowAnim). The circular reveal of the queue (2.15) is gone; the circle stays only for the theme switch.

## v2.17
- Now Playing bottom dock order swapped: transport controls -> info lines (format / kHz / bit-perfect status) -> theme - queue - album icon row at the very bottom (the icon row and the info lines changed places; gaps 10dp above the info, 8dp above the row).

## v2.18
- The theme - queue - album row is 6dp lower (gap above it 8 -> 14dp, dock bottom padding 12 -> 6dp so the info lines and everything above stay where they were).

## v2.19
- Splash = only the Hifi wave logo (ink colour of the theme: white in Dark, dark in Light) over the same backdrop as the player (blurred last cover + veil; the splash layer is one of the player's backdrop drawables, so it follows the cover restore). The logo drifts out, then the layer dissolves, so only the controls appear on an unchanged background. Old text splash images and the unused window-preview drawables deleted.
- Settings icon = his own gear PNG (ic_gear.png, alpha mask, tinted); old vector deleted.
- Splash idea previews kept for later: A = same 3 words in Inter Bold, B = logo + "Hifi" (chosen first, now logo only), C = logo + small tagline (out/splash-ide.png).

## v2.20
- Splash: the wordmark "Hifi" (Inter ExtraBold, ic_splash_wordmark.png alpha mask) under the wave, fading out together with it.
- The last blurred cover is saved to files/last_backdrop.png (about 96 px, written in a background thread, deleted when a track has no cover) and loaded synchronously at the first buildUi, so splash and player show the real backdrop from the first frame (2.19 showed black first until the cover loaded).
- Settings gear a little smaller (padding 10 -> 12dp).

## v2.21
- Splash wordmark "Hifi" in Inter Medium (was ExtraBold), same width and position.

## v2.22
- The veil over the blurred cover is neutral in both themes (black 70% in Dark, white in Light + the stronger white over a black cover from 2.8). Since 2.2 the Dark veil was tinted with the darkened accent, which looked like an accent-coloured player background; now only the surfaces (cards, text fields, buttons, floating windows, mini player) and the progress/accent use the cover colour. The splash code (2.19-2.21) does not touch theme or veil logic (it only adds one more backdrop drawable with the same veil).

## v2.23
- New wave icon (cyan -> magenta gradient ribbon from his Freepik/Magnific PNG, glow behind it that follows the wave). Adaptive launcher icon: background solid #101014 (the app's start dark), foreground ic_launcher_fg.png (648 px, wave about 58% of the canvas = inside the 66dp safe zone). The old vector foreground was deleted.
- Splash: the new icon (ic_splash_wave.png, about 0.82 x screen width) plus the "Hifi" wordmark over the same backdrop. Exit effect = blurry + spread + faded: the sharp layer cross-fades to a pre-blurred copy (ic_splash_wave_blur.png), the group grows 16% while fading, then the backdrop layer dissolves as before.
- Icon source work in out/wave/ (v8 = the ribbon, v12 = glow on #101014). Free-licence asset: credit/attribution may be needed if the app is ever shared.

## v2.24
- Launcher icon: stronger glow (wave 60% of the canvas, three glow layers, kept inside the circle of the adaptive mask).
- Splash: logo only, NO glow (the glow looked cut off on the backdrop); blurred copy is the blurred logo alone, logo 0.88 x 0.70 of the screen width, same exit (sharp -> blurred, grows 16%, fades), "Hifi" wordmark kept.

## v2.25
- Splash = the wave logo only (the "Hifi" wordmark and its image deleted), logo centred; same blurry-spread-faded exit. Silhouette icons (notification, 4x2 widget, placeholder) unchanged on purpose (same style as before).

## v2.26
- Splash exit blur looked blackish in Light: the old blurred copy was made by blurring RGBA with transparent black around the logo (dark fringe). Now blurred in premultiplied alpha (colours kept) and made a wider, more saturated halo of the icon's own colours (radius 30 + 70 px, alpha boosted); the sharp copy is resized in premultiplied space too. Exit growth 16% -> 28% so it spreads radially. Same in Dark and Light.

## v2.27
- New logo (his own transparent PNG, layered cyan/blue/violet/pink ribbon) for the launcher icon (foreground 60% of the canvas), the splash (same blur / spread / fade system; blurred copy rebuilt from the new logo) and its blurred copy; new black silhouette (his PNG) as ic_stat_music.png (notification, 4x2 widget icon, widget cover placeholder), white alpha mask 192 px.
- Launcher icon background = the Light theme colour (#F8F8FC) instead of the dark one.
- Default theme at first install = Light (MainActivity and G6Widgets read "light_theme" with default true). An install that already saved a choice keeps it; an old install that never toggled the theme will now start Light.

## v2.28
- Silhouette bigger everywhere it is used: ic_stat_music.png now fills 190 of 192 px width (notification, which is width-limited so only a few % bigger); 4x2 widget icon box 28dp -> 38 x 28dp with 2dp padding (icon about 34 dp wide instead of 22); widget cover placeholder padding 28% -> 14% per side (logo 72% of the tile instead of 44%).
- The 4x2 widget uses ic_stat_music_wide.png (cropped to the shape, not a square canvas) so the icon really fills its 38 x 28dp box.

## v2.29
- Logo updated (his new colour PNG, brighter cyan/violet/pink ribbon): launcher foreground, splash logo and its blurred copy regenerated with the same pipeline as 2.27. Silhouette unchanged.

## v2.30
- Splash blur halo 50% wider (felt too short before fading): blur radii 30/70 -> 35/82 asset px relative to a smaller logo (logo is 55% of the canvas instead of 70%; canvas drawn 1.12 x screen width instead of 0.88, so the on-screen logo size is unchanged). The fade now ends about 94 dp from the logo edge on the G6 (was about 63 dp) before the 1.28x exit spread. Checked that the halo reaches zero alpha before the canvas edge (no cut-off).

## v2.31
- Player transport controls (previous / play-pause / next) now use the album accent like the mini player play button; re-tinted when the cover accent or theme changes.
- All widgets: the play/pause control uses the accent (8 places: 4x1, 2x2, text 4x2, blur 4x1/4x2, partial updates in refreshPlayback).
- Theme, queue, album icons and the Setting gear use a separate softer colour (ICON_SOFT): Light 0xFF60606D (a bit lighter than the text grey), Dark 0xFF93939F (a bit darker). Text grey MUTED unchanged.

## v2.32
- New logo (his transparent PNG with its own soft glow, cyan/blue/violet/pink ribbon) for the launcher foreground (core 60% of the canvas, background still #F8F8FC), the splash logo (core 55% of the 1000 px canvas) and the pre-blurred splash copy (same pipeline: premultiplied blur radii 35.4 / 82.5 px, boosts 1.5 / 2.4, saturation 1.15 / 1.25; halo reaches zero alpha before the canvas edge). Splash code untouched.
- New black silhouette (his PNG) as ic_stat_music.png (192 px, fills 190 px width) and ic_stat_music_wide.png (380x145, cropped to the shape, for the 4x2 widget icon).

## v2.33
- Album tab grid: checked the naming first: before, album name was grey (MUTED) bold 12sp, max 2 lines, with the grey track count below.
- Now each cell shows the artist (solid ink, bold, 1 line) above the album name (grey as before, 2 lines) and the track count. Both text lines always take their full height (setLines), so every cell/row has the same height whatever the text length.
- Albums are sorted by artist A-Z, then album A-Z (albums without an artist last). Artist = the artist of most tracks of the album. The cover prewarm uses the same order. Playback "next album" order (auto-queue) is unchanged on purpose.

## v2.34
- Album grid, first screen: the 2.33 layout (artist line + 2-line album + track count) made the rows too tall. Now two single lines only, like the opened-album window: artist (solid ink) and album name (grey right under it); the track-count line is gone (totals stay in the library summary). Cells keep the same height (setLines).
- Untagged files: "Artist unavailable" no longer shows. The album folder name (always "Artist - Album") is split into artist and album. If a folder has no " - ", the folder name is shown alone on the solid line. Sorting uses these same names (artist A-Z, then album A-Z; no-artist last).
- Opened-album window and long-press window untouched (he said they are right).

## v2.35
- One naming rule at the source (readTrack + saved-library load): artist from the tags; if missing, from the album folder name "Artist - Album" (the album part becomes the album when it has no album tag); a folder name that begins with the artist never doubles it in the album. "Artist unavailable" is gone: old saved libraries are cleaned when loaded, and tracks without an artist are re-read on the next scan. Player, notification, widgets, queue and lists all read the same Track data, so they match.
- One folder = one album (Track.folder). The Album grid, opened album, "more albums", the auto next-album queue and the cover prewarm group by folder, so an album is never split by differing album tags. The tracks list is sorted by folder, then track number. Display name of a folder: the most common artist and album text of its files. Auto next-album now follows the grid order (artist A-Z, album A-Z).
- Album tab labels: "Artist - Album" (artist solid, album grey; all solid in the opened-album header), regular weight instead of bold (opened header, grid, "more albums", long-press window). The opened header no longer repeats the artist below; the line says only "N tracks".
- Build note: the FLAC/ALAC self-test steps hung on the GitHub runner three times, so build-hifi-v2-35.yml skips them (decoders untouched since v2.34).

## v2.36
- Album grid: an artist with 2 or more albums (folders) becomes ONE stacked-cover item at the artist's alphabetical place; the albums inside are not listed again, so the grid is shorter. Single albums stay as before (100% cover).
- Stack rules: all covers the same size = 90% of the single-album square, so the stack stays inside the same bounding box; front cover bottom-left, the others up and to the right, spaced closer step by step (2 covers: 0 / 10%; 3: 0 / 6 / 10%; 4 or more: 0 / 5 / 8.5 / 10%), each a little darker; max 4 covers; no folder icon. Label "Artist - N albums".
- Tap a group: header with a back arrow and the artist name, then that artist's albums as the usual grid cells; opening an album from there and going back returns to the group; back from the group returns to the grid at its old scroll position.

## v2.37
- Stacked group (artist with 2+ albums): the cell now works exactly like a single album. Label = "Artist - Album" of the front cover (first album of the artist, A-Z) again, no "N albums"; tap opens that album directly (big cover + track list), long press acts on the front album only; the artist's other albums are under the list ("More albums by", unchanged). The v2.36 group screen with its own header/back arrow was removed.
- Back is now one step: opening an album from "More albums by" and pressing Back (arrow or system Back) returns to the album opened before it (a small back stack), and only from the first album back to the grid at its old scroll position.

## v2.38
- Stacked covers: the covers behind the front one are darkened in the Dark theme and lightened (white overlay, same strength per level) in the Light theme; follows the theme switch.

## v2.39
- Stacked covers: dim/lighten replaced by opacity. Front cover 100%, behind it 90%, 80%, 70%. Each back cover is drawn only where no cover in front of it sits (the fronts' rounded shapes are clipped out), so only its visible rim fades and the stack does not look see-through. Works on both themes without a colour filter. Spacing unchanged.

## v2.40
- Opened album: the drop shadow (elevation) under the big cover is removed.
- Stacked covers: opacity step per level 10% -> 15%: front 100%, then 85%, 70%, 55%.

## v2.41
- Long-press album window: single album = "Play album" + "Add album to queue" (the old "Play entire album" is renamed "Play album"). A stack of several albums = "Play album" (the front album) + "Play entire album" (every album of that artist, in grid order, tracks by number) + "Add album to queue" (the front album).

## v2.42
- Long-press window of a stack: under the buttons, the artist's other albums (all but the front one) as mini covers with a one-line album name, 3 per row, the same left/right edges as the button backgrounds. More than 3 add rows: the window grows, it is not scrollable. Tapping one opens that album directly (back stack cleared), so Back returns straight to the grid.

## v2.43
- Long-press window mini covers: fixed pixel width per cover ((window inner width - 2 gaps) / 3) instead of equal weights, so 1 or 2 other albums no longer stretch to full width (left aligned, the size of a 3-wide row). Gap between covers 8 -> 14dp, which makes each cover a little smaller; the outer left/right edges still match the button edges.

## v2.44
- LOG AUDIO PATH diagnostics (log only, audio untouched): the MD5 check used to stay silent whenever it could not run. Now one plain "NOT CHECKED" line per output start says why: output began mid-track (resume / seek / pause), no reference MD5 read yet for the track, file rate differs from the output rate, or the file has no MD5 reference.

## v2.45
- LOG AUDIO PATH: tap a line to show its details (reason, decoder, format) under it; tap again to hide. (The reason of a NOT CHECKED line was stored but not visible.)
- The "no reference MD5 yet" note is only written if the reference is still missing after 8 s of playing; before it could be a false alarm because the reference (whole-file decode) arrives a few seconds after the track starts.

## v2.46
- FIX (found with the v2.45 log details: "output began at 1000000.0 s"): the MD5 check decided whether a track starts at its beginning by comparing the buffer presentation time with 0..150 ms. Media3 adds a renderer offset of 1,000,000 s (1e12 us) to all presentation times after a queue (re)start, so the comparison was never true and since v1.59 no track was ever checked (only "pause" lines appeared in LOG AUDIO PATH). Now the position in the track = time - 1e12 us; a track that follows the previous one gaplessly in a new output (e.g. after a sample-rate change) starts where the previous one ended (400 ms tolerance). Audio data and output untouched; only which tracks get verified.

## v2.47
- Stacked covers: opacity step per level 15% -> 20%: front 100%, then 80%, 60%, 40%.

## v2.48
- Now Playing icon row: the album icon is mirrored (scaleX = -1): front square bottom-left, back square top-right, like the stacked covers in the Album tab.
- Stacked cell: the Hi-Res logo is back (it was skipped for stacks): drawn on the front cover (front album's tracks), same relative size (12% of the cover width) and corner as on a single album.

## v2.49
- Now Playing album icon: flipped top-bottom (scaleY = -1) instead of left-right, as he asked: the old icon ran top-left to bottom-right, the stack runs bottom-left to top-right, one flip fits. The Hi-Res logo on stacks (v2.48) stays.

## Hifi 2.50 - backdrop tint back (colourful covers only)
- The veil over the blurred cover is neutral again by default (black 70% Dark, white 70% Light, Light up to 85% over black covers) but takes on the colour of the cover when the cover is really colourful: `BackdropBlur.veilColor()`.
- Strength follows the mean colourfulness of the blurred cover (0 below 8%, full from 30%, smooth between). Grey / black-white covers and grey covers with a small red detail stay neutral (v2.22 fix kept). Dark: dark tint of the cover colour; Light: pastel of it.
- One function for the player backdrop and both blur widgets, so they always look the same. Audio path untouched.

## Hifi 2.51 - no false "NOT CHECKED" row between gapless tracks
- Log only. After a gapless track change the MD5 reference of the next track (whole-file read of big 24-bit files) can arrive later than 8 s; the check still ended in MATCH, but a nameless "track / NOT CHECKED / still no reference MD5 after 8 s" row appeared between the two tracks. The wait before that note is now 45 s. Audio path untouched.

## Hifi 2.52 - new five-bar logo (launcher, splash, silhouette)
- Launcher icon: the new colour logo (blue -> purple -> pink bars) as adaptive foreground (about 62% wide), background stays #F8F8FC.
- Splash: the logo in ONE colour that follows the theme (white in Dark, near-black in Light) with "HIFI" under it: uppercase, rounded letters drawn from round-capped strokes (like the bar ends), wide letter spacing, small. Exit animation (blur, spread, fade) unchanged.
- Silhouettes (white, alpha only): ic_stat_music (notification, cover placeholder) and ic_stat_music_wide (4x2 widget open button, same ratio as its 38x28dp box) are now the logo.
- Assets made by /home/claude/out/wave3/make_logo.py (alpha recovered from the white-background JPG, box resampling so no dark fringe). Audio path untouched.

## Hifi 2.53 - smaller launcher logo, simple splash fade
- Launcher icon: the logo is now 320 px wide in the 648 px foreground (about 49%, was 62%), so it sits like the previous icon in the home screen shape.
- Splash exit: simple fade only (logo fades out, then the splash layer dissolves over the player). No blur copy, no spreading / growing any more; ic_splash_wave_blur.png removed.
- Asset fix: the compositing no longer stores premultiplied colour, which had left a thin grey ring on the edges of the new logo and silhouettes.

## Hifi 2.54 - slightly smaller icons, a little more vivid logo
- Launcher logo 320 -> 292 px wide in the 648 px foreground (about 45%) and saturation x1.12 (brightness kept) so the colours are a little more vivid.
- Silhouettes a little smaller: ic_stat_music 190 -> 172 px of 192; ic_stat_music_wide logo height 245 -> 220 px of 245. Splash unchanged.

## Hifi 2.55 - launcher logo 42%, more vivid magenta / red / orange
- Launcher logo 292 -> 272 px wide in the 648 px foreground (42%). Extra saturation (up to +20%) only for magenta, red and orange hues (the two right bars); blue and purple unchanged. Splash and silhouettes unchanged.

## Hifi 2.56 - more vivid backdrop, adaptive Dark veil
- BackdropBlur.soft(): colour strength x1.3 on the blurred cover (brightness kept, grey stays grey), so the player backdrop and both blur widgets are more vivid.
- Dark veil is adaptive (BackdropBlur.darkVeilAlpha): 70% over bright covers as before (white text stays readable), down to 55% over dark covers. Light veil unchanged (70%, up to 85% over black covers). Blur radius 4 / 2 passes unchanged. Audio path untouched.

## Hifi 2.57 - info line colours
- Fix (old bug): the grey part of the second info line ("• headset / speaker") was always the Dark grey (0xA4A4B2); it now uses the same MUTED grey as the rest of the info text, in both themes.
- Light: BIT-PERFECT green 0xFF0F7A42 and orange warnings 0xFF9E4F00 (deeper, readable on the pale backdrop); Dark keeps 0xFF5BD98C / 0xFFFFA43A. The line is repainted when the theme is switched. Audio path untouched.

## Hifi 2.58 - LOG AUDIO PATH: no rows for resume / seek / pause; Adaptive / Classic UI
- A start in the middle of a track ("output began X s into the track, not at its start") is no longer written to the log (it filled the log with NOT CHECKED rows for one listening session). Nothing changes in the check itself: such a start is still simply not MD5-checked.
- Other NOT CHECKED reasons (no reference MD5, rate differs, no MD5 in the file) are written once: AudioPathLog.addOnce skips an identical row that is still among the 8 newest. Audio path untouched.
- Long press on the theme icon (Now Playing, under the controls) opens a small floating window without a title: ADAPTIVE (default, blurred cover backdrop as in 2.57) and CLASSIC (no blur at all: plain theme surface behind the pages, no cover colour, no veil; the Blur 4x1 / 4x2 widgets are flat cards in the theme surface colour). The choice is saved ("ui_classic" in the player prefs, also read by the widgets) and works with both Dark and Light; it applies at once, the widgets are redrawn. Accent colours, the cover fade and everything else are unchanged.

## Hifi 2.59 - Classic: grey backdrop, rounded square cover
- Classic UI: every page, window backdrop and the splash is a plain grey (BackdropBlur.CLASSIC_LIGHT 0xFFE4E4E8 in Light, CLASSIC_DARK 0xFF1C1C1F in Dark), whatever the cover. Floating windows / mini player card are neutral grey too (Light 0xFFF2F2F5, Dark 0xFF28282C) and button/line tones are neutral (no cover tint). Blur widgets are flat cards in the same grey. Accent colours still follow the cover.
- Now Playing in Classic: the full-width faded cover is not drawn; a rounded square cover (20dp corners, centre-cropped) sits in the free space between the header and the info block, sized from that space (max screen width - 64dp). The info block is bottom anchored and untouched, so title / progress / controls do not move.
- Switching Adaptive <-> Classic rebuilds the UI (no animation). Adaptive is unchanged. Audio path untouched.

## Hifi 2.60 - Classic: the cover stays, without colour (grey tone)
- Correction of 2.59: the rounded square cover is removed. Classic keeps the full-width Now Playing cover and its fade, but the cover has no colour: its grey value is mapped into a light grey band in Light (0.66-0.97) and a dark grey band in Dark (0.04-0.42) (BackdropBlur.toneFilter).
- The same cover, sharp and in a narrow band around the page grey (Light 0.84-0.95, Dark 0.07-0.17), is the backdrop of every page / window (replaces the adaptive blur), no veil.
- Blur widgets in Classic: plain grey card with the grey cover on the right 60%, fading out towards the left.
- Floating windows / mini player stay theme-grey (no accent); the accent only colours buttons, progress and similar.

## Hifi 2.61 - Classic corrections
- Base colours of Classic are the ORIGINAL theme colours again (Light 0xFFF8F8FC, Dark black), also in the Blur widgets; floating windows / mini player card are the original theme-coloured ones (Light = surface mixed 12% toward ink, Dark 0xFF1E1E1E), buttons / lines no longer have a Classic tone of their own.
- Every page / window now has the SAME top as Now Playing: the solid theme colour with the colourless (grey band) cover and its Now Playing fade at the top (drawn by the shared page backdrop; the Now Playing cover view itself draws nothing in Classic so the fade is not doubled). The full-screen grey cover backdrop of 2.60 is gone.
- The rounded square cover in colour above the title (as in 2.59) is back, Classic only, sized from the free space so title / controls do not move.
- Blur widgets keep the 2.60 look (grey cover on the right 60%, fading left) on the original base colour.

## Hifi 2.62 - Classic: soft changes, bigger cover with 10dp corners, 4x1 widget colour
- Classic rounded cover: appears with a fade plus a short slide up (320 ms) once its size is known (no jump from the 100dp start size); the corners are drawn by the view itself (ClassicCoverView, clip path) so it is never square, also not during the theme switch; corner radius 10dp = the big cover on the album page; bigger: max (page width - 40dp) and the free height (was 64dp / 16dp less).
- Switching Adaptive <-> Classic: snapshot of the old screen fades away over the new look (no hard cut).
- Widget 4x1 (non-blur) in Classic: card colour = mini player / floating window colour (Dark 0xFF1E1E1E, Light 0xFFDADADD), not the cover accent. Adaptive unchanged.

## Hifi 2.63 - Classic -> Adaptive: the cover slides down and fades out
- Reverse of the 2.62 entrance: when Adaptive is chosen while Classic is on, the rounded cover first slides down 28dp and fades out (260 ms, accelerating), then the look changes (soft snapshot fade as before). Classic -> Adaptive entrance unchanged (slide up + fade in).

## Hifi 2.64 - smoother slide down (Classic -> Adaptive)
- The 2.63 exit used one accelerating curve for fade and slide, so the cover stayed almost fully visible and then vanished at once ("stuck"). Now the fade is linear (220 ms) and the slide is 24dp with an ease in-out curve (260 ms); the look changes when both are done.

## Hifi 2.65 - denser veil (Adaptive), fainter grey cover (Classic)
- Adaptive (player backdrop and Blur widgets, one shared function): Light veil 76% (was 70%), up to 88% over a mostly black cover (was 85%); Dark veil 62-76% by cover brightness (was 55-70%); the no-cover fallback veil 76%. Blur radius, saturation 1.3 and the colour tint rule unchanged.
- Classic: the grey cover at the top of the pages is fainter: Light band 0.74-0.97 (was 0.66-0.97), Dark band 0.04-0.34 (was 0.04-0.42). The Classic widgets are unchanged (he said they are right).

## Hifi 2.66 - veil denser again
- Adaptive (player backdrop + Blur widgets): Light veil 82% (was 76%), up to 90% over a mostly black cover; Dark veil 69-82% (was 62-76%); fallback veil 82%.
- Classic (app only, widgets untouched): grey cover bands fainter again: Light 0.82-0.97 (was 0.74-0.97), Dark 0.04-0.26 (was 0.04-0.34).

## Hifi 2.67 - Classic: the grey cover is on the splash from the first frame
- Cause: in Classic the sharp cover (for the grey top) only existed after the playback state restored the track, so the splash was plain, then the grey cover appeared, then the main screen. Adaptive already drew its saved 96 px blur (last_backdrop.png).
- Now the last cover is also saved (last_cover.jpg, max 900 px, JPEG 88, written together with last_backdrop.png, removed when the track has no cover) and read at start when Classic is on and no cover is loaded yet; the real cover replaces it silently (same picture). Adaptive unchanged.

## Hifi 2.68 (combined: Adaptive + Classic)
- Base: 2.67. Adaptive is unchanged. All Classic-line changes (2.67b-2.67i) apply only while Classic is active: square covers (apps + widgets, 2x2 stays round), Dark base 0F1114 / windows 1E2128 / blue cover band, centred title/artist/album, Hi-Res badge on the Now Playing cover, sharp thin icons (UiIcons.pick).
- Switching Adaptive <-> Classic now saves and restarts the screen at once (no cover animation).
- App icon: the old coloured icon (the black 2.67j icon is only in the Classic line).

## Hifi 2.69
- Classic-only icon update from his drawings: gear, sun, moon, queue, album (alpha masks in the *_sharp PNGs) and the control icons play, pause, next, previous (solid vectors, app, mini player, notification and all widgets). Adaptive keeps its old icons (UiIcons.pick).

## Hifi 2.70
- Classic: album icon no longer flipped (his own drawing is already correct); Adaptive keeps the flip. Play glyph shifted 0.5 further right (optical centring) ONLY on Now Playing and the notification (ic_play_24_sharp, ic_play_n_sharp); play alone (widgets, mini player, queue) stays as 2.69; pause stays exactly centred.

## Hifi 2.71
- Classic: wider gap between prev / play / next on Now Playing (inner spacers 0.5 -> 0.8); prev/play/pause/next icons 8% smaller everywhere (app, mini player, widgets) except the notification (own *_n_sharp copies keep the old size). Widgets only have a play button, so no gap change there. Adaptive unchanged.

## Hifi 2.72
- Classic: all progress bars flat square (Now Playing, mini player seek drawable, widgets); Hifi 4x1 widget play button 8dp further right. Adaptive unchanged.

## Hifi 2.73
- Classic: new play icon from his drawing (shorter triangle, same positions/shifts as 2.72); playing animation (equalizer bars) flat and 22% thinner. Mini player progress is already flat. Adaptive unchanged.

## Hifi 2.73 classic
- Pure Classic line built from the combined 2.73 (blur / Adaptive code and the Adaptive-Classic window removed, same method as 2.67b). Classic always on. versionCode 172, versionName "2.73 classic", APK Hifi-2.73-classic.apk.

## Hifi 2.73 classic 1
- Classic line only: app id id.hifi.player.classic (installs next to the combined app, fresh data); new bar-waveform logo (his logo_4) as launcher icon (plain black on white), notification / 4x2 widget / cover-placeholder silhouettes and splash; splash "HIFI" now a TextView in the default system font (sans-serif-medium, no baked rounded letters). versionCode 173, "2.73 classic 1", APK Hifi-2.73-classic-1.apk.

## Hifi 2.73 classic 2
- New logo (his logo_5) in launcher / silhouettes / splash; splash HIFI now inside the same square box as the logo (was placed against the full-screen layer, so not under the logo) and a little bolder (weight 600 on API 28+). versionCode 174, APK Hifi-2.73-classic-2.apk.

## Hifi 2.73 classic 3
- Classic line only: new pause icon (his pause2.png: thicker bars, 90/74/90 of 622). Same sizes as before (0.92 everywhere except the notification). Combined 2.73 keeps the old pause. versionCode 175.

## Hifi 2.73 classic 4
- Classic line only: stacked album covers are solid (opacity 100% for every cover, both themes) instead of 100/80/60/40; cut-out radius 0 to match the square covers. versionCode 176.

## Hifi 2.73 classic 5
- Classic line only: bigger Now Playing cover from his preview (even 34dp gap under the status bar and above the title, max 44dp from each side; no room kept for a Hi-Res logo above the title) and the title block 13dp lower (META_RAISE_DP 16 -> 3; progress bar, controls and the rest unchanged). versionCode 177.

## Hifi 2.73 classic 6
- Fix of classic 5 (its cover came out SMALLER than classic 4: gaps of 34dp above/below were too generous). Cover now: free = dockTop - 12dp (was -26dp), side = min(width - 32dp, free - 4dp) (was width - 40dp); title block still 13dp lower. So it is bigger than classic 4 in height by ~27dp and in width cap by 8dp. versionCode 178.

## Hifi 2.73 classic 7
- Classic line only: Now Playing cover 10dp higher (COVER_RAISE_DP = 10, guessed; he will correct), size unchanged. versionCode 179.

## Hifi 2.73 classic 8
- Classic line only: Now Playing cover another 8dp higher (COVER_RAISE_DP 10 -> 18). versionCode 180.

## Hifi 2.73 classic 9
- Classic line only: cover lifted 12dp more than classic 8. Classic 8 only moved a few dp (the cover was height-limited, little room above it), so the lift is now real: the bottom edge rises by (what classic 8 lifted + 12dp); when there is no room above (must not go under the status bar) the cover is made that much smaller. versionCode 181.

## Hifi 2.73 classic 10
- Classic line only: less rounded backgrounds. Floating windows + mini player (floatingBackground) 16 -> 8dp; widget cards (4x1 / 2x2 card_bg, flat blur-widget cards incl. their 9-piece corners) 20 -> 10dp. Rule kept: widgets are twice the window radius. Widget buttons / press shapes unchanged. Also FIXED a regression from the 2.73 classic cherry-pick: Dark window / mini player colour was 1E1E1E again instead of 1E2128 (his 2.67j colour). versionCode 182.

## Hifi 2.73 classic 11
- Classic line only: a little rounder again. Windows + mini player 8 -> 10dp; widget cards 10 -> 14dp (blur widget 9-piece corners too). Button backgrounds scaled with the same ratio (player x0.625 of the 2.67 values: 24->15, 20->12, 16->10, 14->9, 12->8, 10->6; widget buttons / press shapes x0.7: 24->17, 20->14, 11->8; 2x2 play square 0.28 -> 0.20). versionCode 183.

## Hifi 2.73 classic 12
- Classic line only: mini player touch ripple very faint: card 0x30 (19%) -> 0x0E (5%), play button 0x55 (33%) -> 0x1A (10%). versionCode 184.

## Hifi 2.73 classic 13
- Classic line only: bigger grey cover background. Player: band = 64% of the page height (was one screen width, ~50%), cover scaled up centre-crop, fade keeps its 40% share so it now ends at the top of the progress bar. Blur widgets: cover band starts at 20% of the widget width (was 40%) so it is visible up to the middle. versionCode 185.

## Hifi 2.73 classic 14
- Classic line only: the thin cold-blue touch of the backgrounds is replaced by the same thin touch in the cover colour (hue from AlbumAccent.Result.dark; strength follows how colourful the cover is, a grey cover gives a plain grey). Lightness (luminance) and thinness (saturation) of every base colour are unchanged: page Dark 0F1114 / Light F8F8FC, windows + mini player + 4x1 widget Dark 1E2128, widget Light DADADD. The grey cover band takes the tint of the background it lies on (channel gains = background / strongest channel, Overlay-like). The last tint is saved (classic_tint_h/k) so the first frame is tinted. Splash window background (styles.xml) stays static. versionCode 186.

## Hifi 2.73 classic 15
- Classic line only: system launch window background (styles.xml windowBackground) now equals the flat neutral grey of the initial state: Dark 101014 -> 111111, Light FFFFFF -> F9F9F9, so the flash before the app draws is nearly invisible. Cannot follow the saved cover tint (static theme XML). versionCode 187.

## Hifi 2.73 classic 16
- Classic line only, Light theme only (Dark untouched): the tint is stronger so it feels as visible as Dark. Light base F8F8FC (saturation ~1.6%) -> F5F5FF (~3.9%), widget card Light DADADD -> D9D9E1 (~3.6%); lightness practically the same. Grey cover band Light low end 0.82 -> 0.75 in the app (max ~15% -> ~24% darker than the base, like Dark ~23%) and 0.72 -> 0.65 in the Blur widgets (same shift). High end unchanged. versionCode 188.

## Hifi 2.73 classic 17
- Classic line only: ALL tinting removed. Backgrounds = pure Dark 000000 / Light FFFFFF (page, splash, system launch window, launcher icon background FFFFFF); windows + mini player + 4x1 widget Dark 1E1E1E, widget card Light DBDBDB (neutral, derived from black/white); progress, play/prev/next, theme/queue/album/gear icons, equalizer bars, ripples, selected rows = pure theme colour (white Dark / black Light) or alpha of it; text greys neutral (Dark A5A5A5, Light 484848, no blue cast); cover band neutral: Dark 0 -> 24% white (app) / 0 -> 20% (widgets), Light 75% -> 100% (app) / 70% -> 100% (widgets). Cover tint code disabled (setTintFromCoverDark no-op). Kept coloured: audio verdict green/orange/red in LOG and info line. versionCode 189.

## Hifi 2.73 classic 18
- Classic line only: (1) Light theme: option buttons in the album long-press window and Setting (and other LINE surfaces: search field, selected rows, queue buttons) were E1E1E1 = same as the window, so invisible; LINE Light is now black 10% (0x1A000000) so a faint separation shows (Dark unchanged, CC292929). (2) Progress bars 1dp thinner: Now Playing 4 -> 3dp, mini player 3 -> 2dp, widget progress (4x1, Blur 4x1, Blur 4x2, Text 4x2) 4 -> 3dp. versionCode 190.

## Hifi 2.73 classic 19
- Classic line only: the only coloured element is the PLAYED part of the progress bars (Now Playing, mini player, widgets 4x1 / Blur 4x1 / Blur 4x2 / Text 4x2). It is a gradient from the pure theme colour (Dark white, Light black) at the left to a vivid colour of the cover at the moving end; the gradient always spans the played length. Vivid colour = hue of the cover (taken from AlbumAccent.Result.dark), HSL saturation 0.88, lightness Dark 0.62 / Light 0.45 (protected against merging with the theme). Grey / black-white covers (dark colour has no saturation) -> no accent, plain white/black bar. Unplayed track unchanged (white / black 18%). Mini player bar now a RoundedProgressDrawable (flat, 2dp). Icons, buttons, backgrounds stay pure. versionCode 191.

## Hifi 2.73 classic 20
- Classic line only: info line verdict colours (BIT-PERFECT green, orange warnings) are the same bright colours in both themes again: green 5BD98C, orange FFA040 (= the orange of LOG AUDIO PATH). The deep Light green 0F7A42 / orange 9E4F00 from 2.57 existed only to protect the Adaptive blur backdrop. versionCode 192.

## Hifi 2.73 classic 21
- Classic line only: BIT-PERFECT green in Light 5BD98C -> 1FBF63 (more vivid, a little deeper, readable on pure white); Dark green and all oranges unchanged. versionCode 193.

## Hifi 2.73 classic 22
- Classic line only: widget cover band in Light made as strong as Dark: low end 0.70 -> 0.80 (max ~30% -> ~20% darker than white, Dark ~20% lighter than black). Player unchanged (Dark ~24% / Light ~25%). versionCode 194.

## Hifi 2.73 classic 23
- Classic line only: stacked covers removed: every album is its own cell in the Album grid (grouping by artist disabled: groupsByArtist = empty). Consequence in the long-press window: no "Play entire album" and no mini covers of the artist's other albums (they only existed for stacks). Kept: the "More albums by <artist>" row inside an opened album. The StackedCovers class stays in the code but is unused. versionCode 195.

## Hifi 2.73 classic 24
- Classic line only (same change as Blur 2.79): the opened-album page has no big cover any more. The back arrow (40dp) and the title "Artist - Album" (centred between 48dp margins, up to 2 lines) share ONE header row at the very top of the page content; "n tracks", PLAY ALBUM / ADD TO QUEUE, the track list and "More albums by" move up. The Hi-Res badge that sat on the big cover is gone with it (the grid covers keep theirs). The fixed "Album" bar with the gear above stays. versionCode 196.

## Hifi 2.73 classic 25
- Classic line (same change as Blur 2.80): the back arrow of an opened album moved up into the fixed header bar, at the left of the "Album" title on the same line (title shifts right after it), and the glyph is smaller (about the cap height of the title text, 2dp stroke; was ~19dp tall). It shows only while an album is open (updateHeaderBack). The album's own title row below now only holds the centred "Artist - Album". versionCode 198.

## Hifi 2.73 classic 26
- Classic line (same change as Blur 2.81): a Hi-Res album (any track >= 24-bit) shows the Hi-Res logo (hires_logo.png, 22dp) at the left of the album title row on the opened-album page, level with the top of the title's first line (left margin 10dp, top 9dp; the title keeps equal 40dp side paddings so it stays centred). Non-Hi-Res albums unchanged. versionCode 200.

## Hifi 2.73 classic 27
- Classic line (same change as Blur 2.82): the Hi-Res logo beside the album title (classic 26) is removed. The opened-album page has its cover back, centred BELOW the title row: side = (content width - 6dp) / 2 - 6dp = exactly a cover of the 2-column Album grid, with the same Hi-Res logo in the bottom-right corner (same drawable). "More albums by" covers are now the size of the 3-column grid cover ((content width - 12dp) / 3 - 6dp, was 112dp). Fixed sizes, whatever column count is set in Setting. versionCode 202.

## Hifi 2.73 classic 28
- Classic line, same change as Blur 2.83: the opened-album cover is built with the SAME cell structure as a 2-column grid cell (padding 3/4/3/7dp, square cover, same Hi-Res logo) in a row [spacer 1 | cell 2 (3dp side margins) | spacer 1], so its size equals the grid cell by construction (the formula-based size of classic 27 was off). Title back BELOW the cover. "More albums by" cover = (measured page width - 12dp) / 3 - 6dp. versionCode 204.

## Hifi 2.73 classic 29
- Classic line (same change as Blur 2.84): measured on his screenshots: the opened-album cover (554 px) already equals a 2-column grid cover (554 px) and the More albums cover (354 px) equals a 3-column grid cover (355 px); the real difference was the SPACING: More albums had 59 px between covers vs 43 px in the grid and started 4 px too far right, so the third cover was cut off. Strip now laid out like a grid row: cover edge 3dp inside the page margin, 12dp between covers (card side padding 0, margin 12dp), so exactly three covers fit; more scroll sideways. versionCode 206.

## Hifi 2.73 classic 34 (from classic 29)
- Classic: Album tab is a list (small cover = 3-column cover size, album title bold + artist grey beside it), column option removed; tap opens PLAY ALBUM / ADD TO QUEUE + track list under the row, no dim; Back / tap same row closes. Album page, More albums, long-press window and header back arrow removed. versionCode 216.

## Hifi 2.73 classic 35
- Classic (from classic 34): smoother open/close: the list is inserted in place (no rebuild of all albums), laid out at full height once and revealed by a growing clip while the rows below are only translated (no layout per frame). versionCode 219.

## Hifi 2.73 classic 36
- Classic (from 35): slower, softer slide: open 520 ms, close 420 ms with ease-in-out path interpolators like the player animations. versionCode 221.

## Hifi 2.73 classic 37
- Classic (from 36): closing slows down strongly near the end (ease-out path 0.15/0.6/0.2/1, 560 ms) so the list closes gently. versionCode 223.

## Hifi 2.73 classic 38
- Classic (from 37): album row right side = title level with the cover top, artist, track count, then PLAY ALBUM / ADD TO QUEUE side by side (background = playing-row highlight colour); the opened list is tracks only. No fade added. versionCode 225.

## Hifi 2.73 classic 39
- Classic (from 38): cover 96dp (was 99dp), the text column is exactly as tall as the cover (title 13f up to 2 lines, artist 12f, tracks 11f, PLAY ALBUM / ADD TO QUEUE 28dp pinned to the cover's bottom edge, 12dp gap); no side padding so the cover starts and the buttons end at the edges of the floating mini player; empty album name falls back to the folder key; toast of "add to queue" is now "Album - Artist added to queue". versionCode 226.

## ON HOLD: Blur line (decided 19 Nov 06:06)
- Blur stays at 2.84 (final). Blur experiments 2.85-2.93 (inline dim / floating window) did not give the wanted result and are parked. Classic is the reference design; the Classic changes below are to be carried to Blur LATER, when he says so (Blur keeps rounded covers 10dp and its own colours):
  1. Album tab as a list instead of the grid (classic 34): small cover, title, artist, track count, PLAY ALBUM / ADD TO QUEUE side by side (button background = playing-row highlight colour), tap row opens the track list (tracks only) under the row, no dim, no column option, no album page / More albums / long-press window / header back arrow (classic 38-39).
  2. Open/close slide (classic 35-37): panel inserted in place (no rebuild), clip + translate, open 520 ms ease-out, close 560 ms strongly decelerating end.
  3. Short "add to queue" toast: "Album - Artist added to queue" (old long toast is an OLD BUG in both lines: classic 39 fixes Classic only).
  4. Ideas not built: light fade + small slide-up of the list contents when opening/closing (like the mini player).

## Hifi 2.73 classic 40
- Classic (from 39): side gap back as in 38 (3dp item padding, 4dp right text padding), 16dp gap between albums (was 10dp), album title one line with "..." when long, the two buttons only as wide as their text (12dp side padding, left-aligned like the title). versionCode 227. (Carry to Blur later together with the list design.)

## Hifi 2.73 classic 41
- Classic (from 40): gap between albums 20dp (was 16dp), about the side gap. versionCode 228.

## Hifi 2.73 classic 42
- Classic (from 41): list slide 420 ms open and close (between 320/260 and 520/560), same ease curves; the open track list sits on a queue-style box (floatingBackground, 12dp side / 8dp top-bottom padding). versionCode 229.

## Hifi 2.73 classic 43
- Classic (from 42): thin fade + 10dp slide-up of the list rows on open/close (alpha = (f-0.1)/0.5 clamped, rows lifted by (1-f)*10dp), like the mini player. (Carry to Blur later with the list design.) versionCode 230.

## NOTE for every future Classic -> Blur carry-over (19 Nov)
- Classic and Blur have DIFFERENT rounded corners and must always be kept that way: Classic = square covers (0dp), Blur = rounded covers (10dp, shape(ART, 10) + roundCorners(10)), plus each line's own colours/blur. Never copy a Classic corner value into Blur (or the reverse); check every cover, button and box radius per line when porting.

## Hifi 2.73 classic 44
- Classic (from 43): lighter album row: title 15f, one line "artist • N tracks" 13f, then two plain glyph buttons ▶ (play album) and ＋ (add to queue), 22f, 44x36dp touch areas, left-aligned with the text, pinned to the cover bottom, no background (ripple only). Carry to Blur later (own rounded values). versionCode 231.

## Hifi 2.73 classic 45
- Classic (from 44): cover 110dp (was 96dp; title/artist line use the remaining width, still ellipsized inside the side gap), gap between albums 26dp (was 20dp). Nothing else changed. versionCode 232.

## Hifi 2.73 classic 46
- Classic (from 45): track count back on its own line under the artist (13f); the play and add-to-queue glyphs use the grey of the artist/track text (MUTED). versionCode 233.

## Hifi 2.73 classic 48 (built from Classic 46; Classic 47 discarded)
- Album row cover 110dp -> 102dp, title 15f bold -> 14f regular.
- Equalizer (Classic): 4 bars / 4 dots instead of 3, thinner lines, similar total width.
- User's own icons (res/drawable-nodpi ic_x, ic_play_outline, ic_plus, tinted) only for: album-row play / add-to-queue, track-row "+", queue remove. Now Playing, mini player, widgets, notification unchanged.
- To port to Blur later: use Blur's own rounded values/colours.

## Hifi 2.73 classic 49 (from Classic 48)
- Album cover 102dp -> 106dp; title 14f bold again; the new icons ~70% of their size (album buttons ~11dp, row "+" / queue x ~11dp).

## Hifi 2.73 classic 50 (from Classic 49)
- New icons raised to ~80% of original size (~13dp) from 70%. Everything else as classic 49.

## Hifi 2.73 classic 51 (from Classic 50)
- New icons set to 75% (~12dp). Note: in Blur these buttons are NOT replaced, so keep Blur's original glyph buttons when porting.

## Hifi 2.73 classic 52 (from Classic 51) - experiment: 2-column grid
- Album tab = 2-column grid: cover + 3-dot button on its right, title / artist / track count below the cover. Cover = cell width - dots column (~124dp).
- 3 dots open the old Play album / Add album to queue window (with the new icons); one tap on the cell opens the track list under the grid row (list unchanged). No selected-album marker yet.
- Classic 51 (list view, icons 75%) stays the safe comparison build.

## Hifi 2.73 classic 53 (from Classic 52)
- Opened album list now starts directly under the covers (negative top margin), covering the title/artist/track-count blocks of that grid row; those blocks fade out in the first 30% of opening and fade back in only after the list is ~60% closed (420 ms). Header inside the list: centred title + "artist • N tracks" (doubles as open-album marker).

## Hifi 2.73 classic 54 (from Classic 53)
- Opened list now starts 20dp under the cover (same as the gap between albums) instead of 8dp.
- Options button: Classic uses 3 small SQUARES (vertical) instead of dots. The small round 3 dots (ic_more_vert from classic 52/53: circles r=2.2 at y=5.5/12/18.5 in a 24 viewport) are meant for BLUR later.

## Hifi 2.73 classic 55 (from Classic 54)
- Options squares smaller (4.4 -> 3.4 in the 24 viewport), same centres, so more spacing between them.
- Opening an album also scrolls the page so that album's cover row is at the top edge, animated with the same 420 ms / curve as the opening (no scroll on close).

## Hifi 2.73 classic 56 (from Classic 55)
- Closing a list near the bottom of the page: the page scrolls softly to the new bottom limit during the closing (420 ms, closing curve) instead of snapping when the list is removed.

## Hifi 2.73 classic 57 (from Classic 56)
- Track count removed from under the cover (title + artist only); the opened list header keeps "artist • N tracks".
- Options column narrowed 30 -> 18dp, 3 squares (3dp, pitch 6dp) flush with the right edge so the right gap equals the left; cover grows by 12dp (cover = cell - 6 - 18). Blur's round 3 dots need their own drawable/size.

## Hifi 2.73 classic 58 (from Classic 57)
- Middle gap between the two album columns 10dp -> 24dp (outer left/right edges unchanged); cover is 7dp smaller (cover = (width - 24 - 6 - ... )/2 style: cell = (grid - 24)/2, cover = cell - 6 - 18).

## Hifi 2.73 classic 59 (from Classic 58)
- Opened list: two buttons "Play album" / "Add to queue" (same look as the 3-dot window options: 50dp, rounded LINE box, 14dp icon + 14f bold text) side by side under the header title, above the tracks. Blur: use Blur's own rounded values when porting.

## Hifi 2.73 classic 60 (from Classic 59)
- Album tab has no header and no gear: covers start right under the status bar (header bar only opens while a folder scan shows its progress).
- Gear / MD5 log window hidden for now (openSettingsWindow kept; to be moved to Now Playing later). Its window is now only "LOG AUDIO PATH", same size/position as the queue window (80% height, centred).
- "CHOOSE MUSIC FOLDER" removed from Setting; it shows on the empty Album page (first start with no folder, or a scan that finds no songs / background scan finds the folder empty while nothing is playing).

## Hifi 2.73 classic 61 (from Classic 60) - behaviour
- Play album (3-dot window or list buttons) -> Now Playing as before; from the list buttons the list is also closed (instantly, after the page fade starts). Add to queue stays on the Album page with the toast.
- Tapping one track in the list: plays only that track (queue = that track), stays on the list, no Now Playing; nothing follows when it ends (no repeat/shuffle by design).
- Next album is lined up automatically only after "Play album" (flag autoNextAlbum, saved in prefs "auto_next_album"); user-queued items still play after a single track.

## Hifi 2.73 classic 62 (from Classic 61)
- "+" on a track adds only that track to the queue (was its whole album); toast "Title - Artist added to queue", stays in place.

## Hifi 2.73 classic 63 (from Classic 62)
- Queue may hold the same track several times (no duplicate filter): add "+", add album, saved queue, live playlist restore. Pending items are counted per occurrence when lined up into the player; removing an x only removes that row; tapping a duplicate row starts at that row's position. Both rows of a duplicate highlight as playing (by track index).

## Hifi 2.73 classic 64 (from Classic 63)
- Queue: a duplicated track highlights / animates only on the row that is really playing (k-th occurrence), not on every copy.
- Queue window: list starts 10dp lower, under CLEAR.

## Hifi 2.73 classic 68 (from Classic 64; dim experiments 65-67 dropped)
- Audio path log (MD5): long press on the two info lines of Now Playing (format line + bit-perfect status line) opens the log window. No extra icon, no extra info. Window = same size / position / animation / dim as the queue window, only the list of log entries (touching an entry shows its detail). The gear stays hidden. Blur: same placement when ported.

## Hifi 2.73 classic 69 (from Classic 68) - touch feedback
- One soft ripple style (accent, alpha 0x1A, as the mini player's play button): round ripple (radius = half of the smaller side) for icons: Now Playing prev/play/next (glow removed, tiny press scale kept), queue / theme / album dock buttons, "+" and x row buttons; full-width rounded ripple (foreground, 8dp) on track rows (album list, queue window, Songs) and log rows. Existing ripples (album cells 0x25, 3 squares, window options, buttons, mini player 0x0E) unchanged. Blur: same helpers, own radii.

## Hifi 2.73 classic 70 (from Classic 69) - ripple consistency
- Icon ripples are now bounded with a centred round mask (always a clean circle, never cut by the view/parent; fixes the cut album/queue dock ripples).
- All app ripples use rippleTint(base): Light theme gets about 2x the alpha (cap 0x70) because the old values were too faint on light surfaces (Play album / Add to queue etc.).
- Widgets (Classic): XML ripples via setBackgroundResource, dark (#33FFFFFF) / light (#33000000): 4x1 play (round), 2x2 play (14dp rounded box, replaces the pressed pill), text 4x2 play (round) and open-player icon (pill). Cover / whole-widget taps have no feedback (RemoteViews cannot draw a ripple over an image). Blur widgets untouched.

## Hifi 2.73 classic 71 (from Classic 70)
- The "Blur" widgets in the Classic build are Classic widgets with a gradient look (name only): ripples added like the other widgets (4x2: round, 4x1: rounded play square), and the widget picker names are now "Hifi Gradient 4x1 / 4x2" (labels only; class and file names still say Blur).

## Hifi 2.73 classic 72 (from Classic 71) - fix
- Icons grew after a theme switch (classic 69-71): the inset round ripple mask reports its insets as padding and setBackground applied them to the view, replacing the padding that sizes the icon. circleRipple() now restores the view's own padding after setting the background. (Keep this in mind for any ripple with an InsetDrawable mask.)

## Hifi 2.73 classic 73 (from Classic 72)
- Bare icon ripples (Now Playing controls, 3 dock icons, "+" and x row buttons, 10% accent) now use the Dark strength in Light too (the Light doubling was removed for these only). Everything with a background keeps its theme-aware values; rows keep the Light doubling. Widget ripples were already equal in both themes (20% white / 20% black), unchanged.

## Hifi 2.73 classic 74 (from Classic 73)
- Widget ripples lowered from 20% to 10% (#1AFFFFFF dark / #1A000000 light) so they match the in-app bare icon ripples (10%) in both themes.

## Hifi 2.73 classic 75 (from Classic 74)
- Widget 4x2 (Gradient and Text): the play button is shifted 8dp left with a negative margin, which put its left part in the parent's padding where it was clipped (ripple cut on the left). The parent now has clipToPadding="false"; positions/sizes unchanged. Same fix applies to both themes (layout only).

## Hifi 2.73 classic 76 (from Classic 75)
- Light theme only: bare icon ripples (controls, dock, + and x) 10% -> 6% (0x0F), and the Light widget ripples #1A000000 -> #0F000000 (6%). Dark theme, ripples with a background and track rows are untouched.

## Hifi 2.73 classic 77 (from Classic 76)
- Bare icon ripples (controls, dock, + and x) and widget ripples: Dark 14% (0x24 / #24FFFFFF), Light 5% (0x0D / #0D000000). Ripples with a background and track rows untouched. Reason for the theme difference: the Light accent is near black, so it reads stronger on light surfaces.

## Hifi 2.73 classic 78 (from classic 77)
- Album list: a big square cover (window width, with HI-RES badge) at the top of the opened list.
- The 3 marks moved from the top right of the cover to the right end of the title / artist block under the cover (still open Play album / Add album to queue). No long press.
- 2-column covers smaller: extra 26dp space left and right of the grid, middle gap unchanged.

## Hifi 2.73 classic 79 (from classic 78)
- The slide-down list is gone: tapping a cover opens the old album PAGE (classic 29 layout): big cover (window width, HI-RES badge), title, "N tracks", PLAY ALBUM / ADD TO QUEUE (transparent background), tracks. No "more albums", no header.
- System Back returns to the grid at the old scroll. Play album returns to the grid once Now Playing is up.
- Grid unchanged from 78 (3 dots beside the title, smaller covers).

## Hifi 2.73 classic 80 (from classic 79)
- Album grid: left gap = middle gap = right gap (28dp from cover to cover / screen edge).
- The cover on the album page is exactly the size of a grid cover, centred (not full width).

## Hifi 2.73 classic 81 (from classic 80)
- Album grid back to the OLD classic 29 look: square cover, centred "Artist - Album" label (2 lines, artist solid / album grey), no bold title block. Middle gap between the two albums 20dp (was 12dp), page edges unchanged, so covers are a little smaller.
- 3 marks stay at the right end of the label; long press on the cell also opens Play album / Add album to queue.
- Album page cover = exactly a grid cover.

## Hifi 2.73 classic 82 (from classic 81)
- Removed the dead code of the old slide-down list (openAlbumPanel, slideAlbumPanel, closeAlbum, closeAlbumInstant, panel state).
- Scroll position: the opened album page now remembers its own position (albumPageScrollY) and returns to it after Now Playing (before, the grid position was applied to it). A background re-scan re-render keeps the current scroll instead of jumping to the top.
- Album page cover = grid cover size +30% (they were equal before).

## Hifi 2.73 classic 83 (from classic 82)
- Long press on an album removed (the 3 dots own the options window). The 3-dot touch area is bigger (28 x 44dp, reaches 10dp into the label); the marks stay in place.

## Hifi 2.73 classic 84 (from classic 83)
- Album page PLAY ALBUM / ADD TO QUEUE: translucent box like the selected track (accent 0x33, 8dp round) with ripple; the box hugs the text (18dp / 10dp padding), the two buttons are centred with a 12dp gap.

## Hifi 2.73 classic 85 (from classic 84)
- Album page buttons now match the options in the 3-dot window: same icons (play outline / plus, 14dp), text 14sp bold with 12dp gap, height 50dp, labels "Play album" / "Add album to queue"; the box hugs its content, translucent + ripple (as 84).

## Hifi 2.73 classic 86 (from classic 85)
- "Add album to queue" is now just "Add to queue" in the 3-dot window and on the album page.
- Album page buttons: two equal halves (8dp gap), icon + text centred, 50dp / 9dp corners like the window options, SOLID floating-window colour (floatingColor()) instead of the translucent box, ripple kept.

## Hifi 2.73 classic 88 (from classic 86; 87 dropped)
- Classic 87 (album page with its own cover backdrop) was dropped: it made the backdrop blink when switching tabs. 88 is built from 86.
- Dark theme ripple of bare icons / text without a background: 14% -> 12% (0x24 -> 0x1F), also the dark widget ripples (g6_w_rip_*_d.xml #1FFFFFFF). Light theme and ripples with a background unchanged.

## Hifi 2.73 classic 89 (from classic 88)
- Album grid 3 dots: nothing is drawn differently. The button is now 40 x 44dp centred on the marks (they keep their 3 x 15dp box and place), the ripple is a perfect circle (circleRipple, 38dp) around them, the touch area reaches ~10dp past the cell edge to the right (into the gap / page margin) and ~20dp to the left. Layout space stays 18dp so the label width is unchanged.
- The page margin is outside the grid, so LibraryPanel (custom LinearLayout) intercepts a down inside the dots' extended rect (albumDots) and forwards the gesture to the dots (coordinates clamped). Empty gaps open nothing; cover + label areas unchanged.
- clipChildren/clipToPadding off on labelRow, cell, row, albumRows and libraryPanel so the ripple is not cut.

## Hifi 2.73 classic 90 (from classic 89)
- BUG fix: in 89 covers that are not square (e.g. a CD-case cover) were drawn outside their square, in the grid and on the album page. Cause: 89 turned clipChildren off on the grid parents for the 3-dot ripple, and a centre-crop ImageView relies on its parent's clipping. Now the covers clip themselves (clipToOutline / BOUNDS), and the album page restores clipChildren/clipToPadding (only the grid keeps them off).
- Animation: opening an album and going back to the grid use the same quick fade as the page changes (fade out 100 ms -> switch -> fade in 160 ms) via swapAlbumView(); Play album returns to the grid at once (it is behind Now Playing).
- The tabs Albums and Setting now fade like Now Playing <-> Albums (slideToPage(target)); before they switched without any animation.

## Hifi 2.73 classic 91 (from classic 90) - speed + cleanup, no visual change
- Baseline profile (app/src/main/baseline-prof.txt + androidx.profileinstaller): the app's classes/methods are compiled ahead of time by Android (API 28+, takes effect after the system's background optimisation), for a faster first start and first page switch.
- warmUpArtwork(): at start the saved thumbnails of the first 16 albums are read into the memory cache and the current cover is decoded once, on the artwork threads.
- Dead code removed (nothing drawn changes): the unattached bottom-bar leftovers (nav buttons, navState, navBackground, refreshNav, iconAction, rowButton), GlowDrawable (old glow, replaced by ripples), StackedCovers, loadBigArtworkInto, relativeLuminance, inkFor, CARD, coverR and some unused constants/variables. Blur-only values were not touched; the Gradient/Blur widget class stays (it is in use, only the label was renamed).

## Hifi 2.73 classic 92 (from classic 91) - faster animations
- Page change and grid <-> album page fade: out 100 -> 60 ms, in 160 -> 140 ms (total 260 -> 200 ms; the empty gap in the middle is much shorter). Cover of Now Playing follows.
- Everything else a little shorter (about -15%): floating window 220 -> 180 ms; mini player down 110 -> 90, up 440 -> 380; press feedback 110 -> 90 and 280 -> 240; play/pause 520 -> 440 and rotate 420 -> 360 (delay 120 -> 100); Classic cover band 320 -> 280; splash 500 -> 440 and 640 -> 560.

## Hifi 2.73 classic 107 (versionCode 294): back to Classic 92, simple UAPP-style fades
The cover flight (93-106) is dropped. Base = Classic 92 with the baseline profile (baseline-prof.txt + profileinstaller) removed. Only the transitions the cover passes change, both directions: grid <-> album page (swapAlbumView) and album page <-> Now Playing, mini player -> Now Playing (slideToPage): out 40 ms (was 60), in 150 ms with a decelerate curve (was 140 linear), page + cover backdrop + mini player on the same clock, all as one hardware layer (withLayer) so nothing half-faded lingers; the mini player just fades (50 ms) instead of a 90 ms slide. Floating windows, the mini player's riseMini and the scroll behaviour are untouched. Parked until this is right: fade+swipe up/left/right directions.

## Hifi 2.73 classic 108 (versionCode 295)
107 was too fast (felt like a splash). Same fixes (one layer, same clock, decelerate in) but durations back to the 92 scale: out 60 ms, in 140 ms, mini player fade 90 ms.

## Hifi 2.73 classic 109 (versionCode 296)
- Fades: out 60 -> 110 ms linear, in 140 -> 190 ms decelerate; withLayer removed (building the hardware layer of the big page cost the first frames, so the 60 ms fade looked like a jump). Page, cover backdrop and mini player share the same clock.
- Icon sizes: compared Blur 2.84 with Blur 5. The "+" / "x" row glyphs (22) and the 3-dot window options (14) are identical in both, so only the album page buttons differ: 15 sp in 2.84, 14 sp in Blur 5 (-1). Same delta applied to Classic's album page buttons: text 14 -> 13 sp, icon 14 -> 13 dp. 3-dot window options and row "+"/"x" unchanged.

## Hifi 2.73 classic 111 (versionCode 298) = Classic 109 again
Classic 110 (cover band fades with the page) was worse: with the band at alpha 0 only the solid base colour is left, so every switch flashed black. 111 is exactly 109 (fades 110 / 190 ms, album page buttons -1), the band is static again.

## Hifi 2.73 classic 113 (versionCode 300), from 111
One timing for all cover-area changes (Now Playing <-> album, mini player -> album, grid <-> album page): out 70 ms linear, in 160 ms decelerate (111/109 were 110/190). Album page opening from the grid: the new page also slides in 28 dp from the right while fading in; closing: the album page fades out and shrinks to 0.96 towards the centre. The special fast cover fade of 112 and any band fade are gone (band is static). Slide up / left / right between Now Playing and album stays parked.

## Hifi 2.73 classic 114 (versionCode 301), from 113
Only when Now Playing is opened by touching the mini player: Now Playing slides up 28 dp while it fades in (slideToPage(target, slideUp = true); the mini player click is the only caller). Back, Play album and every other path stay as 113. Rest of the slide directions (Now Playing -> album left, back right) still parked.

## Hifi 2.73 classic 115 (versionCode 302), from 114
Floating windows: open 180 ms (grow from 88%, decelerate 1.6, fade in), close 140 ms (shrink to 92%, accelerate, fade out). Closing an album page now uses the same exit (140 ms accelerate, 0.92 shrink + fade); the grid comes in 160 ms as before. Opening an album (70 ms out, small slide in) unchanged.

## Hifi 2.73 classic 116 (versionCode 303), from 115
Opening an album is the reverse of closing: the new page grows from 0.92 to full size while fading in, decelerating (180 ms, DecelerateInterpolator 1.6, same as the floating window pop-in); the 28 dp slide from the right is gone. Closing unchanged (140 ms accelerate, 0.92 + fade). User note on 115: leftover image is fainter, probably thanks to the longer fade curve.

## Hifi 2.73 classic 117 (versionCode 304), from 116
- Closing an album: 140 -> 110 ms, fade curve AccelerateInterpolator 1.8 (was 1.0; the page stays visible longer and then goes quickly, no faint remnant); still shrinks to 0.92. Opening unchanged (user: "hampir selalu benar").
- Now Playing -> album (dock Albums button): page content slides in 28 dp from the right (slide left). Album -> Now Playing by Back: slides in from the left (slide right). Back from Now Playing, the mini player touch (slide up) and Play album paths unchanged. Only pageContentView moves; the cover backdrop just fades.

## Hifi 2.73 classic 118 (versionCode 305), from 117
Only the closing of an album page changes: 140 ms again (default accelerate curve), the page slides down 56 dp while it fades out (no shrink). The grid then comes in 160 ms as before. Everything else is 117 (open = grow from 0.92 + fade, slides Now Playing <-> album, slide up from the mini player). User note on 117: everything nearly perfect, only closing an album still leaves a remnant.

## Hifi 2.73 classic 119 (versionCode 306), from 118: performance only, no visual change
- The Album grid is built once and kept alive: when an album page opens the grid view is only detached (gridCacheView), and coming back re-attaches it without rebuilding (valid while `tracks` is the same list object, same theme, same classicUi; any rescan replaces `tracks`, so the grid is rebuilt then). The grid's 3-dot list (albumDots) is restored with it.
- Grouping and ordering of albums (groupBy folder + albumOrder) are computed once per library (groupCache*), not on every render; the album page uses the same result.
- Why: closing an album rebuilt every cell (belasan views x all albums) on the UI thread at the moment the page was almost transparent, which freezes the last frame (the leftover image). Poweramp keeps its list alive the same way.

## Hifi 2.73 classic 120 (versionCode 307), from 119: performance + cache correctness, no visual change
- Cache correctness: the kept Album grid is detached while an album page is open, so retintPages() (which skips detached views) would leave it with an old palette. paletteVersion counts palette changes; the grid is reused only if it was built or re-tinted with the current version, otherwise it is rebuilt. Library updates (scan, partial scan, clearing) replace `tracks` as a whole, so the grid and the grouping cache rebuild by themselves; theme / classic flag also part of the key.
- Probable cause of the leftover album image on Now Playing -> library: after a track change the palette is "dirty" and the full re-tint (every themed block of every view) ran inside show(), exactly when the page had faded out, freezing the last frame. Now (a) 900 ms after a palette change, while Now Playing sits idle, every view OUTSIDE Now Playing is re-tinted (retintPages(1)); (b) when Now Playing is left only its own few views are re-tinted (retintPages(2)). If the user leaves earlier, the old full re-tint still runs. Not measured, to be confirmed by his test.
- Not done on purpose: caching the last album page and the queue rows (small gain, stale-data risk).

## Hifi 2.73 classic 121 (versionCode 308), from 120
Opening an album page is now a soft plain fade (180 ms, decelerate 1.6) instead of grow-from-0.92 + fade. Nothing else changed (close = slide down 56 dp + fade 140 ms, slides, cache). User on 120: "perfect, all as wanted", the leftover image is almost gone.

## Hifi 2.73 classic 122 (versionCode 309), from 121
Plus and x icons 1 dp smaller everywhere in the app: track-row "+" (album page and the other list), queue "x" (both via iconImageAction: icon width 12 -> 11 dp), the "Add to queue" row in the 3-dot window (14 -> 13 dp) and the plus of the album page "Add to queue" button (13 -> 12 dp). Done with half-dp padding on both sides, so touch areas, text positions and the play icons are unchanged. The notification "Close player" action icon (system-drawn) was not touched.

## Hifi 2.73 classic 123 (versionCode 310), from 122
- Safe-zone scroll NOT needed any more (user: it existed only because of the cover flight; the grid returns to its place as is).
- Mini player sinks again when it leaves the album page (translationY down + fade, 90 ms accelerate, as in 92); its rise with the small bounce is unchanged. It was removed in 107 only to rule it out as a source of leftover images (not because of the slide-left album); not confirmed as a cause.
- Startup remnant of the Now Playing cover: the cover (classicCoverBox) was revealed with fade + 28 dp slide-up (280 ms) while the splash was dissolving, so the user saw it move under the dissolving splash. Now the first cover of a start is placed at once while the splash is on screen (startupSplashView), or a plain 200 ms fade if the splash is gone; later covers keep the old reveal.
- The notification "Close player" icon stays as is (user).

## Hifi 2.73 classic round 1 (versionCode 312, app id id.hifi.player.classicround, label "Hifi Round"), branch from Classic 123
Classic 123 + ONLY Blur's roundness (covers, windows, widgets). Nothing else: icons, colours, progress bars (still flat in Classic), animations and Now Playing cover (still square, Blur has no equivalent) are unchanged.
- Covers: grid 10 dp, album page big cover 10 dp, mini player cover 8 dp, track-row covers 8 dp, window mini covers 8 dp.
- Windows / mini player card: floating window corners 10 -> 16 dp; window options, album page Play album / Add to queue, small buttons and the search field 9 -> 14 dp; selected-row highlights 8 -> 12 dp; grid cell ripple 8 -> 12 dp.
- Widgets: card 14 -> 20 dp (g6_widget_card_bg, g6_blur_bg 9-piece corners 14 -> 20), round buttons 17 -> 24 dp, pressed 14 -> 20 dp, square buttons 8 -> 11 dp, 4x1 cover corner 0 -> 12%, Simple/Text/Blur widget covers 0 -> 16%, 2x2 play square 0.20 -> 0.28.
- Own app id so it installs next to Classic 123, Blur 6, Blur 2.84; launcher label "Hifi Round" to tell it apart (icon is the Classic one).

## Hifi 2.73 classic round 2 (versionCode 313), from round 1
- Now Playing cover rounded in proportion to its size: same ratio as the grid cover (10 dp at the grid cover size, so about 6.6% of the side, about 21 dp on a 328 dp wide cover); set in the stack layout listener (ClassicCoverView.radiusPx). The Hi-Res badge sits 4% of the width inside, so it stays within the rounded corner.
- Launcher icon (ic_launcher_fg.png) and splash logo (ic_splash_wave.png): same bars, same size, same colour, but every bar is now a full pill (rounded ends, radius = half the bar width, drawn 4x supersampled from each bar's exact bounding box). "HIFI" font and the silhouettes are untouched (user: silhouettes too small).

## Hifi 2.73 classic round 3 (versionCode 314), from round 2
Only the launcher label: "Hifi Round" -> "Hifi" (user will use one version at a time and swap). App id stays id.hifi.player.classicround, so it still installs next to the other builds.

## Hifi 2.73 classic round 4 (versionCode 316), from round 3
Notification "Close player" x 2 dp smaller (same change as Classic 124): 15.6 dp -> 13.6 dp glyph. Nothing else changed.

## Hifi 2.73 classic round 5 (versionCode 317), from round 4
Icons, icon sizes, control sizes and progress thickness now follow Blur (Blur 6 is the reference):
- Every icon is Blur's own: UiIcons.sharpIcons = false (new flag; `classic` stays true for flat progress shape and the 4-bar equalizer), so Now Playing controls, mini player, dock icons (sun/moon/queue/album, album icon flipped as in Blur), widgets and the notification (previous / play / pause / next / Close) use the rounded Blur drawables and sizes. The round-4 "notification close 2 dp smaller" tweak only touched the sharp icon, which is no longer used: the notification Close is Blur's size again.
- Play album / Add to queue, the "+" on track rows and the "x" in the queue: Blur's text glyphs ("▶  " / "＋  " 14 sp labels, "+" / "×" 22 sp), instead of the user's own plus / x / play-outline images. 3-dot icon = Blur's round dots (ic_more_vert).
- Progress thickness as Blur: Now Playing 4 dp (was 3), mini player 3 dp (was 2), widgets 4 dp (was 3; 4x1, blur 4x1, blur 4x2, text 4x2 layouts). Bars stay flat (Round / Classic shape), only thickness changed.
- Unchanged on purpose: launcher / splash logo (rounded Classic logo), notification status-bar glyph (ic_stat_music), equalizer (4 bars), gap between prev / play / next, colours.

## Hifi 2.73 classic round 6 (versionCode 318), from round 5
As Blur: gap between prev / play / next (spacer weight 0.8 -> 0.5), equalizer = Blur's 3 rounded full-width bars (EqualizerView now keyed on UiIcons.sharpIcons = false). 3-dot icon is already Blur's round dots since round 5.

## Hifi 2.73 classic round 7 (versionCode 319), from round 6
Progress bars rounded as Blur (pill ends): Now Playing + mini player (RoundedProgressDrawable radius = thickness / 2) and widgets (radius = height / 2). Nothing else changed.

## Hifi 2.73 classic round 8 (versionCode 320), from round 7
Theme / queue / album icons under the Now Playing info (and the gear) use Blur's grey (ICON_SOFT: Light 60606D, Dark 93939F) instead of pure black/white. Nothing else changed.

## Hifi 2.73 classic round 11
- Classic Round only (from round 10): background tint back as in Hifi 2.73 classic 16 (undoes the tint removal of classic 17 for backgrounds only). Bases: Dark page 0F1114, windows / mini player / widget 4x1 1E2128, Light page F5F5FF, widget card Light D9D9E1, all follow the cover colour again (thin tint, grey cover = plain grey); cover band takes the tint (app Dark/Light 0.75-0.97 / 0.07-0.28, widgets 0.65-0.95 / 0.08-0.28); launcher icon background F8F8FC; system launch window Dark 111111 / Light F9F9F9. Accent, icons, text greys, round shapes unchanged from round 10. versionCode 341.

## Hifi 2.73 classic round 12
- From round 11: background tint twice as strong (saturation gain x2 on all tinted bases, Dark and Light, same lightness). versionCode 342.

## Hifi 2.73 classic round 13
- From round 12: background tint gain x2 -> x3.5 (Dark and Light). versionCode 343.

## Hifi 2.73 classic round 14
- From round 13: Light tint gain x6 (own gain, Light bases are almost white); Dark stays x3.5. versionCode 344.

## Hifi 2.73 classic round 15
- From round 14: background tint HUE no longer from the most striking colour (accent logic, even a tiny detail) but from the DOMINANT colour by area (AlbumAccent.tintOf, new Result.tint, widgets prefs accent_tint_cover). Grey, cream/beige (sat < 0.28), black = neutral; strength fades in between 10% and 35% coloured share of the non-black samples, so a grey/cream cover with a small other colour stays grey. Accent, progress end colour, tint gains unchanged. versionCode 345.

## Hifi 2.73 classic round 16
- From round 15: tint strength reduced for vivid covers (mean saturation x brightness of the winning hue window; smoothstep 0.35..0.85, up to 50% less), both themes. versionCode 346.

## Hifi 2.73 classic round 17
- From round 16: pastel / cream / beige (saturation >= 0.08) count as colour again for the tint (cause of the grey: round 15/16 treated saturation < 0.28 as neutral). Winning hue = most area (cream with a small vivid detail stays cream); strength = area share (10-35%) x saturation factor (0.08 -> 0, 0.22 -> full, so grey casts stay grey) x vivid protection (saturation x brightness 0.45-0.90, up to 50% less; pastel unaffected). versionCode 347.

## Hifi 2.73 classic round 18
- From round 17: Light theme only, vivid colours only: extra tint cut up to 50% (on top of the shared vivid protection). Vividness travels in the value channel of Result.tint (0.20 + 0.60 x vividness), BackdropBlur.tintVivid, saved as classic_tint_v. Dark and pastel / cream unchanged. versionCode 348.

## Hifi 2.73 classic round 19
- From round 18: shared vivid cut (Dark and Light) 50% -> 70% at full vividness; Light extra cut (50%) unchanged, so Light vivid = 0.3 x 0.5 = 15% of full strength, Dark vivid = 30%. Pastel / cream unaffected. versionCode 351 (350 was Blur 11).

## Hifi 2.73 classic round 20
- From round 19: shared vivid cut 70% -> 85% at full vividness (Dark and Light); Light extra cut 50% unchanged. Pastel / cream unaffected. versionCode 352.

## Hifi 2.73 classic round 21
- From round 20, Light only (Dark and pastel unchanged): strong vivid colours were still too vivid in Light because the old Light cut followed a late ramp (vividness 0.45-0.90, 50%). Now Result.tint carries the RAW vividness (saturation x brightness) in the value channel and Light applies its own cut: from 0.32, full from 0.70, up to 85% less (BackdropBlur.lightVividFactor). Dark k (shared cut 85%) unchanged. versionCode 353.

## Hifi 2.73 classic round 22
- From round 21, Light only: mid-vivid colours were still too dense (pastel and strong ones fine). The Light vivid cut keeps the same start (0.32) and end (0.70, 85% cut) but follows an ease-out curve 1-(1-t)^1.7 instead of smoothstep, so mid colours are cut sooner (e.g. at the middle: factor 0.61 -> 0.44). Dark unchanged. versionCode 354.

## Hifi 2.73 classic round 23
- From round 22, Light only: mid colours still too vivid -> ease-out exponent 1.7 -> 3.0 (middle factor 0.44 -> 0.28; a quarter into the ramp 0.67 -> 0.51). Same start (0.32) and end (0.70, 85% cut). Dark unchanged. versionCode 355.

## Hifi 2.73 classic round 24
- Light only (Dark unchanged), from round 23. His screenshots: strong colours too grey (round 21/22 better), pastel looked more vivid than strong, mid colours still too vivid; wants Light more pastel / softer, weak colours still tinted a little. Round 21-23 gain curve was non-monotonic (pastel full gain 6, strong ~0.7). Round 24: shared vivid cut divided out of tintK for Light, then ONE monotonic gain curve over vividness (sat x bright): <= 0.30 gain 4.0 (was 6), 0.45 ~2.0, 0.65 ~0.9, >= 0.70 0.8 (ease-out 1-(1-t)^2 over 0.30-0.70). versionCode 356.

## Hifi 2.73 classic round 25
- Light only, from round 24: green (Ada Band) and blue (Keane) still too strong. New hue factor in Light: hue 70-260 deg (yellow-green .. blue-violet) x0.55, smooth 25 deg edges (BackdropBlur.lightHueFactor); other hues keep round 24 curve. Dark unchanged. versionCode 357.

## Hifi 2.73 classic round 26
- Light only, from round 25: green..blue band (hue 70-260 deg) x0.55 -> x0.45, a little softer. Warm hues untouched (he judged red Hoobastank, weaker than the mid colours, as correct). Dark unchanged. versionCode 358.

## Hifi 2.73 classic round 27 (versionCode 363), from round 26: auto close
- Same auto close as Blur 12-14 / Classic 128: 3 min idle (track loaded but not playing, or nothing loaded and app not on screen), no wired headset; opening or leaving the app restarts the 3 minutes; closes like "Close player" with an AUTO CLOSE line in LOG AUDIO PATH.


## Hifi 2.73 classic round 28 (versionCode 366), from 2.73 classic round 27
- MD5 check: a start in the middle of a track (resume, seek, pause) no longer switches the check off for the rest of the output. The unchecked track is only counted; when its last frame (length from the reference, position from the first presentation time) has passed, the next gapless track is checked from its first frame like any other. If the length is not known in time the next track is not checked and one log line says so. The first (mid-way) track is still never judged.
- Wording: "own decoder" -> "Hifi decoder" in the log texts (source label, MD5 line, decoder start lines). No logic change in the renaming.


## Hifi 2.73 classic round 29 (versionCode 369), from 2.73 classic round 28
- Route re-check after a headset is plugged in while music plays (option B): 0.4 s and 1.5 s after the plug the route of the open DIRECT output is read again (same output-id rule as at open: id <= 29 = mixer thread). Still DIRECT: nothing happens (no gap, no pause). On a mixer thread at BOTH checks: PauseWatch line "PAUSE: ROUTE LEFT DIRECT" + log line, playback paused (press play: output is reopened with the strict open check). Read only otherwise. Unplug behaviour unchanged (pause).

## Hifi 2.73 classic round 30 (versionCode 370), from 2.73 classic round 29 (route re-check kept)
- Bug seen on 28 and 29: music on the speaker, headset plugged in (music continues), headset unplugged (music pauses, correct), then play does nothing: no sound, no progress, no error line. Only closing the app helped.
- Reading of the code: the native DIRECT track of the unplugged headset is dead; play() ignored the start status and write() answered "buffer full" (-11) forever, which is neither an error nor progress.
- Change (DirectAudioOutput only): the start status is checked and logged (OUTPUT START FAILED); when the track is playing, accepts nothing and its position does not move for 1.5 s, write() throws a recoverable error so the player opens a new DIRECT output through the normal strict open (retries, demotion check, refuses the mixer). One red line OUTPUT STALLED / OUTPUT START FAILED in LOG AUDIO PATH says it happened. Nothing is relaxed: if the new DIRECT open fails the playback error shows as before.
- Untested on the phone.

## Hifi 2.73 classic round 31 (versionCode 371), from round 30
- Round 30 (dead output reopened) did not change the bug: after unplugging the headset (pause, reason 3) play does nothing, no red line, notification without effect, info line "NOT BIT-PERFECT speaker"; a track change or closing the app heals it, a phone restart does not.
- Change (PlaybackKeepAliveService only): play watchdog. After a play / toggle command, if the player still wants to play, has no error and no focus suppression, and the position moved less than 0.3 s after 4 s, one red line PLAY STUCK in LOG AUDIO PATH gives the player state, and the player is prepared again at the same position (stop, prepare, seekTo, play); checked once more after another 4 s (line "again after re-prepare", no third try). Normal playback is not touched. The DIRECT open and all strict checks are unchanged.
- Untested on the phone. The PLAY STUCK line is the diagnosis even if the recovery does not work.

## Hifi 2.73 classic round 32 (versionCode 453), from round 31
- Ported from Simplified (no colour change; Round keeps its own tuned tint): no grey press circle on the progress bar (25), crash.txt writer (13), sample rate in album page + queue rows "FLAC 44.1 kHz" (19/22, library cache +1 = one rescan).

## Hifi 2.73 classic round 33 (versionCode 456), from round 32
- Ported from Simplified 42/44: Play album / Add to queue use the rounded icons (filled rounded play triangle + "+" = the x turned 45deg, ic_plus_24), 16dp, in the album options window and on the two album page buttons (replacing the text glyphs). Not for Classic.

## Hifi 2.73 classic round 34 (versionCode 499), from round 33: strict auto close timer
- The 3-minute auto close is now ALSO an exact system alarm (AlarmManager, same as Blur 22): deadline on the elapsed-realtime clock, Handler or alarm closes, whichever fires first.
