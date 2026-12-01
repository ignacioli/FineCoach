#!/bin/bash
# android-agent-test.sh — writer self-test: run only this task's JVM test classes under the host lock (not the full gate).
# Usage (from any directory inside an android-* FineCoach worktree):
#   scripts/gates/android-agent-test.sh StudentRepositoryTests [OtherTests ...]
#   full unit run before delivery (S2-D20, owner 2026-11-19): android-agent-test.sh --task testDebugUnitTest
# Rule: rerun after each change; stop and report if the same failure repeats 3 times; do not loop.
# The full host gate (build, lint, packaging) is still run by the host.
set -u
. "$(dirname "$0")/lib/host-lock.sh" || exit 2
ROOT=$PRIMARY
WT=$(git rev-parse --show-toplevel 2>/dev/null) || { echo "AGENT-TEST: not in a git worktree"; exit 2; }
case "$WT" in "$ROOT"/.claude/worktrees/android-*) ;; *) echo "AGENT-TEST: refuse: $WT is not an android-* worktree"; exit 2;; esac
[ $# -ge 1 ] || { echo "AGENT-TEST: usage: android-agent-test.sh <TestClass> [...]"; exit 2; }
ARGS=()
# VISUAL_TASK_MODE: approved verify-only tasks, under the same host lock.
TASK=:app:testDebugUnitTest
if [ "$1" = "--task" ]; then
  [ $# -eq 2 ] || { echo "AGENT-TEST: --task requires one name"; exit 2; }
  case "$2" in testDebugUnitTest|s0G3|s0G4|s0G5|s0G6|s0G8|s0Room|s0Conformance|p7SideBySide|p4AddExerciseConformance|p4ExerciseLibraryConformance|p4TodayConformance|p4TodayS2Conformance|p4CalendarConformance|p4AppointmentEditorConformance|p4StudentListConformance|p4StudentDetailConformance|p4SessionDetailConformance|p4TrendsConformance|p4TodayS3Conformance|p4StudentDetailS3Conformance|s0G1) TASK=":app:$2" ;; *) echo "AGENT-TEST: task not allowed"; exit 2;; esac
else
  for c in "$@"; do
    [[ "$c" =~ ^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_*]+)?$ ]] || { echo "AGENT-TEST: bad test name: $c"; exit 2; }
    ARGS+=(--tests "com.ignacioli.finecoach.$c")
  done
fi
fc_android_env || exit 2
mkdir -p "$STATE/logs"
LOG=$STATE/logs/agent-test-$(basename "$WT")-$(date +%Y%m%d-%H%M%S).log
fc_lock_acquire 2400 "AGENT-TEST: host lock busy for 40 min; stop and report"
cd "$WT/android" || exit 2
rm -rf app/build/test-results/testDebugUnitTest
if [ "$TASK" = ":app:testDebugUnitTest" ]; then
  perl -e 'alarm 1200; exec @ARGV' ./gradlew --offline -q -Pkotlin.compiler.execution.strategy=in-process "$TASK" ${ARGS[@]+"${ARGS[@]}"} > "$LOG" 2>&1
else
  perl -e 'alarm 1200; exec @ARGV' ./gradlew --offline -q -Pkotlin.compiler.execution.strategy=in-process "$TASK" > "$LOG" 2>&1
fi
rc=$?
echo "AGENT-TEST exit=$rc log=$LOG"
if [ "$TASK" != ":app:testDebugUnitTest" ]; then cat "$LOG"; fi
grep -E '^e: ' "$LOG" | head -20
python3 - "$WT/android/app/build/test-results/${TASK##*:}" <<'PY' | tee -a "$LOG"
import glob,re,sys
t=f=0; out=[]
for p in sorted(glob.glob(sys.argv[1]+'/*.xml')):
    s=open(p,errors='replace').read()
    m=re.search(r'<testsuite name="([^"]+)" tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)"',s)
    if m: t+=int(m[2]); f+=int(m[4])+int(m[5]); print(f"suite {m[1].split('.')[-1]} tests={m[2]} skipped={m[3]} failed={int(m[4])+int(m[5])}")
    for c in re.finditer(r'<testcase name="([^"]+)" classname="([^"]+)"[^>]*>\s*<(?:failure|error) message="([^"]*)"[^>]*>(.*?)</(?:failure|error)>',s,re.S):
        fr=[l.strip() for l in c[4].split('\n') if 'com.ignacioli.finecoach' in l and 'Test' not in l.split('(')[0][-10:]][:2]
        fr2=[l.strip() for l in c[4].split('\n') if 'com.ignacioli.finecoach' in l][:3]
        cause=[l.strip()[:200] for l in c[4].split('\n') if l.startswith('Caused by')][:1]
        out.append(f"FAIL {c[2].split('.')[-1]}.{c[1]}: {c[3][:300]} {cause} {fr2}")
print(f"total={t} failed={f}"); print('\n'.join(out[:12]))
if t==0: print("NO TEST RESULTS (compile error or no matching test class) — see log")
PY
exit $rc
