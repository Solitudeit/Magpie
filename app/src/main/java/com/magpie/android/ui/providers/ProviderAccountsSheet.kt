package com.magpie.android.ui.providers

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magpie.android.api.AccountRestDto
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.api.QuotaItemDto
import com.magpie.android.ui.common.AppleBadgePill
import com.magpie.android.ui.common.AppleConfirmDeleteDialog
import com.magpie.android.ui.common.AppleDesignTokens
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.AppleSwitch
import com.magpie.android.ui.common.BrandIconTile
import com.magpie.android.ui.common.MagpieMessageLocalizer
import com.magpie.android.ui.common.MochiModalSheet
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import kotlin.math.roundToInt
import com.magpie.android.ui.common.L

private data class ManagedOAuthAccount(
    val agent: String,
    val user: String,
    val alias: String,
    val plan: String,
    val active: Boolean,
    val enabled: Boolean,
    val lapsed: String,
    val capPercent: Int,
    val concurrencyLimit: Int?,
    val weight: Int,
    val rests: List<AccountRestDto>,
    val quotaSummary: String?,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProviderAccountsSheet(
    provider: ProviderItemDto,
    quotas: List<QuotaItemDto>,
    accentColor: Color,
    onAddAccount: () -> Unit,
    onReAuthAccount: (agent: String, user: String) -> Unit,
    onToggleAccount: (agent: String, user: String, enabled: Boolean) -> Unit,
    onSwitchPrimary: (agent: String, user: String) -> Unit,
    onReorderAccounts: (orderedUsers: List<String>) -> Unit,
    onLiftRest: (restKey: String, userLabel: String) -> Unit,
    onForgetAccount: (agent: String, user: String) -> Unit,
    onSetAccountAlias: (user: String, alias: String) -> Unit = { _, _ -> },
    onSetAccountCap: (user: String, capPercent: Int) -> Unit = { _, _ -> },
    onSetAccountConcurrency: (user: String, limit: Int?) -> Unit = { _, _ -> },
    onSetAccountWeight: (user: String, weight: Int) -> Unit = { _, _ -> },
    onToggleAutoSwitch: (Boolean) -> Unit = {},
    onToggleCapCareful: (Boolean) -> Unit = {},
    onToggleCapStop: (Boolean) -> Unit = {},
    onSetProviderRouting: (String) -> Unit = {},
    onDismiss: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val view = LocalView.current
    var forgetTarget by remember { mutableStateOf<ManagedOAuthAccount?>(null) }
    var aliasTarget by remember { mutableStateOf<ManagedOAuthAccount?>(null) }
    var capTarget by remember { mutableStateOf<ManagedOAuthAccount?>(null) }
    var concurrencyTarget by remember { mutableStateOf<ManagedOAuthAccount?>(null) }
    var weightTarget by remember { mutableStateOf<ManagedOAuthAccount?>(null) }

    val accounts = remember(provider, quotas) {
        buildManagedOAuthAccounts(provider, quotas)
    }
    val enabledCount = accounts.count { it.enabled }
    val nestedBg = if (apple.isDark) apple.tertiaryFill else apple.groupedBackground
    val hairlineBorder = if (apple.isDark) BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)) else null
    val hasAnyCap = accounts.any { it.capPercent > 0 } || provider.capStop || provider.capCareful

    MochiModalSheet(
        onDismiss = onDismiss,
        title = provider.name.ifBlank { provider.id },
        detents = listOf(MochiSheetDetent.Large),
    ) { _ ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BrandIconTile(
                    iconHint = provider.icon,
                    idHint = provider.preset.ifBlank { provider.id },
                    displayName = provider.name.ifBlank { provider.id },
                    fallbackColor = accentColor,
                    fallbackIcon = Icons.AutoMirrored.Rounded.Login,
                    size = 42.dp,
                    iconPadding = 7.dp,
                )
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = L(provider.name.ifBlank { provider.id }),
                        style = MaterialTheme.typography.titleLarge,
                        color = apple.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = L("共 ${accounts.size} 個帳號 · $enabledCount 個啟用中"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                    )
                }
            }

            Button(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    onAddAccount()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                shape = RoundedCornerShape(999.dp),
                border = hairlineBorder,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                    contentColor = if (apple.isDark) apple.label else Color.White,
                ),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(L("新增帳號"), fontWeight = FontWeight.SemiBold)
            }

            if (accounts.size > 1 || provider.routing.isNotBlank()) {
                val currentRouting = provider.routing.lowercase()
                val routingOptions = listOf(
                    "order" to "優先用主號",
                    "" to "最快重置優先",
                    "drain" to "榨乾單號再切",
                    "rotate" to "輪詢均衡",
                    "usage" to "剩餘最多優先",
                    "weight" to "按權重分配",
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = nestedBg,
                    border = hairlineBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = L("此平台多帳號分配模式"),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = apple.label,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            routingOptions.forEach { (mode, label) ->
                                QuickOptionChip(
                                    label = label,
                                    selected = currentRouting == mode,
                                    onClick = {
                                        if (currentRouting != mode) {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onSetProviderRouting(mode)
                                        }
                                    },
                                )
                            }
                        }
                        val routingDesc = when (currentRouting) {
                            "order" -> "已鎖定優先消耗第 1 位主號額度，主號用完、限流或報錯才依序切備用號。"
                            "" -> "核心預設：永遠優先挑最快重置週期的帳號，避免額度過期浪費（主號順序僅在平手時生效）。"
                            "drain" -> "集中用完目前帳號再切下一位；前號重置也不會中途搶回。"
                            "rotate" -> "每輪新對話依序輪流派發到不同帳號，平均分散流量。"
                            "usage" -> "每次請求優先選目前已用額度比例最低的帳號。"
                            "weight" -> "依各帳號設定的權重比例（×1 / ×3 等）分配請求。"
                            else -> "目前模式：$currentRouting"
                        }
                        Text(
                            text = L(routingDesc),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (currentRouting == "order") statusPalette.running.content else apple.secondaryLabel,
                        )
                        if (provider.isQuotaFirstRouting() && accounts.size > 1) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = statusPalette.warning.container,
                                border = BorderStroke(1.dp, statusPalette.warning.content.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = L("想讓「設為主號」優先扣額度？"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = statusPalette.warning.content,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = if (apple.isDark) apple.elevatedSurface else apple.cardSurface,
                                        border = BorderStroke(1.dp, statusPalette.warning.content.copy(alpha = 0.35f)),
                                        modifier = Modifier.clickable {
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            onSetProviderRouting("order")
                                        },
                                    ) {
                                        Text(
                                            text = L("切至優先用主號"),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = statusPalette.warning.content,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (accounts.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = nestedBg,
                    border = hairlineBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = L("此平台目前尚無已儲存的 OAuth 帳號，點擊上方「新增帳號」即可授權登入。"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = nestedBg,
                    border = hairlineBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        accounts.forEachIndexed { idx, acct ->
                            if (idx > 0) AppleInsetDivider(startIndent = 16.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                text = L(acct.alias.ifBlank { acct.user.ifBlank { "（未命名帳號）" } }),
                                                style = if (acct.alias.isNotBlank()) {
                                                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                                } else {
                                                    MonoTabularStyle.copy(fontWeight = FontWeight.SemiBold)
                                                },
                                                color = if (acct.enabled) apple.label else apple.secondaryLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false),
                                            )
                                            if (acct.active) {
                                                AppleBadgePill(
                                                    text = "主號",
                                                    contentColor = statusPalette.running.content,
                                                    containerColor = statusPalette.running.container,
                                                )
                                            }
                                            if (!acct.enabled) {
                                                AppleBadgePill(
                                                    text = "已停用",
                                                    contentColor = statusPalette.stopped.content,
                                                    containerColor = statusPalette.stopped.container,
                                                )
                                            }
                                        }
                                        val metaLine = buildList {
                                            if (acct.alias.isNotBlank() && acct.user.isNotBlank()) add(acct.user)
                                            if (acct.plan.isNotBlank()) add(acct.plan)
                                            if (!acct.quotaSummary.isNullOrBlank()) add(acct.quotaSummary)
                                        }.joinToString(" · ")
                                        if (metaLine.isNotBlank()) {
                                            Text(
                                                text = L(metaLine),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = apple.secondaryLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (acct.lapsed.isNotBlank()) {
                                            Text(
                                                text = L("授權失效：${MagpieMessageLocalizer.localizeErrorOrHint(acct.lapsed, acct.lapsed)}"),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = statusPalette.error.content,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                    if (acct.user.isNotBlank()) {
                                        AppleSwitch(
                                            checked = acct.enabled,
                                            onCheckedChange = { enabled ->
                                                onToggleAccount(acct.agent, acct.user, enabled)
                                            },
                                        )
                                    }
                                }

                                // Per-account scheduling pills (Usage Cap, Concurrency, Weight, Alias)
                                if (acct.user.isNotBlank()) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        AccountControlPill(
                                            label = if (acct.capPercent > 0) "上限 ${acct.capPercent}%" else "額度上限",
                                            active = acct.capPercent > 0,
                                            accentColor = statusPalette.warning.content,
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                capTarget = acct
                                            },
                                        )
                                        val concurrencyLabel = when (acct.concurrencyLimit) {
                                            null -> "併發預設"
                                            0 -> "併發不限"
                                            else -> "併發 ${acct.concurrencyLimit}"
                                        }
                                        AccountControlPill(
                                            label = concurrencyLabel,
                                            active = acct.concurrencyLimit != null,
                                            accentColor = apple.blue,
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                concurrencyTarget = acct
                                            },
                                        )
                                        if (accounts.size > 1 || acct.weight > 1) {
                                            AccountControlPill(
                                                label = "權重 ×${acct.weight}",
                                                active = acct.weight > 1,
                                                accentColor = statusPalette.running.content,
                                                onClick = {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                    weightTarget = acct
                                                },
                                            )
                                        }
                                        AccountControlPill(
                                            label = if (acct.alias.isNotBlank()) "改備註" else "加備註",
                                            active = false,
                                            accentColor = apple.label,
                                            leadingIcon = Icons.Rounded.Edit,
                                            onClick = {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                aliasTarget = acct
                                            },
                                        )
                                    }
                                }

                                acct.rests.forEach { rest ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = statusPalette.warning.container,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Text(
                                                text = L("冷卻中：${rest.why.ifBlank { rest.error.ifBlank { "HTTP ${rest.status}" } }}"),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = statusPalette.warning.content,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f),
                                            )
                                            if (rest.key.isNotBlank()) {
                                                TextButton(
                                                    onClick = { onLiftRest(rest.key, acct.user) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                ) {
                                                    Text(L("解除冷卻"), color = apple.blue, fontWeight = FontWeight.SemiBold)
                                                }
                                            }
                                        }
                                    }
                                }

                                if (acct.user.isNotBlank()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                                        ) {
                                            if (accounts.size > 1 && !acct.active && acct.enabled) {
                                                TextButton(
                                                    onClick = { onSwitchPrimary(acct.agent, acct.user) },
                                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Star,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp),
                                                        tint = apple.blue,
                                                    )
                                                    Spacer(Modifier.width(4.dp))
                                                    Text(L("設為主號"), color = apple.blue)
                                                }
                                            }
                                            val reAuthTint = if (acct.lapsed.isNotBlank()) {
                                                statusPalette.error.content
                                            } else {
                                                apple.blue
                                            }
                                            TextButton(
                                                onClick = { onReAuthAccount(acct.agent, acct.user) },
                                                contentPadding = PaddingValues(horizontal = 8.dp),
                                                modifier = Modifier.heightIn(min = 48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Refresh,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(16.dp),
                                                    tint = reAuthTint,
                                                )
                                                Spacer(Modifier.width(4.dp))
                                                Text(
                                                    text = L(if (acct.lapsed.isNotBlank()) "立即重登" else "重登"),
                                                    color = reAuthTint,
                                                    fontWeight = if (acct.lapsed.isNotBlank()) FontWeight.SemiBold else FontWeight.Medium,
                                                )
                                            }
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (accounts.size > 1) {
                                                val canMoveUp = idx > 0 && !(idx == 1 && !acct.enabled)
                                                val canMoveDown = idx < accounts.lastIndex && !(idx == 0 && !accounts[1].enabled)
                                                IconButton(
                                                    onClick = {
                                                        val users = accounts.map { it.user }.toMutableList()
                                                        val item = users.removeAt(idx)
                                                        users.add(idx - 1, item)
                                                        onReorderAccounts(users)
                                                    },
                                                    enabled = canMoveUp,
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ArrowUpward,
                                                        contentDescription = L("上移優先順序"),
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        val users = accounts.map { it.user }.toMutableList()
                                                        val item = users.removeAt(idx)
                                                        users.add(idx + 1, item)
                                                        onReorderAccounts(users)
                                                    },
                                                    enabled = canMoveDown,
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.ArrowDownward,
                                                        contentDescription = L("下移優先順序"),
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = { forgetTarget = acct },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DeleteOutline,
                                                    contentDescription = L("移除此帳號"),
                                                    tint = apple.red,
                                                    modifier = Modifier.size(19.dp),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (accounts.isNotEmpty() && (accounts.size > 1 || hasAnyCap)) {
                Text(
                    text = L("額度上限防撞牆保護"),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = apple.secondaryLabel,
                    modifier = Modifier.padding(top = 2.dp),
                )
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = nestedBg,
                    border = hairlineBorder,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ProviderProtectionToggleRow(
                            title = "觸頂前覆查額度",
                            subtitle = "帳號接近自訂上限時，發送請求前即時重查餘額防超刷",
                            checked = provider.capCareful,
                            onCheckedChange = onToggleCapCareful,
                        )
                        AppleInsetDivider(startIndent = 16.dp)
                        ProviderProtectionToggleRow(
                            title = "全號觸頂停止退避",
                            subtitle = "所有帳號都達上限時直接回報 429，不意外退避至其他付費通道",
                            checked = provider.capStop,
                            onCheckedChange = onToggleCapStop,
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
        }
    }

    forgetTarget?.let { target ->
        AppleConfirmDeleteDialog(
            title = "移除帳號「${target.alias.ifBlank { target.user }}」？",
            message = "只會移除此帳號在 Magpie 中的本機授權憑證，不會影響 ${provider.name.ifBlank { provider.id }} 的其他帳號。",
            confirmLabel = "移除帳號",
            onConfirm = {
                forgetTarget = null
                onForgetAccount(target.agent, target.user)
            },
            onDismiss = { forgetTarget = null },
        )
    }

    aliasTarget?.let { target ->
        var draftAlias by remember(target.user) { mutableStateOf(target.alias) }
        AlertDialog(
            onDismissRequest = { aliasTarget = null },
            containerColor = apple.cardSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(L("設定帳號備註"), color = apple.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = L(target.user),
                        style = MonoTabularStyle,
                        color = apple.secondaryLabel,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    OutlinedTextField(
                        value = draftAlias,
                        onValueChange = { if (it.length <= 64) draftAlias = it },
                        label = { Text(L("別名（如：主力 Plus、備用號）")) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val u = target.user
                        aliasTarget = null
                        onSetAccountAlias(u, draftAlias)
                    },
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                        contentColor = if (apple.isDark) apple.label else Color.White,
                    ),
                ) {
                    Text(L("儲存"), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { aliasTarget = null }) {
                    Text(L("取消"), color = apple.secondaryLabel)
                }
            },
        )
    }

    capTarget?.let { target ->
        var customCap by remember(target.user) {
            mutableStateOf(if (target.capPercent in 1..99) target.capPercent.toString() else "")
        }
        AlertDialog(
            onDismissRequest = { capTarget = null },
            containerColor = apple.cardSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(L("單帳號額度上限"), color = apple.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = L("當此帳號的週期額度用到指定百分比時自動停手並切到其他號，避免觸發限流或燒光配額。"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(0 to "不限", 50 to "50%", 70 to "70%", 80 to "80%", 90 to "90%").forEach { (pct, label) ->
                            QuickOptionChip(
                                label = label,
                                selected = target.capPercent == pct,
                                onClick = {
                                    val u = target.user
                                    capTarget = null
                                    onSetAccountCap(u, pct)
                                },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customCap,
                        onValueChange = { customCap = it.filter(Char::isDigit).take(2) },
                        label = { Text(L("自訂百分比（1–99%，留空則不限）")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MonoTabularStyle,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                val parsed = customCap.toIntOrNull()
                Button(
                    onClick = {
                        val u = target.user
                        capTarget = null
                        onSetAccountCap(u, parsed?.coerceIn(0, 99) ?: 0)
                    },
                    enabled = customCap.isBlank() || (parsed != null && parsed in 1..99),
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                        contentColor = if (apple.isDark) apple.label else Color.White,
                    ),
                ) {
                    Text(L("套用"), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { capTarget = null }) {
                    Text(L("取消"), color = apple.secondaryLabel)
                }
            },
        )
    }

    concurrencyTarget?.let { target ->
        var customLimit by remember(target.user) {
            mutableStateOf(target.concurrencyLimit?.takeIf { it > 0 }?.toString().orEmpty())
        }
        AlertDialog(
            onDismissRequest = { concurrencyTarget = null },
            containerColor = apple.cardSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(L("單帳號併發限制"), color = apple.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = L("限制此帳號同時處理的最大請求數，多 Agent 並行時自動把溢出請求分攤給其他帳號。"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        val presets: List<Pair<Int?, String>> = listOf(
                            null to "跟隨平台",
                            0 to "不限",
                            1 to "1",
                            2 to "2",
                            3 to "3",
                            5 to "5",
                            10 to "10",
                        )
                        presets.forEach { (limit, label) ->
                            QuickOptionChip(
                                label = label,
                                selected = target.concurrencyLimit == limit,
                                onClick = {
                                    val u = target.user
                                    concurrencyTarget = null
                                    onSetAccountConcurrency(u, limit)
                                },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customLimit,
                        onValueChange = { customLimit = it.filter(Char::isDigit).take(4) },
                        label = { Text(L("自訂同時請求數（1–1000）")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MonoTabularStyle,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                val parsed = customLimit.toIntOrNull()
                Button(
                    onClick = {
                        val u = target.user
                        concurrencyTarget = null
                        if (parsed != null && parsed in 1..1000) {
                            onSetAccountConcurrency(u, parsed)
                        }
                    },
                    enabled = parsed != null && parsed in 1..1000,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                        contentColor = if (apple.isDark) apple.label else Color.White,
                    ),
                ) {
                    Text(L("套用"), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { concurrencyTarget = null }) {
                    Text(L("取消"), color = apple.secondaryLabel)
                }
            },
        )
    }

    weightTarget?.let { target ->
        var customWeight by remember(target.user) { mutableStateOf(target.weight.toString()) }
        AlertDialog(
            onDismissRequest = { weightTarget = null },
            containerColor = apple.cardSurface,
            shape = RoundedCornerShape(24.dp),
            title = { Text(L("帳號流量權重"), color = apple.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = L("多帳號輪換時依權重比例分配請求（例如高配號設 ×3、普通號設 ×1，即 3:1 分流）。"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState(), flingBehavior = MochiScrollDefaults.flingBehavior()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        listOf(1, 2, 3, 5, 10).forEach { w ->
                            QuickOptionChip(
                                label = "×$w",
                                selected = target.weight == w,
                                onClick = {
                                    val u = target.user
                                    weightTarget = null
                                    onSetAccountWeight(u, w)
                                },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = customWeight,
                        onValueChange = { customWeight = it.filter(Char::isDigit).take(3) },
                        label = { Text(L("自訂權重（1–100）")) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        textStyle = MonoTabularStyle,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                val parsed = customWeight.toIntOrNull()
                Button(
                    onClick = {
                        val u = target.user
                        weightTarget = null
                        if (parsed != null && parsed in 1..100) {
                            onSetAccountWeight(u, parsed)
                        }
                    },
                    enabled = parsed != null && parsed in 1..100,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (apple.isDark) apple.elevatedSurface else apple.blue,
                        contentColor = if (apple.isDark) apple.label else Color.White,
                    ),
                ) {
                    Text(L("套用"), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { weightTarget = null }) {
                    Text(L("取消"), color = apple.secondaryLabel)
                }
            },
        )
    }
}

@Composable
private fun AccountControlPill(
    label: String,
    active: Boolean,
    accentColor: Color,
    leadingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val bg = when {
        active && apple.isDark -> accentColor.copy(alpha = 0.14f)
        active -> accentColor.copy(alpha = 0.10f)
        apple.isDark -> apple.elevatedSurface
        else -> apple.cardSurface
    }
    val border = when {
        active -> BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
        apple.isDark -> BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        else -> BorderStroke(1.dp, apple.separator.copy(alpha = 0.35f))
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = border,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = if (active) accentColor else apple.secondaryLabel,
                    modifier = Modifier.size(12.dp),
                )
            }
            Text(
                text = L(label),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                color = if (active) accentColor else apple.secondaryLabel,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun QuickOptionChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val apple = LocalApplePalette.current
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = when {
            selected && apple.isDark -> apple.elevatedSurface
            selected -> apple.blue
            apple.isDark -> apple.tertiaryFill
            else -> apple.groupedBackground
        },
        border = if (selected && apple.isDark) {
            BorderStroke(1.dp, Color.White.copy(alpha = 0.26f))
        } else if (apple.isDark) {
            BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
        } else {
            null
        },
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        Text(
            text = L(label),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            color = when {
                selected && !apple.isDark -> Color.White
                selected -> apple.label
                else -> apple.secondaryLabel
            },
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun ProviderProtectionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = L(title),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = apple.label,
            )
            Text(
                text = L(subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = apple.secondaryLabel,
            )
        }
        AppleSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

private fun buildManagedOAuthAccounts(
    provider: ProviderItemDto,
    quotas: List<QuotaItemDto>,
): List<ManagedOAuthAccount> {
    val defaultAgent = provider.account?.agent.orEmpty().ifBlank { provider.id }
    val quotaByUser = quotas
        .filter { it.provider.equals(provider.id, ignoreCase = true) || it.provider.equals(defaultAgent, ignoreCase = true) }
        .associateBy { it.user.lowercase() }

    fun summarizeQuota(user: String): String? {
        val q = quotaByUser[user.lowercase()] ?: return null
        if (q.balance.isNotBlank()) return q.balance
        val win = q.windows.firstOrNull() ?: return null
        if (win.unlimited) return "無上限"
        val total = win.used + win.remaining
        if (total > 0.0) {
            val pct = ((win.remaining / total) * 100.0).coerceIn(0.0, 100.0).roundToInt()
            return "剩餘 $pct%"
        }
        return null
    }

    val seen = LinkedHashSet<String>()
    val result = mutableListOf<ManagedOAuthAccount>()

    provider.account?.logins.orEmpty().forEach { login ->
        val key = login.user.lowercase()
        if (key.isNotBlank()) seen.add(key)
        val agent = login.agent.ifBlank { defaultAgent }
        result += ManagedOAuthAccount(
            agent = agent,
            user = login.user,
            alias = provider.accountAliasFor(login.user),
            plan = login.plan,
            active = login.active,
            enabled = login.on,
            lapsed = login.lapsed,
            capPercent = provider.accountCapFor(login.user),
            concurrencyLimit = provider.accountConcurrencyFor(login.user),
            weight = provider.accountWeightFor(login.user),
            rests = provider.accountRests[key].orEmpty(),
            quotaSummary = summarizeQuota(login.user),
        )
    }

    // Also include accounts reported only under `provider.accounts` (e.g. community plugins)
    provider.effectiveAccounts().forEach { acct ->
        val user = acct.user.ifBlank { acct.name.ifBlank { acct.id } }
        val key = user.lowercase()
        if (key.isBlank() || key in seen) return@forEach
        seen.add(key)
        result += ManagedOAuthAccount(
            agent = defaultAgent,
            user = user,
            alias = provider.accountAliasFor(user),
            plan = acct.plan,
            active = result.isEmpty(),
            enabled = !acct.off,
            lapsed = acct.error,
            capPercent = provider.accountCapFor(user),
            concurrencyLimit = provider.accountConcurrencyFor(user),
            weight = provider.accountWeightFor(user),
            rests = provider.accountRests[key].orEmpty(),
            quotaSummary = summarizeQuota(user),
        )
    }

    return result
}
