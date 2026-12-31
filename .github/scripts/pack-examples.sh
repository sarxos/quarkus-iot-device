#!/usr/bin/env bash
#
# Packs built examples. Each one goes with an example of its configuration into one file in
# target/packages, for example C0-01-hello-world-linux-arm64.tar.gz.
#
# Usage: pack-examples.sh <platform> <examples>
#
#   platform  java, linux-x64 or linux-arm64
#   examples  name of an example, or its beginning, so C0 means all examples of this level

set -euo pipefail

platform=${1:?platform}
examples=${2:?examples}

commit=$(git rev-parse HEAD)

for directory in examples/"$examples"*; do

	# C0-01-hello-world has an application called hello-world.
	example=${directory#examples/}
	application=${example#C*-*-}
	package=target/packages/$example

	# Without this a package could keep files of another platform, packed here before.
	rm -rf "${package:?}" "$package-$platform.zip"
	mkdir -p "$package/config"

	if [[ $platform == java ]]; then
		install -m 644 "$directory"/target/*-runner.jar "$package/$application.jar"
		requirement='It needs Java 25.'
		command="java -jar $application.jar"
	else
		install -m 755 "$directory"/target/*-runner "$package/$application"
		requirement='It does not need Java.'
		command="./$application"
	fi

	sed \
		-e "s|@EXAMPLE@|$example|g" \
		-e "s|@COMMIT@|$commit|g" \
		-e "s|@REQUIREMENT@|$requirement|g" \
		-e "s|@COMMAND@|$command|g" \
		.github/package/README.txt > "$package/README.txt"

	install -m 644 LICENSE "$package/"
	install -m 644 .github/package/application.properties.example "$package/config/"

	# A zip opens everywhere, but only tar keeps the permission to run the executable.
	if [[ $platform == java ]]; then
		(cd target/packages && zip --quiet --recurse-paths "$example-$platform.zip" "$example")
	else
		tar --create --gzip --owner=0 --group=0 --directory target/packages --file "$package-$platform.tar.gz" "$example"
	fi
done
