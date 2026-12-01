# FCBK / FCPA 互通 golden

iOS 与 Android 双向互通的固定向量（ADR-001 D2；S4 plan §3）。全部数据虚构（fictional-data）。

- 目录：`fcbk/`、`fcpa/`，各含 `params.json`（固定口令、salt、nonce、UUID 种子、日期）、`ios/`（iOS 生成）、`android/`（Android 生成）、`expected/`（解开后的规范化 payload）。
- 清单：`manifest.json`，格式 `{version, count, vectors:[{id, path, sha256, androidAdapter, iosAdapter}]}`（spec Q7）。
- iOS 产品源码提交号：`<HOST_FILL_IOS_COMMIT>`（host 在生成并核对后填写）。

## 生成命令

全部参数与生成内容均为 **fictional-data**；固定口令仅供公开 fixture 使用。
从本 worktree 根目录执行，替换 host 已安装的 Simulator UDID：

```sh
TEST_RUNNER_FC_GOLDEN_OUT="$PWD/shared/contracts" \
xcodebuild test \
  -project ios/FineCoach.xcodeproj \
  -scheme FineCoachTests \
  -destination 'platform=iOS Simulator,id=<HOST_SIMULATOR_UDID>' \
  -derivedDataPath /tmp/FineCoachDD-S4Golden \
  -only-testing:FineCoachTests/InteropGoldenGeneratorTests
```

host 按既有运行约束先重启 Simulator，并从外层设置限时。`TEST_RUNNER_` 前缀使
`FC_GOLDEN_OUT` 进入 test runner；值必须是已存在的仓库 `shared/contracts` 绝对路径。
缺少变量、目录不存在或不是仓库目录时 `XCTSkip`，不计入常规 iOS 门禁的有效测试数。
参数损坏、自检失败和写入失败是 FAIL，不是 skip。本测试不进行网络访问。

生成器每次从参数独立生成两遍，先比较整个文件集合，再写入并逐文件读回；manifest 最后写入。
host 仍须在两个独立 test runner 进程中运行上述命令，比较两次全部输出的 SHA-256，
以验证跨进程确定性（不能只依据测试进程内部的重复生成断言）。
仅 host 实际生成、自检和 digest 比较通过后，才能将 golden 入库。
本次只提交生成器与参数，不预填二进制、digest 或 manifest。

## 输出约定

- 20 个 manifest entries：4 个成功 container、14 个错误 container、2 个独立 wire probe。
- container 为 `fcbk/ios/*.fcbk`、`fcpa/ios/*.fcpa`；扩展名用于测试，不改变文件 magic 或正式产品扩展名。
  两个 ios 目录各带 `fictional-data.txt` sidecar，供既有 fixture policy 检查加密文件；sidecar 不计入向量数。
- 每个成功 container 对应 `expected/*.json`：`meta.tags`、`plaintextSHA256`、有序 `frames`。
  每帧含 `section`、`jsonUTF8`（iOS 原始 JSON 文本）和 `value`（解码后的 JSON）。
  Android 必须按原顺序恢复帧头及 `jsonUTF8` 的 UTF-8 字节并匹配 plaintext digest；
  不得用外层 JSON 的重编码掩盖 FCBK/FCPA 的不同排序、转义或日期规则。
- `manifest.json` 沿用 s3 的必需字段，增加 `meta.tags`，每 entry 增加
  `kind`、`passwordKey`、`expectedPath` 或 `expectedError`。口令字段引用同格式的 `params.json`。
  adapter 是本批向量的稳定 dispatch key，不表示 Android reader 已实现。
- 错误 entry 不写 expected 文件，`expectedError` 是 iOS codec 错误 enum case 名。
  错口令文件与正常 NFC 文件字节相同，由 `passwordKey: wrongPassword` 区分。
- `*-wire.json` 是独立 JSON API probe，不是可导入的 backup/archive，adapter 为
  `s4.fcbk.wire` / `s4.fcpa.wire`。记录实际 iOS Date/UUID decode 接受情况、再编码文本、
  Date 编码精度、两种 RecurrenceTermination 和 Unicode 字典 JSON 原文。
  FCPA 直接用与产品相同配置的 Foundation JSONEncoder；FCBK 用产品 BackupJSONCodec。
  FCPA schema 没有非 ASCII key，故用明确标注的字典 probe 取证，不给产品 schema 添加字段。
  probe 的 expected JSON 是观察结果的副本；后续 Android adapter 须重放输入并与观察结果比较，
  仅比较两个副本不能证明互通。

覆盖与未验证项见 `android/docs/s4/T010.md`。
