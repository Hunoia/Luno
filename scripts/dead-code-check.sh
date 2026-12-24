#!/usr/bin/env bash
# 死代码门禁：detekt 检查未使用的 private 成员 / 类 / 属性（+ 冗余抑制）。
# 未使用 import 由 scripts/check_unused_imports.py 单独把关（见 ci.sh）。
#
# 首次运行会下载 detekt-cli（固定版本，缓存到 .gradle/ 下，不入库）。
# 需在 nix develop（含 JDK 17）里运行；ci.sh 已自动重入 flake。
set -euo pipefail
cd "$(dirname "$0")/.."

DETEKT_VERSION="1.23.8"
JAR="${DETEKT_JAR:-.gradle/luno-detekt/detekt-cli-${DETEKT_VERSION}-all.jar}"
if [ ! -f "$JAR" ]; then
    mkdir -p "$(dirname "$JAR")"
    echo "== 下载 detekt-cli ${DETEKT_VERSION}（首次运行，缓存到 $JAR）=="
    curl -fsSL -o "$JAR" \
        "https://github.com/detekt/detekt/releases/download/v${DETEKT_VERSION}/detekt-cli-${DETEKT_VERSION}-all.jar"
fi

exec java -jar "$JAR" \
    --config scripts/detekt.yml \
    --input app,capability,core,feature,ui,build-logic \
    --excludes '**/build/**' \
    --jvm-target 17
