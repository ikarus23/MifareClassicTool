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


package de.syss.MifareClassicTool

import android.content.Context
import android.nfc.Tag
import android.nfc.TagLostException
import android.nfc.tech.MifareClassic
import android.util.Log
import android.util.SparseArray
import android.widget.Toast
import androidx.core.util.isEmpty
import de.syss.MifareClassicTool.Activities.Preferences.Preference
import de.syss.MifareClassicTool.Common.Operation
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Provides functions to read/write/analyze a MIFARE Classic tag.
 * @param mMFC The MIFARE Classic tag technology to operate on.
 * @author Gerhard Klostermeier
 */
class MCReader private constructor(private val mMFC: MifareClassic) {

    private var mKeyMap: SparseArray<Array<ByteArray?>>? = SparseArray()
    private var mKeyMapStatus = 0
    private var mLastSector = -1
    private var mFirstSector = 0
    private var mKeysWithOrder: ArrayList<String>? = null
    private var mHasAllZeroKey = false

    @Volatile
    private var mCancelCreateKeyMap = false

    /**
     * Cancel a running [buildNextKeyMapPart].
     */
    fun cancelCreateKeyMap() {
        mCancelCreateKeyMap = true
    }

    /**
     * Read as much as possible from the tag with the given key information.
     * @param keyMap Keys (A and B) mapped to a sector.
     * See [buildNextKeyMapPart].
     * @return A Key-Value Pair. Keys are the sector numbers, values
     * are the tag data. This tag data (values) are arrays containing
     * one block per field (index 0-3 or 0-15).
     * If a block is [NO_DATA] it means that the block couldn't be
     * read with the given key information.
     * On Error, "null" will be returned (tag was removed during reading or
     * keyMap is null). If none of the keys in the key map are valid for reading
     * (and therefore no sector is read), an empty set (SparseArray.size() == 0)
     * will be returned.
     * @see buildNextKeyMapPart
     */
    fun readAsMuchAsPossible(
            keyMap: SparseArray<Array<ByteArray?>>?): SparseArray<Array<String>>? {
        if (keyMap == null || keyMap.isEmpty()) {
            return null
        }
        val result = SparseArray<Array<String>>(keyMap.size())
        // For all entries in map do:
        for (i in 0 until keyMap.size()) {
            val sector = keyMap.keyAt(i)
            val keys = keyMap.valueAt(i)
            val resultKeyA: Array<String>?
            val resultKeyB: Array<String>?
            try {
                // Read with key A.
                resultKeyA = keys[0]?.let { readSector(sector, it, false) }
                // Read with key B.
                resultKeyB = keys[1]?.let { readSector(sector, it, true) }
            } catch (e: TagLostException) {
                return null
            }
            // Merge results.
            mergeSectorData(resultKeyA, resultKeyB)?.let { result.put(sector, it) }
        }
        return result
    }

    /**
     * Read as much as possible from a sector with the given key.
     * Best results are gained from a valid key B (except key B is marked as
     * readable in the access conditions).
     * @param sectorIndex Index of the Sector to read. (For MIFARE Classic 1K:
     * 0-63)
     * @param key Key for authentication.
     * @param useAsKeyB If true, key will be treated as key B
     * for authentication.
     * @return Array of blocks (index 0-3 or 0-15). If a block or a key is
     * marked with [NO_DATA] or [NO_KEY]
     * it means that this data could not be read or found. On authentication error
     * "null" will be returned.
     * @throws TagLostException When connection with/to tag is lost.
     * @see mergeSectorData
     */
    @Throws(TagLostException::class)
    fun readSector(sectorIndex: Int, key: ByteArray, useAsKeyB: Boolean): Array<String>? {
        if (!authenticate(sectorIndex, key, useAsKeyB)) {
            return null
        }
        // Read all blocks.
        val firstBlock = mMFC.sectorToBlock(sectorIndex)
        val blockCount = if (mMFC.size == MifareClassic.SIZE_4K && sectorIndex > 31) 16 else 4
        val blocks = Array(blockCount) { i ->
            val block = firstBlock + i
            try {
                var blockBytes = mMFC.readBlock(block)
                // mMFC.readBlock(i) must return 16 bytes or throw an error.
                // At least this is what the documentation says.
                // On Samsung's Galaxy S5 and Sony's Xperia Z2 however, it
                // sometimes returns < 16 bytes for unknown reasons.
                // Update: Aaand sometimes it returns more than 16 bytes...
                // The appended byte(s) are 0x00.
                if (blockBytes.size < 16) {
                    throw IOException()
                }
                if (blockBytes.size > 16) {
                    blockBytes = blockBytes.copyOf(16)
                }
                Common.bytes2Hex(blockBytes)
            } catch (e: TagLostException) {
                throw e
            } catch (e: IOException) {
                // Could not read block.
                // (Maybe due to key/authentication method.)
                Log.d(LOG_TAG, "(Recoverable) Error while reading block "
                        + block + " from tag.")
                if (!isConnected()) {
                    throw TagLostException("Tag removed during readSector(...)")
                }
                // After an error, a re-authentication is needed.
                authenticate(sectorIndex, key, useAsKeyB)
                NO_DATA
            }
        }

        // Validate if it was possible to read any data.
        if (blocks.all { it == NO_DATA }) {
            // Was is possible to read any data (especially with key B)?
            // If Key B may be read in the corresponding Sector Trailer,
            // it cannot serve for authentication (according to NXP).
            // What they mean is that you can authenticate successfully,
            // but can not read data. In this case the
            // readBlock() result is 0 for each block.
            // Also, a tag might be bricked in a way that the authentication
            // works, but reading data does not.
            return null
        }

        // Merge key in last block (sector trailer).
        val last = blocks.size - 1
        val trailer = blocks[last]
        val hexKey = Common.bytes2Hex(key)
        blocks[last] = if (useAsKeyB) {
            NO_KEY + trailer.substring(12, 20) + hexKey
        } else if (isKeyBReadable(Common.hex2Bytes(trailer.substring(12, 20)))) {
            hexKey + trailer.substring(12, 32)
        } else {
            hexKey + trailer.substring(12, 20) + NO_KEY
        }
        return blocks
    }

