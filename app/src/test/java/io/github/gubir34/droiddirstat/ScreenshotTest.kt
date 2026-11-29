package io.github.gubir34.droiddirstat

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.gubir34.droiddirstat.scan.ExtRegistry
import io.github.gubir34.droiddirstat.scan.NioFileStat
import io.github.gubir34.droiddirstat.scan.Scanner
import io.github.gubir34.droiddirstat.ui.AppViewModel
import io.github.gubir34.droiddirstat.ui.DroidDirStatTheme
import io.github.gubir34.droiddirstat.ui.ResultScreen
import io.github.gubir34.droiddirstat.ui.Tool
import io.github.gubir34.droiddirstat.ui.ToolScreen
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.RandomAccessFile
import kotlin.random.Random

/** Draws the main screens over a made-up phone storage. `gradle recordRoborazziDebug` saves the images. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-night-xxhdpi")
class ScreenshotTest {
    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val tmp = TemporaryFolder()

    private val rnd = Random(42)
    private val mb = 1L shl 20

    /** Sparse files: big on paper, nothing on disk. */
    private fun files(dir: String, count: Int, ext: String, min: Long, max: Long, prefix: String = "") {
        val d = File(tmp.root, dir).apply { mkdirs() }
        repeat(count) { i ->
            val f = File(d, "$prefix${"%04d".format(i)}.$ext")
            RandomAccessFile(f, "rw").use { it.setLength(rnd.nextLong(min, max)) }
            // Ages from today to three years back, so that "color by age" has something to show.
            f.setLastModified(System.currentTimeMillis() - rnd.nextLong(0, 3 * 365L * 86_400_000L))
        }
    }

    private fun fakePhone(): AppViewModel {
        files("DCIM/Camera", 120, "jpg", 2 * mb, 7 * mb, "IMG_")
        files("DCIM/Camera", 14, "mp4", 80 * mb, 900 * mb, "VID_")
        files("DCIM/.thumbnails", 60, "jpg", 20_000, 90_000)
        files("Pictures/Screenshots", 80, "png", mb / 2, 2 * mb, "Screenshot_")
        files("Pictures", 3, "jpg", 3 * mb, 5 * mb, ".trashed-1733-")
        files("Movies", 2, "mkv", 1200 * mb, 2100 * mb, "Film ")
        files("Download", 5, "apk", 20 * mb, 140 * mb, "app-")
        files("Download", 12, "pdf", mb / 4, 9 * mb, "doc-")
        files("Download", 2, "crdownload", 30 * mb, 300 * mb, "video-")
        files("Download", 3, "zip", 50 * mb, 400 * mb, "archive-")
        files("Music/Albums", 70, "mp3", 4 * mb, 10 * mb, "track-")
        files("Music/Podcasts", 20, "m4a", 30 * mb, 80 * mb, "episode-")
        val wa = "Android/media/com.whatsapp/WhatsApp/Media"
        files("$wa/WhatsApp Images", 300, "jpg", 80_000, 400_000, "IMG-")
        files("$wa/WhatsApp Video", 25, "mp4", 5 * mb, 40 * mb, "VID-")
        files("$wa/WhatsApp Voice Notes", 90, "opus", 20_000, 300_000, "PTT-")
        files("$wa/WhatsApp Documents", 15, "pdf", mb / 5, 6 * mb)
        files("Documents/Work", 25, "docx", 50_000, 3 * mb, "report-")
        files("Documents/Work", 10, "xlsx", 50_000, 2 * mb, "sheet-")
        files("Telegram/Telegram Video", 12, "mp4", 20 * mb, 200 * mb)
        files("Android/obb/com.example.game", 1, "obb", 1500 * mb, 1600 * mb, "main.")
        File(tmp.root, "Old/Empty/Stuff").mkdirs()

        val reg = ExtRegistry()
        val root = Scanner(reg, NioFileStat).scan(tmp.root.path)
        root.name = "/storage/emulated/0"
        val vm = AppViewModel(RuntimeEnvironment.getApplication())
        vm.show(root, reg)
        return vm
    }

    /** The treemap is drawn on a background thread. */
    private fun settle() {
        compose.waitForIdle()
        Thread.sleep(2500)
        compose.waitForIdle()
    }

    @Test
    fun main() {
        val vm = fakePhone()
        compose.setContent { DroidDirStatTheme { ResultScreen(vm) } }
        settle()
        compose.onRoot().captureRoboImage("../docs/screenshots/main.png")
        compose.onNodeWithText("Types").performClick()
        vm.highlightExt = vm.table!!.stats.first { it.ext == "jpg" }.id
        settle()
        compose.onRoot().captureRoboImage("../docs/screenshots/types.png")
    }

    @Test
    fun cleanup() {
        val vm = fakePhone()
        vm.openTool(Tool.CLEANUP)
        compose.setContent { DroidDirStatTheme { ToolScreen(vm) } }
        settle()
        compose.onRoot().captureRoboImage("../docs/screenshots/cleanup.png")
    }

    @Test
    @Config(qualifiers = "+tr")
    fun turkishFolder() {
        val vm = fakePhone()
        vm.navigate(vm.root!!.children!!.first { it.name == "DCIM" })
        vm.colorByAge = true
        compose.setContent { DroidDirStatTheme { ResultScreen(vm) } }
        settle()
        compose.onRoot().captureRoboImage("../docs/screenshots/folder-tr.png")
    }
}
