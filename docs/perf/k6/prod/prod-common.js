// 丰麟云枢 · 生产集群压测公共库（开放模型 / 目标 QPS 驱动）
//
// 与 P3 阶段 docs/perf/k6/*.js 的差异：
//   1) 闭合模型（固定 VU）只能测「单实例拐点」；生产要验证的是「目标 QPS 能否在 SLO 内送达」，
//      所以这里用 constant-arrival-rate（开放模型）：k6 按目标速率发请求，
//      服务端变慢时不会自动降载，延迟与错误率会如实暴露（这才是放量判据）。
//   2) 读写按 8:2 混合（可配），并单独打标 flow=read/write 便于分别看分位。
//   3) 所有阈值集中在 thresholds()，供 prod-run.sh 判定「继续放量 / 回滚」。
import http from 'k6/http';
import { check } from 'k6';
import { Counter, Trend } from 'k6/metrics';

export const BASE = __ENV.FL_GATEWAY || __ENV.BASE_URL || 'http://gateway.fenglin.internal:8080';

// 令牌池：生产压测用固定账号池（只读服务账号 + 一个可写测试租户），
// 由 setup() 批量换取，避免每个 VU 每轮都登录把 IAM 打成瓶颈。
const USER = __ENV.FL_PERF_USER || 'perf_runner';
const PASSWORD = __ENV.FL_PERF_PASSWORD || '';
const TENANT = __ENV.FL_PERF_TENANT || 'tnt_perf';
const CLIENT = __ENV.FL_PERF_CLIENT || 'fl-work';
const POOL_SIZE = Number(__ENV.FL_TOKEN_POOL || 200);

// 目标档位（QPS）与每档时长，由 prod-run.sh 注入
export const TARGET_QPS = Number(__ENV.FL_TARGET_QPS || 5000);
export const HOLD = __ENV.FL_HOLD || '10m';
export const RAMP = __ENV.FL_RAMP || '2m';
export const READ_RATIO = Number(__ENV.FL_READ_RATIO || 0.8);

export const businessErrors = new Counter('perf_business_errors');
export const readTrend = new Trend('perf_read_ms', true);
export const writeTrend = new Trend('perf_write_ms', true);

/**
 * 分层加压：每档 = ramp + hold，档位按 25% → 50% → 75% → 100% → 120% 递进。
 * 5,000 / 20,000 / 50,000 三档由 prod-run.sh 分别调用（单档单次执行，便于失败即停）。
 */
export function arrivalOptions(extraThresholds = {}) {
  return {
    scenarios: {
      target: {
        executor: 'constant-arrival-rate',
        rate: TARGET_QPS,
        timeUnit: '1s',
        duration: `${RAMP}+${HOLD}`,
        // 预分配 VU：按 100ms 目标响应时间估算在途并发（QPS × 0.1s），再留 50% 余量；
        // 若实测延迟升高，k6 会报告 dropped_iterations，这本身就是「容量不足」的证据。
        preAllocatedVUs: Math.max(50, Math.ceil(TARGET_QPS * 0.1 * 1.5)),
        maxVUs: Math.max(200, Math.ceil(TARGET_QPS * 0.5)),
        gracefulStop: '30s',
        tags: { tier: `${TARGET_QPS}qps` },
      },
    },
    thresholds: thresholds(extraThresholds),
    summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
    setupTimeout: '300s',
    discardResponseBodies: false,
  };
}

export function thresholds(extra = {}) {
  return Object.assign({
    // 平台 SLO：读 P95 ≤ 200ms、写 P95 ≤ 500ms、错误率 < 0.1%
    'http_req_failed': ['rate<0.001'],
    'http_req_duration{flow:read}': ['p(95)<200', 'p(99)<600'],
    'http_req_duration{flow:write}': ['p(95)<500', 'p(99)<1500'],
    // 开放模型核心指标：没有按目标速率发出请求，说明压测机或网络不足，结果不可信
    'dropped_iterations': ['count<100'],
  }, extra);
}