    /**
     * Write a block of 16 byte data to tag.
     * @param sectorIndex The sector to where the data should be written
     * @param blockIndex The block to where the data should be written
     * @param data 16 byte of data.
     * @param key The MIFARE Classic key for the given sector.
     * @param useAsKeyB If true, key will be treated as key B
     * for authentication.
     * @param isAuthenticated If true, the authentication will be skipped.
     * Only use this if the last operation was a successful write to the same
     * sector with the same key.
     * @return The return codes are:
     * - 0 - Everything went fine.
     * - 1 - Sector index is out of range.
     * - 2 - Block index is out of range.
     * - 3 - Data are not 16 bytes.
     * - 4 - Authentication went wrong.
     * - -1 - Error while writing to tag.
     * @see authenticate
     */
    fun writeBlock(sectorIndex: Int, blockIndex: Int, data: ByteArray,
                   key: ByteArray, useAsKeyB: Boolean,
                   isAuthenticated: Boolean = false): Int {
        if (sectorCount - 1 < sectorIndex) {
            return 1
        }
        if (mMFC.getBlockCountInSector(sectorIndex) - 1 < blockIndex) {
            return 2
        }
        if (data.size != 16) {
            return 3
        }
        if (!isAuthenticated && !authenticate(sectorIndex, key, useAsKeyB)) {
            return 4
        }
        // Write block.
        val block = mMFC.sectorToBlock(sectorIndex) + blockIndex
        try {
            // Normal write (also feasible for block 0 of gen2 cards).
            mMFC.writeBlock(block, data)
        } catch (e: IOException) {
            Log.e(LOG_TAG, "Error while writing block to tag.", e)
            return -1
        }
        return 0
    }

    /**
     * Increase or decrease a Value Block.
     * @param sectorIndex The sector to where the data should be written
     * @param blockIndex The block to where the data should be written
     * @param value Increase or decrease Value Block by this value.
     * @param increment If true, increment Value Block by value. Decrement
     * if false.
     * @param key The MIFARE Classic key for the given sector.
     * @param useAsKeyB If true, key will be treated as key B
     * for authentication.
     * @return The return codes are:
     * - 0 - Everything went fine.
     * - 1 - Sector index is out of range.
     * - 2 - Block index is out of range.
     * - 3 - Authentication went wrong.
     * - -1 - Error while writing to tag.
     * @see authenticate
     */
    fun writeValueBlock(sectorIndex: Int, blockIndex: Int, value: Int,
                        increment: Boolean, key: ByteArray, useAsKeyB: Boolean): Int {
        if (sectorCount - 1 < sectorIndex) {
            return 1
        }
        if (mMFC.getBlockCountInSector(sectorIndex) - 1 < blockIndex) {
            return 2
        }
        if (!authenticate(sectorIndex, key, useAsKeyB)) {
            return 3
        }
        // Write Value Block.
        val block = mMFC.sectorToBlock(sectorIndex) + blockIndex
        try {
            if (increment) {
                mMFC.increment(block, value)
            } else {
                mMFC.decrement(block, value)
            }
            mMFC.transfer(block)
        } catch (e: IOException) {
            Log.e(LOG_TAG, "Error while writing Value Block to tag.", e)
            return -1
        }
        return 0
    }

