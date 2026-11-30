# FIX-01 implementation map

依据：FIX-01、IOS-101-D02、FIX-01-D01；批准画板 FIX-01a/b/c 及同目录 `layers.json`（390×844）。

## 组件组合

训练页复用 `DS-KEYBOARD-ACCESSORY-ROW`（AD-10，anatomy 见 components.md）：只在组编辑有焦点且 IME 可见时显示；占 shell 可用宽、最小 44dp 高（随字号增高）、`surface.page` 底，顶部 1dp `surface.divider`。右侧 `headline`「完成」为 `action.primary`，右边距 `space.4`。整行点击隐藏键盘并清焦点；IME Done 同样保留。移除 IME 可见时的 pinned finish 和 rest；收起后恢复。其他表单不显示此行。结束确认复用 `DS-CONFIRM-DIALOG`，三项竖排 anatomy 见 components.md。

## Entry and layout map

screen | visible control | testTag | mutation | width owner | test
---|---|---|---|---|---
训练中组编辑 | 重量 | set-weight-input | 编辑文本；确认后原保存路径 | DS-STEPPER 值 slot | ActiveSessionEntryLayoutTests.keyboardInsetsLeaveConfirmationReachableAndFullWidth
训练中组编辑 | 左侧重量 | set-left-input | 同上 | DS-STEPPER 值 slot | ActiveSessionEntryLayoutTests.bilateralSplitUsesHeavierAndAssistedLighterWeightAndKeepsExactSides
训练中组编辑 | 右侧重量 | set-right-input | 同上 | DS-STEPPER 值 slot | 同上
训练中组编辑 | 次数 | set-reps-input | 同上 | DS-STEPPER 值 slot | ActiveSessionEntryLayoutTests.modeInputsValidateThenConfirmDurableExactValuesAndFillWidth；DecimalTextInputTests
训练中组编辑 | 距离 | set-distance | 同上 | DS-LABEL-VALUE-ROW 值 slot | ActiveSessionEntryLayoutTests.modeInputsValidateThenConfirmDurableExactValuesAndFillWidth
训练中组编辑 | 速度 | set-speed | 同上 | DS-LABEL-VALUE-ROW 值 slot | 同上
训练中组编辑 | 阻力 | set-resistance | 同上 | DS-LABEL-VALUE-ROW 值 slot | 同上
身体数据 | 数值 | body-value | 编辑文本 | FcTextField | BodyDataEntryLayoutTests.commaInputStaysEditableAndSavesCanonicalDecimal
身体数据 | 保存 | body-save | 原 recordMeasurement | FcButton | 同上
训练中 | 完成整行 | session-keyboard-done | 无；请求收键盘、清焦点 | DS-KEYBOARD-ACCESSORY-ROW（FcKeyboardAccessoryRow），填满 session-viewport / shell 可用宽 | ActiveSessionEntryLayoutTests.keyboardInsetsLeaveConfirmationReachableAndFullWidth
训练中组编辑 | IME Done | 原输入框 tag | 无；请求收键盘、清焦点 | 系统 IME | 同上
训练中 | 结束训练 | session-finish | 只读 gate / 当前课包，确认前不写库 | FcPinnedAction / FcButton | TodayNavigationEntryLayoutTests.existingSessionFinishSaveSummaryRefreshesTodayAndHistoryWithoutLosingSets
FIX-01b | 继续训练 | session-finish-confirm-cancel | 无，回训练 | DS-CONFIRM-DIALOG | FinishSessionEntryLayoutTests.simpleConfirmationContinueScrimAndBackNeverWriteThenAcceptCompletes
FIX-01b | 遮罩 | session-finish-confirm-scrim | 无，回训练 | Dialog 全屏 scrim | 同上
FIX-01b | 系统返回 | session-finish-confirm（Dialog root） | 无，回训练 | 系统返回 | 同上
FIX-01b | 结束训练 | session-finish-confirm-accept | 原 finish；预约仍自动扣课 | DS-CONFIRM-DIALOG | 同上；LinkedFinishEntryLayoutTests.linkedCanCompleteRequiresConfirmationBeforeAutomaticDebit
FIX-01c | 扣 1 课时并结束 | session-finish-credit-accept | 原 finish 后 debitAdhoc | DS-CONFIRM-DIALOG，填满卡片内宽默认268 | FinishSessionEntryLayoutTests.explicitDebitIsDurableAndRepeatedConfirmationRemainsOneLedgerEntry
FIX-01c | 不扣课并结束 | session-finish-credit-secondary | 原 finish 后 skipDebit | DS-CONFIRM-DIALOG，填满卡片内宽默认268 | FinishSessionEntryLayoutTests.skipAndDialogCancellationWriteNoDebit
FIX-01c | 继续训练 | session-finish-credit-cancel | 无；canComplete 回训练，discard 回结束页 | DS-CONFIRM-DIALOG，填满卡片内宽默认268 | FinishSessionEntryLayoutTests.creditConfirmationContinueAndScrimNeverWrite；unresolvedCreditContinueReturnsToFinishPageBeforeExplicitSkip
FIX-01c | 遮罩 | session-finish-credit-scrim | 同上 | Dialog 全屏 scrim | FinishSessionEntryLayoutTests.creditConfirmationContinueAndScrimNeverWrite
FIX-01c | 系统返回 | session-finish-credit（Dialog root） | 同上 | 系统返回 | 同上
结束页 | 丢弃未完成组并结束 | finish-discard | 有可用课包先确认，其余原 finish(true) | FcButton 填满 finish-content | FinishSessionEntryLayoutTests.unresolvedCreditContinueReturnsToFinishPageBeforeExplicitSkip；LinkedFinishEntryLayoutTests.linkedCompletionUsesVisibleDiscardAndDeductsOnceWithoutAdhocChoice
结束错误 | 重试 | finish-retry | 查询失败只重查；完成后原 settlement 重试 | FcButton | FinishSessionEntryLayoutTests.packageQueryFailureBlocksCompletionUntilExplicitRetryAndConfirmation；debitFailurePreservesCompletedTrainingAndRetryNeverAutoDebits

