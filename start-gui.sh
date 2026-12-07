#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [[ "$(uname -s)" != Linux || "$(uname -m)" != x86_64 ]]; then
    echo "This launcher needs Linux x86_64. For your platform try Gradle runGui." >&2
    exit 1
fi
JAVA_BIN=java
if [[ -n "${JAVA_HOME:-}" ]]; then JAVA_BIN="$JAVA_HOME/bin/java"; fi
exec "$JAVA_BIN" --module-path run/lib/linux --add-modules javafx.controls \
    -cp run/file-extension-recovery.jar ru.spbgut.filerecovery.gui.GuiLauncher
