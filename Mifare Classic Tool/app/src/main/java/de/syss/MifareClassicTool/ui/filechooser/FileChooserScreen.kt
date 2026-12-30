package de.syss.MifareClassicTool.ui.filechooser

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.Icon
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.components.MctActionButton
import de.syss.MifareClassicTool.ui.components.MctTopAppBar
import java.io.File

data class FileChooserItem(
    val file: File,
    val name: String,
    val sizeText: String,
    val dateText: String
)

data class FileChooserUiState(
    val title: String,
    val chooserText: String,
    val buttonText: String,
    val allowNewFile: Boolean,
    val files: List<FileChooserItem> = emptyList(),
    val selectedFileName: String? = null,
    val stdKeyFileNames: List<String> = emptyList(),
    val isRestoreNeeded: Boolean = false,
    val modifiedStdKeyFile: ModifiedStdKeyFile? = null
)

/**
 * A standard key file the user has changed. It has to be renamed before the
 * original file can be restored.
 */
data class ModifiedStdKeyFile(
    val name: String,
    val suggestedName: String
)

/**
 * Screen of the [de.syss.MifareClassicTool.Activities.FileChooser] activity. It only shows the given state and
 * reports the user actions to the activity.
 */
@Composable
fun FileChooserScreen(
    state: FileChooserUiState,
    onSelectFile: (String) -> Unit,
    onChooseClick: () -> Unit,
    onCancel: () -> Unit,
    onCreateNewFile: (String) -> Unit,
    onDeleteSelectedFile: () -> Unit,
    onRenameSelectedFile: (String) -> Boolean,
    onImportExportClick: () -> Unit,
    onRestoreStdKeysClick: () -> Unit,
    onRenameAndRestore: (String) -> Unit,
    onSkipRestore: () -> Unit,
    prefillExtension: String = ""
) {
    var showNewFileDialog by remember { mutableStateOf(false) }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var newFileNameInput by remember { mutableStateOf("") }
    var currentSelectedName by remember(state.selectedFileName) { mutableStateOf(state.selectedFileName) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            MctTopAppBar(
                title = state.title,
                onBackClick = onCancel,
                actions = {
                    if (state.allowNewFile) {
                        IconButton(
                            onClick = {
                                newFileNameInput = prefillExtension
                                showNewFileDialog = true
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_add),
                                contentDescription = stringResource(R.string.action_create_new_file),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    if (state.isRestoreNeeded) {
                        IconButton(
                            onClick = onRestoreStdKeysClick,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_restore),
                                contentDescription = stringResource(R.string.action_restore_std_keys),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    if (state.files.isNotEmpty()) {
                        IconButton(
                            onClick = { showDeleteConfirmDialog = true },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.action_delete_file),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    IconButton(
                        onClick = onImportExportClick,
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_import_export),
                            contentDescription = stringResource(R.string.action_import_export_file),
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Chooser Info Banner
            if (state.chooserText.isNotBlank()) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Text(
                        text = state.chooserText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }

            if (state.files.isEmpty()) {
                // Empty state
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.text_no_files_in_chooser),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (state.allowNewFile) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = stringResource(R.string.text_file_chooser_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f)
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
            } else {
                // List of files
                LazyColumn(
                    modifier = Modifier
                        .weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(state.files, key = { it.name }) { item ->
                        val isSelected = (currentSelectedName == item.name)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(
                                    role = Role.RadioButton,
                                    onClick = {
                                        currentSelectedName = item.name
                                        onSelectFile(item.name)
                                    }
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                                    .heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = null
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    if (item.sizeText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${item.sizeText}  •  ${item.dateText}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isSelected) {
                                                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            }
                                        )
                                    }
                                }
                                if (isSelected) {
                                    IconButton(
                                        onClick = { showRenameDialog = true },
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_edit),
                                            contentDescription = stringResource(R.string.action_rename_file),
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Button
            MctActionButton(
                text = state.buttonText,
                onClick = onChooseClick,
                enabled = (currentSelectedName != null),
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // New File Dialog
    if (showNewFileDialog) {
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text(stringResource(R.string.dialog_new_file_title)) },
            text = {
                Column {
                    Text(
                        text = stringResource(R.string.dialog_new_file),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = newFileNameInput,
                        onValueChange = { newFileNameInput = it },
                        label = { Text(stringResource(R.string.text_enter_file_name)) },
                        singleLine = true,
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                    )
                }
            },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            confirmButton = {
                TextButton(
                    onClick = {
                        val input = newFileNameInput.trim()
                        if (input.isNotEmpty()) {
                            showNewFileDialog = false
                            onCreateNewFile(input)
                        }
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showNewFileDialog = false },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Delete File Confirmation Dialog
    if (showDeleteConfirmDialog && state.selectedFileName != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.action_delete_file),
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.error
                )
            },
            text = {
                val message = if (state.selectedFileName in state.stdKeyFileNames) {
                    R.string.dialog_delete_std_key_file
                } else {
                    R.string.dialog_delete_file
                }
                Text(stringResource(message, state.selectedFileName))
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteSelectedFile()
                    },
                ) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirmDialog = false },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }

    // Rename File Dialog
    if (showRenameDialog && state.selectedFileName != null) {
        RenameFileDialog(
            title = stringResource(R.string.action_rename_file),
            message = stringResource(R.string.dialog_rename_file, state.selectedFileName),
            initialName = state.selectedFileName,
            confirmText = stringResource(R.string.action_ok),
            onConfirm = { newName ->
                if (onRenameSelectedFile(newName)) {
                    showRenameDialog = false
                }
            },
            onDismiss = { showRenameDialog = false }
        )
    }

    // Rename a changed standard key file before restoring the original one
    if (state.modifiedStdKeyFile != null) {
        key(state.modifiedStdKeyFile) {
            RenameFileDialog(
                title = stringResource(R.string.action_restore_std_keys),
                message = stringResource(
                    R.string.dialog_restore_std_keys, state.modifiedStdKeyFile.name),
                initialName = state.modifiedStdKeyFile.suggestedName,
                confirmText = stringResource(R.string.action_rename_and_restore),
                onConfirm = onRenameAndRestore,
                onDismiss = onSkipRestore
            )
        }
    }
}

/**
 * A dialog asking the user for the new name of a file. The name without its
 * extension is selected, so it can be replaced right away.
 */
@Composable
private fun RenameFileDialog(
    title: String,
    message: String,
    initialName: String,
    confirmText: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var input by remember {
        val nameLength = initialName.lastIndexOf('.').takeIf { it > 0 } ?: initialName.length
        mutableStateOf(TextFieldValue(initialName, TextRange(0, nameLength)))
    }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(R.string.text_enter_file_name)) },
                    singleLine = true,
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                )
            }
        },
        shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        confirmButton = {
            TextButton(
                onClick = { onConfirm(input.text.trim()) },
                enabled = input.text.isNotBlank(),
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
            ) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
