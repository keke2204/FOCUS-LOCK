package com.focuslock.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors

enum class BadgeTone {
    NEUTRAL,
    ACCENT,
    WARNING,
    ERROR
}

@Composable
fun FocusLockCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalFocusLockColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
        color = if (elevated) colors.elevatedSurface else colors.secondarySurface,
        border = BorderStroke(1.dp, colors.divider),
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(
            modifier = Modifier.padding(FocusLockSpacing.Standard),
            content = content
        )
    }
}

@Composable
fun FocusLockDivider(modifier: Modifier = Modifier) {
    val colors = LocalFocusLockColors.current
    HorizontalDivider(
        modifier = modifier,
        thickness = 1.dp,
        color = colors.divider
    )
}

@Composable
fun FocusLockSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    action: (@Composable () -> Unit)? = null
) {
    val colors = LocalFocusLockColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .semantics { heading() }
        ) {
            Text(
                text = title,
                style = FocusLockTextStyles.SectionTitle,
                color = colors.primaryText
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = FocusLockTextStyles.Metadata,
                    color = colors.secondaryText,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        if (action != null) {
            action()
        }
    }
}

@Composable
fun FocusLockStatusBadge(
    label: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier
) {
    val colors = LocalFocusLockColors.current
    val (bg, fg, border) = when (tone) {
        BadgeTone.NEUTRAL -> Triple(
            colors.elevatedSurface,
            colors.secondaryText,
            colors.divider
        )
        BadgeTone.ACCENT -> Triple(
            colors.primaryAccent.copy(alpha = 0.14f),
            colors.primaryAccent,
            colors.primaryAccent.copy(alpha = 0.35f)
        )
        BadgeTone.WARNING -> Triple(
            colors.warning.copy(alpha = 0.14f),
            colors.warning,
            colors.warning.copy(alpha = 0.35f)
        )
        BadgeTone.ERROR -> Triple(
            colors.error.copy(alpha = 0.14f),
            colors.error,
            colors.error.copy(alpha = 0.35f)
        )
    }

    Box(
        modifier = modifier
            .background(bg, RoundedCornerShape(FocusLockSpacing.RadiusSmall))
            .border(1.dp, border, RoundedCornerShape(FocusLockSpacing.RadiusSmall))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = FocusLockTextStyles.Metadata.copy(fontWeight = FontWeight.SemiBold),
            color = fg
        )
    }
}
