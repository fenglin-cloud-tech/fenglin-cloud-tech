#!/usr/bin/env python3
"""生成自包含 HTML 压测报告（无外部依赖，图表为内联 SVG）。

用法：
    python3 docs/perf/report.py \
        --baseline docs/perf/results/baseline \
        --after docs/perf/results/after \
        --out docs/perf/report.html
"""
from __future__ import annotations

import argparse
import csv
import html
import json
from datetime import datetime
from pathlib import Path

SLO = {
    'read': 200,
    'write': 500,
    'auth': 300,
}

SCENARIO_TITLES = {
    'auth': '登录与切租户',
    'workbench': '工作台聚合首页 / 待办 / 消息',
    'hcm': 'HCM 花名册检索 / 通讯录',
    'fin': 'FIN 凭证列表 / 试算平衡 / 明细账',
    'scm': 'SCM 库存 / 物料 / 流水',
    'bi': 'BI 驾驶舱刷新 / 数据集查询',
    'expense': '费用报销列表 / 提交',
    'ai': 'AI 预测重算 / 风险分层',
    'mom-mrp': 'MOM MRP 运行',
    'read-mix': '混读（10 类读请求按权重混合）',
    'write-mix': '混写（报销提交 / 审批 / 预测）',
}


def load_json(path: Path):
    if path.exists():
        return json.loads(path.read_text(encoding='utf-8'))
    return None


def fmt(value, digits=1):
    if value is None:
        return '—'
    return f'{value:,.{digits}f}'


def badge(p95, slo):
    if p95 is None:
        return '<span class="chip">无数据</span>'
    if p95 <= slo:
        return f'<span class="chip ok">达标 · {fmt(p95)}ms</span>'
    if p95 <= slo * 1.5:
        return f'<span class="chip warn">超阈值 · {fmt(p95)}ms</span>'
    return f'<span class="chip bad">显著超阈值 · {fmt(p95)}ms</span>'


def sparkline(points: list[dict], width=520, height=120, key='p95', limit=None) -> str:
    if not points:
        return '<p class="muted">无时间序列数据</p>'
    values = [point.get(key, 0) for point in points]
    peak = max(values + ([limit] if limit else [])) or 1
    step = width / max(len(values) - 1, 1)
    coords = ' '.join(
        f'{i * step:.1f},{height - (value / peak) * (height - 12) - 4:.1f}'
        for i, value in enumerate(values))
    limit_line = ''
    if limit:
        y = height - (limit / peak) * (height - 12) - 4
        limit_line = (f'<line x1="0" y1="{y:.1f}" x2="{width}" y2="{y:.1f}" '
                      f'stroke="#e0533d" stroke-dasharray="4 3" stroke-width="1.2"/>')
    return (f'<svg viewBox="0 0 {width} {height}" class="spark" preserveAspectRatio="none">'
            f'{limit_line}'
            f'<polyline fill="none" stroke="#2f6df6" stroke-width="1.8" points="{coords}"/>'
            f'</svg>')


def scenario_section(directory: Path, scenario: str, label: str) -> str:
    endpoints = load_json(directory / f'{scenario}-endpoints.json') or {}
    series = load_json(directory / f'{scenario}-timeseries.json') or []
    summary = load_json(directory / f'{scenario}-summary.json') or {}
    metrics_file = directory / f'{scenario}-metrics-summary.txt'
    metrics = metrics_file.read_text(encoding='utf-8').strip() if metrics_file.exists() else ''

    if not endpoints:
        return ''

    order = ['read', 'write', 'auth']
    rows = ''.join(
        f'<tr><td><code>{html.escape(name)}</code></td>'
        f'<td class="num">{fmt(view.get("count"), 0)}</td>'
        f'<td class="num">{fmt(view.get("rps"), 1)}</td>'
        f'<td class="num">{fmt(view.get("p50"))}</td>'
        f'<td class="num">{fmt(view.get("p95"))}</td>'
        f'<td class="num">{fmt(view.get("p99"))}</td>'
        f'<td class="num">{fmt(view.get("max"))}</td>'
        f'<td class="num">{fmt(view.get("errorRate"), 2)}%</td></tr>'
        for name, view in sorted(endpoints.items(),
                                 key=lambda item: -item[1].get('p95', 0)))
    total_count = sum(v.get('count', 0) for v in endpoints.values())
    aggregate_p95 = None
    if series:
        aggregate_p95 = sum(point['p95'] for point in series) / len(series)
    slo = SLO['write'] if scenario in ('write-mix', 'mom-mrp', 'ai') else SLO['read']
    if scenario == 'auth':
        slo = SLO['auth']

    return f"""
    <section class="card">
      <h3>{html.escape(SCENARIO_TITLES.get(scenario, scenario))}
        <span class="muted">[{html.escape(label)}]</span></h3>
      <div class="kpis">
        <div><span>请求总数</span><strong>{total_count:,}</strong></div>
        <div><span>P95（窗口均值）</span><strong>{fmt(aggregate_p95)} ms</strong></div>
        <div><span>SLO P95</span><strong>{slo} ms</strong></div>
        <div><span>判定</span>{badge(aggregate_p95, slo)}</div>
      </div>
      {sparkline(series, limit=slo)}
      <p class="muted">时间窗 15s；红色虚线为 SLO 阈值。系统资源：{html.escape(metrics).replace(chr(10), ' · ')}</p>
      <table>
        <thead><tr><th>接口</th><th class="num">请求数</th><th class="num">RPS</th>
        <th class="num">P50</th><th class="num">P95</th><th class="num">P99</th>
        <th class="num">Max</th><th class="num">错误率</th></tr></thead>
        <tbody>{rows}</tbody>
      </table>
    </section>
    """


