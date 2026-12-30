/*
 * Copyright 2026 Gerhard Klostermeier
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
import android.util.Log
import androidx.core.content.edit
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Install, check and restore the standard key files
 * ([Common.STD_KEYS], [Common.STD_KEYS_EXTENDED] and
 * [Common.STD_HOTEL_KEYS]).
 *
 * For each standard key file, the hash of the version installed last is
 * saved in the preferences. This way it is possible to tell apart a file
 * the user has deleted, a file the user has changed and a file that has
 * to be updated because the app comes with a newer version.
 */
object StdKeyFiles {

    /**
     * Possible states of a standard key file.
     */
    enum class State {
        /** The file is the same as the one that comes with this app. */
        Ok,

        /** The file does not exist (e.g. because the user has deleted it). */
        Missing,

        /** The file exists, but its content is not the standard one. */
        Modified
    }

    private const val PREF_PREFIX = "std_key_file_hash_"

    private const val LOG_TAG = "StdKeyFiles"

    /**
     * Get the names of all standard key files that come with this app.
     * @param context The context for accessing the assets.
     * @return Names of the standard key files.
     */
    fun getNames(context: Context): List<String> {
        return context.assets.list(Common.KEYS_DIR).orEmpty().sorted()
    }

    /**
     * Copy the standard key files from the assets to [Common.KEYS_DIR].
     * - Files that were never installed are copied.
     * - Files that were not changed by the user are updated, if the app
     * comes with a newer version.
     * - Files the user has deleted, renamed or changed are left alone.
     * Use [restore] to get them back.
     * @param context The context for accessing the assets.
     */
    fun install(context: Context) {
        try {
            val preferences = Common.getPreferences()
            val names = getNames(context)
            // Older versions of this app did not save the hashes and
            // replaced the files at every start.
            val isFirstRun = names.none { preferences.contains(PREF_PREFIX + it) }
            for (name in names) {
                val installedHash = preferences.getString(PREF_PREFIX + name, null)
                val file = getFile(name)
                val isInstallNeeded = when {
                    installedHash == null -> isFirstRun || !file.exists()
                    !file.exists() -> false
                    else -> installedHash != hash(readAsset(context, name)) &&
                            installedHash == hash(file.readText())
                }
                if (isInstallNeeded) {
                    copyFromAssets(context, name)
                }
            }
        } catch (ex: IOException) {
            Log.e(LOG_TAG, "Error while copying files from assets.", ex)
        }
    }

    /**
     * Check if a standard key file exists and has its original content.
     * @param context The context for accessing the assets.
     * @param name The name of the standard key file.
     * @return The state of the file.
     */
    fun getState(context: Context, name: String): State {
        val file = getFile(name)
        return try {
            when {
                !file.exists() -> State.Missing
                hash(file.readText()) == hash(readAsset(context, name)) -> State.Ok
                else -> State.Modified
            }
        } catch (ex: IOException) {
            Log.e(LOG_TAG, "Error while reading '$name'.", ex)
            State.Ok
        }
    }

    /**
     * Restore a missing standard key file. Existing files are never
     * replaced.
     * @param context The context for accessing the assets.
     * @param name The name of the standard key file.
     * @return True if the file was restored. False otherwise.
     */
    fun restore(context: Context, name: String): Boolean {
        if (getFile(name).exists()) {
            return false
        }
        return try {
            copyFromAssets(context, name)
            true
        } catch (ex: IOException) {
            Log.e(LOG_TAG, "Error while restoring '$name'.", ex)
            false
        }
    }

    /**
     * Copy a standard key file from the assets to [Common.KEYS_DIR] and
     * remember its hash.
     * @param context The context for accessing the assets.
     * @param name The name of the standard key file.
     */
    private fun copyFromAssets(context: Context, name: String) {
        val content = readAsset(context, name)
        getFile(name).writeText(content)
        Common.getPreferences().edit { putString(PREF_PREFIX + name, hash(content)) }
    }

    /**
     * Read a standard key file from the assets.
     * @param context The context for accessing the assets.
     * @param name The name of the standard key file.
     * @return The content of the file.
     */
    private fun readAsset(context: Context, name: String): String {
        return context.assets.open("${Common.KEYS_DIR}/$name").use {
            it.readBytes().decodeToString()
        }
    }

    /**
     * Get a file from [Common.KEYS_DIR].
     * @param name The name of the key file.
     * @return The key file.
     */
    private fun getFile(name: String): File = Common.getFile("${Common.KEYS_DIR}/$name")

    /**
     * Calculate the hash of a key file. Differences in line endings and
     * empty lines at the end (e.g. after exporting and importing the
     * file) are ignored.
     * @param content The content of the key file.
     * @return The SHA-256 hash as hex string.
     */
    private fun hash(content: String): String {
        val normalized = content.lines().joinToString("\n") { it.trimEnd() }.trimEnd()
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }
}
