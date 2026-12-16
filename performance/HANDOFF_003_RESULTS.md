# HANDOFF 003 — verified windowed catalog results

Baseline: f31fa4d7008053613b3218ed6edb0999440d8510
Runtime code: 55f53b00b6ce73636c19d04707dcd25dce148595
Layout QA code: ee88ab64f0016ae94e1f2c8cd016ca91fdafa37a
Branch: performance/tv-optimization
Matrix CI: PASS 4/4 — https://github.com/hotjuice1/CINEBARMIX/actions/runs/49772894676
Layout/resize CI: PASS — https://github.com/hotjuice1/CINEBARMIX/actions/runs/49773197726
Raw evidence: performance/window-browser-results.json

## Result
Windowed DOM on packaged TV for >=100 cards and >=1000px viewport; bounded mounted cards, logical horizontal/vertical index navigation, offscreen release, observer cleanup, keyed reuse of unchanged mounted cards on non-reset refresh. CSS/head unchanged. Existing smaller/nonpackaged rendering preserved. Actual card metadata and catalog array remain O(N); same-shelf D-pad target arithmetic O(1), bounded mount/position work; cross-shelf spatial fallback. No change to owner-only/web-prototype or main by this engineer.

## Measurements
48 catalog trials (24 matched pairs); 24 navigation events per trial; 48 sampled RAF intervals per trial. 6 sizes × 2 widths × 2 profiles × 2 variants. Chromium headless, mocked packaged HTTPS origin and synthetic PNG (320×480), 4× CDP CPU throttle for images-cpu4. One render observation per cell; not a statistically replicated physical-TV study. DOM counts inside #content after settling; max mounted during tested navigation. JS heap delta after forced GC excludes native/graphics memory. RAF p95/p99 are inter-callback intervals, not display frame presentation. D-pad p95 includes handler + forced layout, not physical input-to-present latency. Long tasks sampled during navigation, tail/favorite/detail/refresh.

### 1920 × 1080, plain

| Cards | DOM | Max mounted | Render ms | D-pad p95 ms | RAF p95 ms | RAF p99 ms | JS heap delta KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 403 → 404 | 100 → 55 | 23.9 → 24.5 | 3.1 → 2.1 | 33.4 → 33.4 | 50.1 → 33.4 | 53.5 → 62.5 | 1 → 0 |
| 500 | 1203 → 404 | 500 → 55 | 57.9 → 34.9 | 7.6 → 1.6 | 33.4 → 33.4 | 33.4 → 50.0 | 198.3 → 159.6 | 1 → 0 |
| 1000 | 2203 → 404 | 1000 → 55 | 96.1 → 35.6 | 11.8 → 1.6 | 33.4 → 33.4 | 66.6 → 50.0 | 446.1 → 321.3 | 2 → 0 |
| 2000 | 4203 → 404 | 2000 → 55 | 150.2 → 54.6 | 27.0 → 2.1 | 50.1 → 50.0 | 66.7 → 50.1 | 790.9 → 586.8 | 3 → 0 |
| 5000 | 10203 → 404 | 5000 → 55 | 354.2 → 88.3 | 40.1 → 1.4 | 66.8 → 33.5 | 166.6 → 83.2 | 2087.5 → 1477.8 | 16 → 1 |
| 10000 | 20203 → 404 | 10000 → 55 | 715.8 → 106.4 | 75.7 → 1.7 | 133.3 → 49.9 | 350.0 → 50.0 | 4087.1 → 2900.1 | 39 → 2 |

### 1920 × 1080, images-cpu4

| Cards | DOM | Max mounted | Render ms | D-pad p95 ms | RAF p95 ms | RAF p99 ms | JS heap delta KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 418 → 419 | 100 → 55 | 100.2 → 109.5 | 20.4 → 16.0 | 66.8 → 66.7 | 83.4 → 116.6 | 73.2 → 82.3 | 2 → 3 |
| 500 | 1218 → 419 | 500 → 55 | 214.6 → 141.2 | 35.4 → 16.7 | 83.4 → 50.0 | 100.0 → 116.7 | 261.1 → 210.5 | 16 → 2 |
| 1000 | 2218 → 419 | 1000 → 55 | 237.1 → 136.2 | 48.7 → 15.0 | 100.0 → 66.7 | 133.3 → 83.3 | 528.2 → 397.1 | 27 → 4 |
| 2000 | 4218 → 419 | 2000 → 55 | 458.2 → 157.3 | 80.8 → 13.0 | 166.7 → 66.6 | 200.0 → 66.7 | 946.7 → 743.2 | 42 → 3 |
| 5000 | 10218 → 419 | 5000 → 55 | 1259.3 → 217.4 | 209.1 → 11.5 | 333.4 → 50.0 | 716.6 → 66.7 | 2457.5 → 1866.0 | 58 → 2 |
| 10000 | 20218 → 419 | 10000 → 55 | 2282.7 → 291.0 | 397.8 → 13.0 | 666.6 → 66.7 | 1166.7 → 66.8 | 4837.1 → 3673.3 | 58 → 2 |

