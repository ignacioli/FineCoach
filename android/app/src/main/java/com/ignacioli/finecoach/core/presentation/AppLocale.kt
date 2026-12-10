package com.ignacioli.finecoach.core.presentation

import android.annotation.SuppressLint
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import com.ignacioli.finecoach.core.domain.common.isSimplifiedChineseLocale
import java.util.Locale

object AppLocale {
    fun isSimplifiedChinese(locale: Locale = Locale.getDefault()): Boolean =
        isSimplifiedChineseLocale(locale)

    @SuppressLint("NonObservableLocale")
    @Composable
    fun currentLocale(): Locale = LocalConfiguration.current.locales.get(0) ?: Locale.getDefault()
}
