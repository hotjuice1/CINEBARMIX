# HANDOFF 005 — section switching, measured candidate

Owner baseline: 7ac0c797b486fd2f46c2585ab49e00f0d5a330a4
Runtime: 081153df8bfc1a48345ede6ccc0693be1a4ae843
Benchmark: e30b294901715c89e584b7398e0dc142a78cd523
Provider QA: f96f3607f62580bab11e33dcce9922edcd54aae9
Owner at final check: 7ac0c797b486fd2f46c2585ab49e00f0d5a330a4; main: 56086ee02d8639790f9816817f28fb75d91e8b08. No writes to either.
Branch: performance/tv-optimization.

## Implementation
Bounded detached-screen LRU (3 entries / 2400 element nodes / 220 poster shells) for unfiltered default Home, Movies, Popular, New, Favorites and History. Dynamic providers, search, settings, active filters, playback excluded. Validity: normalized catalog identity, viewport, hero, year, favorite/history membership, source status, artwork revision and 4K. On restore reuse existing DOM and virtual state, reattach observers, rebuild lightweight filter picker, reset scroll as existing navigation behavior. Provider refresh coalesced with 250ms quiet period, 1500ms age cap when not blocked; navigation consumes current data and cancels redundant refresh. Provider parsing itself remains synchronous. No speculative offscreen screen construction: risk of competing for the main thread; not measured. CSS and animations unchanged. Prior owner single RAF, delayed filters, sort cache retained.

## CI
- Corrected matrix PASS 4/4: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49780471801
- 100 actual transitions per variant/profile, 800 total; baseline and candidate 400 each. Initial run 49780316255 had runner APT 403 and four no-op selections between batches; excluded from final measurements.
- Functional + packaged-origin QA passed within matrix.
- Provider refresh/invalidation PASS: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49780832797
- Android TV emulator workflow copied from owner, launched: https://github.com/hotjuice1/CINEBARMIX/actions/runs/49780123740 ; status at publication in_progress, conclusion not available. No emulator performance or physical TCL Q7D claim.

## Results (ms)
Chromium headless, mocked packaged HTTPS origin, 1000 synthetic catalog additions, 30 favorites, 20 history entries; plain and image+4x CDP CPU throttle. 100 switches each, 5 first-visit and 95 repeat; 68 candidate hits each. Section latency is synthetic click to subsequent RAF after section DOM update, not physical OK-to-present; reaction is synchronous click-handler duration; RAF interval is not display FPS. Long tasks sampled during transition loops. Single runner per profile, no significance claim.

| Width | Profile | p50 | p95 | p99 | Max | Long tasks |
|---:|---|---:|---:|---:|---:|---:|
| 1920 | plain | 50.6 → 55.7 | 77.0 → 71.0 | 87.1 → 75.0 | 88.1 → 86.3 | 0 → 0 |
| 1920 | images-cpu4 | 153.9 → 120.4 | 242.2 → 170.3 | 286.5 → 210.8 | 314.2 → 219.4 | 102 → 88 |
| 3840 | plain | 209.9 → 204.6 | 287.3 → 285.1 | 352.7 → 305.9 | 358.0 → 313.1 | 24 → 18 |
| 3840 | images-cpu4 | 297.2 → 282.3 | 533.6 → 432.4 | 643.7 → 512.1 | 670.1 → 525.8 | 176 → 135 |

| Width | Profile | Handler p95 | First-visit p95 | Repeat p95 | Hit p50/p95 | RAF p95 | Hits |
|---:|---|---:|---:|---:|---:|---:|
| 1920 | plain | 1.2 → 1.3 | 61.7 → 53.5 | 77.5 → 71.0 | 57.2 / 71.0 | 50.0 → 33.4 | 68 |
| 1920 | images-cpu4 | 8.7 → 5.3 | 223.0 → 164.7 | 270.2 → 181.7 | 120.4 / 170.3 | 166.7 → 133.3 | 68 |
| 3840 | plain | 2.6 → 1.8 | 266.8 → 239.6 | 289.0 → 294.8 | 206.9 / 294.8 | 166.6 → 183.3 | 68 |
| 3840 | images-cpu4 | 8.6 → 8.7 | 411.6 → 407.9 | 544.3 → 436.0 | 277.1 / 436.0 | 333.3 → 283.4 | 68 |

All 4 profiles improve overall section p95/p99 and max. FHD normal p50 worsens, ordinary 4K repeat p95 and RAF p95/p99 worsen; no universal speedup or stable 60 FPS. Only FHD plain meets 100ms section p95 target. No profile achieves cache-hit p95 <=50ms. Handler p95 <50ms is not physical remote response proof. Cold n=5 is descriptive only. 4K+CPU4 max 670.1→525.8ms, p95 533.6→432.4ms, long tasks 176→135; main problem not fully solved.

## Memory
JS heap used after forced GC, KiB; excludes decoded images, native/renderer/GPU memory. Candidate increases final JS heap slightly relative to baseline. Warm snapshots from 20–100 transitions approximately plateau; not long-duration leak certification.

| Width | Profile | Final heap before→after | Candidate 20→100 | Peak cached screens/nodes/posters |
|---:|---|---:|---:|---:|
| 1920 | plain | 2277.1 → 2322.2 | 2305.2 → 2322.2 | 3/1677/220 |
| 1920 | images-cpu4 | 2388.6 → 2445.0 | 2413.7 → 2445.0 | 3/1713/220 |
| 3840 | plain | 2274.1 → 2324.1 | 2309.4 → 2324.1 | 3/1677/220 |
| 3840 | images-cpu4 | 2388.6 → 2440.9 | 2428.2 → 2440.9 | 3/1713/220 |

## Functional checks
All profiles verify active nav and focus, home/favorite node identity reuse, favorites add/remove, history membership, filters/reset, catalog replacement, detail open/Back restoration, bounds/no JS page errors. Separate test verifies coalescing two provider updates, deferral during input, stale screen rejection, blocking refresh while filter open and resuming afterward. See raw JSON. Actual stream playback not certified by this test.

## Integration decision
Candidate only; do not merge blindly. Preserve owner changes after baseline. Repeated screen reuse has measurable tail latency benefit but misses P0 in 4K, normal 4K RAF regression remains. On real TCL collect input-to-present, Blink style/layout/paint/raster/composite and PSS/native/graphics over long soak; distinguish DOM creation from compositor cost and animation overhead without design change. No physical test or stable 60FPS claim. No automated merge. 
