#!/usr/bin/env bash
# 维护只存在于本地的 docs 分支 + 独立 worktree。
#
# 规则：
# - docs 分支只放文档，永不 push、永不 merge。
# - docs 分支永远 rebase 到最新的 dev（可用 LUNO_DOCS_BASE=main 切换）。
# - 主 worktree 继续用 dev/main；docs/ 通过软链接指向 docs worktree。
# - pre-push 只允许 dev/main；pre-merge-commit 拒绝把 docs 合入 dev/main。
# - dev/main 的 pre-commit 跑全量本地 CI（scripts/ci.sh）；结果按树哈希记录，
#   pre-push 命中则跳过、未命中再兜底跑一次。
#
# - docs 分支永远只有 1 个提交：每次保存用 amend，rebase 只重放 1 个提交。
#   需要保留历史时打快照 tag（docs/snapshot-<时间>），分支本身不堆提交。
# - docs 分支上直接 `git commit` 会被 pre-commit 拦下：只允许 `commit -m` 子命令
#   （内部用 LUNO_DOCS_COMMIT=1 放行），避免单提交约束被绕过。
#
# 用法：
#   scripts/docs-worktree.sh init     # 首次创建 worktree + 安装 hooks
#   scripts/docs-worktree.sh sync     # 拉取并 rebase docs 到基础分支
#   scripts/docs-worktree.sh commit -m "docs: ..."   # 提交（单提交：已有则 amend）并 rebase 到基础分支
#   scripts/docs-worktree.sh snapshot [name]         # 给当前文档打快照 tag
#   scripts/docs-worktree.sh squash   # 把已有多个 docs 提交压成 1 个
#   scripts/docs-worktree.sh status
#   scripts/docs-worktree.sh hooks    # 只重新安装 hooks
set -euo pipefail

MAIN_ROOT="$(git worktree list --porcelain | awk '/^worktree /{print substr($0,10); exit}')"
DOCS_BRANCH="${LUNO_DOCS_BRANCH:-docs}"
DOCS_WT="${LUNO_DOCS_WORKTREE:-$(dirname "$MAIN_ROOT")/Luno-docs}"
BASE="${LUNO_DOCS_BASE:-dev}"

die() { echo "error: $*" >&2; exit 1; }

base_ref() {
    git -C "$MAIN_ROOT" rev-parse --verify --quiet "$BASE" >/dev/null ||
        git -C "$MAIN_ROOT" rev-parse --verify --quiet main >/dev/null ||
        die "找不到基础分支 $BASE / main"
    git -C "$MAIN_ROOT" rev-parse --verify --quiet "$BASE" >/dev/null && echo "$BASE" || echo main
}

worktree_exists() {
    git -C "$MAIN_ROOT" worktree list --porcelain | grep -Fxq "worktree $DOCS_WT"
}

enable_sparse() {
    # docs worktree 只看文档；代码仍在 docs 分支的提交树里，只是不检出。
    git -C "$DOCS_WT" sparse-checkout init --no-cone >/dev/null 2>&1 || true
    git -C "$DOCS_WT" sparse-checkout set '/.gitignore' '/docs/' '/AGENTS.md' >/dev/null 2>&1 || true
}

