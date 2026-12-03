# Host gate scripts

Wrappers that run the Android and iOS acceptance gates on the host under one
shared lock, so Gradle and Xcode runs never overlap. They contain no
machine-specific paths; everything is resolved at run time or taken from the
environment.

## Entry points

- `android-host.sh <worktree-path-or-name> <logname> [extra gradle tasks...]`
  Full Android host gate (build, lint, packaging, unit tests, summary). A bare
  name resolves to `<primary>/.claude/worktrees/<name>`. Waits for the lock with
  no limit; 30 min overall limit. Log: `$STATE/logs/<logname>.log`.
- `android-agent-test.sh <TestClass> [...]` or `--task <allowed task>`
  Writer self-test for `android-*` worktrees only. By default Gradle runs
  outside the writer's sandbox through dsh-gate (test scope `android-unit`,
  one request per class, no wildcards; action `android-task` for `--task`), so the writer
  needs no write access to the Gradle cache or `~/.robolectric-download-lock`.
  The dsh-gate daemon takes the shared host lock and enforces the run limit
  (per-step `timeoutMs`); the script exits 3 when the daemon stays busy or the
  lock stays held for 40 min. It never deletes the results directory (another
  request may be writing it); it counts only result files written after its own
  request started and, per class, only that class's suites. The daemon runs `gradlew`, the build scripts and
  the test code from the writer's worktree outside the writer's sandbox, under
  dsh-gate's own Seatbelt write limits (the worktree plus the Gradle cache and
  the Robolectric lock): writer-controlled build code can still write the
  Gradle cache, so the host gate must not trust that cache more than before. `FC_AGENT_TEST_BACKEND=gradle` runs Gradle
  in-process under the host lock instead (host use only). Log:
  `$STATE/logs/agent-test-<worktree>-<time>.log`.
- `ios-host.sh <worktree> <logbase> [build|unit|integration|all]`
  iOS build, `FineCoachTests` and `FineCoachIntegrationTests` with a simulator
  reboot before each test step and one retry when the runner hangs with 0 tests
  run (IOS-101). Exit 2 if no simulator is configured, 3 if the lock stays busy
  for 40 min.

`lib/host-lock.sh` is the shared helper (primary checkout, state dir, lock,
Android toolchain).

## Environment

| Variable | Meaning | Default |
| --- | --- | --- |
| `FC_STATE_DIR` | Local state dir holding `locks/` and `logs/` | `<primary checkout>/.handoff` |
| `FC_JAVA_HOME` | JDK 21 home for Android gates | `$JAVA_HOME`, then `/usr/libexec/java_home -v 21` |
| `FC_IOS_SIM` / `SIM` | iOS simulator UDID or name (required for `ios-host.sh`) | none |
| `DD` | Xcode DerivedData path for `ios-host.sh` | `${TMPDIR:-/tmp}/FineCoachDD-iosgate-<worktree>` |
| `GRADLE_USER_HOME` | Gradle home shared by Android gates | `~/.cache/finecoach-android/gradle-home` |
| `ANDROID_USER_HOME` | Android user home | `~/.cache/finecoach-android/android-user-home` |

## Shared host lock

All three scripts take the `mkdir` lock `$STATE/locks/host.lock` and release it
on exit. The primary checkout is found from `git rev-parse --git-common-dir`, so
the lock and logs are the same from any worktree.

## Gradle daemon rule

A Gradle daemon started inside a sandbox (for example by
`android-agent-test.sh` with `FC_AGENT_TEST_BACKEND=gradle` in a writer's
sandbox) inherits the sandbox's write limits. Never reuse it for
the host gate: `android-host.sh` runs `./gradlew --stop` before building.
