#!/bin/bash
# Sourced helper for scripts/gates/*. Not executable on its own.
# Resolves the primary checkout, the shared local state dir and the host lock,
# and exports the Android toolchain environment.

# PRIMARY: parent of the git common dir, identical from the primary checkout and any worktree.
FC_LIB_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
_fc_common=$(git -C "$FC_LIB_DIR" rev-parse --path-format=absolute --git-common-dir 2>/dev/null) || {
  echo "gates: not inside a git checkout" >&2; return 2 2>/dev/null || exit 2; }
PRIMARY=$(dirname "$_fc_common")
STATE=${FC_STATE_DIR:-$PRIMARY/.handoff}
FC_LOCK=$STATE/locks/host.lock

# fc_lock_acquire [max_wait_seconds] [busy_message]
# No max wait: wait forever. On timeout print the message and exit 3. Polls every 15 s.
fc_lock_acquire() {
  local max=${1:-0} msg=${2:-"gates: host lock busy"} waited=0
  mkdir -p "$STATE/locks"
  until mkdir "$FC_LOCK" 2>/dev/null; do
    sleep 15; waited=$((waited+15))
    if [ "$max" -gt 0 ] && [ $waited -ge "$max" ]; then echo "$msg"; exit 3; fi
  done
  trap 'fc_lock_release' EXIT
}
fc_lock_release() { rmdir "$FC_LOCK" 2>/dev/null; }

# fc_android_env: export JAVA_HOME, GRADLE_USER_HOME, ANDROID_USER_HOME.
fc_android_env() {
  local jh=${FC_JAVA_HOME:-${JAVA_HOME:-}}
  if [ -z "$jh" ] || [ ! -x "$jh/bin/java" ]; then
    jh=$(/usr/libexec/java_home -v 21 2>/dev/null) || jh=""
  fi
  if [ -z "$jh" ] || [ ! -x "$jh/bin/java" ]; then
    echo "gates: no JDK 21 found; set FC_JAVA_HOME (or JAVA_HOME) to a JDK 21 home" >&2
    return 2 2>/dev/null || exit 2
  fi
  export JAVA_HOME="$jh"
  export GRADLE_USER_HOME=${GRADLE_USER_HOME:-$HOME/.cache/finecoach-android/gradle-home}
  export ANDROID_USER_HOME=${ANDROID_USER_HOME:-$HOME/.cache/finecoach-android/android-user-home}
}
