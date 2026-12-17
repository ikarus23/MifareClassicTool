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

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Typeface
import android.text.Spanned
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.text.style.UnderlineSpan
import android.util.Log
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.text.HtmlCompat
import de.syss.MifareClassicTool.R

private const val LOG_TAG = "MctDialogs"
private const val URL_TAG = "URL"

/**
 * Emphasis of a button in a [MctMessageDialog].
 */
enum class MctDialogButtonStyle { Primary, Secondary, Danger }

/**
 * A button of a [MctMessageDialog].
 * @param labelRes Label of the button.
 * @param style Emphasis of the button.
 * @param onClick Invoked when the button is clicked.
 */
data class MctDialogButton(
    @param:StringRes val labelRes: Int,
    val style: MctDialogButtonStyle = MctDialogButtonStyle.Secondary,
    val onClick: () -> Unit
)

/**
 * Text with clickable links (URL annotations). Links are opened with an
 * [Intent.ACTION_VIEW]. If no app can handle a link (e.g. "market://"
 * links on devices without Google Play), nothing happens.
 * @param text The text with [URL_TAG] annotations.
 */
@Composable
private fun LinkText(text: AnnotatedString) {
    val context = LocalContext.current
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        onTextLayout = { layoutResult = it },
        modifier = Modifier.pointerInput(text) {
            detectTapGestures { position ->
                val offset = layoutResult?.getOffsetForPosition(position) ?: return@detectTapGestures
                val url = text.getStringAnnotations(URL_TAG, offset, offset)
                    .firstOrNull()?.item ?: return@detectTapGestures
                try {
                    context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
                } catch (e: ActivityNotFoundException) {
                    Log.w(LOG_TAG, "No app found to open $url")
                }
            }
        }
    )
}

/**
 * Convert a message (a styled string resource or an HTML string) into
 * an [AnnotatedString]. Bold, italic, underline and links are kept.
 * @param message The message. Plain strings containing HTML markup
 * (e.g. CDATA resources) are parsed as HTML first.
 * @return The styled text.
 */
