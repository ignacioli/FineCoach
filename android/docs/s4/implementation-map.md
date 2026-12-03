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
