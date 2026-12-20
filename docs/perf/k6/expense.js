// 场景 S8：费用域——报销列表 + 报销提交（写：单据 + 审计 + 事件 + 工作台待办投影）
import { login, stages, thresholds } from './common.js';

// 演示账号口令不在仓库内：由 .run/local-credentials.env 或 -e DEMO_PASSWORD 注入（CE-10）。
function demoPassword(user) {
  const value = __ENV.DEMO_PASSWORD || '';
  if (!value) {
    throw new Error(`缺少 ${user} 的口令：请导出 DEMO_PASSWORD（见 .run/local-credentials.env）`);
  }
  return value;
}
import * as flows from './flows.js';

export const options = {
  setupTimeout: '120s',
  stages: stages('10:90,50:120,100:120'),
  thresholds: thresholds({
    'http_req_failed{flow:write}': ['rate<0.02'],
  }),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  return {
    admin: login('tenantadmin', demoPassword('tenantadmin')),
    employee: login('zhangsan', demoPassword('zhangsan')),
  };
}

export default function (data) {
  flows.expenseReports(data.admin);
  if (Math.random() < 0.5) {
    flows.expenseSubmit(data.employee);
  }
}
