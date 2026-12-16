# FineCoach 组件规格（Component Anatomy Spec）

> 状态：v1.0（2026-10-05 产品负责人批准；同日按其决定删除 2 个废弃组件、补登记保存状态、裁决 CG-7、减少人工走查）。类型：**已有设计的规范补齐**——目标设计（设计系统 v1.0 + M1-B 批准画稿 01–43）不变，本文只把它们写成文字化的组件结构，并映射到代码。本文不批准任何新的视觉决定。
> 作用：组件结构（anatomy）的唯一入口。[`README.md`](README.md) 仍然是 token 和组件数值的唯一权威；本文规定**每个组件由哪些部件组成、按什么顺序排列、有哪些变体和状态、哪些规则不能破坏、对应哪段代码、由什么检查保证**。

## 0. 为什么需要本文

token、截图和画稿都齐全时，界面仍会偏离设计，原因通常是：

- token 只规定数值，不规定结构。Agent 拿着正确的颜色和字号，仍然可能拼出错误的层级、顺序、状态或点击区域。
- 截图只展示一个状态。空态、禁用、错误、长文本、动态字体放大都没有画出来，Agent 只能自己猜。
- 逐页对照截图验收成本高，每页都要人工看；同一个组件的错误会在每一页重复出现。

本文把验收从「每个页面」前移到「每个组件」：组件按本文的规格做对一次，并由自动检查锁住；页面只需用已有组件拼装，再抽查组合结果。人工只在需要判断的地方介入（§1.4）。

## 1. 视觉工作流（Agent 必须执行）

### 1.1 权威顺序

1. [`README.md`](README.md) §2–§9：token、排版、间距、圆角、图标、组件数值。数值冲突时以它为准。
2. 本文：组件 anatomy、变体、状态、不变量、代码映射、复用边界。
3. 各里程碑的高保真目录（如 `design/m1-b-hifi/`，以后的 `design/m2-hifi/`）里的批准画稿和 feature 级实施映射（§6）：只定义该 feature 自己的页面组合和 feature 专有组件。
4. 生产代码 `ios/FineCoachApp/DesignSystem/`：表示当前实现所在位置。代码与 1–3 冲突时**修代码**，不能反过来修改设计来迁就错误实现。

Penpot「M1-B G5 Design」是 1 和 3 的设计源，画板图层已按本文 ID 标注（README §1.3：图层名「DS-xxx · 部件」与 shared plugin data `finecoach.component`）；文档、画稿导出和 Penpot 必须同轮保持一致（`CLAUDE.md` §Visual design authority）。

### 1.2 第一步：按设计变化分类（Agent 自行判断，不需要每次请人确认）

修改前先阅读相关画稿、README 对应章节和本文对应组件，再按**目标设计是否改变**分类。不能只看需求措辞（「修复」「优化」「新增」）或组件文件名来判断。一个任务涉及多个组件时，按组件分别分类。

| 类别 | 判断依据 | 流程 |
|---|---|---|
| A. 从 0 到 1 | 缺少适用的设计基础，需要新的视觉语言、新的页面类型或新的核心组件 | 需求与关键流程 → 低保真确认 → 高保真（先组件、后代表页面）→ 产品负责人 Review → 定稿 component spec 与代码映射 → 实现 |
| B. 设计修订 | 会改变已批准的布局、信息层级、视觉或交互，哪怕只涉及一个组件 | 核对现有规格与约束 → 高保真局部修订 → 产品负责人 Review → 同步 README / 本文 / Penpot / 导出图 → 实现 |
| C. 规范补齐 | 目标设计已批准且不变，只缺文字 anatomy、状态说明或代码映射 | 从批准画稿抽取 spec → 核对来源一致 → 实现；**不重复视觉审批** |
| D. 实现偏离修复 | 目标设计不变，代码没有遵守画稿或本文 | 对照画稿 / 本文定位偏差 → 修代码 → 组件级定向验证；**不修改设计迁就错误实现** |

新的 feature 不等于类别 A。现有设计系统能表达时，按实际变化选 B、C 或 D。M2 的大部分页面预期属于「复用现有组件 + 少量扩展 / 新增」。

Component spec 必须在**依赖它的代码**开始实现前定稿，但不需要早于高保真定稿。设计前可以先写简短约束草案，但草案不能当作已批准的视觉方案。

### 1.3 第二步：按组件判断复用、扩展还是新增

| 范围 | 定义 | 要求 |
|---|---|---|
| 复用 | 现有 anatomy、变体、状态已能覆盖需求，只换数据或使用允许的参数 | 直接使用本文列出的组件；页面里不得复制它的样式 |
| 扩展 | 需要新的 slot、变体、状态或行为 | 先更新本文对应条目（列出受影响的现有消费者），属于 B 类时同时更新画稿；再改组件；现有消费者的表现不得意外改变 |
| 新增（共享） | 现有组件无法合理表达，且至少两个 feature 有相同需求 | 先在本文新增条目（稳定 ID、anatomy、状态、不变量、来源画板），再写 `DesignSystem/Components/` 代码 |
| 新增（feature 专有） | 只有一个 feature 用到的结构 | 写在该 feature 的实施映射（§6），引用本文 `DS-BASE` 和用到的子组件；第二个 feature 需要时再提升为共享组件 |

注意：
- 页面里出现两处以上相同的「`HStack` + 字体 + 颜色」组合，就是缺共享组件的信号，应先登记到 §5 缺口，不要继续复制。
- 只把代码挪到一个新 Swift 文件，不等于新增了设计系统组件；只复用了 token，也不能证明结构不需要扩展。
- 不要因为名字相近就假设已有同名组件；以 §3 索引为准。

### 1.4 第三步：验证——组件优先，页面抽检，人工按需

验证按层级进行。较低层级的检查必须先通过，才进入更高层级。

| 层级 | 检查对象 | 方式 | 现有手段 |
|---|---|---|---|
| L0 token | 颜色、字号、间距、圆角、图标、对比度 | 自动 | `VisionHarnessTests`、`ContrastHarnessTests`、`TypographyHarnessTests`、`IconConsistencyTests` |
| L1 组件合同 | 本文每个条目的「不变量」 | 自动优先：纯逻辑测试或组件源码静态断言；组件目录与代码一致 | `TouchTargetComponentTests`、`FCStatusTests`、`FCStepperTests`、`ComponentCatalogTests` |
| L2 页面组合 | 页面只用 token 和组件；组件顺序、页面边距、单屏规则 | 自动静态扫描 + 执行记录中的组合清单 | `DesignValueScanTests`（feature 源码不得出现原始颜色 / 字体 / 间距 / 圆角） |
| L3 人工 | 只检查结构化手段无法判断的事实 | 产品负责人对照 `design/*/screens/*.png` 抽查 | 只在下方触发条件下进行 |

L1 规则：
- 新增或扩展组件时，要为它在本文写下的每条「可自动验证」不变量增加或更新测试。只用纯逻辑测试或组件源码断言，不引入 ViewInspector 或新依赖，不做 Feature 页面结构断言（`CLAUDE.md`）。
- 无法自动验证的视觉事实（例如虚线圆的观感）在组件条目里标为「人工」，在**组件**引入或修改时看一次；之后复用该组件的页面不再重复检查这一项。

L2 的检查点证据（Agent 负责，替代逐个检查点的人工走查）：每个检查点在执行记录里附「入口与布局清单」，每个新的交互一行：

```text
页面 → 可见控件（文字或图标）→ accessibilityIdentifier → 是否修改数据（是则不得只靠长按 / contextMenu）→ 宽度由哪个组件或容器撑满
```

清单里每一行都必须能在代码中找到对应位置；找不到入口、只有手势入口、或宽度不是由组件 / 容器撑满的，按缺陷处理，不交给人工去发现。这三类正是 Phase 4 走查发现的缺陷（缺少 `.frame(maxWidth: .infinity)`、入口藏在手势里、逻辑有测试但没有界面入口）。

L3 只在以下情况触发：
1. A 类或 B 类出现了新的视觉决定——产品负责人审的是 Penpot 画稿，不是代码截图；
2. feature spec 指定的核心页面（通常每个里程碑 1–3 个）**第一次实现完成**时，对照画稿看一次；之后只在它再次发生 B 类修订时复看；
3. 里程碑实现验收门（M1-B 对应 G6）之前**一次集中走查**：Agent 在模拟器准备好数据，并给出只包含「新交互 + 核心页」的走查清单，人工一次走完，不按检查点分批；
4. Agent 写明了具体疑点、且结构化证据无法给出结论的单个事实（例如某段文字在最大字号下是否可读）。

除此之外，检查点不需要人工走查。不能用这条规则声称界面「已视觉验证」：没有人工看过时，报告必须写明。

截图循环（截图 → 判断 → 修改 → 再截图）不能作为验收手段（`CLAUDE.md`）。需要人工查看时，准备好模拟器数据，再交给人工操作。

### 1.5 最小执行记录

每次视觉任务都在 plan / tasks、feature 实施映射或本轮执行说明中写下这五行。不另建一套文件，也不复制权威规格。

```text
分类与依据：A/B/C/D；目标设计是否改变；适用的批准来源（文件路径 / 画板编号 / Penpot 快照）。
影响范围：组件 ID；复用 / 扩展 / 新增；受影响的现有消费者与状态；需要同步的文件。
设计决定：沿用了哪些已批准决定；新的决定及其 Review 状态；真实缺口或冲突。
实施与验证：组件不变量及其测试；代表状态；页面组合抽检范围；入口与布局清单（§1.4）；是否触发 L3 及原因。
结果：实际 PASS / FAIL / BLOCKED、证据位置、剩余项。不能用计划代替执行结果。
```

Agent 负责分类、影响分析和整理证据；人类主要负责审阅新的设计决定，以及必要的最终体验抽查。只有在以下三种情况才向产品负责人提一个具体问题：权威来源冲突；无法判断目标设计是否改变，且这会影响方案；出现了未经授权的实质性新设计决定。提问时，不依赖答案的工作继续进行。

## 2. 共享基线 `DS-BASE`

适用于所有组件和 feature 页面：

- 颜色、字体、间距、圆角只能使用 `FCSemanticColors` / `FCPrimitives` / `.fcFont(_:)`。feature 源码中出现原始值会让 `DesignValueScanTests` 失败。组件内部的 SF Symbol 字形尺寸可以使用 `.font(.system(size:weight:))`，前提是该尺寸来自 README §7.2（`FCSymbol`、`FCStatusBadge`、`FCSetStateCircle`）。
- 可见文案用 `Text(String(localized: "key"))`（或 verbatim 字符串），不要写 `Text("key")` 字面量：字面量是 `LocalizedStringKey`，与随包 Noto Sans SC 一起排版时会在「、」后多出约半个字宽的空隙（模拟器实测 16pt，画稿 9.5pt；M2-02 排除说明的症状，2026-10-10）；仅用于无障碍标签的 `Text("key")` 不受影响。
- 页面底色为 `surface.page` 白色；`surface.canvas` 只用于小面积填充（README §2.2、C4）。页面左右边距为 `space.4`。不使用阴影（§6）。每屏最多一个深色 hero（§2.4）。
- 状态必须同时用文字和图标表达，不能只靠颜色（§2.4、constitution V）。
- 所有可交互元素的点击区不小于 44×44；视觉尺寸较小时，向外补足点击区，不放大视觉本身（参见 `FCConfirmationDialog`、`FCFilterChip` 的做法）。
- 文字必须随动态字体缩放（`.fcFont` 已实现）。固定宽度的容器必须说明内容变长时的处理方式（换行、截断或加宽），见各条目。
- 修改数据的操作必须有可见的入口，不能只能通过 `.contextMenu` 或长按触发（`CLAUDE.md`）。
- 装饰性部件（图标、头像、徽标）对无障碍隐藏，由旁边的文字或所在行承担可访问名称。

### 2.1 页面纵向组合间距 `DS-PAGE-FLOW`（2026-11-12，S1-D53）

组件 anatomy 只规定组件内部；页面上组件**之间**的距离由本条规定。设计稿和两端实现都按它摆放，不手工估距离。依据：iOS 现有页面的写法（`ios/FineCoachApp/Features` 中块间 `space.4` 47 处、标签→内容 `space.2` 42 处、水平 `space.4` 70 处、底部 `space.6` 34 处），以及 D2b 动作库首屏实测（S1-D51、S1-D52）。

| 关系 | 间距 | 说明 |
|---|---|---|
| 页面水平边距 | `space.4` | 列表、输入框、区段都在左右 16 内。横向滚动的 chip 行例外：贯穿屏幕，首尾内容内边距 `space.4`（S1-D50） |
| 页头 → 第一个内容块 | `space.4` | 二级页：Android 页头紧贴状态栏下方（S1-D50）；iOS 页头位置见 §4.7 `DS-PAGE-HEADER`。一级页（隐藏系统导航栏）：状态栏 → 标题行上方另留 `space.4`，见 §4.6 `DS-PAGE-PRIMARY`（S1-D72） |
| 内容块 ↔ 内容块 | `space.4` | 搜索行、筛选 chip 行、区段（分组）、卡片之间；区段与区段之间也是 `space.4` |
| 区段标签 → 该区段内容 | `space.2` | `DS-SECTION` 标签与其下方的列表或卡片 |
| 同一行内并排控件 | `space.2` | 如搜索框与筛选按钮、chip 与 chip |
| 内容末尾 → 可滚动页面底边 | `space.6` | 底部留白 |

- **范围**：列表行内部的上下内边距和分割线属于 `DS-LIST-ROW` 等组件 anatomy，不在本条。
- **例外**：某页需要别的值时，写进该页的组合说明或对应组件 anatomy 并登记决策，不在设计稿或实现里单独改。已知例外：动作库筛选面板里标签→选项用 `space.3`（iOS `ExerciseLibraryView` 筛选 sheet）。
- **设计稿冲突**：画板与本条不一致时，按 S1-D49 先改画板，再比对实现；实现不去贴合画板上手工摆的距离。
- **检查**：Android 由各屏 conformance gate 的几何比对覆盖（±2dp）；iOS 不另加检查。

## 3. 组件索引

「消费者」由 `grep` 统计（2026-10-05，`ios/FineCoachApp/Features` 与 `App`），只用于评估影响范围，不代表这些页面已经通过视觉验收。`ComponentCatalogTests` 校验：本表「代码」列与 `DesignSystem/` 中的公开类型逐一对应。

