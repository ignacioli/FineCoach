# Android feature 组件登记表

只给 Android 用：这里登记 feature 自有、不进共享组件名单（`design/design-system/components.md` §8.1）的组件，以及它们用到的图标等资产。

- `ComponentCatalogTests` 会核对：用到 Material Symbols 图标的 feature 组件，都要在下表里有一行 `| feature:<id> |`。新增这类组件时，先在下表登记 anatomy，再写代码（`AGENTS.md`「Anatomy before code」）。
- 共享组件不在这里登记，写在 `components.md` 里。

| ID | 实现 | 部件 / 资产 | 入口 / width owner |
|---|---|---|---|
| feature:session-swipe-row | [SessionSwipeRow.kt:28](../app/src/main/java/com/ignacioli/finecoach/features/session/SessionSwipeRow.kt#L28) | 左滑动作区：移入分区/删除为纯文字 tile，移除 folder 与普通删除的 icon；仅分区删除保留 delete+文字 pill | 原 testTags/callback 不变；SessionSwipeRow fillMaxWidth，closed 高度/content bounds 等同未包装内容；44dp 触控仅在 tile，视觉 pill 高36dp；按实测 strip 总宽 reveal |
| feature:session-exercise-header | [SessionChrome.kt:55](../app/src/main/java/com/ignacioli/finecoach/features/session/SessionChrome.kt#L55) | 器材 → 动作名 → 上次参考 → 选中标记 → check_circle FILL=1 +「已完成」 | session-exercise-<id>；标题行 fillMaxWidth；完成标签无写入 |
| feature:archive-exclusion-note | [ArchiveExportScreen.kt:96](../app/src/main/java/com/ignacioli/finecoach/features/archiveexport/ArchiveExportScreen.kt#L96) | owner：features/archiveexport（M2-02，S4-D26）；复用 DS-SYMBOL（FcSymbol）、caption FcText 与 DS-BUTTON（FcLinkButton）；AD-01 lock.fill → Material Symbols lock_filled（outlined/400，FILL=1） | 排除说明 Row.fillMaxWidth；archive-exclusion-lock 为非交互装饰；「查看全部 / 收起」archive-exclusions 仅切换内存 disclosure，不改学员数据；FcLinkButton 提供既有触控区 |
