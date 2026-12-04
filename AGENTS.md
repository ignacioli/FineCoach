# FineCoach Repository Instructions

## Project

FineCoach (精练教练) is a local-first iPhone app for recording gym classes. One coach keeps student records on the device. The app can also open a read-only personal training archive.

Do not infer accounts, a backend, cloud sync, telemetry, or a separate student client. Do not add product behavior, fields, permissions, or lifecycle states that this repository does not already implement. Ask the product owner first, and record the decision in this repository before designing or building it.

## What this repository contains

M1-A (core class recording) was accepted on 2026-08-30. M1-B (coach operations) was accepted on 2026-10-03; the product owner did not run a separate physical-device acceptance for that slice. M2 (personal training archive) was accepted on 2026-10-11, including a simulator walkthrough and physical-device acceptance on the product owner's iPhone XS Max. `ios/VALIDATION.md` records the evidence and the known gaps.

The shipped stack is native Swift/SwiftUI on iOS 18.0+, using Apple frameworks only and local Core Data persistence. The product owner approved a native Android port on 2026-11-02 in ADR-001 (`specs/007-android-port/adr-001-android-and-macos-port.md`, D1, Q1–Q3, Q7): Kotlin + Jetpack Compose, `minSdk 31` (Android 12), SQLite + Room. The approved locations are `android/` beside `ios/`, and `shared/` for shared test vectors and contract samples; all samples use fictional data. Do not create the `android/` project before the S0 spec is approved. The port does not change iOS product code; iOS interoperability and shared-vector tests may be added. `targetSdk` and the design-token intermediate format remain undecided until S0; the Android Live Activity counterpart remains undecided until S5 (Q5).

macOS scope is only the existing iPhone app running on Apple Silicon Macs through TestFlight (ADR-001 D3). Do not change code or create a Mac target for this validation; Mac Catalyst requires a later decision.

In-repository authority:

- `design/` is the visual source (product-owner decision, 2026-09-22). `design/design-system/README.md` defines color, typography, spacing, radius, icon, and component values. `design/m1-b-hifi/` holds the approved hi-fi screens, equipment icons, and design notes. `design/m2-hifi/` holds the M2 screens and the implementation map. The visual and experience scorecards are the product owner's private working documents and are not part of this repository.
- `design/design-system/components.md` is the component anatomy: stable `DS-*` ids, parts and reading order, variants, states, invariants, reuse boundaries, code mapping, and the visual workflow. Token values stay in `design/design-system/README.md`; structure lives in `components.md`.
- The Penpot file「M1-B G5 Design」must stay in sync with any design-system change. Code, `design/`, and that Penpot file must not drift apart.
- `ios/VALIDATION.md` is the acceptance record. Simulator results and physical-device results are separate.

## Visual work: component-first

Every task that creates or changes user-visible UI follows `design/design-system/components.md` §1 before editing:

1. **Read before editing.** Read the affected approved screens (`design/*/screens/*.png`), the relevant `README.md` sections, and the affected `components.md` entries. Tokens alone do not define layout; anatomy does.
2. **Classify by design delta, not by wording.** Decide per affected component whether the work is (A) 0→1 design, (B) revision of an approved design, (C) documentation backfill for an unchanged approved design, or (D) implementation drift repair; then whether each component is reused, extended, newly shared, or feature-owned. State the rationale yourself; routine human confirmation of the classification is not required. A and B need product-owner design review in Penpot before code; C and D do not repeat visual approval. Never change the design to legitimize drifted code.
3. **Anatomy before code.** A component's `components.md` entry (or the milestone `implementation-map.md` entry for a feature-owned component; for Android, the `android/docs/feature-components.md` registry) is finalized before code that depends on it. Feature views compose `DS-*` components and tokens only; repeated hand-built structure is a missing component — register it in `components.md` §5 instead of copying it again.
4. **Validate components first, then sample pages.** L0 token and L1 component-contract checks are automated and must pass first (add or update a component-level test for each automatable invariant you introduce). L2 page composition relies on `DesignValueScanTests` plus the composition list in the execution record. Each checkpoint carries an entry and layout map (one line per new interaction: screen, visible control, identifier, data mutation, width owner) instead of a human walkthrough. L3 human review is reserved for new design decisions, a milestone's named core screens when first implemented, one consolidated walkthrough before milestone acceptance, and specific doubts the agent names — not for every page or every checkpoint.
5. **Record the five-line execution record** (`components.md` §1.5) with the change, in the milestone implementation map when that file exists. Record actual results, not intentions. Android execution records (task evidence, implementation and entry/layout maps, checkpoint summaries) go to the slice's `evidence/` directory in the private specs repository, never to `android/docs/` or `android/README.md`.

