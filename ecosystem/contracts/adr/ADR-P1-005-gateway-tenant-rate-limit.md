# ADR-P1-005：网关按租户限流，返回 429 + Retry-After

- 状态：已采纳（P1，默认关闭）
- 日期：2026-12-17
- 相关：平台架构师、SRE、后端

## 背景

P0 无租户级限流/配额，单租户异常流量可能打爆网关与后端（README 缺口 #6）。P1 需要先具备可开关的最小防护，且不能改变现有主链行为。

## 决策

1. 网关新增 `TenantRateLimitFilter`（GlobalFilter，order=-90，在 JWT 校验之后执行），以 `X-FL-Tenant` 为键做令牌桶限流；无租户时按客户端 IP 限流。
2. 超限返回 `429`，响应体沿用统一错误码 `FL100429`，并带 `Retry-After`（秒）。
3. 配置：`fl.gateway.rate-limit.enabled`（默认 false）、`capacity`、`refill-per-second`，可用环境变量 `FL_RATE_LIMIT_*` 覆盖。
4. 单实例内存令牌桶，不引入 Redis，避免 P1 增加部署依赖。

## 影响

- 优点：默认关闭、零外部依赖；开启后立即具备租户级隔离的流量保护；错误语义与统一响应体一致。
- 限制：多实例部署时每个实例独立计数，实际配额为 `实例数 × capacity`；不是精确配额。
- 未实现：按接口分级的配额、租户订阅套餐配额、Redis 全局限流。列入 P2。

## 退出条件

接入 Redis 令牌桶 / 网关插件后，替换 `TenantRateLimiter` 实现，保留同样的 429 契约。
