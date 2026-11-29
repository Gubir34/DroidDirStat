package io.github.gubir34.droiddirstat

import io.github.gubir34.droiddirstat.model.Node
import io.github.gubir34.droiddirstat.scan.ExtRegistry
import io.github.gubir34.droiddirstat.scan.ExtTable
import io.github.gubir34.droiddirstat.scan.NioFileStat
import io.github.gubir34.droiddirstat.scan.Palette
import io.github.gubir34.droiddirstat.scan.Scanner
import io.github.gubir34.droiddirstat.tools.Cleanup
import io.github.gubir34.droiddirstat.tools.CleanupKind
import io.github.gubir34.droiddirstat.tools.Duplicates
import io.github.gubir34.droiddirstat.tools.SearchQuery
import io.github.gubir34.droiddirstat.treemap.TreemapRenderer
import io.github.gubir34.droiddirstat.treemap.squarify
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.math.abs

class CoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private fun write(rel: String, bytes: Int, fill: Int = 1): File {
        val f = File(tmp.root, rel)
        f.parentFile!!.mkdirs()
        f.writeBytes(ByteArray(bytes) { fill.toByte() })
        return f
    }

    private fun scan(): Pair<Node, ExtRegistry> {
        val reg = ExtRegistry()
        return Scanner(reg, NioFileStat).scan(tmp.root.path, apparent = true) to reg
    }

    @Test
    fun scannerSumsSizesAndSorts() {
        write("a/big.mp4", 5000)
        write("a/small.txt", 10)
        write("b/c/d.jpg", 300)
        File(tmp.root, "empty").mkdirs()
        val (root, _) = scan()
        assertEquals(5310L, root.size)
        assertEquals(3, root.files)
        assertEquals(4, root.dirs)
        assertEquals("a", root.children!![0].name)
        assertEquals("big.mp4", root.children!![0].children!![0].name)
        assertEquals(File(tmp.root, "b/c/d.jpg").path, root.children!![1].children!![0].children!![0].path)
    }

    @Test
    fun extensions() {
        assertEquals("gz", ExtRegistry.extensionOf("a.tar.gz"))
        assertEquals("", ExtRegistry.extensionOf(".nomedia"))
        assertEquals("", ExtRegistry.extensionOf("README"))
        assertEquals("jpg", ExtRegistry.extensionOf("IMG_1.JPG"))
        write("x.mp4", 900)
        write("y.mp4", 100)
        write("z.txt", 50)
        val (root, reg) = scan()
        val t = ExtTable.build(root, reg, true)
        assertEquals("mp4", t.stats[0].ext)
        assertEquals(1000L, t.stats[0].bytes)
        assertEquals(Palette.colors[0], t.stats[0].color)
    }

    @Test
    fun squarifyFillsTheArea() {
        val sizes = doubleArrayOf(6.0, 6.0, 4.0, 3.0, 2.0, 2.0, 1.0)
        val rs = squarify(sizes, 0.0, 0.0, 600.0, 400.0)
        assertEquals(sizes.size, rs.size)
        val area = rs.sumOf { it.w * it.h }
        assertTrue(abs(area - 240000.0) < 1e-6)
        for (i in sizes.indices) assertTrue(abs(rs[i].w * rs[i].h - sizes[i] / 24 * 240000) < 1e-6)
    }

    @Test
    fun treemapHitTest() {
        write("a.bin", 3000)
        write("b.bin", 1000)
        val (root, reg) = scan()
        val t = ExtTable.build(root, reg, true)
        val r = TreemapRenderer()
        r.render(root, 200, 100, true) { t.colorOf(it.ext) }
        assertEquals(200 * 100, r.pixels.size)
        assertEquals("a.bin", r.hit(10, 50)?.name)
        assertEquals("b.bin", r.hit(190, 50)?.name)
        assertNotNull(r.rectOf(root.children!![0]))
    }

    @Test
    fun search() {
        assertEquals(100L shl 20, SearchQuery.parseSize("100m"))
        assertEquals(1536L, SearchQuery.parseSize("1.5k"))
        assertEquals(7 * 86400L, SearchQuery.parseAge("1w"))
        write("Movies/holiday.mp4", 5000)
        write("Movies/clip.mkv", 100)
        write("Docs/holiday.pdf", 2000)
        val (root, _) = scan()
        assertEquals(listOf("holiday.mp4", "holiday.pdf"), SearchQuery.parse("holiday").run(root).map { it.name })
        assertEquals(listOf("holiday.mp4"), SearchQuery.parse("type:video >1k").run(root).map { it.name })
        assertEquals(listOf("clip.mkv"), SearchQuery.parse("*.mkv").run(root).map { it.name })
        assertEquals(listOf("Movies"), SearchQuery.parse("is:dir mov").run(root).map { it.name })
    }

    @Test
    fun duplicates() {
        write("a/one.bin", 200_000, 7)
        write("b/two.bin", 200_000, 7)
        write("c/other.bin", 200_000, 8)
        // Same first 64 KB, different end.
        val f = write("d/almost.bin", 200_000, 7)
        f.appendBytes(byteArrayOf())
        java.io.RandomAccessFile(f, "rw").use { it.seek(199_999); it.write(1) }
        val (root, _) = scan()
        val groups = Duplicates.find(root, minSize = 1)
        assertEquals(1, groups.size)
        assertEquals(listOf("one.bin", "two.bin"), groups[0].files.map { it.name })
        assertEquals(200_000L, groups[0].wasted)
    }

    @Test
    fun cleanup() {
        write("DCIM/.thumbnails/1.jpg", 100)
        write("Pictures/.trashed-123-a.jpg", 100)
        write("Download/app.apk", 100)
        write("Download/movie.mp4.crdownload", 100)
        File(tmp.root, "Empty/Inner").mkdirs()
        val (root, _) = scan()
        val kinds = Cleanup.analyze(root).associate { it.kind to it.nodes.map { n -> n.name } }
        assertEquals(listOf(".thumbnails"), kinds[CleanupKind.THUMBNAILS])
        assertEquals(listOf(".trashed-123-a.jpg"), kinds[CleanupKind.TRASHED_MEDIA])
        assertEquals(listOf("app.apk"), kinds[CleanupKind.INSTALLERS])
        assertEquals(listOf("movie.mp4.crdownload"), kinds[CleanupKind.PARTIAL_DOWNLOADS])
        assertEquals(listOf("Empty"), kinds[CleanupKind.EMPTY_FOLDERS])
    }
}
