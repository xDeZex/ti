#!/usr/bin/env bash
# previous-release.sh CODE: tag of the newest published release below version code CODE; prints nothing if none.
set -euo pipefail
code=${1:?usage: previous-release.sh CODE}
# A failing gh must not read as "no previous release", so its output is taken first.
tags=$(gh release list --repo "${GITHUB_REPOSITORY:?}" --exclude-drafts --limit 200 --json tagName --jq '.[].tagName')
awk -v code="$code" '/^v[0-9]+$/ { n = substr($0, 2) + 0; if (n < code + 0 && n > best) best = n }
    END { if (best) print "v" best }' <<<"$tags"
