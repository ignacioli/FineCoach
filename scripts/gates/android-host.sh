#!/bin/bash
# usage: android-host.sh <worktree-path-or-name> <logname> [extra gradle tasks...]
# Android full host gate under the shared host lock (serializes host Gradle runs sharing one GRADLE_USER_HOME).
# A bare name resolves to <primary>/.claude/worktrees/<name>.
. "$(dirname "$0")/lib/host-lock.sh" || exit 2
[ $# -ge 2 ] || { echo "usage: android-host.sh <worktree-path-or-name> <logname> [extra gradle tasks...]"; exit 2; }
case "$1" in */*) WTDIR=$1;; *) WTDIR=$PRIMARY/.claude/worktrees/$1;; esac
WTNAME=$(basename "$WTDIR")
if [ -z "${FC_ANDROID_HOST_INNER:-}" ]; then
  fc_lock_acquire
  FC_ANDROID_HOST_INNER=1 perl -e 'alarm 1800; exec @ARGV' "$0" "$@"
  exit $?
fi
cd "$WTDIR/android" || exit 9
fc_android_env || exit 2
mkdir -p "$STATE/logs"
L=$STATE/logs/$2.log; shift 2
mkdir -p "$(dirname "$L")"
T=${TMPDIR:-/tmp}
G(){ perl -e 'alarm shift; exec @ARGV' "$@"; }
{
# 2026-12-01: a daemon started by a sandboxed writer (agent-test.sh under Codex seatbelt) inherits its
# write limits; never reuse it for the host gate.
./gradlew --stop -q > /dev/null 2>&1
G 900 ./gradlew --offline assembleDebug assembleRelease assembleDebugAndroidTest lint -q > "$T/fc1-$WTNAME-b.log" 2>&1; echo "BUILD exit=$?"; grep -E '^e:|What went wrong' -A3 "$T/fc1-$WTNAME-b.log" | head -30
rm -rf app/build/test-results/testDebugUnitTest  # never summarise a previous run
# 2026-12-03: force-run every named gate task with the per-task `--rerun`, not `--rerun-tasks`. The latter
# also rebuilt the dependencies (compile, packageRelease) that the BUILD step had just produced. A/B on
# the same commit: same 1379 tests and gate counts, and UNIT took 268s instead of 318s.
RERUN=(); for t in :app:testDebugUnitTest :app:s0G1 :app:s0G2 :app:s0G6 :app:s0Room :app:s0SeedIsolation "$@"; do RERUN+=("$t" --rerun); done
G 1500 ./gradlew --offline "${RERUN[@]}" > "$T/fc1-$WTNAME-u.log" 2>&1; echo "UNIT exit=$?"
grep -E 's0G[0-9]+:|s0Room:|s0SeedIsolation:|FAILED|^e:|What went wrong' -A1 "$T/fc1-$WTNAME-u.log" | head -30
[ -d app/build/test-results/testDebugUnitTest ] || echo "testDebugUnitTest NOT RUN (an earlier task failed; see What went wrong above)"
shopt -s nullglob; for f in app/build/test-results/testDebugUnitTest/TEST-*.xml; do grep -o 'testsuite name="[^"]*" tests="[0-9]*" skipped="[0-9]*" failures="[0-9]*" errors="[0-9]*"' "$f"; done | sed 's/com.ignacioli.finecoach.//' | awk '$5!="failures=\"0\""||$6!="errors=\"0\""||$4!="skipped=\"0\""{print "BAD",$0} /InfrastructureConfiguration|CapabilityManifest|PrivacySourceScan|StorageValue|ScopeBoundary|Domain/{print} {split($3,a,"\"");t+=a[2]} END{print "total="t}'
} > "$L" 2>&1
cat "$L"
