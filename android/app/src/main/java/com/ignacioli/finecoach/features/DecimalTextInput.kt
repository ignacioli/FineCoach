package com.ignacioli.finecoach.features

/** Adapt locale decimal keyboards at the input boundary; incomplete/invalid text stays editable. */
fun normalizeDecimalInput(text: String): String = text.replace(',', '.')
