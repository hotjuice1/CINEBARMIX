# Release 45 physical diagnostics — 008
Separate debug APK com.cinebarmix.personal.tv.perf008. No resolution override or playback changes; DevTools enabled only in diagnostic build. No telemetry. Use the same physical TV, catalog, refresh rate and source. Local logging only. Window FrameMetrics is not actual presentation or WebView renderer time; GPU duration API31+ only, negative unsupported. Callback drops are listener callbacks not dropped display frames.

```sh
adb install -r CINEBARMIX-perf008.apk
adb shell am start -n com.cinebarmix.personal.tv.perf008/com.cinebarmix.personal.tv.MainActivity
adb shell dumpsys gfxinfo com.cinebarmix.personal.tv.perf008 reset
# Perform 100 section switches, remote navigation, open/close player, and 30+ min soak.
adb logcat -d -s CinePerf008:I > perf008-window.txt
adb shell dumpsys gfxinfo com.cinebarmix.personal.tv.perf008 framestats > perf008-gfx.txt
adb shell dumpsys meminfo com.cinebarmix.personal.tv.perf008 > perf008-memory.txt
adb shell dumpsys display > perf008-display.txt
adb shell dumpsys SurfaceFlinger > perf008-surfaces.txt
```

Record WebView Performance trace (chrome://inspect/#devices), screenshots, frame timeline/Perfetto and GPU/native PSS. Inspect actual video metadata and layer buffers; distinguish decoded resolution from physical presentation. Do not lower UI if already 1080p. Use 007 separate surface probe only for diagnostic experiment, not provider integration. Remove diagnostic APK and disable debugging after testing. No app data sharing with normal package.