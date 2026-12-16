# HANDOFF 004 — measured final candidate

Baseline HANDOFF 003: 14ca9cbcff2630642bcdff8e8274f808be48d815
Runtime + diagnostic APK: 1408c667605fab6269333190fb796ea2e930dcb7
Branch: performance/tv-optimization
Owner branch at final inspection: f31fa4d7008053613b3218ed6edb0999440d8510; no owner/main writes by performance engineer.

## Decision
Experimental candidate, not an unconditional performance acceptance. Retain prior 001–003 history, bounded windows for >=200 and partial materialization for 100–199. Cache unchanged normalized built-in catalog; dynamic provider catalogs bypass it; invalidation and alias migration tested. Batched geometry reads, skip identical window/sidebar state and redundant scroll writes. Original CSS unchanged. Initial 3-image-starts/RAF experiment rejected because it delayed visible poster completion and increased decode/raster trace work. Evidence: performance/004-initial-experiment.md and JSON. Revised candidate keeps original async image loading and skips empty URLs.

## CI / diagnostic
- Browser matrix 48 trials, 4/4 jobs PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49775667959
- Artwork trace, cache invalidation, layout/resize 2/2 jobs PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49775667950
- Threshold/menu revised sweep 4/4 profiles recorded at handoff: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49775667896. Initial sweep 4/4 complete. All revised profiles completed.
- Diagnostic APK assemble/lint/assets/signature PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49775667941
- Download ZIP (APK + SHA256SUMS): https://github.com/hotjuice1/CINEBARMIX/actions/runs/49775667941/artifacts/16986468007
- Separate application ID com.cinebarmix.personal.tv.perf, local-only DevTools and batched Window FrameMetrics. No physical test. Instructions: performance/TCL_Q7D_004.md. Earlier APK superseded.

## 48-trial matrix: 003 → 004
Chromium headless, mocked packaged HTTPS origin, one initial render per cell, 24 synthetic navigation events and 48 RAF intervals. Image profile uses 320x480 PNG + 4x CDP CPU throttle. Frame interval is not display presentation, heap excludes native/GPU memory. Long tasks sampled during navigation/tail/favorite/detail/refresh, not cold render. Across 24 matched pairs (>5% directional change): RAF p95: 4 improved / 13 within 5% / 7 regressed; RAF p99: 9 improved / 10 within 5% / 5 regressed; render: 11 improved / 4 within 5% / 9 regressed; D-pad p95: 11 improved / 4 within 5% / 9 regressed. These are descriptive, not statistical significance.
### 1920 × 1080, plain
| Cards | Max mounted | Render ms | D-pad p95 ms | RAF p95 ms | RAF p99 ms | JS heap delta KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 55 → 100 | 29.0 → 32.5 | 1.9 → 1.6 | 33.4 → 33.4 | 50.0 → 33.4 | 62.5 → 60.6 | 0 → 0 |
| 200 | 55 → 55 | 19.6 → 22.3 | 1.6 → 2.4 | 33.4 → 33.4 | 50.0 → 33.4 | 87.9 → 92.8 | 0 → 0 |
| 256 | 55 → 55 | 22.8 → 20.0 | 3.3 → 1.6 | 33.4 → 33.4 | 33.4 → 33.4 | 102.3 → 107.9 | 0 → 0 |
| 500 | 55 → 55 | 28.8 → 24.3 | 1.7 → 1.6 | 33.4 → 33.4 | 33.4 → 33.4 | 159.6 → 166.8 | 0 → 0 |
| 1000 | 55 → 55 | 31.6 → 35.1 | 1.6 → 1.9 | 33.4 → 33.4 | 50.1 → 66.6 | 321.2 → 336.3 | 0 → 0 |
| 10000 | 55 → 55 | 82.5 → 76.8 | 2.6 → 1.9 | 33.4 → 33.4 | 49.9 → 33.4 | 2903.3 → 2981.3 | 2 → 1 |

### 1920 × 1080, images-cpu4
| Cards | Max mounted | Render ms | D-pad p95 ms | RAF p95 ms | RAF p99 ms | JS heap delta KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 55 → 100 | 103.0 → 113.3 | 10.4 → 13.0 | 50.0 → 66.6 | 83.3 → 66.8 | 78.6 → 85.4 | 3 → 3 |
| 200 | 55 → 55 | 91.5 → 120.0 | 15.6 → 13.5 | 66.6 → 50.0 | 83.3 → 83.4 | 111.3 → 120.5 | 5 → 3 |
| 256 | 55 → 55 | 130.3 → 92.2 | 9.3 → 10.7 | 66.6 → 33.4 | 66.7 → 66.6 | 133.8 → 138.3 | 1 → 1 |
| 500 | 55 → 55 | 97.8 → 81.1 | 9.5 → 11.2 | 50.1 → 50.0 | 83.3 → 83.4 | 210.3 → 220.7 | 2 → 1 |
| 1000 | 55 → 55 | 111.4 → 106.4 | 15.4 → 10.9 | 33.4 → 33.4 | 66.6 → 33.4 | 401.7 → 421.1 | 2 → 2 |
| 10000 | 55 → 55 | 282.2 → 266.6 | 10.2 → 11.0 | 50.1 → 50.0 | 83.3 → 66.8 | 3670.6 → 3754.5 | 2 → 2 |

