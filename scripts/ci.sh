#!/usr/bin/env bash
# 本地 CI：远程仓库只做备份；dev/main 提交前跑全量，push 复用结果（未命中再兜底）。
#
# 用法：
#   scripts/ci.sh              # 全量：构建 + 单测 + 格式 + lint + 未用 import + 文档检查
#   SKIP_CI=1 git commit       # 紧急跳过提交时的检查（WIP 检查点）
#   SKIP_CI=1 git push         # 紧急跳过 push 时的兜底（不推荐）
#
# 由 pre-commit hook 调用（scripts/docs-worktree.sh hooks 安装）；pre-push 在树哈希
# 未命中时兜底再跑。钩子从普通 shell 起，没有 JDK / Android SDK，所以脚本自己重入
# `nix develop`（见下）——在哪个 shell 里提交 / push 都一样。
set -euo pipefail

cd "$(dirname "$0")/.."

# 构建环境由 flake 提供（JDK 17 + Android SDK）。不在 flake 里就自己重入一次，
# 而不是让调用方记住「push 前先 nix develop」。
if [ -z "${JAVA_HOME:-}" ] || ! command -v java >/dev/null 2>&1; then
    if [ "${LUNO_CI_IN_FLAKE:-0}" = "1" ]; then
        echo "error: nix develop 里仍没有 JAVA_HOME / java，检查 flake 的 devShell" >&2
        exit 1
    fi
    if ! command -v nix >/dev/null 2>&1; then
        echo "error: 没有 JAVA_HOME / java，也没装 nix；请先进入 nix develop" >&2
        exit 1
    fi
    echo "== 进入 nix develop（提供 JDK 17 + Android SDK）=="
    export LUNO_CI_IN_FLAKE=1
    exec nix develop -c bash "$0" "$@"
fi

step() { printf '\n== %s ==\n' "$1"; }

step "Gradle 构建 + 单测（含 luno.arch 依赖门禁、Konsist 门禁）"
# 本机内存紧：限制并发与 Kotlin daemon 堆，避免构建到一半被 OOM 杀掉。
./gradlew --max-workers=2 -Dkotlin.daemon.jvmargs=-Xmx1536m \
    :app:assembleDebug testDebugUnitTest :core:config:test :core:domain:test

step "格式化（Spotless / ktlint；不合规直接失败，修复跑 spotlessApply）"
./gradlew --max-workers=2 -Dkotlin.daemon.jvmargs=-Xmx1536m spotlessCheck

step "Android lint（UnusedResources / NewApi 为 error；基线已清空，任何问题都直接失败）"
./gradlew --max-workers=2 -Dkotlin.daemon.jvmargs=-Xmx1536m lintDebug

step "lint 基线必须为空（问题修掉而不是写进 baseline）"
# 只数 <issue ...>，别把根元素 <issues> 算进去。
baselines="$(git ls-files '*/lint-baseline.xml')"
total=0
if [ -n "$baselines" ]; then
    total="$(cat $baselines | grep -c '<issue ' || true)"
fi
limit=0
if (( total > limit )); then
    echo "error: lint 基线共 $total 条，超过上限 $limit；新问题请修掉而不是写进 baseline" >&2
    exit 1
fi
if (( total < limit )); then
    echo "notice: lint 基线降到 $total 条，请把 scripts/ci.sh 的 limit 同步下调"
fi
echo "lint baseline: $total / $limit"

step "未使用 import"
unused="$(python3 scripts/check_unused_imports.py)"
echo "$unused" | tail -5
if ! grep -q "TOTAL unused imports: 0" <<<"$unused"; then
    echo "error: 存在未使用的 import，请先清理" >&2
    exit 1
fi

step "死代码（detekt：未使用的 private 成员 / 类 / 属性；@Preview 忽略）"
scripts/dead-code-check.sh

step "死代码·无入口（src/main 里无任何引用的顶层声明；门禁测试辅助 / Manifest / 插件 contributor 已白名单）"
python3 scripts/check_dead_code.py

step "脚本语法（bash -n，无设备也能跑）"
for script in scripts/*.sh; do
    bash -n "$script"
done
echo "shell syntax OK"

step "图标包生成物"
python3 scripts/gen-icon-pack.py --check

if [ -d docs ]; then
    step "文档一致性"
    python3 scripts/spec_docs.py generate >/dev/null
    python3 scripts/spec_docs.py check
else
    echo "skip: 未找到 docs/（文档 worktree 不在本机）"
fi

printf '\n本地 CI 通过。\n'
