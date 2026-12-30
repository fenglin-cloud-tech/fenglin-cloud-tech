#!/usr/bin/env python3
"""Java 代码卫生检查（提交前快速校验，与 Checkstyle 规则保持一致）。

校验项：
1. 文件名大驼峰（package-info / module-info 例外）；
2. 禁止 Tab 缩进，行尾不得有空白；
3. 单行不超过 120 个字符（仅整行是链接的特例豁免，与 checkstyle.xml 一致）；
4. 禁止通配符导入；
5. 禁止 catch (Exception/Throwable)、System.out/System.err；
6. TODO 必须标注负责人：// TODO(负责人/单号): 描述。

以字符（而非字节）计长度，避免中文注释被误判。

用法：
- python3 scripts/ci/check-java-style.py <file.java> [...]  # 仅检查指定文件（pre-commit 增量）
- python3 scripts/ci/check-java-style.py                   # 不带参数时全仓扫描 git ls-files '*.java'
"""

import re
import subprocess
import sys
from pathlib import Path

MAX_LENGTH = 120

URL_LINE = re.compile(r"^\s*(\*|//)?\s*https?://\S+$")
STAR_IMPORT = re.compile(r"^\s*import\s+(static\s+)?[\w.]*\.\*;")
ILLEGAL_CATCH = re.compile(r"catch\s*\(\s*(Exception|Throwable)\s")
SYSTEM_OUT = re.compile(r"System\.(out|err)\.print")
TODO_BARE = re.compile(r"(?<!/)//\s*TODO:(?!\s*\()")
TYPE_NAME = re.compile(r"^[A-Z][A-Za-z0-9]*$")


def check(path):
    file = Path(path)
    problems = []
    stem = file.stem
    if stem not in ("package-info", "module-info") and not TYPE_NAME.match(stem):
        problems.append("%s: 文件名必须为大驼峰（与公共类名一致）" % path)
    for number, line in enumerate(file.read_text(encoding="utf-8", errors="ignore").split("\n"), start=1):
        if "\t" in line:
            problems.append("%s:%d: 存在 Tab 缩进，请使用 4 个空格" % (path, number))
        if line != line.rstrip():
            problems.append("%s:%d: 存在行尾空白" % (path, number))
        if len(line) > MAX_LENGTH and not URL_LINE.match(line):
            problems.append("%s:%d: 行长 %d 超过 %d 列" % (path, number, len(line), MAX_LENGTH))
        if STAR_IMPORT.match(line):
            problems.append("%s:%d: 禁止通配符导入" % (path, number))
        if ILLEGAL_CATCH.search(line):
            problems.append("%s:%d: 禁止 catch (Exception/Throwable)，请收敛为具体异常" % (path, number))
        if SYSTEM_OUT.search(line):
            problems.append("%s:%d: 禁止 System.out/System.err，请使用 SLF4J" % (path, number))
        if TODO_BARE.search(line):
            problems.append("%s:%d: TODO 必须标注负责人，格式 // TODO(负责人/单号): 描述" % (path, number))
    return problems


def tracked_java_files():
    """不带参数时扫描全仓 Java 文件，避免“空参数=0 个文件=误判通过”。"""
    out = subprocess.run(["git", "ls-files", "*.java"], capture_output=True, text=True, check=True)
    return [line for line in out.stdout.split("\n") if line]


def main(argv):
    targets = [path for path in argv if path.endswith(".java")] if argv else tracked_java_files()
    problems = []
    for path in targets:
        problems.extend(check(path))
    for item in problems:
        print("  [FAIL] " + item)
    if problems:
        return 1
    print("  代码卫生检查通过（%d 个文件）" % len(targets))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
