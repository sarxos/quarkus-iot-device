#!/usr/bin/env bash
#
# Builds examples for one platform.
#
# Usage: build-examples.sh <platform> <examples>
#
#   platform  java, linux-x64 or linux-arm64
#   examples  name of an example, or its beginning, so C0 means all examples of this level

set -euo pipefail

platform=${1:?platform}
examples=${2:?examples}

case $platform in

	# One jar with all dependencies inside.
	java)
		options=(-Dquarkus.package.jar.type=uber-jar)
		;;

	# Linked statically, so it does not need any library of the system. The libraries of some
	# systems are too old for a usual executable.
	linux-x64)
		options=(
			-Pnative
			-Dquarkus.native.additional-build-args=--static,--libc=musl,-march=compatibility
		)
		;;

	# GraalVM cannot link statically on ARM. The older builder image keeps the executable working
	# on Raspberry Pi OS 12.
	linux-arm64)
		options=(
			-Pnative
			-Dquarkus.native.container-build=true
			-Dquarkus.native.builder-image=quay.io/quarkus/ubi9-quarkus-mandrel-builder-image:jdk-25
			-Dquarkus.native.additional-build-args=-march=compatibility
		)
		;;

	*)
		echo "There is no platform $platform" >&2
		exit 1
		;;
esac

# The extension has to be listed, because Maven does not see that the examples need its deployment
# module and the annotation processor.
modules=runtime,dev,deployment,testkit,processor

for example in examples/"$examples"*; do
	modules+=,$example
done

./mvnw -B -ntp package -DskipTests "${options[@]}" -pl "$modules"
