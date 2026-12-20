// 场景 S6：MOM MRP 运行（MPS 独立需求 → BOM 逐层展开 → 净需求 → 计划订单）
// 该场景为资源消耗型写操作，每档 VU 较低（默认 2/5/10/20）。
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

const MPS_ID = __ENV.FL_MPS_ID || 'perf_mps_000';

export const options = {
  setupTimeout: '120s',
  stages: stages('2:60,5:90,10:90,20:90'),
  thresholds: thresholds({
    'http_req_failed{flow:write}': ['rate<0.02'],
  }),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  return { admin: login('tenantadmin', demoPassword('tenantadmin')) };
}

export default function (data) {
  flows.momMrpRun(data.admin, MPS_ID);
}
