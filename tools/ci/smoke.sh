#!/usr/bin/env bash
# The release on a booted emulator, driven through the screen.
#   smoke.sh install CODE APK   before publishing: APK over the previous release, finds its game, shows its version
#   smoke.sh features CODE APK  before publishing: APK on its own: a game, the reference, the summary's share sheet
#   smoke.sh dim CODE APK       reports whether a game left alone dims the screen; takes over two minutes, fails nothing
#                               over what it reads
#   smoke.sh updater CODE APK   before publishing: APK, the new code built as version 1, updates itself to the release
#                               now published, so a broken updater is never released
#   smoke.sh update CODE        after publishing: the previous release updates itself to CODE from GitHub
#   smoke.sh play CODE          CODE is installed and shows its home screen: starts a game and leaves it as `play` says.
#                               `install` calls this on the script of the previous release, which knows its own screens
# An APK that is not there yet is awaited: for build/NAME/app-release.apk the job `build (NAME)` of this run uploads it in
# the artifact NAME. So a job may start beside the build; its token then needs `actions: read`.
# Needs adb with one device, gh logged in, GITHUB_REPOSITORY. Screenshots, logcat and result.txt go to
# $SMOKE_OUT (default build/smoke), also on failure.
set -euo pipefail
here=$(dirname "$(readlink -f "$0")")
usage="usage: smoke.sh install CODE APK | features CODE APK | dim CODE APK | updater CODE APK | update CODE | play CODE"
mode=${1:?$usage} code=${2:?$usage}
pkg=io.github.xdezex.orrery
activity=orrery.app.MainActivity
repo=${GITHUB_REPOSITORY:?}
out=${SMOKE_OUT:-build/smoke}
mkdir -p "$out"
ui=$out/ui.xml
work=$(mktemp -d)
shots=0
crashes_before=0

say() { echo "smoke: $*"; echo "$*" >> "$out/result.txt"; }
# record: a finding a person wants to see without opening the log.
record() {
    say "$*"
    echo "::notice title=Smoke $mode::$*"
    if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then echo "- $*" >> "$GITHUB_STEP_SUMMARY"; fi
}
die() {
    say "FAILED: $*"
    echo "::error title=Smoke $mode::$*"
    exit 1
}

shot() {
    shots=$((shots + 1))
    adb exec-out screencap -p > "$out/$(printf %02d "$shots")-$1.png" || say "no screenshot for $1"
}

finish() {
    local rc=$?
    trap - EXIT
    set +e
    [ "$rc" -eq 0 ] || shot failure
    adb logcat -b all -d > "$out/logcat.txt" 2>&1
    rm -rf "$work"
    exit "$rc"
}
trap finish EXIT

# dump: the active window into $ui. Fails now and then while something moves, so callers poll.
dump() {
    rm -f "$ui"
    adb shell 'rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml' > /dev/null 2>&1 || return 1
    adb exec-out cat /sdcard/ui.xml > "$ui" 2> /dev/null
}
on_screen() {
    local texts
    texts=$(python3 "$here/ui.py" texts "$ui" 2>&1) || true
    echo "${texts:-(no text)}" | paste -sd '|' | sed 's/|/ | /g'
}

# answer_stall: taps "Wait" when Android says that something other than the app is not responding. The launcher of an
# emulator that has only just booted does that, and its dialog covers the app.
answer_stall() {
    local texts at
    texts=$(python3 "$here/ui.py" texts "$ui" 2> /dev/null) || return 0
    if ! grep -q "isn't responding" <<<"$texts" || grep -q "^Orrery.* isn't responding" <<<"$texts"; then return 0; fi
    at=$(python3 "$here/ui.py" find "$ui" "Wait") || return 0
    say "answering: $(on_screen)"
    # shellcheck disable=SC2086 # two numbers
    adb shell input tap $at
}

# seen TEXT [SECONDS]: wait for the exact text; its centre is then in $at.
scrolled_to=''
seen() {
    scrolled_to=''
    local deadline=$((SECONDS + ${2:-60}))
    while :; do
        if dump; then
            if at=$(python3 "$here/ui.py" find "$ui" "$1"); then return 0; fi
            answer_stall
        fi
        [ "$SECONDS" -lt "$deadline" ] || return 1
        sleep 1
    done
}
expect() {
    seen "$@" || die "expected \"$1\" within ${2:-60} s; on screen: $(on_screen)"
    say "saw \"$1\""
}
# A dump takes two seconds, so the text that scroll_to has just found is not looked for again.
tap() {
    if [ "$scrolled_to" = "$1" ]; then say "found \"$1\""; else expect "$@"; fi
    scrolled_to=''
    # shellcheck disable=SC2086 # two numbers
    adb shell input tap $at
}

