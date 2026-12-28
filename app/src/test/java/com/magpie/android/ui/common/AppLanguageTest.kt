package com.magpie.android.ui.common

import com.magpie.android.data.AppLanguage
import com.magpie.android.data.ResolvedLanguage
import com.magpie.android.data.resolveAppLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.util.Locale

class AppLanguageTest {

    @Test
    fun `fromKey defaults to Traditional Chinese for unknown or null values`() {
        assertEquals(AppLanguage.ZH_HANT, AppLanguage.fromKey(null))
        assertEquals(AppLanguage.ZH_HANT, AppLanguage.fromKey(""))
        assertEquals(AppLanguage.ZH_HANT, AppLanguage.fromKey("en"))
        assertEquals(AppLanguage.ZH_HANS, AppLanguage.fromKey("zh-hans"))
        assertEquals(AppLanguage.SYSTEM, AppLanguage.fromKey("system"))
    }

    @Test
    fun `resolveAppLanguage respects explicit choice and system script or region`() {
        assertEquals(ResolvedLanguage.ZH_HANT, resolveAppLanguage(AppLanguage.ZH_HANT, Locale.SIMPLIFIED_CHINESE))
        assertEquals(ResolvedLanguage.ZH_HANS, resolveAppLanguage(AppLanguage.ZH_HANS, Locale.TRADITIONAL_CHINESE))

        assertEquals(ResolvedLanguage.ZH_HANS, resolveAppLanguage(AppLanguage.SYSTEM, Locale.SIMPLIFIED_CHINESE))
        assertEquals(ResolvedLanguage.ZH_HANS, resolveAppLanguage(AppLanguage.SYSTEM, Locale("zh", "SG")))
        assertEquals(ResolvedLanguage.ZH_HANS, resolveAppLanguage(AppLanguage.SYSTEM, Locale.forLanguageTag("zh-Hans-US")))

        assertEquals(ResolvedLanguage.ZH_HANT, resolveAppLanguage(AppLanguage.SYSTEM, Locale.TRADITIONAL_CHINESE))
        assertEquals(ResolvedLanguage.ZH_HANT, resolveAppLanguage(AppLanguage.SYSTEM, Locale("zh", "HK")))
        assertEquals(ResolvedLanguage.ZH_HANT, resolveAppLanguage(AppLanguage.SYSTEM, Locale.forLanguageTag("zh-Hant-CN")))
        assertEquals(ResolvedLanguage.ZH_HANT, resolveAppLanguage(AppLanguage.SYSTEM, Locale.US))
    }

    @Test
    fun `convert returns identical instance in Traditional Chinese mode`() {
        val input = "閘道監聽埠號"
        assertSame(input, ZhHansConverter.convert(input, ResolvedLanguage.ZH_HANT))
    }

    @Test
    fun `convert translates Magpie terminology to idiomatic Simplified Chinese`() {
        val cases = mapOf(
            "閘道監聽埠號" to "网关监听端口",
            "本機閘道 · 埠口 3425" to "本机网关 · 端口 3425",
            "區網共用運行中" to "局域网共享运行中",
            "繁體中文" to "繁体中文",
            "簡體中文" to "简体中文",
            "跟隨系統" to "跟随系统",
            "啟動本機 Magpie 閘道後，即可登入各平台帳號、管理路由組與檢視即時日誌。" to
                "启动本地 Magpie 网关后，即可登录各平台账号、管理路由组与查看实时日志。",
            "內建 API Key 平台（共 10 家）" to "内置 API Key 平台（共 10 家）",
            "登入連結（可貼無痕分頁）" to "登录链接（可贴无痕标签页）",
            "請開啟「允許自啟動」與「允許完全背景行為」，並在多工卡片下拉上鎖" to
                "请开启“允许自启动”与“允许完全后台行为”，并在多任务卡片下拉上锁",
            "系統限制背景自動拉起前景服務，點擊此通知即可恢復運行" to
                "系统限制后台自动拉起前台服务，点击此通知即可恢复运行",
            "依圖片、長上下文、高思考或壓縮請求自動路由至指定成員" to
                "按图片、长上下文、高思考或压缩请求自动路由至指定成员",
            "套件名稱與 GitHub 倉庫" to "包名称与 GitHub 仓库",
            "拖曳調整面板高度" to "拖拽调整面板高度",
            "榨乾單號再切" to "榨干单号再切",
            "更新帳號併發限制失敗" to "更新账号并发限制失败",
            "每日用量彙報時間（選填，如 21:00）" to "每日用量汇报时间（选填，如 21:00）",
            "已開啟接近上限前覆查額度" to "已开启接近上限前复查额度",
            "透過手機簡訊驗證碼完成登入" to "通过手机短信验证码完成登录",
            "匯入授權權杖（Token）" to "导入授权令牌（Token）",
            "進階閘道設定" to "高级网关设置",
            "白名單 3 筆" to "白名单 3 条",
            "平台登入 (12)" to "平台登录 (12)",
            "請求增強 (2)" to "请求增强 (2)",
            "擴充技能 (4)" to "扩充技能 (4)",
            "閘道" to "网关",
            "活動" to "活动",
            "軟硬體驅動與網路緩存" to "软硬件驱动与网络缓存",
            "正在載入線上社群插件清單..." to "正在加载在线社区插件列表...",
            "自架 Bark 伺服器（選填，預設官方 api.day.app）" to "自建 Bark 服务器（选填，默认官方 api.day.app）",
            "尚未建立閘道 API Key，請先至「設定」建立金鑰後再套用別名" to "尚未创建网关 API Key，请先前往“设置”创建密钥后再应用别名",
            "需要圖形驗證碼，請至原 App 簽到" to "需要图形验证码，请前往官方 App 签到",
            "請在瀏覽器完成登入，完成後將自動回呼本機核心。" to "请在浏览器完成登录，完成后将自动回调本地核心。",
            "Bark 異常與簽到推播" to "Bark 异常与签到推送",
            "備份檔案已儲存" to "备份文件已保存",
            "首字逾時自動秒切（所有路由組預設）" to "首字超时自动秒切（所有路由组默认）",
            "智慧挑最快重置或最有餘裕的成員，失敗自動退避" to "智能挑最快重置或最有余量的成员，失败自动退避",
        )
        for ((src, expected) in cases) {
            assertEquals("Mismatch for: $src", expected, ZhHansConverter.toSimplified(src))
        }
    }

    @Test
    fun `convert leaves ASCII model IDs URLs and already Simplified strings intact`() {
        val passthrough = listOf(
            "OpenAI",
            "https://api.example.com/v1",
            "claude-3-7-sonnet-20250219",
            "127.0.0.1:3425",
            "启动本机网关后，即可登录各平台账号。",
        )
        for (input in passthrough) {
            assertEquals(input, ZhHansConverter.toSimplified(input))
        }
    }
}
