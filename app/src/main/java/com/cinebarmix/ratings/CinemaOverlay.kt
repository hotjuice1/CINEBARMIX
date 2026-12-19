package com.cinebarmix.ratings

import android.app.Activity
import android.content.res.ColorStateList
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

/** One controller for direct media and AniLiberty. The video retains D-pad focus. */
internal class CinemaOverlay(
    activity: Activity,
    title: String,
    subtitle: String,
    multipleEpisodes: Boolean = false,
    diagnostics: Boolean = false,
    volumeControl: (() -> Unit)? = null,
    private val command: (Int) -> Unit
) : FrameLayout(activity) {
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
    private val seek = SeekBar(context)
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
        setPadding(dp(11), 0, dp(11), 0)
        minWidth = dp(48)
        setOnClickListener {
            wake()
            action()
        }
        controls.add(this)
        bar.addView(this, LinearLayout.LayoutParams(-2, dp(46)))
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
        button("Назад на 10 секунд", "", KeyEvent.KEYCODE_MEDIA_REWIND, R.drawable.cinema_back)
        button("Вперёд на 10 секунд", "", KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, R.drawable.cinema_forward)
        if (volumeControl != null) {
            button("Громкость", "", icon = R.drawable.cinema_volume, action = volumeControl)
        }
        next = if (multipleEpisodes) {
            button("Серии", "Серии", KeyEvent.KEYCODE_GUIDE, R.drawable.cinema_episodes)
            button("Следующая серия", "", KeyEvent.KEYCODE_MEDIA_NEXT, R.drawable.cinema_next)
        } else null
        bar.addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
        captions = button("Субтитры", "", KeyEvent.KEYCODE_CAPTIONS, R.drawable.cinema_captions)
        captions.visibility = GONE
        captions.isEnabled = false
        if (diagnostics) button("Диагностика", "Инфо", KeyEvent.KEYCODE_INFO)
        menu = button("Дорожки и качество", "Дорожки", KeyEvent.KEYCODE_MENU, R.drawable.cinema_quality)
        bottom.addView(bar, -1, -2)
        addView(bottom, LayoutParams(-1, -2, Gravity.BOTTOM))
        setOnClickListener { if (showing && current?.isPlaying == true) hide() else wake() }
        message("Загрузка…")
    }

    fun showEpisode(title: String, hasNext: Boolean) {
        subtitleView.text = title
        next?.isEnabled = hasNext
        next?.alpha = if (hasNext) 1f else .35f
        select(-1)
        wake()
    }

    private fun clock(position: Long, duration: Long) {
        fun format(ms: Long) = DateUtils.formatElapsedTime(ms.coerceAtLeast(0) / 1000)
        time.text = if (duration > 0) "${format(position)} / ${format(duration)}" else format(position)
    }

    private fun select(index: Int) {
        selected = index
        seek.isSelected = index == timelineFocus
        seek.background = if (seek.isSelected) GradientDrawable().apply {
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
                KeyEvent.KEYCODE_DPAD_DOWN -> select(if (selected < 0) 0 else -1)
                KeyEvent.KEYCODE_DPAD_UP -> select(if (seek.isEnabled) timelineFocus else -1)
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
        select(-1)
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
            if (!hasText && captions.isSelected) select(-1)
        }
        menu.text = menuLabel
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