# scroll_to TEXT: brings it on screen as a player would, down the page first and then back up.
swipe() {
    local width height
    IFS=x read -r width height < <(adb shell wm size | tr -d '\r' | sed -n '$s/.*: //p')
    adb shell input swipe $((width / 2)) $((height * $1 / 100)) $((width / 2)) $((height * $2 / 100)) 600
}
scroll_to() {
    look_along "$1" || die "\"$1\" is nowhere on the page; on screen: $(on_screen)"
    scrolled_to=$1
}
look_along() {
    seen "$1" 5 && return
    for _ in {1..10}; do swipe 65 35; if seen "$1" 1; then return; fi; done
    for _ in {1..20}; do swipe 35 65; if seen "$1" 1; then return; fi; done
    return 1
}

version_code() {
    local info
    info=$(adb shell dumpsys package "$pkg")
    sed -n 's/.*versionCode=\([0-9]*\).*/\1/p' <<<"$info" | head -n 1
}
expect_code() {
    local installed
    installed=$(version_code)
    [ "$installed" = "$1" ] || die "expected version code $1 installed, found '$installed'"
    say "dumpsys: version code $installed"
}

# crashes: how often the app has crashed since boot, Java or native.
crashes() {
    local log
    log=$(adb logcat -b crash -d)
    grep -cE "Process: $pkg(,|\$)|>>> $pkg <<<" <<<"$log" || true
}
start() {
    crashes_before=$(crashes)
    adb shell am start -W -n "$pkg/$activity" > /dev/null
}
expect_alive() {
    [ "$(crashes)" -eq "$crashes_before" ] || die "$pkg crashed; see logcat.txt. On screen: $(on_screen)"
    adb shell pidof "$pkg" > /dev/null || die "$pkg is not running. On screen: $(on_screen)"
}

fetch_previous() {
    gh release download "$1" --repo "$repo" --pattern orrery.apk --dir "$work"
    say "previous release: $1"
}

# play: a new game with a turn, and a point that is undone and redone. Leaves the app on the score.
# The next release's expect_resumed looks for this game: three players, Player 2 on 1 point, Player 3 next.
play() {
    tap "New game"
    scroll_to "3 players"
    tap "3 players"
    scroll_to "Start"
    tap "Start"
    for card in "1 Leadership" "2 Diplomacy" "3 Politics" "4 Construction" "5 Trade" "6 Warfare"; do
        scroll_to "$card"
        tap "$card"
    done
    scroll_to "Start action phase"
    tap "Start action phase"
    tap "End turn"
    expect "Undo: Player 1 ended turn"
    tap "Score"
    # The standings row opens Player 2's ledger, which ends with the keys and the total between them.
    tap "2. Player 2 0"
    # The page may stop with only the top edge of the keys in view, and each point adds or takes a line above them, so
    # the total is scrolled to each time.
    scroll_to "Player 2 plus 1"
    tap "Player 2 plus 1"
    scroll_to "Player 2 has 1"
    tap "Undo: Player 2 +1 VP"
    scroll_to "Player 2 has 0"
    tap "Redo: Player 2 +1 VP"
    scroll_to "Player 2 has 1"
}
# expect_resumed: the game of `play` came back on the same screen, turn and score.
expect_resumed() {
    # The row's description: the number in it is hidden from accessibility, and so from the dump.
    scroll_to "1. Player 2 1"
    expect "1. Player 2 1"
    expect "Undo: Player 2 +1 VP"
    shot "$1"
    tap "Now"
    expect "Next: Player 3"
}

# share_summary: the game's summary as a picture in Android's share sheet. Only the installed release proves that the
# file provider and its paths survived minification.
share_summary() {
    local deadline=$((SECONDS + 30)) activities
    tap "Tools"
    scroll_to "Timeline"
    tap "Timeline"
    tap "Summary"
    tap "Share as image"
    while :; do
        activities=$(adb shell dumpsys activity activities)
        if grep -q 'ResumedActivity.*ChooserActivity' <<<"$activities"; then break; fi
        expect_alive
        [ "$SECONDS" -lt "$deadline" ] || die "no share sheet within 30 s; on screen: $(on_screen)"
        sleep 1
    done
    shot "share-sheet"
    adb shell input keyevent BACK
    expect "Share as image"
    expect_alive
    say "the summary reached the share sheet"
}

