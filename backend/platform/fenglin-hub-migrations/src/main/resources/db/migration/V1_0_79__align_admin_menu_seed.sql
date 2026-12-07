-- B4：补齐管理端菜单父节点，并按 UIUX 26 页清单（A-01 ~ A-26）对齐路径。
-- 原种子仅 5 条子菜单，parent_code 指向未创建的父节点，路径与页面清单不一致。

SET search_path TO fenglin_hub, public;

-- 1. 父节点（幂等：已存在则修正名称、图标与排序）
INSERT INTO hub_menu (id, code, name, client_type, path, component, parent_code, icon, sort, visible, permission_code, deleted)
VALUES
    (8250, 'hub.platform', '平台入口', 'ADMIN', NULL, NULL, NULL, 'Grid', 5, 1, NULL, 0),
    (8251, 'hub.tenant', '租户中台', 'ADMIN', NULL, NULL, NULL, 'OfficeBuilding', 10, 1, NULL, 0),
    (8252, 'hub.iam', '身份与权限', 'ADMIN', NULL, NULL, NULL, 'User', 20, 1, NULL, 0),
    (8253, 'hub.workflow', '工作流中台', 'ADMIN', NULL, NULL, NULL, 'Share', 30, 1, NULL, 0),
    (8254, 'hub.message', '消息中台', 'ADMIN', NULL, NULL, NULL, 'Bell', 40, 1, NULL, 0),
    (8255, 'hub.file', '文件中台', 'ADMIN', NULL, NULL, NULL, 'Folder', 50, 1, NULL, 0),
    (8256, 'hub.audit', '审计中台', 'ADMIN', NULL, NULL, NULL, 'Document', 60, 1, NULL, 0),
    (8257, 'hub.search', '搜索中台', 'ADMIN', NULL, NULL, NULL, 'Search', 70, 1, NULL, 0),
    (8258, 'hub.openapi', '开放能力', 'ADMIN', NULL, NULL, NULL, 'Connection', 80, 1, NULL, 0),
    (8259, 'hub.gateway', '网关', 'ADMIN', NULL, NULL, NULL, 'Guide', 85, 1, NULL, 0),
    (8260, 'hub.report', '报表中台', 'ADMIN', NULL, NULL, NULL, 'DataAnalysis', 90, 1, NULL, 0),
    (8261, 'hub.lowcode', '低代码中台', 'ADMIN', NULL, NULL, NULL, 'Grid', 100, 1, NULL, 0),
    (8262, 'hub.ai', 'AI 中台', 'ADMIN', NULL, NULL, NULL, 'Cpu', 110, 1, NULL, 0)
ON CONFLICT (code) DO UPDATE
SET name = EXCLUDED.name, parent_code = EXCLUDED.parent_code, icon = EXCLUDED.icon,
    sort = EXCLUDED.sort, visible = 1, deleted = 0;

-- 2. 原 5 条子菜单归位到父节点并对齐 26 页路由
UPDATE hub_menu SET path = '/admin/platform/tenants', component = 'tenant/list/index',
       parent_code = 'hub.tenant', icon = 'OfficeBuilding', sort = 110,
       permission_code = 'platform:tenant:switch', visible = 1, deleted = 0
 WHERE code = 'hub.tenant.list';
UPDATE hub_menu SET path = '/admin/tenant/iam/users', component = 'iam/users/index',
       parent_code = 'hub.iam', icon = 'User', sort = 210,
       permission_code = 'hub:iam:user:read', visible = 1, deleted = 0
 WHERE code = 'hub.iam.user';
UPDATE hub_menu SET path = '/admin/tenant/iam/roles', component = 'iam/roles/index',
       parent_code = 'hub.iam', icon = 'Lock', sort = 220,
       permission_code = 'hub:iam:role:read', visible = 1, deleted = 0
 WHERE code = 'hub.iam.role';
UPDATE hub_menu SET path = '/admin/platform/audit/logs', component = 'audit/logs/index',
       parent_code = 'hub.audit', icon = 'Document', sort = 610,
       permission_code = 'hub:audit:read', visible = 1, deleted = 0
 WHERE code = 'hub.audit.log';
UPDATE hub_menu SET path = '/admin/platform/gateway/routes', component = 'gateway/routes/index',
       parent_code = 'hub.gateway', icon = 'Guide', sort = 850,
       permission_code = 'hub:gw:route:read', visible = 1, deleted = 0
 WHERE code = 'hub.gateway.route';

