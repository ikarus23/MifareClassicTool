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

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.PackageManager.NameNotFoundException
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.res.painterResource
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.core.text.HtmlCompat
import de.syss.MifareClassicTool.Common
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.main.MainMenuScreen
import de.syss.MifareClassicTool.ui.main.MainMenuTool
import de.syss.MifareClassicTool.ui.main.MctDialogButton
import de.syss.MifareClassicTool.ui.main.MctDialogButtonStyle
import de.syss.MifareClassicTool.ui.main.MctDonateDialog
import de.syss.MifareClassicTool.ui.main.MctMessageDialog
import de.syss.MifareClassicTool.ui.main.NfcHardwareState
import de.syss.MifareClassicTool.ui.theme.MctTheme
import java.io.FileOutputStream
import java.io.IOException

/**
 * Main App entry point showing the main menu.
 * Some stuff about the App:
 *
 *  * Error/Debug messages (Log.e()/Log.d()) are hard coded
 *  * This is my first App, so please by decent with me ;)
 *
 * @author Gerhard Klostermeier
 */
class MainMenu : AppCompatActivity() {

    companion object {
        private val LOG_TAG: String = MainMenu::class.java.simpleName
        private const val FILE_CHOOSER_DUMP_FILE = 1
        private const val FILE_CHOOSER_KEY_FILE = 2
        private const val EXTERNAL_NFC_PACKAGE = "eu.dedb.nfc.service"
    }

    private var mDonateDialogWasShown = false
    private var mInfoExternalNfcDialogWasShown = false
    private var mHasNoNfc = false
    private var mOldIntent: Intent? = null

    private val mIsEditorOnly = mutableStateOf(false)
    private val mNfcState = mutableStateOf(NfcHardwareState.Ready)
    private val mStartUpDialog = mutableStateOf<StartUpDialog?>(null)
    private val mShowAboutDialog = mutableStateOf(false)
    private val mDonateDontShowAgain = mutableStateOf(false)

