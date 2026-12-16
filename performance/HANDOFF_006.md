# HANDOFF 006 — selected compositor experiment

Baseline owner b0e07292882edbcdbcf268aaf50b0e0d83972a1f
Selected runtime 7ee460eca5e77f4592497a1d471fb026a27df19e
Branch performance/tv-optimization
Owner at publication b0e07292882edbcdbcf268aaf50b0e0d83972a1f; main 56086ee02d8639790f9816817f28fb75d91e8b08. No writes to either.

## Decision
Retain integrated 001–005 runtime unchanged except a scoped opacity compositor hint on packaged TV with innerWidth>=3000 while sidebar has focus. Remove hint on content/modal focus or smaller resize. CSS/head and original 240ms opacity .55→1 keyframes unchanged. No global layer hints or disabled effects. Two DOM alternatives removed from active runtime; retained as reproducible experiment commit ddd0d5e343f2be29bc56cfbfe0c9f3fe7e7168e4 and evidence. Do not interpret headless Chrome as hardware GPU proof. Selected experiment is not an unconditional production acceptance.

## Evidence
- DOM alternatives, 1200 transitions, matrix 4/4 PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49782541523 ; performance/006-dom-results.md and JSON.
- Original animation isolation 2/2 PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49782711377
- Scoped layer experiment 2/2 PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49783144228
- Selected scoped implementation QA: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49783853045 ; status at publication completed, conclusion success. {"kind":"final006","results":[{"width":3840,"transitions":20,"hint":"opacity","filter":"PASS","detailBack":"PASS","animationCSS":"0.24s"},{"width":1920,"transitions":20,"hint":"","filter":"PASS","detailBack":"PASS","animationCSS":"0s"},{"width":3840,"transitions":20,"hint":"opacity","filter":"PASS","detailBack":"PASS","animationCSS":"0.24s"}]}
- All comparisons synthetic headless Chromium, mocked packaged origin, 1000 catalog additions. Layer experiment independently compares owner baseline with test-injected focus-scoped hint at 3840x2160; selected code additionally gates width and handles resize. 400 transitions, 48 traced warm transitions, 120 provider-churn transitions. Earlier matrix different runners, compare only within each pair.

## Layer 4K results
| Profile | Variant | p50 ms | p95 ms | p99 ms | Max ms | Hit p95 ms | RAF p95 ms | Long tasks | Heap KiB |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|
| images-cpu4 | before | 260.6 | 390.8 | 554.8 | 565.0 | 389.9 | 266.6 | 126 | 2453.5 |
| images-cpu4 | layer | 237.6 | 364.2 | 430.4 | 436.8 | 364.2 | 183.3 | 90 | 2445.9 |
| plain | before | 249.6 | 390.7 | 458.7 | 467.3 | 394.8 | 216.6 | 72 | 2333.4 |
| plain | layer | 230.4 | 351.3 | 400.1 | 400.1 | 352.4 | 200.0 | 39 | 2327.8 |

## Trace, 12 warm transitions
JS probes p95 for restore and attach; CDP aggregate duration sums in ms, overlapping/nested events, not additive latency. Composite events not physical GPU timing.
| Profile | Variant | Restore p95 | Attach p95 | JS | Style | Layout | Paint | Raster | Composite | Decode |
|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| images-cpu4 | before | 63.2 | 1.0 | 1271.5 | 318.4 | 177.6 | 107.7 | 5361.9 | 26.4 | 6.2 |
| images-cpu4 | layer | 49.2 | 4.1 | 1162.9 | 302.2 | 136.8 | 83.8 | 4885.6 | 21.7 | 5.7 |
| plain | before | 18.5 | 0.3 | 413.0 | 97.4 | 71.3 | 34.7 | 5795.4 | 7.8 | 0.0 |
| plain | layer | 20.9 | 0.2 | 451.5 | 109.2 | 78.1 | 36.7 | 6335.3 | 5.5 | 0.0 |

## Provider update every fifth transition
| Profile | Variant | p50 ms | p95 ms | p99 ms | Max ms | Long tasks |
|---|---|---:|---:|---:|---:|---:|
| images-cpu4 | before | 305.4 | 469.4 | 493.4 | 493.4 | 31 |
| images-cpu4 | layer | 261.0 | 380.1 | 456.3 | 456.3 | 30 |
| plain | before | 311.5 | 644.9 | 652.5 | 652.5 | 29 |
| plain | layer | 321.4 | 415.8 | 498.8 | 498.8 | 21 |

## Animation
Isolated 750ms idle and 750ms original animation, 4K CPU4. Original animation on already laid-out screen: paint 17.349ms, raster 537.890ms aggregate. Scoped hint: zero matching Paint/Raster events, composite events remain, RAF p95 remains 100ms. This is a single trace, not guaranteed elimination of GPU/raster cost in all transitions. Normal 4K full-transition raster sum increases from 5795.4 to 6335.3ms; CPU4 decreases from 5361.9 to 4885.6ms. Mid-phase pixels identical; final phase 1,859,563 of 8,294,400 pixels differ by at least 1 RGB unit, 36 exceed 10 units (0.000434%). Not strict pixel equivalence. Animation duration/keyframes identical. Physical visual approval required.

## Regression and limits
Layer comparison passed favorites/history/filter/catalog/detail Back, focus, cache bounds and scroll reset; no JS errors. Final scope guard and resize QA status above. No FHD runtime hint, no claim of performance parity for untested physical configurations. JS heap after 100 transitions is approximately stable; GPU/native graphics memory not measured, layer retention can increase it. No actual video playback or TCL Q7D profiling in this task. Provider churn p95/Max improved in both 4K pairs; normal profile p50 worsened 311.5→321.4ms. 4K p95 remains 351.3/364.2ms, target 50–100ms and stable 60 FPS NOT achieved. No automatic integration. On device record viewport, WebView version, FrameTimeline/Perfetto, GPU/native PSS and visual comparison. Test Full HD UI + independent 4K video as a subsequent architecture experiment; do not lower video quality.
