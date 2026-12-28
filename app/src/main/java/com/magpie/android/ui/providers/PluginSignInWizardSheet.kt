package com.magpie.android.ui.providers

import android.content.ClipboardManager
import android.content.Context
import android.view.HapticFeedbackConstants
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
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.SwapHoriz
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magpie.android.ui.common.AppleDesignTokens
import com.magpie.android.ui.common.AppleInsetDivider
import com.magpie.android.ui.common.BrandIconTile
import com.magpie.android.ui.common.MagpieMessageLocalizer
import com.magpie.android.ui.common.MochiModalSheet
import com.magpie.android.ui.theme.LocalApplePalette
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiSheetDetent
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import com.magpie.android.ui.common.L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginSignInWizardSheet(
    wizard: PluginSignInWizardState,
    onSelectMethod: (Int) -> Unit,
    onSubmitAnswer: (String) -> Unit,
    onSubmitApiKey: (String) -> Unit,
    onBackToMethods: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    var textAnswer by remember(wizard.currentPrompt?.key, wizard.selectedMethodIndex) { mutableStateOf("") }
    var apiKeyInput by remember(wizard.needsApiKey) { mutableStateOf("") }
    var revealSecret by remember(wizard.currentPrompt?.key, wizard.needsApiKey) { mutableStateOf(false) }
    val nestedBg = if (apple.isDark) apple.tertiaryFill else apple.groupedBackground
    val hairlineBorder = if (apple.isDark) BorderStroke(1.dp, Color.White.copy(alpha = 0.09f)) else null

    fun readClipboardText(): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
        return runCatching { cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString() }.getOrNull()
    }

    MochiModalSheet(
        onDismiss = onDismiss,
        title = wizard.provider.name.ifBlank { wizard.provider.pid },
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Large,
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
                    iconHint = wizard.provider.icon,
                    idHint = wizard.provider.pid.ifBlank { wizard.provider.id },
                    displayName = wizard.provider.name.ifBlank { wizard.provider.pid },
                    fallbackColor = apple.tertiaryFill,
                    fallbackIcon = Icons.Rounded.Extension,
                    size = 42.dp,
                    iconPadding = 7.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = L(wizard.provider.name.ifBlank { wizard.provider.pid }),
                        style = MaterialTheme.typography.titleLarge,
                        color = apple.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = L(when {
                            wizard.isBusy -> "正在連線插件核心…"
                            wizard.selectedMethodIndex == null -> "選擇登入方式"
                            wizard.needsApiKey -> "輸入平台 API Key"
                            wizard.currentPrompt != null -> "依插件指引完成驗證"
                            wizard.error.isNotBlank() -> "啟動登入時發生錯誤"
                            else -> "正在準備登入流程…"
                        }),
                        style = MaterialTheme.typography.bodyMedium,
                        color = apple.secondaryLabel,
                    )
                }
            }

            when {
                wizard.isBusy -> {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = nestedBg,
                        border = hairlineBorder,
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MochiActivityIndicator(
                                size = 20.dp,
                                color = apple.blue,
                            )
                            Text(
                                text = L("正在與插件核心通訊（發送驗證碼或讀取下一步）…"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                            )
                        }
                    }
                }

                wizard.selectedMethodIndex == null -> {
                    if (wizard.provider.methods.isEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = nestedBg,
                            border = hairlineBorder,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = L("此插件未提供互動登入方式。"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.secondaryLabel,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    } else {
                        val localizedMethods = MagpieMessageLocalizer.localizePluginMethods(
                            methods = wizard.provider.methods.map { it.localizedLabel() to it.type },
                            providerName = wizard.provider.name.ifBlank { wizard.provider.pid },
                        )

                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = nestedBg,
                            border = hairlineBorder,
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                wizard.provider.methods.forEachIndexed { idx, _ ->
                                    if (idx > 0) AppleInsetDivider(startIndent = 16.dp)
                                    val display = localizedMethods[idx]
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 58.dp)
                                            .clickable { onSelectMethod(idx) }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = L(display.title),
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                color = apple.label,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = L(display.subtitle),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = apple.secondaryLabel,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = apple.tertiaryLabel,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                wizard.needsApiKey -> {
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        label = { Text("API Key") },
                        singleLine = true,
                        textStyle = MonoTabularStyle,
                        visualTransformation = if (revealSecret) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        val clip = readClipboardText()?.trim().orEmpty()
                                        if (clip.isNotEmpty()) {
                                            apiKeyInput = clip
                                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        }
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
                                IconButton(
                                    onClick = { revealSecret = !revealSecret },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        imageVector = if (revealSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        contentDescription = L(if (revealSecret) "隱藏金鑰" else "顯示金鑰"),
                                        tint = apple.secondaryLabel,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done,
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { if (apiKeyInput.isNotBlank()) onSubmitApiKey(apiKeyInput) },
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = { onSubmitApiKey(apiKeyInput) },
                        enabled = apiKeyInput.isNotBlank(),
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
                        Text(L("確認並登入"), fontWeight = FontWeight.SemiBold)
                    }
                }

                wizard.currentPrompt != null -> {
                    val prompt = wizard.currentPrompt
                    Text(
                        text = L(prompt.localizedMessage()),
                        style = MaterialTheme.typography.titleMedium,
                        color = apple.label,
                    )

                    when {
                        prompt.type.equals("confirm", ignoreCase = true) -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Button(
                                    onClick = { onSubmitAnswer("false") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = apple.tertiaryFill,
                                        contentColor = apple.secondaryLabel,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(L("否"), fontWeight = FontWeight.Medium)
                                }
                                Button(
                                    onClick = { onSubmitAnswer("true") },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = apple.elevatedSurface,
                                        contentColor = apple.label,
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp),
                                ) {
                                    Text(L("確認"), fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        prompt.type.equals("select", ignoreCase = true) && prompt.options.isNotEmpty() -> {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = nestedBg,
                                border = hairlineBorder,
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    prompt.options.forEachIndexed { idx, opt ->
                                        if (idx > 0) AppleInsetDivider(startIndent = 16.dp)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 56.dp)
                                                .clickable { onSubmitAnswer(opt.value) }
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = L(opt.localizedLabel()),
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                    color = apple.label,
                                                )
                                                val hint = opt.localizedHint()
                                                if (hint.isNotBlank()) {
                                                    Text(
                                                        text = L(hint),
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = apple.secondaryLabel,
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.ChevronRight,
                                                contentDescription = null,
                                                tint = apple.tertiaryLabel,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        else -> {
                            val isPassword = prompt.type.equals("password", ignoreCase = true)
                            val isLongSecret = SignInFlowHelper.isLongSecretPrompt(
                                key = prompt.key,
                                message = prompt.localizedMessage(),
                                placeholder = prompt.placeholder,
                            )
                            val lowerHint = "${prompt.key} ${prompt.localizedMessage()} ${prompt.placeholder}".lowercase()
                            val keyboardType = when {
                                isPassword -> KeyboardType.Password
                                lowerHint.contains("phone") || lowerHint.contains("mobile") || lowerHint.contains("手機") || lowerHint.contains("手机") -> KeyboardType.Phone
                                lowerHint.contains("sms") || lowerHint.contains("otp") || lowerHint.contains("code") || lowerHint.contains("驗證碼") || lowerHint.contains("验证码") -> KeyboardType.Number
                                else -> KeyboardType.Text
                            }

                            OutlinedTextField(
                                value = textAnswer,
                                onValueChange = { textAnswer = it },
                                label = { Text(L(prompt.placeholder.ifBlank { "請輸入內容" })) },
                                singleLine = !isLongSecret,
                                maxLines = if (isLongSecret) 4 else 1,
                                textStyle = MonoTabularStyle,
                                visualTransformation = if (isPassword && !revealSecret) {
                                    PasswordVisualTransformation()
                                } else {
                                    VisualTransformation.None
                                },
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                val clip = readClipboardText()?.trim().orEmpty()
                                                if (clip.isNotEmpty()) {
                                                    textAnswer = clip
                                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                }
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
                                        if (isPassword) {
                                            IconButton(
                                                onClick = { revealSecret = !revealSecret },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(
                                                    imageVector = if (revealSecret) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                    contentDescription = L(if (revealSecret) "隱藏輸入" else "顯示輸入"),
                                                    tint = apple.secondaryLabel,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    }
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = keyboardType,
                                    imeAction = ImeAction.Done,
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        if (!wizard.isBusy) onSubmitAnswer(textAnswer)
                                    },
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            val isOptional = SignInFlowHelper.isOptionalPrompt(
                                message = prompt.localizedMessage(),
                                placeholder = prompt.placeholder,
                            )
                            val primaryActionLabel = if (textAnswer.isBlank() && isOptional) {
                                "跳過此步（留空繼續）"
                            } else {
                                "下一步"
                            }
                            Button(
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onSubmitAnswer(textAnswer)
                                },
                                enabled = !wizard.isBusy,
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
                                Text(L(primaryActionLabel), fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                else -> {
                    val retryIdx = wizard.selectedMethodIndex ?: 0
                    Button(
                        onClick = { onSelectMethod(retryIdx) },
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
                        Text(L("重試此登入方式"), fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (wizard.error.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = statusPalette.error.container,
                    border = BorderStroke(1.dp, statusPalette.error.content.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = statusPalette.error.content,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = L(MagpieMessageLocalizer.localizeErrorOrHint(wizard.error)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = statusPalette.error.content,
                        )
                    }
                }
            }

            if (wizard.provider.methods.size > 1 && wizard.selectedMethodIndex != null && !wizard.isBusy) {
                Button(
                    onClick = onBackToMethods,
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
                onClick = onDismiss,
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
                Text(L("取消"), fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(10.dp))
        }
    }
}
