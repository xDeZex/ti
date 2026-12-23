#!/usr/bin/env bash
# Removes the goldens that no screenshot test asked for in the last Gradle run, and fails when there was one. Run it only
# after a run of every test. The names come from the results Roborazzi writes.
set -euo pipefail

cd "$(dirname "$0")/../.."
results=app/build/test-results/roborazzi/debug/results-summary.json
used=$(jq -r '.results[].golden_file_path | split("/") | last' "$results")
[ -n "$used" ] || { echo "no pictures in $results" >&2; exit 1; }

unused=$(comm -23 <(cd app/src/test/screens && printf '%s\n' *.png | sort) <(sort -u <<<"$used"))
[ -z "$unused" ] && exit 0
echo "Goldens without a test; tools/dev/goldens.sh takes them away:"
while IFS= read -r name; do
    echo "  $name"
    rm "app/src/test/screens/$name"
done <<<"$unused"
exit 1
