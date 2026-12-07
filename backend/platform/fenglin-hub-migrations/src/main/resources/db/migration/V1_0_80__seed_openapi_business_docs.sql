-- B11：把开放平台接入规范与业务 API 契约写入 hub_api_doc，开发者门户「接口文档」直接可见。
-- 规范口径与 OpenApiSignatureService / OpenApiQuotaService / OpenApiErrorCode 保持一致。

SET search_path TO fenglin_hub, public;

INSERT INTO hub_api_doc (id, code, method, path, name, domain, summary, description, required_scope,
                         request_schema, response_schema, sample_request, sample_response,
                         sandbox_enabled, status, sort)
VALUES (
    9202, 'openapi.integration.v1', 'GET', '/openapi/guide', '接入规范（HMAC/错误码/重试/限流）', 'platform',
    '开放平台统一接入规范：签名串、请求头、防重放、错误码、重试与限流策略',
    '所有开放 API 经网关 /openapi/{domain}/v1 统一验签，使用 AppKey/AppSecret 做 HMAC-SHA256 签名，不是 Bearer Token。'
    || E'\n签名串固定为：METHOD + PATH + TIMESTAMP + NONCE + sha256_hex(body)。'
    || E'\nMETHOD 大写；PATH 为不含 query string 的请求路径，查询参数不参与签名；body 为原始请求体字节，无请求体时对空字节串计算 SHA-256。'
    || E'\n请求头：X-App-Key、X-Timestamp（秒级）、X-Nonce（一次性随机串）、X-Signature（小写十六进制）。'
    || E'\n时间戳偏差不得超过 300 秒；nonce 使用后 5 分钟内不可重复；每次重试必须重新生成时间戳、nonce 与签名。'
    || E'\n错误码：0009002/HTTP 401 签名校验失败；0009003/HTTP 429 QPS 或日配额超限；其余错误沿用平台统一 envelope 的 code/message/request_id。'
    || E'\n重试：仅对 GET 等幂等请求自动重试；429/5xx 采用指数退避（约 200ms → 500ms → 1s，最多 3 次），并复用同一个 X-Request-Id；401/0009002 不重试。'
    || E'\n限流：按应用维度执行，QPS 按秒窗口计数，日配额按自然日累计，任一超限返回 HTTP 429 / 0009003；429 会计入调用日志。',
    NULL,
    $json$
    {"signature":"hmac_sha256_hex(AppSecret, METHOD + PATH + TIMESTAMP + NONCE + sha256_hex(body))",
     "headers":{"X-App-Key":"AppKey","X-Timestamp":"秒级时间戳，偏差 <= 300 秒","X-Nonce":"一次性随机串，5 分钟内不可重复","X-Signature":"小写十六进制 HMAC-SHA256"},
     "body_hash":"sha256_hex(raw_body)，GET 无请求体时对空字节串计算",
     "error_codes":[{"http":401,"code":"0009002","meaning":"签名校验失败（缺头/时间戳超窗/nonce 重放/AppKey 不可用/签名不匹配）","action":"核对签名头与 AppSecret，校准本机时钟；不要自动重试"},
                    {"http":429,"code":"0009003","meaning":"QPS 或日配额超限","action":"指数退避重试或申请调整配额"}],
     "retry":{"mode":"指数退避","delays_ms":[200,500,1000],"max_attempts":3,"scope":"仅 GET 等幂等请求","rules":"每次重试重新生成 X-Timestamp/X-Nonce/X-Signature，复用 X-Request-Id；401 不重试"},
     "rate_limit":{"scope":"应用维度","qps":"Redis 秒级计数","daily":"自然日累计","exceeded":"HTTP 429 / 0009003"}}
    $json$,
    $json$
    {"code":"string","message":"string","request_id":"string","data":"object","error":{"code":"0009002|0009003","message":"string"}}
    $json$,
    $json$
    {"method":"GET","path":"/openapi/ping/v1/ping","headers":{"X-App-Key":"AK...","X-Timestamp":"秒级时间戳","X-Nonce":"一次性随机串","X-Signature":"hmac_sha256_hex(AppSecret, METHOD+PATH+TIMESTAMP+NONCE+sha256_hex(body))"}}
    $json$,
    $json$
    {"code":"0","message":"success","request_id":"req-...","data":{"app_id":1101,"tenant_id":7501,"path":"/openapi/ping/v1/ping"}}
    $json$,
    0, 'PUBLISHED', 1
)
ON CONFLICT (code) DO UPDATE
SET name = EXCLUDED.name, domain = EXCLUDED.domain, summary = EXCLUDED.summary,
    description = EXCLUDED.description, request_schema = EXCLUDED.request_schema,
    response_schema = EXCLUDED.response_schema, sample_request = EXCLUDED.sample_request,
    sample_response = EXCLUDED.sample_response, sandbox_enabled = EXCLUDED.sandbox_enabled,
    status = EXCLUDED.status, sort = EXCLUDED.sort, deleted = 0;

