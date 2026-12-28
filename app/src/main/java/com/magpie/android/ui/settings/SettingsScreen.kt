package com.magpie.android.ui.settings

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Dock
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magpie.android.BuildConfig
import com.magpie.android.api.CallerKeyDto
import com.magpie.android.api.ProxyTestResultDto
import com.magpie.android.api.SavedProxyDto
import com.magpie.android.core.DeviceRomFamily
import com.magpie.android.core.KeepAliveHelper
import com.magpie.android.data.AppLanguage
import com.magpie.android.data.KeepAlivePowerMode
import com.magpie.android.ui.common.AppleBadgePill
import com.magpie.android.ui.common.AppleConfirmDeleteDialog
import com.magpie.android.ui.common.AppleCopyIconButton
import com.magpie.android.ui.common.AppleGroupedCard
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.AppleSearchBar
import com.magpie.android.ui.common.AppleSectionHeader
import com.magpie.android.ui.common.AppleSegmentedControl
import com.magpie.android.ui.common.AppleSquircleIcon
import com.magpie.android.ui.common.AppleSwipeAction
import com.magpie.android.ui.common.AppleSwipeRevealRow
import com.magpie.android.ui.common.AppleSwitch
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import kotlinx.coroutines.launch
import java.io.File
import com.magpie.android.core.FrpcStatus
import com.magpie.android.ui.common.AppLanguageRuntime
import com.magpie.android.ui.common.L
import com.magpie.android.ui.common.MochiModalSheet
import com.magpie.android.ui.common.showImmediateSnackbar
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiDialogTextField
import ui.feice.mochi.basic.MochiLogView
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    onOpenFrpcSettings: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val scope = rememberCoroutineScope()

    var portText by remember(state.gatewayPort) { mutableStateOf(state.gatewayPort.toString()) }
    var showAddKeyDialog by remember { mutableStateOf(false) }
    var deleteKeyTarget by remember { mutableStateOf<CallerKeyDto?>(null) }
    var modelScopeKeyTarget by remember { mutableStateOf<CallerKeyDto?>(null) }
    var newKeyName by remember { mutableStateOf("") }
    var showLogsSheet by remember { mutableStateOf(false) }
    var showKeepAliveCheckupSheet by remember { mutableStateOf(false) }
    var showProxiesSheet by remember { mutableStateOf(false) }
    var showAdvancedGatewaySheet by remember { mutableStateOf(false) }
    var showRedactSheet by remember { mutableStateOf(false) }
    var showBarkSheet by remember { mutableStateOf(false) }
    var showAddProxyDialog by remember { mutableStateOf(false) }
    var deleteProxyTarget by remember { mutableStateOf<SavedProxyDto?>(null) }
    var showExportBackupDialog by remember { mutableStateOf(false) }
    var pendingExportBytes by remember { mutableStateOf<ByteArray?>(null) }
    var pendingImportBytes by remember { mutableStateOf<ByteArray?>(null) }

    val saveBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        val bytes = pendingExportBytes
        pendingExportBytes = null
        if (uri != null && bytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            }.onSuccess {
                scope.launch { snackbarHostState.showSnackbar("備份檔案已儲存") }
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("寫入備份檔案失敗") }
            }
        }
    }

    val openBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.onSuccess { bytes ->
                if (bytes != null && bytes.isNotEmpty()) {
                    pendingImportBytes = bytes
                } else {
                    scope.launch { snackbarHostState.showSnackbar("選擇的備份檔案為空") }
                }
            }.onFailure {
                scope.launch { snackbarHostState.showSnackbar("無法讀取備份檔案") }
            }
        }
    }

    val bunBundled = remember(context) {
        val nativeDir = context.applicationInfo.nativeLibraryDir
        !nativeDir.isNullOrBlank() && File(nativeDir, "libbun.so").exists()
    }

    var keepAliveHealth by remember {
        mutableStateOf(KeepAliveHelper.inspectHealth(context))
    }
    val isBatteryExempt = keepAliveHealth.batteryOptimizationIgnored
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                keepAliveHealth = KeepAliveHelper.inspectHealth(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun copyToClipboard(label: String, value: String, sensitive: Boolean = false) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, value)
        if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        cm.setPrimaryClip(clip)
        scope.launch { snackbarHostState.showSnackbar("已複製 $label") }
    }

    LaunchedEffect(state.actionMessage, state.errorMessage) {
        val msg = state.actionMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(apple.groupedBackground),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        item(key = "appearance_section") {
            Column {
                AppleSectionHeader("外觀與介面")
                AppleGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppleSquircleIcon(
                                icon = Icons.Rounded.Dock,
                                backgroundColor = apple.blue,
                            )
                            Column {
                                Text(
                                    text = L("底部導航欄樣式"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = apple.label,
                                )
                                Text(
                                    text = L("選擇經典貼底固定或 iOS 懸浮膠囊樣式"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = apple.secondaryLabel,
                                )
                            }
                        }
                        AppleSegmentedControl(
                            options = listOf("標準標籤", "精簡膠囊"),
                            selectedIndex = if (state.floatingNavBar) 1 else 0,
                            onSelect = { idx -> viewModel.setFloatingNavBar(idx == 1) },
                        )
                    }
                    AppleInsetDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = L("iOS 液態玻璃材質"),
                                style = MaterialTheme.typography.titleMedium,
                                color = apple.label,
                            )
                            Text(
                                text = L("由 Mochi Compose 驅動：底欄與浮層即時折射背景，關閉則切回純實色"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        AppleSwitch(
                            checked = state.mochiLiquidGlass,
                            onCheckedChange = viewModel::setMochiLiquidGlass,
                        )
                    }
                    AppleInsetDivider()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = L("純黑深色背景（OLED）"),
                                style = MaterialTheme.typography.titleMedium,
                                color = apple.label,
                            )
                            Text(
                                text = L("開啟呈現原生 iOS 純黑 #000000，關閉切換為分層深灰"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        AppleSwitch(
                            checked = state.mochiPureBlackDark,
                            onCheckedChange = viewModel::setMochiPureBlackDark,
                        )
                    }
                    AppleInsetDivider()
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppleSquircleIcon(
                                icon = Icons.Rounded.Language,
                                backgroundColor = apple.indigo,
                            )
                            Column {
                                Text(
                                    text = L("顯示語言"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = apple.label,
                                )
                                Text(
                                    text = L("切換後即時生效，同步套用至閘道通知"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = apple.secondaryLabel,
                                )
                            }
                        }
                        val langOptions = listOf(AppLanguage.ZH_HANT, AppLanguage.ZH_HANS, AppLanguage.SYSTEM)
                        AppleSegmentedControl(
                            options = listOf("繁體中文", "簡體中文", "跟隨系統"),
                            selectedIndex = langOptions.indexOf(state.appLanguage).coerceAtLeast(0),
                            onSelect = { idx -> viewModel.setAppLanguage(langOptions[idx]) },
                        )
                    }
                }
            }
        }

        item(key = "gateway_port_section") {
            Column {
                AppleSectionHeader("閘道監聽埠號")
                AppleGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppleSquircleIcon(
                                icon = Icons.Rounded.Lan,
                                backgroundColor = apple.blue,
                            )
                            Column {
                                Text(L("HTTP 閘道埠號"), style = MaterialTheme.typography.titleMedium, color = apple.label)
                                Text(
                                    text = L("預設 3425，修改後立即套用至所有 API 端點"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = apple.secondaryLabel,
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = portText,
                                onValueChange = { input -> portText = input.filter { it.isDigit() }.take(5) },
                                label = { Text(L("埠號（1024–65535）")) },
                                singleLine = true,
                                textStyle = MonoTabularStyle,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    val parsed = portText.toIntOrNull() ?: -1
                                    viewModel.updateGatewayPort(parsed)
                                },
                                modifier = Modifier.height(50.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = apple.blue,
                                    contentColor = Color.White,
                                ),
                            ) {
                                Text(L("套用"), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        item(key = "caller_keys_section") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    AppleSectionHeader("閘道 API KEYS")
                    TextButton(
                        onClick = {
                            newKeyName = ""
                            showAddKeyDialog = true
                        },
                        enabled = state.isRunning,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (state.isRunning) apple.blue else apple.tertiaryLabel,
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = L("新增金鑰"),
                            color = if (state.isRunning) apple.blue else apple.tertiaryLabel,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                AppleGroupedCard {
                    if (!state.isRunning) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppleSquircleIcon(
                                icon = Icons.Rounded.Key,
                                backgroundColor = apple.tertiaryLabel,
                            )
                            Text(
                                text = L("請先啟動閘道服務以管理 API Keys。"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                    } else if (state.callerKeys.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppleSquircleIcon(
                                icon = Icons.Rounded.Key,
                                backgroundColor = apple.orange,
                            )
                            Text(
                                text = L("尚未建立任何閘道 API Key，點擊右上角新增。"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                    } else {
                        state.callerKeys.forEachIndexed { index, key ->
                            if (index > 0) {
                                AppleInsetDivider(startIndent = 16.dp)
                            }
                            AppleSwipeRevealRow(
                                actions = listOf(
                                    AppleSwipeAction(
                                        label = "刪除",
                                        icon = Icons.Rounded.DeleteOutline,
                                        containerColor = apple.red,
                                        onClick = { deleteKeyTarget = key },
                                    ),
                                ),
                            ) {
                                CallerKeyRow(
                                    key = key,
                                    onCopy = {
                                        viewModel.copyCallerKey(key.id) { secret ->
                                            copyToClipboard(key.name.ifBlank { "API Key" }, secret, sensitive = true)
                                        }
                                    },
                                    onEditModels = {
                                        viewModel.loadCallerKeyModels()
                                        modelScopeKeyTarget = key
                                    },
                                    onRotate = { viewModel.rotateCallerKey(key.id) },
                                    onToggle = { enabled -> viewModel.toggleCallerKey(key.id, enabled) },
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "advanced_and_protection_section") {
            Column {
                AppleSectionHeader("進階閘道與防護")
                AppleGroupedCard {
                    val frpcStatusText = when (state.frpcRuntime.status) {
                        FrpcStatus.CONNECTED -> "已連線 · 點擊管理 frpc.toml 與日誌"
                        FrpcStatus.STARTING -> "啟動中 · 點擊檢視狀態"
                        FrpcStatus.RECONNECTING -> "重連中 · 點擊檢視日誌"
                        FrpcStatus.ERROR -> "連線異常 · 點擊檢查設定與權限"
                        FrpcStatus.STOPPED -> if (state.frpcEnabled) "已啟用（待啟動）· 點擊管理設定" else "未啟用 · 內建 frpc 供異地遠端存取閘道"
                    }
                    AppleDisclosureRow(
                        icon = Icons.Rounded.Hub,
                        iconBg = if (state.frpcRuntime.status == FrpcStatus.CONNECTED) apple.green else apple.teal,
                        title = "異地存取／內網穿透（FRPC）",
                        subtitle = frpcStatusText,
                        onClick = onOpenFrpcSettings,
                    )
                    AppleInsetDivider(startIndent = 60.dp)
                    val activeProxyName = state.savedProxies.firstOrNull { "@${it.id}" == state.globalProxy }?.name
                    val proxySummary = when {
                        !state.isRunning -> "請先啟動閘道服務"
                        !activeProxyName.isNullOrBlank() -> "全域使用中：$activeProxyName（共 ${state.savedProxies.size} 條）"
                        state.savedProxies.isNotEmpty() -> "目前直連 · 已儲存 ${state.savedProxies.size} 條代理"
                        else -> "全域直連 · 可新增 HTTP / SOCKS5 代理與測速"
                    }
                    AppleDisclosureRow(
                        icon = Icons.Rounded.Public,
                        iconBg = apple.indigo,
                        title = "上游代理池",
                        subtitle = proxySummary,
                        onClick = { if (state.isRunning) showProxiesSheet = true },
                    )
                    AppleInsetDivider(startIndent = 60.dp)
                    val advSummary = buildList {
                        add(if (state.showNonChatModels) "顯示生圖模型" else "過濾生圖模型")
                        add(if (state.bareModelIds) "裸模型名已開" else "裸模型名已關")
                        if (state.corsOrigins.isNotEmpty()) add("CORS ${state.corsOrigins.size} 筆")
                        if (state.allowIps.isNotEmpty()) add("白名單 ${state.allowIps.size} 筆")
                        if (state.checkinAt.isNotBlank()) add("簽到 ${state.checkinAt}")
                    }.joinToString(" · ")
                    AppleDisclosureRow(
                        icon = Icons.Rounded.Tune,
                        iconBg = apple.blue,
                        title = "進階閘道設定",
                        subtitle = if (state.isRunning) advSummary else "裸模型名 · CORS 跨來源 · IP 白名單 · 自動簽到",
                        onClick = { if (state.isRunning) showAdvancedGatewaySheet = true },
                    )
                    AppleInsetDivider(startIndent = 60.dp)
                    val redactSummary = when {
                        !state.isRunning -> "請求送上游前自動遮罩金鑰與敏感詞"
                        state.redactEnabled -> buildString {
                            append("已開啟")
                            if (state.redactWords.isNotEmpty()) append(" · ${state.redactWords.size} 個自訂敏感詞")
                        }
                        else -> "已關閉 · 保護 API 金鑰與私密內容不外洩"
                    }
                    AppleDisclosureRow(
                        icon = Icons.Rounded.Security,
                        iconBg = apple.purple,
                        title = "隱私脫敏（Masking）",
                        subtitle = redactSummary,
                        onClick = { if (state.isRunning) showRedactSheet = true },
                    )
                    AppleInsetDivider(startIndent = 60.dp)
                    val barkSummary = when {
                        !state.isRunning -> "帳號過期、額度預警與簽到結果推播"
                        state.barkKeySet -> "已設定推播金鑰${if (state.barkDaily.isNotBlank()) " · 每日彙報 ${state.barkDaily}" else ""}"
                        else -> "未設定 · 點擊填入 Bark 推播位址與測試"
                    }
                    AppleDisclosureRow(
                        icon = Icons.Rounded.NotificationsActive,
                        iconBg = apple.orange,
                        title = "Bark 異常與簽到推播",
                        subtitle = barkSummary,
                        onClick = { if (state.isRunning) showBarkSheet = true },
                    )
                }
            }
        }

        item(key = "backup_section") {
            Column {
                AppleSectionHeader("備份與還原")
                AppleGroupedCard {
                    AppleDisclosureRow(
                        icon = Icons.Rounded.Backup,
                        iconBg = apple.blue,
                        title = "匯出完整備份（.magpie）",
                        subtitle = if (state.isBackupBusy) "正在處理備份…" else "打包平台設定、API Keys、OAuth 憑證與用量紀錄",
                        onClick = {
                            if (state.isRunning && !state.isBackupBusy) {
                                showExportBackupDialog = true
                            }
                        },
                    )
                    AppleInsetDivider(startIndent = 60.dp)
                    AppleDisclosureRow(
                        icon = Icons.Rounded.CloudDownload,
                        iconBg = apple.green,
                        title = "從備份檔案還原",
                        subtitle = "選擇先前匯出的 .magpie 備份檔一鍵移機",
                        onClick = {
                            if (state.isRunning && !state.isBackupBusy) {
                                openBackupLauncher.launch(arrayOf("*/*"))
                            }
                        },
                    )
                }
            }
        }

        item(key = "keep_alive_section") {
            Column {
                AppleSectionHeader("長期駐機與背景保活")
                AppleGroupedCard {
                    AppleToggleRow(
                        icon = Icons.Rounded.PowerSettingsNew,
                        iconBg = apple.green,
                        title = "開機自動啟動閘道",
                        subtitle = "裝置重新開機後自動啟動 Magpie 閘道前景服務",
                        checked = state.bootAutoStart,
                        onCheckedChange = viewModel::setBootAutoStart,
                    )
                    AppleInsetDivider(startIndent = 60.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppleSquircleIcon(
                                icon = Icons.Rounded.Wifi,
                                backgroundColor = apple.indigo,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(L("保活與低延遲電源策略"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                                Text(
                                    text = L(when (state.keepAlivePowerMode) {
                                        KeepAlivePowerMode.SMART -> "插電自動滿血；拔電保持喚醒鎖並於亮屏／區網時鎖低延遲 Wi-Fi"
                                        KeepAlivePowerMode.PERFORMANCE -> "7×24 全時鎖定 CPU 與低延遲 Wi-Fi，極致回應（插電常駐推薦）"
                                        KeepAlivePowerMode.ECO -> "僅維持前景服務，不額外持鎖（最省電）"
                                    }),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = apple.secondaryLabel,
                                )
                            }
                        }
                        AppleSegmentedControl(
                            options = listOf("智慧自動", "極致效能", "輕量省電"),
                            selectedIndex = when (state.keepAlivePowerMode) {
                                KeepAlivePowerMode.SMART -> 0
                                KeepAlivePowerMode.PERFORMANCE -> 1
                                KeepAlivePowerMode.ECO -> 2
                            },
                            onSelect = { idx ->
                                val next = when (idx) {
                                    1 -> KeepAlivePowerMode.PERFORMANCE
                                    2 -> KeepAlivePowerMode.ECO
                                    else -> KeepAlivePowerMode.SMART
                                }
                                viewModel.setKeepAlivePowerMode(next)
                            },
                        )
                    }
                    AppleInsetDivider(startIndent = 60.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 60.dp)
                            .clickable { KeepAliveHelper.openBatteryOptimizationSettings(context) }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppleSquircleIcon(
                            icon = Icons.Rounded.BatteryChargingFull,
                            backgroundColor = apple.orange,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(L("忽略電池最佳化"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                            Text(
                                text = L(if (isBatteryExempt) "已豁免系統省電限制" else "尚未豁免，長期駐機強烈建議開啟"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        AppleBadgePill(
                            text = if (isBatteryExempt) "已開啟" else "前往設定",
                            contentColor = if (isBatteryExempt) statusPalette.running.content else statusPalette.warning.content,
                            containerColor = if (isBatteryExempt) statusPalette.running.container else statusPalette.warning.container,
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = apple.tertiaryLabel,
                        )
                    }
                    AppleInsetDivider(startIndent = 60.dp)
                    AppleDisclosureRow(
                        icon = Icons.Rounded.Shield,
                        iconBg = apple.teal,
                        title = "系統保活體檢（${keepAliveHealth.romFamily.displayLabel}）",
                        subtitle = if (keepAliveHealth.allCorePassed) {
                            "基礎權限已就緒 · 檢視子進程限制與防冷凍建議"
                        } else {
                            "尚有系統保活權限未開啟，點擊一鍵補齊"
                        },
                        onClick = { showKeepAliveCheckupSheet = true },
                    )
                }
            }
        }

        item(key = "diagnostics_and_about_section") {
            Column {
                AppleSectionHeader("診斷與關於")
                AppleGroupedCard {
                    AppleDisclosureRow(
                        icon = Icons.Rounded.Terminal,
                        iconBg = apple.purple,
                        title = "核心執行日誌",
                        subtitle = "檢視並匯出最近 200 行 Magpie Core 輸出",
                        onClick = { showLogsSheet = true },
                    )
                    AppleInsetDivider(startIndent = 60.dp)
                    AppleDisclosureRow(
                        icon = Icons.Rounded.Description,
                        iconBg = apple.teal,
                        title = "開源授權與條款",
                        subtitle = "GPL-3.0（殼層）· MIT（核心）· LGPL-2.1（Bun）· Apache-2.0（frpc／Mochi）",
                        onClick = { viewModel.loadNotices() },
                    )
                    AppleInsetDivider(startIndent = 60.dp)
                    val availableUpdate = state.availableUpdate
                    val updateStatusText = state.updateStatusText
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !state.isCheckingUpdate) {
                                viewModel.checkForUpdates(manual = true)
                            }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppleSquircleIcon(
                            icon = Icons.Rounded.CloudDownload,
                            backgroundColor = apple.blue,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = L("檢查更新"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = apple.label,
                            )
                            Text(
                                text = L(
                                    when {
                                        state.isCheckingUpdate -> "正在檢查最新版本…"
                                        availableUpdate != null -> "發現新版本 ${availableUpdate.version}，點擊查看更新內容"
                                        !updateStatusText.isNullOrBlank() -> updateStatusText
                                        else -> "點擊檢查官網最新版本"
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        when {
                            state.isCheckingUpdate -> MochiActivityIndicator(
                                size = 18.dp,
                                color = apple.blue,
                            )
                            availableUpdate != null -> AppleBadgePill(
                                text = "${availableUpdate.version} 可更新",
                                contentColor = statusPalette.lanActive.content,
                                containerColor = statusPalette.lanActive.container,
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = apple.tertiaryLabel,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    AppleInsetDivider(startIndent = 60.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppleSquircleIcon(
                            icon = Icons.Rounded.Refresh,
                            backgroundColor = apple.green,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = L("啟動時自動檢查更新"),
                                style = MaterialTheme.typography.bodyLarge,
                                color = apple.label,
                            )
                            Text(
                                text = L("每 24 小時靜默檢查一次，不影響離線使用"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        AppleSwitch(
                            checked = state.autoCheckUpdates,
                            onCheckedChange = { viewModel.setAutoCheckUpdates(it) },
                        )
                    }
                    AppleInsetDivider(startIndent = 60.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppleSquircleIcon(
                            icon = Icons.Rounded.Info,
                            backgroundColor = apple.secondaryLabel,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Magpie Android v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.bodyLarge,
                                color = apple.label,
                            )
                            Text(
                                text = L("Core ${state.coreVersion.ifBlank { "(dev)" }} · GPL-3.0 / MIT"),
                                style = MonoTabularStyle,
                                color = apple.secondaryLabel,
                            )
                        }
                        AppleBadgePill(
                            text = if (bunBundled) "Bun 就緒" else "無 Bun",
                            contentColor = if (bunBundled) statusPalette.running.content else statusPalette.stopped.content,
                            containerColor = if (bunBundled) statusPalette.running.container else statusPalette.stopped.container,
                        )
                    }
                }
            }
        }
    }

    deleteKeyTarget?.let { target ->
        AppleConfirmDeleteDialog(
            title = "刪除閘道 API Key「${target.name.ifBlank { target.id }}」？",
            message = "刪除後正在使用此金鑰的電腦或 Agent 將立刻失去存取權限（此操作無法復原）。",
            confirmLabel = "刪除金鑰",
            onConfirm = {
                viewModel.deleteCallerKey(target.id)
                deleteKeyTarget = null
            },
            onDismiss = { deleteKeyTarget = null },
        )
    }

    deleteProxyTarget?.let { target ->
        AppleConfirmDeleteDialog(
            title = "刪除上游代理「${target.name}」？",
            message = "將移除代理設定 ${target.url}。若此代理正設為全域使用，請先切回直連再刪除。",
            confirmLabel = "刪除代理",
            onConfirm = {
                viewModel.deleteProxy(target)
                deleteProxyTarget = null
            },
            onDismiss = { deleteProxyTarget = null },
        )
    }

    if (showProxiesSheet) {
        MochiModalSheet(
            onDismiss = { showProxiesSheet = false },
            title = "上游代理池",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Medium,
            headerActions = {
                MochiBarButton(text = L("新增代理"), onClick = { showAddProxyDialog = true })
            },
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppleGroupedCard {
                    val directSelected = state.globalProxy.isBlank()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .clickable {
                                if (!directSelected) viewModel.setGlobalProxy("")
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        AppleSquircleIcon(
                            icon = Icons.Rounded.Public,
                            backgroundColor = if (directSelected) apple.green else apple.secondaryLabel,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(L("全域直連／跟隨系統網路"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                            Text(
                                text = L(if (directSelected) "目前使用預設連線方式" else "點擊切回直連模式"),
                                style = MaterialTheme.typography.labelMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                        if (directSelected) {
                            AppleBadgePill(
                                text = "使用中",
                                contentColor = statusPalette.running.content,
                                containerColor = statusPalette.running.container,
                            )
                        }
                    }
                    state.savedProxies.forEach { proxy ->
                        AppleInsetDivider(startIndent = 60.dp)
                        val proxyRef = "@${proxy.id}"
                        val isActive = state.globalProxy == proxyRef
                        val testResult = state.proxyTestResults[proxy.id] ?: proxy.check
                        val isTesting = state.testingProxyId == proxy.id
                        AppleSwipeRevealRow(
                            actions = listOf(
                                AppleSwipeAction(
                                    label = "測速",
                                    icon = Icons.Rounded.NetworkCheck,
                                    containerColor = apple.blue,
                                    onClick = { viewModel.testProxy(proxy) },
                                ),
                                AppleSwipeAction(
                                    label = "刪除",
                                    icon = Icons.Rounded.DeleteOutline,
                                    containerColor = apple.red,
                                    onClick = { deleteProxyTarget = proxy },
                                ),
                            ),
                        ) {
                            SavedProxyRow(
                                proxy = proxy,
                                isActive = isActive,
                                isTesting = isTesting,
                                testResult = testResult,
                                onSelectGlobal = {
                                    viewModel.setGlobalProxy(if (isActive) "" else proxyRef, proxy.name)
                                },
                                onTest = { viewModel.testProxy(proxy) },
                                onDelete = { deleteProxyTarget = proxy },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAdvancedGatewaySheet) {
        var bareOn by remember(state.bareModelIds) { mutableStateOf(state.bareModelIds) }
        var bareOnly by remember(state.bareModelIdsOnly) { mutableStateOf(state.bareModelIdsOnly) }
        var allowIpsInput by remember(state.allowIps) { mutableStateOf(state.allowIps.joinToString("\n")) }
        var corsOriginsInput by remember(state.corsOrigins) { mutableStateOf(state.corsOrigins.joinToString("\n")) }
        var checkinAtInput by remember(state.checkinAt) { mutableStateOf(state.checkinAt) }

        MochiModalSheet(
            onDismiss = { showAdvancedGatewaySheet = false },
            title = "進階閘道設定",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Large,
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(L("顯示生圖與非對話模型"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                        Text(
                            text = L("預設過濾生圖、影片、向量與語音模型；開啟後於「模型」頁顯示"),
                            style = MaterialTheme.typography.labelMedium,
                            color = apple.secondaryLabel,
                        )
                    }
                    AppleSwitch(
                        checked = state.showNonChatModels,
                        onCheckedChange = viewModel::setShowNonChatModels,
                    )
                }

                AppleInsetDivider(startIndent = 0.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(L("允許裸模型 ID（bare-ids）"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                        Text(
                            text = L("允許客戶端省略 provider/ 前綴直接呼叫模型（如 claude-sonnet-4-5）"),
                            style = MaterialTheme.typography.labelMedium,
                            color = apple.secondaryLabel,
                        )
                    }
                    AppleSwitch(
                        checked = bareOn,
                        onCheckedChange = { next ->
                            bareOn = next
                            if (!next) bareOnly = false
                            viewModel.updateBareModelIds(next, bareOnly)
                        },
                    )
                }

                if (bareOn) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(L("清單僅顯示裸模型名"), style = MaterialTheme.typography.bodyMedium, color = apple.label)
                            Text(
                                text = L("/v1/models 隱藏重複的 provider/model 條目"),
                                style = MaterialTheme.typography.labelSmall,
                                color = apple.secondaryLabel,
                            )
                        }
                        AppleSwitch(
                            checked = bareOnly,
                            onCheckedChange = { next ->
                                bareOnly = next
                                viewModel.updateBareModelIds(true, next)
                            },
                        )
                    }
                }

                AppleInsetDivider(startIndent = 0.dp)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L("每日自動簽到時間"), style = MaterialTheme.typography.titleMedium, color = apple.label)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = checkinAtInput,
                            onValueChange = { checkinAtInput = it },
                            label = { Text(L("24 小時制（如 08:30，留空預設）")) },
                            singleLine = true,
                            textStyle = MonoTabularStyle,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { viewModel.updateCheckinAt(checkinAtInput) },
                            modifier = Modifier.height(50.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                        ) {
                            Text(L("套用"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                AppleInsetDivider(startIndent = 0.dp)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L("區網 IP 白名單（Allow IPs）"), style = MaterialTheme.typography.titleMedium, color = apple.label)
                    Text(
                        text = L("每行或以逗號分隔 IP / CIDR（如 192.168.1.0/24）；留空代表不限制區網裝置。"),
                        style = MaterialTheme.typography.labelMedium,
                        color = apple.secondaryLabel,
                    )
                    OutlinedTextField(
                        value = allowIpsInput,
                        onValueChange = { allowIpsInput = it },
                        label = { Text(L("允許存取的 IP 或網段")) },
                        minLines = 2,
                        maxLines = 4,
                        textStyle = MonoTabularStyle,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { viewModel.updateAllowIps(allowIpsInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                    ) {
                        Text(L("儲存 IP 白名單"), fontWeight = FontWeight.SemiBold)
                    }
                }

                AppleInsetDivider(startIndent = 0.dp)

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(L("跨來源網頁白名單（CORS Origins）"), style = MaterialTheme.typography.titleMedium, color = apple.label)
                    Text(
                        text = L("本機 WebView／Chatbox（localhost、127.0.0.1、capacitor://localhost）已預設開箱支援，無需額外設定。若需從外部網頁或區網瀏覽器（如 https://web.chatboxai.app、http://127.0.0.1:*）呼叫，請加入下方白名單並搭配閘道 API Key 使用。"),
                        style = MaterialTheme.typography.labelMedium,
                        color = apple.secondaryLabel,
                    )
                    OutlinedTextField(
                        value = corsOriginsInput,
                        onValueChange = { corsOriginsInput = it },
                        label = { Text(L("每行一個來源（例如 https://web.chatboxai.app）")) },
                        minLines = 2,
                        maxLines = 4,
                        textStyle = MonoTabularStyle,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { viewModel.updateCorsOrigins(corsOriginsInput) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                    ) {
                        Text(L("儲存 CORS 白名單"), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showRedactSheet) {
        var redactOn by remember(state.redactEnabled) { mutableStateOf(state.redactEnabled) }
        var personalOn by remember(state.redactPersonal) { mutableStateOf(state.redactPersonal) }
        var wordsText by remember(state.redactWords) { mutableStateOf(state.redactWords.joinToString("\n")) }

        MochiModalSheet(
            onDismiss = { showRedactSheet = false },
            title = "隱私脫敏（Masking）",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Large,
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = L("開啟後，發送請求給上游 AI 平台前會自動把 API 金鑰、憑證與自訂敏感詞替換為佔位符，AI 回覆後再自動還原。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = apple.secondaryLabel,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(L("啟用請求隱私脫敏"), style = MaterialTheme.typography.bodyLarge, color = apple.label)
                    AppleSwitch(checked = redactOn, onCheckedChange = { redactOn = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(L("同時遮罩個人隱私資訊"), style = MaterialTheme.typography.bodyMedium, color = apple.label)
                        Text(L("電子郵件、電話號碼與個人識別字樣"), style = MaterialTheme.typography.labelSmall, color = apple.secondaryLabel)
                    }
                    AppleSwitch(checked = personalOn, onCheckedChange = { personalOn = it })
                }
                OutlinedTextField(
                    value = wordsText,
                    onValueChange = { wordsText = it },
                    label = { Text(L("自訂敏感詞（每行一個）")) },
                    minLines = 3,
                    maxLines = 6,
                    textStyle = MonoTabularStyle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val words = wordsText.split('\n', ',').map { it.trim() }.filter { it.isNotEmpty() }
                        viewModel.updateRedactSettings(redactOn, personalOn, words)
                        showRedactSheet = false
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                ) {
                    Text(L("儲存脫敏設定"), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    if (showBarkSheet) {
        var serverInput by remember(state.barkServer) { mutableStateOf(state.barkServer) }
        var keyInput by remember { mutableStateOf("") }
        var dailyInput by remember(state.barkDaily) { mutableStateOf(state.barkDaily) }

        MochiModalSheet(
            onDismiss = { showBarkSheet = false },
            title = "Bark 異常與簽到推播",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Large,
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = L("適合長期駐機時接收帳號過期、額度預警與每日彙報推播。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = apple.secondaryLabel,
                )
                OutlinedTextField(
                    value = keyInput,
                    onValueChange = { keyInput = it },
                    label = { Text(L(if (state.barkKeySet) "Device Key（已設定，留空保持不變）" else "Bark Device Key")) },
                    singleLine = true,
                    textStyle = MonoTabularStyle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = serverInput,
                    onValueChange = { serverInput = it },
                    label = { Text(L("自架 Bark 伺服器（選填，預設官方 api.day.app）")) },
                    singleLine = true,
                    textStyle = MonoTabularStyle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dailyInput,
                    onValueChange = { dailyInput = it },
                    label = { Text(L("每日用量彙報時間（選填，如 21:00）")) },
                    singleLine = true,
                    textStyle = MonoTabularStyle,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    TextButton(
                        onClick = viewModel::sendBarkTest,
                        enabled = !state.isTestingBark && (state.barkKeySet || keyInput.isNotBlank()),
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp),
                    ) {
                        Text(
                            text = L(if (state.isTestingBark) "發送中…" else "測試推播"),
                            color = apple.blue,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Button(
                        onClick = {
                            viewModel.saveBarkSettings(serverInput, keyInput, dailyInput)
                            showBarkSheet = false
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .height(50.dp),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                    ) {
                        Text(L("儲存設定"), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showAddProxyDialog) {
        var proxyName by remember { mutableStateOf("") }
        var proxyUrl by remember { mutableStateOf("") }
        var proxyUser by remember { mutableStateOf("") }
        var proxyPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddProxyDialog = false },
            containerColor = apple.cardSurface,
            shape = RoundedCornerShape(22.dp),
            title = { Text(L("新增上游代理"), color = apple.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = proxyName,
                        onValueChange = { proxyName = it },
                        label = { Text(L("名稱（例如：日本節點）")) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = proxyUrl,
                        onValueChange = { proxyUrl = it },
                        label = { Text(L("位址（http:// 或 socks5://host:port）")) },
                        singleLine = true,
                        textStyle = MonoTabularStyle,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = proxyUser,
                        onValueChange = { proxyUser = it },
                        label = { Text(L("帳號（選填）")) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = proxyPass,
                        onValueChange = { proxyPass = it },
                        label = { Text(L("密碼（選填）")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAddProxyDialog = false
                        viewModel.saveProxy(proxyName, proxyUrl, proxyUser, proxyPass)
                    },
                    enabled = proxyName.isNotBlank() && proxyUrl.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                ) {
                    Text(L("儲存"), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddProxyDialog = false }) {
                    Text(L("取消"), color = apple.secondaryLabel)
                }
            },
        )
    }

    if (showExportBackupDialog) {
        var passphrase by remember { mutableStateOf("") }
        var includeKeys by remember { mutableStateOf(true) }
        var includeSignIns by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showExportBackupDialog = false },
            containerColor = apple.cardSurface,
            shape = RoundedCornerShape(22.dp),
            title = { Text(L("匯出 Magpie 備份"), color = apple.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(L("包含平台 API Keys"), style = MaterialTheme.typography.bodyMedium, color = apple.label)
                        AppleSwitch(checked = includeKeys, onCheckedChange = { includeKeys = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(L("包含 OAuth 登入憑證"), style = MaterialTheme.typography.bodyMedium, color = apple.label)
                        AppleSwitch(checked = includeSignIns, onCheckedChange = { includeSignIns = it })
                    }
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(L("備份密碼（必填，還原時需相同密碼）")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportBackupDialog = false
                        viewModel.exportBackup(
                            passphrase = passphrase,
                            includeKeys = includeKeys,
                            includeSignIns = includeSignIns,
                        ) { bytes, suggestedName ->
                            pendingExportBytes = bytes
                            saveBackupLauncher.launch(suggestedName)
                        }
                    },
                    enabled = passphrase.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                ) {
                    Text(L("產生並儲存"), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportBackupDialog = false }) {
                    Text(L("取消"), color = apple.secondaryLabel)
                }
            },
        )
    }

    pendingImportBytes?.let { bytes ->
        var importPass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingImportBytes = null },
            containerColor = apple.cardSurface,
            shape = RoundedCornerShape(22.dp),
            title = { Text(L("還原 Magpie 備份"), color = apple.label) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = L("請輸入這份備份的密碼（必填，需與匯出時相同）："),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                    )
                    OutlinedTextField(
                        value = importPass,
                        onValueChange = { importPass = it },
                        label = { Text(L("備份密碼（必填）")) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingImportBytes = null
                        viewModel.importBackup(bytes, importPass)
                    },
                    enabled = importPass.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                ) {
                    Text(L("開始還原"), fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingImportBytes = null }) {
                    Text(L("取消"), color = apple.secondaryLabel)
                }
            },
        )
    }

    modelScopeKeyTarget?.let { targetKey ->
        val liveKey = state.callerKeys.firstOrNull { it.id == targetKey.id } ?: targetKey
        var selectedIds by remember(targetKey.id) { mutableStateOf(liveKey.models.toSet()) }
        var filterQuery by remember(targetKey.id) { mutableStateOf("") }
        MochiModalSheet(
            onDismiss = { modelScopeKeyTarget = null },
            title = "${liveKey.name.ifBlank { liveKey.id }} · 模型權限",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Large,
            scrollable = false,
            headerActions = if (selectedIds.isNotEmpty()) {
                {
                    MochiBarButton(text = L("允許全部"), onClick = { selectedIds = emptySet() })
                }
            } else {
                null
            },
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = L(if (selectedIds.isEmpty()) "目前未限制（允許呼叫所有可用模型）" else "僅允許呼叫已勾選的 ${selectedIds.size} 個項目"),
                    style = MaterialTheme.typography.labelMedium,
                    color = apple.secondaryLabel,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(L("對外列出圖片／向量等非對話模型"), style = MaterialTheme.typography.bodyMedium, color = apple.label)
                        Text(
                            text = L(if (liveKey.lan) "預設共用金鑰固定僅列對話模型；需此項請新增獨立金鑰" else "開啟後，外部 Agent 拉取 /v1/models 也會包含生圖與向量模型"),
                            style = MaterialTheme.typography.labelSmall,
                            color = apple.secondaryLabel,
                        )
                    }
                    AppleSwitch(
                        checked = liveKey.kinds,
                        enabled = !liveKey.lan,
                        onCheckedChange = { enabled -> viewModel.updateCallerKeyKinds(liveKey.id, enabled) },
                    )
                }
                AppleSearchBar(
                    query = filterQuery,
                    onQueryChange = { filterQuery = it },
                    placeholder = "搜尋模型或路由組...",
                )
                val q = filterQuery.trim().lowercase()
                val filtered = state.availableKeyModels.filter {
                    q.isEmpty() || it.id.lowercase().contains(q) || it.name.lowercase().contains(q) || it.providerName.lowercase().contains(q)
                }
                if (state.isLoadingKeyModels) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        MochiActivityIndicator(size = 24.dp, color = apple.blue)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        flingBehavior = MochiScrollDefaults.flingBehavior(),
                    ) {
                        items(filtered, key = { it.id }) { item ->
                            val checked = item.id in selectedIds
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clickable {
                                        selectedIds = if (checked) selectedIds - item.id else selectedIds + item.id
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = { isChecked ->
                                        selectedIds = if (isChecked) selectedIds + item.id else selectedIds - item.id
                                    },
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = L(item.name.ifBlank { item.id }),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = apple.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = L(if (item.group) "路由組 · ${item.id}" else "${item.providerName.ifBlank { item.provider }} · ${item.id}"),
                                        style = MonoTabularStyle,
                                        color = apple.secondaryLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
                Button(
                    onClick = {
                        viewModel.updateCallerKeyModels(targetKey.id, selectedIds.toList())
                        modelScopeKeyTarget = null
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = apple.blue, contentColor = Color.White),
                ) {
                    Text(
                        text = L(if (selectedIds.isEmpty()) "儲存（允許全部模型）" else "儲存權限（${selectedIds.size} 項）"),
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (showAddKeyDialog) {
        MochiDialog(
            visible = true,
            onDismissRequest = { showAddKeyDialog = false },
            title = L("新增閘道 API Key"),
            actions = persistentListOf(
                MochiDialogAction(L("取消"), MochiDialogActionRole.Cancel),
                MochiDialogAction(L("建立"), MochiDialogActionRole.Primary) {
                    viewModel.addCallerKey(newKeyName)
                },
            ),
        ) {
            MochiDialogTextField(
                value = newKeyName,
                onValueChange = { newKeyName = it },
                placeholder = L("金鑰名稱（例如 MacBook / 平板）"),
            )
        }
    }

    state.freshSecret?.let { secret ->
        MochiDialog(
            visible = true,
            onDismissRequest = { viewModel.consumeFreshSecret() },
            title = L("金鑰明文"),
            message = L("請立即複製並妥善儲存此 API Key："),
            icon = {
                MochiLucideIcon("key-round", tint = apple.blue, size = 36.dp)
            },
            actions = persistentListOf(
                MochiDialogAction(L("複製並關閉"), MochiDialogActionRole.Primary) {
                    copyToClipboard("API Key", secret, sensitive = true)
                },
            ),
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = apple.groupedBackground,
            ) {
                Text(
                    text = L(secret),
                    style = MonoTabularStyle,
                    color = apple.label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                )
            }
        }
    }

    state.licenseDocuments?.let { docs ->
        var selectedTab by remember(docs) { mutableStateOf(0) }
        val activeTitle = when (selectedTab) {
            1 -> "LICENSE-Magpie-Shell.txt"
            2 -> "THIRD_PARTY_NOTICES"
            else -> "NOTICE.txt"
        }
        val activeBody = when (selectedTab) {
            1 -> docs.shellLicenseText
            2 -> docs.thirdPartyNoticesText
            else -> docs.noticeText
        }
        MochiModalSheet(
            onDismiss = { viewModel.clearNotices() },
            title = "開源授權與條款",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Large,
            scrollable = false,
            headerActions = {
                MochiBarButton(text = L("複製全文"), onClick = { copyToClipboard(activeTitle, activeBody) })
            },
        ) { dismiss ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = L("本專案已全面開源：Android 殼層採 GPL-3.0（github.com/Solitudeit/Magpie）；內嵌核心採 MIT、Bun 1.4.2 含 JSC／WebKit（LGPL-2.1）、frpc 與 Mochi UI 採 Apache-2.0。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = apple.secondaryLabel,
                )
                AppleSegmentedControl(
                    options = listOf("總覽聲明", "殼層 GPL-3.0", "核心第三方"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it },
                )
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (apple.isDark) apple.elevatedSurface else apple.groupedBackground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 440.dp),
                ) {
                    val textScroll = rememberScrollState()
                    LaunchedEffect(selectedTab) {
                        textScroll.scrollTo(0)
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(textScroll, flingBehavior = MochiScrollDefaults.flingBehavior())
                            .padding(14.dp),
                    ) {
                        Text(
                            text = activeBody,
                            style = MonoTabularStyle,
                            color = apple.secondaryLabel,
                        )
                    }
                }
                MochiButton(
                    onClick = dismiss,
                    style = MochiButtonStyle.Tonal,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    MochiText(L("關閉"))
                }
            }
        }
    }

    if (showKeepAliveCheckupSheet) {
        MochiModalSheet(
            onDismiss = { showKeepAliveCheckupSheet = false },
            title = "系統保活體檢（${keepAliveHealth.romFamily.displayLabel}）",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Medium,
        ) { _ ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = L("已內建 25 秒主動看門狗與 15 分鐘系統排程巡檢；補齊以下系統白名單可防止息屏冷凍與長任務中斷。"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = apple.secondaryLabel,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (apple.isDark) apple.elevatedSurface else apple.groupedBackground,
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        KeepAliveCheckItemRow(
                            title = "忽略電池最佳化",
                            subtitle = "避免 Doze 深度休眠延遲或中斷長連線",
                            ok = keepAliveHealth.batteryOptimizationIgnored,
                            actionLabel = if (keepAliveHealth.batteryOptimizationIgnored) "已就緒" else "前往",
                            onClick = { KeepAliveHelper.openBatteryOptimizationSettings(context) },
                        )
                        AppleInsetDivider(startIndent = 16.dp)
                        KeepAliveCheckItemRow(
                            title = "背景流量無限制",
                            subtitle = "確保省流量模式下仍可即時回應 API",
                            ok = keepAliveHealth.backgroundDataUnrestricted,
                            actionLabel = if (keepAliveHealth.backgroundDataUnrestricted) "已就緒" else "前往",
                            onClick = { KeepAliveHelper.openAppDetailsSettings(context) },
                        )
                        AppleInsetDivider(startIndent = 16.dp)
                        KeepAliveCheckItemRow(
                            title = "常駐通知權限",
                            subtitle = "維持前景服務最高存活優先級",
                            ok = keepAliveHealth.notificationsEnabled,
                            actionLabel = if (keepAliveHealth.notificationsEnabled) "已就緒" else "前往",
                            onClick = { KeepAliveHelper.openNotificationSettings(context) },
                        )
                        if (keepAliveHealth.romFamily == DeviceRomFamily.COLOR_OS) {
                            AppleInsetDivider(startIndent = 16.dp)
                            KeepAliveCheckItemRow(
                                title = "ColorOS 自啟動與完全背景行為",
                                subtitle = "請開啟「允許自啟動」與「允許完全背景行為」，並在多工卡片下拉上鎖",
                                ok = null,
                                actionLabel = "前往設定",
                                onClick = { KeepAliveHelper.openColorOsBackgroundSettings(context) },
                            )
                        }
                        AppleInsetDivider(startIndent = 16.dp)
                        KeepAliveCheckItemRow(
                            title = "停用子進程限制（開發者選項）",
                            subtitle = "Android 12+ 防止系統強殺 Magpie / Bun 子進程（ColorOS 與 LineageOS 均原生支援）",
                            ok = null,
                            actionLabel = "開啟選項",
                            onClick = { KeepAliveHelper.openDeveloperOptions(context) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }

    if (showLogsSheet) {
        MochiModalSheet(
            onDismiss = { showLogsSheet = false },
            title = "核心執行日誌（最近 200 行）",
            detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
            initial = MochiSheetDetent.Large,
            scrollable = false,
            headerActions = {
                MochiBarIconButton(
                    onClick = {
                        val content = state.coreLogs.joinToString("\n").ifBlank { AppLanguageRuntime.tr("(尚無核心日誌)") }
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Magpie Android Diagnostics")
                            putExtra(Intent.EXTRA_TEXT, content)
                        }
                        runCatching { context.startActivity(Intent.createChooser(share, AppLanguageRuntime.tr("匯出診斷日誌"))) }
                    },
                ) {
                    MochiLucideIcon("share-2", size = 18.dp, contentDescription = L("匯出日誌"))
                }
            },
        ) { _ ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val logLines = remember(state.coreLogs) {
                    if (state.coreLogs.isEmpty()) {
                        persistentListOf(AppLanguageRuntime.tr("(尚無輸出)"))
                    } else {
                        state.coreLogs.toImmutableList()
                    }
                }
                MochiLogView(
                    lines = logLines,
                    followTail = state.coreLogs.isNotEmpty(),
                    textStyle = MonoTabularStyle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                )
            }
        }
    }
}

@Composable
private fun KeepAliveCheckItemRow(
    title: String,
    subtitle: String,
    ok: Boolean?,
    actionLabel: String,
    onClick: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(L(title), style = MaterialTheme.typography.bodyLarge, color = apple.label)
            Text(L(subtitle), style = MaterialTheme.typography.bodyMedium, color = apple.secondaryLabel)
        }
        val pillColors = when (ok) {
            true -> statusPalette.running
            false -> statusPalette.warning
            null -> statusPalette.lanActive
        }
        AppleBadgePill(
            text = actionLabel,
            contentColor = pillColors.content,
            containerColor = pillColors.container,
        )
    }
}

@Composable
private fun AppleToggleRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSquircleIcon(icon = icon, backgroundColor = iconBg)
        Column(modifier = Modifier.weight(1f)) {
            Text(L(title), style = MaterialTheme.typography.bodyLarge, color = apple.label)
            Text(L(subtitle), style = MaterialTheme.typography.bodyMedium, color = apple.secondaryLabel)
        }
        AppleSwitch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AppleDisclosureRow(
    icon: ImageVector,
    iconBg: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val apple = LocalApplePalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 60.dp)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppleSquircleIcon(icon = icon, backgroundColor = iconBg)
        Column(modifier = Modifier.weight(1f)) {
            Text(L(title), style = MaterialTheme.typography.bodyLarge, color = apple.label)
            Text(L(subtitle), style = MaterialTheme.typography.bodyMedium, color = apple.secondaryLabel)
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = apple.tertiaryLabel,
        )
    }
}

@Composable
private fun SavedProxyRow(
    proxy: SavedProxyDto,
    isActive: Boolean,
    isTesting: Boolean,
    testResult: ProxyTestResultDto?,
    onSelectGlobal: () -> Unit,
    onTest: () -> Unit,
    onDelete: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelectGlobal)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSquircleIcon(
                icon = if (isActive) Icons.Rounded.CheckCircle else Icons.Rounded.Public,
                backgroundColor = if (isActive) apple.blue else apple.indigo,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = L(proxy.name.ifBlank { proxy.id }),
                        style = MaterialTheme.typography.bodyLarge,
                        color = apple.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isActive) {
                        AppleBadgePill(
                            text = "全域使用中",
                            contentColor = statusPalette.running.content,
                            containerColor = statusPalette.running.container,
                        )
                    }
                }
                Text(
                    text = L(proxy.url),
                    style = MonoTabularStyle,
                    color = apple.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isTesting) {
                MochiActivityIndicator(size = 18.dp, color = apple.blue)
            } else if (testResult != null) {
                AppleBadgePill(
                    text = if (testResult.ok) "${testResult.ms} ms" else "失敗",
                    contentColor = if (testResult.ok) statusPalette.running.content else statusPalette.error.content,
                    containerColor = if (testResult.ok) statusPalette.running.container else statusPalette.error.container,
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onSelectGlobal, modifier = Modifier.height(44.dp)) {
                Text(L(if (isActive) "取消全域" else "設為全域"), color = apple.blue, fontWeight = FontWeight.Medium)
            }
            TextButton(onClick = onTest, enabled = !isTesting, modifier = Modifier.height(44.dp)) {
                Text(L("測速"), color = apple.blue, fontWeight = FontWeight.Medium)
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(44.dp)) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = L("刪除代理"), tint = apple.red)
            }
        }
    }
}

@Composable
private fun CallerKeyRow(
    key: CallerKeyDto,
    onCopy: () -> Unit,
    onEditModels: () -> Unit,
    onRotate: () -> Unit,
    onToggle: (Boolean) -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val scopeLabel = when {
        key.noModels -> "禁止所有模型"
        key.models.isEmpty() -> "全部模型"
        else -> "限 ${key.models.size} 個模型"
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSquircleIcon(
                icon = Icons.Rounded.Key,
                backgroundColor = if (key.off) apple.tertiaryLabel else apple.orange,
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = L(key.name.ifBlank { key.id }),
                        style = MaterialTheme.typography.bodyLarge,
                        color = apple.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    AppleBadgePill(
                        text = scopeLabel,
                        contentColor = if (key.models.isEmpty() && !key.noModels) statusPalette.stopped.content else statusPalette.lanActive.content,
                        containerColor = if (key.models.isEmpty() && !key.noModels) statusPalette.stopped.container else statusPalette.lanActive.container,
                    )
                }
                Text(
                    text = L(key.masked.ifBlank { key.id }),
                    style = MonoTabularStyle,
                    color = apple.secondaryLabel,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            AppleSwitch(checked = !key.off, onCheckedChange = onToggle)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onEditModels, modifier = Modifier.height(48.dp)) {
                Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = apple.blue)
                Spacer(Modifier.width(4.dp))
                Text(L("模型權限"), color = apple.blue, fontWeight = FontWeight.Medium)
            }
            AppleCopyIconButton(
                onClick = onCopy,
                contentDescription = L("複製金鑰"),
                tint = apple.blue,
            )
            IconButton(onClick = onRotate, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Refresh, contentDescription = L("輪換金鑰"), tint = apple.secondaryLabel)
            }
        }
    }
}
