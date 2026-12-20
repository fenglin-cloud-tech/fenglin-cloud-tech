#!/usr/bin/env python3
"""网关自身开销测量（配对差值法 + 长连接）。

为什么用差值法：k6 只能测到「客户端 → 网关 → 服务 → 网关 → 客户端」的端到端时间，
无法把网关自身（JWT 解析、路由匹配、连接池取连接、响应写回、压缩）的耗时单独拿出来。
这里对**同一个接口**交替发「直连服务」和「经网关」两组请求，逐对相减，
得到网关引入的附加开销分布，避免用「网关 P95 - 服务 P95」这种跨时间窗相减的误差。

为什么默认长连接：生产客户端（浏览器 / k6 / OpenAPI 调用方）都是 keep-alive，
每轮新建 TCP 会把 SYN、accept 排队、端口回收的抖动混进差值，让 P99 失去意义。
`--mode fresh` 保留「每请求新建连接」的对照，用来单独观察连接建立成本。

用法：
  python3 docs/perf/p52-gateway-overhead.py --rounds 1000 --path /api/hcm/employees?size=20
  python3 docs/perf/p52-gateway-overhead.py --rounds 1000 --concurrency 10 --out docs/perf/results/p52-gateway

参数：
  --gateway   网关地址（默认 http://localhost:8080）
  --service   直连地址（默认 http://localhost:8086，工作台）
  --path      被测路径，必须同时存在于网关路由和服务
  --rounds    采样轮数（每轮 = 1 次直连 + 1 次经网关，顺序随机化以抵消漂移）
  --concurrency 并发度（默认 1，测「无排队时的网关开销」；>1 用于压网关自身）
  --mode      keepalive（默认，模拟真实客户端）| fresh（每请求新建连接）
"""
from __future__ import annotations

import argparse
import base64
import http.client
import json
import random
import statistics
import sys
import threading
import time
import urllib.request
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path
from urllib.parse import urlsplit

# 压测机可能配了 http_proxy；只用于登录，回环地址必须绕过，否则测的是代理开销
_OPENER = urllib.request.build_opener(urllib.request.ProxyHandler({}))


def login_call(method: str, url: str, token: str | None = None,
               body: dict | None = None) -> tuple[int, bytes]:
    data = None if body is None else json.dumps(body).encode()
    request = urllib.request.Request(url, data=data, method=method)
    request.add_header('Content-Type', 'application/json')
    if token:
        request.add_header('Authorization', f'Bearer {token}')
    try:
        with _OPENER.open(request, timeout=30) as response:
            return response.status, response.read()
    except urllib.error.HTTPError as error:
        return error.code, error.read()


def identity_headers(token: str) -> dict[str, str]:
    """把 JWT 里的身份还原成网关会注入的 X-FL-* 头（直连服务时必须自带，否则会被判 401）。

    网关做的事就是「校验签名 + 把这些声明搬进请求头」，所以直连时补同样的头，
    两组请求才会走到完全相同的业务代码路径，差值才只包含网关自身开销。
    """
    payload = token.split('.')[1]
    payload += '=' * (-len(payload) % 4)
    claims = json.loads(base64.urlsafe_b64decode(payload))
    name = claims.get('name') or ''
    return {
        'X-FL-User': claims.get('sub', ''),
        'X-FL-User-Name': 'b64:' + base64.b64encode(name.encode()).decode(),
        'X-FL-Tenant': claims.get('tid', ''),
        'X-FL-Roles': ','.join(claims.get('roles') or []),
        'X-FL-Perms': ','.join(claims.get('perms') or []),
        'X-FL-Client': claims.get('cid', ''),
    }


class Session:
    """一条到固定 host:port 的 HTTP/1.1 连接；长连接模式下复用，断了自动重连一次。"""

    def __init__(self, base_url: str, keepalive: bool, timeout: float = 30.0):
        parts = urlsplit(base_url)
        self.host = parts.hostname or 'localhost'
        self.port = parts.port or 80
        self.keepalive = keepalive
        self.timeout = timeout
        self.conn: http.client.HTTPConnection | None = None

    def _connect(self) -> http.client.HTTPConnection:
        if self.conn is None:
            self.conn = http.client.HTTPConnection(self.host, self.port, timeout=self.timeout)
        return self.conn

    def close(self) -> None:
        if self.conn is not None:
            self.conn.close()
            self.conn = None

    def get(self, path: str, headers: dict[str, str]) -> tuple[int, int, float]:
        """返回 (状态码, 响应字节数, 耗时 ms)；耗时只包住「发请求 → 读完响应体」。"""
        for _ in range(2):
            connection = self._connect()
            started = time.perf_counter()
            try:
                connection.putrequest('GET', path)  # Host 由 http.client 自动补齐，切勿重复添加
                for name, value in headers.items():
                    connection.putheader(name, value)
                if not self.keepalive:
                    connection.putheader('Connection', 'close')
                connection.endheaders()
                response = connection.getresponse()
                body = response.read()
                elapsed = (time.perf_counter() - started) * 1000
                if not self.keepalive or response.will_close:
                    self.close()
                return response.status, len(body), elapsed
            except (http.client.HTTPException, OSError):
                # 长连接被服务端回收后复用了死连接：重建一次，不把重连成本算进差值
                self.close()
                if not self.keepalive:
                    break
        return 0, 0, 0.0


def percentile(values: list[float], q: float) -> float:
    ordered = sorted(values)
    index = (len(ordered) - 1) * q
    lower = int(index)
    upper = min(lower + 1, len(ordered) - 1)
    return ordered[lower] + (ordered[upper] - ordered[lower]) * (index - lower)


