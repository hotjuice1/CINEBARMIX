package com.cinebarmix.ratings

import android.os.Bundle
import android.app.Dialog
import android.graphics.Color
import android.view.Gravity
import android.widget.TextView
import androidx.activity.ComponentActivity

internal abstract class OnlinePlayerActivity : ComponentActivity() {
    protected abstract val episodeLabel: String?
    protected open val videoQueue: String? = null
    protected val id by lazy { intent.getStringExtra("id").orEmpty() }
    protected var episode = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        episode = savedInstanceState?.getString("episode") ?: intent.getStringExtra("episode").orEmpty()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("episode", episode)
        super.onSaveInstanceState(outState)
    }

    protected val playback by lazy { getSharedPreferences("playback", MODE_PRIVATE) }
    protected val historyCard by lazy {
        OnlineLibrary.decode(intent.getStringExtra("historyCard")).singleOrNull()
    }
    protected var picker: Dialog? = null

    protected fun message(text: String) {
        setContentView(TextView(this).apply {
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            textSize = 20f
            this.text = text
        })
    }

    protected fun updateHistory(edit: android.content.SharedPreferences.Editor, ms: Long): android.content.SharedPreferences.Editor {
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
            edit.putString("episode/$key", episode)
                .putString("label/$key", episodeLabel?.take(160) ?: intent.getStringExtra("subtitle")?.substringAfter(" · "))
            if (!card.anime) edit.putString("queue/$key", videoQueue)
        }
        return edit
    }
}