Ask the product owner one targeted question only for a real authority conflict, an undecidable design delta that changes the approach, or an unapproved substantive design decision; keep doing work that does not depend on the answer.

## Product rules

- Core workflows stay usable offline. Accounts, servers, cloud sync, telemetry, remote logging, and network-dependent core behavior need a product-owner decision and a threat assessment recorded in this repository.
- A confirmed change must be durably recoverable. Do not report success, completion, delivery, import, restore, or deletion until that result is durable and verified. Restore and other destructive operations keep the last valid state until the candidate has passed integrity checks.
- FCBK backups and FCPA archives are frozen, bidirectional iOS–Android interoperability formats (ADR-001 D2). The existing iOS formats are the contract. Before changing either format, update the contract and raise its version, then update both platforms.
- User-visible state, error, selection, and danger must not rely only on color. Touch targets are at least 44 by 44 points. Text scales with Dynamic Type.
- Store distribution and a manual VoiceOver script are not acceptance gates unless the product owner adds them. Do not add VoiceOver-only features. The signing team is the paid Developer Program team `L5VL8A64P3` (S2-D04); Personal Team local signing remains an accepted install path. `ITSAppUsesNonExemptEncryption` is `NO` by product-owner decision (2026-11-30, `docs/distribution/testflight-readiness.md` D3 option B): the app uses only Apple-provided encryption for local files; any other encryption needs a new product-owner decision on this key before it ships.
- Simulator or configuration evidence is not physical-device, runtime, or acceptance evidence. Name the environment and its limits.
- Do not weaken assertions, shrink the agreed scope, or hide known failures to make a check pass.

## Domain language

- Keep Appointment (a scheduled class) distinct from Session (an actual class record).
- Use stable terms for Coach, Student, class scheduling, completed training, exercises, sets, packages, and shared records.
- If a term or relationship changes, record it in the in-repository document that uses it. Do not decide domain language only in code.
- When design notes, acceptance records, and code disagree, surface the conflict. Do not silently pick one reading.

## Privacy and safety

- Treat Coach or Student identity, body information, injuries, notes, schedules, and training history as sensitive.
- Do not expose sensitive content in logs, notification bodies, analytics, filenames, fixtures, screenshots, or generated share artifacts. Tests and documentation use fictional data.
- Share, export, notification, and other handoffs use an explicit allowlist and the smallest disclosure that the app already implements. Do not claim delivery, deletion, or revocation that the app cannot verify.
- Body data never appears in a share report, and there is no UI path that unlocks it.
- Exercise content and media need reviewable provenance and license evidence before distribution. A repository license is not that evidence.
- Android follows the same privacy and offline rules as iOS (ADR-001 Q8–Q10): no network calls, `INTERNET` permission, or network APIs. Networking requires a product-owner decision and threat assessment. Disable Auto Backup and device migration with `android:allowBackup="false"` plus `android:dataExtractionRules` excluding all domains in `cloud-backup`, `device-transfer`, and `cross-platform-transfer platform="ios"`; validate the cross-platform rule syntax in S0 as recorded in ADR-001 §6.1. Device replacement uses an explicitly exported FCBK encrypted backup. Cover recent-task thumbnails only: API 33+ uses `Activity.setRecentsScreenshotEnabled(false)`, API 31/32 uses a cover on `onPause` (validate in S0). Do not use `FLAG_SECURE` or prohibit screenshots.

## Change workflow

1. Read the relevant code, tests, and in-repository design notes. Use `ios/VALIDATION.md` as the acceptance record. Something that is not written in this repository is not approved.
2. Ask before decisions that alter product behavior, UX, roles, persistence, compatibility, dependencies, security, privacy, or domain language.
3. When a decision is approved, update the in-repository document that should carry it. Do not leave it only in code or conversation.
4. After implementation begins, inspect the relevant execution path, call sites, data constraints, and tests before editing.
5. Make the smallest change that satisfies the agreed behavior and update tests whenever behavior changes.
6. Run the narrowest relevant validation discovered from repository tooling and state what was not verified.

When code is introduced, document the canonical setup, build, test, lint, and formatting commands here. Do not invent commands before the toolchain exists.

