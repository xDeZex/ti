#!/usr/bin/env bash
# Downloads Gradle and the build plugins, before anything is built or tested.
# A repository that briefly refuses a runner ends the build with "plugin was not found", and Gradle does not
# try again. So this step does, and shows what the repositories answered.
set -euo pipefail
cd "$(dirname "$0")/../.."

log=$(mktemp)
trap 'rm -f "$log"' EXIT
for wait in 20 60 0; do
    if ./gradlew help --info --stacktrace >"$log" 2>&1; then exit 0; fi
    grep -E 'Could not (GET|HEAD|resolve)|status code|Caused by' "$log" | sort -u | head -n 20 || true
    # Only a failed download is worth another try.
    grep -q 'was not found in any of the following sources\|Could not resolve' "$log" || break
    if [ "$wait" != 0 ]; then
        echo "::warning title=Build plugins::Could not be downloaded; trying again in $wait s"
        sleep "$wait"
    fi
done
tail -n 60 "$log"
exit 1
