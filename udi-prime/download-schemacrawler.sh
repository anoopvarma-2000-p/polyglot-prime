#!/usr/bin/env bash
# Downloads the SchemaCrawler CLI jars (no installation needed, only Java 17+).
#
# Usage: ./download-schemacrawler.sh [dest-dir]     (default: lib/schemacrawler)
#
# Run SchemaCrawler afterwards with:
#   java -cp "lib/schemacrawler/*:lib/postgresql-42.7.3.jar" schemacrawler.Main --help
#
# Not included: schemacrawler-scripting (Mermaid/PlantUML templates, pulls ~185 MB of GraalVM).
# htmlx/png diagram output needs Graphviz on PATH; plain html output does not.

set -euo pipefail

DEST="${1:-$(dirname "$0")/lib/schemacrawler}"
MAVEN="https://repo1.maven.org/maven2"
SC_VERSION="18.0.4"

SC_ARTIFACTS=(
  schemacrawler
  schemacrawler-commandline
  schemacrawler-dbconnectors
  schemacrawler-operations
  schemacrawler-text
  schemacrawler-diagram
  schemacrawler-lint
  schemacrawler-postgresql
)

# Maven repo path (group/artifact/version) of each third-party dependency
DEPS=(
  info/picocli/picocli/4.7.7
  org/jline/jline/4.7.0
  org/jline/jline-picocli/4.7.0
  com/typesafe/config/1.4.10
  org/jspecify/jspecify/1.0.1
  org/snakeyaml/snakeyaml-engine/3.0.1
  tools/jackson/core/jackson-core/3.3.0
  tools/jackson/core/jackson-databind/3.3.0
  tools/jackson/dataformat/jackson-dataformat-yaml/3.3.0
  com/fasterxml/jackson/core/jackson-annotations/2.23
)

for a in "${SC_ARTIFACTS[@]}"; do
  DEPS+=("us/fatehi/$a/$SC_VERSION")
done

mkdir -p "$DEST"

for path in "${DEPS[@]}"; do
  version="${path##*/}"
  artifact="$(basename "$(dirname "$path")")"
  jar="$artifact-$version.jar"
  if [[ -f "$DEST/$jar" ]]; then
    echo "exists   $jar"
    continue
  fi
  echo "download $jar"
  curl -fsSL -o "$DEST/$jar.part" "$MAVEN/$path/$jar"
  mv "$DEST/$jar.part" "$DEST/$jar"
done

echo "SchemaCrawler $SC_VERSION jars are in $DEST"
