#!/usr/bin/env bash
#
# Starts a built example and checks that it comes up and answers over HTTP, also with 404, because
# most examples have no page in production. There is no MQTT broker here, and the application has to
# start without it.
#
# Usage: smoke-test.sh <example> [image]
#
#   example  name of the example, already built
#   image    container image to run the native executable in, a system without anything extra shows
#            that the executable needs nothing extra. Without the image the jar is started.

set -euo pipefail

example=${1:?name of the example}
image=${2:-}

export QUARKUS_HTTP_PORT=18080

target=$PWD/examples/$example/target
log=$(mktemp)

if [[ -n $image ]]; then
	runner=$(ls "$target"/*-runner)
	command=(docker run --rm --init --network host --env QUARKUS_HTTP_PORT --volume "$runner:/application:ro" "$image" /application)
else
	runner=$(ls "$target"/*-runner.jar)
	command=(java -jar "$runner")
fi

"${command[@]}" > "$log" 2>&1 &
pid=$!
trap 'kill $pid 2> /dev/null || true; wait $pid || true' EXIT

for _ in {1..60}; do

	if grep --quiet "Listening on:" "$log" \
		&& curl --silent --output /dev/null "http://localhost:$QUARKUS_HTTP_PORT/"; then
		echo "$example works"
		exit 0
	fi

	if ! kill -0 $pid 2> /dev/null; then
		break
	fi

	sleep 0.5
done

echo "$example did not start"
cat "$log"
exit 1
