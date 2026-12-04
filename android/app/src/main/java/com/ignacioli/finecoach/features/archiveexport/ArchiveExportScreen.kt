package com.ignacioli.finecoach.features.archiveexport

import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import com.ignacioli.finecoach.R
import com.ignacioli.finecoach.core.archive.*
import com.ignacioli.finecoach.core.interop.canonical.*
import com.ignacioli.finecoach.designsystem.*

val archiveDeliveryFacts=listOf("档案不是完整备份，不能用来恢复数据。","档案会包含刚才预览中的全部资料。","文件交出并被接收后，你和精练教练都无法撤回。",
    "学员只能删除自己设备上的副本。","学员删除不会影响你的原始数据、已保存的文件或其他副本。","通过其他方式把密码单独告诉学员，不要和档案一起发送。")

@Composable
fun ArchiveExportScreen(state: ArchiveExportState, onBack: () -> Unit, onShare: () -> Unit, onSave: () -> Unit) {
    val scope=rememberCoroutineScope()
    val back={ if(state.back()) onBack() }
    val title=when(state.step) { ArchiveExportStep.selection -> "导出个人训练档案"; ArchiveExportStep.preview -> "预览档案内容"; ArchiveExportStep.warning -> "交付前确认"; ArchiveExportStep.password -> "设置档案密码"; ArchiveExportStep.delivery -> "交付档案" }
    val subtitle=when(state.step) { ArchiveExportStep.selection -> "${state.source.student.displayName} · 档案只包含这名学员的数据"; ArchiveExportStep.preview -> "以下就是档案里的全部内容"; ArchiveExportStep.warning -> "确认以下事实后再设置密码"; ArchiveExportStep.password -> "学员打开档案时需要输入这个密码"; ArchiveExportStep.delivery -> "${state.source.student.displayName}的个人训练档案" }
    FcPageSecondary(title,back,tag="archive-export-header",subtitle=subtitle,bottom={
        when(state.step) {
            ArchiveExportStep.selection -> FcButton("预览",Modifier.testTag("archive-preview"),enabled=state.effective.isNotEmpty() && !state.busy) { scope.launch { state.preview() } }
            ArchiveExportStep.preview -> FcButton("继续",Modifier.testTag("archive-continue"),enabled=!state.busy) { state.continueFlow() }
            ArchiveExportStep.warning -> FcButton("我已了解，设置密码",Modifier.testTag("archive-confirm-facts"),enabled=!state.busy) { state.continueFlow() }
            ArchiveExportStep.password -> FcButton("生成档案",Modifier.testTag("archive-generate"),enabled=!state.busy) { scope.launch { state.generate() } }
            ArchiveExportStep.delivery -> if(state.outcome == ArchiveExportOutcome.handedToSystem) FcButton("完成",Modifier.testTag("archive-done")) { state.leave(); onBack() }
        }
    }) {
        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(top=FcSpacing.space4,bottom=FcSpacing.space6).testTag("archive-content"),verticalArrangement=Arrangement.spacedBy(FcSpacing.space4)) {
            when(state.step) {
                ArchiveExportStep.selection -> ArchiveSelectionContent(state)
                ArchiveExportStep.preview -> {
                    ArchivePreviewContent(state)
                    FcText("精练教练不会自动识别文字里的敏感内容，逐条检查后再继续。",style=FcTypography.caption,color=FcColors.textSecondary)
                }
                ArchiveExportStep.warning -> Column(Modifier.fillMaxWidth()) {
                    FcListRowDivider()
                    archiveDeliveryFacts.forEachIndexed { i,fact ->
                        Row(Modifier.fillMaxWidth().padding(vertical=FcSpacing.space3),horizontalArrangement=Arrangement.spacedBy(FcSpacing.space3)) {
                            FcStatusBadge(if(i<3) "!" else "i",if(i<3) FcColors.statusWarning else FcColors.actionPrimary,icon=painterResource(if(i<3) R.drawable.ic_ms_priority_high else R.drawable.ic_ms_info_i))
                            FcText(fact,Modifier.weight(1f),style=FcTypography.body,color=FcColors.textPrimary)
                        }
                        FcListRowDivider()
                    }
                }
                ArchiveExportStep.password -> {
                    FcTextField("设置密码（至少 8 个字符）",state.password,{ state.password=it },Modifier.testTag("archive-password"),secure=true,enabled=!state.busy)
                    FcTextField("再次输入密码",state.confirmation,{ state.confirmation=it },Modifier.testTag("archive-confirmation"),secure=true,enabled=!state.busy)
                    FcText("密码不会被保存，也无法找回。通过其他方式单独告诉学员。",style=FcTypography.caption,color=FcColors.textSecondary)
                    state.passwordIssue?.let { FcInlineResult(FcResultVariant.Failure,it,"重新输入。档案尚未生成。",painterResource(R.drawable.ic_ms_priority_high),tag="archive-password-issue") }
                }
                ArchiveExportStep.delivery -> {
                    ArchiveDeliveryResult(checkNotNull(state.outcome))
                    if(state.outcome != ArchiveExportOutcome.handedToSystem) {
                        FcButton("交给系统…",Modifier.testTag("archive-share"),enabled=!state.busy,onClick=onShare)
                        FcLinkButton("存储到文件",Modifier.testTag("archive-save"),enabled=!state.busy,onClick=onSave)
                    }
                    FcText("在系统面板中可以存到文件或发给其他 App。精练教练不托管文件，也不生成公开链接。",style=FcTypography.caption,color=FcColors.textSecondary)
                }
            }
            if(state.outcome == ArchiveExportOutcome.failed && state.step != ArchiveExportStep.delivery) FcInlineResult(FcResultVariant.Failure,"操作没有完成","档案尚未生成。返回后再试一次。",painterResource(R.drawable.ic_ms_priority_high),tag="archive-error")
        }
    }
}

