package de.syss.MifareClassicTool.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import de.syss.MifareClassicTool.R
import java.io.File

/** What to do if the file already exists. */
enum class SaveConflictAction {
    REPLACE,
    APPEND,
    CANCEL
}

/**
 * Save conflict request.
 *
 * Set by the Activity if the file already exists. The screen then shows the save
 * conflict dialog (replaces Common.checkFileExistenceAndSave()).
 *
 * @property file The file to save.
 * @property lines The lines to save.
 * @property isDump True for a dump file, false for a key file.
 * @property messageRes Message of the dialog.
 */
class SaveConflictRequest(
    val file: File,
    val lines: Array<String>,
    val isDump: Boolean,
    val messageRes: Int
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SaveConflictRequest) return false
        return file == other.file &&
            isDump == other.isDump &&
            messageRes == other.messageRes &&
            lines.contentEquals(other.lines)
    }

    override fun hashCode(): Int {
        var result = file.hashCode()
        result = 31 * result + lines.contentHashCode()
        result = 31 * result + isDump.hashCode()
        result = 31 * result + messageRes
        return result
    }
}

/**
 * Save conflict dialog (Material 3): replace, append or cancel.
 */
@Composable
fun MctSaveConflictDialog(
    request: SaveConflictRequest,
    onAction: (SaveConflictAction) -> Unit
) {
    AlertDialog(
        onDismissRequest = { onAction(SaveConflictAction.CANCEL) },
        modifier = Modifier.testTag("dialog_save_conflict"),
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Text(
                text = stringResource(R.string.dialog_save_conflict_title),
                fontWeight = FontWeight.Bold
            )
        },
        text = { Text(stringResource(request.messageRes)) },
        confirmButton = {
            Row {
                TextButton(
                    onClick = { onAction(SaveConflictAction.CANCEL) },
                    modifier = Modifier.testTag("btn_save_conflict_cancel")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
                TextButton(
                    onClick = { onAction(SaveConflictAction.APPEND) },
                    modifier = Modifier.testTag("btn_save_conflict_append")
                ) {
                    Text(stringResource(R.string.action_append))
                }
                TextButton(
                    onClick = { onAction(SaveConflictAction.REPLACE) },
                    modifier = Modifier.testTag("btn_save_conflict_replace")
                ) {
                    Text(stringResource(R.string.action_replace))
                }
            }
        }
    )
}