    /**
     * Build Key-Value Pairs in which keys represent the sector and
     * values are one or both of the MIFARE keys (A/B).
     * The MIFARE key information must be set before calling this method
     * (use [setKeyFile]).
     * Also the mapping range must be specified before calling this method
     * (use [setMappingRange]).
     *
     * The mapping works like some kind of dictionary attack.
     * All keys are checked against the next sector
     * with both authentication methods (A/B). If at least one key was found
     * for a sector, the map will be extended with an entry, containing the
     * key(s) and the information for what sector the key(s) are. You can get
     * this Key-Value Pairs by calling [getKeyMap]. A full
     * key map can be gained by calling this method as often as there are
     * sectors on the tag (See [sectorCount]). If you call
     * this method once more after a full key map was created, it resets the
     * key map and starts all over.
     * @return The sector that was just checked. On an error condition,
     * it returns "-1" and resets the key map to "null".
     * @see getKeyMap
     * @see setKeyFile
     * @see setMappingRange
     * @see readAsMuchAsPossible
     */
    fun buildNextKeyMapPart(): Int {
        mCancelCreateKeyMap = false
        val keysWithOrder = mKeysWithOrder
        if (keysWithOrder == null || mLastSector == -1) {
            return keyMapError()
        }
        // Clear status and key map before new walk through sectors.
        if (mKeyMapStatus == mLastSector + 1) {
            mKeyMapStatus = mFirstSector
            mKeyMap = SparseArray()
        }

        val prefs = Common.getPreferences()
        // Get auto reconnect setting.
        val autoReconnect = prefs.getBoolean(Preference.AutoReconnect.toString(), false)
        // Get retry authentication option.
        val retryAuth = prefs.getBoolean(Preference.UseRetryAuthentication.toString(), false)
        val retryAuthCount = prefs.getInt(Preference.RetryAuthenticationCount.toString(), 1)

        var keyA: String? = null
        var keyB: String? = null

        // Check next sector against all keys (lines) with
        // authentication method A and B.
        keysLoop@ for (key in keysWithOrder) {
            val bytesKey = Common.hex2Bytes(key) ?: continue
            var j = 0
            while (j < retryAuthCount + 1) {
                try {
                    if (mCancelCreateKeyMap) {
                        return -1
                    }
                    if (keyA == null && mMFC.authenticateSectorWithKeyA(mKeyMapStatus, bytesKey)) {
                        keyA = key
                    }
                    if (keyB == null && mMFC.authenticateSectorWithKeyB(mKeyMapStatus, bytesKey)) {
                        keyB = key
                    }
                } catch (e: Exception) {
                    Log.d(LOG_TAG, "Error while building next key map part")
                    if (!autoReconnect) {
                        return keyMapError()
                    }
                    reconnect()
                    // Repeat last loop (do not incr. j).
                    continue
                }
                // Retry?
                if ((keyA != null && keyB != null) || !retryAuth) {
                    // Both keys found or no retry wanted. Stop retrying.
                    break
                }
                j++
            }
            // Next key?
            if (keyA != null && keyB != null) {
                // Both keys found. Stop searching for keys.
                break@keysLoop
            }
        }

        if (keyA != null || keyB != null) {
            // At least one key found. Add key(s).
            mKeyMap?.put(mKeyMapStatus, arrayOf(Common.hex2Bytes(keyA), Common.hex2Bytes(keyB)))
            // Key reuse is very likely, so try the found keys first or,
            // if an all-0 key is present, second.
            // The all-F key has to be tested always first if there
            // is an all-0 key in the key file, because of a bug in
            // some tags and/or devices.
            // https://github.com/ikarus23/MifareClassicTool/issues/66
            if (keysWithOrder.size > 2) {
                for (foundKey in listOfNotNull(keyA, keyB)) {
                    keysWithOrder.remove(foundKey)
                    val position = if (mHasAllZeroKey && foundKey != DEFAULT_KEY) 1 else 0
                    keysWithOrder.add(position, foundKey)
                }
            }
        }
        mKeyMapStatus++
        return mKeyMapStatus - 1
    }