| ID | 代码 | 来源 | 消费者（feature） | 状态 |
|---|---|---|---|---|
| `DS-KEYBOARD-ACCESSORY-ROW` | `FCKeyboardAccessoryRow` | FIX-01a（2026-11-26 批准） | ActiveSession | iOS 1.0.1 实现；宿主验证待跑 |
| `DS-AMBIENT-SCENE` | `FCAmbientEmptyScene` | README §9 / §14.2 / C30 | Today、Calendar | 已实现，负责人 2026-10-30 模拟器与真机走查通过 |
| `DS-BASE` | `FCPrimitives`、`FCSemanticColors`、`FCFont`、`FCTextStyle`、`FCFontWeightVariant` | README §2–§5 | 全部 | L0 全自动 |
| `DS-BUTTON` | `FCButton`、`FCSecondaryButton`、`FCLinkButton` | §8 主按钮 / 次按钮 / 链接式按钮 | 主按钮 27 个文件；次按钮 1 个（2026-10-22 起增加分享预览「完成」、训练总结「跳过分享」）；链接按钮 13 个 | 稳定 |
| `DS-TITLE-ACTION` | `FCTitleIconButton`、`FCTitleAddButton` | §8.1 标题行图标按钮、标题行「＋」、设置入口；40/41 | Today、StudentList、ExerciseLibrary | 稳定 |
| `DS-SEGMENTED` | `FCSegmentedSwitch` | §8 顶部分段切换；37；§10 C11、C26（页内最多 4 段） | RootNavigation、Trends、BodyMeasurementEntry、ManualCreditAdjustment | 稳定 |
| `DS-CHIP` | `FCFilterChip`、`FCBodyPartChip`、`FCBodyPartPicker`、`FCFlowLayout` | §8 筛选胶囊；§8.1 部位多选胶囊 | 筛选胶囊 7 个文件；部位选择 3 个 | 稳定 |
| `DS-TOGGLE` | `FCToggleStyle` | §8 开关；O7 | 4 个文件 | 稳定 |
| `DS-STEPPER` | `FCStepper`、`FCStepperField` | §8.1 数字步进器；36/37；P0-a/P0-b 可输入变体 | CoursePackageEditor、ManualCreditAdjustment、ActiveSession | 稳定（可输入变体已回填 README §8.1；Penpot P0-a/P0-b 2026-10-14 已批准） |
| `DS-TEXT-FIELD` | `FCTextField`、`FCSearchField` | §8 输入框、搜索框 | 输入框 14 个文件；搜索框 2 个 | 稳定 |
| `DS-LIST-ROW` | `FCListRow`、`FCListGroupRow`、`FCListRowDivider`、`FCExerciseLibraryRowLabel` | §8 列表行；§6 分割线；M2 扩展（§4.7） | 分割线 26 个文件；`FCListRow` 0 个（M2 新页面使用） | 扩展已实现（M2 T004）；其余见 CG-1 |
| `DS-SECTION` | `FCSectionLabel`、`FCGroupEntryRow` | §8 区段标签；§8.1 列表分组入口行 | 区段标签 14 个文件；分组入口 2 个 | 稳定 |
| `DS-LABEL-VALUE-ROW` | `FCLabelValueRow`、`FCLabelValueText` | §8.1 标签-值两栏行；23/26/27/36/37 | 6 个文件 | 见 CG-5 |
| `DS-PAGE-HEADER` | `FCPageHeader` | §4.7；§4.6 `DS-PAGE-SECONDARY` 的页头部分；26 | StudentDetail（M2 新页面全部使用） | 已实现（M2 T001），人工项待首次走查 |
| `DS-HUB-ROW` | `FCHubRow` | §4.7；19/42/43 | ResourceHub、Settings（M2 新页面使用） | 已实现（M2 T002），人工项待首次走查 |
| `DS-INLINE-RESULT` | `FCInlineResult` | §4.7；38/39 | BackupRestoreFlow | 已实现（M2 T003）；信息变体已用于 M2 交付取消（`Features/ArchiveExport/ArchiveDeliveryView.swift:55–59`） |
| `DS-ACTION-ROW` | `FCActionRow` | §8.1 操作行；18/24；destructive 图标（§4.7） | 10 个文件 | 稳定；destructive 图标已实现（M2 T005） |
| `DS-UNDO-ROW` | `FCUndoRow` | §8.1 删除后撤销行；B-b（2026-10-16 已批准）；E-d（2026-10-27 扩到暂不提醒） | ActiveSession（删组）、BodyMeasurementEntry（删单条测量）、Insights（暂不提醒，README §10 C27） | 稳定 |
| `DS-SET-ROW` | `FCSetRow`、`FCSetStateCircle`、`FCNewRecordBadge` | §6 组圆圈；11/30 | ActiveSession；圆圈另用于 ShareReport、History | 见 CG-4 |
| `DS-HERO-CARD` | `FCHeroCard` | §8 深色 hero 卡；01/18；多行变体 Penpot `W08-a`（2026-10-22） | Today（单行 / 多行）、StudentDetail（单行） | 多行变体已实现（W-08，`03800bb`；`FCHeroCard.swift` 的 `rows` initializer / `multiRowCard`，`ComponentCatalogTests` 多行合同） |
| `DS-HINT-BAR` | `FCHintBar`、`FCActiveSessionBar` | §8 提示条；§8.1 训练中提示条；21 | StudentDetail、StudentList | 稳定 |
| `DS-BOTTOM-SHEET` | `FCBottomSheet`、`View.fcBottomSheet` | §8.1 底部面板；18/31/33/34 | 8 个文件 | 稳定 |
| `DS-CONFIRM-DIALOG` | `FCConfirmationDialog`、`View.fcConfirmationDialog` | §8 确认弹窗；14 | CoursePackageList、CourseActionSheet、TemplateEditor | 内容变长规则已实现（M2 T006）；CG-6 |
| `DS-STATUS` | `FCStatus`、`FCStatusLabel`、`FCStatusBadge` | §7.2 状态图标；09；38/39 | 6 个文件 | L1 部分自动 |
| `DS-SAVE-STATUS` | `FCSaveStatusView` | §8 保存状态（无画稿）；§10 C12 | ActiveSession/SaveStatusView | 规格已补；代码已对齐（M2 T007，CG-3） |
| `DS-AVATAR` | `FCAvatar` | §8 头像 | StudentList、StudentDetail | 稳定 |
| `DS-CALENDAR-DAY` | `FCCalendarDayCell` | §8.1 月历有课圆点；25 | Calendar | 稳定 |
| `DS-SYMBOL` | `FCSymbol` | §7.2 系统图标 | 11 个文件 | 稳定 |
| `DS-EQUIPMENT-ICON` | `FCEquipmentIcon`、`FCEquipmentIconView` | §7.1；17 | 5 个文件 | L0 全自动 |
| `DS-BODY-DIAGRAM` | `FCBodyDiagram` | §9.1；29 | ShareReportCard | 稳定 |

**Penpot ID 兼容登记（不新增索引行，不改 plugin data）**：

- `DS-REST-TIMER`：feature 专有，定义在 `design/experience-p0/implementation-map.md`「`DS-REST-TIMER` 组间休息条」；对应 `ios/FineCoachApp/Features/ActiveSession/ActiveSessionView.swift` 内的 `RestTimerBar`，计时状态见同目录 `RestTimerState.swift`（包含 `RestTimerStore`）。
- `DS-LAST-REF`：feature 专有，定义在同一实施映射「`DS-LAST-REF` 上次参考」；不是独立组件，对应 `ActiveSessionView.swift` 的动作行参考文字，数据由 `ActiveSessionViewModel` / `LastExercisePerformance` 提供。
- `DS-STEPPER-FIELD`：README §1.5 记录的 Penpot 图层 ID，实际规格是本文 §4.1 `DS-STEPPER` 的 `FCStepperField` 可输入变体及 README §8.1「数字步进器」；代码在 `ios/FineCoachApp/DesignSystem/Components/FCStepperField.swift`，公开类型已登记在上表 `DS-STEPPER` 代码列。

这些 ID 已用于 Penpot shared plugin data（README §1.5）；此处只解释实际定义与代码位置，不做重命名。

页面组合模式（没有共享代码，由 feature 拼装）：`DS-PAGE-PRIMARY`、`DS-PAGE-SECONDARY`（页头部分已有共享组件 `DS-PAGE-HEADER`）、`DS-EMPTY-STATE`、`DS-LAUNCH`（App 级，只有一处使用），见 §4.6。`DS-HUB-ROW`、`DS-INLINE-RESULT` 已提升为共享组件。

## 4. 组件 anatomy

每个条目的格式：**部件**（从上到下、从前到后的视觉与阅读顺序）→ **变体 / 状态** → **不变量**（标注检查方式：`自动` 已有测试；`可自动` 可以加测试但目前没有；`人工` 只在组件变化时看一次）→ **复用边界**。数值只写 anatomy 必需的部分，其余引用 README。

### 4.1 操作类

#### `DS-BUTTON` 按钮

- **部件**：单行文字标签；无图标 slot。
- **变体**：
  - `FCButton` 主按钮：`action.primary` 底、`headline` `action.on` 字、`radius.md`、最小高 52、宽度填满父容器（358 来自 390 屏宽减 2×16 边距，不是固定值）。状态：默认 / 按下（换成 `action.pressed`，不用透明度）/ 禁用（`surface.divider` 底 + `text.secondary` 字）。
  - `FCSecondaryButton` 次按钮：白底、1.5pt `action.primary` 描边、`headline` `action.primary` 字；禁用时描边和文字都改为 `text.secondary`。
  - `FCLinkButton` 链接式按钮：无底色，`callout` 600 `action.primary`；禁用时改为 `text.secondary`；最小点击区 44×44。
- **不变量**：点击区 ≥ 44（自动：`TouchTargetComponentTests`）；按下态使用 token 而不是透明度（可自动）；可访问名称等于标题（可自动）。
- **页面规则**：页面底部主按钮距屏幕底 32（`space.8`，README §4），每屏最多一个底部主按钮。破坏性操作不能用主按钮样式，应使用 `DS-ACTION-ROW` 的 destructive 变体并配合 `DS-CONFIRM-DIALOG`。
- **复用边界**：弹窗内的按钮不是 `DS-BUTTON`，属于 `DS-CONFIRM-DIALOG` 的内部部件（36 高、`radius.dialogAction`）。

#### `DS-TITLE-ACTION` 标题行操作

- **部件**：放在一级页大标题同一行的右侧，按从左到右排列：`FCTitleAddButton`（仅今日页）→ `FCTitleIconButton`（日历 / 资料库 / 筛选）→ 设置齿轮（`FCTitleIconButton`）。
- **变体**：图标按钮：22×20 线性 SF Symbol，`text.secondary`，`fontWeight(.light)`，无底色、无阴影；「＋」：22×22 `action.primary` semibold。
- **不变量**：点击区 ≥ 44×44（自动）；没有可见文字，所以必须提供 `accessibilityLabel`（构造器强制要求）；「＋」只表示「新建预约」（§8.1 D15a，人工）；图标中心间距 44（人工，40 画板）。
- **复用边界**：只用于一级页标题行。二级页的页头操作使用 `DS-PAGE-SECONDARY`。

#### `DS-SEGMENTED` 顶部分段切换

- **部件**：横向排列的选项框，框与框间距 `space.2`。每个选项框最小 50×32，选中与未选中同尺寸；文字在自己的框内水平、垂直居中（按 token 行盒，README §15.5）。选中项：框即胶囊，`action.primary` 底、`headline` 白字；未选中项：纯文字 `body` `text.secondary`，无底色。
- **位置**：作为一级页顶部切换时，第一个选项框左缘对齐页边距 `space.4`，胶囊不得越出页边距（2026-11-12 S1-D70：画板曾把胶囊放在 x=8、文字偏下 3pt，已按本条改正；iOS `FCSegmentedSwitch` 本就如此）。
- **状态**：选中项带 `.isSelected` 无障碍属性。
- **不变量**：点击区 ≥ 44（自动）；同时只有一个选中项（类型保证：`selection` 是单个 ID）。
- **用途**：一级页顶部「今日 / 学员」；页内 2–4 段（C26）的互斥短选项（37「扣减 / 返还」、趋势指标、身体数据录入单位），通常放在 `DS-LABEL-VALUE-ROW` 的值 slot（README §10 C11）。
- **复用边界**：选项超过 3 个或文字较长时改用 `DS-CHIP`；不使用系统分段 `Picker`。

#### `DS-CHIP` 胶囊

- **部件**：单行 `chipLabel` 文字，放在胶囊底上。
- **变体**：
  - `FCFilterChip`：高 30、水平内边距 `space.3`，宽度随文字变化。
  - `FCBodyPartChip`：高 28、最小宽 48、水平内边距 `space.4`；`FCBodyPartPicker` 按 `BodyPart.allCases` 的 spec 顺序排出 8 个，通过 `FCFlowLayout` 自动换行。
- **状态**：未选中 `surface.selected` 底 + `text.primary` 字；选中 `action.primary` 底 + `action.on` 字，并带 `.isSelected` 属性。
- **不变量**：视觉高度保持 28/30，点击区补足到 ≥ 44（自动）；`FCBodyPartPicker` 胶囊之间的视觉行距为 8，通过负的布局行距抵消 44pt 点击区（`space.2 - (44 - 28)`，可自动）；部位顺序与 spec 一致（可自动）。
- **Android（S1-D50）**：非 body `FcFilterChip` 的 layout 与 visual 均为文字宽 + 2×`space.3`、高30；删除44dp最小布局约束，Compose minimum touch-target 向外扩展，点击目标≥44且不占布局空间。横向部位筛选 row 贯穿屏幕，首尾 content padding 为 `space.4`；body variant 保留既有布局。
- **可访问性标识扩展**：`FCBodyPartPicker` 可选接收 `BodyPart -> String` identifier factory，默认 `nil`；非 `nil` 时将结果赋给对应的真实 `FCBodyPartChip` Button，`nil` 时不设置 identifier。该扩展只增加自动化定位能力，不改变视觉、布局或默认消费者行为。
- **复用边界**：多选与单选共用同一套外观；是单选还是多选由调用方的绑定决定。不要新造第三种胶囊尺寸；确实需要时按「扩展」流程处理。

#### `DS-TOGGLE` 开关

- **部件**：44×26 胶囊轨道 + 18×18 白色圆形滑块，**左关右开**。
- **状态**：开启：轨道 `action.primary`；关闭：`surface.divider` 底 + 1.5pt `border.control` 内描边（O7）。
- **不变量**：必须是系统 `Toggle` 加 `.toggleStyle(.fc)`，这样能保留系统开关的无障碍语义，样式本身不添加任何 `.accessibility*` 修饰（可自动）；点击区 ≥ 44（自动）；关闭态描边与页面的对比度 3.48:1（自动：Contrast）。
- **复用边界**：行内开关放在 `DS-LABEL-VALUE-ROW` 的值 slot，或放在 feature 行的尾部。

#### `DS-STEPPER` 数字步进器

- **部件**：一个 `surface.canvas` 胶囊（默认字号下 112×36）：`−` → 数值 → `+`。符号使用 `FCSymbol(.minus/.plus)`；数值使用 `numeralLarge` `text.primary`、等宽数字，最小宽 40。
- **状态**：到达下限或上限时，对应符号改为 `text.disabled` 并禁用。
- **不变量**：每次只能 ±1，结果限制在范围内（自动：`FCStepperTests`）；VoiceOver 把整体读作一个可调节元素（label + value，上下滑动调节）（可自动）；每个符号的点击区 ≥ 44（自动）；字号放大时胶囊随之加宽，不截断数值（人工）。
- **复用边界**：取代系统 `Stepper`。所有整数步进都必须用它。重量和次数的可输入步进用下面的变体，不要在页面里再拼一套「− 输入框 +」。
- **变体 `FCStepperField`**（P0-a、P0-b，2026-10-14 审核通过）：放在 `DS-LABEL-VALUE-ROW` 的值 slot，只有训练页使用。胶囊高 48、`radius.capsule`、`surface.canvas` 底，宽度填满值列。部件是 `−`、居中的可输入数值（`numeralLarge`）、`+`；符号用 `FCSymbol(.minus/.plus)`，每个点击区 ≥ 44。到达下限时「−」改为 `text.disabled` 并禁用。键盘输入中，胶囊加 1.5pt 内描边 `action.primary`，「− / +」仍可点。步长、下限和文本解析由调用方按 P0-D4 / P0-D6 传入（`SetValueStepping`），组件本身不决定 ±2.5 或 ±1。现有 `FCStepper` 和它的两个消费者不变。

### 4.2 输入类

#### `DS-TEXT-FIELD` 输入框与搜索框

- **部件**：`surface.canvas` 底、`radius.sm`、水平内边距 `space.4`；占位文字 `callout` 400 `text.secondary`；输入文字（输入框为 `body`，搜索框为 `callout`）`text.primary`。
- **变体**：`FCTextField`：最小高 48，`isSecure` 时显示遮蔽输入（口令）；`FCSearchField`：固定高 40，**不带放大镜图标**（以 10 画板为准）。
- **不变量**：不在白底上使用无边界的输入框（O3，人工）；可访问名称等于占位标题（可自动）。
- **复用边界**：输入框外面没有单独的标签行。需要「标签 + 值」两栏时，使用 `DS-LABEL-VALUE-ROW`，并在值 slot 放一个无底色的 `TextField`（例如 02 / 27 画板），而不是嵌入 `FCTextField`。

Android P7 总结页 D 类修复例外：按 `progress-milestones/screens/D-b-session-gains.png`，备注使用框外可见标签 → 多行输入区，标签与框间距 `space.2`。`FcTextField` 可关闭单行和占位文字，输入区顶部对齐，调用方以 `space.8 × 2 + space.6` 指定最小高（88）；保留原有底色、圆角、水平内边距及可访问名称。既有消费者默认单行和占位行为不变；不修改批准的设计。

P7 15/36/37 D 类修复：37 原因复用上述多行最小高；15 cardio 与 36 名称复用标签-值行，值 slot 的 `FcTextField(inline = true)` 去除填充底色和内边距，保留可编辑、最小触控高与可访问名称。默认 `inline = false`，不改变 P4 或其他消费者。15 值列依次为可编辑值、单位（距离 km、速度 km/h）、必填/选填；行宽由 `FcLabelValueRow` 持有，输入填满值列剩余宽度，时长可访问名沿用 iOS 灵活格式文案。15 属训练页内联 editor，继续使用既有确认/保存操作，不新增独立页面。

### 4.3 列表类

#### `DS-LIST-ROW` 列表行与分割线

- **部件**：主文字（`headline` 或 `body`，`text.primary`；行在页面自己的 16 边距内，不再额外缩进，标题起点 = 分割线起点 x=16）→ 可选元信息（`caption` `text.secondary`，在主文字下方，间距 `space.1`）→ 弹性空白 → 可选 `›`（`FCSymbol(.forward)`）。最小高 52（实测 M2-02a/02b/03：分割线间距 53 = 行 52 + 分割线 1；无对应间距 token，值见 `FCListRowGeometry.minHeight`）。
- **分割线**：`FCListRowDivider` 是 1pt `surface.divider`，由调用方放在行与行之间，不画在行内部。
- **不变量**：带 `action` 时整行可点；不可点时合并为一个无障碍元素（可自动）。
- **复用边界**：见 CG-1。目前 feature 中的列表行都是各自拼装。新的普通列表行优先使用 `FCListRow`；需要头像、图标、状态等额外 slot 时，按「扩展」流程增加 slot，不要在页面里再复制一套。

