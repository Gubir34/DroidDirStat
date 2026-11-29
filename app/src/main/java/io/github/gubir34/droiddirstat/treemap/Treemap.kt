package io.github.gubir34.droiddirstat.treemap

import io.github.gubir34.droiddirstat.model.Node
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class IRect(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
    val w get() = x1 - x0
    val h get() = y1 - y0
}

class RectD(val x: Double, val y: Double, val w: Double, val h: Double)

/** Squarified layout (Bruls, Huizing, van Wijk) of sizes sorted largest first. */
fun squarify(sizes: DoubleArray, x0: Double, y0: Double, w0: Double, h0: Double): List<RectD> {
    val n = sizes.size
    val out = ArrayList<RectD>(n)
    var x = x0
    var y = y0
    var w = w0
    var h = h0
    var remaining = sizes.sum()
    var i = 0
    while (i < n) {
        if (remaining <= 0 || w <= 0 || h <= 0) {
            while (out.size < n) out.add(RectD(x, y, 0.0, 0.0))
            break
        }
        val scale = w * h / remaining
        val shortSide = min(w, h)
        val short2 = shortSide * shortSide
        val first = sizes[i] * scale
        var rsum = 0.0
        var best = Double.POSITIVE_INFINITY
        var units = 0.0
        var j = i
        while (j < n) {
            val a = sizes[j] * scale
            val ns = rsum + a
            val ns2 = ns * ns
            val worst = max(short2 * first / ns2, ns2 / (short2 * a))
            if (j > i && worst > best) break
            best = worst
            rsum = ns
            units += sizes[j]
            j++
        }
        if (w >= h) {
            val thick = if (j == n) w else rsum / shortSide
            var yy = y
            val end = y + h
            for (k in i until j) {
                val hh = if (k == j - 1) end - yy else sizes[k] * scale / thick
                out.add(RectD(x, yy, thick, hh))
                yy += hh
            }
            x += thick
            w -= thick
        } else {
            val thick = if (j == n) h else rsum / shortSide
            var xx = x
            val end = x + w
            for (k in i until j) {
                val ww = if (k == j - 1) end - xx else sizes[k] * scale / thick
                out.add(RectD(xx, y, ww, thick))
                xx += ww
            }
            y += thick
            h -= thick
        }
        remaining -= units
        i = j
    }
    return out
}

/**
 * Cushion treemap (van Wijk & van de Wetering), the same shading as TuxDirStat and WinDirStat.
 * Pixels are 0xFFRRGGBB, ready for Bitmap.createBitmap(..., ARGB_8888).
 */
class TreemapRenderer {
    private class Leaf(
        val x0: Int, val y0: Int, val x1: Int, val y1: Int,
        val s0: Double, val s1: Double, val s2: Double, val s3: Double,
        val color: Int, val node: Node,
    )

    private val leaves = ArrayList<Leaf>()
    private val rects = HashMap<Node, IRect>()
    private var idx = IntArray(0)
    var pixels = IntArray(0)
        private set
    var width = 0
        private set
    var height = 0
        private set
    var root: Node? = null
        private set

    /** [colorOf] gives the 0xRRGGBB color of a file (already normalized). */
    fun render(root: Node, width: Int, height: Int, apparent: Boolean, colorOf: (Node) -> Int) {
        this.root = root
        this.width = width
        this.height = height
        leaves.clear()
        rects.clear()
        if (width <= 0 || height <= 0) return
        layout(root, apparent, colorOf)
        paint()
    }

    fun hit(x: Int, y: Int): Node? {
        if (x < 0 || y < 0 || x >= width || y >= height || idx.isEmpty()) return null
        val i = idx[y * width + x]
        return if (i >= 0) leaves[i].node else null
    }

    /** The rectangle of [n], or of its nearest drawn ancestor. */
    fun rectOf(n: Node?): IRect? {
        var p = n
        while (p != null) {
            rects[p]?.let { return it }
            p = p.parent
        }
        return null
    }

    /** A copy of the image with everything not of extension [ext] darkened. */
    fun highlighted(ext: Int): IntArray {
        val out = pixels.copyOf()
        for (i in out.indices) {
            val l = idx[i]
            if (l >= 0 && leaves[l].node.let { it.isDir || it.ext != ext }) {
                val c = out[i]
                out[i] = (0xFF shl 24) or ((c shr 16 and 255) / 4 shl 16) or ((c shr 8 and 255) / 4 shl 8) or ((c and 255) / 4)
            }
        }
        return out
    }

    private class Item(
        val n: Node, val x: Double, val y: Double, val w: Double, val h: Double,
        var s0: Double, var s1: Double, var s2: Double, var s3: Double, val ht: Double,
    )

