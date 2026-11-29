package io.github.gubir34.droiddirstat.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.gubir34.droiddirstat.model.Node
import io.github.gubir34.droiddirstat.scan.Palette
import io.github.gubir34.droiddirstat.treemap.TreemapRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The cushion treemap of the current folder. Tap selects a file, double tap opens the folder under
 * the finger, long press asks what to do with the file.
 */
@Composable
fun TreemapView(vm: AppViewModel, onLongPress: (Node) -> Unit, modifier: Modifier = Modifier) {
    val root = vm.current ?: return
    val table = vm.table
    var renderer by remember { mutableStateOf(TreemapRenderer()) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var image by remember { mutableStateOf<ImageBitmap?>(null) }
    var rendering by remember { mutableStateOf(false) }

    // Render at a reduced resolution on very large screens: the shading is smooth anyway.
    LaunchedEffect(root, size, vm.version, vm.apparent, vm.colorByAge, table, vm.highlightExt) {
        if (size.width <= 0 || size.height <= 0) return@LaunchedEffect
        rendering = true
        val scale = if (size.width * size.height > 2_500_000) 2 else 1
        val w = size.width / scale
        val h = size.height / scale
        val now = System.currentTimeMillis() / 1000
        val byAge = vm.colorByAge
        val hl = vm.highlightExt
        val result = withContext(Dispatchers.Default) {
            try {
                val renderer = TreemapRenderer()
                renderer.render(root, w, h, vm.apparent) { n ->
                    if (byAge) Palette.ageColor(n.mtime, now) else table?.colorOf(n.ext) ?: Palette.dir
                }
                val px = if (hl >= 0) renderer.highlighted(hl) else renderer.pixels
                renderer to Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
            } catch (e: RuntimeException) {
                null // the tree changed while drawing; the next version draws again
            }
        }
        if (result != null) {
            renderer = result.first
            image = result.second.asImageBitmap()
        }
        rendering = false
    }

    fun nodeAt(o: Offset): Node? {
        if (renderer.width == 0 || size.width == 0) return null
        val sx = renderer.width.toFloat() / size.width
        val sy = renderer.height.toFloat() / size.height
        return renderer.hit((o.x * sx).toInt(), (o.y * sy).toInt())
    }

    /** The child of the shown folder that holds [n]. */
    fun childOfRoot(n: Node): Node? {
        var c: Node? = n
        while (c != null && c.parent !== root) c = c.parent
        return c
    }

    Box(
        modifier
            .background(Color(0xFF1E1E1E))
            .onSizeChanged { size = it }
            .pointerInput(root) {
                detectTapGestures(
                    onTap = { o -> vm.selected = nodeAt(o) },
                    onDoubleTap = { o ->
                        val n = nodeAt(o) ?: return@detectTapGestures
                        val c = childOfRoot(n)
                        if (c != null && c.isDir) vm.navigate(c) else vm.selected = n
                    },
                    onLongPress = { o -> nodeAt(o)?.let { vm.selected = it; onLongPress(it) } },
                )
            },
    ) {
        val img = image
        if (img != null) {
            val selected = vm.selected
            val renderer = renderer
            Canvas(Modifier.fillMaxSize()) {
                drawImage(img, dstOffset = IntOffset.Zero, dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()))
                val r = if (selected != null && renderer.root === root) renderer.rectOf(selected) else null
                if (r != null && renderer.width > 0) {
                    val sx = size.width.toFloat() / renderer.width
                    val sy = size.height.toFloat() / renderer.height
                    val tl = Offset(r.x0 * sx, r.y0 * sy)
                    val sz = Size(r.w * sx, r.h * sy)
                    drawRect(Color.Black, tl, sz, style = Stroke(width = 5f))
                    drawRect(Color.White, tl, sz, style = Stroke(width = 2.5f))
                }
            }
        }
        if (rendering && image == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
    }
}
