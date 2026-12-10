#!/bin/sh
# Builds BetterThanBasic with Gradle and starts the web server (frontend + API). For macOS and Linux;
# on Windows use run-server.ps1.
#
#   ./run-server.sh                  # port 8080
#   ./run-server.sh --port 9000
#   ./run-server.sh --compile-only
#
# Stop the server with Ctrl+C. Uses the Gradle wrapper (gradlew), which downloads Gradle,
# the libraries and, if none is installed, a JDK 25 on first use. Nothing else needs installing
# except a Java 17+ to start Gradle itself.

set -e
port=8080
compile_only=false
while [ $# -gt 0 ]; do
    case "$1" in
        -p|--port) port="$2"; shift 2 ;;
        -c|--compile-only) compile_only=true; shift ;;
        -h|--help) sed -n '2,11p' "$0"; exit 0 ;;
        *) echo "Unknown option: $1 (use --port N or --compile-only)" >&2; exit 1 ;;
    esac
done

# athletes/, athletes.txt and frontend/ are found relative to the project folder.
cd "$(dirname "$0")"

if [ "$compile_only" = true ]; then
    sh ./gradlew --console=plain classes
    echo "Compiled."
    exit 0
fi

exec sh ./gradlew --console=plain run --args="$port"
