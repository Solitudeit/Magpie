package com.magpie.android.ui.settings

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.magpie.android.core.FrpcConfigStore
import com.magpie.android.core.FrpcStatus
import com.magpie.android.ui.common.AppleBadgePill
import com.magpie.android.ui.common.AppleConfirmDeleteDialog
import com.magpie.android.ui.common.AppleExpandChevron
import com.magpie.android.ui.common.AppleExpandSection
import com.magpie.android.ui.common.AppleGroupedCard
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.AppleSectionHeader
import com.magpie.android.ui.common.AppleSquircleIcon
import com.magpie.android.ui.common.AppleSwitch
import com.magpie.android.ui.common.L
import com.magpie.android.ui.common.showImmediateSnackbar
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiLogView
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon

fun hasAllFilesAccessPermission(context: Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Environment.isExternalStorageManager()
    } else {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_EXTERNAL_STORAGE,
        ) == PackageManager.PERMISSION_GRANTED
    }
}

fun openAllFilesAccessSettings(context: Context) {
    val pkgUri = Uri.parse("package:${context.packageName}")
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, pkgUri)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkgUri)
    }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    runCatching { context.startActivity(intent) }
        .onFailure {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
            }
        }
}

@Composable
fun FrpcSettingsScreen(
    viewModel: SettingsViewModel,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasAllFilesPermission by remember { mutableStateOf(hasAllFilesAccessPermission(context)) }
    var editorText by remember { mutableStateOf(state.frpcConfigText) }
    var editorInitialized by remember { mutableStateOf(state.frpcConfigLoaded) }
    var showTemplateOverwriteConfirm by remember { mutableStateOf(false) }
    var showLogsExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(state.frpcConfigLoaded, state.frpcConfigText) {
        if (!editorInitialized && state.frpcConfigLoaded) {
            editorText = state.frpcConfigText
            editorInitialized = true
        }
    }

    LaunchedEffect(Unit) {
        viewModel.loadFrpcConfig()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAllFilesPermission = hasAllFilesAccessPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.actionMessage, state.errorMessage) {
        val msg = state.actionMessage ?: state.errorMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showImmediateSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    val isDirty = editorText != state.frpcConfigText
    val externalPaths = remember(editorText) { FrpcConfigStore.detectExternalStoragePaths(editorText) }
    val certPaths = remember(editorText) { FrpcConfigStore.detectCertificatePaths(editorText) }
    val needsStoragePermissionWarning = externalPaths.isNotEmpty() && !hasAllFilesPermission
    val isProtectedForRemote = state.callerKeys.any { !it.off } && (state.localKeyEnabled || state.tunnelsEnabled)

    val (statusLabel, statusColors) = when (state.frpcRuntime.status) {
        FrpcStatus.CONNECTED -> "已連線" to statusPalette.running
        FrpcStatus.STARTING -> "啟動中" to statusPalette.warning
        FrpcStatus.RECONNECTING -> "重連中" to statusPalette.warning
        FrpcStatus.ERROR -> "異常" to statusPalette.error
        FrpcStatus.STOPPED -> "未啟用" to statusPalette.stopped
    }

    fun copyText(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        scope.launch { snackbarHostState.showImmediateSnackbar("已複製 $label") }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(apple.groupedBackground)
            .imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        // 1. Master Switch & Live Status Card
        item(key = "frpc_control") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppleSectionHeader("內網穿透控制（FRPC）")
                AppleGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(statusColors.content),
                                )
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = L("啟用內建 FRPC"),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = apple.label,
                                        )
                                        AppleBadgePill(
                                            text = statusLabel,
                                            containerColor = statusColors.container,
                                            contentColor = statusColors.content,
                                        )
                                    }
                                    Text(
                                        text = L(
                                            state.frpcRuntime.errorMessage
                                                ?: state.frpcRuntime.detailMessage
                                                ?: "關閉時完全停止 FRPC 進程，不佔用背景資源",
                                        ),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (state.frpcRuntime.errorMessage != null) {
                                            statusPalette.error.content
                                        } else {
                                            apple.secondaryLabel
                                        },
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            AppleSwitch(
                                checked = state.frpcEnabled,
                                onCheckedChange = { enabled ->
                                    if (enabled && isDirty) {
                                        viewModel.saveFrpcConfig(editorText, restartIfRunning = false)
                                    }
                                    viewModel.setFrpcEnabled(enabled)
                                },
                            )
                        }

                        AppleInsetDivider(startIndent = 0.dp)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = L("隨閘道自動啟動 FRPC"),
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = apple.label,
                                )
                                Text(
                                    text = L("啟動 Magpie 閘道服務時自動拉起 FRPC，切網後自動重連"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = apple.secondaryLabel,
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            AppleSwitch(
                                checked = state.frpcAutoStartWithGateway,
                                onCheckedChange = viewModel::setFrpcAutoStartWithGateway,
                            )
                        }

                        if (state.frpcVersion.isNotBlank()) {
                            Text(
                                text = L("內建核心：fatedier/frp ${state.frpcVersion}（Apache-2.0 · 支援 Android DNS 解析）· 本地閘道埠口 ${state.gatewayPort}"),
                                style = MaterialTheme.typography.labelSmall,
                                color = apple.tertiaryLabel,
                            )
                        }
                    }
                }
            }
        }

        // 2. Security Guardrail for Loopback Exposure
        if (state.isRunning && !isProtectedForRemote) {
            item(key = "frpc_security_guard") {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = statusPalette.warning.container,
                    border = BorderStroke(1.dp, statusPalette.warning.content.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = statusPalette.warning.content,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = L("異地穿透安全提醒：請開啟金鑰防護"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = statusPalette.warning.content,
                            )
                        }
                        Text(
                            text = L("FRPC 會將公網流量轉發至本機 127.0.0.1:${state.gatewayPort}。若未開啟「本機回環金鑰校驗」與「隧道金鑰校驗」，公網掃描到您的埠口時可能免密呼叫您的模型額度。"),
                            style = MaterialTheme.typography.bodySmall,
                            color = statusPalette.warning.content,
                        )
                        Button(
                            onClick = { viewModel.enableFrpcRemoteSecurityProtection() },
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = statusPalette.warning.content,
                                contentColor = Color.White,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.heightIn(min = 40.dp),
                        ) {
                            Icon(Icons.Rounded.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L("一鍵建立金鑰並開啟隧道防護"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        } else if (state.isRunning) {
            item(key = "frpc_security_ok") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = statusPalette.running.container,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = statusPalette.running.content,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = L("閘道金鑰防護已啟用（回環金鑰：${if (state.localKeyEnabled) "開" else "關"} · 隧道校驗：${if (state.tunnelsEnabled) "開" else "關"}）"),
                            style = MaterialTheme.typography.labelMedium,
                            color = statusPalette.running.content,
                        )
                    }
                }
            }
        }

        // 3. All Files Access Permission Card (for HTTPS / TLS cert paths)
        item(key = "frpc_storage_permission") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                AppleSectionHeader("本地憑證與檔案權限")
                AppleGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { openAllFilesAccessSettings(context) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppleSquircleIcon(
                                icon = Icons.Rounded.FolderOpen,
                                backgroundColor = if (hasAllFilesPermission) apple.green else apple.orange,
                                size = 34.dp,
                                iconSize = 19.dp,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = L("所有檔案存取權限"),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = apple.label,
                                    )
                                    AppleBadgePill(
                                        text = if (hasAllFilesPermission) "已授權" else "未授權",
                                        containerColor = if (hasAllFilesPermission) {
                                            statusPalette.running.container
                                        } else {
                                            statusPalette.warning.container
                                        },
                                        contentColor = if (hasAllFilesPermission) {
                                            statusPalette.running.content
                                        } else {
                                            statusPalette.warning.content
                                        },
                                    )
                                }
                                Text(
                                    text = L(
                                        if (hasAllFilesPermission) {
                                            "frpc 可直接讀取 /sdcard/... 等任意路徑的 HTTPS / TLS 憑證與金鑰檔"
                                        } else {
                                            "若 frpc.toml 填寫了 /sdcard/... 下的 HTTPS 憑證路徑，請點此前往系統授權"
                                        },
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = apple.secondaryLabel,
                                )
                            }
                            if (!hasAllFilesPermission) {
                                TextButton(onClick = { openAllFilesAccessSettings(context) }) {
                                    Text(L("去授權"), color = apple.blue, fontWeight = FontWeight.SemiBold)
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = apple.green,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        if (needsStoragePermissionWarning) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = statusPalette.error.container,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WarningAmber,
                                        contentDescription = null,
                                        tint = statusPalette.error.content,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text(
                                        text = L("偵測到設定引用了外部儲存路徑（${externalPaths.first()}），目前尚未授予所有檔案存取權限，啟動 FRPC 可能報 permission denied。"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = statusPalette.error.content,
                                    )
                                }
                            }
                        } else if (certPaths.isNotEmpty() && hasAllFilesPermission) {
                            Text(
                                text = L("已偵測到 ${certPaths.size} 處憑證／金鑰路徑，權限已就緒。"),
                                style = MaterialTheme.typography.labelSmall,
                                color = statusPalette.running.content,
                            )
                        }

                        if (state.frpcCertsDirPath.isNotBlank()) {
                            AppleInsetDivider(startIndent = 0.dp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = L("應用私有憑證目錄（免權限亦可放置）"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = apple.secondaryLabel,
                                    )
                                    Text(
                                        text = state.frpcCertsDirPath,
                                        style = MonoTabularStyle.copy(fontSize = 11.5.sp),
                                        color = apple.tertiaryLabel,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                TextButton(
                                    onClick = { copyText("憑證目錄路徑", state.frpcCertsDirPath) },
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp), tint = apple.blue)
                                    Spacer(Modifier.width(4.dp))
                                    Text(L("複製"), color = apple.blue)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. Raw frpc.toml Editor
        item(key = "frpc_toml_editor") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AppleSectionHeader("frpc.toml 設定內容")
                    if (isDirty) {
                        AppleBadgePill(
                            text = "尚未儲存",
                            containerColor = statusPalette.warning.container,
                            contentColor = statusPalette.warning.content,
                        )
                    }
                }
                AppleGroupedCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        OutlinedTextField(
                            value = editorText,
                            onValueChange = { editorText = it },
                            placeholder = {
                                Text(
                                    text = L("直接貼上或編寫您的 frpc.toml 設定內容…"),
                                    style = MonoTabularStyle.copy(fontSize = 13.sp),
                                    color = apple.tertiaryLabel,
                                )
                            },
                            textStyle = MonoTabularStyle.copy(
                                fontSize = 12.5.sp,
                                lineHeight = 18.sp,
                                color = apple.label,
                            ),
                            minLines = 11,
                            maxLines = 22,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MochiButton(
                                onClick = {
                                    if (editorText.isBlank()) {
                                        editorText = FrpcConfigStore.defaultTemplate(state.gatewayPort)
                                    } else {
                                        showTemplateOverwriteConfirm = true
                                    }
                                },
                                style = MochiButtonStyle.Tonal,
                                minHeight = 44.dp,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            ) {
                                MochiLucideIcon("code", size = 16.dp)
                                MochiText(L("填入範本"))
                            }

                            MochiButton(
                                onClick = {
                                    viewModel.saveFrpcConfig(
                                        content = editorText,
                                        restartIfRunning = state.frpcEnabled,
                                    )
                                },
                                style = MochiButtonStyle.ProminentGlass,
                                minHeight = 44.dp,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier.weight(1f),
                            ) {
                                MochiLucideIcon(
                                    name = if (state.frpcEnabled) "refresh-cw" else "circle-check",
                                    size = 16.dp,
                                )
                                MochiText(L(if (state.frpcEnabled) "儲存並重啟 FRPC" else "儲存設定"))
                            }
                        }
                    }
                }
            }
        }

        // 5. Collapsible Live FRPC Log Viewer
        item(key = "frpc_logs") {
            AppleGroupedCard {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showLogsExpanded = !showLogsExpanded }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AppleSquircleIcon(
                            icon = Icons.Rounded.Terminal,
                            backgroundColor = apple.indigo,
                            size = 30.dp,
                            iconSize = 17.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = L("FRPC 執行日誌"),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = apple.label,
                            )
                            Text(
                                text = L(
                                    if (state.frpcLogs.isEmpty()) "尚無輸出紀錄"
                                    else "共 ${state.frpcLogs.size} 行（Token 已自動遮罩）",
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = apple.secondaryLabel,
                            )
                        }
                        AppleExpandChevron(expanded = showLogsExpanded)
                    }

                    AppleExpandSection(expanded = showLogsExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                            ) {
                                TextButton(
                                    onClick = {
                                        if (state.frpcLogs.isNotEmpty()) {
                                            copyText("FRPC 日誌", state.frpcLogs.joinToString("\n"))
                                        }
                                    },
                                    enabled = state.frpcLogs.isNotEmpty(),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text(L("複製"))
                                }
                                TextButton(
                                    onClick = viewModel::clearFrpcLogs,
                                    enabled = state.frpcLogs.isNotEmpty(),
                                ) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(14.dp), tint = apple.red)
                                    Spacer(Modifier.width(4.dp))
                                    Text(L("清空"), color = apple.red)
                                }
                            }
                            val logLines = remember(state.frpcLogs) {
                                if (state.frpcLogs.isEmpty()) {
                                    persistentListOf(com.magpie.android.ui.common.AppLanguageRuntime.tr("開啟 FRPC 後將在此即時顯示連線日誌…"))
                                } else {
                                    state.frpcLogs.takeLast(120).toImmutableList()
                                }
                            }
                            MochiLogView(
                                lines = logLines,
                                followTail = state.frpcLogs.isNotEmpty(),
                                textStyle = MonoTabularStyle.copy(fontSize = 11.sp, lineHeight = 16.sp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(220.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showTemplateOverwriteConfirm) {
        AppleConfirmDeleteDialog(
            title = "覆蓋目前 frpc.toml 內容？",
            message = "將以包含本地閘道埠口 ${state.gatewayPort} 的預設範本取代編輯區文字（尚未儲存前可重新載入）。",
            confirmLabel = "填入範本",
            onConfirm = {
                editorText = FrpcConfigStore.defaultTemplate(state.gatewayPort)
                showTemplateOverwriteConfirm = false
            },
            onDismiss = { showTemplateOverwriteConfirm = false },
        )
    }
}
