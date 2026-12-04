# S4 集中走查清单（T060；T062 PENDING）

仅列 S4 新交互。全部数据虚构；本轮没有安装 APK、运行模拟器、截图或替负责人走查。

## 前提与定位

- Coach 使用 host 新装的 `multi` seed v6；趋势专人负责档案、身体数据与恢复对比，收获专人负责分享。显示名从 `seed/S3SeedFixture.kt` 的 `Role.trends` / `Role.gains` 查，不写进日志或文件名。
- S4 给两位专人的最新完成课补充公开总结；不新增业务行，multi=1479、single=1138、empty=1088，版本与 dataset 不变。必须新安装取得这次补充；重复 seed 只验证所有权，不更新旧安装。
- **查看模式使用另一台全新安装、没有 Coach 数据的专用虚构模拟器**；也可由 host 在确认仅有虚构数据后先卸载再普通安装。不要在查看模式安装上运行 multi seed。Coach 库存在时，产品会阻止导入且不读取档案内容。
- JVM 测试 `seed.S4SeedFixtureTests.exportsWalkthroughArchiveWithEveryModuleAndReadback` 从趋势专人的实际 Room 数据、七模块默认选择，经现有 `ArchiveSourceReader` / `ArchiveProjection` / `FcpaCodec` 生成 `android/app/build/outputs/walkthrough/s4-viewer.fcarchive`；host 拷到查看模式模拟器可由 SAF 访问的位置。口令只查该测试的 `PASSWORD` fixture，不写进文档、命令参数或日志。
- 此档案不是 golden；没有使用或修改 `shared/contracts/fcpa/ios/*.fcpa`。golden 证明格式互通，本档案额外覆盖跨月训练、公开总结、身体历史、趋势、动作资料及署名。编码使用生产随机 salt/nonce，文件 hash 每次可变。

## 新交互与核心屏

PNG 路径均相对仓库根；系统选择器 / chooser 使用 AD-11，不臆造应用内 PNG。

| 从哪进 | 点什么 | 期望看到什么 | 对应 design PNG |
|---|---|---|---|
| 设置 | 备份与恢复 | 到 **38 核心屏**，有导出与恢复入口 | `design/m1-b-hifi/screens/38-backup-restore-s4.png` |
| 38 | 导出加密备份 → 两次口令 → 保存位置 | SAF（Storage Access Framework）保存；就地显示已交给系统文件，取消不宣称成功 | `design/m1-b-hifi/screens/38-backup-restore-s4.png` |
| 38 | 恢复 → 选择备份 → 同一口令 → 确认 | 替换确认、成功结果；错误不改变旧数据 | `design/m1-b-hifi/screens/38-backup-restore-confirm.png`；`design/m1-b-hifi/screens/39-backup-restore-success.png` |
| 收获专人 → 最新完成课历史详情 | 分享 → 本节收获开关 → 预览 | **29 核心屏**有真实收获、连续周、人体图和总结；身体测量、私有备注不出现 | `design/m1-b-hifi/screens/28-share-settings-v2.png`；`design/progress-milestones/screens/D-c-share-toggle.png`；`design/m1-b-hifi/screens/29-share-preview-s4.png` |
| 29 | 分享 / 返回 / 完成 | 系统 chooser；只表示交给系统，取消不标为送达；完成回今日 | `design/m1-b-hifi/screens/D7b-r-share-preview-done.png` |
| 趋势专人 → 学员详情 26-s4 | 仅新增「导出个人训练档案」行 | 到模块选择，原详情其余交互不重复走查 | `design/m1-b-hifi/screens/26-student-detail-s4.png` |
| 档案模块选择 | 展开、取消/恢复模块、预览 | 三组七模块及排除说明；预览冻结选中内容 | `design/m2-hifi/screens/M2-02a-export-selection-default.png`；`design/m2-hifi/screens/M2-02b-export-selection-expanded-partial.png`；`design/m2-hifi/screens/M2-03-export-preview.png` |
| 档案预览 | 继续 → 交付提醒确认 → 设置口令 → 生成 → 分享/保存 | `.fcarchive` 四态区分生成、交给系统、取消、失败；不等同接收方已导入 | `design/m2-hifi/screens/M2-04-delivery-warning.png`；`design/m2-hifi/screens/M2-05-archive-password-mismatch.png`；`design/m2-hifi/screens/M2-06a-delivery-generated.png`；`design/m2-hifi/screens/M2-06b-delivery-handed-to-system.png`；`design/m2-hifi/screens/M2-06c-delivery-cancelled.png`；`design/m2-hifi/screens/M2-06d-delivery-failed.png` |
| 全新安装 → M2-07 | 导入档案 → 选文件 → 口令 → 开始查看 | 选文件/失败/导入摘要，成功到 **M2-11 核心屏** | `design/m2-hifi/screens/M2-07-first-launch-choice.png`；`design/m2-hifi/screens/M2-08a-import-file-selected.png`；`design/m2-hifi/screens/M2-08b-import-failed.png`；`design/m2-hifi/screens/M2-10-import-summary.png`；`design/m2-hifi/screens/M2-11-viewer-home-s4.png` |
| M2-11 | 训练记录 → 筛选 → 单次记录 | 只读记录、筛选和公开总结，无法写 Coach 数据 | `design/m2-hifi/screens/M2-12-viewer-records-filtered.png`；`design/m2-hifi/screens/M2-13-viewer-session-detail-placeholder.png` |
| M2-11 | 身体数据 → 指标历史；训练趋势 → 动作 | 有测量历史及真实趋势；无编辑入口 | `design/m2-hifi/screens/M2-14-viewer-body-data.png`；`design/m2-hifi/screens/M2-15-viewer-trends-placeholder.png`（指标历史/动作选择无独立画板） |
| M2-11 | 动作资料；关于 | 文字资料、署名，无图片 | `design/m2-hifi/screens/M2-16-viewer-exercise-info.png`；`design/m2-hifi/screens/M2-17-viewer-about-attribution.png` |
| M2-11 → 设置 | 单位/密度；导入较新档案；删除 → 取消 | 只改本机显示；较新档案走确认/拒绝；取消删除保留档案 | `design/m2-hifi/screens/M2-18-viewer-settings.png`；`design/m2-hifi/screens/M2-19a-replace-confirm.png`；`design/m2-hifi/screens/M2-19b-replace-rejected.png`；`design/m2-hifi/screens/M2-20-delete-confirm.png` |
| Coach 安装 → 外部档案 | 从文件管理器打开 | 阻止页，不读取档案内容 | `design/m2-hifi/screens/M2-09-import-blocked.png` |

