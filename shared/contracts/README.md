# FCBK / FCPA 互通 golden

iOS 与 Android 双向互通的固定向量（ADR-001 D2；S4 plan §3）。全部数据虚构（fictional-data）。

- 目录：`fcbk/`、`fcpa/`，各含 `params.json`（固定口令、salt、nonce、UUID 种子、日期）、`ios/`（iOS 生成）、`android/`（Android 生成）、`expected/`（解开后的规范化 payload）。
- 清单：iOS 为 `manifest.json`，Android 为独立的 `manifest-android.json`（iOS 生成器重跑不会覆盖），格式 `{version, count, vectors:[{id, path, sha256, androidAdapter, iosAdapter}]}`（spec Q7）。
- iOS 产品源码提交号：`38c8bec`（host 指定：生成 golden 时 iOS 产品源码的最后提交）。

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
iOS golden 已由 host 生成入库；Android vectors 由下述 opt-in JVM 测试生成。新一轮 iOS 生成仍须由 host 独立核对。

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

## Android 生成与验证（T014）

从本 worktree 根目录运行，使用已批准的 JDK21/SDK/缓存配置。生成测试总会完成内存往返、同参数两次生成以及与 iOS 密文/明文的字节比较；未设变量时不写文件，也不 skip。

```sh
FC_GOLDEN_OUT="$PWD/shared/contracts" \
  /Users/liyongqiang/gitrepo/ignacioli/FineCoach/.handoff/bin/agent-test.sh \
  interop.InteropAndroidGoldenWriterTests

/Users/liyongqiang/gitrepo/ignacioli/FineCoach/.handoff/bin/agent-test.sh \
  interop.FcbkGoldenTests interop.FcpaGoldenTests interop.CanonicalJsonTests \
  interop.InteropAndroidGoldenWriterTests

/Users/liyongqiang/gitrepo/ignacioli/FineCoach/.handoff/bin/agent-test.sh --task testDebugUnitTest
```

输出仅含 `fcbk/android/`、`fcpa/android/` 各 NFC/NFD 两条全 section container 和 fictional-data sidecar、独立 `manifest-android.json`（4 entries，同清单格式）。expectedPath 引用只读的 iOS `expected/`；Android ID 添加 `-android-`，通过 format/passwordKey/expectedPath 与 iOS entry 对齐。两端 4 条成功 entry 的 SHA-256 应逐条相等；iOS manifest 另有 14 错误及 2 wire entries，不能要求两个 manifest 总数相同。写入逐文件 atomic replace，manifest 最后发布并读回；目录整体不是事务，失败不得报告生成成功。

host 验证反向读取（不设 FC_GOLDEN_OUT；缺文件 FAIL，不是 skip）：

```sh
xcodebuild test \
  -project ios/FineCoach.xcodeproj \
  -scheme FineCoachTests \
  -destination 'platform=iOS Simulator,id=<HOST_SIMULATOR_UDID>' \
  -derivedDataPath /tmp/FineCoachDD-S4AndroidGolden \
  -only-testing:FineCoachTests/InteropAndroidGoldenReaderTests
```

host 先重启 Simulator、按既有流程限时；预期 2 tests / 0 failures / 0 skips。iOS build/runtime、Android 设备/provider 和真正数据库恢复不由 JVM golden 测试替代。
