#!/bin/bash
# ios-host.sh <worktree> <logbase> [build|unit|integration|all]
# iOS acceptance gate: xcodebuild build (simulator) + FineCoachTests + FineCoachIntegrationTests.
# The test simulator is rebooted before each test step; hard limit 20 min per step.
# Shares the host lock with android-agent-test.sh and android-host.sh so Android and iOS gates do not run together.
# Simulator: FC_IOS_SIM (or SIM) = simulator UDID or name. No default is stored in the repository.
set -u
. "$(dirname "$0")/lib/host-lock.sh" || exit 2
[ $# -ge 2 ] || { echo "usage: FC_IOS_SIM=<simulator udid|name> ios-host.sh <worktree> <logbase> [build|unit|integration|all]"; exit 2; }
SIM=${FC_IOS_SIM:-${SIM:-}}
[ -n "$SIM" ] || { echo "IOS-GATE: set FC_IOS_SIM (or SIM) to the test simulator UDID or name"; echo "usage: FC_IOS_SIM=<simulator udid|name> ios-host.sh <worktree> <logbase> [build|unit|integration|all]"; exit 2; }
WT=$1; LOG=$2; WHAT=${3:-all}
mkdir -p "$(dirname "$LOG")"
DD=${DD:-${TMPDIR:-/tmp}/FineCoachDD-iosgate-$(basename "$WT")}
DEST="platform=iOS Simulator,id=$SIM"
fc_lock_acquire 2400 "IOS-GATE: host lock busy 40 min"
cd "$WT" || exit 9
# 2026-11-30 IOS-101: integration intermittently "test runner hung before establishing connection" (4 of 11 runs, 0 tests run).
# Uninstall the previous host app, boot, then launch and close a system app to warm up before the tests start.
reboot_sim() {
  xcrun simctl terminate "$SIM" com.finecoach.app >/dev/null 2>&1; xcrun simctl uninstall "$SIM" com.finecoach.app >/dev/null 2>&1
  xcrun simctl shutdown "$SIM" >/dev/null 2>&1; xcrun simctl boot "$SIM" && xcrun simctl bootstatus "$SIM" -b >/dev/null
  xcrun simctl launch "$SIM" com.apple.Preferences >/dev/null 2>&1; sleep 5; xcrun simctl terminate "$SIM" com.apple.Preferences >/dev/null 2>&1
}
run() { # name scheme action
  local n=$1 s=$2 a=$3 l="$LOG.$1.log"
  perl -e 'alarm 1200; exec @ARGV' xcodebuild -project ios/FineCoach.xcodeproj -scheme "$s" -destination "$DEST" -derivedDataPath "$DD" $a > "$l" 2>&1
  local rc=$?
  # 只在「hung 且 0 条测试执行」时自动重启模拟器重跑一次；真实测试失败不重试。
  if [ $rc -ne 0 ] && [ "$a" = test ] && grep -q 'hung before establishing connection' "$l" && ! grep -qE 'Executed [1-9][0-9]* tests?' "$l"; then
    echo "IOS-GATE $n HUNG-RETRY (0 tests executed; reboot and rerun once) firstlog=$l.hung"
    mv "$l" "$l.hung"; reboot_sim
    perl -e 'alarm 1200; exec @ARGV' xcodebuild -project ios/FineCoach.xcodeproj -scheme "$s" -destination "$DEST" -derivedDataPath "$DD" $a > "$l" 2>&1
    rc=$?
  fi
  local sum; sum=$(grep -E 'Executed [0-9]+ tests?|\*\* (BUILD|TEST) (SUCCEEDED|FAILED) \*\*|Test run with [0-9]+ tests' "$l" | tail -3 | tr '\n' ' ')
  echo "IOS-GATE $n rc=$rc $sum log=$l"
  [ $rc -ne 0 ] && grep -E 'error:|failed \(|XCTAssert|Fail' "$l" | head -15
  return $rc
}
overall=0
case $WHAT in build|all) run build FineCoach build || overall=1;; esac
case $WHAT in unit|all) reboot_sim; run unit FineCoachTests test || overall=1;; esac
case $WHAT in integration|all) reboot_sim; run integration FineCoachIntegrationTests test || overall=1;; esac
echo "IOS-GATE overall=$([ $overall -eq 0 ] && echo PASS || echo FAIL)"
exit $overall
