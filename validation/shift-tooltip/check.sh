#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/../.."
classes="$(mktemp -d)"
trap 'rm -rf "$classes"' EXIT
javac --release 17 -d "$classes" \
  src/main/java/thaumcraft/scanning/client/ShiftTooltipLayout.java \
  validation/shift-tooltip/ShiftTooltipLayoutCheck.java
java -cp "$classes" thaumcraft.scanning.client.ShiftTooltipLayoutCheck
echo "Shift tooltip layout checks passed"
