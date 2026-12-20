package com.focuslock.core.designsystem.components

import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.model.ManagedAppSnapshot
import com.focuslock.core.common.model.RestrictionEngineState
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors

@Composable
fun FocusLockProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp,
    fillColor: Color? = null,
    accessibilityLabel: String? = null
) {
    val colors = LocalFocusLockColors.current
    val clamped = progress.coerceIn(0f, 1f)
    val resolvedColor = fillColor ?: when {
        clamped >= 1f -> colors.error
        clamped >= 0.8f -> colors.warning
        else -> colors.primaryAccent
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(height))
            .background(colors.elevatedSurface)
            .semantics {
                if (accessibilityLabel != null) {
                    contentDescription = accessibilityLabel
                }
            }
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(height))
                    .background(resolvedColor)
            )
        }
    }
}

@Composable
fun FocusLockAppIcon(
    packageName: String,
    appName: String,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp
) {
    val colors = LocalFocusLockColors.current
    val context = LocalContext.current
    val iconBitmap: ImageBitmap? = remember(packageName) {
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawableToBitmap(drawable).asImageBitmap()
        }.getOrNull()
    }

    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(10.dp),
        color = colors.elevatedSurface,
        border = BorderStroke(1.dp, colors.divider)
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap,
                contentDescription = "$appName icon",
                modifier = Modifier.padding(4.dp)
            )
        } else {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = appName.take(1).uppercase(),
                    style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = colors.primaryText
                )
            }
        }
    }
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable && drawable.bitmap != null) {
        return drawable.bitmap
    }
    val width = drawable.intrinsicWidth.coerceAtLeast(64)
    val height = drawable.intrinsicHeight.coerceAtLeast(64)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, canvas.width, canvas.height)
    drawable.draw(canvas)
    return bitmap
}

@Composable
fun FocusLockAppRow(
    app: ManagedAppSnapshot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFocusLockColors.current
    val usedMin = (app.consumedSeconds / 60L).toInt()
    val remainingMin = (app.remainingSeconds / 60L).toInt()
    val statusBadge = when (app.restrictionState) {
        RestrictionEngineState.RESTRICTION_ACTIVE -> "RESTRICTED" to BadgeTone.ERROR
        RestrictionEngineState.RESTRICTION_REQUESTED -> "REQUESTED" to BadgeTone.WARNING
        RestrictionEngineState.LIMIT_REACHED -> "LIMIT REACHED" to BadgeTone.ERROR
        RestrictionEngineState.RESTRICTION_FAILED -> "FAILED" to BadgeTone.ERROR
        RestrictionEngineState.PERMISSION_REQUIRED -> "PERMISSION NEEDED" to BadgeTone.WARNING
        RestrictionEngineState.RECOVERY_REQUIRED -> "RECOVERY NEEDED" to BadgeTone.WARNING
        RestrictionEngineState.MONITORING -> if (app.isPaused) "PAUSED" to BadgeTone.NEUTRAL else "ACTIVE" to BadgeTone.ACCENT
        RestrictionEngineState.NOT_CONFIGURED -> if (app.isPaused) "PAUSED" to BadgeTone.NEUTRAL else "UNCONFIGURED" to BadgeTone.NEUTRAL
    }

    val a11ySummary = "${app.appName}, used $usedMin of ${app.dailyAllowanceMinutes} minutes, " +
        "$remainingMin minutes remaining, status ${statusBadge.first}"

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 68.dp)
            .clip(RoundedCornerShape(FocusLockSpacing.RadiusStandard))
            .clickable(onClick = onClick)
            .semantics(mergeDescendants = true) {
                contentDescription = a11ySummary
            },
        shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
        color = colors.secondarySurface,
        border = BorderStroke(1.dp, colors.divider)
    ) {
        Column(
            modifier = Modifier.padding(FocusLockSpacing.Standard),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FocusLockAppIcon(
                    packageName = app.packageName,
                    appName = app.appName,
                    size = 42.dp
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = app.appName,
                            style = FocusLockTextStyles.BodyLarge,
                            color = colors.primaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (app.restrictionState == RestrictionEngineState.RESTRICTION_ACTIVE) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = colors.error,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Text(
                        text = if (!app.isInstalled) {
                            "App uninstalled • configuration preserved"
                        } else {
                            "${DurationFormatter.formatFloorMinutes(app.consumedSeconds)} of " +
                                "${DurationFormatter.formatMinutes(app.dailyAllowanceMinutes)} used"
                        },
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                FocusLockStatusBadge(label = statusBadge.first, tone = statusBadge.second)
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Outlined.ChevronRight,
                    contentDescription = null,
                    tint = colors.secondaryText,
                    modifier = Modifier.size(18.dp)
                )
            }

            if (app.isSelected && app.dailyAllowanceMinutes > 0 && !app.isPaused) {
                FocusLockProgressBar(
                    progress = app.progressFraction,
                    height = 5.dp,
                    fillColor = when (app.restrictionState) {
                        RestrictionEngineState.RESTRICTION_ACTIVE,
                        RestrictionEngineState.LIMIT_REACHED -> colors.error
                        else -> null
                    }
                )
            }
        }
    }
}

@Composable
fun FocusLockEmptyState(
    title: String,
    description: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = LocalFocusLockColors.current
    FocusLockCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Apps,
                contentDescription = null,
                tint = colors.secondaryText,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = title,
                style = FocusLockTextStyles.SectionTitle,
                color = colors.primaryText
            )
            Text(
                text = description,
                style = FocusLockTextStyles.Body,
                color = colors.secondaryText
            )
            if (actionText != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                FocusLockPrimaryButton(
                    text = actionText,
                    onClick = onAction
                )
            }
        }
    }
}

@Composable
fun FocusLockMessageBanner(
    title: String,
    body: String,
    tone: BadgeTone,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = LocalFocusLockColors.current
    val accent = when (tone) {
        BadgeTone.ACCENT -> colors.primaryAccent
        BadgeTone.WARNING -> colors.warning
        BadgeTone.ERROR -> colors.error
        BadgeTone.NEUTRAL -> colors.secondaryText
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
        color = accent.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.40f))
    ) {
        Column(
            modifier = Modifier.padding(FocusLockSpacing.Standard),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (tone == BadgeTone.ERROR || tone == BadgeTone.WARNING) {
                        Icons.Outlined.WarningAmber
                    } else {
                        Icons.Outlined.Info
                    },
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = title,
                    style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.primaryText
                )
            }
            Text(
                text = body,
                style = FocusLockTextStyles.Body,
                color = colors.secondaryText
            )
            if (actionLabel != null && onAction != null) {
                FocusLockTextButton(
                    text = actionLabel,
                    onClick = onAction,
                    isAccent = tone != BadgeTone.ERROR
                )
            }
        }
    }
}
