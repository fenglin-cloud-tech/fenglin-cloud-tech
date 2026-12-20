#!/usr/bin/env python3
"""把 k6 summary-export JSON 汇总为表格：场景 × 指标（QPS、P50/P95/P99、错误率）。

用法：python3 docs/perf/summarize.py --dir docs/perf/results/baseline
输出：<dir>/summary.csv 与终端表格。
"""
from __future__ import annotations

import argparse
import csv
import json
from pathlib import Path

# 关心的分位指标：(k6 metric 名, 展示名)
METRICS = [
    ('http_req_duration{flow:read}', 'read'),
    ('http_req_duration{flow:write}', 'write'),
    ('http_req_duration{flow:auth}', 'auth'),
    ('http_req_duration', 'all'),
]


def metric_view(summary: dict, name: str) -> dict | None:
    metrics = summary.get('metrics', {})
    if name in metrics:
        return metrics[name]
    return None


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--dir', required=True)
    args = parser.parse_args()

    directory = Path(args.dir)
    rows = []
    for summary_file in sorted(directory.glob('*-summary.json')):
        scenario = summary_file.name.replace('-summary.json', '')
        summary = json.loads(summary_file.read_text(encoding='utf-8'))
        metrics = summary.get('metrics', {})
        root = summary.get('root_group', {})
        http_reqs = metrics.get('http_reqs', {})
        failed = metrics.get('http_req_failed', {})
        row = {
            'scenario': scenario,
            'requests': int(http_reqs.get('count', 0)),
            'rps': round(float(http_reqs.get('rate', 0)), 2),
            'error_rate': round(float(failed.get('rate', 0)) * 100, 3),
            'vus_max': int(metrics.get('vus_max', {}).get('max', 0)),
        }
        for key, label in METRICS:
            view = metrics.get(key)
            if not view:
                continue
            for quantile in ('p(50)', 'p(95)', 'p(99)'):
                value = view.get(quantile)
                if value is not None:
                    row[f'{label}_{quantile.replace("p(", "p").replace(")", "")}'] = round(value, 1)
        # 按接口名拆分（k6 会为带 tags.name 的请求生成独立 trend）
        per_endpoint = {}
        for name, view in metrics.items():
            if name.startswith('http_req_duration{name:') and isinstance(view, dict):
                endpoint = name[len('http_req_duration{name:'):-1]
                per_endpoint[endpoint] = {
                    'p95': round(view.get('p(95)', 0), 1),
                    'p99': round(view.get('p(99)', 0), 1),
                    'count': int(view.get('count', 0)),
                }
        row['endpoints'] = per_endpoint
        rows.append(row)
        (directory / f'{scenario}-endpoints.json').write_text(
            json.dumps(per_endpoint, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    if not rows:
        print(f'{directory} 下没有 summary 文件')
        return 1

    columns = ['scenario', 'requests', 'rps', 'error_rate', 'vus_max',
               'read_p50', 'read_p95', 'read_p99', 'write_p50', 'write_p95', 'write_p99',
               'auth_p50', 'auth_p95', 'auth_p99', 'all_p50', 'all_p95', 'all_p99']
    with (directory / 'summary.csv').open('w', newline='', encoding='utf-8') as handle:
        writer = csv.DictWriter(handle, fieldnames=columns, extrasaction='ignore')
        writer.writeheader()
        writer.writerows(rows)

    print(f'{"场景":<12}{"请求数":>8}{"RPS":>8}{"错误率%":>9}{"读P95":>9}{"写P95":>9}{"读P99":>9}')
    for row in rows:
        print(f'{row["scenario"]:<12}{row["requests"]:>8}{row["rps"]:>8}'
              f'{row["error_rate"]:>9}{row.get("read_p95", 0):>9}{row.get("write_p95", 0):>9}'
              f'{row.get("read_p99", 0):>9}')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
