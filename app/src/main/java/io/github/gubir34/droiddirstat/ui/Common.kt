package io.github.gubir34.droiddirstat.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.gubir34.droiddirstat.R
import io.github.gubir34.droiddirstat.model.Node
import io.github.gubir34.droiddirstat.scan.Category
import io.github.gubir34.droiddirstat.util.Format

fun rgb(c: Int) = Color(0xFF000000.toInt() or c)

@Composable
fun categoryName(c: Category): String = stringResource(
    when (c) {
        Category.VIDEO -> R.string.cat_video
        Category.IMAGE -> R.string.cat_image
        Category.AUDIO -> R.string.cat_audio
        Category.DOCUMENT -> R.string.cat_document
        Category.ARCHIVE -> R.string.cat_archive
        Category.APP -> R.string.cat_app
        Category.CODE -> R.string.cat_code
        Category.DATA -> R.string.cat_data
        Category.OTHER -> R.string.cat_other
    },
)

/** A horizontal bar showing [fraction] of something. */
@Composable
fun UsageBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(color),
        )
    }
}

/**
 * One file or folder: color square (the file's treemap color), name, size, share of [total].
 * With [checked] non-null a check mark shows the selection.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NodeRow(
    node: Node,
    total: Long,
    apparent: Boolean,
    color: Int?,
    onClick: () -> Unit,
    onLongClick: () -> Unit = {},
    checked: Boolean? = null,
    highlighted: Boolean = false,
    showPath: Boolean = false,
) {
    val size = node.sizeOf(apparent)
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (highlighted) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (checked != null) {
            Icon(
                if (checked) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.padding(end = 12.dp),
            )
        }
        if (node.isDir) {
            Icon(
                if (node.flags and Node.F_UNREADABLE != 0) Icons.Filled.FolderOff else Icons.Filled.Folder,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(24.dp),
            )
        } else {
            Box(
                Modifier
                    .padding(3.dp)
                    .size(18.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(rgb(color ?: 0x808080)),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    node.name,
                    style = MaterialTheme.typography.bodyLarge,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(Format.size(size), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val sub = when {
                    showPath -> node.parent?.path ?: ""
                    node.isDir && node.flags and Node.F_UNREADABLE != 0 -> stringResource(R.string.unreadable)
                    node.isDir -> pluralStringResource(R.plurals.files, node.files, Format.count(node.files))
                    else -> Format.date(node.mtime)
                }
                Text(
                    sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.MiddleEllipsis,
                    modifier = Modifier.weight(1f),
                )
                if (total > 0) {
                    Text(
                        Format.percent(size, total),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (total > 0) {
                Spacer(Modifier.height(4.dp))
                UsageBar(size.toFloat() / total, MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** Asks before deleting. [warning] is shown in bold above the question when not null. */
@Composable
fun ConfirmDeleteDialog(nodes: Collection<Node>, warning: String? = null, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val bytes = nodes.sumOf { it.alloc }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_title)) },
        text = {
            Column {
                if (warning != null) {
                    Text(warning, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(8.dp))
                }
                val what = if (nodes.size == 1) nodes.first().name
                else pluralStringResource(R.plurals.items, nodes.size, nodes.size)
                Text(stringResource(R.string.delete_question, what, Format.size(bytes)))
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
