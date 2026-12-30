#!/usr/bin/env python3
"""测试失败门禁：登记表为空时，任何失败一律拦截。

背景：系统时间推进到 2026-12-30 后，曾有 4 个用例依赖「当前日期附近」的业务窗口而失败。
该批用例已在收尾阶段改造为与系统日期无关（按 now 推算期间 / 重排种子日期），随后
config/compliance/known-test-failures.txt 被清空，全量 mvn verify 达到 0 失败。

机制仍然保留，用于「不伪装通过」的追踪能力：

- 已知失败（如有）登记在 config/compliance/known-test-failures.txt（每行 Class#method）；
- CI 使用 -Dmaven.test.failure.ignore=true 让构建继续，由本脚本判定：
  出现未登记失败 → 退出 1；全部为登记失败 → 退出 0 并显式打印 KNOWN；
- 登记表为空是期望状态：此时任何失败都会被判为 UNEXPECTED 并拦截。

用法：python3 scripts/ci/check-test-failures.py [--report-root backend]
"""

import argparse
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
KNOWN_FILE = ROOT / "config/compliance/known-test-failures.txt"


def load_known():
    if not KNOWN_FILE.exists():
        return set()
    known = set()
    for line in KNOWN_FILE.read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if line and not line.startswith("#"):
            known.add(line)
    return known


def collect_failures(report_root):
    failures = []
    for report in sorted(report_root.rglob("target/surefire-reports/TEST-*.xml")):
        try:
            root = ET.parse(report).getroot()
        except ET.ParseError as ex:
            failures.append(("?", "无法解析 %s：%s" % (report, ex)))
            continue
        for case in root.iter("testcase"):
            for child in case:
                if child.tag in ("failure", "error"):
                    failures.append(("%s#%s" % (case.get("classname"), case.get("name")),
                                     (child.get("message") or "").strip().split("\n")[0][:160]))
    return failures


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--report-root", default="backend")
    args = parser.parse_args()
    known = load_known()
    failures = collect_failures(ROOT / args.report_root)
    if not failures:
        print("PASS：没有失败的测试用例（登记表%s）。" % ("为空" if not known else "已登记 %d 条" % len(known)))
        return 0
    unexpected = [(name, msg) for name, msg in failures if name not in known]
    print("失败用例 %d 个（已登记 %d 个）" % (len(failures), len(failures) - len(unexpected)))
    for name, msg in failures:
        flag = "KNOWN" if name in known else "UNEXPECTED"
        print("  [%s] %s — %s" % (flag, name, msg))
    if unexpected:
        print("\nFAIL：存在未登记的失败用例，请修复或在 "
              "config/compliance/known-test-failures.txt 中登记原因。")
        return 1
    print("\nPASS：仅存在已登记的失败用例（不计为通过，按登记表追踪）。")
    return 0


if __name__ == "__main__":
    sys.exit(main())
