package com.ignacioli.finecoach.core.application

import com.ignacioli.finecoach.core.domain.common.ValidatedText
import java.text.Normalizer
import java.util.Locale

/** Literal, case/diacritic-insensitive search shared by Room and the list snapshot. */
object StudentSearch {
    fun predicate(text: String?): (String) -> Boolean {
        val query = key(ValidatedText.optional(text)?.value.orEmpty())
        return { name -> key(name).contains(query) }
    }
    private fun key(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT)
}
