# HANDOFF 004 — experimental runtime + diagnostic APK
Baseline 14ca9cbcff2630642bcdff8e8274f808be48d815; branch performance/tv-optimization. No CSS change.
- Candidate threshold 256, not yet established optimum. 100–255 packaged catalogs retain HANDOFF 002 partial content materialization, exact unchanged grid reuse and logical same-grid vertical D-pad. >=256 retains HANDOFF 003 bounded windows.
- Read window geometry in one phase, skip unchanged window ranges; avoid repeat nav state/lens reads, redundant scroll writes and observing cards without image URLs.
- At most three new poster loads started per RAF on packaged TV; no image resizing, quality reduction or CSS effect changes. Actual decode/GPU cost not yet isolated.
- Browser comparison directly against 003: Full HD/4K, normal and CPU4+images, 100/200/256/500/1000/10000. Diagnostic APK separate application ID com.cinebarmix.personal.tv.perf, local DevTools debugging, batched native Window FrameMetrics. No telemetry upload. Debug signing only; separate app data.
- Browser and build CI pending; hardware acceptance remains open. See performance/TCL_Q7D_004.md.
