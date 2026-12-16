package de.syss.MifareClassicTool.ui.writetag

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import de.syss.MifareClassicTool.ui.components.MctSmoothProgressBar
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.main.MctDialogText
import de.syss.MifareClassicTool.ui.components.MctActionButton
import de.syss.MifareClassicTool.ui.components.MctMonospaceField

/**
 * The six write modes offered by a Mifare Classic tag.
 */
enum class WriteMode(val tag: String) {
    WRITE_BLOCK("write_block"),
    WRITE_DUMP("write_dump"),
    CLONE_UID("clone_uid"),
    FACTORY_FORMAT("factory_format"),
    WRITE_VALUE_BLOCK("write_value_block"),
    TRANSFER_RESTORE("transfer_restore")
}

/**
 * Text inputs of the [WriteTagScreen]. Everything the user types is kept in the
 * Activity's [WriteTagUiState], which replaces the former XML EditTexts.
 */
enum class WriteField {
    BLOCK_SECTOR,
    BLOCK_NUMBER,
    BLOCK_DATA,
    VB_SECTOR,
    VB_BLOCK,
    VB_VALUE,
    STATIC_AC,
    VTR_STAGING_SECTOR,
    VTR_STAGING_BLOCK,
    VTR_DEST_SECTOR,
    VTR_DEST_BLOCK,
    VTR_VALUE,
    VTR_ADDRESS
}

/**
 * One row of the "write issues" report (position + reason).
 */
data class WriteIssue(val position: String, val reason: String)

/**
 * A modal requested by the write logic. The Activity owns the decision logic;
 * the screen only renders and reports the user's answer back.
 */
sealed interface WriteDialog {
    data class Confirm(
        val title: String,
        val message: CharSequence,
        val confirmText: String,
        val cancellable: Boolean
    ) : WriteDialog

    data class Info(val title: String, val message: CharSequence) : WriteDialog

    data class WriteIssues(val title: String, val issues: List<WriteIssue>) : WriteDialog

    data class SectorChooser(
        val title: String,
        val sectors: List<Int>,
        val selected: Set<Int>
    ) : WriteDialog
}

/**
 * Progress of a long running write. [total] == 0 means indeterminate.
 */
data class WriteProgress(
    val title: String,
    val message: String,
    val current: Int = 0,
    val total: Int = 0
) {
    val determinate: Boolean get() = total > 0
}

/**
 * Complete UI state of the write screen.
 */
data class WriteTagUiState(
    val mode: WriteMode = WriteMode.WRITE_BLOCK,
    val blockSector: String = "",
    val blockNumber: String = "",
    val blockData: String = "",
    val vbSector: String = "",
    val vbBlock: String = "",
    val vbValue: String = "",
    val vbIncrease: Boolean = true,
    val dumpOptionsVisible: Boolean = false,
    val staticAcEnabled: Boolean = false,
    val staticAc: String = "",
    val writeManufBlock: Boolean = false,
    val vtrStagingSector: String = "",
    val vtrStagingBlock: String = "",
    val vtrDestSector: String = "",
    val vtrDestBlock: String = "",
    val vtrValue: String = "",
    val vtrAddress: String = "",
    val blockModeAvailable: Boolean = true,
    val factoryFormatAvailable: Boolean = true,
    val dumpButtonFromEditor: Boolean = false,
    val progress: WriteProgress? = null,
    val dialog: WriteDialog? = null
)

/**
 * Compose replacement for the legacy activity_write_tag.xml form. The header
 * ([WriteTagShell]) stays fixed at the top, the six mode sections scroll below.
 */
