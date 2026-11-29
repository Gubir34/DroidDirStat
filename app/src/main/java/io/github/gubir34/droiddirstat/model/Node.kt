package io.github.gubir34.droiddirstat.model

/** One file or folder of a scan. Folders hold the totals of everything below them. */
class Node(
    var name: String,
    val isDir: Boolean,
    var parent: Node?,
) {
    /** Apparent size (what `ls -l` shows), summed for folders. */
    var size = 0L

    /** Bytes taken on disk, summed for folders. */
    var alloc = 0L

    /** Files below a folder (1 for a file). */
    var files = 0

    /** Folders below a folder, itself not included. */
    var dirs = 0

    /** Last change, in seconds. For folders the newest file below. */
    var mtime = 0L

    /** Index into [io.github.gubir34.droiddirstat.scan.ExtRegistry]; -1 for folders. */
    var ext = -1

    var flags = 0

    /** Sorted by size (largest first) once the scan ends; null for files. */
    var children: ArrayList<Node>? = if (isDir) ArrayList() else null

    fun sizeOf(apparent: Boolean) = if (apparent) size else alloc

    /** Full path. The root keeps its path as its name. */
    val path: String
        get() {
            val p = parent ?: return name
            val parts = ArrayList<String>()
            var n: Node? = this
            while (n?.parent != null) {
                parts.add(n.name)
                n = n.parent
            }
            val sb = StringBuilder(n!!.name.trimEnd('/'))
            for (i in parts.indices.reversed()) sb.append('/').append(parts[i])
            return sb.toString()
        }

    val depth: Int
        get() {
            var d = 0
            var n = parent
            while (n != null) {
                d++
                n = n.parent
            }
            return d
        }

    fun isAncestorOf(other: Node): Boolean {
        var n: Node? = other
        while (n != null) {
            if (n === this) return true
            n = n.parent
        }
        return false
    }

    /** Walks this node and every node below it. */
    inline fun forEachDeep(action: (Node) -> Unit) {
        val stack = ArrayDeque<Node>()
        stack.addLast(this)
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            action(n)
            n.children?.let { for (c in it) stack.addLast(c) }
        }
    }

    fun sortChildren(apparent: Boolean) {
        forEachDeep { n -> n.children?.sortByDescending { it.sizeOf(apparent) } }
    }

    companion object {
        /** The folder could not be read (no permission, Android/data on Android 11+...). */
        const val F_UNREADABLE = 1

        /** A further hard link to a file already counted; its size is not counted again. */
        const val F_HARDLINK = 2

        /** Deleted from disk and taken out of the tree. */
        const val F_DELETED = 4
    }
}

/** False once this node or a folder above it was deleted. */
val Node.isAlive: Boolean
    get() {
        var n: Node? = this
        while (n != null) {
            if (n.flags and Node.F_DELETED != 0) return false
            n = n.parent
        }
        return true
    }
