# HANDOFF 008 — release 45 Liquid Motion, measured experiments and diagnostic A/B

Owner baseline f171e74be54ada8b6eb8fec34e0f5cee4b6a01a8 (release 45)
Experimental runtime and matrix 6f1af7eddd766663d179cd11e19509fa4c766bb3
Final diagnostic runtime/build e013e91ee236aebf40bd0ac6f6d7ba33e64d87f0
Owner at final check e4f5dc2b5336d9df4647779b62a83cde467b1b71; main 56086ee02d8639790f9816817f28fb75d91e8b08. No writes to protected branches.
Only performance/tv-optimization updated. Previous HANDOFF history retained; current owner tree used, not stale files. Normal HTML byte-identical to owner baseline.

## Decision
No unconditional runtime performance integration: none of the tested variants passes strict tail latency/design gates across profiles. Retain the current owner Liquid Motion (170ms section opacity .88→1, 180ms lens, poster 170ms, buttons 120ms, filter 150ms, heart 220ms) and all player code. The adaptations are reproducible and packaged only as explicitly selected diagnostics:
- layer: 006 opacity compositor hint only packaged TV innerWidth>=3000, nav focus, no modal; release hint on content focus/resize.
- nav: cancel superseded RAF callbacks, avoid duplicate already-focused sidebar focus call, delay refresh while a navigation RAF is pending, reuse normalized snapshot.
- combined: both.
- idle: bounded sort warmup <=500 catalog records, >=500ms input quiet, >=12ms idle budget, no DOM prebuild. Rejected: ordinary 4K controlled cold-order p95 115.9→134.5ms; 2 safe jobs of 10, CPU4 first run no safe opportunity and test assertion failed. Follow-up allows no safe budget as legitimate result. No low-UI override or Kotlin migration.

## CI / APK
- Matrix 4/4 PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49794604734 ; 1200 measured switches (100 × 12 arms), 144 traced warm switches, 360 provider-churn switches, 240 rapid bursts, 96 sidebar traversals. Functional and packaged TV QA PASS.
- Raster and plain soak PASS within https://github.com/hotjuice1/CINEBARMIX/actions/runs/49794716037 ; CPU4 soak initial job FAIL (idle opportunity assertion, baseline result preserved).
- CPU4 follow-up: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49795556943 ; status completed/success at publication.
- First APK build 49795374063 failed dependency resolution Maven Central HTTP429; final build/lint/signature and pinned asset comparisons PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49795863477
- APK ZIP + checksums: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49795863477/artifacts/16996704214
- Package com.cinebarmix.personal.tv.perf008; baseline byte-identical HTML by default; optional nav/layer/combined intent extras. Local Window FrameMetrics, viewport and WebView version; no telemetry. Actual diagnostic native modes not physically tested. See performance/TCL_Q7D_008.md.

## Matrix (ms, Chromium synthetic click to RAF after DOM commit)
100 transitions per arm, 1000 synthetic additions, 68 hits per arm, FHD/4K normal and PNG + CPU4. No physical input-to-present/FPS claims. JS heap after GC excludes native/graphics.
| Width | Profile | Arm | p50 | p95 | p99 | Max | RAF p95 | RAF p99 | Long tasks | Heap KiB |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 106.9 | 154.0 | 191.7 | 193.0 | 100.1 | 133.3 | 79 | 2450.0 |
| 1920 | images-cpu4 | nav | 104.5 | 153.0 | 173.7 | 198.8 | 100.1 | 133.3 | 76 | 2432.4 |
| 1920 | plain | before | 47.2 | 68.2 | 72.9 | 76.1 | 49.9 | 50.1 | 0 | 2327.9 |
| 1920 | plain | nav | 48.1 | 64.8 | 70.6 | 81.0 | 33.4 | 50.0 | 0 | 2308.9 |
| 3840 | images-cpu4 | before | 257.1 | 424.0 | 526.4 | 792.2 | 283.3 | 383.3 | 131 | 2456.1 |
| 3840 | images-cpu4 | nav | 248.2 | 386.2 | 410.4 | 437.9 | 250.0 | 266.7 | 139 | 2429.1 |
| 3840 | images-cpu4 | layer | 240.2 | 346.1 | 384.8 | 466.1 | 216.6 | 249.9 | 97 | 2464.1 |
| 3840 | images-cpu4 | combined | 222.6 | 361.0 | 405.4 | 494.5 | 216.7 | 249.9 | 102 | 2441.2 |
| 3840 | plain | before | 194.7 | 284.6 | 314.4 | 389.3 | 166.7 | 183.4 | 48 | 2328.9 |
| 3840 | plain | nav | 187.8 | 290.1 | 320.0 | 391.3 | 150.0 | 199.9 | 42 | 2320.4 |
| 3840 | plain | layer | 185.8 | 271.6 | 325.6 | 480.9 | 149.9 | 199.9 | 20 | 2336.1 |
| 3840 | plain | combined | 192.3 | 286.6 | 296.5 | 301.7 | 166.8 | 233.3 | 15 | 2313.3 |

