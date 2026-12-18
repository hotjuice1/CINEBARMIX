package com.cinebarmix.ratings

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val onlinePlayer: Class<out Activity>? = PreviewPlayerActivity::class.java

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PreviewPlayerActivity : ComponentActivity() {
    private val id by lazy { intent.getStringExtra("id").orEmpty() }
    private val episode by lazy { intent.getStringExtra("episode").orEmpty() }
    private val progress by lazy { getSharedPreferences("anime_progress", MODE_PRIVATE) }
    private val progressKey get() = "$id/$episode"
    private var web: WebView? = null
    private var loading: Job? = null
    private var player: ExoPlayer? = null
    private var video: PlayerView? = null
    private var quality: AlertDialog? = null
    private var streams = emptyList<Stream>()
    private var selected = 0
    private var rendered = false
    private var position = 0L

    override fun onStart() {
        super.onStart()
        if (getSharedPreferences("settings", 0).getBoolean("only4k", false)) return finish()
        if (intent.getBooleanExtra("anime", false)) {
            message("Загрузка серии…")
            loading = lifecycleScope.launch {
                streams = try {
                    withContext(Dispatchers.IO) {
                        PreviewSources.streams(OnlineCatalog.animeRelease(id), id, episode)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return@launch message("Не удалось загрузить серию. Проверьте подключение.")
                }
                if (streams.isEmpty()) return@launch message("Серия недоступна для просмотра")
                startAnime()
            }
        } else {
            val url = PreviewSources.embed(id) ?: return finish()
            startRutube(url)
        }
    }

    private fun message(text: String) {
        setContentView(TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 20f
            this.text = text
        })
    }

    @Suppress("SetJavaScriptEnabled")
    private fun startRutube(url: String) {
        if (WebView.getCurrentWebViewPackage() == null) return message("Для RUTUBE нужен Android System WebView")
        val page = assets.open("rutube.html").bufferedReader().use { it.readText() }
            .replace("__EMBED_URL__", url)
        val view = WebView(this)
        web = view
        view.setBackgroundColor(Color.BLACK)
        view.settings.apply {
            allowFileAccess = false
            allowContentAccess = false
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
        }
        view.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                if (PreviewSources.isAnalyticsHost(request.url.host.orEmpty())) {
                    return WebResourceResponse("text/plain", "UTF-8", 204, "No Content", emptyMap(), null)
                }
                return null
            }

            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.isForMainFrame || request.url.scheme != "https"
        }
        view.keepScreenOn = true
        setContentView(view)
        view.requestFocus()
        view.loadDataWithBaseURL("https://appassets.androidplatform.net/", page, "text/html", "UTF-8", null)
    }

    private fun startAnime() {
        val engine = ExoPlayer.Builder(this).build()
        player = engine
        val view = PlayerView(this).apply {
            player = engine
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        }
        video = view
        setContentView(view)
        view.requestFocus()
        engine.setAudioAttributes(AudioAttributes.DEFAULT, true)
        engine.addListener(object : Player.Listener {
            override fun onRenderedFirstFrame() { rendered = true }
            override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                if (!playWhenReady) savePosition()
            }
            override fun onIsPlayingChanged(isPlaying: Boolean) { view.keepScreenOn = isPlaying }
            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    rendered = false
                    position = 0L
                    progress.edit().remove(progressKey).apply()
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (selected < streams.lastIndex) {
                    select(selected + 1)
                } else {
                    savePosition()
                    view.player = null
                    video = null
                    player = null
                    engine.release()
                    message("Не удалось воспроизвести серию. Нажмите «Назад».")
                }
            }
        })
        position = progress.getLong(progressKey, 0).coerceAtLeast(0)
        select(0)
        Toast.makeText(this, "↑ или Меню · Качество", Toast.LENGTH_SHORT).show()
    }

    private fun savePosition() {
        val engine = player ?: return
        if (!rendered) return
        position = engine.currentPosition.coerceAtLeast(0)
        progress.edit().putLong(progressKey, position).apply()
    }

    private fun select(index: Int) {
        val engine = player ?: return
        savePosition()
        rendered = false
        selected = index
        val item = MediaItem.Builder().setUri(streams[index].url)
            .setMimeType(MimeTypes.APPLICATION_M3U8).build()
        engine.setMediaItem(item, position)
        engine.prepare()
        engine.play()
    }

    private fun chooseQuality() {
        if (quality?.isShowing == true) return
        quality = AlertDialog.Builder(this).setTitle("Качество")
            .setSingleChoiceItems(streams.map { "${it.height}p" }.toTypedArray(), selected) { dialog, index ->
                dialog.dismiss()
                if (selected != index) select(index)
            }.show()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val command = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "toggle"
            KeyEvent.KEYCODE_MEDIA_PLAY -> "play"
            KeyEvent.KEYCODE_MEDIA_PAUSE -> "pause"
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> "left"
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "right"
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> "quality"
            else -> return super.dispatchKeyEvent(event)
        }
        val browser = web
        val engine = player
        if (browser == null && engine == null) return super.dispatchKeyEvent(event)
        if (browser != null && command == "quality") return super.dispatchKeyEvent(event)
        if (event.action != KeyEvent.ACTION_DOWN ||
            (event.repeatCount > 0 && command != "left" && command != "right")) return true
        if (browser != null) {
            browser.evaluateJavascript("window.remote && remote('$command')", null)
        } else if (engine != null) {
            when (command) {
                "quality" -> chooseQuality()
                "left" -> engine.seekTo((engine.currentPosition - 10000).coerceAtLeast(0))
                "right" -> engine.seekTo((engine.currentPosition + 10000).coerceAtMost(
                    engine.duration.takeIf { it > 0 } ?: Long.MAX_VALUE))
                "pause" -> engine.pause()
                else -> if (command == "toggle" && engine.playWhenReady && engine.playbackState != Player.STATE_ENDED) {
                    engine.pause()
                } else {
                    if (engine.playbackState == Player.STATE_ENDED) engine.seekTo(0)
                    engine.play()
                }
            }
            video?.showController()
        }
        return true
    }

    override fun onPause() {
        player?.pause()
        savePosition()
        web?.evaluateJavascript("window.remote && remote('pause')", null)
        web?.onPause()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        web?.onResume()
    }

    override fun onStop() {
        loading?.cancel()
        quality?.dismiss()
        quality = null
        video?.player = null
        video = null
        player?.release()
        player = null
        rendered = false
        web?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.stopLoading()
            it.destroy()
        }
        web = null
        super.onStop()
    }
}
