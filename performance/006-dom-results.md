# 006 — controlled DOM restoration experiments

Baseline b0e07292882edbcdbcf268aaf50b0e0d83972a1f; experiment ddd0d5e343f2be29bc56cfbfe0c9f3fe7e7168e4.
Matrix 4/4 PASS https://github.com/hotjuice1/CINEBARMIX/actions/runs/49782541523
Animation 2/2 PASS https://github.com/hotjuice1/CINEBARMIX/actions/runs/49782711377

1200 transitions (100 each × 3 implementations × 4 profiles), 144 traced warm switches (12 each), 360 provider-churn switches (30 each). Synthetic headless Chromium packaged origin with 1000 catalog additions, FHD/4K, normal or PNG + CPU4. Before = integrated owner 005; fragment = batch detach, known top window reuse, filter-before-layout, reuse card list and one normalized snapshot; root = same plus content root replacement. Same CSS and animation. Durations in ms. Section metrics click to subsequent RAF after section DOM update, not physical presentation. JS heap after GC in KiB.

| Width | Profile | Variant | p50 | p95 | p99 | Max | Hit p95 | RAF p95 | Long tasks | Heap KiB |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 143.7 | 219.7 | 264.2 | 282.1 | 200.8 | 150.0 | 102 | 2444.9 |
| 1920 | images-cpu4 | fragment | 125.8 | 187.8 | 212.6 | 232.0 | 173.2 | 133.3 | 92 | 2417.2 |
| 1920 | images-cpu4 | root | 124.5 | 180.0 | 199.7 | 203.8 | 174.6 | 133.2 | 86 | 2418.3 |
| 1920 | plain | before | 52.8 | 75.2 | 81.0 | 87.0 | 78.3 | 50.0 | 0 | 2322.2 |
| 1920 | plain | fragment | 53.4 | 81.0 | 88.5 | 93.1 | 82.0 | 33.4 | 0 | 2295.7 |
| 1920 | plain | root | 52.7 | 84.0 | 96.3 | 111.3 | 90.0 | 50.0 | 0 | 2293.6 |
| 3840 | images-cpu4 | before | 256.7 | 430.3 | 500.4 | 502.6 | 427.4 | 283.3 | 142 | 2452.0 |
| 3840 | images-cpu4 | fragment | 249.0 | 376.5 | 399.2 | 508.5 | 354.8 | 233.3 | 120 | 2420.6 |
| 3840 | images-cpu4 | root | 249.0 | 367.9 | 423.6 | 437.4 | 295.2 | 216.6 | 71 | 2417.6 |
| 3840 | plain | before | 193.5 | 285.2 | 342.9 | 346.4 | 285.2 | 150.0 | 14 | 2324.0 |
| 3840 | plain | fragment | 196.5 | 251.7 | 296.8 | 309.7 | 247.0 | 150.0 | 18 | 2298.6 |
| 3840 | plain | root | 209.9 | 279.7 | 325.2 | 352.0 | 318.1 | 150.1 | 14 | 2291.1 |

## Trace, 12 warm switches per variant/profile
JS probe p95 for restore and attach; CDP event duration sums across all matching events. Events can nest and overlap across threads; do not sum as an elapsed timeline. Composite trace is not GPU time; missing decode events do not prove zero decode work.
| Width | Profile | Variant | Restore p95 | Attach p95 | JS | Style | Layout | Paint | Raster | Composite | Decode |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 65.8 | 0.9 | 1519.5 | 360.5 | 223.1 | 138.8 | 1740.7 | 35.6 | 4.9 |
| 1920 | images-cpu4 | fragment | 52.7 | 1.8 | 1444.9 | 334.1 | 191.5 | 151.2 | 1788.2 | 38.3 | 4.4 |
| 1920 | images-cpu4 | root | 87.3 | 6.3 | 1456.5 | 350.2 | 197.6 | 133.6 | 1668.3 | 35.2 | 4.1 |
| 1920 | plain | before | 11.1 | 0.2 | 283.6 | 66.4 | 42.5 | 26.5 | 1201.7 | 4.8 | 0.0 |
| 1920 | plain | fragment | 11.4 | 0.3 | 283.9 | 62.4 | 41.9 | 29.4 | 1196.2 | 5.1 | 0.0 |
| 1920 | plain | root | 10.5 | 1.2 | 253.6 | 56.7 | 40.5 | 22.3 | 1116.6 | 4.4 | 0.0 |
| 3840 | images-cpu4 | before | 55.6 | 2.8 | 1291.0 | 317.7 | 165.6 | 100.8 | 5711.2 | 23.8 | 6.0 |
| 3840 | images-cpu4 | fragment | 54.2 | 1.5 | 1217.7 | 280.1 | 154.4 | 98.2 | 4883.6 | 30.0 | 7.1 |
| 3840 | images-cpu4 | root | 63.8 | 5.4 | 1189.9 | 303.5 | 166.1 | 83.5 | 4502.0 | 23.3 | 5.3 |
| 3840 | plain | before | 18.1 | 0.4 | 326.6 | 75.1 | 57.4 | 30.2 | 4612.1 | 5.4 | 0.0 |
| 3840 | plain | fragment | 18.9 | 0.3 | 316.8 | 71.3 | 50.4 | 23.8 | 4396.9 | 3.6 | 0.0 |
| 3840 | plain | root | 12.6 | 1.2 | 297.6 | 66.8 | 43.1 | 20.5 | 4352.0 | 4.9 | 0.0 |

