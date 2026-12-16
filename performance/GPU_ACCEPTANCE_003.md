# TCL Q7D — Liquid Glass / frame pacing acceptance
No GPU effect disabled or changed. Browser CPU throttling does not emulate TCL GPU, video decoder, memory bandwidth or display refresh. Headless RAF intervals are an engineering proxy, not actual presented frames.

1. Compare APK baseline and candidate on TCL Q7D, same WebView/firmware, cache, resolution/refresh, catalog, temperature. Record repeated D-pad up/down, long horizontal jumps, OK section change, poster scrolling, video overlay.
2. Capture Android WebView Perfetto trace (android_webview.timeline, android_webview, blink, cc, v8, interactions) and FrameTimeline/SurfaceFlinger tracks. Separate renderer main-thread delay, raster/compositor and actual display jank.
3. Inspect Chrome DevTools Paint Flashing, Layer Borders and Performance/Layers for the sidebar backdrop-filter, animated lens and card shadows. Test changes only when trace confirms bottleneck; compare screenshots and animation frames. Avoid blanket will-change on every card or disabling blur.
4. Collect process PSS/native/graphics memory as well as JS heap; compare after repeated scrolling and media open/close; confirm release of detached nodes and decoded image surfaces.
5. Acceptance: compare frame p50/p95/p99, missed vsync, jank rate and actual input-to-present latency, not just JS handler duration. At 60Hz target 16.67ms frame budget. Actual hardware remains untested.

Official references:
- https://developer.android.com/develop/ui/views/layout/webapps/trace-webview
- https://developer.android.com/topic/performance/issues/render
- https://developer.chrome.com/docs/devtools/rendering/performance
- https://developer.android.com/develop/ui/views/layout/webapps/manage-webview-memory