    /**
     * Search the keys for the given sectors in a small list of likely keys.
     * This is a lot faster than creating a full key map with
     * [buildNextKeyMapPart].
     * @param likelyKeys The sectors and the keys to test for each of them.
     * @return A key map (see [getKeyMap]). Sectors without a valid key are
     * not part of the key map.
     * @throws IOException If the tag was lost.
     */
    @Throws(IOException::class)
    fun findKeys(likelyKeys: Map<Int, List<ByteArray>>): SparseArray<Array<ByteArray?>> {
        val prefs = Common.getPreferences()
        val retryAuth = prefs.getBoolean(Preference.UseRetryAuthentication.toString(), false)
        val retryCount = if (retryAuth) {
            prefs.getInt(Preference.RetryAuthenticationCount.toString(), 1)
        } else {
            0
        }
        val keyMap = SparseArray<Array<ByteArray?>>()
        // Key reuse is very likely, so try the keys of the last sector first.
        var lastKeys = listOf<ByteArray>()
        for ((sector, sectorKeys) in likelyKeys) {
            val keys = (lastKeys + sectorKeys).distinctBy { Common.bytes2Hex(it) }
            val found = arrayOfNulls<ByteArray>(2)
            for (i in 0..1) {
                val useAsKeyB = i == 1
                for (attempt in 0..retryCount) {
                    found[i] = keys.firstOrNull { authenticateDirect(sector, it, useAsKeyB) }
                    if (found[i] != null) {
                        break
                    }
                }
            }
            if (found[0] != null || found[1] != null) {
                keyMap.put(sector, found)
                lastKeys = found.filterNotNull()
            }
        }
        return keyMap
    }

    /**
     * Reset the key map after an error.
     * @return Always -1.
     */
    private fun keyMapError(): Int {
        mKeyMapStatus = 0
        mKeyMap = null
        return -1
    }

    /**
     * Wait until the tag is back in range and reconnect to it.
     */
    private fun reconnect() {
        // Is the tag still in range?
        if (isConnectedButTagLost()) {
            close()
        }
        while (!isConnected()) {
            // Sleep for 500ms.
            try {
                Thread.sleep(500)
            } catch (ex: InterruptedException) {
                // Do nothing.
            }
            // Try to reconnect.
            try {
                connect()
            } catch (ex: Exception) {
                // Do nothing.
            }
        }
    }

    /**
     * Merge the result of two [readSector] calls on the same sector
     * (with different keys or authentication methods).
     * In this case merging means empty blocks will be overwritten with non
     * empty ones and the keys will be added correctly to the sector trailer.
     * The access conditions will be taken from the first (firstResult)
     * parameter if it is not null.
     * @param firstResult First [readSector] result.
     * @param secondResult Second [readSector] result.
     * @return Array (sector) as result of merging the given
     * sectors. If a block is [NO_DATA] it
     * means that none of the given sectors contained data from this block.
     * @see readSector
     * @see authenticate
     */
    fun mergeSectorData(firstResult: Array<String>?,
                        secondResult: Array<String>?): Array<String>? {
        if (firstResult == null && secondResult == null) {
            return null
        }
        if (firstResult != null && secondResult != null
                && firstResult.size != secondResult.size) {
            return null
        }
        val length = firstResult?.size ?: secondResult!!.size
        val last = length - 1
        return Array(length) { i ->
            val first = firstResult?.get(i)?.takeIf { it != NO_DATA }
            val second = secondResult?.get(i)?.takeIf { it != NO_DATA }
            if (i < last) {
                // Merge data blocks.
                // NO_DATA if none of the results got the data form the block.
                first ?: second ?: NO_DATA
            } else if (first != null) {
                // Take first for sector trailer and merge key form
                // second result to sector trailer.
                if (second != null) first.substring(0, 20) + second.substring(20) else first
            } else {
                // No first result. Take second result as sector trailer
                // (or NO_DATA if there is no sector trailer at all).
                second ?: NO_DATA
            }
        }
    }

