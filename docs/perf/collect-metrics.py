#!/usr/bin/env python3
"""压测期间的系统指标采样器：CPU / 内存 / PostgreSQL 连接与慢查询 / 每个 JVM 的 CPU 与 RSS。

用法：
    python3 docs/perf/collect-metrics.py --out docs/perf/results/baseline/read-mix-metrics.csv --interval 5
    python3 docs/perf/collect-metrics.py ... --duration 900   # 可选，到时自动退出
按 Ctrl+C 或 kill 结束；结束时追加一行汇总到同目录 *-summary.txt。
"""
from __future__ import annotations

import argparse
import csv
import os
import signal
import subprocess
import time
from pathlib import Path

CLK_TCK = os.sysconf('SC_CLK_TCK')
PAGE_SIZE = os.sysconf('SC_PAGE_SIZE')


def cpu_times() -> tuple[float, float]:
    with open('/proc/stat', encoding='utf-8') as handle:
        fields = handle.readline().split()[1:]
    values = [float(value) for value in fields]
    idle = values[3] + (values[4] if len(values) > 4 else 0)
    return sum(values), idle


def meminfo() -> tuple[float, float]:
    info = {}
    with open('/proc/meminfo', encoding='utf-8') as handle:
        for line in handle:
            key, value = line.split(':', 1)
            info[key] = float(value.strip().split()[0])
    total = info.get('MemTotal', 0) / 1024
    available = info.get('MemAvailable', 0) / 1024
    return total, total - available


def process_stats(pid: int) -> tuple[float, float]:
    """返回 (累计 CPU 秒, RSS MB)。"""
    try:
        with open(f'/proc/{pid}/stat', encoding='utf-8') as handle:
            fields = handle.read().split()
        cpu = (float(fields[13]) + float(fields[14])) / CLK_TCK
        rss = float(fields[23]) * PAGE_SIZE / 1024 / 1024
        return cpu, rss
    except (FileNotFoundError, IndexError):
        return -1.0, -1.0


def service_pids(run_dir: Path) -> dict[str, int]:
    services = {}
    if not run_dir.is_dir():
        return services
    for pidfile in sorted(run_dir.glob('*.pid')):
        try:
            services[pidfile.stem] = int(pidfile.read_text().strip())
        except (ValueError, OSError):
            continue
    return services


def pg_stats() -> tuple[int, int]:
    try:
        out = subprocess.run(
            ['psql', '-h', '127.0.0.1', '-U', os.environ.get('FL_DB_USER', 'fenglin'),
             '-d', 'postgres', '-tA', '-c',
             "select count(*) from pg_stat_activity where datname like 'fl\\_%'"],
            capture_output=True, text=True, env=dict(os.environ, PGPASSWORD='FlPerf#2026pg'),
            timeout=5)
        conns = int(out.stdout.strip() or 0)
    except Exception:  # noqa: BLE001
        conns = -1
    try:
        out = subprocess.run(
            ['psql', '-h', '127.0.0.1', '-U', os.environ.get('FL_DB_USER', 'fenglin'),
             '-d', 'postgres', '-tA', '-c',
             "select coalesce(sum(calls),0) from pg_stat_statements"],
            capture_output=True, text=True, env=dict(os.environ, PGPASSWORD='FlPerf#2026pg'),
            timeout=5)
        calls = int(out.stdout.strip() or 0)
    except Exception:  # noqa: BLE001
        calls = -1
    return conns, calls


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--out', required=True)
    parser.add_argument('--interval', type=float, default=5.0)
    parser.add_argument('--duration', type=float, default=0)
    parser.add_argument('--run-dir', default='.run/perf')
    args = parser.parse_args()

    out_path = Path(args.out)
    out_path.parent.mkdir(parents=True, exist_ok=True)
    started = time.time()
    services = service_pids(Path(args.run_dir))
    prev_total, prev_idle = cpu_times()
    prev_cpu = {name: process_stats(pid)[0] for name, pid in services.items()}
    rows = []

    # 被 run-scenarios.sh 用 kill 结束时也要落汇总，便于报告直接引用
    def _terminate(_signum, _frame):
        raise KeyboardInterrupt

    signal.signal(signal.SIGTERM, _terminate)

    with out_path.open('w', newline='', encoding='utf-8') as handle:
        writer = csv.writer(handle)
        writer.writerow(['elapsed_s', 'cpu_pct', 'mem_used_mb', 'mem_total_mb', 'pg_conns',
                         'pg_calls', 'java_cpu_pct', 'java_rss_mb'])
        try:
            while True:
                time.sleep(args.interval)
                total, idle = cpu_times()
                span = max(total - prev_total, 1e-9)
                cpu_pct = max(0.0, min(100.0, 100.0 * (1 - (idle - prev_idle) / span)))
                prev_total, prev_idle = total, idle
                mem_total, mem_used = meminfo()
                conns, calls = pg_stats()
                java_cpu = 0.0
                java_rss = 0.0
                for name, pid in services.items():
                    cpu, rss = process_stats(pid)
                    if cpu < 0:
                        continue
                    delta = max(0.0, cpu - prev_cpu.get(name, cpu))
                    java_cpu += 100.0 * delta / (args.interval * os.cpu_count())
                    java_rss += rss
                    prev_cpu[name] = cpu
                elapsed = time.time() - started
                writer.writerow([round(elapsed, 1), round(cpu_pct, 2), round(mem_used), round(mem_total),
                                 conns, calls, round(java_cpu, 2), round(java_rss)])
                handle.flush()
                rows.append((elapsed, cpu_pct, mem_used, conns, java_cpu, java_rss))
                if args.duration and elapsed >= args.duration:
                    break
        except KeyboardInterrupt:
            pass

    if rows:
        summary = out_path.with_name(out_path.stem.replace('-metrics', '') + '-metrics-summary.txt')
        with summary.open('w', encoding='utf-8') as handle:
            handle.write(f'samples={len(rows)} interval={args.interval}s\n')
            handle.write(f'cpu_pct avg={sum(r[1] for r in rows) / len(rows):.1f} '
                         f'max={max(r[1] for r in rows):.1f}\n')
            handle.write(f'mem_used_mb avg={sum(r[2] for r in rows) / len(rows):.0f} '
                         f'max={max(r[2] for r in rows):.0f}\n')
            handle.write(f'pg_conns max={max(r[3] for r in rows)}\n')
            handle.write(f'java_cpu_pct avg={sum(r[4] for r in rows) / len(rows):.2f} '
                         f'max={max(r[4] for r in rows):.2f}\n')
            handle.write(f'java_rss_mb max={max(r[5] for r in rows):.0f}\n')
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
