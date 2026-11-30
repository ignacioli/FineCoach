# FCBK / FCPA 互通 golden

iOS 与 Android 双向互通的固定向量（ADR-001 D2；S4 plan §3）。全部数据虚构（fictional-data）。

- 目录：`fcbk/`、`fcpa/`，各含 `params.json`（固定口令、salt、nonce、UUID 种子、日期）、`ios/`（iOS 生成）、`android/`（Android 生成）、`expected/`（解开后的规范化 payload）。
- 清单：`manifest.json`，格式 `{version, count, vectors:[{id, path, sha256, androidAdapter, iosAdapter}]}`（spec Q7）。
- 生成命令与 iOS 提交号：T010 完成时填写。
