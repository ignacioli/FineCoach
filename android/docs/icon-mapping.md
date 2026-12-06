# AD-01 图标映射（SF Symbol → Material Symbols）

本表是 Android 图标映射的参考，规则见 `design/design-system/components.md` §5 中的 AD-01：各平台用自己的系统图标；能找到对应的就用，风格上有少量差异可以接受。

当前实际接入的图标以这三处为准：
- `android/design-assets/material-symbols-manifest.txt`；
- `material-symbols-provenance.json`；
- `ConformanceMapping.kt` 中的 `platformIcons`。

下表是 AD-01 画板的逐行对照，整理于 2026-11-10，之后新增的图标见 manifest。

<a id="AD-01-画板-35-项逐行对照"></a>

依据：AD-01 画板的 2 倍 PNG。转录有 35 个数据行，其中「minus · plus」合写，且 plus 在标题栏已出现一次；拆开后有 36 个使用项、35 个唯一 SF Symbol。本表按唯一 SF Symbol 列 35 行，plus 同时代表标题上的新增和扣减/返还，不重复计数，也不删画板上的对应项。

provenance：[material-symbols-provenance.json](../design-assets/material-symbols-provenance.json)，条目以 `icons[].symbol` 定位；Material 原名从 `upstreamPath` 核对，填充从 `fill` 核对。本地 `_filled` 是资源后缀，不是 Material 名称差异。`grid_view` 不在这张画板上，所以不计入下面 35 项。add 被两处 plus 复用。

| # | SF Symbol | 画板指定 Material Symbol | Android 实际 drawable | provenance 条目 / 实际 Material 名 | 状态 |
|---|---|---|---|---|---|
| 1 | `gearshape` | settings | [ic_ms_settings.xml](../../android/app/src/main/res/drawable/ic_ms_settings.xml) | `icons[symbol=settings]` / `settings` FILL=0 | 已接入且名称一致 |
| 2 | `calendar` | calendar_month | [ic_ms_calendar_month.xml](../../android/app/src/main/res/drawable/ic_ms_calendar_month.xml) | `icons[symbol=calendar_month]` / `calendar_month` FILL=0 | 已接入且名称一致 |
| 3 | `line.3.horizontal.decrease.circle` | filter_alt | [ic_ms_filter_alt.xml](../../android/app/src/main/res/drawable/ic_ms_filter_alt.xml) | `icons[symbol=filter_alt]` / `filter_alt` FILL=0 | 已接入且名称一致 |
| 4 | `line.3.horizontal.decrease.circle.fill` | filter_alt（填充） | [ic_ms_filter_alt_filled.xml](../../android/app/src/main/res/drawable/ic_ms_filter_alt_filled.xml) | `icons[symbol=filter_alt_filled]` / `filter_alt` FILL=1 | 已接入且名称一致 |
| 5 | `plus` | add | [ic_ms_add.xml](../../android/app/src/main/res/drawable/ic_ms_add.xml) | `icons[symbol=add]` / `add` FILL=0 | 已接入且名称一致 |
| 6 | `externaldrive` | hard_drive | — | 无对应 drawable / provenance | 未接入：仓库里没有对应 drawable |
| 7 | `info.circle` | info | [ic_ms_info.xml](../../android/app/src/main/res/drawable/ic_ms_info.xml) | `icons[symbol=info]` / `info` FILL=0 | 已接入且名称一致 |
| 8 | `chevron.left.forwardslash.chevron.right` | code | — | 无对应 drawable / provenance | 未接入：仓库里没有对应 drawable |
| 9 | `slider.horizontal.3` | tune | — | 无对应 drawable / provenance | 未接入：仓库里没有对应 drawable |
| 10 | `bell` | notifications | [ic_ms_notifications.xml](../../android/app/src/main/res/drawable/ic_ms_notifications.xml) | `icons[symbol=notifications]` / `notifications` FILL=0 | 已接入且名称一致 |
| 11 | `book` | menu_book | [ic_ms_menu_book.xml](../../android/app/src/main/res/drawable/ic_ms_menu_book.xml) | `icons[symbol=menu_book]` / `menu_book` FILL=0 | 已接入且名称一致 |
| 12 | `textformat` | text_fields | — | 无对应 drawable / provenance | 未接入：仓库里没有对应 drawable |
| 13 | `list.bullet.rectangle` | list_alt | [ic_ms_list_alt.xml](../../android/app/src/main/res/drawable/ic_ms_list_alt.xml) | `icons[symbol=list_alt]` / `list_alt` FILL=0 | 已接入且名称一致 |
| 14 | `figure.stand` | accessibility_new | [ic_ms_accessibility_new.xml](../../android/app/src/main/res/drawable/ic_ms_accessibility_new.xml) | `icons[symbol=accessibility_new]` / `accessibility_new` FILL=0 | 已接入且名称一致 |
| 15 | `chart.line.uptrend.xyaxis` | trending_up | [ic_ms_trending_up.xml](../../android/app/src/main/res/drawable/ic_ms_trending_up.xml) | `icons[symbol=trending_up]` / `trending_up` FILL=0 | 已接入且名称一致 |
| 16 | `chart.xyaxis.line` | show_chart | — | 无对应 drawable / provenance | 未接入：仓库里没有对应 drawable |
| 17 | `doc.text` | description | [ic_ms_description.xml](../../android/app/src/main/res/drawable/ic_ms_description.xml) | `icons[symbol=description]` / `description` FILL=0 | 已接入且名称一致 |
| 18 | `iphone` | smartphone | [ic_ms_smartphone.xml](../../android/app/src/main/res/drawable/ic_ms_smartphone.xml) | `icons[symbol=smartphone]` / `smartphone` FILL=0 | 已接入且名称一致 |
| 19 | `lock` | lock | [ic_ms_lock.xml](../../android/app/src/main/res/drawable/ic_ms_lock.xml) | `icons[symbol=lock]` / `lock` FILL=0 | 已接入且名称一致 |
| 20 | `person` | person | [ic_ms_person.xml](../../android/app/src/main/res/drawable/ic_ms_person.xml) | `icons[symbol=person]` / `person` FILL=0 | 已接入且名称一致 |
| 21 | `arrow.down.doc` | download | [ic_ms_download.xml](../../android/app/src/main/res/drawable/ic_ms_download.xml) | `icons[symbol=download]` / `download` FILL=0 | 已接入且名称一致 |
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
| 32 | `bell.slash` | notifications_off | — | 无对应 drawable / provenance | 未接入：仓库里没有对应 drawable |
| 33 | `lock.fill` | lock（填充） | [ic_ms_lock_filled.xml](../../android/app/src/main/res/drawable/ic_ms_lock_filled.xml) | `icons[symbol=lock_filled]` / `lock` FILL=1 | 已接入且名称一致 |
| 34 | `minus` | remove | [ic_ms_remove.xml](../../android/app/src/main/res/drawable/ic_ms_remove.xml) | `icons[symbol=remove]` / `remove` FILL=0 | 已接入且名称一致 |
| 35 | `chevron.down` | expand_more | [ic_ms_expand_more.xml](../../android/app/src/main/res/drawable/ic_ms_expand_more.xml) | `icons[symbol=expand_more]` / `expand_more` FILL=0 | 已接入且名称一致 |


