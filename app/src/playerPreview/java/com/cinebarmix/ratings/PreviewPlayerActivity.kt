package com.cinebarmix.ratings

import android.app.Activity
import android.graphics.Color
import android.text.TextUtils
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebMessage
import android.webkit.WebMessagePort
import androidx.core.net.toUri

internal val onlinePlayer: Class<out Activity>? = PreviewPlayerActivity::class.java

internal class PreviewPlayerActivity : OnlinePlayerActivity() {
    override val episodeLabel get() = videos.getOrNull(videoIndex)?.second
    private var web: WebView? = null
    private var channel: WebMessagePort? = null
    override val videoQueue by lazy {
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

    override fun onStart() {
        super.onStart()
        if (getSharedPreferences("settings", 0).getBoolean("only4k", false)) return finish()
        startRutube(if (videoIndex >= 0) episode else id)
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

    private fun handleRemote(event: KeyEvent): Boolean {
        val browser = web ?: return false
        val command = when (event.keyCode) {
            KeyEvent.KEYCODE_GUIDE -> "episodes"
            KeyEvent.KEYCODE_MEDIA_NEXT -> "advance"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "previous"
            KeyEvent.KEYCODE_DPAD_DOWN -> "down"
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "toggle"
            KeyEvent.KEYCODE_MEDIA_PLAY -> "play"
            KeyEvent.KEYCODE_MEDIA_PAUSE -> "pause"
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> "left"
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "right"
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> "quality"
            else -> return false
        }
        if (event.action != KeyEvent.ACTION_DOWN ||
            (event.repeatCount > 0 && command != "left" && command != "right")) return true
        val control = when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> "center"
            KeyEvent.KEYCODE_DPAD_UP -> "up"
            KeyEvent.KEYCODE_DPAD_LEFT -> "prev"
            KeyEvent.KEYCODE_DPAD_RIGHT -> "next"
            else -> command
        }
        browser.evaluateJavascript("window.remote && remote('$control', ${event.repeatCount > 0})", null)
        return true
    }

    override fun onPause() {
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
        picker?.dismiss()
        picker = null
        closeBrowser()
        super.onStop()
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