- **本节收获动作行 slot（2026-10-23，README §10 C16，B 类扩展）**：`FCListRow(…, showsNewRecordBadge:)`，默认关闭。开启时主文字后接 `FCNewRecordBadge`（`DS-SET-ROW` 的胶囊部件，间距 `space.2`），横向放不下时（大字体）用 `ViewThatFits` 换到主文字下方；整行读作「标题，元信息，新纪录」。只用于总结页、教练历史详情、分享卡片的「上次 → 本次」动作行（Penpot D-b、D-c2）；其他消费者默认关闭，不受影响。
- **C′ 2b 复用位置与已有动作行变体**：动作库页面与训练中添加动作面板的「最近练过」行，和完整列表共用 `FCExerciseLibraryRowLabel`（`DesignSystem/Components/FCListRow.swift`），图标 → 名字 / 副文字 → 弹性空白 → 可选收藏星 → `›`；沿用动作库既有 `space.4` 横向间距、`space.1` 文字间距、`space.3` 上下内边距，不改变普通 `FCListRow` 的 leading slot。label 以 `.frame(maxWidth: .infinity)` 撑满，按钮由页面提供并复用原有 action。无图标时沿用既有动作行留空规则；模板编辑器不变。此为批准画板 C2b 的已有动作行复用，代码抽取而非新视觉决定；满宽和 slot 合同由组件源码测试验证。

#### `DS-SECTION` 区段标签与分组入口

- **部件**：`FCSectionLabel`：`sectionLabel` `text.secondary`，单独一行，位于区块的第一个元素之前。`FCGroupEntryRow`：「标题 · N」（`sectionLabel` `text.secondary`）→ 弹性空白 → `›`，整行可点，最小高 44。
- **不变量**：区块之间的间距大于行内间距（README §4，人工）。

- **C′ 2b 复用位置**：动作库页面、添加动作面板的「最近练过」标签，与部位区段同级。无搜索和部位/器械筛选且有历史时，显示最多 5 个当前可选的不同动作；按最后一次已完成训练时间倒序，库页面取全部学员，添加面板仅当前学员；Session-only 不计。末行分割线后以 `space.4`（16pt）接完整列表，不移除完整列表中的重复动作。分组和行使用独立 accessibility identifier。来源：批准的 `C2b-recent-group@1x.png`、设计交接「第二轮」「验收通过」。

#### `DS-LABEL-VALUE-ROW` 标签-值两栏行

- **P7 D 类修复（2026-11-13）**：Android 显式 `trailingControl` 变体用于 33/36/37 的 Stepper、Toggle、Segmented：标签使用 `text.primary`，保留自然宽度，控件右对齐，行最小高沿用 52；普通值列仍为 96 宽标签、左对齐，不改变 P4。

- **部件**：标签列（`callout` 400 `text.secondary`，宽 96，因此值从 x=112 开始）→ 值 slot（左对齐，任意视图）→ 可选 `›`。最小高 52；行与行之间由调用方插入 `FCListRowDivider`。
- **变体**：纯文字值（`FCLabelValueText`，`body` `text.primary`，整行合并为一个无障碍元素）；视图值（开关、日期、文字 + 尾部元素，子元素各自保持可访问）；带 `action` 时整行可点并显示 `›`；放在 `Menu` 的 label 里时可以只显示 `›`。
- **不变量**：标签列宽固定，值列对齐（人工，23/27）；带 action 的行显示 `›`（可自动）。
- **复用边界**：见 CG-5。CoursePackageEditor、ManualCreditAdjustment 还有各自私有的 `editorRow`。

#### `DS-ACTION-ROW` 操作行

- **P7 D 类修复（2026-11-13）**：无副标题且有说明时，标题保留自然宽度、不截断，说明占剩余宽度、右对齐、最多两行；移除 Android 说明固定最大 96 宽的限制。

- **部件**：标题（无副标题时为 `body`，有副标题时为 `headline`）→ 可选副标题（`caption` `text.secondary`）→ 弹性空白 → 可选说明（`caption` `text.secondary`）→ `›`（仅普通操作行）。最小高 52；有副标题时上下内边距 `space.3`。
- **变体**：`normal`；`destructive`（`status.destructive` 字、**没有** `›`）；禁用（文字和 `›` 都改为 `text.disabled`）。destructive 行暂不可用时用禁用变体，并在说明 slot 写原因，整行不可点（B-c「删除指标」，2026-10-16 已批准）。
- **不变量**：destructive 行自身不执行破坏性操作，调用方必须在 `action` 中弹出 `DS-CONFIRM-DIALOG`（§8.1，可自动：可以扫描调用方源码）；整行可点。
- **复用边界**：放在底部面板和编辑页的操作区。普通内容浏览列表使用 `DS-LIST-ROW`。

#### `DS-SET-ROW` 训练组行

- **阶段 D 新纪录状态**：已批准的 D-a anatomy、标记外观、阅读顺序、换行与触感规则见 `design/progress-milestones/implementation-map.md` §2 D-a。`FCNewRecordBadge` 是本组件的胶囊部件（文字本地化，自身无障碍隐藏，由组行朗读），仅 completed 且持有纪录时显示；ShareReport 卡片复用该标记。2026-10-23 起（README §10 C16）每个动作最多一组持有标记，总结与分享卡片的胶囊放在「上次 → 本次」动作行的动作名后。确认触感不再挂在组行上：主确认路径插入的是已完成的新行，行状态没有变化，组行触感永远不响（真机走查 D1/D2）；现由 `ActiveSessionView` 上唯一的 `.sensoryFeedback(trigger: confirmationFeedback)` 发出，组行只负责徽标。
- **新纪录数值浮起（2026-10-23，README §10 C17、§14.4；Penpot D-a3，B 类）**：确认事件的 `isRecordImprovement` 为真时，组行数值上方叠一个装饰副本（同字体、同颜色），上浮 `space.6`、透明度 1 → 0，`motion.duration.emphasis` + `motion.curve.standard`，只播一次；原数值、胶囊、行高不变，副本不改变布局、不被列表裁掉。不变量：只由确认事件触发，编辑、删除、撤销、恢复和重新载入不播（可自动）；「减弱动态效果」时不浮起（可自动）；副本对无障碍隐藏，行仍读作「…，新纪录，…」（可自动）；所有确认一组用同一个 `haptic.confirm`（可自动）；浮起幅度和快慢是否克制、够区分（人工，真机动效试验页 A/B/C 选定）。

- **部件**：组状态圆圈（22×22，点击区 44）→ 一行内：标题「第 N 组」（`body`；已完成为 `text.primary`，其余为 `text.secondary`）→ 弹性空白 → 数值（`body` `text.primary`，单行，最小缩放 0.8）→ 状态文字（`callout` 400 `text.secondary`），刚确认的一组在 4 秒内换成「撤销」（`FCLinkButton`，P0-D11）→ 可选编辑按钮（铅笔，44）。2026-10-15 起由上下两行改为一行，与已批准的 D8 / P0-a2 稿一致（implementation-map Δ5）。
- **`FCSetStateCircle` 状态**：待完成：1.5pt `border.control` 描边；草稿：1pt `text.secondary` 虚线（3/2）；已完成：`action.primary` 实心 + 白色 ✓。
- **不变量**：长按编辑只作用于标题/数值区域，不能覆盖确认按钮和编辑按钮的点击（代码注释记录了真机上发生过的回归，人工）；每个可修改数据的操作都有可见按钮（✓ 确认、铅笔编辑），长按只是快捷方式（`CLAUDE.md`）；整行是一个无障碍元素，读作「标题，数值，状态」，并提供「确认」「编辑」两个动作，撤销窗口内另有「撤销」动作（可自动）。
- **复用边界**：比较选择模式（32）里的勾选圈复用 `FCSetStateCircle` 的外观（README §8.1）。

### 4.4 容器与浮层

#### `DS-HERO-CARD` 深色 hero 卡

- **部件**：徽标（高 24 胶囊、最小宽 56、左右内边距 `space.2`，宽度随文字增长；`surface.canvas` 底、`sectionLabel` `action.primary` 字）→ 标题行：左侧标题（`headline` `action.on`）+ 下方副文字（`callout` `text.onActionSecondary`）；右侧可选操作文字（`callout` 600 `action.on`，与标题首行基线对齐）。整卡 `action.primary` 底、`radius.lg`、内边距 `space.4`、最小高 100。
- **变体「多行」（2026-10-22 产品负责人批准，方案 A，W-08）**：同一张卡承载多名同时训练的学员。徽标文字「进行中 · N」→ 每名学员一行，行内部件、字号和颜色同单行变体的标题行（标题 = 学员名 · 部位，副文字 = 已训练 N 分钟，右侧操作「继续 ›」），行最小高 44，行间距 `space.3`，行与行之间 1pt `surface.dividerOnAction` 分割线（只在行之间，首行之上、末行之下不画）。行按开始时间升序（最早开始的在最上面），不设上限，卡片高度随行数增长。只有 1 名学员时就是原来的单行变体（徽标「进行中」、操作「继续训练」），外观与 01 完全一致。
- **不变量**：每屏最多一个（这是页面组合规则，组件本身无法保证；属于 L2 组合检查）；单行变体有 action 时整卡就是一个点击目标，操作文字是它的可见标签（人工）；多行变体每一行是独立的点击目标（整行，最小高 44），各自进入对应学员，整卡不再是一个按钮（可自动：源码扫描每行一个 Button + accessibility identifier）；多行变体的行数等于传入的条目数，0 条时调用方不显示本组件（可自动）。
- **复用边界**：多行变体只用于今日页「同时训练的学员」（W-08）；学员详情页只会有这名学员自己的一节，继续使用单行变体。学员列表的训练中提示仍是 `DS-HINT-BAR`，不用 hero。CG-6 的徽标宽度规则已随本次补上。

#### `DS-HINT-BAR` 提示条

- **部件**：`FCHintBar`：单段 `caption` `action.primary` 文字，`surface.selected` 底，`radius.md`，最小高 44，宽度填满。`FCActiveSessionBar`：同样的底，左侧说明文字填满剩余宽度，右侧「继续训练」（`callout` 600 `action.primary`），整条可点。
- **复用边界**：提示条只承载信息或单个继续操作；需要警示语义时使用 `DS-STATUS`，不要给提示条换颜色。

#### `DS-BOTTOM-SHEET` 底部面板

- **部件**：拖动条（36×5 `surface.divider` 胶囊，居中，距顶 `space.2`，对无障碍隐藏）→ 可选标题区：标题（`headline` 或 `title`，带 header 属性）+ 副标题（`callout` 400 `text.secondary`）+ 可选尾部 accessory（如 18 画板的状态文字）→ 内容（通常是 `FCActionRow` 与分割线）。白底、顶部两角 `radius.lg`、水平内边距 `space.4`、底部 `space.6`。
- **Android S2 C 类映射**：`FcBottomSheet` 补齐既有 title/headline 样式与尾部 accessory slot（18-s2 的待上课）；默认 headline 和旧消费者保持不变。受影响的现有消费者（§1.3）：使用新 slot 的是 `CourseActionSheet`（`titleStyle` title + accessory 状态文字）。仍走默认 headline、不传 accessory 的是 `AppointmentEditorScreen`（范围 sheet）、`TemplateScreens`、`PlannedSetsSheet`、`ActiveSessionScreen`、`HistoryTemplateSheet`、`HistoryListScreen`、`ExerciseScreens`。
- **呈现**：必须用 `View.fcBottomSheet(isPresented:)`，由它绘制 `overlay.scrim`；不要用系统 `.sheet`，因为它的遮罩颜色不在色板内。点击遮罩、向下拖超过 80pt 或无障碍 escape 都会关闭面板。
- **不变量**：遮罩颜色为 `text.primary` 40%（自动：Vision）；面板带 `.isModal` 属性（可自动）。

- **添加动作面板组合（S1-D60，DS-PAGE-FLOW panel exception）**：grabber 顶 `space.2`；grabber→title→content 各 `space.4`；tabs→list `space.3`；search→chips→最近练过各 `space.2`；最近练过 block 底 `space.2`，另由外层 flow 提供 `space.2`；sections 间 `space.4`；水平 `space.4`，chips edge-to-edge 且首尾 content padding `space.4`；底部 `space.6`。tabs 复用非 body `FcFilterChip`，动作行复用 C′2b（70dp pitch）。移除 picker 普通动作行和内缩 chips 的旧组合；不新增样式或排序规则。来源：批准 C2b-B、iOS addExerciseSheet / QuickCreateExerciseFlow / FCBottomSheet；Android 按 S1-D63 使用 `min(FcComponentMetrics.addExerciseSheetHeight = 544dp, available height)`，内容在面板内滚动；移除不固定面板高度的旧规则，以匹配批准画板并将完整列表置于 fold 下；其他面板高度规则不变。

#### `DS-CONFIRM-DIALOG` 确认弹窗

- **三项竖排变体（FIX-01-D01）**：批准画板 FIX-01c `051bd336-66e5-801f-8009-05d49220ab74`。扩展现有弹窗，替换临时训练写库后的两项扣课选择；自上而下「扣 1 课时并结束」「不扣课并结束」「继续训练」，前两项确认结束、第三项及遮罩 / 返回取消且不写库。按钮填满卡片内宽（默认 268），视觉高 36、点击区 ≥44、视觉间距 8、`radius.dialogAction`；主按钮 `action.primary` + 白字，其余 `surface.selected` + `action.primary` 字。保留两按钮横排与 CG-6 内容变长规则；三项固定竖排，文字放大时高度增长。自动不变量由 Android `ComponentContractTests.stackedConfirmationActionsFillContentAndKeepTouchTargets` 验证。
- **部件**：标题（`headline` `text.primary`）→ 说明（`caption` `text.secondary`，居中）→ 按钮行：保守 / 取消按钮在左（`surface.selected` 底 + `callout` 600 `action.primary`），确认按钮在右（`action.primary` 底 + 白字）；按钮视觉高 36、`radius.dialogAction` 10、间距 `space.2`。卡片宽 300、内边距 `space.4`、`radius.lg`、`surface.elevated`。
- **呈现**：`View.fcConfirmationDialog(isPresented:)`：居中显示，背后是 `overlay.scrim`，点击遮罩等于取消。
- **不变量**：按钮视觉保持 36 高，点击区补足到 44（自动：源码中有 `minHeight: 44`）；取消在左、确认在右（人工）；固定宽 300，见 CG-6。
- **复用边界**：所有破坏性或不可逆操作的确认都用它；不使用系统 `.alert` / `.confirmationDialog`。

##### iOS 1.0.1 · FIX-01 结束训练（IOS-101-D02）

- **批准来源**：FIX-01a `051bd336-66e5-801f-8009-01fdec85a2ad`（输入时隐藏结束按钮与休息条）、FIX-01b `051bd336-66e5-801f-8009-01fdec94c379`（结束确认）；三出口画板 FIX-01c `051bd336-66e5-801f-8009-05d49220ab74`。复用 `FCConfirmationDialog`，三出口通过可选次要 action 扩展现有组件，不新增组件或 token。
- **FIX-01b 用法**：仅在 `finishGate == .canComplete`，且不是「临时训练 + 可用课包」时显示。标题 key `session.finish.confirm.title`；说明格式 key `session.finish.confirm.messageFormat`（xcstrings plural，N 为本次 completedSetCount）；左侧 `session.finish.continue` 取消，右侧 `session.action.finish` 确认。点取消或遮罩不结束、不写库、不动草稿与休息计时。
- **三项竖排变体（FIX-01-D01）**：仅临时训练有可用课包的结束前选择使用（`secondaryAction != nil`），不叠 FIX-01b。批准板为 Foundations / FIX-01c `051bd336-66e5-801f-8009-05d49220ab74`。标题 `sessionCredit.finish.title`「本次训练扣课吗？」；说明 `sessionCredit.finish.messageFormat`「当前课包剩余 N 课时。结束后进入训练总结，不能再继续记录。」。自上而下 `sessionCredit.finish.debit`（扣 1 课时并结束，`action.primary` 底 / `action.on` 字）、`sessionCredit.finish.skip`（不扣课并结束，`surface.selected` 底 / `action.primary` 字）、`session.finish.continue`（继续训练，同第二项样式）。按钮 `callout` 600、`radius.dialogAction`，宽 268（既有卡片 300 减两侧 `space.4`），默认视觉高 36（README §8 的组件尺寸，无精确 token，沿用组件常量），视觉间距 `space.2` 8；点击区高 44 = `space.8 + space.3`，相邻点击区紧接，中心距 44，从而视觉间距为 8。大字换行时随文字增长；窄屏沿用卡片收窄规则。点遮罩和 accessibility escape 调用 cancelAction，即「继续训练」同一路径，不结束、不写库。仅前两项结束训练；扣课与失败提示保持原样。
- **2b 差异清单**：结束前标题由 `sessionCredit.adhoc.title` → 新 key `sessionCredit.finish.title`，旧 key 及结束后场景保留；三项按钮由换行 padding 撑高且点击区间另加 8 → 默认视觉高 36、视觉间距 8；遮罩由 binding 取消 → 直接调用继续训练 handler。FIX-01b 与其他两按钮消费者刻意保持。
- **差异清单**：训练页底部：键盘可见时原仅藏休息条 → 同时移除结束按钮，防误触；canComplete 原直接结束 → 先确认，防不可逆误触；临时可用课包原结束后两出口 → 结束前三出口，允许无写入取消；时长复核、草稿/空训练分支、保存失败拦截及结束后预约自动扣课和不可用提示刻意保留。
- **不变量**：三出口顺序 primary → secondary → cancel，全部复用组件按钮的 44pt 点击区与文字换行规则；取消不变更持久状态，选择期间不写 ledger，重复点结束不并发产生多个确认（自动：`SessionCreditSettlementTests` 新增确认场景；外观由本轮报告的真机清单验证）。