def comparison_section(baseline: Path, after: Path) -> str:
    """改前/改后同场景对比：优先按「同档位 VU」对比（避免档位不同造成误判），退回整体 P95。"""
    compare_file = baseline / 'compare.json'
    rows = []
    if compare_file.exists():
        for item in json.loads(compare_file.read_text(encoding='utf-8')):
            css = 'ok' if item['delta_pct'] < -5 else ('bad' if item['delta_pct'] > 5 else 'muted')
            rows.append(
                f'<tr><td>{html.escape(item["scenario"])}</td>'
                f'<td class="num">{item["vus"]}</td>'
                f'<td class="num">{fmt(item["before_p95"])}</td>'
                f'<td class="num">{fmt(item["after_p95"])}</td>'
                f'<td class="num {css}">{item["delta_pct"]:+.1f}%</td>'
                f'<td class="num">{fmt(item["before_rps"])} → {fmt(item["after_rps"])}</td></tr>')
        extra = ''
        for item in json.loads(compare_file.read_text(encoding='utf-8')):
            for name, values in sorted(item.get('endpoints', {}).items(),
                                       key=lambda pair: -(pair[1]['before'] or 0))[:40]:
                if not values.get('before'):
                    continue
                change = (values['after'] - values['before']) / values['before'] * 100
                css = 'ok' if change < -5 else ('bad' if change > 5 else 'muted')
                extra += (f'<tr><td>{html.escape(item["scenario"])}</td>'
                          f'<td class="num">{item["vus"]}</td>'
                          f'<td><code>{html.escape(name)}</code></td>'
                          f'<td class="num">{fmt(values["before"])}</td>'
                          f'<td class="num">{fmt(values["after"])}</td>'
                          f'<td class="num {css}">{change:+.1f}%</td></tr>')
        return f"""
    <section class="card">
      <h2>优化前后对比（同档位 VU，P95 / RPS）</h2>
      <p class="muted">两次执行使用同一数据集与同一加压台阶；只比较两边都跑过的档位。负值为改善。</p>
      <div class="note" style="margin-bottom:12px">
        <strong>已知异常</strong>：BI 驾驶舱刷新在 50 VU 档改后出现 OOM（<code>-Xmx320m</code> 不足，P95 60s），
        属容量缺陷 D4；该档改前同样是不可用状态（P95 7.8s）。请以 10 VU 档与 04 章的说明为准。
      </div>
      <table>
        <thead><tr><th>场景</th><th class="num">VU</th><th class="num">改前 P95</th>
        <th class="num">改后 P95</th><th class="num">变化</th><th class="num">RPS</th></tr></thead>
        <tbody>{''.join(rows)}</tbody>
      </table>
      <h3 style="margin-top:18px">接口级</h3>
      <table>
        <thead><tr><th>场景</th><th class="num">VU</th><th>接口</th>
        <th class="num">改前 P95</th><th class="num">改后 P95</th><th class="num">变化</th></tr></thead>
        <tbody>{extra}</tbody>
      </table>
    </section>
    """

    for path in sorted(after.glob('*-endpoints.json')):
        scenario = path.name.replace('-endpoints.json', '')
        before = load_json(baseline / f'{scenario}-endpoints.json') or {}
        now = load_json(path) or {}
        for name, view in now.items():
            old = before.get(name)
            if not old:
                continue
            delta = (view.get('p95', 0) - old.get('p95', 0)) / old.get('p95', 1) * 100
            css = 'ok' if delta < -5 else ('bad' if delta > 5 else 'muted')
            rows.append(
                f'<tr><td><code>{html.escape(name)}</code></td>'
                f'<td class="num">{fmt(old.get("p95"))}</td>'
                f'<td class="num">{fmt(view.get("p95"))}</td>'
                f'<td class="num {css}">{delta:+.1f}%</td>'
                f'<td class="num">{fmt(old.get("rps"), 1)} → {fmt(view.get("rps"), 1)}</td></tr>')
    if not rows:
        return ''
    return f"""
    <section class="card">
      <h2>优化前后同场景对比（P95，ms）</h2>
      <table>
        <thead><tr><th>接口</th><th class="num">改前 P95</th><th class="num">改后 P95</th>
        <th class="num">变化</th><th class="num">RPS</th></tr></thead>
        <tbody>{''.join(rows)}</tbody>
      </table>
    </section>
    """


