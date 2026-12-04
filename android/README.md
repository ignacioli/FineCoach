# FineCoach Android

FineCoach 的 Android 版，按 iOS 版逐切片移植（ADR-001）。技术栈：Kotlin + Jetpack Compose，`minSdk 31`，`targetSdk 36`，`compileSdk 37.0`，本地存储用 SQLite + Room。

应用完全离线：不申请 `INTERNET` 权限，`allowBackup=false`，云备份和设备迁移全部排除。换设备时，用应用内导出的 FCBK 加密备份迁移数据。

## 环境

| 项 | 版本 |
|---|---|
| JDK | Temurin `21.0.13+9`（arm64），Gradle Java toolchain 21 |
| Android SDK | `platforms;android-37.0`、`build-tools;36.0.0` |
| Gradle | Wrapper 固定 `9.7.0`，分发包 SHA-256 已固定 |
| Kotlin / AGP / 依赖 | 见 `gradle/libs.versions.toml`；Kotlin 用 AGP 内建，通过 KGP classpath 固定为 `2.4.21` |

构建脚本不会自动安装 JDK 或 SDK，也不会改系统默认 Java。所有命令都在 `android/` 下运行：

```sh
export JAVA_HOME="$HOME/Library/Java/JavaVirtualMachines/jdk-21.0.13+9/Contents/Home"
export GRADLE_USER_HOME="$HOME/.cache/finecoach-android/gradle-home"
export ANDROID_USER_HOME="$HOME/.cache/finecoach-android/android-user-home"
mkdir -p "$GRADLE_USER_HOME" "$ANDROID_USER_HOME"
printf 'sdk.dir=%s/Library/Android/sdk\n' "$HOME" > local.properties
```

`local.properties`、`.gradle/`、`.kotlin/` 和各 module 的 `build/` 都已被 git 忽略。不要写全局 `~/.gradle/gradle.properties`。macOS 没有 GNU `timeout`，需要限时运行时用 `perl -e 'alarm N; exec @ARGV' …`。

## 构建与测试

```sh
./gradlew assembleDebug lint
./gradlew :app:testDebugUnitTest
```

- 单元测试和 Compose UI 测试都跑在 Robolectric 上（固定 API 36）。JUnit XML 在 `app/build/test-results/testDebugUnitTest/`；要求实际执行数 > 0，且 0 failures、0 errors、0 skipped。
- Gradle 和 Robolectric 只在宿主机上跑，不要在 agent 沙箱里跑：沙箱里下载依赖会 TLS 握手失败，也写不了 `~/.robolectric-download-lock`。如果之前在沙箱里跑过 Gradle，先执行 `./gradlew --stop`。
- `app/build.gradle.kts` 给所有 `Test` task 加了 `--add-exports=java.base/jdk.internal.access=ALL-UNNAMED`。Robolectric 4.17 在 JDK 21 上需要它。
- 设备测试一律用 `adb shell am instrument`，不用 `connectedDebugAndroidTest`。后者经 UTP 引入未批准的 alpha 依赖。
- `kotlinx-serialization` 固定为 BOM `1.8.1`（`gradle/libs.versions.toml`），不要删。否则 navigation 和 lifecycle 会把 core 拉回 1.7.3，与 Room 的 room-migration 带入的 json 1.8.1 二进制不兼容，设备测试会抛 `AbstractMethodError`。

## 设备测试

只连接一台指定的模拟器。下面以 Room 迁移测试为例：Robolectric 读不到 test assets，所以这组测试放在 `src/androidTest`，在设备上运行。

```sh
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class com.ignacioli.finecoach.RoomMigrationHarnessTests com.ignacioli.finecoach.test/androidx.test.runner.AndroidJUnitRunner
```

判断结果要看输出里的 `OK (N tests)`，而且 0 failures、0 errors、0 skips，不能只看 adb 的退出码。其他 instrumentation 测试，比如 `PlatformCryptoParityInstrumentedTests`，以及在 API 31/32 和 33+ 上分别运行的 `RestNotificationPermissionTests`，都按同样方式运行，只换 `-e class` 参数。

## 门禁

每个门禁都是独立的 Gradle task，每次都强制实际执行。它的 finalizer 会拒绝空报告、skip、测试数不符，以及任何 failure 或 error。