## Background provider update every fifth transition
| Width | Profile | Variant | p50 | p95 | p99 | Max | Long tasks |
|---:|---|---|---:|---:|---:|---:|---:|
| 1920 | images-cpu4 | before | 140.1 | 211.8 | 222.2 | 222.2 | 30 |
| 1920 | images-cpu4 | fragment | 146.7 | 202.6 | 217.4 | 217.4 | 30 |
| 1920 | images-cpu4 | root | 145.6 | 213.2 | 352.7 | 352.7 | 28 |
| 1920 | plain | before | 62.8 | 91.4 | 105.4 | 105.4 | 0 |
| 1920 | plain | fragment | 66.9 | 92.5 | 100.7 | 100.7 | 0 |
| 1920 | plain | root | 59.3 | 85.2 | 86.3 | 86.3 | 0 |
| 3840 | images-cpu4 | before | 305.5 | 442.9 | 478.6 | 478.6 | 37 |
| 3840 | images-cpu4 | fragment | 284.6 | 488.1 | 541.2 | 541.2 | 36 |
| 3840 | images-cpu4 | root | 297.7 | 452.8 | 534.1 | 534.1 | 29 |
| 3840 | plain | before | 222.0 | 324.0 | 341.2 | 341.2 | 16 |
| 3840 | plain | fragment | 217.0 | 310.1 | 348.0 | 348.0 | 15 |
| 3840 | plain | root | 218.8 | 297.2 | 328.8 | 328.8 | 17 |

## Animation
Isolated 750ms idle and 750ms original animation on settled screen, CPU4. Same opacity .55→1 and duration 240ms. All four candidate/width comparisons at two fixed phases are pixel-identical (0 changed pixels). No claim of identical rapid animation restart or physical TV frames.
- 1920: before: idle/animation raster 0.0/134.8ms, RAF p95 16.7/33.3ms; fragment: idle/animation raster 0.0/169.5ms, RAF p95 16.7/33.3ms; root: idle/animation raster 0.0/123.5ms, RAF p95 16.7/33.4ms
- 3840: before: idle/animation raster 440.6/738.2ms, RAF p95 116.7/116.7ms; fragment: idle/animation raster 542.5/846.9ms, RAF p95 133.3/183.3ms; root: idle/animation raster 463.5/857.7ms, RAF p95 116.7/133.2ms

## Regression and decision input
All profiles verify favorites/history/catalog/filter invalidation, details/Back, bounds, DOM identity and deep scroll reset, no JS page errors. Both alternatives skip geometry 91 times across the combined test before deep scroll QA. Neither is uniformly superior: fragment ordinary 4K overall p95 improves 285.2→251.7ms but CPU4 background max worsens 478.6→541.2ms; root FHD normal p95 worsens 75.2→84ms and FHD CPU4 background max 222.2→352.7ms. Root also changes animation root lifecycle. Raster is the largest aggregate trace event group in 4K; direct DOM attach is small. A separate scoped compositor hint experiment is pending at this evidence checkpoint; no final runtime choice here.
