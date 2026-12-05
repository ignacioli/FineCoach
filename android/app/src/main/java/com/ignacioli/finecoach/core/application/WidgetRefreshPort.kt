package com.ignacioli.finecoach.core.application

/** Requested only after a durable mutation. Implementations must not turn widget failure into save failure. */
fun interface WidgetRefreshPort {
    suspend fun refresh()
    companion object { val None = WidgetRefreshPort {} }
}
internal suspend fun <T> ApplicationResult<T>.refreshWidget(widgets: WidgetRefreshPort): ApplicationResult<T> =
    also { if (it is ApplicationResult.Success) widgets.refresh() }
