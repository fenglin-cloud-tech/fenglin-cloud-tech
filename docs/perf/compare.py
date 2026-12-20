#!/usr/bin/env python3
"""对比两次压测（改前 / 改后）在同一 VU 档位的 P95 与吞吐，输出 Markdown 与 JSON。

只对比两边的公共档位（例如都跑过的 10 VU / 50 VU），避免把「跑过的档位不同」误当成优化收益。

用法：
    python3 docs/perf/compare.py --before docs/perf/results/baseline \
        --after docs/perf/results/after --out docs/perf/results/compare.md
"""
from __future__ import annotations

import argparse
import json
from pathlib import Path


def load_stages(directory: Path) -> dict[str, dict[int, dict]]:
    result = {}
    for path in sorted(directory.glob('*-stages.json')):
        scenario = path.name.replace('-stages.json', '')
        stages = json.loads(path.read_text(encoding='utf-8'))
        result[scenario] = {stage['vus']: stage for stage in stages}
    return result


def endpoint_p95(stage: dict, endpoint: str) -> float | None:
    return (stage.get('endpoints', {}).get(endpoint) or {}).get('p95')


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--before', required=True)
    parser.add_argument('--after', required=True)
    parser.add_argument('--out', default='')
    args = parser.parse_args()

    before = load_stages(Path(args.before))
    after = load_stages(Path(args.after))

    rows = []
    for scenario, stages in sorted(after.items()):
        for vus, now in sorted(stages.items()):
            old = before.get(scenario, {}).get(vus)
            if not old:
                continue
            delta = (now['p95'] - old['p95']) / old['p95'] * 100 if old['p95'] else 0
            rows.append({
                'scenario': scenario,
                'vus': vus,
                'before_p95': old['p95'],
                'after_p95': now['p95'],
                'delta_pct': round(delta, 1),
                'before_rps': old['rps'],
                'after_rps': now['rps'],
                'before_p50': old['p50'],
                'after_p50': now['p50'],
                'endpoints': {
                    name: {
                        'before': endpoint_p95(old, name),
                        'after': endpoint_p95(now, name),
                    }
                    for name in now.get('endpoints', {})
                    if endpoint_p95(old, name) is not None
                },
            })

    if not rows:
        print('两个目录没有可对比的公共档位')
        return 1

    lines = ['| 场景 | VU | 改前 P95 | 改后 P95 | 变化 | 改前 RPS | 改后 RPS |',
             '| --- | --- | --- | --- | --- | --- | --- |']
    for row in rows:
        lines.append(f'| {row["scenario"]} | {row["vus"]} | {row["before_p95"]} ms | '
                     f'{row["after_p95"]} ms | {row["delta_pct"]:+.1f}% | '
                     f'{row["before_rps"]} | {row["after_rps"]} |')
    markdown = '\n'.join(lines)

    detail = ['', '### 接口级（同档位 P95）', '',
              '| 场景 | VU | 接口 | 改前 | 改后 | 变化 |',
              '| --- | --- | --- | --- | --- | --- |']
    for row in rows:
        for name, values in sorted(row['endpoints'].items(),
                                   key=lambda item: -(item[1]['before'] or 0)):
            if not values['before']:
                continue
            change = (values['after'] - values['before']) / values['before'] * 100
            detail.append(f'| {row["scenario"]} | {row["vus"]} | `{name}` | '
                          f'{values["before"]} ms | {values["after"]} ms | {change:+.1f}% |')
    markdown += '\n' + '\n'.join(detail)

    if args.out:
        Path(args.out).write_text(markdown + '\n', encoding='utf-8')
    Path(args.before).joinpath('compare.json').write_text(
        json.dumps(rows, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')
    print(markdown)
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
