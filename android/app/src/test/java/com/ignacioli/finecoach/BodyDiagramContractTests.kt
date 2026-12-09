// fictional-data: synthetic catalog part sets only.
package com.ignacioli.finecoach

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.ignacioli.finecoach.core.domain.common.BodyPart
import com.ignacioli.finecoach.designsystem.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "zh-rCN")
class BodyDiagramContractTests {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun bodyDiagram() {
        val summary = TrainedBodyPartsSummary(setOf(BodyPart.thighs,BodyPart.glutes),setOf(BodyPart.core,BodyPart.calves))
        assertEquals(FcColors.actionPrimary, bodyFill(summary, BodyPart.thighs))
        assertEquals(FcColors.textDisabled, bodyFill(summary, BodyPart.core))
        assertEquals(FcColors.surfaceSubtle, bodyFill(summary, null))
        assertEquals(12, bodyBlocks(false).size); assertEquals(11, bodyBlocks(true).size)
        compose.setContent { FineCoachTheme { FcBodyDiagram(summary) } }
        compose.onNodeWithTag("body-diagram").assertContentDescriptionEquals("主练 · 大腿、臀，次要 · 小腿、核心")
        compose.onNodeWithTag("body-diagram-front-label",true).assertTextEquals("正面")
        compose.onNodeWithTag("body-diagram-back-label",true).assertTextEquals("背面")
        val primaryLabel = compose.onNodeWithTag("body-diagram-primary-label",true).getUnclippedBoundsInRoot()
        val secondaryDot = compose.onAllNodesWithTag("conformance:Ellipse",true).onLast().getUnclippedBoundsInRoot()
        assertEquals(FcSpacing.space6, secondaryDot.left - primaryLabel.right)
    }
    @Test fun emptySummaryOmitsTheEntireBlock() {
        compose.setContent { FineCoachTheme { FcBodyDiagram(TrainedBodyPartsSummary(emptySet(),emptySet())) } }
        compose.onNodeWithTag("body-diagram").assertDoesNotExist()
    }
    @Test fun primaryOnlyHasNoSecondaryLegend() {
        compose.setContent { FineCoachTheme { FcBodyDiagram(TrainedBodyPartsSummary(setOf(BodyPart.chest),emptySet())) } }
        compose.onNodeWithTag("body-diagram-primary-label",true).assertExists()
        compose.onNodeWithTag("body-diagram-secondary-label",true).assertDoesNotExist()
    }
}
