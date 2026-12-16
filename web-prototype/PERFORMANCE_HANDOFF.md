# CINEBARMIX — Performance handoff (2026-12-16)

Status: EXPERIMENTAL / review required. Design lock. Owner branch and main are read-only.
Baseline: `9bac091eacf89cf28109249ba6adea1e7ffa053a` (owner-side navigation optimization, direct descendant of initial inspected `c63ab6f220be575623260890ce6f445ae44a5295`).
Work is isolated on `performance/tv-optimization`. No merge or PR to owner branch.

## Implemented in this branch
- Navigation generation guard: invalidates stale double-requestAnimationFrame callbacks even when a rapid A → B → A sequence returns to the same section. Prevents repeated full render for an obsolete request, preserves current focus and existing animation.
- Skip capturing old grid scroll offsets when resetScroll=true, because finish() never uses them in that case. No CSS, markup, provider, player, network, or Android wrapper changes.
- Reproducible mocked scheduler regression test: `node web-prototype/qa/navigation-perf.cjs` (full baseline commit must be present in checkout). Actual syncNav extracted from before/after source, not a separately rewritten approximation.

## New branch experiment: actual measured operation counts
Test executed in JavaScript with mock DOM/RAF, same source function and controlled queue.
| Scenario | Before | After |
|---|---:|---:|
| Films → Settings → Films before RAF flush, render calls | 2 | 1 |
| Single change to Search | 1 | 1 |
| Re-select Search with no filters | 0 | 0 |
| Search focus restoration | PASS | PASS |
| HTML head byte-for-byte identical as decoded text | PASS | PASS |

This is 50% fewer full render calls in the specified synthetic burst, NOT a measured 50% frame-time gain. No timing claims for grid scroll optimization. Browser functional regression, visual regression and physical TCL Q7D profiling are NOT yet run for this candidate. Existing owner CI only triggers on owner branch. Do not treat this commit as production-ready solely from mocked test.

## Historical owner CI benchmark (not attributed to this branch)
2000 synthetic films + 17 base entries; Playwright headless Chromium; p95 milliseconds, 12 samples per scenario (with 12 samples p95 is the maximum); different CI jobs, not paired runs on physical TV.

Before `354a2a00602c9146b00717764117f0cf8f7e68d9`: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49768112189
After `b60431f0537ab8d77c66c5e0ac4ea0b5e1614802`: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49768534017
Latest inspected owner `9bac091eacf89cf28109249ba6adea1e7ffa053a`: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49769826326

| Viewport | Metric | Before | After | Latest owner |
|---|---|---:|---:|---:|
| 1920x1080 | catalog | 7.1 | 5.0 | 7.8 |
| 1920x1080 | search_exact | 127.4 | 10.3 | 12.5 |
| 1920x1080 | search_typo | 141.5 | 16.1 | 15.1 |
| 1920x1080 | search_miss | 110.1 | 4.8 | 8.5 |
| 3840x2160 | catalog | 6.4 | 5.0 | 7.3 |
| 3840x2160 | search_exact | 127.3 | 11.3 | 11.7 |
| 3840x2160 | search_typo | 149.8 | 14.6 | 15.2 |
| 3840x2160 | search_miss | 109.2 | 4.7 | 6.1 |

Historical improvements belong to owner implementation: precomputed search/query index, bounded edit-distance cache, lazy poster jobs, batched DOM insertion, horizontal navigation fast path, reduced playback UI writes, settings catalog skip, reduced redundant sidebar writes. Do not duplicate or cherry-pick those as new changes. Latest owner functional QA PASS; original inspected APK CI PASS https://github.com/hotjuice1/CINEBARMIX/actions/runs/49769336600.

## P0 technical recommendations, ordered
1. Measure real packaged WebView: compare same APK configuration, same catalog/fixtures and warmed cache; Perfetto FrameTimeline where supported, adb shell dumpsys gfxinfo <package> framestats (may not fully capture WebView surface), Chrome DevTools trace if debug enabled. Record device firmware, WebView version, refresh rate, actual viewport, thermal state and build SHA. Use 30+ repeated remote inputs including top-to-bottom OK; distinguish input-to-visible-frame from JS handler duration. Record p50/p95/p99, missed vsync, long tasks and layout/paint/composite.
2. Avoid entire catalog rebuild for banner or unrelated state changes; introduce keyed section-level reconciliation with stable focus keys and stable row scroll positions. Profile before modifying. Keep visual design.
3. Virtualize long catalog shelves with overscan, stable dimensions and logical index-based remote navigation; mount target before focus, preserve favorites, Back restoration, row scroll and search results; do not just truncate lists or use content-visibility without testing focus/geometry. Test 100/500/1000/2000 records and real provider data.
4. Batch DOM reads before writes, avoid scanning all poster bounds for vertical D-pad on large catalogs; index visible rows and cache geometry with resize and content invalidation. Do not hide offscreen controls in a way that breaks D-pad.
5. GPU: manifest already declares hardwareAccelerated=true. Liquid Glass uses backdrop-filter, shadows and animated lens; preserve all visual effects. Use trace to identify expensive repaint surfaces; experiment with bounded compositor layers and static cached blur only if pixel/animated equivalence is demonstrated. Do not force layers on every card or disable blur.
6. RAM: profile decoded image memory and renderer PSS, not JS heap alone. Inspect artwork cache size and observer lifetimes; compare memory after repeated navigation and playback cycles; use bounded LRU where proven beneficial.
7. 4K video: verify actual decoded width/height, codec and hardware decoder using device media diagnostics where available; record dropped/total frames via HTMLVideoElement.getVideoPlaybackQuality where accessible, buffering and A/V sync. Cross-origin RUTUBE iframe quality cannot be assumed from outer page; use provider-approved diagnostics. No 4K hardware playback certification yet.

## Integration gates
- On candidate checkout, run node web-prototype/qa/navigation-perf.cjs; install pinned Playwright as existing CI does, run tv-functional.cjs and performance.cjs, then compare screenshots at 1080p/4K and actual packaged TV UI. Existing functional test uses HTTP tv=1, which does not satisfy isPackagedTv() (HTTPS appassets.androidplatform.net:8765), so add packaged-origin route fixture or real APK tests for this path.
- Compare baseline/candidate on same device; stable 60 FPS target at 60Hz, 16.67ms frame budget, input-to-visible-frame p95 target <=50ms; no focus, scroll, filter, favorite or player regressions. Targets are not current measurements.
- Main developer reviews diff and integrates only after gates, without overwriting newer owner work. No automatic merge, rebase or release.
