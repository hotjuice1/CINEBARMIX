package com.cinebarmix.ratings

import androidx.media3.common.Player

/** One monotonic clock per source. A paused seek can also be buffering. */
internal class PlaybackTiming(startMs: Long) {
    private var since = startMs
    private var phase = "other"
    private val totals = mutableMapOf<String, Long>()

    fun sample(now: Long, requested: Boolean, state: Int, suppressed: Boolean) {
        totals[phase] = (totals[phase] ?: 0L) + (now - since)
        since = now
        phase = when {
            !requested -> "paused"
            state == Player.STATE_BUFFERING -> "buffering"
            state != Player.STATE_READY -> "other"
            suppressed -> "suppressed"
            else -> "ready"
        }
    }

    fun fields() = listOf("ready", "buffering", "paused", "suppressed", "other").joinToString(" ") {
        "${it}Ms=${totals[it] ?: 0L}"
    }
}