# window_brightness: what the app's window asks of the screen, from `dumpsys window`: the number of its `sbrt=`, "none"
# when it asks for nothing, which leaves the user's own setting, or no output when that cannot be read.
window_brightness() {
    local windows
    windows=$(adb shell dumpsys window windows) || return 0
    awk -v window=" $pkg/$activity}:" '
        { sub(/\r$/, "") }
        /^ *Window #[0-9]+ / { ours = substr($0, length($0) - length(window) + 1) == window; next }
        ours && /^ *mAttrs=[{]/ {
            if (match($0, / sbrt=[0-9][0-9.E-]*/)) print substr($0, RSTART + 6, RLENGTH - 6)
            else if (/ ty=/ && !/sbrt/) print "none"
            exit
        }' <<<"$windows" || true
}

# check_dim: leaves a game alone until it should have dimmed, then taps "Tools", which only wakes it. It records the two
# readings and fails nothing over them.
check_dim() {
    local idle woken found
    sleep 130
    idle=$(window_brightness)
    shot "left-alone"
    tap "Tools"
    sleep 2
    woken=$(window_brightness)
    found="Window brightness after 130 s without a touch: ${idle:-NOT SEEN}; after a tap: ${woken:-NOT SEEN}."
    record "$found"
    if [[ $idle != [0-9]* || $woken != none ]]; then
        echo "::warning title=Smoke $mode::The dim and its end were not both seen. $found"
    fi
}

# play_previous TAG: a game in the previous release, through the script of its own tag.
play_previous() {
    local source=$work/source
    mkdir "$source"
    gh api "repos/$repo/tarball/$1" | tar -xz --strip-components=1 -C "$source"
    say "playing $1 with its own script"
    SMOKE_OUT=$out/$1 "$source/tools/ci/smoke.sh" play "${1#v}" || die "$1 could not be played; see $1/result.txt"
}

# await_apk DIR/NAME/FILE: until the job `build (NAME)` has uploaded the artifact NAME, which holds FILE.
await_apk() {
    local apk=$1 deadline=$((SECONDS + 1200)) run=repos/$repo/actions/runs/${GITHUB_RUN_ID:-} built name
    name=$(basename "$(dirname "$apk")")
    [ ! -f "$apk" ] || return 0
    [ -n "${GITHUB_RUN_ID:-}" ] || die "$apk does not exist"
    say "waiting for the build"
    until [ -f "$apk" ]; do
        built=$(gh api "$run/jobs?per_page=100" --jq ".jobs[] | select(.name == \"build ($name)\") | .conclusion // \"\"") || built=''
        case $built in
            '') ;;
            # Not before: in a re-run the artifact of the attempt before is still there, and that is not what is published.
            success)
                rm -rf "$work/release"
                if gh run download "$GITHUB_RUN_ID" --repo "$repo" --name "$name" --dir "$work/release"; then
                    mkdir -p "$(dirname "$apk")"
                    mv "$work/release/$(basename "$apk")" "$apk"
                    break
                fi
                ;;
            *) die "the build ended with: $built" ;;
        esac
        [ "$SECONDS" -lt "$deadline" ] || die "no build within 20 minutes"
        sleep 15 # four jobs wait like this, and the token has 1000 requests an hour
    done
    say "the build is here"
    sha256sum "$apk" | cut -d' ' -f1 > "$out/apk.sha256" # publish releases no other file
}

# fresh_game APK: on a device without the app, a game played with this version's own script.
fresh_game() {
    await_apk "$1"
    adb install "$1"
    expect_code "$code"
    start
    expect "Version 0.$code"
    play
    expect_alive
}

features() {
    fresh_game "$1"
    tap "Tools"
    scroll_to "Reference"
    tap "Reference"
    # From the catalog: the data files survived R8 and packaging.
    expect "Leadership"
    share_summary
    record "v$code plays a game, opens the reference and shares the summary."
}

dim() {
    fresh_game "$1"
    tap "Now"
    expect "Next: Player 3"
    check_dim
    expect_alive
}

install_over_previous() {
    local apk=$1 previous played=no
    previous=$("$here/previous-release.sh" "$code")
    if [ -n "$previous" ]; then
        fetch_previous "$previous"
        adb install "$work/orrery.apk"
        start
        # A broken published release must not stop the release that repairs it.
        if seen "Version 0.${previous#v}"; then
            say "previous release runs"
            play_previous "$previous"
            played=yes
        else
            echo "::warning title=Smoke install::$previous does not show its version; on screen: $(on_screen)"
        fi
        shot "previous-$previous"
        adb shell am force-stop "$pkg"
    else
        record "No previous release: v$code is installed fresh, not over an older one."
    fi

    await_apk "$apk"
    adb install -r "$apk"
    expect_code "$code"
    start
    if [ "$played" = no ]; then
        expect "Version 0.$code"
        play
        shot "played"
        adb shell am force-stop "$pkg"
        start
        expect_resumed "resumed"
        record "v$code found its game again after being killed."
    else
        expect_resumed "resumed-over-$previous"
        record "v$code found the game of $previous again."
    fi
    tap "Tools"
    # The last row of Tools, which a phone may have below the fold.
    scroll_to "All games"
    tap "All games"
    # The standings of the Continue card, one text a player; the version is at the bottom of Home.
    expect "Player 2 1"
    expect "Player 1 0"
    expect "Player 3 0"
    scroll_to "Version 0.$code"
    shot "new-v$code"
    expect_alive
    record "v$code starts${previous:+ after installing over $previous}."
}

