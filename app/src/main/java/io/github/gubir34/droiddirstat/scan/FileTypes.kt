package io.github.gubir34.droiddirstat.scan

import io.github.gubir34.droiddirstat.model.Node

enum class Category {
    VIDEO, IMAGE, AUDIO, DOCUMENT, ARCHIVE, APP, CODE, DATA, OTHER;

    companion object {
        private val table: Map<String, Category> = buildMap {
            fun put(c: Category, vararg e: String) = e.forEach { put(it, c) }
            put(VIDEO, "mp4", "mkv", "webm", "avi", "mov", "3gp", "3g2", "m4v", "ts", "mts", "m2ts", "flv", "wmv", "mpg", "mpeg")
            put(IMAGE, "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "avif", "bmp", "dng", "raw", "cr2", "nef", "arw", "tif", "tiff", "svg", "ico")
            put(AUDIO, "mp3", "m4a", "aac", "ogg", "opus", "flac", "wav", "amr", "wma", "mid", "midi", "3ga", "awb")
            put(DOCUMENT, "pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "odt", "ods", "odp", "txt", "rtf", "epub", "md", "csv", "mobi", "djvu")
            put(ARCHIVE, "zip", "rar", "7z", "tar", "gz", "tgz", "bz2", "xz", "zst", "lz4", "iso", "img", "obb")
            put(APP, "apk", "apks", "xapk", "apkm", "aab", "dex", "so", "odex", "vdex", "oat")
            put(CODE, "kt", "java", "py", "js", "ts", "c", "cpp", "h", "rs", "go", "html", "css", "json", "xml", "yml", "yaml", "sh")
            put(DATA, "db", "sqlite", "sqlite3", "db-wal", "db-shm", "dat", "bin", "cache", "tmp", "log", "nomedia", "bak", "exo", "idx")
        }

        fun of(ext: String): Category = table[ext] ?: OTHER
    }
}

/** Size and count of one extension in a tree; [color] is 0xRRGGBB. */
class ExtStat(val id: Int, val ext: String, var bytes: Long, var count: Int, var color: Int) {
    val category: Category get() = Category.of(ext)
}

object Palette {
    const val BRIGHTNESS = 0.6f

    /** Same colors as TuxDirStat: the twelve largest types get their own, the rest share grey-white. */
    private val base = arrayOf(
        intArrayOf(40, 90, 255), intArrayOf(235, 40, 40), intArrayOf(40, 200, 60), intArrayOf(40, 210, 220),
        intArrayOf(220, 50, 220), intArrayOf(240, 220, 40), intArrayOf(255, 140, 30), intArrayOf(140, 120, 255),
        intArrayOf(255, 130, 150), intArrayOf(130, 240, 130), intArrayOf(120, 200, 255), intArrayOf(200, 160, 90),
        intArrayOf(230, 230, 230),
    )
    val colors: IntArray = IntArray(base.size) { normalize(base[it][0], base[it][1], base[it][2]) }
    val dir: Int = normalize(128, 128, 128)

    /** Gives every color the same brightness so that the cushion shading looks even (WinDirStat's way). */
    fun normalize(r: Int, g: Int, b: Int, brightness: Float = BRIGHTNESS): Int {
        val c = floatArrayOf(r / 255f, g / 255f, b / 255f)
        var s = c[0] + c[1] + c[2]
        if (s <= 0) s = 1f
        val f = 3 * brightness / s
        for (i in 0..2) c[i] *= f * 255
        repeat(3) {
            var over = 0f
            var under = 0
            for (i in 0..2) {
                if (c[i] > 255) {
                    over += c[i] - 255
                    c[i] = 255f
                } else if (c[i] < 255) {
                    under++
                }
            }
            if (over <= 0 || under == 0) return@repeat
            for (i in 0..2) if (c[i] < 255) c[i] += over / under
        }
        return (c[0].toInt().coerceIn(0, 255) shl 16) or (c[1].toInt().coerceIn(0, 255) shl 8) or c[2].toInt().coerceIn(0, 255)
    }

    private const val DAY = 86400L
    val ageBuckets: List<Pair<Long, Int>> = listOf(
        DAY to normalize(255, 40, 40),
        7 * DAY to normalize(255, 140, 30),
        30 * DAY to normalize(240, 220, 40),
        182 * DAY to normalize(40, 200, 60),
        365 * DAY to normalize(40, 210, 220),
        2 * 365 * DAY to normalize(40, 90, 255),
        Long.MAX_VALUE to normalize(140, 120, 255),
    )

    fun ageColor(mtime: Long, now: Long): Int {
        val age = now - mtime
        for ((limit, c) in ageBuckets) if (age < limit) return c
        return ageBuckets.last().second
    }
}

/** Per-extension totals of a tree, largest first, with colors assigned by rank. */
class ExtTable(val stats: List<ExtStat>, private val colorById: IntArray) {
    fun colorOf(ext: Int): Int = if (ext in colorById.indices) colorById[ext] else Palette.dir

    fun byId(id: Int): ExtStat? = stats.firstOrNull { it.id == id }

    companion object {
        fun build(root: Node, exts: ExtRegistry, apparent: Boolean): ExtTable {
            val n = exts.size
            val bytes = LongArray(n)
            val counts = IntArray(n)
            root.forEachDeep { node ->
                if (!node.isDir && node.ext in 0 until n) {
                    bytes[node.ext] += node.sizeOf(apparent)
                    counts[node.ext]++
                }
            }
            val stats = (0 until n).filter { counts[it] > 0 }
                .map { ExtStat(it, exts.name(it), bytes[it], counts[it], 0) }
                .sortedByDescending { it.bytes }
            val colorById = IntArray(n) { Palette.colors.last() }
            stats.forEachIndexed { rank, s ->
                s.color = Palette.colors[minOf(rank, Palette.colors.size - 1)]
                colorById[s.id] = s.color
            }
            return ExtTable(stats, colorById)
        }
    }
}
