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
  Writer self-test for `android-*` worktrees only. Waits up to 40 min for the
  lock (exit 3), 20 min run limit. Log: `$STATE/logs/agent-test-<worktree>-<time>.log`.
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

A Gradle daemon started inside a sandbox (for example by a writer running
`android-agent-test.sh`) inherits the sandbox's write limits. Never reuse it for
the host gate: `android-host.sh` runs `./gradlew --stop` before building.