## 五行执行记录

分类与依据： B；目标改变已由负责人批准；FIX-01a/b（2026-11-26）、FIX-01c（FIX-01-D01）。
影响范围： 扩展 DS-CONFIRM-DIALOG；复用 FcPinnedAction；训练页 feature-owned done row；仅 Android 输入与结束流程及指定文档。
设计决定： 复用三节已批准决策；两按钮横排行为保留；不改 baseline、存储格式或 Room schema；Penpot 已由 host 完成批准画板。
实施与验证： 完整 testDebugUnitTest 1299 tests、0 failure/error/skip；G1 40、G3 42、G4 12、p7SideBySide 28 均通过，JUnit XML 与 full HTML report 已核对；ComponentContractTests 37 通过。新状态由组件契约和入口布局测试覆盖；未做人工视觉核验，真实 IME 外观与交互需设备验证。
结果： 实现完成；自动验证 PARTIAL（G2 runner BLOCKED：agent-test.sh --task s0G2 返回 task not allowed / exit 2）；G2 四个 suite 在完整单测内共114项通过，但不替代门禁。待 dispatcher 复跑 G2、独立 review 与 host commit；未 commit，非 milestone acceptance。

## 行为追踪

行为 | 实现位置（main/java/com/ignacioli/finecoach 下） | 测试
---|---|---
训练组 / 身体数据逗号小数；保留尾分隔符、多分隔符无效且不崩 | `features/DecimalTextInput.kt`；`features/session/SetEditor.kt`；`features/body/BodyDataScreen.kt`；`BodyDataState.save` 捕获严格解析 DomainException | `DecimalTextInputTests` 两例；`ActiveSessionEntryLayoutTests.keyboardInsetsLeaveConfirmationReachableAndFullWidth`、`bilateralSplitUsesHeavierAndAssistedLighterWeightAndKeepsExactSides`、`modeInputsValidateThenConfirmDurableExactValuesAndFillWidth`；`BodyDataEntryLayoutTests.commaInputStaysEditableAndSavesCanonicalDecimal`
IME 显示隐藏结束与休息；完成整行满宽、清焦点并请求收键盘 | `features/session/ActiveSessionScreen.kt:187`；`SetEditor` 保留 IME Done | `ActiveSessionEntryLayoutTests.keyboardInsetsLeaveConfirmationReachableAndFullWidth`（insets 回调模拟，非 native IME 证据）
时长复核先于结束确认 | `FinishSessionScreen.kt:159` 的 `DurationReviewScreen` 与 `prepare` | `FinishSessionEntryLayoutTests.durationReviewBeforeCompletionRequiresExplicitSaveAndCancellationWritesNothing`
canComplete + 临时训练 + 可用课包 → FIX-01c；三个出口及遮罩 / 返回 | `FinishSessionUiState.requestFinish/confirm`；`FinishSessionScreen.kt:197`；`core/application/FinishSessionUseCases.availableAdhocPackage` | `explicitDebitIsDurableAndRepeatedConfirmationRemainsOneLedgerEntry`、`skipAndDialogCancellationWriteNoDebit`、`creditConfirmationContinueAndScrimNeverWrite`（FinishSessionEntryLayoutTests）
canComplete 其余 → FIX-01b；自动扣课与不可用提示保留 | `FinishSessionUiState.requestFinish`、`FinishSessionScreen` 的 `session-finish-confirm` 分支 | `simpleConfirmationContinueScrimAndBackNeverWriteThenAcceptCompletes`、`expiredPackageOffersVisibleManualAdjustmentWithoutAutomaticDebit`、`zeroBalanceUsesSimpleConfirmationAndPreservesExistingUnusableNotice`；`LinkedFinishEntryLayoutTests.linkedCanCompleteRequiresConfirmationBeforeAutomaticDebit`
abandonEmpty 原页原显式按钮 | `FinishSessionScreen` 的 `finish-abandon` 分支 | `emptyAbandonAndCancelNeverCreateLedgerOrCompletedHistory`
unresolvedDrafts 显式丢弃：可用课包先 FIX-01c，取消回结束页；其余直接 finish(true) | `FinishSessionUiState.requestFinish(true)`；`finish-discard` | `unresolvedCreditContinueReturnsToFinishPageBeforeExplicitSkip`、`unresolvedReturnThenExplicitDiscardCompletesWithoutPackageAndClearsRest`；`LinkedFinishEntryLayoutTests.linkedCompletionUsesVisibleDiscardAndDeductsOnceWithoutAdhocChoice`
课包查询失败拦住结束并可重试 | `FinishSessionUseCases.availableAdhocPackage`；`FinishSessionUiState.retryFinish` | `packageQueryFailureBlocksCompletionUntilExplicitRetryAndConfirmation`
结束成功、扣课失败仍走原重试 / 不扣课 | `FinishSessionUiState.finish/settle/debit/skip`；保留 `finish-credit` 失败后选择 | `debitFailurePreservesCompletedTrainingAndRetryNeverAutoDebits`；`LinkedFinishEntryLayoutTests.linkedDebitFailureHasExplicitRetryAndNoInvalidSkip`
三项竖排满卡片内宽、点击区与次序 | `designsystem/FcFeedback.kt` 的 `secondaryTitle` 变体 | `ComponentContractTests.stackedConfirmationActionsFillContentAndKeepTouchTargets`；G2 期望 ComponentContractTests 从36调到37