### 4.5 状态、身份与图形

#### `DS-STATUS` 状态标签与徽标

- **部件**：`FCStatusLabel` = 22×22 `FCStatusBadge`（实心圆 + 白色字形）→ `caption` 文字（`text.secondary`），整体合并为一个无障碍元素，读出文字。
- **变体**：5 个具名状态（README §7.2 表）：需要教练处理的用 `status.warning` +「!」，只是信息的用 `action.primary` +「i」。自由文本构造器必须同时提供文字和字形。单独使用 `FCStatusBadge` 只限 38/39 画板的就地结果（`DS-INLINE-RESULT`），那里允许 `status.destructive` + 「!」（失败）和 `action.primary` + ✓（成功）。
- **不变量**：恰好 5 个具名状态，每个都有非空的文字和字形；每个状态只在登记的文件中通过 `FCStatusLabel` 展示（自动：`FCStatusTests`）。

#### `DS-SAVE-STATUS` 保存状态

数值来源：README §8「保存状态」（按 M1 已验收的实际呈现补登记，无画稿，§10 C12）。

- **部件**：图标 → 文字，横排；最小高 44（非交互，只为与训练页其他行对齐）。
- **状态**：保存中（`arrow.triangle.2.circlepath`）/ 已保存（`checkmark.circle`）/ 保存失败（`exclamationmark.triangle`）。文字 `body` 400；保存中、已保存为 `text.secondary`，保存失败为 `status.destructive`，图标与文字同色。
- **不变量**：恰好 3 个状态，每个都有图标和文字（可自动）；整体是一个无障碍元素，只读出文字，图标对无障碍隐藏（可自动）；失败时的说明和「重试」不属于本组件，由调用方 `SaveStatusView` 放在它下方（`caption` `status.destructive` 说明 + `FCButton`）。
- **复用边界**：只表示数据保存进度。需要教练处理的业务状态用 `DS-STATUS`；就地操作结果用 `DS-INLINE-RESULT`。代码已与规格对齐（M2 T007，CG-3）。

#### `DS-AVATAR` 头像

- **部件**：44×44 圆形 `surface.selected` 底 + 首字（`headline` `action.primary`）。装饰性，可访问名称由所在行提供。

#### `DS-CALENDAR-DAY` 月历日期格

- **部件**：日期数字（`compact`；选中时 600 `action.on`，放在 28pt `action.primary` 实心圆内；否则 400 `text.primary`）→ 下方 4pt 有课圆点（`action.primary`）。圆点的位置始终保留，所以有没有圆点时行高都一样；选中日不在圆内重复显示圆点。
- **不变量**：点击区 ≥ 44（自动）；有课信息通过 `accessibilityValue` 读出，不只靠圆点（可自动）。

#### `DS-SYMBOL` 系统图标

- **部件**：README §7.2 列出的 8 种字形（pageBack、back、forward、minus、plus、check、checkOnFill、collapse），每种都有固定的尺寸、字重和默认颜色；只有画稿给出状态色时才允许覆盖颜色。`‹ › ✓`（pageBack、back、forward、check、checkOnFill）渲染为随包 Noto Sans SC 字形（`FCFont.uiFont`，随动态字体缩放；产品负责人 2026-10-10 否决 SF Symbols 的通用对勾 / 箭头）；`− + ▾` 为 SF Symbol。`FCSetStateCircle`、`FCStatusBadge` 的 ✓ 同样使用该字形。
- **不变量**：feature 中不手写 `‹ › − + ✓ ▾` 字符，也不自行设置这些符号的尺寸（可自动：扫描 feature 源码）；默认装饰性，可点击时必须放在 ≥ 44 的点击区里，并由调用方提供可访问名称。

#### `DS-EQUIPMENT-ICON` 器材图标

- 21 个模板渲染图标，`action.primary` 着色，默认 24×24；没有对应图标的动作留空，不使用默认图标补位。壶铃铃身唯一允许实心填充 `#2A2822`（CX-D13，2026-10-19），其余仅 `none`；新增 plate-loaded、suspension-trainer、pull-up-bar。L0 全自动（`IconConsistencyTests`）。

#### `DS-BODY-DIAGRAM` 训练部位示意图

- **部件**：正面图与背面图并排（每个宽 104，图下方有 `caption` 标签）→ 图例行（10pt 圆点 + 「主练 · …」「次要 · …」）。整体是一个无障碍元素，读出主练部位和次要部位。
- **不变量**：着色规则见 README §9.1；视图本身不含数据规则，只接收 `TrainedBodyPartsSummary`。

### 4.6 页面组合模式（由 feature 拼装，没有共享代码）

这些模式在多个页面重复出现。M1-B 中由 feature 各自拼装；M2 中如果再次用到，应优先抽取为共享组件（「新增（共享）」流程），见 CG-8。

| ID | anatomy | 画板 | 当前实现 |
|---|---|---|---|
| `DS-PAGE-PRIMARY` 一级页 | 状态栏下方留 `space.4`（iOS `TodayView`/`StudentListView` 页头 `.padding(.top, space4)`，S1-D72）→ 标题行（最小高 44，标题在行内垂直居中）：`display` 大标题（`action.primary`）+ 右侧 `DS-TITLE-ACTION` → `space.1` →（今日页）日期行 `callout` `text.secondary` → `space.4` → `FCSegmentedSwitch`（今日 / 学员）→ `space.4` → 内容（顺序以画板 01/21/40/41 与 iOS `TodayView` 为准，2026-11-12 S1-D70 更正）；隐藏系统导航栏。**查看模式变体**（M2，2026-10-09 G7 批准）：没有顶部分段切换，标题行只有设置齿轮，其余相同 | 01/21/40/41；M2-11 | Today、StudentList 各自拼装 |
| `DS-PAGE-SECONDARY` 二级页 | 隐藏系统导航栏（`.fcSecondaryPage()`，同时保持边缘右滑返回可用）→ 由 `fcSecondaryPage()` 提供的顶部零高度 `safeAreaInset` 遮盖（`surface.page`，背景延伸至顶部安全区；feature 不再复制遮盖）→ 紧贴状态栏下方的页头：小号 `‹`（22/400 `text.secondary`）与页面内 `titleLarge` 标题在同一行、紧靠标题左侧（标题起点 x=32），整体由 `FCPageHeader` 绘制（带 header 属性）→ 可选副标题（`callout` 400 `text.secondary`）→ 内容 → 可选底部主按钮 | 23/26/28/36/37/38 | 约 20 个 feature 文件各自拼装；页头部分已有共享组件 `FCPageHeader`（§4.7），StudentDetail 已迁移 |
| `DS-HUB-ROW` 入口行 | 24pt 图标（`action.primary`）→ 标题（`headline`）/ 副标题（`caption` `text.secondary`）→ `›`；最小高 64，间距 `space.4` | 19/42/43 | 已提升为共享组件 `FCHubRow`（M2 T002/T010，2026-10-10）；ResourceHub、Settings 已迁移，规格见 §4.7 |
| `DS-INLINE-RESULT` 就地结果 | 22×22 `FCStatusBadge` → 标题（`callout` 600；失败为 `status.destructive`，成功为 `text.primary`）→ 说明（`caption` `text.secondary`）→ 失败时显示居中「重试」`FCLinkButton` | 38/39 | 已提升为共享组件 `FCInlineResult`（M2 T003/T011，2026-10-10）；BackupRestoreFlow 已迁移，规格见 §4.7 |
| `DS-EMPTY-STATE` 空态 | 吉祥物 220×220 居中 → 标题（`headline` `action.primary`）→ 说明（`caption` `text.secondary`）→ 底部主按钮。**动画变体**（2026-10-30 决定并定稿，README §10 C30）：插画换成「咖啡兔」分层素材（README §9）加环境动效（README §14.1 第 6 条、§14.2 `motion.ambient.*`），第一轮只用在今日、课程日历没课时；文案见 C30 | 16 | StudentList |
| `DS-LAUNCH` 开屏页（C31 定稿） | 整屏 `surface.page` 白底，直接进入首页；无图标、无文字、无过场叠层、无开屏动画、无可交互控件。由 `LaunchScreen.storyboard` 系统静态开屏呈现，不读写数据；`LaunchScreenConfigurationTests` 检查白底、无图无字、叠层与资源移除 | G-b 说明已由 C31 取代；README §1.14 | 已实现（`654e1b8`）；`LaunchScreen.storyboard` 无 imageView，`AppRoot` 无叠层；走查证据见 `design/stage-c-empty-state/implementation-map.md` §4 |

**DS-LAUNCH 过渡版历史记录（2026-10-29，已由 C31 取代，不作为当前规格）**：整屏 `surface.page` 底 → 正中 180×180 圆角吉祥物图标（`launch-icon`）；无文字、无可交互控件。两处呈现同一画面：① `LaunchScreen.storyboard`（系统静态开屏）；② App 根视图最上层的一次性叠层，约 0.3 s 后 `motion.duration.fast` 淡出。不变式：① ② 资源、尺寸与底色一致，「减弱动态效果」时不创建 ②，叠层不响应点击、不读写数据（`auto`：`LaunchScreenConfigurationTests`）；画面观感（`manual`：负责人真机看过，2026-10-29）

### 4.7 已定稿规格（M2 Phase 0，T001–T012 已实现）

P7 Android D 类容器修复（2026-11-13）：`FcScrollBody` 复用二级页 weighted scroll 正文，末尾保留一个主按钮行高的滚动 inset；`FcPinnedAction` 独立于滚动正文、底部 `space.8`，应用于 04/05/36/37/B-a。移除 36/37 inline CTA、05 零底距及 36 行间额外 `space.2`。D-b 沿用 StudentEditor 页头的 `space.4` bottom padding，移除正文紧贴页头的组合；页头组件默认行为及 P4 不变。

滚动正文与固定主按钮的间隔（2026-11-14，S1-D99，P5+P7 走查 W2）：`FcPinnedAction` 上方留 `space.4`（16）`surface.page` 间隔，滚动视口在间隔上沿结束，内容不会被切成半截压在按钮后面；按钮下方 `space.8` 不变。调度者根据第 1 轮核心屏门禁失败的诊断：间隔属于滚动正文与整个固定 footer 的边界，P0-a2 既有休息条到结束训练的 `space.3` 不变。训练页通过 `above` slot 将 `restSlot`、`RestTimerView` 放在同一 footer 内，间隔在首个可见 footer 元素上方，休息条到结束训练仍为 `space.3`（12）；休息条隐藏或 slot 为空不增加额外间隔。适用于所有「`FcScrollBody` + `FcPinnedAction`」页面：04 / 05 / 36 / 37 / B-a / 训练页。Penpot 说明在「04 课包详情」画板下方（画板本身不变）。

状态：**已审定**（2026-10-08 起草，2026-10-09 随 M2 G7 设计载体 review 通过；来源 `design/m2-hifi/implementation-map.md` §2）。已在 M2 tasks Phase 0 实现（2026-10-10），对应行已进入 §3 索引（`ComponentCatalogTests` 要求索引与 `DesignSystem/` 公开类型一一对应）。人工项（标「人工」的不变量）尚未经人工视觉检查。

#### `DS-PAGE-HEADER` 二级页页头（新增共享，CG-8）

状态：**已实现**（`FCPageHeader`，`TrailingAction` 描述尾部操作）。把 §4.6 `DS-PAGE-SECONDARY` 的页头部分做成组件，外观不变（C 类）。

- **部件**：可选内联返回 `‹`（`back:`，22/400 `text.secondary`，Noto Sans SC 字形 `FCSymbol(.pageBack)`；与标题首行基线对齐，布局宽 16，所以标题从 x=32 开始，实测 M2-02a/02b/03、M1 26/36 的 PNG：`‹` 墨迹 x 17–21.5、y 74–82.5，标题墨迹 x 32.5–33、y 58；点击区 44×44 以 overlay 方式覆盖在字形周围，不占布局；无障碍名称「返回」（`common.back`），标识由调用方传入；`handler` 为空时执行 `dismiss`，流程内的「上一步」传自己的 handler）。调用页用 `.fcSecondaryPage(swipeBackEnabled:)` 隐藏系统导航栏并保持（或在流程步骤页关闭）边缘右滑返回——系统导航栏隐藏后 `interactivePopGestureRecognizer` 会拒绝开始，所以该修饰符换上自己的 delegate（有上一页即允许），页面消失时恢复。无标题（`title: ""`）时只画返回与尾部操作（29 分享预览）→ 页面内标题（默认 `titleLarge`，训练中页用 `titleEmphasis`；`text.primary`，带 `.isHeader`）→ 可选副标题（`callout` 400 `text.secondary`，与标题间距 `space.2`）→ 可选尾部操作（与标题首行同一行右侧，`callout` 600 `action.primary` 文字按钮，例如 26「编辑资料」）。
- **状态**：只有静态内容；尾部操作可禁用（`text.disabled`）。
- **不变量**：标题带 header 无障碍属性（可自动）；尾部操作点击区 ≥ 44（可自动：`TouchTargetComponentTests` 扩展）；标题与副标题随动态字体换行，不截断（人工，组件引入时看一次）；尾部操作存在时标题宽度让出操作文字，标题换行而不是与操作重叠（人工）。
- **Android 页头位置（S1-D50）**：`FcPageHeader` 直接位于状态栏下方，无顶部 `space.2` padding；Insets 由 shell 消费一次。以下 iOS 历史位置决定不变。
- **页头位置**：页头行盒顶 = 安全区顶 + `space.2`（8pt，`FCPageHeader` 自带上边距），不伸进状态栏。画稿标题墨迹顶 y=58（行盒顶约 y=52，落在状态栏安全区内），这是画稿绘制时状态栏占位不准，不是设计意图；以实现为准（产品负责人 2026-10-10 授权由实施方定）。理由：①iOS 惯例，状态栏下方留白，不与状态栏争视觉；②44×44 返回点击区以 22pt 字形为中心向上延伸约 11pt，留白后不与状态栏触控区（点按回到顶部）重叠；③全部二级页统一一个值，灵动岛 / 非灵动岛机型都相对安全区计算。
- **复用边界**：所有二级页页头都用它；一级页（今日、学员、查看模式首页）不用，见 `DS-PAGE-PRIMARY`。35 训练记录详情与 M2-13 原先把「训练记录」放在导航栏 inline 标题，2026-10-23 起同样使用本组件（README §10 C18），页面内日期与训练标题在页头之下。
- **迁移范围**：M2 新页面全部使用；2026-10-10 产品负责人走查发现系统导航栏的返回按钮（iOS 26 液态玻璃大圆钮）单独占一行、标题被挤到下一行，与画稿不符，所有 `titleLarge` 二级页（动作库、设置、资料库、日历、课包、课时调整、预约编辑、学员编辑 / 详情 / 已归档、趋势、训练历史、模板、备份、身体数据、分享报告 2 页、M2 导出流程）统一迁移到 `FCPageHeader` + `.fcSecondaryPage()`。训练中（`ActiveSessionView`，11/30）同样改为内联返回，标题保持 22/700（`titleStyle: .titleEmphasis`，产品负责人 2026-10-10：返回方式全 App 一致，以后发现不一致直接改）。仍使用系统导航栏的只有标题放在导航栏的页面（返回与居中标题同一行）。35 与 M2-13 原属此类，2026-10-23 起也迁移到本组件（README §10 C18）；2026-10-23 导航排查后第一批迁移：编辑训练重点、编辑模板、自定义动作（返回标识 `customExercise.back`）、记录指标（原有自定义指标的「…」与页头并排，2026-10-27 起移到页面底部操作行，见 §4.8 左滑操作扩展）。第二批（README §10 C20）：训练总结改为页内页头、无返回；全屏确认流程（结束训练、复核时长、删除动作、归档 / 永久删除学员）不用本组件，统一为页内标题 + 页内「取消」，不挂系统导航栏；无入口的应用模板页删除。此后全 App 不再使用系统导航栏标题。

#### `DS-HUB-ROW` 入口行（由组合模式提升为共享组件，CG-8）

状态：**已实现**（`FCHubRow`；`mode` 取 `.action` / `.informational` / `.unavailable(reason:)`，不可用态在类型上没有 action 与 `›`）。外观沿用 19/42/43（C 类）；新增尾部说明与不可用态（B 类，M2-11 首次使用）。

