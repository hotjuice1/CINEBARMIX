package com.cinebarmix.ratings

import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build

// The approved Sunflower files are 30 fps AVC. Unknown hardware is not proof of UHD.
internal fun detectAvc(): AvcSupport {
    val mime = MediaFormat.MIMETYPE_VIDEO_AVC
    val codecs = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }
        .getOrNull() ?: return AvcSupport(null, null)
    fun supports(height: Int): Boolean? {
        var unknown = false
        for (codec in codecs) {
            val result = runCatching {
                if (codec.isEncoder || codec.supportedTypes.none { it.equals(mime, true) }) return@runCatching false
                val caps = codec.getCapabilitiesForType(mime)
                val width = if (height == 2160) 3840 else 1920
                val video = caps.videoCapabilities ?: return@runCatching null
                if (!video.areSizeAndRateSupported(width, height, 30.0)) return@runCatching false
                if (caps.profileLevels.isEmpty()) return@runCatching null
                val level = if (height == 2160) CodecProfileLevel.AVCLevel51 else CodecProfileLevel.AVCLevel4
                if (caps.profileLevels.none { it.profile == CodecProfileLevel.AVCProfileHigh && it.level >= level })
                    return@runCatching false
                if (height == 1080) true
                else if (Build.VERSION.SDK_INT >= 29) codec.isHardwareAccelerated else null
            }.getOrNull()
            if (result == true) return true
            if (result == null) unknown = true
        }
        return if (unknown || codecs.isEmpty()) null else false
    }
    return AvcSupport(supports(2160), supports(1080))
}


// Probe exact coded sizes. Software 4096-wide VP8 is too expensive for TV navigation.
internal fun detectWebm(): WebmSupport {
    val codecs = runCatching { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos }
        .getOrNull() ?: return WebmSupport(false, false, false)
    fun handles(mime: String, width: Int, height: Int): Boolean = codecs.any { codec ->
        runCatching {
            !codec.isEncoder && codec.supportedTypes.any { it.equals(mime, true) } &&
                (width <= 1920 || (Build.VERSION.SDK_INT >= 29 && codec.isHardwareAccelerated)) &&
                codec.getCapabilitiesForType(mime).videoCapabilities
                    ?.areSizeAndRateSupported(width, height, 24.0) == true
        }.getOrDefault(false)
    }
    return WebmSupport(
        handles(MediaFormat.MIMETYPE_VIDEO_VP8, 4096, 1744),
        handles(MediaFormat.MIMETYPE_VIDEO_VP9, 1920, 818),
        handles(MediaFormat.MIMETYPE_VIDEO_VP8, 1920, 800)
    )
}
