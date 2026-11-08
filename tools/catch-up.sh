#!/usr/bin/env bash
# 一键追平上游：拉取 → 合并 → 应用橙龙的 patch → 编译
# 用法：tools/catch-up.sh [--merge-only]
set -u
cd "$(dirname "$0")/.." || exit 1

UPSTREAM_URL="https://github.com/pengchujin/aerial-tv.git"

if ! git remote | grep -q '^upstream$'; then
  git remote add upstream "$UPSTREAM_URL"
fi

echo "== 1. 取上游"
git fetch upstream --quiet || { echo "取上游失败"; exit 1; }
git fetch upstream HEAD --quiet

echo "== 2. 合并"
git merge --no-commit --no-ff FETCH_HEAD || {
  echo "!! 合并有冲突。只应出现在我们改过的钩子点（见 patches/chenglong/hooks.md）"
  git status --short | grep -E '^(UU|AA|DU|UD)' || true
  exit 2
}

if [ "${1:-}" = "--merge-only" ]; then
  echo "只合并，不应用 patch"; exit 0
fi

echo "== 3. 应用橙龙 patch"
fail=0
for p in patches/chenglong/*.patch; do
  [ -e "$p" ] || continue
  if git apply --3way "$p"; then
    echo "   ok  $(basename "$p")"
  else
    echo "   FAIL $(basename "$p")  ← 需要人工调整"
    fail=1
  fi
done

echo "== 4. 编译"
export JAVA_HOME="${JAVA_HOME:-I:/Program Files (x86)/buildtools/jdk-17}"
export GRADLE_USER_HOME="${GRADLE_USER_HOME:-I:/Program Files (x86)/Gradle/gradle-cache}"
export ANDROID_HOME="${ANDROID_HOME:-I:/Program Files (x86)/Android/Sdk}"
"I:/Program Files (x86)/Gradle/gradle-8.14.3/bin/gradle.bat" --no-daemon --console=plain \
  :app:compileStandardReleaseKotlin || exit 3

[ "$fail" = 0 ] && echo "== 追平完成：编译通过，patch 全部应用" || echo "== 编译通过，但有 patch 没打上"
