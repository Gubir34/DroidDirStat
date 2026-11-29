package io.github.gubir34.droiddirstat.ui

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.BottomAppBar
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gubir34.droiddirstat.R
import io.github.gubir34.droiddirstat.model.Node
import io.github.gubir34.droiddirstat.model.isAlive
import io.github.gubir34.droiddirstat.tools.CleanupItem
import io.github.gubir34.droiddirstat.tools.CleanupKind
import io.github.gubir34.droiddirstat.tools.SearchQuery
import io.github.gubir34.droiddirstat.util.FileActions
import io.github.gubir34.droiddirstat.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val selection = remember(vm.tool) { mutableStateListOf<Node>() }
    var confirm by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<Node?>(null) }
    LaunchedEffect(vm.version) { selection.removeAll { !it.isAlive } }

    val title = stringResource(
        when (vm.tool) {
            Tool.LARGEST -> R.string.tool_largest
            Tool.CLEANUP -> R.string.tool_cleanup
            Tool.DUPLICATES -> R.string.tool_duplicates
            else -> R.string.tool_search
        },
    )
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(title)
                        Text(
                            vm.current?.path ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.StartEllipsis,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { vm.closeTool() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
            )
        },
        bottomBar = {
            if (selection.isNotEmpty()) {
                BottomAppBar {
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(pluralStringResource(R.plurals.items, selection.size, selection.size), fontWeight = FontWeight.Medium)
                        Text(Format.size(selection.sumOf { it.alloc }), style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { selection.clear() }) { Text(stringResource(R.string.clear)) }
                    IconButton(onClick = { FileActions.share(ctx, selection.filter { !it.isDir }.map { it.path }) }) {
                        Icon(Icons.Filled.Share, stringResource(R.string.share))
                    }
                    IconButton(onClick = { confirm = true }) {
                        Icon(Icons.Filled.Delete, stringResource(R.string.delete), tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
    ) { pad ->
        Box(
            Modifier
                .padding(pad)
                .fillMaxSize(),
        ) {
            val onActions: (Node) -> Unit = { actionsFor = it }
            when (vm.tool) {
                Tool.LARGEST -> LargestTool(vm, selection, onActions)
                Tool.CLEANUP -> CleanupTool(vm, selection, onActions)
                Tool.DUPLICATES -> DuplicatesTool(vm, selection, onActions)
                else -> SearchTool(vm, selection, onActions)
            }
            if (vm.busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }

    if (confirm) {
        // Deleting every copy of a duplicate is allowed, but not silently.
        val allCopies = vm.tool == Tool.DUPLICATES &&
            vm.duplicates.orEmpty().any { g -> g.files.all { f -> selection.any { it === f } } }
        ConfirmDeleteDialog(
            selection.toList(),
            warning = if (allCopies) stringResource(R.string.warn_all_copies) else null,
            onConfirm = {
                confirm = false
                val list = selection.toList()
                vm.delete(list) { deleted, failed ->
                    val msg = ctx.resources.getQuantityString(R.plurals.deleted, deleted, deleted) +
                        if (failed > 0) " " + ctx.getString(R.string.delete_failed) else ""
                    Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
                }
                selection.clear()
            },
            onDismiss = { confirm = false },
        )
    }
    actionsFor?.let { n -> NodeActionsSheet(vm, n) { actionsFor = null } }
}

private fun SnapshotStateList<Node>.toggle(n: Node) {
    val i = indexOfFirst { it === n }
    if (i >= 0) removeAt(i) else add(n)
}

private fun SnapshotStateList<Node>.has(n: Node) = any { it === n }

private fun LazyListScope.selectableRows(
    vm: AppViewModel,
    nodes: List<Node>,
    selection: SnapshotStateList<Node>,
    onActions: (Node) -> Unit,
    total: Long = 0,
    keyPrefix: String = "",
) {
    items(nodes, key = { keyPrefix + System.identityHashCode(it) }) { n ->
        NodeRow(
            n, total, vm.apparent,
            color = if (n.isDir) null else vm.table?.colorOf(n.ext),
            onClick = { selection.toggle(n) },
            onLongClick = { onActions(n) },
            checked = selection.has(n),
            showPath = true,
        )
    }
}

@Composable
private fun LargestTool(vm: AppViewModel, selection: SnapshotStateList<Node>, onActions: (Node) -> Unit) {
    val total = vm.current?.alloc ?: 0
    LazyColumn(Modifier.fillMaxSize()) {
        selectableRows(vm, vm.largest, selection, onActions, total)
    }
}

@Composable
private fun cleanupTitle(k: CleanupKind) = stringResource(
    when (k) {
        CleanupKind.TRASHED_MEDIA -> R.string.cl_trashed
        CleanupKind.THUMBNAILS -> R.string.cl_thumbnails
        CleanupKind.PARTIAL_DOWNLOADS -> R.string.cl_partial
        CleanupKind.INSTALLERS -> R.string.cl_installers
        CleanupKind.EMPTY_FOLDERS -> R.string.cl_empty
        CleanupKind.LOGS -> R.string.cl_logs
        CleanupKind.OLD_DOWNLOADS -> R.string.cl_old_downloads
        CleanupKind.MESSENGER_MEDIA -> R.string.cl_messenger
        CleanupKind.LEFTOVER_CACHES -> R.string.cl_caches
        CleanupKind.LARGE_VIDEOS -> R.string.cl_videos
    },
)

@Composable
private fun cleanupDesc(k: CleanupKind) = stringResource(
    when (k) {
        CleanupKind.TRASHED_MEDIA -> R.string.cl_trashed_desc
        CleanupKind.THUMBNAILS -> R.string.cl_thumbnails_desc
        CleanupKind.PARTIAL_DOWNLOADS -> R.string.cl_partial_desc
        CleanupKind.INSTALLERS -> R.string.cl_installers_desc
        CleanupKind.EMPTY_FOLDERS -> R.string.cl_empty_desc
        CleanupKind.LOGS -> R.string.cl_logs_desc
        CleanupKind.OLD_DOWNLOADS -> R.string.cl_old_downloads_desc
        CleanupKind.MESSENGER_MEDIA -> R.string.cl_messenger_desc
        CleanupKind.LEFTOVER_CACHES -> R.string.cl_caches_desc
        CleanupKind.LARGE_VIDEOS -> R.string.cl_videos_desc
    },
)

@Composable
private fun CleanupTool(vm: AppViewModel, selection: SnapshotStateList<Node>, onActions: (Node) -> Unit) {
    val items = vm.cleanup ?: return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(Modifier.fillMaxSize()) {
        if (items.isEmpty()) item {
            Text(stringResource(R.string.cleanup_nothing), Modifier.padding(16.dp))
        }
        for (item in items) {
            item(key = item.kind.name) {
                CleanupCard(item, expanded = open == item.kind.name, selection = selection) {
                    open = if (open == item.kind.name) null else item.kind.name
                }
            }
            if (open == item.kind.name) selectableRows(vm, item.nodes.take(500), selection, onActions, keyPrefix = item.kind.name)
        }
    }
}

@Composable
private fun CleanupCard(item: CleanupItem, expanded: Boolean, selection: SnapshotStateList<Node>, onToggle: () -> Unit) {
    Card(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(onClick = onToggle),
        colors = if (item.kind.safe) CardDefaults.cardColors() else CardDefaults.outlinedCardColors(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(cleanupTitle(item.kind), style = MaterialTheme.typography.titleMedium)
                    Text(
                        Format.size(item.bytes) + " · " + pluralStringResource(R.plurals.items, item.nodes.size, item.nodes.size),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
                Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
            }
            Spacer(Modifier.height(4.dp))
            Text(cleanupDesc(item.kind), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            val allSelected = item.nodes.all { selection.has(it) }
            OutlinedButton(onClick = {
                if (allSelected) selection.removeAll { n -> item.nodes.any { it === n } }
                else item.nodes.forEach { if (!selection.has(it)) selection.add(it) }
            }) {
                Text(stringResource(if (allSelected) R.string.deselect_all else R.string.select_all))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DuplicatesTool(vm: AppViewModel, selection: SnapshotStateList<Node>, onActions: (Node) -> Unit) {
    var minSize by rememberSaveable { mutableLongStateOf(1L shl 20) }
    val groups = vm.duplicates
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp)) {
                Text(stringResource(R.string.dup_min_size), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (s in listOf(64L shl 10, 1L shl 20, 10L shl 20, 100L shl 20)) {
                        FilterChip(selected = minSize == s, onClick = { minSize = s }, label = { Text(Format.size(s)) })
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Button(onClick = { selection.clear(); vm.findDuplicates(minSize) }, enabled = vm.duplicateProgress < 0) {
                        Text(stringResource(R.string.dup_find))
                    }
                    Spacer(Modifier.width(12.dp))
                    if (!groups.isNullOrEmpty()) {
                        OutlinedButton(onClick = {
                            selection.clear()
                            for (g in groups) g.files.drop(1).forEach { selection.add(it) }
                        }) { Text(stringResource(R.string.dup_keep_one)) }
                    }
                }
                if (vm.duplicateProgress >= 0) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(progress = { vm.duplicateProgress }, modifier = Modifier.fillMaxWidth())
                }
                if (groups != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        if (groups.isEmpty()) stringResource(R.string.dup_none)
                        else stringResource(
                            R.string.dup_summary,
                            pluralStringResource(R.plurals.groups, groups.size, groups.size),
                            Format.size(groups.sumOf { it.wasted }),
                        ),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        groups?.forEachIndexed { gi, g ->
            item(key = "g$gi-${g.size}") {
                Text(
                    stringResource(R.string.dup_group, g.files.size, Format.size(g.size), Format.size(g.wasted)),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
                )
            }
            selectableRows(vm, g.files, selection, onActions, keyPrefix = "g$gi-")
        }
    }
}

@Composable
private fun SearchTool(vm: AppViewModel, selection: SnapshotStateList<Node>, onActions: (Node) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf(emptyList<Node>()) }
    val scope = vm.current
    LaunchedEffect(text, vm.version, scope) {
        delay(250)
        val q = SearchQuery.parse(text)
        results = if (q.isEmpty || scope == null) emptyList() else withContext(Dispatchers.Default) { q.run(scope) }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(16.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("*.mp4 >100M older:1y") },
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.search_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (text.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        pluralStringResource(R.plurals.results, results.size, results.size) +
                            " · " + Format.size(results.sumOf { it.alloc }),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
        selectableRows(vm, results, selection, onActions)
    }
}
