package com.magpie.android.ui.navigation

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guardrail tests preventing Mochi Compose runtime crashes on Android:
 * 1. Recursive backdrop sampling: providing LocalMochiBackdrop above mochiBackdropSource(backdrop)
 *    causes inner MochiBarGroup / MochiSearchBar / MochiFloatingActionButton controls to sample
 *    their own ancestor captureLayer while RenderNode.beginRecording() is active (cyclic RenderNode
 *    graph -> immediate startup crash on Frame 2).
 * 2. Debug-mode MochiLucideIcon crash: MochiLucideIcon throws IllegalStateException in debug APKs
 *    if any icon name is missing from assets/mochi-icons/lucide.txt or lucide-aliases.txt.
 * 3. Nested unbounded vertical scroll inside scrollable MochiModalSheet.
 */
class MochiUiSafetyTest {

    private fun mainSourceRoot(): File {
        val direct = File("src/main/java")
        if (direct.isDirectory) return direct
        val fromRepoRoot = File("app/src/main/java")
        if (fromRepoRoot.isDirectory) return fromRepoRoot
        error("Could not locate app/src/main/java from working dir ${File(".").absolutePath}")
    }

    private fun allMainKotlinFiles(): List<File> =
        mainSourceRoot()
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()

    @Test
    fun noRecursiveLocalMochiBackdropAroundBackdropSource() {
        val violations = mutableListOf<String>()
        for (file in allMainKotlinFiles()) {
            val text = file.readText()
            if (!text.contains("mochiBackdropSource(")) continue
            val provideRegex = Regex("""LocalMochiBackdrop\s+provides\s+(?!null\b)""")
            for (match in provideRegex.findAll(text)) {
                val providePos = match.range.first
                val sourcePos = text.indexOf("mochiBackdropSource(", startIndex = providePos)
                if (sourcePos > providePos) {
                    val line = text.substring(0, providePos).count { it == '\n' } + 1
                    violations += "${file.path}:$line provides non-null LocalMochiBackdrop before mochiBackdropSource()"
                }
            }
        }
        assertTrue(
            "LocalMochiBackdrop must NEVER be provided above mochiBackdropSource(backdrop) " +
                "(causes self-sampling RenderNode crash in MochiBarGroup / MochiSearchBar / MochiFloatingActionButton):\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun allMochiLucideIconLiteralsExistInBundledLucideCatalog() {
        val assetDirs = listOf(
            File("build/intermediates/assets/debug/mergeDebugAssets/mochi-icons"),
            File("app/build/intermediates/assets/debug/mergeDebugAssets/mochi-icons"),
        )
        val iconsDir = assetDirs.firstOrNull { File(it, "lucide.txt").isFile }
        if (iconsDir == null) {
            // Merged assets are generated during assembleDebug / mergeDebugAssets; skip only if not yet merged.
            return
        }

        val canonical = File(iconsDir, "lucide.txt")
            .readLines(Charsets.ISO_8859_1)
            .asSequence()
            .filter { it.isNotEmpty() && !it.startsWith('#') }
            .map { it.substringBefore('\t') }
            .toHashSet()

        val aliases = File(iconsDir, "lucide-aliases.txt")
            .readLines(Charsets.ISO_8859_1)
            .asSequence()
            .filter { it.isNotEmpty() && !it.startsWith('#') && '\t' in it }
            .map { it.substringBefore('\t') }
            .filterNot { it.startsWith("@ion:") }
            .toHashSet()

        fun isValidLucideName(name: String): Boolean {
            if ('@' in name) return false
            if (name in canonical || name in aliases) return true
            for (suffix in listOf("-outline", "-sharp")) {
                if (name.endsWith(suffix) && name.length > suffix.length) {
                    val base = name.removeSuffix(suffix)
                    if (base in canonical || base in aliases) return true
                }
            }
            return false
        }

        val callRegex = Regex("""MochiLucideIcon\s*\(([^)]*)\)""", setOf(RegexOption.DOT_MATCHES_ALL))
        val firstLiteralRegex = Regex("""^\s*(?:name\s*=\s*)?"([^"]+)"""")
        val missing = mutableListOf<String>()

        for (file in allMainKotlinFiles()) {
            val text = file.readText()
            for (match in callRegex.findAll(text)) {
                val body = match.groupValues[1]
                val lit = firstLiteralRegex.find(body) ?: continue
                val iconName = lit.groupValues[1]
                if (!isValidLucideName(iconName)) {
                    val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                    missing += "${file.path}:$line -> \"$iconName\""
                }
            }
        }

        // Also validate dynamic icon names constructed via `when` / `if` branches.
        val dynamicNames = listOf(
            "circle-alert",
            "copy-check",
            "trash-2",
            "circle-check",
            "gift",
            "refresh-cw",
        )
        for (name in dynamicNames) {
            if (!isValidLucideName(name)) {
                missing += "dynamic -> \"$name\""
            }
        }

        assertTrue(
            "Invalid MochiLucideIcon name(s) will throw IllegalStateException in debug builds:\n" +
                missing.joinToString("\n"),
            missing.isEmpty(),
        )
    }

    @Test
    fun noUnboundedVerticalScrollInsideScrollableMochiModalSheet() {
        val violations = mutableListOf<String>()
        val callRegex = Regex("""\bMochiModalSheet\s*\(""")
        for (file in allMainKotlinFiles()) {
            val text = file.readText()
            for (match in callRegex.findAll(text)) {
                val prefix = text.substring((match.range.first - 6).coerceAtLeast(0), match.range.first).trim()
                if (prefix.endsWith("fun")) continue

                var i = match.range.last
                var parenDepth = 0
                while (i < text.length) {
                    when (text[i]) {
                        '(' -> parenDepth++
                        ')' -> {
                            parenDepth--
                            if (parenDepth == 0) break
                        }
                    }
                    i++
                }
                val args = text.substring(match.range.last + 1, i)
                if ("scrollable = false" in args) continue

                var j = i + 1
                while (j < text.length && text[j].isWhitespace()) j++
                if (j >= text.length || text[j] != '{') continue

                var braceDepth = 0
                var k = j
                while (k < text.length) {
                    when (text[k]) {
                        '{' -> braceDepth++
                        '}' -> {
                            braceDepth--
                            if (braceDepth == 0) break
                        }
                    }
                    k++
                }
                val body = text.substring(j, (k + 1).coerceAtMost(text.length))
                val forbidden = listOf("LazyColumn(", "verticalScroll(", "MochiPullToRefreshLazyColumn(")
                    .filter { it in body }
                if (forbidden.isNotEmpty()) {
                    val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                    violations += "${file.path}:$line embeds ${forbidden.joinToString()} inside scrollable MochiModalSheet"
                }
            }
        }
        assertTrue(
            "Scrollable MochiModalSheet wraps content in verticalScroll; nested vertical scrollables crash:\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun noLegacyAppleModalBottomSheetUsages() {
        val violations = mutableListOf<String>()
        for (file in allMainKotlinFiles()) {
            val text = file.readText()
            Regex("""\bAppleModalBottomSheet\s*\(""").findAll(text).forEach { match ->
                val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                violations += "${file.path}:$line still uses legacy AppleModalBottomSheet"
            }
        }
        assertTrue(
            "All bottom sheets must use MochiModalSheet or MochiLazyModalSheet so MochiSheetHeader " +
                "provides grabber safe clearance and bottom navigation-bar insets:\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }

    @Test
    fun noDualMediumLargeDetentBottomSheets() {
        val violations = mutableListOf<String>()
        val callRegex = Regex("""\bMochi(?:Lazy)?ModalSheet\s*\(""")
        for (file in allMainKotlinFiles()) {
            val text = file.readText()
            for (match in callRegex.findAll(text)) {
                val prefix = text.substring((match.range.first - 6).coerceAtLeast(0), match.range.first).trim()
                if (prefix.endsWith("fun")) continue
                var i = match.range.last
                var parenDepth = 0
                while (i < text.length) {
                    when (text[i]) {
                        '(' -> parenDepth++
                        ')' -> {
                            parenDepth--
                            if (parenDepth == 0) break
                        }
                    }
                    i++
                }
                val args = text.substring(match.range.last + 1, i)
                if ("MochiSheetDetent.Medium" in args && "MochiSheetDetent.Large" in args) {
                    val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                    violations += "${file.path}:$line mixes Medium and Large detents (hijacks body scroll at Medium)"
                }
            }
        }
        assertTrue(
            "MochiSheet with both Medium and Large detents intercepts upward body scroll at Medium " +
                "and measures content at Large height. Use a single detent (Large, or Medium for compact sheets):\n" +
                violations.joinToString("\n"),
            violations.isEmpty(),
        )
    }
}
