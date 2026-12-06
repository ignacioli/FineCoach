# AD-01 图标映射（SF Symbol → Material Symbols）

本表是 Android 图标映射的参考，规则见 `design/design-system/components.md` §5 中的 AD-01：各平台用自己的系统图标；能找到对应的就用，风格上有少量差异可以接受。

当前实际接入的图标以这三处为准：
- `android/design-assets/material-symbols-manifest.txt`；
- `material-symbols-provenance.json`；
- `ConformanceMapping.kt` 中的 `platformIcons`。

下表是 AD-01 画板的逐行对照，整理于 2026-11-10，之后新增的图标见 manifest。

<a id="AD-01-画板-35-项逐行对照"></a>

依据：负责人导出的 AD-01 画板 2 倍 PNG（2026-11-10）。以转录为准，转录有 35 个数据行，其中「minus · plus」合写且 plus 在标题栏已出现一次；拆开合写项后有 36 个使用项、35 个唯一 SF Symbol。本表按唯一 SF Symbol 列 35 行，plus 同时代表标题新增与扣减/返还，避免重复计数；不删除任何画板对应项。此前「19 已登记 + 17 未匹配」是源码观察集，不是画板清单，现以本表取代。

provenance：[material-symbols-provenance.json](../design-assets/material-symbols-provenance.json)，条目以 `icons[].symbol` 定位；Material 原名从 `upstreamPath` 核对，填充从 `fill` 核对。本地 `_filled` 是资源后缀，不是 Material 名称差异。现有 19 个 drawable 中 `grid_view` 不在画板，故不加入 35 项；add 被两处 plus 复用，按唯一 SF Symbol 计为 18 项已接入，使用 18 个独立 drawable（plus 两种用途共用 add）。

| # | SF Symbol | 画板指定 Material Symbol | Android 实际 drawable | provenance 条目 / 实际 Material 名 | 状态 |
|---|---|---|---|---|---|
| 1 | `gearshape` | settings | [ic_ms_settings.xml](../../android/app/src/main/res/drawable/ic_ms_settings.xml) | `icons[symbol=settings]` / `settings` FILL=0 | 已接入且名称一致 |
| 2 | `calendar` | calendar_month | [ic_ms_calendar_month.xml](../../android/app/src/main/res/drawable/ic_ms_calendar_month.xml) | `icons[symbol=calendar_month]` / `calendar_month` FILL=0 | 已接入且名称一致 |
| 3 | `line.3.horizontal.decrease.circle` | filter_alt | [ic_ms_filter_alt.xml](../../android/app/src/main/res/drawable/ic_ms_filter_alt.xml) | `icons[symbol=filter_alt]` / `filter_alt` FILL=0 | 已接入且名称一致 |
| 4 | `line.3.horizontal.decrease.circle.fill` | filter_alt（填充） | [ic_ms_filter_alt_filled.xml](../../android/app/src/main/res/drawable/ic_ms_filter_alt_filled.xml) | `icons[symbol=filter_alt_filled]` / `filter_alt` FILL=1 | 已接入且名称一致 |
| 5 | `plus` | add | [ic_ms_add.xml](../../android/app/src/main/res/drawable/ic_ms_add.xml) | `icons[symbol=add]` / `add` FILL=0 | 已接入且名称一致 |
| 6 | `externaldrive` | hard_drive | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 备份恢复 |
| 7 | `info.circle` | info | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 设置/档案查看 |
| 8 | `chevron.left.forwardslash.chevron.right` | code | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 设置/开源许可 |
| 9 | `slider.horizontal.3` | tune | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 设置中的 debug 动效实验室（仅调试工具） |
| 10 | `bell` | notifications | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S2 通知设置；S4 引导页 |
| 11 | `book` | menu_book | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 关于/来源 |
| 12 | `textformat` | text_fields | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 关于/字体许可 |
| 13 | `list.bullet.rectangle` | list_alt | [ic_ms_list_alt.xml](../../android/app/src/main/res/drawable/ic_ms_list_alt.xml) | `icons[symbol=list_alt]` / `list_alt` FILL=0 | 已接入且名称一致 |
| 14 | `figure.stand` | accessibility_new | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 身体数据/档案查看 |
| 15 | `chart.line.uptrend.xyaxis` | trending_up | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 档案查看（趋势能力属 S3） |
| 16 | `chart.xyaxis.line` | show_chart | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S3 趋势 |
| 17 | `doc.text` | description | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 引导 |
| 18 | `iphone` | smartphone | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 引导 |
| 19 | `lock` | lock | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 引导 |
| 20 | `person` | person | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 首次启动/引导 |
| 21 | `arrow.down.doc` | download | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 档案导入 |
| 22 | `exclamationmark` | priority_high | [ic_ms_priority_high.xml](../../android/app/src/main/res/drawable/ic_ms_priority_high.xml) | `icons[symbol=priority_high]` / `priority_high` FILL=0 | 已接入且名称一致 |
| 23 | `info` | info_i | [ic_ms_info_i.xml](../../android/app/src/main/res/drawable/ic_ms_info_i.xml) | `icons[symbol=info_i]` / `info_i` FILL=0 | 已接入且名称一致 |
| 24 | `arrow.triangle.2.circlepath` | sync | [ic_ms_sync.xml](../../android/app/src/main/res/drawable/ic_ms_sync.xml) | `icons[symbol=sync]` / `sync` FILL=0 | 已接入且名称一致 |
| 25 | `checkmark.circle` | check_circle | [ic_ms_check_circle.xml](../../android/app/src/main/res/drawable/ic_ms_check_circle.xml) | `icons[symbol=check_circle]` / `check_circle` FILL=0 | 已接入且名称一致 |
| 26 | `exclamationmark.triangle` | warning | [ic_ms_warning.xml](../../android/app/src/main/res/drawable/ic_ms_warning.xml) | `icons[symbol=warning]` / `warning` FILL=0 | 已接入且名称一致 |
| 27 | `trash` | delete | [ic_ms_delete.xml](../../android/app/src/main/res/drawable/ic_ms_delete.xml) | `icons[symbol=delete]` / `delete` FILL=0 | 已接入且名称一致 |
| 28 | `pencil` | edit | [ic_ms_edit.xml](../../android/app/src/main/res/drawable/ic_ms_edit.xml) | `icons[symbol=edit]` / `edit` FILL=0 | 已接入且名称一致 |
| 29 | `folder` | folder | [ic_ms_folder.xml](../../android/app/src/main/res/drawable/ic_ms_folder.xml) | `icons[symbol=folder]` / `folder` FILL=0 | 已接入且名称一致 |
| 30 | `checkmark.circle.fill` | check_circle（填充） | [ic_ms_check_circle_filled.xml](../../android/app/src/main/res/drawable/ic_ms_check_circle_filled.xml) | `icons[symbol=check_circle_filled]` / `check_circle` FILL=1 | 已接入且名称一致 |
| 31 | `star.fill` | star（填充） | [ic_ms_star_filled.xml](../../android/app/src/main/res/drawable/ic_ms_star_filled.xml) | `icons[symbol=star_filled]` / `star` FILL=1 | 已接入且名称一致 |
| 32 | `bell.slash` | notifications_off | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S3 洞察 |
| 33 | `lock.fill` | lock（填充） | — | 无对应 drawable / provenance | 未接入：所属页面不在 S1，留到 S4 分享/导出 |
| 34 | `minus` | remove | [ic_ms_remove.xml](../../android/app/src/main/res/drawable/ic_ms_remove.xml) | `icons[symbol=remove]` / `remove` FILL=0 | 已接入且名称一致 |
| 35 | `chevron.down` | expand_more | [ic_ms_expand_more.xml](../../android/app/src/main/res/drawable/ic_ms_expand_more.xml) | `icons[symbol=expand_more]` / `expand_more` FILL=0 | 已接入且名称一致 |


