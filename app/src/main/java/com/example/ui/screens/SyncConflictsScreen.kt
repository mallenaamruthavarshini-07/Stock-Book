package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SyncConflictEntity
import com.example.data.local.SyncQueueEntity
import com.example.ui.components.BiButtonText
import com.example.ui.components.BiText
import com.example.ui.components.PremiumCard
import com.example.ui.components.syncEntityResId
import com.example.ui.components.syncOpStatusResId
import com.example.ui.components.syncOperationResId
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.StockBookTheme

@Composable
fun SyncConflictsScreen(
    queue: List<SyncQueueEntity>,
    conflicts: List<SyncConflictEntity>,
    isSyncing: Boolean,
    serverUrl: String,
    onSyncNow: () -> Unit,
    onRetryAll: () -> Unit,
    onResolveConflict: (SyncConflictEntity, String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val extras = StockBookTheme.extras

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                    BiText(
                        resId = R.string.sync_title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (extras.isDark) MaterialTheme.colorScheme.onBackground else BrandDarkOrange
                    )
                }
                if (isSyncing) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                }
            }

            Spacer(Modifier.height(10.dp))

            PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                if (serverUrl.isBlank()) {
                    BiText(R.string.sync_local_mode_note, style = MaterialTheme.typography.bodySmall, maxLines = 3)
                } else {
                    BiText(R.string.sync_cloud_endpoint, serverUrl, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onSyncNow, enabled = !isSyncing, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 3.dp))
                        BiButtonText(R.string.action_sync_now, color = MaterialTheme.colorScheme.onPrimary)
                    }
                    OutlinedButton(onClick = onRetryAll, enabled = !isSyncing && queue.any { it.status == "FAILED" || it.status == "RETRY" }, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                        Spacer(Modifier.padding(horizontal = 3.dp))
                        BiButtonText(R.string.action_retry)
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item(key = "conflicts_header") {
                    BiText(
                        R.string.sync_conflicts,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
                if (conflicts.isEmpty()) {
                    item(key = "no_conflicts") {
                        PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp) {
                            BiText(R.string.sync_no_conflicts, style = MaterialTheme.typography.bodyMedium, color = extras.inStock, maxLines = 2)
                        }
                    }
                } else {
                    items(conflicts, key = { it.id }) { conflict ->
                        PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 14.dp, borderColor = extras.outOfStock.copy(alpha = 0.45f)) {
                            Text(conflict.entityTitle, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                            BiText(syncEntityResId(conflict.entityType), style = MaterialTheme.typography.labelSmall, color = extras.orange)
                            BiText(
                                R.string.sync_version_compare,
                                conflict.baseVersion,
                                conflict.serverVersion,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = { onResolveConflict(conflict, "KEEP_LOCAL") }, modifier = Modifier.weight(1f)) {
                                    BiButtonText(R.string.sync_keep_local, color = MaterialTheme.colorScheme.onPrimary)
                                }
                                OutlinedButton(onClick = { onResolveConflict(conflict, "USE_SERVER") }, modifier = Modifier.weight(1f)) {
                                    BiButtonText(R.string.sync_use_server)
                                }
                            }
                        }
                    }
                }

                item(key = "queue_header") {
                    BiText(
                        R.string.sync_pending_ops,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                items(queue, key = { it.clientOpId }) { op ->
                    PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 12.dp) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(modifier = Modifier.weight(1f)) {
                                BiText(syncEntityResId(op.entityType), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                                BiText(syncOperationResId(op.operation), style = MaterialTheme.typography.labelSmall, color = extras.orange)
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                BiText(syncOpStatusResId(op.status), style = MaterialTheme.typography.labelMedium, horizontalAlignment = Alignment.End)
                                BiText(R.string.sync_retries_label, op.retryCount, style = MaterialTheme.typography.labelSmall, horizontalAlignment = Alignment.End)
                            }
                        }
                        op.lastError?.takeIf { it.isNotBlank() }?.let { err ->
                            Spacer(Modifier.height(4.dp))
                            Text(err, style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily), color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}