### 3840 × 2160, plain

| Cards | DOM | Max mounted | Render ms | D-pad p95 ms | RAF p95 ms | RAF p99 ms | JS heap delta KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 403 → 404 | 100 → 55 | 24.1 → 69.7 | 4.2 → 2.3 | 133.4 → 100.0 | 166.7 → 183.4 | 53.8 → 62.5 | 1 → 0 |
| 500 | 1203 → 404 | 500 → 55 | 34.0 → 33.5 | 7.2 → 1.5 | 100.0 → 99.9 | 100.0 → 100.0 | 193.5 → 159.6 | 1 → 0 |
| 1000 | 2203 → 404 | 1000 → 55 | 86.3 → 44.0 | 10.3 → 1.6 | 100.0 → 100.0 | 133.3 → 133.4 | 446.1 → 321.3 | 3 → 0 |
| 2000 | 4203 → 404 | 2000 → 55 | 97.2 → 57.7 | 15.2 → 1.6 | 99.9 → 100.0 | 133.3 → 166.6 | 833.1 → 580.8 | 2 → 0 |
| 5000 | 10203 → 404 | 5000 → 55 | 341.4 → 42.5 | 55.6 → 1.6 | 100.1 → 83.4 | 166.6 → 150.0 | 1957.3 → 1479.5 | 8 → 0 |
| 10000 | 20203 → 404 | 10000 → 55 | 560.5 → 132.6 | 43.0 → 1.6 | 133.3 → 116.5 | 249.9 → 150.1 | 4081.7 → 2903.7 | 36 → 1 |

### 3840 × 2160, images-cpu4

| Cards | DOM | Max mounted | Render ms | D-pad p95 ms | RAF p95 ms | RAF p99 ms | JS heap delta KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 100 | 418 → 419 | 100 → 55 | 149.5 → 175.8 | 35.5 → 19.4 | 216.6 → 166.7 | 366.6 → 216.7 | 68.4 → 78.4 | 10 → 1 |
| 500 | 1218 → 419 | 500 → 55 | 225.1 → 128.8 | 33.8 → 14.3 | 166.6 → 183.2 | 183.4 → 216.6 | 261.1 → 210.2 | 8 → 5 |
| 1000 | 2218 → 419 | 1000 → 55 | 219.9 → 127.4 | 49.5 → 12.2 | 199.9 → 116.8 | 216.6 → 200.0 | 528.8 → 397.9 | 24 → 4 |
| 2000 | 4218 → 419 | 2000 → 55 | 436.8 → 174.8 | 87.4 → 12.7 | 200.0 → 116.8 | 216.8 → 216.7 | 946.7 → 742.9 | 39 → 2 |
| 5000 | 10218 → 419 | 5000 → 55 | 1012.4 → 187.6 | 134.2 → 14.4 | 316.7 → 133.4 | 533.3 → 199.9 | 2434.5 → 1866.2 | 58 → 2 |
| 10000 | 20218 → 419 | 10000 → 55 | 1775.0 → 302.9 | 292.6 → 12.8 | 583.3 → 183.3 | 966.6 → 200.0 | 4846.1 → 3669.6 | 58 → 3 |

## Regression evidence
All 48 trials passed logical count, last-card focus, favorite toggle, details open/Back, scroll restoration (0px), geometry checks and no JS page errors. All 24 candidate trials retained the focused DOM node across unchanged refresh. 55 max mounted cards in all candidate trials, 404 settled DOM plain / 419 with images. Separate horizontal shelves 1001 → 14 mounted cards, last-card movement/return and resize PASS at both widths. Horizontal scroll extent delta 12px at Full HD over ~258k px, exact in 4K. First and last card geometry within test tolerance; slight cumulative vertical geometry drift (Full HD 10000 ~24px over ~870k px); not pixel-perfect proof. Existing HTTP functional and packaged-origin QA passed.

## Limitations / negative results
Some small catalogs (100) have higher single-render time or heap due to window setup. Some RAF p95/p99 cells regress or are unchanged; no claim of all-metric improvement. 4K + images/CPU4 at 10000: RAF p95 583.3 → 183.3 ms, p99 966.6 → 200.0 ms; still far from 16.67ms. Full HD + images/CPU4 at 10000: 666.6 → 66.7 ms, p99 1166.7 → 66.8 ms. No physical TCL Q7D or GPU trace, native memory or actual 4K playback certification. GPU effects unchanged. Test actual device and visual motion before release. See performance/GPU_ACCEPTANCE_003.md. Repeated measurements required to establish small-catalog threshold and frame-pacing regressions.

## Integration
Review runtime diff against pinned baseline, preserve owner changes; integrate only after independent review and physical acceptance. Performance-specific workflows/tests may remain isolated. No auto-merge.
