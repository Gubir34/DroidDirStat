package io.github.gubir34.droiddirstat.scan

import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Paths
import java.nio.file.attribute.BasicFileAttributes

/** What the scanner needs to know about a directory entry, without following links. */
class Stat(
    val kind: Int,
    val size: Long,
    val alloc: Long,
    val mtime: Long,
    val dev: Long,
    val ino: Long,
    val nlink: Long,
) {
    companion object {
        const val FILE = 0
        const val DIR = 1
        const val OTHER = 2
    }
}

fun interface FileStat {
    /** Null when the entry vanished or cannot be read. */
    fun lstat(path: String): Stat?
}

/** lstat(2) through android.system.Os: gives the blocks on disk and the inode. */
object AndroidFileStat : FileStat {
    private const val S_IFMT = 0xF000
    private const val S_IFDIR = 0x4000
    private const val S_IFREG = 0x8000

    override fun lstat(path: String): Stat? = try {
        val st = android.system.Os.lstat(path)
        val kind = when (st.st_mode and S_IFMT) {
            S_IFDIR -> Stat.DIR
            S_IFREG -> Stat.FILE
            else -> Stat.OTHER
        }
        Stat(kind, st.st_size, st.st_blocks * 512, st.st_mtime, st.st_dev, st.st_ino, st.st_nlink)
    } catch (e: Exception) {
        null
    }
}

/** Portable fallback (used by the unit tests): no inode, size on disk = apparent size. */
object NioFileStat : FileStat {
    override fun lstat(path: String): Stat? = try {
        val a = Files.readAttributes(Paths.get(path), BasicFileAttributes::class.java, LinkOption.NOFOLLOW_LINKS)
        val kind = when {
            a.isDirectory -> Stat.DIR
            a.isRegularFile -> Stat.FILE
            else -> Stat.OTHER
        }
        Stat(kind, a.size(), a.size(), a.lastModifiedTime().toMillis() / 1000, 0, 0, 1)
    } catch (e: Exception) {
        null
    }
}
