#!/usr/bin/env bash
#
# Checks that the workflows know all examples. GitHub needs their names inside the workflows, so it is
# easy to forget about it when a new example is added.

set -euo pipefail

build=.github/workflows/build.yml
publish=.github/workflows/publish-example.yml

# The names on the list to choose from.
if ! diff \
	<(find examples -maxdepth 1 -name 'C*-*' -type d -printf '%f\n' | sort) \
	<(sed -nE 's/^ +- (C[0-9]+-[0-9]+-.+)$/\1/p' "$publish" | sort); then
	echo "The list of examples in $publish is different than the examples directory" >&2
	exit 1
fi

# The levels, which are built side by side.
for level in $(find examples -maxdepth 1 -name 'C*-*' -type d -printf '%f\n' | cut -d - -f 1 | sort -u); do
	for workflow in "$build" "$publish"; do
		if ! grep -qE "[\"[ ]$level[],\"]" "$workflow"; then
			echo "There is no level $level in $workflow" >&2
			exit 1
		fi
	done
done
