#!/usr/bin/env bash
# One headless emulator at a time, in a memory-capped scope. See docs/dev-environment.md.
# Not used at present by the owner's decision: emulator proofs run on the GitHub runner.
set -euo pipefail
here=$(dirname "$(readlink -f "$0")")
. "$here/env.sh"
. "$here/guard.sh"

IMAGE="system-images;android-36;google_apis;x86_64"
SERIAL=emulator-5600   # outside 5554-5585, so the 5037 adb server never picks it up
LOG=/tmp/ti-emu.log
usage() { die "usage: emu.sh create | start phone|tablet | install APK | launch APP_ID | screenshot PATH | stop"; }
dev() { adb -s "$SERIAL" "$@"; }
running() { scope_active ti-emu || die "no emulator running; run: emu.sh start phone|tablet"; }

create() {
    local name device cfg
    for name in phone tablet; do
        device=pixel_7a; [ "$name" = tablet ] && device=medium_tablet
        echo no | avdmanager create avd --force -n "ti-$name" -k "$IMAGE" -d "$device" >/dev/null
        cfg=$HOME/.android/avd/ti-$name.avd/config.ini
        local -A set=([hw.ramSize]=2048 [disk.dataPartition.size]=4G)
        if [ "$name" = tablet ]; then
            # target tablet, held landscape: 1280x800 dp
            set+=([hw.lcd.width]=1920 [hw.lcd.height]=1200 [hw.lcd.density]=240
                  [hw.initialOrientation]=landscape [skin.name]=1920x1200 [skin.path]=1920x1200
                  [showDeviceFrame]=no)
        fi
        local key
        for key in "${!set[@]}"; do
            sed -i "/^${key//./\\.} *=/d" "$cfg"
            echo "$key=${set[$key]}" >>"$cfg"
        done
        unset set
        echo "created ti-$name"
    done
}

start() {
    local name=${1:-}
    [[ $name == phone || $name == tablet ]] || usage
    [ -d "$HOME/.android/avd/ti-$name.avd" ] || die "no AVD ti-$name; run: emu.sh create"
    adb start-server >/dev/null 2>&1   # before the lock, so the server does not inherit it
    take_lock "emulator ti-$name"
    wait_calm
    need_ram 4500
    # RuntimeMaxSec: a forgotten emulator dies by itself
    (in_scope ti-emu "${TI_EMU_MEM:-4608M}" -p RuntimeMaxSec="${EMU_MAX:-60m}" -- \
        emulator "@ti-$name" -ports 5600,5601 -memory 2048 \
        -no-window -no-audio -no-boot-anim -no-snapshot -no-metrics \
        -gpu swiftshader_indirect -cores 4) >"$LOG" 2>&1 </dev/null &
    local pid=$!
    local end=$((SECONDS + ${EMU_BOOT_TIMEOUT:-300}))
    until [ "$(dev shell getprop sys.boot_completed 2>/dev/null 9>&-)" = 1 ]; do
        kill -0 "$pid" 2>/dev/null || { stop >&2; die "emulator exited during boot (memory cap?), see $LOG"; }
        [ "$SECONDS" -lt "$end" ] || { stop; die "boot timed out, see $LOG"; }
        sleep 3 9>&-
    done
    local s
    for s in window_animation_scale transition_animation_scale animator_duration_scale; do
        dev shell settings put global "$s" 0 9>&-
    done
    dev shell input keyevent KEYCODE_WAKEUP 9>&-
    dev shell wm dismiss-keyguard 9>&-
    echo "ti-$name booted as $SERIAL"
}

stop() {
    exec 9>&-
    local peak=""
    if scope_active ti-emu; then
        peak=$(peak_mb ti-emu)
        dev emu kill >/dev/null 2>&1 || true
        local i
        for i in {1..20}; do scope_active ti-emu || break; sleep 1; done
        systemctl --user stop ti-emu.scope 2>/dev/null || true   # helpers that outlive the emulator
        ! scope_active ti-emu || die "ti-emu.scope is still running"
    fi
    adb kill-server >/dev/null 2>&1 || true
    echo "stopped${peak:+, peak memory $peak MB}"
}

case ${1:-} in
    create) create ;;
    start) start "${2:-}" ;;
    install) [ -f "${2:-}" ] || usage; running; dev install -r "$2" ;;
    launch)
        [ -n "${2:-}" ] || usage
        running
        activity=$(dev shell cmd package resolve-activity --brief "$2" | tail -1 | tr -d '\r')
        [[ $activity == */* ]] || die "no launcher activity for $2"
        dev shell am start -W -n "$activity" ;;
    screenshot) [ -n "${2:-}" ] || usage; running; dev exec-out screencap -p >"$2"; echo "$2" ;;
    stop) stop ;;
    *) usage ;;
esac
