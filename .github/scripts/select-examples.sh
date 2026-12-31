#!/usr/bin/env bash
#
# Prints a JSON array of groups of examples. Every group is built by one job, for example
# {"name": "C0", "examples": "C0-01-hello-world C0-02-hello-switch"}.
#
# Usage: select-examples.sh <example>
#
#   example  name of one example, or "all", which gives one group for each level from C0 to C5

set -euo pipefail

example=${1:?name of an example or all}

if [[ $example == all ]]; then
	find examples -maxdepth 1 -name 'C*-*' -type d -printf '%f\n' \
		| sort \
		| jq --raw-input --null-input --compact-output '
			[inputs]
			| group_by(split("-")[0])
			| map({name: .[0] | split("-")[0], examples: join(" ")})'
elif [[ $example == C*-* && -f examples/$example/pom.xml ]]; then
	jq --null-input --compact-output --arg example "$example" \
		'[{name: $example, examples: $example}]'
else
	echo "There is no example $example" >&2
	exit 1
fi
