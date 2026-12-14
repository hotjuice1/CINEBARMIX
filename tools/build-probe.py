"""Generate an emulator-only application in the disposable CI checkout after all deliverable builds."""
import os
from pathlib import Path

if os.getenv("GITHUB_ACTIONS") != "true" or os.getenv("RUNNER_ENVIRONMENT") != "github-hosted":
    raise SystemExit("Only run in a disposable GitHub-hosted CI checkout")

src = Path("app/src/main/java/com/cinebarmix/ratings")


def edit(path, old, new):
    text = path.read_text()
    if text.count(old) != 1:
        raise ValueError(f"Unexpected probe insertion point in {path}")
    path.write_text(text.replace(old, new))


edit(Path("app/build.gradle.kts"), 'applicationId = "com.cinebarmix"', 'applicationId = "com.cinebarmix.probe"')
edit(src / "MainActivity.kt", "super.onCreate(savedInstanceState)", '''super.onCreate(savedInstanceState)
        if (intent.hasExtra("probe")) {
            startActivity(Intent(this, PlayerActivity::class.java).putExtra("titleKey", "Q282456")
                .putExtra("probe", intent.getStringExtra("probe")))
            return
        }''')
p = src / "PlayerActivity.kt"
edit(p, "import android.graphics.Color", """import android.graphics.Color
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.util.concurrent.atomic.AtomicBoolean""")
edit(p, "val support = detectAvc()", "val support = detectAvc().copy(hardwareUhd = false)")
edit(p, "val current = ExoPlayer.Builder(this).build()", '''val fault = intent.getStringExtra("probe")
        val armed = AtomicBoolean(false)
        var frozen: Int? = null
        val builder = ExoPlayer.Builder(this)
        if (engine.attempt == 1) {
            val inputs = DataSource.Factory {
                val upstream = DefaultHttpDataSource.Factory().createDataSource()
                object : DataSource by upstream {
                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        if (armed.get() && fault == "network") throw HttpDataSource.HttpDataSourceException.createForIOException(
                            java.net.UnknownHostException("CI simulated disconnect"),
                            DataSpec(android.net.Uri.parse(source.url)), HttpDataSource.HttpDataSourceException.TYPE_READ
                        )
                        while (armed.get() && fault == "stall") {
                            try { Thread.sleep(50) } catch (_: InterruptedException) {
                                throw java.io.InterruptedIOException()
                            }
                        }
                        return upstream.read(buffer, offset, length)
                    }
                }
            }
            builder.setMediaSourceFactory(DefaultMediaSourceFactory(inputs))
            builder.setLoadControl(DefaultLoadControl.Builder()
                .setBufferDurationsMs(3000, 5000, 1000, 1500).build())
        }
        val current = builder.build()''')
edit(p, "val renderedCount = decoder?.renderedOutputBufferCount", '''val live = decoder?.renderedOutputBufferCount
                if (engine.attempt == 1 && confirmed && active && live != null && !armed.get()) {
                    frozen = live
                    Log.i("CINEBARMIX", "INJECT fault=$fault positionMs=${current.currentPosition} rendered=$live")
                    armed.set(true)
                }
                val renderedCount = if (fault == "frames" && armed.get()) frozen else live''')
edit(p, "            current.release()", "            armed.set(false)\n            current.release()")