    /**
     * This method checks if the present tag is writable with the provided keys
     * at the given positions (sectors, blocks). This is done by authenticating
     * with one of the keys followed by reading and interpreting
     * ([Common.getOperationRequirements]) of the Access Conditions.
     * @param pos A map of positions (key = sector, value = Array of blocks).
     * For each of these positions you will get the write information
     * (see return values).
     * @param keyMap A key map generated by
     * [de.syss.MifareClassicTool.Activities.KeyMapCreator].
     * @return A map within a map (all with type = Integer).
     * The key of the outer map is the sector number and the value is another
     * map with key = block number and value = write information.
     * The write information indicates which key is needed to write to the
     * present tag at the given position.
     *
     * Write return codes are:
     * - 0 - Never
     * - 1 - Key A
     * - 2 - Key B
     * - 3 - Key A|B
     * - 4 - Key A, but AC never
     * - 5 - Key B, but AC never
     * - 6 - Key B, but keys never
     * - -1 - Error
     * - Inner map == null - Whole sector is dead (IO Error) or ACs are
     *  incorrect
     * - null - Authentication error
     */
    fun isWritableOnPositions(pos: HashMap<Int, IntArray>,
            keyMap: SparseArray<Array<ByteArray?>>): HashMap<Int, HashMap<Int, Int>?>? {
        val ret = HashMap<Int, HashMap<Int, Int>?>()
        for (i in 0 until keyMap.size()) {
            val sector = keyMap.keyAt(i)
            val blocks = pos[sector] ?: continue
            val keys = keyMap.valueAt(i)
            // Authenticate.
            val keyA = keys[0]
            val keyB = keys[1]
            val authenticated = when {
                keyA != null -> authenticate(sector, keyA, false)
                keyB != null -> authenticate(sector, keyB, true)
                else -> false
            }
            if (!authenticated) {
                return null
            }
            // Read MIFARE Access Conditions.
            val acMatrix = readACMatrix(sector)
            if (acMatrix == null) {
                ret[sector] = null
                continue
            }
            val isKeyBReadable = Common.isKeyBReadable(
                acMatrix[0][3], acMatrix[1][3], acMatrix[2][3])

            // Check all Blocks with data (!= null).
            val blockWithWriteInfo = HashMap<Int, Int>()
            for (block in blocks) {
                if (isSectorTrailer(sector, block)) {
                    // Sector Trailer.
                    // Are the Access Bits writable?
                    val acValue = Common.getOperationRequirements(
                        acMatrix[0][3], acMatrix[1][3], acMatrix[2][3],
                        Operation.WriteAC, true, isKeyBReadable)
                    // Is key A writable? (If so, key B will be writable
                    // with the same key.)
                    val keyABValue = Common.getOperationRequirements(
                        acMatrix[0][3], acMatrix[1][3], acMatrix[2][3],
                        Operation.WriteKeyA, true, isKeyBReadable)

                    blockWithWriteInfo[block] = if (acValue == 0 && keyABValue != 0) {
                        // Write key found, but AC-bits are not writable.
                        keyABValue + 3
                    } else if (acValue == 2 && keyABValue == 0) {
                        // Access Bits are writable with key B,
                        // but keys are not writable.
                        6
                    } else {
                        keyABValue
                    }
                } else {
                    // Data block.
                    val acBits = acBitsForBlock(sector, block)
                    blockWithWriteInfo[block] = Common.getOperationRequirements(
                        acMatrix[0][acBits], acMatrix[1][acBits], acMatrix[2][acBits],
                        Operation.Write, false, isKeyBReadable)
                }
            }
            if (blockWithWriteInfo.isNotEmpty()) {
                ret[sector] = blockWithWriteInfo
            }
        }
        return ret
    }

    /**
     * Check if the provided key for a given sector and block has the
     * decrement/transfer/restore permission.
     * @param sector Target sector.
     * @param block Target block in sector.
     * @param key Key to validate.
     * @param useAsKeyB True if key should be used as key B during authentication.
     * @return Decrement/transfer/restore permissions for the key according to
     * [Common.getOperationRequirements].
     */
    fun hasDecTransRestPermission(sector: Int, block: Int, key: ByteArray,
                                  useAsKeyB: Boolean): Int {
        // Check for sector trailer.
        if (isSectorTrailer(sector, block)) {
            // Sector trailers can never have transfer permissions.
            return 0
        }

        // Authenticate.
        if (!authenticate(sector, key, useAsKeyB)) {
            return -1
        }

        // Read MIFARE Access Conditions.
        val acMatrix = readACMatrix(sector) ?: return -1
        val isKeyBReadable = Common.isKeyBReadable(
            acMatrix[0][3], acMatrix[1][3], acMatrix[2][3])

        // Check for restore permission on block.
        val acBits = acBitsForBlock(sector, block)
        return Common.getOperationRequirements(
            acMatrix[0][acBits], acMatrix[1][acBits], acMatrix[2][acBits],
            Operation.DecTransRest, false, isKeyBReadable)
    }

    /**
     * Read the Access Conditions of the sector trailer of an
     * (authenticated) sector.
     * @param sector The sector.
     * @return The Access Condition matrix (see [Common.acBytesToACMatrix]) or
     * null if the sector trailer could not be read or the ACs are incorrect.
     */
    private fun readACMatrix(sector: Int): Array<ByteArray>? {
        val acBlock = mMFC.sectorToBlock(sector) + mMFC.getBlockCountInSector(sector) - 1
        val trailer = try {
            mMFC.readBlock(acBlock)
        } catch (e: Exception) {
            return null
        }
        // mMFC.readBlock(i) must return 16 bytes or throw an error.
        // At least this is what the documentation says.
        // On Samsung's Galaxy S5 and Sony's Xperia Z2 however, it
        // sometimes returns < 16 bytes for unknown reasons.
        // Update: Aaand sometimes it returns more than 16 bytes...
        // The appended byte(s) are 0x00.
        if (trailer.size < 16) {
            return null
        }
        return Common.acBytesToACMatrix(trailer.copyOfRange(6, 9))
    }

