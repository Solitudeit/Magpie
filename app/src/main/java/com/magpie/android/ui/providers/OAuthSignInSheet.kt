package com.magpie.android.ui.providers

import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PersistableBundle
import android.view.HapticFeedbackConstants
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.magpie.android.ui.common.AppleDesignTokens
import com.magpie.android.ui.common.AppleExpandChevron
import com.magpie.android.ui.common.AppleExpandSection
import com.magpie.android.ui.common.BrandIconTile
import com.magpie.android.ui.common.MagpieMessageLocalizer
import com.magpie.android.ui.common.MochiModalSheet
import com.magpie.android.ui.theme.LocalApplePalette
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiSheetDetent
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import kotlinx.coroutines.delay
import com.magpie.android.ui.common.AppLanguageRuntime
import com.magpie.android.ui.common.L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OAuthSignInSheet(
    flow: OAuthFlowState,
    onSubmitCallback: (String) -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onDismissDone: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    onSwitchMethod: (() -> Unit)? = null,
    onSelectFallbackMethod: ((Int) -> Unit)? = null,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var launchedOnce by remember(flow.id) { mutableStateOf(false) }
    var showManualCallback by remember(flow.id) { mutableStateOf(flow.pasteCallback) }
    var callbackInput by remember(flow.id) { mutableStateOf("") }
    var codeOrKeyInput by remember(flow.id) { mutableStateOf("") }
    var revealKey by remember(flow.id) { mutableStateOf(false) }
    var browserError by remember(flow.id) { mutableStateOf<String?>(null) }
    var detectedClipboardCallback by remember(flow.id) { mutableStateOf<String?>(null) }
    var showWebCapture by remember(flow.id) { mutableStateOf(false) }

    val pasteCodeKind = remember(flow.instructions, flow.url) {
        SignInFlowHelper.classifyPasteCodeKind(flow.instructions, flow.url)
    }
    val canSwitchMethod = onSwitchMethod != null && (flow.pluginSub?.methods?.size ?: 0) > 1

    val nestedBg = if (apple.isDark) apple.tertiaryFill else apple.groupedBackground
    val hairlineBorder = if (apple.isDark) BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)) else null

    fun readClipboardText(): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        return runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull()
    }

    fun copyToClipboard(label: String, text: String, sensitive: Boolean = false) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText(label, text)
        if (sensitive && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            clip.description.extras = PersistableBundle().apply {
                putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true)
            }
        }
        cm.setPrimaryClip(clip)
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        onCopiedNotice(label)
    }

    fun openCustomTab(url: String) {
        if (!SignInFlowHelper.isSafeBrowserUrl(url)) {
            if (url.isNotBlank()) {
                browserError = "拒絕開啟非 http/https 的外部連結，請改用手動確認連結。"
            }
            return
        }
        runCatching {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
                .launchUrl(context, Uri.parse(url.trim()))
            browserError = null
        }.onFailure {
            browserError = "無法啟動系統瀏覽器，請複製登入連結貼至無痕或外部瀏覽器。"
            if (flow.transport == SignInTransport.STANDARD) {
                showManualCallback = true
            }
        }
    }

    fun openExternalBrowser(url: String) {
        if (!SignInFlowHelper.isSafeBrowserUrl(url)) {
            if (url.isNotBlank()) {
                browserError = "拒絕開啟非 http/https 的外部連結。"
            }
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url.trim())).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, AppLanguageRuntime.tr("選擇外部瀏覽器（可用無痕分頁防串號）")))
            browserError = null
        }.onFailure {
            browserError = "找不到可用的外部瀏覽器，請改用複製登入連結。"
        }
    }

    // Only auto-open browser for pure browser OAuth (never yank away SMS/OTP, API key, or device code flows)
    LaunchedEffect(flow.id, flow.url, flow.code, flow.pasteCode, flow.pasteKey, flow.state) {
        if (!launchedOnce && SignInFlowHelper.shouldAutoLaunchBrowser(flow)) {
            launchedOnce = true
            openCustomTab(flow.url)
        }
    }

    // Auto-dismiss smoothly 1.2s after authorization succeeds (manual button still closes immediately)
    LaunchedEffect(flow.id, flow.state) {
        if (flow.state == "done") {
            view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
            delay(1_200L)
            onDismissDone()
        }
    }

    // Detect OAuth callback URL on clipboard when returning from browser
    DisposableEffect(lifecycleOwner, flow.id, flow.state, flow.transport, flow.pasteCode, flow.pasteKey) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                flow.state == "waiting" &&
                flow.transport == SignInTransport.STANDARD &&
                !flow.pasteCode &&
                !flow.pasteKey
            ) {
                detectedClipboardCallback = SignInFlowHelper.extractCallbackFromClipboard(readClipboardText())
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val sheetHeaderTitle = when {
        flow.pasteCode && pasteCodeKind == SignInFlowHelper.PasteCodeKind.COOKIE_OR_TOKEN -> "網頁憑證／Cookie 登入"
        flow.pasteCode -> "驗證碼登入"
        flow.pasteKey -> "金鑰／憑證登入"
        flow.code.isNotBlank() -> "裝置驗證碼授權"
        else -> "帳號授權登入"
    }
    MochiModalSheet(
        onDismiss = {
            if (flow.state == "done" || flow.state == "failed" || flow.state == "canceled") {
                onDismissDone()
            } else {
                onCancel()
            }
        },
        title = sheetHeaderTitle,
        detents = listOf(MochiSheetDetent.Large),
    ) { _ ->
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                BrandIconTile(
                    iconHint = com.magpie.android.ui.common.BrandIconResolver.iconHintForBuiltInAgent(flow.agent),
                    idHint = flow.agent,
                    fallbackColor = when (flow.state) {
                        "done" -> apple.green
                        "failed", "canceled" -> apple.red
                        else -> apple.blue
                    },
                    fallbackIcon = Icons.Rounded.VerifiedUser,
                    size = 42.dp,
                    iconPadding = 7.dp,
                )
                Column {
                    Text(
                        text = L(sheetHeaderTitle),
                        style = MaterialTheme.typography.titleLarge,
                        color = apple.label,
                    )
                    Text(
                        text = L(flow.agent),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                    )
                }
            }

            when (flow.state) {
                "done" -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = statusPalette.running.container,
                        border = BorderStroke(1.dp, statusPalette.running.content.copy(alpha = 0.28f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = statusPalette.running.content,
                                modifier = Modifier.size(24.dp),
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = L("授權成功，正在同步帳號與額度…"),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = statusPalette.running.content,
                                )
                                if (flow.user.isNotBlank()) {
                                    Text(
                                        text = L("${flow.user}${if (flow.plan.isNotBlank()) " · ${flow.plan}" else ""}"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = statusPalette.running.content,
                                    )
                                }
                            }
                        }
                    }
                    Button(
                        onClick = onDismissDone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = apple.elevatedSurface,
                            contentColor = apple.label,
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    ) {
                        Text(L("完成"), fontWeight = FontWeight.SemiBold)
                    }
                }

                "failed", "canceled" -> {
                    val isDesktopError = SignInFlowHelper.isDesktopEnvironmentError(flow.error)
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = statusPalette.error.container,
                        border = BorderStroke(1.dp, statusPalette.error.content.copy(alpha = 0.28f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = statusPalette.error.content,
                                modifier = Modifier.size(24.dp),
                            )
                            Text(
                                text = L(
                                    if (isDesktopError) {
                                        "此登入方式需要電腦端 Chrome／Edge，無法在 Android 手機環境啟動"
                                    } else {
                                        MagpieMessageLocalizer.localizeErrorOrHint(flow.error, "授權已取消或失敗")
                                    },
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = statusPalette.error.content,
                            )
                        }
                    }
                    if (isDesktopError) {
                        val fallbackIdx = remember(flow.pluginSub, flow.pluginMethodIndex) {
                            val methods = flow.pluginSub?.methods.orEmpty().map { it.localizedLabel() to it.type }
                            SignInFlowHelper.findPreferredMobileFallbackMethodIndex(methods, excludeIndex = flow.pluginMethodIndex)
                        }
                        val fallbackLabel = fallbackIdx?.let { idx ->
                            flow.pluginSub?.methods?.getOrNull(idx)?.localizedLabel().orEmpty()
                        }.orEmpty()
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = statusPalette.warning.container,
                            border = BorderStroke(1.dp, statusPalette.warning.content.copy(alpha = 0.25f)),
                        ) {
                            Text(
                                text = L(
                                    if (fallbackIdx != null || canSwitchMethod) {
                                        "手機端說明：此方式依賴電腦端 Chrome／Edge 或桌面客戶端，Android 沙盒無法直接啟動。若之前已登入過則帳號仍會保存，無需重複導入；如需新登入請直接切換至 Cookie／網頁令牌方式並用內建瀏覽器一鍵提取。"
                                    } else {
                                        "手機端說明：此插件僅實作了電腦端瀏覽器自動化或桌面客戶端登入，未提供 Cookie／Token／API Key 等通用匯入入口，因此在 Android 手機上無法直接登入。"
                                    },
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = statusPalette.warning.content,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                            )
                        }
                        if (fallbackIdx != null && onSelectFallbackMethod != null) {
                            Button(
                                onClick = { onSelectFallbackMethod(fallbackIdx) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = apple.blue,
                                    contentColor = Color.White,
                                ),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            ) {
                                Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = L(if (fallbackLabel.isNotBlank()) "改用「$fallbackLabel」" else "改用手機相容登入方式"),
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                        }
                    }
                    if (canSwitchMethod) {
                        Button(
                            onClick = { onSwitchMethod.invoke() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isDesktopError && onSelectFallbackMethod != null) apple.elevatedSurface else apple.blue,
                                contentColor = if (isDesktopError && onSelectFallbackMethod != null) apple.label else Color.White,
                            ),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L("切換其他登入方式"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (flow.canRetry) {
                        Button(
                            onClick = onRetry,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = apple.elevatedSurface,
                                contentColor = apple.label,
                            ),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L("重新發起授權"), fontWeight = FontWeight.SemiBold)
                        }
                    }
                    Button(
                        onClick = onDismissDone,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = apple.tertiaryFill,
                            contentColor = apple.secondaryLabel,
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    ) {
                        Text(L("關閉"), fontWeight = FontWeight.Medium)
                    }
                }

                else -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = nestedBg,
                        border = hairlineBorder,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MochiActivityIndicator(
                                size = 19.dp,
                                color = apple.blue,
                            )
                            val displayInstructions = when {
                                flow.instructions.isBlank() && flow.pasteCode -> "請輸入收到的驗證碼並點擊提交。"
                                flow.instructions.isBlank() && flow.pasteKey -> "請貼上平台 API Key 或登入憑證完成授權。"
                                flow.instructions.isBlank() && flow.code.isNotBlank() -> "點擊下方按鈕即可自動複製驗證碼並開啟授權頁面。"
                                flow.instructions.isBlank() -> "請在瀏覽器完成登入，完成後將自動回呼本機核心。"
                                flow.instructions.any { it.code in 0x4E00..0x9FFF } -> flow.instructions
                                flow.pasteCode -> "請依平台提示輸入收到的驗證碼完成授權。"
                                flow.pasteKey -> "請依平台提示貼上 API Key 完成授權。"
                                flow.code.isNotBlank() -> "點擊下方一鍵複製驗證碼並前往網頁貼上，完成後自動同步。"
                                else -> "請在瀏覽器中完成授權登入，完成後將自動回到本應用。"
                            }
                            Text(
                                text = L(displayInstructions),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                    }

                    // Multi-account Cookie isolation hint
                    if (flow.isAddingExtraAccount && flow.url.isNotBlank() && flow.code.isBlank() && !flow.pasteCode && !flow.pasteKey) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = statusPalette.warning.container,
                            border = BorderStroke(1.dp, statusPalette.warning.content.copy(alpha = 0.25f)),
                        ) {
                            Text(
                                text = L("多帳號提示：若系統瀏覽器自動帶入舊帳號，請點下方「複製連結」貼至無痕分頁或改用其他瀏覽器開啟。"),
                                style = MaterialTheme.typography.labelMedium,
                                color = statusPalette.warning.content,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                            )
                        }
                    }

                    // Smart clipboard callback detection banner on ON_RESUME
                    detectedClipboardCallback?.let { clipUrl ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = apple.elevatedSurface,
                            border = BorderStroke(1.dp, apple.blue.copy(alpha = 0.40f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = L("偵測到剪貼簿回呼連結"),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = apple.label,
                                    )
                                    Text(
                                        text = L(clipUrl),
                                        style = MonoTabularStyle.copy(fontSize = 11.sp),
                                        color = apple.secondaryLabel,
                                        maxLines = 1,
                                    )
                                }
                                Button(
                                    onClick = {
                                        detectedClipboardCallback = null
                                        onSubmitCallback(clipUrl)
                                    },
                                    enabled = !flow.isSubmittingCallback,
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = apple.blue,
                                        contentColor = Color.White,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(L("一鍵提交"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    // Device Code flow: show code + unified "Copy & Open Browser" capsule
                    if (flow.code.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = nestedBg,
                            border = BorderStroke(1.dp, apple.blue.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = L("裝置驗證碼（Device Code）"),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = apple.blue,
                                    )
                                    Text(
                                        text = L(flow.code),
                                        style = MonoTabularStyle.copy(
                                            fontSize = 21.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.6.sp,
                                        ),
                                        color = apple.label,
                                    )
                                }
                                IconButton(
                                    onClick = { copyToClipboard("裝置驗證碼", flow.code, sensitive = true) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = L("複製驗證碼"),
                                        tint = apple.label,
                                    )
                                }
                            }
                        }

                        if (flow.url.isNotBlank()) {
                            Button(
                                onClick = {
                                    copyToClipboard("裝置驗證碼", flow.code, sensitive = true)
                                    openCustomTab(flow.url)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = apple.elevatedSurface,
                                    contentColor = apple.label,
                                ),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            ) {
                                Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(L("複製驗證碼並開啟瀏覽器"), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    } else if (flow.url.isNotBlank() && !flow.pasteCode && !flow.pasteKey) {
                        // Browser OAuth action bar: primary Custom Tab + secondary Copy (Incognito) & External Browser
                        Button(
                            onClick = { openCustomTab(flow.url) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = apple.elevatedSurface,
                                contentColor = apple.label,
                            ),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        ) {
                            Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(L("開啟瀏覽器授權"), fontWeight = FontWeight.SemiBold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = { showWebCapture = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = apple.tertiaryFill,
                                    contentColor = apple.label,
                                ),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            ) {
                                Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(L("內建瀏覽器"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                            }
                            Button(
                                onClick = { copyToClipboard("登入連結（可貼無痕分頁）", flow.url) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = apple.tertiaryFill,
                                    contentColor = apple.label,
                                ),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(L("複製連結"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                            }
                            Button(
                                onClick = { openExternalBrowser(flow.url) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = apple.tertiaryFill,
                                    contentColor = apple.label,
                                ),
                                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(L("外部瀏覽器"), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    // Non-browser SMS/OTP (`pasteCode`), Cookie/Token (`pasteCode` + cookie hint), or API Key (`pasteKey`) input card
                    if (flow.pasteCode || flow.pasteKey) {
                        val isCookieOrToken = flow.pasteKey || pasteCodeKind == SignInFlowHelper.PasteCodeKind.COOKIE_OR_TOKEN
                        val isNumericOtp = flow.pasteCode && pasteCodeKind == SignInFlowHelper.PasteCodeKind.SMS_OTP
                        val helperUrl = flow.keysURL
                            .ifBlank { flow.url }
                            .ifBlank { SignInFlowHelper.extractFirstHttpUrl(flow.instructions).orEmpty() }
                            .ifBlank { flow.pluginSub?.keysUrl.orEmpty() }

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = nestedBg,
                            border = hairlineBorder,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = L(
                                            when {
                                                flow.pasteKey -> "貼上平台 API Key / 憑證"
                                                pasteCodeKind == SignInFlowHelper.PasteCodeKind.COOKIE_OR_TOKEN -> "貼上登入 Cookie / 網頁憑證"
                                                pasteCodeKind == SignInFlowHelper.PasteCodeKind.SMS_OTP -> "輸入驗證碼（簡訊 / 一次性碼）"
                                                else -> "貼上授權碼 / 驗證內容"
                                            },
                                        ),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = apple.label,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Button(
                                        onClick = {
                                            val clip = readClipboardText()?.trim().orEmpty()
                                            if (clip.isNotEmpty()) {
                                                codeOrKeyInput = clip
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                            }
                                        },
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = apple.elevatedSurface,
                                            contentColor = apple.label,
                                        ),
                                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    ) {
                                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text(L("貼上"), style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                if (isCookieOrToken || helperUrl.isNotBlank()) {
                                    Button(
                                        onClick = { showWebCapture = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = apple.blue,
                                            contentColor = Color.White,
                                        ),
                                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    ) {
                                        Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = L(
                                                if (isCookieOrToken) {
                                                    "內建瀏覽器登入並一鍵提取 Cookie／令牌"
                                                } else {
                                                    "內建瀏覽器開啟平台網頁"
                                                },
                                            ),
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = codeOrKeyInput,
                                    onValueChange = { codeOrKeyInput = it },
                                    label = {
                                        Text(
                                            L(
                                                when {
                                                    flow.pasteKey -> "貼上 API Key / 憑證"
                                                    pasteCodeKind == SignInFlowHelper.PasteCodeKind.COOKIE_OR_TOKEN -> "Cookie 字串、JSON 或網頁令牌"
                                                    pasteCodeKind == SignInFlowHelper.PasteCodeKind.SMS_OTP -> "請輸入收到的驗證碼"
                                                    else -> "貼上授權碼或驗證內容"
                                                },
                                            ),
                                        )
                                    },
                                    singleLine = isNumericOtp,
                                    maxLines = if (isNumericOtp) 1 else 4,
                                    textStyle = MonoTabularStyle,
                                    visualTransformation = if (flow.pasteKey && !revealKey) {
                                        PasswordVisualTransformation()
                                    } else {
                                        VisualTransformation.None
                                    },
                                    trailingIcon = if (flow.pasteKey) {
                                        {
                                            IconButton(
                                                onClick = { revealKey = !revealKey },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (revealKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = L(if (revealKey) "隱藏內容" else "顯示內容"),
                                                    tint = apple.secondaryLabel,
                                                )
                                            }
                                        }
                                    } else {
                                        null
                                    },
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = when {
                                            isNumericOtp -> KeyboardType.Number
                                            flow.pasteKey -> KeyboardType.Password
                                            else -> KeyboardType.Text
                                        },
                                        imeAction = ImeAction.Done,
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (codeOrKeyInput.isNotBlank() && !flow.isSubmittingCallback) {
                                                onSubmitCallback(codeOrKeyInput.trim())
                                            }
                                        },
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Button(
                                    onClick = { onSubmitCallback(codeOrKeyInput.trim()) },
                                    enabled = codeOrKeyInput.isNotBlank() && !flow.isSubmittingCallback,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = apple.elevatedSurface,
                                        contentColor = apple.label,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(
                                        text = L(when {
                                            flow.isSubmittingCallback -> "驗證中…"
                                            pasteCodeKind == SignInFlowHelper.PasteCodeKind.COOKIE_OR_TOKEN -> "提交憑證並完成登入"
                                            flow.pasteCode -> "提交驗證碼"
                                            else -> "完成登入"
                                        }),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                                if (helperUrl.isNotBlank()) {
                                    Button(
                                        onClick = { openCustomTab(helperUrl) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 44.dp),
                                        shape = RoundedCornerShape(999.dp),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = apple.cardSurface,
                                            contentColor = apple.secondaryLabel,
                                        ),
                                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                    ) {
                                        Icon(Icons.Rounded.OpenInBrowser, contentDescription = null, modifier = Modifier.size(17.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = L(if (flow.pasteKey) "在外部瀏覽器開啟金鑰頁" else "在外部瀏覽器開啟網頁"),
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Manual callback paste fallback
                    if (flow.transport == SignInTransport.STANDARD && !flow.pasteCode && !flow.pasteKey) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { showManualCallback = !showManualCallback }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = L("瀏覽器未自動跳轉？手動貼上回呼連結"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                            AppleExpandChevron(
                                expanded = showManualCallback,
                                tint = apple.secondaryLabel,
                            )
                        }

                        AppleExpandSection(expanded = showManualCallback) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = callbackInput,
                                    onValueChange = { callbackInput = it },
                                    label = { Text(L("回呼網址（http://127.0.0.1:...）")) },
                                    singleLine = true,
                                    textStyle = MonoTabularStyle,
                                    trailingIcon = {
                                        IconButton(
                                            onClick = {
                                                val clip = readClipboardText()?.trim().orEmpty()
                                                if (clip.isNotEmpty()) callbackInput = clip
                                            },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentPaste,
                                                contentDescription = L("從剪貼簿貼上"),
                                                tint = apple.secondaryLabel,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    },
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                    keyboardActions = KeyboardActions(
                                        onDone = {
                                            if (callbackInput.isNotBlank() && !flow.isSubmittingCallback) {
                                                onSubmitCallback(callbackInput)
                                            }
                                        },
                                    ),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Button(
                                    onClick = { onSubmitCallback(callbackInput) },
                                    enabled = callbackInput.isNotBlank() && !flow.isSubmittingCallback,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(46.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = apple.elevatedSurface,
                                        contentColor = apple.label,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(
                                        text = L(if (flow.isSubmittingCallback) "提交中…" else "提交回呼連結"),
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                }
                            }
                        }
                    }

                    val errText = browserError ?: flow.error.takeIf { it.isNotBlank() }?.let {
                        MagpieMessageLocalizer.localizeErrorOrHint(it)
                    }
                    if (errText != null) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = statusPalette.error.container,
                            border = BorderStroke(1.dp, statusPalette.error.content.copy(alpha = 0.25f)),
                        ) {
                            Text(
                                text = L(errText),
                                style = MaterialTheme.typography.bodyMedium,
                                color = statusPalette.error.content,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                            )
                        }
                    }

                    if (canSwitchMethod) {
                        Button(
                            onClick = { onSwitchMethod.invoke() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = apple.tertiaryFill,
                                contentColor = apple.label,
                            ),
                            elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                        ) {
                            Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(L("更換登入方式"), fontWeight = FontWeight.Medium)
                        }
                    }

                    Button(
                        onClick = onCancel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp),
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = apple.tertiaryFill,
                            contentColor = apple.secondaryLabel,
                        ),
                        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                    ) {
                        Text(L("取消授權"), fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showWebCapture) {
        val captureInitialUrl = flow.keysURL
            .ifBlank { flow.url }
            .ifBlank { SignInFlowHelper.extractFirstHttpUrl(flow.instructions).orEmpty() }
            .ifBlank { flow.pluginSub?.keysUrl.orEmpty() }
        WebCredentialCaptureDialog(
            initialUrl = captureInitialUrl,
            title = "${flow.agent} · 內建瀏覽器登入",
            hint = flow.instructions,
            onCookieCaptured = { cookie ->
                showWebCapture = false
                if (flow.pasteCode || flow.pasteKey) {
                    codeOrKeyInput = cookie
                    onCopiedNotice("登入 Cookie（已自動填入）")
                } else {
                    copyToClipboard("登入 Cookie", cookie, sensitive = true)
                }
            },
            onStorageTokenCaptured = { token ->
                showWebCapture = false
                if (flow.pasteCode || flow.pasteKey) {
                    codeOrKeyInput = token
                    onCopiedNotice("網頁令牌（已自動填入）")
                } else {
                    copyToClipboard("網頁令牌", token, sensitive = true)
                }
            },
            onCallbackUrlCaptured = if (!flow.pasteCode && !flow.pasteKey && flow.transport == SignInTransport.STANDARD) {
                { cb ->
                    showWebCapture = false
                    callbackInput = cb
                    onSubmitCallback(cb)
                }
            } else {
                null
            },
            onDismiss = { showWebCapture = false },
        )
    }
}
