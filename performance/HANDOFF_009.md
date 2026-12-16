# HANDOFF 009 — hardware profiling and image architecture

Release 47 base e4f5dc2b5336d9df4647779b62a83cde467b1b71. Branch performance/tv-optimization. No writes to owner or main. At final branch check owner had independently advanced to a952b211eb1af0e98e0a6361b6afff696fa09b9d; main 56086ee02d8639790f9816817f28fb75d91e8b08. All comparisons pinned to requested release 47; do not overwrite newer owner files. Normal index.html verified identical to base, including corrected horizontal home carousels, Liquid Motion/Glass and all player code.

## Decision
No unconditional runtime image change: both experiments show tradeoffs. Candidate A caps six active image jobs and cancels stale work; B keeps original admission and cancels obsolete image jobs promptly, reuses equivalent in-flight work. Original URLs, aspect-ratio fallback, and CSS retained. A is available only in explicitly selected diagnostic image arm; B remains reproducible experiment. No arbitrary downsampling, provider URL rewriting, player changes or lower video quality. Server already uses TMDB w500 posters and w1280 backdrops. Other provider image sizes and actual rendered pixel counts must be profiled; cross-origin resource sizes may be unavailable. Browser cache and normalized metadata cache not replaced. artworkCache is keyed by film ID without a demonstrated hard bound; do not blindly evict metadata and invalidate screens/aliases. Physical memory trends required.

## CI, precise source and artifact
- A source 817217d60fd723833a3fcdbe8b5e57532f5c28b0; matrix 81fac3ca47244044d75a997edbdc5f31ddea9241. 4/4 PASS https://github.com/hotjuice1/CINEBARMIX/actions/runs/49798772332 ; raw results performance/009-bounded-results.json.
- B source c910dd7f79fbaf83dc61c856426c4223a6242ce4; 4/4 PASS https://github.com/hotjuice1/CINEBARMIX/actions/runs/49799495326 ; raw results performance/009-stale-results.json.
- Original diagnostic bundle c689afcf6f29fb8cd71158727c3e164eb1fc92af: build, Lint, signature v2, parser self-test, asset comparisons and generated H.264 3840x2160/24fps fixture PASS https://github.com/hotjuice1/CINEBARMIX/actions/runs/49799307973
- Enhanced diagnostics e812af96037d349e143b3e564368f78943b8292a: adds idle image pixel/duration sample, memory timeline and browser keyboard telemetry QA. https://github.com/hotjuice1/CINEBARMIX/actions/runs/49799989103 ; build:completed/success; telemetry-qa:completed/success at publication. First enhanced build failed Maven Central HTTP429 before compilation; failed jobs retried without dependency changes. Browser keyboard/viewport/periodic telemetry PASS (4 verified transitions, no JS errors).
- Verified bundle: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49799989103/artifacts/17004505260. Enhanced image sampling included.
- 1600 section switches (100 × 16 arms), 192 additional traced warm switches, 480 provider-churn switches, 320 rapid bursts and 128 sidebar traversals. 1000 synthetic additions and 1000x1500 image fixture, FHD/4K, normal or CPU4. Same gradient image content across unique URLs, mocked responses, no actual provider throughput or hardware timings. Each arm passes favorites, history, catalog invalidation, focus, detail Back, scroll reset, cache bounds and no JS page errors, controlled 20-image fallback/stale check. Functional and packaged TV QA PASS in FHD plain jobs. CSS identical; strict visual timing and physical video not certified.

## A: six active image jobs
| Width | Profile | Arm | p50 ms | p95 ms | p99 ms | Max ms | RAF p95 ms | Long tasks | 20-image burst ms | Heap KiB |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 144.0 | 229.8 | 266.7 | 267.9 | 166.6 | 76 | 331.5 | 2434.8 |
| 1920 | images-cpu4 | after | 111.8 | 175.4 | 218.2 | 241.7 | 116.7 | 68 | 469.8 | 2498.6 |
| 1920 | plain | before | 70.6 | 99.5 | 126.9 | 151.0 | 66.6 | 9 | 192.2 | 2436.0 |
| 1920 | plain | after | 66.0 | 103.3 | 120.4 | 127.9 | 50.1 | 8 | 366.3 | 2467.7 |
| 3840 | images-cpu4 | before | 252.0 | 422.3 | 469.0 | 562.5 | 299.9 | 145 | 337.2 | 2433.5 |
| 3840 | images-cpu4 | after | 236.4 | 388.4 | 505.8 | 507.8 | 216.7 | 130 | 921.0 | 2468.0 |
| 3840 | plain | before | 235.4 | 376.9 | 437.2 | 439.2 | 199.9 | 51 | 281.7 | 2428.7 |
| 3840 | plain | after | 239.4 | 372.8 | 421.1 | 423.0 | 233.3 | 54 | 737.2 | 2447.3 |

