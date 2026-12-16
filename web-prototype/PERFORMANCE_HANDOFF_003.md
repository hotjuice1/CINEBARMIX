# HANDOFF 003 — windowed catalog experiment
Base: f31fa4d7008053613b3218ed6edb0999440d8510. All writes only to performance/tv-optimization.
- Windowed rendering for packaged TV (>=100 cards, viewport >=1000). Both vertical grids and horizontal home shelves retain a logical array/index and spacer geometry; only visible plus overscan tiles and focused tile are mounted. Offscreen tiles released and image observers removed; overlapping tiles remain same DOM nodes. Non-packaged/small lists use existing renderer.
- Unchanged mounted cards reused across same-view refresh by stable ID + exact film data comparison; changed/removed cards rebuilt/released. View resets retain old behavior.
- D-pad within virtual grid uses logical row/column index; cross-shelf uses existing spatial fallback over bounded mounted controls. Focus key lookup, favorite removal and playback Back use logical index.
- CSS/head untouched; virtual position calculated from real CSS grid probe. Physical TV visual/scroll acceptance required. Layout/resize and horizontal shelves need dedicated QA.
- Syntax parsed successfully. CI matrix: Full HD / 4K, normal and image+4x CPU throttle, 100/500/1000/2000/5000/10000; synthetic PNG and network fixtures, actual Chromium; measures DOM, render/layout, heap delta after GC, input-to-RAF, RAF intervals, long tasks and focus/scroll. RAF is not actual GPU/display FPS. Results not yet available at publication.
- GPU effects unchanged; profile on TCL Q7D with Perfetto and actual WebView. No hardware FPS claim. Do not integrate until matrix and physical focus/layout checks pass.
