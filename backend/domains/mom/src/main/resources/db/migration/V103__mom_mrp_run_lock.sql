-- MOM MRP 按租户串行化：同一租户同一时刻只允许一个 MRP 运行，
-- 避免并发运行取到相同批次号/计划订单号，并保证库存抵扣与展开基于一致的快照。
-- 仅锁定本租户一行（SELECT ... FOR UPDATE），不锁全表。

CREATE TABLE mom_mrp_run_lock (
    tenant_id  VARCHAR(32) NOT NULL PRIMARY KEY,
    locked_at  TIMESTAMP   NOT NULL
);
