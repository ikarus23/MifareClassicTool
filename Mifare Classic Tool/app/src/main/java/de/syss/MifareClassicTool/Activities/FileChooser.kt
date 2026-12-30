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

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import de.syss.MifareClassicTool.Common
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.StdKeyFiles
import de.syss.MifareClassicTool.ui.filechooser.FileChooserItem
import de.syss.MifareClassicTool.ui.filechooser.FileChooserScreen
import de.syss.MifareClassicTool.ui.filechooser.FileChooserUiState
import de.syss.MifareClassicTool.ui.filechooser.ModifiedStdKeyFile
import de.syss.MifareClassicTool.ui.theme.MctTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Arrays
import java.util.Date
import java.util.Locale

/**
 * A simple generic file chooser that lets the user choose a file from
 * a given directory. Optionally, it is also possible to delete files, to
 * rename them or to create new ones. This Activity should be called via startActivityForResult()
 * with an Intent containing the [EXTRA_DIR].
 * The result codes are:
 * <ul>
 * <li>[Activity.RESULT_OK] - Everything is O.K. The chosen file will be
 * in the Intent ([EXTRA_CHOSEN_FILE]).</li>
 * <li>1 - Directory from [EXTRA_DIR] does not
 * exist.</li>
 * <li>2 - No directory specified in Intent
 * ([EXTRA_DIR])</li>
 * <li>3 - RFU.</li>
 * <li>4 - Directory from [EXTRA_DIR] is not a directory.</li>
 * </ul>
 * @author Gerhard Klostermeier
 */
class FileChooser : BasicActivity() {

    companion object {
        const val EXTRA_DIR: String = "de.syss.MifareClassicTool.Activity.FileChooser.DIR"
        const val EXTRA_TITLE: String = "de.syss.MifareClassicTool.Activity.FileChooser.TITLE"
        const val EXTRA_CHOOSER_TEXT: String = "de.syss.MifareClassicTool.Activity.FileChooser.CHOOSER_TEXT"
        const val EXTRA_BUTTON_TEXT: String = "de.syss.MifareClassicTool.Activity.FileChooser.BUTTON_TEXT"
        const val EXTRA_ALLOW_NEW_FILE: String = "de.syss.MifareClassicTool.Activity.FileChooser.ALLOW_NEW_FILE"
        const val EXTRA_CHOSEN_FILE: String = "de.syss.MifareClassicTool.Activity.CHOSEN_FILE"
        const val EXTRA_CHOSEN_FILENAME: String = "de.syss.MifareClassicTool.Activity.EXTRA_CHOSEN_FILENAME"

        private val LOG_TAG: String = FileChooser::class.java.simpleName
    }

    private var mDir: File? = null
    private var mIsAllowNewFile: Boolean = false
    private var mIsKeysDir: Boolean = false
    private val mModifiedStdKeyFiles = ArrayDeque<String>()
    private val mUiState = mutableStateOf(
        FileChooserUiState(
            title = "",
            chooserText = "",
            buttonText = "",
            allowNewFile = false
        )
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val currentIntent = intent

        // Check path and initialize file list.
        if (currentIntent.hasExtra(EXTRA_DIR)) {
            val pathStr = currentIntent.getStringExtra(EXTRA_DIR)
            val path = if (pathStr != null) File(pathStr) else null
            if (path != null && path.exists()) {
                if (!path.isDirectory) {
                    setResult(4)
                    finish()
                    return
                }
                mDir = path
                mIsKeysDir = path == Common.getFile(Common.KEYS_DIR)
            } else {
                Log.e(LOG_TAG, "Directory for FileChooser does not exist.")
                setResult(1)
                finish()
                return
            }
        } else {
            Log.d(LOG_TAG, "Directory for FileChooser was not in intent.")
            setResult(2)
            finish()
            return
        }

        if (currentIntent.hasExtra(EXTRA_ALLOW_NEW_FILE)) {
            mIsAllowNewFile = currentIntent.getBooleanExtra(EXTRA_ALLOW_NEW_FILE, false)
        }

        refreshFiles()

        val prefill = if (mDir?.name == Common.KEYS_DIR) ".keys" else ""

        setContent {
            MctTheme {
                FileChooserScreen(
                    state = mUiState.value,
                    onSelectFile = { fileName ->
                        mUiState.value = mUiState.value.copy(selectedFileName = fileName)
                    },
                    onChooseClick = { chooseSelectedFile() },
                    onCancel = { finish() },
                    onCreateNewFile = { newName -> createNewFile(newName) },
                    onDeleteSelectedFile = { deleteSelectedFile() },
                    onRenameSelectedFile = { newName -> renameSelectedFile(newName) },
                    onImportExportClick = { onImportExportFiles() },
                    onRestoreStdKeysClick = { restoreStdKeyFiles() },
                    onRenameAndRestore = { newName -> renameAndRestoreStdKeyFile(newName) },
                    onSkipRestore = { showNextModifiedStdKeyFile() },
                    prefillExtension = prefill
                )
            }
        }
    }

