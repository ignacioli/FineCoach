# S4 entry and layout map

每个新交互一行（`design/design-system/components.md` §1.4）。行必须指向真实代码与测试。

| task | screen | visible control | testTag | mutation | width owner | test |
|---|---|---|---|---|---|---|
| T023 | 设置 42 | 备份与恢复行 | settings-backup | 打开页面，不写数据 | FcHubRow / settings-content | BackupEntryLayoutTests.settingsEntryIsVisibleClickableAndFullWidth |
| T023 | 备份 38 | 导出完整备份 | conformance:Primary button（首个） | 加密与 SAF 导出，取消不写结果 | FcButton / backup-content | BackupEntryLayoutTests.exportCancelHasNoResultAndSuccessfulHandoffClearsPasswords |
| T023 | 备份 38 | 设置口令 / 再次输入 | backup-password / backup-confirmation | 内存输入，不落盘 | FcTextField / backup-content | BackupEntryLayoutTests.exportRejectsShortAndMismatchedPasswordsWithoutOpeningPicker |
| T023 | 恢复 38 | 选择备份文件 | conformance:Secondary button | SAF 只读，取消不提示 | FcSecondaryButton / backup-content | BackupEntryLayoutTests.restorePickerCancelAndWrongMagicNeverMutateData |
| T023 | 恢复 38 | 备份口令 | backup-restore-password | 内存输入 | FcTextField / backup-content | BackupEntryLayoutTests.restoreRequiresVisibleConfirmationAndCancelDoesNotWrite |
| T023 | 恢复 38 | 恢复 | conformance:Primary button（末个） | 仅请求确认 | FcButton / backup-content | BackupEntryLayoutTests.restoreRequiresVisibleConfirmationAndCancelDoesNotWrite |
| T023 | 恢复确认 | 取消 / 替换 | backup-confirm-cancel / backup-confirm-accept | 取消不写；确认执行候选库与原子切换 | FcConfirmationDialog | BackupEntryLayoutTests.restoreRequiresVisibleConfirmationAndCancelDoesNotWrite |
| T023 | 38 结果 | 重试 | backup-result-retry | 再次请求确认，不自动覆盖 | FcInlineResult / FcLinkButton | BackupEntryLayoutTests.failedRestoreRetryIsVisibleAndOnlyRequestsConfirmation |

## T023 五行执行记录

- Class and basis：初轮 C，r2 为 D；按 S4-D09/D10/D11 复制批准的 38/确认态/42 PNG 与 layers，修复 DS anatomy 实现；r3 仅重新复制 38/确认态四份批准导出，不自行改目标设计。
- Scope：复用 DS-PAGE-HEADER、DS-TEXT-FIELD、DS-BUTTON、DS-SECTION、DS-HUB-ROW、DS-INLINE-RESULT、DS-CONFIRM-DIALOG；设置图标为批准 42 layer 9/1、9/2 的 feature-owned vector，不新增共享组件。
- Design decisions：S4-D10 备份行固定无副标题、64 高垂直居中；r2 已获准扩展 FcFeedback 的 visual tag、说明间距与成功 ✓；无新 token/持久字段。r3 调度者修正画板返回字形为 Android y58.5/h28.5，残余 GAP 关闭。
- Implementation and checks：功能与入口测试用 Compose v2；严格机器几何报告及 proposal 见 T023；L3 核心屏首次实现与 milestone 审核 PENDING。
- Result：r3 conformance 27 PASS / 0 FAIL / 0 MISSING，手工 0/27，双渲染稳定；P7 31/31。完整回归和历史已归因失败见 T025，L3/Checkpoint PENDING；未改实现、比较规则或已锁基线。

## Phase 4 · 分享报告 anatomy 与执行记录