-- 3. 补齐 26 页清单中缺失的菜单（已存在的 5 条不重复插入）
INSERT INTO hub_menu (id, code, name, client_type, path, component, parent_code, icon, sort, visible, permission_code, deleted)
VALUES
    (8301, 'hub.page.login', '管理端登录', 'ADMIN', '/admin/login', 'login/index', 'hub.platform', 'User', 1, 1, NULL, 0),
    (8302, 'hub.page.overview', '运营概览', 'ADMIN', '/admin/dashboard', 'overview/index', 'hub.platform', 'Odometer', 100, 1, NULL, 0),
    (8304, 'hub.page.tenant.create', '租户开通', 'ADMIN', '/admin/platform/tenants/new', 'tenant/create/index', 'hub.tenant', 'Plus', 111, 1, 'platform:tenant:switch', 0),
    (8305, 'hub.page.tenant.detail', '租户详情', 'ADMIN', '/admin/platform/tenants/:id', 'tenant/detail/index', 'hub.tenant', 'InfoFilled', 112, 1, 'platform:tenant:switch', 0),
    (8306, 'hub.page.packages', '套餐管理', 'ADMIN', '/admin/platform/packages', 'tenant/packages/index', 'hub.tenant', 'Tickets', 113, 1, 'platform:tenant:switch', 0),
    (8307, 'hub.page.billing', '订阅与账单', 'ADMIN', '/admin/platform/billing', 'tenant/billing/index', 'hub.tenant', 'Money', 114, 1, 'platform:tenant:switch', 0),
    (8308, 'hub.page.metering', '计量与配额', 'ADMIN', '/admin/platform/metering', 'tenant/metering/index', 'hub.tenant', 'DataAnalysis', 115, 1, 'platform:tenant:switch', 0),
    (8309, 'hub.page.iam.orgs', '组织管理', 'ADMIN', '/admin/tenant/iam/orgs', 'iam/orgs/index', 'hub.iam', 'OfficeBuilding', 200, 1, 'hub:iam:user:read', 0),
    (8311, 'hub.page.iam.positions', '岗位管理', 'ADMIN', '/admin/tenant/iam/positions', 'iam/positions/index', 'hub.iam', 'Suitcase', 211, 1, 'hub:iam:user:read', 0),
    (8313, 'hub.page.iam.data-scopes', '数据权限', 'ADMIN', '/admin/tenant/iam/data-scopes', 'iam/data-scopes/index', 'hub.iam', 'Filter', 221, 1, 'hub:iam:role:read', 0),
    (8314, 'hub.page.iam.field-permissions', '字段权限', 'ADMIN', '/admin/tenant/iam/field-permissions', 'iam/field-permissions/index', 'hub.iam', 'View', 222, 1, 'hub:iam:role:read', 0),
    (8315, 'hub.page.iam.reviews', '账号复核', 'ADMIN', '/admin/platform/iam/reviews', 'iam/reviews/index', 'hub.iam', 'Finished', 230, 1, 'hub:iam:user:read', 0),
    (8316, 'hub.page.workflow.definitions', '流程定义', 'ADMIN', '/admin/tenant/workflow/definitions', 'workflow/definitions/index', 'hub.workflow', 'Share', 300, 1, 'tenant:workflow:def:manage', 0),
    (8317, 'hub.page.workflow.monitor', '流程监控', 'ADMIN', '/admin/tenant/workflow/monitor', 'workflow/monitor/index', 'hub.workflow', 'Monitor', 301, 1, 'tenant:workflow:def:manage', 0),
    (8318, 'hub.page.message.templates', '消息模板', 'ADMIN', '/admin/tenant/message/templates', 'message/templates/index', 'hub.message', 'Bell', 400, 1, 'tenant:message:template:manage', 0),
    (8319, 'hub.page.file.policies', '文件策略', 'ADMIN', '/admin/tenant/file/policies', 'file/policies/index', 'hub.file', 'Folder', 500, 1, 'tenant:file:policy:manage', 0),
    (8321, 'hub.page.audit.alerts', '审计告警', 'ADMIN', '/admin/platform/audit/alerts', 'audit/alerts/index', 'hub.audit', 'Warning', 611, 1, 'hub:audit:read', 0),
    (8322, 'hub.page.search.indexes', '索引治理', 'ADMIN', '/admin/platform/search/indexes', 'search/indexes/index', 'hub.search', 'Search', 700, 1, 'platform:search:index:manage', 0),
    (8323, 'hub.page.openapi.apps', '开放平台', 'ADMIN', '/admin/platform/openapi/apps', 'openapi/apps/index', 'hub.openapi', 'Connection', 800, 1, 'platform:openapi:calllog:view', 0),
    (8324, 'hub.page.report.metrics', '指标中心', 'ADMIN', '/admin/tenant/report/metrics', 'report/metrics/index', 'hub.report', 'DataAnalysis', 900, 1, 'tenant:report:metric:manage', 0),
    (8325, 'hub.page.lowcode.design', '低代码设计器', 'ADMIN', '/admin/tenant/lowcode/apps/:id/design', 'lowcode/design/index', 'hub.lowcode', 'Grid', 1000, 1, 'tenant:lowcode:app:design', 0),
    (8326, 'hub.page.ai', 'AI 配置', 'ADMIN', '/admin/platform/ai', 'ai/config/index', 'hub.ai', 'Cpu', 1100, 1, 'platform:ai:model:manage', 0)
ON CONFLICT (code) DO UPDATE
SET name = EXCLUDED.name, path = EXCLUDED.path, component = EXCLUDED.component,
    parent_code = EXCLUDED.parent_code, icon = EXCLUDED.icon, sort = EXCLUDED.sort,
    permission_code = EXCLUDED.permission_code, visible = 1, deleted = 0;

-- 4. 一致性兜底：任何父节点不存在的菜单挂回平台入口，避免动态菜单断链
UPDATE hub_menu child
SET parent_code = 'hub.platform'
WHERE child.client_type = 'ADMIN' AND child.deleted = 0
  AND child.parent_code IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM hub_menu parent
                  WHERE parent.code = child.parent_code AND parent.deleted = 0);