| Task | 检查内容 |
|---|---|
| `s0G1` | design token 生成、跨端一致、字体与对比度 |
| `s0G2` | 共享组件名单、代表状态与组件契约 |
| `s0G3` | 设计取值源码扫描（Feature 不得自带颜色、间距等值） |
| `s0G4` | 入口与布局断言：改数据的控件可见、可点，宽度由组件或容器撑满 |
| `s0G5` | 截图基线校验（只 verify，不 record） |
| `s0G6` | iOS ↔ Android 共享测试向量与 Domain 样例 |
| `s0G8` | merged manifest、依赖、隐私与范围边界 |
| `s0Room` | Room 存储取值与隐私 |
| `s0SeedIsolation` | Release APK 里不含 debug seed、catalog 的代码和资源 |
| `s1SeedChecks` | debug seed 专项 |
| `s0Conformance`、`p4*Conformance` | 核心屏与设计稿的严格一致性比对 |
| `p7SideBySide` | 设计稿与 Android 的并排对照图 |
| `s2BaselineManifest` | 核心屏基线清单与哈希锁 |
| `s0EnvironmentSmoke` | JDK、locale、Compose 测量、截图环境 smoke |

宿主机上一次跑完整门禁用仓库根目录下的 `scripts/gates/android-host.sh`，用法见 `scripts/gates/README.md`。

- `s0G3` 扫描 main 和 debug 下的 Kotlin 源码（含壳、features、navigation），不扫 `designsystem/` 里的定义处；原始数值 0 只允许用在间距上。平台 `Text(` / `BasicText(` 的白名单见[页面实现契约](docs/page-implementation-contract.md)。
- `s0G4` 的可复用断言：`assertEntryClick(tag, callbackCount)` 检查真实点击节点和回调次数，`assertFullContentWidth(tag, parentContentTag)` 检查控件宽度等于父内容区宽度。新增改数据的入口时，在 Feature 测试里调用它们。

## Debug seed

在一台指定设备上安装带虚构数据的 debug 版。设备必须正好连着一台，用 `-Pandroid.device` 或 `ANDROID_SERIAL` 指定；`s1.seedScenario` 可取 `empty`、`single`、`multi`，默认 `multi`：

```sh
./gradlew :app:s0InstallSeededDebug -Pandroid.device=<serial> -Ps1.seedScenario=multi
```

这个 task 会依次完成：构建并安装 debug APK、停止应用进程、用 `am instrument` 写入 seed、重开数据库核对版本与行数，最后从桌面入口启动应用。

- 场景只在第一次安装到空数据目录时生效。已有 seed 时换场景会被拒绝，要换就先手动清除应用数据。
- 对同一个场景重复执行是安全的：会返回初始数据清单，教练在走查中做的改动会保留。

seed 只在 `src/debug` 里，`s0SeedIsolation` 会证明 Release 不含它。

## 截图基线

核心屏基线在 `screenshot-baselines/screens/`，批准记录在其中的 `APPROVALS.md`。基线只由产品负责人批准和更新，agent 不得修改。

environment smoke 的基线 `screenshot-baselines/environment/fixed-geometry.png` 只由负责人录制。**负责人专用**录制命令如下，agent 禁止运行：

```sh
./gradlew :app:testDebugUnitTest --tests 'com.ignacioli.finecoach.EnvironmentScreenshotSpikeTests' -Proborazzi.test.record=true -Proborazzi.test.verify=false --rerun-tasks
```

组件截图基线（`s0G5`）同样只由负责人录制，agent 禁止运行。普通的 `testDebugUnitTest` 会排除 `ComponentScreenshotTests` 和 `TrainingConformanceTests`；只有显式加 `-Proborazzi.test.record=true` 时才会选中前者：

```sh
./gradlew :app:testDebugUnitTest --tests 'com.ignacioli.finecoach.ComponentScreenshotTests' -Proborazzi.test.record=true -Proborazzi.test.verify=false --rerun-tasks
```

## 目录

| 路径 | 内容 |
|---|---|
| `app/src/main` | 产品代码（`designsystem/` 共享组件，`features/` 各页面） |
| `app/src/debug` | debug seed 与组件 catalog |
| `app/src/test` | JVM / Robolectric 测试 |
| `app/schemas` | Room schema 导出 |
| `design-assets/` | Material Symbols 与器材图标的来源、清单、校验和与转换脚本；`conformance/` 是核心屏比对用的设计图层导出 |
| `screenshot-baselines/` | 负责人批准的截图基线 |
| `dependency-allowlist/` | 依赖白名单 |
| `docs/` | 开发文档：[页面实现契约](docs/page-implementation-contract.md)、[feature 组件登记表](docs/feature-components.md)、[AD-01 图标映射](docs/icon-mapping.md) |

视觉规格以 `design/design-system/README.md` 和 `components.md` 为准；FCBK、FCPA 的互通测试向量在 `shared/`。
