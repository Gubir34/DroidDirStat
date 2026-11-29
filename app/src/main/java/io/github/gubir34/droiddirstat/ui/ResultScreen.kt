package io.github.gubir34.droiddirstat.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Straighten
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gubir34.droiddirstat.R
import io.github.gubir34.droiddirstat.model.Node
import io.github.gubir34.droiddirstat.util.FileActions
import io.github.gubir34.droiddirstat.util.Format

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ResultScreen(vm: AppViewModel) {
    val cur = vm.current ?: return
    val root = vm.root ?: return
    var menu by remember { mutableStateOf(false) }
    var actionsFor by remember { mutableStateOf<Node?>(null) }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            if (cur === root) cur.path else cur.name,
                            maxLines = 1,
                            overflow = TextOverflow.MiddleEllipsis,
                        )
                        Text(
                            stringResource(
                                R.string.folder_summary,
                                Format.size(cur.sizeOf(vm.apparent)),
                                pluralStringResource(R.plurals.files, cur.files, Format.count(cur.files)),
                            ),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { if (!vm.up()) vm.closeScan() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back))
                    }
                },
                actions = {
                    IconButton(onClick = { vm.openTool(Tool.SEARCH) }) {
                        Icon(Icons.Filled.Search, stringResource(R.string.search))
                    }
                    IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, null) }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(text = { Text(stringResource(R.string.rescan)) }, onClick = { menu = false; vm.rescan() })
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.apparent_size)) },
                            trailingIcon = { Checkbox(vm.apparent, null) },
                            onClick = { menu = false; vm.changeApparent(!vm.apparent) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.color_by_age)) },
                            trailingIcon = { Checkbox(vm.colorByAge, null) },
                            onClick = { menu = false; vm.colorByAge = !vm.colorByAge },
                        )
                        DropdownMenuItem(text = { Text(stringResource(R.string.close_scan)) }, onClick = { menu = false; vm.closeScan() })
                    }
                },
            )
        },
    ) { pad ->
        BoxWithConstraints(
            Modifier
                .padding(pad)
                .fillMaxSize(),
        ) {
            val wide = maxWidth > maxHeight
            val map = @Composable { m: Modifier ->
                Box(m) {
                    TreemapView(vm, onLongPress = { actionsFor = it }, modifier = Modifier.fillMaxSize())
                    vm.selected?.let { SelectedBar(vm, it, Modifier.align(Alignment.BottomCenter)) { actionsFor = it } }
                    if (vm.colorByAge) AgeLegend(Modifier.align(Alignment.TopEnd))
                }
            }
            val panel = @Composable { m: Modifier ->
                Column(m) {
                    TabRow(selectedTabIndex = tab) {
                        Tab(tab == 0, { tab = 0 }, text = { Text(stringResource(R.string.tab_folders)) })
                        Tab(tab == 1, { tab = 1 }, text = { Text(stringResource(R.string.tab_types)) })
                        Tab(tab == 2, { tab = 2 }, text = { Text(stringResource(R.string.tab_tools)) })
                    }
                    when (tab) {
                        0 -> FoldersTab(vm, onActions = { actionsFor = it })
                        1 -> TypesTab(vm)
                        else -> ToolsTab(vm)
                    }
                }
            }
            if (wide) {
                Row(Modifier.fillMaxSize()) {
                    map(Modifier.weight(1.2f).fillMaxHeight())
                    panel(Modifier.weight(1f).fillMaxHeight())
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    map(Modifier.fillMaxWidth().weight(0.9f))
                    panel(Modifier.fillMaxWidth().weight(1.1f))
                }
            }
        }
    }
    actionsFor?.let { n -> NodeActionsSheet(vm, n) { actionsFor = null } }
}

@Composable
private fun SelectedBar(vm: AppViewModel, n: Node, modifier: Modifier, onMore: () -> Unit) {
    Surface(
        modifier
            .padding(8.dp)
            .fillMaxWidth()
            .clickable(onClick = onMore),
        shape = RoundedCornerShape(12.dp),
        tonalElevation = 6.dp,
        shadowElevation = 4.dp,
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(n.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, fontWeight = FontWeight.Medium)
                Text(
                    Format.size(n.sizeOf(vm.apparent)) + " · " + (n.parent?.path ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.StartEllipsis,
                )
            }
            IconButton(onClick = onMore) { Icon(Icons.Filled.MoreVert, null) }
        }
    }
}

