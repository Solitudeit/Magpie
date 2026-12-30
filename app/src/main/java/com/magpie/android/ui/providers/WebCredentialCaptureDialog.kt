package com.magpie.android.ui.providers

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Cookie
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.L
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults

private const val DESKTOP_CHROME_UA =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/135.0.0.0 Safari/537.36"

private val storageParserJson = Json { ignoreUnknownKeys = true }

/**
 * Universal built-in Android WebView credential extractor for ANY community plugin.
 *
 * Allows users to sign into any provider website directly on Android (with Desktop UA support and
 * 1-tap session reset for multi-account login) and extract either:
 * 1. Complete merged Cookies via [CookieManager] — including `HttpOnly` cookies that JS cannot see.
 * 2. `localStorage` / `sessionStorage` tokens via JavaScript inspection for SPA portals.
 * 3. Optional loopback OAuth callback URL interception.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebCredentialCaptureDialog(
    initialUrl: String,
    title: String = "內建瀏覽器登入",
    hint: String = "",
    onCookieCaptured: (String) -> Unit,
    onStorageTokenCaptured: (String) -> Unit = onCookieCaptured,
    onCallbackUrlCaptured: ((String) -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val view = LocalView.current

    val normalizedInitial = remember(initialUrl) {
        val trimmed = initialUrl.trim()
        when {
            SignInFlowHelper.isSafeBrowserUrl(trimmed) -> trimmed
            trimmed.isNotEmpty() && !trimmed.contains("://") -> "https://$trimmed"
            else -> ""
        }
    }

    var addressInput by remember(normalizedInitial) { mutableStateOf(normalizedInitial) }
    var currentUrl by remember(normalizedInitial) { mutableStateOf(normalizedInitial) }
    var desktopMode by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var mobileDefaultUa by remember { mutableStateOf("") }
    val visitedUrls = remember { mutableStateListOf<String>() }
    var storageEntries by remember { mutableStateOf<List<Pair<String, String>>?>(null) }

    fun navigateToInput(raw: String) {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        val target = if (SignInFlowHelper.isSafeBrowserUrl(trimmed)) {
            trimmed
        } else if (!trimmed.contains("://")) {
            "https://$trimmed"
        } else {
            feedbackBanner = "僅支援 http:// 或 https:// 網址"
            return
        }
        feedbackBanner = null
        addressInput = target
        currentUrl = target
        webViewRef?.loadUrl(target)
    }

    fun collectMergedCookies(): String {
        val cm = CookieManager.getInstance()
        runCatching { cm.flush() }
        val candidateUrls = LinkedHashSet<String>()
        val activeUrl = webViewRef?.url?.takeIf { SignInFlowHelper.isSafeBrowserUrl(it) } ?: currentUrl
        if (activeUrl.isNotBlank()) {
            candidateUrls.addAll(SignInFlowHelper.extractCandidateParentUrls(activeUrl))
        }
        if (normalizedInitial.isNotBlank()) {
            candidateUrls.addAll(SignInFlowHelper.extractCandidateParentUrls(normalizedInitial))
        }
        for (seen in visitedUrls.asReversed()) {
            candidateUrls.addAll(SignInFlowHelper.extractCandidateParentUrls(seen))
        }
        val headers = candidateUrls.mapNotNull { u ->
            runCatching { cm.getCookie(u) }.getOrNull()?.takeIf { it.isNotBlank() }
        }
        return SignInFlowHelper.mergeCookieHeaders(*headers.toTypedArray())
    }

    fun clearSessionCookies() {
        val cm = CookieManager.getInstance()
        cm.removeAllCookies {
            runCatching { cm.flush() }
        }
        runCatching { WebStorage.getInstance().deleteAllData() }
        webViewRef?.clearCache(true)
        visitedUrls.clear()
        feedbackBanner = "已清除所有 Cookie 與網頁快取，可切換新帳號登入"
        val reloadTarget = normalizedInitial.ifBlank { currentUrl }
        if (reloadTarget.isNotBlank()) {
            webViewRef?.loadUrl(reloadTarget)
        }
    }

    fun inspectWebStorage() {
        val wv = webViewRef ?: return
        val script = """
            (function() {
              var out = [];
              function dump(prefix, store) {
                try {
                  if (!store) return;
                  for (var i = 0; i < store.length; i++) {
                    var k = store.key(i);
                    var v = store.getItem(k);
                    if (k && v) out.push([prefix + k, String(v)]);
                  }
                } catch (e) {}
              }
              dump('', window.localStorage);
              dump('session:', window.sessionStorage);
              return JSON.stringify(out);
            })();
        """.trimIndent()
        wv.evaluateJavascript(script) { raw ->
            val parsed = runCatching {
                if (raw.isNullOrBlank() || raw == "null") return@runCatching emptyList<Pair<String, String>>()
                val unwrapped = storageParserJson.decodeFromString<String>(raw)
                val rows = storageParserJson.decodeFromString<List<List<String>>>(unwrapped)
                rows.mapNotNull { row ->
                    val k = row.getOrNull(0)?.trim().orEmpty()
                    val v = row.getOrNull(1)?.trim().orEmpty()
                    if (k.isNotEmpty() && v.isNotEmpty()) k to v else null
                }
            }.getOrDefault(emptyList())
            val ranked = SignInFlowHelper.rankStorageEntries(parsed)
            if (ranked.isEmpty()) {
                feedbackBanner = "目前頁面未偵測到 localStorage / sessionStorage 令牌，請先完成網頁登入或改用「提取 Cookie」"
            } else {
                feedbackBanner = null
                storageEntries = ranked
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { CookieManager.getInstance().flush() }
            webViewRef?.let { wv ->
                runCatching {
                    wv.stopLoading()
                    wv.destroy()
                }
            }
            webViewRef = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = apple.groupedBackground,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .imePadding(),
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Top navigation & editable address bar
                    Surface(
                        color = apple.cardSurface,
                        tonalElevation = 0.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(40.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = L("關閉"),
                                        tint = apple.label,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                IconButton(
                                    onClick = { webViewRef?.goBack() },
                                    enabled = canGoBack,
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = L("上一頁"),
                                        tint = if (canGoBack) apple.label else apple.tertiaryLabel,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(999.dp),
                                    color = apple.tertiaryFill,
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(38.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (addressInput.isEmpty()) {
                                            Text(
                                                text = L("輸入或貼上平台官網網址…"),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = apple.tertiaryLabel,
                                                maxLines = 1,
                                            )
                                        }
                                        BasicTextField(
                                            value = addressInput,
                                            onValueChange = { addressInput = it },
                                            singleLine = true,
                                            textStyle = MonoTabularStyle.copy(
                                                fontSize = 12.5.sp,
                                                color = apple.label,
                                            ),
                                            cursorBrush = SolidColor(apple.blue),
                                            keyboardOptions = KeyboardOptions(
                                                keyboardType = KeyboardType.Uri,
                                                imeAction = ImeAction.Go,
                                            ),
                                            keyboardActions = KeyboardActions(
                                                onGo = { navigateToInput(addressInput) },
                                            ),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = {
                                        desktopMode = !desktopMode
                                        webViewRef?.let { wv ->
                                            wv.settings.userAgentString = if (desktopMode) {
                                                DESKTOP_CHROME_UA
                                            } else {
                                                mobileDefaultUa.ifBlank { WebSettings.getDefaultUserAgent(wv.context) }
                                            }
                                            wv.settings.useWideViewPort = desktopMode
                                            wv.settings.loadWithOverviewMode = desktopMode
                                            wv.reload()
                                        }
                                        feedbackBanner = if (desktopMode) {
                                            "已切換桌面版瀏覽器（適合網頁掃碼與完整登入頁）"
                                        } else {
                                            "已切換手機版瀏覽器"
                                        }
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = if (desktopMode) Icons.Rounded.Computer else Icons.Rounded.PhoneAndroid,
                                        contentDescription = L(if (desktopMode) "切換手機版" else "切換桌面版"),
                                        tint = if (desktopMode) apple.blue else apple.secondaryLabel,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        clearSessionCookies()
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteSweep,
                                        contentDescription = L("清除工作階段（切換新帳號）"),
                                        tint = apple.secondaryLabel,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        if (addressInput.trim() != currentUrl) {
                                            navigateToInput(addressInput)
                                        } else {
                                            webViewRef?.reload()
                                        }
                                    },
                                    modifier = Modifier.size(38.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = L("重新載入"),
                                        tint = apple.label,
                                        modifier = Modifier.size(19.dp),
                                    )
                                }
                            }

                            if (loadProgress in 1..99) {
                                LinearProgressIndicator(
                                    progress = { loadProgress / 100f },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(2.dp),
                                    color = apple.blue,
                                    trackColor = Color.Transparent,
                                )
                            } else {
                                AppleInsetDivider(startIndent = 0.dp)
                            }
                        }
                    }

                    // Contextual instruction / status bar
                    val infoLine = feedbackBanner ?: hint.ifBlank {
                        "在下方網頁完成登入後，點擊底部「提取 Cookie」或「提取網頁令牌」即可自動回填（含 HttpOnly 憑證）。"
                    }
                    Surface(
                        color = if (feedbackBanner != null) statusPalette.warning.container else apple.elevatedSurface,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = L(infoLine),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (feedbackBanner != null) statusPalette.warning.content else apple.secondaryLabel,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }

                    // Live WebView
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    ) {
                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    layoutParams = ViewGroup.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                    mobileDefaultUa = settings.userAgentString
                                    settings.javaScriptEnabled = true
                                    settings.domStorageEnabled = true
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.setSupportMultipleWindows(false)
                                    settings.javaScriptCanOpenWindowsAutomatically = true
                                    settings.useWideViewPort = desktopMode
                                    settings.loadWithOverviewMode = desktopMode
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    settings.userAgentString = if (desktopMode) DESKTOP_CHROME_UA else mobileDefaultUa

                                    val cm = CookieManager.getInstance()
                                    cm.setAcceptCookie(true)
                                    cm.setAcceptThirdPartyCookies(this, true)

                                    webChromeClient = object : WebChromeClient() {
                                        override fun onProgressChanged(v: WebView?, newProgress: Int) {
                                            loadProgress = newProgress
                                        }
                                    }

                                    webViewClient = object : WebViewClient() {
                                        override fun shouldOverrideUrlLoading(
                                            v: WebView?,
                                            request: WebResourceRequest?,
                                        ): Boolean {
                                            val target = request?.url?.toString().orEmpty()
                                            if (target.isEmpty()) return false
                                            // Intercept loopback OAuth callbacks if caller wants them.
                                            if (onCallbackUrlCaptured != null) {
                                                val cb = SignInFlowHelper.extractCallbackFromClipboard(target)
                                                if (cb != null) {
                                                    onCallbackUrlCaptured(cb)
                                                    return false
                                                }
                                            }
                                            // Block non-http(s) app-jump schemes (e.g. baiduboxapp://, intent://)
                                            // so sites stay inside web login instead of showing ERR_UNKNOWN_URL_SCHEME.
                                            return !SignInFlowHelper.isSafeBrowserUrl(target)
                                        }

                                        override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                                            if (!url.isNullOrBlank() && SignInFlowHelper.isSafeBrowserUrl(url)) {
                                                currentUrl = url
                                                addressInput = url
                                                if (url !in visitedUrls) visitedUrls.add(url)
                                            }
                                            canGoBack = v?.canGoBack() == true
                                        }

                                        override fun onPageFinished(v: WebView?, url: String?) {
                                            if (!url.isNullOrBlank() && SignInFlowHelper.isSafeBrowserUrl(url)) {
                                                currentUrl = url
                                                addressInput = url
                                                if (url !in visitedUrls) visitedUrls.add(url)
                                            }
                                            canGoBack = v?.canGoBack() == true
                                            runCatching { CookieManager.getInstance().flush() }
                                        }
                                    }

                                    webViewRef = this
                                    if (normalizedInitial.isNotBlank()) {
                                        loadUrl(normalizedInitial)
                                    }
                                }
                            },
                        )

                        if (currentUrl.isBlank()) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = apple.cardSurface,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(24.dp),
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = L(title),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = apple.label,
                                    )
                                    Text(
                                        text = L("此插件未提供預設網址。請在上方網址列輸入平台官網位址並前往登入，完成後點擊下方提取按鈕即可取得 Cookie 或網頁令牌。"),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = apple.secondaryLabel,
                                    )
                                }
                            }
                        }
                    }

                    // Bottom credential extraction bar
                    Surface(
                        color = apple.cardSurface,
                        tonalElevation = 0.dp,
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            AppleInsetDivider(startIndent = 0.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                        val cookies = collectMergedCookies()
                                        if (cookies.isBlank()) {
                                            feedbackBanner = "尚未偵測到登入 Cookie，請先在上方網頁完成登入後再點一次"
                                        } else {
                                            onCookieCaptured(cookies)
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .height(46.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = apple.blue,
                                        contentColor = Color.White,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Icon(Icons.Rounded.Cookie, contentDescription = null, modifier = Modifier.size(17.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = L("提取 Cookie 並填入"),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                    )
                                }
                                Button(
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        inspectWebStorage()
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = apple.tertiaryFill,
                                        contentColor = apple.label,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = L("提取網頁令牌"),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Overlay picker for localStorage / sessionStorage tokens
                storageEntries?.let { entries ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.55f))
                            .clickable { storageEntries = null },
                        contentAlignment = Alignment.BottomCenter,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                            color = apple.cardSurface,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 520.dp)
                                .clickable(enabled = false) {},
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = L("選擇網頁儲存令牌（共 ${entries.size} 項）"),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = apple.label,
                                        )
                                        Text(
                                            text = L("已將疑似 Token／JWT／Session 欄位排在最前，點擊即可填入"),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = apple.secondaryLabel,
                                        )
                                    }
                                    IconButton(onClick = { storageEntries = null }) {
                                        Icon(Icons.Rounded.Close, contentDescription = L("關閉"), tint = apple.secondaryLabel)
                                    }
                                }

                                Button(
                                    onClick = {
                                        val jsonMap = LinkedHashMap<String, JsonPrimitive>()
                                        entries.take(20).forEach { (k, v) ->
                                            val cleanKey = k.removePrefix("session:")
                                            if (!jsonMap.containsKey(cleanKey)) {
                                                jsonMap[cleanKey] = JsonPrimitive(v)
                                            }
                                        }
                                        storageEntries = null
                                        onStorageTokenCaptured(JsonObject(jsonMap).toString())
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(44.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = apple.blue,
                                        contentColor = Color.White,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(L("以 JSON 匯入全部令牌欄位"), fontWeight = FontWeight.SemiBold)
                                }

                                LazyColumn(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f, fill = false),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                                ) {
                                    itemsIndexed(entries, key = { idx, item -> "${idx}_${item.first}" }) { _, (k, v) ->
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = apple.groupedBackground,
                                            border = if (apple.isDark) BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)) else null,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    view.performHapticFeedback(HapticFeedbackConstants.CONFIRM)
                                                    storageEntries = null
                                                    onStorageTokenCaptured(v)
                                                },
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                            ) {
                                                Text(
                                                    text = k,
                                                    style = MonoTabularStyle.copy(fontWeight = FontWeight.SemiBold),
                                                    color = apple.label,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                                Text(
                                                    text = v.take(140),
                                                    style = MonoTabularStyle.copy(fontSize = 11.sp),
                                                    color = apple.secondaryLabel,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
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
        }
    }
}
