// 生产集群 · 混合读写放量场景（开放模型，目标 QPS 由 FL_TARGET_QPS 决定）
//
// 用法（单档）：
//   FL_TARGET_QPS=5000  FL_HOLD=10m k6 run docs/perf/k6/prod/mix.js
//   FL_TARGET_QPS=20000 FL_HOLD=10m k6 run docs/perf/k6/prod/mix.js
//   FL_TARGET_QPS=50000 FL_HOLD=10m k6 run docs/perf/k6/prod/mix.js
// 分档编排、停顿窗口与回滚判定见 docs/perf/prod-run.sh 与 docs/perf/05 第 4 章。
import { arrivalOptions, setup as setupPool, token, mixRead, mixWrite, READ_RATIO }
  from './prod-common.js';

export const options = arrivalOptions();

export function setup() {
  return setupPool();
}

export default function (data) {
  const tok = token(data);
  const res = Math.random() < READ_RATIO ? mixRead(tok, Math.random) : mixWrite(tok);
  // 404/409 属业务预期（探针待办不存在、重复审批），不计入失败
  if (res && res.status >= 500) {
    throw new Error(`server error ${res.status}`);
  }
}
