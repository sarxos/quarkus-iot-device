#!/usr/bin/env bash
#
# Checks that the list of examples to publish has all examples. GitHub needs the list inside the
# workflow, so it is easy to forget about it when a new example is added.
#
# Usage: check-example-list.sh [workflow]

set -euo pipefail

workflow=${1:-.github/workflows/publish-example.yml}

if diff \
	<(find examples -maxdepth 1 -name 'C*-*' -type d -printf '%f\n' | sort) \
	<(sed -nE 's/^ +- (C[0-9]+-[0-9]+-.+)$/\1/p' "$workflow" | sort); then
	exit 0
fi

echo "The list of examples in $workflow is different than the examples directory" >&2
exit 1
