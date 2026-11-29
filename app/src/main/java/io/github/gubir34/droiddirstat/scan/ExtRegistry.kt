package io.github.gubir34.droiddirstat.scan

import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/** Gives every lowercase extension a small integer, safely from many scanning threads. */
class ExtRegistry {
    private val ids = ConcurrentHashMap<String, Int>()
    private val next = AtomicInteger()
    @Volatile
    private var names: Array<String> = emptyArray()

    fun idOf(fileName: String): Int {
        val ext = extensionOf(fileName)
        ids[ext]?.let { return it }
        return ids.computeIfAbsent(ext) { next.getAndIncrement() }
    }

    fun name(id: Int): String {
        if (id < 0) return ""
        var n = names
        if (id >= n.size) {
            n = Array(next.get()) { "" }
            for ((k, v) in ids) if (v < n.size) n[v] = k
            names = n
        }
        return n.getOrElse(id) { "" }
    }

    val size: Int get() = next.get()

    companion object {
        fun extensionOf(fileName: String): String {
            val dot = fileName.lastIndexOf('.')
            if (dot <= 0 || dot == fileName.length - 1 || fileName.length - dot > 17) return ""
            val ext = fileName.substring(dot + 1)
            if (ext.any { it == ' ' }) return ""
            return ext.lowercase(Locale.ROOT)
        }
    }
}