@Composable
private fun AgeLegend(modifier: Modifier) {
    val labels = listOf(
        R.string.age_day, R.string.age_week, R.string.age_month, R.string.age_6months,
        R.string.age_year, R.string.age_2years, R.string.age_older,
    )
    Surface(modifier.padding(8.dp), shape = RoundedCornerShape(8.dp), tonalElevation = 4.dp) {
        Column(Modifier.padding(8.dp)) {
            io.github.gubir34.droiddirstat.scan.Palette.ageBuckets.forEachIndexed { i, (_, c) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(RoundedCornerShape(2.dp)).background(rgb(c)))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(labels[i]), style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun FoldersTab(vm: AppViewModel, onActions: (Node) -> Unit) {
    val cur = vm.current ?: return
    @Suppress("UNUSED_VARIABLE") val v = vm.version
    val kids = remember(cur, vm.version, vm.apparent) { cur.children?.toList() ?: emptyList() }
    val total = cur.sizeOf(vm.apparent)
    val state = rememberLazyListState()
    LaunchedEffect(cur) { state.scrollToItem(0) }
    LaunchedEffect(vm.selected) {
        val i = kids.indexOfFirst { it === vm.selected }
        if (i >= 0 && (i < state.firstVisibleItemIndex || i > state.firstVisibleItemIndex + 6)) state.animateScrollToItem(i)
    }
    Column {
        Breadcrumbs(vm, cur)
        HorizontalDivider()
        if (kids.isEmpty()) {
            Text(
                stringResource(if (cur.flags and Node.F_UNREADABLE != 0) R.string.unreadable_long else R.string.empty_folder),
                modifier = Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(state = state) {
            items(kids, key = { System.identityHashCode(it) }) { n ->
                NodeRow(
                    n, total, vm.apparent,
                    color = if (n.isDir) null else vm.table?.colorOf(n.ext),
                    onClick = { if (n.isDir) vm.navigate(n) else vm.selected = n },
                    onLongClick = { vm.selected = n; onActions(n) },
                    highlighted = n === vm.selected,
                )
            }
        }
    }
}

@Composable
private fun Breadcrumbs(vm: AppViewModel, cur: Node) {
    val chain = generateSequence(cur) { it.parent }.toList().reversed()
    val scroll = rememberScrollState()
    LaunchedEffect(cur) { scroll.scrollTo(scroll.maxValue) }
    Row(
        Modifier
            .horizontalScroll(scroll)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        chain.forEachIndexed { i, n ->
            if (i > 0) Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, Modifier.size(16.dp))
            TextButton(onClick = { vm.navigate(n) }, enabled = n !== cur) {
                Text(if (i == 0) n.path else n.name, maxLines = 1)
            }
        }
    }
}

@Composable
private fun TypesTab(vm: AppViewModel) {
    val t = vm.table ?: return
    val cur = vm.root ?: return
    val total = cur.sizeOf(vm.apparent)
    LazyColumn {
        item {
            Text(
                stringResource(R.string.types_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp, 8.dp),
            )
        }
        items(t.stats, key = { it.id }) { s ->
            val on = vm.highlightExt == s.id
            ListItem(
                modifier = Modifier.clickable { vm.highlightExt = if (on) -1 else s.id },
                colors = if (on) androidx.compose.material3.ListItemDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ) else androidx.compose.material3.ListItemDefaults.colors(),
                leadingContent = {
                    Box(Modifier.size(22.dp).clip(RoundedCornerShape(5.dp)).background(rgb(s.color)))
                },
                headlineContent = {
                    Text(if (s.ext.isEmpty()) stringResource(R.string.no_extension) else ".${s.ext}")
                },
                supportingContent = {
                    Column {
                        Text(categoryName(s.category) + " · " + pluralStringResource(R.plurals.files, s.count, Format.count(s.count)))
                        Spacer(Modifier.height(4.dp))
                        UsageBar(if (total > 0) s.bytes.toFloat() / total else 0f, rgb(s.color), Modifier.fillMaxWidth())
                    }
                },
                trailingContent = {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Format.size(s.bytes), fontWeight = FontWeight.Medium)
                        Text(Format.percent(s.bytes, total), style = MaterialTheme.typography.bodySmall)
                    }
                },
            )
        }
    }
}

@Composable
private fun ToolsTab(vm: AppViewModel) {
    val entries = listOf(
        Triple(Tool.LARGEST, Icons.Filled.Straighten, R.string.tool_largest to R.string.tool_largest_desc),
        Triple(Tool.CLEANUP, Icons.Filled.CleaningServices, R.string.tool_cleanup to R.string.tool_cleanup_desc),
        Triple(Tool.DUPLICATES, Icons.Filled.ContentCopy, R.string.tool_duplicates to R.string.tool_duplicates_desc),
        Triple(Tool.SEARCH, Icons.Filled.Search, R.string.tool_search to R.string.tool_search_desc),
    )
    LazyColumn(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Spacer(Modifier.height(4.dp)) }
        item {
            Text(
                stringResource(R.string.tools_scope, vm.current?.path ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(entries) { (tool, icon, texts) ->
            ToolCard(icon, stringResource(texts.first), stringResource(texts.second)) { vm.openTool(tool) }
        }
    }
}

@Composable
private fun ToolCard(icon: ImageVector, title: String, desc: String, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** What can be done with one file or folder. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NodeActionsSheet(vm: AppViewModel, n: Node, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var confirm by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(bottom = 24.dp)) {
            Text(n.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp))
            Text(
                n.path,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Text(
                stringResource(R.string.node_details, Format.size(n.size), Format.size(n.alloc), Format.date(n.mtime)),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            HorizontalDivider()
            if (n.isDir) {
                SheetItem(Icons.Filled.Folder, stringResource(R.string.open_folder)) { vm.navigate(n); onDismiss() }
            } else {
                SheetItem(Icons.Filled.OpenInNew, stringResource(R.string.open)) { FileActions.open(ctx, n.path); onDismiss() }
                SheetItem(Icons.Filled.Share, stringResource(R.string.share)) { FileActions.share(ctx, listOf(n.path)); onDismiss() }
                if (vm.current !== n.parent) {
                    SheetItem(Icons.Filled.Folder, stringResource(R.string.show_in_folder)) { vm.reveal(n); onDismiss() }
                }
            }
            if (n !== vm.root) {
                SheetItem(Icons.Filled.Delete, stringResource(R.string.delete)) { confirm = true }
            }
        }
    }
    if (confirm) {
        ConfirmDeleteDialog(listOf(n), onConfirm = {
            confirm = false
            onDismiss()
            vm.delete(listOf(n)) { _, failed ->
                if (failed > 0) Toast.makeText(ctx, R.string.delete_failed, Toast.LENGTH_LONG).show()
            }
        }, onDismiss = { confirm = false })
    }
}

@Composable
private fun SheetItem(icon: ImageVector, text: String, onClick: () -> Unit) {
    ListItem(
        modifier = Modifier.clickable(onClick = onClick),
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(text) },
    )
}
