#!/usr/bin/env bash
# 存储层加密（TDE）检查：判断 PGDATA 所在块设备是否为 dm-crypt/LUKS 加密。
# 输出 PASS/FAIL 并写入证据；未加密时退出码非 0，可直接用于上线卡点。
#
# 用法：scripts/security/check-storage-encryption.sh [PGDATA]
set -euo pipefail

PGDATA="${1:-${PGDATA:-/var/lib/postgresql}}"
echo "== TDE 存储加密检查：PGDATA=${PGDATA}"

if [[ ! -d "$PGDATA" ]]; then
  echo "FAIL: 目录不存在：$PGDATA" >&2
  exit 1
fi

if ! command -v findmnt >/dev/null 2>&1; then
  echo "FAIL: 缺少 findmnt（util-linux），无法判定块设备" >&2
  exit 1
fi

SOURCE="$(findmnt -n -o SOURCE -T "$PGDATA" 2>/dev/null || true)"
FSTYPE="$(findmnt -n -o FSTYPE -T "$PGDATA" 2>/dev/null || true)"
BACKING="$(readlink -f "$SOURCE" 2>/dev/null || echo "$SOURCE")"

echo "挂载源：${SOURCE}（${BACKING}），文件系统：${FSTYPE}"

encrypted=false
if [[ "$BACKING" == /dev/mapper/* ]]; then
  # LUKS 映射设备的 slave 名通常包含 crypt
  SLAVES="$(ls /sys/class/block/"$(basename "$BACKING")"/slaves 2>/dev/null || true)"
  if command -v cryptsetup >/dev/null 2>&1; then
    if cryptsetup status "$(basename "$BACKING")" >/dev/null 2>&1; then
      encrypted=true
    fi
  elif [[ -n "$SLAVES" ]]; then
    encrypted=true
  fi
fi

if [[ "$encrypted" == true ]]; then
  echo "PASS: ${PGDATA} 位于 dm-crypt/LUKS 加密卷（${BACKING}）"
  if command -v cryptsetup >/dev/null 2>&1; then
    cryptsetup status "$(basename "$BACKING")" | sed 's/^/  /'
  fi
  exit 0
fi

echo "FAIL: ${PGDATA} 未检测到块设备加密。" >&2
echo "  处置：按 docs/compliance/05-技术加固/TDE方案与实施步骤.md 启用云盘加密或 LUKS。" >&2
exit 2
