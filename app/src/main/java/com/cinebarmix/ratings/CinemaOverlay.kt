package com.cinebarmix.ratings

import android.app.Activity
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.text.TextUtils
import android.text.format.DateUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.media3.common.Player
import kotlin.math.roundToInt

internal object CinemaTime {
    fun format(ms: Long): String {
        val seconds = ms.coerceAtLeast(0) / 1000
        val hours = seconds / 3600
        val minutes = (seconds / 60 % 60).toString()
        val prefix = if (hours > 0) "$hours:" + minutes.padStart(2, '0') else minutes
        return "$prefix:" + (seconds % 60).toString().padStart(2, '0')
    }

    fun remoteTarget(position: Long, duration: Long, forward: Boolean, repeated: Boolean): Long? {
        if (duration <= 0) return null
        val step = if (repeated) 30_000L else 10_000L
        val start = position.coerceIn(0, duration)
        return if (forward) start + minOf(step, duration - start) else (start - step).coerceAtLeast(0)
    }

    fun progress(position: Long, duration: Long): Int =
        if (duration <= 0) 0 else (position.coerceIn(0, duration).toDouble() / duration * 1000).roundToInt()

    fun seek(value: Int, duration: Long): Long =
        if (duration <= 0) 0 else (duration * (value.coerceIn(0, 1000) / 1000.0)).toLong()
}

internal fun Player.seekFromRemote(forward: Boolean, repeated: Boolean) {
    if (!isCurrentMediaItemSeekable) return
    CinemaTime.remoteTarget(currentPosition, duration, forward, repeated)?.let { seekTo(it) }
}

internal enum class AnimeNavigation { DEFAULT, WAKE, SEEK, FOCUS_PLAY, ACTIVATE }

internal fun animeNavigation(code: Int, visible: Boolean, timeline: Boolean, seekable: Boolean): AnimeNavigation {
    val horizontal = code == KeyEvent.KEYCODE_DPAD_LEFT || code == KeyEvent.KEYCODE_DPAD_RIGHT
    val confirm = code == KeyEvent.KEYCODE_DPAD_CENTER || code == KeyEvent.KEYCODE_ENTER ||
        code == KeyEvent.KEYCODE_SPACE
    val vertical = code == KeyEvent.KEYCODE_DPAD_UP || code == KeyEvent.KEYCODE_DPAD_DOWN
    return when {
        horizontal && (!visible || timeline) && seekable -> AnimeNavigation.SEEK
        !visible && (horizontal || vertical || confirm) -> AnimeNavigation.WAKE
        timeline && (confirm || code == KeyEvent.KEYCODE_DPAD_DOWN) -> AnimeNavigation.FOCUS_PLAY
        timeline && (vertical || horizontal) -> AnimeNavigation.WAKE
        confirm -> AnimeNavigation.ACTIVATE
        else -> AnimeNavigation.DEFAULT
    }
}

