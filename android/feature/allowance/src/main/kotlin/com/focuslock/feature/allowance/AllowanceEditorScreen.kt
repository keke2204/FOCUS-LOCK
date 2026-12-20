package com.focuslock.feature.allowance

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.validation.InputValidator
import com.focuslock.core.common.validation.ValidationResult
import com.focuslock.core.designsystem.components.BadgeTone
import com.focuslock.core.designsystem.components.FocusLockAppIcon
import com.focuslock.core.designsystem.components.FocusLockCard
import com.focuslock.core.designsystem.components.FocusLockDurationStepper
import com.focuslock.core.designsystem.components.FocusLockMessageBanner
import com.focuslock.core.designsystem.components.FocusLockNumericInput
import com.focuslock.core.designsystem.components.FocusLockPrimaryButton
import com.focuslock.core.designsystem.components.FocusLockSecondaryButton
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors

data class AllowanceEditorArgs(
    val packageName: String,
    val appName: String,
    val dailyLimitMinutes: Int,
    val activeDaysMask: Int,
    val isPaused: Boolean,
    val autoRestrict: Boolean,
    val recoveryCooldownMinutes: Int,
    val consumedSecondsToday: Long,
    val resetTimeFormatted: String
)

@Composable
fun AllowanceEditorScreen(
    args: AllowanceEditorArgs,
    onSave: (
        limitMinutes: Int,
        activeDaysMask: Int,
        isPaused: Boolean,
        autoRestrict: Boolean,
        recoveryCooldownMinutes: Int
    ) -> Unit,
    onRemoveApp: () -> Unit,
    onOpenResetSettings: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFocusLockColors.current
    var minutes by remember(args.packageName) { mutableIntStateOf(args.dailyLimitMinutes) }
    var minutesInput by remember(args.packageName) { mutableStateOf(args.dailyLimitMinutes.toString()) }
    var daysMask by remember(args.packageName) { mutableIntStateOf(args.activeDaysMask) }
    var isPaused by remember(args.packageName) { mutableStateOf(args.isPaused) }
    var autoRestrict by remember(args.packageName) { mutableStateOf(args.autoRestrict) }
    var cooldownMinutes by remember(args.packageName) { mutableIntStateOf(args.recoveryCooldownMinutes) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val dayLabels = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")
    val quickPresets = listOf(10, 15, 20, 30, 45, 60)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(
            horizontal = FocusLockSpacing.HorizontalScreenPadding,
            vertical = FocusLockSpacing.Standard
        ),
        verticalArrangement = Arrangement.spacedBy(FocusLockSpacing.Section)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Navigate back",
                        tint = colors.primaryText
                    )
                }
                FocusLockAppIcon(packageName = args.packageName, appName = args.appName, size = 40.dp)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = args.appName,
                        style = FocusLockTextStyles.ScreenTitle,
                        color = colors.primaryText
                    )
                    Text(
                        text = "Used today: ${DurationFormatter.formatFloorMinutes(args.consumedSecondsToday)}",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                }
            }
        }

        if (validationError != null) {
            item {
                FocusLockMessageBanner(
                    title = "Invalid allowance configuration",
                    body = validationError!!,
                    tone = BadgeTone.ERROR
                )
            }
        }

        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "DAILY ALLOWANCE",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    FocusLockDurationStepper(
                        minutes = minutes,
                        onMinutesChange = { updated ->
                            minutes = updated
                            minutesInput = updated.toString()
                            validationError = null
                        },
                        minMinutes = InputValidator.MIN_ALLOWANCE_MINUTES,
                        maxMinutes = InputValidator.MAX_ALLOWANCE_MINUTES,
                        stepMinutes = 5,
                        formattedValue = DurationFormatter.formatMinutesReadable(minutes)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickPresets.forEach { preset ->
                            FilterChip(
                                selected = minutes == preset,
                                onClick = {
                                    minutes = preset
                                    minutesInput = preset.toString()
                                    validationError = null
                                },
                                label = { Text("${preset}m") },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = colors.primaryAccent.copy(alpha = 0.2f),
                                    selectedLabelColor = colors.primaryAccent
                                )
                            )
                        }
                    }

                    FocusLockNumericInput(
                        value = minutesInput,
                        onValueChange = { raw ->
                            minutesInput = raw
                            raw.toIntOrNull()?.let { parsed ->
                                if (parsed in InputValidator.MIN_ALLOWANCE_MINUTES..InputValidator.MAX_ALLOWANCE_MINUTES) {
                                    minutes = parsed
                                    validationError = null
                                }
                            }
                        },
                        label = "Exact minutes (1–1440)",
                        supportingText = "Daily reset occurs at ${args.resetTimeFormatted}"
                    )
                }
            }
        }

        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "ACTIVE WEEKDAYS",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        dayLabels.forEach { (dow, letter) ->
                            val bit = 1 shl (dow - 1)
                            val active = (daysMask and bit) != 0
                            Surface(
                                modifier = Modifier
                                    .defaultMinSize(minWidth = 40.dp, minHeight = 44.dp)
                                    .clickable {
                                        daysMask = daysMask xor bit
                                        validationError = null
                                    },
                                shape = RoundedCornerShape(FocusLockSpacing.RadiusSmall),
                                color = if (active) colors.primaryAccent.copy(alpha = 0.18f) else colors.elevatedSurface,
                                border = BorderStroke(1.dp, if (active) colors.primaryAccent else colors.divider)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = letter,
                                        style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (active) colors.primaryAccent else colors.secondaryText
                                    )
                                }
                            }
                        }
                    }
                    FocusLockSecondaryButton(
                        text = "Change daily reset time (${args.resetTimeFormatted})",
                        onClick = onOpenResetSettings
                    )
                }
            }
        }

        item {
            FocusLockCard {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Automatic restriction",
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = "Request foreground lock when daily allowance reaches 0m",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        Switch(
                            checked = autoRestrict,
                            onCheckedChange = { autoRestrict = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onPrimaryAccent,
                                checkedTrackColor = colors.primaryAccent
                            )
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pause allowance",
                                style = FocusLockTextStyles.BodyLarge,
                                color = colors.primaryText
                            )
                            Text(
                                text = "Temporarily suspend limits without deleting configuration",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                        }
                        Switch(
                            checked = isPaused,
                            onCheckedChange = { isPaused = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = colors.onPrimaryAccent,
                                checkedTrackColor = colors.primaryAccent
                            )
                        )
                    }

                    Text(
                        text = "Deliberate emergency recovery pause: $cooldownMinutes min",
                        style = FocusLockTextStyles.Metadata,
                        color = colors.secondaryText
                    )
                    FocusLockDurationStepper(
                        minutes = cooldownMinutes,
                        onMinutesChange = { cooldownMinutes = it },
                        minMinutes = 1,
                        maxMinutes = 30,
                        stepMinutes = 1,
                        formattedValue = "$cooldownMinutes min"
                    )
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FocusLockPrimaryButton(
                    text = "Save Allowance",
                    onClick = {
                        val parsed = minutesInput.toIntOrNull() ?: minutes
                        val minCheck = InputValidator.validateAllowanceMinutes(parsed)
                        val dayCheck = InputValidator.validateActiveDaysMask(daysMask)
                        when {
                            minCheck is ValidationResult.Invalid -> validationError = minCheck.message
                            dayCheck is ValidationResult.Invalid -> validationError = dayCheck.message
                            else -> onSave(parsed, daysMask, isPaused, autoRestrict, cooldownMinutes)
                        }
                    }
                )
                FocusLockSecondaryButton(
                    text = "Stop managing ${args.appName}",
                    onClick = onRemoveApp
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
