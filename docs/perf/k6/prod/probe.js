// 单接口探针（开放模型）：用于「先找单副本拐点，再进混合放量」。
//   FL_PROBE_PATH=/api/workbench/summary FL_TARGET_QPS=800 k6 run docs/perf/k6/prod/probe.js
import { arrivalOptions, setup as setupPool, token, readRequest, writeRequest } from './prod-common.js';

const PATH = __ENV.FL_PROBE_PATH || '/api/workbench/summary';
const NAME = __ENV.FL_PROBE_NAME || PATH;
const METHOD = (__ENV.FL_PROBE_METHOD || 'GET').toUpperCase();
const BODY = __ENV.FL_PROBE_BODY || '';

export const options = arrivalOptions();

export function setup() {
  return setupPool();
}

export default function (data) {
  const tok = token(data);
  if (METHOD === 'POST') {
    writeRequest(tok, PATH, BODY ? JSON.parse(BODY) : {}, NAME);
    return;
  }
  readRequest(tok, PATH, NAME);
}
