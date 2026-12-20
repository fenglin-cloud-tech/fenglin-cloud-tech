#!/usr/bin/env python3
"""按加压台阶切分 k6 原始样本，输出每一档的 RPS / P50 / P95 / P99 / 错误率。

用法：
    python3 docs/perf/analyze-stages.py --dir docs/perf/results/baseline \
        --profile "10:180,50:180,100:180,200:180"

profile 与执行时的 FL_STAGES 一致（每档 ramp 15s + 稳态 N 秒）。
输出：<dir>/<scenario>-stages.json 与 <dir>/stages.csv
"""
from __future__ import annotations

import argparse
import csv
import json
from collections import defaultdict
from pathlib import Path

RAMP = 15.0


def percentile(values: list[float], q: float) -> float:
    if not values:
        return 0.0
    if len(values) == 1:
        return values[0]
    index = (len(values) - 1) * q
    lower = int(index)
    upper = min(lower + 1, len(values) - 1)
    return values[lower] * (1 - (index - lower)) + values[upper] * (index - lower)


def stage_windows(profile: str) -> list[tuple[int, float, float]]:
    """返回 [(vus, start, end)]，窗口只取该档的稳态段（跳过 ramp）。"""
    windows = []
    cursor = 0.0
    for item in profile.split(','):
        vus, hold = item.split(':')
        cursor += RAMP
        windows.append((int(vus), cursor, cursor + float(hold)))
        cursor += float(hold)
    return windows


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--dir', required=True)
    parser.add_argument('--profile', required=True)
    parser.add_argument('--only', default='', help='只分析指定场景，逗号分隔')
    args = parser.parse_args()

    directory = Path(args.dir)
    windows = stage_windows(args.profile)
    only = [item for item in args.only.split(',') if item]
    rows = []

    for csv_path in sorted(directory.glob('*-requests.csv')):
        scenario = csv_path.name.replace('-requests.csv', '')
        if only and scenario not in only:
            continue
        samples: dict[str, dict[int, list[float]]] = defaultdict(lambda: defaultdict(list))
        errors: dict[int, int] = defaultdict(int)
        totals: dict[int, int] = defaultdict(int)
        start = None
        with csv_path.open(encoding='utf-8', newline='') as handle:
            for row in csv.DictReader(handle):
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
                offset = seconds - start
                bucket = next((index for index, (_, lo, hi) in enumerate(windows)
                               if lo <= offset < hi), None)
                if bucket is None:
                    continue
                name = row.get('name') or 'unknown'
                if metric == 'http_req_duration':
                    samples[name][bucket].append(float(row['metric_value']))
                    totals[bucket] += 1
                elif float(row['metric_value']) >= 1:
                    errors[bucket] += 1

        if not totals:
            continue
        stage_rows = []
        for index, (vus, lo, hi) in enumerate(windows):
            if totals.get(index, 0) == 0:
                continue
            all_values = sorted(value for name in samples for value in samples[name][index])
            hold = hi - lo
            stage_rows.append({
                'vus': vus,
                'requests': totals[index],
                'rps': round(totals[index] / hold, 1),
                'p50': round(percentile(all_values, 0.5), 1),
                'p95': round(percentile(all_values, 0.95), 1),
                'p99': round(percentile(all_values, 0.99), 1),
                'errorRate': round(100.0 * errors[index] / max(totals[index], 1), 2),
                'endpoints': {
                    name: {
                        'count': len(samples[name][index]),
                        'p95': round(percentile(sorted(samples[name][index]), 0.95), 1),
                    } for name in samples if samples[name][index]
                },
            })
            rows.append({'scenario': scenario, **{k: v for k, v in stage_rows[-1].items()
                                                  if k != 'endpoints'}})
        (directory / f'{scenario}-stages.json').write_text(
            json.dumps(stage_rows, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')

    if rows:
        with (directory / 'stages.csv').open('w', newline='', encoding='utf-8') as handle:
            writer = csv.DictWriter(handle, fieldnames=list(rows[0].keys()))
            writer.writeheader()
            writer.writerows(rows)
        print(f'{"场景":<12}{"VU":>5}{"请求":>8}{"RPS":>8}{"P50":>9}{"P95":>9}{"P99":>9}{"错误%":>7}')
        for row in rows:
            print(f'{row["scenario"]:<12}{row["vus"]:>5}{row["requests"]:>8}{row["rps"]:>8}'
                  f'{row["p50"]:>9}{row["p95"]:>9}{row["p99"]:>9}{row["errorRate"]:>7}')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
