-- 法务与诉讼、内控与审计演示种子（租户 tnt_demo）：
-- 5 起案件覆盖 立案/审理/判决/执行/关闭 全阶段，2 家律所 3 名外聘律师、案件费用与回款、
-- 3 张法律咨询工单、4 项知识产权、3 条法律风险；
-- 2 份审计计划、2 个审计项目、3 份底稿、3 个问题与 3 条整改（PENDING/SUBMITTED/VERIFIED）、
-- 2 条举报（含匿名编号）与 1 起调查。租户 tnt_second 不预置数据，用于跨租户隔离验证。

INSERT INTO grc_legal_law_firm (id, tenant_id, code, name, grade, contact, phone, email, address,
                                status, remark, created_at, updated_at)
VALUES
 ('lf_jc', 'tnt_demo', 'FIRM-JC', '金诚律师事务所', 'A', '张维', '021-68880001',
  'service@jincheng.example', '上海市浦东新区世纪大道 88 号', 'ACTIVE', '年度常年法律顾问',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('lf_hx', 'tnt_demo', 'FIRM-HX', '恒信律师事务所', 'B', '王珂', '010-68880002',
  'service@hengxin.example', '北京市朝阳区建国路 66 号', 'ACTIVE', '争议解决专项合作',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO grc_legal_lawyer (id, tenant_id, code, firm_id, firm_name, name, license_no,
                              specialty, phone, email, hourly_rate, status, remark,
                              created_at, updated_at)
VALUES
 ('lw_zhangwei', 'tnt_demo', 'LW-001', 'lf_jc', '金诚律师事务所', '张维', '13101200610887766',
  '公司治理/知识产权', '13800001001', 'zhangwei@jincheng.example', 1500.00, 'ACTIVE', '常年顾问主办律师',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('lw_limu', 'tnt_demo', 'LW-002', 'lf_jc', '金诚律师事务所', '李慕', '13101201020554433',
  '劳动人事/合同纠纷', '13800001002', 'limu@jincheng.example', 1200.00, 'ACTIVE', '劳动争议专项',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00'),
 ('lw_wangke', 'tnt_demo', 'LW-003', 'lf_hx', '恒信律师事务所', '王珂', '11101200810992211',
  '诉讼仲裁/执行', '13800001003', 'wangke@hengxin.example', 1800.00, 'ACTIVE', '重大诉讼主办',
  TIMESTAMP '2026-01-01 00:00:00', TIMESTAMP '2026-01-01 00:00:00');

INSERT INTO grc_legal_case (id, tenant_id, case_no, title, case_type, stage, court, cause,
                            opposing_party, claim_amount, currency, department_id,
                            department_name, owner_id, owner_name, law_firm_id, law_firm_name,
                            lawyer_id, lawyer_name, filing_date, judgment_date,
                            enforcement_date, closed_at, result, remark, created_at, updated_at)
VALUES
 ('lc_001', 'tnt_demo', 'LGL-2026-0001', '云创科技货款纠纷案', 'LITIGATION', 'FILED',
  '上海市浦东新区人民法院', '买卖合同纠纷', '上海云创科技有限公司', 860000.00, 'CNY',
  'dept_demo_sales', '销售中心', 'u_tadmin', '租户管理员', 'lf_jc', '金诚律师事务所',
  'lw_zhangwei', '张维', DATE '2026-11-20', NULL, NULL, NULL, NULL,
  '客户拖欠年度框架合同货款，已完成立案',
  TIMESTAMP '2026-11-20 09:00:00', TIMESTAMP '2026-11-20 09:00:00'),
 ('lc_002', 'tnt_demo', 'LGL-2026-0002', '华芯电子质量索赔案', 'LITIGATION', 'TRIAL',
  '深圳市南山区人民法院', '产品质量责任纠纷', '深圳华芯电子有限公司', 320000.00, 'CNY',
  'dept_demo_purchase', '采购中心', 'u_tadmin', '租户管理员', 'lf_hx', '恒信律师事务所',
  'lw_wangke', '王珂', DATE '2026-10-15', NULL, NULL, NULL, NULL,
  '芯片批次质量异常导致停线损失，已开庭一次',
  TIMESTAMP '2026-10-15 09:00:00', TIMESTAMP '2026-11-28 15:00:00'),
 ('lc_003', 'tnt_demo', 'LGL-2026-0003', '前员工竞业限制仲裁', 'ARBITRATION', 'JUDGMENT',
  '上海劳动人事争议仲裁委员会', '竞业限制纠纷', '前员工 陈某', 150000.00, 'CNY',
  'dept_demo_hr', '人力资源部', 'u_tadmin', '租户管理员', 'lf_jc', '金诚律师事务所',
  'lw_limu', '李慕', DATE '2026-08-10', DATE '2026-11-05', NULL, NULL, 'PARTIAL',
  '裁决部分支持，追回违约金 8 万元',
  TIMESTAMP '2026-08-10 09:00:00', TIMESTAMP '2026-11-05 16:00:00'),
 ('lc_004', 'tnt_demo', 'LGL-2026-0004', '张江园区租赁违约案', 'LITIGATION', 'ENFORCEMENT',
  '上海市浦东新区人民法院', '房屋租赁合同纠纷', '上海张江科技园区管理有限公司', 480000.00, 'CNY',
  'dept_demo_admin', '行政部', 'u_tadmin', '租户管理员', 'lf_hx', '恒信律师事务所',
  'lw_wangke', '王珂', DATE '2026-06-01', DATE '2026-09-10', DATE '2026-10-08', NULL, 'WIN',
  '判决支持退还押金与违约金，已申请强制执行',
  TIMESTAMP '2026-06-01 09:00:00', TIMESTAMP '2026-10-08 10:00:00'),
 ('lc_005', 'tnt_demo', 'LGL-2025-0005', '著作权侵权诉讼案', 'LITIGATION', 'CLOSED',
  '北京互联网法院', '侵害计算机软件著作权纠纷', '某科技工作室', 600000.00, 'CNY',
  'dept_demo_rd', '研发中心', 'u_tadmin', '租户管理员', 'lf_jc', '金诚律师事务所',
  'lw_zhangwei', '张维', DATE '2025-09-01', DATE '2026-01-15', DATE '2026-02-20',
  TIMESTAMP '2026-03-20 10:00:00', 'WIN', '胜诉并完成执行回款，案件结案归档',
  TIMESTAMP '2025-09-01 09:00:00', TIMESTAMP '2026-03-20 10:00:00');

INSERT INTO grc_legal_case_stage (id, tenant_id, case_id, stage, occurred_at, operator, summary,
                                  created_at)
VALUES
 ('lcs_001_1', 'tnt_demo', 'lc_001', 'FILED', TIMESTAMP '2026-11-20 09:00:00', '张维',
  '向浦东法院提交起诉材料并完成立案', TIMESTAMP '2026-11-20 09:00:00'),
 ('lcs_002_1', 'tnt_demo', 'lc_002', 'FILED', TIMESTAMP '2026-10-15 09:00:00', '王珂',
  '提交起诉状与质量鉴定申请', TIMESTAMP '2026-10-15 09:00:00'),
 ('lcs_002_2', 'tnt_demo', 'lc_002', 'TRIAL', TIMESTAMP '2026-11-28 15:00:00', '王珂',
  '第一次开庭，双方就损失金额举证', TIMESTAMP '2026-11-28 15:00:00'),
 ('lcs_003_1', 'tnt_demo', 'lc_003', 'FILED', TIMESTAMP '2026-08-10 09:00:00', '李慕',
  '提交仲裁申请', TIMESTAMP '2026-08-10 09:00:00'),
 ('lcs_003_2', 'tnt_demo', 'lc_003', 'TRIAL', TIMESTAMP '2026-09-20 14:00:00', '李慕',
  '开庭审理竞业限制补偿与违约金', TIMESTAMP '2026-09-20 14:00:00'),
 ('lcs_003_3', 'tnt_demo', 'lc_003', 'JUDGMENT', TIMESTAMP '2026-11-05 16:00:00', '李慕',
  '裁决部分支持公司请求', TIMESTAMP '2026-11-05 16:00:00'),
 ('lcs_004_1', 'tnt_demo', 'lc_004', 'FILED', TIMESTAMP '2026-06-01 09:00:00', '王珂',
  '提起诉讼并申请财产保全', TIMESTAMP '2026-06-01 09:00:00'),
 ('lcs_004_2', 'tnt_demo', 'lc_004', 'TRIAL', TIMESTAMP '2026-07-15 14:00:00', '王珂',
  '开庭审理租赁违约与押金退还', TIMESTAMP '2026-07-15 14:00:00'),
 ('lcs_004_3', 'tnt_demo', 'lc_004', 'JUDGMENT', TIMESTAMP '2026-09-10 10:00:00', '王珂',
  '判决支持退还押金及违约金', TIMESTAMP '2026-09-10 10:00:00'),
 ('lcs_004_4', 'tnt_demo', 'lc_004', 'ENFORCEMENT', TIMESTAMP '2026-10-08 10:00:00', '王珂',
  '对方未按期履行，申请强制执行', TIMESTAMP '2026-10-08 10:00:00'),
 ('lcs_005_1', 'tnt_demo', 'lc_005', 'FILED', TIMESTAMP '2025-09-01 09:00:00', '张维',
  '提交侵权诉讼材料', TIMESTAMP '2025-09-01 09:00:00'),
 ('lcs_005_2', 'tnt_demo', 'lc_005', 'TRIAL', TIMESTAMP '2025-11-12 14:00:00', '张维',
  '开庭审理侵权事实与赔偿金额', TIMESTAMP '2025-11-12 14:00:00'),
 ('lcs_005_3', 'tnt_demo', 'lc_005', 'JUDGMENT', TIMESTAMP '2026-01-15 10:00:00', '张维',
  '判决被告停止侵权并赔偿 60 万元', TIMESTAMP '2026-01-15 10:00:00'),
 ('lcs_005_4', 'tnt_demo', 'lc_005', 'ENFORCEMENT', TIMESTAMP '2026-02-20 10:00:00', '张维',
  '申请强制执行并完成回款', TIMESTAMP '2026-02-20 10:00:00'),
 ('lcs_005_5', 'tnt_demo', 'lc_005', 'CLOSED', TIMESTAMP '2026-03-20 10:00:00', '张维',
  '回款到账，案件结案', TIMESTAMP '2026-03-20 10:00:00');

INSERT INTO grc_legal_fee (id, tenant_id, case_id, fee_no, fee_type, amount, currency,
                           incurred_date, payee, status, paid_at, invoice_no, remark,
                           created_at, updated_at)
VALUES
 ('lfe_001', 'tnt_demo', 'lc_001', 'LF-2026-0001', 'AGENCY', 60000.00, 'CNY', DATE '2026-11-22',
  '金诚律师事务所', 'PAID', TIMESTAMP '2026-11-25 10:00:00', 'INV-2026-1108', '一审代理费',
  TIMESTAMP '2026-11-22 10:00:00', TIMESTAMP '2026-11-25 10:00:00'),
 ('lfe_002', 'tnt_demo', 'lc_001', 'LF-2026-0002', 'COURT', 12400.00, 'CNY', DATE '2026-11-22',
  '上海市浦东新区人民法院', 'PAID', TIMESTAMP '2026-11-22 16:00:00', 'FY-2026-1101', '案件受理费',
  TIMESTAMP '2026-11-22 16:00:00', TIMESTAMP '2026-11-22 16:00:00'),
 ('lfe_003', 'tnt_demo', 'lc_002', 'LF-2026-0003', 'AGENCY', 45000.00, 'CNY', DATE '2026-10-18',
  '恒信律师事务所', 'PAID', TIMESTAMP '2026-10-20 10:00:00', 'INV-2026-1009', '一审代理费',
  TIMESTAMP '2026-10-18 10:00:00', TIMESTAMP '2026-10-20 10:00:00'),
 ('lfe_004', 'tnt_demo', 'lc_002', 'LF-2026-0004', 'PRESERVATION', 8000.00, 'CNY',
  DATE '2026-10-20', '中国平安财产保险', 'PENDING', NULL, NULL, '财产保全担保费待付',
  TIMESTAMP '2026-10-20 10:00:00', TIMESTAMP '2026-10-20 10:00:00'),
 ('lfe_005', 'tnt_demo', 'lc_003', 'LF-2026-0005', 'AGENCY', 25000.00, 'CNY', DATE '2026-08-12',
  '金诚律师事务所', 'PAID', TIMESTAMP '2026-08-15 10:00:00', 'INV-2026-0806', '仲裁代理费',
  TIMESTAMP '2026-08-12 10:00:00', TIMESTAMP '2026-08-15 10:00:00'),
 ('lfe_006', 'tnt_demo', 'lc_004', 'LF-2026-0006', 'AGENCY', 52000.00, 'CNY', DATE '2026-06-05',
  '恒信律师事务所', 'PAID', TIMESTAMP '2026-06-08 10:00:00', 'INV-2026-0603', '一审与执行代理费',
  TIMESTAMP '2026-06-05 10:00:00', TIMESTAMP '2026-06-08 10:00:00'),
 ('lfe_007', 'tnt_demo', 'lc_005', 'LF-2025-0007', 'AGENCY', 68000.00, 'CNY', DATE '2025-09-05',
  '金诚律师事务所', 'PAID', TIMESTAMP '2025-09-08 10:00:00', 'INV-2025-0902', '一审代理费',
  TIMESTAMP '2025-09-05 10:00:00', TIMESTAMP '2025-09-08 10:00:00'),
 ('lfe_008', 'tnt_demo', 'lc_005', 'LF-2026-0008', 'SUCCESS', 36000.00, 'CNY', DATE '2026-03-25',
  '金诚律师事务所', 'PENDING', NULL, NULL, '按回款 6% 计提风险代理费',
  TIMESTAMP '2026-03-25 10:00:00', TIMESTAMP '2026-03-25 10:00:00');

INSERT INTO grc_legal_recovery (id, tenant_id, case_id, recovery_no, amount, currency,
                                received_date, payer, method, remark, created_at)
VALUES
 ('lre_001', 'tnt_demo', 'lc_004', 'LR-2026-0001', 200000.00, 'CNY', DATE '2026-11-30',
  '上海张江科技园区管理有限公司', 'BANK', '执行阶段首笔回款', TIMESTAMP '2026-11-30 10:00:00'),
 ('lre_002', 'tnt_demo', 'lc_005', 'LR-2026-0002', 600000.00, 'CNY', DATE '2026-03-18',
  '某科技工作室', 'BANK', '判决赔偿款全额到账', TIMESTAMP '2026-03-18 10:00:00');

INSERT INTO grc_legal_consultation (id, tenant_id, ticket_no, subject, category, priority,
                                    status, requester_id, requester_name, department_name,
                                    question, assignee_id, assignee_name, answer, answered_at,
                                    closed_at, created_at, updated_at)
VALUES
 ('lq_001', 'tnt_demo', 'LC-2026-0001', '年度框架合同违约金上限咨询', 'CONTRACT', 'MEDIUM',
  'OPEN', 'u_tadmin', '租户管理员', '销售中心',
  '客户要求将违约金上限提高至合同总额的 50%，是否符合公司标准？', 'lw_zhangwei', '张维',
  NULL, NULL, NULL, TIMESTAMP '2026-12-16 10:00:00', TIMESTAMP '2026-12-16 10:00:00'),
 ('lq_002', 'tnt_demo', 'LC-2026-0002', '竞业限制补偿标准咨询', 'LABOR', 'HIGH',
  'ANSWERED', 'u_tadmin', '租户管理员', '人力资源部',
  '上海地区竞业限制补偿金最低标准及支付方式？', 'lw_limu', '李慕',
  '建议按月支付不低于离职前十二个月平均工资的 30%，并按月留存支付凭证。',
  TIMESTAMP '2026-12-10 15:00:00', NULL,
  TIMESTAMP '2026-12-09 09:00:00', TIMESTAMP '2026-12-10 15:00:00'),
 ('lq_003', 'tnt_demo', 'LC-2026-0003', '商标近似检索与注册建议', 'IP', 'LOW',
  'CLOSED', 'u_tadmin', '租户管理员', '品牌部',
  '拟注册「丰麟云枢」第 42 类商标，是否存在近似风险？', 'lw_zhangwei', '张维',
  '已完成近似检索，建议同时注册第 9 类与第 42 类，并保留使用证据。',
  TIMESTAMP '2026-11-18 11:00:00', TIMESTAMP '2026-11-20 09:00:00',
  TIMESTAMP '2026-11-17 09:00:00', TIMESTAMP '2026-11-20 09:00:00');

INSERT INTO grc_legal_ip_asset (id, tenant_id, ip_no, ip_type, name, applicant, owner_dept,
                                status, apply_date, grant_date, expiry_date, remark,
                                created_at, updated_at)
VALUES
 ('lip_001', 'tnt_demo', 'TM-2026-0001', 'TRADEMARK', '丰麟云枢（第 42 类）', '丰麟云创科技有限公司',
  '品牌部', 'REGISTERED', DATE '2025-03-01', DATE '2026-09-01', DATE '2036-09-01',
  '核心品牌商标，已注册', TIMESTAMP '2025-03-01 09:00:00', TIMESTAMP '2026-09-01 09:00:00'),
 ('lip_002', 'tnt_demo', 'TM-2026-0002', 'TRADEMARK', 'FL-CLOUD（第 9 类）', '丰麟云创科技有限公司',
  '品牌部', 'EXPIRING', DATE '2016-12-20', DATE '2017-12-20', DATE '2026-12-20',
  '临近到期，需尽快办理续展', TIMESTAMP '2016-12-20 09:00:00', TIMESTAMP '2026-06-01 09:00:00'),
 ('lip_003', 'tnt_demo', 'PT-2026-0003', 'PATENT', '多租户数据隔离方法及装置', '丰麟云创科技有限公司',
  '研发中心', 'APPLYING', DATE '2026-06-15', NULL, NULL,
  '发明专利实审阶段', TIMESTAMP '2026-06-15 09:00:00', TIMESTAMP '2026-11-01 09:00:00'),
 ('lip_004', 'tnt_demo', 'CP-2026-0004', 'SOFTWARE_COPYRIGHT', '丰麟云枢企业综合管理平台 V1.0',
  '丰麟云创科技有限公司', '研发中心', 'REGISTERED', DATE '2025-08-01', DATE '2025-09-20', NULL,
  '已取得软件著作权登记证书', TIMESTAMP '2025-08-01 09:00:00', TIMESTAMP '2025-09-20 09:00:00');

INSERT INTO grc_legal_risk (id, tenant_id, risk_no, title, category, level, probability, impact,
                            status, owner_id, owner_name, department_name, due_date, mitigation,
                            source, related_case_id, created_at, updated_at)
VALUES
 ('lrg_001', 'tnt_demo', 'LRK-2026-0001', '大额应收账款诉讼回款不确定', 'LITIGATION', 'HIGH',
  'HIGH', 'HIGH', 'MITIGATING', 'u_tadmin', '租户管理员', '销售中心', DATE '2027-03-31',
  '已起诉并申请财产保全，按月跟踪执行进度', 'CASE', 'lc_001',
  TIMESTAMP '2026-11-20 09:00:00', TIMESTAMP '2026-12-01 09:00:00'),
 ('lrg_002', 'tnt_demo', 'LRK-2026-0002', '核心商标临近到期未续展', 'IP', 'MEDIUM', 'MEDIUM',
  'HIGH', 'OPEN', 'u_tadmin', '租户管理员', '品牌部', DATE '2026-12-20',
  '委托代理机构办理第 9 类商标续展', 'OTHER', NULL,
  TIMESTAMP '2026-06-01 09:00:00', TIMESTAMP '2026-12-01 09:00:00'),
 ('lrg_003', 'tnt_demo', 'LRK-2026-0003', '供应商合同质量条款约定不足', 'CONTRACT', 'LOW',
  'LOW', 'MEDIUM', 'CLOSED', 'u_tadmin', '租户管理员', '采购中心', DATE '2026-09-30',
  '已更新采购合同模板，补充来料检验与质量责任条款', 'CONTRACT', NULL,
  TIMESTAMP '2026-05-10 09:00:00', TIMESTAMP '2026-09-30 17:00:00');

INSERT INTO grc_audit_risk (id, tenant_id, risk_no, name, category, likelihood, impact, score,
                            level, response, owner_name, department_name, status, remark,
                            created_at, updated_at)
VALUES
 ('ar_001', 'tnt_demo', 'AR-2026-0001', '采购付款审批越权风险', 'OPERATIONAL', 4, 5, 20,
  'CRITICAL', 'MITIGATE', '租户管理员', '采购中心', 'OPEN', '付款审批与执行未完全分离',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ar_002', 'tnt_demo', 'AR-2026-0002', '收入确认跨期风险', 'FINANCIAL', 3, 4, 12,
  'HIGH', 'MITIGATE', '租户管理员', '财务部', 'MONITORING', '验收单与收入确认时点需匹配',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ar_003', 'tnt_demo', 'AR-2026-0003', '数据权限配置错误风险', 'IT', 2, 3, 6,
  'MEDIUM', 'MITIGATE', '租户管理员', '研发中心', 'OPEN', '定期复核角色权限矩阵',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ar_004', 'tnt_demo', 'AR-2026-0004', '印章使用登记不规范风险', 'COMPLIANCE', 1, 4, 4,
  'LOW', 'ACCEPT', '租户管理员', '行政部', 'CLOSED', '已上线用印登记台账',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-09-30 09:00:00');

INSERT INTO grc_audit_process (id, tenant_id, code, name, domain, owner_name, department_name,
                               status, description, created_at, updated_at)
VALUES
 ('ap_p2p', 'tnt_demo', 'P2P', '采购到付款流程', 'PROCUREMENT', '租户管理员', '采购中心',
  'ACTIVE', '从采购申请、订单、验收到付款的端到端控制流程',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('ap_o2c', 'tnt_demo', 'O2C', '销售到收款流程', 'SALES', '租户管理员', '销售中心',
  'ACTIVE', '从报价、合同、交付验收到回款的端到端控制流程',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00');

INSERT INTO grc_audit_control_point (id, tenant_id, process_id, code, name, control_type,
                                     frequency, key_control, test_method, owner_name, status,
                                     created_at, updated_at)
VALUES
 ('acp_001', 'tnt_demo', 'ap_p2p', 'P2P-01', '采购订单审批控制', 'PREVENTIVE', 'PER_TRANSACTION',
  TRUE, '抽取 30 笔采购订单，核对审批层级与授权额度', '采购中心', 'ACTIVE',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('acp_002', 'tnt_demo', 'ap_p2p', 'P2P-02', '到货验收与入库核对', 'DETECTIVE', 'PER_TRANSACTION',
  TRUE, '抽取 20 笔入库单，比对订单、送货单与验收单三单一致', '仓储部', 'ACTIVE',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('acp_003', 'tnt_demo', 'ap_p2p', 'P2P-03', '供应商付款审批与执行分离', 'PREVENTIVE', 'PER_TRANSACTION',
  TRUE, '检查付款申请的制单人与审批人是否为同一人', '财务部', 'ACTIVE',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('acp_004', 'tnt_demo', 'ap_o2c', 'O2C-01', '销售合同法务会签', 'PREVENTIVE', 'PER_TRANSACTION',
  TRUE, '抽取 15 份销售合同，核对法务会签记录', '法务部', 'ACTIVE',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00'),
 ('acp_005', 'tnt_demo', 'ap_o2c', 'O2C-02', '收入确认与验收单匹配', 'DETECTIVE', 'MONTHLY',
  TRUE, '按月抽取收入凭证，核对验收单与确认时点', '财务部', 'ACTIVE',
  TIMESTAMP '2026-01-05 09:00:00', TIMESTAMP '2026-01-05 09:00:00');

INSERT INTO grc_audit_plan (id, tenant_id, plan_no, name, plan_year, plan_type, scope,
                            start_date, end_date, status, owner_name, approved_at, remark,
                            created_at, updated_at)
VALUES
 ('apl_2026', 'tnt_demo', 'APL-2026-0001', '2026 年度内控审计计划', 2026, 'ANNUAL',
  '覆盖采购到付款、销售到收款两大核心流程', DATE '2026-01-10', DATE '2026-12-31',
  'IN_PROGRESS', '租户管理员', TIMESTAMP '2026-01-08 10:00:00', '年度常规内控审计',
  TIMESTAMP '2026-01-06 09:00:00', TIMESTAMP '2026-02-01 09:00:00'),
 ('apl_sp_2026', 'tnt_demo', 'APL-2026-0002', '2026 采购合规专项审计计划', 2026, 'SPECIAL',
  '聚焦大额采购比价与供应商准入', DATE '2027-01-05', DATE '2027-02-28',
  'DRAFT', '租户管理员', NULL, '待审批后启动',
  TIMESTAMP '2026-12-10 09:00:00', TIMESTAMP '2026-12-10 09:00:00');

INSERT INTO grc_audit_project (id, tenant_id, project_no, plan_id, name, audit_type, objective,
                               risk_level, start_date, end_date, lead_auditor, department_name,
                               status, closed_at, created_at, updated_at)
VALUES
 ('apr_001', 'tnt_demo', 'AP-2026-0001', 'apl_2026', '采购到付款流程合规审计', 'COMPLIANCE',
  '评估采购审批、验收与付款控制的 design 与执行有效性', 'HIGH',
  DATE '2026-03-01', DATE '2026-12-20', '审计经理 赵敏', '审计部', 'REPORTING', NULL,
  TIMESTAMP '2026-02-01 09:00:00', TIMESTAMP '2026-11-25 09:00:00'),
 ('apr_002', 'tnt_demo', 'AP-2026-0002', 'apl_2026', '收入确认专项审计', 'FINANCIAL',
  '核查收入确认时点与验收单匹配情况', 'MEDIUM',
  DATE '2026-12-01', DATE '2027-01-31', '审计经理 钱磊', '审计部', 'PLANNED', NULL,
  TIMESTAMP '2026-11-20 09:00:00', TIMESTAMP '2026-11-20 09:00:00');

INSERT INTO grc_audit_workpaper (id, tenant_id, project_id, workpaper_no, title, procedure_desc,
                                 sample_size, conclusion, status, prepared_by, reviewed_by,
                                 submitted_at, reviewed_at, created_at, updated_at)
VALUES
 ('awp_001', 'tnt_demo', 'apr_001', 'WP-2026-0001', '采购订单审批抽样测试',
  '抽取 30 笔采购订单，核对审批层级与授权额度', 30, '28 笔合规，2 笔超授权额度审批',
  'REVIEWED', '审计员 孙倩', '审计经理 赵敏', TIMESTAMP '2026-10-20 10:00:00',
  TIMESTAMP '2026-10-22 10:00:00', TIMESTAMP '2026-10-10 09:00:00',
  TIMESTAMP '2026-10-22 10:00:00'),
 ('awp_002', 'tnt_demo', 'apr_001', 'WP-2026-0002', '付款审批职责分离测试',
  '检查付款申请制单人与审批人是否分离', 25, '发现 1 笔制单人与审批人相同',
  'REVIEWED', '审计员 孙倩', '审计经理 赵敏', TIMESTAMP '2026-10-28 10:00:00',
  TIMESTAMP '2026-10-30 10:00:00', TIMESTAMP '2026-10-15 09:00:00',
  TIMESTAMP '2026-10-30 10:00:00'),
 ('awp_003', 'tnt_demo', 'apr_001', 'WP-2026-0003', '到货验收三单一致性测试',
  '抽取 20 笔入库单，比对订单、送货单与验收单', 20, '三单一致率 95%，待复核',
  'SUBMITTED', '审计员 周航', NULL, TIMESTAMP '2026-11-10 10:00:00', NULL,
  TIMESTAMP '2026-10-25 09:00:00', TIMESTAMP '2026-11-10 10:00:00');

INSERT INTO grc_audit_finding (id, tenant_id, project_id, project_no, finding_no, title,
                               description, severity, category, responsible_dept,
                               responsible_person, status, due_date, raised_by, raised_at,
                               closed_at, created_at, updated_at)
VALUES
 ('af_001', 'tnt_demo', 'apr_001', 'AP-2026-0001', 'AF-2026-0001', '2 笔采购订单超授权额度审批',
  '抽样发现 2 笔采购订单金额超过部门授权额度，仍由部门经理直接审批。', 'HIGH',
  'CONTROL_OPERATION', '采购中心', '采购经理 吴强', 'CLOSED', DATE '2026-11-30',
  '审计经理 赵敏', TIMESTAMP '2026-10-22 10:00:00', TIMESTAMP '2026-12-10 10:00:00',
  TIMESTAMP '2026-10-22 10:00:00', TIMESTAMP '2026-12-10 10:00:00'),
 ('af_002', 'tnt_demo', 'apr_001', 'AP-2026-0001', 'AF-2026-0002', '付款制单人与审批人未分离',
  '发现 1 笔付款申请由同一人完成制单与审批，违反职责分离要求。', 'MEDIUM',
  'CONTROL_DESIGN', '财务部', '财务主管 郑洁', 'RECTIFYING', DATE '2026-12-31',
  '审计经理 赵敏', TIMESTAMP '2026-10-30 10:00:00', NULL,
  TIMESTAMP '2026-10-30 10:00:00', TIMESTAMP '2026-12-05 09:00:00'),
 ('af_003', 'tnt_demo', 'apr_001', 'AP-2026-0001', 'AF-2026-0003', '到货验收单缺失批次信息',
  '部分入库单未记录物料批次，影响质量追溯与供应商索赔。', 'HIGH',
  'COMPLIANCE', '仓储部', '仓储主管 何斌', 'OPEN', DATE '2027-01-31',
  '审计经理 赵敏', TIMESTAMP '2026-12-05 10:00:00', NULL,
  TIMESTAMP '2026-12-05 10:00:00', TIMESTAMP '2026-12-05 10:00:00');

INSERT INTO grc_audit_rectification (id, tenant_id, finding_id, action, owner_name, due_date,
                                     status, evidence, submitted_at, verified_at, verified_by,
                                     remark, created_at, updated_at)
VALUES
 ('arc_001', 'tnt_demo', 'af_001', '超授权采购订单补办法务与财务会签，并调整审批矩阵',
  '采购经理 吴强', DATE '2026-11-30', 'VERIFIED', '已补签会签单 2 份，审批矩阵已更新',
  TIMESTAMP '2026-12-05 10:00:00', TIMESTAMP '2026-12-10 10:00:00', '审计经理 赵敏',
  '整改验证通过', TIMESTAMP '2026-10-25 09:00:00', TIMESTAMP '2026-12-10 10:00:00'),
 ('arc_002', 'tnt_demo', 'af_002', '在系统中启用制单人与审批人一致性校验',
  '财务主管 郑洁', DATE '2026-12-31', 'SUBMITTED', '已完成配置并提交上线验证单',
  TIMESTAMP '2026-12-12 10:00:00', NULL, NULL, '等待审计验证',
  TIMESTAMP '2026-11-01 09:00:00', TIMESTAMP '2026-12-12 10:00:00'),
 ('arc_003', 'tnt_demo', 'af_003', '入库单增加物料批次必填校验并回溯补录',
  '仓储主管 何斌', DATE '2027-01-31', 'PENDING', NULL, NULL, NULL, NULL,
  '计划 2027-01 完成', TIMESTAMP '2026-12-06 09:00:00', TIMESTAMP '2026-12-06 09:00:00');

INSERT INTO grc_audit_report (id, tenant_id, report_no, channel, category, anonymous,
                              reporter_code, content, status, received_at, closed_at,
                              created_at, updated_at)
VALUES
 ('awb_001', 'tnt_demo', 'WB-2026-0001', 'HOTLINE', 'BRIBERY', TRUE, 'ANON-2026-0001',
  '举报某供应商在年度招标中存在围标行为，涉及采购人员。', 'RECEIVED',
  TIMESTAMP '2026-12-12 09:00:00', NULL,
  TIMESTAMP '2026-12-12 09:00:00', TIMESTAMP '2026-12-12 09:00:00'),
 ('awb_002', 'tnt_demo', 'WB-2026-0002', 'EMAIL', 'CONFLICT_OF_INTEREST', TRUE, 'ANON-2026-0002',
  '举报某部门经理亲属持有供应商股份，存在利益冲突。', 'CLOSED',
  TIMESTAMP '2026-10-08 09:00:00', TIMESTAMP '2026-11-28 17:00:00',
  TIMESTAMP '2026-10-08 09:00:00', TIMESTAMP '2026-11-28 17:00:00');

INSERT INTO grc_audit_investigation (id, tenant_id, report_id, investigation_no,
                                     lead_investigator, team_members, start_date, conclusion,
                                     status, closed_at, created_at, updated_at)
VALUES
 ('aiv_001', 'tnt_demo', 'awb_002', 'IV-2026-0001', '审计经理 赵敏', '审计部/人力资源部',
  DATE '2026-10-10', '经核查未发现利益输送，已要求当事人回避相关采购决策。',
  'CLOSED', TIMESTAMP '2026-11-28 17:00:00', TIMESTAMP '2026-10-10 09:00:00',
  TIMESTAMP '2026-11-28 17:00:00');