### 3840 × 2160, plain
| Cards | Max mounted | Render ms | D-pad p95 ms | RAF p95 ms | RAF p99 ms | JS heap delta KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 55 → 100 | 24.5 → 29.7 | 1.6 → 2.0 | 83.4 → 83.4 | 99.9 → 116.7 | 53.9 → 60.6 | 2 → 1 |
| 200 | 55 → 55 | 31.1 → 31.1 | 2.8 → 2.0 | 100.0 → 100.0 | 100.1 → 116.7 | 87.9 → 92.8 | 0 → 0 |
| 256 | 55 → 55 | 30.5 → 27.2 | 1.6 → 1.7 | 100.0 → 83.4 | 133.4 → 133.3 | 102.3 → 107.9 | 0 → 0 |
| 500 | 55 → 55 | 39.0 → 44.5 | 1.6 → 1.6 | 83.4 → 100.0 | 150.0 → 150.0 | 159.6 → 166.8 | 0 → 0 |
| 1000 | 55 → 55 | 44.4 → 57.9 | 1.7 → 1.9 | 83.4 → 100.0 | 133.4 → 166.7 | 321.3 → 330.6 | 3 → 0 |
| 10000 | 55 → 55 | 122.9 → 111.9 | 1.5 → 1.4 | 83.4 → 83.4 | 183.3 → 116.7 | 2902.7 → 2985.3 | 1 → 3 |

### 3840 × 2160, images-cpu4
| Cards | Max mounted | Render ms | D-pad p95 ms | RAF p95 ms | RAF p99 ms | JS heap delta KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 55 → 100 | 117.9 → 81.1 | 20.3 → 16.3 | 233.3 → 133.3 | 266.7 → 216.7 | 77.4 → 93.0 | 12 → 2 |
| 200 | 55 → 55 | 119.8 → 85.6 | 14.7 → 14.9 | 133.4 → 199.9 | 216.7 → 216.7 | 96.5 → 126.9 | 3 → 1 |
| 256 | 55 → 55 | 85.0 → 83.6 | 13.9 → 13.8 | 183.3 → 183.3 | 233.4 → 233.4 | 142.8 → 146.0 | 2 → 1 |
| 500 | 55 → 55 | 92.2 → 91.8 | 15.5 → 13.7 | 200.0 → 216.7 | 233.3 → 216.7 | 220.2 → 238.7 | 2 → 2 |
| 1000 | 55 → 55 | 104.6 → 124.4 | 13.6 → 13.4 | 166.7 → 183.3 | 200.0 → 200.0 | 403.4 → 429.4 | 3 → 3 |
| 10000 | 55 → 55 | 333.6 → 259.6 | 18.9 → 13.9 | 183.4 → 216.6 | 216.7 → 233.3 | 3677.8 → 3762.1 | 2 → 4 |

## Stable catalog normalization cache (4K, CPU4)
30 calls per size, warm p95/p99 in ms, same-array identity count.
| Cards | p95 | p99 | Reused calls |
|---:|---:|---:|---:|
| 100 | 3.0 → 0.1 | 10.0 → 0.8 | 0 → 30 |
| 200 | 6.5 → 0.1 | 8.4 → 0.7 | 0 → 30 |
| 1000 | 14.1 → 0.7 | 15.0 → 0.8 | 0 → 30 |
| 10000 | 62.3 → 0.9 | 73.1 → 2.2 | 0 → 30 |
Source replacement, artwork update, alias favorite/history migration on misses and hits, dynamic provider bypass PASS. Cold catalog still O(N). Cache retains one normalized result plus source references; JS heap increase in some cells is a known tradeoff. No native leak conclusion.

## Sidebar traversal + section switching
12 top/bottom traversals, 1000 synthetic cards, click-to-RAF after section content update; not physical OK-to-present latency.
| Width | Profile | Arrow p95 ms | Section p95 ms | Long tasks |
|---:|---|---:|---:|---:|
| 3840 | plain | 1.4 → 1.5 | 184.8 → 253.1 | 6 → 4 |
| 1920 | images-cpu4 | 5.0 → 4.6 | 153.0 → 107.9 | 8 → 8 |
| 1920 | plain | 1.2 → 1.2 | 90.2 → 95.7 | 0 → 0 |
| 3840 | images-cpu4 | 6.3 → 5.9 | 247.3 → 241.8 | 14 → 15 |
Mixed results; no general claim of faster menu.

