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
