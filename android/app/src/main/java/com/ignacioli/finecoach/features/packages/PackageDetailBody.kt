package com.ignacioli.finecoach.features.packages

import com.ignacioli.finecoach.designsystem.FcText
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.application.CoursePackageRecord
import com.ignacioli.finecoach.core.application.CreditAdjustmentRecord
import com.ignacioli.finecoach.core.domain.common.CoursePackageStatus
import com.ignacioli.finecoach.core.domain.common.CreditDirection
import com.ignacioli.finecoach.designsystem.FcColors
import com.ignacioli.finecoach.designsystem.FcComponentMetrics
import com.ignacioli.finecoach.designsystem.FcListRowDivider
import com.ignacioli.finecoach.designsystem.FcLabelValueText
import com.ignacioli.finecoach.designsystem.FcSectionLabel
import com.ignacioli.finecoach.designsystem.FcSpacing
import com.ignacioli.finecoach.designsystem.FcSymbol
import com.ignacioli.finecoach.designsystem.FcTypography
import java.time.ZoneId

@Composable
internal fun PackageDetailBody(
    studentName: String?,
    packageRecord: CoursePackageRecord,
    balance: Long,
    adjustments: List<CreditAdjustmentRecord>,
    zoneID: ZoneId,
    plus: Painter,
    minus: Painter,
    tagPrefix: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(FcSpacing.space4)) {
        if (!studentName.isNullOrEmpty()) {
            FcText(studentName, style = FcTypography.headline, color = FcColors.textSecondary)
        }
        val balanceDesc = pluralStringResource(R.plurals.package_balance_accessibility, balance.toInt(), balance)
        FcText(
            balance.toString(),
            modifier = Modifier
                .testTag("$tagPrefix-balance")
                .semantics { contentDescription = balanceDesc },
            style = FcTypography.numeralHero,
            color = FcColors.textPrimary,
        )
        Column(Modifier.fillMaxWidth()) {
            FcLabelValueText(
                stringResource(R.string.package_detail_credits_left),
                pluralStringResource(R.plurals.package_total_credits, packageRecord.totalCredits.toInt(), packageRecord.totalCredits),
            )
            FcLabelValueText(stringResource(R.string.package_detail_validity), packageValidity(packageRecord.endDate))
            if (packageRecord.status == CoursePackageStatus.ended) {
                FcLabelValueText(stringResource(R.string.package_detail_status), stringResource(R.string.package_status_ended))
            }
            FcListRowDivider()
        }
        FcSectionLabel(stringResource(R.string.package_detail_credit_history))
        if (adjustments.isEmpty()) {
            FcText(
                stringResource(R.string.package_ledger_empty),
                modifier = Modifier.testTag("$tagPrefix-empty"),
                style = FcTypography.style("callout", 400),
                color = FcColors.textSecondary,
            )
        } else {
            Column(Modifier.fillMaxWidth()) {
                adjustments.forEach { adjustment ->
                    AdjustmentRow(adjustment, zoneID, plus, minus, "$tagPrefix-adjustment-${adjustment.creditAdjustmentID.value}")
                    FcListRowDivider()
                }
            }
        }
    }
}

@Composable
private fun AdjustmentRow(
    adjustment: CreditAdjustmentRecord,
    zoneID: ZoneId,
    plus: Painter,
    minus: Painter,
    tag: String,
) {
    val debit = adjustment.direction == CreditDirection.debit
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = FcComponentMetrics.row)
            .testTag(tag)
            .padding(vertical = FcSpacing.space3),
        horizontalArrangement = Arrangement.spacedBy(FcSpacing.space3),
        verticalAlignment = Alignment.Top,
    ) {
        FcSymbol(if (debit) minus else plus)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FcSpacing.space1)) {
            FcText(adjustmentTitle(adjustment), style = FcTypography.body, color = FcColors.textPrimary)
            FcText(adjustmentReason(adjustment), style = FcTypography.caption, color = FcColors.textSecondary)
        }
        FcText(adjustmentDay(adjustment.createdAtUTC, zoneID), style = FcTypography.caption, color = FcColors.textSecondary)
    }
}