边界：没有修改 iOS、DecimalValue、Room schema、存储 / 共享向量、manifest、ownerException 或 screenshot baseline。确认前仅查询；确认后仍是原 finish → debitAdhoc / skipDebit 的独立步骤，不新增事务。保留训练页的 movable content，使取消确认不会重建组编辑文本。

## 自测证据（2026-11-29，Robolectric / JVM）

均由当前 worktree 的 `agent-test.sh` 在 shared host lock 下执行；未运行 host 全量 gate、设备或 xcodebuild。日志目录为 `/Users/liyongqiang/gitrepo/ignacioli/FineCoach/.handoff/logs/`。

检查 | tests / failures / errors / skips | 结果 | log 文件
---|---|---|---
相关七类定向测试（添加最后一项余额0测试前） | 102 / 0 / 0 / 0 | PASS | agent-test-android-fix01-20261129-183641.log
完整 testDebugUnitTest（最终代码和全部测试） | 1299 / 0 / 0 / 0 | PASS | agent-test-android-fix01-20261129-183737.log
s0G1 | 40 / 0 / 0 / 0 | PASS | agent-test-android-fix01-20261129-183814.log
s0G3 | 42 / 0 / 0 / 0 | PASS | agent-test-android-fix01-20261129-183951.log
s0G4 | 12 / 0 / 0 / 0 | PASS | agent-test-android-fix01-20261129-184016.log
p7SideBySide | 28 / 0 / 0 / 0 | PASS，现有 baseline 未变化 | agent-test-android-fix01-20261129-184023.log
s0G2 | 未运行门禁 | BLOCKED：runner allowlist 拒绝，exit 2 | runner 在创建 log 前拒绝；见下述命令及原文
G2 四个 suite（完整单测内） | 114 / 0 / 0 / 0 | PASS，但非独立 G2 门禁 | 完整单测 log：ComponentCatalogTests 6、ComponentCatalogStateTests 66、ComponentContractTests 37、PlatformShellTests 5

