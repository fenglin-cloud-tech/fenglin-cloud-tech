#!/usr/bin/env python3
"""把 k6 原始 CSV 聚合成「按接口分位」与「按时间窗 RPS/分位」，供 HTML 报告绘图与横向对比。

用法：
    python3 docs/perf/analyze.py --dir docs/perf/results/baseline
输出：
    <dir>/<scenario>-endpoints.json   # {接口: {count, rps, p50, p95, p99, max}}
    <dir>/<scenario>-timeseries.json  # [{t:秒, rps, p50, p95, p99, errors}]
    <dir>/endpoints.csv               # 全部场景 × 接口的横向表
"""
from __future__ import annotations

import argparse
import csv
import json
from collections import defaultdict
from pathlib import Path

BUCKET = 15.0  # 时间窗（秒）


def percentile(sorted_values: list[float], q: float) -> float:
    if not sorted_values:
        return 0.0
    if len(sorted_values) == 1:
        return sorted_values[0]
    index = (len(sorted_values) - 1) * q
    lower = int(index)
    upper = min(lower + 1, len(sorted_values) - 1)
    weight = index - lower
    return sorted_values[lower] * (1 - weight) + sorted_values[upper] * weight


def analyze(csv_path: Path) -> tuple[dict, list]:
    durations: dict[str, list[float]] = defaultdict(list)
    failures: dict[str, int] = defaultdict(int)
    totals: dict[str, int] = defaultdict(int)
    buckets: dict[int, dict[str, list[float]]] = defaultdict(
        lambda: {'all': [], 'failed': 0})
    start = None

    with csv_path.open(encoding='utf-8', newline='') as handle:
        reader = csv.DictReader(handle)
        for row in reader:
            metric = row['metric_name']
            if metric not in ('http_req_duration', 'http_req_failed'):
                continue
            try:
                timestamp = float(row['timestamp'])
            except ValueError:
                continue
            seconds = timestamp / 1_000_000 if timestamp > 1e14 else timestamp
            if start is None or seconds < start:
                start = seconds
            name = row.get('name') or 'unknown'
            value = float(row['metric_value'])
            if metric == 'http_req_duration':
                durations[name].append(value)
                totals[name] += 1
                bucket = int((seconds - start) // BUCKET)
                buckets[bucket]['all'].append(value)
            else:
                if value >= 1:
                    failures[name] += 1
                    bucket = int((seconds - start) // BUCKET)
                    buckets[bucket]['failed'] += 1

    if start is None:
        return {}, []

    span = max(seconds - start, 1e-9)
    endpoints = {}
    for name, values in durations.items():
        values.sort()
        count = len(values)
        endpoints[name] = {
            'count': count,
            'rps': round(count / max(buckets and (max(buckets) + 1) * BUCKET or span, 1e-9), 2),
            'p50': round(percentile(values, 0.50), 1),
            'p95': round(percentile(values, 0.95), 1),
            'p99': round(percentile(values, 0.99), 1),
            'max': round(values[-1], 1),
            'failures': failures.get(name, 0),
            'errorRate': round(100.0 * failures.get(name, 0) / count, 3) if count else 0.0,
        }

    timeseries = []
    for bucket in sorted(buckets):
        values = sorted(buckets[bucket]['all'])
        if not values:
            continue
        timeseries.append({
            't': round(bucket * BUCKET),
            'rps': round(len(values) / BUCKET, 2),
            'p50': round(percentile(values, 0.5), 1),
            'p95': round(percentile(values, 0.95), 1),
            'p99': round(percentile(values, 0.99), 1),
            'errors': buckets[bucket]['failed'],
        })
    return endpoints, timeseries


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--dir', required=True)
    args = parser.parse_args()
    directory = Path(args.dir)

    rows = []
    for csv_path in sorted(directory.glob('*-requests.csv')):
        scenario = csv_path.name.replace('-requests.csv', '')
        endpoints, timeseries = analyze(csv_path)
        if not endpoints:
            continue
        (directory / f'{scenario}-endpoints.json').write_text(
            json.dumps(endpoints, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        (directory / f'{scenario}-timeseries.json').write_text(
            json.dumps(timeseries, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
        for name, view in endpoints.items():
            rows.append({'scenario': scenario, 'endpoint': name, **view})

    if rows:
        with (directory / 'endpoints.csv').open('w', newline='', encoding='utf-8') as handle:
            writer = csv.DictWriter(handle, fieldnames=list(rows[0].keys()))
            writer.writeheader()
            writer.writerows(rows)
        print(f'{"场景":<12}{"接口":<26}{"请求":>7}{"RPS":>7}{"P50":>8}{"P95":>8}{"P99":>8}{"错误%":>7}')
        for row in rows:
            print(f'{row["scenario"]:<12}{row["endpoint"]:<26}{row["count"]:>7}{row["rps"]:>7}'
                  f'{row["p50"]:>8}{row["p95"]:>8}{row["p99"]:>8}{row["errorRate"]:>7}')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
