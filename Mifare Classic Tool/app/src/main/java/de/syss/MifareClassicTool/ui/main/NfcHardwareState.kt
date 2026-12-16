/*
 * Copyright 2026 Gerhard Klostermeier
 * Compose UI adapted from MCT-Kotlin-Rebuild (https://github.com/ljj13/MCT-Kotlin-Rebuild).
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

package de.syss.MifareClassicTool.ui.main

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.components.StatusTone

/**
 * State of the NFC hardware as shown on the main menu.
 */
enum class NfcHardwareState(
    @param:StringRes val titleRes: Int,
    @param:StringRes val descriptionRes: Int,
    val tone: StatusTone,
    @param:DrawableRes val iconRes: Int
) {
    /** NFC is enabled and the device supports MIFARE Classic. */
    Ready(R.string.home_status_ready_title, R.string.home_status_ready_desc,
        StatusTone.Success, R.drawable.ic_status_check),

    /** The device supports MIFARE Classic but NFC is disabled. */
    Disabled(R.string.home_status_disabled_title, R.string.home_status_disabled_desc,
        StatusTone.Warning, R.drawable.ic_status_alert),

    /** MCT is used as editor only. */
    EditorOnly(R.string.home_status_editor_title, R.string.home_status_editor_desc,
        StatusTone.Warning, R.drawable.ic_status_alert),

    /** Tags are read with an external reader through the "External NFC" app. */
    ExternalNfc(R.string.home_status_external_title, R.string.home_status_external_desc,
        StatusTone.Success, R.drawable.ic_status_check),

    /** The device has NFC, but its controller does not support MIFARE Classic. */
    NoMifareClassic(R.string.home_status_no_mfc_title, R.string.home_status_no_mfc_desc,
        StatusTone.Danger, R.drawable.ic_status_blocked),

    /** The device has no NFC hardware. */
    NoNfc(R.string.home_status_no_nfc_title, R.string.home_status_no_nfc_desc,
        StatusTone.Danger, R.drawable.ic_status_blocked)
}