| Width | Profile | Arm | Rapid p95 | Rapid Max | End-to-end menu switch p95 (8 samples) | Provider churn p95 | Churn Max | OK handler p95 |
|---:|---|---|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 176.0 | 192.4 | 129.9 | 170.7 | 184.2 | 6.0 |
| 1920 | images-cpu4 | nav | 163.9 | 185.8 | 114.8 | 149.0 | 149.9 | 5.9 |
| 1920 | plain | before | 85.1 | 87.5 | 45.8 | 86.0 | 91.8 | 0.9 |
| 1920 | plain | nav | 81.4 | 90.8 | 45.4 | 104.8 | 131.4 | 0.8 |
| 3840 | images-cpu4 | before | 499.1 | 511.2 | 195.1 | 445.4 | 487.2 | 10.0 |
| 3840 | images-cpu4 | nav | 521.2 | 528.3 | 212.5 | 437.3 | 525.3 | 7.0 |
| 3840 | images-cpu4 | layer | 386.4 | 409.7 | 237.6 | 433.2 | 536.3 | 7.4 |
| 3840 | images-cpu4 | combined | 415.1 | 454.2 | 238.1 | 397.1 | 437.7 | 6.6 |
| 3840 | plain | before | 318.5 | 349.7 | 129.2 | 367.0 | 381.7 | 3.2 |
| 3840 | plain | nav | 283.1 | 371.3 | 194.6 | 372.2 | 388.6 | 2.0 |
| 3840 | plain | layer | 352.5 | 399.2 | 154.0 | 304.9 | 322.4 | 1.6 |
| 3840 | plain | combined | 326.4 | 353.6 | 143.7 | 320.1 | 342.4 | 2.0 |

Nav cancels 80 superseded callbacks and skips 266 duplicate focus calls in instrumented runs, but gains mixed. FHD normal background Max 91.8→131.4ms; 4K CPU4 layer p95 424→346.1ms, Max 792.2→466.1ms, yet extreme menu switch p95 195.1→237.6ms, provider Max 487.2→536.3ms. Combined normal 4K Long Tasks 48→15 and Max 389.3→301.7, p95 284.6→286.6; heavy 4K provider p95 445.4→397.1 but extreme menu switch p95 238.1. Not a general win. No 50–100ms 4K or 60FPS proof.

## Trace, 12 warm switches per arm
Aggregate event duration ms, may overlap/nest and run on separate threads, not additive latency or GPU hardware utilization.
| Width | Profile | Arm | JS | Style | Layout | Paint | Raster | Composite | Decode |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 1123.4 | 251.8 | 174.7 | 115.9 | 1301.3 | 24.1 | 3.1 |
| 1920 | images-cpu4 | nav | 1034.8 | 236.1 | 173.6 | 106.3 | 1328.8 | 22.3 | 13.7 |
| 1920 | plain | before | 228.2 | 53.8 | 40.4 | 22.6 | 1302.5 | 2.4 | 0.0 |
| 1920 | plain | nav | 223.3 | 50.5 | 44.9 | 21.7 | 1253.3 | 2.5 | 0.0 |
| 3840 | images-cpu4 | before | 1286.8 | 298.3 | 181.6 | 89.5 | 4995.0 | 27.1 | 5.2 |
| 3840 | images-cpu4 | nav | 1166.1 | 279.1 | 172.0 | 105.6 | 5231.0 | 22.8 | 5.9 |
| 3840 | images-cpu4 | layer | 1251.4 | 284.6 | 193.4 | 107.8 | 4680.1 | 30.1 | 5.3 |
| 3840 | images-cpu4 | combined | 1087.3 | 281.6 | 143.7 | 93.3 | 4504.2 | 23.9 | 5.2 |
| 3840 | plain | before | 357.6 | 76.1 | 60.1 | 28.5 | 5007.8 | 4.3 | 0.0 |
| 3840 | plain | nav | 367.4 | 80.0 | 69.9 | 34.9 | 5617.3 | 7.0 | 0.0 |
| 3840 | plain | layer | 340.6 | 79.0 | 57.6 | 25.0 | 4304.4 | 4.5 | 0.0 |
| 3840 | plain | combined | 337.6 | 82.9 | 58.9 | 24.2 | 4431.0 | 4.0 | 0.0 |

