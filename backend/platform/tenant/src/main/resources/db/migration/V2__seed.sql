INSERT INTO tenant (tenant_id, tenant_code, tenant_name, isolation_level, plan_code, status, seat_quota, created_at) VALUES
 ('tnt_platform', 'platform', '丰麟云枢平台',   0, 'INTERNAL', 'ACTIVE', 100,   TIMESTAMP '2026-01-01 00:00:00'),
 ('tnt_demo',     'demo',     '丰麟云创示范集团', 0, 'PRO',      'ACTIVE', 5000,  TIMESTAMP '2026-02-01 00:00:00'),
 ('tnt_second',   'second',   '丰麟云创制造示范', 1, 'STANDARD', 'ACTIVE', 1000,  TIMESTAMP '2026-03-01 00:00:00');