@Composable
private fun rememberStyledText(message: CharSequence): AnnotatedString {
    val linkColor = MaterialTheme.colorScheme.primary
    // Spanned objects are recreated on each call of getText() and are never
    // equal (their spans do not implement equals()). Key on the text instead
    // to avoid an endless recomposition loop.
    return remember(message.toString(), linkColor) {
        val spanned: CharSequence = if (message !is Spanned && message.contains('<')) {
            HtmlCompat.fromHtml(message.toString(), HtmlCompat.FROM_HTML_MODE_LEGACY)
        } else {
            message
        }
        val text = spanned.toString()
        val trimStart = text.length - text.trimStart().length
        val trimmed = text.trim()
        buildAnnotatedString {
            append(trimmed)
            if (spanned is Spanned) {
                for (span in spanned.getSpans(0, spanned.length, Any::class.java)) {
                    val start = (spanned.getSpanStart(span) - trimStart).coerceIn(0, trimmed.length)
                    val end = (spanned.getSpanEnd(span) - trimStart).coerceIn(0, trimmed.length)
                    if (start >= end) continue
                    when (span) {
                        is StyleSpan -> when (span.style) {
                            Typeface.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                            Typeface.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                            Typeface.BOLD_ITALIC -> addStyle(SpanStyle(
                                fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic), start, end)
                        }
                        is UnderlineSpan -> addStyle(
                            SpanStyle(textDecoration = TextDecoration.Underline), start, end)
                        is URLSpan -> {
                            addStyle(SpanStyle(color = linkColor,
                                textDecoration = TextDecoration.Underline), start, end)
                            addStringAnnotation(URL_TAG, span.url, start, end)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Scrollable text for dialogs. Styled string resources and HTML strings
 * keep their formatting and their links are clickable.
 * @param message The message (styled text or HTML).
 */
@Composable
fun MctDialogText(message: CharSequence) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        LinkText(text = rememberStyledText(message))
    }
}

/**
 * Material 3 message dialog with an HTML message (links are clickable)
 * and one or more vertically stacked buttons, so that long translated
 * labels always fit.
 * @param title Title of the dialog.
 * @param message The message (styled text or HTML).
 * @param buttons The buttons of the dialog.
 * @param onDismissRequest Invoked on back press or outside tap.
 * @param testTag Test tag of the dialog.
 * @param icon Optional icon.
 * @param iconTint Tint of the icon. Use [Color.Unspecified] for colored icons.
 * @param extraContent Optional content shown below the message.
 */
@Composable
fun MctMessageDialog(
    title: String,
    message: CharSequence,
    buttons: List<MctDialogButton>,
    onDismissRequest: () -> Unit,
    testTag: String,
    icon: Painter? = null,
    iconTint: Color = MaterialTheme.colorScheme.primary,
    extraContent: (@Composable () -> Unit)? = null
) {
    val body = rememberStyledText(message)
    AlertDialog(
        onDismissRequest = onDismissRequest,
        shape = RoundedCornerShape(24.dp),
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag(testTag),
        icon = icon?.let {
            {
                Icon(
                    painter = it,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(36.dp)
                )
            }
        },
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                LinkText(text = body)
                extraContent?.invoke()
            }
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (button in buttons) {
                    val label = stringResource(button.labelRes)
                    val buttonModifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .testTag("btn_dialog_${button.labelRes}")
                    if (button.style == MctDialogButtonStyle.Primary) {
                        Button(
                            onClick = button.onClick,
                            shape = RoundedCornerShape(12.dp),
                            modifier = buttonModifier
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge
                                    .copy(fontWeight = FontWeight.Bold),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        OutlinedButton(
                            onClick = button.onClick,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (button.style == MctDialogButtonStyle.Danger) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            ),
                            modifier = buttonModifier
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge
                                    .copy(fontWeight = FontWeight.SemiBold),
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        dismissButton = null
    )
}

/**
 * Variant of [MctMessageDialog] using resources for the title and the icon.
 * @param titleRes Title of the dialog.
 * @param messageHtml Message, may contain HTML markup.
 * @param buttons The buttons of the dialog.
 * @param onDismissRequest Invoked on back press or outside tap.
 * @param testTag Test tag of the dialog.
 * @param iconRes Optional icon.
 */
@Composable
fun MctMessageDialog(
    @StringRes titleRes: Int,
    messageHtml: CharSequence,
    buttons: List<MctDialogButton>,
    onDismissRequest: () -> Unit,
    testTag: String,
    @DrawableRes iconRes: Int? = null
) {
    MctMessageDialog(
        title = stringResource(titleRes),
        message = messageHtml,
        buttons = buttons,
        onDismissRequest = onDismissRequest,
        testTag = testTag,
        icon = iconRes?.let { painterResource(it) }
    )
}

/**
 * Checkbox row used inside dialogs (e.g. "Do not show again").
 * @param checked State of the checkbox.
 * @param onCheckedChange Invoked when the row is toggled.
 * @param labelRes Label of the checkbox.
 */
@Composable
fun MctDialogCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    @StringRes labelRes: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .testTag("check_dialog_$labelRes"),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

/**
 * The "help me / donate" dialog shown after updates.
 * @param dontShowAgain State of the "do not show again" checkbox.
 * @param onDontShowAgainChange Invoked when the checkbox is toggled.
 * @param onDismissRequest Invoked on OK, back press or outside tap.
 * @param icon Icon of the dialog.
 */
@Composable
fun MctDonateDialog(
    dontShowAgain: Boolean,
    onDontShowAgainChange: (Boolean) -> Unit,
    onDismissRequest: () -> Unit,
    icon: Painter
) {
    MctMessageDialog(
        title = stringResource(R.string.dialog_donate_title),
        message = LocalResources.current.getText(R.string.dialog_donate),
        buttons = listOf(
            MctDialogButton(R.string.action_ok, MctDialogButtonStyle.Primary, onDismissRequest)
        ),
        onDismissRequest = onDismissRequest,
        testTag = "dialog_donate",
        icon = icon,
        extraContent = {
            MctDialogCheckbox(
                checked = dontShowAgain,
                onCheckedChange = onDontShowAgainChange,
                labelRes = R.string.action_do_not_show_again
            )
        }
    )
}
