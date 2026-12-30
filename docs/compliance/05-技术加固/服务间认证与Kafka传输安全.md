# 服务间认证与 Kafka 传输安全（P4）

> 对应整改项：`AB-01`（服务间认证缺失）、`CN-03`（事件通道未加密）、`CN-04`（Kafka 无 SASL）。
> 基线：`p3-evidence`（`df826e1`），落地分支 `p4-gaps`。

## 1. 现状与风险

`/internal/**` 与 `/api/internal/**` 之前仅依赖"网络隔离 + 受信头（`X-FL-*`）"。
直接访问服务端口即可伪造任意租户/操作人，内部接口没有可验证的调用方身份。

## 2. 方案取舍：服务令牌 vs mTLS

| 维度 | 服务令牌（HMAC-SHA256） | mTLS |
| --- | --- | --- |
| 改造量 | 每个服务加一个过滤器 + 出站拦截器（已完成） | 19 个服务签发/轮换证书，需 CA、证书分发与吊销 |
| 凭据轮换 | 一个共享 Secret，编排平台统一轮换 | 每服务证书独立轮换，运维成本高 |
| 防重放 | nonce + 60s TTL + 时钟偏移校验（已实现） | 传输层天然防重放 |
| 身份粒度 | 调用方 serviceId + 调用方白名单 | 双向证书主体 |
| 适配现状 | Spring Cloud Gateway + RestClient 直连，改动可灰度 | 需要证书基础设施与私有化交付配合 |

**结论：本轮落服务令牌**，因为它能在不改部署拓扑的前提下覆盖"网关→服务、服务→服务"全部链路；
mTLS 作为传输层加固列入私有化交付的后续工作包（复用现有 TLS 入口证书体系）。

## 3. 实现

| 组件 | 位置 | 说明 |
| --- | --- | --- |
| `ServiceTokenService` | `backend/platform/common/.../serviceauth/` | 签发/校验 `FLS1.<caller>.<exp>.<nonce>.<hmac>`，校验签名、有效期、时钟偏移、调用方白名单、nonce 防重放 |
| `ServiceAuthFilter` | 同上 | 开启后 `/internal/**`、`/api/internal/**` 无令牌一律 `401`（fail-closed） |
| `ServiceAuthInterceptor` | 同上 | 8 个出站客户端（HCM→IAM、PAY→HCM、MOM→SCM、EXPENSE→HCM/IAM、OAC→EAM、Workbench→Tenant、事件中继）自动附加令牌 |
| 网关 | `JwtAuthFilter` | 认证通过后为所有转发请求附加服务令牌；`TokenRevocationFilter` 调 IAM 校验时同样带令牌 |

配置（生产强制）：

```bash
FL_SERVICE_AUTH_ENABLED=true
FL_SERVICE_AUTH_SECRET=<≥32 字符，KMS/Secret Manager 注入>
```

本地 H2 开发默认关闭（`FL_SERVICE_AUTH_ENABLED=false`），PG/生产由 `deploy/docker-compose.yml` 与
`scripts/dev/start-local.sh` 注入；开启但未配置密钥时服务 fail-fast。

验证：`ServiceTokenServiceTest`（签名/过期/篡改/白名单/重放）、`ServiceAuthFilter` 由各域集成测试间接覆盖。

## 4. Kafka TLS/SASL 基线

生产事件通道必须 `SASL_SSL`，最小实现见 `KafkaSecurityConfig` + `KafkaEventTransport`：

```bash
FL_EVENTS_TRANSPORT=kafka
FL_KAFKA_BOOTSTRAP=kafka:9093
FL_KAFKA_SECURITY_PROTOCOL=SASL_SSL
FL_KAFKA_SASL_MECHANISM=SCRAM-SHA-512
FL_KAFKA_SASL_JAAS_CONFIG='org.apache.kafka.common.security.scram.ScramLoginModule required username="fl-events" password="***";'
FL_KAFKA_SSL_TRUSTSTORE_LOCATION=/etc/fl/kafka/truststore.jks
FL_KAFKA_SSL_TRUSTSTORE_PASSWORD=***
FL_KAFKA_SSL_ENDPOINT_IDENTIFICATION_ALGORITHM=https
```

- 生产者保持 `acks=all` + `enable.idempotence=true`；
- 未配置 `FL_KAFKA_SECURITY_PROTOCOL` 时不附加安全参数（仅本地开发 PLAINTEXT）；
- broker 侧基线：`listeners=SASL_SSL://:9093`、`ssl.client.auth=required`（双向）、
  按 topic 配置 ACL，仅允许 `fl-events` 主体读写对应租户 topic；
- 凭据轮换：Secret 更新后滚动重启消费者；消费者组 `group.id` 固定，避免重放。

本地 compose 的 `kafka` profile 仍为 PLAINTEXT（仅联调），生产编排需替换为 SASL_SSL 监听并挂载 truststore。
