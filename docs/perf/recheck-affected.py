#!/usr/bin/env python3
"""P49 缺陷修复 · 受影响场景复压（无 k6 环境的等价闭环加压器）。

只覆盖 P3 压测中暴露缺陷的 4 个场景，全部通过用户端网关 8080 访问：
  ai    AI 预测执行（D1 批次号并发撞号）
  scm   SCM 库存查询（D3 分页缺失）
  bi    BI 驾驶舱刷新（D4 并发 OOM）
  mrp   MOM MRP 运行（D5 批次冲突）

口径：每个 worker 一条 keep-alive 连接闭环压到截止时间，统计错误率与 P50/P95/P99，
与 `docs/perf/03-结果与SLO对照.md` 的改前数据对比。

用法：
    python3 docs/perf/recheck-affected.py --scenario all
    python3 docs/perf/recheck-affected.py --scenario ai --concurrency 200 --duration 30
"""
from __future__ import annotations

import argparse
import http.client
import json
import statistics
import threading
import time
from datetime import datetime, timezone
from pathlib import Path

GATEWAY = ('127.0.0.1', 8080)
USERNAME = 'tenantadmin'
PASSWORD = os.environ.get('FL_PASSWORD', '')
TENANT = 'tnt_demo'
MPS_ID = 'perf_mps_000'
DASHBOARD_ID = 'dsh_cockpit_tnt_demo'
OUT_DIR = Path(__file__).resolve().parent / 'results' / 'p49-recheck'

DEFAULTS = {
    'ai': {'concurrency': 200, 'duration': 30},
    'scm': {'concurrency': 50, 'duration': 20},
    'bi': {'concurrency': 50, 'duration': 30},
    'mrp': {'concurrency': 6, 'duration': 20},
}


def http_call(conn: http.client.HTTPConnection, method: str, path: str, token: str,
              body: dict | None = None) -> tuple[int, bytes, float]:
    headers = {'Content-Type': 'application/json'}
    if token:
        headers['Authorization'] = f'Bearer {token}'
    payload = None if body is None else json.dumps(body).encode()
    started = time.perf_counter()
    conn.request(method, path, body=payload, headers=headers)
    response = conn.getresponse()
    data = response.read()
    elapsed = (time.perf_counter() - started) * 1000
    return response.status, data, elapsed


def login() -> str:
    conn = http.client.HTTPConnection(*GATEWAY, timeout=30)
    status, data, _ = http_call(conn, 'POST', '/api/auth/login', '', {
        'username': USERNAME, 'password': PASSWORD, 'clientId': 'fl-work'})
    if status != 200:
        raise RuntimeError(f'登录失败：{status} {data[:200]}')
    token = json.loads(data)['data']['token']
    status, data, _ = http_call(conn, 'POST', '/api/auth/switch-tenant', token,
                                {'tenantId': TENANT})
    if status != 200:
        raise RuntimeError(f'切换租户失败：{status} {data[:200]}')
    return json.loads(data)['data']['token']


def scenario_call(scenario: str, index: int) -> tuple[str, str, dict | None]:
    if scenario == 'ai':
        subject = f'rg_perf_{index % 5:02d}'
        return 'POST', '/api/ai/forecast/runs', {
            'targetType': 'SALES', 'subjectType': 'REGION', 'subjectId': subject,
            'modelCode': 'fcst_sales_lr', 'horizon': 6}
    if scenario == 'scm':
        return 'GET', f'/api/scm/stocks?page={index % 5 + 1}&size=20', None
    if scenario == 'bi':
        return 'POST', f'/api/bi/dashboards/{DASHBOARD_ID}/refresh', {}
    if scenario == 'mrp':
        return 'POST', '/api/mom/mrp/runs', {'mpsId': MPS_ID}
    raise ValueError(scenario)


