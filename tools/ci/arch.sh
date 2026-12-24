#!/usr/bin/env bash
# arch.sh [ROOT]: the module rules of CLAUDE.md that grep can see. No Gradle.
# Comments do not count. Exit 1 lists every violation as file:line:text.
set -euo pipefail
cd "${1:-$(dirname "$(readlink -f "$0")")/../..}"
jvm_modules=(catalog game combat galaxy store sync testkit)
failed=0

# code PATH...: every Kotlin line below PATH as file:line:text, without comments.
code() {
    local paths=() p
    for p in "$@"; do [ -e "$p" ] && paths+=("$p"); done
    [ ${#paths[@]} -gt 0 ] || return 0
    # shellcheck disable=SC2016 # awk's own $0
    find "${paths[@]}" \( -name '*.kt' -o -name '*.kts' \) -not -path '*/build/*' -print0 |
        xargs -0 -r awk '
            FNR == 1 { block = 0 }
            {
                line = $0
                if (block) { if (!sub(/^.*\*\//, "", line)) next; block = 0 }
                gsub(/\/\*([^*]|\*+[^*\/])*\*+\//, "", line)
                sub(/(^|[ \t])\/\/.*$/, "", line)
                if (sub(/(^|[ \t])\/\*.*$/, "", line)) block = 1
                if (line ~ /[^ \t]/) print FILENAME ":" FNR ":" line
            }'
}

# forbid RULE REGEX: reads code on stdin, reports the lines whose text matches.
forbid() {
    local hits
    hits=$(grep -P "^[^:]+:\d+:.*(?:$2)" || true)
    [ -n "$hits" ] || return 0
    printf 'arch: %s\n  %s\n\n' "$1" "${hits//$'\n'/$'\n'  }" >&2
    failed=1
}

for m in "${jvm_modules[@]}"; do
    src=$(code "$m/src")
    main=$(code "$m/src/main")
    # An empty module would pass every rule unseen.
    [ -n "$main" ] || { echo "arch: no Kotlin found in $m/src/main" >&2; exit 2; }

    forbid "rule 1: :$m is a JVM module, no Android" '\b(android|androidx)\.[a-z]|\bcom\.google\.android\b' <<<"$src"
    forbid "rule 1: :$m reads the wall clock (pass epoch milliseconds in)" \
        '\bSystem\.(currentTimeMillis|nanoTime)\b|\bClock\.(Companion\.)?System|\b(Instant|Local(Date|Time|DateTime)|(Zoned|Offset)DateTime|Year|YearMonth)\.now\b|\bjava\.util\.(Date|Calendar)\b' <<<"$src"
    forbid "rule 1: :$m measures time (tests may)" '\bmeasureTime(d|Millis|dValue)?\b|\bmeasureNanoTime\b|\bTimeSource\b' <<<"$main"
    forbid "rule 1: :$m picks a coroutine dispatcher" '\bDispatchers\b|\bGlobalScope\b' <<<"$src"
    forbid "rule 1: :$m does its own file or network access (Okio's FileSystem is passed in)" \
        '\bjava\.(io|nio|net)\b|\bkotlin\.io\.path\b|\bFileSystem\.(Companion\.)?SYSTEM\b' <<<"$src"
    forbid "rule 1: :$m uses global randomness (pass a seeded kotlin.random.Random in)" \
        '\bRandom\.(Default\b|next)|=\s*Random\s*(?:[,)]|$)|\(\s*Random\s*\)|\bMath\.random\b|\bjava\.util\.Random\b|\b(ThreadLocal|Secure|Splittable)Random\b|\bUUID\.randomUUID\b|\bUuid\.random\b|\.(shuffled?|random|randomOrNull)\(\s*\)' <<<"$src"
    # ktlint keeps top-level declarations at column 0.
    forbid "rule 1: :$m has global mutable state" '(?<=\d:)(?:(?:private|internal|public|lateinit) )*var ' <<<"$main"
    forbid "rule 1: :$m is built as an Android module" '\bcom\.android\.|\blibs\.plugins\.android' < <(code "$m/build.gradle.kts")
done

# independent MODULE OTHER: MODULE neither declares nor imports OTHER.
independent() {
    forbid "rule 2: :$1 depends on :$2" "project\(\s*(?:path\s*=\s*)?\":$2\"|\bprojects\.$2\b" < <(code "$1/build.gradle.kts")
    forbid "rule 2: :$1 uses orrery.$2" "\borrery\.$2\b" < <(code "$1/src")
}
independent combat game
independent combat store
independent galaxy game
independent galaxy store
independent game store
independent game sync
independent store sync

shopt -s nullglob
for dir in app/src/*/kotlin/orrery/app/ui/*/; do
    feature=$(basename "$dir")
    forbid "rule 3: feature '$feature' uses another feature (only Nav.kt joins them)" \
        "\borrery\.app\.ui\.(?!(?:$feature|design)\b)[a-z]\w*" < <(code "$dir")
done

forbid "R10 of docs/UX.md: an outlined button (Key is the one place for it)" '\b(OutlinedButton|QuietButton)\s*\(' \
    < <(code app/src/main | grep -v '/ui/design/')

[ "$failed" -eq 0 ] || exit 1
echo "arch: module rules hold"
