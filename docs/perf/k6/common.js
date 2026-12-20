// 丰麟云枢 · P3 压测公共库
// 约定：所有场景只通过网关 8080 访问（用户端统一入口），令牌由 setup() 统一登录后下发。
import http from 'k6/http';
import { check } from 'k6';
import { Trend, Counter } from 'k6/metrics';

export const BASE = __ENV.BASE_URL || 'http://localhost:8080';

// 阶梯加压：每一档先 ramp（默认 15s）再保持稳态，保证「每档有独立稳态窗口」。
// FL_STAGES="10:180,50:180,100:180,200:180"（VU:稳态秒数）
export function stages(fallback, rampSeconds = 15) {
  const raw = __ENV.FL_STAGES || fallback;
  const result = [];
  raw.split(',').forEach((item) => {
    const [vu, seconds] = item.split(':');
    result.push({ duration: `${rampSeconds}s`, target: Number(vu) });
    result.push({ duration: `${Number(seconds)}s`, target: Number(vu) });
  });
  return result;
}

export function thresholds(extra = {}) {
  return Object.assign({
    // 网关/服务端链路：读 P95 ≤ 200ms、写 P95 ≤ 500ms（docs/architecture/04-性能指标与SLO.md）
    'http_req_failed': ['rate<0.01'],
    'http_req_duration{flow:read}': ['p(95)<200'],
    'http_req_duration{flow:write}': ['p(95)<500'],
  }, extra);
}

export function login(username, password, clientId = 'fl-work', tenantId = 'tnt_demo') {
  const loginRes = http.post(`${BASE}/api/auth/login`,
    JSON.stringify({ username, password, clientId }),
    { headers: { 'Content-Type': 'application/json' }, tags: { flow: 'auth' } });
  check(loginRes, { '登录成功': (r) => r.status === 200 });
  if (loginRes.status !== 200) {
    return null;
  }
  let token = loginRes.json('data.token');
  if (tenantId) {
    const switchRes = http.post(`${BASE}/api/auth/switch-tenant`,
      JSON.stringify({ tenantId }),
      { headers: authHeaders(token), tags: { flow: 'auth' } });
    check(switchRes, { '切换租户成功': (r) => r.status === 200 });
    if (switchRes.status === 200) {
      token = switchRes.json('data.token');
    }
  }
  return token;
}

export function authHeaders(token) {
  return { 'Content-Type': 'application/json', Authorization: `Bearer ${token}` };
}

export function get(token, path, name, flow = 'read') {
  const res = http.get(`${BASE}${path}`, { headers: authHeaders(token), tags: { name, flow } });
  check(res, { [`${name} 2xx`]: (r) => r.status >= 200 && r.status < 300 });
  return res;
}

export function post(token, path, body, name, flow = 'write') {
  const res = http.post(`${BASE}${path}`, JSON.stringify(body || {}),
    { headers: authHeaders(token), tags: { name, flow } });
  check(res, { [`${name} 2xx`]: (r) => r.status >= 200 && r.status < 300 });
  return res;
}

export function pick(random, weighted) {
  // weighted: [[weight, fn], ...]
  let total = 0;
  weighted.forEach(([w]) => { total += w; });
  let point = random * total;
  for (const [weight, fn] of weighted) {
    point -= weight;
    if (point <= 0) {
      return fn;
    }
  }
  return weighted[weighted.length - 1][1];
}

export const randomInt = (max) => Math.floor(Math.random() * max);

// 分页取一批待办 ID（setup 阶段调用，避免 VU 之间竞争同一批待办）
export function collectTodoIds(token, pages, size = 100) {
  const ids = [];
  for (let page = 1; page <= pages; page += 1) {
    const res = http.get(
      `${BASE}/api/workbench/todos?status=PENDING&size=${size}&page=${page}&keyword=PF-`,
      { headers: authHeaders(token), tags: { name: 'setup:todo-ids' } });
    if (res.status !== 200) {
      break;
    }
    const items = res.json('data.items') || [];
    // 仅收集「未指定具体审批人」的待办（detail 中不出现"审批人"字段，由租户管理员兜底审批），
    // 否则审批接口会返回 403（无权处理），会把写场景测成鉴权拒绝。
    items.filter((item) => {
      const fields = (item.detail && item.detail.fields) || [];
      return !fields.some((field) => field.label === '审批人');
    }).forEach((item) => ids.push(item.id));
    if (items.length < size) {
      break;
    }
  }
  return ids;
}

export const metrics = {
  businessErrors: new Counter('business_errors'),
  approveConflicts: new Counter('approve_conflicts'),
  payloadBytes: new Trend('response_bytes'),
};

export function recordBytes(res) {
  if (res && res.body) {
    metrics.payloadBytes.add(res.body.length);
  }
  return res;
}