    /**
     * Set the key files for [buildNextKeyMapPart].
     * Key duplicates from the key file will be removed.
     * @param keyFiles One or more key files.
     * These files are simple text files with one key
     * per line. Empty lines and lines STARTING with "#"
     * will not be interpreted.
     * @param context The context in which the possible "Out of memory"-Toast
     * will be shown.
     * @return Number of keys loaded. -1 on error.
     */
    fun setKeyFile(keyFiles: Array<File>?, context: Context?): Int {
        if (keyFiles.isNullOrEmpty() || context == null) {
            return -1
        }
        val keyRegex = Regex("[0-9A-Fa-f]{12}")
        val keys = HashSet<String>()
        for (file in keyFiles) {
            val lines = Common.readFileLineByLine(file, false, context) ?: continue
            for (line in lines) {
                if (line.matches(keyRegex)) {
                    try {
                        keys.add(line)
                    } catch (e: OutOfMemoryError) {
                        // Error. Too many keys (out of memory).
                        Toast.makeText(context, R.string.info_too_many_keys,
                            Toast.LENGTH_LONG).show()
                        return -1
                    }
                }
            }
        }
        if (keys.isEmpty()) {
            return 0
        }
        mHasAllZeroKey = keys.contains("000000000000")
        val keysWithOrder = ArrayList(keys)
        if (mHasAllZeroKey) {
            // NOTE: The all-F key has to be tested always first if there
            // is an all-0 key in the key file, because of a bug in
            // some tags and/or devices.
            // https://github.com/ikarus23/MifareClassicTool/issues/66
            keysWithOrder.remove(DEFAULT_KEY)
            keysWithOrder.add(0, DEFAULT_KEY)
        }
        mKeysWithOrder = keysWithOrder
        return keys.size
    }

    /**
     * Set the mapping range for [buildNextKeyMapPart].
     * @param firstSector Index of the first sector of the key map.
     * @param lastSector Index of the last sector of the key map.
     * @return True if range parameters were correct. False otherwise.
     */
    fun setMappingRange(firstSector: Int, lastSector: Int): Boolean {
        if (firstSector < 0 || lastSector >= sectorCount || firstSector > lastSector) {
            return false
        }
        mFirstSector = firstSector
        mLastSector = lastSector
        // Init. status of buildNextKeyMapPart to create a new key map.
        mKeyMapStatus = lastSector + 1
        return true
    }

    /**
     * Write a prepared value block to a staging block (normal write),
     * then RESTORE from staging into the temp transfer buffer,
     * then TRANSFER to the destination value block.
     * Finally, restore the original content of the staging block.
     *
     * @return
     * - 0 on success.
     * - 1 if writing to sector trailers or the manufacturer block.
     * - 2 if a block index is not inside its sector.
     * - -1 on auth/IO errors.
     */
    fun valueTransferRestore(
            stageSector: Int, stageBlock: Int, destSector: Int, destBlock: Int,
            valueBlock16: ByteArray,
            keyStage: ByteArray, useKeyBStage: Boolean,
            keyDest: ByteArray, useKeyBDest: Boolean): Int {
        try {
            if (!isConnected()) {
                mMFC.connect()
            }

            // Block numbers validation.
            val stageBlocks = mMFC.getBlockCountInSector(stageSector)
            val destBlocks = mMFC.getBlockCountInSector(destSector)
            if (stageBlock !in 0 until stageBlocks || destBlock !in 0 until destBlocks) {
                return 2
            }

            // Safety against writing to trailer and manufacturer block.
            if (stageBlock == stageBlocks - 1 || (stageSector == 0 && stageBlock == 0)
                    || destBlock == destBlocks - 1 || (destSector == 0 && destBlock == 0)) {
                return 1
            }

            val stageAbs = mMFC.sectorToBlock(stageSector) + stageBlock
            val destAbs = mMFC.sectorToBlock(destSector) + destBlock

            if (!authenticateDirect(stageSector, keyStage, useKeyBStage)) {
                return -1
            }

            // Save original content, from the staging block.
            val original = mMFC.readBlock(stageAbs)

            // Write the prepared value block in correct format.
            mMFC.writeBlock(stageAbs, valueBlock16)

            // Perform a RESTORE on staging block.
            mMFC.restore(stageAbs)

            if (!authenticateDirect(destSector, keyDest, useKeyBDest)) {
                return -1
            }

            // Perform a TRANSFER on the destination block.
            mMFC.transfer(destAbs)

            // Write the original content back to the staging block.
            if (stageSector != destSector
                    && !authenticateDirect(stageSector, keyStage, useKeyBStage)) {
                return -1
            }
            mMFC.writeBlock(stageAbs, original)

            return 0
        } catch (e: Exception) {
            return -1
        } finally {
            try {
                mMFC.close()
            } catch (ignored: Exception) {
            }
        }
    }

