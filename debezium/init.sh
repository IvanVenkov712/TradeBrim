#!/bin/sh
set -eu

until curl -fsS http://debezium:8083/connectors > /dev/null; do
    sleep 2
done

for file in /config/connectors/*.json; do
    name=$(basename "$file" .json)

    curl -fsS -X PUT \
        "http://debezium:8083/connectors/$name/config" \
        -H "Content-Type: application/json" \
        --data-binary "@$file"
done