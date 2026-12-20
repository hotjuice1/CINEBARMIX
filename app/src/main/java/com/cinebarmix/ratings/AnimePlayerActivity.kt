package com.cinebarmix.ratings

import android.view.KeyEvent
import android.view.ViewGroup
import android.widget.FrameLayout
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

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class AnimePlayerActivity : OnlinePlayerActivity() {
    override val episodeLabel get() = playlist.getOrNull(episodeIndex)?.title
    private var playlist = emptyList<PlayableEpisode>()
    private val episodeIndex get() = playlist.indexOfFirst { it.key == episode }
    private val progress by lazy { getSharedPreferences("anime_progress", MODE_PRIVATE) }
    private val progressKey get() = "$id/$episode"
    private var loading: Job? = null
    private var player: ExoPlayer? = null
    private var video: PlayerView? = null
    private var panel: CinemaOverlay? = null
    private var clock: Job? = null
    private var streams = emptyList<Stream>()
    private var selected = 0
    private var rendered = false
    private var position = 0L

    override fun onStart() {
        super.onStart()
        if (getSharedPreferences("settings", 0).getBoolean("only4k", false)) return finish()
        message("Загрузка серии…")
        loading = lifecycleScope.launch {
            playlist = try {
                withContext(Dispatchers.IO) {
                    AnimeSources.playlist(OnlineCatalog.animeRelease(id), id)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return@launch message("Не удалось загрузить серию. Проверьте подключение.")
            }
            if (episodeIndex < 0) return@launch message("Серия недоступна для просмотра")
            startAnime()
        }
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
            "", animeEpisodes = playlist.size) { key ->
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
                    else -> ""
                }
                if (picker?.isShowing == true) overlay.wake()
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
        rendered = false
        selected = index
        val subtitle = listOfNotNull(
            episodeLabel?.take(160)?.takeIf { playlist.size > 1 },
            "${streams[index].height}p",
            historyCard?.original?.takeIf { it.isNotBlank() }
        ).joinToString(" · ")
        panel?.showEpisode(subtitle, episodeIndex < playlist.lastIndex)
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
        select(target.qualityIndex(height))
    }

    private fun chooseEpisode() {
        if (playlist.size < 2 || picker?.isShowing == true) return
        picker = cinemaMenu("Серии", playlist.map { it.title }, episodeIndex,
            previews = playlist.map { animeImageUrl(it.previewPath) },
            bottomInsetPx = panel?.menuInsetPx ?: 0, anime = true) { index ->
            if (index != episodeIndex) switchEpisode(index)
        }
    }

    private fun chooseQuality() {
        if (picker?.isShowing == true) return
        picker = cinemaMenu("Качество", streams.map { "${it.height}p" }, selected,
            compact = true, bottomInsetPx = panel?.menuInsetPx ?: 0, anime = true) { index ->
            if (index != selected) select(index)
        }
    }

    private fun handleRemote(event: KeyEvent): Boolean {
        if (panel?.navigate(event) == true) return true
        val command = when (event.keyCode) {
            KeyEvent.KEYCODE_CAPTIONS -> "captions"
            KeyEvent.KEYCODE_GUIDE -> "episodes"
            KeyEvent.KEYCODE_MEDIA_NEXT -> "next"
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "previous"
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "toggle"
            KeyEvent.KEYCODE_MEDIA_PLAY -> "play"
            KeyEvent.KEYCODE_MEDIA_PAUSE -> "pause"
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> "left"
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> "right"
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_MENU -> "quality"
            else -> return false
        }
        val engine = player ?: return false
        if (event.action != KeyEvent.ACTION_DOWN ||
            (event.repeatCount > 0 && command != "left" && command != "right")) return true
        when (command) {
            "episodes" -> chooseEpisode()
            "next" -> switchEpisode(episodeIndex + 1)
            "previous" -> switchEpisode(episodeIndex - 1)
            "captions" -> if (picker?.isShowing != true && !isFinishing) {
                picker = cinemaTracks(engine, panel?.menuInsetPx ?: 0, captionsOnly = true, anime = true) { player === engine }
            }
            "quality" -> chooseQuality()
            "left", "right" -> engine.seekFromRemote(forward = command == "right", repeated = event.repeatCount > 0)
            "pause" -> engine.pause()
            else -> if (command == "toggle" && engine.playWhenReady && engine.playbackState != Player.STATE_ENDED) {
                engine.pause()
            } else {
                if (engine.playbackState == Player.STATE_ENDED) engine.seekTo(0)
                engine.play()
            }
        }
        panel?.wake()
        return true
    }

    override fun onPause() {
        player?.pause()
        savePosition()
        super.onPause()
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
        super.onStop()
    }
}
