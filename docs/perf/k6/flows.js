// 读场景流程库：每个导出函数对应一个业务场景的一组请求。
import { get, post, recordBytes, authHeaders } from './common.js';
import http from 'k6/http';
import { check } from 'k6';
import { BASE } from './common.js';

const KEYWORDS = ['张', '李', 'PF-', '研发', 'EXP-PERF', '记-PERF', ''];
const PERIODS = ['2026-10', '2026-11', '2026-12'];

const choose = (list) => list[Math.floor(Math.random() * list.length)];
const page = () => 1 + Math.floor(Math.random() * 20);

// 1. 工作台聚合首页（BFF 聚合：待办/消息/应用统计 + 租户名缓存）
export function workbenchSummary(token) {
  return recordBytes(get(token, '/api/workbench/summary', 'workbench:summary'));
}

// 2. 统一待办分页（关键字/状态筛选 + 汇总计数）
export function workbenchTodos(token) {
  const status = choose(['ALL', 'PENDING', 'APPROVED']);
  const keyword = choose(['', 'PF-', '报销']);
  return recordBytes(get(
    token,
    `/api/workbench/todos?status=${status}&size=20&page=${page()}&keyword=${encodeURIComponent(keyword)}`,
    'workbench:todos'));
}

// 3. 站内消息分页
export function workbenchMessages(token) {
  const status = choose(['ALL', 'UNREAD', 'READ']);
  return recordBytes(get(
    token, `/api/workbench/messages?status=${status}&size=20&page=${page()}`, 'workbench:messages'));
}

// 4. HCM 花名册检索
export function hcmRoster(token) {
  const keyword = choose(KEYWORDS);
  return recordBytes(get(
    token,
    `/api/hcm/employees?size=20&page=${page()}&keyword=${encodeURIComponent(keyword)}`,
    'hcm:employees'));
}

// 5. HCM 通讯录 / 组织树
export function hcmDirectory(token) {
  return recordBytes(get(token, '/api/hcm/directory', 'hcm:directory'));
}

// 6. FIN 凭证列表（含状态汇总计数）
export function finVouchers(token) {
  const period = choose(PERIODS);
  return recordBytes(get(
    token, `/api/fin/vouchers?size=20&page=${page()}&periodNo=${period}`, 'fin:vouchers'));
}

// 7. FIN 资产负债表 / 试算平衡
export function finBalanceSheet(token) {
  const period = choose(PERIODS);
  return recordBytes(get(
    token, `/api/fin/reports/balance-sheet?period=${period}`, 'fin:balance-sheet'));
}

// 8. FIN 明细账
export function finLedger(token) {
  const period = choose(PERIODS);
  return recordBytes(get(token, `/api/fin/reports/ledger?period=${period}`, 'fin:ledger'));
}

// 9. SCM 库存查询
export function scmStocks(token) {
  return recordBytes(get(token, `/api/scm/stocks?page=${page()}&size=20`, 'scm:stocks'));
}

// 10. SCM 物料主数据
export function scmMaterials(token) {
  return recordBytes(get(
    token, `/api/scm/materials?status=ACTIVE&size=20&page=${page()}`, 'scm:materials'));
}

// 11. SCM 库存流水
export function scmMovements(token) {
  return recordBytes(get(
    token, `/api/scm/stock-movements?size=20&page=${page()}`, 'scm:stock-movements'));
}

// 12. MOM 主生产计划 / BOM
export function momPlanning(token) {
  const flow = Math.random() < 0.5
    ? '/api/mom/mps?page=1&size=20'
    : '/api/mom/boms?status=RELEASED&page=1&size=20';
  return recordBytes(get(token, flow, 'mom:planning'));
}

// 13. BI 数据集查询（聚合：维度 + 度量）
export function biQuery(token) {
  const res = post(token, '/api/bi/datasets/ds_order_revenue/query', {
    dimensions: ['region'],
    measures: [{ field: 'revenue_amount', aggregation: 'SUM', alias: 'revenue_sum' }],
    filters: [], sorts: [], limit: 100,
  }, 'bi:dataset-query');
  return recordBytes(res);
}

// 14. BI 驾驶舱刷新（多组件聚合）
export function biDashboardRefresh(token) {
  return recordBytes(post(token, '/api/bi/dashboards/dsh_cockpit_tnt_demo/refresh', {},
    'bi:dashboard-refresh'));
}

// 15. AI 预测模型与批次
export function aiForecastRead(token) {
  return recordBytes(get(
    token, '/api/ai/forecast/runs?targetType=SALES&page=1&size=20', 'ai:forecast-runs'));
}

// 16. AI 风险分层
export function aiRiskChurn(token) {
  return recordBytes(get(token, '/api/ai/risk/churn', 'ai:churn'));
}

// 17. AI 预测执行（写：落批次 + 预测点 + 回测）
export function aiForecastRun(token) {
  const res = http.post(`${BASE}/api/ai/forecast/runs`, JSON.stringify({
    targetType: 'SALES', subjectType: 'REGION',
    subjectId: `rg_perf_0${Math.floor(Math.random() * 5)}`,
    modelCode: 'fcst_sales_lr', horizon: 6,
  }), { headers: authHeaders(token), tags: { name: 'ai:forecast-run', flow: 'write' } });
  check(res, { 'ai:forecast-run 2xx': (r) => r.status === 200 });
  return res;
}

// 18. MOM MRP 运行（写：逐层展开 + 计划订单）
export function momMrpRun(token, mpsId) {
  const res = http.post(`${BASE}/api/mom/mrp/runs`, JSON.stringify({ mpsId }),
    { headers: authHeaders(token), tags: { name: 'mom:mrp-run', flow: 'write' } });
  check(res, { 'mom:mrp-run 2xx': (r) => r.status === 200 });
  return res;
}

// 19. 费用报销列表
export function expenseReports(token) {
  return recordBytes(get(
    token, `/api/expense/reports?page=${page()}&size=20`, 'expense:reports'));
}

// 20. 费用报销提交（写：单据 + 审计 + 事件 + 工作台待办）
export function expenseSubmit(token) {
  const res = post(token, '/api/expense/reports', {
    amount: Math.round((Math.random() * 5000 + 50) * 100) / 100,
    currency: 'CNY',
    category: choose(['MEAL', 'TRAVEL', 'MEETING', 'EQUIPMENT']),
  }, 'expense:submit', 'write');
  return res;
}
