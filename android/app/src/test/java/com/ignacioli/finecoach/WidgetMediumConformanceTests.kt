// fictional-data: approved AD-05 widget fixture only.
package com.ignacioli.finecoach

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN-notnight-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetMediumConformanceTests {
    @Test fun conformance() { WidgetConformanceCapture.verify(true) }
}