    private fun layout(root: Node, ap: Boolean, colorOf: (Node) -> Int) {
        val stack = ArrayDeque<Item>()
        stack.addLast(Item(root, 0.0, 0.0, width.toDouble(), height.toDouble(), 0.0, 0.0, 0.0, 0.0, CUSHION_H))
        val kids = ArrayList<Node>()
        while (stack.isNotEmpty()) {
            val it = stack.removeLast()
            val x0 = it.x.roundToInt()
            val y0 = it.y.roundToInt()
            val x1 = (it.x + it.w).roundToInt()
            val y1 = (it.y + it.h).roundToInt()
            if (x1 <= x0 || y1 <= y0) continue
            rects[it.n] = IRect(x0, y0, x1, y1)
            var f = 4 * it.ht / it.w
            it.s2 += f * (2 * it.x + it.w)
            it.s0 -= f
            f = 4 * it.ht / it.h
            it.s3 += f * (2 * it.y + it.h)
            it.s1 -= f
            if (!it.n.isDir) {
                leaves.add(Leaf(x0, y0, x1, y1, it.s0, it.s1, it.s2, it.s3, colorOf(it.n), it.n))
                continue
            }
            if ((x1 - x0) * (y1 - y0) <= 4) {
                val dom = dominantFile(it.n, ap)
                leaves.add(Leaf(x0, y0, x1, y1, it.s0, it.s1, it.s2, it.s3, dom?.let(colorOf) ?: DIR, it.n))
                continue
            }
            // Folder background that fills the gaps left by rounding.
            leaves.add(Leaf(x0, y0, x1, y1, it.s0, it.s1, it.s2, it.s3, DIR, it.n))
            kids.clear()
            it.n.children?.forEach { c -> if (c.sizeOf(ap) > 0) kids.add(c) }
            if (kids.isEmpty()) continue
            kids.sortByDescending { c -> c.sizeOf(ap) }
            val sizes = DoubleArray(kids.size) { k -> kids[k].sizeOf(ap).toDouble() }
            val rs = squarify(sizes, it.x, it.y, it.w, it.h)
            val nh = it.ht * CUSHION_F
            for (k in kids.indices) {
                val r = rs[k]
                stack.addLast(Item(kids[k], r.x, r.y, r.w, r.h, it.s0, it.s1, it.s2, it.s3, nh))
            }
        }
    }

    private fun dominantFile(n: Node, ap: Boolean): Node? {
        var cur = n
        while (true) {
            val c = cur.children?.maxByOrNull { it.sizeOf(ap) } ?: return null
            if (!c.isDir) return c
            cur = c
        }
    }

    private fun paint() {
        val w = width
        val h = height
        idx = IntArray(w * h) { -1 }
        for (i in leaves.indices) {
            val l = leaves[i]
            for (y in l.y0 until min(l.y1, h)) {
                val row = y * w
                java.util.Arrays.fill(idx, row + l.x0, row + min(l.x1, w), i)
            }
        }
        pixels = IntArray(w * h)
        val k = BRIGHTNESS / PALETTE_BRIGHTNESS
        val work = { ya: Int, yb: Int ->
            for (y in ya until yb) {
                val fy = y + 0.5
                val row = y * w
                for (x in 0 until w) {
                    val i = idx[row + x]
                    if (i < 0) {
                        pixels[row + x] = BG
                        continue
                    }
                    val l = leaves[i]
                    val nx = -(2 * l.s0 * (x + 0.5) + l.s2)
                    val ny = -(2 * l.s1 * fy + l.s3)
                    var cosa = (nx * LX + ny * LY + LZ) / sqrt(nx * nx + ny * ny + 1.0)
                    if (cosa > 1) cosa = 1.0
                    var pix = IS * cosa
                    if (pix < 0) pix = 0.0
                    pix = (pix + IA) * k
                    val c = l.color
                    pixels[row + x] = (0xFF shl 24) or
                        (clamp((c shr 16 and 255) * pix) shl 16) or
                        (clamp((c shr 8 and 255) * pix) shl 8) or
                        clamp((c and 255) * pix)
                }
            }
        }
        val nt = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)
        val chunk = (h + nt - 1) / nt
        val threads = (0 until nt).mapNotNull { t ->
            val ya = t * chunk
            val yb = min(h, ya + chunk)
            if (ya < yb) Thread { work(ya, yb) }.apply { start() } else null
        }
        threads.forEach { it.join() }
    }

    private companion object {
        const val IA = 0.15
        const val IS = 1.0 - IA
        const val CUSHION_H = 0.40
        const val CUSHION_F = 0.90
        const val BRIGHTNESS = 0.84
        const val PALETTE_BRIGHTNESS = 0.6
        val LLEN = sqrt(1.0 + 1.0 + 100.0)
        val LX = -1 / LLEN
        val LY = -1 / LLEN
        val LZ = 10 / LLEN
        const val BG = 0xFF1E1E1E.toInt()
        val DIR = io.github.gubir34.droiddirstat.scan.Palette.dir

        fun clamp(v: Double): Int = if (v <= 0) 0 else if (v >= 255) 255 else v.toInt()
    }
}
