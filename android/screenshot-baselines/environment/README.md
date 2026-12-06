# Environment smoke 基线

本目录只接收维护者录制并批准的 `fixed-geometry.png`。不要在这里生成或修改 PNG。首次缺基线必须失败，不能自动录制。录制命令见 `android/README.md` 的「截图基线」一节。

fixture 只有 96×64 dp 固定色块与边框，无文字、图标或产品组件；字面颜色非 DS token，仅环境 smoke。固定 Robolectric API36、NATIVE graphics、`zh-rCN-w320dp-h480dp-notnight-mdpi`、fontScale=1；mdpi 下预期 96×64 pixels。录制和 verify 使用相同批准的 JDK、依赖与宿主环境。

批准时登记文件 SHA-256、JDK、Robolectric、Roborazzi、Compose 的版本和批准时间。差异图只写到 `android/app/build/`，不放本目录。这张基线只检查截图环境，不代表设计系统组件或 `s0G5` 的核心屏基线。
