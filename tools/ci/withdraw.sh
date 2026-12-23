#!/usr/bin/env bash
# withdraw.sh CODE: for a v<CODE> that did not pass the check after publishing. Marks it a prerelease, which takes it out
# of releases/latest, and marks the release before it latest again. With no release before it, there is no latest.
# Does nothing if v<CODE> is not published or a newer release is. Safe to run again.
# Devices that already installed v<CODE> keep it: Android takes no downgrade, so only a newer release repairs them.
# Needs gh with write access to releases, GITHUB_REPOSITORY.
set -euo pipefail
code=${1:?usage: withdraw.sh CODE}
tag=v$code
here=$(dirname "$(readlink -f "$0")")
repo=${GITHUB_REPOSITORY:?}
export GH_REPO=$repo

report() { # LEVEL MESSAGE
    echo "::$1 title=Release $tag::$2"
    if [ -n "${GITHUB_STEP_SUMMARY:-}" ]; then echo "- $2" >> "$GITHUB_STEP_SUMMARY"; fi
}

newest=$("$here/previous-release.sh" 2147483647 all)
if [ "$newest" != "$tag" ]; then
    if [ -n "$newest" ] && [ "${newest#v}" -gt "$code" ]; then
        report notice "$newest is published and newer; $tag is left as it is."
    else
        report notice "$tag is not published; nothing to withdraw."
    fi
    exit 0
fi
previous=$("$here/previous-release.sh" "$code")

# latest: the tag releases/latest points at, nothing if there is none. Fails if that cannot be read.
latest() {
    local answer
    if answer=$(gh api "repos/$repo/releases/latest" --jq .tag_name 2>&1); then
        echo "$answer"
    else
        [[ $answer == *"HTTP 404"* ]] || { echo "$answer" >&2; return 1; }
    fi
}
# One && chain: `set -e` does not reach into a function called as a condition.
withdraw() {
    local now
    gh release edit "$tag" --prerelease --latest=false &&
        { [ -z "$previous" ] || gh release edit "$previous" --latest; } &&
        now=$(latest) &&
        [ "$now" = "$previous" ]
}

for attempt in 1 2 3 4 5; do
    if withdraw; then
        report error "$tag did not pass the check after publishing and is withdrawn. Latest is ${previous:-nothing now}. \
Devices that already installed it keep it until a newer release. To check it again, re-run the publish job (not only \
the failed jobs)."
        exit 0
    fi
    echo "attempt $attempt to withdraw $tag did not work" >&2
    [ "$attempt" = 5 ] || sleep 15
done
report error "$tag could NOT be withdrawn and may still be latest. By hand: gh release edit $tag --repo $repo \
--prerelease --latest=false${previous:+, then: gh release edit $previous --repo $repo --latest}"
exit 1
