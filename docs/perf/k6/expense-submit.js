// 场景 S8b：报销提交单接口写链路（单据 + 审计 Outbox + 领域事件 Outbox + 工作台待办投影）
// 用途：P4 第二轮性能补强的权威口径场景——把「写链路」从 write-mix 里拆出来单独压，
//       排除 55/35/10 混合权重与 AI 缺陷噪声，直接看单接口在 200 VU 下的 P95。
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
  // 默认 10 → 100 → 200 VU：10 档是上一轮已达标的低并发口径（不回退），200 档是本轮目标档
  stages: stages('10:60,100:90,200:180'),
  thresholds: thresholds({
    'http_req_failed{flow:write}': ['rate<0.02'],
  }),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  return { employee: login('zhangsan', demoPassword('zhangsan')) };
}

export default function (data) {
  flows.expenseSubmit(data.employee);
}