三类计数：已接入且名称一致 **18**；已接入但名称与画板不一致 **0**；未接入（所属页面不在 S1）**17**。

名称不一致清单：无。 未修改资产或补造 drawable。

另有 SF 名登记差异：画板未筛选项为 `line.3.horizontal.decrease.circle`，现有 provenance.iosSymbol 为 `line.3.horizontal.decrease`；其实际 `filter_alt` 名称及 FILL=0 与画板一致，因此不计 Material 名称不一致。保留 provenance 原文不改资产，在 components §5 明确这项别名对应。`gearshape → settings`、`calendar → calendar_month` 均逐行核对；`chart.xyaxis.line → show_chart` 已补入未接入项。settings/日历资产接入不等于 S1 已开放相应页面。

未接入切片依据：S1 spec §1 排除项与 FR-044（S3 趋势/洞察，S4 设置/只读档案/分享备份）；roadmap §6 S2/S3/S4 范围。通知设置/引导的 bell 按页面分别留 S2/S4，debug 动效工具随设置接入，不为其新立产品里程碑。

### 画板底部「不在本板」（照录四条）

- `‹ › ✓` 随包 Noto Sans SC 字形，两端一致，不做映射（README §7.2）。
- `timer` 归 AD-06，S5 Phase 3 已集成：`ic_ms_timer.xml`（outlined/400、FILL=0）；中央 provenance 的 `icons[symbol=timer]`，consumer 为 `notifications/SessionOngoingNotifications.kt` 的持续通知小图标。
- `calendar`、`figure.strengthtraining.traditional`、`play.circle` 快捷指令用，归 AD-08（S5 前）。
- 器材图标 `equipment-*` 自有资产（README §7.1），两端共用同一组 SVG。

## AD-08 启动器快捷方式（S5-D02）

| SF Symbol | Material Symbol | 规格 | consumer |
|---|---|---|---|
| `figure.strengthtraining.traditional` | `fitness_center` | outlined/300，FILL=0 | `ic_shortcut_start_training.xml` |
| `play.circle` | `play_circle` | outlined/300，FILL=0 | `ic_shortcut_continue_training.xml` |

「今日」快捷方式的 `ic_shortcut_today.xml` 复用已有 `calendar_month`（outlined/300）。三项均为 48dp #F8F0E3 圆底与居中 24dp `action.primary` 字形；SVG、SHA-256、固定 upstream commit 与 drawable 见随包 provenance。
