/*
 * Copyright 2014 Gerhard Klostermeier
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

import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.mutableStateOf
import androidx.core.content.edit
import androidx.core.os.LocaleListCompat
import de.syss.MifareClassicTool.Common
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.main.MctDialogButton
import de.syss.MifareClassicTool.ui.main.MctDialogButtonStyle
import de.syss.MifareClassicTool.ui.main.MctMessageDialog
import de.syss.MifareClassicTool.ui.preferences.PreferencesScreen
import de.syss.MifareClassicTool.ui.preferences.PreferencesUiState
import de.syss.MifareClassicTool.ui.theme.MctTheme
import de.syss.MifareClassicTool.ui.theme.MctThemeSettings
import java.util.Arrays

/**
 * This view will let the user edit global preferences.
 * @author Gerhard Klostermeier
 */
class Preferences : BasicActivity() {

    enum class Preference(private val text: String) {
        AutoReconnect("auto_reconnect"),
        AutoCopyUID("auto_copy_uid"),
        UIDFormat("uid_format"),
        SaveLastUsedKeyFiles("save_last_used_key_files"),
        UseCustomSectorCount("use_custom_sector_count"),
        CustomSectorCount("custom_sector_count"),
        UseRetryAuthentication("use_retry_authentication"),
        RetryAuthenticationCount("retry_authentication_count"),
        CustomAppLanguage("custom_app_language"),
        CustomAppTheme("custom_app_theme"),
        UseDynamicColors("use_dynamic_colors");

        override fun toString(): String = text
    }

    private lateinit var mPackageManager: PackageManager
    private lateinit var mComponentName: ComponentName

    private val mUiState = mutableStateOf(PreferencesUiState())
    private val mInfoDialog = mutableStateOf<InfoDialog?>(null)

    private enum class InfoDialog { AutoReconnect, CustomSectorCount, RetryAuthentication }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        mPackageManager = applicationContext.packageManager
        // Use the code package, not the application ID. They differ for
        // builds with an application ID suffix (e.g. debug builds).
        mComponentName = ComponentName(packageName,
            Common::class.java.`package`!!.name + ".MainMenuAlias")

        loadInitialPreferences()