- **部件**：leading 24pt 线性图标（`action.primary`，装饰性）→ 标题（`headline`）/ 可选副标题（`caption` `text.secondary`，可换为 `FCStatusLabel`，如 43 通知被拒）→ 弹性空白 → 可选尾部说明（`caption` `text.secondary`，例如「24 次」）或尾部操作文字（`callout` 600 `action.primary`，如 43「前往设置」）→ 可选 `›`。最小高 64，图标与文字间距 `space.4`；行间由调用方放 `FCListRowDivider`。
- **变体 / 状态**：可点（带 `›`）；不可点（无 `›`，用于纯信息行）；42「关于」自 C33 起改用可点态；打开外部链接的行同样用可点态（如 42「源代码」，README §10 C21）；**不可用**（新）：图标与标题改为 `text.disabled`，尾部说明写原因（如「档案未包含」），无 `›`，整行不可点，读作「标题，原因」。
- **不变量**：带 action 时整行可点（可自动）；不可用态没有点击动作（可自动）；整行合并为一个无障碍元素，读出标题、副标题与尾部说明（可自动）；点击区 ≥ 44（自动）。
- **复用边界**：用于入口列表页（资料库 19、设置 42、首次启动二选一 M2-07、查看模式首页 M2-11）。操作区里的单行操作用 `DS-ACTION-ROW`，普通内容列表用 `DS-LIST-ROW`。
- **Android S2 C 类映射**：`FcHubRow` 补齐 subtitleContent / trailingContent slot，对应上述已批准的 status 与 actionText；默认字符串和 disclosure 不变；42/43 使用真实通知设置 Intent。受影响的现有消费者（§1.3）：`ReminderSettingsScreen` 使用这两个 slot（权限拒绝状态与「前往设置」）。`ResourceHubScreen` 两行仍只传字符串 subtitle 和默认 disclosure，表现不变。
- **迁移范围（Phase 0）**：ResourceHub `hubRow`、Settings `row` 改用本组件，外观不得改变。

#### `DS-INLINE-RESULT` 就地结果（由组合模式提升为共享组件）

状态：**已实现**（`FCInlineResult`；`Variant` 恰好 `failure` / `success` / `info`，`Retry` 描述重试）。失败 / 成功沿用 38/39（C 类）；新增信息变体（B 类）。

- **部件**：22×22 `FCStatusBadge` → 标题（`callout` 600）→ 说明（`caption` `text.secondary`，换行不截断）→ 可选居中「重试」`FCLinkButton`。图标与标题同一行，说明在标题下方左对齐。
- **变体**：失败：`status.destructive` +「!」，标题 `status.destructive`；成功：`action.primary` + ✓，标题 `text.primary`；**信息**（新）：`action.primary` +「i」，标题 `text.primary`，用于不是错误、但流程没有完成的结果（例如「已取消，未交付」）。三种变体都可以带或不带「重试」。
- **不变量**：恰好 3 个变体，每个都有字形和标题（可自动）；徽标对无障碍隐藏，标题与说明合并为一个元素，「重试」单独可访问（可自动）；「重试」点击区 ≥ 44（自动）。
- **复用边界**：只表示一次操作在当前页面的结果。需要教练处理的持续业务状态用 `DS-STATUS`；保存进度用 `DS-SAVE-STATUS`。
- **迁移范围（Phase 0）**：BackupRestoreFlow 的失败 / 成功状态改用本组件，外观不变。

#### `DS-LIST-ROW` 扩展（CG-1）

Android 实现同步（S4-D26）：`FcListGroupRow.trailingNote` 默认 null 保持原布局、语义与 tags；有说明时置于标题与展开符号之间，沿用 caption / text.secondary 与普通行尾部说明的 space.3，说明随展开点击区朗读。

紧凑变体：最小高 44（来源 iOS `FCListRowGeometry.compactMinHeight`；用于查看模式密度设置；负责人 2026-12-04，S4-D28）

状态：**已实现**（`FCListRow` 三个入口：`showsDisclosure`+`action`、`isSelected`+`toggle`、`FCListRow.unavailable(…reason:)`；分组变体为 `FCListGroupRow`，三态由 `childSelections` 计算）。

在 §4.3 现有 anatomy 上增加 slot 与状态（B 类，M2 首次使用；`FCListRow` 目前 0 个消费者，无回归面）：

- **部件**（新增项标「新」）：左边距 16 →（新）可选 leading：24×24 `DS-EQUIPMENT-ICON`，与文字间距 `space.3`；leading slot 启用但该行没有图标时保留空位，使文字对齐 →（新）可选缩进：子行文字左移 `space.4`（x=32，子行分割线同样从 x=32 开始，`FCListRowGeometry.indent`）→ 主文字 → 可选元信息（新：允许多行，换行不截断，用于自由文本预览）→ 弹性空白 →（新）可选尾部说明（`caption` `text.secondary`）→ 尾部二选一：`›`，或（新）勾选圈（外观复用 `FCSetStateCircle`：未选为待完成描边、已选为实心 + ✓，与 28/32 一致）。
- **状态**（新）：已选 / 未选（勾选圈变体，整行点击切换，带 `.isSelected`）；**不可用**：主文字 `text.disabled`，尾部说明写原因，不显示勾选圈与 `›`，整行不可点，读作「标题，原因」。
- **分组变体**（新，M2-02）：主文字 `headline` → 尾部说明 → 展开符号（`FCSymbol(.collapse)`，展开时朝上）→ 三态勾选圈：全选（实心 + ✓）、**部分选中**（`action.primary` 实心 + 白色「−」，复用 `FCSymbol(.minus)` 字形）、全不选（描边）。两个点击区：勾选圈切换整组（≥ 44×44），行的其余部分展开 / 折叠；展开后子行用缩进变体排在分组行下方。无障碍：分组行读作「标题，说明，已全选 / 部分选中 / 未选，已展开 / 已折叠」，提供「切换选择」「展开 / 折叠」两个动作。
- **不变量**：部分选中只由子项状态推导，不能单独设置（类型保证：分组状态是计算值）；勾选圈变体的整行是一个点击目标（分组变体除外，见上），点击区 ≥ 44（可自动）；已选状态通过 `.isSelected` 读出，不只靠勾选圈外观（可自动）；不可用态没有点击动作（可自动）；`›` 与勾选圈不同时出现（类型保证）。
- **迁移范围（Phase 0）**：M2 新页面使用；M1 只迁移 M2 查看模式会复用的列表（训练历史结果行 32、身体数据指标行 06）。其余 CG-1 列出的私有行不迁移。

#### `DS-ACTION-ROW` 扩展：destructive 图标

状态：**已实现**（`FCActionRow(…, showsTrashIcon:)`，仅 `destructive` 生效，默认关闭）。

B 类，M2-18「删除本机档案」首次使用。spec NFR-005（M2）要求危险删除同时用文字和图标表达，现有 destructive 行只有红字。

- **部件**（新增）：destructive 变体可选 leading 图标：24×24 线性垃圾桶（SF Symbol `trash`），`status.destructive`，装饰性；标题右移到 x=48。普通变体不使用该 slot。
- **不变量**：图标对无障碍隐藏，可访问名称仍是标题（可自动）；图标与标题同色（可自动：源码断言）。
- **迁移范围**：现有 10 个消费者不传图标，外观不变；是否给 M1 的 destructive 行（如编辑资料「永久删除」）补图标，不在 M2 范围。

#### `DS-CONFIRM-DIALOG` 内容变长规则（CG-6）

状态：**已实现**（`FCConfirmationDialog` 内部实现，调用方不传尺寸）。

C 类，只补规则，默认字号下外观不变：

- 卡片宽度保持 300（屏宽不足 300 + 2×`space.4` 时取屏宽减 2×`space.4`）；高度随内容增长，超过屏高的 80% 时说明区内部滚动，标题与按钮行固定。
- 标题、说明换行不截断。
- 两个按钮文字在动态字体放大后任一放不下一行时，按钮行改为上下堆叠：确认在上、取消在下，各自占满卡片内宽，视觉高度随文字增长，最小点击区仍为 44。
- 内部间距（S4-D15，iOS 于 008 Phase 10 对齐）：卡片内边距 `space.4`；标题、说明、按钮行之间 `space.2`，两按钮弹窗两端相同（iOS `FCConfirmationDialog`、Android `FcConfirmationDialog`）。三出口变体（FIX-01c）说明到按钮列：iOS 仍为 `space.2`，Android 另加 `space.6` 上边距，属已知两端差异，本次不改。
- **不变量**：上述规则在组件内实现，调用方不传尺寸（可自动：源码扫描调用方没有 `.frame(width:)`）；堆叠时的视觉在组件修改时看一次（人工）。

### 4.8 阶段 B 交互收敛（2026-10-16 已批准）

来源：Penpot「M1-B G5 Design」/ Foundations 页 B-a、B-b、B-c，快照 `B boards approved 2026-10-16`；参考图 `design/experience-t2/boards/*@1x.png`；决定 `design/experience-t2/decisions.md` B-D1–B-D8。分类 B（改已批准的交互），画稿已审。

#### 左滑删除（页面组合规则，无共享代码）

- **规则**：列表里的单项（训练组、训练中的动作行、单条测量、模板动作行）用系统 `.swipeActions(edge: .trailing)` 删除，按钮「删除」`.tint(FCSemanticColors.statusDestructive)`。已完成的组 `allowsFullSwipe: false`，其余单项可以一滑到底。
- **不变量**：每个左滑删除都有 accessibility identifier（可自动：静态扫描）；左滑不是唯一入口时，其他入口保持不变（如动作行的「移入分区」）。
- **复用边界**：整个对象（模板、自定义指标、某指标的全部测量、本机档案）不用左滑，用页面底部 `DS-ACTION-ROW` destructive + `DS-CONFIRM-DIALOG`（B-D2 ②）。

#### `DS-UNDO-ROW` 删除后撤销行

- **部件**：说明文字（`body` `text.secondary`，单行，「<对象>已删除」）→ 弹性空白 → 「撤销」（`FCLinkButton`）。行高和分割线同被删的行，放在被删项原来的位置。
- **状态**：只有一个可见状态；窗口结束后整行移除。
- **不变量**：窗口时长只来自一个常量，与 P0-D11 的 `ActiveSessionViewModel.undoWindow`（4 秒）是同一个值（可自动）；撤销把对象放回原位置并恢复原状态，已完成的组撤销后仍是已完成，不再确认（可自动：view model 测试）；整行读作说明文字，提供「撤销」动作（可自动）；没有确认弹窗（B-D4、B-D8）。
- **复用边界**：用于左滑删除的单项，以及左滑「暂不提醒」的提示行（README §10 C27；说明文字「<学员名> · 已暂不提醒 14 天」，学员详情里不带学员名）。刚确认的组在 4 秒内显示的「撤销」属于 `DS-SET-ROW` 的状态文字，不用本组件。分区删除先确认，不用本组件。

#### 左滑操作扩展（2026-10-27，README §10 C27）

来源：Penpot Foundations 页 E-d（新，x=14410）、B-b、B-c，快照 `before swipe revision (retire DS-MORE-MENU) 2026-10-27` → `swipe revision drawn: E-a1/E-a2/E-b/B-a/B-b/B-c + E-d 2026-10-27` → `swipe capsules redrawn to iOS 26 look (E-d, B-b) 2026-10-27`。分类 B，负责人 2026-10-27 批准。仍是页面组合规则，没有共享代码；左滑按钮的外观由系统决定（iOS 26 为带图标和文字的胶囊，iOS 18 为整行高的矩形），我们只定颜色、文字、图标。

| 位置 | 按钮 | 颜色 / 图标 | 一滑到底 | 之后 |
|---|---|---|---|---|
| 提示行（今日页、完整列表、学员详情） | 「暂不提醒」 | `.tint(FCSemanticColors.textSecondary)`，`bell.slash` | 可以 | 原位置换成 `DS-UNDO-ROW`，4 秒内可撤销 |
| 模板编辑的动作行（2026-10-27 复看） | 「移入分区」（与「删除」并列） | `.tint(FCSemanticColors.textSecondary)`，`folder` | 不适用（只有「删除」可一滑到底） | 弹分区选择（「未分区」+ 各分区），与训练页 P0-D13 相同；有分区时才出现 |
| 分区标题行（训练中、模板编辑） | 「删除分区」 | `.tint(FCSemanticColors.statusDestructive)`，`trash`；不用 `role: .destructive`（否则行会先被移走） | 不可以 | 弹现有 `DS-CONFIRM-DIALOG`（B-a），确认后才删 |

- **首次提示**：今日页第一次出现提示行时，第一行向左轻推 72 pt、露出灰色「暂不提醒」胶囊，停 0.6 s 后弹回；每台设备只播一次（本机标记，不含学员信息）；「减弱动态效果」打开时不播，也不记标记。露出的胶囊只是装饰，对无障碍隐藏。
- **不变量**：每个左滑按钮有 accessibility identifier（可自动：静态扫描）；左滑按钮在读屏下作为该行的自定义操作出现（系统行为）；没有任何改数据的操作只靠长按或 `.contextMenu`。
- **指标停用 / 恢复**不再放在页头：移到记录指标页底部「管理」里的 `DS-ACTION-ROW` 普通行「停用指标」/「恢复指标」，不弹确认（停用可恢复），与「删除指标」在同一组（B-c）。

#### 已退役：`DS-MORE-MENU` 「…」菜单（2026-10-27）

`FCMoreMenu` 已删除（README §10 C27，同时关闭 2026-10-21 走查 W-01）。原来的三处用法：分区标题行「删除分区」→ 左滑；提示行「暂不提醒 14 天」→ 左滑；记录指标页头「停用 / 恢复指标」→ 页面底部操作行。以后不要再加「…」菜单：改数据的操作用可见按钮、左滑或页面底部操作行。同类的行内系统 `Menu`（模板编辑动作行的蓝字「移出分区」，自 M1-B 起使用系统强调蓝）同时改为左滑「移入分区」。

### `DS-KEYBOARD-ACCESSORY-ROW` 键盘完成行（FIX-01a）

- **依据与范围**：Penpot「M1-B G5 Design」/ Foundations，板 `051bd336-66e5-801f-8009-01fdec85a2ad`，负责人 2026-11-26 批准。C 类 anatomy 补齐、D 类实现修复；训练页使用的独立 DesignSystem 控件，不迁移其他消费者。
- **结构 / 尺寸**：一个 plain Button 包含右对齐「完成」，整行撑满父容器；普通字号高 44，Dynamic Type 需要时允许增高（README §7.3 / DS-BASE 最小触控高度约定，没有 44 的命名 token）。右内边距 `space.4`；`surface.page` 底，顶部复用 `FCListRowDivider`（README §6 的 1pt `surface.divider`）；无圆角、胶囊、玻璃、阴影。`headline` / `action.primary`，复用 `session.keyboard.done`。
- **交互 / 状态**：全行矩形命中区，左侧空白与文字执行同一收键盘 action。页面仅键盘显示时插入一个实例；由独立、零间距的 bottom `safeAreaInset` 提供宽度和键盘避让，横向忽略 container safe area；不嵌入系统 keyboard toolbar。不修改底部结束训练操作或重量聚焦描边。
- **无障碍**：一个 Button，名称「完成」，identifier `FCAccessibilityID.activeSessionKeyboardDone` 在 Button 上；字体随 Dynamic Type 缩放，分割线对无障碍隐藏。
- **自动不变量**：token、plain 样式、满宽 label 的矩形命中区、最小高度、顶部分割线与可访问名称由 `ComponentCatalogTests.testKeyboardAccessoryRowContract` 覆盖（组件源码合同检查）。
- **人工不变量**：iOS 18/26 实际键盘贴合、进出动画、焦点切换无闪烁、横屏宽度与 VoiceOver 读法。浮动 / 拆分键盘不跟随悬浮键盘位置：跟随系统 bottom safe area，在页面底部显示一整行；外接键盘无软件键盘时随系统 hide 通知移除，不因焦点单独显示。宿主真机确认系统通知及布局差异。
- **保留 / 移除**：保留既有收键盘 action、key、identifier、聚焦描边和底部动作；移除 `.keyboard` ToolbarItemGroup 与其 FCLinkButton，替换为此整行。

### 4.9 阶段 C 空态环境动效（2026-10-30 已定稿）

来源：README §9「咖啡兔」、§10 C30、§14.1 第 6 条、§14.2 `motion.ambient.*`；动画原型负责人手机上看过（2026-10-30）。分类 B（扩展已批准的 `DS-EMPTY-STATE`）。今日、课程日历两处共用，所以做成共享组件。

#### `DS-AMBIENT-SCENE` 空态环境场景

- **部件**：方形插画框，自下而上四层：`mascot-cafe-rabbit` → `mascot-cafe-blink`（平时隐藏）→ `mascot-cafe-table` → 代码画的三缕热气。三张图同一画布坐标，`resizable` + `scaledToFit` 铺满插画框，不另行偏移。尺寸由调用方给：今日 220×220；课程日历 160×160（与月历同屏，220 会把当天列表挤出首屏；负责人 2026-10-30 走查确认）。
- **动作**：只用 README §14.2 的 `motion.ambient.steam`、`breath`、`blink`；呼吸只缩放兔子两层。用 `TimelineView` 按时间算出每一帧（纯函数，可单测），不用 `repeatForever` 动画。
- **不变量**：整个插画框是一个装饰元素，`accessibilityHidden(true)`，文字由页面自己的标题、说明承担；不响应点击，不改数据，无触感；「减弱动态效果」时画 §14.2 规定的静止帧；页面不可见（`onDisappear`）、App 不在前台（`scenePhase != .active`）、低电量模式时停止计时。
- **复用边界**：只用于没课的空态。学员列表等其他空态继续用静态 `mascot-empty-state`。

