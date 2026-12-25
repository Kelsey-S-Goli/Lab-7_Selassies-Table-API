#!/usr/bin/env bash
# Checks that the suite can still catch a fault: applies one change to a scratch copy of the API, runs the suite
# against it, and requires every test in must-fail.txt to fail. An empty must-fail.txt means the suite must stay green.
# reservation-api/ itself is never modified.
#
# Usage: fault-injection/run.sh <fault> [port]
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
fault="${1:?usage: run.sh <fault> [port]}"
port="${2:-18080}"
work="$(mktemp -d)"
api_pid=""
trap '[ -n "$api_pid" ] && kill "$api_pid" 2>/dev/null; wait 2>/dev/null; rm -rf "$work"' EXIT

mkdir "$work/api" "$work/tests"
cp -r "$root/reservation-api/pom.xml" "$root/reservation-api/src" "$work/api/"
cp -r "$root/pom.xml" "$root/src" "$work/tests/"

echo "== $fault: building a scratch copy of the API"
(cd "$work/api" && git apply --ignore-whitespace "$root/fault-injection/$fault/change.patch") || {
  echo "The patch no longer applies: the API changed around it. Refresh fault-injection/$fault/change.patch."; exit 2; }
mvn -q -B -ntp -f "$work/api/pom.xml" -Dmaven.test.skip=true package

java -jar "$work"/api/target/*.jar --server.port="$port" > "$work/api.log" 2>&1 &
api_pid=$!
curl -sf --retry 60 --retry-connrefused --retry-delay 1 -o /dev/null "http://localhost:$port/api/tables" || {
  cat "$work/api.log"; exit 2; }

echo "== $fault: running the suite"
mvn -q -B -ntp -f "$work/tests/pom.xml" -Dbase.url="http://localhost:$port" test > "$work/suite.log" 2>&1 || true

results="$work/tests/target/allure-results"
ls "$results"/*-result.json > /dev/null 2>&1 || { tail -30 "$work/suite.log"; echo "FAIL: the suite did not run"; exit 1; }
failed="$(grep -lE '"status":"(failed|broken)"' "$results"/*-result.json | xargs -r grep -ohE '"fullName":"[^"]+"' | sort -u || true)"

if [ ! -s "$root/fault-injection/$fault/must-fail.txt" ]; then
  [ -z "$failed" ] || { echo "FAIL: this change is harmless, but these tests failed:"; echo "$failed"; exit 1; }
  echo "OK $fault: every test tolerated the change"
  exit 0
fi
while read -r test; do
  grep -q "\.$test\"" <<< "$failed" || { echo "FAIL: $fault was NOT caught by $test"; exit 1; }
  echo "OK $fault: caught by $test"
done < "$root/fault-injection/$fault/must-fail.txt"