        setContent {
            MctTheme {
                PreferencesScreen(
                    state = mUiState.value,
                    onStateChange = { mUiState.value = it },
                    onSave = { savePreferences() },
                    onCancel = { finish() },
                    onShowAutoReconnectInfo = { showAutoReconnectInfo() },
                    onShowCustomSectorCountInfo = { showCustomSectorCountInfo() },
                    onShowRetryAuthenticationInfo = { showRetryAuthenticationInfo() }
                )

                val info = mInfoDialog.value
                if (info != null) {
                    val (titleRes, messageRes) = when (info) {
                        InfoDialog.AutoReconnect ->
                            R.string.dialog_auto_reconnect_title to R.string.dialog_auto_reconnect
                        InfoDialog.CustomSectorCount ->
                            R.string.dialog_custom_sector_count_title to R.string.dialog_custom_sector_count
                        InfoDialog.RetryAuthentication ->
                            R.string.dialog_retry_authentication_title to R.string.dialog_retry_authentication
                    }
                    MctMessageDialog(
                        titleRes = titleRes,
                        messageHtml = getText(messageRes),
                        buttons = listOf(
                            MctDialogButton(R.string.action_ok, MctDialogButtonStyle.Primary) {
                                mInfoDialog.value = null
                            }
                        ),
                        onDismissRequest = { mInfoDialog.value = null }
                    )
                }
            }
        }
    }

    /**
     * Load the current preferences ([Common.getPreferences]) and show them.
     */
    private fun loadInitialPreferences() {
        val pref = Common.getPreferences()
        val autoReconnect = pref.getBoolean(Preference.AutoReconnect.toString(), false)
        val autoCopyUID = pref.getBoolean(Preference.AutoCopyUID.toString(), false)
        val uidFormat = pref.getInt(Preference.UIDFormat.toString(), 0)
        val saveLastUsedKeyFiles = pref.getBoolean(Preference.SaveLastUsedKeyFiles.toString(), true)
        val useCustomSectorCount = pref.getBoolean(Preference.UseCustomSectorCount.toString(), false)
        val customSectorCount = "" + pref.getInt(Preference.CustomSectorCount.toString(), 16)
        val useRetryAuthentication = pref.getBoolean(Preference.UseRetryAuthentication.toString(), false)
        val retryAuthenticationCount = "" + pref.getInt(Preference.RetryAuthenticationCount.toString(), 1)

        val enabledSetting = mPackageManager.getComponentEnabledSetting(mComponentName)
        val autostartIfCardDetected = when (enabledSetting) {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
            else -> true
        }

        val themeArray = resources.getStringArray(R.array.action_themes)
        val themeArrayList = ArrayList(Arrays.asList(*themeArray))
        val themeID: Int = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            themeArrayList.removeAt(2)
            pref.getInt(Preference.CustomAppTheme.toString(), 0)
        } else {
            pref.getInt(Preference.CustomAppTheme.toString(), 2)
        }

        val langList = resources.getStringArray(R.array.supported_locales).toList()
        val langID = pref.getInt(Preference.CustomAppLanguage.toString(), 0)
            .takeIf { it in langList.indices } ?: 0

        mUiState.value = PreferencesUiState(
            autoReconnect = autoReconnect,
            autoCopyUid = autoCopyUID,
            uidFormat = uidFormat,
            saveLastUsedKeyFiles = saveLastUsedKeyFiles,
            useCustomSectorCount = useCustomSectorCount,
            customSectorCount = customSectorCount,
            useRetryAuthentication = useRetryAuthentication,
            retryAuthenticationCount = retryAuthenticationCount,
            autostartIfCardDetected = autostartIfCardDetected,
            customAppLanguage = langID,
            customAppTheme = themeID,
            useDynamicColors = MctThemeSettings.dynamicColor,
            languageOptions = langList,
            themeOptions = themeArrayList
        )
    }

    /**
     * Save the preferences (to the application context,
     * [Common.getPreferences]).
     */
    private fun savePreferences() {
        val state = mUiState.value

        var customSectorCount = 16
        if (state.useCustomSectorCount) {
            var error = false
            try {
                customSectorCount = state.customSectorCount.trim().toInt()
            } catch (ex: NumberFormatException) {
                error = true
            }
            if (!error && (customSectorCount > 40 || customSectorCount <= 0)) {
                error = true
            }
            if (error) {
                Toast.makeText(this, R.string.info_sector_count_error, Toast.LENGTH_LONG).show()
                return
            }
        }

        var retryAuthenticationCount = 1
        if (state.useRetryAuthentication) {
            var error = false
            try {
                retryAuthenticationCount = state.retryAuthenticationCount.trim().toInt()
            } catch (ex: NumberFormatException) {
                error = true
            }
            if (!error && (retryAuthenticationCount > 1000 || retryAuthenticationCount <= 0)) {
                error = true
            }
            if (error) {
                Toast.makeText(this, R.string.info_retry_authentication_count_error, Toast.LENGTH_LONG).show()
                return
            }
        }

        Common.getPreferences().edit {
            putBoolean(Preference.AutoReconnect.toString(), state.autoReconnect)
            putBoolean(Preference.AutoCopyUID.toString(), state.autoCopyUid)
            putInt(Preference.UIDFormat.toString(), state.uidFormat)
            putBoolean(Preference.SaveLastUsedKeyFiles.toString(), state.saveLastUsedKeyFiles)
            putBoolean(Preference.UseCustomSectorCount.toString(), state.useCustomSectorCount)
            putBoolean(Preference.UseRetryAuthentication.toString(), state.useRetryAuthentication)
            putInt(Preference.CustomSectorCount.toString(), customSectorCount)
            putInt(Preference.RetryAuthenticationCount.toString(), retryAuthenticationCount)

            putInt(Preference.CustomAppLanguage.toString(), state.customAppLanguage)
            putInt(Preference.CustomAppTheme.toString(), state.customAppTheme)
            putBoolean(Preference.UseDynamicColors.toString(), state.useDynamicColors)
        }
        MctThemeSettings.dynamicColor = state.useDynamicColors

        val newState = if (state.autostartIfCardDetected) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        mPackageManager.setComponentEnabledSetting(mComponentName, newState, PackageManager.DONT_KILL_APP)

        // Update language.
        val lang = state.languageOptions[state.customAppLanguage]
        val langCode = lang.substring(lang.indexOf("(") + 1, lang.indexOf(")"))
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(langCode))

        // Update theme
        when (state.customAppTheme) {
            0 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            1 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
            2 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM)
        }

        finish()
    }

    /**
     * Show information on the "auto reconnect" preference.
     */
    private fun showAutoReconnectInfo() {
        mInfoDialog.value = InfoDialog.AutoReconnect
    }

    /**
     * Show information on the "use custom sector count" preference.
     */
    private fun showCustomSectorCountInfo() {
        mInfoDialog.value = InfoDialog.CustomSectorCount
    }

    /**
     * Show information on the "retry authentication" preference.
     */
    private fun showRetryAuthenticationInfo() {
        mInfoDialog.value = InfoDialog.RetryAuthentication
    }
}
