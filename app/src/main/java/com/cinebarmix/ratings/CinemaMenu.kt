package com.cinebarmix.ratings

import android.widget.Toast
import android.widget.ImageView
import coil.load
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.ui.DefaultTrackNameProvider
import android.view.KeyEvent
import android.widget.SeekBar
import androidx.media3.common.C
import androidx.media3.common.Player
import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import androidx.core.graphics.drawable.toDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.BaseAdapter
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import kotlin.math.roundToInt

internal fun cinemaFocus(radius: Float) = GradientDrawable(
    GradientDrawable.Orientation.TL_BR,
    intArrayOf(0xFFF8FBFF.toInt(), 0xFFD4DFEF.toInt(), 0xFFEFF4FF.toInt())
).apply {
    cornerRadius = radius
    setStroke(1, 0x90FFFFFF.toInt())
}

internal fun Activity.cinemaMenu(
    heading: String,
    labels: List<String>,
    current: Int,
    compact: Boolean = false,
    bottomInsetPx: Int = 0,
    anime: Boolean = false,
    previews: List<String?> = emptyList(),
    choose: (Int) -> Unit
): Dialog {
    val config = resources.configuration
    fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()
    val withArt = previews.any { it != null }
    val width = if (withArt) (config.screenWidthDp * .36f).roundToInt().coerceIn(360, 800)
        else if (compact) (config.screenWidthDp * .19f).roundToInt().coerceIn(220, 500)
        else (config.screenWidthDp * .29f).roundToInt().coerceIn(300, 760)
    val dialog = Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setCanceledOnTouchOutside(true)
    val panel = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xEE242221.toInt(), 0xF0141414.toInt())).apply {
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), 0x36FFFFFF)
        }
        setPadding(dp(8), dp(6), dp(8), dp(10))
    }
    val header = LinearLayout(this).apply {
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), 0, dp(10), 0)
    }
    header.addView(TextView(this).apply {
        text = heading
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
    }, LinearLayout.LayoutParams(0, -2, 1f))
    if (!anime || !compact) header.addView(TextView(this).apply {
        text = labels.size.toString()
        setTextColor(0xAAFFFFFF.toInt())
    })
    panel.addView(header, -1, dp(46))
    val active = intArrayOf(android.R.attr.state_selected)
    val pressed = intArrayOf(android.R.attr.state_pressed)
    val normal = intArrayOf()
    val list = ListView(this).apply {
        contentDescription = heading
        selector = Color.TRANSPARENT.toDrawable()
        divider = Color.TRANSPARENT.toDrawable()
        dividerHeight = dp(3)
        isVerticalScrollBarEnabled = false
        adapter = object : BaseAdapter() {
            override fun getCount() = labels.size
            override fun getItem(position: Int) = labels[position]
            override fun getItemId(position: Int) = position.toLong()
            override fun getView(position: Int, recycled: View?, parent: ViewGroup): View {
                val checked = position == current
                val row = if (!withArt) null else recycled as? LinearLayout ?: LinearLayout(this@cinemaMenu).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(8), dp(6), 0, dp(6))
                    addView(ImageView(context).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        background = GradientDrawable().apply {
                            setColor(0x30141414)
                            cornerRadius = dp(6).toFloat()
                        }
                        clipToOutline = true
                    }, dp(96), dp(54))
                    addView(TextView(context).apply { isDuplicateParentStateEnabled = true },
                        LinearLayout.LayoutParams(0, -2, 1f))
                }
                if (row != null) (row.getChildAt(0) as ImageView).load(previews.getOrNull(position))
                val label = row?.getChildAt(1) as? TextView ?: recycled as? TextView ?: TextView(this@cinemaMenu)
                label.apply {
                    text = getItem(position)
                    gravity = Gravity.CENTER_VERTICAL
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    minHeight = dp(48)
                    setPadding(dp(12), dp(8), dp(12), dp(8))
                    setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16f)
                    typeface = if (checked) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                    val ink = 0xFF161B24.toInt()
                    setTextColor(ColorStateList(arrayOf(active, pressed, normal),
                        intArrayOf(ink, ink, if (checked) 0xFFFFD697.toInt() else Color.WHITE)))
                    if (anime) {
                        setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0,
                            if (checked) R.drawable.cinema_check else 0, 0)
                        compoundDrawablePadding = dp(6)
                        compoundDrawableTintList = textColors
                    }
                    (row ?: this).background = StateListDrawable().apply {
                        addState(active, cinemaFocus(dp(10).toFloat()))
                        addState(pressed, cinemaFocus(dp(10).toFloat()))
                        addState(normal, GradientDrawable().apply {
                            cornerRadius = dp(10).toFloat()
                            setColor(if (checked) 0x30F5AE23 else Color.TRANSPARENT)
                        })
                    }
                }
                return row ?: label
            }
        }
        setOnItemClickListener { _, _, index, _ ->
            dialog.dismiss()
            choose(index)
        }
    }
    panel.addView(list, LinearLayout.LayoutParams(-1, -2, 1f))
    dialog.setContentView(panel)
    dialog.window?.apply {
        setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setGravity(Gravity.END or Gravity.BOTTOM)
        val screen = dp(config.screenHeightDp)
        val inset = maxOf(dp(110), bottomInsetPx).coerceAtMost(screen / 2)
        attributes = attributes.apply {
            x = dp((config.screenWidthDp / 50).coerceIn(12, 60))
            y = inset
        }
        val cap = minOf((screen * .65f).roundToInt(), screen - inset - dp(16))
        val w = dp(width.coerceAtMost(config.screenWidthDp * 88 / 100))
        panel.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(cap, View.MeasureSpec.AT_MOST))
        setLayout(w, panel.measuredHeight)
    }
    if (anime) {
        dialog.setOnKeyListener { _, key, event ->
            val selected = list.selectedItemPosition
            when (key) {
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (event.action == KeyEvent.ACTION_DOWN) dialog.dismiss()
                    true
                }
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                    val up = key == KeyEvent.KEYCODE_DPAD_UP
                    if (selected != (if (up) 0 else labels.lastIndex)) return@setOnKeyListener false
                    if (event.action == KeyEvent.ACTION_DOWN) list.setSelection(if (up) labels.lastIndex else 0)
                    true
                }
                else -> false
            }
        }
    }
    dialog.show()
    list.requestFocus()
    if (anime) list.setSelectionFromTop(current.coerceAtLeast(0), (list.measuredHeight - dp(if (withArt) 66 else 48)).coerceAtLeast(0) / 2)
    else list.setSelection(current.coerceAtLeast(0))
    return dialog
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun Activity.cinemaTracks(
    current: Player, inset: Int, captionsOnly: Boolean, anime: Boolean = false, valid: () -> Boolean
): Dialog? {
    val groups = current.currentTracks.groups
    val names = DefaultTrackNameProvider(resources)
    val types = mapOf(TrackKind.VIDEO to C.TRACK_TYPE_VIDEO, TrackKind.AUDIO to C.TRACK_TYPE_AUDIO,
        TrackKind.TEXT to C.TRACK_TYPE_TEXT)
    val tracks = mutableListOf<TrackChoice>()
    groups.forEachIndexed { g, group ->
        val kind = types.entries.firstOrNull { it.value == group.type }?.key ?: return@forEachIndexed
        if (captionsOnly && kind != TrackKind.TEXT) return@forEachIndexed
        for (i in 0 until group.length) {
            if (!group.isTrackSupported(i)) continue
            tracks += TrackChoice(kind, names.getTrackName(group.getTrackFormat(i)), g, i, group.isTrackSelected(i))
        }
    }
    val entries = trackMenu(tracks)
    if (entries.isEmpty()) {
        Toast.makeText(this, "Дорожки пока недоступны", Toast.LENGTH_SHORT).show()
        return null
    }
    val labels = entries.map {
        if (anime) it.label.removePrefix("Субтитры · ").removeSuffix("  ✓") else it.label
    }
    val active = entries.indexOfFirst { it.choice?.selected == true }
    return cinemaMenu(if (captionsOnly) "Субтитры" else "Дорожки и качество", labels,
        if (anime) active.coerceAtLeast(0) else active, compact = anime, bottomInsetPx = inset, anime = anime) { index ->
        if (!valid()) return@cinemaMenu
        val entry = entries[index]
        val type = types.getValue(entry.kind)
        val params = current.trackSelectionParameters.buildUpon()
            .clearOverridesOfType(type)
            .setTrackTypeDisabled(type, entry.kind == TrackKind.TEXT && entry.choice == null)
        entry.choice?.let { choice ->
            val group = groups[choice.group].mediaTrackGroup
            if (current.currentTracks.groups.none { it.mediaTrackGroup == group && it.isTrackSupported(choice.index) }) {
                Toast.makeText(this, "Список дорожек изменился", Toast.LENGTH_SHORT).show()
                return@cinemaMenu
            }
            params.setOverrideForType(TrackSelectionOverride(group, choice.index))
        }
        current.trackSelectionParameters = params.build()
    }
}

