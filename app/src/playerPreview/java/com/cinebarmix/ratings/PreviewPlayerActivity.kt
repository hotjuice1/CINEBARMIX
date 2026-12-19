package com.cinebarmix.ratings

import android.app.Activity
import android.os.Bundle
import android.app.Dialog
import android.graphics.Color
import android.text.TextUtils
import android.view.Gravity
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import androidx.core.net.toUri
import android.widget.TextView
import android.widget.FrameLayout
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal val onlinePlayer: Class<out Activity>? = PreviewPlayerActivity::class.java

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PreviewPlayerActivity : ComponentActivity() {
    private val id by lazy { intent.getStringExtra("id").orEmpty() }
    private var episode = ""
    private var playlist = emptyList<PlayableEpisode>()
    private val episodeIndex get() = playlist.indexOfFirst { it.key == episode }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        episode = savedInstanceState?.getString("episode") ?: intent.getStringExtra("episode").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("episode", episode)
        super.onSaveInstanceState(outState)
    }

    private val progress by lazy { getSharedPreferences("anime_progress", MODE_PRIVATE) }
    private val progressKey get() = "$id/$episode"
    private var web: WebView? = null
    private var channel: WebMessagePort? = null
    private val playback by lazy { getSharedPreferences("playback", MODE_PRIVATE) }
    private val historyCard by lazy {
        OnlineLibrary.decode(intent.getStringExtra("historyCard")).singleOrNull()
    }
    private val videoQueue by lazy {
        if (videos.size > 1) OnlineLibrary.saveEpisodes(videos.map { Episode(it.first, it.second, "") }) else null
    }
    private var videoKey = ""
    private var videoPosition = 0L
    private var savedPosition = 0L
    private val videos by lazy {
        PreviewSources.videos(intent.getStringArrayListExtra("videoIds").orEmpty(),
            intent.getStringArrayListExtra("videoLabels").orEmpty(), id)
    }
    private val videoIndex get() = videos.indexOfFirst { it.first == episode }
    private val localPage = "https://appassets.androidplatform.net/"
    private var loading: Job? = null
    private var player: ExoPlayer? = null
    private var video: PlayerView? = null
    private var panel: CinemaOverlay? = null
    private var clock: Job? = null
    private var picker: Dialog? = null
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
                playlist = try {
                    withContext(Dispatchers.IO) {
                        PreviewSources.playlist(OnlineCatalog.animeRelease(id), id)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    return@launch message("Не удалось загрузить серию. Проверьте подключение.")
                }
                if (episodeIndex < 0) return@launch message("Серия недоступна для просмотра")
                startAnime()
            }
        } else {
            startRutube(if (videoIndex >= 0) episode else id)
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
    private fun startRutube(videoId: String) {
        val url = PreviewSources.embed(videoId) ?: return finish()
        if (WebView.getCurrentWebViewPackage() == null) return message("Для RUTUBE нужен Android System WebView")
        closeBrowser()
        videoKey = "rutube/${videoId.lowercase()}"
        savedPosition = playback.getLong(videoKey, 0).coerceAtLeast(0)
        videoPosition = savedPosition
        val subtitle = videos.getOrNull(videoIndex)?.let { "RUTUBE · ${it.second}" }
            ?: intent.getStringExtra("subtitle").orEmpty()
        val page = assets.open("rutube.html").bufferedReader().use { it.readText() }
            .replace("__EMBED_URL__", url)
            .replace("__RESUME_MS__", savedPosition.toString())
            .replace("__SUBTITLE__", TextUtils.htmlEncode(subtitle))
            .replace("__TITLE__", TextUtils.htmlEncode(intent.getStringExtra("title").orEmpty()))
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
            override fun onPageFinished(view: WebView, url: String) {
                if (web !== view || url != localPage || channel != null) return
                val ports = view.createWebMessageChannel()
                channel = ports[0]
                ports[0].setWebMessageCallback(object : WebMessagePort.WebMessageCallback() {
                    override fun onMessage(port: WebMessagePort, message: WebMessage) {
                        if (web !== view || channel == null) return
                        val data = message.data ?: return
                        if (data.startsWith("position:")) {
                            val ms = data.removePrefix("position:").toLongOrNull() ?: return
                            if (ms <= 0) return
                            videoPosition = ms
                            if (kotlin.math.abs(ms - savedPosition) >= 5000) saveVideoPosition()
                            return
                        }
                        when (data) {
                            "ended" -> {
                                videoPosition = 0
                                saveVideoPosition()
                            }
                            "paused" -> saveVideoPosition()
                            "episodes" -> chooseVideo()
                            "advance" -> switchVideo(videoIndex + 1)
                            "previous" -> switchVideo(videoIndex - 1)
                            "ad" -> picker?.dismiss()
                        }
                    }
                })
                val mode = when {
                    videos.size < 2 || videoIndex < 0 -> "single"
                    videoIndex < videos.lastIndex -> "series"
                    else -> "last"
                }
                view.postWebMessage(WebMessage(mode, arrayOf(ports[1])), localPage.toUri())
            }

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
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.setOnKeyListener { _, _, event -> handleRemote(event) }
        view.requestFocus()
        view.loadDataWithBaseURL(localPage, page, "text/html", "UTF-8", null)
    }

    private fun chooseVideo() {
        if (picker?.isShowing == true) return
        picker = cinemaMenu("Серии", videos.map { it.second }, videoIndex) { index ->
            if (index != videoIndex) switchVideo(index)
        }
    }

    private fun switchVideo(index: Int) {
        val target = videos.getOrNull(index) ?: return
        picker?.dismiss()
        episode = target.first
        startRutube(target.first)
    }

    private fun startAnime() {
        val engine = ExoPlayer.Builder(this).build()
        player = engine
        val view = PlayerView(this).apply {
            useController = false
            descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            player = engine
            setShowBuffering(PlayerView.SHOW_BUFFERING_ALWAYS)
        }
        video = view
        val overlay = CinemaOverlay(this, intent.getStringExtra("title").orEmpty(),
            intent.getStringExtra("subtitle").orEmpty(), multipleEpisodes = playlist.size > 1) { key ->
            handleRemote(KeyEvent(KeyEvent.ACTION_DOWN, key))
        }
        panel = overlay
        setContentView(FrameLayout(this).apply {
            addView(view)
            addView(overlay)
        })
        view.isFocusable = true
        view.isFocusableInTouchMode = true
        view.setOnKeyListener { _, _, event -> handleRemote(event) }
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
                    updateHistory(playback.edit(), 0L).apply()
                    if (engine.playWhenReady) switchEpisode(episodeIndex + 1)
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                if (selected < streams.lastIndex) {
                    select(selected + 1)
                } else {
                    savePosition()
                    picker?.dismiss()
                    clock?.cancel()
                    panel = null
                    view.player = null
                    video = null
                    player = null
                    engine.release()
                    message("Не удалось воспроизвести серию. Нажмите «Назад».")
                }
            }
        })
        switchEpisode(episodeIndex)
        clock = lifecycleScope.launch {
            while (player === engine) {
                val state = when (engine.playbackState) {
                    Player.STATE_BUFFERING -> "Загрузка…"
                    Player.STATE_ENDED -> "Завершено"
                    else -> if (engine.playWhenReady) "" else "Пауза"
                }
                overlay.render(engine, state, "${streams[selected].height}p")
                delay(400)
            }
        }
    }

    private fun savePosition() {
        val engine = player ?: return
        if (!rendered) return
        position = engine.currentPosition.coerceAtLeast(0)
        progress.edit().putLong(progressKey, position).apply()
        if (position > 0) updateHistory(playback.edit(), position).apply()
    }

    private fun select(index: Int) {
        val engine = player ?: return
        val play = engine.currentMediaItem == null || engine.playWhenReady
        savePosition()
        panel?.wake()
        rendered = false
        selected = index
        val item = MediaItem.Builder().setUri(streams[index].url)
            .setMimeType(MimeTypes.APPLICATION_M3U8).build()
        engine.setMediaItem(item, position)
        engine.prepare()
        engine.playWhenReady = play
    }

    private fun switchEpisode(index: Int) {
        val target = playlist.getOrNull(index) ?: return
        val height = streams.getOrNull(selected)?.height ?: 1080
        picker?.dismiss()
        savePosition()
        rendered = false
        episode = target.key
        streams = target.streams
        position = progress.getLong(progressKey, 0).coerceAtLeast(0)
        panel?.showEpisode("AniLiberty · ${target.title.take(160)}", index < playlist.lastIndex)
        select(target.qualityIndex(height))
    }

    private fun chooseEpisode() {
        if (playlist.size < 2 || picker?.isShowing == true) return
        picker = cinemaMenu("Серии", playlist.map { it.title }, episodeIndex) { index ->
            if (index != episodeIndex) switchEpisode(index)
        }
    }

    private fun chooseQuality() {
        if (picker?.isShowing == true) return
        picker = cinemaMenu("Качество", streams.map { "${it.height}p" }, selected, compact = true) { index ->
            if (index != selected) select(index)
        }
    }

    private fun handleRemote(event: KeyEvent): Boolean {
        if (panel?.navigate(event) == true) return true
        val browser = web
        val command = when (event.keyCode) {
            KeyEvent.KEYCODE_CAPTIONS -> if (browser == null) "captions" else return false
            KeyEvent.KEYCODE_GUIDE -> "episodes"
            KeyEvent.KEYCODE_MEDIA_NEXT -> if (browser == null) "next" else "advance"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "previous"
            KeyEvent.KEYCODE_DPAD_DOWN -> if (browser != null) "down" else return false
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "toggle"
            KeyEvent.KEYCODE_MEDIA_PLAY -> "play"
            KeyEvent.KEYCODE_MEDIA_PAUSE -> "pause"
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> "left"
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "right"
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> "quality"
            else -> return false
        }
        val engine = player
        if (browser == null && engine == null) return false
        if (event.action != KeyEvent.ACTION_DOWN ||
            (event.repeatCount > 0 && command != "left" && command != "right")) return true
        if (browser != null) {
            val control = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> "center"
                KeyEvent.KEYCODE_DPAD_UP -> "up"
                KeyEvent.KEYCODE_DPAD_LEFT -> "prev"
                KeyEvent.KEYCODE_DPAD_RIGHT -> "next"
                else -> command
            }
            browser.evaluateJavascript("window.remote && remote('$control')", null)
        } else if (engine != null) {
            when (command) {
                "episodes" -> chooseEpisode()
                "next" -> switchEpisode(episodeIndex + 1)
                "previous" -> switchEpisode(episodeIndex - 1)
                "captions" -> if (picker?.isShowing != true && !isFinishing) {
                    picker = cinemaTracks(engine, panel?.menuInsetPx ?: 0, captionsOnly = true) { player === engine }
                }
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
            panel?.wake()
        }
        return true
    }

    override fun onPause() {
        player?.pause()
        savePosition()
        saveVideoPosition()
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
        clock?.cancel()
        clock = null
        panel = null
        picker?.dismiss()
        picker = null
        video?.player = null
        video = null
        player?.release()
        player = null
        rendered = false
        closeBrowser()
        super.onStop()
    }

    private fun updateHistory(edit: android.content.SharedPreferences.Editor, ms: Long): android.content.SharedPreferences.Editor {
        val card = historyCard ?: return edit
        val key = card.key
        val episodic = card.anime || card.seriesUrl != null
        if (ms <= 0) {
            if (!episodic || playback.getString("episode/$key", null) == episode) {
                for (prefix in listOf("", "seen/", "online/", "episode/", "label/", "queue/")) edit.remove(prefix + key)
            }
            return edit
        }
        edit.putLong(key, ms).putLong("seen/$key", System.currentTimeMillis())
            .putString("online/$key", intent.getStringExtra("historyCard"))
        if (episodic) {
            val label = if (card.anime) playlist.getOrNull(episodeIndex)?.title else videos.getOrNull(videoIndex)?.second
            edit.putString("episode/$key", episode)
                .putString("label/$key", label?.take(160) ?: intent.getStringExtra("subtitle")?.substringAfter(" · "))
            if (!card.anime) edit.putString("queue/$key", videoQueue)
        }
        return edit
    }

    private fun saveVideoPosition() {
        if (videoPosition == savedPosition) return
        val edit = playback.edit()
        if (videoPosition > 0) edit.putLong(videoKey, videoPosition) else edit.remove(videoKey)
        updateHistory(edit, videoPosition).apply()
        savedPosition = videoPosition
    }

    private fun closeBrowser() {
        saveVideoPosition()
        channel?.close()
        channel = null
        web?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.stopLoading()
            it.destroy()
        }
        web = null
    }
}
