package com.magpie.android.core

import com.magpie.android.api.GroupsResponseDto
import com.magpie.android.api.ModelRefDto
import com.magpie.android.api.ModelSpeedDto
import com.magpie.android.api.ProviderAccountDto
import com.magpie.android.api.ProviderItemDto
import com.magpie.android.data.KeepAlivePowerMode
import com.magpie.android.ui.common.BrandIconResolver
import com.magpie.android.ui.routing.RoutingViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepAlivePolicyTest {

    @Test
    fun performanceModeAlwaysHoldsBothWakeAndWifiLocksWhenRunning() {
        val localScreenOff = resolveKeepAliveLocks(
            running = true,
            mode = KeepAlivePowerMode.PERFORMANCE,
            lanEnabled = false,
            isCharging = false,
            isScreenInteractive = false,
        )
        assertTrue(localScreenOff.holdWakeLock)
        assertTrue(localScreenOff.holdWifiLock)

        val stopped = resolveKeepAliveLocks(
            running = false,
            mode = KeepAlivePowerMode.PERFORMANCE,
            lanEnabled = true,
            isCharging = true,
            isScreenInteractive = true,
        )
        assertFalse(stopped.holdWakeLock)
        assertFalse(stopped.holdWifiLock)
    }

    @Test
    fun smartModeEscalatesWifiLockWhenChargingOrInteractiveOrLan() {
        val batteryScreenOffLocal = resolveKeepAliveLocks(
            running = true,
            mode = KeepAlivePowerMode.SMART,
            lanEnabled = false,
            isCharging = false,
            isScreenInteractive = false,
        )
        assertTrue(batteryScreenOffLocal.holdWakeLock)
        assertFalse(batteryScreenOffLocal.holdWifiLock)

        val chargingScreenOffLocal = resolveKeepAliveLocks(
            running = true,
            mode = KeepAlivePowerMode.SMART,
            lanEnabled = false,
            isCharging = true,
            isScreenInteractive = false,
        )
        assertTrue(chargingScreenOffLocal.holdWakeLock)
        assertTrue(chargingScreenOffLocal.holdWifiLock)

        val eco = resolveKeepAliveLocks(
            running = true,
            mode = KeepAlivePowerMode.ECO,
            lanEnabled = true,
            isCharging = true,
            isScreenInteractive = true,
        )
        assertFalse(eco.holdWakeLock)
        assertFalse(eco.holdWifiLock)
    }

    @Test
    fun detectsColorOsAndLineageRomFamilies() {
        assertEquals(
            DeviceRomFamily.COLOR_OS,
            KeepAliveHelper.detectRomFamily(manufacturer = "OnePlus", brand = "OnePlus", display = "PJZ110_17.0"),
        )
        assertEquals(
            DeviceRomFamily.LINEAGE_AOSP,
            KeepAliveHelper.detectRomFamily(
                manufacturer = "OnePlus",
                brand = "OnePlus",
                display = "lineage_lemonadep-userdebug 16 BP2A",
            ),
        )
    }

    @Test
    fun recognizesTailscaleCgnatAddresses() {
        assertTrue(LanAddressMonitor.isTailscaleCgnatIpv4("100.64.0.1"))
        assertTrue(LanAddressMonitor.isTailscaleCgnatIpv4("100.101.42.9"))
        assertTrue(LanAddressMonitor.isTailscaleCgnatIpv4("100.127.255.254"))
        assertFalse(LanAddressMonitor.isTailscaleCgnatIpv4("100.63.0.1"))
        assertFalse(LanAddressMonitor.isTailscaleCgnatIpv4("192.168.1.50"))
    }

    @Test
    fun brandIconResolverMatchesFileAndPluginPrefixedHintsAndPrefersColor() {
        val assets = setOf("stepfun.svg", "stepfun-color.svg", "deepseek-color.svg", "minimax-color.svg", "qwen-color.svg")

        val stepfun = BrandIconResolver.resolve(iconHint = "stepfun", idHint = "stepfun", availableAssets = assets)
        assertNotNull(stepfun)
        assertEquals("stepfun.svg", stepfun!!.assetFileName)
        assertTrue(stepfun.isMonochrome)

        val deepseek = BrandIconResolver.resolve(iconHint = "deepseek", idHint = "deepseek", availableAssets = assets)
        assertNotNull(deepseek)
        assertEquals("deepseek-color.svg", deepseek!!.assetFileName)
        assertFalse(deepseek.isMonochrome)

        val wrapped = BrandIconResolver.resolve(iconHint = "file:minimax-color.svg", idHint = "minimax-code-global", availableAssets = assets)
        assertNotNull(wrapped)
        assertEquals("minimax-color.svg", wrapped!!.assetFileName)

        val pluginPkg = BrandIconResolver.resolve(iconHint = "", idHint = "magpie-plugin-qwen-coding", availableAssets = assets)
        assertNotNull(pluginPkg)
        assertEquals("qwen-color.svg", pluginPkg!!.assetFileName)

        assertTrue(
            BrandIconResolver.isLikelyMonochromeSvgBytes(
                """<svg fill="currentColor" viewBox="0 0 24 24"><path d="M0 0"/></svg>""".toByteArray(),
            ),
        )
    }

    @Test
    fun aiRoutingOrdersFasterModelFirstWhenSpeedsAreAvailable() {
        val groups = GroupsResponseDto(
            models = listOf(
                ModelRefDto(id = "pa/slow-opus", name = "Slow Opus", provider = "pa", providerName = "PA"),
                ModelRefDto(id = "pa/fast-sonnet", name = "Fast Sonnet", provider = "pa", providerName = "PA"),
            ),
        )
        val providers = listOf(
            ProviderItemDto(
                id = "pa",
                name = "PA",
                accounts = listOf(ProviderAccountDto(id = "a", user = "me@example.com")),
            ),
        )
        val speeds = mapOf(
            "pa/slow-opus" to ModelSpeedDto(ttft = 3200.0, tps = 25.0),
            "pa/fast-sonnet" to ModelSpeedDto(ttft = 450.0, tps = 95.0),
        )
        val reply = """{"groups":[{"id":"ai-pa","name":"PA 智能路由","routing":"order","members":["pa/slow-opus#me@example.com","pa/fast-sonnet#me@example.com"]}]}"""

        val proposals = RoutingViewModel.parseAiGroups(reply, groups, providers, emptyList(), speeds)
        assertEquals(1, proposals.size)
        assertEquals(
            listOf("pa/fast-sonnet#me@example.com", "pa/slow-opus#me@example.com"),
            proposals[0].members,
        )
    }
}
