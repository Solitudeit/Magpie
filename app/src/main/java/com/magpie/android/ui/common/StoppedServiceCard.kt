package com.magpie.android.ui.common

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import ui.feice.mochi.basic.MochiActivityIndicator
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.Text as MochiText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.theme.LocalContentColor as MochiLocalContentColor

@Composable
fun StoppedServiceCard(
    onStartClick: () -> Unit,
    modifier: Modifier = Modifier,
    screenTitle: String? = null,
    title: String = "閘道服務已停止",
    description: String = "啟動本機 Magpie 閘道後，即可登入各平台帳號、管理路由組與檢視即時日誌。",
    isStarting: Boolean = false,
) {
    val view = LocalView.current
    val floatingBottomInset = LocalFloatingNavBottomInset.current
    var localStarting by remember { mutableStateOf(false) }
    val starting = isStarting || localStarting

    LaunchedEffect(localStarting) {
        if (localStarting) {
            kotlinx.coroutines.delay(10_000L)
            localStarting = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = 8.dp,
                bottom = 24.dp + floatingBottomInset,
            ),
    ) {
        if (!screenTitle.isNullOrBlank()) {
            AppleScreenHeader(title = screenTitle)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            MochiEmptyState(
                title = L(title),
                message = L(description),
                icon = {
                    MochiLucideIcon(
                        name = "power",
                        size = 44.dp,
                    )
                },
                action = {
                    MochiButton(
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            localStarting = true
                            onStartClick()
                        },
                        enabled = !starting,
                        style = MochiButtonStyle.ProminentGlass,
                    ) {
                        if (starting) {
                            MochiActivityIndicator(
                                size = 16.dp,
                                color = MochiLocalContentColor.current,
                            )
                            Spacer(Modifier.width(6.dp))
                            MochiText(L("正在啟動…"))
                        } else {
                            MochiLucideIcon(
                                name = "play",
                                size = 16.dp,
                            )
                            MochiText(L("啟動服務"))
                        }
                    }
                },
            )
        }
    }
}
