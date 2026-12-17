package com.cinebarmix.ratings

import java.net.URI

/** One ordered set of progressive sources for a single catalog title. */
internal class PlayerEngine(sources: List<VideoSource>, resumeMs: Long, private val only4k: Boolean = false) {
    private val candidates = sources.filter {
        val uri = runCatching { URI(it.url) }.getOrNull() ?: return@filter false
        uri.scheme == "https" && uri.host != null && uri.userInfo == null &&
            uri.path.substringAfterLast('.', "").lowercase() in setOf("mp4", "webm", "mov")
    }.distinctBy { it.url }
    var attempt = 0
        private set
    var positionMs = resumeMs.coerceAtLeast(0)
        private set
    private var frameSeen = false
    var uhdMismatch = false
        private set
    val rendered: Boolean
        get() = frameSeen && (!only4k || (dimensions != null && !uhdMismatch))
    var dimensions: Pair<Int, Int>? = null
        private set

    fun next(): VideoSource? {
        frameSeen = false
        uhdMismatch = false
        dimensions = null
        return candidates.getOrNull(attempt)?.also { attempt++ }
    }

    // VideoSize can arrive before the first rendered frame or just after it.
    fun observeFrame(width: Int, height: Int, firstFrame: Boolean): Boolean {
        frameSeen = frameSeen || firstFrame
        if (!frameSeen || uhdMismatch || width <= 0 || height <= 0) return false
        // The resolver only knows advertised quality. Never confirm playback or
        // overwrite a bookmark from a lower-resolution stream in strict mode.
        if (only4k && (width < 3840 || height < 2160)) {
            uhdMismatch = true
            dimensions = null
            return false
        }
        val firstMeasurement = dimensions == null
        dimensions = width to height
        return firstMeasurement
    }

    fun remember(position: Long, ended: Boolean) {
        // An empty or truncated fallback can end before displaying any video.
        if (!rendered) return
        positionMs = if (ended) 0 else position.coerceAtLeast(0)
    }
}

/** Monotonic, independent deadlines. A small clock tick cannot hide a frozen video. */
internal class PlaybackWatchdog(private val timeoutMs: Long = 20_000) {
    private var waitingSince: Long? = null
    private var positionSince: Long? = null
    private var anchor = 0L
    private var framesSince: Long? = null
    private var lastFrames = 0
    private var decoder: Any? = null

    fun firstFrameTimedOut(now: Long, requested: Boolean): Boolean {
        if (!requested) {
            waitingSince = null
            return false
        }
        val start = waitingSince ?: now.also { waitingSince = it }
        return now - start >= 30_000
    }

    fun reset() {
        waitingSince = null
        resetProgress()
    }

    private fun resetProgress() {
        positionSince = null
        framesSince = null
        decoder = null
    }

    fun failure(now: Long, position: Long, active: Boolean, rendered: Int?, counters: Any?): String? {
        if (!active) {
            resetProgress()
            return null
        }
        val start = positionSince
        if (start == null || position - anchor >= 1_000) {
            positionSince = now
            anchor = position
        } else if (now - start >= timeoutMs) {
            return "POSITION_STALLED"
        }

        // DecoderCounters are per decoder. Null is not a measurement of zero.
        val frameStart = framesSince
        if (rendered == null || counters == null) {
            framesSince = null
        } else {
            if (frameStart == null || decoder !== counters || rendered != lastFrames) {
                framesSince = now
            } else if (now - frameStart >= timeoutMs) {
                return "FRAMES_STALLED"
            }
            decoder = counters
            lastFrames = rendered
        }
        return null
    }
}
