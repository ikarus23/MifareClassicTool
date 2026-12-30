/*
 * Copyright 2013 Gerhard Klostermeier
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package de.syss.MifareClassicTool.Activities

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.widget.AppCompatEditText
import androidx.compose.runtime.mutableStateOf
import de.syss.MifareClassicTool.Common
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.components.SaveConflictAction
import de.syss.MifareClassicTool.ui.components.SaveConflictRequest
import de.syss.MifareClassicTool.ui.keyeditor.KeyEditorScreen
import de.syss.MifareClassicTool.ui.keyeditor.KeyEditorUiState
import de.syss.MifareClassicTool.ui.theme.MctTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.ArrayList
import java.util.GregorianCalendar
import java.util.Locale

/**
 * Show and edit key files.
 * @author Gerhard Klostermeier
 */
class KeyEditor : BasicActivity() {

    private var mKeys: AppCompatEditText? = null
    private var mFileName: String? = null
    private var mLines: Array<String>? = null
    private var mKeysChanged: Boolean = false
    private var mCloseAfterSuccessfulSave: Boolean = false

    /** Ignore content changes while the text is set programmatically. */
    private var mSuppressContentChanged: Boolean = false

    private val mUiState = mutableStateOf(KeyEditorUiState())

    /**
     * Save conflict (the key file already exists): replace, append or cancel.
     */
    private val mSaveConflict = mutableStateOf<SaveConflictRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        var initialText = ""
        val intent = intent

        if (savedInstanceState != null) {
            mCloseAfterSuccessfulSave = savedInstanceState.getBoolean("close_after_successful_save")
            mKeysChanged = savedInstanceState.getBoolean("keys_changed")
            mFileName = savedInstanceState.getString("file_name")
            mLines = savedInstanceState.getStringArray("lines")
            if (mLines != null) {
                initialText = mLines!!.joinToString("\n")
            }
        } else if (intent != null && intent.hasExtra(FileChooser.EXTRA_CHOSEN_FILE)) {
            val keyFilePath = intent.getStringExtra(FileChooser.EXTRA_CHOSEN_FILE)
            val keyFile = if (keyFilePath != null) File(keyFilePath) else null
            if (keyFile != null) {
                mFileName = keyFile.name
                if (keyFile.exists()) {
                    val keyDump = Common.readFileLineByLine(keyFile, true, this)
                    if (keyDump == null) {
                        finish()
                        return
                    }
                    mLines = keyDump
                    initialText = keyDump.joinToString("\n")
                }
            }
            setIntent(null)
        } else {
            finish()
            return
        }

        val lines = initialText.split("\n")
        val validKeyCount = calculateValidKeyCount(lines)

        mUiState.value = KeyEditorUiState(
            fileName = mFileName,
            hasChanges = mKeysChanged,
            initialContent = initialText,
            lineCount = lines.size,
            validKeyCount = validKeyCount,
            showSaveDialog = false,
            saveFileNameInput = mFileName ?: "",
            showExitConfirmDialog = false
        )

