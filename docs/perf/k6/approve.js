// 场景 W2：待办审批（固定 50 VU 稳态），用于同类写操作的改前/改后对比。
// 待办是一次性审批资源：被处理后再次审批返回 409，按预期业务语义处理（不计入错误）。
import http from 'k6/http';
import { login, stages, thresholds, collectTodoIds, metrics, authHeaders, BASE } from './common.js';

export const options = {
  setupTimeout: '180s',
  stages: stages('50:150'),
  thresholds: thresholds({
    'http_req_failed{flow:write}': ['rate<0.02'],
  }),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  const admin = login('tenantadmin', demoPassword('tenantadmin'));
  return { admin, todoIds: collectTodoIds(admin, 60) };
}

export default function (data) {
  const pool = data.todoIds;
  if (!pool.length) {
    return;
  }
  const todoId = pool[(__VU * 131 + __ITER) % pool.length];
  const res = http.post(`${BASE}/api/workbench/todos/${todoId}/approve`,
    JSON.stringify({ comment: '压测审批通过' }),
    {
      headers: authHeaders(data.admin),
      tags: { name: 'workbench:approve', flow: 'write' },
      responseCallback: http.expectedStatuses(200, 409),
    });
  if (res.status === 409) {
    metrics.approveConflicts.add(1);
  } else if (res.status !== 200) {
    metrics.businessErrors.add(1);
  }
}