@Composable
fun WriteTagScreen(
    state: WriteTagUiState,
    onBackClick: () -> Unit,
    onModeChange: (WriteMode) -> Unit,
    onFieldChange: (WriteField, String) -> Unit,
    onWriteBlockClick: () -> Unit,
    onWriteDumpClick: () -> Unit,
    onDumpOptionsToggle: (Boolean) -> Unit,
    onStaticAcEnabledChange: (Boolean) -> Unit,
    onWriteManufChange: (Boolean) -> Unit,
    onStaticAcInfoClick: () -> Unit,
    onWriteManufInfoClick: () -> Unit,
    onCloneUidClick: () -> Unit,
    onFactoryFormatClick: () -> Unit,
    onWriteValueClick: () -> Unit,
    onIncreaseChange: (Boolean) -> Unit,
    onTransferRestoreClick: () -> Unit,
    onDialogDismiss: () -> Unit,
    onDialogConfirm: () -> Unit,
    onSectorToggle: (Int, Boolean) -> Unit,
    onSectorSelectAll: (Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .testTag("write_tag_screen")
    ) {
        WriteTagShell(onBackClick = onBackClick)

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .testTag("write_tag_form"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            WriteModeCard(
                mode = WriteMode.WRITE_BLOCK,
                label = stringResource(R.string.action_write_block),
                selected = state.mode,
                enabled = state.blockModeAvailable,
                onModeChange = onModeChange
            ) {
                WriteFieldRow(
                    label = stringResource(R.string.text_sector),
                    value = state.blockSector,
                    onValueChange = { onFieldChange(WriteField.BLOCK_SECTOR, it) },
                    testTag = "field_write_tag_sector",
                    hint = stringResource(R.string.text_starting_at_0),
                    numeric = true,
                    maxLength = 2
                )
                WriteFieldRow(
                    label = stringResource(R.string.text_block),
                    value = state.blockNumber,
                    onValueChange = { onFieldChange(WriteField.BLOCK_NUMBER, it) },
                    testTag = "field_write_tag_block",
                    hint = stringResource(R.string.text_starting_at_0),
                    numeric = true,
                    maxLength = 2
                )
                Text(
                    text = stringResource(R.string.text_data),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp)
                )
                MctMonospaceField(
                    value = state.blockData,
                    onValueChange = { onFieldChange(WriteField.BLOCK_DATA, it) },
                    placeholder = stringResource(R.string.hint_hex_16_byte),
                    testTag = "field_write_tag_data"
                )
                Spacer(modifier = Modifier.height(12.dp))
                MctActionButton(
                    text = stringResource(R.string.action_write_block),
                    onClick = onWriteBlockClick,
                    testTag = "btn_write_tag_block"
                )
            }

            WriteModeCard(
                mode = WriteMode.WRITE_DUMP,
                label = stringResource(R.string.action_write_dump_clone),
                selected = state.mode,
                enabled = true,
                onModeChange = onModeChange
            ) {
                Text(
                    text = stringResource(R.string.text_write_dump_info),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                MctActionButton(
                    text = if (state.dumpButtonFromEditor) {
                        stringResource(R.string.action_write_dump)
                    } else {
                        stringResource(R.string.action_write_full_dump)
                    },
                    onClick = onWriteDumpClick,
                    testTag = "btn_write_tag_dump"
                )
                CheckRow(
                    label = stringResource(R.string.action_show_options),
                    checked = state.dumpOptionsVisible,
                    onCheckedChange = onDumpOptionsToggle,
                    testTag = "check_write_tag_dump_options"
                )
                if (state.dumpOptionsVisible) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp)
                            .testTag("write_tag_dump_options"),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = state.staticAcEnabled,
                                onCheckedChange = onStaticAcEnabledChange,
                                modifier = Modifier.testTag("check_write_tag_static_ac")
                            )
                            Text(
                                text = stringResource(R.string.action_static_ac),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            InfoIconButton(
                                onClick = onStaticAcInfoClick,
                                testTag = "btn_write_tag_static_ac_info"
                            )
                        }
                        MctMonospaceField(
                            value = state.staticAc,
                            onValueChange = { onFieldChange(WriteField.STATIC_AC, it) },
                            placeholder = stringResource(R.string.text_static_ac_default),
                            testTag = "field_write_tag_static_ac"
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = state.writeManufBlock,
                                onCheckedChange = onWriteManufChange,
                                modifier = Modifier.testTag("check_write_tag_write_manuf")
                            )
                            Text(
                                text = stringResource(R.string.action_write_mfid),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            InfoIconButton(
                                onClick = onWriteManufInfoClick,
                                testTag = "btn_write_tag_write_manuf_info"
                            )
                        }
                    }
                }
            }

            WriteModeCard(
                mode = WriteMode.CLONE_UID,
                label = stringResource(R.string.action_show_clone_uid),
                selected = state.mode,
                enabled = true,
                onModeChange = onModeChange
            ) {
                MctActionButton(
                    text = stringResource(R.string.action_open_clone_uid_tool),
                    onClick = onCloneUidClick,
                    testTag = "btn_write_tag_clone_uid"
                )
            }

            WriteModeCard(
                mode = WriteMode.FACTORY_FORMAT,
                label = stringResource(R.string.action_factory_format),
                selected = state.mode,
                enabled = state.factoryFormatAvailable,
                onModeChange = onModeChange
            ) {
                Text(
                    text = stringResource(R.string.text_factory_format_info),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(12.dp))
                MctActionButton(
                    text = stringResource(R.string.action_factory_format),
                    onClick = onFactoryFormatClick,
                    testTag = "btn_write_tag_factory_format"
                )
            }

            WriteModeCard(
                mode = WriteMode.WRITE_VALUE_BLOCK,
                label = stringResource(R.string.text_incr_decr_value_block),
                selected = state.mode,
                enabled = true,
                onModeChange = onModeChange
            ) {
                Text(
                    text = stringResource(R.string.text_incr_decr_value_block_info),
                    style = MaterialTheme.typography.bodyMedium
                )
                WriteFieldRow(
                    label = stringResource(R.string.text_sector),
                    value = state.vbSector,
                    onValueChange = { onFieldChange(WriteField.VB_SECTOR, it) },
                    testTag = "field_write_tag_vb_sector",
                    hint = stringResource(R.string.text_starting_at_0),
                    numeric = true,
                    maxLength = 2
                )
                WriteFieldRow(
                    label = stringResource(R.string.text_block),
                    value = state.vbBlock,
                    onValueChange = { onFieldChange(WriteField.VB_BLOCK, it) },
                    testTag = "field_write_tag_vb_block",
                    hint = stringResource(R.string.text_starting_at_0),
                    numeric = true,
                    maxLength = 2
                )
                WriteFieldRow(
                    label = stringResource(R.string.text_value),
                    value = state.vbValue,
                    onValueChange = { onFieldChange(WriteField.VB_VALUE, it) },
                    testTag = "field_write_tag_vb_value",
                    numeric = true,
                    maxLength = 10
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = state.vbIncrease,
                        onClick = { onIncreaseChange(true) },
                        modifier = Modifier.testTag("radio_write_tag_increment")
                    )
                    Text(
                        text = stringResource(R.string.text_increment),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = !state.vbIncrease,
                        onClick = { onIncreaseChange(false) },
                        modifier = Modifier.testTag("radio_write_tag_decrement")
                    )
                    Text(
                        text = stringResource(R.string.text_decrement),
                        style = MaterialTheme.typography.bodyLarge
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                MctActionButton(
                    text = stringResource(R.string.action_write_value_block),
                    onClick = onWriteValueClick,
                    testTag = "btn_write_tag_value_block"
                )
            }

            WriteModeCard(
                mode = WriteMode.TRANSFER_RESTORE,
                label = stringResource(R.string.text_transfer_restore_value_block),
                selected = state.mode,
                enabled = true,
                onModeChange = onModeChange
            ) {
                Text(
                    text = stringResource(R.string.text_transfer_restore_value_block_info),
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = stringResource(R.string.text_staging),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.vtrStagingSector,
                        onValueChange = {
                            if (it.length <= 2) onFieldChange(WriteField.VTR_STAGING_SECTOR, it)
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.text_sector)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("field_write_tag_vtr_staging_sector")
                    )
                    OutlinedTextField(
                        value = state.vtrStagingBlock,
                        onValueChange = {
                            if (it.length <= 2) onFieldChange(WriteField.VTR_STAGING_BLOCK, it)
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.text_block)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("field_write_tag_vtr_staging_block")
                    )
                }
                Text(
                    text = stringResource(R.string.text_destination),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.vtrDestSector,
                        onValueChange = {
                            if (it.length <= 2) onFieldChange(WriteField.VTR_DEST_SECTOR, it)
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.text_sector)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("field_write_tag_vtr_dest_sector")
                    )
                    OutlinedTextField(
                        value = state.vtrDestBlock,
                        onValueChange = {
                            if (it.length <= 2) onFieldChange(WriteField.VTR_DEST_BLOCK, it)
                        },
                        singleLine = true,
                        label = { Text(stringResource(R.string.text_block)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("field_write_tag_vtr_dest_block")
                    )
                }
                Text(
                    text = stringResource(R.string.text_value_and_address),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = state.vtrValue,
                        onValueChange = {
                            if (it.length <= 10) onFieldChange(WriteField.VTR_VALUE, it)
                        },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.hint_int_423)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(2f)
                            .testTag("field_write_tag_vtr_value")
                    )
                    OutlinedTextField(
                        value = state.vtrAddress,
                        onValueChange = {
                            if (it.length <= 2) onFieldChange(WriteField.VTR_ADDRESS, it)
                        },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.hint_hex_00)) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("field_write_tag_vtr_address")
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                MctActionButton(
                    text = stringResource(R.string.action_write_value_block_transfer_restore),
                    onClick = onTransferRestoreClick,
                    testTag = "btn_write_tag_transfer_restore"
                )
            }
        }
    }

    state.progress?.let { WriteProgressDialog(it) }

    state.dialog?.let { dialog ->
        WriteTagDialogHost(
            dialog = dialog,
            onDismiss = onDialogDismiss,
            onConfirm = onDialogConfirm,
            onSectorToggle = onSectorToggle,
            onSectorSelectAll = onSectorSelectAll
        )
    }
}

