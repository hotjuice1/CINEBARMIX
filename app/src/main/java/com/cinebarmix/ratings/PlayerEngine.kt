package com.cinebarmix.ratings

import java.net.URI

/** One ordered set of progressive sources for a single catalog title. */
internal class PlayerEngine(sources: List<VideoSource>, resumeMs: Long) {
    private val candidates = sources.filter {
        val uri = runCatching { URI(it.url) }.getOrNull() ?: return@filter false
        uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
            uri.path.substringAfterLast('.', "").lowercase() in setOf("mp4", "webm", "mov")
    }.distinctBy { it.url }
    var attempt = 0
        private set
    var positionMs = resumeMs.coerceAtLeast(0)
        private set
    var rendered = false
        private set
    var dimensions: Pair<Int, Int>? = null
        private set

    fun next(): VideoSource? {
        rendered = false
        dimensions = null
        return candidates.getOrNull(attempt)?.also { attempt++ }
    }

    // VideoSize can arrive before the first rendered frame or just after it.
    fun observeFrame(width: Int, height: Int, firstFrame: Boolean): Boolean {
        rendered = rendered || firstFrame
        if (!rendered || width <= 0 || height <= 0) return false
        val firstMeasurement = dimensions == null
        dimensions = width to height
        return firstMeasurement
    }

    fun remember(position: Long, ended: Boolean) {
        // An unsuccessful decoder can report zero during prepare. Keep the last good position.
        if (ended) positionMs = 0 else if (rendered) positionMs = position.coerceAtLeast(0)
    }
}

/** One monotonic clock per source. Buffering after a frame can itself be the stall. */
internal class PlaybackWatchdog(private val timeoutMs: Long = 20_000) {
    private var since: Long? = null
    private var lastPosition = 0L

    fun reset() { since = null }

    fun stalled(now: Long, position: Long, active: Boolean): Boolean {
        if (!active) {
            reset()
            return false
        }
        val start = since
        if (start == null || position != lastPosition) {
            since = now
            lastPosition = position
            return false
        }
        return now - start >= timeoutMs
    }
}
