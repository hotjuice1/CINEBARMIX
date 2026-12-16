# HANDOFF 010 — Liquid Glass compositor experiments
Owner baseline a3b90feb949443e0d7e8fc23e89d84971c0106d3. Experiment head eeb93c50e122d8e3a7a15536108df55c12a938d7. Branch performance/tv-optimization only. Owner at publication a3b90feb949443e0d7e8fc23e89d84971c0106d3, main 56086ee02d8639790f9816817f28fb75d91e8b08. No writes to either. Normal index.html verified identical to baseline.

## Decision
Original 650ms amber-focus-flow animates background-position; candidate replaces same radial gradient with clipped 160%-width texture translated from -37.5% to 0 with original opacity/easing/duration. Candidate performance/010-focus-candidate.html (commit 3cc192e4b8395dafb2edbce59bbeb20f617b8066); class-selector alternative performance/010-focus-simple.html (eeb93c50e122d8e3a7a15536108df55c12a938d7). Keep experiments only. No unconditional runtime change, no blur removal, player edits or reduced video quality. No new APK.

## CI
- Forced layer isolation: 4/4 PASS, 16 arms https://github.com/hotjuice1/CINEBARMIX/actions/runs/49808295386
- Split backdrop: 2/2 PASS, 6 arms https://github.com/hotjuice1/CINEBARMIX/actions/runs/49808563953
- Focus texture: 4/4 PASS, 8 arms https://github.com/hotjuice1/CINEBARMIX/actions/runs/49809023809
- Isolated animation, both orders: 4/4 PASS, 12 arms https://github.com/hotjuice1/CINEBARMIX/actions/runs/49810903300

14/14 jobs, 42 arms x 40 transitions = 1680 section switches. Four fixed-phase screenshots per arm. Synthetic headless Chromium, 1920/3840 CSS viewport, CPU1/4; first layer matrix without loaded artwork, remaining with deterministic synthetic images. Carousel/detail Back checks and no JS page errors, computed style comparisons. Raw earlier results in CI logs/artifacts; final isolated raw results performance/010-isolated-results.json. Different runners not directly comparable. 40 samples per arm; nearest rank p99 is max. RAF intervals not hardware display FPS; trace aggregate durations may overlap, not physical GPU timing.

## First focus matrix (ms)
| Profile | Before p95 | After p95 | Before p99 | After p99 |
|---|---:|---:|---:|---:|
| FHD normal | 86.9 | 88.1 | 95.4 | 93.5 |
| FHD CPU4 | 178.7 | 118.7 | 209.2 | 190.5 |
| 4K normal | 478.9 | 368.6 | 494.6 | 443.0 |
| 4K CPU4 | 608.1 | 435.0 | 648.9 | 459.2 |

## Repeated isolated experiment (ms)
| Width | Reverse | Variant | Section p50 | p95 | p99 | Idle RAF p95 | Motion RAF p95 | Isolated RAF p95 | Isolated Paint | Isolated Raster | Long tasks | Max RGB diff |
|---:|---|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1920 | true | simple | 201.4 | 310.2 | 383.8 | 33.4 | 33.4 | 33.4 | 94.2 | 104.1 | 47 | 3 |
| 1920 | true | focus | 163.2 | 232.0 | 265.0 | 33.4 | 33.4 | 33.4 | 97.5 | 103.9 | 39 | 3 |
| 1920 | true | before | 162.8 | 271.0 | 279.5 | 33.4 | 33.4 | 33.4 | 302.0 | 259.5 | 39 | 0 |
| 3840 | true | simple | 267.8 | 447.4 | 468.1 | 83.3 | 66.8 | 66.8 | 37.1 | 297.6 | 40 | 4 |
| 3840 | true | focus | 257.4 | 420.9 | 473.2 | 66.7 | 66.7 | 66.7 | 37.4 | 235.9 | 40 | 4 |
| 3840 | true | before | 259.4 | 419.4 | 450.9 | 83.3 | 66.7 | 66.7 | 108.5 | 331.7 | 40 | 0 |
| 1920 | false | before | 214.5 | 317.7 | 364.0 | 33.4 | 49.9 | 33.4 | 302.4 | 269.6 | 50 | 0 |
| 1920 | false | focus | 169.1 | 212.8 | 231.0 | 33.3 | 33.4 | 33.4 | 84.1 | 110.9 | 40 | 3 |
| 1920 | false | simple | 148.3 | 222.9 | 256.0 | 33.4 | 33.4 | 33.3 | 83.9 | 118.2 | 38 | 3 |
| 3840 | false | before | 294.8 | 425.2 | 504.6 | 83.4 | 83.3 | 66.7 | 93.4 | 393.3 | 41 | 0 |
| 3840 | false | focus | 298.1 | 506.2 | 539.1 | 66.7 | 83.3 | 83.3 | 34.5 | 273.8 | 45 | 4 |
| 3840 | false | simple | 308.9 | 471.6 | 535.2 | 83.3 | 66.7 | 66.8 | 33.2 | 275.5 | 48 | 4 |

Six full focus animations per isolated arm. Focus candidate Paint/Raster decreases in both orders at both widths. FHD forward Paint 302.442→84.149ms, Raster 269.603→110.899ms; 4K forward Paint 93.398→34.545ms, Raster 393.283→273.838ms. However 4K forward section p95 worsens 425.2→506.2ms, reverse 419.4→420.9ms. First focus matrix 4K speedup did not reproduce consistently. FHD repeated p95 improves in both orders. Isolated 4K forward RAF p95 worsens 66.7→83.3ms; reverse unchanged. Fixed-phase screenshots differ <=4 RGB units, none >10, not exact equivalence. Class selector does not consistently improve the result.

Forced nav layer had up to 216 RGB units difference. Hero promotion increases frame intervals. Split backdrop in CPU4 4K reduced motion Paint 127.9→94.8ms and Raster 1057.5→672.3ms, but maximum pixel difference 7 and only one pair; not accepted. No general win under DESIGN LOCK / NO REGRESSIONS.

## Next gate
Use TASK009 diagnostic bundle for native UI resolution, real frame timeline, graphics/native memory and D-pad bridge cost. On-device focus A/B requires same baseline and candidate asset, alternate order, 100+ transitions, full visual motion and memory check. No physical TCL data, 60 FPS or target p95 claim. 
