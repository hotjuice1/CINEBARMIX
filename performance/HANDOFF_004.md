# HANDOFF 004 — revised candidate
Baseline 14ca9cbcff2630642bcdff8e8274f808be48d815; branch performance/tv-optimization. No CSS change.
- Initial experiment (98945adb) tested threshold 256 and 3 poster starts per RAF. Trace showed delayed visible poster completion and increased decode/raster work; frame-batching rejected and removed. Empty URL early exit retained.
- Isolated threshold sweep of 100/160/200/256/320/500 was mixed; 4K + CPU4 favored partial mode for frame pacing at 100–160 and window at 200. Provisional threshold 200, pending revalidation; not a universal optimum.
- Preserve HANDOFF 002 partial content materialization + unchanged small-grid reuse and logical same-grid vertical D-pad at 100–199; HANDOFF 003 bounded windows at >=200.
- Batch geometry reads; skip unchanged ranges and repeat nav lens state, avoid redundant scroll writes.
- Cache one normalized built-in catalog across repeated renders, invalidating on source replacement/film identity or artwork revision; dynamic provider catalogs bypass cache. Alias migration remains on hits. Extra retained JS records are a memory tradeoff, measure before hardware adoption.
- Diagnostic APK separate package ID, local DevTools/Window FrameMetrics, no upload. Final CI matrix, threshold/menu, image trace and layout checks re-run. Physical acceptance open.
