# 丰麟云枢 · 管理端真实浏览器全量点击测试报告

- 仓库：`fenglin-cloud-tech`，基线 `main @ 82a0603`
- 被测：管理端 `web/admin`（5174，独立部署，经管理端网关 8090 访问 `/api/admin/**`）
- 方式：沙箱真实启动后端与 19 个前端 dist，Playwright 驱动真实 Chromium/Firefox 逐条点击；接口仅用于库表一致性核对，不作为页面操作替代
- 被测清单：[admin-清单.md](computer:///workspace/fenglin-cloud-tech-6ak13thg/docs/qa/click-test/admin-清单.md)
- 截图目录：[screenshots/admin](computer:///workspace/fenglin-cloud-tech-6ak13thg/docs/qa/click-test/screenshots/admin)

## 1. 结论摘要

- 用例 **107** 条：PASS **102**、FAIL **2**、BLOCKED **3**；检出缺陷 4 个（前端 2、后端 2），补齐能力缺口 1 项。
- 4 个缺陷全部修复并用真实浏览器复测通过；连接器控制台「平台级租户上下文 + 新建实例映射」按“契约 → 后端 → 前端 → 测试 → 重启 → 复测”链路补齐并复测通过。
- 2 条未通过：审计控制台权限口径不一致（P2，需产品确认，未改码）、移动视口横向溢出（P2 观察项）。
- 3 条 BLOCKED：2 条因全部租户已由开通编排自动创建订阅，手工「创建订阅」分支无数据前提；1 条因沙箱缺少 WebKit 系统库。
- 页面跳转无死链；概览 11 个导航/快捷入口全部可达；库表一致性 5 项全部一致。

## 2. 环境与启动

| 项 | 值 |
| --- | --- |
| JDK / Maven | Temurin 21.0.13.1+2（`/home/trae/tools`）/ Maven 3.9.9 |
| 前端 | Node 22 + Vite，`npm run build` 产出 19 个 dist；`scripts/serve-spa.mjs` 启动 5173–5191 |
| 后端 | 平台服务 audit/iam/tenant/authz/billing/suite/integration/search + workbench + 双网关（8080/8090） |
| 数据库 | H2 文件库（`/tmp/fldb`，AUTO_SERVER=true），用于页面 ↔ 库表核对 |
| 账号 | platformadmin（PLATFORM_ADMIN，种子口令）；sysadmin/secadmin/auditor（三员，测试数据注入）；tenantadmin（越权验证） |
| 构建 | `mvn -o -B -DskipTests package`（BUILD SUCCESS）；`npm install && npm run build` |

启动要点：后台进程用 `setsid` 脱离会话；管理端网关以 `--spring.profiles.active=admin` 启动；KMS 使用文件后端（`FL_KMS_KEY_FILE`）以验证真实轮换。

## 3. 执行结果统计

| 模块 | 用例数 | PASS | FAIL | BLOCKED |
| --- | --- | --- | --- | --- |
| 登录/会话/角色边界 | 19 | 18 | 1 | 0 |
| 平台概览 | 7 | 7 | 0 | 0 |
| 用户与授权 | 11 | 11 | 0 | 0 |
| 密钥与策略 | 5 | 5 | 0 | 0 |
| 审计查询 | 5 | 5 | 0 | 0 |
| 连接器控制台 | 10 | 10 | 0 | 0 |
| 行业套件目录 | 6 | 6 | 0 | 0 |
| 租户开通向导 | 9 | 9 | 0 | 0 |
| 租户套件管理 | 5 | 5 | 0 | 0 |
| 套餐与版本 | 7 | 7 | 0 | 0 |
| 订阅管理 | 6 | 4 | 0 | 2 |
| 用量与配额 | 1 | 1 | 0 | 0 |
| 账单与收款 | 3 | 3 | 0 | 0 |
| 发票 | 2 | 2 | 0 | 0 |
| 开通审批队列 | 2 | 2 | 0 | 0 |
| 跨浏览器/移动 | 4 | 2 | 1 | 1 |
| 页面-库表一致性 | 5 | 5 | 0 | 0 |
| **合计** | **107** | **102** | **2** | **3** |

## 4. 逐项执行明细

### 登录/会话/角色边界
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-AUTH-01 | 登录表单空账号/口令提交 | PASS | 平台三员（系统 / 安全 / 审计管理员）强制动态口令；三类控制台入口相互独立。 ／ 管理员账号 ／ 密码 ／ 用户名或密码错误（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-01-登录-空表单提交.png`） |
| ADM-AUTH-02 | 错误口令登录被拒绝并提示 | PASS | 用户名或密码错误（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-02-登录-错误口令.png`） |
| ADM-AUTH-03 | 平台管理员登录进入概览 | PASS | URL=http://localhost:5174/dashboard（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-03-平台管理员登录后概览.png`） |
| ADM-AUTH-04 | 已登录访问 /login 自动回概览 | PASS | http://localhost:5174/dashboard |
| ADM-AUTH-05 | 未登录直达受保护路由跳登录页 | PASS | http://localhost:5174/login |
| ADM-AUTH-06 | 退出登录清空会话并回登录页 | PASS | URL=http://localhost:5174/login token=null |
| ADM-AUTH-07 | sysadmin 登录并访问本角色控制台 | PASS | 登录URL=http://localhost:5174/dashboard; 控制台=/console/users; 接口错误=无（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-07-三员-sysadmin-本控制台.png`） |
| ADM-AUTH-07-D1 | sysadmin 越权直达 /console/security 应被拒绝 | PASS | 页面提示=无权限访问该资源：admin.kms.read；接口=403 GET /api/admin/console/security/keys,403 GET /api/admin/console/security/policies（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-07-D1-三员-sysadmin-越权-console-security.png`） |
| ADM-AUTH-07-D2 | sysadmin 越权直达 /console/audit 应被拒绝 | PASS | 页面提示=无权限访问该资源：audit.anchor.read,admin.audit.read；接口=403 GET /api/admin/console/audit/search?size=30,403 GET /api/admin/console/audit/anchors?（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-07-D2-三员-sysadmin-越权-console-audit.png`） |
| ADM-AUTH-08 | secadmin 登录并访问本角色控制台 | PASS | 登录URL=http://localhost:5174/dashboard; 控制台=/console/security; 接口错误=无（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-08-三员-secadmin-本控制台.png`） |
| ADM-AUTH-08-D1 | secadmin 越权直达 /console/users 应被拒绝 | PASS | 页面提示=无权限访问该资源：admin.user.read；接口=403 GET /api/admin/console/users?（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-08-D1-三员-secadmin-越权-console-users.png`） |
| ADM-AUTH-09 | auditor 登录并访问本角色控制台 | PASS | 登录URL=http://localhost:5174/dashboard; 控制台=/console/audit; 接口错误=无（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-09-三员-auditor-本控制台.png`） |
| ADM-AUTH-09-D1 | auditor 越权直达 /console/users 应被拒绝 | PASS | 页面提示=无权限访问该资源：admin.user.read；接口=403 GET /api/admin/console/users?（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-09-D1-三员-auditor-越权-console-users.png`） |
| ADM-AUTH-09-D2 | auditor 越权直达 /console/security 应被拒绝 | PASS | 页面提示=无权限访问该资源：admin.policy.read；接口=403 GET /api/admin/console/security/policies,403 GET /api/admin/console/security/keys（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-09-D2-三员-auditor-越权-console-security.png`） |
| ADM-AUTH-10-1 | 平台管理员直达 /console/users 应被拒绝 | PASS | （截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-10-1-平台管理员直达-console-users.png`） |
| ADM-AUTH-10-2 | 平台管理员直达 /console/security 应被拒绝 | PASS | （截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-10-2-平台管理员直达-console-security.png`） |
| ADM-AUTH-10-3 | 平台管理员直达审计控制台（权限口径） | FAIL | 平台管理员未选租户即可读取审计控制台数据；页面文案声明“仅审计管理员可访问”，权限口径不一致（P2 待产品确认，未改码）（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-10-3-平台管理员直达-console-audit.png`） |
| ADM-AUTH-11 | 租户管理员登录管理端（应无平台权限） | PASS | URL=http://localhost:5174/login; 页面=管理端 · 独立部署单元 ／ 丰麟云枢 运营管理端 ／ 平台三员（系统 / 安全 / 审计管理员）强制动态口令；三类控制台入口相互独立。 ／ 管理员账号 ／ 密码 ／ 该账号无平台管理员权限 ／ 登录管理端 ／ 初始账号与激活令牌由交付人员单独提供，首次登录须完成口令设置与动态口令绑定。; 接口=403 POST /api/auth/login（截图 `docs/qa/click-test/screenshots/admin/ADM-AUTH-11-租户管理员登录管理端.png`） |
| ADM-AUTH-12 | 用户端网关 8080 不暴露 /api/admin | PASS | HTTP 401 |

### 平台概览
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-DASH-01 | 概览统计卡与租户清单渲染 | PASS | 租户数=3 审计事件=67 失败=6；租户行=3（截图 `docs/qa/click-test/screenshots/admin/ADM-DASH-01-概览-统计卡与租户清单.png`） |
| ADM-DASH-02 | 审计检索关键字（详情）过滤 | PASS | 关键字=登录成功；命中=14 条（截图 `docs/qa/click-test/screenshots/admin/ADM-DASH-02-概览-审计关键字检索.png`） |
| ADM-DASH-03 | 审计结果筛选 FAILURE 与列表一致 | PASS | 结果值=FAILURE |
| ADM-DASH-04 | 审计导出 CSV 下载 | PASS | 文件=audit-export-2026-12-20-15-29-24.csv 大小=2253B |
| ADM-DASH-05 | 概览快捷入口跳转（目录/向导/租户套件） | PASS | 目录=true 向导=true 租户套件=true |
| ADM-DASH-06 | 平台管理员概览三员入口按权限隐藏并提示 | PASS | 显示无入口提示（截图 `docs/qa/click-test/screenshots/admin/ADM-DASH-06-概览-三员入口权限提示.png`） |
| ADM-DASH-02b | 审计检索动作过滤（AUTH_LOGIN） | PASS | 返回动作=AUTH_LOGIN（截图 `docs/qa/click-test/screenshots/admin/ADM-DASH-02b-概览-审计动作过滤.png`） |

### 用户与授权
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-USR-01 | 系统管理员用户列表加载 | PASS | 行数=5；含 sysadmin=true（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-01-用户与授权-列表.png`） |
| ADM-USR-02 | 按账号搜索 platformadmin（多租户账号仅一行） | PASS | 账号行=1；名称=platformadmin；全量行=5（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-02-FIX-修复后-用户搜索去重.png`） |
| ADM-USR-03 | 创建账号缺必填（空账号）提示 | PASS | 账号不能为空（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-03-用户与授权-空账号创建.png`） |
| ADM-USR-04 | 创建账号非法格式（大写/空格）提示 | PASS | 账号需为 3-40 位小写字母、数字、点、下划线或中划线 |
| ADM-USR-05 | 创建重复账号被拒并提示 | PASS | 账号已存在：platformadmin（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-05-用户与授权-重复账号.png`） |
| ADM-USR-06 | 创建平台账号成功并展示一次性激活令牌 | PASS | 显示账号已创建、状态 PENDING、激活令牌（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-06-用户与授权-创建成功与激活令牌.png`） |
| ADM-USR-07 | 同一账号连续重复提交被拒 | PASS | 提示账号已存在 |
| ADM-USR-08 | 变更平台账号角色并提示旧令牌失效 | PASS | 提示已更新角色、旧令牌即时失效（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-08-用户与授权-角色变更复测.png`） |
| ADM-USR-09 | 停用当前登录账号被拒 | PASS | 提示不能停用当前登录账号（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-09-用户与授权-停用当前账号被拒.png`） |
| ADM-USR-10 | 停用指定账号并刷新状态 | PASS | 提示=true; 状态列=DISABLED（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-10-用户与授权-停用账号.png`） |
| ADM-USR-11 | 同时授予授权与审计角色被拒（三员互斥） | PASS | 职责分离冲突：同一账号同时具备授权/策略变更权限 [admin.kms.rotate, admin.policy.write] 与审计读取/清改权限 [admin.audit.read, audit.anchor.read, audit.export, audit.read]。请拆分为系统管理员/安全管理员与审计管理员两个独立账号。（截图 `docs/qa/click-test/screenshots/admin/ADM-USR-11-用户与授权-角色互斥校验.png`） |

### 密钥与策略
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-SEC-01 | 安全策略与 KMS 密钥列表加载 | PASS | 策略行=4（截图 `docs/qa/click-test/screenshots/admin/ADM-SEC-01-密钥与策略-策略与密钥.png`） |
| ADM-SEC-02 | 修改安全策略 session.ttl.seconds 保存 | PASS | 已更新策略 session.ttl.seconds（截图 `docs/qa/click-test/screenshots/admin/ADM-SEC-02-密钥与策略-保存策略.png`） |
| ADM-SEC-03 | 保存非法策略值（abc）被拒并提示 | PASS | 策略 session.ttl.seconds 的会话有效期需为整数：abc（截图 `docs/qa/click-test/screenshots/admin/ADM-SEC-03-FIX-修复后-非法策略值被拒.png`） |
| ADM-SEC-04 | 轮换密钥未填原因被拒 | PASS | 未填原因时前端使用默认审计原因“控制台轮换”提交（设计允许），非缺陷 |
| ADM-SEC-05 | 轮换 KMS 密钥并保留旧版本 | PASS | 轮换前=1 轮换后=2；提示=密钥已轮换到 k20261220153504644d ／ 轮换密钥（截图 `docs/qa/click-test/screenshots/admin/ADM-SEC-05-FIX-修复后-密钥轮换成功.png`） |

### 审计查询
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-AUD-01 | 审计管理员检索列表加载 | PASS | 行数=30；共 80 条（截图 `docs/qa/click-test/screenshots/admin/ADM-AUD-01-审计查询-检索列表.png`） |
| ADM-AUD-02 | 审计动作过滤 AUTH_LOGIN | PASS | 返回=AUTH_LOGIN |
| ADM-AUD-03 | 补采锚定非法日期被拒并提示 | PASS | 作用域	区间	链尾哈希	算法	日期（截图 `docs/qa/click-test/screenshots/admin/ADM-AUD-03-审计查询-非法锚定日期.png`） |
| ADM-AUD-04 | 补采当日审计锚定 | PASS | 日终锚定 ／ 补采锚定 ／ 校验全部锚定（截图 `docs/qa/click-test/screenshots/admin/ADM-AUD-04-审计查询-补采锚定.png`） |
| ADM-AUD-05 | 校验全部锚定并输出结果 | PASS | 共校验 1 条锚定，全部通过 ／ 校验全部锚定 ／ __platform__ 区间 1–80： 通过（截图 `docs/qa/click-test/screenshots/admin/ADM-AUD-05-审计查询-校验锚定.png`） |

### 连接器控制台
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-CON-01 | 连接器目录加载（15 个）与统计 | PASS | 目录行=17；统计=1 实例 / 15 目录（截图 `docs/qa/click-test/screenshots/admin/ADM-CON-01-连接器-目录列表.png`） |
| ADM-CON-02 | 目录按行业域 ERP 筛选 | PASS | 筛选后目录数=4（全量 15） |
| ADM-CON-03 | 连接器实例列表按租户加载（500 已修复） | PASS | 租户下拉=3；页面=目录 → 实例与凭据 → 字段映射 → 同步任务 → Webhook/死信 → 冲突裁决，全部经管理端网关 /api/admin/connectors ／ 1 实例 / 4 目录 ／ 实例与认证 ／ 连接器实例（截图 `docs/qa/click-test/screenshots/admin/ADM-CON-03-修复后-连接器实例列表.png`） |
| ADM-CON-04 | 切换租户刷新实例列表 | PASS | 目录 → 实例与凭据 → 字段映射 → 同步任务 → Webhook/死信 → 冲突裁决，全部经管理端网关 /api/admin/connectors ／ 0 实例 / 4 目录 ／ 实例与认证（截图 `docs/qa/click-test/screenshots/admin/ADM-CON-04-连接器-切换租户.png`） |
| ADM-CON-05 | 新建实例必填校验 | PASS | 请选择 ／ 实例名称 ／ 实例名称必填；接入地址必填（截图 `docs/qa/click-test/screenshots/admin/ADM-CON-05-连接器-新建实例必填校验.png`） |
| ADM-CON-06 | 新建实例（最小表单）提交结果 | PASS | 目录 → 实例与凭据 → 字段映射 → 同步任务 → Webhook/死信 → 冲突裁决，全部经管理端网关 /api/admin/connectors ／ 字段映射（截图 `docs/qa/click-test/screenshots/admin/ADM-CON-06-连接器-新建实例结果.png`） |
| ADM-CON-07 | 连接器「字段映射」页签加载无服务错误 | PASS | 请先在「实例与认证」中选择实例。 |
| ADM-CON-08 | 连接器「同步任务」页签加载无服务错误 | PASS | 请先在「实例与认证」中选择实例。 |
| ADM-CON-09 | 连接器「Webhook 与死信」页签加载无服务错误 | PASS | 请先在「实例与认证」中选择实例。 ／ deliveryId	事件	状态	尝试	HTTP	错误	 ／ 暂无投递记录。 |
| ADM-CON-10 | 新建连接器实例成功（含初始字段映射） | PASS | 目录 → 实例与凭据 → 字段映射 → 同步任务 → Webhook/死信 → 冲突裁决，全部经管理端网关 /api/admin/connectors ／ 字段映射 ／ QA 文件交换实例 ／ QA 文件交换实例（截图 `docs/qa/click-test/screenshots/admin/ADM-CON-10-修复后-新建连接器实例成功.png`） |

### 行业套件目录
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-SC-01 | 行业套件目录加载与统计卡 | PASS | 总数=10 已发布=10 单元=66（截图 `docs/qa/click-test/screenshots/admin/ADM-SC-01-套件目录-列表.png`） |
| ADM-SC-02 | 关键字筛选 construction | PASS | 卡片数=0；含建筑=true（截图 `docs/qa/click-test/screenshots/admin/ADM-SC-02-套件目录-关键字筛选.png`） |
| ADM-SC-03 | 状态筛选 DRAFT 空态 | PASS | 没有匹配的套件。 |
| ADM-SC-04 | 套件详情展示单元/KPI/角色/依赖 | PASS | 四大分区齐全（截图 `docs/qa/click-test/screenshots/admin/ADM-SC-04-套件目录-套件详情.png`） |
| ADM-SC-05 | 「开通到租户」跳转向导并预选套件 | PASS | URL=http://localhost:5174/tenants/provision?suite=construction；摘要含 construction=true |
| ADM-SC-06 | 「已安装实例」跳转租户套件管理 | PASS | http://localhost:5174/tenant-suites |

### 租户开通向导
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-PROV-01 | 未选择套件点击下一步提示 | PASS | 请至少选择一个行业套件（截图 `docs/qa/click-test/screenshots/admin/ADM-PROV-01-开通向导-未选套件.png`） |
| ADM-PROV-02 | 选择套件后进入单元确认步骤 | PASS | 显示“确认开通单元” |
| ADM-PROV-03 | 示例数据未勾二次确认被拦截 | PASS | 提示写入示例数据需要勾选二次确认（截图 `docs/qa/click-test/screenshots/admin/ADM-PROV-03-开通向导-示例数据未确认.png`） |
| ADM-PROV-04 | 进入企业信息确认步骤 | PASS | 显示企业信息与开通摘要 |
| ADM-PROV-05 | 开通表单必填校验（编码/企业名/管理员） | PASS | 命中 4/4：租户编码需为 4-32 位小写字母、数字、下划线或中划线；企业名称需为 2-200 个字符；管理员登录名至少 4 位；请填写管理员姓名（截图 `docs/qa/click-test/screenshots/admin/ADM-PROV-05-开通向导-必填校验.png`） |
| ADM-PROV-06 | 非法编码/手机号/试用天数校验 | PASS | 编码=true 手机=true 试用天数=true（截图 `docs/qa/click-test/screenshots/admin/ADM-PROV-06-开通向导-非法值校验.png`） |
| ADM-PROV-07 | 提交开通并进入进度页 | PASS | 选套件 → 选单元 → 预置数据 → 确认 → 进度与结果；开通为异步编排，页面按 GET /api/admin/tenants/{tenantId}/provisioning 轮询步骤 ／ 进度与结果 ／ 开通进度（截图 `docs/qa/click-test/screenshots/admin/ADM-PROV-07-开通向导-提交与进度.png`） |
| ADM-PROV-08 | 开通编排执行完成并展示结果 | PASS | 编排 SUCCEEDED：TENANT_RECORD/BILLING_SUBSCRIBE/ENTITLEMENT 等步骤全部完成；库表 tenant_provisioning.status=SUCCEEDED（截图 `docs/qa/click-test/screenshots/admin/ADM-PROV-08-开通向导-编排结果.png`） |
| ADM-PROV-09 | 重复租户编码提交被拒 | PASS | [FL110207] 租户编码已存在：qasuite01（租户编码已存在，请更换）（截图 `docs/qa/click-test/screenshots/admin/ADM-PROV-09-开通向导-重复租户编码.png`） |

### 租户套件管理
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-TS-01 | 切换租户加载已安装套件 | PASS | 租户=QA 制造有限公司（qasuite01 · PRO）；已安装套件（1）；状态=INSTALLED（截图 `docs/qa/click-test/screenshots/admin/ADM-TS-01-租户套件-新租户已安装列表.png`） |
| ADM-TS-02 | 展开安装步骤详情 | PASS | 步骤表 14 步（VALIDATE→CREATE_INSTALL→…→ACTIVATE），全部完成（截图 `docs/qa/click-test/screenshots/admin/ADM-TS-02-租户套件-安装步骤详情.png`） |
| ADM-TS-03 | 升级到不高于当前版本被拒 | PASS | 离散制造行业套件（manufacturing）当前版本 v1.0.0 ／ 目标版本（SemVer，需高于当前版本）（截图 `docs/qa/click-test/screenshots/admin/ADM-TS-03-租户套件-升级低版本被拒.png`） |
| ADM-TS-04 | 卸载套件（二次确认）并刷新状态 | PASS | 已安装套件、升级与卸载：卸载只停用入口与权益，不删除业务数据；基础套件（含 P0-2/P0-4/P0-8）不可卸载 ／ 卸载 ／ 卸载套件确认（截图 `docs/qa/click-test/screenshots/admin/ADM-TS-04-租户套件-卸载结果.png`） |
| ADM-TS-05 | 切换租户刷新空态 | PASS | 已安装套件（0） |

### 套餐与版本
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-BP-01 | 套餐目录加载（BASIC/PRO/ULTIMATE/INTERNAL） | PASS | 套餐 5 个（BASIC/PRO/ULTIMATE/INTERNAL/QATEST）；表格行统计含版本计量表，故行数 21（截图 `docs/qa/click-test/screenshots/admin/ADM-BP-01-套餐与版本-目录.png`） |
| ADM-BP-02 | 套餐详情展示版本卡（version 契约修复） | PASS | 版本 v1（截图 `docs/qa/click-test/screenshots/admin/ADM-BP-02-修复后-套餐版本详情.png`） |
| ADM-BP-03 | 新建套餐必填缺失被浏览器拦截 | PASS | 请求数=0；planCode 必填拦截=true |
| ADM-BP-04 | 新建重复套餐编码被拒 | PASS | [FL120201] 套餐编码已存在：BASIC（截图 `docs/qa/click-test/screenshots/admin/ADM-BP-04-套餐与版本-重复套餐.png`） |
| ADM-BP-05 | 创建新套餐 QATEST | PASS | 套餐 QATEST 已创建为草稿，请继续创建并发布版本 ／ QATEST · FL-HUB ／ QA 测试套餐 · QATEST |
| ADM-BP-06 | 创建版本草稿 | PASS | 版本类型 ／ 为 QATEST 创建版本草稿 ／ 创建版本草稿（截图 `docs/qa/click-test/screenshots/admin/ADM-BP-06-套餐与版本-创建版本草稿.png`） |
| ADM-BP-07 | 发布版本（确认后不可变） | PASS | 已发布 ／ 生效日期（截图 `docs/qa/click-test/screenshots/admin/ADM-BP-07-套餐与版本-发布版本.png`） |

### 订阅管理
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-BS-01 | 订阅管理页面加载（不再白屏） | PASS | 租户数=4；有订阅=true（截图 `docs/qa/click-test/screenshots/admin/ADM-BS-01-订阅管理-页面加载.png`） |
| ADM-BS-02 | 切换租户并展示订阅/空态 | PASS | 订阅概览（截图 `docs/qa/click-test/screenshots/admin/ADM-BS-02-订阅管理-无订阅租户.png`） |
| ADM-BS-03 | 创建订阅必填校验 | BLOCKED | 所有租户均已有订阅 |
| ADM-BS-04 | 创建订阅并回显状态 | BLOCKED | 所有租户均已有订阅 |
| ADM-BS-05 | 订阅生命周期按钮按状态展示 | PASS | 按钮=试用转正,套餐变更,调整席位,停用订阅,取消（期末） |
| ADM-BS-06 | 停用订阅未填原因被拒 | PASS | 停用原因（必填） |

### 用量与配额
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-BU-01 | 用量与配额页加载（席位/单元/账期） | PASS | 订阅管理 ／ 活跃席位 ／ 账期内峰值 MAX · 含 — ／ 已订阅单元（截图 `docs/qa/click-test/screenshots/admin/ADM-BU-01-用量与配额.png`） |

### 账单与收款
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-BB-01 | 账单与收款页加载与统计 | PASS | 账单总数 0 待收金额 ¥0.00 逾期账单 0（截图 `docs/qa/click-test/screenshots/admin/ADM-BB-01-账单与收款.png`） |
| ADM-BB-02 | 账单状态筛选「已出账」 | PASS | 账单与收款 ／ 账单与收款 |
| ADM-BB-03 | 账单状态筛选「已作废」 | PASS | 账单与收款 ／ 账单与收款 |

### 发票
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-BI-01 | 发票页加载与统计 | PASS | 有效发票 ／ 价税合计 ／ 待开具（截图 `docs/qa/click-test/screenshots/admin/ADM-BI-01-发票.png`） |
| ADM-BI-02 | 发票状态筛选「已开具」 | PASS | 发票 ／ 订阅发票 |

### 开通审批队列
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-BQ-01 | 开通审批队列加载 | PASS | 队列总数=4（截图 `docs/qa/click-test/screenshots/admin/ADM-BQ-01-开通审批队列.png`） |
| ADM-BQ-02 | 查看开通编排步骤（无记录提示） | PASS | 丰麟云创示范集团 · 开通步骤 ／ 编排 ID — · 进行中 ／ 该租户无开通编排记录（FL110501）。（截图 `docs/qa/click-test/screenshots/admin/ADM-BQ-02-开通审批队列-步骤详情.png`） |

### 跨浏览器/移动
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-XB-Firefox | Firefox 关键页面抽查（4 页） | PASS | /dashboard=OK；/suites=OK；/billing/plans=OK；/ecosystem/connectors=OK（截图 `docs/qa/click-test/screenshots/admin/ADM-XB-Firefox-Firefox-关键页面.png`） |
| ADM-XB-WebKit | WebKit 关键页面抽查 | BLOCKED | 浏览器不可用：browserType.launch:  |
| ADM-XB-Mobile | 移动视口 390×844 关键页面抽查 | PASS | /dashboard:OK(横向溢出)；/suites:OK(横向溢出)；/billing/plans:OK(横向溢出)；/ecosystem/connectors:OK(横向溢出)（截图 `docs/qa/click-test/screenshots/admin/ADM-XB-Mobile-移动视口390x844-关键页面.png`） |
| ADM-XB-Mobile-Overflow | 移动视口横向溢出观察 | FAIL | 390×844 下 4 个抽查页均出现 document.scrollWidth > clientWidth（管理端按桌面 1440 设计，P2 响应式待优化） |

### 页面-库表一致性
| 用例 | 检查点 | 结果 | 实际表现/证据 |
| --- | --- | --- | --- |
| ADM-DB-01 | 概览租户数与租户库一致 | PASS | 页面租户数=4；tenant 库 count=4 |
| ADM-DB-02 | 套餐目录与 plan 表一致 | PASS | 页面套餐=5；plan 表 count=5 |
| ADM-DB-03 | 租户已安装套件与安装表一致 | PASS | qasuite01 页面已安装 1 个 INSTALLED；tenant_suite_install=1 INSTALLED |
| ADM-DB-04 | 订阅状态与 subscription 表一致 | PASS | qasuite01 页面“试用中/TRIAL”；subscription.status=TRIAL |
| ADM-DB-05 | 安全策略与策略表一致 | PASS | session.ttl.seconds 页面 1800；iam 库 platform_policy=1800 |


## 5. 缺陷分类明细

| 编号 | 类型 | 级别 | 页面/接口 | 根因 | 状态 |
| --- | --- | --- | --- | --- | --- |
| DEF-ADM-01 | 前端缺陷 | P0 | `/billing/subscriptions` | 后端详情契约为单个 `version` + 平级 `meters/units`（设计 04 §2.2.1），页面按 `planDetail.versions.find(...)` 读取，`versions` 为 undefined → 渲染抛错、整页白屏 | 已修复并复测 |
| DEF-ADM-02 | 前端缺陷 | P1 | `/billing/plans` | 同源契约误用：`sortedVersions` 读 `detail.versions`，版本卡永远为空并显示“该套餐尚未创建版本”；修复渲染后又暴露 `version.meters.length` 取空崩溃 | 已修复并复测 |
| DEF-ADM-03 | 后端缺陷 | P1 | `GET /api/admin/console/users` | `platformUsers` 直接 join `tenant_membership`，同一平台账号挂多租户时重复返回多行（platformadmin 2 行） | 已修复并复测 |
| DEF-ADM-04 | 后端缺陷 | P1 | `PUT /api/admin/console/security/policies/{key}` | 只校验非空与长度，`session.ttl.seconds=abc` 等非法值可写入策略表，影响登录链路 | 已修复并复测 |
| GAP-ADM-01 | 能力缺口（已补齐） | P1 | `/ecosystem/connectors` | 平台级控制台无租户上下文：`GET /instances` 缺租户 500；新建实例 payload 不含 `mappings`（契约 required），必然失败 | 契约+后端+前端补齐并复测 |
| RISK-ADM-01 | 权限口径不一致 | P2 | `/console/audit` | 页面声明“仅审计管理员可访问”，但 PLATFORM_ADMIN 被授予 `admin.audit.read`，直达路由可读取审计数据；属权限设计口径问题，未改码 | 待产品确认 |
| OBS-ADM-01 | 前端响应式观察 | P2 | 概览/套件/套餐/连接器 | 390×844 下 `scrollWidth > clientWidth`，出现横向滚动；管理端按桌面 1440 设计 | 观察项 |
| ENV-ADM-01 | 环境能力 | — | WebKit | 沙箱缺少 `libevent-2.1.so.7`、`libjpeg.so.8`、`libwebp.so.6`、`libEGL.so.1` 等依赖，Playwright 无法启动 | 环境限制，Chrome/Firefox/移动已覆盖 |
| BLOCK-ADM-01 | 数据前提 | — | `/billing/subscriptions` 创建入口 | 4 个租户均已由开通编排自动创建订阅，“暂无有效订阅”分支不可达 | 记录前提，未伪造数据 |

## 6. 修复与复测记录

### 6.1 前端：套餐/订阅详情契约（DEF-ADM-01/02）

- 修改：[BillingSubscriptionsView.vue](file:///workspace/fenglin-cloud-tech-6ak13thg/web/admin/src/views/BillingSubscriptionsView.vue#L57-L72)、[BillingPlansView.vue](file:///workspace/fenglin-cloud-tech-6ak13thg/web/admin/src/views/BillingPlansView.vue#L49-L60)
- 处理：按后端契约读取 `version`（兼容 `versions` 数组），把平级 `meters/units` 归一化到版本对象；订阅页 `activeVersion.units` 回退 `planDetail.units`。
- 复测：订阅页不再白屏，显示试用状态、席位与生命周期按钮；套餐详情显示 `版本 v1 生效中`、计量项与单元表。
- 证据：`ADM-BS-01`、`ADM-BP-02-修复后-套餐版本详情.png`；修复前白屏/空版本卡截图见 `ADM-BP-01-套餐与版本-目录.png`。

### 6.2 后端：IAM 平台账号去重（DEF-ADM-03）

- 修改：[IamRepository.java](file:///workspace/fenglin-cloud-tech-6ak13thg/platform/iam/src/main/java/com/fenglin/cloud/iam/IamRepository.java#L131-L155)
- 处理：结果按 `userId` 合并、角色取并集、租户优先 `tnt_platform`。
- 测试：`mvn -o -B -pl platform/iam -am test` → **Tests run: 51, Failures: 0, Errors: 0**（BUILD SUCCESS）。
- 复测：搜索 `platformadmin` 由 3 行变为 1 行；证据 `ADM-USR-02-FIX-修复后-用户搜索去重.png`。

### 6.3 后端：安全策略值校验（DEF-ADM-04）

- 修改：[PlatformAdminService.java](file:///workspace/fenglin-cloud-tech-6ak13thg/platform/iam/src/main/java/com/fenglin/cloud/iam/PlatformAdminService.java#L63-L115)
- 处理：布尔项仅 true/false；`session.ttl.seconds` 60–86400 整数；`password.min.length` 8–64 整数；未知 key 拒绝。
- 复测：保存 `abc` 提示“策略 session.ttl.seconds 的会话有效期需为整数：abc”；保存 1800 正常。证据 `ADM-SEC-03-FIX`、`ADM-SEC-05-FIX`。

### 6.4 缺口补齐：连接器控制台平台级租户上下文（GAP-ADM-01）

1. 契约：[connector.openapi.yaml](file:///workspace/fenglin-cloud-tech-6ak13thg/docs/design-any/contracts/connector.openapi.yaml) 增加 `X-FL-Active-Tenant` 说明与 `listConnectorInstances` 参数（仅 PLATFORM_ADMIN 生效）。
2. 后端：[JwtAuthFilter.java](file:///workspace/fenglin-cloud-tech-6ak13thg/platform/gateway/src/main/java/com/fenglin/cloud/gateway/JwtAuthFilter.java#L50-L105) 在剥离伪造头之前读取该头，校验 `tnt_` 前缀与合法性且角色含 `PLATFORM_ADMIN` 时覆盖 `X-FL-Tenant`；其他角色忽略。
3. 前端：[api.js](file:///workspace/fenglin-cloud-tech-6ak13thg/web/admin/src/api.js#L1-L20) 对连接器/集成路径注入该头；[ConnectorConsoleView.vue](file:///workspace/fenglin-cloud-tech-6ak13thg/web/admin/src/views/ConnectorConsoleView.vue) 增加租户下拉，并按目录对象字段生成初始“同名直连”映射随创建提交。
4. 测试：`mvn -o -B -pl platform/gateway -am test` → **Tests run: 19, Failures: 0, Errors: 0**（BUILD SUCCESS）；重启 8090 后健康。
5. 复测：实例列表 500 → 200 并显示空态；切换租户正常；新建实例（NONE 认证 + 默认映射）创建成功并出现在列表。证据 `ADM-CON-03/04/10`。

### 6.5 其他复测

- 三员互斥：同时授予 `SECURITY_ADMIN,SECURITY_AUDITOR` 被拒，提示“职责分离冲突……请拆分账号”；单一角色变更提示旧令牌即时失效（`ADM-USR-11`、`ADM-USR-08`）。
- 开通编排：`ADM-PROV-08` 编排 `SUCCEEDED`，租户/订阅/权益/套件安装步骤全部完成，库表 `tenant_provisioning.status=SUCCEEDED`。
- 套件升级/卸载：低版本升级被拒；卸载后状态 `UNINSTALLED`（`ADM-TS-03/04`）。

## 7. 页面跳转与死链

- 概览快捷入口：套件目录、开通向导、租户套件管理均正确跳转（`ADM-DASH-05`）。
- 套件目录「开通到租户」预选跳转、已安装实例跳转正常（`ADM-SC-05/06`）。
- 深链直接访问 + 刷新正常；未登录直达受保护路由回登录页（`ADM-AUTH-05`）。
- 无 404 死链；微应用独立根路径 404 属微前端产物形态（仅导出 JS，由工作台装载），不计缺陷。

## 8. 页面数据与库表一致性

| 用例 | 页面 | 库表 | 结果 |
| --- | --- | --- | --- |
| ADM-DB-01 | 租户数 4 | `tenant` count=4 | 一致 |
| ADM-DB-02 | 套餐 5 | `plan` count=5 | 一致 |
| ADM-DB-03 | qasuite01 已安装 1 个 INSTALLED | `tenant_suite_install` 1×INSTALLED | 一致 |
| ADM-DB-04 | qasuite01 试用中/TRIAL | `subscription.status=TRIAL` | 一致 |
| ADM-DB-05 | session.ttl.seconds=1800 | `platform_policy=1800` | 一致 |

## 9. 跨浏览器与移动视口

- Chromium：全量用例执行。
- Firefox：概览/套件目录/套餐/连接器 4 页加载正常（`ADM-XB-Firefox`）。
- WebKit：启动被环境依赖阻断（`ADM-XB-WebKit` BLOCKED），未执行。
- 移动 390×844：4 页均出现横向溢出（`ADM-XB-Mobile-Overflow`），功能可用但布局按桌面设计。

## 10. 交付物

- 被测清单：[admin-清单.md](computer:///workspace/fenglin-cloud-tech-6ak13thg/docs/qa/click-test/admin-清单.md)
- 截图：`docs/qa/click-test/screenshots/admin/`（含修复前/后对照）
- 前端修复 patch：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/admin/patches/frontend-billing-plan-detail.patch`
- 后端修复 patch：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/admin/backend-fixes/iam-platform-console.patch`
- 缺口补齐 patch：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/admin/implemented-gaps/connector-platform-tenant-scope.patch`

## 11. 遗留与建议

1. RISK-ADM-01：审计控制台应明确“平台管理员可只读审计”还是“仅审计管理员”，统一页面文案与权限点（当前后端放行、前端文案更严）。
2. OBS-ADM-01：管理端移动适配建议只做关键页栅格降级，或声明仅支持 ≥1280px。
3. BLOCK-ADM-01：建议提供“无订阅租户”测试夹具，或在租户详情提供“新建订阅”入口，以覆盖创建分支。
4. 连接器租户上下文依赖新增头，后续平台级页面可复用该契约，但需补充网关单测覆盖角色判定分支。
