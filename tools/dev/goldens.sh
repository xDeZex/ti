#!/usr/bin/env bash
# goldens.sh [BRANCH]  Takes the pictures CI rendered for BRANCH (default: this one) as the new goldens.
#
# Look at them before committing: `git status` lists what changed. Needs gh, logged in to GitHub, and no uncommitted
# change to a golden. A golden that no test asks for any more is not among them, so it goes.
set -euo pipefail

cd "$(git rev-parse --show-toplevel)"
screens=app/src/test/screens
branch=${1:-$(git branch --show-current)}
[ -z "$(git status --porcelain -- "$screens")" ] || { echo "goldens: uncommitted changes in $screens" >&2; exit 1; }

run=$(gh run list --workflow ci.yml --branch "$branch" --limit 1 --json databaseId,status,headSha \
    --jq '.[] | "\(.databaseId) \(.status) \(.headSha)"')
[ -n "$run" ] || { echo "goldens: no CI run for $branch" >&2; exit 1; }
read -r id status sha <<<"$run"
[ "$status" = completed ] || { echo "goldens: run $id is still $status" >&2; exit 1; }
# Red is fine, since a changed picture fails its test. But a run cancelled halfway uploads its pictures too, mixed with old
# ones, and so does one that never came to the tests.
tests=$(gh run view "$id" --json jobs \
    --jq '[.jobs[].steps[]? | select(.name == "Tests, screenshots") | .conclusion] | first // ""')
[[ $tests == success || $tests == failure ]] || {
    echo "goldens: the tests of run $id did not run to their end (${tests:-not found}); run it again" >&2
    exit 1
}
[ "$sha" = "$(git rev-parse HEAD)" ] || echo "goldens: note: the pictures are of $sha, not of this commit" >&2

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
gh run download "$id" --name screens --dir "$tmp"
mkdir -p "$screens"
rm -f "$screens"/*.png
cp "$tmp"/*.png "$screens"/
git status --short -- "$screens"
echo "goldens: $(find "$screens" -name '*.png' | wc -l) pictures from run $id"
