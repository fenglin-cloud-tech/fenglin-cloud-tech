#!/usr/bin/env python3
"""包名与类型命名校验（提交前增量检查，可作为 Checkstyle 的快速前置）。

规则（《丰麟云创 Java 开发手册》）：
- 包名：com.fenglin.cloud.<业务模块>.<子模块...>，全小写，禁止拼音、下划线与大写；
- 类型名：大驼峰，禁止下划线；
- 文件名与公共类型名一致（在 scripts/ci/pre-commit.sh 中校验）。

用法：python3 scripts/ci/check-package-naming.py <file.java> [...]
"""

import re
import sys
from pathlib import Path

PACKAGE_PATTERN = re.compile(r"^com\.fenglin\.cloud(\.[a-z][a-z0-9]*)+$")
TYPE_PATTERN = re.compile(r"^[A-Z][A-Za-z0-9]*$")
PACKAGE_DECL = re.compile(r"^package\s+([\w.]+);")
TYPE_DECL = re.compile(r"^\s*(?:public\s+|final\s+|abstract\s+)*(?:class|interface|enum|record|@interface)\s+([\w$]+)")


def check(path):
    problems = []
    text = Path(path).read_text(encoding="utf-8", errors="ignore")
    pkg = None
    for index, line in enumerate(text.split("\n"), start=1):
        match = PACKAGE_DECL.match(line)
        if match:
            pkg = match.group(1)
            if not PACKAGE_PATTERN.match(pkg):
                problems.append(f"{path}:{index}: 包名 {pkg} 不符合 com.fenglin.cloud.<module> 规范")
        match = TYPE_DECL.match(line)
        if match:
            name = match.group(1)
            if not TYPE_PATTERN.match(name):
                problems.append(f"{path}:{index}: 类型名 {name} 必须为大驼峰")
    if pkg is None:
        problems.append(f"{path}: 缺少 package 声明")
        return problems
    expected = Path(path).parent.as_posix()
    if not expected.endswith(pkg.replace(".", "/")):
        problems.append(f"{path}: 包声明 {pkg} 与目录不一致")
    return problems


def main(argv):
    problems = []
    for path in argv:
        if path.endswith(".java"):
            problems.extend(check(path))
    for item in problems:
        print("  [FAIL] " + item)
    if problems:
        return 1
    print("  包名与类型命名合规（%d 个文件）" % len(argv))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
