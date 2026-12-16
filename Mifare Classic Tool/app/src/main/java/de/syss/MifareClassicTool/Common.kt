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

import android.app.Activity
import android.app.ActivityManager
import android.app.Application
import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.MifareClassic
import android.nfc.tech.NfcA
import android.os.Build
import android.provider.OpenableColumns
import android.util.Log
import android.util.SparseArray
import android.util.TypedValue
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.preference.PreferenceManager
import de.syss.MifareClassicTool.Activities.Preferences.Preference
import java.io.BufferedReader
import java.io.File
import java.io.FileReader
import java.io.FileWriter
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.io.InputStreamReader
import java.math.BigInteger
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale


/**
 * Common functions and variables for all Activities.
 * @author Gerhard Klostermeier
 */
class Common : Application() {

    /**
     * Possible operations the on a MIFARE Classic Tag.
     */
    enum class Operation {
        Read, Write, Increment, DecTransRest, ReadKeyA, ReadKeyB, ReadAC,
        WriteKeyA, WriteKeyB, WriteAC
    }

    /**
     * Initialize the [mAppContext] with the application context.
     * Some functions depend on this context.
     */
    override fun onCreate() {
        super.onCreate()
        mAppContext = applicationContext
        mVersionCode = getOwnPackageInfo()?.versionName
        if (mVersionCode == null) {
            Log.d(LOG_TAG, "Version not found.")
        }
    }