    /**
     * Update the file list (e.g. after files were imported).
     */
    override fun onStart() {
        super.onStart()
        if (mDir != null) {
            refreshFiles()
        }
    }

    /**
     * Update the file list and the components that depend on it
     * (e.g. disable the open file button if there is no file).
     *
     * @return True if directory is empty. False otherwise.
     */
    private fun refreshFiles() {
        val path = mDir ?: return
        val currentIntent = intent

        val screenTitle = if (currentIntent.hasExtra(EXTRA_TITLE)) {
            currentIntent.getStringExtra(EXTRA_TITLE) ?: getString(R.string.title_activity_file_chooser)
        } else {
            getString(R.string.title_activity_file_chooser)
        }

        val buttonText = if (currentIntent.hasExtra(EXTRA_BUTTON_TEXT)) {
            currentIntent.getStringExtra(EXTRA_BUTTON_TEXT) ?: getString(R.string.action_choose_file)
        } else {
            getString(R.string.action_choose_file)
        }

        val files = path.listFiles()
        val itemList = mutableListOf<FileChooserItem>()
        var isEmpty = true

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())

        if (files != null && files.isNotEmpty()) {
            Arrays.sort(files)
            for (f in files) {
                if (f.isFile) {
                    val sizeText = if (f.length() < 1024) "${f.length()} B" else "${f.length() / 1024} KB"
                    val dateText = dateFormat.format(Date(f.lastModified()))
                    itemList.add(
                        FileChooserItem(
                            file = f,
                            name = f.name,
                            sizeText = sizeText,
                            dateText = dateText
                        )
                    )
                }
            }
            isEmpty = itemList.isEmpty()
        }

        var chooserText = ""
        if ((!Common.isFirstInstall() && isEmpty) ||
            (!Common.isFirstInstall() && files != null && files.size == 3 &&
                    files[0].name == Common.STD_KEYS_EXTENDED &&
                    files[2].name == Common.STD_KEYS &&
                    files[1].name == Common.STD_HOTEL_KEYS)
        ) {
            chooserText += getString(R.string.text_missing_files_update) + "\n\n"
        }
        if (currentIntent.hasExtra(EXTRA_CHOOSER_TEXT)) {
            chooserText += currentIntent.getStringExtra(EXTRA_CHOOSER_TEXT)
        } else {
            chooserText += getString(R.string.text_chooser_info_text)
        }

        val currentSelected = mUiState.value.selectedFileName
        val newSelected = if (itemList.any { it.name == currentSelected }) {
            currentSelected
        } else {
            itemList.firstOrNull()?.name
        }