分类与来源：C；S4-D03 批准 28、29、D-c/c2、D7b-r、DS-BODY-DIAGRAM，target 不变。
范围：复用 DS-PAGE-HEADER / DS-BUTTON / DS-TOGGLE / DS-SECTION / DS-LIST-ROW / DS-SET-ROW / DS-EQUIPMENT-ICON；新增 FcBodyDiagram；feature-owned ShareReportCard 同时用于预览和 PNG。
设计决策：卡片顺序为 header→stats→parts→每个 exercise→可选 bests→gains→summary→footer。区段间 space.6、动作间 space.4、段内 space.3/space.2，遵守 DS-PAGE-FLOW，画板手工距离不进入实现。gains 只投影 S3 SessionGains，不重新计算。
实现与检查：DTO exact allowlist、私有 lease 与启动清理测试已通过；人体图两态合同已通过；页面、渲染、G4 和 conformance 结果后补。
结果：Phase 4 checkpoint PENDING；29 首次核心屏 owner walkthrough 仍必需。

| screen | visible control | testTag | mutation | width owner | test |
|---|---|---|---|---|---|
| 训练总结 | 分享 | summary-share | 保存总结后打开同一 session 的设置 | FcButton | ShareReportEntryLayoutTests.summaryAndHistoryVisibleEntriesProjectTheSameDurableSession |
| 训练总结 | 跳过分享 | summary-skip-share | 保存总结后清栈回今日 | FcSecondaryButton | 同上 |
| 历史详情 | 分享 | history-detail-trailing | 无持久写入；打开同一 session | FcPageHeader | 同上 |
| 28 | 缩略卡 / 查看完整报告 | share-thumbnail | 仅 flow state | fillMaxWidth Column | ShareReportEntryLayoutTests.settingsChecksAndTogglesUpdateTheProjectionAndGeneratePreview |
| 28 | 训练记录 / 动作与组数 / 课程总结 | share-record / share-exercises / share-summary | 仅 DTO 投影开关 | FcListRow | 同上 |
| 28 | 个人最佳 / 训练容量 / 本节收获 | share-bests / share-volume / share-gains | 仅 DTO 投影开关 | full-width Row + FcToggle | 同上 |
| 28 | 生成报告卡 | share-generate | 仅进入只读预览 | FcButton + FcPinnedAction | 同上 |
| 29 | 分享 | share-preview-trailing | cache PNG + READ handoff，不标已发送 | FcPageHeader | ShareReportEntryLayoutTests.chosenAndCancelledHandoffsStayOnPreviewAndAlwaysCloseTheLease |
| 29 | 重试 | share-result-retry | 重新系统 handoff | FcInlineResult | ShareReportEntryLayoutTests.retryIsVisibleAfterCancellation |
| 29 | 完成 | share-done | 清栈回今日 | FcSecondaryButton + share-done-container | ShareReportEntryLayoutTests.previewShareAndDoneAreVisibleAndFillWidth |

## Phase 4 r2 · S4-D21 核心屏收敛

分类与来源：D；图例原 weight 平分偏离已批准 space.6 紧排，修实现；画板两份资产按 S4-D21 原字节替换。
范围：仅 FcBodyDiagram 图例 Row / Legend modifier 与既有合同断言；fixture、交互与其余组件不变。
设计决策：复用既有 DS-BODY-DIAGRAM；139 次与腿屈伸新纪录由真实 SessionGains 产生，未改规则或数据去配图。
实现与检查：沿用现有 selector、tolerance、origin 与比较规则；本轮仅跑 p4SharePreviewConformance、BodyDiagramContractTests、s0G3、p7SideBySide。
结果：strict 83 PASS / 16 failed（含 6 MISSING）；Body 3/0/0/0、G3 42/0/0/0、P7 34/0/0/0。剩余画板与资产待核项见 T035 r2；host 全量、独立 review 与负责人对照 review 仍 PENDING。

## Phase 4 r3 · S4-D23

分类与来源：批准画板的 drift repair 回填；两份指定 29 资产原字节更新，实现没有设计 delta。
范围：复用全部既有组件；app、test、fixture、map 均不修改，器材图标只读诊断。
设计决策：S4-D23 的页头、21/23 与 45/46 几何更新；139 次及新纪录归属不变。
实现与检查：仅 strict、G3、P7；图标按固定父框与 canonical SVG 对照，未调容差、mask、anchor、缩放或例外。
结果：strict 96 PASS / 2 FAIL / MISSING 0；G3 42/0/0/0、P7 34/0/0/0。两个剩余图标结论②，待调度者修画板；host/owner 验收 PENDING。

