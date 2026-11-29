package io.github.gubir34.droiddirstat.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.SdCard
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.gubir34.droiddirstat.R
import io.github.gubir34.droiddirstat.util.Format
import io.github.gubir34.droiddirstat.util.Storage
import io.github.gubir34.droiddirstat.util.Volume

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: AppViewModel) {
    val ctx = LocalContext.current
    val legacy = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        vm.refreshAccess()
    }
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) }) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!vm.hasAccess) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.access_title), style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(4.dp))
                        Text(stringResource(R.string.access_text), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                ctx.startActivity(Storage.allFilesAccessIntent(ctx))
                            } else {
                                legacy.launch(Storage.legacyPermissions())
                            }
                        }) { Text(stringResource(R.string.grant_access)) }
                    }
                }
            }
            vm.error?.let {
                Text(stringResource(R.string.scan_failed, it), color = MaterialTheme.colorScheme.error)
            }
            for (v in vm.volumes) VolumeCard(v, enabled = vm.hasAccess) { vm.startScan(v.path) }

            if (vm.hasAccess) {
                val folders = remember { Storage.commonFolders() }
                if (folders.isNotEmpty()) {
                    Text(stringResource(R.string.scan_folder), style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (f in folders) AssistChip(
                            onClick = { vm.startScan(f.path) },
                            label = { Text(f.name) },
                            leadingIcon = { Icon(Icons.Filled.Folder, null, Modifier.size(18.dp)) },
                        )
                    }
                }
                var path by remember { mutableStateOf("") }
                OutlinedTextField(
                    value = path,
                    onValueChange = { path = it },
                    label = { Text(stringResource(R.string.other_path)) },
                    placeholder = { Text("/storage/emulated/0/…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (path.isNotBlank()) vm.startScan(path.trim()) }),
                    trailingIcon = {
                        IconButton(onClick = { if (path.isNotBlank()) vm.startScan(path.trim()) }) {
                            Icon(Icons.Filled.Search, stringResource(R.string.scan))
                        }
                    },
                )
            }
            Text(
                stringResource(R.string.home_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VolumeCard(v: Volume, enabled: Boolean, onScan: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onScan)) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(if (v.removable) Icons.Filled.SdCard else Icons.Filled.PhoneAndroid, null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(v.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(v.path, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(onClick = onScan, enabled = enabled) { Text(stringResource(R.string.scan)) }
            }
            Spacer(Modifier.height(12.dp))
            UsageBar(if (v.total > 0) v.used.toFloat() / v.total else 0f, MaterialTheme.colorScheme.primary, Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.volume_usage, Format.size(v.used), Format.size(v.total), Format.size(v.free)),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
fun ScanningScreen(vm: AppViewModel) {
    val p = vm.progress ?: return
    Scaffold { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            androidx.compose.material3.CircularProgressIndicator()
            Spacer(Modifier.height(24.dp))
            Text(stringResource(R.string.scanning, p.path), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.scan_counts, Format.count(p.files), Format.size(p.bytes)))
            Spacer(Modifier.height(8.dp))
            Text(
                p.current,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
            )
            Spacer(Modifier.height(24.dp))
            Button(onClick = { vm.cancelScan() }) { Text(stringResource(R.string.cancel)) }
        }
    }
}
