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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.syss.MifareClassicTool.R
import de.syss.MifareClassicTool.ui.components.MctSectionHeader
import de.syss.MifareClassicTool.ui.components.MctSettingGroup
import de.syss.MifareClassicTool.ui.components.MctSettingItem
import de.syss.MifareClassicTool.ui.components.MctStatusCard

/**
 * The tools that can be started from the tools dialog of the main menu.
 */
enum class MainMenuTool(
    @param:StringRes val titleRes: Int,
    @param:DrawableRes val iconRes: Int,
    val needsNfc: Boolean = false
) {
    TagInfo(R.string.action_show_tag_info, R.drawable.ic_tag_info, needsNfc = true),
    CloneUid(R.string.action_show_clone_uid, R.drawable.ic_clone_uid, needsNfc = true),
    Diff(R.string.action_show_diff_tool, R.drawable.ic_dump_edit),
    AccessCondition(R.string.action_show_ac_tool, R.drawable.ic_access_condition),
    ValueBlock(R.string.action_show_vb_tool, R.drawable.ic_value_block),
    Bcc(R.string.action_show_bcc_tool, R.drawable.ic_bcc_calc),
    DataConversion(R.string.action_show_data_conversion_tool, R.drawable.ic_data_conversion),
    UidLog(R.string.action_show_uid_log_tool, R.drawable.ic_uid_log),
    ImportExport(R.string.action_show_import_export_tool, R.drawable.ic_import_export)
}

/**
 * The main menu of MCT.
 * @param versionName Version shown in the footer.
 * @param isEditorOnly True if MCT is used as editor only
 * (tag related actions are disabled).
 * @param nfcState State shown in the status card.
 * @param onReadTagClick Show the read tag activity.
 * @param onWriteTagClick Show the write tag activity.
 * @param onOpenDumpEditorClick Choose a dump and open the dump editor.
 * @param onOpenKeyEditorClick Choose a key file and open the key editor.
 * @param onHelpClick Show help and info.
 * @param onPreferencesClick Show the preferences.
 * @param onAboutClick Show the about dialog.
 * @param onNfcSettingsClick Open the system NFC settings.
 * @param onToolClick Start the chosen tool.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainMenuScreen(
    versionName: String,
    isEditorOnly: Boolean,
    nfcState: NfcHardwareState,
    onReadTagClick: () -> Unit,
    onWriteTagClick: () -> Unit,
    onOpenDumpEditorClick: () -> Unit,
    onOpenKeyEditorClick: () -> Unit,
    onHelpClick: () -> Unit,
    onPreferencesClick: () -> Unit,
    onAboutClick: () -> Unit,
    onNfcSettingsClick: () -> Unit,
    onToolClick: (MainMenuTool) -> Unit
) {
    var showToolsDialog by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.title_activity_main),
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    IconButton(
                        onClick = onPreferencesClick,
                        modifier = Modifier.testTag("btn_preferences")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_settings),
                            contentDescription = stringResource(R.string.action_show_preferences),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    IconButton(
                        onClick = onAboutClick,
                        modifier = Modifier.testTag("btn_about")
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info_outline),
                            contentDescription = stringResource(R.string.action_show_about),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp)
        ) {
            MctStatusCard(
                title = stringResource(nfcState.titleRes),
                subtitle = stringResource(nfcState.descriptionRes),
                tone = nfcState.tone,
                icon = painterResource(nfcState.iconRes),
                actionText = if (nfcState == NfcHardwareState.Disabled) {
                    stringResource(R.string.action_nfc)
                } else {
                    null
                },
                onActionClick = onNfcSettingsClick,
                modifier = Modifier.testTag("nfc_status_card")
            )

            Spacer(modifier = Modifier.height(10.dp))

            MctSectionHeader(title = stringResource(R.string.home_group_tag))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryActionCard(
                    title = stringResource(R.string.action_read_tag),
                    subtitle = stringResource(R.string.home_read_tag_desc),
                    icon = painterResource(R.drawable.ic_nfc_scan),
                    enabled = !isEditorOnly,
                    accentColor = MaterialTheme.colorScheme.primary,
                    onClick = onReadTagClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_read_tag")
                )
                PrimaryActionCard(
                    title = stringResource(R.string.action_write_tag),
                    subtitle = stringResource(R.string.home_write_tag_desc),
                    icon = painterResource(R.drawable.ic_nfc_write),
                    enabled = !isEditorOnly,
                    accentColor = MaterialTheme.colorScheme.secondary,
                    onClick = onWriteTagClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_write_tag")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            MctSettingGroup(title = stringResource(R.string.home_group_files)) {
                MctSettingItem(
                    title = stringResource(R.string.action_edit_tag_dump),
                    icon = painterResource(R.drawable.ic_dump_edit),
                    onClick = onOpenDumpEditorClick,
                    testTag = "btn_edit_dump"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f)
                )
                MctSettingItem(
                    title = stringResource(R.string.action_edit_key_dump),
                    icon = painterResource(R.drawable.ic_key_edit),
                    onClick = onOpenKeyEditorClick,
                    testTag = "btn_edit_keys"
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            MctSectionHeader(title = stringResource(R.string.home_group_tools))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SecondaryActionCard(
                    title = stringResource(R.string.action_tools),
                    icon = painterResource(R.drawable.ic_toolbox),
                    onClick = { showToolsDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_tools")
                )
                SecondaryActionCard(
                    title = stringResource(R.string.action_help),
                    icon = painterResource(R.drawable.ic_help_info),
                    onClick = onHelpClick,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("btn_help")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = "${stringResource(R.string.app_version)}: $versionName",
                style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.5.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("app_version_footer")
            )
            Spacer(modifier = Modifier.height(8.dp))
        }
    }

    if (showToolsDialog) {
        ToolsDialog(
            isEditorOnly = isEditorOnly,
            onDismissRequest = { showToolsDialog = false },
            onToolClick = { tool ->
                showToolsDialog = false
                onToolClick(tool)
            }
        )
    }
}

/**
 * Dialog listing all tools. Tools that need NFC are disabled in
 * editor only mode.
 */
