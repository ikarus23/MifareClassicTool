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

package de.syss.MifareClassicTool.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.syss.MifareClassicTool.ui.theme.LocalMctDarkTheme

/**
 * Tone of a [MctStatusCard]: good, needs attention or not available.
 */
enum class StatusTone { Success, Warning, Danger }

private data class StatusToneColors(
    val container: Color,
    val border: Color,
    val accent: Color,
    val onContainer: Color,
    val iconBed: Color,
    val onAccent: Color
)

/**
 * Get the container and content colors of a [StatusTone].
 * @param tone The tone of the status card.
 * @return The colors to use.
 */
@Composable
private fun statusToneColors(tone: StatusTone): StatusToneColors {
    val dark = LocalMctDarkTheme.current
    return when (tone) {
        StatusTone.Success -> if (dark) StatusToneColors(
            container = Color(0xFF11301F),
            border = Color(0xFF1F5C3A),
            accent = Color(0xFF57D08C),
            onContainer = Color(0xFFD9F5E4),
            iconBed = Color(0x3357D08C),
            onAccent = Color(0xFF0B2A18)
        ) else StatusToneColors(
            container = Color(0xFFE7F7ED),
            border = Color(0xFFB6E6C9),
            accent = Color(0xFF0B7A43),
            onContainer = Color(0xFF0B3D24),
            iconBed = Color(0x1F0B7A43),
            onAccent = Color.White
        )

        StatusTone.Warning -> if (dark) StatusToneColors(
            container = Color(0xFF32240F),
            border = Color(0xFF6A5220),
            accent = Color(0xFFF0B45E),
            onContainer = Color(0xFFFFE9C7),
            iconBed = Color(0x33F0B45E),
            onAccent = Color(0xFF2E1D00)
        ) else StatusToneColors(
            container = Color(0xFFFFF3E0),
            border = Color(0xFFF2D3A2),
            accent = Color(0xFFB26A00),
            onContainer = Color(0xFF4A2E00),
            iconBed = Color(0x1FB26A00),
            onAccent = Color.White
        )

        StatusTone.Danger -> if (dark) StatusToneColors(
            container = Color(0xFF3A1A1C),
            border = Color(0xFF6B2B2F),
            accent = Color(0xFFFF8A8A),
            onContainer = Color(0xFFFFDADA),
            iconBed = Color(0x33FF8A8A),
            onAccent = Color(0xFF3A0A0A)
        ) else StatusToneColors(
            container = Color(0xFFFDECEC),
            border = Color(0xFFF2C4C4),
            accent = Color(0xFFB3261E),
            onContainer = Color(0xFF4A1513),
            iconBed = Color(0x1FB3261E),
            onAccent = Color.White
        )
    }
}

/**
 * Large status card with a title, a subtitle, a status icon and an
 * optional action button.
 * @param title The title.
 * @param subtitle The subtitle.
 * @param tone The tone (color) of the card.
 * @param icon The status icon.
 * @param modifier Modifier of the card.
 * @param actionText Label of the optional action button.
 * @param onActionClick Invoked when the action button is clicked.
 */
@Composable
fun MctStatusCard(
    title: String,
    subtitle: String,
    tone: StatusTone,
    icon: Painter,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    val colors = statusToneColors(tone)

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = colors.container,
        border = BorderStroke(1.dp, colors.border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 21.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.onContainer
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = colors.onContainer.copy(alpha = 0.78f)
                )
                if (!actionText.isNullOrBlank() && onActionClick != null) {
                    Spacer(Modifier.height(14.dp))
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.accent,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = onActionClick)
                    ) {
                        Text(
                            text = actionText,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.onAccent
                        )
                    }
                }
            }

            Spacer(Modifier.width(14.dp))

            Box(
                modifier = Modifier
                    .size(78.dp)
                    .clip(CircleShape)
                    .background(colors.iconBed),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = icon,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = colors.accent
                )
            }
        }
    }
}
