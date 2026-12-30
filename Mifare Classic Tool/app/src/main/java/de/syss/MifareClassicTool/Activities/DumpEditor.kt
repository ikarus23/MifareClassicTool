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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.text.HtmlCompat
import de.syss.MifareClassicTool.Common
import de.syss.MifareClassicTool.MCReader
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.components.SaveConflictAction
import de.syss.MifareClassicTool.ui.components.SaveConflictRequest
import de.syss.MifareClassicTool.ui.dumpeditor.DumpEditorAction
import de.syss.MifareClassicTool.ui.dumpeditor.DumpEditorQuitAction
import de.syss.MifareClassicTool.ui.dumpeditor.DumpEditorScreen
import de.syss.MifareClassicTool.ui.dumpeditor.DumpEditorUiState
import de.syss.MifareClassicTool.ui.dumpeditor.DumpLegendEntry
import de.syss.MifareClassicTool.ui.dumpeditor.DumpSectorState
import de.syss.MifareClassicTool.ui.dumpeditor.SaveDumpDialogState
import de.syss.MifareClassicTool.ui.theme.MctTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.HashSet
import java.util.Locale

/**
 * A simple hex editor for showing and editing tag dumps.
 * @author Gerhard Klostermeier
 */
class DumpEditor : BasicActivity() {

    companion object {
        /**
         * The corresponding Intent will contain a dump separated by new lines.
         */
        const val EXTRA_DUMP: String = "de.syss.MifareClassicTool.Activity.DUMP"

        private val LOG_TAG: String = DumpEditor::class.java.simpleName

    }

    private var mDumpName: String? = null
    private var mKeysName: String? = null
    private var mUID: String? = null

    /**
     * All blocks containing valid data AND their headers.
     */
    private var mLines: Array<String>? = null

    /**
     * True if the user made changes to the dump.
     */
    private var mDumpChanged: Boolean = false

    /**
     * If true, the editor will close after a successful save.
     */
    private var mCloseAfterSuccessfulSave: Boolean = false

    private var mBaseTitle: String = ""

    private val mUiState = mutableStateOf(DumpEditorUiState())

    /** Content to save (used by the save and the save conflict dialog). */
    private var mPendingLines: Array<String>? = null

    /**
     * Initialize editor on a dump file or new dump.
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mBaseTitle = getString(R.string.title_activity_dump_editor)

        val currentIntent = intent
        if (currentIntent != null && currentIntent.hasExtra(EXTRA_DUMP)) {
            val dump = currentIntent.getStringArrayExtra(EXTRA_DUMP)
            if (Common.getUID() != null) {
                mUID = Common.bytes2Hex(Common.getUID())
            }
            if (dump != null) {
                initEditor(dump)
            }
            intent = null
        } else if (currentIntent != null && currentIntent.hasExtra(FileChooser.EXTRA_CHOSEN_FILE)) {
            val filePath = currentIntent.getStringExtra(FileChooser.EXTRA_CHOSEN_FILE)
            val file = if (filePath != null) File(filePath) else null
            if (file != null) {
                mDumpName = file.name
                val lines = Common.readFileLineByLine(file, false, this)
                if (lines != null) {
                    initEditor(lines)
                }
            }
            intent = null
        } else if (savedInstanceState != null) {
            mCloseAfterSuccessfulSave = savedInstanceState.getBoolean("close_after_successful_save")
            mDumpChanged = savedInstanceState.getBoolean("dump_changed")
            mKeysName = savedInstanceState.getString("keys_name")
            mUID = savedInstanceState.getString("uid")
            mDumpName = savedInstanceState.getString("dump_name")
            mLines = savedInstanceState.getStringArray("lines")
            if (mLines != null) {
                initEditor(mLines!!)
            }
        }

        setContent {
            MctTheme {
                DumpEditorScreen(
                    state = mUiState.value,
                    onSectorTextChanged = { index, text -> onSectorTextChanged(index, text) },
                    onAction = { action -> handleAction(action) },
                    onSaveDialogConfirm = { fileName -> onSaveDialogConfirm(fileName) },
                    onSaveDialogCancel = { onSaveDialogCancel() },
                    onSaveConflictAction = { action -> onSaveConflictAction(action) },
                    onQuitAction = { action -> onQuitAction(action) },
                    onInfoDismiss = {
                        mUiState.value = mUiState.value.copy(infoMessage = null)
                    },
                    onBackClick = { onBackClick() }
                )
            }
        }
        refreshTitle()
    }

    /**
     * Save important state data before activity gets destroyed.
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("dump_changed", mDumpChanged)
        outState.putBoolean("close_after_successful_save", mCloseAfterSuccessfulSave)
        outState.putString("keys_name", mKeysName)
        outState.putString("dump_name", mDumpName)
        outState.putString("uid", mUID)
        outState.putStringArray("lines", mLines)
    }

    /**
     * Ask the user to save the dump if there are unsaved changes.
     * Otherwise, close the editor.
     */
    private fun onBackClick() {
        if (mDumpChanged) {
            mUiState.value = mUiState.value.copy(showQuitDialog = true)
        } else {
            finish()
        }
    }

