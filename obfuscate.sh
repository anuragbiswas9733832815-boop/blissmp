#!/usr/bin/env bash
set -euo pipefail

# BlissMP Obfuscator Maker Tool — CLI launcher
# Examples:
#   ./obfuscate.sh                                          # Builds & obfuscates BlissMP
#   ./obfuscate.sh -i MyPlugin.jar -o MyPlugin-obf.jar      # Obfuscates any Paper/Spigot JAR
#   ./obfuscate.sh --help                                   # Show all CLI flags

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR"

if [ "$#" -eq 0 ]; then
  exec ./gradlew obfuscateJar --no-daemon
fi

TOOL_JAR="$(ls tools/obfuscator/build/libs/BlissObfuscator-*-all.jar 2>/dev/null | head -n 1 || true)"
if [ -z "$TOOL_JAR" ] || [ ! -f "$TOOL_JAR" ]; then
  ./gradlew :obfuscator:standaloneJar --no-daemon
  TOOL_JAR="$(ls tools/obfuscator/build/libs/BlissObfuscator-*-all.jar | head -n 1)"
fi

exec java -jar "$TOOL_JAR" "$@"
