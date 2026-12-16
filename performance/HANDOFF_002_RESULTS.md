# HANDOFF 002 — FINAL MEASURED RESULTS

Code SHA: 4fae2f226e19440a7fdadb209c96782c68e02aa8
Baseline: 36d11a54119b0891924892ea44212848e35d7d28
Branch: performance/tv-optimization
CI: PASS — https://github.com/hotjuice1/CINEBARMIX/actions/runs/49771324678
Raw results: performance/catalog-browser-results.json
Structural test: performance/catalog-structure.cjs

## Implemented
Partial card-content virtualization on packaged TV (>=100 cards, first 24 + viewport overscan; synchronous materialization on focus/pointer); stable card shells, focus keys, artwork rules. In-place hero updates reuse existing catalog DOM. Adjacent same-row horizontal navigation bypasses full controls scan. No CSS/head changes; full browser functional QA and packaged-origin benchmark passed.

## Measured Before/After
Headless Chromium, mock provider network, synthetic unavailable cards without posters. One render observation per cell; 30 synthetic D-pad events per variant/viewport/size (600 total). Settled DOM count is inside #content after two RAFs. Render is synchronous render + layout in ms. Navigation is JS handler + forced layout p95 in ms, not end-to-end remote latency. RAF p95 is sampled inter-RAF interval, not actual GPU/display FPS. Heap is JS heap delta after forced GC in KiB, not total process/GPU memory. Long tasks counted during navigation only.

| Cards | Settled DOM | Render ms | D-pad p95 ms | RAF p95 ms | Heap KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|
| 100 | 1003 → 403 | 32.7 → 29.5 | 3.8 → 2.2 | 33.4 → 33.4 | 51.3 → 38.1 | 0 → 0 |
| 500 | 5003 → 1203 | 106.1 → 42.6 | 7.9 → 4.6 | 33.4 → 33.4 | 239.9 → 179.8 | 0 → 0 |
| 1000 | 10003 → 2203 | 112.6 → 60.2 | 10.8 → 6.4 | 33.3 → 33.3 | 594.9 → 423.8 | 0 → 0 |
| 2000 | 20003 → 4203 | 270.0 → 106.3 | 25.4 → 10.5 | 33.3 → 33.3 | 1019.5 → 827.2 | 1 → 0 |
| 5000 | 50003 → 10203 | 704.3 → 255.7 | 93.1 → 44.7 | 33.4 → 33.4 | 2889.9 → 2030.4 | 14 → 2 |

Above: 1920x1080.

| Cards | Settled DOM | Render ms | D-pad p95 ms | RAF p95 ms | Heap KiB | Long tasks |
|---:|---:|---:|---:|---:|---:|---:|
| 100 | 1003 → 403 | 34.1 → 21.4 | 3.0 → 2.8 | 83.4 → 100.0 | 51.2 → 38.6 | 0 → 1 |
| 500 | 5003 → 1203 | 106.5 → 44.3 | 8.5 → 6.1 | 100.0 → 83.4 | 239.9 → 179.9 | 0 → 0 |
| 1000 | 10003 → 2203 | 184.0 → 84.5 | 14.1 → 9.4 | 83.4 → 83.4 | 598.7 → 423.9 | 0 → 0 |
| 2000 | 20003 → 4203 | 390.0 → 145.4 | 23.1 → 15.5 | 83.4 → 83.4 | 1172.4 → 827.2 | 1 → 0 |
| 5000 | 50003 → 10203 | 629.8 → 338.3 | 100.7 → 25.0 | 83.4 → 100.0 | 2744.6 → 2030.2 | 30 → 1 |

Above: 3840x2160.

5000 cards at 4K: settled DOM -79.6%; render -46.3%; navigation handler/layout p95 -75.2%; JS heap delta -26.0%; navigation long tasks 30 → 1. At 1080p render -63.7%. No stable RAF interval improvement: 4K 5000 p95 83.4 → 100.0 ms; 4K 100-card long tasks 0 → 1, so physical frame pacing remains an open gate.

Hero switching: 1080p 13.0 → 0.5 ms; 4K 10.9 → 0.7 ms. Existing poster DOM identity preserved after, not before. Banner selection and focus PASS.
All 20 catalog trials: expected poster count, no missing visible metadata after settling, last-card materialization, opening details, return focus and scroll delta 0 px PASS. No page errors.

## Integration / remaining work
Review and cherry-pick code commit selectively, not a blind merge or overwrite; keep owner branch newer QA files. Owner advanced independently to 473209e1ad922fd064ddf15254d9eff8958723d6 after start (QA/workflows only, runtime unchanged at inspection). Branch-only workflow can remain experimental rather than be copied to owner. No protected-branch writes by performance engineer.

Partial virtualization only: shells remain O(N), hydrated content stays mounted until next full render. Vertical D-pad is still O(N); general keyed reuse across full catalog renders is not implemented. Next: bounded recycling with logical indices and focus restoration; exact spatial navigation indexing; repeated controlled measurements including real artwork; Perfetto/GPU trace on TCL Q7D before touching Liquid Glass. CSS unchanged is not pixel-level visual certification. No physical TV, GPU/RAM, frame pacing, or 4K playback certification; no claim of stable 60 FPS. Test on actual TV before release.
