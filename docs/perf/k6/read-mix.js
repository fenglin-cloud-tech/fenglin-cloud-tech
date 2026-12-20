// 混读场景：按权重混合 10 类读请求，阶梯加压 10→50→100→200 VU。
import { login, stages, thresholds, pick } from './common.js';
import * as flows from './flows.js';

export const options = {
  setupTimeout: '120s',
  stages: stages('10:180,50:180,100:180,200:180'),
  thresholds: thresholds(),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  return {
    admin: login('tenantadmin', demoPassword('tenantadmin')),
    employee: login('zhangsan', demoPassword('zhangsan')),
  };
}

export default function (data) {
  const admin = data.admin;
  pick(Math.random(), [
    [18, () => flows.workbenchSummary(admin)],
    [16, () => flows.workbenchTodos(admin)],
    [8, () => flows.workbenchMessages(admin)],
    [14, () => flows.hcmRoster(admin)],
    [12, () => flows.finVouchers(admin)],
    [8, () => flows.finBalanceSheet(admin)],
    [10, () => flows.scmStocks(admin)],
    [6, () => flows.scmMovements(admin)],
    [5, () => flows.biQuery(admin)],
    [3, () => flows.aiRiskChurn(admin)],
  ])();
}
