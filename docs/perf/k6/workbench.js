// 场景 S1：工作台聚合首页 + 待办分页 + 消息分页（BFF 聚合链路）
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
  thresholds: thresholds(),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  return { admin: login('tenantadmin', demoPassword('tenantadmin')) };
}

export default function (data) {
  flows.workbenchSummary(data.admin);
  flows.workbenchTodos(data.admin);
  if (Math.random() < 0.5) {
    flows.workbenchMessages(data.admin);
  }
}