    companion object {

        /**
         * True if this is the donate version of MCT.
         */
        const val IS_DONATE_VERSION = false

        /**
         * The directory name of the root directory of this app.
         */
        const val HOME_DIR = "/MifareClassicTool"

        /**
         * The directory name of the key files directory.
         * (sub directory of [HOME_DIR].)
         */
        const val KEYS_DIR = "key-files"

        /**
         * The directory name of the dump files directory.
         * (sub directory of [HOME_DIR].)
         */
        const val DUMPS_DIR = "dump-files"

        /**
         * The directory name of the folder where temporary files are
         * stored. The directory will be cleaned during the creation of
         * the main activity
         * ([de.syss.MifareClassicTool.Activities.MainMenu]).
         * (sub directory of [HOME_DIR].)
         */
        const val TMP_DIR = "tmp"

        /**
         * This file contains some standard MIFARE keys.
         * - 0xFFFFFFFFFFFF - Un-formatted, factory fresh tags.
         * - 0xA0A1A2A3A4A5 - First sector of the tag (MIFARE MAD).
         * - 0xD3F7D3F7D3F7 - NDEF formatted tags.
         */
        const val STD_KEYS = "std.keys"

        /**
         * Keys taken from SLURP by Anders Sundman anders@4zm.org
         * the proxmark3 repositories and a short google search.
         * https://github.com/4ZM/slurp/blob/master/res/xml/mifare_default_keys.xml
         * https://github.com/RfidResearchGroup/proxmark3
         * https://github.com/Proxmark/proxmark3
         */
        const val STD_KEYS_EXTENDED = "extended-std.keys"

        /**
         * Keys from the extended-std.keys file which are known to work on hotel cards.
         */
        const val STD_HOTEL_KEYS = "hotel-std.keys"

        /**
         * Log file with UIDs which have been discovered in the past.
         */
        const val UID_LOG_FILE = "uid-log-file.txt"

        /**
         * Package name of the "External NFC" app.
         */
        private const val EXTERNAL_NFC_PACKAGE = "eu.dedb.nfc.service"

        private const val LOG_TAG = "Common"

        private val HEX_REGEX = Regex("[0-9A-Fa-f]+")

        /**
         * The last detected tag.
         * Set by [treatAsNewTag].
         */
        private var mTag: Tag? = null

        /**
         * The last detected UID.
         * Set by [treatAsNewTag].
         */
        private var mUID: ByteArray? = null

        /**
         * Just a global storage to save key maps generated by
         * [de.syss.MifareClassicTool.Activities.KeyMapCreator].
         * @see MCReader.getKeyMap
         */
        private var mKeyMap: SparseArray<Array<ByteArray?>>? = null

        /**
         * Global storage for the point where
         * [de.syss.MifareClassicTool.Activities.KeyMapCreator] started to
         * create a key map.
         * @see MCReader.getKeyMap
         */
        private var mKeyMapFrom = -1

        /**
         * Global storage for the point where
         * [de.syss.MifareClassicTool.Activities.KeyMapCreator] ended to
         * create a key map.
         * @see MCReader.getKeyMap
         */
        private var mKeyMapTo = -1

        /**
         * The version code from the Android manifest.
         */
        private var mVersionCode: String? = null

        /**
         * If NFC is disabled and the user chose to use MCT in editor only mode,
         * the choice is remembered here.
         */
        private var mUseAsEditorOnly = false

        /**
         * 1 if the device does support MIFARE Classic. -1 if it doesn't support
         * it. 0 if the support check was not yet performed.
         * Checking for MIFARE Classic support is really expensive. Therefore
         * remember the result here.
         */
        private var mHasMifareClassicSupport = 0

        /**
         * The component name of the activity that is in foreground and
         * should receive the new detected tag object by an external reader.
         */
        private var mPendingComponentName: ComponentName? = null

        private var mNfcAdapter: NfcAdapter? = null
        private lateinit var mAppContext: Context

// ############################################################################

        /**
         * Get the package information of this app.
         * @param flags Package manager flags.
         * @return The package information or null if not found.
         */
        private fun getOwnPackageInfo(flags: Int = 0): PackageInfo? {
            return getPackageInfo(mAppContext.packageName, flags, mAppContext)
        }

        /**
         * Get the package information of an app.
         * @param packageName The package name of the app.
         * @param flags Package manager flags.
         * @param context The context for the package manager.
         * @return The package information or null if not found.
         */
        private fun getPackageInfo(packageName: String, flags: Int,
                                   context: Context): PackageInfo? {
            val pm = context.packageManager
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageInfo(packageName,
                        PackageManager.PackageInfoFlags.of(flags.toLong()))
                } else {
                    pm.getPackageInfo(packageName, flags)
                }
            } catch (e: Exception) {
                // Should only throw PackageManager.NameNotFoundException, but
                // might throw TransactionTooLargeException in some cases...
                null
            }
        }

        /**
         * Show a long Toast message.
         * @param context The context in which the Toast will be shown.
         * @param message The message to show.
         */
        private fun toast(context: Context, @StringRes message: Int) {
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }

        /**
         * Check if a string is pure hex (0-9, A-F, a-f) and has an even length.
         * @param hex The string to check.
         * @return True if the string is hex. False otherwise.
         */
        private fun isHexString(hex: String?): Boolean {
            return hex != null && hex.length % 2 == 0 && hex.matches(HEX_REGEX)
        }

        /**
         * Check if this is the first installation of this app or just an update.
         * @return True if app was not installed before. False otherwise.
         */
        fun isFirstInstall(): Boolean {
            val info = getOwnPackageInfo() ?: return true
            return info.firstInstallTime == info.lastUpdateTime
        }

        /**
         * Create a File object with a path that consists of the apps file
         * directory, the [HOME_DIR] and the relative path.
         * @param relativePath The relative path that gets appended to the
         * base path.
         * @return A File object with the absolute path of app file directory +
         * [HOME_DIR] + relativePath.
         * @see Context.getFilesDir
         */
        fun getFile(relativePath: String): File {
            return File("${mAppContext.filesDir}$HOME_DIR/$relativePath")
        }

        /**
         * Read a file line by line. The file should be a simple text file.
         * Empty lines will not be read.
         * @param file The file to read.
         * @param readAll If true, comments and empty lines will be read too.
         * @param context The context in which the possible "Out of memory"-Toast
         * will be shown.
         * @return Array of strings representing the lines of the file.
         * If the file is empty or an error occurs "null" will be returned.
         */
        fun readFileLineByLine(file: File?, readAll: Boolean,
                               context: Context): Array<String>? {
            if (file == null || !file.exists()) {
                return null
            }
            return try {
                BufferedReader(FileReader(file)).use {
                    readLineByLine(it, readAll, context)
                }
            } catch (e: IOException) {
                Log.e(LOG_TAG, "Error while reading file.", e)
                null
            }
        }

        /**
         * Read the URI source line by line.
         * @param uri The URI to read from.
         * @param readAll If true, comments and empty lines will be read too.
         * @param context The context for the content resolver and in which
         * error/info Toasts are shown.
         * @return The content of the URI, each line representing an array item
         * or null in case of an read error.
         * @see readLineByLine
         */
        fun readUriLineByLine(uri: Uri?, readAll: Boolean,
                              context: Context?): Array<String>? {
            if (uri == null || context == null) {
                return null
            }
            val contentStream = openUri(uri, context) ?: return null
            return try {
                BufferedReader(InputStreamReader(contentStream)).use {
                    readLineByLine(it, readAll, context)
                }
            } catch (e: IOException) {
                Log.e(LOG_TAG, "Error while reading file.", e)
                null
            }
        }

        /**
         * Read the URI as raw bytes.
         * @param uri The URI to read from.
         * @param context The context for the content resolver.
         * @return The content of the URI as raw bytes or null in case of
         * an read error.
         */
        fun readUriRaw(uri: Uri?, context: Context?): ByteArray? {
            if (uri == null || context == null) {
                return null
            }
            val contentStream = openUri(uri, context) ?: return null
            return try {
                contentStream.use { it.readBytes() }
            } catch (e: IOException) {
                Log.e(LOG_TAG, "Error while reading from file.", e)
                null
            }
        }

        /**
         * Open an input stream for the URI.
         * @param uri The URI to open.
         * @param context The context for the content resolver.
         * @return The input stream or null if the URI could not be opened.
         */
        private fun openUri(uri: Uri, context: Context): InputStream? {
            return try {
                context.contentResolver.openInputStream(uri)
            } catch (ex: FileNotFoundException) {
                null
            } catch (ex: SecurityException) {
                null
            }
        }

        /**
         * Read a as BufferedReader line by line with some exceptions.
         * Empty lines and leading/tailing whitespaces will be ignored.
         * @param reader The reader object initialized with a file (data).
         * @param readAll If true, comments and empty lines will be read too.
         * @param context The Context in which error Toasts will be shown.
         * @return The content with each line representing an array item
         * or null in case of an read error.
         */
        private fun readLineByLine(reader: BufferedReader, readAll: Boolean,
                                   context: Context): Array<String>? {
            val lines = ArrayList<String>()
            try {
                while (true) {
                    // Ignore leading/tailing whitespaces of line.
                    var line = reader.readLine()?.trim() ?: break
                    // Remove comments if readAll is false.
                    if (!readAll) {
                        if (line.startsWith("#") || line.isEmpty()) {
                            continue
                        }
                        // Look for content (ignore the comment) and ignore
                        // leading/tailing whitespaces of content.
                        line = line.split("#")[0].trim()
                    }
                    try {
                        lines.add(line)
                    } catch (e: OutOfMemoryError) {
                        // Error. File is too big
                        // (too many lines, out of memory).
                        toast(context, R.string.info_file_too_big)
                        return null
                    }
                }
            } catch (ex: IOException) {
                Log.e(LOG_TAG, "Error while reading from file.", ex)
                return null
            }
            return if (lines.isEmpty()) arrayOf("") else lines.toTypedArray()
        }

        /**
         * Get the file name from an URI object.
         * Taken from https://stackoverflow.com/a/25005243
         * @param uri The URI to get the file name from,
         * @param context The Context for the content resolver.
         * @return The file name of the URI object.
         */
        fun getFileName(uri: Uri, context: Context): String? {
            if (uri.scheme == "content") {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) {
                            cursor.getString(index)?.let { return it }
                        }
                    }
                }
            }
            return uri.path?.substringAfterLast('/')
        }

        /**
         * Append an array of strings (each field is one line) to a given file.
         * @param file The file to write to.
         * @param lines The lines to save.
         * @param comment If true, add a comment before the appended section.
         * @return True if file writing was successful. False otherwise.
         */
        fun saveFileAppend(file: File?, lines: Array<String>?,
                           comment: Boolean): Boolean {
            if (comment && lines != null) {
                // Append to a existing file.
                val withComment = arrayOf("", "", "# Append #######################", "") + lines
                return saveFile(file, withComment, true)
            }
            return saveFile(file, lines, true)
        }

        /**
         * Write an array of strings (each field is one line) to a given file.
         * @param file The file to write to.
         * @param lines The lines to save.
         * @param append Append to file (instead of replacing its content).
         * @return True if file writing was successful. False otherwise or if
         * parameters were wrong (e.g. null).
         */
        fun saveFile(file: File?, lines: Array<String>?, append: Boolean): Boolean {
            if (file == null || lines.isNullOrEmpty()) {
                return false
            }
            return try {
                FileWriter(file, append).buffered().use { bw ->
                    // Add new line before appending.
                    if (append) {
                        bw.newLine()
                    }
                    lines.forEachIndexed { i, line ->
                        if (i > 0) {
                            bw.newLine()
                        }
                        bw.write(line)
                    }
                }
                true
            } catch (ex: IOException) {
                Log.e(LOG_TAG, "Error while writing to '${file.name}' file.", ex)
                false
            }
        }

        /**
         * Write text lines to a given content URI.
         * @param contentUri The content URI to write to.
         * @param lines The text lines to save.
         * @param context The context for the ContentProvider.
         * @return True if file writing was successful. False otherwise.
         */
        fun saveFile(contentUri: Uri?, lines: Array<String>?, context: Context?): Boolean {
            if (contentUri == null || lines.isNullOrEmpty() || context == null) {
                return false
            }
            val bytes = lines.joinToString(System.lineSeparator()).toByteArray()
            return saveFile(contentUri, bytes, context)
        }

        /**
         * Write an array of bytes (raw data) to a given content URI.
         * @param contentUri The content URI to write to.
         * @param bytes The bytes to save.
         * @param context The context for the ContentProvider.
         * @return True if file writing was successful. False otherwise.
         */
        fun saveFile(contentUri: Uri?, bytes: ByteArray?, context: Context?): Boolean {
            if (contentUri == null || bytes == null || bytes.isEmpty() || context == null) {
                return false
            }
            return try {
                context.contentResolver.openOutputStream(contentUri, "rw")?.use {
                    it.write(bytes)
                    it.flush()
                }
                true
            } catch (ex: IOException) {
                // FileNotFoundException is a subclass of IOException.
                false
            }
        }

        /**
         * Get the shared preferences with application context for saving
         * and loading ("global") values.
         * @return The shared preferences object with application context.
         */
        fun getPreferences(): SharedPreferences {
            return PreferenceManager.getDefaultSharedPreferences(mAppContext)
        }

        /**
         * Enables the NFC foreground dispatch system for the given Activity.
         * @param targetActivity The Activity that is in foreground and wants to
         * have NFC Intents.
         * @see disableNfcForegroundDispatch
         */
        fun enableNfcForegroundDispatch(targetActivity: Activity) {
            val adapter = mNfcAdapter ?: return
            if (!adapter.isEnabled) {
                return
            }
            val intent = Intent(targetActivity, targetActivity.javaClass)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val pendingIntent = PendingIntent.getActivity(
                targetActivity, 0, intent, PendingIntent.FLAG_MUTABLE)
            try {
                adapter.enableForegroundDispatch(targetActivity, pendingIntent,
                    null, arrayOf(arrayOf(NfcA::class.java.name)))
            } catch (ex: IllegalStateException) {
                Log.d(LOG_TAG, "Error: Could not enable the NFC foreground " +
                        "dispatch system. The activity was not in foreground.")
            } catch (ex: SecurityException) {
                Log.d(LOG_TAG, "Error: Could not enable the NFC foreground " +
                        "dispatch system. The activity was not in foreground.")
            }
        }

        /**
         * Disable the NFC foreground dispatch system for the given Activity.
         * @param targetActivity An Activity that is in foreground and has
         * NFC foreground dispatch system enabled.
         * @see enableNfcForegroundDispatch
         */
        fun disableNfcForegroundDispatch(targetActivity: Activity) {
            val adapter = mNfcAdapter ?: return
            if (!adapter.isEnabled) {
                return
            }
            try {
                adapter.disableForegroundDispatch(targetActivity)
            } catch (ex: IllegalStateException) {
                Log.d(LOG_TAG, "Error: Could not disable the NFC foreground " +
                        "dispatch system. The activity was not in foreground.")
            }
        }

        /**
         * Log the UID to a file. This is called by [treatAsNewTag]
         * and needed for the [de.syss.MifareClassicTool.Activities.UidLogTool].
         * @param uid The UID to append to the log file.
         * @see UID_LOG_FILE
         */
        fun logUid(uid: String) {
            val log = File(mAppContext.filesDir, HOME_DIR + File.separator + UID_LOG_FILE)
            val date = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss",
                Locale.getDefault()).format(Date())
            saveFile(log, arrayOf("$date: $uid"), true)
        }

        /**
         * For Activities which want to treat new Intents as Intents with a new
         * Tag attached. If the given Intent has a Tag extra, [mTag]
         * as well as [mUID] will be updated. The UID will be logged using
         * [logUid]. A Toast message will be shown in the
         * Context of the calling Activity. This method will also check if the
         * device/tag supports MIFARE Classic (see return values and
         * [checkMifareClassicSupport]).
         * @param intent The Intent which should be checked for a new Tag.
         * @param context The Context in which the Toast will be shown.
         * @return
         * - 0 - The device/tag supports MIFARE Classic.
         * - -1 - Device does not support MIFARE Classic.
         * - -2 - Tag does not support MIFARE Classic.
         * - -3 - Error (tag or context is null or dead object).
         * - -4 - Wrong Intent (action is not "ACTION_TECH_DISCOVERED").
         * @see checkMifareClassicSupport
         */
        fun treatAsNewTag(intent: Intent, context: Context): Int {
            // Check if Intent has a NFC Tag.
            if (intent.action != NfcAdapter.ACTION_TECH_DISCOVERED) {
                return -4
            }
            val tag: Tag = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
                }
            } catch (ex: RuntimeException) {
                null
            } ?: return -3
            setTag(tag)
            logUid(bytes2Hex(tag.id))

            val isCopyUID = getPreferences().getBoolean(
                Preference.AutoCopyUID.toString(), false)
            if (isCopyUID) {
                val format = getPreferences().getInt(Preference.UIDFormat.toString(), 0)
                val fmtUID = byte2FmtString(tag.id, format)
                // Show Toast with copy message.
                val copied = context.getString(R.string.info_copied_to_clipboard)
                    .lowercase()
                Toast.makeText(context, "UID $copied ($fmtUID)",
                    Toast.LENGTH_SHORT).show()
                copyToClipboard(fmtUID, context, false)
            } else {
                // Show Toast message with UID.
                val newTag = context.getString(R.string.info_new_tag_found)
                Toast.makeText(context, "$newTag (UID: ${bytes2Hex(tag.id)})",
                    Toast.LENGTH_LONG).show()
            }
            return checkMifareClassicSupport(tag, context)
        }

        /**
         * Check if the device supports the MIFARE Classic technology.
         * In order to do so, there is a first check ensure the device actually has
         * a NFC hardware (if not, [mUseAsEditorOnly] is set to true).
         * After this, this function will check if there are files
         * like "/dev/bcm2079x-i2c" or "/system/lib/libnfc-bcrm*". Files like
         * these are indicators for a NFC controller manufactured by Broadcom.
         * Broadcom chips don't support MIFARE Classic.
         * @return True if the device supports MIFARE Classic. False otherwise.
         * @see mHasMifareClassicSupport
         * @see mUseAsEditorOnly
         */
        fun hasMifareClassicSupport(): Boolean {
            if (mHasMifareClassicSupport != 0) {
                return mHasMifareClassicSupport == 1
            }

            // Check if there is any NFC hardware at all.
            if (NfcAdapter.getDefaultAdapter(mAppContext) == null) {
                mUseAsEditorOnly = true
                mHasMifareClassicSupport = -1
                return false
            }

            // Check if there is the NFC device "bcm2079x-i2c".
            // Chips by Broadcom don't support MIFARE Classic.
            // This could fail because on a lot of devices apps don't have
            // the sufficient permissions.
            // Another exception:
            // The Lenovo P2 has a device at "/dev/bcm2079x-i2c" but is still
            // able of reading/writing MIFARE Classic tags. I don't know why...
            // https://github.com/ikarus23/MifareClassicTool/issues/152
            val isLenovoP2 = Build.MANUFACTURER == "LENOVO"
                    && Build.MODEL == "Lenovo P2a42"
            if (!isLenovoP2 && File("/dev/bcm2079x-i2c").exists()) {
                mHasMifareClassicSupport = -1
                return false
            }

            // Check if there is the NFC device "pn544".
            // The PN544 NFC chip is manufactured by NXP.
            // Chips by NXP support MIFARE Classic.
            if (File("/dev/pn544").exists()) {
                mHasMifareClassicSupport = 1
                return true
            }

            // Check if there are NFC libs with "brcm" in their names.
            // "brcm" libs are for devices with Broadcom chips. Broadcom chips
            // don't support MIFARE Classic.
            var libsFolder = File("/system/lib")
            if (!libsFolder.exists()) {
                libsFolder = File("/system/lib64")
            }
            val hasBroadcomLib = libsFolder.listFiles()?.any { lib ->
                lib.isFile
                        && lib.name.startsWith("libnfc")
                        && lib.name.contains("brcm")
                // Add here other non NXP NFC libraries.
            } ?: false
            mHasMifareClassicSupport = if (hasBroadcomLib) -1 else 1
            return !hasBroadcomLib
        }

        /**
         * Check if the tag and the device support the MIFARE Classic technology.
         * @param tag The tag to check.
         * @param context The context of the package manager.
         * @return
         * - 0 - Device and tag support MIFARE Classic.
         * - -1 - Device does not support MIFARE Classic.
         * - -2 - Tag does not support MIFARE Classic.
         * - -3 - Error (tag or context is null).
         */
        fun checkMifareClassicSupport(tag: Tag?, context: Context?): Int {
            if (tag == null || context == null) {
                // Error.
                return -3
            }

            if (MifareClassic::class.java.name in tag.techList) {
                // Device and tag should support MIFARE Classic.
                // But is there something wrong the the tag?
                return try {
                    MifareClassic.get(tag)
                    0
                } catch (ex: RuntimeException) {
                    // Stack incorrectly reported a MifareClassic.
                    // Most likely not a MIFARE Classic tag.
                    // See: https://android.googlesource.com/platform/frameworks/base/+/master/core/java/android/nfc/tech/MifareClassic.java#196
                    -2
                }
            }

            // Check if device does not support MIFARE Classic.
            // For doing so, check if the SAK of the tag indicate that
            // it's a MIFARE Classic tag.
            // See: https://www.nxp.com/docs/en/application-note/AN10833.pdf (page 6)
            val sak = NfcA.get(tag).sak.toInt() and 0xFF
            return when {
                // RFU.
                (sak shr 1 and 1) == 1 -> -2
                // SAK bit 4 = 1?
                // Note: Other SAK bits are irrelevant. Tag is MIFARE Classic compatible.
                // MIFARE Mini
                // MIFARE Classic 1K/2K/4K
                // MIFARE SmartMX 1K/4K
                // MIFARE Plus S 2K/4K SL1
                // MIFARE Plus X 2K/4K SL1
                // MIFARE Plus SE 1K
                // MIFARE Plus EV1 2K/4K SL1
                (sak shr 3 and 1) == 1 -> -1
                // SAK bit 4 = 0
                // Note: Other SAK bits are irrelevant. Tag is *not* MIFARE Classic compatible.
                // Tags like MIFARE Plus in SL2, MIFARE Ultralight, MIFARE DESFire, etc.
                else -> -2
            }
        }

        /**
         * Open another app.
         * @param context current Context, like Activity, App, or Service
         * @param packageName the full package name of the app to open
         * @return true if likely successful, false if unsuccessful
         */
        fun openApp(context: Context, packageName: String): Boolean {
            return try {
                val i = context.packageManager.getLaunchIntentForPackage(packageName)
                    ?: return false
                i.addCategory(Intent.CATEGORY_LAUNCHER)
                context.startActivity(i)
                true
            } catch (e: Exception) {
                false
            }
        }

        /**
         * Check whether the service of the "External NFC" app is running or not.
         * This will only work for Android < 8.
         * @param context The context for the system service.
         * @return
         * - 0 - Service is not running.
         * - 1 - Service is running.
         * - -1 - Can not check because Android version is >= 8.
         */
        fun isExternalNfcServiceRunning(context: Context): Int {
            // getRunningServices() is deprecated since Android 8.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                return -1
            }
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE)
                    as ActivityManager
            @Suppress("DEPRECATION")
            val isRunning = manager.getRunningServices(Int.MAX_VALUE).any {
                it.service.className == "$EXTERNAL_NFC_PACKAGE.NfcService"
            }
            return if (isRunning) 1 else 0
        }

        /**
         * Find out whether the "External NFC" app is installed or not.
         * @param context The context for the package manager.
         * @return True if "External NFC" is installed. False otherwise.
         */
        fun hasExternalNfcInstalled(context: Context): Boolean {
            return isAppInstalled(EXTERNAL_NFC_PACKAGE, context)
        }

        /**
         * Check whether an app is installed or not.
         * @param uri The URI (package name) of the app.
         * @param context The context for the package manager.
         * @return True if the app is installed. False otherwise.
         */
        fun isAppInstalled(uri: String, context: Context): Boolean {
            return getPackageInfo(uri, PackageManager.GET_ACTIVITIES, context) != null
        }

        /**
         * Create a connected [MCReader] if there is a present MIFARE Classic
         * tag. If there is no MIFARE Classic tag an error
         * message will be displayed to the user.
         * @param context The Context in which the error Toast will be shown.
         * @return A connected [MCReader] or "null" if no tag was present.
         */
        fun checkForTagAndCreateReader(context: Context): MCReader? {
            val reader = MCReader.get(mTag)
            if (reader != null) {
                val connected = try {
                    reader.connect()
                    reader.isConnected()
                } catch (e: Exception) {
                    false
                }
                if (connected) {
                    return reader
                }
                reader.close()
            }

            // Error. The tag is gone.
            toast(context, R.string.info_no_tag_found)
            return null
        }

        /**
         * Depending on the provided Access Conditions, this method will return
         * which key is required to achieve the operation ([Operation]).
         * @param c1 Access Condition bit "C1".
         * @param c2 Access Condition bit "C2".
         * @param c3 Access Condition bit "C3".
         * @param op The operation you want to do.
         * @param isSectorTrailer True if it is a Sector Trailer, False otherwise.
         * @param isKeyBReadable True if key B is readable, False otherwise.
         * @return The operation "op" is possible with:
         * - 0 - Never.
         * - 1 - Key A.
         * - 2 - Key B.
         * - 3 - Key A or B.
         * - -1 - Error.
         */
        fun getOperationRequirements(c1: Byte, c2: Byte, c3: Byte, op: Operation,
                                     isSectorTrailer: Boolean,
                                     isKeyBReadable: Boolean): Int {
            val bits = intArrayOf(c1.toInt(), c2.toInt(), c3.toInt())
            // C1, C2 and C3 combined (e.g. 0b100 for C1 = 1, C2 = 0, C3 = 0)
            // or -1 if one of them is not a single bit.
            val acBits = if (bits.all { it == 0 || it == 1 }) {
                (bits[0] shl 2) or (bits[1] shl 1) or bits[2]
            } else {
                -1
            }
            if (isSectorTrailer) {
                // Sector Trailer.
                if (op != Operation.ReadKeyA && op != Operation.ReadKeyB
                        && op != Operation.ReadAC
                        && op != Operation.WriteKeyA
                        && op != Operation.WriteKeyB
                        && op != Operation.WriteAC) {
                    // Error. Sector Trailer but no Sector Trailer permissions.
                    return -1
                }
                return when (acBits) {
                    0b000 -> when (op) {
                        Operation.WriteKeyA, Operation.WriteKeyB,
                        Operation.ReadKeyB, Operation.ReadAC -> 1
                        else -> 0
                    }
                    0b010 -> when (op) {
                        Operation.ReadKeyB, Operation.ReadAC -> 1
                        else -> 0
                    }
                    0b100 -> when (op) {
                        Operation.WriteKeyA, Operation.WriteKeyB -> 2
                        Operation.ReadAC -> 3
                        else -> 0
                    }
                    0b110 -> if (op == Operation.ReadAC) 3 else 0
                    0b001 -> if (op == Operation.ReadKeyA) 0 else 1
                    0b011 -> when (op) {
                        Operation.ReadAC -> 3
                        Operation.ReadKeyA, Operation.ReadKeyB -> 0
                        else -> 2
                    }
                    0b101 -> when (op) {
                        Operation.ReadAC -> 3
                        Operation.WriteAC -> 2
                        else -> 0
                    }
                    0b111 -> if (op == Operation.ReadAC) 3 else 0
                    else -> -1
                }
            }

            // Data Block.
            if (op != Operation.Read && op != Operation.Write
                    && op != Operation.Increment
                    && op != Operation.DecTransRest) {
                // Error. Data block but no data block permissions.
                return -1
            }
            val keyAOrKeyAB = if (isKeyBReadable) 1 else 3
            return when (acBits) {
                0b000 -> keyAOrKeyAB
                0b010 -> if (op == Operation.Read) keyAOrKeyAB else 0
                0b100 -> when (op) {
                    Operation.Read -> keyAOrKeyAB
                    Operation.Write -> 2
                    else -> 0
                }
                0b110 -> when (op) {
                    Operation.Read, Operation.DecTransRest -> keyAOrKeyAB
                    else -> 2
                }
                0b001 -> when (op) {
                    Operation.Read, Operation.DecTransRest -> keyAOrKeyAB
                    else -> 0
                }
                0b011 -> when (op) {
                    Operation.Read, Operation.Write -> 2
                    else -> 0
                }
                0b101 -> if (op == Operation.Read) 2 else 0
                0b111 -> 0
                // Error.
                else -> -1
            }
        }

        /**
         * Check if key B is readable.
         * Key B is readable for the following configurations:
         * - C1 = 0, C2 = 0, C3 = 0
         * - C1 = 0, C2 = 0, C3 = 1
         * - C1 = 0, C2 = 1, C3 = 0
         * @param c1 Access Condition bit "C1" of the Sector Trailer.
         * @param c2 Access Condition bit "C2" of the Sector Trailer.
         * @param c3 Access Condition bit "C3" of the Sector Trailer.
         * @return True if key B is readable. False otherwise.
         */
        fun isKeyBReadable(c1: Byte, c2: Byte, c3: Byte): Boolean {
            return c1.toInt() == 0
                    && ((c2.toInt() == 0 && c3.toInt() == 0)
                    || (c2.toInt() == 1 && c3.toInt() == 0)
                    || (c2.toInt() == 0 && c3.toInt() == 1))
        }

        /**
         * Convert the Access Condition bytes to a matrix containing the
         * resolved C1, C2 and C3 for each block.
         * @param acBytes The Access Condition bytes (3 byte).
         * @return Matrix of access conditions bits (C1-C3) where the first
         * dimension is the "C" parameter (C1-C3, Index 0-2) and the second
         * dimension is the block number (Index 0-3). If the ACs are incorrect
         * null will be returned.
         */
        fun acBytesToACMatrix(acBytes: ByteArray?): Array<ByteArray>? {
            if (acBytes == null || acBytes.size < 3) {
                return null
            }
            val b6 = acBytes[0].toInt() and 0xFF
            val b7 = acBytes[1].toInt() and 0xFF
            val b8 = acBytes[2].toInt() and 0xFF
            // ACs correct?
            // C1 (Byte 7, 4-7) == ~C1 (Byte 6, 0-3) and
            // C2 (Byte 8, 0-3) == ~C2 (Byte 6, 4-7) and
            // C3 (Byte 8, 4-7) == ~C3 (Byte 7, 0-3)
            val inv6 = b6 xor 0xFF
            val inv7 = b7 xor 0xFF
            if ((b7 shr 4) != (inv6 and 0x0F)
                    || (b8 and 0x0F) != (inv6 shr 4)
                    || (b8 shr 4) != (inv7 and 0x0F)) {
                return null
            }
            return arrayOf(
                // C1, Block 0-3
                ByteArray(4) { i -> (b7 shr (4 + i) and 0x01).toByte() },
                // C2, Block 0-3
                ByteArray(4) { i -> (b8 shr i and 0x01).toByte() },
                // C3, Block 0-3
                ByteArray(4) { i -> (b8 shr (4 + i) and 0x01).toByte() })
        }

        /**
         * Convert a matrix with Access Conditions bits into normal 3
         * Access Condition bytes.
         * @param acMatrix Matrix of access conditions bits (C1-C3) where the first
         * dimension is the "C" parameter (C1-C3, Index 0-2) and the second
         * dimension is the block number (Index 0-3).
         * @return The Access Condition bytes (3 byte).
         */
        fun acMatrixToACBytes(acMatrix: Array<ByteArray>?): ByteArray? {
            if (acMatrix == null || acMatrix.size != 3 || acMatrix.any { it.size != 4 }) {
                // Error.
                return null
            }
            var b6 = 0
            var b7 = 0
            var b8 = 0
            for (block in 0 until 4) {
                val c1 = acMatrix[0][block].toInt() and 0x01
                val c2 = acMatrix[1][block].toInt() and 0x01
                val c3 = acMatrix[2][block].toInt() and 0x01
                // Byte 6, Bit 0-3 (~C1) and Bit 4-7 (~C2).
                b6 = b6 or ((c1 xor 1) shl block) or ((c2 xor 1) shl (4 + block))
                // Byte 7, Bit 0-3 (~C3) and Bit 4-7 (C1).
                b7 = b7 or ((c3 xor 1) shl block) or (c1 shl (4 + block))
                // Byte 8, Bit 0-3 (C2) and Bit 4-7 (C3).
                b8 = b8 or (c2 shl block) or (c3 shl (4 + block))
            }
            return byteArrayOf(b6.toByte(), b7.toByte(), b8.toByte())
        }

        /**
         * Check if a (hex) string is pure hex (0-9, A-F, a-f) and 16 byte
         * (32 chars) long. If not show an error Toast in the context.
         * @param hexString The string to check.
         * @param context The Context in which the Toast will be shown.
         * @return True if sting is hex an 16 Bytes long, False otherwise.
         * @see isHex
         */
        fun isHexAnd16Byte(hexString: String?, context: Context): Boolean {
            if (!isHex(hexString, context)) {
                return false
            }
            if (hexString?.length != 32) {
                // Error, not 16 byte (32 chars).
                toast(context, R.string.info_not_16_byte)
                return false
            }
            return true
        }

        /**
         * Check if a (hex) string is pure hex (0-9, A-F, a-f).
         * If not show an error Toast in the context.
         * @param hex The string to check.
         * @param context The Context in which an error Toast will be shown.
         * @return True if string is hex. False otherwise.
         */
        fun isHex(hex: String?, context: Context): Boolean {
            if (!isHexString(hex)) {
                // Error, not hex.
                toast(context, R.string.info_not_hex_data)
                return false
            }
            return true
        }

        /**
         * Check if the given block (hex string) is a value block.
         * NXP has PDFs describing what value blocks are. Google something
         * like "nxp MIFARE classic value block" if you want to have a
         * closer look.
         * @param hexString Block data as hex string.
         * @return True if it is a value block. False otherwise.
         */
        fun isValueBlock(hexString: String?): Boolean {
            val b = hex2Bytes(hexString)
            if (b == null || b.size != 16) {
                return false
            }
            // Google some NXP info PDFs about MIFARE Classic to see how
            // Value Blocks are formatted.
            // For better reading (~ = invert operator):
            // if (b0=b8 and b0=~b4) and (b1=b9 and b9=~b5) ...
            // ... and (b12=b14 and b13=b15 and b12=~b13) then
            val valueOk = (0 until 4).all { i ->
                b[i] == b[i + 8] && invert(b[i]) == b[i + 4]
            }
            val addressOk = b[12] == b[14] && b[13] == b[15] && invert(b[12]) == b[13]
            return valueOk && addressOk
        }

        /**
         * Invert all bits of a byte.
         * @param b The byte to invert.
         * @return The inverted byte.
         */
        private fun invert(b: Byte): Byte = (b.toInt() xor 0xFF).toByte()

        /**
         * Check if all blocks (lines) contain valid data.
         * @param lines Blocks (incl. their sector header, e.g. "+Sector: 1").
         * @param ignoreAsterisk Ignore lines starting with "*" and move on
         * to the next sector (header).
         * @return
         * - 0 - Everything is (most likely) O.K.
         * - 1 - Found a sector that has not 4 or 16 blocks.
         * - 2 - Found a block that has invalid characters (not hex or "-" as
         * marker for no key/no data).
         * - 3 - Found a block that has not 16 bytes (32 chars).
         * - 4 - A sector index is out of range.
         * - 5 - Found two times the same sector number (index).
         * Maybe this is a file containing multiple dumps
         * (the dump editor->save->append function was used).
         * - 6 - There are no lines (lines == null or len(lines) == 0).
         */
        fun isValidDump(lines: Array<String>?, ignoreAsterisk: Boolean): Int {
            if (lines.isNullOrEmpty()) {
                // There are no lines.
                return 6
            }
            val sectorHeader = Regex("^\\+Sector: [0-9]{1,2}$")
            val blockData = Regex("[0-9A-Fa-f-]+")
            val knownSectors = HashSet<Int>()
            var blocksSinceLastSectorHeader = 4
            var is16BlockSector = false
            for (line in lines) {
                if ((!is16BlockSector && blocksSinceLastSectorHeader == 4)
                        || (is16BlockSector && blocksSinceLastSectorHeader == 16)) {
                    // A sector header is expected.
                    if (!line.matches(sectorHeader)) {
                        // Not a valid sector length or not a valid sector header.
                        return 1
                    }
                    val sector = line.substringAfter(": ").toInt()
                    if (sector > 39) {
                        // Sector out of range.
                        return 4
                    }
                    if (!knownSectors.add(sector)) {
                        // Two times the same sector number (index).
                        // Maybe this is a file containing multiple dumps
                        // (the dump editor->save->append function was used).
                        return 5
                    }
                    is16BlockSector = sector >= 32
                    blocksSinceLastSectorHeader = 0
                    continue
                }
                if (line.startsWith("*") && ignoreAsterisk) {
                    // Ignore line and move to the next sector.
                    // (The line was a "No keys found or dead sector" message.)
                    is16BlockSector = false
                    blocksSinceLastSectorHeader = 4
                    continue
                }
                if (!line.matches(blockData)) {
                    // Not pure hex (or NO_DATA).
                    return 2
                }
                if (line.length != 32) {
                    // Not 32 chars per line.
                    return 3
                }
                blocksSinceLastSectorHeader++
            }
            return 0
        }

        /**
         * Check if the user input is a valid key file.
         * Empty lines, leading/tailing whitespaces and comments (marked with #)
         * will be ignored.
         * @param lines Lines of a key file.
         * @return
         * - 0 - All O.K.
         * - 1 - There is no key.
         * - 2 - At least one key has invalid characters (not hex).
         * - 3 - At least one key has not 6 byte (12 chars).
         */
        fun isValidKeyFile(lines: Array<String>?): Int {
            var keyFound = false
            for (rawLine in lines.orEmpty()) {
                // Remove comments.
                if (rawLine.startsWith("#")) {
                    continue
                }
                // Ignore leading/tailing whitespaces.
                val line = rawLine.split("#")[0].trim()
                // Ignore empty lines.
                if (line.isEmpty()) {
                    continue
                }
                // Is hex?
                if (!line.matches(HEX_REGEX)) {
                    return 2
                }
                // Is 6 byte long (12 chars)?
                if (line.length != 12) {
                    return 3
                }
                // At least one key found.
                keyFound = true
            }
            // No key found?
            return if (keyFound) 0 else 1
        }

        /**
         * Show a Toast message with error information according to
         * [isValidDump].
         * @see isValidDump
         */
        fun isValidDumpErrorToast(errorCode: Int, context: Context) {
            val message = when (errorCode) {
                1 -> R.string.info_valid_dump_not_4_or_16_lines
                2 -> R.string.info_valid_dump_not_hex
                3 -> R.string.info_valid_dump_not_16_bytes
                4 -> R.string.info_valid_dump_sector_range
                5 -> R.string.info_valid_dump_double_sector
                6 -> R.string.info_valid_dump_empty_dump
                else -> return
            }
            toast(context, message)
        }

        /**
         * Show a Toast message with error information according to
         * [isValidKeyFile].
         * @return True if all keys were O.K. False otherwise.
         * @see isValidKeyFile
         */
        fun isValidKeyFileErrorToast(errorCode: Int, context: Context): Boolean {
            val message = when (errorCode) {
                0 -> return true
                1 -> R.string.info_valid_keys_no_keys
                2 -> R.string.info_valid_keys_not_hex
                3 -> R.string.info_valid_keys_not_6_byte
                else -> return false
            }
            toast(context, message)
            return false
        }

        /**
         * Check if a block 0 contains valid data. This covers the first and
         * third byte of the UID, the BCC, the ATQA and the SAK value.
         * The rules for these values have been taken from:
         * UID0/UID3/BCC: https://www.nxp.com/docs/en/application-note/AN10927.pdf section 2.x.x
         * ATQA: https://www.nxp.com/docs/en/application-note/AN10833.pdf section 3.1
         * SAK: https://www.nxp.com/docs/en/application-note/AN10834.pdf (page 7)
         * @param block0 Block 0 as hex string.
         * @param uidLen Length of the UID.
         * @param tagSize Size of the tag according to [MifareClassic.getSize]
         * @param skipBccCheck Do not check the BCC.
         * @return True if block 0 is valid. False otherwise.
         */
        fun isValidBlock0(block0: String?, uidLen: Int, tagSize: Int,
                          skipBccCheck: Boolean): Boolean {
            if (block0 == null || block0.length != 32
                    || (uidLen != 4 && uidLen != 7 && uidLen != 10)) {
                return false
            }
            val block = block0.uppercase()
            val byte0 = block.substring(0, 2)
            val sakStart = if (uidLen == 4) uidLen * 2 + 2 else uidLen * 2
            val sak = block.substring(sakStart, sakStart + 2)
            val atqa = block.substring(sakStart + 2, sakStart + 6)
            val isSingleSize = uidLen == 4
            val is1kOr2kOrMini = tagSize == MifareClassic.SIZE_1K
                    || tagSize == MifareClassic.SIZE_2K
                    || tagSize == MifareClassic.SIZE_MINI

            val validUid = if (isSingleSize) {
                // The 5th byte of block 0 should be the BCC.
                (skipBccCheck || isValidBcc(hex2Bytes(block.substring(0, 8))!!,
                        hex2Bytes(block.substring(8, 10))!![0]))
                        // First byte of single size UID must not be 0x88.
                        && byte0 != "88"
                        // First byte of single size UID must not be 0xF8.
                        && byte0 != "F8"
            } else {
                // First byte of double/triple sized UID shall not be 0x81-0xFE.
                val firstByte = byte0.toInt(16)
                (firstByte < 0x81 || firstByte > 0xFE)
                        // First byte of double/triple sized UIDs shall not be 0x00.
                        // ISO14443-3 says it's defined in 7816-6 and 7816-6:2016 has
                        // still 0x00 as "Reserved for future use by ISO/IEC JTC 1/SC 17".
                        && byte0 != "00"
                        // The 3rd byte of a double/triple sized UID shall not be 0x88.
                        && !block.startsWith("88", 4)
            }
            if (!validUid) {
                return false
            }

            // ATQA.
            // Check if there is a special ATQA tied to MIFARE SmartMX or TNP3xxx.
            // If not, check if there is a valid ATQA with respect to the UID length
            // and tag size in use.
            val isSpecialAtqa = atqa.matches(Regex("040[1-9A-F]"))
                    || atqa.matches(Regex("020[1-9A-F]"))
                    || atqa.matches(Regex("480."))
                    || atqa == "010F"
            // Special ATQA values must be SmartMX with MIFARE emulation or TNP3xxx.
            val validAtqa = isSpecialAtqa || when {
                // ATQA must be 0x0400 for a single size UID tag with 320b/1k/2k memory.
                uidLen == 4 && is1kOr2kOrMini -> atqa == "0400"
                // ATQA must be 0x0200 for a single size UID tag with 4k memory.
                uidLen == 4 && tagSize == MifareClassic.SIZE_4K -> atqa == "0200"
                // ATQA must be 0x4400 for a double size UID tag with 320b/1k/2k memory.
                uidLen == 7 && is1kOr2kOrMini -> atqa == "4400"
                // ATQA must be 0x4200 for a double size UID tag with 4k memory.
                uidLen == 7 && tagSize == MifareClassic.SIZE_4K -> atqa == "4200"
                else -> true
            }
            if (!validAtqa) {
                return false
            }

            // SAK.
            // Check if there is a valid MIFARE Classic/SmartMX/Plus SAK.
            val byteSak = sak.toInt(16)
            return when {
                // SAK bit 2 = 1?
                (byteSak shr 1 and 1) == 1 -> false
                // SAK bit 4 = 0?
                (byteSak shr 3 and 1) == 0 -> false
                // SAK bit 5 = 1?
                // MIFARE Classic 2K
                // MIFARE Classic 4K
                // MIFARE SmartMX 4K
                // MIFARE Plus S 4K SL1
                // MIFARE Plus X 4K SL1
                // MIFARE Plus EV1 2K/4K SL1
                (byteSak shr 4 and 1) == 1 -> tagSize == MifareClassic.SIZE_2K
                        || tagSize == MifareClassic.SIZE_4K
                // SAK bit 1 = 1?
                // MIFARE Mini
                (byteSak and 1) == 1 -> tagSize == MifareClassic.SIZE_MINI
                // MIFARE Classic 1k
                // MIFARE SmartMX 1k
                // MIFARE Plus S 2K SL1
                // MIFARE Plus X 2K SL1
                // MIFARE Plus SE 1K
                // MIFARE Plus EV1 2K/4K SL1
                else -> tagSize == MifareClassic.SIZE_2K
                        || tagSize == MifareClassic.SIZE_1K
            }
        }

        /**
         * Reverse a byte Array (e.g. Little Endian -> Big Endian).
         * @param array The array to reverse (in-place).
         */
        fun reverseByteArrayInPlace(array: ByteArray) {
            array.reverse()
        }

        /**
         * Convert byte array to a string of the specified format.
         * Format value corresponds to the pref radio button sequence.
         * @param bytes Bytes to convert.
         * @param fmt Format (0=Hex; 1=DecBE; 2=DecLE).
         * @return The bytes in the specified format.
         */
        fun byte2FmtString(bytes: ByteArray, fmt: Int): String {
            return when (fmt) {
                1 -> hex2DecBE(bytes2Hex(bytes))
                2 -> hex2DecBE(bytes2Hex(bytes.reversedArray()))
                else -> null
            } ?: bytes2Hex(bytes)
        }

        /**
         * Convert a hexadecimal string to a decimal string.
         * @param hex The hexadecimal value to convert.
         * @return String representation of the decimal value of hexString.
         */
        fun hex2DecBE(hex: String?): String? {
            if (hex == null || !isHexString(hex)) {
                return null
            }
            return BigInteger(hex, 16).toString()
        }

        /**
         * Convert a hexadecimal string to a Little Endian decimal string.
         * @param hex The hexadecimal value to convert.
         * @return String representation of the decimal value of hexString.
         */
        fun hex2DecLE(hex: String?): String? {
            if (hex == null || !isHexString(hex)) {
                return null
            }
            return hex2DecBE(reverseHexBytes(hex))
        }

        /**
         * Reverse the byte order (pairs of characters) of a hex string.
         * @param hex The hex string with an even length.
         * @return The hex string with reversed byte order.
         */
        private fun reverseHexBytes(hex: String): String {
            return hex.chunked(2).reversed().joinToString("")
        }

        /**
         * Convert an array of bytes into a string of hex values.
         * @param bytes Bytes to convert.
         * @return The bytes in hex string format.
         */
        fun bytes2Hex(bytes: ByteArray?): String {
            if (bytes == null) {
                return ""
            }
            return buildString(bytes.size * 2) {
                for (b in bytes) {
                    val value = b.toInt() and 0xFF
                    append(Character.toUpperCase(Character.forDigit(value shr 4, 16)))
                    append(Character.toUpperCase(Character.forDigit(value and 0x0F, 16)))
                }
            }
        }

        /**
         * Convert a string of hex data into a byte array.
         * @param hex The hex string to convert
         * @return An array of bytes with the values of the string.
         */
        fun hex2Bytes(hex: String?): ByteArray? {
            if (hex == null || !isHexString(hex)) {
                return null
            }
            return ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }

        /**
         * Convert a hex string to ASCII string.
         * Non printable characters are replaced with ".".
         * @param hex Hex string to convert.
         * @return Converted ASCII string. Null on error.
         */
        fun hex2Ascii(hex: String?): String? {
            val bytes = hex2Bytes(hex) ?: return null
            // Replace non printable ASCII with ".".
            for (i in bytes.indices) {
                if (bytes[i] < 0x20 || bytes[i] == 0x7F.toByte()) {
                    bytes[i] = 0x2E
                }
            }
            return String(bytes, Charsets.US_ASCII)
        }

        /**
         * Convert a ASCII string to a hex string.
         * @param ascii ASCII string to convert.
         * @return Converted hex string.
         */
        fun ascii2Hex(ascii: String?): String? {
            if (ascii.isNullOrEmpty()) {
                return null
            }
            return ascii.map { "%02X".format(it.code) }.joinToString("")
        }

        /**
         * Convert a hex string to a binary string (with leading zeros).
         * @param hex Hex string to convert.
         * @return Converted binary string.
         */
        fun hex2Bin(hex: String?): String? {
            if (hex == null || !isHexString(hex)) {
                return null
            }
            return BigInteger(hex, 16).toString(2).padStart(hex.length * 4, '0')
        }

        /**
         * Convert a binary string to a hex string (with leading zeros).
         * @param bin Binary string to convert. The length must be a
         * multiple of 8.
         * @return Converted hex string.
         */
        fun bin2Hex(bin: String?): String? {
            if (bin == null || bin.length % 8 != 0 || !bin.matches(Regex("[0-1]+"))) {
                return null
            }
            return BigInteger(bin, 2).toString(16).padStart(bin.length / 4, '0')
        }

        /**
         * Convert a decimal string to a hex string.
         * @param dec Decimal string to convert.
         * @return Converted hex string.
         */
        fun decBE2Hex(dec: String?): String? {
            if (dec.isNullOrEmpty() || !dec.matches(Regex("\\d+"))) {
                return null
            }
            val hex = BigInteger(dec).toString(16).uppercase()
            // Pad left with a zero if the hex string has an odd length.
            return if (hex.length % 2 != 0) "0$hex" else hex
        }

        /**
         * Convert a decimal (Little Endian) to a hex string.
         * @param dec Decimal string to convert.
         * @return Converted hex string.
         */
        fun decLE2Hex(dec: String?): String? {
            return decBE2Hex(dec)?.let { reverseHexBytes(it) }
        }

        /**
         * Get the current themes accent color.
         * @param context Context with a theme.
         * @return The accent color of the theme.
         */
        fun getThemeAccentColor(context: Context): Int {
            val value = TypedValue()
            context.theme.resolveAttribute(
                androidx.appcompat.R.attr.colorAccent, value, true)
            return value.data
        }

        /**
         * Copy a text to the Android clipboard.
         * @param text The text that should by stored on the clipboard.
         * @param context Context of the SystemService
         * (and the Toast message that will by shown).
         * @param showMsg Show a "Copied to clipboard" message.
         */
        fun copyToClipboard(text: String, context: Context, showMsg: Boolean) {
            if (text.isEmpty()) {
                return
            }
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                    as ClipboardManager
            clipboard.setPrimaryClip(
                ClipData.newPlainText("MIFARE Classic Tool data", text))
            if (showMsg) {
                Toast.makeText(context, R.string.info_copied_to_clipboard,
                    Toast.LENGTH_SHORT).show()
            }
        }

        /**
         * Get the content of the Android clipboard (if it is plain text).
         * @param context Context of the SystemService
         * @return The content of the Android clipboard. On error
         * (clipboard empty, clipboard content not plain text, etc.) null will
         * be returned.
         */
        fun getFromClipboard(context: Context): String? {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                    as ClipboardManager
            val clip = clipboard.primaryClip ?: return null
            val isPlainText = clipboard.primaryClipDescription
                ?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true
            if (clip.itemCount == 0 || !isPlainText) {
                return null
            }
            return clip.getItemAt(0)?.text?.toString()
        }

        /**
         * Share a file from the "tmp" directory as attachment.
         * @param context The context the FileProvider and the share intent.
         * @param file The file to share (from the "tmp" directory).
         * @see TMP_DIR
         */
        fun shareTextFile(context: Context, file: File) {
            val uri: Uri = try {
                FileProvider.getUriForFile(context,
                    context.packageName + ".fileprovider", file)
            } catch (ex: IllegalArgumentException) {
                Toast.makeText(context, R.string.info_share_error,
                    Toast.LENGTH_SHORT).show()
                return
            }
            val intent = Intent(Intent.ACTION_SEND)
                .setFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_STREAM, uri)
            context.startActivity(Intent.createChooser(intent,
                context.getText(R.string.dialog_share_title)))
        }

        /**
         * Get the current active (last detected) Tag.
         * @return The current active Tag.
         * @see mTag
         */
        fun getTag(): Tag? = mTag

        /**
         * Set the new active Tag (and update [mUID]).
         * @param tag The new Tag.
         * @see mTag
         * @see mUID
         */
        fun setTag(tag: Tag) {
            mTag = tag
            mUID = tag.id
        }

        /**
         * Get the App wide used NFC adapter.
         * @return NFC adapter.
         */
        fun getNfcAdapter(): NfcAdapter? = mNfcAdapter

        /**
         * Set the App wide used NFC adapter.
         * @param nfcAdapter The NFC adapter that should be used.
         */
        fun setNfcAdapter(nfcAdapter: NfcAdapter?) {
            mNfcAdapter = nfcAdapter
        }

        /**
         * Remember the choice whether to use MCT in editor only mode or not.
         * @param value True if the user wants to use MCT in editor only mode.
         */
        fun setUseAsEditorOnly(value: Boolean) {
            mUseAsEditorOnly = value
        }

        /**
         * Get the key map generated by
         * [de.syss.MifareClassicTool.Activities.KeyMapCreator].
         * @return A key map (see [MCReader.getKeyMap]).
         */
        fun getKeyMap(): SparseArray<Array<ByteArray?>>? = mKeyMap

        /**
         * Set [mKeyMapFrom] and [mKeyMapTo].
         * The [de.syss.MifareClassicTool.Activities.KeyMapCreator] will do
         * this for every created key map.
         * @param from [mKeyMapFrom]
         * @param to [mKeyMapTo]
         */
        fun setKeyMapRange(from: Int, to: Int) {
            mKeyMapFrom = from
            mKeyMapTo = to
        }

        /**
         * Get the key map start point.
         * @return [mKeyMapFrom]
         */
        fun getKeyMapRangeFrom(): Int = mKeyMapFrom

        /**
         * Get the key map end point.
         * @return [mKeyMapTo]
         */
        fun getKeyMapRangeTo(): Int = mKeyMapTo

        /**
         * Set the key map.
         * @param value A key map (see [MCReader.getKeyMap]).
         */
        fun setKeyMap(value: SparseArray<Array<ByteArray?>>?) {
            mKeyMap = value
        }

        /**
         * Set the component name of a new pending activity.
         * @param pendingActivity The new pending activities component name.
         * @see mPendingComponentName
         */
        fun setPendingComponentName(pendingActivity: ComponentName?) {
            mPendingComponentName = pendingActivity
        }

        /**
         * Get the component name of the current pending activity.
         * @return The component name of the current pending activity.
         * @see mPendingComponentName
         */
        fun getPendingComponentName(): ComponentName? = mPendingComponentName

        /**
         * Get the UID of the current tag.
         * @return The UID of the current tag.
         * @see mUID
         */
        fun getUID(): ByteArray? = mUID

        /**
         * Check whether the provided BCC is valid for the UID or not. The BCC
         * is the first byte after the UID in the manufacturers block. It
         * is calculated by XOR-ing all bytes of the UID.
         * @param uid The UID to calculate the BCC from.
         * @param bcc The BCC the calculated BCC gets compared with.
         * @return True if the BCC if valid for the UID. False otherwise.
         */
        fun isValidBcc(uid: ByteArray, bcc: Byte): Boolean {
            return calcBcc(uid) == bcc
        }

        /**
         * Calculate the BCC of a 4 byte UID. For tags with a 4 byte UID the
         * BCC is the first byte after the UID in the manufacturers block.
         * It is calculated by XOR-ing the 4 bytes of the UID.
         * @param uid The UID of which the BCC should be calculated.
         * @throws IllegalArgumentException Thrown if the uid parameter
         * has not 4 bytes.
         * @return The BCC of the given UID.
         */
        fun calcBcc(uid: ByteArray): Byte {
            require(uid.size == 4) { "UID length is not 4 bytes." }
            return uid.reduce { bcc, b -> (bcc.toInt() xor b.toInt()).toByte() }
        }

        /**
         * Get the version code.
         * @return The version code.
         */
        fun getVersionCode(): String? = mVersionCode

        /**
         * If NFC is disabled and the user chose to use MCT in editor only mode,
         * this method will return true.
         * @return True if the user wants to use MCT in editor only mode.
         * False otherwise.
         */
        fun useAsEditorOnly(): Boolean = mUseAsEditorOnly
    }
}
