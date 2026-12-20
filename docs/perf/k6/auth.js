// 登录与切租户：每次迭代完整登录 → 切换租户（鉴权链路 + JWT 签发 + 租户令牌换发）。
import { login, stages, thresholds } from './common.js';

export const options = {
  setupTimeout: '60s',
  stages: stages('10:90,50:120,100:120'),
  thresholds: thresholds(),
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  const user = __ENV.FL_USER || 'tenantadmin';
  const pwd = __ENV.FL_PASSWORD || __ENV.DEMO_PASSWORD || '';
  if (!pwd) {
    throw new Error(`缺少 ${user} 的口令：请导出 FL_PASSWORD 或 DEMO_PASSWORD（见 .run/local-credentials.env）`);
  }
  login(user, pwd, 'fl-work', 'tnt_demo');
}