        mUiState.value = FileChooserUiState(
            title = screenTitle,
            chooserText = chooserText,
            buttonText = buttonText,
            allowNewFile = mIsAllowNewFile,
            files = itemList,
            selectedFileName = newSelected,
            stdKeyFileNames = if (mIsKeysDir) StdKeyFiles.getNames(this) else emptyList(),
            isRestoreNeeded = mIsKeysDir && StdKeyFiles.getNames(this).any {
                StdKeyFiles.getState(this, it) != StdKeyFiles.State.Ok
            },
            modifiedStdKeyFile = mUiState.value.modifiedStdKeyFile
        )
    }

    /**
     * Finish the Activity with an Intent containing
     * [EXTRA_CHOSEN_FILE] and [EXTRA_CHOSEN_FILENAME] as result.
     * The Activity that started the file chooser gets this result through
     * the Activity Result API ([registerActivityResults]).
     *
     * @see EXTRA_CHOSEN_FILE
     * @see EXTRA_CHOSEN_FILENAME
     */
    private fun chooseSelectedFile() {
        val selectedName = mUiState.value.selectedFileName ?: return
        val currentDir = mDir ?: return
        val file = File(currentDir.path, selectedName)
        val returnIntent = Intent().apply {
            putExtra(EXTRA_CHOSEN_FILE, file.path)
            putExtra(EXTRA_CHOSEN_FILENAME, file.name)
        }
        setResult(Activity.RESULT_OK, returnIntent)
        finish()
    }

    /**
     * Ask the user for a file name, create this file and choose it.
     * ([chooseSelectedFile]).
     */
    private fun createNewFile(fileName: String) {
        val currentDir = mDir ?: return
        if (!isValidFileName(fileName)) {
            Toast.makeText(this, R.string.info_invalid_file_name, Toast.LENGTH_LONG).show()
            return
        }
        val file = File(currentDir.path, fileName)
        if (file.exists()) {
            Toast.makeText(this, R.string.info_file_already_exists, Toast.LENGTH_LONG).show()
            return
        }
        val returnIntent = Intent().apply {
            putExtra(EXTRA_CHOSEN_FILE, file.path)
            putExtra(EXTRA_CHOSEN_FILENAME, file.name)
        }
        setResult(Activity.RESULT_OK, returnIntent)
        finish()
    }

    /**
     * Delete the selected file and update the file list.
     *
     * @see refreshFiles
     */
    private fun deleteSelectedFile() {
        val selectedName = mUiState.value.selectedFileName ?: return
        val currentDir = mDir ?: return
        val file = File(currentDir.path, selectedName)
        file.delete()
        refreshFiles()
    }

    /**
     * Rename the selected file and update the file list.
     * The content and the date of the file do not change.
     * @param newName The new name of the file.
     * @return True if the file was renamed. False otherwise.
     * @see renameFile
     */
    private fun renameSelectedFile(newName: String): Boolean {
        val selectedName = mUiState.value.selectedFileName ?: return false
        if (newName != selectedName && !renameFile(selectedName, newName)) {
            return false
        }
        mUiState.value = mUiState.value.copy(selectedFileName = newName)
        refreshFiles()
        return true
    }

    /**
     * Rename a file of the current directory. Existing files are never
     * replaced and the names of the standard key files can not be used.
     * An error message will be shown if the file can not be renamed.
     * @param oldName The current name of the file.
     * @param newName The new name of the file.
     * @return True if the file was renamed. False otherwise.
     */
    private fun renameFile(oldName: String, newName: String): Boolean {
        val currentDir = mDir ?: return false
        val newFile = File(currentDir.path, newName)
        val error = when {
            !isValidFileName(newName) -> R.string.info_invalid_file_name
            mIsKeysDir && newName in StdKeyFiles.getNames(this) -> R.string.info_std_key_overwrite
            newFile.exists() -> R.string.info_file_already_exists
            !File(currentDir.path, oldName).renameTo(newFile) -> R.string.info_rename_error
            else -> return true
        }
        Toast.makeText(this, error, Toast.LENGTH_LONG).show()
        return false
    }

    /**
     * Check if a file name can be used for a file in the current directory.
     * @param fileName The file name to check.
     * @return True if the file name is valid. False otherwise.
     */
    private fun isValidFileName(fileName: String): Boolean {
        return fileName.isNotEmpty() && !fileName.contains("/") &&
                fileName != "." && fileName != ".."
    }

    /**
     * Restore all missing standard key files. Files that still exist are
     * not touched. If the user has changed a standard key file, ask for a
     * new name for it before restoring the original one.
     * @see StdKeyFiles
     * @see showNextModifiedStdKeyFile
     */
    private fun restoreStdKeyFiles() {
        val states = StdKeyFiles.getNames(this).associateWith { StdKeyFiles.getState(this, it) }
        restoreMissing(states.filterValues { it == StdKeyFiles.State.Missing }.keys)
        mModifiedStdKeyFiles.clear()
        mModifiedStdKeyFiles.addAll(states.filterValues { it == StdKeyFiles.State.Modified }.keys)
        showNextModifiedStdKeyFile()
    }

    /**
     * Restore standard key files, show the result and update the file list.
     * @param names The names of the missing standard key files.
     */
    private fun restoreMissing(names: Collection<String>) {
        val restored = names.filter { StdKeyFiles.restore(this, it) }
        if (restored.size < names.size) {
            Toast.makeText(this, R.string.info_save_error, Toast.LENGTH_LONG).show()
        } else if (restored.isNotEmpty()) {
            Toast.makeText(this, getString(R.string.info_std_keys_restored,
                restored.joinToString(", ")), Toast.LENGTH_LONG).show()
        }
        refreshFiles()
    }

    /**
     * Show the rename dialog for the next standard key file the user has
     * changed or close the dialog if there is none left.
     */
    private fun showNextModifiedStdKeyFile() {
        val next = mModifiedStdKeyFiles.removeFirstOrNull()
        mUiState.value = mUiState.value.copy(
            modifiedStdKeyFile = next?.let { ModifiedStdKeyFile(it, getFreeFileName(it)) }
        )
    }

    /**
     * Rename the standard key file the user has changed and restore the
     * original one.
     * @param newName The new name for the changed file.
     * @see showNextModifiedStdKeyFile
     */
    private fun renameAndRestoreStdKeyFile(newName: String) {
        val stdName = mUiState.value.modifiedStdKeyFile?.name ?: return
        if (renameFile(stdName, newName)) {
            restoreMissing(listOf(stdName))
            showNextModifiedStdKeyFile()
        }
    }

    /**
     * Suggest a name for a changed standard key file that is not in use
     * (e.g. "std-custom.keys" for "std.keys").
     * @param fileName The current file name.
     * @return The suggested file name.
     */
    private fun getFreeFileName(fileName: String): String {
        val name = fileName.substringBeforeLast('.')
        val extension = fileName.substringAfterLast('.')
        return generateSequence(1) { it + 1 }
            .map { if (it == 1) "$name-custom.$extension" else "$name-custom-$it.$extension" }
            .first { !File(mDir, it).exists() }
    }

    /**
     * Open the [ImportExportTool].
     */
    private fun onImportExportFiles() {
        val returnIntent = Intent(this, ImportExportTool::class.java)
        startActivity(returnIntent)
    }
}