G6 的 suite 与期望计数未改变，未独立重跑 s0G6；共享向量的既有测试包含在完整单测中。G1 计数无变化；build.gradle.kts 只将 G2 的 ComponentContractTests 期望数36改为37。最终 `git diff --check` 通过。

测试环境：首次运行失败于不可写 `~/.robolectric-download-lock`（`183128.log`，四个 suite 均在 class 启动阶段失败，非四个测试方法失败）。后续运行仅通过以下环境参数将 JVM home 指向批准的 writable cache，并复用现有 Maven artifacts；没有更改 repo 配置或 wrapper：

```sh
JAVA_TOOL_OPTIONS='-Duser.home=/Users/liyongqiang/.cache/finecoach-android/fix01-jvm-home -Dmaven.repo.local=/Users/liyongqiang/.m2/repository' /Users/liyongqiang/gitrepo/ignacioli/FineCoach/.handoff/bin/agent-test.sh --task testDebugUnitTest
```

G2 原始结果：

```text
$ /Users/liyongqiang/gitrepo/ignacioli/FineCoach/.handoff/bin/agent-test.sh --task s0G2
AGENT-TEST: task not allowed
exit=2
```

中途失败均保留：`183352.log` 为输入单测调用 DecimalValue 错用 BigDecimal API 的 compile failure（已改为 canonicalString）；`183432.log` 为101项中身体数据非法输入异常和旧导航预期两项失败（分别补 DomainException 错误处理和新确认步骤）；`183604.log` 为新增 linked 测试的 SetRecordingState package 引用错误（已修复）。最终 full run 包含上述回归，全部通过；未减断言、skip 或缩小 full scope。

未验证：未在真机或模拟器核验 native IME 出现 / 收起、44dp 整行的真实外观与动画、系统返回实际表现；Robolectric 的键盘测试只证明 hide 请求、清焦点、insets 驱动显隐与满宽。未由人查看新实现；p7 是既有批准 baseline 的自动比较，不是 FIX-01 新状态的人工审阅。独立 reviewer、host acceptance 和 commit 均由 dispatcher 后续负责。

## 改动清单

- 输入：新增 `features/DecimalTextInput.kt`；修改 `features/session/SetEditor.kt`、`features/body/BodyDataScreen.kt`、`features/body/BodyDataState.kt`。
- 训练 UI / 结束：修改 `features/session/ActiveSessionScreen.kt`、`features/session/FinishSessionScreen.kt`、`core/application/FinishSessionUseCases.kt`、`S1App.kt`。
- 组件：修改 `designsystem/FcFeedback.kt`，扩展现有 FcConfirmationDialog，原两项变体保留。
- 测试：新增 `DecimalTextInputTests.kt`；修改 `ActiveSessionEntryLayoutTests.kt`、`BodyDataEntryLayoutTests.kt`、`ComponentContractTests.kt`、`FinishSessionEntryLayoutTests.kt`、`LinkedFinishEntryLayoutTests.kt`、`TodayNavigationEntryLayoutTests.kt`。
- 计数 / 文档：`android/app/build.gradle.kts` 仅更新 G2 计数；`design/design-system/components.md` 只加三项竖排与 AD-10 两处；新增本文件。

以上 production 路径均相对 `android/app/src/main/java/com/ignacioli/finecoach/`，测试路径相对 `android/app/src/test/java/com/ignacioli/finecoach/`。共19个文件（16个 tracked 修改、3个新增），全部在白名单内。

## r2 执行记录（2026-11-30）

