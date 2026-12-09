// fictional-data: scanner unit fixtures contain synthetic code strings only; no student records.
package com.ignacioli.finecoach

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Lexical scanner enforcing that Phase 3 Android sources do not retain un-migrated
 * hardcoded Chinese UI strings outside explicitly registered Phase 2/4/5 allowlists.
 */
internal object HardcodedChineseScanner {
    data class Violation(val path: String, val line: Int, val raw: String)
    data class ScanResult(val scannedFiles: List<File>, val violations: List<Violation>)

    private val cjk = Regex("[\\u4e00-\\u9fff]")
    private val pureLogCall = Regex("^\\s*(?:android\\.util\\.)?Log\\.(?:v|d|i|w|e|wtf)\\s*\\(.*\\)\\s*;?\\s*$")

    // Phase 4 (pending migration)
    val phase4Prefixes = listOf(
        "features/exercises/",
    )

    // Phase 5 (pending migration)
    val phase5Prefixes = listOf(
        "core/archive/",
        "features/archiveexport/",
        "features/archiveimport/",
        "features/viewer/",
    )
    val phase5Files = setOf(
        "platform/files/ArchiveExportFiles.kt",
    )

    // Phase 2 bilingual parsing/formatting core files
    val phase2BilingualFiles = setOf(
        "core/domain/common/CommonTypes.kt",
        "core/domain/body/BodyMetric.kt",
        "core/domain/training/DurationTextParser.kt",
        "core/domain/training/TrainingSet.kt",
        "core/presentation/LocaleDateFormatting.kt",
        "core/presentation/LocalizedErrorMapper.kt",
    )

    // Pure-Kotlin core domain/projection files with zh-Hans branches required by JVM/vector tests without Context
    val coreBilingualDomainFiles = setOf(
        "core/domain/appointment/Appointment.kt",
        "core/domain/credit/CoursePackage.kt",
        "core/domain/training/LastExercisePerformance.kt",
        "core/systementry/SessionActivityProjection.kt",
    )

    fun isAllowlisted(relativePath: String): Boolean =
        phase4Prefixes.any(relativePath::startsWith) ||
            phase5Prefixes.any(relativePath::startsWith) ||
            relativePath in phase5Files ||
            relativePath in phase2BilingualFiles ||
            relativePath in coreBilingualDomainFiles

    private enum class LexMode { CODE, LINE_COMMENT, BLOCK_COMMENT, STRING, TRIPLE_STRING, CHAR_LITERAL }