    /**
     * Update the status card if NFC gets enabled or disabled while
     * the main menu is shown.
     */
    private val mNfcStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == NfcAdapter.ACTION_ADAPTER_STATE_CHANGED) {
                updateNfcState()
            }
        }
    }

    /**
     * Nodes (stats) MCT passes through during its startup.
     */
    private enum class StartUpNode {
        FirstUseDialog, DonateDialog, HasNfc, HasMifareClassicSupport,
        HasNfcEnabled, HasExternalNfc, ExternalNfcServiceRunning,
        HandleNewIntent
    }

    /**
     * Dialogs that can be shown during the startup.
     */
    private enum class StartUpDialog {
        FirstUse, NoMifareClassicSupport, NfcNotEnabled, InstallExternalNfc,
        StartExternalNfcService, InfoExternalNfcService, Donate
    }

    /**
     * Check for NFC hardware and MIFARE Classic support.
     * The directory structure and the std. keys files will be created as well.
     * Also, at the first run of this App, a warning
     * notice and a donate message will be displayed.
     * @see .copyStdKeysFiles
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Restore state.
        if (savedInstanceState != null) {
            mDonateDialogWasShown = savedInstanceState.getBoolean("donate_dialog_was_shown")
            mInfoExternalNfcDialogWasShown = savedInstanceState.getBoolean(
                "info_external_nfc_dialog_was_shown")
            mHasNoNfc = savedInstanceState.getBoolean("has_no_nfc")
            mOldIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                savedInstanceState.getParcelable("old_intent", Intent::class.java)
            } else {
                @Suppress("DEPRECATION")
                savedInstanceState.getParcelable("old_intent")
            }
        }

        setContent {
            MctTheme {
                MainMenuScreen(
                    versionName = Common.getVersionCode() ?: "",
                    isEditorOnly = mIsEditorOnly.value,
                    nfcState = mNfcState.value,
                    onReadTagClick = { startActivity(Intent(this, ReadTag::class.java)) },
                    onWriteTagClick = { startActivity(Intent(this, WriteTag::class.java)) },
                    onOpenDumpEditorClick = { onOpenTagDumpEditor() },
                    onOpenKeyEditorClick = { onOpenKeyEditor() },
                    onHelpClick = { startActivity(Intent(this, HelpAndInfo::class.java)) },
                    onPreferencesClick = { startActivity(Intent(this, Preferences::class.java)) },
                    onAboutClick = { mShowAboutDialog.value = true },
                    onNfcSettingsClick = { startActivity(Intent(Settings.ACTION_NFC_SETTINGS)) },
                    onToolClick = { tool -> onShowTool(tool) }
                )
                StartUpDialogs()
                if (mShowAboutDialog.value) {
                    AboutDialog()
                }
            }
        }

        initFolders()
        copyStdKeysFiles()
    }

    /**
     * Save important state data before this activity gets destroyed.
     * @param outState The state to put data into.
     */
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean("donate_dialog_was_shown", mDonateDialogWasShown)
        outState.putBoolean("info_external_nfc_dialog_was_shown", mInfoExternalNfcDialogWasShown)
        outState.putBoolean("has_no_nfc", mHasNoNfc)
        outState.putParcelable("old_intent", mOldIntent)
    }

    /**
     * Each phase of the MCTs startup is called "node" (see [StartUpNode])
     * and can be started by this function. The following nodes will be
     * started automatically (e.g. if the "has NFC support?" node is triggered
     * the "has MIFARE classic support?" node will be run automatically
     * after that).
     * @param startUpNode The node of the startup checks chain.
     * @see StartUpNode
     */
    private fun runStartUpNode(startUpNode: StartUpNode) {
        val sharedPref = getPreferences(Context.MODE_PRIVATE)
        val sharedEditor = sharedPref.edit()
        when (startUpNode) {
            StartUpNode.FirstUseDialog -> {
                val isFirstRun = sharedPref.getBoolean("is_first_run", true)
                if (isFirstRun) {
                    mStartUpDialog.value = StartUpDialog.FirstUse
                } else {
                    runStartUpNode(StartUpNode.HasNfc)
                }
            }
            StartUpNode.HasNfc -> {
                Common.setNfcAdapter(NfcAdapter.getDefaultAdapter(this))
                if (Common.getNfcAdapter() == null) {
                    mHasNoNfc = true
                    runStartUpNode(StartUpNode.HasExternalNfc)
                } else {
                    runStartUpNode(StartUpNode.HasMifareClassicSupport)
                }
            }
            StartUpNode.HasMifareClassicSupport -> {
                if (!Common.hasMifareClassicSupport() && !Common.useAsEditorOnly()) {
                    runStartUpNode(StartUpNode.HasExternalNfc)
                } else {
                    runStartUpNode(StartUpNode.HasNfcEnabled)
                }
            }
            StartUpNode.HasNfcEnabled -> {
                Common.setNfcAdapter(NfcAdapter.getDefaultAdapter(this))
                if (!Common.getNfcAdapter().isEnabled) {
                    if (!Common.useAsEditorOnly()) {
                        mStartUpDialog.value = StartUpDialog.NfcNotEnabled
                    } else {
                        runStartUpNode(StartUpNode.DonateDialog)
                    }
                } else {
                    // Use MCT with internal NFC controller.
                    useAsEditorOnly(false)
                    Common.enableNfcForegroundDispatch(this)
                    runStartUpNode(StartUpNode.DonateDialog)
                }
            }
            StartUpNode.HasExternalNfc -> {
                if (!Common.hasExternalNfcInstalled(this) && !Common.useAsEditorOnly()) {
                    mStartUpDialog.value = if (mHasNoNfc) {
                        // Here because the phone is not NFC enabled.
                        StartUpDialog.InstallExternalNfc
                    } else {
                        // Here because phone does not support MIFARE Classic.
                        StartUpDialog.NoMifareClassicSupport
                    }
                } else {
                    runStartUpNode(StartUpNode.ExternalNfcServiceRunning)
                }
            }
            StartUpNode.ExternalNfcServiceRunning -> {
                val isExternalNfcRunning = Common.isExternalNfcServiceRunning(this)
                if (isExternalNfcRunning == 0) {
                    // External NFC is not running.
                    if (!Common.useAsEditorOnly()) {
                        mStartUpDialog.value = StartUpDialog.StartExternalNfcService
                    } else {
                        runStartUpNode(StartUpNode.DonateDialog)
                    }
                } else if (isExternalNfcRunning == 1) {
                    // External NFC is running. Use MCT with External NFC.
                    useAsEditorOnly(false)
                    runStartUpNode(StartUpNode.DonateDialog)
                } else {
                    // Can not check if External NFC is running.
                    if (!Common.useAsEditorOnly() && !mInfoExternalNfcDialogWasShown) {
                        mStartUpDialog.value = StartUpDialog.InfoExternalNfcService
                        mInfoExternalNfcDialogWasShown = true
                    } else {
                        runStartUpNode(StartUpNode.DonateDialog)
                    }
                }
            }
            StartUpNode.DonateDialog -> {
                if (Common.IS_DONATE_VERSION || mDonateDialogWasShown) {
                    runStartUpNode(StartUpNode.HandleNewIntent)
                    return
                }
                var currentVersion = 0
                try {
                    currentVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(
                            packageName, PackageManager.PackageInfoFlags.of(0))).toInt()
                    } else {
                        PackageInfoCompat.getLongVersionCode(
                            packageManager.getPackageInfo(packageName, 0)).toInt()
                    }
                } catch (e: NameNotFoundException) {
                    Log.d(LOG_TAG, "Version not found.")
                }
                val lastVersion = sharedPref.getInt("mct_version", currentVersion - 1)
                val showDonateDialog = sharedPref.getBoolean("show_donate_dialog", true)

                if (lastVersion < currentVersion || showDonateDialog) {
                    // This is either a new version of MCT or the user
                    // wants to see the donate dialog.
                    if (lastVersion < currentVersion) {
                        // Update the version.
                        sharedEditor.putInt("mct_version", currentVersion)
                        sharedEditor.putBoolean("show_donate_dialog", true)
                        sharedEditor.apply()
                    }
                    mDonateDontShowAgain.value = false
                    mStartUpDialog.value = StartUpDialog.Donate
                    mDonateDialogWasShown = true
                } else {
                    runStartUpNode(StartUpNode.HandleNewIntent)
                }
            }
            StartUpNode.HandleNewIntent -> {
                Common.setPendingComponentName(null)
                val intent = intent
                if (intent?.action != null) {
                    val isIntentWithTag = intent.action == NfcAdapter.ACTION_TECH_DISCOVERED
                    if (isIntentWithTag && intent != mOldIntent) {
                        // If MCT was called by another app or the dispatch
                        // system with a tag delivered by intent, handle it as
                        // new tag intent.
                        mOldIntent = intent
                        onNewIntent(intent)
                    }
                }
            }
        }
    }

    /**
     * Set whether to use the app in editor only mode or not.
     * @param useAsEditorOnly True if the app should be used in editor
     * only mode.
     */
    private fun useAsEditorOnly(useAsEditorOnly: Boolean) {
        Common.setUseAsEditorOnly(useAsEditorOnly)
        mIsEditorOnly.value = useAsEditorOnly
        updateNfcState()
    }

    /**
     * Update the NFC state shown in the status card of the main menu.
     */
    private fun updateNfcState() {
        val adapter = NfcAdapter.getDefaultAdapter(this)
        mNfcState.value = when {
            Common.useAsEditorOnly() -> NfcHardwareState.EditorOnly
            adapter != null && Common.hasMifareClassicSupport() ->
                if (adapter.isEnabled) NfcHardwareState.Ready else NfcHardwareState.Disabled
            Common.hasExternalNfcInstalled(this) -> NfcHardwareState.ExternalNfc
            adapter != null -> NfcHardwareState.NoMifareClassic
            else -> NfcHardwareState.NoNfc
        }
    }

    /**
     * Set the theme according to preferences or system settings.
     * Default to "dark" theme before Android 10.
     * Default to "follow system" theme for Android 10+.
     */
    private fun setTheme() {
        val pref = Common.getPreferences()
        val themeID = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            // Default to dark before Android 10.
            pref.getInt(Preferences.Preference.CustomAppTheme.toString(), 0)
        } else {
            // Follow system theme for Android 10+.
            pref.getInt(Preferences.Preference.CustomAppTheme.toString(), 2)
        }
        when (themeID) {
            0 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
            1 -> AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        }
    }

    /**
     * Open the Google Play page of "External NFC".
     */
    private fun openExternalNfcMarket() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("market://details?id=$EXTERNAL_NFC_PACKAGE")))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(
                "https://play.google.com/store/apps/details?id=$EXTERNAL_NFC_PACKAGE")))
        }
    }

    /**
     * Close the current startup dialog (like a click on a button of
     * a legacy AlertDialog does).
     */
    private fun closeStartUpDialog() {
        mStartUpDialog.value = null
    }

    /**
     * Only use the editor and continue with the donate dialog node.
     */
    private fun continueAsEditorOnly() {
        closeStartUpDialog()
        useAsEditorOnly(true)
        runStartUpNode(StartUpNode.DonateDialog)
    }

    /**
     * Close the startup dialog and exit the app.
     */
    private fun exitApp() {
        closeStartUpDialog()
        finish()
    }

    /**
     * Show the dialog of the current startup node (if any).
     * Button actions and cancel behavior are the same as the ones of
     * the legacy dialogs.
     */
    @Composable
    private fun StartUpDialogs() {
        val alertIcon = painterResource(R.drawable.ic_status_alert)
        val infoIcon = painterResource(R.drawable.ic_help_info)
        when (mStartUpDialog.value) {
            StartUpDialog.FirstUse -> {
                val onCancel = {
                    closeStartUpDialog()
                    getPreferences(Context.MODE_PRIVATE).edit()
                        .putBoolean("is_first_run", false).apply()
                    // Continue with "has NFC" check.
                    runStartUpNode(StartUpNode.HasNfc)
                }
                MctMessageDialog(
                    title = getString(R.string.dialog_first_run_title),
                    message = getText(R.string.dialog_first_run),
                    icon = alertIcon,
                    testTag = "dialog_first_run",
                    buttons = listOf(
                        MctDialogButton(R.string.action_ok, MctDialogButtonStyle.Primary, onCancel)
                    ),
                    onDismissRequest = onCancel
                )
            }
            StartUpDialog.NoMifareClassicSupport -> MctMessageDialog(
                title = getString(R.string.dialog_no_mfc_support_device_title),
                message = getText(R.string.dialog_no_mfc_support_device),
                icon = alertIcon,
                testTag = "dialog_no_mfc_support",
                buttons = listOf(
                    MctDialogButton(R.string.action_install_external_nfc,
                        MctDialogButtonStyle.Primary) {
                        closeStartUpDialog()
                        openExternalNfcMarket()
                    },
                    MctDialogButton(R.string.action_editor_only) { continueAsEditorOnly() },
                    MctDialogButton(R.string.action_exit_app,
                        MctDialogButtonStyle.Danger) { exitApp() }
                ),
                onDismissRequest = { exitApp() }
            )
            StartUpDialog.NfcNotEnabled -> MctMessageDialog(
                title = getString(R.string.dialog_nfc_not_enabled_title),
                message = getText(R.string.dialog_nfc_not_enabled),
                icon = infoIcon,
                testTag = "dialog_nfc_not_enabled",
                buttons = listOf(
                    MctDialogButton(R.string.action_nfc, MctDialogButtonStyle.Primary) {
                        // Goto NFC Settings.
                        closeStartUpDialog()
                        startActivity(Intent(Settings.ACTION_NFC_SETTINGS))
                    },
                    MctDialogButton(R.string.action_editor_only) { continueAsEditorOnly() },
                    MctDialogButton(R.string.action_exit_app,
                        MctDialogButtonStyle.Danger) { exitApp() }
                ),
                onDismissRequest = { exitApp() }
            )
            StartUpDialog.InstallExternalNfc -> MctMessageDialog(
                title = getString(R.string.dialog_no_nfc_support_title),
                message = getText(R.string.dialog_no_nfc_support),
                icon = alertIcon,
                testTag = "dialog_install_external_nfc",
                buttons = listOf(
                    MctDialogButton(R.string.action_install_external_nfc,
                        MctDialogButtonStyle.Primary) {
                        closeStartUpDialog()
                        openExternalNfcMarket()
                    },
                    MctDialogButton(R.string.action_editor_only) { continueAsEditorOnly() },
                    MctDialogButton(R.string.action_exit_app,
                        MctDialogButtonStyle.Danger) { exitApp() }
                ),
                onDismissRequest = { exitApp() }
            )
            StartUpDialog.StartExternalNfcService -> MctMessageDialog(
                title = getString(R.string.dialog_start_external_nfc_title),
                message = getText(R.string.dialog_start_external_nfc),
                icon = alertIcon,
                testTag = "dialog_start_external_nfc",
                buttons = listOf(
                    MctDialogButton(R.string.action_start_external_nfc,
                        MctDialogButtonStyle.Primary) {
                        closeStartUpDialog()
                        useAsEditorOnly(true)
                        Common.openApp(this, EXTERNAL_NFC_PACKAGE)
                    },
                    MctDialogButton(R.string.action_editor_only) { continueAsEditorOnly() },
                    MctDialogButton(R.string.action_exit_app,
                        MctDialogButtonStyle.Danger) { exitApp() }
                ),
                onDismissRequest = { exitApp() }
            )
            StartUpDialog.InfoExternalNfcService -> MctMessageDialog(
                title = getString(R.string.dialog_info_external_nfc_title),
                message = getText(R.string.dialog_info_external_nfc),
                icon = alertIcon,
                testTag = "dialog_info_external_nfc",
                buttons = listOf(
                    MctDialogButton(R.string.action_external_nfc_is_running,
                        MctDialogButtonStyle.Primary) {
                        // External NFC is running. Do "nothing".
                        closeStartUpDialog()
                        runStartUpNode(StartUpNode.DonateDialog)
                    },
                    MctDialogButton(R.string.action_start_external_nfc) {
                        closeStartUpDialog()
                        Common.openApp(this, EXTERNAL_NFC_PACKAGE)
                    },
                    MctDialogButton(R.string.action_editor_only) { continueAsEditorOnly() }
                ),
                onDismissRequest = { continueAsEditorOnly() }
            )
            StartUpDialog.Donate -> MctDonateDialog(
                dontShowAgain = mDonateDontShowAgain.value,
                onDontShowAgainChange = { mDonateDontShowAgain.value = it },
                icon = infoIcon,
                onDismissRequest = {
                    closeStartUpDialog()
                    if (mDonateDontShowAgain.value) {
                        // Do not show the donate dialog again.
                        getPreferences(Context.MODE_PRIVATE).edit()
                            .putBoolean("show_donate_dialog", false).apply()
                    }
                    runStartUpNode(StartUpNode.HandleNewIntent)
                }
            )
            null -> Unit
        }
    }

    /**
     * Show the about dialog.
     */
    @Composable
    private fun AboutDialog() {
        val appIcon = remember {
            BitmapPainter(packageManager.getApplicationIcon(applicationInfo)
                .toBitmap(192, 192).asImageBitmap())
        }
        val close = { mShowAboutDialog.value = false }
        MctMessageDialog(
            title = getString(R.string.dialog_about_mct_title),
            message = HtmlCompat.fromHtml(
                getString(R.string.dialog_about_mct, Common.getVersionCode()),
                HtmlCompat.FROM_HTML_MODE_LEGACY),
            icon = appIcon,
            iconTint = Color.Unspecified,
            testTag = "dialog_about",
            buttons = listOf(
                MctDialogButton(R.string.action_ok, MctDialogButtonStyle.Primary, close)
            ),
            onDismissRequest = close
        )
    }

    /**
     * Create the directories needed by MCT and clean out the tmp folder.
     */
    @SuppressLint("ApplySharedPref")
    private fun initFolders() {
        // Create keys directory.
        var path = Common.getFile(Common.KEYS_DIR)
        if (!path.exists() && !path.mkdirs()) {
            // Could not create directory.
            Log.e(LOG_TAG, "Error while creating '" + Common.HOME_DIR
                    + "/" + Common.KEYS_DIR + "' directory.")
            return
        }

        // Create dumps directory.
        path = Common.getFile(Common.DUMPS_DIR)
        if (!path.exists() && !path.mkdirs()) {
            // Could not create directory.
            Log.e(LOG_TAG, "Error while creating '" + Common.HOME_DIR
                    + "/" + Common.DUMPS_DIR + "' directory.")
            return
        }

        // Create tmp directory.
        path = Common.getFile(Common.TMP_DIR)
        if (!path.exists() && !path.mkdirs()) {
            // Could not create directory.
            Log.e(LOG_TAG, "Error while creating '" + Common.HOME_DIR
                    + Common.TMP_DIR + "' directory.")
            return
        }
        // Try to clean up tmp directory.
        path.listFiles()?.forEach { it.delete() }
    }

    /**
     * Resume by triggering MCT's startup system
     * ([runStartUpNode]).
     * @see runStartUpNode
     */
    override fun onResume() {
        super.onResume()
        useAsEditorOnly(Common.useAsEditorOnly())
        ContextCompat.registerReceiver(this, mNfcStateReceiver,
            IntentFilter(NfcAdapter.ACTION_ADAPTER_STATE_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED)
        // The start up nodes will also enable the NFC foreground dispatch if all
        // conditions are met (has NFC & NFC enabled).
        runStartUpNode(StartUpNode.FirstUseDialog)
    }

    /**
     * Disable NFC foreground dispatch system.
     * @see Common.disableNfcForegroundDispatch
     */
    override fun onPause() {
        super.onPause()
        Common.disableNfcForegroundDispatch(this)
        unregisterReceiver(mNfcStateReceiver)
    }

    /**
     * Handle new Intent as a new tag Intent and if the tag/device does not
     * support MIFARE Classic, then run [TagInfoTool].
     * @see Common.treatAsNewTag
     * @see TagInfoTool
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (Common.getPendingComponentName() != null) {
            intent.component = Common.getPendingComponentName()
            startActivity(intent)
        } else {
            val typeCheck = Common.treatAsNewTag(intent, this)
            if (typeCheck == -1 || typeCheck == -2) {
                // Device or tag does not support MIFARE Classic.
                // Run the only thing that is possible: The tag info tool.
                startActivity(Intent(this, TagInfoTool::class.java))
            }
        }
    }

    /**
     * Start the tool chosen in the tools dialog.
     * @param tool The chosen tool.
     */
    private fun onShowTool(tool: MainMenuTool) {
        val activity = when (tool) {
            MainMenuTool.TagInfo -> TagInfoTool::class.java
            MainMenuTool.CloneUid -> CloneUidTool::class.java
            MainMenuTool.Diff -> DiffTool::class.java
            MainMenuTool.AccessCondition -> AccessConditionTool::class.java
            MainMenuTool.ValueBlock -> ValueBlockTool::class.java
            MainMenuTool.Bcc -> BccTool::class.java
            MainMenuTool.DataConversion -> DataConversionTool::class.java
            MainMenuTool.UidLog -> UidLogTool::class.java
            MainMenuTool.ImportExport -> ImportExportTool::class.java
        }
        startActivity(Intent(this, activity))
    }

    /**
     * Open a file chooser ([FileChooser]). The
     * Activity result will be processed in [onActivityResult].
     * If the dump files folder is empty display an additional error
     * message.
     * @see FileChooser
     * @see onActivityResult
     */
    private fun onOpenTagDumpEditor() {
        val file = Common.getFile(Common.DUMPS_DIR)
        if (file.isDirectory && file.listFiles().isNullOrEmpty()) {
            Toast.makeText(this, R.string.info_no_dumps, Toast.LENGTH_LONG).show()
        }
        val intent = Intent(this, FileChooser::class.java)
        intent.putExtra(FileChooser.EXTRA_DIR, file.absolutePath)
        intent.putExtra(FileChooser.EXTRA_TITLE, getString(R.string.text_open_dump_title))
        intent.putExtra(FileChooser.EXTRA_BUTTON_TEXT, getString(R.string.action_open_dump_file))
        @Suppress("DEPRECATION")
        startActivityForResult(intent, FILE_CHOOSER_DUMP_FILE)
    }

    /**
     * Open a file chooser ([FileChooser]). The
     * Activity result will be processed in [onActivityResult].
     * @see FileChooser
     * @see onActivityResult
     */
    private fun onOpenKeyEditor() {
        val intent = Intent(this, FileChooser::class.java)
        intent.putExtra(FileChooser.EXTRA_DIR, Common.getFile(Common.KEYS_DIR).absolutePath)
        intent.putExtra(FileChooser.EXTRA_TITLE, getString(R.string.text_open_key_file_title))
        intent.putExtra(FileChooser.EXTRA_BUTTON_TEXT, getString(R.string.action_open_key_file))
        intent.putExtra(FileChooser.EXTRA_ALLOW_NEW_FILE, true)
        @Suppress("DEPRECATION")
        startActivityForResult(intent, FILE_CHOOSER_KEY_FILE)
    }

    /**
     * Run the [DumpEditor] or the [KeyEditor]
     * if file chooser result is O.K.
     * @see DumpEditor
     * @see KeyEditor
     * @see onOpenTagDumpEditor
     * @see onOpenKeyEditor
     */
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK || data == null) {
            return
        }
        val target = when (requestCode) {
            FILE_CHOOSER_DUMP_FILE -> DumpEditor::class.java
            FILE_CHOOSER_KEY_FILE -> KeyEditor::class.java
            else -> return
        }
        val intent = Intent(this, target)
        intent.putExtra(FileChooser.EXTRA_CHOSEN_FILE,
            data.getStringExtra(FileChooser.EXTRA_CHOSEN_FILE))
        startActivity(intent)
    }

    /**
     * Copy the standard key files ([Common.STD_KEYS],
     * [Common.STD_KEYS_EXTENDED] and [Common.STD_HOTEL_KEYS])
     * form assets to [Common.KEYS_DIR].
     */
    private fun copyStdKeysFiles() {
        try {
            for (file in assets.list(Common.KEYS_DIR) ?: return) {
                val filePath = Common.KEYS_DIR + "/" + file
                assets.open(filePath).use { input ->
                    FileOutputStream(Common.getFile(filePath)).use { output ->
                        Common.copyFile(input, output)
                        output.flush()
                    }
                }
            }
        } catch (e: IOException) {
            Log.e(LOG_TAG, "Error while copying files from assets.")
        }
    }
}
