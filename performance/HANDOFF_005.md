# HANDOFF 005 — bounded visited-screen reuse (candidate)
Owner base 7ac0c797b486fd2f46c2585ab49e00f0d5a330a4. No owner/main writes. Retains previous performance evidence as tree.
- Cache up to 3 detached default screens, combined 2400 element nodes/220 mounted posters. Only clean home, movies, popular, recent, favorites, history; dynamic provider catalogs, search, filters, settings and playback excluded. Validity depends on normalized catalog identity, user affinity, provider status, artwork revision, hero, viewport. Reset scroll as owner behavior. Reattach virtual state and observers; fresh lightweight filter picker. No CSS/animation changes.
- Provider-triggered render coalesced with 250ms input quiet period and 1500ms age cap when not blocked by modal/search/filter; navigation renders fresh state. Does not move provider parsing off main thread.
- No speculative offscreen DOM construction: may introduce long tasks and image decode contention; use actual visited screens as warm-up. Measure before considering idle prebuild.
- Syntax checked. Browser and emulator evidence pending. Cache memory limits are structural, not process RSS or decoded image cap.
