package io.github.gubir34.droiddirstat.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.gubir34.droiddirstat.model.Node
import io.github.gubir34.droiddirstat.model.isAlive
import io.github.gubir34.droiddirstat.scan.ExtRegistry
import io.github.gubir34.droiddirstat.scan.ExtTable
import io.github.gubir34.droiddirstat.scan.ScanCancelledException
import io.github.gubir34.droiddirstat.scan.Scanner
import io.github.gubir34.droiddirstat.tools.Cleanup
import io.github.gubir34.droiddirstat.tools.CleanupItem
import io.github.gubir34.droiddirstat.tools.DuplicateGroup
import io.github.gubir34.droiddirstat.tools.Duplicates
import io.github.gubir34.droiddirstat.util.FileActions
import io.github.gubir34.droiddirstat.util.Storage
import io.github.gubir34.droiddirstat.util.Volume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.PriorityQueue

enum class Tool { NONE, LARGEST, DUPLICATES, CLEANUP, SEARCH }

class ScanProgress(val path: String, val files: Long, val bytes: Long, val current: String)

class AppViewModel(app: Application) : AndroidViewModel(app) {
    var hasAccess by mutableStateOf(false)
        private set
    var volumes by mutableStateOf(emptyList<Volume>())
        private set
    var progress by mutableStateOf<ScanProgress?>(null)
        private set
    var error by mutableStateOf<String?>(null)

    var root by mutableStateOf<Node?>(null)
        private set
    var exts = ExtRegistry()
        private set
    var table by mutableStateOf<ExtTable?>(null)
        private set

    /** The folder shown in the list and the treemap. */
    var current by mutableStateOf<Node?>(null)
        private set
    var selected by mutableStateOf<Node?>(null)
    var highlightExt by mutableIntStateOf(-1)

    var apparent by mutableStateOf(false)
        private set
    var colorByAge by mutableStateOf(false)

    /** Goes up whenever the tree changes, so views redraw. */
    var version by mutableIntStateOf(0)
        private set

    var tool by mutableStateOf(Tool.NONE)

    var largest by mutableStateOf(emptyList<Node>())
        private set
    var duplicates by mutableStateOf<List<DuplicateGroup>?>(null)
        private set
    var duplicateProgress by mutableFloatStateOf(-1f)
        private set
    var cleanup by mutableStateOf<List<CleanupItem>?>(null)
        private set
    var busy by mutableStateOf(false)
        private set

    private var scanner: Scanner? = null
    private var scanJob: Job? = null
    private var toolJob: Job? = null

    fun refreshAccess() {
        val ctx = getApplication<Application>()
        hasAccess = Storage.hasAccess(ctx)
        volumes = Storage.volumes(ctx)
    }

    fun startScan(path: String) {
        if (scanJob?.isActive == true) return
        error = null
        val reg = ExtRegistry()
        val s = Scanner(reg)
        scanner = s
        progress = ScanProgress(path, 0, 0, path)
        scanJob = viewModelScope.launch {
            val ticker = launch {
                while (isActive) {
                    progress = ScanProgress(path, s.filesSeen.get(), s.bytesSeen.get(), s.currentPath)
                    delay(120)
                }
            }
            try {
                val tree = withContext(Dispatchers.IO) { s.scan(path, apparent) }
                val t = withContext(Dispatchers.Default) { ExtTable.build(tree, reg, apparent) }
                exts = reg
                closeTool()
                root = tree
                current = tree
                selected = null
                highlightExt = -1
                table = t
                version++
            } catch (e: ScanCancelledException) {
                // back to where we were
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            } finally {
                ticker.cancel()
                progress = null
                scanner = null
            }
        }
    }

    /** Shows an already scanned tree (screenshot tests). */
    fun show(tree: Node, reg: ExtRegistry) {
        exts = reg
        root = tree
        current = tree
        table = ExtTable.build(tree, reg, apparent)
        version++
    }

    fun cancelScan() {
        scanner?.cancelled = true
    }

    fun rescan() {
        root?.let { startScan(it.path) }
    }

    fun closeScan() {
        closeTool()
        root = null
        current = null
        selected = null
        table = null
        highlightExt = -1
    }

    fun navigate(n: Node) {
        if (!n.isDir) return
        current = n
        selected = null
    }

    /** Goes one folder up; false at the scanned folder. */
    fun up(): Boolean {
        val c = current ?: return false
        val p = c.parent ?: return false
        current = p
        selected = c
        return true
    }

