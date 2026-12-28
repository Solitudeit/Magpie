package com.magpie.android.core

import com.magpie.android.data.ResolvedLanguage
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `SemVer compares numeric components and prereleases accurately`() {
        assertTrue(SemVer.parse("v0.7.10")!! > SemVer.parse("v0.7.4")!!)
        assertTrue(SemVer.parse("v1.0.0")!! > SemVer.parse("v0.9.9")!!)
        assertTrue(SemVer.parse("0.7.5")!! > SemVer.parse("0.7.5-beta.1")!!)
        assertTrue(SemVer.parse("0.7.5-beta.2")!! > SemVer.parse("0.7.5-beta.1")!!)
        assertEquals(SemVer.parse("v0.7.4"), SemVer.parse("0.7.4"))
        assertEquals(null, SemVer.parse("not-a-version"))
    }

    @Test
    fun `check parses primary manifest with bilingual notes and sha256`() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "version": "v0.7.6",
                  "size": "~101 MB",
                  "apkUrl": "https://github.com/Solitudeit/Magpie/releases/download/v0.7.6/Magpie_v0.7.6-debug.apk",
                  "sha256": "ABCDEF0123456789",
                  "releases": [
                    {
                      "version": "v0.7.6",
                      "date": "2026-12-21",
                      "notes": "新增功能 A · 修復問題 B",
                      "notesSimplified": "新增功能 A · 修复问题 B",
                      "page": "https://github.com/Solitudeit/Magpie/releases/tag/v0.7.6"
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )
        server.start()
        try {
            val checker = AppUpdateChecker(manifestUrls = listOf(server.url("/release.json").toString()))
            val result = checker.check(currentVersionName = "0.7.5", currentVersionCode = 28)
            assertTrue(result is UpdateCheckResult.UpdateAvailable)
            val info = (result as UpdateCheckResult.UpdateAvailable).info
            assertEquals("v0.7.6", info.version)
            assertEquals("~101 MB", info.size)
            assertEquals("2026-12-21", info.date)
            assertEquals("abcdef0123456789", info.sha256)
            assertEquals(listOf("新增功能 A", "修復問題 B"), info.noteItemsFor(ResolvedLanguage.ZH_HANT))
            assertEquals(listOf("新增功能 A", "修复问题 B"), info.noteItemsFor(ResolvedLanguage.ZH_HANS))
            assertFalse(info.isStronglyRecommended)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `check falls back to secondary URL when primary fails`() = runTest {
        val primary = MockWebServer()
        val fallback = MockWebServer()
        primary.enqueue(MockResponse().setResponseCode(503))
        fallback.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """
                {
                  "version": "v0.8.0",
                  "minVersion": "v0.7.6",
                  "size": "~102 MB",
                  "apkUrl": "https://github.com/Solitudeit/Magpie/releases/download/v0.8.0/Magpie_v0.8.0-debug.apk",
                  "releases": [
                    {
                      "version": "v0.8.0",
                      "date": "2026-12-25",
                      "notes": "重要安全修復"
                    }
                  ]
                }
                """.trimIndent(),
            ),
        )
        primary.start()
        fallback.start()
        try {
            val checker = AppUpdateChecker(
                manifestUrls = listOf(
                    primary.url("/release.json").toString(),
                    fallback.url("/release.json").toString(),
                ),
            )
            val result = checker.check(currentVersionName = "0.7.5", currentVersionCode = 28)
            assertTrue(result is UpdateCheckResult.UpdateAvailable)
            val info = (result as UpdateCheckResult.UpdateAvailable).info
            assertEquals("v0.8.0", info.version)
            assertTrue(info.isStronglyRecommended)
            // When notesSimplified is omitted, Simplified mode falls back to ZhHansConverter
            assertEquals("重要安全修复", info.notesFor(ResolvedLanguage.ZH_HANS))
        } finally {
            primary.shutdown()
            fallback.shutdown()
        }
    }

    @Test
    fun `check returns UpToDate when current version matches or exceeds remote`() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"version":"v0.7.5","apkUrl":"https://magpie.zlfrp.top/a.apk"}""",
            ),
        )
        server.start()
        try {
            val checker = AppUpdateChecker(manifestUrls = listOf(server.url("/release.json").toString()))
            val result = checker.check(currentVersionName = "0.7.5", currentVersionCode = 28)
            assertEquals(UpdateCheckResult.UpToDate("v0.7.5"), result)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `check supports optional versionCode tie-breaker for same version name`() = runTest {
        val server = MockWebServer()
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"version":"v0.7.5","versionCode":29,"apkUrl":"https://magpie.zlfrp.top/a.apk"}""",
            ),
        )
        server.start()
        try {
            val checker = AppUpdateChecker(manifestUrls = listOf(server.url("/release.json").toString()))
            val result = checker.check(currentVersionName = "0.7.5", currentVersionCode = 28)
            assertTrue(result is UpdateCheckResult.UpdateAvailable)
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `sanitizeHttpsUrl rejects non-https and malformed schemes`() {
        assertEquals(
            "https://github.com/Solitudeit/Magpie/releases/download/v0.7.5/Magpie_v0.7.5-debug.apk",
            AppUpdateChecker.sanitizeHttpsUrl("https://github.com/Solitudeit/Magpie/releases/download/v0.7.5/Magpie_v0.7.5-debug.apk"),
        )
        assertEquals("", AppUpdateChecker.sanitizeHttpsUrl("http://example.com/app.apk"))
        assertEquals("", AppUpdateChecker.sanitizeHttpsUrl("file:///etc/passwd"))
        assertEquals("", AppUpdateChecker.sanitizeHttpsUrl("javascript:alert(1)"))
        assertEquals("", AppUpdateChecker.sanitizeHttpsUrl("https://user@evil.com/app.apk"))
    }

    @Test
    fun `websiteDownloadUrl routes to matching regional page and autoCheck throttles 24h`() {
        assertEquals("https://magpie.zlfrp.top/#download", AppUpdateChecker.websiteDownloadUrl(ResolvedLanguage.ZH_HANT))
        assertEquals("https://magpie.zlfrp.top/zh-CN/#download", AppUpdateChecker.websiteDownloadUrl(ResolvedLanguage.ZH_HANS))

        val now = 1_700_000_000_000L
        assertFalse(AppUpdateChecker.shouldAutoCheck(autoCheckEnabled = false, lastCheckEpochMs = 0L, nowEpochMs = now))
        assertTrue(AppUpdateChecker.shouldAutoCheck(autoCheckEnabled = true, lastCheckEpochMs = 0L, nowEpochMs = now))
        assertFalse(
            AppUpdateChecker.shouldAutoCheck(
                autoCheckEnabled = true,
                lastCheckEpochMs = now - (AppUpdateChecker.AUTO_CHECK_INTERVAL_MS - 1_000L),
                nowEpochMs = now,
            ),
        )
        assertTrue(
            AppUpdateChecker.shouldAutoCheck(
                autoCheckEnabled = true,
                lastCheckEpochMs = now - AppUpdateChecker.AUTO_CHECK_INTERVAL_MS,
                nowEpochMs = now,
            ),
        )
    }
}
