#!/usr/bin/env bash
set -e
cd "$(dirname "$0")"
JAVA_HOME="${JAVA_HOME:-$HOME/workspace/android-toolchain/jdk21}"
export PATH="$JAVA_HOME/bin:$PATH"
mkdir -p /tmp/objectos-test
javac -d /tmp/objectos-test \
  app/src/main/java/com/bilel/objectos/Item.java \
  app/src/main/java/com/bilel/objectos/OcrParser.java \
  app/src/main/java/com/bilel/objectos/Exporter.java \
  app/src/test/java/com/bilel/objectos/OcrParserTest.java
java -cp /tmp/objectos-test com.bilel.objectos.OcrParserTest