-- 文档 6.1 定义的平台可开放业务资源：先发布契约，沙箱关闭；开通与配额由平台配置。
INSERT INTO hub_api_doc (id, code, method, path, name, domain, summary, description, required_scope,
                         request_schema, response_schema, sample_request, sample_response,
                         sandbox_enabled, status, sort)
VALUES
    (9210, 'openapi.hub.orgs.v1', 'GET', '/openapi/hub/v1/orgs', '组织同步', 'hub',
     '按游标分页同步租户组织架构',
     '签名与限流规则见 openapi.integration.v1；该资源当前为契约发布状态，需平台开通后联调。',
     NULL,
     $json$ {"type":"object","properties":{"cursor":{"type":"integer"},"limit":{"type":"integer","maximum":200}},"required":[]} $json$,
     $json$ {"type":"object","properties":{"items":{"type":"array","items":{"type":"object","properties":{"org_id":{"type":"integer"},"org_code":{"type":"string"},"name":{"type":"string"},"parent_id":{"type":"integer"}}}},"has_more":{"type":"boolean"},"next_cursor":{"type":"integer"}}} $json$,
     $json$ {"method":"GET","path":"/openapi/hub/v1/orgs","headers":{"X-App-Key":"AK...","X-Timestamp":"秒级时间戳","X-Nonce":"一次性随机串","X-Signature":"..."}} $json$,
     $json$ {"code":"0","message":"success","request_id":"req-...","data":{"items":[{"org_id":1001,"org_code":"HQ","name":"总部","parent_id":null}],"has_more":false,"next_cursor":null}} $json$,
     0, 'PUBLISHED', 20),
    (9211, 'openapi.hub.users.v1', 'GET', '/openapi/hub/v1/users', '用户同步', 'hub',
     '按游标分页同步租户用户与状态',
     '签名与限流规则见 openapi.integration.v1；该资源当前为契约发布状态，需平台开通后联调。',
     NULL,
     $json$ {"type":"object","properties":{"cursor":{"type":"integer"},"limit":{"type":"integer","maximum":200}},"required":[]} $json$,
     $json$ {"type":"object","properties":{"items":{"type":"array","items":{"type":"object","properties":{"user_id":{"type":"integer"},"username":{"type":"string"},"real_name":{"type":"string"},"employee_no":{"type":"string"},"status":{"type":"string"}}}},"has_more":{"type":"boolean"},"next_cursor":{"type":"integer"}}} $json$,
     $json$ {"method":"GET","path":"/openapi/hub/v1/users","headers":{"X-App-Key":"AK...","X-Timestamp":"秒级时间戳","X-Nonce":"一次性随机串","X-Signature":"..."}} $json$,
     $json$ {"code":"0","message":"success","request_id":"req-...","data":{"items":[{"user_id":3001,"username":"zhangsan","real_name":"张三","employee_no":"E1001","status":"ACTIVE"}],"has_more":false,"next_cursor":null}} $json$,
     0, 'PUBLISHED', 21),
    (9212, 'openapi.hub.workflow.tasks.push.v1', 'POST', '/openapi/hub/v1/workflow/tasks:push', '待办推送', 'hub',
     '向指定用户推送外部待办',
     '签名与限流规则见 openapi.integration.v1；该资源当前为契约发布状态，需平台开通后联调。',
     NULL,
     $json$ {"type":"object","properties":{"assignee_id":{"type":"integer"},"title":{"type":"string"},"biz_type":{"type":"string"},"biz_id":{"type":"string"},"url":{"type":"string"}},"required":["assignee_id","title"]} $json$,
     $json$ {"type":"object","properties":{"task_id":{"type":"integer"},"status":{"type":"string"}}} $json$,
     $json$ {"method":"POST","path":"/openapi/hub/v1/workflow/tasks:push","headers":{"X-App-Key":"AK...","X-Timestamp":"秒级时间戳","X-Nonce":"一次性随机串","X-Signature":"..."},"body":{"assignee_id":3001,"title":"合同审批","biz_type":"CRM_CONTRACT","biz_id":"C-2026-001"}} $json$,
     $json$ {"code":"0","message":"success","request_id":"req-...","data":{"task_id":88001,"status":"PENDING"}} $json$,
     0, 'PUBLISHED', 22),
    (9213, 'openapi.hub.messages.v1', 'POST', '/openapi/hub/v1/messages', '消息发送', 'hub',
     '按模板向用户发送站内信/邮件/IM 消息',
     '签名与限流规则见 openapi.integration.v1；该资源当前为契约发布状态，需平台开通后联调。',
     NULL,
     $json$ {"type":"object","properties":{"template_code":{"type":"string"},"receiver_ids":{"type":"array","items":{"type":"integer"}},"variables":{"type":"object"}},"required":["template_code","receiver_ids"]} $json$,
     $json$ {"type":"object","properties":{"message_id":{"type":"integer"},"status":{"type":"string"}}} $json$,
     $json$ {"method":"POST","path":"/openapi/hub/v1/messages","headers":{"X-App-Key":"AK...","X-Timestamp":"秒级时间戳","X-Nonce":"一次性随机串","X-Signature":"..."},"body":{"template_code":"CONTRACT_APPROVED","receiver_ids":[3001],"variables":{"contract_no":"C-2026-001"}}} $json$,
     $json$ {"code":"0","message":"success","request_id":"req-...","data":{"message_id":77001,"status":"SENT"}} $json$,
     0, 'PUBLISHED', 23),
    (9214, 'openapi.hub.audit.logs.v1', 'GET', '/openapi/hub/v1/audit/logs', '审计查询', 'hub',
     '按时间与操作人查询审计日志',
     '签名与限流规则见 openapi.integration.v1；该资源当前为契约发布状态，需平台开通后联调。',
     NULL,
     $json$ {"type":"object","properties":{"from":{"type":"string","format":"date-time"},"to":{"type":"string","format":"date-time"},"operator_id":{"type":"integer"},"page":{"type":"integer"},"size":{"type":"integer","maximum":200}}} $json$,
     $json$ {"type":"object","properties":{"items":{"type":"array","items":{"type":"object","properties":{"log_id":{"type":"integer"},"event_type":{"type":"string"},"operator_id":{"type":"integer"},"occurred_at":{"type":"string"},"result":{"type":"string"}}}},"total":{"type":"integer"}}} $json$,
     $json$ {"method":"GET","path":"/openapi/hub/v1/audit/logs","headers":{"X-App-Key":"AK...","X-Timestamp":"秒级时间戳","X-Nonce":"一次性随机串","X-Signature":"..."}} $json$,
     $json$ {"code":"0","message":"success","request_id":"req-...","data":{"items":[{"log_id":99001,"event_type":"LOGIN","operator_id":3001,"occurred_at":"2026-12-07T10:00:00+08:00","result":"SUCCESS"}],"total":1}} $json$,
     0, 'PUBLISHED', 24),
    (9215, 'openapi.hub.metrics.data.v1', 'GET', '/openapi/hub/v1/metrics/{code}/data', '指标查询', 'hub',
     '按指标编码查询指标数据点',
     '签名与限流规则见 openapi.integration.v1；该资源当前为契约发布状态，需平台开通后联调。',
     NULL,
     $json$ {"type":"object","properties":{"code":{"type":"string","description":"路径参数"},"period_type":{"type":"string"},"period_key":{"type":"string"}},"required":["code"]} $json$,
     $json$ {"type":"object","properties":{"metric_code":{"type":"string"},"unit":{"type":"string"},"points":{"type":"array","items":{"type":"object","properties":{"period_key":{"type":"string"},"value":{"type":"number"}}}}}} $json$,
     $json$ {"method":"GET","path":"/openapi/hub/v1/metrics/tenant.active/data","headers":{"X-App-Key":"AK...","X-Timestamp":"秒级时间戳","X-Nonce":"一次性随机串","X-Signature":"..."}} $json$,
     $json$ {"code":"0","message":"success","request_id":"req-...","data":{"metric_code":"tenant.active","unit":"个","points":[{"period_key":"2026-12","value":128}]}} $json$,
     0, 'PUBLISHED', 25)
ON CONFLICT (code) DO UPDATE
SET name = EXCLUDED.name, path = EXCLUDED.path, domain = EXCLUDED.domain,
    summary = EXCLUDED.summary, description = EXCLUDED.description,
    request_schema = EXCLUDED.request_schema, response_schema = EXCLUDED.response_schema,
    sample_request = EXCLUDED.sample_request, sample_response = EXCLUDED.sample_response,
    sandbox_enabled = EXCLUDED.sandbox_enabled, status = EXCLUDED.status,
    sort = EXCLUDED.sort, deleted = 0;
