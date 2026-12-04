package com.ignacioli.finecoach.features.archiveimport

import com.ignacioli.finecoach.core.archive.ArchiveImportFailure
import com.ignacioli.finecoach.core.archive.ArchiveModule
import com.ignacioli.finecoach.core.archive.ArchiveReplaceFailure
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object ArchiveImportPresentation {
    private val fileDatePattern = Regex("""-(\d{4})(\d{2})(\d{2})-\d{4}""")

    fun failureMessage(failure: ArchiveImportFailure): String = when (failure) {
        ArchiveImportFailure.WRONG_PASSWORD_OR_CORRUPTED -> "密码错误或文件已损坏，没有建立档案。"
        ArchiveImportFailure.INCOMPATIBLE_VERSION -> "这份档案来自不兼容的精练教练版本，没有建立档案。"
        ArchiveImportFailure.INVALID_ARCHIVE,
        ArchiveImportFailure.INSTALL_STATE_UNAVAILABLE,
        ArchiveImportFailure.ALREADY_INSTALLED,
        ArchiveImportFailure.BLOCKED_BY_COACH_DATA,
        ArchiveImportFailure.INTERRUPTED,
        ArchiveImportFailure.IMPORT_IN_PROGRESS -> "这不是有效的个人训练档案，没有建立档案。"
    }

    fun replaceFailureMessage(failure: ArchiveReplaceFailure): String = when (failure) {
        ArchiveReplaceFailure.NOT_NEWER -> "这份档案不比当前档案新。当前档案没有改变。"
        ArchiveReplaceFailure.DIFFERENT_SOURCE -> "这份档案来自另一个来源。当前档案没有改变。"
        ArchiveReplaceFailure.DIFFERENT_STUDENT -> "这份档案属于另一名学员。当前档案没有改变。"
        ArchiveReplaceFailure.WRONG_PASSWORD_OR_CORRUPTED -> "密码错误或文件已损坏。当前档案没有改变。"
        ArchiveReplaceFailure.INCOMPATIBLE_VERSION -> "这份档案来自不兼容的精练教练版本。当前档案没有改变。"
        ArchiveReplaceFailure.INVALID_ARCHIVE -> "这不是有效的个人训练档案。当前档案没有改变。"
        ArchiveReplaceFailure.NOT_INSTALLED -> "当前档案暂时无法读取，没有进行替换。"
        ArchiveReplaceFailure.INTERRUPTED,
        ArchiveReplaceFailure.IMPORT_IN_PROGRESS,
        ArchiveReplaceFailure.NO_PENDING_REPLACEMENT -> "替换没有完成。当前档案没有改变。"
    }

    fun fileDisplayName(rawName: String): String {
        val match = fileDatePattern.find(rawName)
        if (match != null) {
            val month = match.groupValues[2].toIntOrNull()
            val day = match.groupValues[3].toIntOrNull()
            if (month != null && day != null && month in 1..12 && day in 1..31) {
                return "个人训练档案 · ${month}月${day}日"
            }
        }
        return rawName
    }

    fun snapshotTime(instant: Instant, zone: ZoneId): String =
        DateTimeFormatter.ofPattern("uuuu年M月d日 HH:mm", Locale.CHINA)
            .withZone(zone)
            .format(instant)

    fun sourceLine(sourceLabel: String): String = "来源 · $sourceLabel"

    fun contentSummary(modules: Set<ArchiveModule>): String {
        val names = buildList {
            if (ArchiveModule.displayName in modules || ArchiveModule.sex in modules) add("基本资料")
            if (ArchiveModule.trainingRecords in modules) add("训练记录")
            if (ArchiveModule.bodyData in modules) add("身体数据")
            if (ArchiveModule.trends in modules) add("趋势与个人最佳")
            if (ArchiveModule.summaries in modules) add("学员课后总结")
            if (ArchiveModule.exerciseInfo in modules) add("动作资料")
        }
        return names.joinToString("、")
    }
}
