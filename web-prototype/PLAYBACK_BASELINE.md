# CINEBARMIX — owner-observed playback baseline

Date: 2026-12-16
Branch: `owner-only/web-prototype`

## Owner acceptance evidence

Owner reported: «Реклама пропала» after the channel playback investigation, and explicitly requested recording the positive result that advertisements in channels disappeared. Earlier owner observations: RUTUBE playback in Home, Movies, Popular and New releases was ad-free; connected channels, including Mosfilm, displayed ads.

This is a positive owner observation, not a universal guarantee of ad-free RUTUBE. The installed APK's exact hash, device details, film list, number of attempts and observation duration were not supplied. Release 75 is designated the reference candidate because it was the latest recommended APK when the owner reported success. Do not treat temporal correlation as proof of the root cause.

## Preserved reference

- Release: [owner-tv-0.9.44-75-67f1709b](https://github.com/hotjuice1/CINEBARMIX/releases/tag/owner-tv-0.9.44-75-67f1709b)
- Source SHA: `67f1709b7ff1823e23b496d84edf3720a8a741ea` (existing tag verified to point to this commit).
- APK: [CINEBARMIX-owner-tv-0.9.44-75-67f1709b.apk](https://github.com/hotjuice1/CINEBARMIX/releases/download/owner-tv-0.9.44-75-67f1709b/CINEBARMIX-owner-tv-0.9.44-75-67f1709b.apk)
- Published asset size: 112016 bytes.
- GitHub-reported APK SHA-256: `cb26e404093727bd64af34cff89b58061197469e9ce4cef5589e854d6fd61f76` (asset metadata, not an independent local binary digest).
- Subsequent commit `bc36bb29d34df47cf7b450f136e48e150b2fec80` changes only `web-prototype/qa/rutube-live.cjs`; verified by GitHub compare. Runtime source is unchanged.

## Preserve runtime behavior

1. Shared RUTUBE embed initialization for all sections; identical video identity and iframe configuration for the same selected video. No substitution by title alone.
2. Keep channel pagination deferred while the modal is open and resume it after close; preserve search results and navigation. In-flight background requests may complete.
3. Cancel obsolete detail metadata request before playback; defer new artwork queue work while the modal is open.
4. Retain the existing packaged iframe sandbox, allowed provider endpoints, origin/source validation of player messages and normal provider advertising behavior.
5. Keep approved design, remote control behavior and video quality unchanged. No separate ad blocker or speculative advertising changes. Any future modification requires a confirmed defect, regression evidence and a rollback plan.

## Regression evidence

- [APK #75](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49836988960): SUCCESS — assembleDebug, lintDebug, APK asset parity, signature, navigation, functional, packaged browser QA and publication.
- [Functional QA #82](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49836989925): SUCCESS.
- [Functional QA #83](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49838825953): SUCCESS — navigation, functional, packaged QA and performance. Includes same-video embed parity, channel paging suspension/resumption and ad event isolation in synthetic tests.
- [Live #2](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49836989059): FAILURE / INCONCLUSIVE. Same real official video ID and embed configuration, but no observed content progress; Chromium origin differed from packaged Android. No claim of live ad-free verification.
- [Live #3](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49838825744): in progress when checked; packaged-origin approximation, not physical Android WebView.
- [Emulator #38](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49836988750): in progress when checked.
- [APK #76](https://github.com/hotjuice1/CINEBARMIX/actions/runs/49838825364): in progress when checked; runtime unchanged from #75.

## Future acceptance / rollback

When a playback regression is reported, compare against this exact release/tag and verify same permitted video ID in main catalog and subscribed channels, repeat after restart, and distinguish real content progress from ad/ready events. Preserve the existing release and its tag; do not rewrite history. If a change regresses playback, revert the specific new runtime change in the owner branch, using the reference source and APK for comparison. No changes to main or other branches. A full multi-video physical-TV regression and precise cause of the earlier ad difference remain unverified.

## 2026-12-16: owner-reported regression after release 78

Owner reported «Появилась реклама» after release 78 was recommended. Installed hash, exact video ID and repeat-test evidence are not supplied. Git comparison 67f1709..dfaba92 shows runtime edits only in channel rendering and grid reuse; native shell and RUTUBE initialization unchanged. Live #5 remains inconclusive (no content progress). No causal link to ads established. Isolate the experiment by restoring the release 75 runtime except the status-only channel render optimization; retain fresh card creation when results actually change. No ad blocker or provider-session manipulation. Acceptance requires checking the same permitted video and both symptoms on the physical TV; release 75 remains the reference.