## 5. 缺口与偏差登记

编号 CG-1–CG-10（Component Gap）是本文自己的登记编号（2026-10-05 盘点时建立），不来自 `roadmap.md` 或任何 spec / tasks；加前缀是为了不与路线图的评审门 G1–G7 混淆。处理方式按 §1.2 分类；需要改代码的条目安排在 M2 Phase 0（已写入当前交接文档）。

| # | 缺口 | 证据 | 状态 / 处理 |
|---|---|---|---|
| CG-1 | `FCListRow` 没有消费者；feature 中至少 10 个私有 `xxxRow` 各自拼装行结构 | Today `nextUpRow` / `compactRow`、Calendar `appointmentRow`、StudentList `activeRow` / `archivedRow`、TemplateList `templateRow`、BodyData `metricRow`、BodyMeasurementEntry `historyRow`、CreditAdjustmentTrail `adjustmentRow`、TemplateEditor `exerciseRow` 等 | **M2 Phase 0**：先扩展 `FCListRow` 的 slot（leading 图标 / 头像、trailing 状态），只迁移 M2 会读取或改动的页面（见下方「M2 影响」）；其余页面不动。扩展规格已起草（§4.7，2026-10-08，随 G7 review 审定） |
| CG-2 | `FCWeekdayChip`、`FCTypeTag` 没有消费者 | 02 的星期多选已被 23 取代；15 的「有氧」标签从未实现 | **已解决（2026-10-05）**：代码与 README §8 两行删除（README §10 C13） |
| CG-3 | `FCSaveStatusView` 未显式声明字体（继承 App 根部 `.fcFont(.body)`，渲染为 Noto Sans SC 17/400）；状态文字是写死的中文 `rawValue`，不是本地化键 | `FineCoachApp.swift:20`、`FCSaveStatusView.swift` | 规格**已补**（§4.5、README §8，§10 C12）。**已解决（M2 T007，2026-10-10）**：显式写 `.fcFont(.body)` 并改用本地化键（D 类，外观不变） |
| CG-4 | `FCSetRow` 的状态文字写死在 `rawValue` 中 | `FCSetRow.swift` | 本地化问题，与视觉无关；下次修改该组件时处理 |
| CG-5 | CoursePackageEditor、ManualCreditAdjustment 各有私有 `editorRow`，与 `FCLabelValueRow` 职责重叠 | 两个文件中的 `editorRow` | 只在这两个页面被修改时迁移；M2 不涉及课包，不安排 |
| CG-6 | `FCHeroCard` 徽标固定 56 宽、`FCConfirmationDialog` 固定 300 宽，字号放大时的规则没写 | 两个组件源码 | 下次涉及时先补「内容变长」规则（C 类）；M2 若使用确认弹窗（删除档案、替换档案），在 Phase 0 补规则。确认弹窗规则已起草（§4.7，2026-10-08）。**徽标已解决（2026-10-22，W-08）**：最小宽 56、随文字增长（`DS-HERO-CARD` 部件） |
| CG-7 | `FCSegmentedSwitch` 在页内使用超出 README 原定义 | 37 画稿 | **已解决（2026-10-05）**：裁决为已批准的复用，限 2–4 段（C26）的互斥短选项（README §10 C11） |
| CG-8 | 二级页头 `DS-PAGE-SECONDARY` 约 20 处手工拼装；入口行 `DS-HUB-ROW` 有两份（ResourceHub、Settings） | 约 20 个 feature 文件直接写 `.fcFont(.titleLarge)` 页头；`hubRow` 与 Settings `row` | **M2 Phase 0**：抽取共享 `FCPageHeader`（及入口行，如 M2 设置页用到），补组件测试；只迁移 M2 改动的页面。`DS-PAGE-HEADER`、`DS-HUB-ROW` 规格已起草（§4.7，2026-10-08，随 G7 review 审定） |
| CG-9 | 组件文件中没有任何 `#Preview` | `ios/FineCoachApp` 中搜索不到 `#Preview` | 规则而非一次性任务：新增或扩展组件时，在组件文件里加覆盖代表状态的 `#Preview`（只在 DEBUG 下编译，不新增 target），供 L3 查看组件时使用 |
| CG-10 | C′ 2b 的完整动作行和两处最近练过需要同一 anatomy | ExerciseLibrary、QuickCreateExerciseFlow | 本轮收敛为 `DS-LIST-ROW` 既有动作行变体 `FCExerciseLibraryRowLabel`，迁移仅这两处，保留既有样式；普通行和模板编辑器不变 |

**M2 影响（CG-1 / CG-8 为什么需要处理）**：M1 已验收不等于 M2 不碰这些代码。M2 spec（`specs/003-m2-personal-training-archive/spec.md`）明确要求：
- 学员详情新增「导出个人训练档案」入口（M2-FR-006）——要改 `StudentDetailView`，它的各区块和页头都是手工拼装；
- 首次启动改为「Coach 使用 / 导入个人训练档案」二选一（M2-FR-025，spec 自述改写 M1-A 行为）——要改 `OnboardingView`；
- 档案查看模式只读浏览训练记录、身体数据、趋势与个人最佳（M2-FR-030）——要么给 `HistoryListView`、`BodyDataListView`、`TrendsView` 等加只读形态（改 M1 文件），要么新写一套查看页面（会再复制一遍上面那些私有行和页头）。

两条路都会落在 CG-1 / CG-8 的手工拼装代码上；第二条路的跑偏风险最高，因为它会产生「看起来一样、实际各写一份」的第三、第四份行结构。所以在 Phase 0 先把行和页头收进共享组件，M2 页面只做拼装。M2 不涉及的 M1 页面（课包、日历、模板、备份等）不在本轮迁移，以免改动已验收界面却没有收益。

### Android 设计差异登记（AD-01～AD-06，roadmap §4）

编号 AD-01–AD-06 来自 specs 仓 `007-android-port/roadmap.md` §4「Android 设计差异」，登记的是 iOS 画稿表达不了的 Android 平台差异。它与上表 CG 编号、路线图评审门 G1–G7、Android 验收门禁 G0–G8 都不是一回事。功能页面不重画：iOS 已批准画稿直接作为 Android 目标，按 D 类执行（ADR-001 §7.4）。本节保留 roadmap 任务 AD-00 的 delta 登记，并承载 AD-01～03 已批准结论；AD-07 文档回写与资产定位见下文，三块导出已入库，路径/摘要见 screens.md。编号跳过 AD-07：roadmap §6 里 AD-07 已是「同步与导出」任务，所以 App Intents 快捷指令这条新差异（2026-11-03 负责人确认补充）从 AD-08 开始，roadmap §4 现已登记 AD-08。

通用约定：

- 类别按 roadmap §4 抄录，未按 §1.2 重判。AD-01、AD-03 保持 B 类；负责人已于 2026-11-10 批准画板，批准记录见各行，不重复发起设计审批。
- 画板都画在 Penpot「M1-B G5 Design」的「Android 差异」页，一个 AD 一块；负责人审过后，结论同一轮同步到 README、本文和 Penpot（§1.4、ADR-001 §7.4）。
- 「新增」只是候选。待画板审过后，在 §4 新增条目；在此之前不分配 `DS-*` ID，也不写代码。
- 行号为 2026-11-03 核对的 `ios/FineCoachApp` 与 `ios/FineCoachWidgets`，代码移动后以 grep 为准。

| ID | 差异（iOS 现状 → Android 目标） | 设计 delta 类别 | 受影响组件（复用 / 扩展 / 新增） | iOS 证据 | 受影响页面 | 需要的 Penpot 画板 | 状态 |
|---|---|---|---|---|---|---|---|
| AD-01 | 图标映射：SF Symbol → Material Symbols。负责人 2026-11-03 定：各平台用自己的系统图标，能找到对应的就用，风格有少量差异可以接受；`‹ › ✓` 仍是随包 Noto Sans SC 字形，两端一致，不在映射内 | B | `DS-SYMBOL`：扩展（`− + ▾` 已按 D12 接入 Material vector drawable，定位见 AD-07 表）；`DS-TITLE-ACTION`、`DS-HUB-ROW`、`DS-STATUS`、`DS-SAVE-STATUS`、`DS-LIST-ROW`、`DS-SET-ROW`、`DS-BOTTOM-SHEET`、`DS-ACTION-ROW`（destructive 图标）：复用，只换字形来源 | `DesignSystem/Components/FCSymbol.swift:40–47, 94`；`FCButton.swift:171, 199`；`FCHubRow.swift:123`；`FCStatusLabel.swift:117`；`FCSaveStatusView.swift:30`；`FCListRow.swift:294`（`star.fill`）；`FCSetRow.swift:255`（`pencil`）；`FCBottomSheet.swift:200`（`trash`）；`Features/ShareReport/ShareReportFlowView.swift:409`、`Features/ArchiveExport/ArchiveExclusionNote.swift:13`（`lock.fill`）；`Features/Insights/InsightRowView.swift:71, 135`（`bell.slash`）；`Features/ActiveSession/ActiveSessionView.swift:92, 506, 520, 527, 596`；`FineCoachWidgets/SessionLiveActivity.swift:28, 32`（`timer`）；`App/SystemEntryIntents.swift:46, 49, 52`（快捷指令图标 `calendar`、`figure.strengthtraining.traditional`、`play.circle`，由 AD-08 处理，不在 AD-01 对照板内）。画板 35 项已按宿主逐行转录核对，含 gearshape→settings、calendar→calendar_month；未筛选 SF 名为 line.3.horizontal.decrease.circle→filter_alt；详情与未接入项见 T031，不以源码推测补造映射 | 使用上述组件的全部页面（待核实：未逐页列出） | 是，一块图标对照板（SF Symbol 名 → Material Symbol 名，含尺寸；找不到对应的单独列出） | 已批准（负责人 2026-11-10；Penpot「M1-B G5 Design」→「Android 差异」页「AD-01 图标映射」画板，35 项映射以画板为准；Android 字重沿用已接入实现：标题栏 300，状态与保存 400–600，DS-SYMBOL 的 − + ▾ 600；实现回写 S1-D28：filter_alt（outlined/300，筛选后 FILL=1）、info_i（600）、list_alt（300）、edit/folder/check_circle FILL=1/star FILL=1（400）；± ▾ 600。映射表见 `android/docs/icon-mapping.md`） |
| AD-02 | 日期和时间选择：iOS `DatePicker`（图形式日历、时分滚轮）→ Material 3 选择器，用设计系统 token 着色 | B | 无现有组件：选择器本身是系统控件，`DS-*` 索引里没有对应项；展开行复用 `DS-LABEL-VALUE-ROW`（见 CG-5 的 `editorRow`），颜色用 `DS-BASE` token。批准选择器规则见本行及 README §15.6；不新建 DS ID | `Features/CoursePackages/CoursePackageEditorView.swift:161, 183`（`displayedComponents: .date`，图形式）；`Features/Appointments/AppointmentEditorView.swift:472, 485, 681`（日期、时间、重复截止日） | `SCR-PACKAGE-EDIT`、`SCR-APPOINTMENT-NEW`（`SCR-APPOINTMENT-EDIT-SCOPE` 同一视图文件，待核实是否含选择器） | 是 | 已批准（负责人 2026-11-10；「AD-02 日期和时间选择」画板：日期在行下页内展开、再点收起，不用 M3 弹窗；时间用 M3 时间选择弹窗，24 小时表盘，左下键盘图标切换直接输入；重复截止日早于开始日期的日子灰显 text.disabled；选中 action.primary 底白字，今天 1pt 圆环，圆角 radius.lg 16，星期从「日」开始） |
| AD-03 | 操作面板：iOS `.confirmationDialog`（动作移入分区选择）→ 现有 `DS-BOTTOM-SHEET` | B | `DS-BOTTOM-SHEET`：复用（批准选项为纯文字与行尾 ✓，不加 folder 图标）；`DS-ACTION-ROW`：复用；`DS-CONFIRM-DIALOG` 不受影响（已是自绘组件，不用系统 `.confirmationDialog`） | `Features/ActiveSession/ActiveSessionView.swift:249`；`Features/Templates/TemplateEditorView.swift:272`（两处都是「移入分区」选择） | `SCR-SESSION-SECTION`、`SCR-TEMPLATE-SECTION`（均为「iOS 现有实现 + 组件规格」，无画稿） | 是 | 已批准（负责人 2026-11-10；「AD-03 操作面板」画板：当前所在分区行尾显示 ✓（15/600 action.primary）；选项行纯文字，不加 folder 图标；点遮罩或下拉即取消） |
| AD-04 | 应用图标：iOS 单张 1024 方图（light / dark / tinted）→ Android 自适应图标的前景、背景、单色层 | B | 无现有组件：应用图标是资产（README §9.2），不是 `DS-*` 组件；前景、背景、单色层的拆法属于新增资产规格，已写入 README §9.2 | `design/design-system/assets/app-icon-{light,dark,tinted}.png`；`ios/FineCoachApp/Resources/Assets.xcassets/AppIcon.appiconset/Contents.json` | 无 `screens.md` 行（图标不属于页面）；README §9.2 | 是（阶段 D 另需一块新画板；现有画板不改） | 已定，未实施（负责人 2026-11-10 讨论后逐项决定，规格见 README §9.2「Android 自适应图标」）。① 构图：「D，R-03 前先用 B」——阶段 B 为背景层纯色、原图缩到 72dp 放前景层；阶段 D 为 Android 专用构图（透明底前景，道具收进中心 66dp 圆内），由负责人出图，新画板审过后替换 B，时点为「上架 Google Play 之前」。② 单色层：「R-03 前不提供单色层，推后到 D 出图时决定」。③ 「Android 只用 light 版，dark 与 tinted 不用」。④ 资产清单与分工：「同意」（五档密度 PNG 由脚本从 `design/` 母版生成；minSdk 31，不做旧版回退图与 `roundIcon`）。此前记录：负责人同日先对画板答复「通过」后撤回，原因是方形图标转自适应图标需要慎重考虑。现有画板方案 B 的说明「圆形遮罩只裁掉四角的米色底」不准确，以 README §9.2 为准。R-03 侧载前须完成阶段 B 的实施） |
| AD-05 | 小组件：Android 小组件尺寸与 iOS 不同，F-a 画稿按 Android 尺寸重排；隐私规则不变（README §10 C28） | B | 无现有组件：小组件是 feature 专有 `SE-*`（anatomy 见 `design/system-entry/implementation-map.md` §2，README §1.13），不在 §3 索引。是否提升为共享组件：不在此判断 | `FineCoachWidgets/TodayWidget.swift`；`FineCoachWidgets/FineCoachWidgetsBundle.swift` | `SCR-WIDGET-LOCK-RECT`、`SCR-WIDGET-LOCK-INLINE`、`SCR-WIDGET-STANDBY`、`SCR-WIDGET-HOME-SMALL`、`SCR-WIDGET-HOME-MEDIUM`、`SCR-WIDGET-STATE-EMPTY`、`SCR-WIDGET-STATE-FINISHED`、`SCR-WIDGET-STATE-PLACEHOLDER`（iOS 形态）。Android 提供可调尺寸主屏与锁屏小组件（`home_screen|keyguard`）：主屏为 `SCR-WIDGET-HOME-SMALL`、`SCR-WIDGET-HOME-MEDIUM` 及空态、都上完、占位三态；锁屏小组件区自动走无学员名的「锁屏区降级」变体 | 是：AD-05 `94d4cae4-56a3-80cd-8009-0bade5e107eb`（「Android 差异」页） | 已批准（负责人 2026-12-04 S5-D02；2026-12-10 修订开放 `keyguard`）：小号目标 2×2、中号目标 4×2，可调尺寸；颜色同 iOS 主屏小组件（`action.primary` / `action.on` / `text.onActionSecondary` / `surface.dividerOnAction`）；圆角跟随系统 `system_app_widget_background_radius`，内边距 16；字体用系统 sans-serif（S5-0 V1 核实 Glance 加载不了随包 Noto Sans SC，按已批准退路）；标签与时间字重 700 代替 iOS 600（S5-D04，Glance 无 600）、中号时间 15（`callout`，S5-D06）；学员名只在主屏（`WIDGET_CATEGORY_HOME_SCREEN`），放进锁屏小组件区或读不到宿主类别时小号去名字行、中号只留时间（README §15.7） |
| AD-06 | Live Activity 对应物：Android 持续通知或 Android 16 Live Updates（ADR-001 Q5，S5 再定） | A | 无现有组件：Live Activity 是 feature 专有 `SE-ACTIVITY`（`design/system-entry/implementation-map.md` §2），不在 §3 索引。Android 形态由负责人 2026-12-04 定为持续通知 + API 36+ Live Updates 提升（S5-D02） | `FineCoachWidgets/SessionLiveActivity.swift`（含 `timer` 图标 :28, :32） | `SCR-LIVE-ACTIVITY-LOCK`、`SCR-LIVE-ACTIVITY-ISLAND-MINIMAL`、`SCR-LIVE-ACTIVITY-ISLAND-EXPANDED`、`SCR-LIVE-ACTIVITY-ISLAND-COMPACT`、`SCR-LIVE-ACTIVITY-STATE-UNCONFIRMED`、`SCR-LIVE-ACTIVITY-STATE-TRAINING`、`SCR-LIVE-ACTIVITY-STATE-REST`、`SCR-LIVE-ACTIVITY-STATE-OVERDUE`（iOS 形态）。Android 为系统模板持续通知，API 36+ 请求 Live Updates 提升，不画像素 | 是：AD-06 `94d4cae4-56a3-80cd-8009-0baee0dfc209`（「Android 差异」页） | 已批准（负责人 2026-12-04，S5-D02，含设置说明改写稿）：标题 = 动作名，正文 = 次行，头部为应用名 · 「已超时」（setSubText）· 系统计时；小图标 Material `timer`（补入 AD-01 映射）；锁屏公开版本「训练中」+ 计时；状态栏胶囊休息中计时、不在休息「N 组」、已超时「已超时」、未确认只有图标；设置区段「小组件与训练通知」（README §15.7） |
| AD-08 | App Intents 快捷指令：iOS App Shortcuts（Siri 与快捷指令 App 里的「今日」「开始训练」「继续训练」三项）→ Android 启动器 App Shortcuts（长按应用图标出现的静态或动态快捷方式）。Google Assistant App Actions 依赖 Assistant 和网络，不在范围内 | B | 无现有组件：快捷方式图标和文案是系统入口资产，不在 §3 索引，`design/system-entry/implementation-map.md` §2 也没有对应 `SE-*`。图标与 AD-01（图标映射）有关联：三个图标在 AD-01 里不含，由本条画板单独定；与 AD-04（自适应图标）有关联：快捷方式图标圆底沿用 AD-04 方案 B 背景色。不登记新的 `SE-*`（S5-D02） | `ios/FineCoachApp/App/SystemEntryIntents.swift:4–55`（`TodayIntent`、`StartTrainingIntent`、`ContinueTrainingIntent`，均 `openAppWhenRun`、`requiresAuthentication`）；`:46, 49, 52`（`AppShortcutsProvider` 中三项及图标）；文案资源 `ios/FineCoachApp/Resources/AppShortcuts.xcstrings` | `SCR-SHORTCUT-TODAY`、`SCR-SHORTCUT-START`、`SCR-SHORTCUT-CONTINUE`（`screens.md` 记为系统界面） | 是：AD-08 `94d4cae4-56a3-80cd-8009-0baf42aa44f2`（「Android 差异」页） | 已批准（负责人 2026-12-04，S5-D02）：三项静态快捷方式，顺序与文案同 iOS；图标 48dp 圆底 #F8F0E3（同 AD-04 方案 B 背景层）+ 24dp `action.primary` 字形，calendar → `calendar_month`（复用）、figure.strengthtraining.traditional → `fitness_center`、play.circle → `play_circle`（新增，按 AD-01 随包做法补资产清单）；不登记新的 `SE-*`；不做动态或固定快捷方式（README §15.7） |
| AD-09 | 训练记录组值：iOS lineLimit(1) + minimumScaleFactor(0.8)，缩到 0.8 仍放不下就截断 → Android 先缩到 token 字号的 0.8，再换行；数字与单位、× 与次数各自不拆开，任何字号都不省略、不裁切。负责人 2026-11-12，S1-D86 | D | 会话详情组值格（feature-owned，不新增 DS ID）：复用 callout / caption | ios/FineCoachApp/Features/ShareReport/ShareReportCardView.swift:246–250 | SCR-SESSION-DETAIL | 否（规则差异，无画板） | 已批准（负责人 2026-11-12，S1-D86） |
| AD-10 | 键盘上方「完成」整行两端保留；Android 同时保留 IME Done。移除输入时的结束训练与休息计时，整行点击收键盘并清焦点 | B | `DS-KEYBOARD-ACCESSORY-ROW`：最小 44 高、`surface.page` 底、顶 1 `surface.divider`，右距 `space.4` 的 `headline` 17/600 `action.primary`「完成」；无按钮外形，整行可点 | FIX-01 决策 | 训练中组编辑 | FIX-01a `051bd336-66e5-801f-8009-01fdec85a2ad` | 负责人 2026-11-26 批准，两端保留；FIX-01-D01 登记编号 |
| AD-11 | 系统文件与分享的取消、返回，被动打开档案：iOS 文件选择器 / 分享面板的结果 → Android SAF 与系统分享面板。导出取消不显示结果、成功「已交给系统文件」；恢复选择器取消不提示，错类型文件就地失败「这不是精练教练备份文件，当前数据未改变。」（新文案）；分享面板选中「已交给系统分享」、返回「未发送 · 重试」；档案导出四态；被动打开 `.fcarchive` 按安装态分流 | B | 复用 S4 · 38 / 29 / M2-11 画板上的现有组件，不新增 DS ID | S4 spec §3、Q2、Q3、FR-003/006/008/010 | 备份与恢复、分享预览、查看模式首页 | AD-11 `051bd336-66e5-801f-8009-05d949d17ba0`（「Android 差异」页） | 负责人 2026-11-29 批准（S4-D03），含新文案 |

