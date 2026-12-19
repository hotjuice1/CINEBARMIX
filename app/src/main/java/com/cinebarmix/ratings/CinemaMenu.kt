package com.cinebarmix.ratings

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
    choose: (Int) -> Unit
): Dialog {
    val config = resources.configuration
    fun dp(n: Int) = (n * resources.displayMetrics.density).roundToInt()
    val width = if (compact) (config.screenWidthDp * .19f).roundToInt().coerceIn(220, 500)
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
    header.addView(TextView(this).apply {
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
                return (recycled as? TextView ?: TextView(this@cinemaMenu)).apply {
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
                    background = StateListDrawable().apply {
                        addState(active, cinemaFocus(dp(10).toFloat()))
                        addState(pressed, cinemaFocus(dp(10).toFloat()))
                        addState(normal, GradientDrawable().apply {
                            cornerRadius = dp(10).toFloat()
                            setColor(if (checked) 0x30F5AE23 else Color.TRANSPARENT)
                        })
                    }
                }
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
    dialog.show()
    list.requestFocus()
    list.setSelection(current.coerceAtLeast(0))
    return dialog
}