@Composable
private fun ToolsDialog(
    isEditorOnly: Boolean,
    onDismissRequest: () -> Unit,
    onToolClick: (MainMenuTool) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("dialog_tools"),
        title = {
            Text(
                text = stringResource(R.string.dialog_tools_menu_title),
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(MainMenuTool.entries) { tool ->
                    val enabled = !(tool.needsNfc && isEditorOnly)
                    val contentAlpha = if (enabled) 1f else 0.38f
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(enabled = enabled, role = Role.Button) {
                                onToolClick(tool)
                            }
                            .testTag("tool_${tool.name}"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                            .copy(alpha = if (enabled) 0.5f else 0.2f),
                        border = BorderStroke(
                            1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconBox(
                                icon = painterResource(tool.iconRes),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = contentAlpha),
                                background = MaterialTheme.colorScheme.primaryContainer
                                    .copy(alpha = if (enabled) 0.45f else 0.2f),
                                boxSize = 34,
                                iconSize = 20
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = stringResource(tool.titleRes),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismissRequest,
                modifier = Modifier.testTag("btn_close_tools")
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

/**
 * Rounded square with a tinted icon in its center.
 */
@Composable
private fun IconBox(
    icon: Painter,
    tint: Color,
    background: Color,
    boxSize: Int,
    iconSize: Int
) {
    Box(
        modifier = Modifier
            .size(boxSize.dp)
            .clip(RoundedCornerShape((boxSize / 4).dp))
            .background(background),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize.dp)
        )
    }
}

/**
 * Large card with a centered icon, a title and a short description.
 * Used for "Read Tag" and "Write Tag".
 */
@Composable
private fun PrimaryActionCard(
    title: String,
    subtitle: String,
    icon: Painter,
    enabled: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val contentAlpha = if (enabled) 1f else 0.35f
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 104.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (enabled) accentColor.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            IconBox(
                icon = icon,
                tint = if (enabled) accentColor
                    else MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                background = if (enabled) accentColor.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceVariant,
                boxSize = 40,
                iconSize = 24
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                ),
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 11.sp,
                    lineHeight = 14.sp
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = contentAlpha),
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Compact card with an icon and a title. Used for "Tools" and "Help".
 */
@Composable
private fun SecondaryActionCard(
    title: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = 58.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconBox(
                icon = icon,
                tint = MaterialTheme.colorScheme.primary,
                background = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                boxSize = 32,
                iconSize = 18
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.5.sp
                ),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
