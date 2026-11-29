package io.github.gubir34.droiddirstat.tools

import io.github.gubir34.droiddirstat.model.Node
import io.github.gubir34.droiddirstat.scan.Category
import io.github.gubir34.droiddirstat.scan.ExtRegistry
import java.util.Locale

/**
 * Search terms, all of which must match (same syntax as TuxDirStat):
 * `*.iso` (wildcards), `photo` (part of the name), `>100M`, `<1k`, `older:1y`, `newer:7d`,
 * `ext:mp4,mkv`, `type:video`, `is:dir`, `is:file`, `path:whatsapp`.
 */
class SearchQuery private constructor(private val tests: List<(Node, Long) -> Boolean>) {
    val isEmpty get() = tests.isEmpty()

    fun matches(n: Node, now: Long = System.currentTimeMillis() / 1000) = tests.all { it(n, now) }

    fun run(root: Node, limit: Int = 2000): List<Node> {
        val now = System.currentTimeMillis() / 1000
        val out = ArrayList<Node>()
        root.forEachDeep { n -> if (n !== root && matches(n, now)) out.add(n) }
        out.sortByDescending { it.alloc }
        return if (out.size > limit) out.subList(0, limit) else out
    }

    companion object {
        fun parse(text: String): SearchQuery {
            val tests = ArrayList<(Node, Long) -> Boolean>()
            for (raw in text.trim().split(Regex("\\s+"))) {
                if (raw.isEmpty()) continue
                val t = raw.lowercase(Locale.ROOT)
                when {
                    t.startsWith(">") || t.startsWith("<") -> {
                        val bigger = t[0] == '>'
                        val v = parseSize(t.drop(1).trimStart('=')) ?: continue
                        tests.add { n, _ -> !n.isDir && if (bigger) n.size >= v else n.size <= v }
                    }

                    t.startsWith("older:") || t.startsWith("newer:") -> {
                        val older = t.startsWith("older:")
                        val secs = parseAge(t.substringAfter(':')) ?: continue
                        tests.add { n, now -> if (older) now - n.mtime >= secs else now - n.mtime <= secs }
                    }

                    t.startsWith("ext:") -> {
                        val set = t.substringAfter(':').split(',').map { it.trimStart('.') }.toSet()
                        tests.add { n, _ -> !n.isDir && ExtRegistry.extensionOf(n.name) in set }
                    }

                    t.startsWith("type:") -> {
                        val cat = Category.entries.firstOrNull { it.name.lowercase(Locale.ROOT) == t.substringAfter(':') } ?: continue
                        tests.add { n, _ -> !n.isDir && Category.of(ExtRegistry.extensionOf(n.name)) == cat }
                    }

                    t == "is:dir" -> tests.add { n, _ -> n.isDir }
                    t == "is:file" -> tests.add { n, _ -> !n.isDir }
                    t.startsWith("path:") -> {
                        val part = t.substringAfter(':')
                        tests.add { n, _ -> n.path.lowercase(Locale.ROOT).contains(part) }
                    }

                    t.contains('*') || t.contains('?') -> {
                        val re = globToRegex(t)
                        tests.add { n, _ -> re.matches(n.name.lowercase(Locale.ROOT)) }
                    }

                    else -> tests.add { n, _ -> n.name.lowercase(Locale.ROOT).contains(t) }
                }
            }
            return SearchQuery(tests)
        }

        fun parseSize(s: String): Long? {
            val m = Regex("^([0-9]+(?:[.,][0-9]+)?)([kmgt]?)(i?b)?$").find(s) ?: return null
            val v = m.groupValues[1].replace(',', '.').toDouble()
            val mul = when (m.groupValues[2]) {
                "k" -> 1L shl 10
                "m" -> 1L shl 20
                "g" -> 1L shl 30
                "t" -> 1L shl 40
                else -> 1L
            }
            return (v * mul).toLong()
        }

        fun parseAge(s: String): Long? {
            val m = Regex("^([0-9]+)([hdwmy])$").find(s) ?: return null
            val v = m.groupValues[1].toLong()
            return v * when (m.groupValues[2]) {
                "h" -> 3600L
                "d" -> 86400L
                "w" -> 7 * 86400L
                "m" -> 30 * 86400L
                else -> 365 * 86400L
            }
        }

        private fun globToRegex(g: String): Regex {
            val sb = StringBuilder()
            for (c in g) when (c) {
                '*' -> sb.append(".*")
                '?' -> sb.append('.')
                else -> sb.append(Regex.escape(c.toString()))
            }
            return Regex(sb.toString())
        }
    }
}