    /** Strips `//` and nested `/* ... */` comments while preserving string/char literals and line numbers. */
    internal fun stripComments(source: String): String {
        val out = StringBuilder(source.length)
        var i = 0
        var mode = LexMode.CODE
        var blockDepth = 0
        var escaped = false

        fun startsWithAt(token: String): Boolean = source.regionMatches(i, token, 0, token.length)

        while (i < source.length) {
            val ch = source[i]
            when (mode) {
                LexMode.CODE -> when {
                    startsWithAt("//") -> {
                        mode = LexMode.LINE_COMMENT
                        out.append("  ")
                        i += 2
                    }
                    startsWithAt("/*") -> {
                        mode = LexMode.BLOCK_COMMENT
                        blockDepth = 1
                        out.append("  ")
                        i += 2
                    }
                    startsWithAt("\"\"\"") -> {
                        mode = LexMode.TRIPLE_STRING
                        out.append("\"\"\"")
                        i += 3
                    }
                    ch == '"' -> {
                        mode = LexMode.STRING
                        escaped = false
                        out.append(ch)
                        i += 1
                    }
                    ch == '\'' -> {
                        mode = LexMode.CHAR_LITERAL
                        escaped = false
                        out.append(ch)
                        i += 1
                    }
                    else -> {
                        out.append(ch)
                        i += 1
                    }
                }
                LexMode.LINE_COMMENT -> {
                    if (ch == '\n') {
                        out.append('\n')
                        mode = LexMode.CODE
                    } else {
                        out.append(' ')
                    }
                    i += 1
                }
                LexMode.BLOCK_COMMENT -> when {
                    startsWithAt("/*") -> {
                        blockDepth += 1
                        out.append("  ")
                        i += 2
                    }
                    startsWithAt("*/") -> {
                        blockDepth -= 1
                        out.append("  ")
                        i += 2
                        if (blockDepth == 0) mode = LexMode.CODE
                    }
                    else -> {
                        out.append(if (ch == '\n') '\n' else ' ')
                        i += 1
                    }
                }
                LexMode.STRING -> {
                    out.append(ch)
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '"') {
                        mode = LexMode.CODE
                    }
                    i += 1
                }
                LexMode.TRIPLE_STRING -> {
                    if (startsWithAt("\"\"\"")) {
                        out.append("\"\"\"")
                        i += 3
                        mode = LexMode.CODE
                    } else {
                        out.append(ch)
                        i += 1
                    }
                }
                LexMode.CHAR_LITERAL -> {
                    out.append(ch)
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '\'') {
                        mode = LexMode.CODE
                    }
                    i += 1
                }
            }
        }
        return out.toString()
    }

    fun scanFile(relativePath: String, source: String): List<Violation> {
        val stripped = stripComments(source)
        val violations = mutableListOf<Violation>()
        stripped.lineSequence().forEachIndexed { index, lineText ->
            if (!pureLogCall.matches(lineText) && cjk.containsMatchIn(lineText)) {
                violations += Violation(relativePath, index + 1, lineText.trim())
            }
        }
        return violations
    }

    fun scanRoot(sourceRoot: File): ScanResult {
        check(sourceRoot.isDirectory) { "missing source root: $sourceRoot" }
        val packageRoot = sourceRoot.resolve("main/java/com/ignacioli/finecoach")
        check(packageRoot.isDirectory) { "missing main package root: $packageRoot" }
        val files = packageRoot.walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .sortedBy { it.path }
            .toList()
        check(files.isNotEmpty()) { "empty hardcoded Chinese scan" }
        val violations = files.flatMap { file ->
            val rel = file.relativeTo(packageRoot).invariantSeparatorsPath
            if (isAllowlisted(rel)) emptyList() else scanFile(rel, file.readText())
        }
        return ScanResult(files, violations)
    }
}

class HardcodedChineseScanTests {
    @Test
    fun actualSourceHasNoNonExemptChineseStrings() {
        val root = File(requireNotNull(System.getProperty("finecoach.sourceRoot")))
        val result = HardcodedChineseScanner.scanRoot(root)
        result.violations.forEach { println("HardcodedChinese ${it.path}:${it.line}: ${it.raw}") }
        assertEquals(
            "Found hardcoded Chinese outside allowlist: ${result.violations}",
            emptyList<HardcodedChineseScanner.Violation>(),
            result.violations,
        )
    }

    @Test
    fun scannerDetectsChineseInStringsAndCharLiterals() {
        val sample = """
            val title = "训练提醒"
            val multi = ${'"'}${'"'}${'"'}
                课程安排
            ${'"'}${'"'}${'"'}
            val ch = '组'
        """.trimIndent()
        val found = HardcodedChineseScanner.scanFile("Sample.kt", sample)
        assertEquals(listOf(1, 3, 5), found.map { it.line })
    }

    @Test
    fun scannerIgnoresCommentsNestedBlockCommentsAndPureLogCalls() {
        val sample = """
            // 单行注释里的中文
            /*
             * 多行注释里的中文
             * /* 嵌套注释里的中文 */
             * 仍然在注释里
             */
            Log.d("Tag", "调试日志中文")
            val ok = "http://example.invalid/path"
        """.trimIndent()
        assertEquals(emptyList<HardcodedChineseScanner.Violation>(), HardcodedChineseScanner.scanFile("Clean.kt", sample))
    }

    @Test
    fun scannerDoesNotTreatCommentMarkersInsideStringsAsComments() {
        val sample = """
            val a = "https://example.invalid // 中文"
            val b = "prefix /* 中文 */ suffix"
        """.trimIndent()
        val found = HardcodedChineseScanner.scanFile("QuotedMarkers.kt", sample)
        assertEquals(listOf(1, 2), found.map { it.line })
    }

    @Test
    fun missingSourceRootFails() {
        val missing = File(System.getProperty("java.tmpdir"), "missing-cjk-${java.util.UUID.randomUUID()}")
        val failure = assertThrows(IllegalStateException::class.java) { HardcodedChineseScanner.scanRoot(missing) }
        assertTrue(failure.message.orEmpty().contains("missing source root"))
    }
}
