#!/usr/bin/env bash
# ktlint.sh [OPTION...] [FILE|GLOB...]: the pinned ktlint CLI. `-F` formats.
# Without a file it takes all Kotlin in the repo. An option's value needs `=` (--reporter=plain).
set -euo pipefail
version=1.8.0
sha256=a3fd620207d5c40da6ca789b95e7f823c54e854b7fade7f613e91096a3706d75
url=https://github.com/pinterest/ktlint/releases/download/$version/ktlint

cache=${XDG_CACHE_HOME:-$HOME/.cache}/orrery-tools
bin=$cache/ktlint-$version

genuine() { echo "$sha256  $1" | sha256sum --check --status; }

if [ ! -f "$bin" ] || ! genuine "$bin"; then
    mkdir -p "$cache"
    # Own temporary file, then a rename: several agents may fetch at once.
    tmp=$(mktemp "$cache/ktlint.XXXXXX")
    trap 'rm -f "$tmp"' EXIT
    echo "ktlint.sh: fetching ktlint $version" >&2
    curl -fsSL --retry 3 -o "$tmp" "$url"
    genuine "$tmp" || { echo "ktlint.sh: SHA-256 of $url is not the pinned one" >&2; exit 1; }
    chmod 755 "$tmp"
    mv "$tmp" "$bin"
    trap - EXIT
fi

for arg in "$@"; do
    [[ $arg == -* ]] || exec "$bin" "$@"
done
cd "$(dirname "$(readlink -f "$0")")/../.."
exec "$bin" "$@" '**/*.kt' '**/*.kts' '!**/build/**'
