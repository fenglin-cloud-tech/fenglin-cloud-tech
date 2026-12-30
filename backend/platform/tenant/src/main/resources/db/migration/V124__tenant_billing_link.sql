-- 租户与计费订阅关联（P6 合并增量，backend/platform/tenant V124）。
-- V120–V123 由 P5 套件引擎占用（套件注册 / 开通 / 安装 / RLS），计费侧不重复建套件表。
-- 本迁移只补订阅关联所需的索引：订阅事件、每日权益对账都按 subscription_id 回查租户。

CREATE INDEX idx_tenant_subscription ON tenant (subscription_id);
CREATE INDEX idx_tenant_status ON tenant (status, updated_at);
