package de.syss.MifareClassicTool.ui.importexport

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.components.MctSectionCard
import de.syss.MifareClassicTool.ui.components.MctTopAppBar

enum class DumpFormatChoice {
    MCT,
    JSON,
    BIN,
    EML
}

enum class KeysFormatChoice {
    KEYS,
    BIN
}

/** Kind of file to export: dump or key file. */
enum class ExportKind {
    DUMP,
    KEYS
}

/**
 * Request to choose the export format.
 *
 * Set by the Activity once the file to export is known (from the FileChooser or an intent).
 * The screen then shows the same format dialog as for importing.
 * The token is increased for each request, so exporting the same file twice shows the dialog again.
 */
data class ExportFormatRequest(
    val kind: ExportKind,
    val filePath: String,
    val token: Long
)

@Composable
fun ImportExportScreen(
    onBackClick: () -> Unit,
    onImportDumpFormatSelected: (DumpFormatChoice) -> Unit,
    onExportDumpClick: () -> Unit,
    onImportKeysFormatSelected: (KeysFormatChoice) -> Unit,
    onExportKeysClick: () -> Unit,
    onBackupAllClick: () -> Unit,
    exportRequest: ExportFormatRequest? = null,
    onExportDumpFormatSelected: (DumpFormatChoice) -> Unit = {},
    onExportKeysFormatSelected: (KeysFormatChoice) -> Unit = {},
    onExportDialogDismissed: () -> Unit = {}
) {
    var showImportDumpDialog by remember { mutableStateOf(false) }
    var showImportKeysDialog by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ExportFormatRequest?>(null) }

    // Show the format dialog if the Activity requested an export.
    LaunchedEffect(exportRequest) {
        if (exportRequest != null) {
            pendingExport = exportRequest
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            MctTopAppBar(
                title = stringResource(R.string.title_activity_import_export_tool),
                onBackClick = onBackClick
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Dump Files
            MctSectionCard(
                title = stringResource(R.string.text_dump_files),
                modifier = Modifier.testTag("card_dump_operations")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showImportDumpDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("btn_import_dump")
                    ) {
                        Text(text = stringResource(R.string.action_import_dump))
                    }

                    Button(
                        onClick = onExportDumpClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("btn_export_dump")
                    ) {
                        Text(text = stringResource(R.string.action_export_dump))
                    }
                }
            }

            // 2. Key Files
            MctSectionCard(
                title = stringResource(R.string.text_key_files),
                modifier = Modifier.testTag("card_key_operations")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showImportKeysDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("btn_import_keys")
                    ) {
                        Text(text = stringResource(R.string.action_import_keys))
                    }

                    Button(
                        onClick = onExportKeysClick,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("btn_export_keys")
                    ) {
                        Text(text = stringResource(R.string.action_export_keys))
                    }
                }
            }

            // 3. Backup All
            MctSectionCard(
                title = stringResource(R.string.action_backup_all),
                modifier = Modifier.testTag("card_backup_operations")
            ) {
                OutlinedButton(
                    onClick = onBackupAllClick,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("btn_backup_all")
                ) {
                    Text(text = stringResource(R.string.action_backup_all))
                }
            }

            // 4. Instructions
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("card_instructions"),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Text(
                    text = stringResource(R.string.text_import_export_tool_info),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // Import dump: choose the format.
    if (showImportDumpDialog) {
        FormatSelectionDialog(
            title = stringResource(R.string.text_choose_file_type),
            options = listOf(
                DumpFormatChoice.MCT to stringResource(R.string.action_file_type_mct),
                DumpFormatChoice.JSON to stringResource(R.string.action_file_type_json),
                DumpFormatChoice.BIN to stringResource(R.string.action_file_type_mdf_bin),
                DumpFormatChoice.EML to stringResource(R.string.action_file_type_eml)
            ),
            testTagPrefix = "format_dump",
            onDismiss = { showImportDumpDialog = false },
            onSelect = { format ->
                showImportDumpDialog = false
                onImportDumpFormatSelected(format)
            }
        )
    }

    // Import keys: choose the format.
    if (showImportKeysDialog) {
        FormatSelectionDialog(
            title = stringResource(R.string.text_choose_file_type),
            options = listOf(
                KeysFormatChoice.KEYS to stringResource(R.string.action_file_type_keys),
                KeysFormatChoice.BIN to stringResource(R.string.action_file_type_bin)
            ),
            testTagPrefix = "format_keys",
            onDismiss = { showImportKeysDialog = false },
            onSelect = { format ->
                showImportKeysDialog = false
                onImportKeysFormatSelected(format)
            }
        )
    }

    // Export: file chosen, choose the format.
    pendingExport?.let { request ->
        when (request.kind) {
            ExportKind.DUMP -> FormatSelectionDialog(
                title = stringResource(R.string.text_choose_file_type),
                options = listOf(
                    DumpFormatChoice.MCT to stringResource(R.string.action_file_type_mct),
                    DumpFormatChoice.JSON to stringResource(R.string.action_file_type_json),
                    DumpFormatChoice.BIN to stringResource(R.string.action_file_type_mdf_bin),
                    DumpFormatChoice.EML to stringResource(R.string.action_file_type_eml)
                ),
                testTagPrefix = "format_export_dump",
                onDismiss = {
                    pendingExport = null
                    onExportDialogDismissed()
                },
                onSelect = { format ->
                    pendingExport = null
                    onExportDumpFormatSelected(format)
                }
            )

            ExportKind.KEYS -> FormatSelectionDialog(
                title = stringResource(R.string.text_choose_file_type),
                options = listOf(
                    KeysFormatChoice.KEYS to stringResource(R.string.action_file_type_keys),
                    KeysFormatChoice.BIN to stringResource(R.string.action_file_type_bin)
                ),
                testTagPrefix = "format_export_keys",
                onDismiss = {
                    pendingExport = null
                    onExportDialogDismissed()
                },
                onSelect = { format ->
                    pendingExport = null
                    onExportKeysFormatSelected(format)
                }
            )
        }
    }
}

/**
 * File format dialog (Material 3) used for importing and exporting.
 *
 * The test tag of each option is "<testTagPrefix>_<enum name>", e.g. "format_dump_JSON"
 * or "format_export_keys_BIN".
 */
@Composable
private fun <T : Enum<T>> FormatSelectionDialog(
    title: String,
    options: List<Pair<T, String>>,
    testTagPrefix: String,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((value, label) in options) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { onSelect(value) }
                            .testTag("${testTagPrefix}_${value.name}"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
