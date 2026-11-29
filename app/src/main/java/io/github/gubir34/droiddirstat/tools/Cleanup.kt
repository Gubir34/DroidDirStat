package io.github.gubir34.droiddirstat.tools

import io.github.gubir34.droiddirstat.model.Node
import io.github.gubir34.droiddirstat.scan.ExtRegistry
import java.util.Locale

enum class CleanupKind(
    /** Safe to delete as a whole; otherwise only shown for review. */
    val safe: Boolean,
) {
    TRASHED_MEDIA(true),
    THUMBNAILS(true),
    PARTIAL_DOWNLOADS(true),
    INSTALLERS(true),
    EMPTY_FOLDERS(true),
    LOGS(true),
    OLD_DOWNLOADS(false),
    MESSENGER_MEDIA(false),
    LEFTOVER_CACHES(false),
    LARGE_VIDEOS(false),
}

class CleanupItem(val kind: CleanupKind, val nodes: List<Node>) {
    val bytes: Long get() = nodes.sumOf { it.alloc }
}

/** Android-specific places where space is usually wasted. Nothing is deleted here. */
object Cleanup {
    private val partial = setOf("crdownload", "part", "partial", "download", "tmp", "temp", "aria2")
    private val installers = setOf("apk", "apks", "xapk", "apkm")
    private val videos = setOf("mp4", "mkv", "webm", "avi", "mov", "3gp", "m4v", "ts")
    private val messengers = listOf(
        "android/media/com.whatsapp/whatsapp/media",
        "android/media/com.whatsapp.w4b/whatsapp business/media",
        "whatsapp/media",
        "android/media/org.telegram.messenger",
        "telegram",
        "android/media/org.thunderdog.challegram",
        "android/media/com.viber.voip",
        "pictures/messenger",
        "movies/instagram",
        "pictures/instagram",
    )
    private const val DAY = 86400L

    fun analyze(root: Node, nowSeconds: Long = System.currentTimeMillis() / 1000): List<CleanupItem> {
        val found = HashMap<CleanupKind, MutableList<Node>>()
        fun add(k: CleanupKind, n: Node) = found.getOrPut(k) { ArrayList() }.add(n)
        val rootPath = root.path.lowercase(Locale.ROOT).trimEnd('/')

        // Walk by hand so that a matched folder is not entered again.
        val stack = ArrayDeque<Node>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val n = stack.removeLast()
            val name = n.name.lowercase(Locale.ROOT)
            if (n.isDir && n !== root) {
                val rel = n.path.lowercase(Locale.ROOT).removePrefix(rootPath).trimStart('/')
                when {
                    name == ".thumbnails" -> { add(CleanupKind.THUMBNAILS, n); continue }
                    messengers.any { rel == it } -> { if (n.size > 0) add(CleanupKind.MESSENGER_MEDIA, n); continue }
                    (name == "cache" || name == ".cache") && !rel.startsWith("android/") && n.size > 0 -> {
                        add(CleanupKind.LEFTOVER_CACHES, n); continue
                    }
                    n.files == 0 && n.flags and Node.F_UNREADABLE == 0 && !rel.startsWith("android/") -> {
                        add(CleanupKind.EMPTY_FOLDERS, n); continue
                    }
                }
            }
            val kids = n.children
            if (kids != null) {
                for (c in kids) stack.addLast(c)
                continue
            }
            val ext = ExtRegistry.extensionOf(n.name)
            val inDownloads = n.parent?.name?.lowercase(Locale.ROOT) in setOf("download", "downloads") &&
                n.parent?.parent === root
            when {
                name.startsWith(".trashed-") -> add(CleanupKind.TRASHED_MEDIA, n)
                ext in partial -> add(CleanupKind.PARTIAL_DOWNLOADS, n)
                ext in installers -> add(CleanupKind.INSTALLERS, n)
                ext == "log" || name.startsWith("tombstone") -> add(CleanupKind.LOGS, n)
                inDownloads && nowSeconds - n.mtime > 90 * DAY -> add(CleanupKind.OLD_DOWNLOADS, n)
                ext in videos && n.size >= 500L * 1024 * 1024 -> add(CleanupKind.LARGE_VIDEOS, n)
            }
        }
        return found.map { (k, v) -> CleanupItem(k, v.sortedByDescending { it.alloc }) }
            .sortedWith(compareByDescending<CleanupItem> { it.kind.safe }.thenByDescending { it.bytes })
    }
}