## Phase 4 r4 · S4-D24

分类与来源：批准画板图标 drift repair 回填，复制两份指定资产；实现没有设计 delta。
范围：app、test、fixture、map、比较器保持原样，复用所有既有组件与观测。
设计决策：画板 barbell / dumbbell 改为 canonical SVG 路径，layers 仅 source.status 变化。
实现与检查：本轮仅 strict、G3、P7；源码、map 与比较器前后 SHA 快照一致。
结果：strict 98 PASS / 0 FAIL / MISSING 0，4 矢量内部不可观测；G3 42/0/0/0、P7 34/0/0/0。T035 仍待 host 全量与负责人基线批准。

## Phase 5 · T040–T042

分类与来源：D（批准设计的实现）；26 S4 复用 S3 全部结构，仅按 S4-D20 插入已批准 M2-01 导出行；M2-02a～06d 复用 M2 已批准 anatomy。
范围：DS-PAGE-FLOW / PAGE-HEADER / PAGE-SECONDARY / SECTION / LIST-ROW / TEXT-FIELD / BUTTON / INLINE-RESULT 全部复用；无新 token、共享组件或导航过渡。页头→内容、段间 space.4；标签→列表 space.2；底部 space.6；水平由 PlatformShell 提供。
设计决策：S4-D03 / S4-D20 / AD-11；entry 复用 FcActionRow；移除 S3 核心屏在本轮 host 清单中的位置，改用 S4 task，历史资产/基线保留；owner 批准后才替换 manifest。
实现与检查：下表为 visible entry/layout map；新测试均 v2 rule；core strict 64 PASS / 0 FAIL / 0 MISSING，手工 1/64；其余验证见 T041/T042。
结果：core strict PASS；host acceptance、独立 review、owner 视觉验收与 baseline approval PENDING。

| screen | visible control | testTag | mutation | width owner | test |
|---|---|---|---|---|---|
| 26 S4 | 导出个人训练档案 | studentDetail.archiveExport | 仅打开 flow | FcActionRow.fillMaxWidth | ArchiveExportEntryLayoutTests.studentEntryIsVisibleClickableAndUsesRowWidth |
| M2-02 | 组展开 | archive-group-N-expand | 内存 expanded | FcListGroupRow | selectionPreviewFactsAndPasswordMismatchHaveVisibleControlsAndWidths |
| M2-02 | 组选中 / 部分选 | archive-group-N-toggle | 内存 selection | FcListGroupRow | ArchiveExportStateTests.groupAndMetricIntentAndDependencies |
| M2-02 | 七模块子项 | archive-module-N | 内存 selection | FcListRow.fillMaxWidth | selectionPreviewFactsAndPasswordMismatchHaveVisibleControlsAndWidths |
| M2-02 | 指标子项 | archive-metric-ID | 内存 selection | FcListRow.fillMaxWidth | ArchiveExportStateTests.groupAndMetricIntentAndDependencies |
| M2-02 | 查看全部 / 收起 | archive-exclusions | 内存 disclosure | FcLinkButton | ArchiveExportStateTests.groupAndMetricIntentAndDependencies |
| M2-02 | 预览 | archive-preview | 持久复用/创建档案身份，冻结快照 | FcButton.fillMaxWidth | selectionPreviewFactsAndPasswordMismatchHaveVisibleControlsAndWidths |
| M2-03 | 继续 | archive-continue | 内存 step | FcButton.fillMaxWidth | selectionPreviewFactsAndPasswordMismatchHaveVisibleControlsAndWidths |
| M2-04 | 我已了解，设置密码 | archive-confirm-facts | 内存 step | FcButton.fillMaxWidth | selectionPreviewFactsAndPasswordMismatchHaveVisibleControlsAndWidths |
| M2-05 | 两次密码输入 | archive-password / archive-confirmation | 仅内存，不 Saveable | FcTextField.fillMaxWidth | selectionPreviewFactsAndPasswordMismatchHaveVisibleControlsAndWidths |
| M2-05 | 生成档案 / 不一致就地提示 | archive-generate / archive-password-issue | 加密私有临时文件，verify 后显示生成 | FcButton / FcInlineResult | ArchiveExportStateTests.passwordPolicyCallsCodecOnlyAfterValidConfirmation |
| M2-06a～d | 交给系统… / 重试 | archive-share | 临时只读 grant；结束清理 | FcButton.fillMaxWidth | fourDeliveryStatesAreRenderedAndHandoffAlwaysCleansPrivateFiles |
| M2-06a～d | 存储到文件 | archive-save | SAF CreateDocument + 完整 readback | FcLinkButton | ArchiveExportStateTests.safCancellationAndSuccessAreDistinctAndOrphansAreCleaned |
| M2-06b | 完成 | archive-done | 清空内存并离开 | FcButton.fillMaxWidth | fourDeliveryStatesAreRenderedAndHandoffAlwaysCleansPrivateFiles |
| 各步骤 | ‹ / 系统返回 | archive-export-header-back | step back / leave；清空密码 | FcPageHeader / PlatformShell | ArchiveExportStateTests.backClearsPasswordsAndPreservesSnapshotUntilSelection |