    /**
     * Authenticate with a sector once (without the retry option).
     * @param sectorIndex The sector with which to authenticate.
     * @param key Key for the authentication.
     * @param useAsKeyB If true, key will be treated as key B
     * for authentication.
     * @return True if authentication was successful. False otherwise.
     * @throws IOException If the tag was lost or another error occurred.
     */
    @Throws(IOException::class)
    private fun authenticateDirect(sectorIndex: Int, key: ByteArray,
                                   useAsKeyB: Boolean): Boolean {
        return if (useAsKeyB) {
            mMFC.authenticateSectorWithKeyB(sectorIndex, key)
        } else {
            mMFC.authenticateSectorWithKeyA(sectorIndex, key)
        }
    }

    // TODO: Make this a function with three return values.
    // 0 = Auth. successful.
    // 1 = Auth. not successful.
    // 2 = Error. Most likely tag lost.
    // Once done, update the code of buildNextKeyMapPart().
    /**
     * Authenticate with given sector of the tag.
     * @param sectorIndex The sector with which to authenticate.
     * @param key Key for the authentication.
     * @param useAsKeyB If true, key will be treated as key B
     * for authentication.
     * @return True if authentication was successful. False otherwise.
     */
    private fun authenticate(sectorIndex: Int, key: ByteArray?, useAsKeyB: Boolean): Boolean {
        if (key == null) {
            return false
        }
        // Fetch the retry authentication option. Some tags and
        // devices have strange issues and need a retry in order to work...
        // Info: https://github.com/ikarus23/MifareClassicTool/issues/134
        // and https://github.com/ikarus23/MifareClassicTool/issues/106
        val prefs = Common.getPreferences()
        val retryAuth = prefs.getBoolean(Preference.UseRetryAuthentication.toString(), false)
        val retryCount = prefs.getInt(Preference.RetryAuthenticationCount.toString(), 1)
        repeat(retryCount + 1) {
            val authenticated = try {
                authenticateDirect(sectorIndex, key, useAsKeyB)
            } catch (e: Exception) {
                // IOException, ArrayIndexOutOfBoundsException or SecurityException.
                Log.d(LOG_TAG, "Error authenticating with tag.")
                return false
            }
            // Retry?
            if (authenticated || !retryAuth) {
                return authenticated
            }
        }
        return false
    }

    /**
     * Check if key B is readable.
     * Key B is readable for the following configurations:
     * - C1 = 0, C2 = 0, C3 = 0
     * - C1 = 0, C2 = 0, C3 = 1
     * - C1 = 0, C2 = 1, C3 = 0
     * @param ac The access conditions (4 bytes).
     * @return True if key B is readable. False otherwise.
     */
    private fun isKeyBReadable(ac: ByteArray?): Boolean {
        if (ac == null) {
            return false
        }
        val c1 = (ac[1].toInt() and 0x80) ushr 7
        val c2 = (ac[2].toInt() and 0x08) ushr 3
        val c3 = (ac[2].toInt() and 0x80) ushr 7
        return Common.isKeyBReadable(c1.toByte(), c2.toByte(), c3.toByte())
    }

    /**
     * Get the key map built from [buildNextKeyMapPart] with
     * the given key file ([setKeyFile]). If you want a
     * full key map, you have to call [buildNextKeyMapPart] as
     * often as there are sectors on the tag
     * (See [sectorCount]).
     * @return A Key-Value Pair. Keys are the sector numbers,
     * values are the MIFARE keys.
     * The MIFARE keys are 2D arrays with key type (first dimension, 0-1,
     * 0 = KeyA / 1 = KeyB) and key (second dimension, 0-6). If a key is "null"
     * it means that the key A or B (depending in the first dimension) could not
     * be found.
     * @see sectorCount
     * @see buildNextKeyMapPart
     */
    fun getKeyMap(): SparseArray<Array<ByteArray?>>? = mKeyMap

    /**
     * The size of the MIFARE Classic tag in bytes.
     * (e.g. MIFARE Classic 1k = 1024)
     */
    val size: Int
        get() = mMFC.size

    /**
     * The sector count of the MIFARE Classic tag.
     * If the user set a custom sector count, this one will be returned.
     */
    val sectorCount: Int
        get() {
            val prefs = Common.getPreferences()
            if (prefs.getBoolean(Preference.UseCustomSectorCount.toString(), false)) {
                return prefs.getInt(Preference.CustomSectorCount.toString(), 16)
            }
            return mMFC.sectorCount
        }

    /**
     * Return the block count in a specific sector.
     * @param sectorIndex Index of a sector.
     * @return Block count in given sector.
     */
    fun getBlockCountInSector(sectorIndex: Int): Int {
        return mMFC.getBlockCountInSector(sectorIndex)
    }

    /**
     * Check if the reader is connected to the tag.
     * This is NOT an indicator that the tag is in range.
     * @return True if the reader is connected. False otherwise.
     */
    fun isConnected(): Boolean {
        return try {
            mMFC.isConnected
        } catch (ex: RuntimeException) {
            false
        }
    }

