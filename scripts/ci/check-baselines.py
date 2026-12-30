#!/usr/bin/env python3
"""合规基线校验（增量门禁）。

用法：
    python3 scripts/ci/check-baselines.py            # 校验，违反基线退出 1
    python3 scripts/ci/check-baselines.py --update   # 重新生成基线文件

基线只允许「减」，新增违规会让 CI 失败。两条规则对应《丰麟云创 SaaS 全生命周期
标准化开发执行手册》第 3 章：

1. SQL 禁止 SELECT *：SQL 列清单缺失会导致运行期 RowMapper 取列失败，属于
   数据读取结构变更，存量按文件冻结，新增即失败。
2. RBAC 接口鉴权：每个控制器的端点数量减去 @RequirePermission 注解数量记为
   「未显式鉴权端点数」，只允许下降。存量缺口见
   docs/refactor/compliance-audit.md §14。
"""

import argparse
import re
import subprocess
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]

BASELINES = {
    "select-star": {
        "file": ROOT / "config/compliance/select-star-baseline.txt",
        "pattern": re.compile(r"select\s+\*", re.IGNORECASE),
        "include": "*.java",
        "roots": ["backend"],
        "hint": "禁止 SELECT *，请显式列出列名（或先在基线文件登记并说明原因）",
    },
    "endpoint-auth": {
        "file": ROOT / "config/compliance/endpoint-auth-baseline.txt",
        "pattern": None,  # 使用 count_endpoints 计算
        "include": "*Controller.java",
        "roots": ["backend"],
        "hint": "业务端点必须声明 @RequirePermission（内部/开放端点须在审计文档登记分类）",
    },
}

ENDPOINT = re.compile(r"@(Get|Post|Put|Delete|Patch)Mapping\b")
PERMISSION = re.compile(r"@RequirePermission\b|@RequireAnyPermission\b|@RequireAllPermissions\b")
# 显式访问策略标记：内部端点（服务令牌）、公开端点（登录/回调）、已认证端点（任意登录用户）。
# 三者与 @RequirePermission 一样属于「已声明访问策略」，不再计入 RBAC 盲区。
ACCESS_MARK = re.compile(r"@InternalEndpoint\b|@PublicEndpoint\b|@AuthenticatedEndpoint\b")


def java_files(roots, include):
    out = []
    for root in roots:
        out.extend((ROOT / root).rglob(include))
    return sorted(p for p in out if p.is_file() and "target" not in p.parts)


def count_select_star(path):
    text = path.read_text(encoding="utf-8", errors="ignore")
    return len(BASELINES["select-star"]["pattern"].findall(text))


def count_endpoints(path):
    """统计已声明端点中「未声明任何访问策略」的数量。

    类级声明（@RequirePermission 或三类访问标记）覆盖整个控制器；否则逐端点检查其
    前面的注解块，缺策略即计入盲区。
    """
    text = path.read_text(encoding="utf-8", errors="ignore")
    cls = re.search(r"^public\s+(?:abstract\s+)?class\s", text, re.M)
    head = text[:cls.start()] if cls else text
    if PERMISSION.search(head) or ACCESS_MARK.search(head):
        return 0
    endpoints = list(ENDPOINT.finditer(text))
    missing = 0
    prev_end = 0
    for match in endpoints:
        # 策略注解读写在 Mapping 前后都可能出现：取「上一个端点结束 → 本端点后 300 字符」
        window = text[prev_end:match.end() + 300]
        if not (PERMISSION.search(window) or ACCESS_MARK.search(window)):
            missing += 1
        prev_end = match.end()
    return missing


def current_counts(name):
    spec = BASELINES[name]
    counter = count_select_star if name == "select-star" else count_endpoints
    counts = {}
    for path in java_files(spec["roots"], spec["include"]):
        value = counter(path)
        if value:
            counts[path.relative_to(ROOT).as_posix()] = value
    return counts


def load_baseline(name):
    spec = BASELINES[name]
    if not spec["file"].exists():
        return None
    counts = {}
    for line in spec["file"].read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        path, value = line.rsplit(None, 1)
        counts[path] = int(value)
    return counts


def write_baseline(name, counts):
    spec = BASELINES[name]
    lines = [
        "# 合规基线（只允许下降）：%s" % name,
        "# 生成命令：python3 scripts/ci/check-baselines.py --update",
        "# 说明见 docs/refactor/compliance-audit.md",
    ]
    lines.extend("%s %d" % (path, value) for path, value in sorted(counts.items()))
    spec["file"].parent.mkdir(parents=True, exist_ok=True)
    spec["file"].write_text("\n".join(lines) + "\n", encoding="utf-8")


def check(name):
    baseline = load_baseline(name)
    if baseline is None:
        print("[%s] 缺少基线文件，跳过（请先运行 --update 生成并提交）" % name)
        return 0
    current = current_counts(name)
    violations = []
    for path, value in current.items():
        allowed = baseline.get(path)
        if allowed is None:
            violations.append("%s：新增 %d 处（基线未登记）" % (path, value))
        elif value > allowed:
            violations.append("%s：%d 处 > 基线 %d 处" % (path, value, allowed))
    removed = [path for path in baseline if path not in current]
    total_now = sum(current.values())
    total_base = sum(baseline.values())
    print("[%s] 当前 %d 处 / 基线 %d 处" % (name, total_now, total_base))
    if removed:
        print("[%s] 基线中已清零的文件 %d 个，可在下次 --update 时移除" % (name, len(removed)))
    if violations:
        print("[%s] FAIL（%d 个文件超基线）" % (name, len(violations)))
        for item in violations:
            print("  - " + item)
        print("  处置：" + BASELINES[name]["hint"])
        return 1
    print("[%s] PASS" % name)
    return 0


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--update", action="store_true", help="重新生成基线文件")
    args = parser.parse_args()
    if args.update:
        for name in BASELINES:
            write_baseline(name, current_counts(name))
            print("updated", BASELINES[name]["file"].relative_to(ROOT))
        return 0
    failed = 0
    for name in BASELINES:
        failed |= check(name)
    return failed


if __name__ == "__main__":
    sys.exit(main())
