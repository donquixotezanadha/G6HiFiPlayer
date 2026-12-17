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

## Hifi 3.0 blur 1 (NEW Blur line: Classic 92 base + Blur look; Blur 2.84 is the look reference)
- Plan (his decisions): everything functional / structural = Classic 92. Kept from Blur: logo + splash + launcher icon; roundness (player, floating windows, widgets, covers); Now Playing fully Blur (big fading blurred cover, progress thickness, colours, icons); accent colouring everywhere; Blur's own icons incl. play / plus; ROUND 3 dots. No "More albums". Auto scan as Classic 92.
- Order: 1 identity -> 2 round + background -> 3 Now Playing -> 4 accent -> 5 icons + round dots.
- Build 1 (this): new app id id.hifi.player.blur (installs next to Blur 2.84 and Classic), versionName "3.0 blur 1", versionCode 300. Blur launcher icon (ic_launcher_fg, ic_launcher_background), Blur splash (ic_splash_wave + the Blur splash code, without the HIFI word box of Classic), Blur launch-window background (styles.xml 101014), widget labels back to "Hifi Blur 4x1 / 4x2". Everything else is still Classic 92.

## Hifi 3.0 blur 2 (versionCode 301)
Blur silhouette (ic_stat_music / _wide), Blur roundness: covers 10 (mini/row 8), buttons/search 14, row highlights 12, floating windows 16, widget buttons 24/11, widget card 20, blur card corners 20, 4x1 cover corner 0.12, round 4x1 progress. Structure stays Classic 92. Background (blurred cover) moves to build 3 with Now Playing.