# The published update.json, read as the app reads it. GitHub may serve the old one for a moment.
expect_published() {
    local code=$1 url=https://github.com/$repo/releases/latest/download/update.json found='' deadline=$((SECONDS + 120))
    while :; do
        found=$(curl -fsSL "$url" | jq -r .versionCode) || found=''
        [ "$found" != "$code" ] || return 0
        [ "$SECONDS" -lt "$deadline" ] || die "$url offers version code '$found', expected $code"
        sleep 5
    done
}

# follow_update CODE: until that version code is installed. Answers Android's own question if it comes, and records that.
follow_update() {
    local code=$1 deadline=$((SECONDS + 240)) asked=no last='' now button
    while [ "$(version_code)" != "$code" ]; do
        [ "$SECONDS" -lt "$deadline" ] || die "v$code was not installed within 240 s; on screen: $(on_screen)"
        dump || continue
        now=$(on_screen)
        if [ "$now" != "$last" ]; then
            say "screen: $now"
            last=$now
        fi
        if python3 "$here/ui.py" find "$ui" "Try again" > /dev/null; then
            die "the app reports a failed update; on screen: $now"
        fi
        for button in Update Install Continue; do
            at=$(python3 "$here/ui.py" find "$ui" "$button" packageinstaller) || continue
            asked=yes
            shot "android-asks"
            say "Android asks; tapping \"$button\""
            # shellcheck disable=SC2086 # two numbers
            adb shell input tap $at
            sleep 2
            break
        done
    done
    record "Android asked before installing the update: $asked."
}

update_from_previous() {
    local previous
    previous=$("$here/previous-release.sh" "$code")
    if [ -z "$previous" ]; then
        record "Skipped: no release before v$code, so there is nothing to update from."
        return
    fi
    fetch_previous "$previous"
    update_itself "$work/orrery.apk" "${previous#v}" "$code"
}

update_to_published() {
    local published
    published=$("$here/previous-release.sh" "$code")
    if [ -z "$published" ]; then
        record "Skipped: nothing is published yet, so the new updater has nothing to fetch."
        return
    fi
    update_itself "$1" 1 "${published#v}"
}

# update_itself APK FROM TO: installs APK, whose version code is FROM, and lets it fetch and install TO.
update_itself() {
    local apk=$1 from=$2 to=$3 old_pid new_pid
    await_apk "$apk"
    expect_published "$to"
    adb install "$apk"
    # On a real device its user allows this once by hand, in Settings: "Install unknown apps", Orrery.
    adb shell appops set "$pkg" REQUEST_INSTALL_PACKAGES allow

    start
    expect "Version 0.$from"
    expect_code "$from"
    shot "before-v$from"
    # Found by the app's own check on its first start.
    tap "Update available: 0.$to" 90
    expect "Update to 0.$to"
    shot "update-offered"
    expect_alive
    old_pid=$(adb shell pidof "$pkg")
    tap "Update to 0.$to"
    shot "update-tapped"
    follow_update "$to"
    shot "installed"

    new_pid=$(adb shell pidof "$pkg") || new_pid=''
    if [ "$new_pid" = "$old_pid" ]; then
        say "the old process is still running"
    else
        say "the old process was replaced (now: ${new_pid:-none}); starting the app again"
        start
    fi
    expect "Version 0.$to"
    expect_code "$to"
    shot "updated-v$to"
    expect_alive
    record "v$from updated itself to v$to from GitHub."
}

: > "$out/result.txt"
adb wait-for-device
adb logcat -G 16M
# A slow runner makes System UI "not respond"; that dialog would cover the app.
adb shell settings put global hide_error_dialogs 1
# The images made for automated tests (*_atd) draw nothing unless told to; the others draw anyway.
adb shell setprop debug.hwui.drawing_enabled 1

case $mode in
    install) install_over_previous "${3:?$usage}" ;;
    features) features "${3:?$usage}" ;;
    dim) dim "${3:?$usage}" ;;
    updater) update_to_published "${3:?$usage}" ;;
    update) update_from_previous ;;
    play) play ;;
    *) die "$usage" ;;
esac
say "passed"