def percentile(values: list[float], ratio: float) -> float:
    if not values:
        return 0.0
    ordered = sorted(values)
    position = min(len(ordered) - 1, max(0, int(round(ratio * len(ordered) + 0.5)) - 1))
    return ordered[position]


def run_scenario(scenario: str, concurrency: int, duration: int, token: str) -> dict:
    latencies: list[float] = []
    status_counts: dict[str, int] = {}
    totals = {'bytes': 0}
    lock = threading.Lock()
    stop_at = time.time() + duration

    def worker(worker_index: int) -> None:
        conn = http.client.HTTPConnection(*GATEWAY, timeout=120)
        local_latencies: list[float] = []
        local_status: dict[str, int] = {}
        local_bytes = 0
        index = worker_index
        try:
            while time.time() < stop_at:
                method, path, body = scenario_call(scenario, index)
                index += 1
                try:
                    status, data, elapsed = http_call(conn, method, path, token, body)
                except Exception as ex:  # 连接被重置/超时按失败计入
                    status, data, elapsed = -1, str(ex).encode(), 0.0
                local_latencies.append(elapsed)
                local_status[str(status)] = local_status.get(str(status), 0) + 1
                local_bytes += len(data)
        finally:
            conn.close()
            with lock:
                latencies.extend(local_latencies)
                totals['bytes'] += local_bytes
                for key, value in local_status.items():
                    status_counts[key] = status_counts.get(key, 0) + value

    threads = [threading.Thread(target=worker, args=(i,)) for i in range(concurrency)]
    started_at = datetime.now(timezone.utc)
    started = time.perf_counter()
    for thread in threads:
        thread.start()
    for thread in threads:
        thread.join()
    wall = max(time.perf_counter() - started, 0.001)

    total = len(latencies)
    errors = sum(value for key, value in status_counts.items() if key != '200')
    return {
        'scenario': scenario,
        'concurrency': concurrency,
        'duration_seconds': duration,
        'started_at': started_at.isoformat(),
        'requests': total,
        'rps': round(total / wall, 1),
        'error_rate': round(errors / total, 4) if total else 1.0,
        'status_counts': dict(sorted(status_counts.items())),
        'p50_ms': round(percentile(latencies, 0.50), 1),
        'p95_ms': round(percentile(latencies, 0.95), 1),
        'p99_ms': round(percentile(latencies, 0.99), 1),
        'max_ms': round(max(latencies), 1) if latencies else 0.0,
        'avg_ms': round(statistics.fmean(latencies), 1) if latencies else 0.0,
        'avg_response_bytes': round(totals['bytes'] / total, 1) if total else 0.0,
    }


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument('--scenario', default='all',
                        choices=['all', 'ai', 'scm', 'bi', 'mrp'])
    parser.add_argument('--concurrency', type=int)
    parser.add_argument('--duration', type=int)
    # 默认仍写 p49-recheck；新轮次用 --out-dir 另存，避免覆盖上一轮证据。
    parser.add_argument('--out-dir', default=str(OUT_DIR))
    args = parser.parse_args()

    out_dir = Path(args.out_dir)
    scenarios = list(DEFAULTS) if args.scenario == 'all' else [args.scenario]
    token = login()
    out_dir.mkdir(parents=True, exist_ok=True)
    results = []
    for scenario in scenarios:
        concurrency = args.concurrency or DEFAULTS[scenario]['concurrency']
        duration = args.duration or DEFAULTS[scenario]['duration']
        print(f'>>> {scenario}: concurrency={concurrency} duration={duration}s')
        result = run_scenario(scenario, concurrency, duration, token)
        results.append(result)
        print(json.dumps(result, ensure_ascii=False))
        (out_dir / f'{scenario}-c{concurrency}.json').write_text(
            json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')

    summary = out_dir / 'summary.json'
    summary.write_text(json.dumps(results, ensure_ascii=False, indent=2), encoding='utf-8')
    print(f'\n结果已写入 {summary}')


if __name__ == '__main__':
    main()