Android 命令从 `android/` 运行；先按 `android/README.md` 配置批准的 JDK21、SDK 与缓存，在宿主机运行：

```sh
./gradlew assembleDebug lint
./gradlew :app:testDebugUnitTest --tests '*InfrastructureConfigurationTests'
./gradlew :app:testDebugUnitTest --tests '*EnvironmentSmokeTests' --tests '*PlatformCryptoAvailabilityTests' --tests '*PlatformCryptoParityTests'
./gradlew :app:s0EnvironmentSmoke
```

`s0EnvironmentSmoke` 仅 verify；缺负责人 environment 基线、record=true、0 tests 或 skip 均失败。报告在 `app/build/test-results/s0EnvironmentSmoke/`。负责人专用 record 命令见 `android/README.md`，agent 禁止运行。

设备测试一律用 `am instrument`，不用 `connectedDebugAndroidTest`（负责人 2026-11-04 裁决，避免 UTP 未批准 alpha 依赖）。仅连接一个指定设备，记录 serial/API/build、APK digest 与 provider；当前 KDF 流程：

```sh
./gradlew assembleDebug assembleDebugAndroidTest
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class com.ignacioli.finecoach.PlatformCryptoParityInstrumentedTests com.ignacioli.finecoach.test/androidx.test.runner.AndroidJUnitRunner
```

检查 instrumentation 文字结果非空、0 failures/errors/skips（当前预期 `OK (2 tests)`），不能只看 adb 退出码。JVM host smoke 不替代设备/provider 证明。

## Operational constraints

These apply to every coding tool and are not stated in the sections above.