    /** Selects a node and opens its folder so it can be seen in the list. */
    fun reveal(n: Node) {
        val dir = if (n.isDir) n else n.parent
        if (dir != null) current = dir
        selected = if (n.isDir) null else n
        closeTool()
    }

    fun changeApparent(on: Boolean) {
        if (on == apparent) return
        apparent = on
        val r = root ?: return
        viewModelScope.launch {
            val t = withContext(Dispatchers.Default) {
                r.sortChildren(on)
                ExtTable.build(r, exts, on)
            }
            table = t
            version++
        }
    }

    /** Deletes from disk, then takes what is gone out of the tree. */
    fun delete(nodes: Collection<Node>, done: (deleted: Int, failed: Int) -> Unit = { _, _ -> }) {
        val r = root ?: return
        val targets = nodes.filter { it !== r && it.isAlive }.distinct()
            .filter { n -> nodes.none { o -> o !== n && o.isAncestorOf(n) } }
        if (targets.isEmpty()) return
        busy = true
        viewModelScope.launch {
            val byPath = targets.associateBy { it.path }
            val gone = withContext(Dispatchers.IO) { FileActions.delete(byPath.keys.toList()) }.toSet()
            val failed = byPath.filterKeys { it !in gone }.values
            for (p in gone) detach(byPath.getValue(p))
            // A folder that was only partly deleted: count it again.
            if (failed.isNotEmpty()) withContext(Dispatchers.IO) {
                for (n in failed) if (n.isDir) try {
                    Scanner(exts).rescan(n, apparent)
                } catch (e: Exception) {
                }
            }
            FileActions.forgetInMediaStore(getApplication(), gone.toList())
            current?.let { if (!it.isAlive) current = generateSequence(it) { n -> n.parent }.firstOrNull { n -> n.isAlive } }
            if (selected?.isAlive == false) selected = null
            table = withContext(Dispatchers.Default) { ExtTable.build(r, exts, apparent) }
            refreshToolsAfterDelete()
            version++
            busy = false
            refreshAccess()
            done(gone.size, failed.size)
        }
    }

    private fun detach(n: Node) {
        n.flags = n.flags or Node.F_DELETED
        val p = n.parent ?: return
        p.children?.removeAll { it === n }
        var a: Node? = p
        while (a != null) {
            a.size -= n.size
            a.alloc -= n.alloc
            a.files -= n.files
            if (n.isDir) a.dirs -= 1 + n.dirs
            a = a.parent
        }
    }

    // ---- tools ----

    fun openTool(t: Tool) {
        tool = t
        val scope = current ?: return
        when (t) {
            Tool.LARGEST -> runTool { largest = topFiles(scope, 300) }
            Tool.CLEANUP -> runTool { cleanup = Cleanup.analyze(scope) }
            else -> Unit
        }
    }

    fun closeTool() {
        toolJob?.cancel()
        tool = Tool.NONE
        duplicates = null
        duplicateProgress = -1f
        cleanup = null
        largest = emptyList()
        busy = false
    }

    fun findDuplicates(minSize: Long) {
        val scope = current ?: return
        duplicates = null
        duplicateProgress = 0f
        toolJob?.cancel()
        toolJob = viewModelScope.launch {
            val job = coroutineContext[Job]
            val res = withContext(Dispatchers.IO) {
                Duplicates.find(scope, minSize, cancelled = { job?.isActive != true }) { d, t ->
                    duplicateProgress = if (t > 0) d.toFloat() / t else 1f
                }
            }
            duplicates = res
            duplicateProgress = -1f
        }
    }

    private fun runTool(block: () -> Unit) {
        toolJob?.cancel()
        busy = true
        toolJob = viewModelScope.launch {
            withContext(Dispatchers.Default) { block() }
            busy = false
        }
    }

    private fun refreshToolsAfterDelete() {
        largest = largest.filter { it.isAlive }
        duplicates = duplicates?.mapNotNull { g ->
            val alive = g.files.filter { it.isAlive }
            if (alive.size > 1) DuplicateGroup(g.size, alive) else null
        }
        cleanup?.let { list ->
            cleanup = list.mapNotNull { item ->
                val alive = item.nodes.filter { it.isAlive }
                if (alive.isNotEmpty()) CleanupItem(item.kind, alive) else null
            }
        }
    }

    companion object {
        fun topFiles(root: Node, n: Int): List<Node> {
            val heap = PriorityQueue<Node>(n + 1, compareBy { it.alloc })
            root.forEachDeep { f ->
                if (!f.isDir) {
                    heap.add(f)
                    if (heap.size > n) heap.poll()
                }
            }
            return heap.sortedByDescending { it.alloc }
        }
    }
}
