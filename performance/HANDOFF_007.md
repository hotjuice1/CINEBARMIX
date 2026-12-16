# HANDOFF 007 — FHD UI / 4K video experiment and diagnostic APK

Owner base 8cfe522f4d8c1d2c53b3121f7990d3a464065f7a; diagnostic runtime/build d977edb130b1ce7e36b40e824e45682e2fb6eaf1; branch performance/tv-optimization.
Owner at final check 13c9290c3a2b3a0a280813552f76a7491ceab500; main 56086ee02d8639790f9816817f28fb75d91e8b08. No writes to protected branches. Owner's entire index.html byte-identical to candidate, existing player/provider/CSS unchanged. Prior 001–006 experiment history preserved; 006 compositor candidate not forcibly applied to newer owner snapshot.

## CI / APK
- Raster matrix 2/2 PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49784945199
- Diagnostic APK build, Android Lint, asset byte comparisons, signature v2 PASS; synthetic H.264 3840×2160 at 24fps generated and verified in CI. Browser functional, packaged-origin and mocked bridge QA PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49785405806
- First build run 49785221814 failed before compilation because FFmpeg was absent on runner; resolved with pinned imageio-ffmpeg 0.6.0.
- Download APK ZIP + SHA256SUMS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49785405806/artifacts/16993820093
- Package com.cinebarmix.personal.tv.perf007, debug signed. Install side by side, use commands in performance/TCL_Q7D_007.md. No production release.

## Results
600 actual switches (100 × 3 configurations × 2 profiles); 72 additional traced warm switches. Same owner runtime in all arms, Chromium packaged-origin fixtures, 1000 synthetic additions, 30 favorites, 20 history. 4k-css = 3840×2160 CSS viewport / DPR1; 4k-dpr2 = 1920×1080 CSS / DPR2; fhd-dpr1 = 1920×1080 CSS / DPR1. Screenshots verify output dimensions; seven sampled DOM geometry rectangles exactly equal between DPR arms in both profiles. Different 4k-css geometry (hero text, grid, poster etc.) is not identical design. All QA assertions passed. Input metrics are synthetic click-to-subsequent-RAF, not physical input-to-present; RAF is callback interval, not actual GPU/display FPS. JS heap after GC excludes graphics/native memory.

| Profile | Arm | Screenshot | p50 ms | p95 ms | p99 ms | Max ms | Hit p95 ms | RAF p95 ms | Long tasks | Heap KiB |
|---|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| images-cpu4 | 4k-css | 3840×2160 | 238.9 | 359.1 | 421.8 | 477.7 | 354.1 | 233.3 | 118 | 2446.7 |
| images-cpu4 | 4k-dpr2 | 3840×2160 | 94.0 | 142.8 | 176.0 | 183.0 | 127.7 | 100.0 | 50 | 2447.5 |
| images-cpu4 | fhd-dpr1 | 1920×1080 | 94.0 | 138.3 | 153.3 | 155.6 | 128.1 | 83.4 | 53 | 2445.9 |
| plain | 4k-css | 3840×2160 | 156.7 | 238.7 | 275.3 | 295.4 | 248.6 | 150.0 | 31 | 2326.1 |
| plain | 4k-dpr2 | 3840×2160 | 49.6 | 70.1 | 86.7 | 91.4 | 68.8 | 50.0 | 0 | 2324.9 |
| plain | fhd-dpr1 | 1920×1080 | 48.4 | 61.0 | 71.4 | 73.5 | 59.9 | 33.4 | 0 | 2324.5 |

## Trace, 12 warm switches per arm
Event duration sums overlap and may nest/execute across threads, not additive frame latency. DPR change reduces screenshot pixel count 75% but not necessarily actual raster work.
| Profile | Arm | JS ms | Style ms | Layout ms | Paint ms | Raster ms | Composite ms | Decode ms | Warm p95 ms |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| images-cpu4 | 4k-css | 1220.4 | 299.4 | 188.4 | 102.0 | 5380.1 | 21.5 | 5.2 | 445.5 |
| images-cpu4 | 4k-dpr2 | 1271.6 | 271.6 | 222.8 | 113.7 | 1997.6 | 26.5 | 31.1 | 165.0 |
| images-cpu4 | fhd-dpr1 | 1134.6 | 278.0 | 204.5 | 112.8 | 1658.4 | 15.5 | 4.1 | 141.1 |
| plain | 4k-css | 255.5 | 59.2 | 39.7 | 19.7 | 3511.0 | 4.5 | 0.0 | 305.1 |
| plain | 4k-dpr2 | 278.7 | 62.0 | 46.7 | 27.7 | 1070.5 | 4.1 | 0.0 | 79.8 |
| plain | fhd-dpr1 | 251.9 | 58.8 | 42.2 | 25.3 | 1119.3 | 4.8 | 0.0 | 87.9 |

## Interpretation
Identical CSS geometry DPR2→DPR1 improves overall p95 70.1→61.0ms plain, 142.8→138.3ms CPU4. Raster sum plain 1070.5→1119.3ms (regression), CPU4 1997.6→1658.4ms. Warm p95 plain 79.8→87.9ms (regression); CPU4 165→141.1ms. CPU4 Long Tasks 50→53. Large difference between 4k-css and fhd-dpr1 (238.7→61.0ms plain, 359.1→138.3ms CPU4) also changes layout and CSS geometry, cannot attribute to output resolution or certify visual parity. Not 4x guaranteed GPU speedup. Single run per profile, no statistical significance or TCL result. Screenshot dimensions != Android surface buffer.

## Native diagnostic
Default diagnostic app logs physical display mode, native root and WebView size, density, WebView version, JS innerWidth/Height/DPR/visual viewport, native Window FrameMetrics, real HTML video metadata when available. Android TV may already use a 1080p UI layer on a 4K panel.
Optional low_ui intent only when root >1920×1080 caps Android View bounds to fit FHD and scales to fill window. Not guaranteed capped Chromium raster/SurfaceFlinger buffer. Native WebMessagePort restricted to local main-document origin with per-page nonce; no addJavascriptInterface; no telemetry. Diagnostic-only JS waits for full-size layout ACK before openFilm, restores low mode after modal close; missing ACK cancels opening. Mocked bridge test {"kind":"bridge007","requests":["ui","full","ui","full","full"],"fullAckRequired":"PASS","timeoutFailsClosed":"PASS","backFocus":"PASS","providerPlayerUnmodified":"PASS"}. No provider changes. Native bridge and size changes have not been tested on device. Responsive layout/focus/cache resize behavior must be physically accepted.
Separate surface_probe intent uses two native SurfaceViews, requesting 3840×2160 video and 1920×1080 transparent diagnostic overlay. Local synthetic file only; not the existing CINEBARMIX WebView UI or RUTUBE/AniLiberty playback. Actual buffer allocation, hardware decoder, composition and 4K presentation unverified. No forced system resolution or video-quality reduction.

## Decision
Experimental diagnostic, not integration-ready independent WebView video architecture. First measure TCL actual root/DPR/display and SurfaceFlinger; if UI already FHD do not reduce it further. If physical A/B confirms benefit and visual/focus equivalence, consider real independent video surface for supported direct sources; embedded third-party players need provider-specific architecture. No full Kotlin migration started. 50–100ms physical target, 60 FPS, hardware 4K, graphics memory and design lock acceptance open. Instructions performance/TCL_Q7D_007.md.