def endpoints_csv_table(directory: Path, scenario: str) -> list[dict]:
    path = directory / f'{scenario}-endpoints.json'
    data = load_json(path) or {}
    return [{'endpoint': name, **view} for name, view in data.items()]


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--baseline', required=True)
    parser.add_argument('--after', default='')
    parser.add_argument('--out', required=True)
    parser.add_argument('--optimizations', default='docs/perf/results/optimizations.json')
    args = parser.parse_args()

    baseline = Path(args.baseline)
    after = Path(args.after) if args.after else None
    optimizations = load_json(Path(args.optimizations)) or []

    order = ['read-mix', 'write-mix', 'auth', 'workbench', 'hcm', 'fin', 'scm', 'bi',
             'expense', 'ai', 'mom-mrp']
    sections = ''.join(
        scenario_section(baseline, scenario, '基线')
        for scenario in order if (baseline / f'{scenario}-endpoints.json').exists())
    after_sections = ''
    if after:
        after_sections = ''.join(
            scenario_section(after, scenario, '优化后')
            for scenario in order if (after / f'{scenario}-endpoints.json').exists())

    opt_rows = ''.join(
        f'<tr><td>{item.get("id", "")}</td><td>{html.escape(item.get("hotspot", ""))}</td>'
        f'<td>{html.escape(item.get("evidence", ""))}</td>'
        f'<td>{html.escape(item.get("change", ""))}</td>'
        f'<td class="num">{item.get("before", "—")}</td>'
        f'<td class="num">{item.get("after", "—")}</td>'
        f'<td class="num">{item.get("gain", "—")}</td></tr>'
        for item in optimizations)

    headline = []
    for scenario in order:
        endpoints = endpoints_csv_table(baseline, scenario)
        if not endpoints:
            continue
        worst = max(endpoints, key=lambda item: item.get('p95', 0))
        headline.append({'scenario': scenario, 'endpoint': worst['endpoint'],
                         'p95': worst.get('p95'), 'p99': worst.get('p99'),
                         'count': worst.get('count')})
    headline_rows = ''.join(
        f'<tr><td>{html.escape(SCENARIO_TITLES.get(item["scenario"], item["scenario"]))}</td>'
        f'<td><code>{html.escape(item["endpoint"])}</code></td>'
        f'<td class="num">{fmt(item["p95"])}</td><td class="num">{fmt(item["p99"])}</td>'
        f'<td class="num">{fmt(item["count"], 0)}</td></tr>'
        for item in headline)

    document = f"""<!DOCTYPE html>
<html lang="zh-CN">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>丰麟云枢 P3 性能压测报告（p2-complete / fd29ab3）</title>
<style>
  :root {{ color-scheme: light; }}
  * {{ box-sizing: border-box; }}
  body {{ margin: 0; padding: 32px 20px 80px; background: #f5f6f8; color: #1d2129;
         font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", "PingFang SC",
                      "Hiragino Sans GB", "Microsoft YaHei", sans-serif; line-height: 1.6; }}
  main {{ max-width: 1120px; margin: 0 auto; }}
  h1 {{ font-size: 26px; margin: 0 0 6px; }}
  h2 {{ font-size: 19px; margin: 32px 0 12px; }}
  h3 {{ font-size: 16px; margin: 0 0 12px; display: flex; gap: 8px; align-items: center; }}
  .meta {{ color: #646a73; font-size: 13px; margin-bottom: 24px; }}
  .card {{ background: #fff; border: 1px solid #e5e6eb; border-radius: 10px;
           padding: 18px 20px; margin-bottom: 18px; box-shadow: 0 1px 2px rgba(0,0,0,.03); }}
  .kpis {{ display: grid; grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
           gap: 12px; margin-bottom: 12px; }}
  .kpis div {{ background: #f7f8fa; border-radius: 8px; padding: 10px 12px; }}
  .kpis span {{ display: block; color: #646a73; font-size: 12px; }}
  .kpis strong {{ font-size: 17px; }}
  table {{ width: 100%; border-collapse: collapse; font-size: 13px; margin-top: 10px; }}
  th, td {{ border-bottom: 1px solid #eef0f3; padding: 7px 8px; text-align: left; }}
  th {{ color: #646a73; font-weight: 600; background: #fafbfc; }}
  td.num, th.num {{ text-align: right; font-variant-numeric: tabular-nums; }}
  code {{ background: #f2f3f5; padding: 1px 5px; border-radius: 4px; font-size: 12px; }}
  .muted {{ color: #86909c; font-size: 12px; }}
  .chip {{ display: inline-block; padding: 2px 9px; border-radius: 999px; font-size: 12px;
           background: #f2f3f5; color: #4e5969; }}
  .chip.ok {{ background: #e8f7ee; color: #1a7f45; }}
  .chip.warn {{ background: #fff5e6; color: #b25e09; }}
  .chip.bad {{ background: #fdeceb; color: #c02a1b; }}
  .ok {{ color: #1a7f45; }}
  .bad {{ color: #c02a1b; }}
  .spark {{ width: 100%; height: 120px; margin: 10px 0 4px; background: #fbfcfd;
            border: 1px solid #eef0f3; border-radius: 8px; }}
  .note {{ background: #fffbe6; border: 1px solid #ffe58f; border-radius: 8px;
           padding: 12px 16px; font-size: 13px; }}
  ul {{ margin: 8px 0 0 18px; padding: 0; font-size: 13.5px; }}
</style>
</head>
<body>
<main>
  <h1>丰麟云枢 · P3 性能压测报告</h1>
  <div class="meta">
    基线 <code>p2-complete</code>（<code>fd29ab3</code>）· 生成时间 {datetime.now().strftime('%Y-%m-%d %H:%M')} ·
    沙箱单机（5 vCPU / 10 GB）· PostgreSQL 16.16 · 12 个后端服务 + 网关 8080 · k6 v0.54.0
  </div>

  <div class="note">
    <strong>结论口径</strong>：本报告区分「实测」（本环境 k6 采集）、「推算」（按单实例吞吐线性外推）
    与「未覆盖」（生产组件与网络）。单机沙箱结果不能直接作为 50,000 QPS / 100,000 并发的平台结论，
    仅用于单实例能力评估、优化收益验证与生产压测方案输入。
  </div>

  <h2>各场景最慢接口（基线）</h2>
  <section class="card">
    <table>
      <thead><tr><th>场景</th><th>最慢接口</th><th class="num">P95</th><th class="num">P99</th>
      <th class="num">请求数</th></tr></thead>
      <tbody>{headline_rows}</tbody>
    </table>
  </section>

  <h2>瓶颈与优化（改前 / 改后）</h2>
  <section class="card">
    <table>
      <thead><tr><th>编号</th><th>热点</th><th>证据</th><th>最小改动</th>
      <th class="num">改前</th><th class="num">改后</th><th class="num">幅度</th></tr></thead>
      <tbody>{opt_rows or '<tr><td colspan="7" class="muted">未提供</td></tr>'}</tbody>
    </table>
  </section>

  {comparison_section(baseline, after) if after else ''}

  <h2>基线场景明细</h2>
  {sections}

  {('<h2>优化后场景明细</h2>' + after_sections) if after_sections else ''}
</main>
</body>
</html>
"""
    Path(args.out).write_text(document, encoding='utf-8')
    print(f'已生成 {args.out}')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