## 两条实际操作（host / 负责人执行并记录结果）

1. **导出备份 → 恢复**：在 multi Coach 安装先记录趋势专人完成课条数、最近课总结和身体历史概况（仅现场对照，不进日志）；设置 → 38 → 导出，使用测试 fixture 口令并保存。随后在虚构安装中新增一位临时虚构学员作恢复标记；38 → 选择刚导出的备份 → 同一口令 → 确认恢复。重开后核对原历史/总结/身体数据保持一致、临时学员消失。失败、取消不得显示恢复成功。FCBK 是唯一正式换机路径。
2. **导入档案 → 查看**：host 拷出上述生成文件，放到另一台全新安装模拟器；M2-07 → 导入 → SAF 选择 → fixture 口令 → 摘要 → 开始查看。依次打开 M2-11 的记录与单次详情、身体历史、趋势、动作资料、关于与设置；切单位/密度后返回重开，确认只读与显示设置保留。不要以 Coach multi 安装替代此操作。

## 遗留项集中一次走完（全部 PENDING）

- W-01b / W-02：另一全新 Coach 安装选 Coach 后看欢迎与数据说明；返回不写完成标记，稍后再添加/首次保存才完成。PNG：`design/m2-hifi/screens/W-01b-welcome-points.png`、`W-02-welcome-data-sheet.png`（同目录）。
- 查看模式各屏人工过目；替换的同源同学员严格更新条件需要较新档案，当前生成文件仅用于首次导入，同时间重导应拒绝。
- SAF 选择器取消/保存/重新选择；系统 chooser 取消/返回；从文件管理器点 `.fcarchive` 的 `ACTION_VIEW`。
- 档案中文文件名（Q6）：产品导出保持 `ArchiveProjection.fileName`，检查不同系统目标是否乱码；测试产物用固定中性文件名，不替代此验证。
- TalkBack、大字号、旋转、进程被杀后重开 Coach / viewer / 首次选择态及残留清理。模拟器不替代物理设备/provider 证据。

核心屏锁定事实：38=S4-D18，29 与 26-s4=S4-D27，M2-11=S4-D28；本轮不改 baseline。Q8 的三张核心屏加 D20 派生的已锁 26-s4，共四张锁定 S4 屏；T062 集中实操尚未发生。
