package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.io.CsvImportPreview
import com.example.data.local.UserEntity
import com.example.data.preferences.UserSettings
import com.example.ui.components.BiButtonText
import com.example.ui.components.BiText
import com.example.ui.components.PremiumCard
import com.example.ui.components.getBiMessage
import com.example.ui.theme.AmbienceMode
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.BrandDarkOrange
import com.example.ui.theme.StockBookTheme
import kotlinx.coroutines.launch

/**
 * SETTINGS Screen (stacked Telugu first + English below throughout):
 * - Theme (Light / Dark / System)
 * - Animations (Full / Subtle / Off)
 * - Cloud Sync Server URL + Test Connection + Auto Sync + Cloud Sync screen link
 * - CSV Import/Export & JSON Backup/Restore (SAF)
 * - Account Switcher, Log Out & Delete Account
 */
@Composable
fun SettingsScreen(
    user: UserEntity,
    savedUsers: List<UserEntity>,
    settings: UserSettings,
    csvPreview: CsvImportPreview?,
    pendingCount: Int,
    conflictCount: Int,
    onSetTheme: (AppThemeMode) -> Unit,
    onSetLanguage: (String) -> Unit,
    onSetAmbience: (AmbienceMode) -> Unit,
    onSetAutoSync: (Boolean) -> Unit,
    onSaveServerUrl: (String) -> Unit,
    onTestConnection: (String) -> Unit,
    onOpenSyncScreen: () -> Unit,
    onExportProductsCsv: suspend () -> String,
    onPreviewCsvImport: (String) -> Unit,
    onCommitCsvImport: () -> Unit,
    onClearCsvPreview: () -> Unit,
    onGenerateBackupJson: suspend () -> String,
    onRestoreBackupJson: (String, Boolean) -> Unit,
    onSwitchAccount: (String) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: () -> Unit,
    onMessage: (String) -> Unit,
    onBack: (() -> Unit)? = null
) {
    val extras = StockBookTheme.extras
    val context = LocalContext.current
    if (onBack != null) {
        BackHandler(onBack = onBack)
    }
    val scope = rememberCoroutineScope()

    var serverUrlDraft by remember(settings.serverBaseUrl) { mutableStateOf(settings.serverBaseUrl) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val exportCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val csv = onExportProductsCsv()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                    onMessage(context.getBiMessage(R.string.msg_csv_exported))
                }.onFailure {
                    onMessage(context.getBiMessage(R.string.msg_export_failed, it.message ?: ""))
                }
            }
        }
    }

    val importCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    onPreviewCsvImport(text)
                }.onFailure {
                    onMessage(context.getBiMessage(R.string.msg_import_read_failed, it.message ?: ""))
                }
            }
        }
    }

    val backupJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val json = onGenerateBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                    onMessage(context.getBiMessage(R.string.msg_json_saved))
                }.onFailure {
                    onMessage(context.getBiMessage(R.string.msg_backup_failed, it.message ?: ""))
                }
            }
        }
    }

    val restoreJsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                    onRestoreBackupJson(text, false)
                }.onFailure {
                    onMessage(context.getBiMessage(R.string.msg_restore_read_failed, it.message ?: ""))
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onBack != null) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("settings_back_button")
                        ) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = context.getString(R.string.action_back),
                                tint = if (extras.isDark) MaterialTheme.colorScheme.onBackground else BrandDarkOrange
                            )
                        }
                    }
                    BiText(
                        resId = R.string.settings_title,
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (extras.isDark) MaterialTheme.colorScheme.onBackground else BrandDarkOrange
                    )
                }
            }

            // Appearance & Animations
            item(key = "appearance") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    BiText(R.string.settings_appearance, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(10.dp))
                    BiText(R.string.settings_language, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = settings.languageCode == "te", onClick = { onSetLanguage("te") }, label = { Text("తెలుగు") })
                        FilterChip(selected = settings.languageCode == "en", onClick = { onSetLanguage("en") }, label = { Text("English") })
                        FilterChip(selected = settings.languageCode == "bi", onClick = { onSetLanguage("bi") }, label = { Text("తెలుగు + English") })
                    }
                    Spacer(Modifier.height(12.dp))
                    BiText(R.string.settings_theme, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.themeMode == AppThemeMode.LIGHT,
                            onClick = { onSetTheme(AppThemeMode.LIGHT) },
                            label = { BiText(R.string.theme_light, style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = settings.themeMode == AppThemeMode.DARK,
                            onClick = { onSetTheme(AppThemeMode.DARK) },
                            label = { BiText(R.string.theme_dark, style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = settings.themeMode == AppThemeMode.SYSTEM,
                            onClick = { onSetTheme(AppThemeMode.SYSTEM) },
                            label = { BiText(R.string.theme_system, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    BiText(R.string.settings_ambience, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.ambienceMode == AmbienceMode.FULL,
                            onClick = { onSetAmbience(AmbienceMode.FULL) },
                            label = { BiText(R.string.ambience_full, style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = settings.ambienceMode == AmbienceMode.SUBTLE,
                            onClick = { onSetAmbience(AmbienceMode.SUBTLE) },
                            label = { BiText(R.string.ambience_subtle, style = MaterialTheme.typography.labelSmall) }
                        )
                        FilterChip(
                            selected = settings.ambienceMode == AmbienceMode.OFF,
                            onClick = { onSetAmbience(AmbienceMode.OFF) },
                            label = { BiText(R.string.ambience_off, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }

            // Cloud Sync
            item(key = "cloud_sync") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    BiText(R.string.sync_title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = serverUrlDraft,
                        onValueChange = { serverUrlDraft = it },
                        label = { BiText(R.string.settings_server, style = MaterialTheme.typography.labelMedium) },
                        placeholder = { Text(context.getString(R.string.settings_server_placeholder)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("settings_server_url_input")
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { onSaveServerUrl(serverUrlDraft) }, modifier = Modifier.weight(1f)) {
                            BiButtonText(R.string.action_save, color = MaterialTheme.colorScheme.onPrimary)
                        }
                        OutlinedButton(onClick = { onTestConnection(serverUrlDraft) }, modifier = Modifier.weight(1f)) {
                            BiButtonText(R.string.settings_test_connection)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        BiText(R.string.settings_auto_sync, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(checked = settings.autoSyncEnabled, onCheckedChange = onSetAutoSync)
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(onClick = onOpenSyncScreen, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        BiButtonText(R.string.sync_title)
                        if (pendingCount > 0 || conflictCount > 0) {
                            Spacer(Modifier.width(6.dp))
                            Text("($pendingCount / $conflictCount)", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // CSV Import / Export & JSON Backup / Restore
            item(key = "data_tools") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    BiText(R.string.data_tools_title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { exportCsvLauncher.launch("my_stock_book_products.csv") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Upload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            BiButtonText(R.string.data_csv_export)
                        }
                        OutlinedButton(
                            onClick = { importCsvLauncher.launch(arrayOf("text/*", "text/csv")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            BiButtonText(R.string.data_csv_import)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { backupJsonLauncher.launch("my_stock_book_backup.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Upload, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            BiButtonText(R.string.data_json_backup)
                        }
                        OutlinedButton(
                            onClick = { restoreJsonLauncher.launch(arrayOf("application/json", "text/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            BiButtonText(R.string.data_json_restore)
                        }
                    }
                }
            }

            // Account & Profiles
            item(key = "account") {
                PremiumCard(modifier = Modifier.fillMaxWidth(), contentPadding = 16.dp) {
                    BiText(R.string.settings_account, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.Person, contentDescription = null, tint = extras.orange)
                        Text(user.fullName, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold))
                    }
                    if (savedUsers.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        BiText(R.string.auth_switch_account, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        savedUsers.filter { it.id != user.id }.forEach { other ->
                            Surface(
                                onClick = { onSwitchAccount(other.id) },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, extras.cardBorder.copy(alpha = 0.6f)),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                            ) {
                                Text(other.fullName, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onLogout, modifier = Modifier.weight(1f)) {
                            Icon(Icons.AutoMirrored.Outlined.Logout, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            BiButtonText(R.string.auth_logout)
                        }
                        Button(
                            onClick = { showDeleteConfirm = true },
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Outlined.DeleteForever, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            BiButtonText(R.string.settings_delete_account, color = MaterialTheme.colorScheme.onError)
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }

    csvPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = onClearCsvPreview,
            title = { BiText(R.string.csv_preview_title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BiText(R.string.csv_preview_ready, preview.validProducts.size, style = MaterialTheme.typography.bodyMedium)
                    BiText(R.string.csv_preview_skipped, preview.skippedDuplicates, style = MaterialTheme.typography.bodyMedium)
                    BiText(R.string.csv_preview_errors, preview.errors.size, style = MaterialTheme.typography.bodyMedium)
                    preview.errors.take(4).forEach { err ->
                        Text(err, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                Button(onClick = onCommitCsvImport, enabled = preview.validProducts.isNotEmpty()) {
                    BiButtonText(R.string.action_import, color = MaterialTheme.colorScheme.onPrimary)
                }
            },
            dismissButton = {
                TextButton(onClick = onClearCsvPreview) { BiButtonText(R.string.action_cancel) }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { BiText(R.string.settings_delete_account, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)) },
            text = { BiText(R.string.settings_delete_account_body, user.fullName, style = MaterialTheme.typography.bodyMedium, maxLines = 3) },
            confirmButton = {
                Button(
                    onClick = { showDeleteConfirm = false; onDeleteAccount() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    BiButtonText(R.string.action_delete, color = MaterialTheme.colorScheme.onError)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { BiButtonText(R.string.action_cancel) }
            }
        )
    }
}
