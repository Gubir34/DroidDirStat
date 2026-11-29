package io.github.gubir34.droiddirstat.tools

import io.github.gubir34.droiddirstat.model.Node
import java.io.File
import java.io.FileInputStream
import java.security.MessageDigest

class DuplicateGroup(val size: Long, val files: List<Node>) {
    /** Bytes freed by keeping one copy. */
    val wasted: Long get() = size * (files.size - 1)
}

/**
 * Finds files with the same content: same size first, then the same first 64 KB, then the same
 * hash of the whole file. Hard links are not duplicates (deleting one frees nothing).
 */
object Duplicates {
    private const val HEAD = 64 * 1024

    fun find(
        root: Node,
        minSize: Long = 64 * 1024,
        cancelled: () -> Boolean = { false },
        progress: (done: Long, total: Long) -> Unit = { _, _ -> },
    ): List<DuplicateGroup> {
        val bySize = HashMap<Long, MutableList<Node>>()
        root.forEachDeep { n ->
            if (!n.isDir && n.size >= minSize && n.flags and Node.F_HARDLINK == 0) {
                bySize.getOrPut(n.size) { ArrayList(2) }.add(n)
            }
        }
        val candidates = bySize.values.filter { it.size > 1 }
        val total = candidates.sumOf { g -> g.sumOf { it.size } }
        var done = 0L
        val result = ArrayList<DuplicateGroup>()
        for (group in candidates) {
            if (cancelled()) break
            val size = group[0].size
            val byHead = group.groupBy { hash(it, HEAD.toLong()) }.values.filter { it.size > 1 }
            for (sub in byHead) {
                if (cancelled()) break
                val byFull = if (size <= HEAD) mapOf("" to sub) else sub.groupBy { hash(it, Long.MAX_VALUE) }
                for (same in byFull.values) if (same.size > 1) {
                    result.add(DuplicateGroup(size, same.sortedBy { it.path }))
                }
            }
            done += group.sumOf { it.size }
            progress(done, total)
        }
        return result.sortedByDescending { it.wasted }
    }


    private fun hash(n: Node, limit: Long): String = try {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(File(n.path)).use { input ->
            val buf = ByteArray(256 * 1024)
            var left = limit
            while (left > 0) {
                val r = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
                if (r < 0) break
                md.update(buf, 0, r)
                left -= r
            }
        }
        md.digest().joinToString("") { "%02x".format(it) }
    } catch (e: Exception) {
        // Unreadable files never match anything.
        "error:" + System.identityHashCode(n)
    }
}
