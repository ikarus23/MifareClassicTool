package de.syss.MifareClassicTool.ui.keymap

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import de.syss.MifareClassicTool.ui.components.MctSmoothProgressBar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.components.MctMonospaceField
import de.syss.MifareClassicTool.ui.components.MctSectionCard
import de.syss.MifareClassicTool.ui.components.MctTopAppBar

data class KeyFileChoice(
    val name: String,
    val checked: Boolean
)

data class KeyMapCreatorUiState(
    val title: String = "",
    val sectorRange: String = "",
    val sectorChooserEnabled: Boolean = true,
    val keyFiles: List<KeyFileChoice> = emptyList(),
    val progress: Int = 0,
    val progressMax: Int = 1,
    val scanning: Boolean = false,
    val createEnabled: Boolean = true,
    val cancelEnabled: Boolean = true,
    val createButtonText: String = "",
    val statusMessage: String = "",
    val showRangeDialog: Boolean = false,
    val rangeFrom: String = "",
    val rangeTo: String = "",
    val saveRangeAsDefault: Boolean = false
)

@Composable
fun KeyMapCreatorScreen(
    state: KeyMapCreatorUiState,
    onBackClick: () -> Unit,
    onToggleKeyFile: (String, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onSelectNone: () -> Unit,
    onChangeRangeClick: () -> Unit,
    onRangeFromChange: (String) -> Unit,
    onRangeToChange: (String) -> Unit,
    onSaveRangeDefaultChange: (Boolean) -> Unit,
    onConfirmRange: () -> Unit,
    onReadAllSectors: () -> Unit,
    onDismissRange: () -> Unit,
    onCreateClick: () -> Unit,
    onCancelClick: () -> Unit
) {
    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            MctTopAppBar(
                title = state.title.ifBlank { stringResource(R.string.action_create_key_map) },
                onBackClick = onBackClick
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                shadowElevation = 8.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(
                                WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.text_key_map_progress),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    MctSmoothProgressBar(
                        progress = if (state.progressMax <= 0) 0f else state.progress.toFloat() / state.progressMax,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("progress_key_map")
                    )
                    if (state.statusMessage.isNotBlank()) {
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.testTag("text_key_map_status")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = onCancelClick,
                            enabled = state.cancelEnabled,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_cancel_key_map")
                        ) {
                            Text(
                                text = stringResource(R.string.action_cancel),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                        Button(
                            onClick = onCreateClick,
                            enabled = state.createEnabled && !state.scanning,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(2f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_create_key_map")
                        ) {
                            Text(
                                text = state.createButtonText.ifBlank { stringResource(R.string.action_create_key_map) },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("key_map_creator_screen"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MctSectionCard(title = stringResource(R.string.text_sector_range)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = state.sectorRange,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("text_sector_range")
                    )
                    OutlinedButton(
                        onClick = onChangeRangeClick,
                        enabled = state.sectorChooserEnabled && !state.scanning,
                        modifier = Modifier.testTag("btn_change_sector_range")
                    ) {
                        Text(stringResource(R.string.action_change))
                    }
                }
            }

            MctSectionCard(title = stringResource(R.string.text_choose_key_files)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onSelectAll,
                        enabled = !state.scanning,
                        modifier = Modifier.testTag("btn_select_all_keys")
                    ) {
                        Text(stringResource(R.string.action_select_all))
                    }
                    OutlinedButton(
                        onClick = onSelectNone,
                        enabled = !state.scanning,
                        modifier = Modifier.testTag("btn_select_none_keys")
                    ) {
                        Text(stringResource(R.string.action_select_none))
                    }
                }
                Column(modifier = Modifier.testTag("list_key_files")) {
                    for (file in state.keyFiles) {
                        key(file.name) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("key_file_${file.name}"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = file.checked,
                                    onCheckedChange = { checked -> onToggleKeyFile(file.name, checked) },
                                    enabled = !state.scanning
                                )
                                Text(text = file.name, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.showRangeDialog) {
        AlertDialog(
            onDismissRequest = onDismissRange,
            title = { Text(stringResource(R.string.dialog_mapping_range_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.dialog_mapping_range))
                    MctMonospaceField(
                        value = state.rangeFrom,
                        onValueChange = onRangeFromChange,
                        placeholder = stringResource(R.string.text_from),
                        testTag = "field_range_from",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    MctMonospaceField(
                        value = state.rangeTo,
                        onValueChange = onRangeToChange,
                        placeholder = stringResource(R.string.text_to),
                        testTag = "field_range_to",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = state.saveRangeAsDefault,
                            onCheckedChange = onSaveRangeDefaultChange,
                            modifier = Modifier.testTag("check_save_range_default")
                        )
                        Text(stringResource(R.string.action_save_as_default))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onConfirmRange, modifier = Modifier.testTag("btn_confirm_range")) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onReadAllSectors, modifier = Modifier.testTag("btn_read_all_sectors")) {
                        Text(stringResource(R.string.action_read_all_sectors))
                    }
                    TextButton(onClick = onDismissRange) {
                        Text(stringResource(R.string.action_cancel))
                    }
                }
            }
        )
    }
}
