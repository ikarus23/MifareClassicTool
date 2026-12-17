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
 * along with this program. If not, see <http://www.gnu.org/licenses/>.
 */

package de.syss.MifareClassicTool.Activities

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.nfc.tech.MifareClassic
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.SparseArray
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.compose.runtime.mutableStateOf
import androidx.core.os.BundleCompat
import de.syss.MifareClassicTool.Common
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.theme.MctTheme
import de.syss.MifareClassicTool.ui.writetag.WriteDialog
import de.syss.MifareClassicTool.ui.writetag.WriteField
import de.syss.MifareClassicTool.ui.writetag.WriteIssue
import de.syss.MifareClassicTool.ui.writetag.WriteMode
import de.syss.MifareClassicTool.ui.writetag.WriteProgress
import de.syss.MifareClassicTool.ui.writetag.WriteTagScreen
import de.syss.MifareClassicTool.ui.writetag.WriteTagUiState
import java.io.File
import java.nio.ByteBuffer
import java.util.ArrayList
import java.util.Arrays
import java.util.Collections
import java.util.HashMap
import java.util.HashSet

/**
 * Write data to tag. The user can choose to write a single block of data,
 * a dump, or factory format a tag.
 *
 * The UI is written in Jetpack Compose (Material 3). The write
 * logic (key map creation, safety checks, MCReader calls) is unchanged.
 * @author Gerhard Klostermeier
 */
class WriteTag : BasicActivity() {

    private val mActivityResults = registerActivityResults(
        FC_WRITE_DUMP,
        CKM_WRITE_DUMP,
        CKM_WRITE_BLOCK,
        CKM_FACTORY_FORMAT,
        CKM_WRITE_NEW_VALUE,
        CKM_VALUE_TRANSFER_RESTORE
    ) { requestCode, resultCode, data -> onResult(requestCode, resultCode, data) }

    companion object {
        const val EXTRA_DUMP: String = "de.syss.MifareClassicTool.Activity.DUMP"

        private const val FC_WRITE_DUMP: Int = 1
        private const val CKM_WRITE_DUMP: Int = 2
        private const val CKM_WRITE_BLOCK: Int = 3
        private const val CKM_FACTORY_FORMAT: Int = 4
        private const val CKM_WRITE_NEW_VALUE: Int = 5
        private const val CKM_VALUE_TRANSFER_RESTORE: Int = 6

        private const val SIS_MODE = "mode"
        private const val SIS_BLOCK_SECTOR = "block_sector"
        private const val SIS_BLOCK_NUMBER = "block_number"
        private const val SIS_BLOCK_DATA = "block_data"
        private const val SIS_VB_SECTOR = "vb_sector"
        private const val SIS_VB_BLOCK = "vb_block"
        private const val SIS_VB_VALUE = "vb_value"
        private const val SIS_VB_INCREASE = "vb_increase"
        private const val SIS_STATIC_AC_ENABLED = "static_ac_enabled"
        private const val SIS_STATIC_AC = "static_ac"
        private const val SIS_DUMP_OPTIONS_VISIBLE = "dump_options_visible"
        private const val SIS_VTR_STAGING_SECTOR = "vtr_staging_sector"
        private const val SIS_VTR_STAGING_BLOCK = "vtr_staging_block"
        private const val SIS_VTR_DEST_SECTOR = "vtr_dest_sector"
        private const val SIS_VTR_DEST_BLOCK = "vtr_dest_block"
        private const val SIS_VTR_VALUE = "vtr_value"
        private const val SIS_VTR_ADDRESS = "vtr_address"
    }

    private val mUiState = mutableStateOf(WriteTagUiState())

    private var mDumpWithPos: HashMap<Int, HashMap<Int, ByteArray>>? = null
    private var mKeysFromDump: HashSet<String>? = null
    private var mWriteDumpFromEditor: Boolean = false
    private var mDumpFromEditor: Array<String>? = null

    /** Action to run when the currently shown confirm dialog is accepted. */
    private var mPendingConfirm: (() -> Unit)? = null

    /** Pending data of a "write issues" confirmation. */
    private var mPendingWriteSafe: HashMap<Int, HashMap<Int, Int>>? = null
    private var mPendingKeyMap: SparseArray<Array<ByteArray?>>? = null

    /** Pending state of the sector chooser dialog. */
    private var mChooserDump: Array<String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        mUiState.value = WriteTagUiState(staticAc = getString(R.string.text_static_ac_default))

        if (savedInstanceState != null) {
            restoreUiState(savedInstanceState)
            val s = BundleCompat.getSerializable(
                savedInstanceState, "dump_with_pos", HashMap::class.java)
            if (s is HashMap<*, *>) {
                @Suppress("UNCHECKED_CAST")
                mDumpWithPos = s as HashMap<Int, HashMap<Int, ByteArray>>
            }
        }

        val i = intent
        if (i != null && i.hasExtra(EXTRA_DUMP)) {
            mDumpFromEditor = i.getStringArrayExtra(EXTRA_DUMP)
            mWriteDumpFromEditor = true
            mUiState.value = mUiState.value.copy(
                mode = WriteMode.WRITE_DUMP,
                blockModeAvailable = false,
                factoryFormatAvailable = false,
                dumpButtonFromEditor = true
            )
        }

