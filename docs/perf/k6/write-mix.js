// 混写场景：报销提交（主写链路）+ 待办审批（一次性资源，重复审批计 conflicts 不计错误）+ AI 预测批次。
import http from 'k6/http';
import { login, stages, thresholds, collectTodoIds, metrics, authHeaders, BASE } from './common.js';
import * as flows from './flows.js';

export const options = {
  setupTimeout: '180s',
  stages: stages('10:180,50:180,100:180,200:180'),
  thresholds: thresholds({
    'http_req_failed{flow:write}': ['rate<0.02'],
  }),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  const admin = login('tenantadmin', demoPassword('tenantadmin'));
  const employee = login('zhangsan', demoPassword('zhangsan'));
  const todoIds = collectTodoIds(admin, 40);
  return { admin, employee, todoIds };
}

// 待办审批：409 表示该待办已被处理（一次性审批资源耗尽），单独计数，不计入错误率
function approve(token, todoId) {
  const res = http.post(`${BASE}/api/workbench/todos/${todoId}/approve`,
    JSON.stringify({ comment: '压测审批通过' }),
    {
      headers: authHeaders(token),
      tags: { name: 'workbench:approve', flow: 'write' },
      // 待办是一次性审批资源：重复审批 409 属预期业务语义，不计入错误率
      responseCallback: http.expectedStatuses(200, 409),
    });
  if (res.status === 409) {
    metrics.approveConflicts.add(1);
  } else if (res.status !== 200) {
    metrics.businessErrors.add(1);
  }
  return res;
}

export default function (data) {
  const roll = Math.random();
  if (roll < 0.55) {
    flows.expenseSubmit(data.employee);
    return;
  }
  if (roll < 0.9) {
    const pool = data.todoIds;
    if (!pool.length) {
      flows.workbenchTodos(data.admin);
      return;
    }
    approve(data.admin, pool[(__VU * 37 + __ITER) % pool.length]);
    return;
  }
  flows.aiForecastRun(data.admin);
}
