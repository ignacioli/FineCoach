<p align="center">
  <img src="design/design-system/assets/app-icon-light.png" width="120" alt="精练教练">
</p>

<h1 align="center">精练教练</h1>
<p align="center">FineCoach</p>

<p align="center"><a href="README.md">English</a></p>

精练教练给私人教练用。学员、课时包、排课、训练记录和动作库都记在这台手机上。数据不上传，没有账号，App 也不收集数据。换手机时，可以导出一份加密备份。

iPhone 版已上架 App Store，Android 版即将上架 Google Play。

## 主要功能

### 记录一组训练

教练用 − / + 按钮调整重量和次数，也可以点数字直接输入。记录动作时，可以带入同一名学员上次做这个动作的重量和次数。App 把这些数字填进待完成的一组。教练确认后，这一组才算完成。

<p align="center"><img src="design/experience-p0/screens/P0-a2-training.png" width="280" alt="训练页设计稿：上次数据和组间休息计时"></p>

### 组间休息

教练确认一组后，App 开始 120 秒休息倒计时。可以加减 15 秒，也可以跳过，入口在上图底部。训练页上的倒计时只留在内存里，App 重启后不会回来。

### 训练中标出新纪录

学员做完一组，由教练确认。如果这一组刷新了该学员在这个动作上的主指标纪录，组行会显示「新纪录」。第一次做这个动作只建立基线，不算破纪录。

<p align="center"><img src="design/progress-milestones/screens/D-a-record-row.png" width="280" alt="训练页设计稿：组行显示新纪录标记"></p>

### 本节收获与里程碑

下课后，教练可以在「本节收获」里看有进步的动作，对比同一名学员上次和这次的表现。对应行会标出新纪录。学员累计完成第 10、25、50、100 节课时（之后每 50 节一次），App 显示里程碑。连续多周、每周至少完成 2 节课时，会在第 4、8、12、26、52 周（之后每 26 周一次）显示「连续 N 周」。

<p align="center"><img src="design/progress-milestones/screens/D-b-session-gains.png" width="280" alt="课程总结设计稿：本节收获、新纪录与里程碑"></p>

### 「需要留意」

「需要留意」里有三类：进步停滞、课包快用完或快到期，以及至少 14 天没练、也没有以后预约的学员。课包剩不超过 2 节，或 7 天内到期，会提示教练。从未训练过的学员，14 天从建立学员记录那天起算。这些是给教练看的提示，不是诊断，也不发推送。

<p align="center"><img src="design/insights/screens/E-a1-today-insights.png" width="280" alt="今日页设计稿：需要留意提示列表"></p>

### 小组件、锁屏和快捷方式

两端都有今日课程的主屏小组件。主屏可能显示学员姓名，锁屏不显示。

iPhone 的实时活动（Live Activity）显示动作、已完成组数或刚确认的组序号，以及休息倒计时，不含学员姓名、重量和次数。Android 用一条进行中的通知显示动作名、已完成组数和休息倒计时；锁屏上的公开版本只写「训练中」。

iPhone 的「快捷指令」和 Android 的启动器快捷方式都有「今日」「开始训练」「继续训练」。它们只打开页面，不会新建一节训练。在 iPhone 上，使用前需要先解锁。

<p align="center"><img src="design/system-entry/screens/F-a-widgets.png" width="280" alt="小组件设计稿：主屏与锁屏上的今日课程"></p>
<p align="center"><img src="design/system-entry/screens/F-b-live-activity.png" width="280" alt="实时活动设计稿：训练进度与休息倒计时"></p>

### 542 条动作，可以用拼音搜

可以用中文、全拼、首字母或别名搜索。内置 542 条动作，有中文名、肌群和器材。教练可以收藏、隐藏，或复制成自己的动作。没有动作演示照片、GIF 或视频。

<p align="center"><img src="design/experience-t2/screens/C2b-recent-group.png" width="560" alt="动作库四联设计稿：最近练过与动作分组"></p>

### 几名学员同时上课

可以同时记录几名学员。每人单独记，今日页上每人有一个「继续」。每名学员最多一节进行中的训练。

<p align="center"><img src="design/m1-b-hifi/screens/W08-a-today-multi-session.png" width="280" alt="今日页设计稿：一到三名学员同时训练时的进行中卡片"></p>

## 其他功能