@Composable
private fun ArchiveSelectionContent(state: ArchiveExportState) {
    Column(Modifier.fillMaxWidth().testTag("archive-selection")) {
        FcSectionLabel("包含内容",Modifier.padding(bottom=FcSpacing.space2))
        FcListRowDivider()
        state.groups.forEachIndexed { index,modules ->
            FcListGroupRow(listOf("基本资料","训练内容","身体数据")[index],if(index==2) state.source.bodyMetrics.map { ArchiveModule.bodyData in state.effective && (state.selection.metrics == null || it.identity in state.selection.metrics!!) } else modules.map { it in state.effective },index in state.expanded,{ state.expand(index) },{ state.toggleGroup(index) },
                painterResource(R.drawable.ic_ms_expand_more),painterResource(R.drawable.ic_ms_remove),Modifier.testTag("archive-group-$index"),tag="archive-group-$index",trailingNote=archiveGroupNote(state,index))
            FcListRowDivider()
            if(index in state.expanded) {
                if(index==2) state.source.bodyMetrics.forEach { metric ->
                    val chosen=ArchiveModule.bodyData in state.effective && (state.selection.metrics == null || metric.identity in state.selection.metrics!!)
                    FcListRow(metric.name ?: metricTitle(metric.kind),Modifier.testTag("archive-metric-${metric.identity}"),subtitle="${metric.measurements.size} 次测量",indented=true,
                        mode=FcRowMode.Selection(chosen) { state.toggleMetric(metric.identity) })
                    FcListRowDivider(indented=true)
                } else modules.forEach { module ->
                    val available=module in ArchiveSelection().effective(state.source) && (module !in setOf(ArchiveModule.trends,ArchiveModule.exerciseInfo) || ArchiveModule.trainingRecords in state.effective)
                    FcListRow(moduleTitle(module),Modifier.testTag("archive-module-${module.name}"),indented=true,
                        mode=if(available) FcRowMode.Selection(module in state.effective) { state.toggle(module) } else FcRowMode.Unavailable(if(module in setOf(ArchiveModule.trends,ArchiveModule.exerciseInfo) && state.source.sessions.isNotEmpty()) "需同时选择训练记录" else "无数据"))
                    FcListRowDivider(indented=true)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(FcSpacing.space2)) {
        FcSymbol(painterResource(R.drawable.ic_ms_lock_filled),Modifier.testTag("archive-exclusion-lock"),tint=FcColors.textSecondary)
        FcText("伤病、联系方式、教练备注、课包等永远不会导出",Modifier.weight(1f),style=FcTypography.caption,color=FcColors.textSecondary)
        FcLinkButton(if(state.showExclusions) "收起" else "查看全部",Modifier.testTag("archive-exclusions")) { state.showExclusions=!state.showExclusions }
    }
    if(state.showExclusions) FcText("永远不会导出：伤病与注意事项、教练备注、动作私有备注、课包、课程安排、课时调整、电话和微信、训练目标、动作图片、训练模板",Modifier.testTag("archive-exclusion-list"),style=FcTypography.caption,color=FcColors.textSecondary)
}
internal fun archiveGroupNote(state: ArchiveExportState, group: Int): String {
    val available=ArchiveSelection().effective(state.source)
    return when(group) {
        0 -> state.groups[0].filter { it in available }.joinToString("、",transform=::moduleTitle)
        1 -> "${state.source.sessions.size} 次训练 · ${state.groups[1].count { it in available && (it !in setOf(ArchiveModule.trends,ArchiveModule.exerciseInfo) || ArchiveModule.trainingRecords in state.effective) }} 项"
        else -> {
            val total=state.source.bodyMetrics.size
            val selected=state.source.bodyMetrics.count { ArchiveModule.bodyData in state.effective && (state.selection.metrics == null || it.identity in state.selection.metrics!!) }
            if(selected==total) "$total 项指标" else "$selected / $total 项指标"
        }
    }
}
private fun moduleTitle(m:ArchiveModule)=when(m) { ArchiveModule.displayName -> "姓名"; ArchiveModule.trends -> "趋势与个人最佳"; ArchiveModule.summaries -> "学员课后总结"; else -> m.title }
private fun metricTitle(kind:String)=mapOf("height" to "身高","weight" to "体重","bodyFatPercent" to "体脂率","chest" to "胸围","waist" to "腰围","hip" to "臀围","upperArm" to "上臂围","thigh" to "大腿围")[kind] ?: "自定义指标"

@Composable
fun ArchiveDeliveryResult(outcome: ArchiveExportOutcome) {
    val (title,message)=when(outcome) {
        ArchiveExportOutcome.generated -> "档案已生成" to "文件名不含学员姓名或其他资料。"
        ArchiveExportOutcome.handedToSystem -> "已交给系统" to "系统已接管文件。这不代表学员已收到或已导入。"
        ArchiveExportOutcome.cancelled -> "已取消，未交付" to "临时文件已清理。可以重新交给系统。"
        ArchiveExportOutcome.failed -> "交付失败" to "系统没有接管文件，临时文件已清理。可以重新交给系统。"
    }
    FcInlineResult(if(outcome==ArchiveExportOutcome.failed) FcResultVariant.Failure else if(outcome==ArchiveExportOutcome.cancelled) FcResultVariant.Info else FcResultVariant.Success,
        title,message,painterResource(if(outcome==ArchiveExportOutcome.failed) R.drawable.ic_ms_priority_high else R.drawable.ic_ms_info_i),modifier=Modifier.testTag("archive-result-${outcome.name}"),tag="archive-result-${outcome.name}")
}

@Composable
private fun ArchivePreviewContent(state: ArchiveExportState) {
    val frames=state.previewFrames
    fun values(section:Int)=frames.filter { it.section==section }.map { it.value(CanonicalJsonProfile.FCPA) }
    fun JsonObject.string(key:String)=(this[key] as? JsonString)?.value
    @Composable fun section(title:String,content:@Composable ()->Unit) {
        Column(Modifier.fillMaxWidth()) { FcSectionLabel(title,Modifier.padding(bottom=FcSpacing.space2)); FcListRowDivider(); content() }
    }
    values(2).firstOrNull()?.let { student -> section("基本资料") {
        student.string("displayName")?.let { FcLabelValueText("姓名",it); FcListRowDivider() }
        student.string("sex")?.let { FcLabelValueText("性别",mapOf("male" to "男","female" to "女","other" to "其他","undisclosed" to "不透露").getValue(it)); FcListRowDivider() }
    } }
    val sessions=values(4)
    if(sessions.isNotEmpty()) section("训练记录") {
        FcLabelValueText("范围","${sessions.first().string("localDate")} – ${sessions.last().string("localDate")}"); FcListRowDivider()
        FcLabelValueText("条数","${sessions.size} 次训练"); FcListRowDivider()
        val names=sessions.flatMap { session -> ((session["sections"] as JsonArray).elements).mapNotNull { (it as JsonObject).string("name") } }.distinct()
        if(names.isNotEmpty()) {
            FcSectionLabel("分区名称",Modifier.padding(top=FcSpacing.space2))
            names.forEach { FcListRow(it); FcListRowDivider() }
        }
        if(ArchiveModule.exerciseInfo !in state.effective) FcText("动作显示为「动作 1」「动作 2」…",style=FcTypography.caption,color=FcColors.textSecondary)
    }
    val exercises=values(3)
    if(ArchiveModule.exerciseInfo in state.effective) section("动作资料 · ${exercises.size} 个动作") {
        FcLabelValueText("内置动作","${exercises.count { it.string("kind")=="builtIn" }} 个（名称、肌群、器材）"); FcListRowDivider()
        val custom=exercises.filter { it.string("kind") != "builtIn" }
        if(custom.isNotEmpty()) FcSectionLabel("教练填写的动作名称",Modifier.padding(top=FcSpacing.space2))
        custom.forEach { FcListRow(it.string("name").orEmpty(),subtitle=if(it.string("kind")=="custom") "自定义动作" else "仅本次动作"); FcListRowDivider() }
    }
    if(ArchiveModule.trends in state.effective) section("趋势与个人最佳") { FcLabelValueText("计算范围","只用本档案的训练记录"); FcListRowDivider() }
    val summaries=values(5)
    if(summaries.isNotEmpty()) section("学员课后总结 · ${summaries.size} 条") {
        summaries.asReversed().forEach { FcListRow(it.string("text").orEmpty(),subtitle=it.string("localDate")); FcListRowDivider() }
    }
    val metrics=values(6)
    if(metrics.isNotEmpty()) section("身体数据") {
        metrics.forEach { metric ->
            val count=values(7).count { it.string("metricKey")==metric.string("key") }
            FcLabelValueText(metric.string("name") ?: metricTitle(metric.string("kind").orEmpty()),"$count 次测量 · ${metric.string("unit") ?: values(7).firstOrNull { it.string("metricKey")==metric.string("key") }?.string("enteredUnit").orEmpty()}")
            FcListRowDivider()
        }
    }
}
