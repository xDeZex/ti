#!/usr/bin/env bash
# The only way to build here. Run from the Gradle project's root: gradle.sh TASK... See docs/dev-environment.md.
set -euo pipefail
here=$(dirname "$(readlink -f "$0")")
. "$here/env.sh"
. "$here/guard.sh"

# Inside the scope: run Gradle, then report the peak while the cgroup still exists.
if [ "${1:-}" = --inside ]; then
    shift
    rc=0
    ./gradlew "$@" || rc=$?
    echo "gradle.sh: peak memory $(peak_mb ti-build) MB" >&2
    exit "$rc"
fi

[ $# -gt 0 ] || die "usage: gradle.sh TASK..."
[ -x ./gradlew ] || die "no ./gradlew in $PWD"
take_lock "gradle $*"
wait_calm
need_ram 4500

# Our flags come last, so they beat the arguments and the project's gradle.properties.
rc=0
(in_scope ti-build "${TI_BUILD_MEM:-4G}" -- "$here/gradle.sh" --inside "$@" \
    --no-daemon --max-workers=4 \
    "-Dorg.gradle.jvmargs=-Xmx2g -XX:MaxMetaspaceSize=768m -Dfile.encoding=UTF-8" \
    -Pkotlin.compiler.execution.strategy=in-process) || rc=$?
systemctl --user stop ti-build.scope 2>/dev/null || true   # leftover daemons
[ "$rc" -eq 0 ] || echo "gradle.sh: failed ($rc). Out of memory? journalctl --user -u ti-build.scope -n 5" >&2
exit "$rc"