Phase 5 最终结果（r6 / S4-D27）：全量1416/0/0/0，s0Conformance 1/0/0/0、分享预览core 1/0/0/0、学员详情S4 core 1/0/0/0、P7 43/0/0/0、G3 42/0/0/0、G4 30/0/0/0。29与26 S4基线获负责人批准并锁定；旧S3照afd3c50先例从默认全量退役，历史测试类/显式任务/PNG/manifest条目保留。原15张PNG hash不变；T034/T035/T042 PASS（宿主最终复跑待定），没有剩余画板或实现项。sourceName修复见T040 r5。

## Phase 5 r2 · S4-D26

分类与来源：D；DS-LIST-ROW CG-1 已批准分组 anatomy 明定尾部说明，lock.fill 已在 AD-01 清单；没有新设计。
范围：仅补 FcListGroupRow 可选 trailingNote、M2-02 摘要与 Material lock；现有调用默认 null；S1ComponentCatalog 无 group state，不扩展。
设计决策：说明沿用 caption / text.secondary / space.3；lock 使用 pinned upstream outlined/400 FILL=1，依据同类装饰 icon star_filled / folder 的 weight 400；components.md Android 实现回填一行。
实现与检查：L1 有/无说明契约覆盖 default/null、朗读顺序、两点击区、宽高；asset test 登记 lock 来源/weight/fill；交互入口及 mutation、width owner 沿用 r1，没有新交互。
结果：两项实现缺口已补齐；最终门禁计数见 T042 r2；画板项 0，剩余实现项 0，host / owner approval PENDING。

r2 最终：全量1414/2/0/0（旧 S3 预期 + inventory 20→21 计数差异）；G2 替代40/0/0/0及66/0/0/0，G3 42、G4 30、P7 43、S4 core 1、s0Conformance 1、G1 40均0 failures/errors/skips。S4 render hash与r1相同；T041实现PASS，整体验收PENDING；额外FAIL按要求只报告。

## Phase 6a · T050–T051

分类与来源：C（已批准 M2 画板与 S4-D28 的实现）；目标为 `design/m2-hifi/screens/M2-07..10` 与 `M2-19a/b` 及 AD-11。
范围：复用 `DS-PAGE-HEADER` / `DS-PAGE-SECONDARY` / `DS-HUB-ROW` / `DS-LIST-ROW` / `DS-TEXT-FIELD` / `DS-BUTTON` / `DS-INLINE-RESULT` / `FcStatusLabel` / `FcSectionLabel`；无新 token、共享组件、Room schema 变更或导航过渡；`ViewerRoot` 仅为不含教练写用例的 T050 占位。
设计决策：安装态不持久化，`backup_settings` 写入 `onboarding.completed`（`typedValue='true'`, `schemaVersion=1`，随 FCBK section 8 备份/恢复）；快照落 `<filesDir>/archive-viewer/` 原子指针切换；`M2-07` 按 AD-01 接入 `outlined/300` `ic_ms_person`（`person`）与 `ic_ms_download`（`arrow.down.doc`），assets 计数 21→23。
实现与检查：下表为 Phase 6a visible entry / layout map，测试均使用 Compose v2 rule；`ComponentCatalogTests` 6/0、P7 50/0、G3 42/0、G4 34/0（含新 suite 4/0）、FcbkGolden 5/0、FcpaGolden 4/0、ScopeBoundary 25/0、Capability 10/0、InstallStateResolver 8/0、ArchiveImportUseCases 4/0、全量 `testDebugUnitTest` 1433/0。
结果：T050 / T051 修复轮（含 M2-07 图标）代码与单测门禁 PASS；真机 SAF/ACTION_VIEW、宿主 `lint`/`assembleDebug` 与 L3 视觉对照仍 PENDING。