分类备注：

- AD-04：不是 `DS-*` 组件，§1.3 的复用 / 扩展 / 新增不适用；产物是 README §9.2 的 Android 资产规格。

roadmap §4 的其他差异（系统壳分类以 S0 spec D09 批准结论为准，不沿用旧 C 类表述）：

- 系统栏、全面屏、手势返回：D09 已批准按 ADR A/B，在 Penpot 经负责人审；不能直接当作已批准 C 类。安全 Insets、系统返回与 `DS-PAGE-HEADER` 的 `‹` 共用 callback 的实现合同见 §8.4；真实系统栏/手势效果仍待负责人核实。
- 字体（C 类，S1 核心页走查）：正文与 `‹ › ✓` 都用随包 Noto Sans SC（ADR-001 §7.2，负责人 2026-11-03 确认），token 数值不变，只是渲染引擎不同；由 L3 走查看一次，不画板。
- 趋势图（D 类，S3）：Swift Charts → Compose Canvas，目标是现有画稿；iOS 位置 `Features/Trends/TrendLineChart.swift`、`Features/Trends/TrendsView.swift`。已批准的 S3-D22/D23 B 类扩展 anatomy 见下方「S3 趋势图 anatomy 扩展」。
- 左滑操作（D 类，S1）：Compose 没有现成控件，按本文 §4.8 自绘；iOS 位置见 §4.8，不重新设计。
  - Android SessionSwipeRow：默认字号 tile 宽保持分区删除 112、移入分区 84、删除 76；大字号宽度取默认宽与单行内容 intrinsic width（含图标、间距及水平 padding）的较大值，reveal 距离跟随实测总宽；删除分区视觉 pill 高 36，外层点击区至少 44（自动：`SessionSwipeRowTests`）。

文件选择、分享面板、通知外观是系统界面，不设计，通知文案与 iOS 一致（roadmap §4 末行）。

### AD-07 资产定位（T031，2026-11-10）

