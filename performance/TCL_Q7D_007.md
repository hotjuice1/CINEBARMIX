# TCL Q7D diagnostic 007
Separate package com.cinebarmix.personal.tv.perf007, debug signing. Actual owner index.html byte-identical. No provider/player quality change. Native diagnostic channel uses one-time nonce and a WebMessagePort delivered only to the local HTTPS main document origin; no addJavascriptInterface; no telemetry. Do not install as production release. Disable ADB/debugging and remove after test.

## A/B
1. Install APK and use normal mode, record actual display, root, WebView and CSS viewport. An Android TV can have 4K physical display but 1080p UI already.
2. Repeat in optional low_view mode only if root exceeds 1920x1080. Android View bounds are capped to fit FHD and scaled to fill window; this is **not proof** of reduced native Chromium raster/buffer. Compare geometry, text, D-pad, focus and screenshots on TV. App returns full view bounds before opening details/video, uses original players and restores low UI after modal close. On layout timeout abort that opening rather than play in uncertain mode. Resize may invalidate caches and change responsive CSS, so experimental mode is NOT a design-accepted release.
3. Separate synthetic native surface test uses local 3840x2160 H.264 + 1920x1080 transparent diagnostic overlay. This demonstrates surface requests, not app integration or RUTUBE/AniLiberty 4K. Record actual surface size, decoder metadata and playback progress; inspect SurfaceFlinger/display mode for actual presentation. It does not change the existing WebView players.

```sh
adb install -r CINEBARMIX-perf007.apk
adb shell am force-stop com.cinebarmix.personal.tv.perf007
adb logcat -c
adb shell am start -n com.cinebarmix.personal.tv.perf007/com.cinebarmix.personal.tv.MainActivity
# Navigate 100 times, open a real 4K source, close, record logs:
adb logcat -d -s CinePerf007:I > full-ui.txt
adb shell dumpsys gfxinfo com.cinebarmix.personal.tv.perf007 framestats > full-gfx.txt
adb shell dumpsys meminfo com.cinebarmix.personal.tv.perf007 > full-mem.txt
adb shell dumpsys display > display.txt
adb shell dumpsys SurfaceFlinger > surfaces-full.txt
adb shell am force-stop com.cinebarmix.personal.tv.perf007
adb logcat -c
adb shell am start -n com.cinebarmix.personal.tv.perf007/com.cinebarmix.personal.tv.MainActivity --ez low_ui true
# Repeat identical actions and collect corresponding low-* logs.
adb logcat -d -s CinePerf007:I > low-ui.txt
adb shell dumpsys SurfaceFlinger > surfaces-low.txt
adb shell am force-stop com.cinebarmix.personal.tv.perf007
adb logcat -c
adb shell am start -n com.cinebarmix.personal.tv.perf007/com.cinebarmix.personal.tv.MainActivity --ez surface_probe true
# Let local fixture loop, then:
adb logcat -d -s CinePerf007:I > surface-probe.txt
adb shell dumpsys SurfaceFlinger > surfaces-probe.txt
adb shell dumpsys media.codec > codec-probe.txt
```
Window FrameMetrics are native window callbacks, not actual display presentation. Physical acceptance: real input-to-present, Perfetto/FrameTimeline, WebView trace, SurfaceFlinger buffer dimensions, actual decoded resolution/quality per provider and native/graphics memory; compare screenshots. A view scale, CSS size, videoWidth or requested buffer alone is insufficient to prove independent 4K presentation. If UI already <=1080p, do not reduce it further. No display-wide resolution change. Official Android reference: https://developer.android.com/media/media3/ui/surface ; https://developer.android.com/training/tv/playback/memory .