install_hooks() {
    local hook_dir common_dir
    # --git-common-dir 可能是相对路径（相对 MAIN_ROOT），不能直接在当前 cwd 用。
    common_dir="$(git -C "$MAIN_ROOT" rev-parse --git-common-dir)"
    case "$common_dir" in
        /*) ;;
        *) common_dir="$MAIN_ROOT/$common_dir" ;;
    esac
    hook_dir="$common_dir/hooks"
    mkdir -p "$hook_dir"

    # pre-commit 守三件事：main 不许直提；docs 只许走 docs-worktree.sh commit；
    # dev / main 提交前跑全量本地 CI（push 复用结果，见 pre-push）。
    # 原 main 守卫本来就只存在于 .git/hooks 里，由本脚本接管后不再手工维护。
    cat > "$hook_dir/pre-commit" <<'HOOK'
#!/bin/sh
# main：禁止直接提交，仅放行合并提交。
#
# git merge --no-ff 创建合并提交时会先跑 pre-merge-commit（其默认实现调用
# pre-commit）；冲突后手工 git commit 时直接跑 pre-commit。两种情况都存在
# MERGE_HEAD，据此放行。revert / cherry-pick 没有 MERGE_HEAD，会被拦下。

branch=$(git branch --show-current 2>/dev/null)
case "$branch" in
    main)
        if [ ! -f "$(git rev-parse --git-dir)/MERGE_HEAD" ]; then
            echo "error: 禁止直接提交到 main 分支" >&2
            echo "  开发:  git switch dev" >&2
            echo "  合入:  git switch main && git merge --ff-only dev" >&2
            echo "  绕过:  git commit --no-verify" >&2
            exit 1
        fi
        ;;
    docs)
        # 单提交约束靠 amend 维持；直接 commit 会堆出第 2 个提交。
        [ "${LUNO_DOCS_COMMIT:-0}" = "1" ] && exit 0
        echo "error: docs 分支不允许直接 git commit（会破坏单提交约束）" >&2
        echo "  保存:  scripts/docs-worktree.sh commit -m \"docs: ...\"" >&2
        echo "  已有多个提交: scripts/docs-worktree.sh squash" >&2
        exit 1
        ;;
    dev)
        ;;
    *)
        # 只守 dev / main；其它分支（含 detached HEAD）不跑代码门禁。
        exit 0
        ;;
esac

# 本地 CI：错误在提交创建前暴露，避免 push 时再 amend / rebase。
# 紧急跳过：SKIP_CI=1 git commit
if [ "${SKIP_CI:-0}" != "1" ]; then
    ./scripts/ci.sh || exit 1

    # 工作区 == 暂存区时，CI 结果对应的就是即将提交的树；记录后 pre-push 直接复用。
    # 有未暂存 / 未跟踪文件时不记，push 前再跑一次兜底，避免测的和提交的不是同一份。
    git_dir=$(git rev-parse --git-dir)
    if git diff --quiet && [ -z "$(git ls-files --others --exclude-standard)" ]; then
        git write-tree > "$git_dir/luno-ci-tree"
    else
        rm -f "$git_dir/luno-ci-tree"
        echo "notice: 工作区有未提交内容，push 时会再跑一次全量 CI"
    fi
else
    echo "skip: SKIP_CI=1，跳过本地 CI"
fi
exit 0
HOOK

    cat > "$hook_dir/pre-push" <<'HOOK'
#!/bin/sh
# 本项目只允许 push dev / main；docs 分支永远留在本地。
head_sha=$(git rev-parse HEAD 2>/dev/null || true)
reuse_ci=1
while read -r local_ref local_sha remote_ref remote_sha; do
    case "$local_ref:$remote_ref" in
        refs/heads/dev:refs/heads/dev|refs/heads/main:refs/heads/main)
            ;;
        *)
            echo "error: 只允许 push dev 或 main（收到 $local_ref -> $remote_ref）" >&2
            echo "  docs 分支只保存在本地，不 push、不合并。" >&2
            echo "  如确需绕过：git push --no-verify" >&2
            exit 1
            ;;
    esac
    # 推的不是当前 HEAD（例如一次推多个分支）时不能复用标记。
    [ "$local_sha" = "$head_sha" ] || reuse_ci=0
done

# 本地 CI：提交前已跑过就复用；否则 push 前兜底跑全量。
# 紧急跳过：SKIP_CI=1 git push
if [ "${SKIP_CI:-0}" != "1" ]; then
    marker="$(git rev-parse --git-dir)/luno-ci-tree"
    head_tree=$(git rev-parse 'HEAD^{tree}' 2>/dev/null || true)
    if [ "$reuse_ci" = "1" ] && [ -f "$marker" ] && [ -n "$head_tree" ] && \
        [ "$(cat "$marker")" = "$head_tree" ]; then
        echo "本地 CI 已在提交时通过（$head_tree），跳过"
    else
        ./scripts/ci.sh || exit 1
    fi
fi
exit 0
HOOK

    cat > "$hook_dir/pre-merge-commit" <<'HOOK'
#!/bin/sh
# docs 分支只存在于本地，不允许合入 dev/main。
branch=$(git branch --show-current 2>/dev/null || true)
[ "$branch" = "dev" ] || [ "$branch" = "main" ] || exit 0

docs_sha=$(git rev-parse --verify --quiet refs/heads/docs || true)
merge_sha=$(git rev-parse --verify --quiet MERGE_HEAD || true)
if [ -n "$docs_sha" ] && [ "$merge_sha" = "$docs_sha" ]; then
    echo "error: 不允许把 docs 分支合入 $branch" >&2
    exit 1
fi

if git diff --cached --name-only | grep -qE '^docs/'; then
    echo "error: $branch 不允许提交 docs/ 变更；请在 docs worktree 里提交" >&2
    exit 1
fi
exit 0
HOOK

    cat > "$hook_dir/post-merge" <<'HOOK'
#!/bin/sh
# dev/main 更新后，把 docs 分支 rebase 到最新基础分支。
branch=$(git branch --show-current 2>/dev/null || true)
[ "$branch" = "dev" ] || [ "$branch" = "main" ] || exit 0

wt="${LUNO_DOCS_WORKTREE:-$(dirname "$(git rev-parse --show-toplevel)")/Luno-docs}"
[ -d "$wt" ] || exit 0

# git 在 hook 里会继承主 worktree 的 GIT_DIR（相对路径 .git）；
# 不 unset 的话 `git -C <docs worktree>` 会去读 docs/.git/index，而那里是 gitdir 指针文件。
unset GIT_DIR GIT_WORK_TREE GIT_INDEX_FILE

if [ -n "$(git -C "$wt" status --porcelain 2>/dev/null)" ]; then
    echo "docs worktree 有未提交改动，跳过自动 rebase：$wt" >&2
    exit 0
fi

base="${LUNO_DOCS_BASE:-dev}"
git -C "$wt" rev-parse --verify --quiet "$base" >/dev/null || base=main

# docs 分支约定只比 base 多 1 个文档提交。代码提交被 amend 后，旧的代码提交会
# 残留在 docs 分支里，直接 rebase 会把旧代码重放到新 base 上并冲突；此时只重放
# 最后一个文档提交。若更早的提交确实改了 docs，则仍走普通 rebase，不丢文档历史。
rebase_docs() {
    if git -C "$wt" log --format= --name-only "$base..HEAD~1" 2>/dev/null | grep -q '^docs/'; then
        git -C "$wt" rebase "$base"
    else
        git -C "$wt" rebase --onto "$base" HEAD~1
    fi
}

if ! rebase_docs >/dev/null 2>/tmp/luno-docs-rebase.err; then
    git -C "$wt" rebase --abort >/dev/null 2>&1 || true
    echo "docs 自动 rebase 失败，日志：/tmp/luno-docs-rebase.err" >&2
    cat /tmp/luno-docs-rebase.err >&2
fi
exit 0
HOOK

    cp "$hook_dir/post-merge" "$hook_dir/post-commit"
    cp "$hook_dir/post-merge" "$hook_dir/post-rewrite"

    chmod +x "$hook_dir/pre-commit" "$hook_dir/pre-push" "$hook_dir/pre-merge-commit" \
        "$hook_dir/post-merge" "$hook_dir/post-commit" "$hook_dir/post-rewrite"
    echo "hooks installed: $hook_dir"
}

ensure_ignore() {
    local root="$1"
    local ignore="$root/.gitignore"
    [ -f "$ignore" ] || return 0
    python3 - "$ignore" <<'PY'
import sys
p = sys.argv[1]
lines = open(p, encoding="utf-8").read().splitlines()
out = ["docs" if line in ("docs", "docs/") else line for line in lines]
# 实体在 docs worktree，其余工作区靠软链接挂接，故这两个条目必须被忽略。
for needed in ("docs", "AGENTS.md"):
    if needed not in out:
        out.append(needed)
open(p, "w", encoding="utf-8").write("\n".join(out) + "\n")
PY
}

# 单个条目：实体在 docs worktree，其余工作区用软链接挂接。
# 已是软链接则跳过；是真实文件则跳过并提示，避免覆盖用户内容。
link_one() {
    local wt="$1" item="$2"
    local target="$DOCS_WT/$item"
    [ -e "$target" ] || return 0
    [ -L "$wt/$item" ] && return 0
    if [ -e "$wt/$item" ]; then
        echo "skip: $wt/$item 是真实文件；先备份/移走再跑 init：$wt" >&2
        return 0
    fi
    ln -s "$(realpath --relative-to="$wt" "$target")" "$wt/$item"
    echo "linked $wt/$item -> $target"
}

# docs 目录与根目录 AGENTS.md 都由本函数统一挂接；新增条目加进 LINKED_ITEMS。
LINKED_ITEMS="docs AGENTS.md"

link_worktrees() {
    local wt item
    git -C "$MAIN_ROOT" worktree list --porcelain | awk '/^worktree /{print substr($0,10)}' | while read -r wt; do
        [ "$wt" = "$DOCS_WT" ] && continue
        [ -d "$wt" ] || continue
        ensure_ignore "$wt"
        for item in $LINKED_ITEMS; do
            link_one "$wt" "$item"
        done
    done
}

cmd_init() {
    local base
    base="$(base_ref)"

    if ! git -C "$MAIN_ROOT" show-ref --verify --quiet "refs/heads/$DOCS_BRANCH"; then
        worktree_exists && die "worktree 已存在但分支 $DOCS_BRANCH 不存在：$DOCS_WT"
        git -C "$MAIN_ROOT" worktree add -b "$DOCS_BRANCH" "$DOCS_WT" "$base"
        if [ -d "$MAIN_ROOT/docs" ] && [ ! -e "$DOCS_WT/docs" ]; then
            mv "$MAIN_ROOT/docs" "$DOCS_WT/docs"
        fi
        # docs 分支不继承 main/dev 的 docs/ ignore
        python3 - "$DOCS_WT/.gitignore" <<'PY'
import sys
p = sys.argv[1]
lines = open(p, encoding="utf-8").read().splitlines()
out = [line for line in lines if line not in ("docs", "docs/")]
block = [
    "# 模型 / 大文件：可重新下载，不纳入 docs 分支",
    "# 文件仍保留在 worktree 磁盘上，供 main / dev-ws 通过 docs 软链接使用",
    "/docs/ppocrv/",
    "*.tflite",
    "*.onnx",
    "*.zip",
]
if "/docs/ppocrv/" not in out:
    out.extend([""] + block)
open(p, "w", encoding="utf-8").write("\n".join(out) + "\n")
PY
        git -C "$DOCS_WT" add -A .gitignore docs
        LUNO_DOCS_COMMIT=1 git -C "$DOCS_WT" commit -m "docs: track documentation without model assets"
    else
        worktree_exists || git -C "$MAIN_ROOT" worktree add "$DOCS_WT" "$DOCS_BRANCH"
    fi

    link_worktrees
    enable_sparse
    install_hooks
    echo
    echo "docs worktree: $DOCS_WT"
    echo "docs branch:   $DOCS_BRANCH (base: $base)"
    echo "只在 $DOCS_WT 里编辑/提交文档；主 worktree 的 docs 是软链接。"
}

cmd_sync() {
    [ -d "$DOCS_WT" ] || die "docs worktree 不存在，先运行 init"
    git -C "$MAIN_ROOT" fetch origin --prune >/dev/null 2>&1 || true
    if [ -n "$(git -C "$DOCS_WT" status --porcelain)" ]; then
        die "docs worktree 有未提交改动，先提交或 stash：$DOCS_WT"
    fi
    local base
    base="$(base_ref)"
    rebase_docs_onto "$base"
    echo "docs rebased onto $base"
}

# 代码提交被 amend 后，docs 分支里会残留旧代码提交；直接 rebase 会重放旧代码
# 并冲突。只有在 HEAD~1..base 不含 docs 文件时，才只重放最后一个文档提交。
rebase_docs_onto() {
    local base="$1"
    if git -C "$DOCS_WT" merge-base --is-ancestor "$base" HEAD; then return 0; fi
    if git -C "$DOCS_WT" log --format= --name-only "$base..HEAD~1" 2>/dev/null | grep -q '^docs/'; then
        git -C "$DOCS_WT" rebase "$base"
    else
        git -C "$DOCS_WT" rebase --onto "$base" HEAD~1
    fi
}

# docs 分支上相对 base 的提交数。
docs_commit_count() {
    local base
    base="$(base_ref)"
    git -C "$DOCS_WT" rev-list --count "$base..$DOCS_BRANCH" 2>/dev/null || echo 0
}

cmd_snapshot() {
    [ -d "$DOCS_WT" ] || die "docs worktree 不存在，先运行 init"
    local name="${1:-snapshot-$(date +%Y%m%d-%H%M%S)}"
    local tag="docs/$name"
    git -C "$DOCS_WT" tag -f "$tag" HEAD >/dev/null
    echo "snapshot tag: $tag -> $(git -C "$DOCS_WT" rev-parse --short HEAD)"
}

# 把 docs 分支上相对 base 的所有提交压成 1 个（保留工作树内容）。
squash_onto_base() {
    local base count
    base="$(base_ref)"
    count="$(docs_commit_count)"
    [ "$count" -le 1 ] && return 0
    git -C "$DOCS_WT" reset --soft "$base"
    LUNO_DOCS_COMMIT=1 git -C "$DOCS_WT" commit -q -m "docs: Luno 规范文档（单提交，快照见 docs/snapshot-* tag）"
    echo "docs squashed: $count -> 1 commit"
}

cmd_squash() {
    [ -d "$DOCS_WT" ] || die "docs worktree 不存在，先运行 init"
    if [ -n "$(git -C "$DOCS_WT" status --porcelain)" ]; then
        die "docs worktree 有未提交改动，先运行 $0 commit 或 stash"
    fi
    local count
    count="$(docs_commit_count)"
    if [ "$count" -le 1 ]; then
        echo "docs 已经是 $count 个提交，无需 squash"
        return 0
    fi
    cmd_snapshot "pre-squash-$(date +%Y%m%d-%H%M%S)"
    squash_onto_base
}

cmd_commit() {
    [ -d "$DOCS_WT" ] || die "docs worktree 不存在，先运行 init"
    local msg=""
    while [ $# -gt 0 ]; do
        case "$1" in
            -m|--message) msg="${2:-}"; shift 2 ;;
            *) die "未知参数：$1（用法：commit -m \"docs: ...\"）" ;;
        esac
    done

    (
        cd "$DOCS_WT"
        # 放行本子命令触发的 commit/amend：pre-commit 只认这一个开关。
        export LUNO_DOCS_COMMIT=1
        git add -A docs .gitignore AGENTS.md

        if [ -z "$msg" ]; then
            msg="docs: update specs ($(date +%Y-%m-%d\ %H:%M))"
        fi

        local base count
        base="$(base_ref)"
        count="$(git rev-list --count "$base..HEAD" 2>/dev/null || echo 0)"

        if [ "$count" -eq 0 ]; then
            git commit -q -m "$msg"
            echo "docs: 新建提交（分支保持单提交）"
        else
            # 单提交策略：内容变了就 amend，不再新增提交。
            if git diff --cached --quiet HEAD; then
                git commit -q --amend --no-edit
                echo "docs: 已 amend（内容无变化或仅元信息更新）"
            else
                git commit -q --amend -m "$msg"
                echo "docs: 已 amend 到单提交（$count 个提交压成 1 个）"
            fi
        fi
    )

    # 代码提交发生在文档提交之前时，post-commit 会因为 docs worktree 脏而跳过 rebase；
    # 保存文档后在这里补一次，保证 docs 始终基于最新 base。
    local base
    base="$(base_ref)"
    if ! rebase_docs_onto "$base"; then
        git -C "$DOCS_WT" rebase --abort >/dev/null 2>&1 || true
        die "docs rebase 到 $base 失败，请手工处理：$DOCS_WT"
    fi
    echo "docs: 已 rebase 到 $base"
}

cmd_status() {
    local base
    base="$(base_ref)"
    echo "main worktree: $MAIN_ROOT"
    echo "docs worktree: $DOCS_WT"
    echo "docs branch:   $DOCS_BRANCH"
    echo "base:          $base"
    if [ -d "$DOCS_WT" ]; then
        git -C "$DOCS_WT" status --short --branch
        echo "commits ahead of $base: $(docs_commit_count)（约定为 1）"
        git -C "$DOCS_WT" log --oneline -1
        git -C "$DOCS_WT" tag -l 'docs/*' | tail -3
    else
        echo "docs worktree 尚未创建"
    fi
    echo "linked docs:"
    git -C "$MAIN_ROOT" worktree list --porcelain | awk '/^worktree /{print substr($0,10)}' | while read -r wt; do
        [ "$wt" = "$DOCS_WT" ] && continue
        [ -e "$wt/docs" ] || [ -L "$wt/docs" ] || continue
        ls -ld "$wt/docs" 2>/dev/null || true
    done
}

case "${1:-status}" in
    init) cmd_init ;;
    sync) cmd_sync ;;
    commit) shift; cmd_commit "$@" ;;
    snapshot) shift; cmd_snapshot "$@" ;;
    squash) cmd_squash ;;
    status) cmd_status ;;
    hooks) install_hooks ;;
    *) echo "usage: $0 {init|sync|commit -m <msg>|snapshot [name]|squash|status|hooks}" >&2; exit 2 ;;
esac