AD-01 的 35 项完整逐行对照、三类状态与名称差异清单见 [Android 图标映射](../../android/docs/icon-mapping.md#AD-01-画板-35-项逐行对照)。权威输入为宿主 `.handoff/design/AD-01-board-rows.md`，来自负责人导出的批准 PNG；此前 19 资产 + 17 源码观察项不是画板范围，已由该 35 行表取代。35 个唯一 SF Symbol 中 18 项已接入且 Material 名称/填充一致，0 项 Material 名称不一致，17 项尚未接入且所属页面不在 S1；18 个独立 drawable 覆盖已接入项（plus 两处用途共用 add）。现有额外资产 grid_view 不在本板，未混入计数。

画板未筛选图标的 SF 名为 `line.3.horizontal.decrease.circle → filter_alt`；现有 provenance.iosSymbol 登记为 `line.3.horizontal.decrease`，这是 SF 别名登记差异，实际 Material 名称/填充一致。`gearshape → settings`、`calendar → calendar_month` 已核对，`chart.xyaxis.line → show_chart` 未接入留 S3。未修改 provenance 或资产，不补造缺失项。D12 继续为按需 SVG→vector drawable + Apache 2.0 署名；来源和许可见 [资产说明](../../android/design-assets/README.md)。

画板「不在本板」四条照录见 T031；`‹ › ✓` 随包 Noto Sans SC 字形来源不变，timer 属 AD-06，三个快捷指令图标属 AD-08，equipment-* 为自有共用 SVG。三张 2 倍 PNG 已入库（2026-11-10，负责人导出），路径/摘要见 screens.md 与 T031。

## 6. Feature 实施映射（每个里程碑一份）

从 M2 开始，每个里程碑在它的高保真目录中维护一份 `implementation-map.md`（例如 `design/m2-hifi/implementation-map.md`），只写该 feature 自己的内容：

1. 本里程碑的设计来源：画板编号、Penpot 快照、导出图路径。
2. 页面 → 组件清单：每个页面由哪些 `DS-*` 组件按什么顺序组成；列出复用 / 扩展 / 新增的分类。
3. feature 专有组件的 anatomy（格式同 §4）。
4. 每个页面的代表状态（默认、空、错误、长文本、字号放大），以及每个状态由哪个组件负责呈现。
5. 核心页面清单（L3 触发条件 3）及其理由。
6. 执行记录（§1.5）和验证结果。

实施映射不复制 README 的数值，也不复制本文的共享 anatomy；需要时用 ID 引用。

新画板在 Penpot 中绘制时，组件图层按 README §1.3 的方式标注（图层名「DS-xxx · 部件」，shared plugin data `finecoach.component` / `part`），feature 专有组件用实施映射中的 ID。这样 Agent 读取 Penpot 时可以直接按 ID 找到对应的组件规格。

## 7. 分发准备 D6「关于」页组合（README §10 C33）

产品负责人 2026-11-02 已批准类别 B：设置「关于」由 informational 改为 action，保留版本副标题并增加 disclosure；移除旧的不可点用法。复用 DS-PAGE-HEADER、DS-LABEL-VALUE-ROW、DS-HUB-ROW、DS-SECTION 与 FCListRowDivider，不扩展组件、不加 token。
页面顺序：页头「关于」与行内返回 → 版本标签值行 →「动作资料来源」与按动作数降序的来源信息行（来源名 · N 条 · 规范化并去重的许可）→ caption/textSecondary 翻译说明 → 三个固定外链入口 →「字体」与 Noto Sans SC 许可信息行。来源读取失败时以 caption 显示不可用说明，不显示伪造统计。Penpot 回填待做。

入口与布局清单（代码路径相对 ios/FineCoachApp）：

```text
设置 → 关于 → settings.about → 否 → FCHubRow（Features/Settings/SettingsView.swift）
关于 → ‹ 返回 → about.back → 否 → FCPageHeader 与外层满宽 VStack（Features/Settings/CoachAboutView.swift）
关于 → 逐条来源（provenance.json） → about.provenance → 否 → FCHubRow（Features/Settings/CoachAboutView.swift）
关于 → CC BY-SA 4.0 → about.ccBySA4 → 否 → FCHubRow（Features/Settings/CoachAboutView.swift）
关于 → CC BY-SA 3.0 → about.ccBySA3 → 否 → FCHubRow（Features/Settings/CoachAboutView.swift）
```

## 8. Android S0 roster（T015/T016，2026-11-05）

本节只增加 Android 映射，不改 §1～§7/iOS anatomy。依据 S0 spec D07（负责人 2026-11-03 按建议批准）、D09、D12。2026-11-05 快进时曾推迟 AD-07/G3/G4/截图；该执行范围已由 2026-11-10 S0 恢复清单取代。AD-01～03 已批准，T031 文档本轮同步，三块 PNG 已入库（2026-11-10，负责人导出）；G3/G4 工具结果记录在私有规格仓的 S0 证据中（T017、T018）。以下是实现合同，不是视觉验收记录。

### 8.1 范围、来源与变化

| 位置 | 当前 | 目标 | 理由 | 处理 |
|---|---|---|---|---|
| §3 共享组件 | iOS anatomy 与源码 | D07 22 个 ID 的 Compose 映射 | 复用既有设计 | 保留 iOS，新增 Android 实现；一般组件 C 类移植/复用，差异如下 |
| DS-SYMBOL / AD-01 | SF Symbols 与随包字形 | 按需 Material Symbols SVG→vector drawable；Painter 注入 | D12 | B 类平台映射，资产已接入并登记 provenance；不新增图标库 |
| DS-BOTTOM-SHEET / AD-03 | 自绘 iOS 面板 | Material3 ModalBottomSheet | 本轮授权的平台对应物 | B 类；保留 token 遮罩、标题/内容层级，拖拽/关闭采用平台实现 |
| 日期选择 / AD-02 | 系统 DatePicker | 日期页内展开/收起；时间 M3 24h 表盘弹窗、键盘切换；重复截止日灰显早于开始日期的日期 | 2026-11-10 批准画板 | B 类；复用 LABEL-VALUE-ROW，不新增 DS ID；旧 DatePickerDialog 样例不代表批准目标 |
| 系统栏、edge-to-edge、返回 | ADR §7.2 A/B；roadmap 旧 C 分类冲突 | 安全 Insets 与统一 back callback | D09 | A/B，未登记为已批准 C 类；延后负责人走查 |
| T014/T031、截图/G3/G4 | 快进时推迟 | 恢复执行 | S1-D25 / S1-D32 | T014 已批准；T031 文档与 35 项对照已同步、三块负责人导出已入库；G3/G4 自测结果见任务报告；截图基线仅负责人维护 |

代码列均相对 `android/app/src/main/java/com/ignacioli/finecoach/designsystem/`；iOS 列均相对 `ios/FineCoachApp/DesignSystem/`。原 S0 状态 key 用于 G2（66 例保持）；新增 S1 key 用于独立 `S1CatalogEntries`。不变量 ID 对应 `ComponentContractTests` 或 `S1ComponentTests` 同名 test method（BASE 由 catalog source/token 检查补充）。L3 为尚待负责人统一走查的项目。

<!-- android-roster-start -->
| ID | Kotlin 类型 | 文件 | 代表状态 key | iOS 源码 | G2 不变量 ID | L3 / Material 差异 |
|---|---|---|---|---|---|---|
| DS-BASE | FineCoachTheme | FineCoachTheme.kt | tokens | Tokens.swift;Typography.swift | tokenUsage | 字体行盒/缩放，沿用 G1 限制 |
| DS-BUTTON | FcButton;FcSecondaryButton;FcLinkButton | FcControls.kt | default;disabled;secondary;link | Components/FCButton.swift | buttons | 按下 token、长文/大字；无 opacity 压暗 |
| DS-TITLE-ACTION | FcTitleIconButton;FcTitleAddButton | FcControls.kt | icon;add | Components/FCButton.swift | titleActions | Painter 注入，图标已接入，待负责人走查 |
| DS-SEGMENTED | FcSegmentedSwitch | FcControls.kt | first;last | Components/FCSegmentedSwitch.swift | segmented | 单选布局/大字 |
| DS-CHIP | FcFilterChip;FcBodyPartChip;FcBodyPartPicker | FcControls.kt | off;on;body | Components/FCChip.swift;Components/FCBodyPartChip.swift | chips | FlowRow 换行与视觉行距 |
| DS-TOGGLE | FcToggle | FcControls.kt | off;on;disabled | Components/FCToggleStyle.swift | toggle | Compose toggleable Switch 语义；保留 iOS 轨道尺寸 |
| DS-STEPPER | FcStepper;FcStepperField | FcControls.kt | lower;upper;field | Components/FCStepper.swift | steppers | 字号放大/键盘；图标 Painter 注入 |
| DS-TEXT-FIELD | FcTextField;FcSearchField | FcControls.kt | empty;secure;search | Components/FCTextField.swift | fields | 焦点/软键盘/长文 |
| DS-LIST-ROW | FcListRow;FcListGroupRow;FcListRowDivider;FcAppointmentRow | FcRows.kt;FcAppointmentRow.kt | plain;action;selected;unavailable;group | Components/FCListRow.swift | listRows | 子行缩进/大字；组状态由子项推导；FcAppointmentRow 为 Today/Calendar 的组合变体 |
| DS-SECTION | FcSectionLabel;FcGroupEntryRow | FcRows.kt | label;entry | Components/FCListRow.swift | sections | 区块阅读层级 |
| DS-LABEL-VALUE-ROW | FcLabelValueRow;FcLabelValueText | FcRows.kt | text;slot;action | Components/FCListRow.swift | labelValue | 标签列/大字；AD-02 日期在行下页内展开/收起；时间用 M3 24h 表盘弹窗及键盘切换（§5、README §15.6） |
| DS-PAGE-HEADER | FcPageHeader | FcRows.kt | back;trailing | Components/FCPageHeader.swift | pageHeader | 基线/标题折行；返回 A/B 见 §8.4 |
| DS-HUB-ROW | FcHubRow | FcRows.kt | action;info;unavailable | Components/FCHubRow.swift | hubRows | Painter 注入；标题与原因合并读取 |
| DS-INLINE-RESULT | FcInlineResult | FcFeedback.kt | failure;success;info | Components/FCInlineResult.swift | inlineResult | 重试独立可访问/大字 |
| DS-ACTION-ROW | FcActionRow | FcRows.kt | normal;destructive;disabled | Components/FCListRow.swift | actionRows | 危险文案+可选 Painter，不靠颜色；确认由调用方发起 |
| DS-UNDO-ROW | FcUndoRow | FcRows.kt | visible | Components/FCUndoRow.swift | undoRow | 原位置恢复/窗口由未来业务 owner 实现，不在 DS 创建计时器 |
| DS-BOTTOM-SHEET | FcBottomSheet | FcFeedback.kt | open | Components/FCBottomSheet.swift | bottomSheet | M3 ModalBottomSheet；拖拽/返回关闭/隐私遮罩待设备走查；Android 可选 skipPartiallyExpanded，长内容面板使用；iOS 面板本来无半展开态 |
| DS-CONFIRM-DIALOG | FcConfirmationDialog | FcFeedback.kt | open;long | Components/FCConfirmationDialog.swift | confirmation | 自绘 Dialog；大字堆叠、滚动、取消/确认位置 |
| DS-STATUS | FcStatus;FcStatusLabel;FcStatusBadge | FcFeedback.kt | overdue;conflict;coursePackageInvalid;notComparable;permissionDenied | Components/FCStatusLabel.swift | status | 五态文字+徽标，装饰字形隐藏 |
| DS-SAVE-STATUS | FcSaveState;FcSaveStatusView | FcFeedback.kt | saving;saved;failed | Components/FCSaveStatusView.swift | saveStatus | Painter 注入；真实 Painter 注入，待负责人走查 |
| DS-AVATAR | FcAvatar | FcFeedback.kt | initial | Components/FCAvatar.swift | avatar | 首字与圆形裁切，装饰性 |
| DS-SYMBOL | FcSymbol;FcGlyph;FcAssetSymbol | FcControls.kt | pageBack;back;forward;check;checkOnFill;minus;plus;collapse | Components/FCSymbol.swift | symbols | 字形仅 ‹ › ✓；其余 Painter，19 个 Material Symbols drawable 已接入（§8.3），待 L3 走查 |
| DS-HINT-BAR | FcHintBar | FcHintBar.kt | info;continue | Components/FCHintBar.swift | hintBar | 提示与训练中条同一组件；整条可点。单行，不改其他 DS |
| DS-HERO-CARD | FcHeroCard | FcHeroCard.kt | single | Components/FCHeroCard.swift | heroCard | 单行默认不变；多行 `FcMultiHeroCard` 是已实现的变体，见 651-655 |
| DS-AMBIENT-SCENE | FcAmbientScene | FcAmbientScene.kt | today;calendar | Components/FCAmbientEmptyScene.swift | ambientScene | C 类迁移；四层与暂停逻辑复用，未做人工视觉验收 |
| DS-SET-ROW | FcSetRow | FcSetRow.kt | draft;pending;completed;disabled;undo | Components/FCSetRow.swift | setRow | C 类正式登记；G2 计数保持，新增检查在 S1ComponentTests。Android 可见步距 38dp（P0-a2），44dp 点击区以各自可见图形为中心向外扩展（编辑按钮上下各 3dp；圆圈比行中心低 3dp，点击区为行顶至向下 44dp，伸进下一行 6dp），相邻行重叠带内归下一行，依据 S1-D38（2026-11-10 更正表述）；iOS 行高 ≥44 为已知两端差异 |
| DS-EQUIPMENT-ICON | FcEquipmentIcon;FcEquipmentIconView;FcEquipmentIconForExercise | FcEquipmentIcon.kt | barbell;bike;bodyweight;cable_crossover;cable_machine;dumbbell;hack_squat;hip_adduction;jump_rope;kettlebell;leg_extension;pec_deck;plate_loaded;pull_up_bar;resistance_band;rowing_machine;shoulder_press;smith_machine;suspension_trainer;tbar_row;treadmill | Components/FCEquipmentIcon.swift | equipmentIcons | C 类产品自有 21 SVG，路径/圆头描边保留；未人工视觉验收 |
| DS-PAGE-PRIMARY | FcPagePrimary | FcPages.kt | coach;viewer | Components/FCPageHeader.swift | primaryPage | C 类组合；display 标题（+日期）→分段，调用方提供入口 |
| DS-PAGE-SECONDARY | FcPageSecondary | FcPages.kt | back;bottom | Components/FCPageHeader.swift | secondaryPage | C 类组合；FcPlatformShell 唯一 Insets 与返回 owner |
| DS-EMPTY-STATE | FcEmptyState | FcPages.kt | static;ambient | Components/FCAmbientEmptyScene.swift | emptyState | C 类组合；静态与 C30 动画空态，底部主按钮 |
| DS-LAUNCH | FcLaunch | FcPages.kt | white | ../Resources/LaunchScreen.storyboard | launch | D 类 C31：纯白系统启动与 Compose 加载面，无图无字无过场；iOS 实际依据 LaunchScreen.storyboard |
| DS-CALENDAR-DAY | FcCalendarDayCell | FcCalendarDayCell.kt | plain;selected;scheduled | Components/FCCalendarDayCell.swift | calendarDays | S2 已实现；日期格最小 touch、状态说明、选中日隐藏有课点 |
| DS-KEYBOARD-ACCESSORY-ROW | FcKeyboardAccessoryRow | FcKeyboardAccessoryRow.kt | done | Components/FCButton.swift | keyboardAccessoryRow | AD-10：保留 IME Done；仅组输入聚焦且 IME 可见时显示；native IME 贴合与大字待负责人走查 |
| DS-BODY-DIAGRAM | FcBodyDiagram | FcBodyDiagram.kt | primary-secondary;primary-only | Components/FCBodyDiagram.swift | bodyDiagram | S4-D03 方案 A；组件两态与核心屏 29 待负责人走查 |
<!-- android-roster-end -->

### 8.2 D07 延期表

S0 恢复第 3 步已将 S1 目标移至 §8.1；HERO/HINT 已有映射，本轮补正式合同。以下仅保留实际存在的 S2+ 两项，不补造第三项；均不实施、不计 S0 G2 完成。

<!-- android-deferred-start -->
| ID | 目标切片 | 批准来源 / 原因 |
|---|---|---|
<!-- android-deferred-end -->

### 8.3 Android anatomy 与 G2 边界

沿用 §4 部件顺序、颜色、字号、disabled/selection/accessibility 合同。`FcComponentMetrics` 仅将 §4 与 README §6/§8 已有几何表示为生成 spacing token 的算式（44=32+12、52=32+16+4、48=32+16、1.5=12/8 等）；不是新设计值或新的 token 源。禁止裸 Color/sp/dp（零 dp 除外）；G2 扫描 main designsystem 与 debug catalog，实际 pressed 配色由交互测试核验。

- touch：所有交互目标至少 44×44；视觉 chip 28/30、toggle 44×26、搜索视觉 40 保留，外层点击区补足。满宽按钮、输入框、rows 与父内容容器等宽。
- state：disabled 不触发 callback；segmented 单选；组选择状态只能由 children 推导；Stepper 整数 ±1 并 clamp，FIELD 将步长/解析交回调用方；自定义 accessibility action 提供调节。撤销不自带业务计时、持久化或假造完成状态。
- semantics：heading、selected、Switch、密码遮蔽、强制非空 icon label；无交互行合并读取；徽标/头像/图标默认装饰性；重试单独可访问。每个新入口有 testTag 和可见控件，entry/layout map 记录在私有规格仓的 S0 证据中。
- overlays：Dialog 采用既有 300 宽/80% 可滚动说明、大字纵排，token scrim；ModalBottomSheet 接管平台 drag/back/dismiss，token scrim/圆角/内容 padding；独立窗口注册 T009 privacyCover，不以壳窗口覆盖等同已保护弹层。
- AD-02：日期在值行下页内展开、再次点击收起；时间采用 M3 时间弹窗、24h 表盘及键盘切换；重复截止日早于开始日期的日子灰显。具体 token 规则见 §5 批准行、README §15.6。既有 catalog 的 DatePickerDialog 是快进时样例，不能作为批准目标；本轮只同步文档，不改 Kotlin。
- icon：`android/design-assets/material-symbols-manifest.txt` 的 19 项已接入（源码/输出 digest、权重、commit 见 provenance JSON）；完整 Apache-2.0 LICENSE/NOTICE 已归档并随 APK 打包。catalog 通过 painterResource 注入真实 vector，不含占位 Painter。无图标库依赖；视觉验收仍待负责人走查。

### 8.4 平台壳（D09：A/B，待负责人走查）

`FcPlatformShell` 在 Activity 已启用 edge-to-edge 的前提下，以 surface.page 绘制全屏背景，仅内容消费 safeDrawing Insets；不写死状态栏/导航栏高度，不吞系统手势。`BackHandler` 与 DS-PAGE-HEADER 的 `‹` 调用同一 onBack；catalog 只维护样例导航，不新增产品路由。系统栏图标明暗沿用 Activity `enableEdgeToEdge` 默认平台策略，尚待负责人核实。PlatformShellTests 注入确定 Insets，验证内容边界与返回 dispatcher/header 一致；JVM 不能证明真实系统手势动画、OEM 系统栏或缩略图。

### 8.5 2026-11-05 历史执行记录（范围已由 S0 恢复清单取代）

分类与依据：一般组件 C 类映射/复用 §4 iOS anatomy；AD-01/02/03 B 类平台差异、系统壳 ADR A/B；2026-11-05 授权先实现并统一走查。
范围：D07 22 个 ID + debug catalog；11 个 ID 延期；不改 iOS，不建功能页，不回写 Penpot。
设计决定：复用生成 token 与随包字体；Material Sheet/DatePicker 按本轮指令；Material Symbols 资产已接入，视觉验收仍未取证。
实现与检查：G2 对应本节 roster 与测试方法，entry/layout map 记录在私有规格仓的 S0 证据中；按指令不运行 Gradle/模拟器/xcodebuild；不做 G3/G4/截图。
结果：实现待宿主编译/G1/G2 验证与 cursor-agent 复核；L3 统一走查未取证；不得据此勾选只读 tasks 或宣布 T016 验收通过。

2026-11-06 接入差异：移除 catalog 空 Painter/「图标待接入」占位与边框，目标为 D12 的 13 个宿主提供 SVG→vector；保留所有原 testTag，追加三个标题图标样例入口（entry/layout map 在私有规格仓的 S0 证据中）。LICENSE/NOTICE 精确路径+digest 纳入隐私策略；未新增产品许可页面、依赖或设计值。未运行 Gradle；宿主 toggleable 编译失败仍保留为历史 FAIL，修复后运行证据待取。

### S1 T013a Android DS-SET-ROW 对照（C 类，iOS anatomy 不变）

| ID | Compose | 部件与状态 | 合同 |
|---|---|---|---|
| DS-SET-ROW | FcSetRow / FcSetRow.kt | 44 触控区的状态入口 → 第 N 组 → 数值 → 状态 → 编辑；draft/pending/completed；操作菜单承载复制/删除 | 满宽、确认/编辑可见可点、禁用时不写入；ComponentContractTests.setRow |

### S1 T016 Android 多人 hero 对照（C 类，复用 W08-a anatomy）

| ID | Compose | 部件与状态 | 合同 |
|---|---|---|---|
| DS-HERO-CARD | FcMultiHeroCard / FcHeroCard.kt | 一个进行中 N 徽标，每名学员一行44触控区，姓名/重点→时长→继续，行间divider；0条不展示 | 满宽、每行独立点击且稳定ID、开始时间排序由Today提供；ComponentContractTests.multiHeroCard。原 FcHeroCard 默认不变；S0截图目录不变 |

### S0 恢复第 3 步（2026-11-10）

S1 的九项按 §4 anatomy 正式落地：HERO/HINT 既有实现保留，SET 正式登记，AMBIENT 迁移，其余见 §8.1。G2 固定计数 27/66/6/5 不变，新不变量在 `S1ComponentTests`、`S1ComponentAssetTests`、`S1CatalogStateTests`。差异与五行执行记录在私有规格仓的 S1 证据中（S0-step3-components）。

### P4 D2b Android drift repair（2026-11-12）

D 类，复用 DS-PAGE-HEADER / DS-TEXT-FIELD / DS-CHIP / DS-SECTION / DS-LIST-ROW。
FcListRow 增加显式 exerciseLibrary 变体，对应本文件 C′2b 的 space.4 横向、space.3 上下间距；默认普通行不变。既有组件增加可选的 visual modifier / tag，挂在真实图形上，点击区 tag 保留。只动作库开启，picker 保留当前组合。
差异：FcListRow 动作库间距 12/8 → 16/12，修复 anatomy 偏差；不可观测的 glyph / chip / field / icon → 可选视觉 tag，不改变交互；其余消费者默认值保留。S1-D46 的行高及绳索 caption 由 map 登记；其余画板冲突仍待决定。

P4 round 2 drift repair：Search 可见框固定 40dp，由外层 ≥44dp editor 在上下向外扩展 hit area；动作库 search-row 的 gap 使用 space.1，使可见框为 310dp，filter 保留 44dp 点击区。FcSectionLabel 保留满宽外层，调用方 tag 和 heading 移到实际文字；删除文字自身 fillMaxWidth。目标仍是批准的 D2b，不修改 token、Penpot 或 baseline。

P4 round 3（S1-D50）：Android FcPageHeader 删除顶部 space.2，直接位于 status inset 下；非 body FcFilterChip 删除44dp最小布局，visual/layout均为文字+2×space.3、高30，触区由Compose向外补到48dp。动作库横向chip row从358dp裁剪容器→390dp edge-to-edge，首尾space.4，搜索与列表仍space.4内边距。body chip与iOS不变；无新视觉决定。ComponentContractTests验证框外tap和layout/touch分离；P4ExerciseLibraryTests验证390dp row与358dp列表；完整结果与未解决的页面组合差异见r3执行记录/报告。

P4 round 4（S1-D51）：动作库 header→search→chips→section 使用 space.4；section label→rows 与 search HStack 使用 space.2，水平 space.4、chips edge-to-edge。Android DS-PAGE-HEADER Back layout 宽 space.4、字形 leading 对齐并与标题首行 baseline 对齐，Compose 扩展点击区≥44，不占 layout；trailing 以 token line box 与标题首行 centerY 对齐，点击区向外扩展。移除 Back/trailing 44dp 布局占位，不新增 offset；行 › 的 glyph advance 右缘等于内容右缘，board 文字框应跟随真实 advance。Penpot 由 dispatcher 根据 proposed-board.json 更新，本轮不改板。

#### S3 趋势图 anatomy 扩展（S3-D22 / S3-D23）

- 分类：已批准 B 类修订；复用并扩展 FcTrendChart，训练趋势与身体数据共用。来源 Penpot「M1-B G5 Design」/「M2 G7 Design」：核心板 `75fbf40e-01d3-80a0-8008-f94183e294e1`，点多板 `051bd336-66e5-801f-8009-00c69ac7fc11`，按住查看板 `051bd336-66e5-801f-8009-00c69aeba4b6`；密集/手势见 S3-D22，负责人定稿配色见 S3-D23。
- 线与点：2dp 折线，≤8 点逐点 8dp 实心圆；>8 点只保留最后一点的 8dp 实心圆。折线、实心点、查看圈描边用 `color.chart.line`；折线至基线铺同色 8% 面积，画在线下；保留稀疏两点虚线规则与原几何。
- 查看态：按住或水平拖动吸附最近 x 数据点；1dp textSecondary 参考线贯穿绘图区；12dp 空心圈为 surface.page 填充、2dp chart.line 描边；松手/取消消失。纵向滑动在接管前交给页面，不吞滚动。
- 气泡：占原最大值标签行，查看时隐藏该标签；actionPrimary 底/actionOn 白字，caption 13/600，radius.sm=8，高 space.6=24，水平 padding space.2=8；显示「日期 · 数值 单位」，中心跟随点并夹在页面左右 space.4 内。kg/cm/% 最多 1 位、lb/in 2 位，HALF_UP 去尾零，自定义保持记录精度，复用 BodyDataDisplay。
- 无障碍：图表提供首末日期、最小/最大值、最新值摘要；数值还可从个人最佳或身体历史读取，不依赖手势。自动不变量由 TrendChartInteractionTests 覆盖绘制分支、吸附/松手、滚动与摘要；配色由 TokenParityTests / ContrastTests 覆盖。
- 保留 / 移除：保留原 7 点的布局、路径和日期例外；移除 >8 点逐点密集圆和黑色图形；不增加数据写入、token 以外的颜色或截图基线。
- iOS 跟进：`Features/Trends/TrendLineChart.swift` 用 Swift Charts 实现同一 anatomy（`FCSemanticColors.chartLine` 折线与 8% 面积、>8 点只留末点、按住吸附气泡取代逐点数值标签）；纵轴按数据最小/最大值撑满，面积止于绘图区底边，与 Android 一致。配色由 VisionHarnessTests 的 token 与对比度断言覆盖，点标签分支由 TrendsViewPointLabelTests 覆盖；iOS 无截图基线。