| task | screen | visible control | testTag | mutation | width owner | test |
|---|---|---|---|---|---|---|
| T050/T051 | M2-07 | Coach 使用 | first-launch-coach | 写入 `backup_settings` `onboarding.completed` 并进今日 | FcHubRow / first-launch-content | ArchiveImportEntryLayoutTests.firstLaunchChoiceHasTwoFullWidthOptionsAndPickerCancelLeavesNoError |
| T051 | M2-07 | 导入个人训练档案 | first-launch-import | 仅切入导入页 | FcHubRow / first-launch-content | 同上 |
| T051 | M2-08a/b | 档案文件 | archive-import-file | SAF 只读选择；取消就地保持 | FcLabelValueRow / archive-import-content | ArchiveImportEntryLayoutTests.importPickCancelPasswordRetryAndSummaryAreVisibleAndFullWidth |
| T051 | M2-08a/b | 输入档案密码 | archive-import-password | 仅内存口令；成功或离开清空 | FcTextField / archive-import-content | 同上 |
| T051 | M2-08a | 导入 | archive-import-submit | 内存解码（含 magic 拒绝非档案）+ `ArchiveSnapshotStore.commit` | FcButton / archive-import-content | 同上 |
| T051 | M2-08b | 失败内联提示 / 重试 | archive-import-failure / archive-import-result-retry | 重试重新解码 | FcInlineResult / archive-import-content | 同上 |
| T051 | M2-10 | 开始查看 | archive-summary-start | 重载安装态进入 `ViewerRoot` | FcButton / FcPageSecondary | 同上 |
| T051 | M2-09 | 知道了 / 顶栏返回 | archive-blocked-acknowledge / archive-blocked-header-back | 无读取、无写操作，关闭说明 | FcButton / archive-blocked-content | ArchiveImportEntryLayoutTests.blockedCoachScreenAndReplaceConfirmCancelAreVisibleAndFullWidth |
| T051 | M2-19b | 档案文件 / 密码 / 导入 / 拒绝提示 / 重试 | archive-replace-file / archive-replace-password / archive-replace-submit / archive-replace-failure / archive-replace-result-retry | `prepareReplacement`（策略/magic 拒绝均不改旧快照）；重试重新解码 | FcLabelValueRow / FcTextField / FcButton / archive-replace-content | 同上 |
| T051 | M2-19a | 返回（取消）/ 替换为新档案 | archive-replace-confirm-header-back / archive-replace-confirm | 取消丢弃候选；确认原子切换快照 | FcPageHeader / FcButton / archive-replace-confirm-content | 同上 |
| T051 | `ACTION_VIEW`（无后缀 `content://` / `.fcarchive`） | 系统打开分流 | `MainActivity` -> `S1Root` | unselected 预填导入（解码按 magic 校验）；coach 直接拦截 M2-09 | — | ArchiveImportEntryLayoutTests.actionViewFcarchiveIntentOpensBlockedForCoachAndPrefilledImportForUnselected |

## Phase 6b1 · T052 查看模式页面