        setContent {
            MctTheme {
                KeyEditorScreen(
                    state = mUiState.value,
                    onStateChange = { mUiState.value = it },
                    editTextRef = { editText ->
                        mKeys = editText
                    },
                    onContentChanged = { newContent ->
                        if (!mSuppressContentChanged) {
                            mKeysChanged = true
                        }
                        val currentLines = newContent.split("\n")
                        val validKeys = calculateValidKeyCount(currentLines)
                        mUiState.value = mUiState.value.copy(
                            hasChanges = mKeysChanged,
                            lineCount = currentLines.size,
                            validKeyCount = validKeys
                        )
                    },
                    onBackClick = { handleBackPress() },
                    onSaveClick = { onSave() },
                    onConfirmSave = { fileName -> confirmSaveFile(fileName) },
                    onShareClick = { shareKeyFile() },
                    onRemoveDuplicatesClick = { removeDuplicates() },
                    onExportKeysClick = { exportKeys() },
                    onDiscardAndExit = { finish() },
                    saveConflict = mSaveConflict.value,
                    onSaveConflictAction = { action -> resolveSaveConflict(action) }
                )
            }
        }
    }

    /**
     * Count the valid keys (12 hex characters) of a key file.
     * Empty lines and comments are ignored.
     * @param lines The lines of the key file.
     * @return The number of valid keys.
     */
    private fun calculateValidKeyCount(lines: List<String>): Int {
        return lines.count { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                false
            } else {
                val hexKey = trimmed.split("#")[0].trim()
                hexKey.length == 12 && hexKey.matches(Regex("[0-9A-Fa-f]{12}"))
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val text = mKeys?.text?.toString()
        if (text != null) {
            mLines = text.split(Regex(System.getProperty("line.separator") ?: "\n")).toTypedArray()
        }
        outState.putBoolean("close_after_successful_save", mCloseAfterSuccessfulSave)
        outState.putBoolean("keys_changed", mKeysChanged)
        outState.putString("file_name", mFileName)
        outState.putStringArray("lines", mLines)
    }

    /**
     * Ask the user to save the keys if there are unsaved changes.
     * Otherwise, close the editor.
     */
    private fun handleBackPress() {
        if (mKeysChanged) {
            mUiState.value = mUiState.value.copy(showExitConfirmDialog = true)
        } else {
            finish()
        }
    }

    /**
     * Set the state of [mKeysChanged] to false and close the
     * editor if [mCloseAfterSuccessfulSave] is true (due to exiting
     * with unsaved changes) after a successful save process.
     */
    fun onSaveSuccessful() {
        if (mCloseAfterSuccessfulSave) {
            finish()
        }
        mKeysChanged = false
        mUiState.value = mUiState.value.copy(hasChanges = false, fileName = mFileName)
    }

    /**
     * Set the state of [mCloseAfterSuccessfulSave] to false if
     * there was an error (or if the user hit cancel) during the save process.
     */
    fun onSaveFailure() {
        mCloseAfterSuccessfulSave = false
    }

    /**
     * Share a key file as "file://" stream resource (e.g. as e-mail attachment).
     * A dialog will be displayed in which the user can choose between apps
     * that are willing to handle the dump. For sharing, the dump will be
     * saved as temporary file.
     * @see saveKeysToTemp
     */
    private fun shareKeyFile() {
        val file = saveKeysToTemp()
        if (file == null || !file.exists() || file.isDirectory) {
            return
        }
        Common.shareTextFile(this, file)
    }

    /**
     * Export the keys using the [ImportExportTool]. For exporting, the dump
     * will be saved as temporary file.
     * @see saveKeysToTemp
     */
    private fun exportKeys() {
        val file = saveKeysToTemp()
        if (file == null || !file.exists() || file.isDirectory) {
            return
        }
        val intent = Intent(this, ImportExportTool::class.java)
        intent.putExtra(ImportExportTool.EXTRA_FILE_PATH, file.absolutePath)
        intent.putExtra(ImportExportTool.EXTRA_IS_DUMP_FILE, false)
        startActivity(intent)
    }

    /**
     * The keys will be checked and stored in the [Common.TMP_DIR] directory.
     * @return The temporary key file.
     * @see Common.TMP_DIR
     */
    private fun saveKeysToTemp(): File? {
        if (!Common.isValidKeyFileErrorToast(checkDumpAndUpdateLines(), this)) {
            return null
        }
        val currentFileName = mFileName
        val fileName = if (currentFileName.isNullOrEmpty()) {
            val calendar = GregorianCalendar()
            val fmt = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())
            fmt.calendar = calendar
            fmt.format(calendar.time)
        } else {
            currentFileName
        }
        val file = Common.getFile(Common.TMP_DIR + "/" + fileName)
        if (!Common.saveFile(file, mLines, false)) {
            Toast.makeText(this, R.string.info_save_error, Toast.LENGTH_LONG).show()
            return null
        }
        return file
    }

    /**
     * Check if it is a valid key file
     * ask user for a save name and then call [saveFile].
     * @see Common.isValidKeyFileErrorToast
     */
    private fun onSave() {
        val check = checkDumpAndUpdateLines()
        if (!Common.isValidKeyFileErrorToast(check, this)) {
            return
        }
        mUiState.value = mUiState.value.copy(
            showSaveDialog = true,
            saveFileNameInput = mFileName ?: ""
        )
    }

    /**
     * Save the keys with the file name the user entered
     * (in the [Common.KEYS_DIR] directory).
     * @param fileName The file name the user entered.
     * @see saveFile
     */
    private fun confirmSaveFile(fileName: String) {
        mUiState.value = mUiState.value.copy(showSaveDialog = false)
        val path = Common.getFile(Common.KEYS_DIR)
        saveFile(fileName, path)
    }

    /**
     * Save [mLines] to a file. Makes also sure not to overwrite a
     * standard key file.
     * @param fileName Name of the key file.
     * @param path Path of where to save the key file.
     * If the file already exists, the user can choose to overwrite it
     * or to append to it ([de.syss.MifareClassicTool.ui.components.MctSaveConflictDialog]).
     */
    private fun saveFile(fileName: String?, path: File) {
        if (fileName.isNullOrEmpty() || fileName.contains("/")) {
            Toast.makeText(this, R.string.info_invalid_file_name, Toast.LENGTH_LONG).show()
            return
        }
        if (fileName == Common.STD_KEYS || fileName == Common.STD_KEYS_EXTENDED ||
            fileName == Common.STD_HOTEL_KEYS
        ) {
            Toast.makeText(this, R.string.info_std_key_overwrite, Toast.LENGTH_LONG).show()
            return
        }
        val file = File(path.path, fileName)
        val currentLines = mLines ?: return
        mFileName = fileName
        if (file.exists()) {
            mSaveConflict.value = SaveConflictRequest(
                file = file,
                lines = currentLines,
                isDump = false,
                messageRes = R.string.dialog_save_conflict_keyfile
            )
        } else {
            persistSave(file, currentLines, append = false)
        }
    }

    /**
     * Save the file and call onSaveSuccessful() or onSaveFailure().
     */
    private fun persistSave(file: File, lines: Array<String>, append: Boolean) {
        val success = if (append) {
            Common.saveFileAppend(file, lines, false)
        } else {
            Common.saveFile(file, lines, false)
        }
        if (success) {
            Toast.makeText(this, R.string.info_save_successful, Toast.LENGTH_LONG).show()
            onSaveSuccessful()
        } else {
            Toast.makeText(this, R.string.info_save_error, Toast.LENGTH_LONG).show()
            onSaveFailure()
        }
    }

    /**
     * Handle the choice of the save conflict dialog.
     */
    private fun resolveSaveConflict(action: SaveConflictAction) {
        val request = mSaveConflict.value ?: return
        mSaveConflict.value = null
        when (action) {
            SaveConflictAction.REPLACE -> persistSave(request.file, request.lines, append = false)
            SaveConflictAction.APPEND -> persistSave(request.file, request.lines, append = true)
            SaveConflictAction.CANCEL -> onSaveFailure()
        }
    }

    /**
     * Remove duplicates (keys) from key file.
     */
    private fun removeDuplicates() {
        if (Common.isValidKeyFileErrorToast(checkDumpAndUpdateLines(), this)) {
            val currentLines = mLines ?: return
            val newLines = ArrayList<String>()
            for (rawLine in currentLines) {
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#")) {
                    newLines.add(line)
                    continue
                }
                if (!newLines.contains(line)) {
                    newLines.add(line)
                }
            }
            mLines = newLines.toTypedArray()
            setKeyArrayAsText(mLines!!)
            val linesList = newLines.toList()
            val validKeyCount = calculateValidKeyCount(linesList)
            mUiState.value = mUiState.value.copy(
                lineCount = linesList.size,
                validKeyCount = validKeyCount,
                hasChanges = true
            )
            Toast.makeText(this, R.string.action_remove_duplicates, Toast.LENGTH_SHORT).show()
        }
    }

    /**
     * Update the user input field for keys with the given lines.
     * @param lines The lines to set for the keys edit text.
     */
    private fun setKeyArrayAsText(lines: Array<String>) {
        val s = System.getProperty("line.separator") ?: "\n"
        val keyText = lines.joinToString(s)
        mSuppressContentChanged = true
        try {
            mKeys?.setText(keyText)
        } finally {
            mSuppressContentChanged = false
        }
    }

    /**
     * Check if the user input is a valid key file, convert all keys
     * to upper case and update [mLines] and [mKeys].
     * Return values should be compliant to
     * [Common.isValidKeyFileErrorToast].
     * @return
     * - 0 - All O.K.
     * - 1 - There is no key.
     * - 2 - At least one key has invalid characters (not hex).
     * - 3 - At least one key has not 6 byte (12 chars).
     * @see Common.isValidKeyFile
     */
    private fun checkDumpAndUpdateLines(): Int {
        val editorContent = mKeys?.text ?: return 1
        val editorText = editorContent.toString()
        val lines = editorText.split(Regex(System.getProperty("line.separator") ?: "\n")).toTypedArray()
        val ret = Common.isValidKeyFile(lines)
        if (ret != 0) {
            return ret
        }

        val newLines = arrayOfNulls<String>(lines.size)
        for (i in lines.indices) {
            val line = lines[i].trim()
            if (line.startsWith("#")) {
                newLines[i] = line
                continue
            }
            val content = line.split("#")[0].trim()
            if (content.isEmpty()) {
                newLines[i] = line
                continue
            }
            val upperContent = content.uppercase(Locale.getDefault())
            newLines[i] = upperContent + line.substring(12)
        }

        @Suppress("UNCHECKED_CAST")
        mLines = newLines as Array<String>
        setKeyArrayAsText(mLines!!)
        // Do not reset mKeysChanged here. The changes are only saved after
        // the user confirmed the save dialog (see onSaveSuccessful()).
        return ret
    }
}
