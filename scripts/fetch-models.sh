#!/usr/bin/env bash
# 下载随包内置的模型二进制（模型不入 git）。检出后跑一次：scripts/fetch-models.sh
#
# 文件落到 docs/ppocrv 与 docs/cutout（构建的 syncOcrModels / syncCutoutModels 从这里读）。
# 已存在且 sha256 一致的文件跳过；不一致直接失败，不覆盖。
# --check 只校验不下载（缺失或损坏退出 1），供脚本 / CI 用。
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
MODE="${1:-}"

# 目录|文件|sha256|来源 URL
FILES=(
  "ppocrv|ppocrv6_small_det_640_fp32.tflite|ec9430b6e592ffb28e83b6bab539262a30d267d2475c136b193926ad83835768|https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT/resolve/main/ppocrv6_small_det_640_fp32.tflite"
  "ppocrv|ppocrv6_small_rec_640_fp32.tflite|904c9a589763123d8a4c01d205c78669cfe3723b2a23b2221bdeb26fccc66a5d|https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT/resolve/main/ppocrv6_small_rec_640_fp32.tflite"
  "ppocrv|characters.json|9c89db8aa95ad30c83ee305d53d366c6bba3f85ff2eab0375ef345fd50b0674a|https://huggingface.co/litert-community/PP-OCRv6-Small-LiteRT/resolve/main/characters.json"
  "cutout|u2netp_320.tflite|558136589a47e97f53944ac3f65ba56f4efb5f6bae8e92b573e7c463d20fdb58|https://huggingface.co/wasi-master/u2netp-tflite/resolve/main/u2netp.tflite"
)

sha() { sha256sum "$1" | cut -d' ' -f1; }

status=0
for entry in "${FILES[@]}"; do
  IFS='|' read -r dir name sum url <<<"$entry"
  target="$ROOT/docs/$dir/$name"
  if [[ -f "$target" ]]; then
    if [[ "$(sha "$target")" == "$sum" ]]; then
      echo "ok      docs/$dir/$name"
      continue
    fi
    echo "error   docs/$dir/$name 已存在但 sha256 不符（不覆盖，请手动处理）" >&2
    status=1
    continue
  fi
  if [[ "$MODE" == "--check" ]]; then
    echo "missing docs/$dir/$name" >&2
    status=1
    continue
  fi
  mkdir -p "$(dirname "$target")"
  tmp="$target.part"
  echo "fetch   $url"
  if ! curl -fL --retry 3 --connect-timeout 20 -o "$tmp" "$url"; then
    rm -f "$tmp"
    echo "error   下载失败：$url" >&2
    status=1
    continue
  fi
  if [[ "$(sha "$tmp")" != "$sum" ]]; then
    rm -f "$tmp"
    echo "error   docs/$dir/$name 下载内容 sha256 不符（上游文件变了？核对后更新本脚本的校验值）" >&2
    status=1
    continue
  fi
  mv "$tmp" "$target"
  echo "saved   docs/$dir/$name"
done
exit "$status"
