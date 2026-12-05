#!/bin/bash
# android-agent-test.sh — writer self-test: run only this task's JVM test classes (not the full gate).
# Usage (from any directory inside an android-* FineCoach worktree):
#   scripts/gates/android-agent-test.sh StudentRepositoryTests [OtherTests ...]
#   full unit run before delivery (S2-D20, owner 2026-11-19): android-agent-test.sh --task testDebugUnitTest
#   approved verify-only task: android-agent-test.sh --task s0G8
# Rule: rerun after each change; stop and report if the same failure repeats 3 times; do not loop.
# The full host gate (build, lint, packaging) is still run by the host.
#
# Backend (FC_AGENT_TEST_BACKEND):
#   dsh-gate (default) — Gradle runs outside the writer's sandbox through the dsh-gate daemon
#     (test scope android-unit, action android-task), which takes the shared host lock itself.
#     The writer then needs no write access to the Gradle cache or to the Robolectric lock in $HOME.
#   gradle — legacy: Gradle runs in the caller's own process under the host lock. Host use only.
set -u
. "$(dirname "$0")/lib/host-lock.sh" || exit 2
ROOT=$PRIMARY
WT=$(git rev-parse --show-toplevel 2>/dev/null) || { echo "AGENT-TEST: not in a git worktree"; exit 2; }
case "$WT" in "$ROOT"/.claude/worktrees/android-*) ;; *) echo "AGENT-TEST: refuse: $WT is not an android-* worktree"; exit 2;; esac
[ $# -ge 1 ] || { echo "AGENT-TEST: usage: android-agent-test.sh <TestClass> [...]"; exit 2; }
BACKEND=${FC_AGENT_TEST_BACKEND:-dsh-gate}
case "$BACKEND" in dsh-gate|gradle) ;; *) echo "AGENT-TEST: unknown FC_AGENT_TEST_BACKEND=$BACKEND"; exit 2;; esac
CLASSES=()
# VISUAL_TASK_MODE: approved verify-only tasks. Keep this list equal to the dsh-gate android-task only.pattern.
TASK=testDebugUnitTest
if [ "$1" = "--task" ]; then
  [ $# -eq 2 ] || { echo "AGENT-TEST: --task requires one name"; exit 2; }
  case "$2" in testDebugUnitTest|s0G3|s0G4|s0G5|s0G6|s0G8|s0Room|s0Conformance|p7SideBySide|p4AddExerciseConformance|p4ExerciseLibraryConformance|p4TodayConformance|p4TodayS2Conformance|p4CalendarConformance|p4AppointmentEditorConformance|p4StudentListConformance|p4StudentDetailConformance|p4SessionDetailConformance|p4TrendsConformance|p4TodayS3Conformance|p4StudentDetailS3Conformance|p4BackupConformance|p4SharePreviewConformance|p4StudentDetailS4Conformance|p4ViewerHomeConformance|s0G1|p4WidgetSmallConformance|p4WidgetMediumConformance|lintDebug) TASK=$2 ;; *) echo "AGENT-TEST: task not allowed"; exit 2;; esac
else
  for c in "$@"; do
    [[ "$c" =~ ^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_*]+)?$ ]] || { echo "AGENT-TEST: bad test name: $c"; exit 2; }
    if [ "$BACKEND" = dsh-gate ] && [[ "$c" == *"*"* ]]; then echo "AGENT-TEST: wildcards are not accepted by dsh-gate; name the class (or Class.method): $c"; exit 2; fi
    CLASSES+=("com.ignacioli.finecoach.$c")
  done
fi
mkdir -p "$STATE/logs"
LOG=$STATE/logs/agent-test-$(basename "$WT")-$(date +%Y%m%d-%H%M%S).log
RESULTS=$WT/android/app/build/test-results/$TASK

