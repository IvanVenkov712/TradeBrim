#!/bin/sh
set -eu

deadline=$(($(date +%s) + 120))
api=http://debezium:8083/connectors

request() {
    remaining=$((deadline - $(date +%s)))
    if [ "$remaining" -le 0 ]; then
        echo "Timed out waiting for ${name:-Kafka Connect}" >&2
        exit 1
    fi
    curl -fsS --max-time "$remaining" "$@"
}

while ! request "$api" > /dev/null; do
    sleep 2
done

for file in /config/connectors/*.json; do
    name=$(basename "$file" .json)

    request -X PUT "$api/$name/config" \
        -H "Content-Type: application/json" \
        --data-binary "@$file" > /dev/null
done

for file in /config/connectors/*.json; do
    name=$(basename "$file" .json)
    restarted=false
    while true; do
        status=$(request "$api/$name/status")
        if printf '%s\n' "$status" | jq -e '.connector.state == "RUNNING" and (.tasks | length) == 1 and .tasks[0].state == "RUNNING"' >/dev/null; then
            echo "$name connector and task are running"
            break
        fi
        if printf '%s\n' "$status" | jq -e 'any(.connector, .tasks[]; .state == "FAILED")' >/dev/null; then
            printf '%s\n' "$status" | jq -r '.connector, .tasks[] | select(.state == "FAILED") | .trace' >&2
            if [ "$restarted" = true ]; then
                exit 1
            fi
            request -X POST "$api/$name/restart?includeTasks=true&onlyFailed=true" >/dev/null
            restarted=true
        fi
        sleep 2
    done
done