分类与依据：C（已批准 M2 画板 M2-11-viewer-home-s4、M2-12～M2-18、M2-20 与 S4-D28 的实现；`W-01b` / `W-02` 属 Coach 引导而非查看模式，未自创查看入口）。
范围：复用 `DS-PAGE-PRIMARY` / `DS-PAGE-SECONDARY` / `DS-PAGE-HEADER` / `DS-HUB-ROW` / `DS-LIST-ROW` / `DS-ACTION-ROW` / `DS-LABEL-VALUE-ROW` / `DS-SEGMENTED` / `DS-CHIP` / `DS-TEXT-FIELD` / `DS-BOTTOM-SHEET` / `DS-CONFIRM-DIALOG` / `DS-STATUS` / `DS-INLINE-RESULT` / `DS-BODY-DIAGRAM` / `DS-EQUIPMENT-ICON`，以及 S3 `ReadOnlySessionRecordCard`、`TrendsBodyContent`、`TrendExercisePickerSheet`、`PersonalBestRow`、`FcTrendChart`、`BodyMetricValueRow`、`BodyMetricHistoryRow`；`M/designsystem/**` 无修改。
设计决策：AD-01 `outlined/300` 补充 `ic_ms_info`、`ic_ms_menu_book`、`ic_ms_accessibility_new`、`ic_ms_trending_up`（assets 23→27）；`M2-18` `display-settings.json` 保存 `kg/lb`、`cm/in`、`standard/compact`，其中 `compact` 行高依赖未放行的 `FcRows.kt` 故本轮停下；`W-01b` / `W-02` 无查看模式入口依据，不自创入口。
实施与检查：下表为 Phase 6b1 visible entry / layout map（Compose v2 rule）；M2-11 严格门禁（`p4ViewerHomeConformance`）、`M2-11-viewer-home-s4.map.json`、`proposed-board.json`、T053 对照页与 T054 证据留 6b2。
结果：T052 页面、只读隔离（反射 + ScopeBoundary）、4 项 AD-01 图标、FCPA golden 导入与 P7 capture（59/0）完成；`M2-11` 严格门禁（`p4ViewerHomeConformance`）、`M2-11-viewer-home-s4.map.json`、`proposed-board.json`、T053 对照页与 T054 证据 PENDING（留 6b2）。