# Summarize only result files written since $SINCE (epoch seconds). The dsh-gate path never
# deletes the results directory: another request for the same worktree may be writing it.
SINCE=0
mark() { SINCE=$(python3 -c 'import time; print(time.time())'); }
# In class mode, $1 is the requested class: suites of other classes (for example a host run in the
# same worktree that wrote results while the daemon waited for the host lock) are not counted.
summarize() {
python3 - "$RESULTS" "${SINCE:-0}" "${1:-}" <<'PY' | tee -a "$LOG"
import glob,os,re,sys
t=f=0; out=[]
want=re.split(r'[.*]', sys.argv[3].removeprefix('com.ignacioli.finecoach.'))[0] if sys.argv[3] else ''
for p in sorted(glob.glob(sys.argv[1]+'/*.xml')):
    if os.path.getmtime(p) < float(sys.argv[2] or 0): continue
    if want and not os.path.basename(p).startswith('TEST-com.ignacioli.finecoach.'+want): continue
    s=open(p,errors='replace').read()
    m=re.search(r'<testsuite name="([^"]+)" tests="(\d+)" skipped="(\d+)" failures="(\d+)" errors="(\d+)"',s)
    if m: t+=int(m[2]); f+=int(m[4])+int(m[5]); print(f"suite {m[1].split('.')[-1]} tests={m[2]} skipped={m[3]} failed={int(m[4])+int(m[5])}")
    for c in re.finditer(r'<testcase name="([^"]+)" classname="([^"]+)"[^>]*>\s*<(?:failure|error) message="([^"]*)"[^>]*>(.*?)</(?:failure|error)>',s,re.S):
        fr2=[l.strip() for l in c[4].split('\n') if 'com.ignacioli.finecoach' in l][:3]
        cause=[l.strip()[:200] for l in c[4].split('\n') if l.startswith('Caused by')][:1]
        out.append(f"FAIL {c[2].split('.')[-1]}.{c[1]}: {c[3][:300]} {cause} {fr2}")
print(f"total={t} failed={f}"); print('\n'.join(out[:12]))
if t==0: print("NO TEST RESULTS (compile error or no matching test class) — see log")
PY
}

# One dsh-gate request from the worktree root (dsh-gate resolves workdir against cwd).
# Daemon busy (75): wait, up to 40 min per request. Daemon lock timeout (73, 40 min): exit 3.
# Any other non-test failure (2 rejected, 68/69/70): print the log tail so it is not
# mistaken for a compile error. The run limit is the daemon's per-step timeoutMs.
gate() {
  local r start deadline
  start=$(wc -l < "$LOG")
  deadline=$(( $(date +%s) + 2400 ))
  while :; do
    mark  # each attempt: a busy reply returns at once, so the last mark is when our own run started
    (cd "$WT" && DSH_GATE_AGENT=${DSH_GATE_AGENT:-agent-test} dsh-gate "$@") >> "$LOG" 2>&1
    r=$?
    [ "$r" -eq 75 ] || break
    [ "$(date +%s)" -lt "$deadline" ] || { r=3; echo "AGENT-TEST: dsh-gate busy for 40 min; stop and report" | tee -a "$LOG"; return 3; }
    sleep 30
  done
  case "$r" in
    73) echo "AGENT-TEST: host lock busy for 40 min; stop and report" | tee -a "$LOG"; return 3;;
    2|68|69|70) echo "AGENT-TEST: dsh-gate refused or failed (exit $r); stop and report:"; tail -n +$((start + 1)) "$LOG" | tail -15;;
  esac
  tail -n +$((start + 1)) "$LOG" | grep -E '^e: ' | head -20
  return "$r"
}

if [ "$BACKEND" = dsh-gate ]; then
  command -v dsh-gate >/dev/null || { echo "AGENT-TEST: dsh-gate not found on PATH; stop and report"; exit 2; }
  rc=0
  if [ ${#CLASSES[@]} -eq 0 ]; then
    if [ "$TASK" = testDebugUnitTest ]; then gate test --scope android-unit; else gate run android-task --only "$TASK"; fi
    rc=$?
    echo "AGENT-TEST exit=$rc log=$LOG"
    if [ "$TASK" != testDebugUnitTest ]; then cat "$LOG"; fi
    summarize
  else
    # dsh-gate takes one --only filter per request: one request per class, summarized after each.
    for c in "${CLASSES[@]}"; do
      echo "AGENT-TEST class ${c#com.ignacioli.finecoach.}" | tee -a "$LOG"
      gate test --scope android-unit --only "$c"; r=$?
      [ "$r" -eq 0 ] || rc=$r
      summarize "$c"
      [ "$r" -eq 3 ] && break
    done
    echo "AGENT-TEST exit=$rc log=$LOG"
  fi
  exit $rc
fi

# Legacy in-process backend (host only).
ARGS=()
for c in ${CLASSES[@]+"${CLASSES[@]}"}; do ARGS+=(--tests "$c"); done
fc_android_env || exit 2
fc_lock_acquire 2400 "AGENT-TEST: host lock busy for 40 min; stop and report"
cd "$WT/android" || exit 2
rm -rf "$RESULTS"
perl -e 'alarm 1200; exec @ARGV' ./gradlew --offline -q -Pkotlin.compiler.execution.strategy=in-process ":app:$TASK" ${ARGS[@]+"${ARGS[@]}"} > "$LOG" 2>&1
rc=$?
echo "AGENT-TEST exit=$rc log=$LOG"
if [ "$TASK" != testDebugUnitTest ]; then cat "$LOG"; fi
grep -E '^e: ' "$LOG" | head -20
summarize
exit $rc
