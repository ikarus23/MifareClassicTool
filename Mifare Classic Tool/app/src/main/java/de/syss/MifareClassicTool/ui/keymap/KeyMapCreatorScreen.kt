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

/**
 * Screen of the [de.syss.MifareClassicTool.Activities.KeyMapCreator] activity. It only shows the given state and
 * reports the user actions to the activity.
 */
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
                    )
                    if (state.statusMessage.isNotBlank()) {
                        Text(
                            text = state.statusMessage,
                            style = MaterialTheme.typography.bodySmall,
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
                .padding(16.dp),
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
                    )
                    OutlinedButton(
                        onClick = onChangeRangeClick,
                        enabled = state.sectorChooserEnabled && !state.scanning,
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
                    ) {
                        Text(stringResource(R.string.action_select_all))
                    }
                    OutlinedButton(
                        onClick = onSelectNone,
                        enabled = !state.scanning,
                    ) {
                        Text(stringResource(R.string.action_select_none))
                    }
                }
                Column {
                    for (file in state.keyFiles) {
                        key(file.name) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth(),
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
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    MctMonospaceField(
                        value = state.rangeTo,
                        onValueChange = onRangeToChange,
                        placeholder = stringResource(R.string.text_to),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = state.saveRangeAsDefault,
                            onCheckedChange = onSaveRangeDefaultChange,
                        )
                        Text(stringResource(R.string.action_save_as_default))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onConfirmRange) {
                    Text(stringResource(R.string.action_ok))
                }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = onReadAllSectors) {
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