| task | screen | visible control | testTag | mutation | width owner | test |
|---|---|---|---|---|---|---|
| T052 | M2-11 | 设置齿轮 | viewer-home-settings | 无持久写；导航至 M2-18 | FcTitleIconButton / viewer-home-root | ViewerEntryLayoutTests.homeHasFiveClickableEntriesUnavailableExerciseRowAndFullWidthRows |
| T052 | M2-11 | 训练记录 / 身体数据 / 趋势与个人最佳 / 关于本档案 | viewer-home-records / viewer-home-body / viewer-home-trends / viewer-home-about | 无持久写；导航至对应子页 | FcHubRow / viewer-home-content | ViewerEntryLayoutTests.homeHasFiveClickableEntriesUnavailableExerciseRowAndFullWidthRows |
| T052 | M2-11 | 动作资料（未包含态 / 可用态） | viewer-home-exercises | 未包含时禁用不可点；含动作资料时导航至 M2-16 | FcHubRow / viewer-home-content | ViewerEntryLayoutTests.homeHasFiveClickableEntriesUnavailableExerciseRowAndFullWidthRows |
| T052 | M2-12 | 搜索动作名称（仅含动作资料时显示） | viewer-records-search | 内存筛选 | FcSearchField / viewer-records-content | ViewerEntryLayoutTests.recordsFilterSearchEmptyStateAndSessionDetailBackWork |
| T052 | M2-12 | 日期范围 / 训练重点 / 清除筛选 | viewer-records-filter-date / viewer-records-filter-focus / viewer-records-filter-clear | 打开底部筛选面板 / 清空内存筛选 | FcFilterChip / FcLinkButton / viewer-records-content | ViewerEntryLayoutTests.recordsFilterSearchEmptyStateAndSessionDetailBackWork |
| T052 | M2-12 | 训练记录行 / 返回 | viewer-records-row-N / viewer-records-back | 导航至 M2-13 / 返回 M2-11 | FcListRow / viewer-records-content / FcPageHeader | ViewerEntryLayoutTests.recordsFilterSearchEmptyStateAndSessionDetailBackWork |
| T052 | M2-13 | 顶栏返回 | viewer-session-back | 返回 M2-12 | FcPageHeader | ViewerEntryLayoutTests.recordsFilterSearchEmptyStateAndSessionDetailBackWork |
| T052 | M2-14 | 身体指标行 / 返回 | viewer-body-open-<key> / viewer-body-back | 导航至指标历史 / 返回 M2-11 | BodyMetricValueRow / viewer-body-content / FcPageHeader | ViewerEntryLayoutTests.bodyDataTrendsExercisesAndAboutScreensNavigateAndRespectWidths |
| T052 | M2-14 历史 | 顶栏返回 | viewer-metric-back | 返回 M2-14 | FcPageHeader | ViewerEntryLayoutTests.bodyDataTrendsExercisesAndAboutScreensNavigateAndRespectWidths |
| T052 | M2-15 | 动作选择行 / 重量次数容量切换 / 返回 | viewer-trends-exercise / viewer-trends-metric / viewer-trends-back | 内存切换动作或指标 / 返回 M2-11 | FcLabelValueRow / FcSegmentedSwitch / viewer-trends-content / FcPageHeader | ViewerEntryLayoutTests.bodyDataTrendsExercisesAndAboutScreensNavigateAndRespectWidths |
| T052 | M2-16 | 搜索动作名称 / 非可点动作行 / 返回 | viewer-exercises-search / viewer-exercises-row-N / viewer-exercises-back | 内存搜索 / 返回 M2-11 | FcSearchField / FcListRow / viewer-exercises-content / FcPageHeader | ViewerEntryLayoutTests.bodyDataTrendsExercisesAndAboutScreensNavigateAndRespectWidths |
| T052 | M2-17 | Creative Commons 固定署名链接 / 返回 | viewer-about-license-link / viewer-about-back | 打开固定许可证网址 / 返回 M2-11 | FcLinkButton / FcPageHeader | ViewerEntryLayoutTests.aboutScreenOpensFixedCreativeCommonsUrl |
| T052 | M2-18 | 重量 / 围度与身高 / 列表密度切换 | viewer-settings-weight / viewer-settings-length / viewer-settings-density | **是**（仅写本机 `display-settings.json`） | FcLabelValueRow / viewer-settings-content | ViewerEntryLayoutTests.settingsPersistsSwitchesAndDeleteDialogCancelAndConfirmWork |
| T052 | M2-18 | 导入较新档案 | viewer-settings-import-newer | 仅进入 M2-19b 替换流程 | FcActionRow / viewer-settings-content | ViewerEntryLayoutTests.settingsPersistsSwitchesAndDeleteDialogCancelAndConfirmWork |
| T052 | M2-18 | 删除本机档案 | viewer-settings-delete | 打开 M2-20 确认弹窗，不写数据 | FcActionRow / viewer-settings-content | ViewerEntryLayoutTests.settingsPersistsSwitchesAndDeleteDialogCancelAndConfirmWork |
| T052 | M2-20 | 取消 / 删除 | viewer-delete-confirm-cancel / viewer-delete-confirm-accept | 取消不写；确认 `deleteAll` 清空快照与显示设置并回 M2-07 | FcConfirmationDialog | ViewerEntryLayoutTests.rootDeleteConfirmationReturnsToFirstLaunchChoiceScreen |
| T052 | M2-18 | 顶栏返回 | viewer-settings-back | 返回 M2-11 | FcPageHeader | ViewerEntryLayoutTests.homeHasFiveClickableEntriesUnavailableExerciseRowAndFullWidthRows |

## Phase 6b2 · DS-LIST-ROW 紧凑变体、W-01b/W-02 首次说明、M2-11 核心屏与 T053～T054

