#!/usr/bin/env bash
#
# Starts built examples, one after another, and checks that each one answers over HTTP. Any answer is
# fine, also 404, because most examples have no page in production. There is no MQTT broker here, and
# an example has to start without it.
#
# Usage: start-examples.sh <platform> <examples>
#
#   platform  java, linux-x64 or linux-arm64
#   examples  name of an example, or its beginning, so C0 means all examples of this level

set -euo pipefail

platform=${1:?platform}
examples=${2:?examples}

export QUARKUS_HTTP_PORT=18080

# A native executable runs in a container with a bare system, which shows that it needs nothing extra.
case $platform in
	java) image= ;;
	linux-x64) image=busybox:musl ;;
	linux-arm64) image=debian:12-slim ;;
	*)
		echo "There is no platform $platform" >&2
		exit 1
		;;
esac

# Downloaded here, so a slow download does not look like an example that cannot start.
if [[ -n $image ]]; then
	docker pull --quiet "$image"
fi

# Runs an application until it is stopped.
run() {
	if [[ -n $image ]]; then
		local executable
		executable=$(ls "$PWD/$1"/*-runner)
		exec docker run --rm --init --network host --env QUARKUS_HTTP_PORT --volume "$executable:/application:ro" "$image" /application
	else
		exec java -jar "$1"/*-runner.jar
	fi
}

# Waits up to a minute, but gives up at once when the process has ended. The log is checked as well,
# because the answer alone could come from another application on the same port.
wait_for_start() {
	for _ in {1..120}; do

		if grep --quiet "Listening on:" "$2" \
			&& curl --silent --output /dev/null "http://localhost:$QUARKUS_HTTP_PORT/"; then
			return 0
		fi

		if ! kill -0 "$1" 2> /dev/null; then
			return 1
		fi

		sleep 0.5
	done

	return 1
}

for example in examples/"$examples"*; do

	log=$example/target/start.log

	run "$example/target" > "$log" 2>&1 &
	pid=$!

	if ! wait_for_start "$pid" "$log"; then
		echo "$example did not start"
		cat "$log"
		kill $pid 2> /dev/null || true
		exit 1
	fi

	echo "$example works"

	kill $pid
	wait $pid || true
done
