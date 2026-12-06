# Material Symbols 接入与许可

接入清单以 `material-symbols-manifest.txt` 为准，不使用 material-icons-* 依赖。Material Symbols by Google，采用 Apache License 2.0。完整许可见 `material-symbols-LICENSE.txt`，署名和修改说明见 `material-symbols-NOTICE.txt`。

来源是 Google `material-design-icons` 的固定 commit `10ecc14790612ca8fd164e3f4ffe9c16fc50d5b7`。原始 `SOURCE.txt`、`SHA256SUMS` 分别存为 `material-symbols-SOURCE.txt`、`material-symbols-SHA256SUMS`。每项 SVG、权重、输入 SHA-256、上游路径和 commit、输出 drawable 和输出 SHA-256 见 `material-symbols-provenance.json`。当前有效 SVG 在 `material-symbols-svg/`。

转换：SVG `viewBox="0 -960 960 960"` → Android vector viewport `960×960`、intrinsic `24dp×24dp`（来自 SVG width/height=24）；`<group android:translateY="960">` 修正 Y 原点；pathData 原样保留。白色填充 `@android:color/white` 只是占位，调用方用 Compose `tint` 套设计 token。转换记在 NOTICE 里。不改 glyph path，不新增设计色。

在仓库根目录复现（不跑 Gradle，转换时不联网）：

```sh
node android/design-assets/convert-material-symbols.mjs /path/to/verified-host-assets
```

转换器先核对来源 commit、manifest 中的 SVG 和 LICENSE 的输入 digest，以及支持的 SVG 结构，再生成 drawable、provenance 和许可副本。结构变了或 digest 对不上就失败。

组件通过 Painter 注入。debug catalog 用 `painterResource(R.drawable.ic_ms_<name>)` 提供真实 vector。`‹ › ✓` 继续用随包 Noto Sans SC，不转成图标。图标默认是装饰；图标按钮由外层提供非空的可访问名称。

完整 LICENSE 和 NOTICE 打进 APK：`app/src/main/assets/licenses/material-symbols-{LICENSE,NOTICE}.txt`。测试只放行这两份文件的固定路径和 SHA-256。OFL 的规则不变。

`filter_list` 已换成 `filter_alt`（300，选中为 FILL=1），`info` 换成 `info_i`（600）。`list_alt`（300）、`folder`（400）、`check_circle` FILL=1（400）、`star` FILL=1（400）也在这批里。文件名后缀 `_filled` 只用来区分本地资源，实际上游路径和 fill 以 provenance 为准。旧的 `filter_list` / `info` 矢量已删除。

DS-SET-ROW 的编辑图标按 AD-01，在 44dp 点击区内显示 17dp。

器材图标不走 Material。来源是 `design/m1-b-hifi/icons/` 的 21 个产品 SVG。运行 `node android/design-assets/convert-equipment-icons.mjs` 会重新生成 vector、`equipment-manifest.txt`、`equipment-provenance.json`、`equipment-SHA256SUMS`。路径原样保留，group 上的属性展开到每个 path；viewport=24、round cap/join、2px 描边，只有壶铃的铃身是实心。没有额外的第三方许可。
