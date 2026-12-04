package com.ignacioli.finecoach.features.share

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.toArgb
import com.ignacioli.finecoach.core.reporting.ShareReportDTO
import com.ignacioli.finecoach.designsystem.*
import java.io.ByteArrayOutputStream
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Fixed 390pt × 2x output; an attached, zero-size clipped host supplies lifecycle only. */
class ComposeShareReportRenderer(private val activity: Activity, private val zone: ZoneId) : ShareReportRenderer {
    override suspend fun render(dto: ShareReportDTO): List<ByteArray> = withContext(Dispatchers.Main.immediate) {
        val keys = reportBlockKeys(dto)
        val heights = linkedMapOf<String,Int>()
        // Measure each indivisible block using the production card at exactly the export width.
        for (key in keys) renderPage(dto,listOf(key)) { heights[key] = it }
        val padding = (FcSpacing.space8.value * 2f * 2f).toInt()
        val gaps = keys.map { key ->
            ((if (key.startsWith("exercise-") && key != "exercise-0") FcSpacing.space4 else FcSpacing.space6).value * 2f).toInt()
        }
        val pages = splitReportBlocks(keys.map { checkNotNull(heights[it]) - padding }, pagePadding = padding, spacingBefore = gaps)

        pages.map { indices -> renderPage(dto,indices.map { keys[it] }) {}.second }
    }
    private suspend fun renderPage(dto: ShareReportDTO, blocks: List<String>, measured: (Int)->Unit): Pair<Int,ByteArray> {
        val parent = activity.window.decorView as ViewGroup
        val host = FrameLayout(activity).apply { clipChildren=true; importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS }
        val view = ComposeView(activity)
        parent.addView(host, ViewGroup.LayoutParams(0,0))
        host.addView(view)
        try {
            view.setContent { CompositionLocalProvider(LocalDensity provides Density(2f,1f)) { FineCoachTheme {
                Box(Modifier.width(FcSpacing.space8 * 12 + FcSpacing.space3 / 2).padding(horizontal=FcSpacing.space4,vertical=FcSpacing.space8)) {
                    ShareReportCard(dto,zone,blocks=blocks)
                }
            } } }
            view.createComposition()
            view.measure(View.MeasureSpec.makeMeasureSpec(780, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
            view.layout(0,0,780,view.measuredHeight)
            val height=view.measuredHeight
            require(height in 1..8000) { "Report image exceeds pixel limit" }
            measured(height)
            val bitmap=Bitmap.createBitmap(780,height,Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(FcColors.surfacePage.toArgb())
                view.draw(Canvas(bitmap))
                return height to ByteArrayOutputStream().use { bytes -> check(bitmap.compress(Bitmap.CompressFormat.PNG,100,bytes)); bytes.toByteArray() }
            } finally { bitmap.recycle() }
        } finally { view.disposeComposition(); parent.removeView(host) }
    }
}