@Composable
private fun WriteModeCard(
    mode: WriteMode,
    label: String,
    selected: WriteMode,
    enabled: Boolean,
    onModeChange: (WriteMode) -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val isSelected = selected == mode
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isSelected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            }
        )
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onModeChange(mode) }
                    .testTag("radio_write_tag_mode_${mode.tag}"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(
                    selected = isSelected,
                    onClick = { if (enabled) onModeChange(mode) },
                    enabled = enabled
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    }
                )
            }
            if (isSelected) {
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("write_tag_content_${mode.tag}"),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun WriteFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    testTag: String,
    hint: String = "",
    numeric: Boolean,
    maxLength: Int
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.width(64.dp)
        )
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.length <= maxLength) onValueChange(it) },
            singleLine = true,
            placeholder = { Text(hint, style = MaterialTheme.typography.bodySmall) },
            keyboardOptions = KeyboardOptions(
                keyboardType = if (numeric) KeyboardType.Number else KeyboardType.Ascii
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .weight(1f)
                .testTag(testTag)
        )
    }
}

@Composable
private fun CheckRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun InfoIconButton(onClick: () -> Unit, testTag: String) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Image(
            painter = painterResource(R.drawable.ic_help_info),
            contentDescription = stringResource(R.string.text_option_info),
            modifier = Modifier.size(24.dp)
        )
    }
}

