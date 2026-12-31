#!/usr/bin/env bash
#
# Packs a built example with an example of its configuration into one file in target/bundles, for
# example C0-01-hello-world-linux-arm64.tar.gz.
#
# Usage: bundle.sh <example> <platform>
#
#   example   name of the example, already built
#   platform  linux-x64 or linux-arm64 for a native executable, java for a jar

set -euo pipefail

example=${1:?name of the example}
platform=${2:?platform}

# C0-01-hello-world has an application called hello-world.
application=${example#C*-*-}
commit=$(git rev-parse HEAD)
target=examples/$example/target
dist=$PWD/target/bundles
work=$(mktemp -d)
bundle=$work/$example
trap 'rm -r "${work:?}"' EXIT

mkdir -p "$dist" "$bundle/config"

if [[ $platform == java ]]; then
	install -m 644 "$target"/*-runner.jar "$bundle/$application.jar"
	requirement='It needs Java 25.'
	command="java -jar $application.jar"
else
	install -m 755 "$target"/*-runner "$bundle/$application"
	requirement='It does not need Java.'
	command="./$application"
fi

sed \
	-e "s|@EXAMPLE@|$example|g" \
	-e "s|@COMMIT@|$commit|g" \
	-e "s|@REQUIREMENT@|$requirement|g" \
	-e "s|@COMMAND@|$command|g" \
	.github/bundle/README.txt > "$bundle/README.txt"

install -m 644 LICENSE "$bundle/"
install -m 644 .github/bundle/application.properties.example "$bundle/config/"

cd "$work"

# A zip opens everywhere, but only tar keeps the permission to run the executable.
if [[ $platform == java ]]; then
	rm -f "${dist:?}/${example:?}-${platform:?}.zip"
	zip --quiet --recurse-paths "$dist/$example-$platform.zip" "$example"
else
	tar --create --gzip --owner=0 --group=0 --file "$dist/$example-$platform.tar.gz" "$example"
fi