分类与依据：C / D；复用 components.md 的 `DS-KEYBOARD-ACCESSORY-ROW` FIX-01a anatomy，目标设计不变，不新增设计决定。
影响范围：新增共享 `FcKeyboardAccessoryRow`，仅替换训练页已有消费者；catalog 注册 `done` 状态，approved roster 从 32 增至 33；AD-10 与 entry map 指向共享组件。
设计决定：移除 feature-owned 内联结构与固定 44dp 高度，改为最小 44dp、随字体增高；普通字号保留 44dp、顶部 1dp divider、surface.page、space.4 右距与 headline/action.primary。整行矩形 Button，保留原 tag、显示条件、hide/clearFocus 和 IME Done；没有新 L3 决定，未进行人工视觉检查。
实施与验证：`ComponentContractTests.keyboardAccessoryRow` 覆盖满宽、≥44dp、名称「完成」、Button 语义、左空白点击及 3× 字号增高；`S1CatalogStateTests` 新增 done 状态；训练入口测试 24 项通过；组件与状态重测 77 项通过（0 failure/error/skip），日志 `.handoff/logs/agent-test-android-fix01-20261130-011306.log`。完整单测 1301 tests、1 failure、0 error、0 skip（123 suites，唯一失败为下述 iOS 来源缺失）；G1 40、G3 42、G4 12、p7SideBySide 28 均 PASS，已核对各自 JUnit XML。G2 runner 拒绝（task not allowed / exit 2），未执行；旧 s0G2 XML 不作为本轮证据。
结果：PARTIAL；iOS 只读目录经 ls 与文件名检索均无 `Components/FCKeyboardAccessoryRow.swift`，保留规定 roster 路径，未放宽 `everyTypeFileAndIosSourceExists`；该测试已实际失败。需 dispatcher 整合对应 iOS 源文件后复验。未 commit、未跑 host gate / 设备 / xcodebuild，未修改 baseline、manifest、ownerException 或 deferred 表。

### r2 验证证据

以下日志均在 primary checkout 的 `.handoff/logs/`；使用 agent-test.sh 与 r1 相同的 writable JVM home / Maven cache 参数，不改 wrapper。

| 检查 | 实际结果 | 日志文件 |
|---|---|---|
| 相关四类 | 107 tests，3 failures，0 skip；iOS 文件缺失 1 项、新测试误读 unmerged semantics 2 项 | agent-test-android-fix01-20261130-011131.log |
| 修正后组件 / 状态 | 77 tests，0 failure/error/skip | agent-test-android-fix01-20261130-011306.log |
| 完整 testDebugUnitTest | **FAIL**：1301 tests，1 failure，0 error，0 skip；everyTypeFileAndIosSourceExists | agent-test-android-fix01-20261130-011344.log |
| s0G1 | PASS：40 tests，0 failure/error/skip | agent-test-android-fix01-20261130-011748.log |
| s0G3 | PASS：42 tests，0 failure/error/skip | agent-test-android-fix01-20261130-011755.log |
| s0G4 | PASS：12 tests，0 failure/error/skip | agent-test-android-fix01-20261130-011819.log |
| p7SideBySide | PASS：28 tests，0 failure/error/skip | agent-test-android-fix01-20261130-011825.log |
| s0G2 | BLOCKED：runner stdout `AGENT-TEST: task not allowed`，exit 2；runner 未创建日志 | 本节记录原始 stdout；dispatcher host 复跑 |

首轮 compilation failure 保留于 `agent-test-android-fix01-20261130-011042.log`：测试缺 `androidx.compose.ui.unit.height` extension import，已修正。后续失败明确定位为测试读取层次错误：几何在 unmerged node 验证，Button 名称在 merged node 验证；未减少断言。完整单测中的 `ComponentCatalogTests` 6 项仅来源存在性失败，原 authority-index union、33 项 roster 和代表状态合同均通过；`ComponentContractTests` 38、`S1CatalogStateTests` 39、`ActiveSessionEntryLayoutTests` 24 全通过。G2 期望总数由 114 增至 115（仅 ComponentContractTests 37→38）；S0 66-state matrix 不变。

与 r1 的差异：普通字号外观参数不变；固定 44dp 改为 ≥44dp、随大字增长（合同测试以 3× 字号证明）；无按钮外形。语义补为 Button，不改变 action。未修改 iOS、baseline、manifest、ownerException、deferred 表或 §3 索引。最终 git diff --check PASS，9 个 task-owned 文件；未 stage / commit。

需 dispatcher 处理：worktree 缺 roster 指定的 iOS `Components/FCKeyboardAccessoryRow.swift`，在 iOS 只读与本轮白名单内无法修复；请确认并整合该源码的正确提交后复跑完整单测及 host G2，随后独立 review。没有新增产品决定请求。

调度方整合（2026-11-30）：iOS 实现 `FCKeyboardAccessoryRow` 位于 `ios/FineCoachApp/DesignSystem/Components/FCButton.swift`（无独立文件），roster 的 iOS 源码列已改为 `Components/FCButton.swift`；上面两处 PARTIAL 由此解除，结果以 host gate 为准。
