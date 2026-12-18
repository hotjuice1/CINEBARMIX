package com.cinebarmix.ratings

import android.app.AlertDialog
import android.graphics.Color
import android.widget.Toast
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.ui.DefaultTrackNameProvider
import android.graphics.LinearGradient
import android.graphics.Shader
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.RectShape
import android.os.Bundle
import android.os.SystemClock.elapsedRealtime
import android.text.format.DateUtils
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@androidx.annotation.OptIn(UnstableApi::class)
class PlayerActivity : ComponentActivity() {
    private val movie by lazy { catalog.find { it.key == intent.getStringExtra("titleKey") } }
    private val bookmarks by lazy { getSharedPreferences("playback", MODE_PRIVATE) }
    private lateinit var video: PlayerView
    private lateinit var panel: TextView
    private var trackDialog: AlertDialog? = null
    private var session: Job? = null
    private var player: ExoPlayer? = null
    private var autoplay = true
    private var startOver = false
    private var showUntil = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        autoplay = savedInstanceState?.getBoolean("autoplay", true) ?: true
        startOver = savedInstanceState?.getBoolean("startOver") ?: intent.getBooleanExtra("startOver", false)
        video = PlayerView(this).apply {
            useController = false
            isFocusable = true
            isFocusableInTouchMode = true
            descendantFocusability = android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS
            setOnKeyListener { _, _, event -> handleRemote(event) }
        }
        panel = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 17f
            // .cinema-bottom and #cinemaNotice from the shared player overlay.
            background = ShapeDrawable(RectShape()).apply {
                shaderFactory = object : ShapeDrawable.ShaderFactory() {
                    override fun resize(width: Int, height: Int) = LinearGradient(
                        0f, 0f, 0f, height.coerceAtLeast(1).toFloat(),
                        intArrayOf(Color.TRANSPARENT, 0xBB000000.toInt(), 0xEE000000.toInt()),
                        floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP
                    )
                }
            }
            val density = resources.displayMetrics.density
            setShadowLayer(5f * density, 0f, density, Color.BLACK)
            fontFeatureSettings = "'tnum'"
            val widthDp = resources.configuration.screenWidthDp
            val heightDp = resources.configuration.screenHeightDp
            val compact = widthDp <= 700
            val side = if (compact) 10f else (widthDp * 0.02f).coerceIn(16f, 60f)
            val top = heightDp * (if (compact) 0.05f else 0.07f)
            val bottom = if (compact) 12f else (heightDp * 0.03f).coerceIn(18f, 60f)
            fun px(dp: Float) = (dp * density).toInt()
            setPadding(px(side), px(top), px(side), px(bottom))
        }
        setContentView(FrameLayout(this).apply {
            addView(video)
            addView(panel, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
            ))
        })
        video.requestFocus()
    }

    override fun onStart() {
        super.onStart()
        val title = movie ?: return show("Фильм не найден. Нажмите «Назад», чтобы вернуться в каталог.")
        show("Ищем доступные источники для «${title.name}»…")
        session = lifecycleScope.launch {
            val strict = intent.getBooleanExtra("only4k", false)
            val sources = try {
                withContext(Dispatchers.IO) {
                    val support = detectAvc()
                    Log.i("CINEBARMIX", "AVC hardwareUhd=${support.hardwareUhd} fullHd=${support.fullHd} only4k=$strict")
                    val webm = if (title.key == "Q925587" || title.key == "Q1173161") detectWebm() else null
                    val eligible = SmartSourceEngine(capabilities = support, only4k = strict, webm = webm)
                        .resolve(title)
                    title.prioritize(eligible, intent.getIntExtra("sourceIndex", -1))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                return@launch show("Не удалось проверить источники. Проверьте сеть и повторите попытку.")
            }
            val engine = PlayerEngine(sources, if (startOver) 0L else bookmarks.getLong(title.key, 0), only4k = strict)
            var rejectedUhd = false
            while (true) {
                val source = engine.next() ?: break
                val failure = play(title, source, engine)
                if (engine.uhdMismatch) rejectedUhd = true
                Log.w("CINEBARMIX", "FAILED titleKey=${title.key} attempt=${engine.attempt} reason=$failure positionMs=${engine.positionMs}")
            }
            show(if (engine.attempt == 0) "Для этого фильма нет доступных видеоисточников. Нажмите «Назад»."
                 else if (rejectedUhd) "Видео не соответствует режиму «Только 4K». Нажмите «Назад»."
                 else "Не удалось воспроизвести видео. Проверьте сеть или повторите попытку позже. Нажмите «Назад».")
        }
    }

    // Each failed source gets a fresh decoder and fresh frame counters.
    private suspend fun play(title: Title, source: VideoSource, engine: PlayerEngine): String {
        // Wikimedia rejects anonymous media clients. Keep one bounded, truthful
        // identifier for every progressive source and never forward browser state.
        val http = DefaultHttpDataSource.Factory()
            .setUserAgent("CINEBARMIX/0.1 (https://github.com/hotjuice1/CINEBARMIX)")
            .setAllowCrossProtocolRedirects(false)
        val current = ExoPlayer.Builder(this)
            .setMediaSourceFactory(DefaultMediaSourceFactory(this).setDataSourceFactory(http))
            .build()
        player = current
        try {
            video.player = current
            current.setAudioAttributes(AudioAttributes.DEFAULT, true)
            current.setHandleAudioBecomingNoisy(true)
            val watchdog = PlaybackWatchdog()
            val start = elapsedRealtime()
            var progressOrigin = engine.positionMs
            var confirmed = false
            current.addListener(object : Player.Listener {
                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    watchdog.reset()
                    if (!engine.rendered) return
                    if (!playWhenReady) savePosition(title, current, engine)
                    val counters = current.videoDecoderCounters ?: return
                    counters.ensureUpdated()
                    Log.i("CINEBARMIX", "${if (playWhenReady) "RESUME" else "PAUSED"} atMs=${elapsedRealtime()} width=${current.videoSize.width} height=${current.videoSize.height} " +
                        "positionMs=${current.currentPosition} rendered=${counters.renderedOutputBufferCount} " +
                        "dropped=${counters.droppedBufferCount}")
                }

                override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                    watchdog.reset()
                }

                override fun onPositionDiscontinuity(
                    oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int
                ) {
                    watchdog.reset()
                    if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                        progressOrigin = newPosition.positionMs
                        confirmed = false
                    }
                }

                override fun onRenderedFirstFrame() = measure(current.videoSize, true)
                override fun onVideoSizeChanged(videoSize: VideoSize) = measure(videoSize, false)

                private fun measure(size: VideoSize, first: Boolean) {
                    if (engine.observeFrame(size.width, size.height, first)) {
                        startOver = false
                        showUntil = elapsedRealtime() + 5_000
                        Log.i("CINEBARMIX", "FIRST_FRAME titleKey=${title.key} width=${size.width} " +
                            "height=${size.height} codec=${current.codec()} dropped=${current.dropped()} ttffMs=${elapsedRealtime() - start}")
                    }
                }
            })
            Log.i("CINEBARMIX", "START titleKey=${title.key} attempt=${engine.attempt} height=${source.height} resumeMs=${engine.positionMs}")
            current.setMediaItem(MediaItem.fromUri(source.url), engine.positionMs)
            current.playWhenReady = autoplay
            current.prepare()
            var savedAt = start
            while (true) {
                if (engine.uhdMismatch) return "UHD_SIZE_MISMATCH"
                current.playerError?.let { return it.errorCodeName }
                val now = elapsedRealtime()
                val ready = current.playbackState == Player.STATE_READY
                val ended = current.playbackState == Player.STATE_ENDED
                val requested = current.playWhenReady &&
                    current.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE
                if (!engine.rendered) {
                    if (ended) return "ENDED_BEFORE_FIRST_FRAME"
                    if (watchdog.firstFrameTimedOut(now, requested)) return "FIRST_FRAME_TIMEOUT"
                }
                val active = engine.rendered && requested &&
                    (ready || current.playbackState == Player.STATE_BUFFERING)
                val decoder = current.videoDecoderCounters
                decoder?.ensureUpdated()
                val renderedCount = decoder?.renderedOutputBufferCount
                watchdog.failure(now, current.currentPosition, active, renderedCount, decoder)?.let { return it }
                if (ready && !current.currentTracks.isTypeSelected(C.TRACK_TYPE_VIDEO)) return "NO_VIDEO"
                if (ready && !current.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO)) return "NO_AUDIO"
                if (ended) autoplay = false
                if (now - savedAt >= 15_000 || ended) {
                    savePosition(title, current, engine)
                    savedAt = now
                }
                if (!confirmed && current.isPlaying && engine.dimensions != null &&
                    current.currentPosition >= progressOrigin + 3_000) {
                    confirmed = true
                    Log.i("CINEBARMIX", "PLAYING width=${current.videoSize.width} height=${current.videoSize.height} " +
                        "advancedMs=${current.currentPosition - progressOrigin} dropped=${current.dropped()} " +
                        "audio=${current.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO)}")
                }
                video.keepScreenOn = current.isPlaying
                if (current.isPlaying && now > showUntil && engine.rendered) panel.visibility = View.GONE
                else show(status(title, source, current, engine))
                delay(500)
            }
        } finally {
            savePosition(title, current, engine)
            // An empty/broken source may report ENDED before producing a frame.
            // Keep the user's play intent for the next eligible source; only a
            // genuinely rendered completion disables lifecycle autoplay.
            autoplay = current.playWhenReady &&
                (!engine.rendered || current.playbackState != Player.STATE_ENDED)
            video.keepScreenOn = false
            trackDialog?.dismiss()
            video.player = null
            player = null
            current.release()
        }
    }

    private fun savePosition(title: Title, current: ExoPlayer, engine: PlayerEngine) {
        if (!engine.rendered) return
        engine.remember(current.currentPosition, current.playbackState == Player.STATE_ENDED)
        if (bookmarks.getLong(title.key, 0) != engine.positionMs) {
            bookmarks.edit().apply {
                if (engine.positionMs > 0L) {
                    putLong(title.key, engine.positionMs)
                    putLong("seen/${title.key}", System.currentTimeMillis())
                } else {
                    remove(title.key)
                    remove("seen/${title.key}")
                }
            }.apply()
        }
    }

    private fun ExoPlayer.codec() = videoFormat?.codecs ?: videoFormat?.sampleMimeType ?: "—"

    private fun ExoPlayer.dropped(): Int? = videoDecoderCounters?.run {
        ensureUpdated()
        droppedBufferCount
    }

    private fun status(title: Title, source: VideoSource, p: ExoPlayer, engine: PlayerEngine): String {
        val label = when {
            p.playbackState == Player.STATE_ENDED -> "Завершено"
            !p.playWhenReady -> "Пауза"
            !engine.rendered || p.playbackState == Player.STATE_BUFFERING ->
                if (engine.attempt == 1) "Загрузка…" else "Загрузка другого источника…"
            else -> "Просмотр"
        }
        val dimensions = engine.dimensions
        val stats = if (dimensions == null) "" else
            "\n${dimensions.first} × ${dimensions.second}  ·  ${p.codec()}  ·  Пропущено кадров: ${p.dropped() ?: "—"}"
        fun time(ms: Long) = if (ms < 0) "—" else DateUtils.formatElapsedTime(ms / 1000)
        return "${title.name}  ·  $label  ·  ${time(p.currentPosition)} / ${time(p.duration)}$stats\n" +
            "${source.attribution}\nOK  Пуск / пауза     ← →  10 с     ↑  Дорожки     ↓  Сведения     Назад  Выход"
    }

    private fun show(message: String) {
        panel.text = message
        panel.visibility = View.VISIBLE
    }

    private fun openTracks(current: ExoPlayer) {
        if (trackDialog != null || isFinishing) return
        val groups = current.currentTracks.groups
        val names = DefaultTrackNameProvider(resources)
        val types = mapOf(TrackKind.VIDEO to C.TRACK_TYPE_VIDEO, TrackKind.AUDIO to C.TRACK_TYPE_AUDIO,
            TrackKind.TEXT to C.TRACK_TYPE_TEXT)
        val tracks = mutableListOf<TrackChoice>()
        groups.forEachIndexed { g, group ->
            val kind = types.entries.firstOrNull { it.value == group.type }?.key ?: return@forEachIndexed
            for (i in 0 until group.length) {
                if (!group.isTrackSupported(i)) continue
                tracks += TrackChoice(kind, names.getTrackName(group.getTrackFormat(i)), g, i, group.isTrackSelected(i))
            }
        }
        val entries = trackMenu(tracks)
        if (entries.isEmpty()) {
            Toast.makeText(this, "Дорожки пока недоступны", Toast.LENGTH_SHORT).show()
            return
        }
        trackDialog = AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Дорожки и качество")
            .setItems(entries.map { it.label }.toTypedArray()) { _, index ->
                if (player !== current) return@setItems
                val entry = entries[index]
                val type = types.getValue(entry.kind)
                val params = current.trackSelectionParameters.buildUpon()
                    .clearOverridesOfType(type)
                    .setTrackTypeDisabled(type, entry.kind == TrackKind.TEXT && entry.choice == null)
                entry.choice?.let { choice ->
                    val group = groups[choice.group].mediaTrackGroup
                    if (current.currentTracks.groups.none { it.mediaTrackGroup == group && it.isTrackSupported(choice.index) }) {
                        Toast.makeText(this, "Список дорожек изменился", Toast.LENGTH_SHORT).show()
                        return@setItems
                    }
                    params.setOverrideForType(TrackSelectionOverride(group, choice.index))
                }
                current.trackSelectionParameters = params.build()
            }
            .setOnDismissListener {
                if (trackDialog === it) {
                    trackDialog = null
                    video.requestFocus()
                }
            }.show()
    }

    private fun handleRemote(event: KeyEvent): Boolean {
        val current = player ?: return false
        val down = event.action == KeyEvent.ACTION_DOWN
        val press = down && event.repeatCount == 0
        when (event.keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
            KeyEvent.KEYCODE_MEDIA_PLAY -> if (press) {
                if (current.playbackState == Player.STATE_ENDED) {
                    current.seekTo(0)
                    current.play()
                } else if (!current.playWhenReady || event.keyCode == KeyEvent.KEYCODE_MEDIA_PLAY) {
                    current.play()
                } else current.pause()
            }
            KeyEvent.KEYCODE_MEDIA_PAUSE -> if (press) current.pause()
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND ->
                if (down && current.isCurrentMediaItemSeekable) current.seekTo((current.currentPosition - 10_000).coerceAtLeast(0))
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ->
                if (down && current.isCurrentMediaItemSeekable) current.seekTo(current.currentPosition + 10_000)
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> if (press) openTracks(current)
            KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_INFO -> Unit
            else -> return false
        }
        showUntil = elapsedRealtime() + 5_000
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("startOver", startOver)
        outState.putBoolean("autoplay", player?.let {
            it.playWhenReady && it.playbackState != Player.STATE_ENDED
        } ?: autoplay)
        super.onSaveInstanceState(outState)
    }

    override fun onStop() {
        trackDialog?.dismiss()
        session?.cancel()
        session = null
        super.onStop()
    }
}
