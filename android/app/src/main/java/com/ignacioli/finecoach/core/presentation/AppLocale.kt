package com.ignacioli.finecoach.core.presentation

import com.ignacioli.finecoach.core.domain.common.isSimplifiedChineseLocale
import java.util.Locale

object AppLocale {
    fun isSimplifiedChinese(locale: Locale = Locale.getDefault()): Boolean =
        isSimplifiedChineseLocale(locale)
}
