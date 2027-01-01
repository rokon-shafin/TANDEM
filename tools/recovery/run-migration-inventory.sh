#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
: "${PG_BIN:?Set PG_BIN to a PostgreSQL binary directory}"
mkdir -p target
ROOT=$(mktemp -d "$PWD/target/migration-inventory.XXXXXX")
mkdir "$ROOT/socket"
mvn -q -DskipTests compile dependency:build-classpath -Dmdep.outputFile="$ROOT/classpath" > "$ROOT/maven.log" 2>&1
"$PG_BIN/initdb" -D "$ROOT/data" --no-locale -E UTF8 > "$ROOT/init.log" 2>&1
PORT=$(python3 -c 'import socket;s=socket.socket();s.bind(("127.0.0.1",0));print(s.getsockname()[1]);s.close()')
"$PG_BIN/pg_ctl" -D "$ROOT/data" -l "$ROOT/server.log" -o "-h 127.0.0.1 -p $PORT -k $ROOT/socket" -w start
trap '"$PG_BIN/pg_ctl" -D "$ROOT/data" -m fast -w stop' EXIT
java -cp "$(cat "$ROOT/classpath")" tools/recovery/MigrationInventoryProbe.java "$PORT" \
  > "$ROOT/inventory.md" 2> "$ROOT/flyway.log"
java -cp "$(cat "$ROOT/classpath")" tools/recovery/MigrationUpgradeProbe.java "$PORT" \
  > "$ROOT/upgrade.log" 2>&1
cat "$ROOT/upgrade.log"
printf 'Migration inventory: %s\n' "$ROOT/inventory.md"
