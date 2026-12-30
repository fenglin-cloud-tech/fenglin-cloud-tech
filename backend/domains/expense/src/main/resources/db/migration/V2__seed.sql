INSERT INTO expense_report (id, tenant_id, report_no, applicant, amount, currency, category, status, submitted_at) VALUES
 ('exp_demo_001', 'tnt_demo',   'EXP202612010001', '张三', 1280.5000, 'CNY', 'TRAVEL',   'PENDING',  TIMESTAMP '2026-12-01 09:12:00'),
 ('exp_demo_002', 'tnt_demo',   'EXP202612020002', '张三', 320.0000,  'CNY', 'MEAL',     'APPROVED', TIMESTAMP '2026-12-02 12:30:00'),
 ('exp_demo_003', 'tnt_demo',   'EXP202612030003', '李四', 8600.0000, 'CNY', 'EQUIPMENT','APPROVED', TIMESTAMP '2026-12-03 15:05:00'),
 ('exp_demo_004', 'tnt_demo',   'EXP202612050004', '张三', 150.0000,  'CNY', 'MEAL',     'REJECTED', TIMESTAMP '2026-12-05 18:40:00'),
 ('exp_second_001','tnt_second','EXP202612040005', '李四', 2400.0000, 'CNY', 'TRAVEL',   'PENDING',  TIMESTAMP '2026-12-04 08:20:00'),
 ('exp_second_002','tnt_second','EXP202612060006', '李四', 680.0000,  'CNY', 'MEETING',  'APPROVED', TIMESTAMP '2026-12-06 10:10:00');