Trace aggregates (overlapping, not additive frame latency or GPU timing):
| Width | Profile | Arm | JS | Style | Layout | Paint | Raster | Composite | Decode | Rapid p95 | D-pad p95 | Churn p95 | Churn Max |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 1191.1 | 283.2 | 196.2 | 105.2 | 1745.5 | 21.0 | 508.5 | 191.6 | 109.6 | 241.7 | 246.0 |
| 1920 | images-cpu4 | after | 1311.5 | 306.2 | 216.2 | 103.3 | 1845.2 | 24.8 | 278.8 | 183.7 | 103.5 | 173.4 | 180.0 |
| 1920 | plain | before | 311.7 | 74.5 | 47.2 | 28.6 | 1304.7 | 6.1 | 186.2 | 117.3 | 53.4 | 136.2 | 157.7 |
| 1920 | plain | after | 450.6 | 113.0 | 68.2 | 39.8 | 1602.6 | 5.9 | 175.9 | 108.7 | 80.2 | 111.0 | 115.7 |
| 3840 | images-cpu4 | before | 1428.7 | 354.5 | 225.5 | 135.3 | 5750.7 | 26.3 | 53.8 | 453.9 | 212.1 | 456.1 | 554.5 |
| 3840 | images-cpu4 | after | 1405.1 | 329.8 | 235.4 | 97.0 | 5300.1 | 16.6 | 188.5 | 402.4 | 192.3 | 440.0 | 453.4 |
| 3840 | plain | before | 327.1 | 74.9 | 46.7 | 27.5 | 4805.4 | 6.3 | 137.3 | 408.5 | 183.8 | 412.8 | 503.0 |
| 3840 | plain | after | 334.0 | 83.1 | 47.9 | 32.9 | 5346.6 | 8.7 | 63.5 | 353.3 | 171.8 | 464.8 | 471.6 |

Heavy 4K p95 422.3→388.4ms, RAF p95 299.9→216.7ms, long tasks 145→130; p99 469→505.8ms and image burst 337.2→921ms. FHD normal p95 99.5→103.3ms; 4K normal RAF p95 199.9→233.3ms. Not acceptable for unrestricted runtime. Limiting Image jobs does not guarantee network or GPU memory bounds.

## B: stale cancellation, no admission cap
| Width | Profile | Arm | p50 ms | p95 ms | p99 ms | Max ms | RAF p95 ms | Long tasks | 20-image burst ms | Heap KiB |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 233.5 | 363.0 | 440.3 | 1134.4 | 250.0 | 134 | 576.9 | 2440.4 |
| 1920 | images-cpu4 | after | 205.0 | 291.7 | 326.9 | 449.1 | 216.6 | 121 | 619.6 | 2445.7 |
| 1920 | plain | before | 82.3 | 121.0 | 143.1 | 155.4 | 83.3 | 5 | 333.9 | 2432.8 |
| 1920 | plain | after | 81.6 | 139.5 | 166.1 | 218.2 | 83.4 | 12 | 235.8 | 2459.1 |
| 3840 | images-cpu4 | before | 370.0 | 626.2 | 731.2 | 1147.3 | 466.7 | 187 | 865.8 | 2445.4 |
| 3840 | images-cpu4 | after | 344.0 | 601.5 | 655.5 | 805.6 | 433.4 | 167 | 929.0 | 2437.2 |
| 3840 | plain | before | 313.1 | 524.3 | 619.9 | 669.3 | 316.6 | 97 | 452.4 | 2439.2 |
| 3840 | plain | after | 313.0 | 491.9 | 635.4 | 706.5 | 283.3 | 87 | 462.9 | 2441.6 |

