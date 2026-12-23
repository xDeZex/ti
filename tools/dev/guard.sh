# Sourced by gradle.sh and emu.sh: one heavy job (build or emulator) at a time, each in a memory-capped scope.
TI_LOCK=/tmp/ti-dev.lock   # fixed path: must be the same for every session

die() { echo "${0##*/}: $*" >&2; exit 1; }

# take_lock WHAT: waits for the machine-wide lock on fd 9; the job's processes inherit it.
take_lock() {
    exec 9>>"$TI_LOCK"
    if ! flock -n 9; then
        echo "${0##*/}: waiting for: $(cat "$TI_LOCK")" >&2
        flock -w "${TI_LOCK_WAIT:-900}" 9 || die "still busy after ${TI_LOCK_WAIT:-900}s: $(cat "$TI_LOCK")"
    fi
    echo "$1 (since $(date +%T), from $PWD)" >"$TI_LOCK"
}

# wait_calm: waits while the load is high or a process matching TI_WAIT_FOR (pgrep -f pattern, optional) runs, then gives up.
wait_calm() {
    local end=$((SECONDS + ${TI_CALM_WAIT:-900})) why said=""
    while :; do
        why=""
        if [ -n "${TI_WAIT_FOR:-}" ] && pgrep -f -- "$TI_WAIT_FOR" >/dev/null; then why="a process matching TI_WAIT_FOR is running"
        elif awk -v max="${TI_MAX_LOAD:-6}" '{exit !($1 > max)}' /proc/loadavg; then
            why="load is $(cut -d' ' -f1 /proc/loadavg), limit ${TI_MAX_LOAD:-6}"
        else return 0; fi
        [ "$SECONDS" -lt "$end" ] || die "not started: $why"
        [ -n "$said" ] || { echo "${0##*/}: waiting: $why" >&2; said=1; }
        sleep 10 9>&-
    done
}

# need_ram MB
need_ram() {
    local free
    free=$(awk '/^MemAvailable/ {print int($2/1024)}' /proc/meminfo)
    [ "$free" -ge "$1" ] || die "not started: ${free} MB RAM available, this job needs $1 MB. Free memory or try later."
}

# in_scope UNIT MEMORY_MAX [systemd-run options] -- CMD...
# The kernel kills the whole scope when it passes MEMORY_MAX; choom makes it the first victim if the machine runs short.
in_scope() {
    local unit=$1 max=$2
    shift 2
    local opts=()
    while [ "$1" != -- ]; do opts+=("$1"); shift; done
    shift
    exec systemd-run --user --scope --quiet --collect --unit="$unit" \
        -p MemoryMax="$max" -p MemorySwapMax=256M -p OOMPolicy=kill \
        -p CPUQuota=400% -p CPUWeight=20 "${opts[@]}" \
        -- nice -n 10 choom -n 500 -- "$@"
}

scope_active() { systemctl --user is-active --quiet "$1.scope"; }

# peak_mb UNIT: highest memory use of a running scope, page cache included
peak_mb() {
    local cg
    cg=$(systemctl --user show -p ControlGroup --value "$1.scope")
    [ -n "$cg" ] && awk '{print int($1/1048576)}' "/sys/fs/cgroup$cg/memory.peak"
}
