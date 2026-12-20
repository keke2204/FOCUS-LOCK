package com.focuslock.feature.appselection

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.focuslock.core.common.format.DurationFormatter
import com.focuslock.core.common.model.ManagedAppSnapshot
import com.focuslock.core.designsystem.components.FocusLockAppIcon
import com.focuslock.core.designsystem.components.FocusLockAppRow
import com.focuslock.core.designsystem.components.FocusLockEmptyState
import com.focuslock.core.designsystem.components.FocusLockSearchInput
import com.focuslock.core.designsystem.components.FocusLockSectionHeader
import com.focuslock.core.designsystem.components.FocusLockTextButton
import com.focuslock.core.designsystem.theme.FocusLockSpacing
import com.focuslock.core.designsystem.theme.FocusLockTextStyles
import com.focuslock.core.designsystem.theme.LocalFocusLockColors

@Composable
fun AppManagementScreen(
    apps: List<ManagedAppSnapshot>,
    onToggleSelect: (ManagedAppSnapshot, Boolean) -> Unit,
    onEditAllowance: (String) -> Unit,
    onRefreshApps: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalFocusLockColors.current
    var query by remember { mutableStateOf("") }
    var showOnlySelected by remember { mutableStateOf(false) }

    val filtered = remember(apps, query, showOnlySelected) {
        apps.filter { app ->
            val matchesFilter = !showOnlySelected || app.isSelected
            val matchesQuery = query.isBlank() ||
                app.appName.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    val selectedCount = apps.count { it.isSelected }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(colors.background),
        contentPadding = PaddingValues(
            horizontal = FocusLockSpacing.HorizontalScreenPadding,
            vertical = FocusLockSpacing.Standard
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FocusLockSectionHeader(
                title = "Applications",
                subtitle = "$selectedCount configured • ${apps.size} eligible",
                action = {
                    FocusLockTextButton(
                        text = "Sync apps",
                        onClick = onRefreshApps,
                        isAccent = true
                    )
                }
            )
        }

        item {
            FocusLockSearchInput(
                query = query,
                onQueryChange = { query = it },
                placeholder = "Search installed apps..."
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showOnlySelected,
                    onClick = { showOnlySelected = false },
                    label = { Text("All (${apps.size})") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryAccent.copy(alpha = 0.18f),
                        selectedLabelColor = colors.primaryAccent
                    )
                )
                FilterChip(
                    selected = showOnlySelected,
                    onClick = { showOnlySelected = true },
                    label = { Text("Selected ($selectedCount)") },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = colors.primaryAccent.copy(alpha = 0.18f),
                        selectedLabelColor = colors.primaryAccent
                    )
                )
            }
        }

        if (filtered.isEmpty()) {
            item {
                FocusLockEmptyState(
                    title = if (apps.isEmpty()) "No launchable apps detected" else "No matching applications",
                    description = if (apps.isEmpty()) {
                        "Tap Sync apps to refresh launchable user applications from the device."
                    } else {
                        "Try clearing your search filter."
                    },
                    actionText = "Sync apps",
                    onAction = onRefreshApps
                )
            }
        } else {
            items(filtered, key = { it.packageName }) { app ->
                if (app.isSelected) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FocusLockAppRow(
                            app = app,
                            onClick = { onEditAllowance(app.packageName) }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Remaining: ${DurationFormatter.formatFloorMinutes(app.remainingSeconds)}",
                                style = FocusLockTextStyles.Metadata,
                                color = colors.secondaryText
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FocusLockTextButton(
                                    text = "Edit limit",
                                    onClick = { onEditAllowance(app.packageName) },
                                    isAccent = true
                                )
                                FocusLockTextButton(
                                    text = "Remove",
                                    onClick = { onToggleSelect(app, false) }
                                )
                            }
                        }
                    }
                } else {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onToggleSelect(app, true) },
                        shape = RoundedCornerShape(FocusLockSpacing.RadiusStandard),
                        color = colors.secondarySurface,
                        border = BorderStroke(1.dp, colors.divider)
                    ) {
                        Row(
                            modifier = Modifier.padding(FocusLockSpacing.Standard),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            FocusLockAppIcon(
                                packageName = app.packageName,
                                appName = app.appName,
                                size = 40.dp
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = FocusLockTextStyles.BodyLarge.copy(fontWeight = FontWeight.Medium),
                                    color = colors.primaryText
                                )
                                Text(
                                    text = app.packageName,
                                    style = FocusLockTextStyles.Metadata,
                                    color = colors.secondaryText
                                )
                            }
                            Switch(
                                checked = app.isSelected,
                                onCheckedChange = { checked -> onToggleSelect(app, checked) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = colors.onPrimaryAccent,
                                    checkedTrackColor = colors.primaryAccent
                                )
                            )
                        }
                    }
                }
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