## Liquid Motion isolation
750ms idle and 750ms existing animation on settled screen; 12 mixed sidebar micro interactions, not every player/heart/poster animation individually isolated. Fixed-phase screenshots 85/170ms. No CSS/keyframe edits. 4K layer removed matching Layout/Paint/Raster events from isolated trace but RAF p95 remains 100ms. Mixed micro Raster 2153.0→1285.6ms, RAF p95 unchanged. End screenshot differs in 1,859,563 pixels by >=1 RGB unit, only 36 >10 (0.000434% of total); strict visual parity unconfirmed. Headless trace not physical GPU.
### 3840 CPU4
| Variant | JS | Style | Layout | Paint | Raster | Composite | RAF p95 | Micro Raster | Micro RAF p95/p99 | Mid changed pixels | End changed pixels / >10 RGB |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| before | 7.3 | 5.7 | 1.6 | 17.7 | 546.8 | 3.2 | 100.0 | 2153.0 | 116.7/183.3 | 0 | 0/0 |
| layer | 8.6 | 6.1 | 0.0 | 0.0 | 0.0 | 2.3 | 100.0 | 1285.6 | 116.7/183.4 | 0 | 1859563/36 |

### 1920 CPU4
| Variant | JS | Style | Layout | Paint | Raster | Composite | RAF p95 | Micro Raster | Micro RAF p95/p99 | Mid changed pixels | End changed pixels / >10 RGB |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| before | 12.4 | 12.2 | 0.6 | 21.7 | 101.9 | 8.4 | 16.8 | 390.3 | 50.0/66.7 | 0 | 0/0 |
| layer | 14.8 | 14.0 | 0.9 | 24.4 | 111.4 | 8.0 | 16.7 | 419.0 | 50.0/50.0 | 0 | 0/0 |

## Memory / idle warmup
300 transitions per completed arm with provider changes, GC snapshots every 50. 350 synthetic catalog records. Heap/native GPU not equivalent; no long-term physical leak certification. Initial CPU4 baseline recorded before candidate assertion; any follow-up rows are separate runs, compare matched follow-up pair only.
| Profile | Arm | Switches | Soak p95 | Long tasks | Heap KiB at 50→300 | Nodes 50→300 | Listeners 50→300 | Idle runs | Cold order p95 |
|---|---|---:|---:|---:|---|---|---|---:|---:|
| plain | before | 300 | 319.0 | 163 | 2134.0 → 2213.4 | 2352 → 2352 | 504 → 505 | — | 115.9 |
| plain | idle | 300 | 345.3 | 190 | 2144.2 → 2226.4 | 2352 → 2352 | 507 → 507 | 2 | 134.5 |
| images-cpu4 | before | 300 | 537.3 | 318 | 2133.8 → 2198.7 | 2353 → 2352 | 505 → 505 | — | 241.1 |
| images-cpu4 | before | 300 | 397.6 | 290 | 2136.1 → 2229.0 | 2352 → 2353 | 505 → 505 | — | 128.1 |
| images-cpu4 | idle | 300 | 399.3 | 268 | 2144.6 → 2244.4 | 2353 → 2353 | 507 → 507 | 4 | 180.9 |
Cache bounds passed in completed trials. Baseline heap increases with 30 distinct provider revisions despite steady DOM/listeners; cannot declare absence of memory growth. Idle experiment excluded from both default and diagnostic selectable modes.

## Full HD / 4K follow-up (007)
Same owner HTML, 300 switches in CPU4 across 3 arms. DPR2→DPR1 at identical 1920 CSS viewport and seven equal sampled geometry rectangles: p95 281.7→209.5ms, raster 2686.7→2129.6ms. 3840 CSS viewport changes geometry, so cannot attribute all differences to raster pixels.
| Arm | Output screenshot | p95 | p99 | RAF p95 | Raster ms |
|---|---|---:|---:|---:|---:|
| 4k-dpr2 | 3840×2160 | 281.7 | 335.6 | 200.0 | 2686.7 |
| fhd-dpr1 | 1920×1080 | 209.5 | 238.5 | 166.7 | 2129.6 |
| 4k-css | 3840×2160 | 611.4 | 717.0 | 433.3 | 7128.6 |
No UI resolution or video-quality change integrated. Device can already have 1080p UI; actual native surface sizes, WebView DPR, decoded/video presentation and GPU/PSS must be checked. Prior 007 surface probe separate.

## Regression / acceptance
All 12 section arms pass favorites/history/filter/provider invalidation, focus, detail Back, deep scroll reset, cache bounds and no JS page errors. Owner's latest RUTUBE/AniLiberty JS and CSS preserved; browser functional QA passed, real provider playback not certified by synthetic mock. Physical TCL Q7D test, 30+ minute native/GPU memory soak, visual acceptance and 50–100ms/60FPS goals remain open. No auto-merge. Default diagnostic mode is release 45; A/B modes are experimental and only diagnostic.