export function setup() {
  const tokens = [];
  const logins = [];
  const limit = Math.min(POOL_SIZE, 500);
  for (let index = 0; index < limit; index += 1) {
    logins.push({
      method: 'POST',
      url: `${BASE}/api/auth/login`,
      body: JSON.stringify({ username: USER, password: PASSWORD, clientId: CLIENT }),
      params: { headers: { 'Content-Type': 'application/json' }, tags: { flow: 'auth' } },
    });
  }
  const responses = http.batch(logins);
  responses.forEach((response) => {
    if (response.status !== 200) {
      return;
    }
    let token = response.json('data.token');
    const switched = http.post(`${BASE}/api/auth/switch-tenant`,
      JSON.stringify({ tenantId: TENANT }),
      { headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` },
        tags: { flow: 'auth' } });
    if (switched.status === 200) {
      token = switched.json('data.token');
    }
    tokens.push(token);
  });
  if (tokens.length === 0) {
    throw new Error('令牌池为空：请检查 FL_PERF_USER/FL_PERF_PASSWORD/FL_PERF_TENANT');
  }
  return { tokens };
}

export function token(data) {
  return data.tokens[__VU % data.tokens.length];
}

export function headers(tok) {
  return { 'Content-Type': 'application/json', Authorization: `Bearer ${tok}` };
}

export function readRequest(tok, path, name) {
  return http.get(`${BASE}${path}`, { headers: headers(tok), tags: { name, flow: 'read' } });
}

export function writeRequest(tok, path, body, name) {
  return http.post(`${BASE}${path}`, JSON.stringify(body || {}),
    { headers: headers(tok), tags: { name, flow: 'write' } });
}

/** 生产混合流量：按 8:2 读写比抽一个实际接口（权重贴近真实工作台访问分布）。 */
export function mixRead(tok, random) {
  const point = random();
  if (point < 0.22) {
    return readRequest(tok, '/api/workbench/summary', 'workbench:summary');
  }
  if (point < 0.38) {
    return readRequest(tok, '/api/workbench/todos?status=PENDING&size=20&page=1', 'workbench:todos');
  }
  if (point < 0.50) {
    return readRequest(tok, '/api/hcm/employees?size=20&page=1', 'hcm:employees');
  }
  if (point < 0.60) {
    return readRequest(tok, '/api/fin/vouchers?size=20&page=1', 'fin:vouchers');
  }
  if (point < 0.70) {
    return readRequest(tok, '/api/scm/stocks?page=1&size=20', 'scm:stocks');
  }
  if (point < 0.78) {
    return readRequest(tok, '/api/mom/mps?page=1&size=20', 'mom:mps');
  }
  if (point < 0.86) {
    return readRequest(tok, '/api/fin/reports/balance-sheet?period=2026-12', 'fin:balance-sheet');
  }
  if (point < 0.93) {
    return readRequest(tok, '/api/expense/reports?page=1&size=20', 'expense:reports');
  }
  return readRequest(tok, '/api/ai/risk/churn', 'ai:churn');
}

export function mixWrite(tok) {
  const point = Math.random();
  if (point < 0.55) {
    const res = writeRequest(tok, '/api/expense/reports', {
      amount: Math.round((Math.random() * 5000 + 50) * 100) / 100,
      currency: 'CNY',
      category: 'MEAL',
    }, 'expense:submit');
    if (res.status >= 400) {
      businessErrors.add(1, { name: 'expense:submit' });
    }
    return res;
  }
  if (point < 0.9) {
    const res = writeRequest(tok, '/api/bi/dashboards/dsh_cockpit_tnt_demo/refresh', {},
      'bi:dashboard-refresh');
    if (res.status >= 400) {
      businessErrors.add(1, { name: 'bi:dashboard-refresh' });
    }
    return res;
  }
  const res = writeRequest(tok, '/api/workbench/todos/wb_perf_probe/approve', { comment: 'perf' },
    'workbench:approve');
  check(res, { 'approve 200/409': (r) => r.status === 200 || r.status === 409 || r.status === 404 });
  return res;
}
