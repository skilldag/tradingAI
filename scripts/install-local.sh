#!/usr/bin/env bash
# 将 crquant jar 安装到 ~/.ivy2/local（无需 scaladoc / Maven Central）
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

VERSION="0.1.0"
ORG="io.crquant"
NAME="crquant"
JAR_PATH="$ROOT/out/crquant/jar.dest/out.jar"

if [[ ! -f "$JAR_PATH" ]]; then
  echo "building jar..."
  mill crquant.jar >/dev/null
fi

IVY_DIR="$HOME/.ivy2/local/$ORG/$NAME/$VERSION"
mkdir -p "$IVY_DIR"
cp "$JAR_PATH" "$IVY_DIR/${NAME}_3-${VERSION}.jar"

cat >"$IVY_DIR/ivy.xml" <<EOF
<ivy-module version="2.0">
  <info organisation="$ORG" module="$NAME" revision="$VERSION"/>
  <publications>
    <artifact name="${NAME}_3" type="jar" ext="jar"/>
  </publications>
</ivy-module>
EOF

echo "Installed: $ORG::$NAME:$VERSION"
echo "  jar: $IVY_DIR/${NAME}_3-${VERSION}.jar"