## Hifi 3.0 blur 3 (versionCode 302): Blur Now Playing + backdrop + palette
classicUi=false (Blur paths): blurred cover backdrop + veil (BackdropBlur.kt = Blur's file + the Classic members the widgets/windows still use), big fading cover on Now Playing (no extra cover box), title left with Hi-Res logo, progress 4dp round without gradient, META_RAISE 16, transport gaps 0.5, Blur palette (accent from cover, CARD/ART/LINE/WHITE/ICON_SOFT/MUTED, surfaces F8F8FC/000000, floating windows = Blur colour 16dp). Classic touch function kept (long press info lines -> MD5 log). Icons stay Classic until build 5. Widgets untouched (build 4).

## Hifi 3.0 blur 4 (versionCode 303): accent colouring in the widgets
App palette already came with build 3. Widgets now use the Blur look again: blurred cover background with veil, accent of the cover on controls / progress / play square, card colour from the cover (Light grey), Blur text colours (171720 / 484855 / A4A4B2), rounded covers on Simple 4x1 / Text 4x2 / Blur 4x2 (0.16), placeholder colours, play square radius 0.28. No gradient on the widget progress. Classic ripples and clips kept. Icons stay Classic until build 5.

## Hifi 3.0 blur 5 (versionCode 304): Blur icons, round 3 dots, progress thickness
UiIcons.classic = false: Blur's rounded icons for transport, play/pause (app, widgets, notification), gear/sun/moon/queue/album, 3-bar equalizer. "+" / "x" in the lists and the Play album / Add to queue buttons use Blur's text glyphs (+, x, play triangle, plus sign) instead of Classic's own icon images. 3 dots are round. Progress thickness back to the Blur values: mini player 3dp, widgets 4dp (player was 4dp since build 3). Animations stay as Classic 92 (no cover flight in Blur).

## Hifi 3.0 blur 6 (versionCode 311), from blur 5: Classic 92 -> 123 animation + performance ported
Applied as the diff Classic 92 -> Classic 123 of MainActivity.kt (3-way); the three conflicts were all icon / text-glyph code and Blur's own versions were kept. Included:
- Baseline profile removed (baseline-prof.txt + profileinstaller dependency).
- One page-fade timing (out 70 ms, in 160 ms decelerate), Now Playing -> album slides in from the right (28 dp), album -> Now Playing by Back from the left, mini player touch = Now Playing slides up 28 dp, mini player sinks again (90 ms + fade) and rises as before (small bounce).
- Grid <-> album page: opening = soft fade 180 ms, closing = slide down 56 dp + fade 140 ms.
- Performance: Album grid kept alive while an album page is open (rebuilt only when the library, theme or palette changes), album grouping cached, heavy re-tint moved out of the page switch.
- NOT ported on purpose: plus / x 1 dp smaller (Blur keeps its text glyphs and its sizes), album page button sizes (Blur's own), Classic-only startup cover reveal (classicUi only).

## Hifi 3.0 blur 10
- From blur 9: colour PICKING only, same method as Classic Round 17, Blur values unchanged. AlbumAccent.from: dominant hue window by AREA (not the most striking), pastel / cream / beige (sat >= 0.08) count, needs >= 10% of the non-black samples else colourless; all later formulas unchanged. BackdropBlur.veilColor: hue + saturation from the dominant hue window of the blurred cover (was the chroma-weighted mean RGB of the whole cover, which mixed colours); strength meanChroma->t, veil alpha, tint S/V unchanged; also needs >= 10% area. No vivid reduction and no gains (those are Classic-only). versionCode 349.

## Hifi 3.0 blur 11
- From blur 10: veil strength for pastel / cream covers with a big black area (A7X Life Is But a Dream: cream paper + black ink looked grey in Blur, correct in Classic). Cause: meanChroma was averaged over ALL samples, black counted as 0 chroma. Now a second strength from the not-dark samples (v >= 0.30, needs 15% of the cover; thresholds 0.06 -> 0.30, slightly more tolerant) and t = max(old, new): covers without big dark areas keep their old strength. Classic untouched. versionCode 350.

## Hifi 3.0 blur 12 (versionCode 359), from blur 11: auto close
- PlaybackKeepAliveService: when a track is loaded but NOT playing (paused / ended) and NO wired headset is plugged in, a 3-minute timer starts; at the end the player closes exactly like "Close player" (stopSessionAndPlayer(stopForGood), app task removed) and one orange line "AUTO CLOSE" is written to LOG AUDIO PATH. Playing again, or plugging in the headset, cancels the timer; unplugging the headset while paused starts it. Nothing loaded yet (only browsing) never closes. Timer is armed once per idle period (not restarted by repeated player callbacks). No change to the audio path.

## Hifi 3.0 blur 13 (versionCode 360), from blur 12: auto close when opened and forgotten
- Same 3-minute rule also when NOTHING is loaded (no player / no track): idle only while the app is not on screen (MainActivity onStart/onStop -> PlaybackKeepAliveService.setUiVisible). Browsing the library with the app open never closes. Still not with a wired headset plugged in. A track loaded but paused keeps the Blur 12 rule (closes after 3 min regardless of screen).

## Hifi 3.0 blur 14 (versionCode 361), from blur 13: timer reset on open
- Opening the app (onStart) or leaving it (onStop) cancels and restarts the 3-minute auto close timer (setUiVisible -> cancelIdleClose + evaluateIdleClose). Found in his test: 1 min before the end he opened the app from recents and it still closed (Blur 12/13 kept the running timer).


## Hifi 3.0 blur 15 (versionCode 365), from 3.0 blur 14
- MD5 check: a start in the middle of a track (resume, seek, pause) no longer switches the check off for the rest of the output. The unchecked track is only counted; when its last frame (length from the reference, position from the first presentation time) has passed, the next gapless track is checked from its first frame like any other. If the length is not known in time the next track is not checked and one log line says so. The first (mid-way) track is still never judged.
- Wording: "own decoder" -> "Hifi decoder" in the log texts (source label, MD5 line, decoder start lines). No logic change in the renaming.

## Hifi 3.0 blur 17 (versionCode 373), from 3.0 blur 15
- Same three audio-path changes as Classic Round 29 + 30 + 31 / Classic 131 (diff round 28 -> round 31 applied to Blur 15, no visual change): headset-plug route re-check (pause on PAUSE: ROUTE LEFT DIRECT, never silently on the mixer), dead DIRECT output detected and reopened through the strict open, play watchdog (PLAY STUCK line + player prepared again after 4 s without progress).
- Round 31 passed his test; root cause of the stuck state after unplug is still unknown.

## Hifi 3.0 simplified 1 (versionCode 374), from 3.0 blur 17 - NEW line "Simplified"
- App id id.hifi.player.simplified (installs next to Blur / Classic / Round). Step 1 of a slow simplification.
- Adaptive veil: Light/Dark is chosen by the cover (mean brightness of the blurred cover: >= 0.58 Light, <= 0.42 Dark, in between keeps the current mode; no cover = unchanged). Done through the existing setLightTheme (UI rebuilt, player untouched, widgets re-rendered). Not applied for provisional thumbnails.
- Theme function removed: the theme icon stays visible (sun/moon shows the current mode) but is no longer clickable. Setting-page theme buttons were already unattached.

## Hifi 3.0 simplified 2 (versionCode 375), from simplified 1
- Reading: one limit 0.50 (no dead band); mean brightness of the blurred cover ignores near-black samples (<0.12) unless under 15% is not black.
- Smoothness: switch delayed 260 ms and re-read after the delay; old screen kept as a picture on top and faded out in 260 ms while the new theme is built underneath (crossfadeTheme). Option 3 (colour tween without rebuild) not done.

## Hifi 3.0 simplified 3 (versionCode 376), from simplified 2
- Bug fixed: the theme switch rebuilt the UI and buildUi always ends on Now Playing, so a flip while on the album page threw him to Now Playing. setLightTheme now returns to the page he was on (show(keepPage)); selectedAlbum is kept, so an opened album stays open. Only Play album leaves the album page.
- Smoother: the crossfade starts after the first drawn frame of the new UI (+60 ms), 340 ms.

## Hifi 3.0 simplified 4 (versionCode 377), from simplified 3
- Pure veil like Android 9 + blur: veil no longer depends on the cover (no tint, no cover-dependent strength). Light = white 90% (0xE6), Dark = black 82% (0xD1). Shared by player and widgets (veilColor). Old code kept behind BackdropBlur.SIMPLE_VEIL.

## Hifi 3.0 simplified 5 (versionCode 378), from simplified 4
- His meaning (corrected): NOT a pure white/black veil (simplified 4 = misunderstanding). He wants the early G6HiFiPlayer idea (Build 1.41/1.42: page colour = dominant cover colour, ink white/near-black by contrast, no theme button) in the way of the Android 9 media notification (dominant = most populous colour of the artwork, ink by contrast, fading to that colour). It was not adopted then because of the theme handling.
- Now: veil = the dominant colour of the cover by area (BackdropBlur.dominantColor, 512 colour boxes), 84% strong, blur shows through; black/white/grey count as colours. Light/Dark (ink) = WCAG contrast of that colour (prefersDarkInk), same switch with crossfade, kept page. Windows/cards/accent unchanged for now. Old tint code behind SIMPLE_VEIL flag.

## Hifi 3.0 simplified 6 (versionCode 379), from simplified 5
- He said 5 is "perfect, almost right in all conditions"; only wants the blurred cover more visible. Veil strength 84% -> 75% (0xD6 -> 0xC0), nothing else changed. Tune further with "kurang / lebihkan".

## Hifi 3.0 simplified 7 (versionCode 380), from simplified 6
- Red cover (Hoobastank "Greatest Hits", screenshot): black ink on red looked wrong, he wants red under the Dark rule (white ink). prefersDarkInk now: black ink only when the relative luminance of the dominant colour is >= 0.30 (was the WCAG tie ~0.18). Everything else unchanged (veil 75% from simplified 6).

## Hifi 3.0 simplified 8 (versionCode 381), from simplified 7
- BackdropBlur.SATURATION 1.3 -> 1.0: the blurred cover (app backdrop, widgets) and the dominant colour of the veil are taken without the extra colour strength Blur had. Nothing else changed. Accent colours (AlbumAccent) untouched.

## Hifi 3.0 simplified 9 (versionCode 382), from simplified 8
- Problem (his screenshots, red Hoobastank and rosy Simple Plan): secondary text and icons were fixed bluish greys (MUTED A4A4B2 / ICON_SOFT 93939F in Dark), unreadable on a coloured veil.
- MUTED / ICON_SOFT are now computed: main ink (white, or 171720 in Light) mixed into the veil colour (= dominant cover colour) at 75% (text) / 65% (icons), raised in 5% steps until WCAG contrast vs the veil colour >= 4.5 (text) / 3.0 (icons). Verdict green / orange (info line) moved toward white (Dark) / black (Light) until contrast 4.5 (capped, red veil + orange can not reach it).
- applyPlayerPalette now also re-applies when these colours change (appliedInkSig), because it used to skip when only the theme was the same.
- Not changed: progress track (white / black 18%), orange rows of LOG AUDIO PATH, main text, veil, Light/Dark rule.

## Hifi 3.0 simplified 10 (versionCode 383), from simplified 9
- "+" (track lists) and "x" (queue) buttons have no background: ACTION_GREY (fixed 8E8E98) is now = ICON_SOFT (same readable icon colour). retintPages also refreshes the playing marks so these colours follow the cover.
- One rule for floating windows, album page buttons and the mini player: floatingColor = veil colour (dominant cover colour) with FLOAT_ACCENT = 14% of the accent colour mixed in, opaque (soft step from the page). Replaces: Dark = darkened cover colour, Light = pastel / grey mix. Tune FLOAT_ACCENT (higher = more contrast).
- CARD / ART / LINE (other surfaces) untouched.

## Hifi 3.0 simplified 11 (versionCode 384), from simplified 10
- Widgets now follow the app colour rules: veil colour = dominant colour of the saved cover (syncVeil, cached by file time); secondary text (artist, album, times) and the placeholder icon use BackdropBlur.readableInk (75% / 65%, contrast 4.5 / 3.0); card and play-button box colour = veil + 14% accent (softWindow, same as the app's floatingColor). Rule functions shared in BackdropBlur (readableInk, softWindow). WIDGET_RENDER_VERSION 255 -> 256 forces a full redraw.
- Not changed in widgets: main title/icon ink, unplayed progress line (white / black 18%), accent of play icons. Remove and re-add widgets after install if the launcher keeps the old look.

## Hifi 3.0 simplified 12 (versionCode 385), from simplified 11
- Now Playing dock order is now: title block (+ Hi-Res logo) - time labels / progress bar - INFO lines (format line + route verdict) - transport controls - spacer - icon row. The controls and the icon row stay exactly where they were (an empty Space as tall as the old info block, measured at build, replaces the info lines under the controls); the title block, the Hi-Res logo and the progress bar rise by the height of the info lines, the gap title block -> time labels is 14dp (was 26dp).
- Long press on the info lines (MD5 log) unchanged. Icon row (theme icon display, queue, album) still there; his plan for later: remove the icon row and merge the Now Playing area below the info into the queue (not started).

## Hifi 3.0 simplified 13 (versionCode 386), from simplified 12
- Build 12 crashed at start on his phone (restart no help); cause not found by reading (only change = Now Playing dock order + measure of the info lines). 13 = 12 layout with the measuring wrapped in try/catch (fallback 46dp) AND a crash writer: any uncaught exception is saved to Android/data/id.hifi.player.simplified/files/crash.txt (file manager). If 13 still crashes, ask him for that file.

## Hifi 3.0 simplified 14 (versionCode 387), from simplified 13 (13 = "aman", the crash of 12 was gone; cause = probably the unguarded measure)
- Swipe left/right between Now Playing and Album: he said NOT yet ("jangan beri swipe dulu"), not built.
- Theme icon and queue icon removed from Now Playing (theme icon refresh code is null-safe). Only the album icon stays, now at the right end of the queue header, right of "Clear".
- Queue section under the controls (same height as the old info spacer + icon row, so nothing above moves): header "Queue" left, Clear + album icon right; the rows are the same queueRows as the old queue window (same look as the song list); top = plain cut under the header, bottom = EdgeCutLayout fade (40dp, like the Album tab). openQueueWindow() is unused now (left in code).
- Info lines 5dp lower (topMargin 13) = the same gap under the progress bar as title block -> progress.

## Hifi 3.0 simplified 15 (versionCode 388), from simplified 14
- Queue fade like the Album tab: the Album tab fade ends fully at the MIDDLE of the navigation bar (Hifi 1.81: configureFade(full = mini host + 24dp, gone = bottomInset / 2)). The queue section now extends to the bottom of the screen (dock paddings 10dp + navigation bar height) with an equal negative bottom margin (nothing above moves); fade starts 24dp above the old bottom edge and is gone at the middle of the navigation bar; queueRows bottom padding = 12dp + extension so the last row scrolls clear of the fade. updateQueueExtent() runs at creation and on every window-insets change.
- Limitation: touches in the extension (below the dock bounds) do not reach the list; that zone is only the faded part.

## Hifi 3.0 simplified 16 (versionCode 389), from simplified 15
- His wish: progress a little lower; info lines "up above the status-bar boundary, as high as the Album tab boundary" (my reading: the info lines move to the very top of Now Playing, right under the header bar = the top edge where the Album list is cut; colour left as is, he said ignore); the gap title block -> progress is the reference for raising controls and queue.
- Dock now: title block - G - times/progress - G - controls - G - queue, G = 20dp (progress 6dp lower than before). Title block stays where it was in 15 (queue section height = 2 x measured info block + 24dp), so the controls rise about 36dp and the queue is taller. The queue still extends under the dock to the middle of the navigation bar (updateQueueExtent).
- Bug "one chosen track not in the queue": cause not found by reading (queue = [track] is set in playTrackAt). Added: short queues scroll to the top, and a log line QUEUE_RENDER rows=.. host=WxH (long press on the info lines opens the log) so the next report shows what happens.

## Hifi 3.0 simplified 17 (versionCode 390), from simplified 16
- Bug "one chosen track missing from the queue after a theme change": a theme change rebuilds the whole UI (new empty queue list) and nothing refilled it. buildUi now calls renderQueueRows() right after the panels are made.
- Album grid vertical gap (label bottom -> next cover): label bottom padding 2dp + cell bottom 7dp + row margin 8dp + next cell top 4dp = 21dp (already >= 20dp, unchanged).
- Progress: the time counters moved UNDER the bar (G=20dp above the bar, 4dp bar -> counters); controls/queue stay about where they were.

## Hifi 3.0 simplified 18 (versionCode 391), from simplified 17 (17: single-track bug fixed, he confirmed)
- Gaps counters -> controls and controls -> queue are now 16dp each (title -> progress stays 20dp). Queue section +7dp taller so the title block does not move.
- Queue: the playing track scrolls to the top of the list on every track change (smooth, not on pause/play).

## Hifi 3.0 simplified 19 (versionCode 392), from simplified 18
- Track now caches the source sample rate (FLAC/WAV/ALAC sniff); the Album page list and the queue rows show "FLAC 44kHz" (format, space, rate; no separator) before year/artist. LIBRARY_CACHE_VERSION 147 -> 148: the library is scanned once again so the rate is filled.
- Queue header: the "Queue" text is gone, Clear sits at the left where it was, album icon stays right; gap under Clear +6dp (4 -> 10).

## Hifi 3.0 simplified 20 (versionCode 393), from simplified 19
- Counters 11sp -> 10sp (same as the info). The two info lines at the top are gone: ONE line sits between the two counters (centred, marquee if too long): "● BIT-PERFECT" (green) or "● NOT BIT-PERFECT" (orange) • source rate (-> output rate if it differs) • Headset / Speaker. The detailed reasons stay in the audio path log.
- The audio path log opens with a single touch on a three-dots button (design of the Album tab) at the top right, at the same place as the Hi-Res logo and UNDER it (hidden while the logo shows). The old long press on the info lines is removed.

## Hifi 3.0 simplified 21 (versionCode 394), from simplified 20
- Fix of the start crash of 20 (crash.txt: NullPointerException in TextView.setText from refreshAudioInfo): the old second info line (audioStatusInline) is not attached to any layout any more, so it has no layout params and setText on it crashed. It is not written any more. Nothing else changed.

## Hifi 3.0 simplified 22 (versionCode 395), from simplified 21 (21 = start crash fixed, he confirmed)
- Log dots: the glyph sits exactly in the top right corner of the Hi-Res logo (no gap); still under the logo layer, single tap.
- Sample rate in the album list and queue rows now has the same detail as the info line: "FLAC 44.1 kHz" (was 44kHz).
- The info line between the counters ends with "..." when too long (no scrolling).
- Gaps: counters -> controls 14dp, controls -> queue 14dp; controls and title stay, progress 2dp lower (title -> progress 22dp), queue 2dp taller.

## Hifi 3.0 simplified 23 (versionCode 396), from simplified 22
- Log dots: touch area + ripple are centred on the icon again (40 x 44dp box, dots centred, as in the Album tab). The box is placed so the dots' top right corner = the Hi-Res logo's top right corner; it reaches out over the side gap and above (parents do not clip). Part of the box above the dock is outside the touch area of the page (not important).

## Hifi 3.0 simplified 24 (versionCode 397), from simplified 23
- Progress bar touch zone: a FrameLayout around the bar reaches 22dp up (gap above) and 18dp down (counters / info row); a touch anywhere in it drives the SeekBar (location mapped to the bar's centre line, parent intercept disabled) so the bar follows the finger. The bar is drawn exactly where it was (negative margins cancel the zone padding).
- Widgets with counters (4x2 text + 4x2 blur): the progress line is on top, the counters under it (3dp gap), nothing else changed. WIDGET_RENDER_VERSION 257.

## Hifi 3.0 simplified 25 (versionCode 398), from simplified 24
- Grey circle at the left end of the progress bar on every touch of an empty spot: the Now Playing panel is clickable, so its pressed state was passed down to the non-clickable progress bar (ripple background). Fixed twice: the panel no longer dispatches pressed to its children (dispatchSetPressed) and the SeekBar has no background / foreground.

## Hifi 3.0 simplified 26 (versionCode 399), from simplified 25
- Gaps counters -> controls and controls -> queue 14 -> 12dp. The progress (and the title) stay; controls and queue rise 4dp in total (queue section +4dp taller, bottom anchored). He keeps: bottom fade (same as the Album tab), row spacing, the album line above the progress (balances the 3 dots / Hi-Res logo).

## Hifi 3.0 simplified 27 (versionCode 400), from simplified 26
- FULL QUEUE page: a swipe up on the Clear / album row of Now Playing (QueueDragRow, intercepts a vertical drag, taps still reach the buttons) opens it. An overlay in the content stage (above the page, below the mini player) with header "Queue" (left) + Clear (right) and its own list (same rows as the small queue, both are filled by renderQueueRows) from the top down to the Album tab's bottom fade (full strength mini-player height + 24dp above the bottom, gone at the middle of the navigation bar).
- The animation is one value p (0 = Now Playing, 1 = queue) that follows the finger (220dp travel): Now Playing and its cover fade out (alpha 1-p), the queue page fades in (alpha p) and rises 48dp; release: a fling or p > 0.4 finishes, else it goes back (300ms decelerate). Closing: swipe down on the "Queue" header row, or Back. Leaving the player page resets it. The playing track is scrolled to the top of the full list when it opens. A theme change rebuilds the UI and closes it.

## Hifi 3.0 simplified 28 (versionCode 401), from simplified 27
- He wanted the queue page to SLIDE up with the finger (the view grows upward), not fade: the page now moves with translationY = (1-p) x (distance from the top of the stage to the Clear row), so at p = 0 its header sits on the Clear / album row and at p = 1 it is at the top; closing slides it back down. Only a very short alpha ramp (first ~17%) avoids a pop. The Now Playing + cover fade (1-p) stays as it was ("sudah sesuai").

## Hifi 3.0 simplified 29 (versionCode 402), from simplified 28
- Queue page slide is now 1:1 with the finger: the drag distance = the travel distance (queueOffsetPx = from the Clear row up to the top of the page), before it was a fixed 220dp mapped to a longer travel.
- The queue page is a SOLID sheet (no alpha at all): it holds a copy of the app backdrop (DarkBackdropDrawable, kept still while the sheet moves) so it covers Now Playing and the fading cover behind it instead of stacking on them. The bottom fade of the list stays (as the Album tab).

## Hifi 3.0 simplified 30 (versionCode 403), from simplified 29 (finger 1:1 = good)
- Visual bug while sliding: the page header was "Queue ... Clear" while the row on Now Playing is "Clear ... album icon", so the buttons jumped. The top of the queue page is now exactly that row (Clear at the left, album icon at the right, no "Queue" text; the album icon opens the Album tab as before).
- The scroll end of the full list: bottom padding = navigation bar height + 12dp (was mini player height + 24dp): the last row stops just above the navigation bar. The bottom fade is unchanged.

## Hifi 3.0 simplified 31 (versionCode 404), from simplified 30
- Visual cut while sliding, cause (my reading): the queue page opened with its list scrolled to the playing track and with its bottom fade moving down together with the page, while the small queue on Now Playing may be scrolled elsewhere and has its own fixed fade; so at the start the rows and the fade did not match. Also a GONE view cannot be scrolled before it shows (scrollTo clamps to 0).
- Now: the page is INVISIBLE (not GONE) at p = 0, so it stays laid out. Opening copies the scroll position of the small queue into the page (same rows at the same place); closing copies the page's scroll position back to the small queue. No more scroll-to-playing on opening.
- The page's bottom fade is held still on the screen (EdgeCutLayout.fadeShift = the page's translationY): at p = 0 it is the fade of the small queue (full strength 34dp + navbar height above the bottom, gone at the middle of the navbar), growing into the Album tab's fade at p = 1.
- The small queue on Now Playing keeps scrolling the playing track to the top on a track change (as he asked before).

## Hifi 3.0 simplified 32 (versionCode 405), from simplified 31 (31 = smoother position)
- The cut of the cover / Now Playing behind the queue page was a hard edge. The still backdrop of the page (SheetBackdropView) now erases everything above the page's top edge and fades its own top edge in over 40dp (DST_OUT gradient, edge position = page translation - backdrop margin), so while the page is pulled up its top softens together with the fading Now Playing + cover. The header row and the list rows are drawn on top at full strength.

## Hifi 3.0 simplified 33 (versionCode 406), from simplified 32 (32 = "perfect")
- Bottom limit of the full queue: bottom padding = 22dp + navbar height (= the end of the small queue on Now Playing, updateQueueExtent) and the page keeps the small queue's fade (it no longer grows into the Album fade), so the last rows read clearly.
- Top of the full queue: the page now lives in the stage (over the empty header bar) and starts 20dp above the content area (placeQueueOverlay, kept in sync by a layout listener); the slide distance accounts for it.
- Clear button background inconsistent: the two Clear buttons were re-coloured at different moments (Now Playing views only when Now Playing is left, the page's one 0.9 s after a cover change) and so could show different colours. Both are now kept in clearButtons and re-coloured together with the other Now Playing colours (applyPlayerPalette): shape(LINE, 14) with ripple.

## Hifi 3.0 simplified 34 (versionCode 407), from simplified 33 (33 = perfect)
- After the full queue page is closed, the small queue glides the playing track to the top again (queueScrollKey reset + scrollQueueToPlaying 60ms after the page is gone).
- That scroll (on a track change AND after closing the page) is now smoother: own ValueAnimator on scrollY, ease-out PathInterpolator(0.22, 0.61, 0.36, 1), duration 360ms + 0.22 x distance (max 760ms); a touch on the list stops it at once. (Before: ScrollView.smoothScrollTo.)

## Hifi 3.0 simplified 35 (versionCode 408), from simplified 34 (34 = perfect)
- The whole Now Playing column (title, Hi-Res logo, 3 dots, progress, counters/info, controls, queue) is 4dp lower: STACK_BOTTOM_PAD_DP 4 -> 0 (the column is bottom anchored). The cover is not touched; the queue loses 4dp of its bottom end, which is under the fade.

## Hifi 3.0 simplified 36 (versionCode 409), from simplified 35
- Clear button background different between the two lists (screenshots: bluish on the page, brownish on Now Playing): cause found: the restyle I added in 33 sat behind the "already applied" gate of applyPlayerPalette (surface + ink signature), which does not see cover-colour changes (LINE follows albumDark), so it was skipped; it only looked right after a queue change. Now restyleClearButtons() runs before the gate, on every accent change and on every queue render.
- Full queue page: at the very top of its list a pull down (the list cannot go further) takes the whole page down with the finger (1:1, same as the header swipe), release: fling or p < 0.6 closes, else back up. The list's own overscroll glow is off. The scroll's own touch is cancelled when the page takes over.

## Hifi 3.0 simplified 37 (versionCode 410), from simplified 36
- Pulling the full queue down was not as sensitive as pulling it up. Cause: the decision on release needed the page to be dragged below 40% (list pull: 60%) of its height, i.e. a long way, or a very fast fling (900 px/s). Now closing is decided by shouldCloseQueue: a fling down > 350 px/s, OR a drag > 56dp, OR a quick flick > 16dp in under 400 ms. Used for the pull at the top of the list and for the swipe down on the header row. The pull at the top of the list starts after 6dp (was the system touch slop). Opening keeps its rule (p > 0.4 or fling > 900 px/s).

## Hifi 3.0 simplified 38 (versionCode 411), from simplified 37 (37 = perfect, "now it is a queue window")
- The mini player of the Album tab pulls the queue window up too. The drag logic is now one class (QueueGesture) used by two hosts: QueueDragRow (Clear/album row of Now Playing, origin 0) and MiniDragHost (the mini player host, origin 1).
- From the mini player (origin 1): the page rises from below the screen with the finger (travel = the whole page height, 1:1; released with the easy rule: fling > 350 px/s, 56dp or a quick 16dp flick). The mini player is pulled up with the page's top edge (translationY = -progress x travel) and fades away (alpha 1 - 1.4p); the Album list fades out (alpha 1 - p, as Now Playing does). Pulling the page down (header, list top or Back) brings the mini player back from above and the list back. The page opens with the playing track at its top; the album icon of the page just closes it. Leaving the Album tab while the page is open resets it.
- From Now Playing (origin 0) nothing changed.

## Hifi 3.0 simplified 39 (versionCode 412), from simplified 38 (38: pull = fine)
- Queue page pulled up from the Album tab touched the status bar (its header 13dp from the top, Now Playing: 54dp). Cause: the page's top was measured from the content area; on the Album tab the header bar is only the status bar high (updateHeaderHeight), on Now Playing it is 42dp more, so the page came out 42dp higher (and longer). Now the top is always headerInset + 42dp - 20dp = exactly the Now Playing position, from both starting points; the bottom limit is the same too (same padding), so the page looks identical either way.

## Hifi 3.0 simplified 40 (versionCode 413), from simplified 39 (39 = perfect)
- Protection: a downward scroll of the full queue list that starts with the list NOT at its top only scrolls it up to the top and stops there (a fling too). The page closes (1:1 with the finger) only when the pull begins with the list already at its very top, i.e. with the next touch. If the list moved during a touch, reaching the top in that same touch never closes the page.

## CHECKPOINT: Hifi 3.0 simplified 40 (versionCode 413) = STABLE (confirmed by the user, 1 Dec 2026)
Return point before the next changes: branch hifi-v3-simplified-40, artifact Hifi-3.0-simplified-40-apk. Includes the full queue window (from Now Playing and from the Album mini player), single info line, log dots, widgets with counters under the progress.

## Hifi 3.0 simplified 41 (versionCode 414)
- Hi-Res logo and the 3 dots lowered 6dp so their top meets the top of the title letters (was ~6dp higher).

## Hifi 3.0 simplified 42 (versionCode 415)
- Album options window ("Play album", "Add to queue"): text glyphs replaced by icons: filled rounded play triangle (as the play button) and a "+" made from the x icon turned 45 degrees (same stroke, new ic_plus_24).

## Hifi 3.0 simplified 43 (versionCode 416)
- Icons in "Play album" / "Add to queue" 22 -> 16dp (old glyph size); the same icons also on the two buttons at the top of an opened album (flatAction).

## Hifi 3.0 simplified 44 (versionCode 417)
- (43 had only the version bump: its code edit failed.) Icons in the options window 22 -> 16dp; the same play / plus icons (16dp) on the two buttons at the top of an opened album page (flatAction).

## Hifi 3.0 simplified 45 (versionCode 418)
- Title group (title..progress..counters) stays; controls 2dp lower (gap counters->controls 14dp), queue 4dp lower (gap controls->queue 14dp, queue 4dp shorter at the top; bottom stays).

## Hifi 3.0 simplified 46 (versionCode 419)
- Controls and queue another 2dp lower each (counters->controls 16dp, controls->queue stays 14dp); queue 2dp shorter, bottom stays; title group stays.

## Hifi 3.0 simplified 47 (versionCode 420)
- Controls and queue another 2dp lower each (counters->controls 18dp, controls->queue stays 14dp); queue 2dp shorter, bottom stays; title group stays.

## Hifi 3.0 simplified 48 (versionCode 421) - EXPERIMENT
- The Album tab mini player card is replaced by a second queue section identical to Now Playing (same header row Clear + album icon, same rows, same height, same bottom fade). Album list ends above it with an 18dp soft fade. Swipe up on its header pulls the full queue (origin 1, same geometry as Now Playing). The album icon on the Album tab goes to Now Playing (icon design unchanged for now). Rows play in place (no page jump). Both small queues keep the playing track at the top. Page change = plain fade (no bounce). Go back to simplified 47 / 40 if it does not work.

## Hifi 3.0 simplified 49 (versionCode 422) - EXPERIMENT
- ONE queue section for the whole app (no copy): it lives above both pages in the content stage, so page effects (fade, slide-up of Now Playing) never touch it. Now Playing keeps an empty placeholder of the same size, so title group / controls do not move. One header row (Clear + album icon: Now Playing -> Albums, Albums -> Now Playing), one list, one gesture (origin from the current page). The album list is CUT (no fade) right above the queue.

## Hifi 3.0 simplified 50 (versionCode 423)
- Gap above Clear (cut -> Clear, was ~2dp) = gap under it (Clear -> first row, ~12dp): the queue content (header + list) sits 10dp lower inside the section; the cut above stays; list 10dp shorter at the top, bottom unchanged. Controls come down by the same 10dp (counters->controls 28dp, controls->Clear stays as before); title group stays.

## Hifi 3.0 simplified 51 (versionCode 424)
- Controls 8dp higher than in 50 (centred between the info line and the Clear row; counters->controls 20dp); queue content and cut unchanged. Bottom fade of the queue (small and full) now gone exactly at the bottom edge of the screen (was the middle of the navigation bar).

## Hifi 3.0 simplified 52 (versionCode 425)
- Queue header = ONLY a pill handle (40x4dp, centred, row still 34dp so the list stays put); swipe up/down on the row as before. Clear is gone from the small queue and appears (fades in) only on the full queue page, at the left of its header. The album icon left the queue: on Now Playing it sits at the right end of the controls row; on the Albums tab a small floating button above the queue goes back to Now Playing.

## Hifi 3.0 simplified 53 (versionCode 426)
- Queue handle row 34 -> 11dp (a third). The freed 23dp: the cut above the queue (bottom limit of the album list) moves 23dp down, the queue list itself stays where it is. Controls 12dp lower. Full queue: Clear is now a child of the page (left, level with the handle), still only visible when the page is full.

## Hifi 3.0 simplified 54 (versionCode 427)
- Queue handle touch zone 11 -> 20dp (pill 4dp + 8dp above and below), full width of the list; the visible row, the pill and everything around keep their places (the zone overlaps the empty gaps).

## Hifi 3.0 simplified 55 (versionCode 428) - EXPERIMENT
- The queue shows only the NEXT songs (the playing track is not in it: no double visual); row 1 = next song; the list returns to its top on a new playing track. Albums tab: a mini player (68dp, art + title + artist + play/pause + progress, NO card background) sits right above the queue: slide up on it opens the full queue, a tap brings Now Playing back; it comes up from below with a fade on arrival, the queue itself never moves. The floating back button is gone. The album list ends above the mini player. Now Playing is visually shorter than the Albums tab (no mini there) - to think about later.

## Hifi 3.0 simplified 56 (versionCode 429)
- The queue list is complete and natural again (all tracks, real numbers, playing row with its animation). Only the small queue (front) changed: it starts at the NEXT song (the playing row is just above, out of view); with a single track or at the end of the list the list simply shows what is there. The full page still shows the playing track: while it rises its list slides down by that row. The mini player on the Albums tab from 55 stays.

## Hifi 3.0 simplified 57 (versionCode 430)
- Full queue page: the list sits up to 10dp lower (grows with the page: 0 at the small queue, 10dp when full), so the Clear button is no longer tight against the first row.

## Hifi 3.0 simplified 58 (versionCode 431)
- The universal queue piece is ONLY the list now. Handlers belong to the pages: Now Playing keeps the pill (inside the page, same place, same 20dp touch zone); the Albums tab has NO pill: the mini player sits directly on top of the list and is the handler (slide up = full queue, tap = Now Playing). The list stays where it was on both pages; the Albums tab gains the 31dp the pill row took.

## Hifi 3.0 simplified 59 (versionCode 432)
- Queue area 4dp smaller (list top and pill 4dp lower, bottom stays): Now Playing title group and controls move down 4dp with it; the Albums tab mini player and cut follow the list top automatically (nothing else adjusted).

## Hifi 3.0 simplified 60 (versionCode 433)
- Queue area another 4dp smaller (8dp in total since 58): Now Playing title group, controls and pill 4dp lower again.

## Hifi 3.0 simplified 61 (versionCode 434)
- Queue area another 4dp smaller (12dp in total since 58): Now Playing title group, controls and pill 4dp lower again.

## Hifi 3.0 simplified 62 (versionCode 435)
- Queue handler: the pill is removed (its row and 20dp touch zone stay); the album icon now sits in its place (touch = Albums tab, swipe = pull the queue); the album icon beside the controls is gone. Full queue page: same icon in the same place (touch closes the page and goes to Albums); Clear moved to the right.

## Hifi 3.0 simplified 63 (versionCode 436)
- Queue handler row: album icon replaced by text. "List queue" at the left (transparent, no touch, also on the full page); "More album" at the right (transparent, rounded ripple, goes to Albums; only on the small queue of Now Playing, gone on the Albums tab and the full page where Clear is).

## Hifi 3.0 simplified 64 (versionCode 437)
- "List queue" hidden on the front queue (kept on the full page). "More album" gets a right chevron at its right end; the right edge stays the reference, the text shifts left.

## Hifi 3.0 simplified 65 (versionCode 438)
- More album centred. One page motion only: to Albums slides left (page + mini player come from the right), back to Now Playing (Back or touching the mini player) slides right. No more slide-up / rise.

## Hifi 3.0 simplified 66 (versionCode 439)
- Now Playing handler row: the 20dp touch zone now grows only upward (bottom edge = the list top), so the More album ripple is no longer cut. Full page header unchanged.

## Hifi 3.0 simplified 67 (versionCode 440)
- Now Playing handler zone (20dp): its bottom edge is measured on screen and set exactly on the top edge of the real list, so More album is never under the list (66 guessed wrong and made it worse).

## Hifi 3.0 simplified 68 (versionCode 441)
- Back to the visual position of 65 (text unchanged). Handler zone gets 12dp of invisible touch area ABOVE it; the More album ripple area stops exactly at the top of the real list (measured) so it is not cut, the extra goes upward.

## Hifi 3.0 simplified 69 (versionCode 442)
- Real cause of the cut More album found: the Now Playing queue placeholder clipped its children to its padding box (clipToPadding). Now off. More album ripple is a plain symmetric 20dp pill centred on the text; the front handler zone keeps 12dp of invisible touch area above. The measured-position logic of 67/68 is removed.

## Hifi 3.0 simplified 70 (versionCode 443)
- Queue area 4dp smaller (QUEUE_SHRINK_DP 12 -> 16): everything above it (title group, controls) moves down 4dp with it.

## Hifi 3.0 simplified 71 (versionCode 444)
- More album touch/ripple pill 20 -> 25dp (2.5dp more above and below, text unchanged); width padding 10/6 -> 14/10dp. Handler zone +3dp at the bottom so the pill is touchable everywhere (layout unchanged).

## Hifi 3.0 simplified 72 (versionCode 445)
- Controls 4dp higher (CONTROL_UP_DP): gap info->controls 4dp smaller, controls->More album 4dp bigger. Title group, More album and the list do not move.

## Hifi 3.0 simplified 73 (versionCode 446)
- Swipe-up hint: small chevron-up at the LEFT of the Now Playing handler row; loops (1.5s): floats up ~8dp while fading in then out. Based on checkpoint 72.

## Hifi 3.0 simplified 74 (versionCode 447)
- Swipe-up hint arrow: cycle 1.5s -> 3s (2x slower) and moved to the CENTRE of the handler row; More album moved to the right (chevron on the content edge).

## Hifi 3.0 simplified 75 (versionCode 448)
- Handler row text "More album" renamed to "Albums".

## Hifi 3.0 simplified 76 (versionCode 449)
- The Albums text button is removed. Page swipes instead: swipe LEFT on Now Playing -> Albums tab (page slides left), swipe RIGHT on the Albums tab -> Now Playing (slides right). Ignored when the touch starts on the progress bar, while the full queue is open or inside an opened album. The centred swipe-up hint arrow stays.

## Hifi 3.0 simplified 77 (versionCode 457), from CHECKPOINT 76
- Handler row: "List queue" text centred under the swipe-up arrow (arrow now 14dp, moved up, shorter travel); the text sits where the arrow was. Mini player: the card is back as an OUTLINE only (rounded 16dp square, 1.2dp line, no fill, inset 8dp/3dp).

## Hifi 3.0 simplified 78 (versionCode 458), from 77
- Mini player outline twice as thick (2.4dp), outline inset 16dp from the screen edges (old card margin), content INSIDE it with the old padding (26/22dp, art 52dp).
- The handler row (arrow + "List queue") is now part of the universal queue: one view above the list on BOTH pages (fades with the queue sheet). Its distance to the list is measured on Now Playing (same place as before). On the Albums tab the mini player and the album list end above it (the mini player rises by the handler row).

## Hifi 3.0 simplified 79 (versionCode 459), from 78
- Queue group (list + handler row + arrow) 10dp lower: QUEUE_SHRINK_DP 16 -> 26 (queue area 10dp smaller, bottom stays, the content above follows; Albums tab follows). Mini player content padding now 26/26 like the old card (right was 22).

## Hifi 3.0 simplified 80 (versionCode 460), from 79
- Real cause of the mini player overlap: the outline drawable has a 16dp inset = drawable padding, which REPLACED the padding of the card (content touched the outline). Padding (26/14) is now set after the background. Mini card 80dp (MINI_H_DP): 6dp gap above and below the 68dp outline. The album list cut above it has ROUNDED bottom corners (16dp, same width/radius as the outline).

## Hifi 3.0 simplified 81 (versionCode 461), from 80
- Album list cut above the mini player goes INWARD (concentric with the outline): the list is cut by a rounded rectangle = outline + 6dp gap (10dp from the sides, radius 22dp), instead of the outward rounded corners of 80.

## Hifi 3.0 simplified 82 (versionCode 462), from 81
- Now Playing gets the same round outline box as the mini player (80dp card, 68dp outline, 16dp side inset), between the controls and the queue handler (bottom 9dp above the queue top, like the mini player above the handler on the Albums tab). Title, progress and controls rise by the box height.
- Inside: up to 4 album covers (52dp, 12dp gaps): first the OTHER albums of the playing artist (grid order), then steady mixed suggestions; a "more" chevron tile on the right. Tap a cover = that album's songs (page slides left); long press = the album options (Play album / Add to queue); tap anywhere else in the box = the Albums tab.

## Hifi 3.0 simplified 83 (versionCode 463), from 82
- Queue group 4dp lower (QUEUE_SHRINK_DP 26 -> 30: handler, list, and everything above follow, bottom stays). Box / mini player 4dp closer to the handler (handlerLiftPx -4dp; Now Playing box gap 9 -> 4.5dp), so both keep the same place.
- The albums box row is 5 equal slots (4 covers + the "more" tile) with even gaps; with fewer albums the covers stay left (12dp gaps) and "more" stays right.

## Hifi 3.0 simplified 84 (versionCode 464), from 83
- Outline thickness of the mini player and of the Now Playing albums box back to 1.5dp (was 2.4dp).
- The albums box ALWAYS shows 4 album slots + the "more" tile (5 equal slots): the artist's other albums, then suggestions, then (small library) the playing album; an empty slot stays empty so the spacing stays even.
- The page swipes (left on Now Playing / right on Albums) are removed completely (dispatchTouchEvent override gone); the box, the mini player and Back handle the page changes.

## Hifi 3.0 simplified 85 (versionCode 465), from 84
- Gap between the "List queue" text and the first queue row 5dp smaller (LIST_TOP_DP 31 -> 26; the full queue page keeps its look: list margin 10 -> 5dp, drop 10 -> 15dp).
- New rule for the 4 albums of the Now Playing box: slot 1 = the album that plays by itself after this one (first other album after the playing track in the queue order, else the next album of the grid when auto next album is on); slot 2 = one more album of the same artist (if any); the rest = suggestions (steady mixed pick); with no artist album all three are suggestions; the playing album only fills a tiny library. The box refreshes when the queue changes.

## Hifi 3.0 simplified 86 (versionCode 466), from 85
- Now Playing albums box: the "more" tile is half as wide (26dp) and SOLID (window colour) and lies above the covers. The row holds up to 8 albums (4 by the rule of 85, then the other artist albums, then more suggestions), 12dp gaps, so the 5th cover peeks out half under the tile.
- The row scrolls sideways by the finger (free, no snapping, fling). A cover that reaches the left end STAYS at the first cover's place and piles up (smaller and fainter the deeper it lies, iOS app-switcher style); the next cover slides over it. Pulled past either end, the row springs back (the last cover ends next to the tile = regular grid spacing). Tap on a cover = its album, long press = options, tap elsewhere / on the tile = the Albums tab.

## Hifi 3.0 simplified 87 (versionCode 467), from 86
- Albums row up to 10 albums.
- The arrow of the Now Playing box has no tile background any more: the covers end in a flat, soft fade (12dp, = the gap) right before it; the arrow is drawn on top, unmasked.
- The 1.5dp outline of the mini bar fades out over 25% of its width: on Now Playing at the RIGHT end, on the Albums tab (mini player) at the LEFT end, so the bar looks continued by the other page (FadedOutlineDrawable).

## Hifi 3.0 simplified 88 (versionCode 468), from 87
- The mini bar (Now Playing albums box and the Albums-tab mini player) is about 20% lower: card 80 -> 66dp (outline 68 -> 54dp, 6dp gaps), covers / art 52 -> 42dp (corners 6dp), album pitch 54dp (gap 12dp), arrow 26x42. Length unchanged.
- Mini player: play button 44x48 -> 36x40 (padding 6), progress margin 7 -> 5dp, so the progress bar is about 18dp longer.

## Hifi 3.0 simplified 89 (versionCode 469), from 88
- Mini bar about 8% bigger again (20% was too much): card 66 -> 70dp (outline 58dp), covers / art 42 -> 45dp, album pitch 57dp, arrow 26x45, play button 38x42, progress margin 6dp. Length unchanged.

## Hifi 3.0 simplified 90 (versionCode 470), from 89
- The cut of the album list above the mini player lies ON the outline (middle of its 1.5dp line), no longer 6dp outside it.
- An album opened by a tap on a cover in the Now Playing box: Back goes straight to Now Playing (slides right); the album grid is restored behind it (albumFromPlayer). Albums opened from the grid keep going back to the grid.

## Hifi 3.0 simplified 91 (versionCode 471), from 90
- Bug: with a single track in the queue (or when the playing track is the last one) the small queue was scrolled by one row and the row was cut at the top. Now the small queue starts at the NEXT song only when there is one; otherwise the playing row stays at the top, whole (queueScrollTarget).

## Hifi 3.0 simplified 92 (versionCode 472), from 91
- Bug (found by the user): on the album page one row at a FIXED screen position (changes with the scroll) lost its title / info line (number and "+" stayed, still tappable). Suspect: the rounded cut of the list above the mini player used canvas.clipPath with a path difference (since build 80/81). Now the list is drawn into a layer and the rounded hole is erased with DST_OUT (no clip path).

## Hifi 3.0 simplified 93 (versionCode 473), from 92 (92 = the last build WITH the Album tab)
- The Album tab is gone as a destination: the only way to an album is a cover in the Now Playing box. The box (mini bar) holds EVERY album, scrolls without end (only the covers near the screen exist: AlbumStripScroller keeps a TreeMap of live covers). Order: next album, one album of the artist, 2 suggestions, other albums of the artist, the rest, the playing album last. With no track chosen yet it still lists all albums.
- The box itself and the arrow have no touch function any more (the arrow is kept for later). A tap on a cover opens the album page (mini player visible only there); Back from an album goes straight to Now Playing (to the previous album first when albums were opened from inside an album).
- A rescan or a folder pick no longer jumps to the (hidden) album grid unless the library is empty; the row does not jump back to its start at every new song of the same album.

## Hifi 3.0 simplified 94 (versionCode 474), from 93
- First start (no music yet): the long text "No music yet. Tap here to choose the folder that holds your music." sits INSIDE the Now Playing mini bar (a tap opens the folder choice; "Loading your music..." while a scan runs); the arrow is hidden then.
- Mini bar about 5% bigger: card 70 -> 74dp (outline 62dp), covers / art 45 -> 47dp, pitch 59dp, arrow 26x47, play button 40x44.

## Hifi 3.0 simplified 95
- The mini bar (Now Playing albums box / album page mini player) sits at the bottom above the navigation bar, in front of everything.
- Now Playing: the queue handler + list moved up into the freed slot; one next-song row shows above the bar, the rest fades behind it.
- Album page: no queue; the album list runs behind the mini player and fades.
- The outlines are shown in full (no fade at either end).

## Hifi 3.0 simplified 96
- The lists (queue, album) run down to the screen bottom again; the mini bar has a solid blurred (app backdrop) panel behind it that covers them.

## Hifi 3.0 simplified 97
- The solid blurred fill is only the rounded shape of the mini bar; the lists stay visible around and below it (queue down to the screen bottom, album list with a soft fade at the navigation bar).
- The backdrop of the bar is repositioned after every layout change (the stale position cut the album list in the wrong place in 96).

## Hifi 3.0 simplified 98
- The opened album is a floating rounded window (pop-up animation) above the mini bar: blur backdrop fill, 1.5dp outline, clipped to the rounded shape; Now Playing and the albums box stay behind/below it. A tap outside or Back closes it.
- The big cover of the album page is 20% smaller; the rest of the page is unchanged. No mini player any more (the box stays).
- The header keeps the same height on both pages.

## Hifi 3.0 simplified 99
- The album window reaches up to the status bar (it lives in the stage above the page); a tap outside the rounded window (also on the strips around it) = Back.
- The albums box: covers are decoded ahead on their own thread (first 40 of the row); the box is no longer rebuilt when only the palette changes (the second rebuild ~1s after each album change).

## Hifi 3.0 simplified 100
- Albums box: the covers vanished ~1s after an album change (retint) until the finger moved the row. The row now places and repaints its covers after every layout pass, attach, visibility change, retint and (400/1100/1800 ms) after each rebuild.

## Hifi 3.0 simplified 101
- Albums box: the palette retint (~0.9s after an album change) no longer replaces the background and the padding of the box (only the outline colour changes) - the suspected cause of the covers vanishing until the row is moved.

## Hifi 3.0 simplified 102
- Albums box, covers vanishing after a Light/Dark change (open since the box became scrollable): a slide of the finger always revived them, a plain repaint never did. refresh() now rebuilds the covers (fresh views, bitmaps from the cache) unless the row moves / is touched, and really changes the translation of every cover and of the row (0.5 px and back in the same frame). Timers 400/1100/1800/3000/5000 ms after each rebuild + at every retint (and 250 ms later).
- Covers draw their own rounded corners (ClassicCoverView) instead of clipToOutline.
- LOG AUDIO PATH gets a red "STRIP ODD" line when the row is in a wrong state before a refresh (tap the line for the details: sizes, alpha, visibility, missing picture, children count).

## Hifi 3.0 simplified 103
- Albums box (Now Playing mini bar): the arrow tile on the right is gone. The row now reaches the right edge of the rounded outline and the covers fade out over 20dp (was 12) with a smooth ease curve, gone exactly at that edge; the last cover rests clear of the fade zone.
- Queue: the bottom fade (28dp) now ends 4dp above the outline of the mini bar (before it lay under the bar, so rows showed beside it); list bottom padding raised so the last row scrolls clear of the fade.
- Mini bar +10% in height: card 74 -> 81dp (outline 69), covers / mini player art 47 -> 52dp, pitch 64, mini player play button 40x44 -> 44x48.

## Hifi 3.0 simplified 104
- Now Playing: the controls are 14dp higher (28 -> 14dp under the counters / info line); the room under them grows by the same 14dp, so the title group stays. The queue group (list + handler + arrow) rises by 14dp too (QUEUE_ABOVE_BAR_DP 46 -> 60), so the gap controls -> arrow stays as it was. GROUP_RISE_DP in the companion object.
- The mini bar (panel + bar) now lives in the stage, above the full queue page: it stays in front while the page rises / is open (the album window and its scrim are still above it, as before). The full queue page's bottom fade and last-row padding end above the bar, like the small queue.
- The mini player (hidden since 98) is no longer added to the screen.
- Covers of the mini bar get the Hi-Res logo (24-bit albums), drawn by the cover (ClassicCoverView.badge), 11dp minimum like the old mini player art.

## Hifi 3.0 simplified 105
- One window: the full queue (slide up) is now a floating rounded window inside Now Playing, same shape / backdrop / outline as the album window; it rises from behind the mini bar. Nothing of Now Playing (cover, title, controls, list, handler) or the mini bar fades or hides any more, for the queue and for the album window.
- The queue header no longer jumps to an Album tab; a tap outside the window or Back closes it.
- Cleanup: mini player card and its views (queueMini*), MiniDragHost, queue origin (Albums tab), SheetBackdropView, riseMini, miniProgressDrawable removed.

## Hifi 3.0 simplified 106
- Full queue window: the backdrop fill is re-sized at every opening (it stayed 100dp = no background after an auto theme change). "List queue" is centred. Gap to the outline is 12dp on top and both sides (queue window and album window; the album page top was 5dp).
- The queue on Now Playing has a 1.5dp rounded outline (same style as the bar), from just above the swipe arrow down to 8dp above the bar's outline.

## Hifi 3.0 simplified 107
- Queue window: the backdrop fill is laid out by the window itself at every layout pass (full stage size), no longer by updateBarBackdrop, so a rebuilt window after a theme change cannot keep a small/transparent fill. Top gap 11 -> 18dp (Clear moved with it).
- Queue outline on Now Playing: open at the bottom (top + sides only), the sides fade out just above the mini bar (OpenOutlineDrawable).

## Hifi 3.0 simplified 108
- Queue window: Clear sits 12dp from the top and right outline (same as the rows from the sides); the title stays level with it; the list starts below the button. No bottom fade: the rounded shape of the window cuts the list like the album window (the old fade ended in a flat cut above the box).

## Hifi 3.0 simplified 109
- The mini bar has no outline any more (0dp); its fill stays.
- Touch and hold on a cover of the mini bar lifts it (drag shadow + haptic) instead of opening the options; dropping it on the queue (the box on Now Playing, or the full queue window when open) adds the album to the queue. The queue dims while a cover is over it. The long-press options of the strip are gone.

## Hifi 3.0 simplified 110
- Drag from the mini bar: the lifted cover leaves its place and the covers after it slide left to close the gap; if it is not dropped on the queue the gap opens again and the cover comes back (home screen behaviour).
- Dropped on the queue while the queue is empty (cleared / nothing queued): the album plays at once (Play album); otherwise it is added to the queue.

## Hifi 3.0 simplified 111
- Lift: smoother glide (ease-out curve, 260/280 ms), the lifted cover is drawn 18% bigger under the finger, the bar keeps its scroll position when the queue changes.
- Albums that are already in the queue no longer show in the mini bar (they come back when the queue is cleared / played); the playing album still shows last.

## Hifi 3.0 simplified 112
- Mini bar: every album that is lined up as a FULL album in the play order (Play album, or added to the queue; the playing album too) leaves the bar. Single tracks and shuffled play hide nothing (an album counts only when all its tracks sit together in the play order).

## Hifi 3.0 simplified 113
- Mini bar +10%: bar 81 -> 89dp, covers 52 -> 57dp (pitch 70), Hi-Res logo 12dp.
- Clear on the front queue: right of the swipe handler, level with "List queue"; visible when something waits after the playing track.

## Hifi 3.0 simplified 114
- Mini bar: the right end of the covers (where they fade out) is 28dp from the screen edge, the same gap as the left of the first cover (no outline frame any more).
- Album window: the Play album / Add to queue buttons are gone (flatAction removed); a cover is lifted to the queue instead.

## Hifi 3.0 simplified 115
- Mini bar: the right end is back to 16dp (as before 114); the LEFT gap (first cover) moved from 28dp to 16dp, so both gaps are equal.

## Hifi 3.0 simplified 116
- LOG AUDIO PATH: the mini bar diagnostics ("STRIP ODD", build 102) are no longer written and the old ones are dropped when the log loads.
- Outlines of the queue (Now Playing box and full window) removed (0dp). The drop zone of a lifted cover is now computed from the handler position (frontZoneTopPx).
- GROUP_RISE_DP 14 -> 22: controls and the queue group (list + handler + Clear) rise 8dp more, the title group stays.

## Hifi 3.0 simplified 117
- Album window: bottom padding of the page 16 -> 7dp (the gap under the last row was about 27dp against 18dp at the top).

## Hifi 3.0 simplified 118 (versionCode 501)
- One side gap for every list: the front queue rows started 20dp from the screen edge, the full queue window and the album window 28dp (16 window inset + 12). The front queue is now 28dp too, so all three lists look the same (rows, numbers, x buttons in the same columns).

## Hifi 3.0 simplified 119 (versionCode 502)
- While the full queue window shows, the queue of Now Playing (small list, handler arrow + "List queue", front Clear) is hidden: alpha 1 - 3 x progress (gone by a third of the way up), back when the window closes. A piece of the small list was peeking out in the gap above the mini bar.

## Hifi 3.0 simplified 120 (versionCode 503)
- Full queue slide (animation only): the window is cut at the top edge of the mini bar and rises out of it (no fade, no slide in from the screen bottom). Travel = the whole window height (1:1 with the finger). QueueWindowView clips to (height - translationY).

## Hifi 3.0 simplified 121 (versionCode 504)
- Fix of 120 (the full queue window did not show): the cut at the top of the mini bar was drawn with a clipRect inside dispatchDraw, recorded once with a stale translation (HWUI does not re-record when only translationY changes), so the window stayed empty. Now it is View.clipBounds, set together with translationY on every progress step.

## Hifi 3.0 simplified 122 (versionCode 505)
- Full queue window rising out of the mini bar: the cut is no longer sharp; the window fades out over a 28dp band towards the cut, same curve (0 / 50% at 40% / 100%) and band as the small queue's fade above the bar. Only while it is still rising; the open window is untouched. The window is invalidated on every progress step (the fade depends on the translation).

## Hifi 3.0 simplified 123
- Full queue list: soft fade (28dp) at the bottom edge instead of a sharp cut; rows padded 32dp so the last row scrolls clear.

## Hifi 3.0 simplified 124
- Full queue list invisible in 123 (layer in EdgeCutLayout): replaced by the scroll view own 28dp bottom fading edge.

## Hifi 3.0 simplified 125
- Full queue window: single layer/fade: no rounded bottom, window runs behind the mini bar, one 28dp DST_OUT fade at the cut (rising and resting); list own fade removed.

## Hifi 3.0 simplified 126
- Now Playing: full-width faded cover replaced by a rounded cover (16dp) sized to the space between the header and the title; Hi-Res logo drawn on the cover (scales with it), removed above the three dots. Blur backdrop unchanged. Checkpoint of 125: branch checkpoint-simplified-125-full-cover-fix.

## Hifi 3.0 simplified 127
- Cover starts 10dp under the status bar (bigger); mini bar 6dp lower (gap under it 10dp); queue/controls follow through bottomInsetPx.

## Hifi 3.0 simplified 128
- Gap pass 1: every side +2dp: windows/mini bar sides 16->18, top/bottom 6->8, content sides 20->22 (lists 28->30), cover top gap 10->12 and side 30, mini bar bottom gap 10->12dp.

## Hifi 3.0 simplified 129
- Album window and full queue window top: 6dp -> 12dp under the status bar (same as the cover).

## Hifi 3.0 simplified 130
- List side gap: inside the album/queue windows 12 -> 4dp (outline to content), front queue rows 30 -> 22dp; Clear buttons follow.

## Hifi 3.0 simplified 131
- Page background (stage): veil 50% weaker in the upper half (blend 40-60% of the height); lower half, windows, bar fill unchanged.

## Hifi 3.0 simplified 132
- Upper half page veil: another 50% less (now 25% of the original strength).

## Hifi 3.0 simplified 133
- Upper half page veil left at 15% of the original strength.

## Hifi 3.0 simplified 134
- Upper half page: no veil at all (blur cover only), blend to the full veil between 40-60% of the height.

## Hifi 3.0 simplified 135
- Drag after Clear: delayed hard refreshes of the bar (400-5000 ms after a bar update) re-made the covers under the finger and cancelled touch and hold; they now skip while a finger touched the row in the last 1.5 s, a cover is lifted or a drag runs.
- Blur widgets: no veil at the left end, 50% of the normal veil at the right end (blend 35-65% of the width).

## Hifi 3.0 simplified 136
- Blur widgets: veil 25% at the left end, 50% at the right end (of the normal veil), blend 35-65% of the width.

## Hifi 3.0 simplified 137
- Blur widgets: veil 50% left, 100% right. Player page top half: veil back to 50% (as build 131).

## Hifi 3.0 simplified 139
- From 137 (138 skipped). Selected/playing track highlight in queue and album lists 8dp shorter on each side (InsetDrawable), text unchanged.

## Hifi 3.0 simplified 140
- 139 fix: InsetDrawable padding replaced the row padding; setRowHighlight puts the padding back. 139 is not to be used.

## Hifi 3.0 simplified 141
- List row ripple (queue, album, song rows) 8dp shorter on each side, same as the selected-track highlight.

## Hifi 3.0 simplified 142
- Recomposition (experiment): Now Playing order = title group, progress + counters, queue (handler + 1.5 rows with its 28dp bottom fade), controls, mini bar. Queue host sits on the dock placeholder (measured bottom), no longer behind the bar. Dock a little taller (controls 8dp under queue, 6dp over bar slot), so the title group rises ~8dp. Go back to 141 if it fails.

## Hifi 3.0 simplified 143
- Gap counters -> queue arrow +11.5dp (queue 11.5dp lower), controls 26dp lower (closer to the mini bar), full queue window now rises from the queue fade line (its bottom = bottom of the small queue), controls and bar stay visible under it. Title group fixed.

## Hifi 3.0 simplified 144
- Queue area +12dp at the bottom (top, handler, controls stay): fade-to-controls gap now like controls-to-bar gap. Now Playing cover always square (centre crop), as big as the room allows.

## Hifi 3.0 simplified 145
- Checkpoint 144 = branch checkpoint-simplified-144-recomposition (recomposition of controls done).
- Full queue window and all its code removed (window, gestures, header with arrow and List queue text). The small queue area now starts at the top of the old handle and is fully scrollable; Clear stays fixed at its top right. Selected-track highlight and ripple in the queue reach the side gap (22dp); album view unchanged.

## Hifi 3.0 simplified 146
- Queue rows: text fills the side gap (row padding 0, number left, x right). Selected-track highlight = no box: colour full in the middle, fading out towards left and right (EdgeFadeHighlightDrawable). Album view unchanged. 145 layout/removal confirmed pas and aman.

## Hifi 3.0 simplified 147
- Empty queue: centred hint "Drag an album here" instead of the old left text. 146 = perfect.

## Hifi 3.0 simplified 148
- Center visual: main cover at the left with the next track cover peeking at its right (0.9 size, dimmed); three dots moved to the top right corner; controls = play/pause only, in a cover-size round box at the right (paused = box, playing = box grows left with a fade, accent colour of the player); Clear became the pill "Clear queue list" at the left of the controls row.

## Hifi 3.0 simplified 150
- From 148 (149 dropped: proportional corners looked sharper). Mini bar covers 7 -> 10dp, album grid + album window covers 10 -> 14dp, album picker 8 -> 11dp.

## Hifi 3.0 simplified 151
- 150 = pas. Drop an album on the queue area when the list holds only the playing track (no Clear shown): that track is replaced and the dropped album starts at once; with songs waiting it is still added at the end.

## Hifi 3.0 simplified 152
- 151 = aman. Code check: (1) queue list could stay mispositioned (touching the progress) after a page change / theme rebuild because the measure was skipped while the page animated and never repeated: now retries every 80 ms until settled. (2) mini bar cover background radius 6dp was smaller than the 10dp clip -> dark corners: now 10dp.

## Hifi 3.0 simplified 153
- Ripple of "+" (album lists) and the x (queue) was centred on the button box, not on the glyph (x is right aligned): the ripple circle is now centred on the glyph (measured from text bounds) in circleRipple.

## Hifi 3.0 simplified 154
- 153: plus = aman. The queue x sat at the right end of its box, so the glyph-centred ripple had almost no room (tiny / invisible). The x is now centred in a 30x36dp box (ripple circle ~28dp, centred on it).

## Hifi 3.0 simplified 155
- The queue x is back at its old place (right end at the gap edge); its ripple is complete because the queue list is full width and every row has its own 22dp side padding (highlight + row ripple inset 22dp), so the x box reaches 9dp into the gap like the three-dot button.

## Hifi 3.0 simplified 156
- Row click ripple stays as 155. The x is flush right with a ripple only as big as the x. Short queue (2-3 songs): the playing track is shown whole at the top (bottom room added to the list so it can scroll there), no more half cut.

## Hifi 3.0 simplified 157
- All album covers flat (no rounding): Now Playing + next cover, mini bar, album grid, album window, album picker, track thumbs, all widgets (square rule unchanged). Other rounded shapes unchanged. Play box = solid accent of the cover (icon dark/white by luminance). Next cover shows the Hi-Res logo when that track is 24-bit+.

## Hifi 3.0 simplified 158
- Mini bar: gap between covers 13 -> 12dp (pitch 70 -> 69dp). Album window: outline removed (0dp).

## Hifi 3.0 simplified 159
- Now Playing cover pair: swipe left with a finger (only forward) = next song; the main cover slides out to the left and the next cover grows into its place. The same motion plays when the next song starts by itself or by a button.

## Hifi 3.0 simplified 160
- 159 did not swipe (the panel never got the touch). Now the Activity watches touches: a finger starting on the cover pair and moving left takes the gesture (others cancelled). The main cover follows the finger and fades out, the cover behind grows into its place; same motion when the song changes by itself (judged against the cover shown).

## Hifi 3.0 simplified 161
- Cover swipe slower (finger release ~220-840 ms, automatic change 480 ms). While the first cover leaves and the second takes the main place, the third song cover slides in at the next place (nothing if there is no third song).

## Hifi 3.0 simplified 162
- Play box colour = AlbumAccent.vivid (hue of the cover, saturation 0.88, lightness 0.62 dark / 0.45 light, like the Classic progress bar); grey cover = normal accent. Icon dark/white by luminance.

## Hifi 3.0 simplified 163
- Widgets: play box (2x2 and blur 4x1) = vivid cover colour, icon dark/white by luminance. Progress bars (app and all widgets): played part is a gradient from the accent to the vivid cover colour at its right end (like Classic).

## Hifi 3.0 simplified 164
- Play / pause icon (Now Playing and widgets) follows the theme accent again (dark in a light theme, light in a dark one), no luminance switching; the box keeps the vivid cover colour.

## Hifi 3.0 simplified 165
- Vivid cover colour (play box, progress end gradient, widgets): saturation 0.88 -> 0.6 (closer to the real cover colour). Lightness unchanged (0.62 dark / 0.45 light).

## Hifi 3.0 simplified 166
- Vivid saturation 0.6 -> 0.7. Grey / black-white cover (no vivid colour) with a box close to the icon colour: contrast icon (dark on light box, white on dark) in the player and in widgets with a play box; otherwise the icon follows the theme. Blur 4x2 widget title 10% smaller (26 -> 23.4).

## Hifi 3.0 simplified 167
- Widget 2x2: the cover is a circle again (157 had flattened it by mistake); the play box uses the same rounded square as the other widgets (radius 0.28 of its side) instead of the 20dp card (0.36).

## Hifi 3.0 simplified 168
- Play box while playing reaches the left gap (under the Clear queue list pill) with a long, eased fade (alpha 0 / 4% / 35% / 100% at 0 / 30% / 72% / 100%), so the left rounded corner is invisible. Row click ripple (queue + album lists) has no rounded corners (radius 0), filling its full width up to the gap.

## Hifi 3.0 simplified 169
- Queue row ripple is masked by the same left/right fade as the highlight. Play box fade back to the earlier length (56% of the width); while playing its left corners flatten (radius 16dp -> 0 with the growth), right corners stay round; paused = round on all sides.

## Hifi 3.0 simplified 170
- Bug (not the launcher): the play / pause partial update of the 2x2 and blur 4x1 widgets (refreshPlayback, also when the player closes) set the icon colour to the plain accent, replacing the grey-cover contrast icon that the full refresh had set. It now uses the same playInkNow().

## Hifi 3.0 simplified 171
- Queue number-to-title gap 34 -> 27dp. "Clear queue list" is the last item of the queue list (scrolls with it, left gap 22dp) instead of the controls row. Empty queue: the hint sits in a rounded area (theme LINE background, 16dp) that disappears when the list is filled.

## Hifi 3.0 simplified 172
- Empty queue area was 16dp taller than the list window and ran into its bottom fade (flat cut bottom): now host height - 36dp, ending above the fade, rounded on all corners.

## Hifi 3.0 simplified 173
- Measured on a screenshot: times -> queue top gap 17dp, control -> mini bar covers gap 17dp, but the visual end of the queue (its bottom fade ends 4dp above the host) to the control was ~25dp. The queue-to-control spacing is 8dp smaller (10.5 -> 2.5dp): the queue and all above move 8dp down, and the cover pair (sized by the room above the title) grows 8dp (211 -> ~219dp tall).

## Hifi 3.0 simplified 175
- 174 (controls above the list, fade lowered) looked wrong: dropped, back to 173. Only change: the Hi-Res logo on the next (second / third) cover is drawn before the dim layer, so it is dimmed like the cover.

## Build 176 (versionCode 559)
Empty-queue rounded area on its own front layer, extended down to the play box bottom; Clear queue returns as a round x at the left of the control row, with previous / next (old icons, round ripple); play box extension shortened so it stops right of them.

## Build 177 (versionCode 560)
Empty-queue area ends above the play box with the same gap as control-to-mini-bar; see-through selected-track colour; clear x = the queue row x, bigger, flush left.

## Build 178 (versionCode 561)
Empty-queue area ends 17dp above the play box (= gap play box to mini bar); hint centred in the whole area.

## Build 179 (versionCode 562)
Cover swipe gesture off (the change animation stays); queue x slides the row out to the right then the rows below move up; Clear queue slides all rows out one after the other.

## Build 180 (versionCode 563)
Queue row: swipe right removes it (same animation as the x; the playing track cannot be removed).

## Build 181 (versionCode 564)
Clear queue x uses the accent colour like previous / next.

## Build 182 (versionCode 565)
Clear x box = see-through selected-track colour; queue auto-scroll to the playing track glides once (no jump to the top / second glide).

## Build 183 (versionCode 566)
Songs / album added to the queue slide in from the right one after the other (reverse of delete).

## Build 184 (versionCode 567)
Slide-in only when the queue was empty (repeated by a 2nd render within 0.9 s, which was cancelling it in 183); tapping one song in the album window closes it downwards.

## Build 185 (versionCode 568)
Queue slide-in (into an empty queue) is started from a pre-draw hook on the list, once rows are laid out and shown.

## Build 187 (versionCode 570, from 185)
Slide-in of the new rows also when the list holds only 1-2 rows before the add (empty slots below), e.g. album added or next album queued by itself.

## Build 188 (versionCode 571)
Slide-in condition = songs still waiting after the playing one <= 2 (not the list size); QUEUE_ENTER diagnostic line.

## Build 189 (versionCode 572)
QUEUE_ENTER diagnostic line removed (slide-in confirmed working in 188).

## Hifi 3.0 Simplified 190 (versionCode 598)
Ported from Simplified Classic 14-25 (his points 1 and 2): Now Playing cover row at 22dp from the left with next covers 2/3/4 side by side (0.9 size, 1dp gap), staggered slide-left change animation, new covers slide in when 0-2 songs wait; mini bar: no right fade, first album 22dp from the left, album gap 6dp; rows tighter (queue padding 5 -> 3dp, album window rows 8 -> 6dp). NOT ported: Classic look, icons, corners, progress, header icon alignment.

## Hifi 3.0 Simplified 191 (versionCode 599)
Three dots (log) level with the title line (translationY follows the title view; no theme icon in this line).

## Hifi 3.0 Simplified 192 (versionCode 600)
The big "NO MUSIC PLAYING" placeholder text on an empty Now Playing is empty now; only the title "Nothing playing" stays.

## Hifi 3.0 Simplified 193 - smoother animation timing (versionCode 602)
Animation timing pass (floating windows untouched). One curve SOFT_LAND (0.2,0.8,0.2,1). Cover change: 2->1 480ms, 3->2 600ms, 4->3 700ms; queue glide 480ms; queue slide-in 360ms/row, step 30; new covers 600ms; splash ~1.2s; clear/remove/play box/mini bar/press/theme shorter; auto theme change waits for the cover to land.

## Hifi 3.0 Simplified 194 (versionCode 606)
Ported Classic 28 (next-album covers slide in, calmer cover change, queue glide 700ms) + strict auto close from Classic 133.

## Hifi 3.0 Simplified 195 - no auto close log line (versionCode 608)
AUTO CLOSE line removed from the audio log; the auto close itself is unchanged.

- Hifi 3.0 simplified 195b (vc 622, from 195, Blur only, no Color mode): adaptive theme animation of 201-203: right-to-left sweep decided at the start of a track change, faster adapt delay, drop after drag end.

- Hifi 3.0 simplified 209 (vc 623, from 195b, Blur only): title/artist/album lines hidden (3 dots stay), main cover 0.74 of the width, cover 2 right edge at the 22dp side gap (cover 3 in the rest), progress sits 23dp under the cover, queue area taller by the difference (bottom stays).

- Hifi 3.0 simplified 210 (vc 624, from 209): small queue starts at the PLAYING track (queueScrollTarget = row.top).

- Hifi 3.0 simplified 211 (vc 626, from 210): only 2 covers on top (playing + next, the next fills the width to the screen edge); covers of songs 3 and 4 no longer loaded, drawn or animated.

- Hifi 3.0 simplified 212 (vc 627, from 211): song after the next one is loaded again only to slide into the second place on a song change (slot 1, ease 820 ms); 4th cover stays removed.

- Hifi 3.0 simplified 213 (vc 628, from 212): cover pitch gap 1dp removed.

- Hifi 3.0 simplified 214 (vc 630, from 213): three dots: visual top 6dp under the top edge of the second cover (secondCoverTop()).

- Hifi 3.0 simplified 215 (vc 632, from 214): three dots 10dp under the top edge of cover 2; dots moved from the page panel into the stage (just above the header/page, under the windows) so no ancestor clips the icon / ripple.

- Hifi 3.0 simplified 216 (vc 656, from 215): queue top 8dp lower (bottom stays), progress + counters 4dp lower (middle of the new room), cover unchanged.

## Hifi Simplified Fusion 1 (branch hifi-simplified-fusion-1, vc 657, id id.hifi.player.simplified.fusion)
One app from Simplified 216 with three looks, chosen in the three-dots window (MODE row); a change restarts the app, paused. No manual theme.
- BLUR: Simplified 216 as it is.
- CLASSIC: white only, grey cover band, Classic icons, flat progress (same thickness), round play box, square playing dots, Classic widgets. No cover shadow (postponed).
- TINT: Hifi Fusion Tint colouring (flat cover-hue surface + soft oval gradient, Light/Dark follows the cover), Blur icons, widgets follow.
All covers flat square (2x2 widget stays round). Theme sweep animation in all modes (CLASSIC: on a change of cover colour).

## Hifi Simplified Fusion 2 (branch hifi-simplified-fusion-2, vc 658, from Fusion 1)
- Widgets, BLUR and TINT: the progress bar keeps round ends (Hifi Fusion 12: bitmap as wide as the bar in each widget, 4px per dp).
- CLASSIC, player and widgets: progress is one flat colour (the play box colour; grey cover: black), no gradient.

## Hifi Simplified Fusion 3 (branch hifi-simplified-fusion-3, vc 659, from Fusion 2)
All modes, the layout of Simplified 195b / 208 (before builds 209-216) is back: title / artist / album under the covers; main cover smaller with the second cover (0.9, dimmed) behind it;
the three dots alone in the free column at the right; the small queue starts at the NEXT song again (the playing row is above the cut). Mini bar unchanged.

## Hifi Simplified Fusion 4 (branch hifi-simplified-fusion-4, vc 660, from Fusion 3)
- BLUR / TINT: covers rounded again with the radii from before 157 (Now Playing 16dp, album window 14, picker 11, track thumbs 8, widgets 0.12 / 0.16); mini bar covers are circles. CLASSIC stays flat.
- All modes: a cover coming into Now Playing grows in place (from 55%, same easing and time) instead of sliding.

## Hifi Simplified Fusion 5 (branch hifi-simplified-fusion-5, vc 661, from Fusion 4)
- Mini bar covers: circle only in TINT; BLUR rounded squares (10dp); CLASSIC flat.
- Mini bar, all modes: "<" at the right (right end on the 22dp gap, 7x12dp; BLUR/TINT 2.4dp round, CLASSIC 1.5dp flat); the covers are cut straight 39dp from the screen edge and come out from that cut.

## Hifi Simplified Fusion 6 (branch hifi-simplified-fusion-6, vc 662, from Fusion 5)
- Mini bar, all modes: "<" smaller (6x10dp, 2.2 / 1.4dp); the straight cut is now a 32dp soft fade that ends 34dp from the screen edge; the last album rests clear of the fade.

## Hifi Simplified Fusion 7 (branch hifi-simplified-fusion-7, vc 663, from Fusion 6)
- Mini bar, all modes: gap between the albums 6 -> 9dp.

## Hifi Simplified Fusion 8 (branch hifi-simplified-fusion-8, vc 664, from Fusion 7) - TRIAL
- All modes: on a track change title / artist / album slide up together (32dp, fade, out of their own bottom line), same 700ms and curve as the queue glide and the main cover.
- If it feels like too many animations, go back to Fusion 7.

## Hifi Simplified Fusion 9 (branch hifi-simplified-fusion-9, vc 665, from Fusion 8) - TRIAL
- Track change: queue glide, title block and all covers run 700ms with the same curve and end together (cover run 940 -> 700). Title travels 42dp (one queue row).
- The old main cover no longer slides left: it fades in place under the new one.

## Hifi Simplified Fusion 10 (branch hifi-simplified-fusion-10, vc 667, from Fusion 9)
- All modes: title / artist / album and their slide-up are gone; the small queue starts at the PLAYING track again (queue position and height unchanged).
- One static cover: no next cover, no cover animation. It grows down to 23dp above the progress bar and right up to the column of the three dots (dots stay at the right).
- A track change just swaps the cover; the theme colour sweep carries it.

## Hifi Simplified Fusion 11 (branch hifi-simplified-fusion-11, vc 668, from Fusion 10)
- All modes: the bit-perfect info line moved from between the counters to the gap above the progress bar.
- Cover 80 % of the Fusion 10 size, centred; the three dots, progress, queue, controls and mini bar stay.

## Hifi Simplified Fusion 12 (branch hifi-simplified-fusion-12, vc 669, from Fusion 11)
- The bit-perfect line was drawn over the progress bar in 11 (the bar view is much shorter than assumed). It is now on the page, 14dp under the cover's bottom edge.

## Hifi Simplified Fusion 13 (branch hifi-simplified-fusion-13, vc 670, from Fusion 12)
- All modes: cover 8% bigger, grown upwards (bottom edge and the info line stay), still centred.
- CLASSIC only: the Hifi Fusion Classic drop shadow under the cover.

## Hifi Simplified Fusion 14 (branch hifi-simplified-fusion-14, vc 671, from Fusion 13)
- Recomposition only (sizes unchanged): progress bar and counters moved under the controls, above the mini bar; queue and controls up 33dp; cover and info line stay.

## Hifi Simplified Fusion 15 (branch hifi-simplified-fusion-15, vc 672, from Fusion 14)
- BLUR only: the Now Playing cover is the full-width cover of Hifi Simplified 125 (from the very top, lower 40% fading into the blur); the info line keeps its height and is left aligned on the 22dp side gap. Hi-Res logo at the lower right of the clear part. Three dots unchanged (now on top of the picture).
- CLASSIC and TINT unchanged. Everything from the queue down unchanged.

## Hifi Simplified Fusion 16 (branch hifi-simplified-fusion-16, vc 673, from Fusion 15)
- BLUR: the Hi-Res logo sits with its right edge on the 22dp side gap and its bottom level with the info line.

## Hifi Simplified Fusion 17 (branch hifi-simplified-fusion-17, vc 674, from Fusion 16)
- TINT only: the Now Playing cover is a CD (large disc running off the top and left, hole with ring, rim line, sheen, shadow); the info line is two lines, right aligned on the side gap; the Hi-Res logo sits above them.

## Hifi Simplified Fusion 18 (branch hifi-simplified-fusion-18, vc 675, from Fusion 17)
- TINT: the CD is 5dp smaller round the same centre; its shadow is lighter and a little wider.

## Hifi Simplified Fusion 19 (branch hifi-simplified-fusion-19, vc 676, from Fusion 18)
- TINT: the middle of the CD like a disc on a player: black spindle clamp (44dp radius, instead of the 54dp see-through hole) with three balls, turned metal cap and pin; clear ring, stacking ring and a mirror band with a turning sheen. Static (not animated).

## Hifi Simplified Fusion 20 (branch hifi-simplified-fusion-20, vc 677, from Fusion 19)
- TINT: simpler spindle: no balls or extra rings; clamp and softly brushed cap are shades of the adaptive page colour; one centre hole.

## Hifi Simplified Fusion 21 (branch hifi-simplified-fusion-21, vc 678, from Fusion 20)
- TINT: the spindle looks the same in the dark and light theme (dark version): fixed brightness and tint strength, only the hue follows the page. Circular grooves and two light streaks; brushed metal cap.

## Hifi Simplified Fusion 22 (branch hifi-simplified-fusion-22, vc 679, from Fusion 21)
- Fourth mode BLACK = the Classic look in its dark theme (Classic icons, flat progress, pure black, dark window colour, darkened play box, widgets follow). The Settings window shows the four looks in 2 rows: BLUR | TINT, WHITE (Classic) | BLACK. Dark values taken from Simplified Classic 34.

## Hifi Simplified Fusion 23 (branch hifi-simplified-fusion-23, vc 680, from Fusion 22)
- WHITE / BLACK: the album window and the mini bar panel are plain (no second cover band). Cause: every backdrop refresh (updateDarkBackdrop) gave the window's backdrop the cover band again, so the window drew a second band over the page's own (the old "double layer" bug of Simplified Classic 7). BLUR still draws a blurred cover in the window (unchanged); TINT is flat colour.

## Hifi Simplified Fusion 24 (branch hifi-simplified-fusion-24, vc 681, from Fusion 23)
- TINT: the CD picture turns slowly while playing (one turn / 24 s), keeps its angle over pause and seek, starts upright only on the first track. Light, shadow and spindle stay still.
- WHITE / BLACK: cover "flies": paused = current size and a tighter shadow; playing = 4dp bigger upwards (bottom edge fixed) and a wider, stronger shadow (520 ms ease-out). A 350 ms gap between tracks does not drop it.

## Hifi Simplified Fusion 25 (branch hifi-simplified-fusion-25, vc 682, from Fusion 24)
- TINT: disc angle = song position / duration x 360 (one turn per track), read from the player: right after app restart, seek, theme change. Read-only, no effect on the seek bar. Classic fly unchanged.

## Hifi Simplified Fusion 26 (branch hifi-simplified-fusion-26, vc 683, from Fusion 25)
- TINT: the album picture is now centred on the disc centre (square = bounding square of the disc, cropped in the middle) so rotation turns it round its own middle; before, it was stretched over the visible part only (off-centre), so the turn looked jumbled.

## Hifi Simplified Fusion 27 (branch hifi-simplified-fusion-27, vc 684, from Fusion 26)
- TINT: the spinning disc redraws 10x per second instead of every frame (it moves ~2 deg/s): less CPU/GPU and battery. Look unchanged.

## Hifi Simplified Fusion 28 (branch hifi-simplified-fusion-28, vc 685, from Fusion 27)
- TINT: disc redraw ~30/s (27 had 10/s: not smooth enough); the redraw loop stops when the window is not visible (app in background / screen off), music unaffected.

## Hifi Simplified Fusion 29 (branch hifi-simplified-fusion-29, vc 686, from Fusion 28)
- BLUR: play / pause animation = the bottom fade of the full cover. Paused: fade 50 % of the cover height (reaches the middle); playing: 40 % as before (fade sinks). 520 ms ease-out, shares the Classic "fly" value.

## Hifi Simplified Fusion 30 (branch hifi-simplified-fusion-30, vc 687, from Fusion 29)
- BLUR paused fade 50 % -> 72 % of the cover height (29 was too short); playing stays 40 %.

## Hifi Simplified Fusion 31 (branch hifi-simplified-fusion-31, vc 688, from Fusion 30; Blur animation work dropped for now: F30 fade is where it stopped)
- BLUR and TINT are dark only (like BLACK): no switch to Light with a light cover, widgets dark too. WHITE stays light. Colours are the Dark branch that Hifi Fusion already uses (same surfaceColor / gradientEnd code).

## Hifi Simplified Fusion 32 (branch hifi-simplified-fusion-32, vc 689, from Fusion 31)
- BLUR background: the page veil was still the adaptive "dominant cover colour" veil (SIMPLE_VEIL) although text was already white. BLUR now uses the Hifi Fusion Dark veil (black tinted by the cover hue, strength by colourfulness); veilSurface() (windows, text contrast) follows it.
- BLUR paused fade 72 % -> 88 % of the cover height; fade animation 1100 ms with ease-in-out so it is the same speed both ways (was 520 ms ease-out, felt faster going down). Classic fly unchanged (520 ms).

## Hifi Simplified Fusion 33 (branch hifi-simplified-fusion-33, vc 690, from Fusion 32) - TRIAL
- BLUR: dark veil strength follows the brightness of the cover: bright cover (mean >= 55 %) = 85 % veil, dark cover (<= 10 %) = 40 %, smooth between (was 69-82 %). No theme switch, so no clash with the animation. Checkpoints: Fusion 23 = adaptive theme without animation, Fusion 32 = Blur / Tint dark by default with animation.

## Hifi Simplified Fusion 34 (branch hifi-simplified-fusion-34, vc 691, from Fusion 33) - TRIAL
- BLUR veil range 40-85 % (33, too dark) -> 16 % (dark cover) .. 53 % (bright cover): a mid-tone Blur, thinnest on dark covers.
- BLUR: no sweep (wipeToCover) when the cover changes. CLASSIC / TINT keep it.

## Hifi Simplified Fusion 35 (branch hifi-simplified-fusion-35, vc 692, from Fusion 34)
- BLUR: blur radius doubled (4 -> 8, 2 passes) for the Blur look only; the page background is ONE veil layer (the "top half 50 % less veil" rule of simplified 131 is off, since the cover now fills the top).

## Hifi Simplified Fusion 36 (branch hifi-simplified-fusion-36, vc 693, from Fusion 35)
- No cover sweep (wipeToCover) in any mode.
- TINT surface (dark only) half way between dark and light: saturation 0.62 -> 0.52, value 0.22 -> 0.40; grey cover 0x161618 -> 0x3A3A3E.
- TINT disc redraw interval follows the track length: one redraw per ~1px of rim movement (40..250 ms), instead of a fixed 33 ms. Slow disc = fewer redraws = less work; stays in sync with the song position as before. Still stops in the background.

## Hifi Simplified Fusion 37 (branch hifi-simplified-fusion-37, vc 694, from Fusion 36)
- TINT disc: ONE fixed speed for every track (one turn per 60 s) - 36's track-length speed made short songs fast and long ones very slow. Angle = song position ms mod 60000, so it still matches after app restart / seek. Redraw every 40 ms; stops in the background.
- TINT surface between 35 and 36: s 0.57 / v 0.30 (grey 0x28282B).

## Hifi Simplified Fusion 38 (branch hifi-simplified-fusion-38, vc 695, from Fusion 37)
- TINT disc: one turn per 5 minutes (37 had 60 s, still too fast), same for every track; redraw every 70 ms (about 14 a second, one pixel of rim movement).

## Hifi Simplified Fusion 39 (branch hifi-simplified-fusion-39, vc 697, from Fusion 38) - clean-up only, no look change
- Removed what no mode uses any more since the adaptive theme and the cover sweep are gone: cover sweep (wipeToCover, WipeView, earlyCoverSweep), adaptive Light/Dark (coverWantsLight, adaptThemeToCover, themeSwitchPending, crossfadeTheme), the manual theme switch (THEME card in Setting, fillThemeButtons, switchThemeAnimated, setLightTheme, themeIconView, themeAnimating), the 50 % top veil (topEase), the disc durationProvider, BackdropBlur.SIMPLE_VEIL branch and prefersDarkInk.
- Kept: lightTheme itself (WHITE mode), veil / widget code (the Blur widgets still use the dominant cover colour).
- vc 696 was taken by Fusion 23a (Fusion 23 without the sweep, branch hifi-simplified-fusion-23a).

## Hifi Simplified Fusion 40 (branch hifi-simplified-fusion-40, vc 699, from Fusion 39; 698 = Fusion 23b)
- TINT dark surface: option B = value 26 % / saturation 0.60 (32 = 22 %, 37-39 = 30 %); grey cover 0xFF1F1F21. If still not right, the only choice left is back to 32 (22 % / 0.62, grey 0x161618).
- WIDGETS: isLightTheme() no longer reads the old saved "light_theme" (when the key was missing it fell back to LIGHT, so the widgets were Light while the app was dark): WHITE = light, BLACK / BLUR / TINT = dark. BLUR widget text contrast now uses the same dark veil as the app (was the dominant cover colour).
- Clean-up: BackdropBlur.lightVeilAlpha / colorMode / toneFilter, the light branch of veilColor, the veil of the DarkBackdropDrawable is not computed in Classic; unused vals / consts in MainActivity (CARD, ALBUM_STRIP_GAP_DP, lastQueueCurrent, albumBackBtn, barOutlineTopPx, CONTROL_UP_DP, topInfoView, veilPaint, META_RAISE_DP, PROGRESS_TOP_GAP_DP, TRANSPORT_SIDE_DP, PLAY_ICON_PAD_DP), FadedOutlineDrawable, G6Widgets LEGACY_ACCENT / isLarge.

## Hifi Simplified Fusion 41 (branch hifi-simplified-fusion-41, vc 700, from Fusion 40)
- BLUR fade play / pause 1100 ms -> 750 ms (still ease-in-out, same both ways).
- ALL MODES, mini bar: only four covers show: the cut is 10dp right of the fourth cover with a 10dp fade (was 34dp from the edge + 32dp fade, so a ghost of the fifth cover showed); the "<" stands 8dp after the cut (was on the 22dp side gap); scroll range follows (last cover stops in the fourth slot).
- The three dots: vertical centre = centre of the cover row of the mini bar = level with the "<" (x unchanged).

## Hifi Simplified Fusion 42 (branch hifi-simplified-fusion-42, vc 701, from Fusion 41)
- BLUR fade: pause (the fade rises) 620 ms, play (it sinks) 750 ms: the rising one looked slower to the eye.
- The three dots were hidden in 41: they sit in the stage BELOW the mini bar panel, and 41 moved them into the bar row. Now bringToFront() after the bar is added, and their position no longer depends on dotsSpot(): x = centre on the 22dp side gap, y = centre of the mini bar cover row (level with the "<").

## Simplified Fusion 43 (versionCode 702)
- Mini bar, all modes: the "<" chevron is centred between the 4th cover and the three dots.
- BLUR: every accent is white (controls, progress bar, x button, widgets); the play button background is see-through white (0x33, like the round x). Only the playing track (row title, number, bars, highlight) keeps the cover accent (`trackAccent`).
- Widgets in BLUR follow: white accent, white progress, see-through white play box.

## Simplified Fusion 44 (versionCode 703)
- Chevron moved 2dp to the left.

## Simplified Fusion 45 (versionCode 704)
- Chevron 1dp further left (3dp total from centre).

## Simplified Fusion 46 (versionCode 705)
- Chevron 1dp left of centre (replaces 45, which was 3dp by mistake).

## Simplified Fusion 47 (versionCode 706)
- TINT: the background tint fades in smoothly between 10% and 30% area of the dominant colour (rule of Hifi Fusion 33), so a white cover with a small coloured figure stays neutral in the app and in the widget.