- No `Co-Authored-By` or other AI-attribution trailers in any commit message or pull request description.
- Do not discard uncommitted changes without explicit confirmation.
- Green unit and integration tests are not checkpoint completion without the entry and layout map in `design/design-system/components.md` §1.4. `VisionHarnessTests` asserts design-token hex values and WCAG contrast ratios only. Do not describe Feature UI as visually verified unless a human looked; say so when that has not happened.
- Do not add a forced red/green test-order gate, a full UI automation matrix, a fault-injection matrix, a 20-restart matrix, or a new performance-stress matrix unless the product owner asks. Do not add ViewInspector structural assertions on Feature screens unless explicitly requested.
- Do not accept UX or UI work with a repeated screenshot-compare-fix loop. A one-shot, checklist-based model review of a screenshot is allowed; repeated screenshotting means stop and run a retrospective (product owner, 2026-11-10, S1-D25). Visual conformance against the approved design (`design/`) is never deferred; details in `CLAUDE.md`.
- Android has the explicitly approved exceptions in ADR-001 Q11/Q12, detailed in `CLAUDE.md`: product-owner-approved screenshot baselines with automated pixel comparison, and Compose UI tests (Robolectric) for the entry and layout map. Only the product owner approves and updates baselines; agents must not modify them. Deterministic pixel comparison is not the prohibited screenshot-judge-fix loop. The Feature-screen structural-assertion restriction does not apply to these Android entry and layout tests; the map remains in the execution record. iOS rules are unchanged.
- A data-changing action must be reachable from a visible control (a button, a swipe action, or a visible menu). A long-press `.contextMenu` alone is not a UI path.
- When a required behavior is ambiguous between an automatic side effect and an explicit coach confirmation, and the effect is hard to reverse (ending a course package's credits, deleting something, or changing billing-adjacent state), ask the product owner. Creating a new course package must not silently end the current package.
- A design-system change goes into `design/` and is backfilled into the Penpot file「M1-B G5 Design」in the same round.
- `project.pbxproj` and `.xcdatamodel` files are XML and do not merge. Do not edit them concurrently.
- A specification or design revision lists what it removes as well as what it adds: one line per difference with location, current state, target, rationale, and whether it changes or is deliberately kept. A revision that only adds controls is incomplete.
- Never launch the app with `-FineCoachResetStore` on the product owner's device; it erases their data. On a simulator it also erases existing test data.

## Project agents

- Use `mobile-ux-designer` during discovery and approved feature design for iOS-first journeys, interaction states, accessibility, prototypes, and usability validation.
- Use `mobile-solution-architect` when the product owner has asked for a technical approach, to record that approach and any focused architecture decisions.
- Use `ios-swiftui-dev` for iOS implementation in this repository. The shipped iOS stack is native Swift and SwiftUI. Android uses the separately approved stack in ADR-001 D1.
- Use `mobile-code-reviewer` only when the user explicitly asks for a mobile code review. Do not launch it after ordinary implementation. When that explicit review is requested, use it instead of `code-reviewer` or `fs-reviewer` for mobile UI, lifecycle, persistence, or platform-API changes.
- Use `mobile-reliability-tester` after an executable mobile slice exists for lifecycle, migration, offline, permission, accessibility, and device/simulator evidence.
- Use `mobile-privacy-security-reviewer` as an independent read-only gate for architecture and implementation milestones involving sensitive data or platform privacy controls.
- Android implementation follows the approved ADR-001 D1/D2 stack and interoperability contract, with an approved spec → plan → tasks for each slice. Do not create the `android/` project before the S0 spec is approved. Agent runs follow the slice run-list approval in `CLAUDE.md` (ADR-001 Q13); commit, merge, and push still require approval each time.

## Dispatcher (any agent)

- S1-D101 hybrid: Codex `gpt-6.1-sol` medium dispatches day to day as PM, chief engineer, and designer; Claude handles Penpot/design backfill, milestone review, and diagnosis after a subtask stalls for 2+ rounds. During shadowing, Claude reviews Codex decisions.
- Shared memory: live, writable copy `/Users/liyongqiang/gitrepo/ignacioli/specs-memory/FineCoach/agent-memory/` in the long-lived specs worktree `/Users/liyongqiang/gitrepo/ignacioli/specs-memory` (branch `memory/live`); read `MEMORY.md` first each session, then relevant entries. Write there, commit on `memory/live`, and merge into specs `main` with `--no-ff` at checkpoints; never edit specs `main` directly (see the memory `README.md`). Untagged entries apply to both; honor `metadata.applies_to` for tool-specific mechanics.
- Read and record decisions in the primary checkout's `.handoff/decisions/android-port.md`; prompts go in `.handoff/prompt/`, reports in `.handoff/subagent/`, logs and last messages in `.handoff/logs/`; current dispatcher state is `.handoff/dispatcher/HANDOFF.md`.
- Use `.handoff/bin/codex-run.sh <cwd> <prompt> <logbase>` and `codex-resume.sh <cwd> <session-id> <prompt> <logbase>`; use `cursor-run.sh <cwd> <prompt> <logbase> --mode ask` for Cursor review. Resume the existing run instead of creating a duplicate writer; independently check `git status --short` and `git log --oneline` before and after resuming.
- One writer owns a phase/worktree. Codex writes + Cursor reviews; when Codex quota is exhausted, Cursor writes + dsh reviews. Author and reviewer must differ; the dispatcher must not review its own implementation. Parallel writers need disjoint files AND no semantic dependency; send fixes to the owning writer.
- The owner approves each slice's run list (task, agent, model, worktree, branch); listed runs need no repeated approval, off-list runs do. Choose reasoning effort by risk; keep prompts bounded and name allowed files, approved screens PNGs, anatomy entries, and `design/` assets.
- Writers self-test through `scripts/gates/android-agent-test.sh`; dispatcher host acceptance uses `scripts/gates/android-host.sh` (Android) and `scripts/gates/ios-host.sh` (iOS) with the shared host lock; the `.handoff/bin/` entry points remain as local wrappers. Read fresh reports, counts, skips, hashes, and diffs independently; an agent summary or wrapper exit alone is insufficient. Check sandbox capability before assuming host/device access.
- Long runs use `~/.local/bin/agent-watchdog` with `WATCHDOG_REPEAT_LIMIT=0`; launch `.handoff/bin/idle-check.sh <watchdog.log> <process-pattern> 300` alongside every launch. Set limits per task (normally max 1800 s, stall 600 s), inspect alarms instead of periodic model patrols; launcher defaults are not the policy.
- At 20 minutes check direction and scope; after two unclear/repeating failed rounds, stop before a third attempt, print the retrospective and falsifiable hypotheses, and escalate stalled diagnosis to Claude. Clear-cause progress is reported separately; never blindly raise timeouts or tune screenshots to pass.
- Android visuals target approved `design/`, with registered AD-xx platform deltas. Before core-screen owner review, provide matching fixtures/viewport, layer-to-rendered geometry evidence and a design/Android/difference sheet; do not defer conformance. See `CLAUDE.md` for the full visual and checkpoint procedures and tool-specific mechanics.
- Under Git checkpoint pre-authorization, green gates plus independent review allow topic commits and `git merge --no-ff` into clean local `main`; remove a merged clean worktree afterward. Push/PR/remote merge, new design/baselines, dependency/version exceptions, privacy boundaries, and ambiguous consequential behavior still require the owner. Explicit task restrictions override this permission.

## Git

- Do not commit unless explicitly requested, except under the checkpoint pre-authorization below.
- Keep commits and pull requests scoped to one concern and reference the relevant decision recorded in this repository.
- Preserve unrelated and untracked work.

**Protected primary branch.** Do not modify tracked files, stage, or commit on `main` or `master`. The remote `origin` is the public GitHub repository. Do not push, merge into `main`, delete specs files, or rewrite history without product-owner approval. Use the local `main` tip, then create a topic branch (prefer a dedicated git worktree) before changing tracked files. Direct commits to the primary branch are forbidden. Gitignored local state on the primary checkout is allowed.

**Checkpoint pre-authorization (product owner, 2026-11-04).** After a checkpoint's gates are green and an independent review has passed, an agent may commit to its topic branch and merge that branch into the local `main` without asking again. Merging must use `git merge` (no rebase or history rewrite), and the primary checkout must be clean first. Push, pull requests, and merges into the remote stay subject to product-owner approval, batched per milestone. Design decisions, screenshot baselines, dependency or version exceptions, privacy boundaries, and ambiguous consequential behavior still need the product owner.

**Local toolchain bootstrap.** After `git worktree add`, and before using project skills, `.handoff`, or subagents in that worktree, run `scripts/bootstrap-local-worktree.sh` with the worktree as `cwd`. The script links ignored runtime subtrees from the primary checkout and skips missing sources. Do not symlink entire ignored toolchain directories; the script chooses the subtrees. Agents: run `ig-worktree-gate` before tracked-file edits.

## iOS setup validation

Run these commands from the repository root. Device SDK builds use `CODE_SIGNING_ALLOWED=NO` so setup validation does not require a signing team; use a real signing configuration separately for device installation.

```sh
xcodebuild -project ios/FineCoach.xcodeproj -list
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoach -showTestPlans
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachTests -showTestPlans
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachIntegrationTests -showTestPlans
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachUITests -showTestPlans
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoach -configuration Debug -sdk iphoneos -derivedDataPath /tmp/FineCoachDD-AppDebug CODE_SIGNING_ALLOWED=NO build
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoach -configuration Release -sdk iphoneos -derivedDataPath /tmp/FineCoachDD-AppRelease CODE_SIGNING_ALLOWED=NO build
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachTests -configuration Debug -sdk iphoneos -derivedDataPath /tmp/FineCoachDD-Unit CODE_SIGNING_ALLOWED=NO build-for-testing
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachIntegrationTests -configuration Debug -sdk iphoneos -derivedDataPath /tmp/FineCoachDD-Integration CODE_SIGNING_ALLOWED=NO build-for-testing
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachIntegrationTests -configuration Release -sdk iphoneos -derivedDataPath /tmp/FineCoachDD-IntegrationRelease CODE_SIGNING_ALLOWED=NO build-for-testing
xcodebuild -project ios/FineCoach.xcodeproj -scheme FineCoachUITests -configuration Debug -sdk iphoneos -derivedDataPath /tmp/FineCoachDD-UI CODE_SIGNING_ALLOWED=NO build-for-testing
! nm -j /tmp/FineCoachDD-AppRelease/Build/Products/Release-iphoneos/FineCoach.app/FineCoach | rg 'FaultInjection|FaultInjector|persistenceWriterSave|generationMetadataWrite|currentPointerReplace'
xcrun swift-format lint --configuration .swift-format --recursive --parallel --strict ios/FineCoachApp ios/FineCoachTests ios/FineCoachIntegrationTests ios/FineCoachUITests ios/TestSupport
xcrun swift-format format --configuration .swift-format --recursive --parallel --in-place ios/FineCoachApp ios/FineCoachTests ios/FineCoachIntegrationTests ios/FineCoachUITests ios/TestSupport
```

The four test plans are kept under `ios/FineCoach.xcodeproj/xcshareddata/xctestplans/` for project organization and mirrored at the Xcode project package root because Xcode 26 resolves the shared-scheme `container:` references from that package-root location. Do not run `xcodebuild test` as a substitute for physical-device acceptance; simulator/runtime availability and physical-device evidence are separate gates.