## Threshold sweep
Initial experiment complete: 4K CPU4 100/160 favored partial by RAF p95; 200 favored window. Revised isolated sweep (3 repeated initial renders, 24 input events per mode/size) below; threshold 200 is a provisional compromise, not a proven optimal hardware threshold. Some cells favor the 003 threshold 100; verify on TCL.
### 3840, plain
| Cards | Partial/window render p50 ms | Partial/window RAF p95 ms | Partial/window RAF p99 ms |
|---:|---:|---:|---:|
| 100 | 11.8 / 10.8 | 83.4 / 83.4 | 150.0 / 100.0 |
| 160 | 15.6 / 10.9 | 83.4 / 83.4 | 150.0 / 83.4 |
| 200 | 16.0 / 13.1 | 83.4 / 83.4 | 83.5 / 83.5 |
| 256 | 20.5 / 12.4 | 83.4 / 83.4 | 83.4 / 83.4 |
| 320 | 26.6 / 16.1 | 83.4 / 100.0 | 83.4 / 166.6 |
| 500 | 31.1 / 16.8 | 83.4 / 100.0 | 83.4 / 150.0 |

### 1920, images-cpu4
| Cards | Partial/window render p50 ms | Partial/window RAF p95 ms | Partial/window RAF p99 ms |
|---:|---:|---:|---:|
| 100 | 47.7 / 31.0 | 49.9 / 33.4 | 50.1 / 50.0 |
| 160 | 47.7 / 29.6 | 33.4 / 33.4 | 50.0 / 33.4 |
| 200 | 44.9 / 36.5 | 50.0 / 33.4 | 50.0 / 33.4 |
| 256 | 86.3 / 51.5 | 33.4 / 33.4 | 50.0 / 49.9 |
| 320 | 68.9 / 31.8 | 33.4 / 33.4 | 50.1 / 33.4 |
| 500 | 87.0 / 34.7 | 50.0 / 33.4 | 66.6 / 33.4 |

### 1920, plain
| Cards | Partial/window render p50 ms | Partial/window RAF p95 ms | Partial/window RAF p99 ms |
|---:|---:|---:|---:|
| 100 | 8.7 / 11.9 | 33.4 / 33.4 | 50.0 / 50.0 |
| 160 | 10.5 / 11.5 | 33.4 / 33.4 | 33.4 / 50.0 |
| 200 | 13.2 / 11.5 | 33.4 / 33.4 | 33.5 / 49.9 |
| 256 | 12.0 / 10.8 | 33.4 / 33.4 | 33.4 / 50.1 |
| 320 | 21.7 / 10.4 | 33.4 / 33.4 | 50.0 / 33.5 |
| 500 | 19.9 / 11.1 | 33.4 / 33.4 | 33.4 / 33.4 |

### 3840, images-cpu4
| Cards | Partial/window render p50 ms | Partial/window RAF p95 ms | Partial/window RAF p99 ms |
|---:|---:|---:|---:|
| 100 | 37.3 / 44.1 | 166.7 / 100.1 | 166.8 / 166.7 |
| 160 | 49.9 / 38.1 | 150.0 / 100.1 | 166.7 / 166.7 |
| 200 | 43.7 / 33.4 | 100.1 / 100.0 | 183.3 / 183.4 |
| 256 | 68.0 / 38.4 | 100.1 / 166.7 | 183.3 / 199.9 |
| 320 | 61.8 / 39.6 | 149.9 / 116.7 | 183.3 / 183.4 |
| 500 | 82.0 / 61.5 | 100.1 / 133.3 | 166.7 / 200.0 |

## Artwork/GPU
Final trace shows all visible images eventually loaded, first/tail screenshot pixels identical at Full HD and 4K (0 changed pixels in each of four paired comparisons). Trace is not a physical GPU profile; durations may overlap. 
| Width | Initial visible image completion ms | Tail ms | Return ms | Decode event total ms | Raster total ms | Composite event p95 ms |
|---:|---:|---:|---:|---:|---:|---:|
| 3840 | 397.2 → 440.0 | 237.1 → 238.4 | 346.7 → 362.2 | 98.7 → 108.4 | 1928.3 → 1877.3 | 2.02 → 1.51 |
| 1920 | 212.2 → 198.3 | 120.1 → 165.1 | 116.7 → 151.9 | 94.7 → 106.5 | 433.9 → 489.6 | 0.98 → 1.84 |
No reliable improvement in image decode cost; no resolution reduction or effect removal. Use physical Perfetto/DevTools per diagnostic instructions.

## Gates / limitations
Functional and packaged-origin QA PASS, 48 matrix trials preserve logical counts/focus/favorites/detail/scroll; horizontal shelf/resize QA PASS; unchanged catalog nodes reused. All >=200 test catalogs retain max 55 mounted cards. At 100 partial mode keeps 100 lightweight shells by design. At 4K CPU4 100 cards RAF p95 233.3 → 133.3 and long tasks 12 → 2, but 10000 RAF p95 183.4 → 216.6, p99 216.7 → 233.3; regression remains. Several smaller cases also regress; no "NO REGRESSIONS" performance certification. 60 FPS (16.67 ms) not demonstrated. Independent reviewer may selectively adopt stable-catalog cache after hardware verification; do not merge entire experiment blindly. Physical video playback, compositor and memory acceptance open. No auto-merge.