三类计数：已接入且名称一致 **29**；已接入但名称与画板不一致 **0**；未接入 **6**（`hard_drive`、`code`、`tune`、`text_fields`、`show_chart`、`notifications_off`）。

名称不一致清单：无。

另有 SF 名登记差异：画板未筛选项为 `line.3.horizontal.decrease.circle`，provenance 里的 `iosSymbol` 为 `line.3.horizontal.decrease`；实际 `filter_alt` 名称及 FILL=0 与画板一致，因此不计 Material 名称不一致。provenance 原文不改。`gearshape → settings`、`calendar → calendar_month` 已逐行核对。

### 画板底部「不在本板」（照录四条）

- `‹ › ✓` 随包 Noto Sans SC 字形，两端一致，不做映射（README §7.2）。
- `timer` 归 AD-06，已经接入：`ic_ms_timer.xml`（outlined/400、FILL=0），provenance 条目 `icons[symbol=timer]`，用在 `notifications/SessionOngoingNotifications.kt` 的进行中通知小图标。
- `calendar`、`figure.strengthtraining.traditional`、`play.circle` 给快捷方式用，见下面一节。
- 器材图标 `equipment-*` 自有资产（README §7.1），两端共用同一组 SVG。

## 启动器快捷方式（AD-08）

| SF Symbol | Material Symbol | 规格 | consumer |
|---|---|---|---|
| `figure.strengthtraining.traditional` | `fitness_center` | outlined/300，FILL=0 | `ic_shortcut_start_training.xml` |
| `play.circle` | `play_circle` | outlined/300，FILL=0 | `ic_shortcut_continue_training.xml` |

「今日」快捷方式的 `ic_shortcut_today.xml` 复用已有 `calendar_month`（outlined/300）。三项均为 48dp #F8F0E3 圆底与居中 24dp `action.primary` 字形；SVG、SHA-256、固定 upstream commit 与 drawable 见随包 provenance。