| Width | Profile | Arm | JS | Style | Layout | Paint | Raster | Composite | Decode | Rapid p95 | D-pad p95 | Churn p95 | Churn Max |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 2031.8 | 499.5 | 362.5 | 197.8 | 2716.5 | 44.3 | 429.5 | 320.1 | 146.8 | 505.1 | 508.2 |
| 1920 | images-cpu4 | after | 2002.2 | 502.4 | 329.9 | 213.1 | 3206.3 | 42.2 | 799.7 | 315.6 | 216.4 | 334.8 | 337.9 |
| 1920 | plain | before | 363.0 | 83.3 | 64.1 | 38.7 | 1650.6 | 8.5 | 318.7 | 126.6 | 63.0 | 253.4 | 327.8 |
| 1920 | plain | after | 348.8 | 86.7 | 51.9 | 33.0 | 1446.9 | 11.5 | 258.0 | 127.2 | 88.3 | 148.8 | 195.5 |
| 3840 | images-cpu4 | before | 1957.8 | 485.8 | 319.3 | 164.3 | 7319.9 | 43.3 | 178.3 | 811.0 | 261.4 | 833.0 | 896.5 |
| 3840 | images-cpu4 | after | 2014.3 | 475.5 | 337.4 | 177.6 | 8358.8 | 49.8 | 228.4 | 679.5 | 355.7 | 911.9 | 980.2 |
| 3840 | plain | before | 476.4 | 112.9 | 78.8 | 37.3 | 6526.6 | 10.7 | 145.8 | 564.5 | 173.2 | 787.8 | 835.2 |
| 3840 | plain | after | 523.3 | 114.9 | 83.4 | 46.0 | 7077.1 | 12.3 | 360.2 | 594.7 | 253.1 | 599.4 | 629.6 |

FHD normal p95 121→139.5ms and long tasks 5→12 despite improved 20-image burst 333.9→235.8ms. CPU4 FHD p95 363→291.7ms but extreme menu switch p95 146.8→216.4ms. CPU4 4K p95 626.2→601.5ms, Max 1147.3→805.6ms, but extreme menu switch p95 261.4→355.7ms, churn p95 833→911.9ms. Compare only within each run. No general win. No global performance integration.

## Hardware profiling & two-hour automation
Package com.cinebarmix.personal.tv.perf009 (separate debug install). One Windows START-TEST.cmd or python3 perf009.py after authorized ADB; baseline 100 verified switches, opt-in diagnostic images 100, baseline 120-minute soak, snapshots each 5min, independent local 4K probe, local ZIP with report.json. Optional --video requires selecting one known 4K source. --minutes 0 --switches 10 smoke. No upload, no changes to system resolution or normal package. Python/official platform-tools prerequisites. Stops individual arm if focus or section telemetry missing; no unsafe key presses. Raw dumps may contain private app names; review before sharing. Real ADB orchestration, native bridge logging, TV telemetry and 2h soak have NOT run on a physical device here.

Collect actual device/SoC/CPU/RAM/density/display refresh, WebView version, WebView CSS/DPR, native FrameMetrics p50/p95/p99, GPU_DURATION and DEADLINE on API31+ (unsupported reported), native vertical key evaluateJavascript roundtrip, RAF proxy, long tasks, JS heap if available, native/Java/Graphics PSS, renderer PID where discoverable, gfxinfo rolling framestats, SurfaceFlinger/codec/thermal/CPU dumps and 20s Perfetto sched/frequency/gfx/FrameTimeline traces where permitted. FrameMetrics callback drops != actual display drops, RAF != input-to-photon. Device permissions may deny data; captured errors explicit. Native memory and graphics not measured in synthetic tests; JS heap after GC does not prove no leak. Native vertical D-pad currently routes every UP/DOWN through async evaluateJavascript; plausible source of queueing, instrument rather than change RUTUBE routing before device evidence.

## Independent FHD UI / 4K video
Android Media3 SurfaceView supports full display-resolution video on TVs with upscaled UI: https://developer.android.com/media/media3/ui/surface . First measure actual native buffers; do not shrink an already FHD UI. Reuse 007 synthetic probe with independent requested 1920x1080 transparent overlay and 3840x2160 H.264 SurfaceView; collect actual buffer sizes, decoder dimensions, progression, display mode and SurfaceFlinger. This is separate from WebView UI, not integration with RUTUBE/AniLiberty. Existing players unchanged. A future Media3 path for supported direct sources needs provider-specific design/rights/quality validation; embedded iframe cannot be assumed movable to SurfaceView.
FrameMetrics: https://developer.android.com/reference/android/view/FrameMetrics
FrameTimeline: https://perfetto.dev/docs/data-sources/frametimeline
Memory: https://developer.android.com/tools/dumpsys

## Physical acceptance open
No TCL Q7D connection in this session. No real CPU/GPU bottleneck, native/graphics memory slope, two-hour stability, 4K presentation, 60 FPS, 16.7ms frame time, or 50–100ms physical p95 certified. One-command collection ready; no normal runtime changes. Follow-up selection based on matched on-device traces and real 4K verification. See performance/hardware009/README.md.