    /**
     * Update the title of the editor with the UID or the file name of the dump.
     */
    private fun refreshTitle() {
        val suffix = when {
            mUID != null -> " (UID: $mUID)"
            mDumpName != null -> " ($mDumpName)"
            else -> ""
        }
        mUiState.value = mUiState.value.copy(title = mBaseTitle + suffix)
    }

    /**
     * Initialize the editor with lines.
     */
    private fun initEditor(lines: Array<String>) {
        val err = Common.isValidDump(lines, true)
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            Toast.makeText(this, R.string.info_editor_init_error, Toast.LENGTH_LONG).show()
            finish()
            return
        }
        val tmpDumpChanged = mDumpChanged
        mUiState.value = mUiState.value.copy(
            sectors = buildSectors(lines),
            legend = buildLegend(),
            accentColor = Color(Common.getThemeAccentColor(this)),
            errorColor = Color(ContextCompat.getColor(this, R.color.red)),
            writeDumpEnabled = !Common.useAsEditorOnly(),
            hasChanges = tmpDumpChanged
        )
        mDumpChanged = tmpDumpChanged
        refreshTitle()
    }

    /**
     * Build the color legend of the editor (UID, Value Blocks, keys, Access Conditions).
     * @return The entries of the legend.
     */
    private fun buildLegend(): List<DumpLegendEntry> {
        val color = { id: Int -> Color(ContextCompat.getColor(this, id)) }
        return listOf(
            DumpLegendEntry(color(R.color.purple), getString(R.string.text_uid_and_manuf)),
            DumpLegendEntry(color(R.color.yellow), getString(R.string.text_valueblock)),
            DumpLegendEntry(color(R.color.light_green), getString(R.string.text_keya)),
            DumpLegendEntry(color(R.color.dark_green), getString(R.string.text_keyb)),
            DumpLegendEntry(color(R.color.orange), getString(R.string.text_ac))
        )
    }

    /**
     * Parse the dump lines into sectors.
     */
    private fun buildSectors(lines: Array<String>): List<DumpSectorState> {
        val sectors = ArrayList<DumpSectorState>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("+")) {
                val sectorNumber = line.split(": ")[1]
                var j = i + 1
                val blocks = ArrayList<String>()
                var errorText: String? = null
                var rawErrorLine: String? = null
                if (j < lines.size && lines[j].startsWith("*")) {
                    errorText = getString(R.string.text_no_key_io_error)
                    rawErrorLine = lines[j]
                    j++
                } else {
                    while (j < lines.size && !lines[j].startsWith("+") &&
                        !lines[j].startsWith("*")
                    ) {
                        blocks.add(lines[j])
                        j++
                    }
                }
                sectors.add(
                    DumpSectorState(
                        number = sectorNumber,
                        blocks = blocks,
                        errorText = errorText,
                        rawErrorLine = rawErrorLine
                    )
                )
                i = j
            } else {
                i++
            }
        }
        return sectors
    }

    /**
     * Update the text of a sector after the user changed it.
     * All characters are converted to upper case.
     * @param index The index of the sector in the editor.
     * @param raw The new text of the sector.
     */
    private fun onSectorTextChanged(index: Int, raw: String) {
        val cleaned = raw.uppercase(Locale.getDefault())
        val sectors = mUiState.value.sectors
        val old = sectors.getOrNull(index) ?: return
        val updated = sectors.toMutableList().apply {
            set(index, old.copy(blocks = cleaned.split("\n")))
        }
        mUiState.value = mUiState.value.copy(sectors = updated, hasChanges = true)
        mDumpChanged = true
    }

    /**
     * Check if all sectors contain valid data.
     *
     * @return 0 if valid; 1 if number of blocks is wrong; 2 if characters are
     * invalid; 3 if data is not 32 characters long.
     */
    private fun checkDumpAndUpdateLines(): Int {
        val checkedLines = ArrayList<String>()
        for (sector in mUiState.value.sectors) {
            if (!sector.editable) {
                // Sectors that could not be read are not part of the dump.
                continue
            }
            val lines = splitBlocks(sector.blocks.joinToString("\n"))
            if (lines.size != 4 && lines.size != 16) {
                return 1
            }
            checkedLines.add("+Sector: " + sector.number)
            for (line in lines) {
                if (!line.matches(Regex("[0-9A-Fa-f-]+"))) {
                    return 2
                }
                if (line.length != 32) {
                    return 3
                }
                checkedLines.add(line.uppercase(Locale.getDefault()))
            }
        }
        mLines = checkedLines.toTypedArray()
        return 0
    }

    /** Same as Java's String.split(): drop trailing empty lines. */
    private fun splitBlocks(text: String): List<String> {
        val parts = text.split("\n")
        var end = parts.size
        while (end > 0 && parts[end - 1].isEmpty()) {
            end--
        }
        return parts.subList(0, end)
    }

    /**
     * Run the action the user selected in the menu of the editor.
     * @param action The selected action.
     */
    private fun handleAction(action: DumpEditorAction) {
        when (action) {
            DumpEditorAction.SAVE -> saveDump()
            DumpEditorAction.SAVE_KEYS -> saveKeys()
            DumpEditorAction.ASCII -> showAscii()
            DumpEditorAction.ACCESS_CONDITIONS -> showAC()
            DumpEditorAction.VALUE_BLOCKS_AS_INT -> decodeValueBlocks()
            DumpEditorAction.DECODE_MANUF_DATE -> decodeDateOfManuf()
            DumpEditorAction.DIFF -> diffDump()
            DumpEditorAction.WRITE -> writeDump()
            DumpEditorAction.VALUE_BLOCK_TOOL -> openValueBlockTool()
            DumpEditorAction.ACCESS_CONDITION_TOOL -> openAccessConditionTool()
            DumpEditorAction.BCC_TOOL -> openBccTool()
            DumpEditorAction.SHARE -> shareDump()
            DumpEditorAction.COPY_ALL_SECTORS -> copyAllSectorsToClipboard()
            DumpEditorAction.EXPORT -> exportDump()
        }
    }

    /**
     * Check if valid dump, generate filename suggestion and save.
     */
    private fun saveDump() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        if (mDumpName == null) {
            val calendar = GregorianCalendar()
            val fmt = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())
            fmt.calendar = calendar
            val dateFormatted = fmt.format(calendar.time)
            mDumpName = "UID_${mUID}_$dateFormatted.mct"
        }
        saveFile(mLines!!, mDumpName!!, true, R.string.dialog_save_dump_title,
            R.string.dialog_save_dump)
    }

    /**
     * Helper function to save file with dialog.
     */
    private fun saveFile(
        data: Array<String>,
        fileName: String,
        isDump: Boolean,
        titleId: Int,
        messageId: Int
    ) {
        mPendingLines = data
        mUiState.value = mUiState.value.copy(
            saveDialog = SaveDumpDialogState(
                titleRes = titleId,
                messageRes = messageId,
                fileName = fileName,
                isDump = isDump
            )
        )
    }

    /**
     * Save the pending dump or keys with the file name the user entered.
     * If the file already exists, the user can choose to overwrite it
     * or to append to it ([de.syss.MifareClassicTool.ui.components.MctSaveConflictDialog]).
     * @param fileName The file name the user entered.
     */
    private fun onSaveDialogConfirm(fileName: String) {
        val dialog = mUiState.value.saveDialog ?: return
        mUiState.value = mUiState.value.copy(saveDialog = null)
        if (fileName.isEmpty() || fileName.contains("/")) {
            Toast.makeText(this, R.string.info_invalid_file_name, Toast.LENGTH_LONG).show()
            return
        }
        val data = mPendingLines ?: return
        val targetDir = if (dialog.isDump) Common.DUMPS_DIR else Common.KEYS_DIR
        val path = Common.getFile(targetDir)
        val file = File(path.path, fileName)
        if (dialog.isDump) {
            mDumpName = file.name
        } else {
            mKeysName = file.name
        }
        if (file.exists()) {
            mUiState.value = mUiState.value.copy(
                saveConflict = SaveConflictRequest(
                    file = file,
                    lines = data,
                    isDump = dialog.isDump,
                    messageRes = if (dialog.isDump) {
                        R.string.dialog_save_conflict_dump
                    } else {
                        R.string.dialog_save_conflict_keyfile
                    }
                )
            )
        } else {
            persistSave(file, data, dialog.isDump, false)
        }
    }

    /**
     * Close the save dialog without saving.
     */
    private fun onSaveDialogCancel() {
        mUiState.value = mUiState.value.copy(saveDialog = null)
        mCloseAfterSuccessfulSave = false
    }

    /**
     * Handle the choice of the user if the file to save already exists.
     * @param action Replace the file, append to it or cancel.
     */
    private fun onSaveConflictAction(action: SaveConflictAction) {
        val request = mUiState.value.saveConflict ?: return
        mUiState.value = mUiState.value.copy(saveConflict = null)
        when (action) {
            SaveConflictAction.REPLACE -> persistSave(
                request.file, request.lines, request.isDump, false
            )
            SaveConflictAction.APPEND -> persistSave(
                request.file, request.lines, request.isDump, true
            )
            SaveConflictAction.CANCEL -> onSaveFailure()
        }
    }

    /**
     * Write the data to a file and inform the user about the result.
     * @param file The file to save to.
     * @param data The lines to save.
     * @param isDump True if the data is a dump, False if it is a key file.
     * @param append True to append the data to the file, False to replace it.
     * @see Common.saveFile
     * @see Common.saveFileAppend
     */
    private fun persistSave(
        file: File,
        data: Array<String>,
        isDump: Boolean,
        append: Boolean
    ) {
        val success = if (append) {
            Common.saveFileAppend(file, data, isDump)
        } else {
            Common.saveFile(file, data, false)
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
     * Set the state of [mDumpChanged] to false and close the
     * editor if [mCloseAfterSuccessfulSave] is true (due to exiting
     * with unsaved changes) after a successful save process.
     */
    private fun onSaveSuccessful() {
        if (mCloseAfterSuccessfulSave) {
            finish()
        }
        mDumpChanged = false
        mUiState.value = mUiState.value.copy(hasChanges = false)
    }

    /**
     * Reset the state of [mCloseAfterSuccessfulSave] to false if
     * there was an error (or if the user hit cancel) during the save process.
     */
    private fun onSaveFailure() {
        mCloseAfterSuccessfulSave = false
    }

    /**
     * Handle the choice of the user when leaving the editor with unsaved changes.
     * @param action Save, don't save or cancel.
     */
    private fun onQuitAction(action: DumpEditorQuitAction) {
        mUiState.value = mUiState.value.copy(showQuitDialog = false)
        when (action) {
            DumpEditorQuitAction.SAVE -> {
                mCloseAfterSuccessfulSave = true
                saveDump()
            }
            DumpEditorQuitAction.CANCEL -> Unit
            DumpEditorQuitAction.DONT_SAVE -> finish()
        }
    }

    /**
     * Display hex data as US-ASCII.
     */
    private fun showAscii() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        val currentLines = mLines ?: return
        val tmpDump = ArrayList<String>()
        for (i in 0 until currentLines.size - 1) {
            if (i + 1 != currentLines.size && !currentLines[i + 1].startsWith("+")) {
                tmpDump.add(currentLines[i])
            }
        }
        val dump = tmpDump.toTypedArray()
        val intent = Intent(this, HexToAscii::class.java)
        intent.putExtra(EXTRA_DUMP, dump)
        startActivity(intent)
    }

    /**
     * Display Access Conditions.
     */
    private fun showAC() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        val currentLines = mLines ?: return
        val tmpACs = ArrayList<String>()
        var lastSectorHeader = 0
        for (i in currentLines.indices) {
            if (currentLines[i].startsWith("+")) {
                tmpACs.add(currentLines[i])
                lastSectorHeader = i
            } else if (i + 1 == currentLines.size || currentLines[i + 1].startsWith("+")) {
                if (i - lastSectorHeader > 4) {
                    tmpACs.add("*" + currentLines[i].substring(12, 20))
                } else {
                    tmpACs.add(currentLines[i].substring(12, 20))
                }
            }
        }
        val ac = tmpACs.toTypedArray()
        val intent = Intent(this, AccessConditionDecoder::class.java)
        intent.putExtra(AccessConditionDecoder.EXTRA_AC, ac)
        startActivity(intent)
    }

    /**
     * Display value blocks as integers.
     */
    private fun decodeValueBlocks() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        val currentLines = mLines ?: return
        val tmpVBs = ArrayList<String>()
        var header = ""
        var blockCounter = 0
        for (line in currentLines) {
            if (line.startsWith("+")) {
                header = line
                blockCounter = 0
            } else {
                if (Common.isValueBlock(line)) {
                    tmpVBs.add("$header, Block: $blockCounter")
                    tmpVBs.add(line)
                }
                blockCounter++
            }
        }
        if (tmpVBs.isNotEmpty()) {
            val vb = tmpVBs.toTypedArray()
            val intent = Intent(this, ValueBlocksToInt::class.java)
            intent.putExtra(ValueBlocksToInt.EXTRA_VB, vb)
            startActivity(intent)
        } else {
            Toast.makeText(this, R.string.info_no_vb_in_dump, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Decode date of manufacture from block 0.
     */
    private fun decodeDateOfManuf() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        val currentLines = mLines ?: return
        if (currentLines[0] == "+Sector: 0" && !currentLines[1].contains("-")) {
            val sdf = SimpleDateFormat("yy", Locale.getDefault())
            var styledText: CharSequence
            try {
                val year = currentLines[1].substring(30, 32).toInt()
                val week = currentLines[1].substring(28, 30).toInt()
                val now = sdf.format(Date()).toInt()
                if (year in 0..now && week in 1..53) {
                    val calendar = Calendar.getInstance()
                    calendar.clear()
                    calendar.set(Calendar.WEEK_OF_YEAR, week)
                    calendar.set(Calendar.YEAR, year + 2000)
                    sdf.applyPattern("dd.MM.yyyy")
                    val startDate = sdf.format(calendar.time)
                    calendar.add(Calendar.DATE, 6)
                    val endDate = sdf.format(calendar.time)
                    styledText = HtmlCompat.fromHtml(
                        getString(R.string.dialog_date_of_manuf, startDate, endDate),
                        HtmlCompat.FROM_HTML_MODE_LEGACY
                    )
                } else {
                    throw NumberFormatException()
                }
            } catch (ex: NumberFormatException) {
                styledText = getText(R.string.dialog_date_of_manuf_error)
            }
            mUiState.value = mUiState.value.copy(infoMessage = styledText)
        } else {
            Toast.makeText(this, R.string.info_block0_missing, Toast.LENGTH_LONG).show()
        }
    }

    /**
     * Open the Value Block decoder/encoder ([ValueBlockTool]).
     * @see ValueBlockTool
     */
    private fun openValueBlockTool() {
        val intent = Intent(this, ValueBlockTool::class.java)
        startActivity(intent)
    }

    /**
     * Open the Access Condition decoder/encoder ([AccessConditionTool]).
     * @see AccessConditionTool
     */
    private fun openAccessConditionTool() {
        val intent = Intent(this, AccessConditionTool::class.java)
        startActivity(intent)
    }

    /**
     * Open the BCC calculator ([BccTool]).
     * @see BccTool
     */
    private fun openBccTool() {
        val intent = Intent(this, BccTool::class.java)
        startActivity(intent)
    }

    /**
     * Write the currently displayed dump.
     * @see WriteTag
     */
    private fun writeDump() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        val intent = Intent(this, WriteTag::class.java)
        intent.putExtra(WriteTag.EXTRA_DUMP, mLines)
        startActivity(intent)
    }

    /**
     * Compare the currently displayed dump with another dump using
     * the [DiffTool].
     * @see DiffTool
     */
    private fun diffDump() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        val intent = Intent(this, DiffTool::class.java)
        intent.putExtra(DiffTool.EXTRA_DUMP, mLines)
        startActivity(intent)
    }

    /**
     * Share a dump file as "file://" stream resource (e.g. as e-mail attachment).
     * A dialog will be displayed in which the user can choose between apps
     * that are willing to handle the dump. For sharing, the dump will be
     * saved as temporary file.
     * @see saveDumpToTemp
     */
    private fun shareDump() {
        val file = saveDumpToTemp()
        if (file == null || !file.exists() || file.isDirectory) {
            return
        }
        Common.shareTextFile(this, file)
    }

    /**
     * Export the dump using the [ImportExportTool]. For exporting, the dump
     * will be saved as temporary file.
     * @see saveDumpToTemp
     */
    private fun exportDump() {
        val file = saveDumpToTemp()
        if (file == null || !file.exists() || file.isDirectory) {
            return
        }
        val intent = Intent(this, ImportExportTool::class.java)
        intent.putExtra(ImportExportTool.EXTRA_FILE_PATH, file.absolutePath)
        intent.putExtra(ImportExportTool.EXTRA_IS_DUMP_FILE, true)
        startActivity(intent)
    }

    /**
     * Copy all sectors as a string to the clipboard, maintaining newlines
     * between all blocks.
     */
    private fun copyAllSectorsToClipboard() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        val currentLines = mLines ?: return
        val dumpString = StringBuilder()
        for (line in currentLines) {
            if (line.startsWith("+")) {
                continue
            }
            if (dumpString.isNotEmpty()) {
                dumpString.append(System.lineSeparator())
            }
            dumpString.append(line)
        }
        Common.copyToClipboard(dumpString.toString(), this, true)
    }

    /**
     * The dump will be checked and stored in the [Common.TMP_DIR] directory.
     * @return The temporary dump file.
     * @see Common.TMP_DIR
     */
    private fun saveDumpToTemp(): File? {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return null
        }
        val currentDumpName = mDumpName
        val fileName = if (currentDumpName == null) {
            val calendar = GregorianCalendar()
            val fmt = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.getDefault())
            fmt.calendar = calendar
            fmt.format(calendar.time)
        } else {
            currentDumpName
        }
        val file = Common.getFile(Common.TMP_DIR + "/" + fileName)
        if (!Common.saveFile(file, mLines, false)) {
            Toast.makeText(this, R.string.info_save_error, Toast.LENGTH_LONG).show()
            return null
        }
        return file
    }

    /**
     * Check if it is a valid dump ([checkDumpAndUpdateLines]),
     * extract all keys from the current dump, create a file name suggestion
     * and call [saveFile].
     * @see checkDumpAndUpdateLines
     * @see saveFile
     */
    private fun saveKeys() {
        val err = checkDumpAndUpdateLines()
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }
        val currentLines = mLines ?: return
        val tmpKeys = HashSet<String>()
        for (i in currentLines.indices) {
            val line = currentLines[i]
            // Skip sector headers and "*" lines (sectors that could not be
            // read). They are no sector trailers.
            if (line.startsWith("+") || line.startsWith("*") || line.length < 32) {
                continue
            }
            if (i + 1 == currentLines.size || currentLines[i + 1].startsWith("+")) {
                val keyA = line.substring(0, 12).uppercase(Locale.ROOT)
                val keyB = line.substring(20).uppercase(Locale.ROOT)
                if (keyA != MCReader.NO_KEY) {
                    tmpKeys.add(keyA)
                }
                if (keyB != MCReader.NO_KEY) {
                    tmpKeys.add(keyB)
                }
            }
        }
        val keys = tmpKeys.toTypedArray()
        if (mKeysName == null) {
            mKeysName = if (mDumpName == null) {
                "UID_" + mUID
            } else {
                mDumpName
            }
        }
        mKeysName += ".keys"
        saveFile(keys, mKeysName!!, false, R.string.dialog_save_keys_title,
            R.string.dialog_save_keys)
    }
}
