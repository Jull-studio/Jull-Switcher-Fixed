package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountSessionItem
import com.example.muse.MuseUsageParser
import com.example.ui.MainUiState
import com.example.ui.components.NeuPressable
import com.example.ui.components.neuRaisedSurface
import com.example.ui.components.neuSunkenSurface
import com.example.ui.components.parseAccountColor
import com.example.ui.theme.MonoCaptionStyle
import com.example.ui.theme.NeuAccent
import com.example.ui.theme.NeuAccentContainer
import com.example.ui.theme.NeuBase
import com.example.ui.theme.NeuDanger
import com.example.ui.theme.NeuOnAccent
import com.example.ui.theme.NeuSuccess
import com.example.ui.theme.NeuSurfaceSunken
import com.example.ui.theme.NeuTextMuted
import com.example.ui.theme.NeuTextPrimary
import com.example.ui.theme.NeuTextSecondary
import com.example.ui.theme.NeuWarning

@Composable
fun MuseUsageScreen(
    uiState: MainUiState,
    bottomDockPadding: Dp,
    onCheckUsage: (AccountSessionItem) -> Unit,
    onCheckAllUsage: (List<AccountSessionItem>) -> Unit,
    isCheckingAll: Boolean,
    checkingAllCurrent: Int,
    checkingAllTotal: Int,
    onOpenAccount: (Long) -> Unit,
    onAddMuseAccount: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val museAccounts = uiState.museSessionsSortedByReset

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(NeuBase)
            .testTag("muse_usage_screen"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomDockPadding + 28.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.muse_summary_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = NeuTextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (museAccounts.isNotEmpty()) {
                    NeuPressable(
                        onClick = { onCheckAllUsage(museAccounts) },
                        enabled = !isCheckingAll,
                        cornerRadius = 12.dp,
                        fillColor = NeuAccentContainer,
                        borderColor = NeuAccent.copy(alpha = 0.45f),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("muse_check_all_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (isCheckingAll) {
                                CircularProgressIndicator(
                                    color = NeuAccent,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(
                                        R.string.muse_checking_all_progress,
                                        checkingAllCurrent,
                                        checkingAllTotal,
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeuAccent,
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Refresh,
                                    contentDescription = null,
                                    tint = NeuAccent,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = stringResource(R.string.muse_check_all),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NeuAccent,
                                )
                            }
                        }
                    }
                }
            }
        }

        if (museAccounts.isEmpty()) {
            item(key = "empty_muse") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .neuRaisedSurface(cornerRadius = 20.dp)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .neuSunkenSurface(cornerRadius = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Analytics,
                            contentDescription = null,
                            tint = NeuAccent,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                    Text(
                        text = stringResource(R.string.muse_summary_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NeuTextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(R.string.muse_summary_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeuTextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Button(
                        onClick = onAddMuseAccount,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = NeuAccent,
                            contentColor = NeuOnAccent,
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("empty_add_muse_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.muse_add_account_cta))
                    }
                }
            }
        } else {
            items(museAccounts, key = { it.account.id }) { item ->
                MuseAccountSummaryCard(
                    item = item,
                    isCheckingAll = isCheckingAll,
                    checkFailed = item.account.id in uiState.runtimeState.failedUsageCheckAccountIds,
                    onCheckUsage = { onCheckUsage(item) },
                    onOpen = { onOpenAccount(item.account.id) },
                )
            }
        }
    }
}

@Composable
private fun MuseAccountSummaryCard(
    item: AccountSessionItem,
    isCheckingAll: Boolean,
    checkFailed: Boolean,
    onCheckUsage: () -> Unit,
    onOpen: () -> Unit,
) {
    val account = item.account
    val accountColor = parseAccountColor(account.colorHex)
    val unreadable = stringResource(R.string.muse_unreadable)
    val usedPercent = account.usagePercent
    val progressColor = usageThresholdColor(usedPercent, accountColor)
    var expanded by remember(account.id) { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .neuRaisedSurface(cornerRadius = 18.dp)
            .clickable { expanded = !expanded }
            .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 10.dp)
            .testTag("muse_card_${account.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        // Compact header row: color dot + name + label + icon Cek usage + Buka
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(accountColor),
            )
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = account.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = NeuTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (account.label.isNotBlank()) {
                    Text(
                        text = account.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = accountColor,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(accountColor.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
                if (account.usageReminderScheduled) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = stringResource(R.string.muse_reminder_scheduled),
                        tint = NeuSuccess,
                        modifier = Modifier.size(14.dp),
                    )
                }
                if (checkFailed) {
                    Text(
                        text = stringResource(R.string.muse_check_failed_badge),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = NeuWarning,
                        maxLines = 1,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(NeuWarning.copy(alpha = 0.16f))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                            .testTag("muse_check_failed_${account.id}"),
                    )
                }
            }

            IconButton(
                onClick = onCheckUsage,
                enabled = !isCheckingAll,
                modifier = Modifier.testTag("muse_check_usage_${account.id}"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = stringResource(R.string.muse_check_usage),
                    tint = if (!isCheckingAll) NeuAccent else NeuTextMuted,
                    modifier = Modifier.size(20.dp),
                )
            }

            NeuPressable(
                onClick = onOpen,
                cornerRadius = 10.dp,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .padding(end = 6.dp)
                    .testTag("muse_open_account_${account.id}"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        tint = NeuTextPrimary,
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = stringResource(R.string.action_open),
                        style = MaterialTheme.typography.labelMedium,
                        color = NeuTextPrimary,
                    )
                }
            }
        }

        // Progress bar always accompanied by percentage text
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(NeuSurfaceSunken),
            ) {
                if (usedPercent != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((usedPercent.coerceIn(0, 100)) / 100f)
                            .height(7.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(progressColor),
                    )
                }
            }
            Text(
                text = if (usedPercent != null) {
                    stringResource(R.string.muse_used_format, usedPercent)
                } else {
                    unreadable
                },
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (usedPercent != null) progressColor else NeuTextMuted,
                maxLines = 1,
            )
        }

        // Compact footer: reset date + last checked time + expand chevron for tokens
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = account.usageResetText?.takeIf { it.isNotBlank() } ?: unreadable,
                style = if (!account.usageResetText.isNullOrBlank()) MonoCaptionStyle else MaterialTheme.typography.labelSmall,
                color = if (!account.usageResetText.isNullOrBlank()) NeuTextPrimary else NeuTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (account.usageLastCheckedAt > 0L) {
                    stringResource(
                        R.string.muse_last_checked_short,
                        MuseUsageParser.formatCheckedTime(account.usageLastCheckedAt),
                    )
                } else {
                    stringResource(R.string.muse_never_checked)
                },
                style = MaterialTheme.typography.labelSmall,
                color = NeuTextMuted,
                maxLines = 1,
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                contentDescription = null,
                tint = NeuTextMuted,
                modifier = Modifier
                    .padding(start = 2.dp)
                    .size(16.dp),
            )
        }

        // Token info only shown when card is expanded, labeled strictly as read from the Usage page.
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, end = 8.dp)
                    .neuSunkenSurface(cornerRadius = 10.dp)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.muse_label_tokens_usage),
                    style = MaterialTheme.typography.labelSmall,
                    color = NeuTextSecondary,
                )
                Text(
                    text = account.usageRemainingTokens?.takeIf { it.isNotBlank() } ?: unreadable,
                    style = if (!account.usageRemainingTokens.isNullOrBlank()) MonoCaptionStyle else MaterialTheme.typography.labelSmall,
                    color = if (!account.usageRemainingTokens.isNullOrBlank()) NeuTextPrimary else NeuTextMuted,
                )
            }
        }
    }
}

internal fun usageThresholdColor(percent: Int?, fallback: Color): Color {
    if (percent == null) return fallback
    return when {
        percent > 90 -> NeuDanger
        percent >= 70 -> NeuWarning
        else -> NeuSuccess
    }
}