def summarize(values: list[float]) -> dict:
    return {'p50': round(percentile(values, 0.5), 2),
            'p95': round(percentile(values, 0.95), 2),
            'p99': round(percentile(values, 0.99), 2),
            'max': round(max(values), 2),
            'mean': round(statistics.fmean(values), 2)}


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument('--gateway', default='http://localhost:8080')
    parser.add_argument('--service', default='http://localhost:8086')
    parser.add_argument('--user', default='tenantadmin')
    parser.add_argument('--password', default=os.environ.get('FL_PASSWORD', ''))
    parser.add_argument('--tenant', default='tnt_demo')
    parser.add_argument('--path', default='/api/workbench/summary')
    parser.add_argument('--rounds', type=int, default=1000)
    parser.add_argument('--concurrency', type=int, default=1)
    parser.add_argument('--mode', choices=['keepalive', 'fresh'], default='keepalive')
    parser.add_argument('--samples-out', default=None,
                        help='把逐轮 [直连ms, 网关ms] 原始样本写到该文件，便于多进程并行测量后合并分位')
    parser.add_argument('--out', default='docs/perf/results/p52-gateway')
    args = parser.parse_args()

    status, payload = login_call('POST', f'{args.gateway}/api/auth/login',
                                 body={'username': args.user, 'password': args.password,
                                       'clientId': 'fl-work'})
    if status != 200:
        print(f'登录失败 {status}: {payload[:200]!r}', file=sys.stderr)
        return 2
    token = json.loads(payload)['data']['token']
    status, payload = login_call('POST', f'{args.gateway}/api/auth/switch-tenant',
                                 token, {'tenantId': args.tenant})
    if status == 200:
        token = json.loads(payload)['data']['token']

    gateway_headers = {'Authorization': f'Bearer {token}'}
    identity = identity_headers(token)
    # 直连**不带 Authorization**：网关校验完 JWT 后会把 Authorization 摘掉再转发
    # （见 JwtAuthFilter 的 headers.remove(AUTHORIZATION)），服务端本来就只认 X-FL-*。
    # 直连带 570+ 字节 Bearer 时，租户管理员 176 条权限（X-FL-Perms ≈3KB）会让整个请求头块
    # 超过 Tomcat 默认 maxHttpHeaderSize=8192，被连接器直接判 400（与业务、权限都无关）。
    header_bytes = sum(len(k) + len(v) + 4 for k, v in identity.items())
    if header_bytes > 7600:
        print(f'警告：直连身份头约 {header_bytes} 字节，接近 Tomcat 默认 8192 上限', file=sys.stderr)

    keepalive = args.mode == 'keepalive'
    local = threading.local()

    def sessions() -> tuple[Session, Session]:
        if not hasattr(local, 'direct'):
            local.direct = Session(args.service, keepalive)
            local.gateway = Session(args.gateway, keepalive)
        return local.direct, local.gateway

    # 直连必须真的走到业务代码：状态码不是 200 说明身份头没补对，此时测出来的「网关开销」是假的
    probe_direct, probe_gateway = sessions()
    probe_status, _, _ = probe_direct.get(args.path, identity)
    if probe_status != 200:
        print(f'直连探针失败 {probe_status}，请检查 JWT 声明/身份头/服务端口', file=sys.stderr)
        return 3
    probe_status, _, _ = probe_gateway.get(args.path, gateway_headers)
    if probe_status != 200:
        print(f'网关探针失败 {probe_status}，请检查网关路由与登录态', file=sys.stderr)
        return 3

    # 预热：避开 JIT / 连接建立 / 网关路由表懒加载
    for _ in range(10):
        probe_direct.get(args.path, identity)
        probe_gateway.get(args.path, gateway_headers)

    def one_round(_: int) -> tuple[float, float]:
        direct_session, gateway_session = sessions()
        if random.random() < 0.5:
            _, _, direct_ms = direct_session.get(args.path, identity)
            _, _, gateway_ms = gateway_session.get(args.path, gateway_headers)
        else:
            _, _, gateway_ms = gateway_session.get(args.path, gateway_headers)
            _, _, direct_ms = direct_session.get(args.path, identity)
        return direct_ms, gateway_ms

    with ThreadPoolExecutor(max_workers=args.concurrency) as pool:
        samples = list(pool.map(one_round, range(args.rounds)))

    direct = [item[0] for item in samples]
    gateway = [item[1] for item in samples]
    overhead = [item[1] - item[0] for item in samples]
    overhead_sorted = sorted(overhead)
    # P99 是否被极少数抖动拉高：去掉最差 1% 后仍是 P99，两项都报出来便于判断
    trimmed = overhead_sorted[:max(1, int(len(overhead_sorted) * 0.99))]

    result = {
        'path': args.path,
        'mode': args.mode,
        'concurrency': args.concurrency,
        'rounds': args.rounds,
        'direct': summarize(direct),
        'gateway': summarize(gateway),
        'overhead': {**summarize(overhead),
                     'p99_trimmed': round(percentile(trimmed, 0.99), 2),
                     'negative_ratio': round(sum(1 for x in overhead if x < 0) / len(overhead), 3)},
        'slo_p99_ms': 10.0,
        'passed': percentile(overhead, 0.99) <= 10.0,
    }
    out_dir = Path(args.out)
    out_dir.mkdir(parents=True, exist_ok=True)
    if args.samples_out:
        Path(args.samples_out).write_text(
            json.dumps([[round(a, 3), round(b, 3)] for a, b in samples]), encoding='utf-8')
    target = out_dir / f'gateway-overhead-c{args.concurrency}-{args.mode}.json'
    target.write_text(json.dumps(result, ensure_ascii=False, indent=2), encoding='utf-8')
    print(json.dumps(result, ensure_ascii=False, indent=2))
    print(f'结果：{target}')
    return 0 if result['passed'] else 1


if __name__ == '__main__':
    raise SystemExit(main())
