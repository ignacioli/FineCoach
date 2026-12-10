package com.ignacioli.finecoach.core.presentation

import com.ignacioli.finecoach.core.domain.student.StudentDomainError
import com.ignacioli.finecoach.core.domain.student.StudentDomainException
import com.ignacioli.finecoach.core.domain.training.DomainError
import com.ignacioli.finecoach.core.domain.training.DomainException
import java.util.Locale

object LocalizedErrorMapper {
    fun message(error: DomainError, locale: Locale = Locale.getDefault()): String {
        val zh = AppLocale.isSimplifiedChinese(locale)
        return when (error) {
            DomainError.emptyText -> if (zh) "请输入内容" else "This field is required."
            DomainError.textTooLong -> if (zh) "输入内容过长" else "Text is too long."
            DomainError.invalidDecimal -> if (zh) "请输入有效小数" else "Enter a valid decimal number."
            DomainError.invalidNumber -> if (zh) "请输入有效数字" else "Enter a valid number."
            DomainError.invalidUnit -> if (zh) "计量单位不匹配" else "Measurement unit does not match."
            DomainError.invalidMode -> if (zh) "记录模式不支持当前字段" else "Field does not match record mode."
            DomainError.invalidState -> if (zh) "当前状态不允许此操作" else "This action is not available in the current state."
            DomainError.invalidIdentifier -> if (zh) "标识格式无效" else "Invalid identifier."
            DomainError.conflict -> if (zh) "存在重复或冲突" else "This value conflicts with an existing record."
            DomainError.notFound -> if (zh) "未找到对应记录" else "Record not found."
            DomainError.staleRevision -> if (zh) "内容已更新，请返回重新载入" else "Data has changed. Reload and try again."
            DomainError.incompatibleInput -> if (zh) "输入数据不兼容" else "Incompatible input."
        }
    }

    fun message(exception: DomainException, locale: Locale = Locale.getDefault()): String =
        message(exception.error, locale)

    fun message(error: StudentDomainError, locale: Locale = Locale.getDefault()): String {
        val zh = AppLocale.isSimplifiedChinese(locale)
        return when (error) {
            StudentDomainError.emptyText -> if (zh) "请输入学员姓名" else "Enter a student name."
            StudentDomainError.textTooLong -> if (zh) "输入内容过长" else "Text is too long."
            StudentDomainError.invalidState -> if (zh) "当前学员状态不允许此操作" else "This action is not available for the student's current state."
        }
    }

    fun message(exception: StudentDomainException, locale: Locale = Locale.getDefault()): String =
        message(exception.code, locale)
}