internal fun Activity.cinemaVolume(initial: Int, inset: Int, change: (Int) -> Unit): Dialog {
    val config = resources.configuration
    fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()
    val dialog = Dialog(this, android.R.style.Theme_Material_Dialog_NoActionBar)
    dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
    dialog.setCanceledOnTouchOutside(true)
    val title = TextView(this).apply {
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18f)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
    }
    val slider = SeekBar(this).apply {
        max = 100
        progress = initial
        isFocusableInTouchMode = true
        progressTintList = ColorStateList.valueOf(0xFFF5AE23.toInt())
        thumbTintList = progressTintList
        fun display(value: Int) {
            title.text = "Громкость · $value%"
            contentDescription = title.text
        }
        display(progress)
        setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onStartTrackingTouch(bar: SeekBar) = Unit
            override fun onStopTrackingTouch(bar: SeekBar) = Unit
            override fun onProgressChanged(bar: SeekBar, value: Int, user: Boolean) {
                display(value)
                change(value)
            }
        })
    }
    dialog.setContentView(LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xEE242221.toInt(), 0xF0141414.toInt())).apply {
            cornerRadius = dp(20).toFloat()
            setStroke(dp(1), 0x36FFFFFF)
        }
        setPadding(dp(10), dp(12), dp(10), dp(4))
        addView(title, -1, dp(30))
        addView(slider, -1, dp(48))
    })
    dialog.window?.apply {
        setBackgroundDrawable(Color.TRANSPARENT.toDrawable())
        clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        setGravity(Gravity.START or Gravity.BOTTOM)
        attributes = attributes.apply {
            x = dp((config.screenWidthDp / 50).coerceIn(12, 60))
            y = maxOf(dp(110), inset).coerceAtMost(dp(config.screenHeightDp / 2))
        }
        setLayout(dp(minOf(300, config.screenWidthDp * 88 / 100)), -2)
    }
    // The opening OK press can deliver its key-up to the new window.
    var confirmPressed = false
    dialog.setOnKeyListener { _, key, event ->
        val step = when (key) {
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_DOWN -> -5
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_UP -> 5
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> 0
            else -> return@setOnKeyListener false
        }
        if (event.action == KeyEvent.ACTION_DOWN) {
            if (step != 0) slider.progress += step
            else if (event.repeatCount == 0) confirmPressed = true
        } else if (event.action == KeyEvent.ACTION_UP && step == 0 && confirmPressed) {
            confirmPressed = false
            if (!event.isCanceled) dialog.dismiss()
        }
        true
    }
    dialog.show()
    slider.requestFocus()
    return dialog
}