- **排课和月历**：可以排单次课，或按日期、次数结束的每周重复课；改一次，或改这一次和之后的安排。逾期的课可以开始、改期、取消或标成缺席。
- **课时包和扣次**：每名学员最多一个有效课时包，记着剩余节数、截止日期，以及扣减、返还和手改。课时用完或过期，仍然可以记课。
- **自动保存**：有效修改会自己存上。切到后台、强制退出或重启后，已确认的组和还没确认的草稿还在。草稿不进统计。保存失败时留着错误和重试，并且不能把这节课标成完成。
- **历史和趋势**：可以按日期、训练重点和动作筛历史，对比同一学员、训练重点对得上的记录，看重量、次数、时长和容量。辅助器械减配重和普通加重分开。部分杠铃动作有估算的一次最大重量（1RM），由正重量、1 到 10 次整数次数的完成组推出来，是估算，不是实测。
- **身体数据**：可以不记。要记的话，有身高、体重、体脂、常见围度，也可以自己加指标。同一个指标一天一条。换单位只改显示，不改已经存下的数。
- **分享卡**：从一节已完成的训练生成一张只读图片，看过预览再用系统分享。不放进去的字段见下面的「隐私」。
- **学员只读档案**：教练逐项挑选并预览，给一名学员导出加密快照。学员在只读视图里可以离线浏览、搜索和筛选，不能改、不能新建训练，也不能做分享卡。
- **加密备份**：教练自己导出完整备份，密码 App 不记。恢复时先检查密码、文件是否完整、版本是否对得上，通过才换掉当前数据。密码错、文件坏或版本不合，原来的数据还在。
- **训练模板**：可以反复用同一组动作和计划组。用到一节课里之后，这节课留一份自己的快照。动作也可以分成几区。

## 隐私

- 数据只在这台手机上，没有账号、服务器，也不做遥测。
- 预约提醒只发给教练，内容是一句通用提醒和时间，没有学员姓名。
- 休息结束的通知可以带动作名。
- iPhone 的实时活动不显示学员姓名、重量和次数。Android 的进行中通知显示动作名、已完成组数和休息倒计时；锁屏公开版本只写「训练中」。
- 锁屏小组件不显示学员姓名，主屏小组件可能显示。
- 分享卡永远不含性别、身体数据、伤病、私人备注、电话和微信，也没有打开这些字段的开关。每次从最少的内容开始，不沿用上一张临时打开的选项。
- 学员档案永远不含伤病、私人备注、课时包、排课和联系方式。教练导出时如果选了，可以带上身体数据。
- 分享卡和档案的文件名不含学员身份。档案密码至少 8 个字符。App 不保存、不上传，也找不回这组密码。
- 取消或失败的分享不会记成已发出。图片交给系统分享之后，App 改不了，也撤不回。

## 这一版有什么、没有什么

- 简体中文，手机竖屏，浅色界面。
- 一位教练，一台手机。可以同时有几名学员各自进行中的训练。小型工作室里，每位教练用自己的手机。
- 一次安装在教练视图和学员只读视图里选一个，之后不能直接换。手机上已有教练记录时，不能再导入学员档案。
- 没有 iPad、Apple Watch、深色模式、团课、收款、云同步，学员也不能在 App 里预约或聊天。

## 构建

开发和约束见 [AGENTS.md](AGENTS.md)。

iOS 在仓库根目录执行。跑测试前把 `FC_IOS_SIM` 设成模拟器的 UDID。

```sh
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoach \
  -configuration Debug -sdk iphoneos \
  -derivedDataPath /tmp/FineCoachDD-AppDebug \
  CODE_SIGNING_ALLOWED=NO build

DEST="platform=iOS Simulator,id=$FC_IOS_SIM"
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoach \
  -destination "$DEST" -derivedDataPath /tmp/FineCoachDD build
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachTests \
  -destination "$DEST" -derivedDataPath /tmp/FineCoachDD test
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachIntegrationTests \
  -destination "$DEST" -derivedDataPath /tmp/FineCoachDD test
```

Android 在 `android/` 下执行。JDK 21 和 SDK 的准备见 [android/README.md](android/README.md)。

```sh
./gradlew assembleDebug lint
./gradlew :app:testDebugUnitTest
```

## 许可

代码，以及 `design/` 里的高保真设计稿、设计系统、健身器材图标，采用 [MIT](LICENSE)。Copyright (c) 2026 Ignacio Li。

品牌资产不适用 MIT。名称「FineCoach」「精练教练」、App 图标、兔子吉祥物及据此绘制的图片保留所有权利；这些文件即使放在 `design/` 里，也不适用 MIT。详见 [BRAND.md](BRAND.md)。

动作库来源包括 free-exercise-db（Unlicense）、[wger](https://wger.de)（CC-BY-SA 3.0/4.0 和 CC0），以及 FineCoach 自建条目（MIT）。逐条来源和许可记在 [`provenance.json`](ios/FineCoachApp/Resources/ExerciseCatalog/provenance.json)，Android 副本在 [`android/app/src/main/assets/exercises/provenance.json`](android/app/src/main/assets/exercises/provenance.json)。档案里带了内置动作时，学员视图会显示署名。每条动作仍沿用它自己的来源许可，本仓库的 MIT 不替代那些许可。
