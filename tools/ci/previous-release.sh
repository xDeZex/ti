#!/usr/bin/env bash
# previous-release.sh CODE [all]: tag of the newest published release below version code CODE; prints nothing if none.
# A withdrawn release (withdraw.sh marks it a prerelease) counts only with `all`: it is nothing to update from, but its
# version code is taken.
set -euo pipefail
usage="usage: previous-release.sh CODE [all]"
code=${1:?$usage}
case ${2:-} in
    '') skip=(--exclude-pre-releases) ;;
    all) skip=() ;;
    *) echo "$usage" >&2; exit 2 ;;
esac
# A failing gh must not read as "no previous release", so its output is taken first.
tags=$(gh release list --repo "${GITHUB_REPOSITORY:?}" --exclude-drafts "${skip[@]}" --limit 200 --json tagName \
    --jq '.[].tagName')
awk -v code="$code" '/^v[0-9]+$/ { n = substr($0, 2) + 0; if (n < code + 0 && n > best) best = n }
    END { if (best) print "v" best }' <<<"$tags"
