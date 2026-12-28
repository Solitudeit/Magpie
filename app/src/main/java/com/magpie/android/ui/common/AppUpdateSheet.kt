package com.magpie.android.ui.common

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.magpie.android.core.AppUpdateChecker
import com.magpie.android.core.AppUpdateInfo
import com.magpie.android.ui.theme.LocalApplePalette
import com.magpie.android.ui.theme.LocalMagpieStatusPalette
import com.magpie.android.ui.theme.MonoTabularStyle
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard

@Composable
fun AppUpdateSheet(
    info: AppUpdateInfo,
    currentVersion: String,
    onDismiss: () -> Unit,
    onIgnoreVersion: (String) -> Unit,
) {
    val apple = LocalApplePalette.current
    val statusPalette = LocalMagpieStatusPalette.current
    val language = LocalResolvedLanguage.current
    val context = LocalContext.current

    val noteItems = info.noteItemsFor(language)
    val websiteUrl = AppUpdateChecker.websiteDownloadUrl(language)
    val directDownloadUrl = info.apkUrl.ifBlank { websiteUrl }

    fun openExternalHttps(url: String) {
        val safe = AppUpdateChecker.sanitizeHttpsUrl(url)
        if (safe.isBlank()) {
            Toast.makeText(
                context,
                AppLanguageRuntime.tr("下載連結無效，請前往官網下載"),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(safe)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(
                context,
                AppLanguageRuntime.tr("無法開啟瀏覽器，請手動前往官網下載"),
                Toast.LENGTH_SHORT,
            ).show()
        }
    }

    MochiModalSheet(
        onDismiss = onDismiss,
        title = "發現新版本 ${info.version}",
        detents = listOf(MochiSheetDetent.Medium, MochiSheetDetent.Large),
        initial = MochiSheetDetent.Medium,
    ) { dismiss ->
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            AppleSquircleIcon(
                icon = Icons.Rounded.CloudDownload,
                backgroundColor = apple.blue,
                size = 44.dp,
                iconSize = 24.dp,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = L("Magpie ${info.version}"),
                        style = MaterialTheme.typography.titleMedium,
                        color = apple.label,
                    )
                    if (info.isStronglyRecommended) {
                        AppleBadgePill(
                            text = "建議更新",
                            contentColor = statusPalette.warning.content,
                            containerColor = statusPalette.warning.container,
                        )
                    }
                }
                val metaText = buildList {
                    add("目前版本 v$currentVersion")
                    if (info.size.isNotBlank()) add(info.size)
                    if (info.date.isNotBlank()) add(info.date)
                }.joinToString(" · ")
                Text(
                    text = L(metaText),
                    style = MaterialTheme.typography.bodyMedium,
                    color = apple.secondaryLabel,
                )
            }
        }

        if (noteItems.isNotEmpty()) {
            MochiListCard(animateHeight = false) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = L("更新內容"),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = apple.secondaryLabel,
                    )
                    noteItems.forEach { line ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 7.dp)
                                    .size(5.dp)
                                    .clip(CircleShape)
                                    .background(apple.tertiaryLabel),
                            )
                            Text(
                                text = line,
                                style = MaterialTheme.typography.bodyMedium,
                                color = apple.label,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }

        if (info.sha256.isNotBlank()) {
            MochiListCard(animateHeight = false) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "SHA-256",
                            style = MaterialTheme.typography.labelSmall,
                            color = apple.tertiaryLabel,
                        )
                        Text(
                            text = info.sha256,
                            style = MonoTabularStyle,
                            color = apple.secondaryLabel,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    AppleCopyIconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            cm?.setPrimaryClip(ClipData.newPlainText("SHA-256", info.sha256))
                            Toast.makeText(
                                context,
                                AppLanguageRuntime.tr("已複製 SHA-256 校驗碼"),
                                Toast.LENGTH_SHORT,
                            ).show()
                        },
                        contentDescription = "複製 SHA-256",
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MochiButton(
                onClick = {
                    openExternalHttps(directDownloadUrl)
                    dismiss()
                },
                style = MochiButtonStyle.ProminentGlass,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MochiLucideIcon("download", size = 18.dp)
                MochiText(L(if (info.apkUrl.isNotBlank()) "直接下載 APK（瀏覽器）" else "前往官網下載更新"))
            }

            MochiButton(
                onClick = {
                    openExternalHttps(websiteUrl)
                    dismiss()
                },
                style = MochiButtonStyle.Tonal,
                modifier = Modifier.fillMaxWidth(),
            ) {
                MochiLucideIcon("globe", size = 18.dp)
                MochiText(L("前往官網下載頁"))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiButton(
                    onClick = {
                        onIgnoreVersion(info.version)
                        dismiss()
                    },
                    style = MochiButtonStyle.Text,
                ) {
                    MochiText(L("略過此版本"))
                }
                MochiButton(
                    onClick = dismiss,
                    style = MochiButtonStyle.Text,
                ) {
                    MochiText(L("稍後再說"))
                }
            }
        }
    }
}
