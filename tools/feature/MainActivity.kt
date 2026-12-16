package com.cinebarmix.ratings

import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

// Disposable runner only. No catalog entry or URL supplied by an intent.
// Sandra Trostel, All Creatures Welcome (2018), CC BY-SA 4.0
// https://creativecommons.org/licenses/by-sa/4.0/
// https://commons.wikimedia.org/wiki/File:All_Creatures_Welcome_-_official_version_(SUBs-DE-EN).webm
class MainActivity : ComponentActivity() {
    private lateinit var player: ExoPlayer
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val view = PlayerView(this)
        setContentView(view)
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("CINEBARMIX/0.1 (https://github.com/hotjuice1/CINEBARMIX) Media3/1.3.1")
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(http))
            .build()
        view.player = player
        var frames = 0
        var seeking = false
        var finished = false
        fun end(result: String) {
            if (finished) return
            finished = true
            player.pause()
            Log.i("CINEBARMIX", "FEATURE $result")
        }
        player.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                val response = error.cause as? HttpDataSource.InvalidResponseCodeException
                end("FAIL " + error.errorCodeName + " http=" + response?.responseCode +
                    " offset=" + response?.dataSpec?.position)
            }
            override fun onRenderedFirstFrame() { frames++ }
        })
        player.setMediaItem(MediaItem.fromUri("https://upload.wikimedia.org/wikipedia/commons/1/16/All_Creatures_Welcome_-_official_version_(SUBs-DE-EN).webm"))
        player.prepare()
        player.play()
        view.postDelayed(object : Runnable {
            override fun run() {
                if (finished || isDestroyed) return
                val p = player.currentPosition
                val size = player.videoSize
                val valid = player.isPlaying && size.width == 1920 && size.height == 1080 &&
                    player.duration in 5210000L..5212000L && player.isCurrentMediaItemSeekable &&
                    player.audioFormat?.sampleMimeType == "audio/opus" && player.videoFormat?.sampleMimeType == "video/x-vnd.on2.vp9"
                Log.i("CINEBARMIX", "ms=$p frames=$frames valid=$valid duration=" + player.duration)
                if (valid && !seeking && frames > 0 && p in 5000L..90000L) {
                    seeking = true
                    frames = 0
                    player.seekTo(2600000L)
                } else if (valid && seeking && frames > 0 && p >= 2605000L) {
                    end("PASS 1920x1080 VP9 Opus twice + seek")
                }
                if (!finished) view.postDelayed(this, 1000)
            }
        }, 1000)
    }
    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}