/** One controller for direct media and AniLiberty. The video retains D-pad focus. */
internal class CinemaOverlay(
    activity: Activity,
    title: String,
    subtitle: String,
    animeEpisodes: Int = 0,
    diagnostics: Boolean = false,
    volumeControl: (() -> Unit)? = null,
    private val command: (Int) -> Unit
) : FrameLayout(activity) {
    private val anime = animeEpisodes > 0
    private val density = resources.displayMetrics.density
    private fun dp(value: Int) = (value * density).roundToInt()
    private val widthDp = resources.configuration.screenWidthDp
    private val side = dp((widthDp / 50).coerceIn(12, 60))
    private val controls = mutableListOf<TextView>()
    private val timelineFocus = -2
    private var selected = -1
    private var showing = true
    private var until = 0L
    private var dragging = false
    private var current: Player? = null
    private val bottom = LinearLayout(context)
    private val notice = label(14)
    private val time = label(14)
    private val seek = if (!anime) SeekBar(context) else object : SeekBar(activity) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        init {
            setPadding(dp(12), 0, dp(12), 0)
            background = null
            thumb = null
            thumbOffset = 0
        }

        // Retain SeekBar touch and accessibility handling. Only the thumb shows focus.
        override fun onDraw(canvas: Canvas) {
            val left = paddingLeft.toFloat()
            val right = (width - paddingRight).toFloat()
            val y = height / 2f
            val x = left + (right - left) * progress / max
            val radius = 3f * density
            paint.color = 0x45FFFFFF
            canvas.drawRoundRect(left, y - radius, right, y + radius, radius, radius, paint)
            paint.color = 0xFFFFE36B.toInt()
            canvas.drawRoundRect(left, y - radius, x, y + radius, radius, radius, paint)
            if (isSelected) paint.color = 0xFFFFF1B0.toInt()
            canvas.drawCircle(x, y, (if (isSelected) 9.75f else 7.5f) * density, paint)
        }
    }
    private val bar = LinearLayout(context)
    private val toggle: TextView
    private val menu: TextView
    private val subtitleView = label(15)
    private val next: TextView?
    private val captions: TextView

    private fun label(size: Int) = TextView(context).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, size.toFloat())
        setTextColor(Color.WHITE)
        setShadowLayer(dp(5).toFloat(), 0f, 2f, Color.BLACK)
        gravity = Gravity.CENTER
    }

    private var playingIcon = false

    private fun button(name: String, caption: String, key: Int = 0, icon: Int = 0,
                       action: () -> Unit = { command(key) }) = label(17).apply {
        if (icon != 0) setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        compoundDrawablePadding = if (caption.isEmpty()) 0 else dp(7)
        compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
        text = caption
        contentDescription = name
        typeface = Typeface.DEFAULT_BOLD
        val padding = dp(if (!anime) 11 else if (widthDp < 540) 5 else 9)
        setPadding(padding, 0, padding, 0)
        minWidth = dp(if (!anime) 48 else if (widthDp < 540) 36 else 44)
        setOnClickListener {
            wake()
            if (anime) select(controls.indexOf(this))
            action()
        }
        controls.add(this)
        bar.addView(this, LinearLayout.LayoutParams(-2, dp(if (anime) 44 else 46)).apply {
            if (anime && controls.size > 1) marginStart = dp((widthDp * .0075f).roundToInt().coerceIn(4, 24))
        })
    }

    init {
        descendantFocusability = FOCUS_BLOCK_DESCENDANTS
        val top = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(0xAA000000.toInt(), Color.TRANSPARENT))
            setPadding(dp(widthDp * 12 / 100), dp(20), dp(widthDp * 12 / 100), dp(28))
            addView(label((widthDp * .028f).roundToInt().coerceIn(24, 72)).apply {
                text = title
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, -1, -2)
            addView(subtitleView.apply {
                text = subtitle
                setPadding(0, dp(6), 0, 0)
                setTextColor(0xDDFFFFFF.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, -1, -2)
        }
        addView(top, LayoutParams(-1, -2, Gravity.TOP))
        bottom.orientation = LinearLayout.VERTICAL
        bottom.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.TRANSPARENT, 0xBB000000.toInt(), 0xEE000000.toInt()))
        bottom.setPadding(side, dp(34), side, dp(15))
        notice.gravity = Gravity.START
        bottom.addView(notice, -1, -2)
        val timeline = LinearLayout(context).apply { gravity = Gravity.CENTER_VERTICAL }
        val gold = ColorStateList.valueOf(0xFFF5AE23.toInt())
        seek.max = 1000
        seek.thumbTintList = gold
        seek.progressTintList = gold
        seek.contentDescription = "Перемотка"
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar) { dragging = true }
            override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                val duration = current?.duration ?: return
                if (user) clock(CinemaTime.seek(value, duration), duration)
            }
            override fun onStopTrackingTouch(bar: SeekBar) {
                dragging = false
                current?.takeIf { it.isCurrentMediaItemSeekable && it.duration > 0 }?.let {
                    it.seekTo(CinemaTime.seek(bar.progress, it.duration))
                }
                wake()
            }
        })
        timeline.addView(seek, LinearLayout.LayoutParams(0, dp(42), 1f))
        time.fontFeatureSettings = "'tnum'"
        timeline.addView(time)
        bottom.addView(timeline, -1, -2)
        toggle = button("Воспроизведение", "", KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, R.drawable.cinema_play)
        next = if (animeEpisodes > 1) {
            button("Следующая серия", "", KeyEvent.KEYCODE_MEDIA_NEXT, R.drawable.cinema_next)
        } else null
        button("Назад на 10 секунд", "", KeyEvent.KEYCODE_MEDIA_REWIND, R.drawable.cinema_back)
        button("Вперёд на 10 секунд", "", KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, R.drawable.cinema_forward)
        if (volumeControl != null) {
            button("Громкость", "", icon = R.drawable.cinema_volume, action = volumeControl)
        }
        bar.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        if (next != null) {
            val label = when {
                widthDp >= 540 -> "Сезоны и серии"
                widthDp >= 400 -> "Серии"
                else -> ""
            }
            button("Сезоны и серии", label, KeyEvent.KEYCODE_GUIDE, R.drawable.cinema_episodes)
                .setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14f)
        }
        val quality = if (anime) button("Качество", "", KeyEvent.KEYCODE_MENU, R.drawable.cinema_quality) else null
        captions = button("Субтитры", "", KeyEvent.KEYCODE_CAPTIONS, R.drawable.cinema_captions)
        captions.visibility = GONE
        captions.isEnabled = false
        if (diagnostics) button("Диагностика", "Инфо", KeyEvent.KEYCODE_INFO)
        menu = quality ?: button("Дорожки и качество", "Дорожки", KeyEvent.KEYCODE_MENU, R.drawable.cinema_quality)
        bottom.addView(bar, -1, -2)
        addView(bottom, LayoutParams(-1, -2, Gravity.BOTTOM))
        setOnClickListener {
            when {
                !showing -> wake()
                anime -> command(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)
                current?.isPlaying == true -> hide()
                else -> wake()
            }
        }
        message("Загрузка…")
    }

    fun showEpisode(title: String, hasNext: Boolean) {
        subtitleView.text = title
        next?.isEnabled = hasNext
        next?.alpha = if (hasNext) 1f else .35f
        if (selected == -1 || (next?.isSelected == true && !hasNext)) select(0)
        wake()
    }

    private fun clock(position: Long, duration: Long) {
        if (anime) {
            time.text = "${CinemaTime.format(position)} / ${CinemaTime.format(duration)}"
            return
        }
        fun format(ms: Long) = DateUtils.formatElapsedTime(ms.coerceAtLeast(0) / 1000)
        time.text = if (duration > 0) "${format(position)} / ${format(duration)}" else format(position)
    }

    private fun select(index: Int) {
        selected = index
        seek.isSelected = index == timelineFocus
        seek.background = if (!anime && seek.isSelected) GradientDrawable().apply {
            setColor(0x20FFFFFF)
            cornerRadius = dp(21).toFloat()
            setStroke(dp(1), 0xDDFFC66B.toInt())
        } else null
        if (seek.isSelected) seek.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SELECTED)
        controls.forEachIndexed { i, control ->
            control.isSelected = i == index
            control.background = if (i == index) cinemaFocus(dp(24).toFloat()) else null
            control.setTextColor(if (i == index) 0xFF161B24.toInt() else Color.WHITE)
            control.compoundDrawableTintList = ColorStateList.valueOf(control.currentTextColor)
            control.setShadowLayer(if (i == index) 0f else dp(5).toFloat(), 0f, 2f, Color.BLACK)
        }
        if (index >= 0) controls[index].sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_SELECTED)
    }

    fun navigate(event: KeyEvent): Boolean {
        if (current == null) return false
        val code = event.keyCode
        if (anime) {
            val action = animeNavigation(code, showing, selected == timelineFocus, seek.isEnabled)
            if (action != AnimeNavigation.DEFAULT) {
                if (event.action != KeyEvent.ACTION_DOWN) return true
                wake()
                when (action) {
                    AnimeNavigation.SEEK -> {
                        if (selected != timelineFocus) select(timelineFocus)
                        return false // The player handles the seek, including long presses.
                    }
                    AnimeNavigation.FOCUS_PLAY -> select(0)
                    AnimeNavigation.ACTIVATE -> if (event.repeatCount == 0) controls.getOrNull(selected)?.performClick()
                    else -> Unit
                }
                return true
            }
        }
        // Left/right and OK on the timeline use the player's normal seek and play handlers.
        if (selected == timelineFocus && code != KeyEvent.KEYCODE_DPAD_DOWN) {
            if (code != KeyEvent.KEYCODE_DPAD_UP) return false
            if (event.action == KeyEvent.ACTION_DOWN) select(-1)
            return true
        }
        if (selected == -1 && code != KeyEvent.KEYCODE_DPAD_DOWN) return false
        if (code !in listOf(KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_UP,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER)) return false
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            wake()
            when (code) {
                KeyEvent.KEYCODE_DPAD_DOWN -> if (!anime) select(if (selected < 0) 0 else -1)
                KeyEvent.KEYCODE_DPAD_UP -> if (seek.isEnabled) select(timelineFocus) else if (!anime) select(-1)
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    val step = if (code == KeyEvent.KEYCODE_DPAD_LEFT) -1 else 1
                    var target = selected + step
                    while (target in controls.indices && !controls[target].isEnabled) target += step
                    if (target in controls.indices) select(target)
                }
                else -> controls[selected].performClick()
            }
        }
        return true
    }

    fun wake() {
        until = SystemClock.elapsedRealtime() + 3500
        if (!showing) {
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_AUTO
            showing = true
            animate().alpha(1f).setDuration(160).start()
        }
    }

    // A tap on an invisible control should only reveal the panel.
    override fun onInterceptTouchEvent(event: MotionEvent): Boolean =
        !showing || super.onInterceptTouchEvent(event)

    private fun hide() {
        if (!showing) return
        showing = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        if (!anime) select(-1)
        animate().alpha(0f).setDuration(160).start()
    }

    // Keep the entire caption above the seek bar readable while the drawer is open.
    val menuInsetPx get() = bottom.height - bottom.paddingTop + dp(8)

    fun message(text: String) {
        current = null
        select(-1)
        dragging = false
        notice.visibility = VISIBLE
        notice.text = text
        bar.visibility = GONE
        seek.visibility = GONE
        time.visibility = GONE
        wake()
    }

    fun render(player: Player, text: String, menuLabel: String) {
        if (current !== player) {
            current = player
            dragging = false
            wake()
        }
        if (player.isPlaying && !dragging && SystemClock.elapsedRealtime() >= until) {
            hide()
            return
        }
        if (!player.isPlaying) wake()
        bar.visibility = VISIBLE
        seek.visibility = VISIBLE
        time.visibility = VISIBLE
        notice.visibility = if (text.isEmpty()) GONE else VISIBLE
        notice.text = text
        val hasText = player.currentTracks.isTypeSupported(androidx.media3.common.C.TRACK_TYPE_TEXT)
        if (hasText != captions.isEnabled) {
            captions.isEnabled = hasText
            captions.visibility = if (hasText) VISIBLE else GONE
            if (!hasText && captions.isSelected) select(if (anime) 0 else -1)
        }
        if (!anime) {
            menu.text = menuLabel
        }
        menu.contentDescription = if (menuLabel.endsWith("p")) "Качество · $menuLabel" else menuLabel
        val playing = player.playWhenReady && player.playbackState != Player.STATE_ENDED
        if (playing != playingIcon) {
            playingIcon = playing
            val icon = if (playing) R.drawable.cinema_pause else R.drawable.cinema_play
            toggle.setCompoundDrawablesRelativeWithIntrinsicBounds(icon, 0, 0, 0)
        }
        toggle.contentDescription = if (playing) "Пауза" else "Воспроизведение"
        seek.isEnabled = player.isCurrentMediaItemSeekable && player.duration > 0
        if (!dragging) {
            seek.progress = CinemaTime.progress(player.currentPosition, player.duration)
            seek.secondaryProgress = CinemaTime.progress(player.bufferedPosition, player.duration)
            clock(player.currentPosition, player.duration)
        }
    }
}
