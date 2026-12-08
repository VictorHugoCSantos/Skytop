#!/usr/bin/env bash
# Skytop 1.2-beta - build script for Linux/macOS.
# Usage: ./build.sh [test|clean]      Needs JDK 25+. Output: build/libs/skytop-1.2-beta.jar
set -euo pipefail
cd "$(dirname "$0")"

if [[ "${1:-}" == "clean" ]]; then ./gradlew clean; exit 0; fi

JAVA_CMD="${JAVA_HOME:+$JAVA_HOME/bin/java}"
[[ -x "${JAVA_CMD:-}" ]] || JAVA_CMD="$(command -v java || true)"
if [[ -z "$JAVA_CMD" ]]; then
  echo "[Skytop] Java not found. Install JDK 25 (e.g. Eclipse Temurin 25) and set JAVA_HOME." >&2; exit 1
fi
MAJOR="$("$JAVA_CMD" -version 2>&1 | head -n1 | sed -E 's/.*version "([0-9]+).*/\1/')"
if [[ "$MAJOR" -lt 25 ]]; then
  echo "[Skytop] Java $MAJOR found, but JDK 25 or newer is required." >&2; exit 1
fi
echo "[Skytop] Using Java $MAJOR."

if [[ "${1:-}" == "test" ]]; then ./gradlew --no-daemon test securityScan; exit 0; fi
./gradlew --no-daemon clean build
echo
echo "[Skytop] BUILD OK  ->  build/libs/skytop-1.2-beta.jar  (checksums: build/libs/SHA256SUMS.txt)"
