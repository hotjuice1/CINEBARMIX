# TCL Q7D diagnostic APK
Install side-by-side (package com.cinebarmix.personal.tv.perf), debug signing only. No automatic release. Use the same catalog/cache and refresh rate for baseline and candidate. Enable ADB debugging only while testing; disable it and uninstall diagnostic APK after testing. DevTools access exposes live page contents to authorized local debugging clients. No network telemetry added.

```sh
adb install -r CINEBARMIX-perf004.apk
adb shell am start -n com.cinebarmix.personal.tv.perf/com.cinebarmix.personal.tv.MainActivity
adb shell dumpsys gfxinfo com.cinebarmix.personal.tv.perf reset
# Exercise D-pad, top-to-bottom OK, scrolling, 4K playback and overlay for 60s.
adb logcat -d -s CinePerf:I > window-frames.txt
adb shell dumpsys gfxinfo com.cinebarmix.personal.tv.perf framestats > gfxinfo.txt
adb shell dumpsys meminfo com.cinebarmix.personal.tv.perf > meminfo.txt
adb shell dumpsys webviewupdate > webview.txt
adb shell dumpsys display > display.txt
```
Window FrameMetrics reports native app window timing, not renderer or actual presentation. GPU metric available on API31+; negative means unsupported. callback_drops counts dropped listener callbacks, not display frames. For actual rendering, connect chrome://inspect/#devices, record Performance with screenshots, Paint Flashing, Layer Borders and image decode events. Trace with Perfetto and FrameTimeline/SurfaceFlinger where supported. Do not equate headless RAF with physical FPS. Record p95/p99, missed vsync, input-to-present, process PSS and decode/raster/composite time. GPU effects unchanged; no CSS-only shortcut certified.

References:
- https://developer.android.com/develop/ui/views/layout/webapps/trace-webview
- https://developer.chrome.com/docs/devtools/rendering/performance
- https://developer.chrome.com/docs/devtools/performance/reference
- https://developer.android.com/topic/performance/memory/guide/webview-memory