分类与依据：B/C（负责人 2026-12-04 S4-D28 补正两项裁决：`DS-LIST-ROW` 紧凑最小高 `44dp` + `W-01b`/`W-02` Coach 首次说明流程，以及 M2-11 已导出画板严格门禁）。
范围：在 `FcRows.kt` / `FcControls.kt` 新增 `LocalFcCompactRows` 与 `FcComponentMetrics.compactRow = touch`（`44dp`，仅变最小高、默认外观与 `s0G5` 不变），`FcRows.kt` `FcHubRow` 补可选 `iconModifier`、`FcFeedback.kt` `FcStatusLabel` 补可选 `visualTagPrefix`；新增 `features/onboarding/OnboardingScreens.kt`（含 AD-01 30 枚图标链补齐 `ic_ms_description`、`ic_ms_smartphone`、`ic_ms_lock` 并恢复 `ic_ms_notifications.xml` 与 provenance `drawableSha256`），并在 `S1App.kt` 调整 `InstallState.UNSELECTED` 路由与 `onboarding.completed` 延迟写入；`ViewerRoot` / `ViewerRecordsScreen` / `ViewerExercisesScreen` 接入密度切换，`ViewerHomeScreen` 同步 AD-01 `conformance:*` tag。
设计决策：紧凑变体选用 `CompositionLocal`（`LocalFcCompactRows`）对照 iOS `@Environment(\.fcCompactRows)`，避免改动 20 余处无关 `FcListRow` 调用点；r2 已导入回改后的 M2-11 画板并清零 `M2-11-viewer-home-s4.map.json` 手工例外（`0/47`）；`M2-11` map 取 `originOffsetY = -52`（同 `01-today-s3.map.json` 先例）。
实施与检查：见下表 Phase 6b2 visible entry / layout map（Compose v2 rule）；`p7SideBySide` 同步至 61（新增 `W-01b`、`W-02`），`p4ViewerHomeConformance` 独立注册且严格门禁通过（`28 PASS / 0 FAIL / 0 MISSING / 19 VECTOR_INTERNAL`，未锁入 `coreBaselineScreens`）。
结果：r2 后 `testDebugUnitTest` 及全套视觉/策略门禁均 PASS（0 failures/errors/skips）；`M2-11` 基线锁定、Penpot 回填 `DS-LIST-ROW` 紧凑条目与真机/宿主 `assembleDebug` / `lint` 仍 PENDING，见 `T053.md`、`T054.md`。

| task | screen | visible control | testTag | mutation | width owner | test |
|---|---|---|---|---|---|---|
| 6b2-A | M2-12 / M2-16 | 记录 / 动作行（standard vs compact） | viewer-records-row-N / viewer-exercises-row-N | 按 `display-settings.json` `density` 切换 `LocalFcCompactRows`（`52dp` / `44dp`） | FcListRow / viewer-records-content / viewer-exercises-content | ViewerEntryLayoutTests.viewerRecordsAndExercisesSwitchListDensityFromSettings |
| 6b2-B | M2-07 | Coach 使用（S4-D28 修正） | first-launch-coach | 仅切入 W-01b，不写 `onboarding.completed` | FcHubRow / first-launch-content | OnboardingEntryLayoutTests.freshInstallChooseCoachShowsWelcomeAndBackDoesNotWriteCompletedFlag |
| 6b2-B | W-01b | 顶栏返回 `‹` | onboarding-back | 返回 M2-07，未写 `onboarding.completed` | FcPageHeader / onboarding-root | OnboardingEntryLayoutTests.freshInstallChooseCoachShowsWelcomeAndBackDoesNotWriteCompletedFlag |
| 6b2-B | W-01b | 了解数据怎样保存和分享 | onboarding-data-link | 弹出 `W-02` 数据保存说明面板 | FcLinkButton / onboarding-content | OnboardingEntryLayoutTests.welcomeScreenWidthAndSheetInteractionAreConsistent |
| 6b2-B | W-02 | 知道了（关闭说明面板） | onboarding-sheet-close | 关闭 `W-02` 回到 `W-01b` | FcLinkButton / sheet-content | OnboardingEntryLayoutTests.welcomeScreenWidthAndSheetInteractionAreConsistent |
| 6b2-B | W-01b | 添加第一位学员 | onboarding-start | 进入 `StudentEditorMode.FirstCreate`；保存成功后写 `onboarding.completed` 并进详情；编辑页返回则回 `W-01b` 且不写标记 | FcButton / onboarding-actions | OnboardingEntryLayoutTests.welcomeAddFirstStudentBackReturnsToWelcomeAndSaveCompletesOnboarding |
| 6b2-B | W-01b | 稍后再添加 | onboarding-skip | 写入 `backup_settings.onboarding.completed='true'` 并进入空 `STUDENTS` | FcLinkButton / onboarding-actions | OnboardingEntryLayoutTests.welcomeSkipWritesCompletedFlagAndOpensEmptyStudentList |
