#!/usr/bin/env bash
# publish.sh APK MAPPING CODE: GitHub release v<CODE> with orrery.apk, update.json and mapping.txt.
# It stays a draft until all three are up, so releases/latest never lacks one. If v<CODE> is already the newest published
# release it is marked latest again, also after withdraw.sh, so that the check after publishing can be run once more.
# Needs gh logged in, full git history, GITHUB_REPOSITORY and GITHUB_SHA.
set -euo pipefail
apk=${1:?} mapping=${2:?} code=${3:?}
tag=v$code
here=$(dirname "$(readlink -f "$0")")
export GH_REPO=${GITHUB_REPOSITORY:?}
stage=$(mktemp -d)
trap 'rm -rf "$stage"' EXIT

# Withdrawn releases too: devices may have them, so no lower version code may follow.
newest=$("$here/previous-release.sh" 2147483647 all)
if [ "$newest" = "$tag" ]; then
    gh release edit "$tag" --prerelease=false --latest
    echo "::notice::$tag was already published; its files are left as they are, and it is marked latest"
    exit 0
fi
if [ -n "$newest" ] && [ "${newest#v}" -gt "$code" ]; then
    echo "::error::$newest is published and newer than $tag" >&2
    exit 1
fi
# The notes cover everything since the last release that was not withdrawn.
previous=$("$here/previous-release.sh" "$code")

cp "$apk" "$stage/orrery.apk"
cp "$mapping" "$stage/mapping.txt"
git log --format=%s ${previous:+"$previous.."}"${GITHUB_SHA:?}" > "$stage/notes"
jq -n --argjson code "$code" --rawfile notes "$stage/notes" \
    --arg sha256 "$(sha256sum "$stage/orrery.apk" | cut -d' ' -f1)" \
    --argjson size "$(stat -c %s "$stage/orrery.apk")" \
    '{versionCode: $code, versionName: "0.\($code)", apk: "orrery.apk", sha256: $sha256, size: $size,
      notes: ($notes | rtrimstr("\n"))}' > "$stage/update.json"
sed 's/^/- /' "$stage/notes" > "$stage/notes.md"

# A draft left by a run that broke off here.
drafts=$(gh release list --limit 200 --json tagName,isDraft --jq '.[] | select(.isDraft) | .tagName')
if grep -qx "$tag" <<<"$drafts"; then gh release delete "$tag" --yes; fi

gh release create "$tag" --draft --target "$GITHUB_SHA" --title "Orrery 0.$code" --notes-file "$stage/notes.md" \
    "$stage/orrery.apk" "$stage/update.json" "$stage/mapping.txt"
assets=$(gh release view "$tag" --json assets --jq '[.assets[].name] | sort | join(" ")')
[ "$assets" = "mapping.txt orrery.apk update.json" ] || {
    echo "::error::draft $tag has assets '$assets'; not published" >&2
    exit 1
}
gh release edit "$tag" --draft=false --latest
echo "published $tag"
cat "$stage/update.json"
