-- 垂直业务对象注册（P46 缺口补齐）：cln 患者/挂号、edu 学生/班级、scm 运单、crm POS 订单。
-- 此前这 6 类对象不在 search_index_def 中，索引事件被消费端以「对象类型未注册」丢弃，
-- 导致统一搜索与联想对垂直单元零命中。本迁移只做配置登记（无需改代码），unit_code 与
-- 网关权益单元一致，四层 ACL 的第一层（租户）/第二层（单元）据此生效；
-- permission_code 由各域索引投影事件携带，对应第三层（数据范围）与第四层（权限码）。
-- 回滚：DELETE FROM search_index_def WHERE object_type IN (...); 仅测试/新库使用。

INSERT INTO search_index_def (object_type, index_family, app_id, unit_code,
                              field_template_json, filterable_fields, card_template_json,
                              default_sort, status, updated_at) VALUES
 ('cln.patient', 'master', 'fl-cln-patient', 'CLN-V01',
  '{"title":"name","summary":"patientNo","body":"allergySummary"}',
  'status,ownerId,orgId,tags,unitCode',
  '{"icon":"user","fields":["patientNo","gender","insuranceType"]}', 'UPDATED_DESC', 'ACTIVE', TIMESTAMP '2026-12-21 00:00:00'),
 ('cln.registration', 'doc', 'fl-cln-registration', 'CLN-V02a',
  '{"title":"registrationNo","summary":"patientName","body":"departmentName"}',
  'status,ownerId,orgId,tags,dateFrom,dateTo,unitCode',
  '{"icon":"calendar","fields":["patientName","visitDate","doctorName","status"]}', 'UPDATED_DESC', 'ACTIVE', TIMESTAMP '2026-12-21 00:00:00'),
 ('edu.student', 'master', 'fl-edu-student', 'EDU-STU',
  '{"title":"name","summary":"studentNo","body":"majorName"}',
  'status,ownerId,orgId,tags,unitCode',
  '{"icon":"user","fields":["studentNo","majorName","grade","status"]}', 'UPDATED_DESC', 'ACTIVE', TIMESTAMP '2026-12-21 00:00:00'),
 ('edu.class', 'master', 'fl-edu-academic', 'EDU-ACA',
  '{"title":"className","summary":"classNo","body":"teacherName"}',
  'status,ownerId,orgId,tags,unitCode',
  '{"icon":"org","fields":["classNo","term","teacherName","studentCount"]}', 'UPDATED_DESC', 'ACTIVE', TIMESTAMP '2026-12-21 00:00:00'),
 ('scm.waybill', 'doc', 'fl-scm-tms-order', 'SCM-TMS-01',
  '{"title":"orderNo","summary":"customerName","body":"routeText"}',
  'status,ownerId,orgId,tags,dateFrom,dateTo,amountMin,amountMax,unitCode',
  '{"icon":"truck","fields":["orderNo","customerName","originCity","destCity","status"]}', 'UPDATED_DESC', 'ACTIVE', TIMESTAMP '2026-12-21 00:00:00'),
 ('crm.pos_order', 'doc', 'fl-crm-pos', 'CRM-V01',
  '{"title":"orderNo","summary":"storeName","body":"memberName"}',
  'status,ownerId,orgId,tags,dateFrom,dateTo,amountMin,amountMax,unitCode',
  '{"icon":"receipt","fields":["orderNo","storeName","totalAmount","status"]}', 'UPDATED_DESC', 'ACTIVE', TIMESTAMP '2026-12-21 00:00:00');