/**
 * Modal progress. Replaces the legacy indeterminate AlertDialog + ProgressBar,
 * so every long write uses the same Material 3 progress style.
 */
@Composable
private fun WriteProgressDialog(progress: WriteProgress) {
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.testTag("write_tag_progress_dialog")
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = progress.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(16.dp))
                if (progress.determinate) {
                    MctSmoothProgressBar(
                        progress = progress.current.toFloat() / progress.total.coerceAtLeast(1),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("write_tag_progress")
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("write_tag_progress")
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (progress.determinate) {
                        "${progress.message}  ${progress.current}/${progress.total}"
                    } else {
                        progress.message
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("write_tag_progress_message")
                )
            }
        }
    }
}

@Composable
private fun WriteTagDialogHost(
    dialog: WriteDialog,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    onSectorToggle: (Int, Boolean) -> Unit,
    onSectorSelectAll: (Boolean) -> Unit
) {
    when (dialog) {
        is WriteDialog.Confirm -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = {
                Text(
                    text = dialog.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                MctDialogText(dialog.message)
            },
            confirmButton = {
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(8.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text(text = dialog.confirmText, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = if (dialog.cancellable) {
                {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            } else {
                null
            }
        )

        is WriteDialog.Info -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = {
                Text(
                    text = dialog.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                MctDialogText(dialog.message)
            },
            confirmButton = {
                TextButton(onClick = onConfirm) {
                    Text(text = stringResource(R.string.action_ok), fontWeight = FontWeight.Bold)
                }
            }
        )

        is WriteDialog.WriteIssues -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = {
                Text(
                    text = dialog.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .testTag("write_tag_issues_list")
                ) {
                    Text(
                        text = stringResource(R.string.dialog_write_issues),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    for (issue in dialog.issues) {
                        Column(modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                text = issue.position,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = issue.reason,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = onConfirm,
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_skip_blocks),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.action_cancel_all),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )

        is WriteDialog.SectorChooser -> AlertDialog(
            onDismissRequest = onDismiss,
            shape = RoundedCornerShape(24.dp),
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = {
                Text(
                    text = dialog.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .testTag("write_tag_sector_chooser")
                ) {
                    Text(
                        text = stringResource(R.string.dialog_write_sectors),
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { onSectorSelectAll(true) }) {
                            Text(stringResource(R.string.action_select_all))
                        }
                        TextButton(onClick = { onSectorSelectAll(false) }) {
                            Text(stringResource(R.string.action_select_none))
                        }
                    }
                    for (sector in dialog.sectors) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSectorToggle(sector, sector !in dialog.selected) }
                        ) {
                            Checkbox(
                                checked = sector in dialog.selected,
                                onCheckedChange = { onSectorToggle(sector, it) }
                            )
                            Text(
                                text = "${stringResource(R.string.text_sector)} $sector",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = onConfirm, shape = RoundedCornerShape(8.dp)) {
                    Text(text = stringResource(R.string.action_ok), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }
}
