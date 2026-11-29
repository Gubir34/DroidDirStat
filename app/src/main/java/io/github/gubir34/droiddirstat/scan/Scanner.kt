package io.github.gubir34.droiddirstat.scan

import io.github.gubir34.droiddirstat.model.Node
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ForkJoinPool
import java.util.concurrent.RecursiveAction
import java.util.concurrent.atomic.AtomicLong

class ScanCancelledException : Exception()

/**
 * Multithreaded scanner: one fork/join task per folder. Does not follow symbolic links and stays
 * on the file system it started on, so other volumes mounted below are not counted twice.
 */
class Scanner(
    val exts: ExtRegistry = ExtRegistry(),
    private val stat: FileStat = AndroidFileStat,
    threads: Int = Runtime.getRuntime().availableProcessors().coerceIn(2, 8),
) {
    private val pool = ForkJoinPool(threads)
    private val links = ConcurrentHashMap.newKeySet<Long>()

    val filesSeen = AtomicLong()
    val bytesSeen = AtomicLong()

    @Volatile
    var currentPath: String = ""
        private set

    @Volatile
    var cancelled = false

    /** Scans [path] and returns its tree, children sorted by size. Throws if cancelled. */
    fun scan(path: String, apparent: Boolean = false): Node {
        val clean = if (path.length > 1) path.trimEnd('/') else path
        val st = stat.lstat(clean) ?: throw java.io.IOException("Cannot read $clean")
        if (st.kind != Stat.DIR) throw java.io.IOException("$clean is not a folder")
        val root = Node(clean, true, null)
        root.mtime = st.mtime
        try {
            pool.invoke(DirTask(File(clean), root, st.dev))
        } finally {
            pool.shutdown()
        }
        if (cancelled) throw ScanCancelledException()
        root.sortChildren(apparent)
        return root
    }

    /** Scans one folder again and puts the result in place of [node] (sizes above updated). */
    fun rescan(node: Node, apparent: Boolean): Node {
        val fresh = scan(node.path, apparent)
        val parent = node.parent ?: return fresh
        fresh.name = node.name
        fresh.parent = parent
        val kids = parent.children!!
        val i = kids.indexOfFirst { it === node }
        if (i >= 0) kids[i] = fresh else kids.add(fresh)
        var p: Node? = parent
        while (p != null) {
            p.size += fresh.size - node.size
            p.alloc += fresh.alloc - node.alloc
            p.files += fresh.files - node.files
            p.dirs += fresh.dirs - node.dirs
            p.children?.sortByDescending { it.sizeOf(apparent) }
            p = p.parent
        }
        return fresh
    }

    private inner class DirTask(val dir: File, val node: Node, val dev: Long) : RecursiveAction() {
        override fun compute() {
            if (cancelled) return
            currentPath = dir.path
            val names = dir.list()
            if (names == null) {
                node.flags = node.flags or Node.F_UNREADABLE
                return
            }
            val kids = node.children!!
            kids.ensureCapacity(names.size)
            val tasks = ArrayList<DirTask>()
            var newest = node.mtime
            for (name in names) {
                if (cancelled) return
                val f = File(dir, name)
                val st = stat.lstat(f.path) ?: continue
                when (st.kind) {
                    Stat.DIR -> {
                        if (st.dev != dev && dev != 0L) continue // another mount point
                        val c = Node(name, true, node)
                        c.mtime = st.mtime
                        kids.add(c)
                        tasks.add(DirTask(f, c, dev))
                    }

                    Stat.FILE -> {
                        val c = Node(name, false, node)
                        c.ext = exts.idOf(name)
                        c.mtime = st.mtime
                        c.files = 1
                        if (st.nlink > 1 && st.ino != 0L && !links.add(st.dev * 31 + st.ino)) {
                            c.flags = Node.F_HARDLINK
                        } else {
                            c.size = st.size
                            c.alloc = st.alloc
                        }
                        kids.add(c)
                        filesSeen.incrementAndGet()
                        bytesSeen.addAndGet(c.size)
                    }

                    else -> Unit // links, sockets, devices
                }
                if (st.mtime > newest) newest = st.mtime
            }
            if (tasks.isNotEmpty()) invokeAll(tasks)
            var size = 0L
            var alloc = 0L
            var files = 0
            var dirs = 0
            for (c in kids) {
                size += c.size
                alloc += c.alloc
                files += c.files
                if (c.isDir) dirs += 1 + c.dirs
                if (c.mtime > newest) newest = c.mtime
            }
            node.size = size
            node.alloc = alloc
            node.files = files
            node.dirs = dirs
            node.mtime = newest
        }
    }
}