    /**
     * Check if the reader is connected, but the tag is lost
     * (not in range anymore).
     * @return True if tag is lost. False otherwise.
     */
    fun isConnectedButTagLost(): Boolean {
        if (isConnected()) {
            try {
                mMFC.readBlock(0)
            } catch (e: IOException) {
                return true
            }
        }
        return false
    }

    /**
     * Connect the reader to the tag. If the reader is already connected the
     * "connect" will be skipped. If "connect" will block for more than 500ms
     * then connecting will be aborted.
     * @throws Exception Something went wrong while connecting to the tag.
     */
    @Throws(Exception::class)
    fun connect() {
        // Do not connect if already connected.
        if (isConnected()) {
            return
        }

        // Connect in a worker thread. (connect() might be blocking).
        val error = AtomicBoolean(false)
        val t = Thread {
            try {
                mMFC.connect()
            } catch (ex: IOException) {
                error.set(true)
            } catch (ex: RuntimeException) {
                // The SecurityException (RuntimeException subclass) is thrown
                // when an old stored Tag object is used.
                // It would be best to change the workflow/logic of this app.
                // https://stackoverflow.com/questions/75695662/securityexception-while-ndef-connect-on-android-13
                // https://issuetracker.google.com/issues/272552420
                // https://github.com/status-im/status-mobile/issues/14815
                error.set(true)
            }
        }
        t.start()

        // Wait for the connection (max 500millis).
        try {
            t.join(500)
        } catch (ex: InterruptedException) {
            error.set(true)
        }

        // If there was an error log it and throw an exception.
        if (error.get()) {
            Log.d(LOG_TAG, "Error while connecting to tag.")
            throw Exception("Error while connecting to tag.")
        }
    }

    /**
     * Close the connection between reader and tag.
     */
    fun close() {
        try {
            mMFC.close()
        } catch (ex: IOException) {
            // See connect()
            Log.d(LOG_TAG, "Error on closing tag.")
        } catch (ex: RuntimeException) {
            Log.d(LOG_TAG, "Error on closing tag.")
        }
    }

    companion object {

        private const val LOG_TAG = "MCReader"

        /**
         * Placeholder for not found keys.
         */
        const val NO_KEY = "------------"

        /**
         * Placeholder for unreadable blocks.
         */
        const val NO_DATA = "--------------------------------"

        /**
         * Default key of MIFARE Classic tags.
         */
        const val DEFAULT_KEY = "FFFFFFFFFFFF"

        /**
         * Get new instance of [MCReader].
         * If the tag is "null" or if it is not a MIFARE Classic tag, "null"
         * will be returned.
         * @param tag The tag to operate on.
         * @return [MCReader] object or "null" if tag is "null" or tag is
         * not MIFARE Classic.
         */
        fun get(tag: Tag?): MCReader? {
            if (tag == null) {
                return null
            }
            val mfc = try {
                MifareClassic.get(tag)
            } catch (ex: RuntimeException) {
                // Should not happen. However, it did happen for OnePlus5T
                // user according to Google Play crash reports.
                Log.e(LOG_TAG, "Could not create MIFARE Classic reader for the "
                        + "provided tag.")
                null
            } ?: return null
            return MCReader(mfc)
        }

        /**
         * Return the sector that contains a given block.
         * (Taken from https://android.googlesource.com/platform/frameworks/base/+/master/core/java/android/nfc/tech/MifareClassic.java)
         * @param blockIndex index of block to lookup, starting from 0
         * @return sector index that contains the block
         */
        fun blockToSector(blockIndex: Int): Int {
            if (blockIndex < 0 || blockIndex >= 256) {
                throw IndexOutOfBoundsException("Block out of bounds: $blockIndex")
            }
            return if (blockIndex < 32 * 4) {
                blockIndex / 4
            } else {
                32 + (blockIndex - 32 * 4) / 16
            }
        }

        /**
         * Check if a block is the sector trailer of its sector.
         * @param sector The sector.
         * @param block The block inside the sector.
         * @return True if it is a sector trailer. False otherwise.
         */
        private fun isSectorTrailer(sector: Int, block: Int): Boolean {
            return (block == 3 && sector <= 31) || (block == 15 && sector >= 32)
        }

        /**
         * Get the index of the access condition bits for a data block.
         * Sectors 32-39 of MIFARE Classic 4k tags have 15 data blocks, which
         * share the access conditions of 3 block groups.
         * @param sector The sector.
         * @param block The data block inside the sector.
         * @return The index (0-2) of the access condition bits.
         */
        private fun acBitsForBlock(sector: Int, block: Int): Int {
            if (sector < 32) {
                return block
            }
            return when (block) {
                in 0..4 -> 0
                in 5..9 -> 1
                in 10..14 -> 2
                else -> block
            }
        }
    }
}
