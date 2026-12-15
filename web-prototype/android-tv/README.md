# CINEBARMIX TV dev APK

Isolated personal Android TV build. The current web UI is packaged from ../index.html at build time. No PC server is required: WebView intercepts its private HTTPS asset origin; native read-only RUTUBE catalog and limited Cinemeta metadata requests use fixed HTTPS hosts. No JavaScript bridge, no file access, no cleartext, no video proxy.

Known limitations: initial APK candidate uses WebView, not Media3; RUTUBE iframe playback, AniLiberty CORS/HLS, D-pad behavior and hardware 4K must be tested on a device. Native metadata only supports a subset of the Python backend; Russian synopsis and Kinopoisk integration not ported. External top-level navigation blocked. Debug signing only. No claims of physical TV acceptance.

Build from this directory using JDK 17, Android SDK 35 and Gradle 8.10.2: gradle :app:assembleDebug :app:lintDebug. APK at app/build/outputs/apk/debug/app-debug.apk.