        setContent {
            MctTheme {
                WriteTagScreen(
                    state = mUiState.value,
                    onBackClick = { finish() },
                    onModeChange = { mUiState.value = mUiState.value.copy(mode = it) },
                    onFieldChange = ::onFieldChange,
                    onWriteBlockClick = { onWriteBlockClick() },
                    onWriteDumpClick = { onWriteDumpClick() },
                    onDumpOptionsToggle = {
                        mUiState.value = mUiState.value.copy(dumpOptionsVisible = it)
                    },
                    onStaticAcEnabledChange = {
                        mUiState.value = mUiState.value.copy(staticAcEnabled = it)
                    },
                    onWriteManufChange = {
                        mUiState.value = mUiState.value.copy(writeManufBlock = it)
                    },
                    onStaticAcInfoClick = { showStaticAcInfo() },
                    onWriteManufInfoClick = { showWriteManufInfo(false) },
                    onCloneUidClick = { onCloneUidClick() },
                    onFactoryFormatClick = { onFactoryFormatClick() },
                    onWriteValueClick = { onWriteValueClick() },
                    onIncreaseChange = {
                        mUiState.value = mUiState.value.copy(vbIncrease = it)
                    },
                    onTransferRestoreClick = { onValueBlockTransferRestoreClick() },
                    onDialogDismiss = { onDialogDismiss() },
                    onDialogConfirm = { onDialogConfirm() },
                    onSectorToggle = { sector, checked -> onSectorToggle(sector, checked) },
                    onSectorSelectAll = { checked -> onSectorSelectAll(checked) }
                )
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val s = mUiState.value
        outState.putBoolean("write_manuf_block", s.writeManufBlock)
        outState.putSerializable("dump_with_pos", mDumpWithPos)
        outState.putString(SIS_MODE, s.mode.name)
        outState.putString(SIS_BLOCK_SECTOR, s.blockSector)
        outState.putString(SIS_BLOCK_NUMBER, s.blockNumber)
        outState.putString(SIS_BLOCK_DATA, s.blockData)
        outState.putString(SIS_VB_SECTOR, s.vbSector)
        outState.putString(SIS_VB_BLOCK, s.vbBlock)
        outState.putString(SIS_VB_VALUE, s.vbValue)
        outState.putBoolean(SIS_VB_INCREASE, s.vbIncrease)
        outState.putBoolean(SIS_STATIC_AC_ENABLED, s.staticAcEnabled)
        outState.putString(SIS_STATIC_AC, s.staticAc)
        outState.putBoolean(SIS_DUMP_OPTIONS_VISIBLE, s.dumpOptionsVisible)
        outState.putString(SIS_VTR_STAGING_SECTOR, s.vtrStagingSector)
        outState.putString(SIS_VTR_STAGING_BLOCK, s.vtrStagingBlock)
        outState.putString(SIS_VTR_DEST_SECTOR, s.vtrDestSector)
        outState.putString(SIS_VTR_DEST_BLOCK, s.vtrDestBlock)
        outState.putString(SIS_VTR_VALUE, s.vtrValue)
        outState.putString(SIS_VTR_ADDRESS, s.vtrAddress)
    }

    private fun restoreUiState(inState: Bundle) {
        val modeName = inState.getString(SIS_MODE)
        val restoredMode = WriteMode.entries.firstOrNull { it.name == modeName }
        mUiState.value = mUiState.value.copy(
            mode = restoredMode ?: WriteMode.WRITE_BLOCK,
            blockSector = inState.getString(SIS_BLOCK_SECTOR) ?: "",
            blockNumber = inState.getString(SIS_BLOCK_NUMBER) ?: "",
            blockData = inState.getString(SIS_BLOCK_DATA) ?: "",
            vbSector = inState.getString(SIS_VB_SECTOR) ?: "",
            vbBlock = inState.getString(SIS_VB_BLOCK) ?: "",
            vbValue = inState.getString(SIS_VB_VALUE) ?: "",
            vbIncrease = inState.getBoolean(SIS_VB_INCREASE, true),
            staticAcEnabled = inState.getBoolean(SIS_STATIC_AC_ENABLED, false),
            staticAc = inState.getString(SIS_STATIC_AC)
                ?: getString(R.string.text_static_ac_default),
            dumpOptionsVisible = inState.getBoolean(SIS_DUMP_OPTIONS_VISIBLE, false),
            writeManufBlock = inState.getBoolean("write_manuf_block", false),
            vtrStagingSector = inState.getString(SIS_VTR_STAGING_SECTOR) ?: "",
            vtrStagingBlock = inState.getString(SIS_VTR_STAGING_BLOCK) ?: "",
            vtrDestSector = inState.getString(SIS_VTR_DEST_SECTOR) ?: "",
            vtrDestBlock = inState.getString(SIS_VTR_DEST_BLOCK) ?: "",
            vtrValue = inState.getString(SIS_VTR_VALUE) ?: "",
            vtrAddress = inState.getString(SIS_VTR_ADDRESS) ?: ""
        )
    }

    private fun onFieldChange(field: WriteField, value: String) {
        val s = mUiState.value
        mUiState.value = when (field) {
            WriteField.BLOCK_SECTOR -> s.copy(blockSector = value)
            WriteField.BLOCK_NUMBER -> s.copy(blockNumber = value)
            WriteField.BLOCK_DATA -> s.copy(blockData = value)
            WriteField.VB_SECTOR -> s.copy(vbSector = value)
            WriteField.VB_BLOCK -> s.copy(vbBlock = value)
            WriteField.VB_VALUE -> s.copy(vbValue = value)
            WriteField.STATIC_AC -> s.copy(staticAc = value)
            WriteField.VTR_STAGING_SECTOR -> s.copy(vtrStagingSector = value)
            WriteField.VTR_STAGING_BLOCK -> s.copy(vtrStagingBlock = value)
            WriteField.VTR_DEST_SECTOR -> s.copy(vtrDestSector = value)
            WriteField.VTR_DEST_BLOCK -> s.copy(vtrDestBlock = value)
            WriteField.VTR_VALUE -> s.copy(vtrValue = value)
            WriteField.VTR_ADDRESS -> s.copy(vtrAddress = value)
        }
    }

    // ---------------------------------------------------------------------
    // Dialogs (state driven, rendered by WriteTagScreen)
    // ---------------------------------------------------------------------

    private fun showConfirm(
        title: String,
        message: CharSequence,
        confirmText: String,
        cancellable: Boolean,
        onConfirm: () -> Unit
    ) {
        mPendingConfirm = onConfirm
        mUiState.value = mUiState.value.copy(
            dialog = WriteDialog.Confirm(title, message, confirmText, cancellable)
        )
    }

    private fun showInfo(title: String, message: CharSequence) {
        mPendingConfirm = null
        mUiState.value = mUiState.value.copy(dialog = WriteDialog.Info(title, message))
    }

    private fun onDialogConfirm() {
        val dialog = mUiState.value.dialog
        mUiState.value = mUiState.value.copy(dialog = null)
        when (dialog) {
            is WriteDialog.SectorChooser -> applySectorChooser(dialog.selected)
            is WriteDialog.WriteIssues -> {
                val safe = mPendingWriteSafe
                val keyMap = mPendingKeyMap
                mPendingWriteSafe = null
                mPendingKeyMap = null
                if (safe != null && keyMap != null) {
                    writeDump(safe, keyMap)
                }
            }
            else -> {
                val action = mPendingConfirm
                mPendingConfirm = null
                action?.invoke()
            }
        }
    }

    private fun onDialogDismiss() {
        mPendingConfirm = null
        mPendingWriteSafe = null
        mPendingKeyMap = null
        mChooserDump = null
        mUiState.value = mUiState.value.copy(dialog = null)
    }

    // ---------------------------------------------------------------------
    // Activity results (unchanged flow, only entry points renamed)
    // ---------------------------------------------------------------------

    private fun onResult(requestCode: Int, resultCode: Int, data: Intent?) {
        var ckmError = -1

        when (requestCode) {
            FC_WRITE_DUMP -> {
                if (resultCode == Activity.RESULT_OK && data != null) {
                    val filePath = data.getStringExtra(FileChooser.EXTRA_CHOSEN_FILE)
                    if (filePath != null) {
                        readDumpFromFile(filePath)
                    }
                }
            }
            CKM_WRITE_DUMP -> {
                if (resultCode != Activity.RESULT_OK) {
                    ckmError = resultCode
                } else {
                    checkDumpAgainstTag()
                }
            }
            CKM_FACTORY_FORMAT -> {
                if (resultCode != Activity.RESULT_OK) {
                    ckmError = resultCode
                } else {
                    createFactoryFormattedDump()
                }
            }
            CKM_WRITE_BLOCK -> {
                if (resultCode != Activity.RESULT_OK) {
                    ckmError = resultCode
                } else {
                    writeBlock()
                }
            }
            CKM_WRITE_NEW_VALUE -> {
                if (resultCode != Activity.RESULT_OK) {
                    ckmError = resultCode
                } else {
                    writeValueBlock()
                }
            }
            CKM_VALUE_TRANSFER_RESTORE -> {
                if (resultCode != Activity.RESULT_OK) {
                    ckmError = resultCode
                } else {
                    runValueTransferRestore()
                }
            }
        }

        if (ckmError == 4) {
            Toast.makeText(this, R.string.info_strange_error, Toast.LENGTH_LONG).show()
        }
    }

    // ---------------------------------------------------------------------
    // Write block
    // ---------------------------------------------------------------------

    private fun onWriteBlockClick() {
        val s = mUiState.value
        if (!checkSectorAndBlock(s.blockSector, s.blockNumber)) {
            return
        }
        val data = s.blockData
        if (!Common.isHexAnd16Byte(data, this)) {
            return
        }

        val sector = s.blockSector.toInt()
        val block = s.blockNumber.toInt()

        if (!isSectorInRange(this, true)) {
            return
        }

        if (block == 3 || block == 15) {
            val acCheck = checkAccessConditions(data, true)
            if (acCheck == 1) {
                return
            }
            showConfirm(
                title = getString(R.string.dialog_sector_trailer_warning_title),
                message = getText(R.string.dialog_sector_trailer_warning),
                confirmText = getString(R.string.action_i_know_what_i_am_doing),
                cancellable = true
            ) {
                createKeyMapForBlock(sector, false)
            }
        } else if (sector == 0 && block == 0) {
            val block0Check = checkBlock0(data, true)
            if (block0Check == 1 || block0Check == 2) {
                return
            }
            showWriteManufInfo(true)
        } else {
            createKeyMapForBlock(sector, false)
        }
    }

    private fun checkSectorAndBlock(sectorText: String, blockText: String): Boolean {
        if (sectorText.isEmpty() || blockText.isEmpty() ||
            !sectorText.all { it.isDigit() } || !blockText.all { it.isDigit() }
        ) {
            Toast.makeText(this, R.string.info_data_location_not_set, Toast.LENGTH_LONG).show()
            return false
        }
        val sectorNr = sectorText.toInt()
        val blockNr = blockText.toInt()
        if (sectorNr > KeyMapCreator.MAX_SECTOR_COUNT - 1 || sectorNr < 0) {
            Toast.makeText(this, R.string.info_sector_out_of_range, Toast.LENGTH_LONG).show()
            return false
        }
        if (blockNr > KeyMapCreator.MAX_BLOCK_COUNT_PER_SECTOR - 1 || blockNr < 0) {
            Toast.makeText(this, R.string.info_block_out_of_range, Toast.LENGTH_LONG).show()
            return false
        }
        return true
    }

    private fun showWriteManufInfo(createKeyMap: Boolean) {
        if (createKeyMap) {
            showConfirm(
                title = getString(R.string.dialog_block0_writing_title),
                message = getText(R.string.dialog_block0_writing),
                confirmText = getString(R.string.action_i_know_what_i_am_doing),
                cancellable = true
            ) {
                createKeyMapForBlock(0, false)
            }
        } else {
            showConfirm(
                title = getString(R.string.dialog_block0_writing_title),
                message = getText(R.string.dialog_block0_writing),
                confirmText = getString(R.string.action_ok),
                cancellable = false
            ) { }
        }
    }

    private fun checkBlock0(block0: String, showToasts: Boolean): Int {
        val reader = Common.checkForTagAndCreateReader(this) ?: return 1
        reader.close()
        val currentUid = Common.getUID()
        val uidLen = currentUid?.size ?: 0

        if (uidLen == 4) {
            val bccBytes = Common.hex2Bytes(block0.substring(8, 10))
            val uidBytes = Common.hex2Bytes(block0.substring(0, 8))
            if (bccBytes == null || uidBytes == null || !Common.isValidBcc(uidBytes, bccBytes[0])) {
                if (showToasts) {
                    Toast.makeText(this, R.string.info_bcc_not_valid, Toast.LENGTH_LONG).show()
                }
                return 2
            }
        }

        val isValidBlock0 = Common.isValidBlock0(block0, uidLen, reader.size, true)
        if (!isValidBlock0) {
            if (showToasts) {
                Toast.makeText(this, R.string.text_block0_warning, Toast.LENGTH_LONG).show()
            }
            return 3
        }

        return 0
    }

    private fun checkAccessConditions(sectorTrailer: String, showToasts: Boolean): Int {
        val acBytes = Common.hex2Bytes(sectorTrailer.substring(12, 18))
        val acMatrix = Common.acBytesToACMatrix(acBytes)
        if (acMatrix == null) {
            if (showToasts) {
                Toast.makeText(this, R.string.info_ac_format_error, Toast.LENGTH_LONG).show()
            }
            return 1
        }
        val keyBReadable = Common.isKeyBReadable(acMatrix[0][3], acMatrix[1][3], acMatrix[2][3])
        val writeAC = Common.getOperationRequirements(
            acMatrix[0][3], acMatrix[1][3], acMatrix[2][3],
            Common.Operation.WriteAC, true, keyBReadable
        )
        if (writeAC == 0) {
            if (showToasts) {
                Toast.makeText(this, R.string.info_irreversible_acs, Toast.LENGTH_LONG).show()
            }
            return 2
        }
        return 0
    }

    private fun showStaticAcInfo() {
        showInfo(
            getString(R.string.dialog_static_ac_title),
            getText(R.string.dialog_static_ac)
        )
    }

    private fun createKeyMapForBlock(sector: Int, isValueBlock: Boolean) {
        val intent = Intent(this, KeyMapCreator::class.java)
        intent.putExtra(KeyMapCreator.EXTRA_KEYS_DIR, Common.getFile(Common.KEYS_DIR).absolutePath)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER, false)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_FROM, sector)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_TO, sector)
        if (isValueBlock) {
            intent.putExtra(
                KeyMapCreator.EXTRA_BUTTON_TEXT,
                getString(R.string.action_create_key_map_and_write_value_block)
            )
            mActivityResults.launch(intent, CKM_WRITE_NEW_VALUE)
        } else {
            intent.putExtra(
                KeyMapCreator.EXTRA_BUTTON_TEXT,
                getString(R.string.action_create_key_map_and_write_block)
            )
            mActivityResults.launch(intent, CKM_WRITE_BLOCK)
        }
    }

    private fun createKeyMapForRange(
        fromSector: Int, toSector: Int, requestCode: Int,
        buttonText: String
    ) {
        val intent = Intent(this, KeyMapCreator::class.java)
        intent.putExtra(KeyMapCreator.EXTRA_KEYS_DIR, Common.getFile(Common.KEYS_DIR).absolutePath)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER, false)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_FROM, Math.min(fromSector, toSector))
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_TO, Math.max(fromSector, toSector))
        intent.putExtra(KeyMapCreator.EXTRA_BUTTON_TEXT, buttonText)
        mActivityResults.launch(intent, requestCode)
    }

    private fun writeBlock() {
        val s = mUiState.value
        val sector = s.blockSector.toIntOrNull() ?: return
        val block = s.blockNumber.toIntOrNull() ?: return
        val blockData = Common.hex2Bytes(s.blockData) ?: return
        val keys = Common.getKeyMap()?.get(sector) ?: return
        val reader = Common.checkForTagAndCreateReader(this) ?: return

        // Run the NFC communication in a background thread, so the UI
        // does not freeze (same as when writing a dump).
        mUiState.value = mUiState.value.copy(
            progress = WriteProgress(
                title = getString(R.string.dialog_wait_write_tag_title),
                message = getString(R.string.dialog_wait_write_tag),
                current = 0,
                total = 2
            )
        )

        val activity: Activity = this
        val handler = Handler(Looper.getMainLooper())
        Thread {
            var resultKeyA = -1
            var resultKeyB = -1
            try {
                if (keys[1] != null) {
                    resultKeyB = reader.writeBlock(sector, block, blockData, keys[1]!!, true)
                }
                if (keys[0] != null) {
                    resultKeyA = reader.writeBlock(sector, block, blockData, keys[0]!!, false)
                }
            } catch (ignored: Exception) {
                resultKeyA = -1
                resultKeyB = -1
            } finally {
                reader.close()
            }

            val result = when {
                resultKeyA == 0 || resultKeyB == 0 -> 0
                resultKeyA == 2 || resultKeyB == 2 -> 2
                else -> -1
            }
            handler.post {
                mUiState.value = mUiState.value.copy(progress = null)
                when (result) {
                    2 -> Toast.makeText(activity, R.string.info_block_not_in_sector, Toast.LENGTH_LONG).show()
                    -1 -> Toast.makeText(activity, R.string.info_error_writing_block, Toast.LENGTH_LONG).show()
                    else -> {
                        Toast.makeText(activity, R.string.info_write_successful, Toast.LENGTH_LONG).show()
                        activity.finish()
                    }
                }
            }
        }.start()
    }

    // ---------------------------------------------------------------------
    // Write dump
    // ---------------------------------------------------------------------

    private fun onWriteDumpClick() {
        val s = mUiState.value
        if (s.staticAcEnabled) {
            val ac = s.staticAc
            if (!ac.matches(Regex("[0-9A-Fa-f]+"))) {
                Toast.makeText(this, R.string.info_ac_not_hex, Toast.LENGTH_LONG).show()
                return
            }
            if (ac.length != 6) {
                Toast.makeText(this, R.string.info_ac_not_3_byte, Toast.LENGTH_LONG).show()
                return
            }
        }

        if (mWriteDumpFromEditor) {
            val dumpFromEditor = mDumpFromEditor
            if (dumpFromEditor != null) {
                checkDumpAndShowSectorChooserDialog(dumpFromEditor)
            }
        } else {
            val intent = Intent(this, FileChooser::class.java)
            intent.putExtra(FileChooser.EXTRA_DIR, Common.getFile(Common.DUMPS_DIR).absolutePath)
            intent.putExtra(FileChooser.EXTRA_TITLE, getString(R.string.text_open_dump_title))
            intent.putExtra(FileChooser.EXTRA_CHOOSER_TEXT, getString(R.string.text_choose_dump_to_write))
            intent.putExtra(FileChooser.EXTRA_BUTTON_TEXT, getString(R.string.action_write_full_dump))
            mActivityResults.launch(intent, FC_WRITE_DUMP)
        }
    }

    private fun readDumpFromFile(pathToDump: String) {
        val file = File(pathToDump)
        val dump = Common.readFileLineByLine(file, false, this)
        if (dump != null) {
            checkDumpAndShowSectorChooserDialog(dump)
        }
    }

    private fun checkDumpAndShowSectorChooserDialog(dump: Array<String>) {
        val err = Common.isValidDump(dump, false)
        if (err != 0) {
            Common.isValidDumpErrorToast(err, this)
            return
        }

        initDumpWithPosAndKeysFromDump(dump)

        val dumpWithPos = mDumpWithPos ?: return
        val sectors = dumpWithPos.keys.toTypedArray()
        Arrays.sort(sectors)

        mChooserDump = dump
        val sectorList = sectors.toList()
        mUiState.value = mUiState.value.copy(
            dialog = WriteDialog.SectorChooser(
                title = getString(R.string.dialog_write_sectors_title),
                sectors = sectorList,
                selected = sectorList.toSet()
            )
        )
    }

    private fun onSectorToggle(sector: Int, checked: Boolean) {
        val dialog = mUiState.value.dialog as? WriteDialog.SectorChooser ?: return
        val selected = if (checked) dialog.selected + sector else dialog.selected - sector
        mUiState.value = mUiState.value.copy(dialog = dialog.copy(selected = selected))
    }

    private fun onSectorSelectAll(checked: Boolean) {
        val dialog = mUiState.value.dialog as? WriteDialog.SectorChooser ?: return
        val selected = if (checked) dialog.sectors.toSet() else emptySet()
        mUiState.value = mUiState.value.copy(dialog = dialog.copy(selected = selected))
    }

    private fun applySectorChooser(selectedSectors: Set<Int>) {
        val dump = mChooserDump
        mChooserDump = null
        if (dump == null) {
            return
        }
        initDumpWithPosAndKeysFromDump(dump)
        val currentDumpWithPos = mDumpWithPos
        if (currentDumpWithPos != null) {
            for (sector in currentDumpWithPos.keys.toList()) {
                if (sector !in selectedSectors) {
                    currentDumpWithPos.remove(sector)
                }
            }
            if (currentDumpWithPos.isEmpty()) {
                Toast.makeText(this, R.string.info_nothing_to_write, Toast.LENGTH_LONG).show()
                return
            }
        }

        if (!isSectorInRange(this, false)) {
            return
        }

        createKeyMapForDump()
    }

    private fun isSectorInRange(context: Context, isWriteBlock: Boolean): Boolean {
        val reader = Common.checkForTagAndCreateReader(this) ?: return false
        val lastValidSector = reader.sectorCount - 1
        val lastSector: Int
        reader.close()
        if (isWriteBlock) {
            lastSector = mUiState.value.blockSector.toInt()
        } else {
            val currentDump = mDumpWithPos ?: return false
            lastSector = Collections.max(currentDump.keys)
        }

        if (lastSector > lastValidSector) {
            Toast.makeText(context, R.string.info_tag_too_small, Toast.LENGTH_LONG).show()
            return false
        }
        return true
    }

    private fun initDumpWithPosAndKeysFromDump(dump: Array<String>) {
        mDumpWithPos = HashMap()
        mKeysFromDump = HashSet()
        var sector = 0
        var block = 0
        val targetDump = dump.clone()
        val staticAcEnabled = mUiState.value.staticAcEnabled
        val staticAc = mUiState.value.staticAc

        for (i in targetDump.indices) {
            val line = targetDump[i]
            if (line.startsWith("+")) {
                val tmp = line.split(": ")
                sector = tmp[tmp.size - 1].toInt()
                block = 0
                mDumpWithPos?.put(sector, HashMap())
            } else {
                if (i + 1 == targetDump.size || targetDump[i + 1].startsWith("+")) {
                    val keyA = line.substring(0, 12)
                    val keyB = line.substring(20)
                    if (!keyA.contains("-")) {
                        mKeysFromDump?.add(keyA)
                    }
                    if (!keyB.contains("-")) {
                        mKeysFromDump?.add(keyB)
                    }
                }
                if (!line.contains("-")) {
                    var blockData = line
                    if (staticAcEnabled && (i + 1 == targetDump.size || targetDump[i + 1].startsWith("+"))) {
                        blockData = line.substring(0, 12) + staticAc + line.substring(18)
                    }
                    val blockBytes = Common.hex2Bytes(blockData)
                    if (blockBytes != null) {
                        mDumpWithPos?.get(sector)?.put(block++, blockBytes)
                    } else {
                        block++
                    }
                } else {
                    block++
                }
            }
        }
    }

    private fun createKeyMapForDump() {
        val currentDump = mDumpWithPos ?: return
        val intent = Intent(this, KeyMapCreator::class.java)
        intent.putExtra(KeyMapCreator.EXTRA_KEYS_DIR, Common.getFile(Common.KEYS_DIR).absolutePath)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER, false)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_FROM, Collections.min(currentDump.keys))
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_TO, Collections.max(currentDump.keys))
        intent.putExtra(
            KeyMapCreator.EXTRA_BUTTON_TEXT,
            getString(R.string.action_create_key_map_and_write_dump)
        )
        saveKeysFromDumpToTempKeyFile()
        intent.putExtra(KeyMapCreator.EXTRA_USE_KEYS_FROM_DUMP, true)
        mActivityResults.launch(intent, CKM_WRITE_DUMP)
    }

    private fun saveKeysFromDumpToTempKeyFile() {
        val keysFromDump = mKeysFromDump
        if (keysFromDump == null || keysFromDump.isEmpty()) {
            return
        }
        val keys = keysFromDump.toTypedArray()
        val file = Common.getFile(Common.TMP_DIR + "/keys_from_dump.keys")
        if (!Common.saveFile(file, keys, false)) {
            Toast.makeText(this, R.string.info_save_error, Toast.LENGTH_LONG).show()
        }
    }

    private fun checkDumpAgainstTag() {
        val reader = Common.checkForTagAndCreateReader(this)
        if (reader == null) {
            Toast.makeText(this, R.string.info_tag_lost_check_dump, Toast.LENGTH_LONG).show()
            return
        }

        val currentDump = mDumpWithPos
        if (currentDump == null || reader.sectorCount - 1 < Collections.max(currentDump.keys)) {
            Toast.makeText(this, R.string.info_tag_too_small, Toast.LENGTH_LONG).show()
            reader.close()
            return
        }

        val keyMap = Common.getKeyMap()
        if (keyMap == null) {
            reader.close()
            return
        }
        val dataPos = HashMap<Int, IntArray>(currentDump.size)
        for (sector in currentDump.keys) {
            val sectorBlocks = currentDump[sector]?.keys ?: continue
            val blocks = IntArray(sectorBlocks.size)
            var i = 0
            for (b in sectorBlocks) {
                blocks[i++] = b
            }
            dataPos[sector] = blocks
        }
        val writeOnPos = reader.isWritableOnPositions(dataPos, keyMap)
        reader.close()

        if (writeOnPos == null) {
            Toast.makeText(this, R.string.info_tag_lost_check_dump, Toast.LENGTH_LONG).show()
            return
        }

        val issues = ArrayList<WriteIssue>()
        val writeOnPosSafe = HashMap<Int, HashMap<Int, Int>>()
        val writeManufBlock = mUiState.value.writeManufBlock

        val sectors = HashSet<Int>()
        for (sector in currentDump.keys) {
            if (keyMap.indexOfKey(sector) < 0) {
                addIssue(
                    issues, getString(R.string.text_sector) + ": " + sector,
                    getString(R.string.text_keys_not_known)
                )
            } else {
                sectors.add(sector)
            }
        }

        for (sector in sectors) {
            val sectorWriteInfo = writeOnPos[sector]
            if (sectorWriteInfo == null) {
                addIssue(
                    issues, getString(R.string.text_sector) + ": " + sector,
                    getString(R.string.text_invalid_ac_or_sector_dead)
                )
                continue
            }
            val keys = keyMap.get(sector)
            val blocks = currentDump[sector]?.keys ?: continue
            for (block in blocks) {
                var isSafeForWriting = true
                val position = getString(R.string.text_sector) + ": " +
                    sector + ", " + getString(R.string.text_block) + ": " + block

                if (!writeManufBlock && sector == 0 && block == 0) {
                    continue
                } else if (writeManufBlock && sector == 0 && block == 0) {
                    val block0Bytes = currentDump[0]?.get(0)
                    if (block0Bytes != null) {
                        val block0 = Common.bytes2Hex(block0Bytes)
                        when (checkBlock0(block0, false)) {
                            1 -> {
                                Toast.makeText(this, R.string.info_tag_lost_check_dump, Toast.LENGTH_LONG).show()
                                return
                            }
                            2 -> {
                                Toast.makeText(this, R.string.info_bcc_not_valid, Toast.LENGTH_LONG).show()
                                return
                            }
                            3 -> addIssue(issues, position, getString(R.string.text_block0_warning))
                        }
                    }
                }

                if ((sector < 31 && block == 3) || (sector >= 31 && block == 15)) {
                    val trailerBytes = currentDump[sector]?.get(block)
                    if (trailerBytes != null) {
                        val sectorTrailer = Common.bytes2Hex(trailerBytes)
                        when (checkAccessConditions(sectorTrailer, false)) {
                            1 -> {
                                Toast.makeText(this, R.string.info_ac_format_error, Toast.LENGTH_LONG).show()
                                return
                            }
                            2 -> addIssue(issues, position, getString(R.string.info_irreversible_acs))
                        }
                    }
                }

                var writeInfo = sectorWriteInfo[block] ?: -1
                when (writeInfo) {
                    0 -> {
                        addIssue(issues, position, getString(R.string.text_block_read_only))
                        isSafeForWriting = false
                    }
                    1 -> {
                        if (keys[0] == null) {
                            addIssue(issues, position, getString(R.string.text_write_key_a_not_known))
                            isSafeForWriting = false
                        }
                    }
                    2 -> {
                        if (keys[1] == null) {
                            addIssue(issues, position, getString(R.string.text_write_key_b_not_known))
                            isSafeForWriting = false
                        }
                    }
                    3 -> {
                        writeInfo = if (keys[0] != null) 1 else 2
                    }
                    4 -> {
                        if (keys[0] == null) {
                            addIssue(issues, position, getString(R.string.text_write_key_a_not_known))
                            isSafeForWriting = false
                        } else {
                            addIssue(issues, position, getString(R.string.text_ac_read_only))
                        }
                    }
                    5 -> {
                        if (keys[1] == null) {
                            addIssue(issues, position, getString(R.string.text_write_key_b_not_known))
                            isSafeForWriting = false
                        } else {
                            addIssue(issues, position, getString(R.string.text_ac_read_only))
                        }
                    }
                    6 -> {
                        if (keys[1] == null) {
                            addIssue(issues, position, getString(R.string.text_write_key_b_not_known))
                            isSafeForWriting = false
                        } else {
                            addIssue(issues, position, getString(R.string.text_keys_read_only))
                        }
                    }
                    -1 -> {
                        addIssue(issues, position, getString(R.string.text_strange_error))
                        isSafeForWriting = false
                    }
                }
                if (isSafeForWriting) {
                    if (writeOnPosSafe[sector] == null) {
                        val blockInfo = HashMap<Int, Int>()
                        blockInfo[block] = writeInfo
                        writeOnPosSafe[sector] = blockInfo
                    } else {
                        writeOnPosSafe[sector]?.put(block, writeInfo)
                    }
                }
            }
        }

        if (issues.isNotEmpty()) {
            mPendingWriteSafe = writeOnPosSafe
            mPendingKeyMap = keyMap
            mUiState.value = mUiState.value.copy(
                dialog = WriteDialog.WriteIssues(
                    title = getString(R.string.dialog_write_issues_title),
                    issues = issues
                )
            )
        } else {
            writeDump(writeOnPosSafe, keyMap)
        }
    }

    private fun addIssue(list: MutableList<WriteIssue>, position: String, reason: String) {
        list.add(WriteIssue(position, reason))
    }

    private fun writeDump(
        writeOnPos: HashMap<Int, HashMap<Int, Int>>,
        keyMap: SparseArray<Array<ByteArray?>>
    ) {
        if (writeOnPos.isEmpty()) {
            Toast.makeText(this, R.string.info_nothing_to_write, Toast.LENGTH_LONG).show()
            return
        }

        val reader = Common.checkForTagAndCreateReader(this) ?: return

        var total = 0
        for (sector in writeOnPos.keys) {
            val blockMap = writeOnPos[sector]
            if (blockMap != null) {
                total += blockMap.size
            }
        }

        mUiState.value = mUiState.value.copy(
            progress = WriteProgress(
                title = getString(R.string.dialog_wait_write_tag_title),
                message = getString(R.string.dialog_wait_write_tag),
                current = 0,
                total = total
            )
        )

        val a: Activity = this
        val handler = Handler(Looper.getMainLooper())
        Thread {
            var done = 0
            for (sector in writeOnPos.keys) {
                val keys = keyMap.get(sector)
                val blockMap = writeOnPos[sector] ?: continue
                for (block in blockMap.keys) {
                    var writeKey: ByteArray? = null
                    var useAsKeyB = true
                    val wi = blockMap[block]
                    if (wi == 1 || wi == 4) {
                        writeKey = keys[0]
                        useAsKeyB = false
                    } else if (wi == 2 || wi == 5 || wi == 6) {
                        writeKey = keys[1]
                    }

                    var result = -1
                    val dumpData = mDumpWithPos?.get(sector)?.get(block)
                    if (writeKey != null && dumpData != null) {
                        for (i in 0 until 2) {
                            result = reader.writeBlock(sector, block, dumpData, writeKey, useAsKeyB)
                            if (result == 0) {
                                break
                            }
                        }
                    }

                    if (result != 0) {
                        handler.post {
                            Toast.makeText(a, R.string.info_write_error, Toast.LENGTH_LONG).show()
                        }
                        reader.close()
                        handler.post {
                            mUiState.value = mUiState.value.copy(progress = null)
                        }
                        return@Thread
                    }

                    done++
                    val current = done
                    handler.post {
                        mUiState.value = mUiState.value.copy(
                            progress = mUiState.value.progress?.copy(current = current)
                        )
                    }
                }
            }
            reader.close()
            handler.post {
                mUiState.value = mUiState.value.copy(progress = null)
                Toast.makeText(a, R.string.info_write_successful, Toast.LENGTH_LONG).show()
                a.finish()
            }
        }.start()
    }

    // ---------------------------------------------------------------------
    // Value block transfer restore
    // ---------------------------------------------------------------------

    private fun onValueBlockTransferRestoreClick() {
        val s = mUiState.value
        if (!checkSectorAndBlock(s.vtrStagingSector, s.vtrStagingBlock)) return
        val stagingSector = s.vtrStagingSector.toInt()
        val stagingBlock = s.vtrStagingBlock.toInt()

        if (!checkSectorAndBlock(s.vtrDestSector, s.vtrDestBlock)) return
        val destinationSector = s.vtrDestSector.toInt()
        val destinationBlock = s.vtrDestBlock.toInt()

        if (stagingSector == destinationSector && stagingBlock == destinationBlock) {
            Toast.makeText(this, R.string.info_staging_equal_destination, Toast.LENGTH_LONG).show()
            return
        }

        if (stagingBlock == 3 || stagingBlock == 15 || (stagingSector == 0 && stagingBlock == 0)) {
            Toast.makeText(this, R.string.info_staging_sector_trailer_block0, Toast.LENGTH_LONG).show()
            return
        }
        if (destinationBlock == 3 || destinationBlock == 15 || (destinationSector == 0 && destinationBlock == 0)) {
            Toast.makeText(this, R.string.info_destination_sector_trailer_block0, Toast.LENGTH_LONG).show()
            return
        }

        if (s.vtrValue == "") {
            Toast.makeText(this, R.string.info_no_int_to_encode, Toast.LENGTH_LONG).show()
            return
        }
        val value = s.vtrValue.toLongOrNull()
        if (value == null) {
            Toast.makeText(this, R.string.info_invalid_int, Toast.LENGTH_LONG).show()
            return
        }
        if (value > Int.MAX_VALUE) {
            Toast.makeText(this, R.string.info_value_too_big, Toast.LENGTH_LONG).show()
            return
        }
        if (value < Int.MIN_VALUE) {
            Toast.makeText(this, R.string.info_value_too_small, Toast.LENGTH_LONG).show()
            return
        }

        val addrText = s.vtrAddress
        if (!addrText.matches(Regex("[0-9A-Fa-f]{2}"))) {
            Toast.makeText(this, R.string.info_addr_not_hex_byte, Toast.LENGTH_SHORT).show()
            return
        }

        if (stagingSector < destinationSector) {
            createKeyMapForRange(
                stagingSector, destinationSector, CKM_VALUE_TRANSFER_RESTORE,
                getString(R.string.action_create_key_map_and_write_value_block)
            )
        } else {
            createKeyMapForRange(
                destinationSector, stagingSector, CKM_VALUE_TRANSFER_RESTORE,
                getString(R.string.action_create_key_map_and_write_value_block)
            )
        }
    }

    private fun onCloneUidClick() {
        val intent = Intent(this, CloneUidTool::class.java)
        startActivity(intent)
    }

    private fun onFactoryFormatClick() {
        val intent = Intent(this, KeyMapCreator::class.java)
        intent.putExtra(KeyMapCreator.EXTRA_KEYS_DIR, Common.getFile(Common.KEYS_DIR).absolutePath)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER, false)
        intent.putExtra(KeyMapCreator.EXTRA_SECTOR_CHOOSER_FROM, -1)
        intent.putExtra(
            KeyMapCreator.EXTRA_BUTTON_TEXT,
            getString(R.string.action_create_key_map_and_factory_format)
        )
        mActivityResults.launch(intent, CKM_FACTORY_FORMAT)
    }

    private fun createFactoryFormattedDump() {
        mDumpWithPos = HashMap()
        val currentTag = Common.getTag()
        val sectors = if (currentTag != null) {
            MifareClassic.get(currentTag)?.sectorCount ?: 16
        } else {
            16
        }
        val emptyBlock = byteArrayOf(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        val normalSectorTrailer = byteArrayOf(-1, -1, -1, -1, -1, -1, -1, 7, -128, 105, -1, -1, -1, -1, -1, -1)
        val lastSectorTrailer = byteArrayOf(-1, -1, -1, -1, -1, -1, -1, 7, -128, -68, -1, -1, -1, -1, -1, -1)

        val empty4BlockSector = HashMap<Int, ByteArray>(4)
        for (i in 0 until 3) {
            empty4BlockSector[i] = emptyBlock
        }
        empty4BlockSector[3] = normalSectorTrailer

        val empty16BlockSector = HashMap<Int, ByteArray>(16)
        for (i in 0 until 15) {
            empty16BlockSector[i] = emptyBlock
        }
        empty16BlockSector[15] = normalSectorTrailer

        val firstSector = HashMap<Int, ByteArray>(4)
        firstSector[1] = emptyBlock
        firstSector[2] = emptyBlock
        firstSector[3] = normalSectorTrailer
        mDumpWithPos?.put(0, firstSector)

        for (i in 1 until sectors) {
            if (i < 32) {
                mDumpWithPos?.put(i, empty4BlockSector)
            }
        }

        val lastSector: HashMap<Int, ByteArray>
        if (sectors == 40) {
            for (i in 32 until sectors) {
                if (i < 39) {
                    mDumpWithPos?.put(i, empty16BlockSector)
                }
            }
            lastSector = HashMap(empty16BlockSector)
            lastSector[15] = lastSectorTrailer
        } else {
            lastSector = HashMap(empty4BlockSector)
            lastSector[3] = lastSectorTrailer
        }
        mDumpWithPos?.put(sectors - 1, lastSector)
        checkDumpAgainstTag()
    }

    // ---------------------------------------------------------------------
    // Write value block
    // ---------------------------------------------------------------------

    private fun onWriteValueClick() {
        val s = mUiState.value
        if (!checkSectorAndBlock(s.vbSector, s.vbBlock)) {
            return
        }

        val sector = s.vbSector.toInt()
        val block = s.vbBlock.toInt()
        if (block == 3 || block == 15 || (sector == 0 && block == 0)) {
            Toast.makeText(this, R.string.info_not_vb, Toast.LENGTH_LONG).show()
            return
        }

        try {
            s.vbValue.toInt()
        } catch (e: Exception) {
            Toast.makeText(this, R.string.info_value_too_big, Toast.LENGTH_LONG).show()
            return
        }

        createKeyMapForBlock(sector, true)
    }

    private fun writeValueBlock() {
        val s = mUiState.value
        val reader = Common.checkForTagAndCreateReader(this) ?: return
        val value = s.vbValue.toInt()
        val sector = s.vbSector.toInt()
        val block = s.vbBlock.toInt()
        val keys = Common.getKeyMap()?.get(sector) ?: run {
            reader.close()
            return
        }
        var resultKeyB = -1
        var resultKeyA = -1

        if (keys[1] != null) {
            resultKeyB = reader.writeValueBlock(
                sector, block, value, s.vbIncrease, keys[1]!!, true
            )
        }
        // Error while writing? Maybe tag has default factory settings ->
        // try to write with key a (if there is one).
        if (resultKeyB != 0 && keys[0] != null) {
            resultKeyA = reader.writeValueBlock(
                sector, block, value, s.vbIncrease, keys[0]!!, false
            )
        }
        reader.close()

        val results = listOf(resultKeyB, resultKeyA)
        val error = when {
            0 in results -> null
            1 in results -> R.string.info_sector_out_of_range
            2 in results -> R.string.info_block_not_in_sector
            -1 in results -> R.string.info_error_writing_value_block
            // Authentication failed with all keys.
            else -> R.string.info_incorrect_key
        }
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(this, R.string.info_write_successful, Toast.LENGTH_LONG).show()
        finish()
    }

    private fun encodeValueBlock(value: Int, addr: Int): ByteArray {
        val v = ByteBuffer.allocate(4).putInt(Integer.reverseBytes(value)).array()
        val nv = ByteBuffer.allocate(4).putInt(Integer.reverseBytes(value.inv())).array()
        val a = (addr and 0xFF).toByte()
        val na = a.toInt().inv().toByte()
        val out = ByteArray(16)
        System.arraycopy(v, 0, out, 0, 4)
        System.arraycopy(nv, 0, out, 4, 4)
        System.arraycopy(v, 0, out, 8, 4)
        out[12] = a
        out[13] = na
        out[14] = a
        out[15] = na
        return out
    }

    private fun runValueTransferRestore() {
        val s = mUiState.value
        val stagingSector = s.vtrStagingSector.toInt()
        val stagingBlock = s.vtrStagingBlock.toInt()
        val destinationSector = s.vtrDestSector.toInt()
        val destinationBlock = s.vtrDestBlock.toInt()
        val value = s.vtrValue.toInt()
        val address = s.vtrAddress.toInt(16)
        val vb = encodeValueBlock(value, address)

        val keyMap = Common.getKeyMap() ?: return
        val stagingKeys = keyMap.get(stagingSector)
        val destinationKeys = keyMap.get(destinationSector)
        if (stagingKeys == null || (stagingKeys[0] == null && stagingKeys[1] == null)) {
            Toast.makeText(this, R.string.info_no_key_for_staging, Toast.LENGTH_LONG).show()
            return
        }
        if (destinationKeys == null || (destinationKeys[0] == null && destinationKeys[1] == null)) {
            Toast.makeText(this, R.string.info_no_key_for_destination, Toast.LENGTH_LONG).show()
            return
        }

        val reader = Common.checkForTagAndCreateReader(this) ?: return
        val pos = HashMap<Int, IntArray>()
        if (stagingSector == destinationSector) {
            pos[stagingSector] = intArrayOf(stagingBlock, destinationBlock)
        } else {
            pos[stagingSector] = intArrayOf(stagingBlock)
            pos[destinationSector] = intArrayOf(destinationBlock)
        }
        val writable = reader.isWritableOnPositions(pos, keyMap)
        if (writable == null || writable[stagingSector] == null || writable[stagingSector]?.get(stagingBlock) == null) {
            Toast.makeText(this, R.string.text_strange_error, Toast.LENGTH_LONG).show()
            reader.close()
            return
        }
        val stagingKey: ByteArray
        var useAsKeyB = false
        when (writable[stagingSector]?.get(stagingBlock)) {
            1 -> {
                if (stagingKeys[0] == null) {
                    Toast.makeText(this, R.string.info_no_write_key_for_staging, Toast.LENGTH_LONG).show()
                    reader.close()
                    return
                }
                stagingKey = stagingKeys[0]!!
            }
            2 -> {
                if (stagingKeys[1] == null) {
                    Toast.makeText(this, R.string.info_no_write_key_for_staging, Toast.LENGTH_LONG).show()
                    reader.close()
                    return
                }
                stagingKey = stagingKeys[1]!!
                useAsKeyB = true
            }
            3 -> {
                if (stagingKeys[1] != null) {
                    stagingKey = stagingKeys[1]!!
                    useAsKeyB = true
                } else {
                    stagingKey = stagingKeys[0]!!
                }
            }
            else -> {
                Toast.makeText(this, R.string.info_strange_error, Toast.LENGTH_LONG).show()
                reader.close()
                return
            }
        }

        val hasRestorePermission = reader.hasDecTransRestPermission(
            stagingSector, stagingBlock, stagingKey, useAsKeyB
        )
        if (hasRestorePermission == 0 || hasRestorePermission == -1) {
            Toast.makeText(this, R.string.info_no_restore_staging, Toast.LENGTH_LONG).show()
            reader.close()
            return
        }

        var result = -1
        for (i in 0 until 2) {
            val destKey = destinationKeys[i]
            if (destKey != null) {
                result = reader.valueTransferRestore(
                    stagingSector, stagingBlock, destinationSector,
                    destinationBlock, vb, stagingKey, useAsKeyB, destKey, (i == 1)
                )
                if (result == 0) {
                    break
                }
            }
        }
        reader.close()

        when (result) {
            2 -> {
                Toast.makeText(this, R.string.info_block_not_in_sector, Toast.LENGTH_LONG).show()
                return
            }
            -1 -> {
                Toast.makeText(this, R.string.info_error_writing_value_block, Toast.LENGTH_LONG).show()
                return
            }
        }
        Toast.makeText(this, R.string.info_write_successful, Toast.LENGTH_LONG).show()
        finish()
    }
}
