package com.focuslock.core.designsystem.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors

@Composable
fun FocusLockSearchInput(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val colors = LocalFocusLockColors.current
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = FocusLockSpacing.InputHeight),
        singleLine = true,
        textStyle = FocusLockTextStyles.Body,
        placeholder = {
            Text(
                text = placeholder,
                style = FocusLockTextStyles.Body,
                color = colors.secondaryText
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = colors.secondaryText
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Outlined.Clear,
                        contentDescription = "Clear search",
                        tint = colors.secondaryText
                    )
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.secondarySurface,
            unfocusedContainerColor = colors.secondarySurface,
            focusedBorderColor = colors.primaryAccent,
            unfocusedBorderColor = colors.divider,
            focusedTextColor = colors.primaryText,
            unfocusedTextColor = colors.primaryText,
            cursorColor = colors.primaryAccent
        )
    )
}

@Composable
fun FocusLockNumericInput(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false
) {
    val colors = LocalFocusLockColors.current
    OutlinedTextField(
        value = value,
        onValueChange = { raw ->
            onValueChange(raw.filter { it.isDigit() }.take(4))
        },
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = FocusLockSpacing.InputHeight),
        singleLine = true,
        isError = isError,
        label = { Text(label, style = FocusLockTextStyles.Metadata) },
        supportingText = supportingText?.let {
            {
                Text(
                    text = it,
                    style = FocusLockTextStyles.Metadata,
                    color = if (isError) colors.error else colors.secondaryText
                )
            }
        },
        textStyle = FocusLockTextStyles.TabularMetric,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions.Default,
        shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.secondarySurface,
            unfocusedContainerColor = colors.secondarySurface,
            focusedBorderColor = colors.primaryAccent,
            unfocusedBorderColor = colors.divider,
            errorBorderColor = colors.error,
            focusedTextColor = colors.primaryText,
            unfocusedTextColor = colors.primaryText,
            cursorColor = colors.primaryAccent
        )
    )
}

@Composable
fun FocusLockDurationStepper(
    minutes: Int,
    onMinutesChange: (Int) -> Unit,
    minMinutes: Int,
    maxMinutes: Int,
    formattedValue: String,
    modifier: Modifier = Modifier,
    stepMinutes: Int = 5
) {
    val colors = LocalFocusLockColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
        color = colors.secondarySurface,
        border = BorderStroke(1.dp, colors.divider)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { onMinutesChange((minutes - stepMinutes).coerceAtLeast(minMinutes)) },
                enabled = minutes > minMinutes,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = "Decrease duration by $stepMinutes minutes" }
            ) {
                Icon(
                    imageVector = Icons.Outlined.Remove,
                    contentDescription = null,
                    tint = if (minutes > minMinutes) colors.primaryText else colors.divider
                )
            }

            Text(
                text = formattedValue,
                style = FocusLockTextStyles.ScreenTitle.copy(
                    fontFamily = FocusLockTextStyles.TabularMetric.fontFamily
                ),
                color = colors.primaryText
            )

            IconButton(
                onClick = { onMinutesChange((minutes + stepMinutes).coerceAtMost(maxMinutes)) },
                enabled = minutes < maxMinutes,
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = "Increase duration by $stepMinutes minutes" }
            ) {
                Icon(
                    imageVector = Icons.Outlined.Add,
                    contentDescription = null,
                    tint = if (minutes < maxMinutes) colors.primaryAccent else colors.divider
                )
            }
        }
    }
}
