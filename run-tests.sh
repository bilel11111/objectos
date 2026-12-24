#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
JAVA_HOME="${JAVA_HOME:-$HOME/workspace/android-toolchain/jdk21}"
export PATH="$JAVA_HOME/bin:$PATH"
OUT="${TEST_OUT:-build/test-classes}"; mkdir -p "$OUT"
javac -encoding UTF-8 -d "$OUT" \
  app/src/main/java/com/bilel/objectos/Item.java \
  app/src/main/java/com/bilel/objectos/OcrParser.java \
  app/src/main/java/com/bilel/objectos/Exporter.java \
  app/src/main/java/com/bilel/objectos/InventoryInsights.java \
  app/src/test/java/com/bilel/objectos/OcrParserTest.java \
  app/src/test/java/com/bilel/objectos/InventoryInsightsTest.java
java -cp "$OUT" com.bilel.objectos.OcrParserTest
java -cp "$OUT" com.bilel.objectos.InventoryInsightsTest
