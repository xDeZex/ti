#!/usr/bin/env bash
# tested.sh: prints the id of a green ci.yml run on exactly the files of this checkout, or nothing. A git tree names all
# files, the workflows included, so what passed there need not run again. When GitHub does not answer it prints nothing,
# and everything is checked. Needs gh with read access to actions, GITHUB_REPOSITORY.
set -euo pipefail
repo=${GITHUB_REPOSITORY:?}
tree=$(git rev-parse 'HEAD^{tree}')
runs="repos/$repo/actions/workflows/ci.yml/runs?status=success&event=push&per_page=100"
# Only this repo's own runs count, never a fork's.
gh api "$runs" | jq -r --arg tree "$tree" --arg repo "$repo" \
    'first(.workflow_runs[] | select(.head_commit.tree_id == $tree and .head_repository.full_name == $repo) | .id) // empty' ||
    echo "tested.sh: could not read the runs; everything is checked again" >&2
