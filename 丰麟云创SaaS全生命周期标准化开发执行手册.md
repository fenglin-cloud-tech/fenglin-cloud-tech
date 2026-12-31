# 丰麟云创 SaaS 全生命周期标准化开发执行手册

> 本手册是丰麟云创科技有限公司 SaaS 软件开发的**唯一标准执行文档**。手册中的目录、流程、规范、门禁，任何人不得口头变更；需要变更时先改手册、再改代码。

## 卷首 使用说明

### 文档信息

| 项目 | 内容 |
| --- | --- |
| 文档编号 | FL-DOC-DEV-001 |
| 文档名称 | 丰麟云创 SaaS 全生命周期标准化开发执行手册 |
| 版本 | v1.2 |
| 生效日期 | 2026-12-30 |
| 最近修订 | 2026-12-31 |
| 编制部门 | 平台架构组 |
| 审定 | 技术委员会 |
| 适用范围 | 公司全部自研 SaaS 产品（含丰麟云枢 Fenglin Cloud Hub 及全部业务域产品） |
| 工程参照 | `fenglin-cloud-tech` 仓库（`https://github.com/fenglin-cloud-tech/fenglin-cloud-tech`） |
| 配套文档 | 《丰麟云枢架构设计文档集》 |
| 阅读对象 | 新入职研发（含零技术基础）、测试、运维、安全、交付、产品 |

### 修订记录

| 版本 | 日期 | 修订内容 | 修订人 |
| --- | --- | --- | --- |
| v1.0 | 2026-12-30 | 首次发布：卷首使用说明 + 第 1~5 章 + 附录 A~D | 平台架构组 |
| v1.1 | 2026-12-31 | 新增 4.25「Web / App / 小程序三端页面布局与样式规范」（设计语言令牌、Web 后台与官网、App 双平台、小程序微信标准、三端差异对照、跨端复用与令牌映射、量化验收清单）；1.5 目录树补充 `frontend/shared/design/{tokens,components,responsive}`；统一令牌唯一数据源为 `frontend/shared/design/tokens/tokens.json`，`packages/design-tokens` 只承载三端构建产物；H5 `theme-color` 对齐品牌色 `#0068B3`；1.5、1.10、3.10.2、4.7、4.16~4.19 增加交叉引用 | 平台架构组 |
| v1.2 | 2026-12-31 | 并入《丰麟云创 Java 开发手册 V1.1》正文：第 3 章新增 3.1.11~3.1.19（包命名与目录结构、分层职责与跨层调用、命名细则、格式细则、注释、异常与日志、SQL 与接口约束、新手 10 条错误、提交前自检），新增 3.7.7、3.8.6、3.9.6 三处差异条款；Checkstyle 与 IDEA 配置并入附录 A.8、A.9，38 项自检清单与一票否决并入附录 D.2；层级统一为 12 个基础层 + 公司扩展层 `event`、响应对象按 dao→entity / service→dto / controller→vo 固定、缓存 Key 统一 `tenant:{tenantId}:` 前缀；文档信息「工程参照」改为 `fenglin-cloud-tech` 仓库，「配套文档」只保留《丰麟云枢架构设计文档集》；全文「对齐《丰麟云创 Java 开发手册》」改为本手册内部章节引用 | 平台架构组 |

### 产品口径（不得改写）

| 项 | 冻结口径 |
| --- | --- |
| 产品中文名 | 丰麟云枢 |
| 产品英文名 | Fenglin Cloud Hub |
| 官方统一标准定位 | 企业综合管理操作系统 / 企业数字化中枢 |
| 架构 | 微服务中台 + 业务域产品矩阵 + 开放 API 生态（三层） |
| 部署形态 | 公有云 SaaS、私有化、混合部署（同一制品） |
| 安全基线 | 等保三级（GB/T 22239-2019） |
| 终端 | 小程序、原生 App、H5（三端同源设计） |

### 权威性与冲突裁决

两条规则打架时，取第一条命中的：

1. 法律法规、等级保护要求、合同约定；
2. 本手册第 1~5 章（目录、流程、规范、门禁、运维）；
3. 本手册 3.1 的 Java 代码细则（命名、分层、格式、注释、异常、日志、SQL、接口约束，原《丰麟云创 Java 开发手册 V1.1》正文已并入）；
4. 各模块 `README.md` 的局部约定（仅在该模块内有效，且不得违反 1~3）。

发现冲突的处理动作：在 `docs/architecture/adr/` 新建 ADR 记录冲突与裁决结论，同时提 PR 修改本手册。禁止口头约定，禁止在代码里绕过。

### 五条铁律

| 编号 | 铁律 | 违反后果 |
| --- | --- | --- |
| 1 | 所有业务表必须有 `tenant_id`，所有查询必须带租户条件，跨租户访问一律拒绝并留痕 | 数据越权，等保测评不通过 |
| 2 | 密钥、口令、私钥、证书不进代码库、不进镜像、不进日志 | 安全事故，24 小时内上报并轮换 |
| 3 | 接口契约（OpenAPI / 事件 Schema）先合并，代码后开工 | PR 直接拒绝合并 |
| 4 | 业务域之间禁止直连数据库、禁止跨库 JOIN，只能走 API 或事件 | 架构评审不通过 |
| 5 | 日志禁止出现身份证号、银行卡号、手机号全量、口令、令牌 | 安全扫描拦截 + 责任追溯 |

### 怎么读这本手册

| 你的身份 | 先读 | 再练 | 达标 |
| --- | --- | --- | --- |
| 零基础新人 | 第 1 章、2.5 开发环境搭建 | 按 2.5 起环境；照 3.1 抄写规范示例 | 独立完成"列表 + 详情 + 新增"并合并 |
| 后端开发 | 1.6、2.6、3.1~3.9 | 按 1.6 建一个业务域骨架 | 独立交付一个子模块（接口 + 迁移 + 单测） |
| 前端开发 | 1.5、3.10、4.16~4.18 | 跑通工作台 + 一个微应用 | 独立交付三端中一端并过设计走查 |
| 测试 | 2.7~2.11、5.6 | 会用冒烟与 E2E 脚本 | 独立执行 UAT 与上线验证 |
| 运维 / SRE | 1.8~1.10、第 5 章 | 按 4.2/4.3 部署测试环境 | 独立执行扩容、备份恢复、故障处置 |
| 模块负责人 | 全篇 | 用 1.24 验收本模块结构 | 用第 5 章把 SLO 与告警跑起来 |

### 阅读与书写约定

| 记号 | 含义 |
| --- | --- |
| **具体做什么** | 这一段要达成的唯一目标 |
| **一步一步怎么做** | 编号步骤，从第 1 步做到最后一步，不跳步 |
| **完成后检查什么** | 做完后必须亲自看、亲自点的内容 |
| **合格判定标准** | 可勾选、他人复核能得出相同结论的判据 |
| ✅ 正确示例 | 可直接复制使用 |
| ❌ 错误反例 | 会被评审或 CI 拦下 |
| **错因** | 错误反例为什么错 |
| **检查方法** | 用什么命令或什么评审动作发现该错误 |
| `$` 开头 | 在终端执行，执行后按回车 |

命令块默认在仓库根目录执行。`{域名}`、`{版本号}` 这类花括号是占位符，替换成真实值后再执行，禁止原样粘贴。

### 全流程门禁总表

| 门禁 | 名称 | 触发时机 | 通过条件（全部满足） | 责任人 |
| --- | --- | --- | --- | --- |
| G0 | 立项门禁 | 需求进入排期前 | 需求说明书评审签字；目标客户与商业价值明确；预算与人力确认 | 产品负责人 |
| G1 | 原型门禁 | 开始写代码前 | 三端原型齐备；交互说明完整；设计走查记录在案 | 产品 + 设计 |
| G2 | 架构门禁 | 建模块前 | 架构设计文档 + ADR 已合并；OpenAPI 与事件 Schema 已合并；数据模型已评审 | 平台架构师 |
| G3 | 编码门禁 | 每次提交 | 本地 `mvn -B verify` 通过；`npm run build` 通过；密钥扫描 0 命中 | 开发本人 |
| G4 | 合并门禁 | 每次 PR | CI 全绿 + 2 名评审通过 + 覆盖率达标 + 契约未破坏 | 评审人 |
| G5 | 测试门禁 | 提测时 | 单测通过率 100%；集成测试通过；P0/P1 缺陷为 0 | 测试负责人 |
| G6 | UAT 门禁 | 上预发布前 | UAT 用例执行率 100%，通过率 ≥ 98%，客户签字 | 交付 + 客户 |
| G7 | 上线门禁 | 上生产前 | 预发布验证通过；回滚演练完成；变更单审批完成；监控告警就绪 | 发布经理 |
| G8 | 上线后门禁 | 上线后 2 小时 | 错误率、P95 延迟、核心业务量三项达标；0 个 P0/P1 故障 | 值班负责人 |

---
## 第 1 章 项目结构

> 本章回答一个问题：**代码、配置、脚本、文档分别放哪里**。本章未列出的顶层目录，禁止在仓库根目录新建；确需新增时，先改本章并过架构评审。

### 1.1 六条结构原则

| 编号 | 原则 | 具体含义 | 检查方法 |
| --- | --- | --- | --- |
| P1 | 一个产品一个仓库 | 丰麟云枢及其全部业务域放在同一个仓库 `fenglin-cloud-hub`，不拆子仓库、不用 git submodule | `git submodule status` 输出为空 |
| P2 | 目录即部署单元边界 | `backend/platform/*`、`backend/domains/*`、`tenant/`、`payment/` 下每个子目录都能独立编译、独立启动、独立部署 | 子目录内有 `pom.xml` 与 `src/main/java` |
| P3 | 三层物理隔离 | 中台能力只写 `backend/platform/`，业务只写 `backend/domains/`，对外契约只写 `sdk/` 与 `docs/api/` | `backend/domains` 内出现 `import com.fenglin.cloud.iam` 即为违规 |
| P4 | 每个顶级模块自带前后端 | 顶级业务模块（`tenant/`、`payment/`、`admin/`、`support/`）内部统一 `backend/` + `frontend/` + `README.md` + `docs/` | 目录树与 1.2 一致 |
| P5 | 名字全小写短横线 | 目录名只用 `a-z 0-9 -`，禁止中文、空格、下划线、大写字母 | `find . -maxdepth 2 -type d \| grep -E "[A-Z_] \| "` 无输出 |
| P6 | 配置与代码分离 | 环境差异只写在 `config/`，代码里只引用变量名，不写环境相关值（地址、口令、端口） | `grep -rn "localhost:5432" backend/ \| grep -v test` 无输出 |

### 1.2 根目录标准结构（完整版）

下面是**强制结构**。标「必备」的条目缺失即结构验收不通过。

```text
fenglin-cloud-hub/
├── README.md                      # 必备｜项目说明 + 5 分钟跑起来
├── CONTRIBUTING.md                # 必备｜贡献指南（分支/提交/PR/评审）
├── CHANGELOG.md                   # 必备｜变更日志（按版本倒序）
├── TROUBLESHOOTING.md             # 必备｜问题排查手册总入口
├── SECURITY.md                    # 必备｜安全策略与漏洞上报
├── VERSION                        # 必备｜当前版本号（唯一来源）
├── Makefile                       # 必备｜统一命令入口
├── pom.xml                        # 必备｜Maven 父工程
├── package.json                   # 必备｜前端 workspaces 根
├── package-lock.json              # 必备｜锁定的前端依赖
├── checkstyle.xml                 # 必备｜代码规范规则（根级唯一）
├── .versionrc.json                # 必备｜版本号与日志生成规则
├── .gitignore                     # 必备｜忽略编译产物与本地密钥
├── .gitattributes                 # 必备｜换行与二进制规则
├── .editorconfig                  # 必备｜缩进/编码统一
├── .dockerignore                  # 必备｜镜像构建排除
├── .env.example                   # 必备｜环境变量样例（无真实值）
├── docs/                          # 必备｜全部文档
├── frontend/                      # 必备｜前端：工作台 + 三端（小程序/App/H5）+ 业务微应用
├── backend/                       # 必备｜后端：platform（中台）+ domains（业务域）
├── infra/                         # 必备｜基础设施配置（K8s/云资源/中间件/网络）
├── deploy/                        # 必备｜自动化部署脚本与部署制品
├── .github/                       # 必备｜CI/CD 流水线（GitHub）
├── .ci/                           # 必备｜流水线公共脚本片段（可被 .github 引用）
├── packages/                      # 必备｜公共组件库（前端包 + 后端 starter）
├── sdk/                           # 必备｜对外 SDK（java/js/python）
├── integrations/                  # 必备｜第三方服务集成适配层
├── config/                        # 必备｜多环境配置（dev/test/staging/prod）
├── monitoring/                    # 必备｜监控告警体系
├── logging/                       # 必备｜日志管理模块
├── security/                      # 必备｜安全合规模块
├── tenant/                        # 必备｜多租户管理核心模块
├── payment/                       # 必备｜支付对接模块
├── admin/                         # 必备｜运营后台系统
├── support/                       # 必备｜客户支持系统
├── analytics/                     # 必备｜数据埋点模块
├── statistics/                    # 必备｜统计分析模块
├── changelog/                     # 必备｜未发布变更碎片
└── tests/                         # 必备｜跨模块 E2E / 契约 / 性能 / 安全测试
```

**与存量仓库的目录对应关系（迁移期使用）**

| 标准目录 | 存量仓库位置 | 说明 |
| --- | --- | --- |
| `backend/platform/` | `platform/` | 中台能力（common/rls/eventbus/gateway/iam/authz/audit/search 等） |
| `backend/domains/` | `domains/` | 业务域（hcm/fin/scm/crm/pm/pay/mom/eam/oac/grc/bi/edu/cln/ai） |
| `frontend/workbench` | `web/workbench` | 用户端统一工作台 |
| `frontend/apps/*` | `web/*-app` | 业务域微应用（`web/pay-app` → `frontend/apps/pay-app`） |
| `tenant/backend` | `platform/tenant` | 多租户核心服务 |
| `payment/backend` | `platform/billing` + 支付渠道部分 | 支付对接与计费编排 |
| `admin/frontend` | `web/admin` | 运营后台页面工程 |
| `monitoring/`、`logging/` | `ops/` | 监控告警、日志采集与追踪 |
| `sdk/`、`integrations/` | `ecosystem/` | 对外契约与 SDK、连接器 |

迁移期允许两套路径并存，但**新代码一律按标准目录创建**；迁移完成后删除旧路径。

### 1.3 命名与层级硬规则（全仓库统一）

| 对象 | 规则 | ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- | --- | --- |
| 目录 | 全小写 + 短横线，不用复数，不用未登记缩写 | `pay-app`、`eventbus` | `PayApp`、`payment_app` | 大小写混用在不同操作系统上行为不同；下划线在 URL 与包路径里易出错 |
| Java 包 | `com.fenglin.cloud.{业务模块}.{子模块}.{层级}`，全小写 | `com.fenglin.cloud.pay.payroll.service` | `com.fenglin.cloud.Pay.Service` | 包名大写违反 Java 约定，且与目录名不一致 |
| Java 类 | 大驼峰，后缀表角色 | `PayrollBatchController` | `PayrollCtl` | 后缀缺失导致无法一眼判断分层 |
| 数据库表 | `{域前缀}_{业务}`，单数 | `pay_payroll_batch` | `payroll_batches` | 复数表名在 ORM 映射与人工书写时反复出错 |
| 迁移脚本 | `V{版本}__{英文说明}.sql` | `V12__add_payroll_import_log.sql` | `v12-add.sql` | 单下划线不被 Flyway 识别，版本号小写排序异常 |
| 前端组件 | PascalCase，页面带 `View` 后缀 | `PayrollBatchView.vue` | `payrollview.vue` | 与后端类名规范不一致，检索困难 |
| 环境变量 | `FL_` 前缀 + 大写蛇形 | `FL_DB_PASSWORD` | `dbPassword` | 环境变量区分大小写，混用导致注入失败 |
| 前端环境变量 | `VITE_` 前缀 | `VITE_API_BASE` | `API_BASE` | Vite 只注入 `VITE_` 前缀变量 |
| 权限点 | `{域}:{资源}:{动作}` | `pay:payroll:run` | `PAY_ROLL_RUN` | 无法从权限点看出域与资源 |
| Git 分支 | `{类型}/{需求号}-{短描述}` | `feature/FL-231-payroll-import` | `dev_zhang` | 无法关联需求，也无法判断能否删除 |

**层级嵌套上限**

| 位置 | 上限 | 超出后的处理 |
| --- | --- | --- |
| 仓库根 | 第 1 层只允许 1.2 列出的条目 | 新目录先改本章并过评审 |
| Java 包 | 7 段（`com.fenglin.cloud.x.y.z`） | 拆子模块 |
| 前端 `src/` | 2 层 | 拆组件 |
| `docs/` | 3 层 | 合并文档 |
| K8s 清单 | 2 层 | 改用 Helm |

---

### 1.4 `docs/` 文档目录

**用途**：存放所有"写给人看"的内容——需求、架构、交付、合规、性能、运维、接口。

```text
docs/
├── README.md                  # 文档索引：每篇一句话说明
├── architecture/              # 架构设计
│   ├── 01-三层架构详细设计.md
│   ├── 02-多租户与部署架构.md
│   ├── 03-等保三级安全体系.md
│   ├── 04-性能指标与SLO.md
│   ├── 05-数据标准与事件机制.md
│   └── adr/ADR-001-xxx.md     # 架构决策记录
├── design/                    # 产品与交互设计
├── prd/                       # 需求规格（PRD-{需求号}-{名}.md）
├── api/                       # 接口文档（由 OpenAPI 生成）
├── delivery/{域}/             # 每域 12 件交付物（见下表）
├── compliance/                # 等保：差距评估、控制项对照、整改、证据包
├── perf/                      # 压测方案、结果、瓶颈、k6 脚本
├── ops/                       # 部署手册、监控说明、应急预案、值班表
├── screenshots/               # UI 验证截图
└── industry-suites/           # 行业套件（KPI/菜单/角色/主数据/演示流程）
```

**每个业务域的 12 件交付物（一个不能少）**

| 序号 | 文件 | 内容要点 |
| --- | --- | --- |
| 01 | 需求规格说明书 | 背景、目标、角色、流程、字段、验收标准 |
| 02 | 功能与工作流设计 | 功能清单、状态机、审批流、权限点表 |
| 03 | 数据库设计 | ER 图、表结构、索引、字典、迁移清单 |
| 04 | 接口文档 | 接口清单 + 示例（由 OpenAPI 生成） |
| 05 | UIUX 设计 | 三端页面清单、交互说明、走查记录 |
| 06 | 测试用例 | 功能、边界、异常、越权 |
| 07 | 性能测试报告 | 场景、数据量、P95/P99、瓶颈 |
| 08 | 安全评估报告 | 扫描结果、越权测试、整改项 |
| 09 | 部署运维手册 | 部署步骤、配置项、回滚、监控项 |
| 10 | 用户操作手册 | 按角色写的操作步骤 + 截图 |
| 11 | 系统管理员手册 | 初始化、权限、参数、备份恢复 |
| 12 | 交付与验收清单 | 交付物核对表 + 客户签字页 |

**放什么**：`.md`、`.yaml`、`.json`、`.csv`、截图 `.png`。
**不放什么**：编译产物、`target/`、PPT/Word 原件（放公司文档库，这里只放链接）、临时笔记。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `docs/architecture/04-性能指标与SLO.md` | `docs/架构/性能.md` | 目录用中文，跨平台编码与链接易坏 |
| `docs/delivery/pay/09-部署运维手册.md` | `docs/delivery/部署手册(2).md` | 无域归属、带括号副本，无法判断哪个是最新 |
| `docs/architecture/adr/ADR-007-rls-fail-closed.md` | `docs/adr/新建文本文档.md` | 无编号、无主题，永远检索不到 |

**新手常见错误**

1. 把交付文档写在需求单评论里，过两周找不到 → 必须落到 `docs/delivery/{域}/`。
2. 截图放桌面、贴图用微信传 → 必须提交进 `docs/screenshots/`，命名 `{域}-{序号}-{页面}.png`。
3. 一个文件写到 3000 行 → 按主题拆分，单文件超过 800 行必须拆。

**完成后检查什么**

```bash
find docs -name "*.md" | grep -E "(未命名|新建|草稿|副本|tmp)" | wc -l   # 期望 0
ls docs/delivery/pay | wc -l                                          # 期望 12
```

---

### 1.5 `frontend/` 前端目录（三端 + 工作台 + 微应用）

**用途**：存放全部用户可见界面。三端（小程序、原生 App、H5）各自独立工程，共用一套设计令牌与请求封装。

```text
frontend/
├── package.json                    # 可选：前端子工作区（也可由根 package.json 统一管理）
├── shared/                         # 前端公共库（唯一，禁止各应用复制）
│   ├── design/                     # 设计系统源码（页面布局与样式口径见 4.25）
│   │   ├── tokens/tokens.json      # 令牌唯一数据源：色彩、字体阶梯、间距、圆角、阴影、动效
│   │   ├── components/             # 跨端无样式基础组件（按钮、状态块、空态、加载）
│   │   └── responsive/             # 断点与栅格：web.css、app.json、mp.wxss
│   ├── request/                     # 请求封装：令牌、租户头、requestId、错误码文案
│   ├── auth/                       # 登录态、租户切换、权限点判断
│   ├── track/                      # 埋点 SDK
│   └── utils/                      # 金额、日期、脱敏、校验
├── workbench/                      # 用户端统一工作台（Vue 3 + Vite，端口 5173）
│   ├── package.json
│   ├── index.html
│   ├── vite.config.js
│   └── src/{main.js,App.vue,router.js,api.js,store.js,views/,components/,mock/,__tests__/}
├── apps/                           # 业务域微应用（每个域一个，独立 ESM 产物）
│   ├── pay-app/                    # 薪酬
│   ├── hcm-app/                    # 人力
│   ├── fin-app/                    # 财务
│   ├── scm-app/ crm-app/ pm-app/   # 供应链 / 客户 / 项目
│   └── ...
├── miniprogram/                    # 微信小程序
│   ├── project.config.json
│   ├── app.json / app.js / app.wxss
│   └── pages/{index,workbench,approval,mine}/
├── mobile/                         # 原生 App
│   ├── ios/                        # Xcode 工程
│   ├── android/                    # Gradle 工程
│   └── shared/                     # 两端共用的接口契约与文案
└── h5/                             # 移动 H5 站点（独立构建，端口 5181）
    ├── index.html
    ├── vite.config.js
    └── src/{pages/,components/,router/,api.js}
```

**三端分工（同一功能在三端各自实现，不做"一套页面三处复用"）**

| 终端 | 谁用 | 典型场景 | 设计规范 |
| --- | --- | --- | --- |
| 小程序 | 一线员工、外勤、临时用户 | 打卡、报销拍照、审批、扫码 | 微信小程序设计指南 |
| 原生 App | 管理层、高频用户 | 审批、看板、消息推送、离线 | Apple HIG + Material Design 3 |
| H5 | 外部供应商、一次性填单、分享访问 | 填报价单、签收确认、活动页 | 移动 Web 通用习惯 + 微信内置浏览器适配 |

> 三端页面怎么排、元素多大、间距多少、什么不能做，统一按 **4.25 Web / App / 小程序三端页面布局与样式规范** 执行；本节只定目录归属，不重复数值。

**放什么**：`src/` 源码、`package.json`、构建配置、`mock/`、`__tests__/`、平台工程文件（`project.config.json`、`Info.plist`、`build.gradle`）。
**不放什么**：`dist/`、`node_modules/`、签名证书（`.p12`、`.jks`、`.keystore`）、打包后的 `apk/ipa`、真实接口地址。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `frontend/apps/pay-app/src/views/PayrollBatchView.vue` | `frontend/apps/pay/src/pages/list.vue` | 应用缺 `-app` 后缀，页面名无语义 |
| `frontend/miniprogram/pages/approval/index.wxml` | `frontend/miniprogram/pages/审批/index.wxml` | 中文路径在部分构建链与 CI 上会失败 |
| `frontend/h5/src/pages/quote-fill.vue` | `frontend/h5/src/pages/quoteFillPage2.vue` | 驼峰 + 数字后缀，路由与文件名不一致 |

**新手常见错误**

1. 只做 H5，再用 CSS 硬套小程序与 App → 三端交互完全不同，必须分别实现（见 4.16~4.18，布局数值见 4.25）。
2. 把颜色写死成 `#1677ff` → 换主题要改几百处，必须用 `shared/design/tokens` 的令牌变量。
3. 每个微应用各写一份请求封装 → 令牌与租户头漏传，出现"偶发 403"，必须统一用 `shared/request`。

**完成后检查什么**

```bash
npm run build -w @fl/workbench     # 期望 built in ...，无 error
npm run build -w @fl/pay-app       # 期望同上
ls frontend/miniprogram/project.config.json frontend/mobile/ios frontend/h5/index.html
```

---

### 1.6 `backend/` 后端目录

**用途**：存放全部 Java 服务。`platform/` 是可复用中台能力，`domains/` 是业务域产品。

```text
backend/
├── platform/                       # 中台：每个子目录 = 一个可独立部署的服务或 jar
│   ├── common/                     # fl-common：统一 Result、异常、租户上下文、JWT、权限注解、审计
│   ├── rls/                        # fl-rls：PostgreSQL 行级安全会话注入
│   ├── eventbus/                   # fl-eventbus：事务性 Outbox、事件总线、幂等消费
│   ├── gateway/                    # fl-gateway：网关（用户端 8080 / 管理端 8090 同制品）
│   ├── iam/                        # fl-iam：登录、租户切换、账号生命周期、MFA
│   ├── authz/                      # fl-authz：权限判定与数据范围
│   ├── audit/                      # fl-audit：审计只追加、哈希链锚定
│   └── search/                     # fl-search：全局搜索与索引同步
├── domains/                        # 业务域：每个域独立库、独立服务、独立前端产物
│   ├── hcm/  fin/  scm/  crm/  pm/  pay/  mom/  eam/  oac/  grc/  bi/  edu/  cln/  ai/
│   └── workbench/                  # 工作台聚合服务（待办/消息/应用清单）
└── README.md
```

**每个服务的内部结构（必须一致）**

```text
backend/domains/pay/
├── pom.xml
├── README.md                       # 能力边界、对外接口、依赖、配置项、故障处置
└── src/
    ├── main/
    │   ├── java/com/fenglin/cloud/pay/payroll/{controller,service,service/impl,dao,entity,dto,vo,config,util,constant,enums,exception,event}/
    │   └── resources/
    │       ├── application.yml              # 默认（本地 H2）
    │       ├── db/migration/V*.sql          # H2 与 PG 通用迁移
    │       └── db/postgresql/V1xx__*_rls.sql  # 仅 PostgreSQL：RLS 策略
    └── test/java/...                        # 与被测类同包同名的测试
```

**放什么**：Java 源码、SQL 迁移脚本、`application.yml`（只写变量占位）、单测、`README.md`。
**不放什么**：`target/`、本地 `application-local.yml`（放 `config/`）、生产密钥、`.jar` 产物、`logs/`。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `backend/domains/pay/pom.xml`（artifactId `fl-biz-pay`） | `domains/pay/pom.xml`（artifactId `pay`） | 缺 `fl-` 前缀，与中台制品混淆 |
| `com.fenglin.cloud.pay.payroll.service.PayrollService` | `com.fenglin.cloud.pay.PayrollService` | 单层包无法体现子模块与层级，代码超过 50 个类后不可维护 |
| `src/main/resources/db/migration/V12__add_import_log.sql` | `src/main/resources/sql/新建文件夹/建表.sql` | 不在 Flyway 扫描路径，线上不会执行 |

**新手常见错误**

1. 在 `domains/` 里新建了 `common` 或 `utils` 目录 → 公共能力只能进 `backend/platform/common`。
2. 业务域之间直接 `import` 对方类 → 只能走 HTTP 或事件；否则编译期强耦合，一个域改包另一个域编不过。
3. 把表结构直接改在数据库里不写迁移脚本 → 换环境必挂。

**完成后检查什么**

```bash
mvn -B -pl backend/domains/pay -am verify         # 期望 BUILD SUCCESS
grep -rn "import com.fenglin.cloud.iam" backend/domains | wc -l    # 期望 0
find backend -name "application-local.yml" | wc -l                 # 期望 0
```

---

### 1.7 `infra/` 基础设施配置

**用途**：用代码描述"系统跑在什么机器、什么网络上"，让环境可重建、可复制。

```text
infra/
├── README.md
├── terraform/                      # 云资源（VPC、RDS、Redis、Kafka、对象存储）
│   ├── modules/{network,database,cache,mq,storage}/
│   └── envs/{dev,staging,prod}/main.tf
├── ansible/                        # 主机初始化（内核参数、时区、NTP、Docker）
│   ├── inventory/{dev,staging,prod}.ini
│   └── playbooks/{base,docker,node-exporter}.yml
├── k8s/                            # 集群级资源（命名空间、配额、网络策略、Ingress、StorageClass）
│   ├── 00-namespace.yaml
│   ├── 01-quota.yaml
│   ├── 02-networkpolicy.yaml
│   └── 03-ingress-tls.yaml
└── database/                       # 数据库基线（参数模板、建库脚本、只读账号）
    ├── postgres.conf.template
    └── init-databases.sql
```

**放什么**：Terraform 模块、Ansible playbook、K8s 集群级清单、数据库参数模板。
**不放什么**：应用 Deployment/Service（放 `deploy/helm`）、任何明文密钥（用 `secretRef` + 外部注入）、`terraform.tfstate`（放远端后端）。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `infra/terraform/envs/prod/main.tf` | `infra/生产环境/main.tf` | 中文路径 + 无环境枚举，脚本无法遍历 |
| `infra/k8s/02-networkpolicy.yaml` | `infra/k8s/networkpolicy-new-final.yaml` | 无序号，apply 顺序不确定 |
| `infra/database/init-databases.sql` | `infra/database/建库.sql` | 中文文件名在 CI 容器内偶发乱码 |

**新手常见错误**

1. 在 `infra/` 里直接 `kubectl apply` 应用清单 → 应用清单只能通过 Helm 发布，否则回滚失效。
2. 把 `terraform.tfstate` 提交上来 → 里面有敏感信息，且多人协作会互相覆盖。
3. 每个环境复制一份 Terraform 代码 → 用 `modules` + `envs` 引用，避免三份漂移。

**完成后检查什么**

```bash
terraform -chdir=infra/terraform/envs/dev validate     # 期望 Success
kubectl apply --dry-run=client -f infra/k8s/           # 期望全部 created (dry run)
```

---

### 1.8 `deploy/` 自动化部署脚本

**用途**：把"代码变成可访问服务"的每一步固化成脚本与制品，禁止手工敲命令上线。

```text
deploy/
├── Dockerfile.service              # Java 服务通用镜像
├── Dockerfile.web                  # 前端静态站点镜像
├── docker-compose.yml              # 本地/测试一键起全套
├── helm/fenglin-cloud-hub/         # 生产发布主用
│   ├── Chart.yaml
│   ├── values.yaml                 # 默认值
│   ├── values-staging.yaml         # 预发布覆盖
│   ├── values-prod.yaml            # 生产覆盖
│   └── templates/{deployment,service,ingress,hpa,pdb}.yaml
├── k8s/                            # 原生清单（私有化小规格使用）
├── nginx/                          # 反向代理与 TLS（强制 HTTPS、HSTS、限流、安全头）
├── postgres/init.sql               # 只建库，不建表
└── private/                        # 私有化离线交付
    ├── build-offline-bundle.sh
    ├── install.sh  upgrade.sh  rollback.sh
    ├── verify.sh   healthcheck.sh  license.sh
    └── VERIFICATION.md
```

**放什么**：Dockerfile、Compose、Helm Chart、K8s 清单、Nginx 配置、私有化脚本。
**不放什么**：`target/*.jar`、`dist/`、真实证书私钥、`values` 里的明文口令。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `deploy/helm/fenglin-cloud-hub/values-prod.yaml` | `deploy/helm/prod-values-最终版.yaml` | 无固定 Chart 目录，`helm upgrade` 无法定位 |
| `deploy/Dockerfile.service` | `deploy/dockerfile` | Docker 默认查找 `Dockerfile` 与 `Dockerfile.*`，小写会在部分工具链失效 |
| `deploy/private/rollback.sh` | `deploy/private/回滚.sh` | 中文文件名在离线包解压后易乱码 |

**新手常见错误**

1. 直接在服务器上 `docker run` 起服务 → 无法回滚、无法审计，必须走 Helm 或 Compose。
2. 在 `init.sql` 里建业务表 → 表结构一律由 Flyway 建，否则新环境与老环境不一致。
3. 把 `values-prod.yaml` 的口令写成明文 → 必须引用 `existingSecret`。

**完成后检查什么**

```bash
helm lint deploy/helm/fenglin-cloud-hub                 # 期望 1 chart(s) linted, 0 chart(s) failed
docker compose -f deploy/docker-compose.yml config >/dev/null && echo OK
for f in deploy/private/*.sh; do bash -n "$f"; done && echo SCRIPTS_OK
```

---
### 1.9 `.github/`、`.ci/`、`.gitlab/` 流水线配置目录

**用途**：把"检查、构建、发布、部署"写成机器执行的流程，人只负责点按钮和看结果。

```text
.github/
├── workflows/
│   ├── ci.yml                      # push / PR：后端编译测试、前端构建、安全扫描、契约校验
│   ├── contract.yml                # OpenAPI lint + 事件 Schema 校验 + 代码契约一致性
│   ├── release.yml                 # 打 tag：生成 CHANGELOG、构建并推送镜像、生成 SBOM
│   ├── deploy-staging.yml          # 合并 main：部署预发布 + 冒烟
│   └── deploy-prod.yml             # 手工触发 + 环境审批：灰度发布、健康检查、自动回滚
├── PULL_REQUEST_TEMPLATE.md        # PR 模板：改了什么/影响面/验证/回滚/截图
└── ISSUE_TEMPLATE/{bug.md,feature.md}

.ci/
├── scripts/                        # 流水线公共片段（被 .github 与 .gitlab 共同引用）
│   ├── setup-java.sh
│   ├── setup-node.sh
│   ├── run-backend-tests.sh
│   └── security-gate.sh
└── README.md

.gitlab/                            # 若使用 GitLab，结构与 .github 对齐
└── ci/{build.yml,test.yml,deploy.yml}
```

**放什么**：workflow 定义、模板、可复用的 shell 片段。
**不放什么**：明文密钥（用仓库 Secrets）、大文件产物（用制品仓库）、只在个人机器上跑得通的脚本。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `.github/workflows/deploy-prod.yml` | `.github/workflows/上线.yml` | 文件名决定流水线标识，中文在日志与 API 中不可读 |
| `.ci/scripts/run-backend-tests.sh` | `.ci/test1.sh` | 无动作语义，半年后无人敢删 |

**新手常见错误**

1. 在 workflow 里写 `password: xxx` → 必须用 `${{ secrets.X }}`。
2. 只在 `push` 上跑检查，`pull_request` 不跑 → PR 无法拦截问题。
3. 一个 workflow 干 10 件事 → 拆成并行 job，失败能定位。

**完成后检查什么**：提一个 PR，页面出现 ≥ 4 个检查项；任意 job 失败时能看到具体文件与行号。

---

### 1.10 `packages/` 公共组件库

**用途**：把"多个模块都要用"的能力做成可发布的包，改一次全仓库生效。

```text
packages/
├── backend-starter/                # 后端公共 starter（依赖 backend/platform/common 并自动装配）
│   ├── pom.xml
│   └── src/main/resources/META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports
├── ui-kit/                         # 前端组件库（按钮、表格、状态标签、空状态、错误提示）
│   ├── package.json                # name: @fl/ui-kit
│   └── src/{components,styles,index.js}
├── design-tokens/                  # 设计令牌发布包：只放构建脚本与三端产物，源码不在此
│   ├── build.js                    # 读 frontend/shared/design/tokens/tokens.json 生成三种产物
│   └── build/{css,js,wxss}         # 三端产物（禁止手改；改令牌先改源文件再重新构建）
└── shared-types/                   # 前后端共享类型（接口出入参 TS 类型，由 OpenAPI 生成）
```

**令牌归属**：令牌的唯一数据源是 `frontend/shared/design/tokens/tokens.json`；`packages/design-tokens` 只负责把它构建成 css / js / wxss 三种产物并对外发布。数据源与产物分离，是为了让三端引用同一份数值，同时不把设计源码暴露给业务应用。

**放什么**：可复用的 UI 组件、设计令牌、类型定义、后端自动装配 starter。
**不放什么**：任何具体业务逻辑（业务组件留在各域 `frontend/apps/*`）、具体页面、`node_modules`。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `packages/ui-kit/src/components/StatusPill.vue` | `packages/ui-kit/src/components/状态标签.vue` | 组件名即标签名，中文会导致 `<状态标签 />` 无法被模板解析 |
| `frontend/shared/design/tokens/tokens.json` | `packages/design-tokens/colors-final2.json` | 令牌分散多文件，无法做唯一数据源；产物目录里出现第二份源文件更无法追溯 |

**新手常见错误**

1. 在业务应用里复制一份组件再改 → 修 bug 要改 N 处；必须回 `packages/ui-kit` 改并升级版本。
2. 设计令牌直接写色值 → 主题切换失效。
3. 公共包引入业务依赖 → 形成环依赖，构建失败。

**完成后检查什么**

```bash
npm run build -w @fl/ui-kit        # 期望成功
npm run build -w @fl/design-tokens # 期望生成 css/js/wxss 三种产物
```

---

### 1.11 `sdk/` 对外 SDK

**用途**：让外部开发者用自己熟悉的语言调我们的开放 API，30 分钟内跑通第一个请求。

```text
sdk/
├── README.md                       # 版本对应表 + 三步快速开始 + 变更公告
├── java/
│   ├── pom.xml                     # artifactId: fl-open-sdk-java
│   └── src/main/java/com/fenglin/cloud/sdk/{client,model,exception}/
├── js/
│   ├── package.json                # name: @fl/open-sdk
│   └── src/{index.ts,client.ts,types/}
├── python/
│   ├── pyproject.toml              # name: fenglin-open-sdk
│   └── fenglin_open_sdk/{client.py,models/}
└── postman/                        # Postman 集合（外部联调用）
```

**放什么**：由 OpenAPI 生成的模型 + 手写的客户端包装（自动换 token、超时、重试、错误码转异常）、示例、版本说明。
**不放什么**：内部接口（`/api/internal/**`）、业务域私有逻辑、示例里的真实凭据。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `sdk/java/src/main/java/com/fenglin/cloud/sdk/client/FlOpenClient.java` | `sdk/JavaSDK/Client.java` | 目录大写 + 无包名，Maven 无法发布 |
| `sdk/js/src/client.ts` | `sdk/js/sdk.js` | 无类型定义，外部用户无法获得提示 |

**新手常见错误**

1. 手写全部模型类 → 契约一变就漂移，必须由 `openapi-generator` 生成。
2. SDK 依赖内部 jar → 外部用户拉不到依赖。
3. 只发 Java 不发 JS → 前端集成方无法使用。

**完成后检查什么**：`cd sdk/java && mvn -B test` 通过；`npm run build -w @fl/open-sdk` 通过；README 三步示例可直接执行。

---

### 1.12 `integrations/` 第三方服务集成

**用途**：外部厂商（短信、邮件、对象存储、电子签、OCR、地图、企业IM）只在这里出现一次。

```text
integrations/
├── README.md                       # 支持厂商清单 + 开关变量表
├── sms/{SmsGateway.java,aliyun/,tencent/,local/}
├── mail/{MailGateway.java,smtp/,local/}
├── storage/{StorageGateway.java,oss/,minio/,local/}
├── esign/{EsignGateway.java,esign/,local/}
├── ocr/{OcrGateway.java,aliyun/,local/}
├── message/{MessageGateway.java,wecom/,dingtalk/,feishu/,local/}
└── calllog/                        # 统一调用日志表与写入组件
```

**放什么**：统一接口 + 各厂商实现 + 本地桩 + 配置类 + 调用日志。
**不放什么**：业务判断（"什么情况下发短信"属于业务域）、明文密钥、厂商 SDK 的二次封装分发。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `integrations/sms/aliyun/AliyunSmsGateway.java` | `integrations/短信工具类.java` | 无厂商分层，换厂商要动业务代码 |
| `integrations/storage/StorageGateway.java` | `integrations/oss/OssServiceImpl2.java` | 只有实现没有接口，业务直接依赖厂商类 |

**新手常见错误**

1. 业务代码里直接 `new AliyunSmsClient()` → 换厂商要改业务；必须依赖 `SmsGateway` 接口。
2. 回调不验签 → 任何人伪造请求就能触发业务。
3. 不做本地桩 → 断网或厂商故障时本地开发全挂。

**完成后检查什么**：关闭开关（`FL_INTEGRATION_SMS_ENABLED=false`）时业务正常；调用日志表有记录且手机号已脱敏。

---

### 1.13 `config/` 多环境配置

**用途**：一份代码跑多套环境，差异只在配置文件的值。

```text
config/
├── README.md                       # 变量总表（名称/含义/默认值/是否必填/谁注入）
├── env/
│   ├── dev.env                     # 开发：共享 PG，数据可随时清空，外部依赖开关关闭
│   ├── test.env                    # 测试：独立 PG，开启全部集成桩
│   ├── staging.env                 # 预发布：与生产同构，数据脱敏
│   └── prod.env                    # 生产：密钥由 K8s Secret / KMS 注入，值为空
├── spring/
│   ├── application-common.yml      # 公共配置
│   ├── application-dev.yml
│   ├── application-test.yml
│   ├── application-staging.yml
│   └── application-prod.yml
├── logging/                        # 日志配置（见 1.15）
├── checkstyle/
│   └── checkstyle.xml              # 与根目录同一份，Maven 插件引用
└── features/
    └── feature-flags.yaml          # 功能开关（按环境 + 按租户）
```

**环境名固定四个**：`dev`、`test`、`staging`、`prod`。禁止自创 `uat1`、`pre2`、`prod-test` 之类名字。个人机器上的本地代号 `local` 只写 `config/spring/application-local.yml`，不作为第五套部署环境；配置优先级、禁止硬编码清单与生产禁用项见 **3.7.7**。

**放什么**：环境变量模板、Spring profile 配置、功能开关。
**不放什么**：真实密钥与生产口令（`prod.env` 里的值必须为空或占位）、与代码强相关的常量（放代码）。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `config/env/prod.env` 中 `FL_DB_PASSWORD=` | `prod.env` 中 `FL_DB_PASSWORD=Fl@2026` | 密钥入仓，任何有读权限的人都能连生产库 |
| `FL_RATE_LIMIT_ENABLED=true` | `rateLimit: 开` | 变量名不符合 `FL_` 规范，布尔值用中文无法解析 |

**新手常见错误**

1. 把本地调试地址写进 `application-prod.yml` → 上线指向 localhost，服务全挂。
2. 一个模块维护自己的 `env` 文件 → 变量散落，没人数得清。
3. 用 `dev` 的配置连 `test` 的库 → 数据被污染。

**完成后检查什么**

```bash
grep -rn "password\s*[:=]\s*[^$ ]" config/env/ | grep -v "^.*=$" | wc -l   # 期望 0
diff <(cut -d= -f1 config/env/dev.env | sort) <(cut -d= -f1 config/env/prod.env | sort)  # 期望无输出（变量集合一致）
```

---

### 1.14 `monitoring/` 监控告警体系

**用途**：上线后能"看见"系统状态，出事能"叫醒"人。

```text
monitoring/
├── README.md
├── prometheus/
│   ├── prometheus.yml              # 抓取配置
│   └── rules/{slo.rules.yml,business.rules.yml,infra.rules.yml}
├── grafana/
│   ├── dashboards/{platform-overview.json,pay.json,gateway.json}
│   └── provisioning/{datasources.yaml,dashboards.yaml}
├── alertmanager/
│   ├── alertmanager.yml            # 分级路由：P1 电话 + 企微，P2 企微，P3 邮件
│   └── templates/
├── tracing/
│   └── otel-collector.yaml         # OpenTelemetry 采集（采样率、导出目标）
└── slo/
    └── slo.yaml                    # 每个服务的 SLI/SLO/错误预算
```

**放什么**：抓取配置、告警规则、仪表盘 JSON、告警路由、链路采样配置、SLO 定义。
**不放什么**：告警接收人的手机号（放 Secret）、临时手改的规则（改完必须回写仓库）。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `FL_PAY_HTTP_P95_HIGH_P2` | `告警1` | 无域、无指标、无级别，值班无法判断严重性 |
| `monitoring/grafana/dashboards/pay.json` | `dashboard-new.json` | 无归属，无法知道给谁用 |

**新手常见错误**

1. 只配 CPU/内存告警，没有业务指标 → 用户下不了单但服务器"很健康"。
2. 告警没有 Runbook → 值班收到后不知道做什么。
3. 告警阈值照抄别家 → 必须按本项目 SLO（见 5.1）设定。

**完成后检查什么**：`promtool check rules monitoring/prometheus/rules/*.yml` 通过；每条告警都能在 `docs/ops/` 找到对应的 Runbook。

---

### 1.15 `logging/` 日志管理模块

**用途**：出问题时能按 `requestId` 串起整条链路，且日志里不出现敏感信息。

```text
logging/
├── README.md                       # 日志规范：级别、字段、脱敏、保留期
├── logback/
│   ├── logback-spring.xml          # 生产：JSON 结构化 + 文件 + 控制台
│   └── logback-local.xml           # 本地：彩色精简
├── mask/
│   └── mask-rules.yaml             # 脱敏规则（手机号/身份证/银行卡/邮箱/令牌）
├── fluent-bit/
│   ├── fluent-bit.conf             # 采集配置
│   └── parsers.conf
├── loki/
│   └── retention.yaml              # 保留期：应用日志 30 天，审计日志 180 天
└── dashboards/
    └── log-search.md               # 常用查询语句（按 requestId/租户/错误码）
```

**放什么**：日志框架配置、脱敏规则、采集与保留策略、查询手册。
**不放什么**：日志文件本身、`logs/` 目录、含真实用户数据的样例日志。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `logback-spring.xml` 中 `%X{requestId}` | 日志格式里没有 requestId | 出问题无法串联一次请求的全部日志 |
| `mask-rules.yaml` 中 `mobile: '(\d{3})\d{4}(\d{4})'` | 代码里手写脱敏且只处理 11 位 | 座机、国际号码漏脱敏 |

**新手常见错误**

1. 用 `System.out.println` 打日志 → 不进日志文件、无级别、无 requestId。
2. 把整个请求体打进日志 → 请求体常含身份证、银行卡等个人信息，属直接违规。
3. 本地日志级别设成 `DEBUG` 提交上去 → 生产日志量暴涨 10 倍。

**完成后检查什么**：任意一次请求的日志能按 `requestId` 全部检索到；抽样 100 条日志，敏感字段 0 命中。

---

### 1.16 `security/` 安全合规模块

**用途**：把等保三级要求落成可执行、可检查、可举证的文件。

```text
security/
├── README.md                       # 安全基线总览 + 漏洞上报流程
├── policies/                       # 制度：账号、权限审批、日志审计、数据分级、应急响应
├── baselines/                      # 基线：镜像、K8s、数据库、Nginx（每项含检查命令与期望输出）
├── scan/                           # 扫描配置：SAST、依赖漏洞、镜像、密钥、IaC
├── keys/
│   └── key-inventory.md            # 密钥清单：有哪些、在哪注入、多久轮换（不写值）
└── evidence/                       # 证据索引（指向 docs/compliance/08-送测证据包/）
```

**放什么**：制度文件、基线检查脚本与期望输出、扫描配置、密钥清单（只有名字）。
**不放什么**：任何真实密钥、证书私钥、扫描出的漏洞详情（放缺陷系统）。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `security/baselines/k8s-baseline.md` 里写 `检查：kubectl get pods -A -o json \| jq '.items[].spec.securityContext.runAsNonRoot'` | 基线里写"应以非 root 运行" | 无法判定是否合格 |
| `security/keys/key-inventory.md` 写 `FL_JWT_SECRET / K8s Secret / 90 天` | 写 `JWT 密钥 = abcd1234` | 密钥入仓即事故 |

**新手常见错误**

1. 把安全扫描放宽规则写进分支 → 必须走 ADR 审批并记录原因。
2. 只做代码扫描不做依赖扫描 → Log4j 这类漏洞都在依赖里。
3. 审计日志允许 UPDATE/DELETE → 等保直接不通过。

**完成后检查什么**：`./scripts/compliance/check-hardcoded-secrets.sh --strict` 0 命中；依赖扫描无 `CRITICAL`；`security/keys/` 中无密钥值。

---

### 1.17 `tenant/` 多租户管理核心模块

**用途**：租户是 SaaS 的一等公民。这个模块负责"开租户、配额度、控状态、管隔离级别"。

```text
tenant/
├── README.md                       # 租户模型、状态机、隔离级别、开通流程
├── backend/                        # fl-tenant 服务（独立库 fl_tenant）
│   ├── pom.xml
│   └── src/main/java/com/fenglin/cloud/tenant/
│       ├── provision/{controller,service,dao}/   # 开通编排
│       ├── lifecycle/{controller,service,dao}/   # 状态机（试用/正式/暂停/冻结/注销）
│       ├── quota/{controller,service,dao}/       # 配额与用量
│       ├── isolation/                            # 隔离级别（L0 池化 / L1 Schema / L2 独立实例）
│       └── config/
├── frontend/                       # 租户管理页面（挂载到运营后台 admin）
│   └── src/views/{TenantListView.vue,TenantDetailView.vue,ProvisionWizard.vue}
└── docs/
    ├── 01-租户状态机.md
    └── 02-开通检查清单.md
```

**租户状态机（不得自行增删状态）**

| 状态 | 可否登录 | 可读 | 可写 | 说明 |
| --- | --- | --- | --- | --- |
| `PROVISIONING` | 否 | — | — | 初始化中，超过 10 分钟告警 |
| `ACTIVE` | 是 | 是 | 是 | 正常服务 |
| `SUSPENDED` | 仅管理员 | 是 | 否 | 欠费宽限 30 天 |
| `FROZEN` | 否 | 审计/法务可读 | 否 | 违规处置，需工单解冻 |
| `TERMINATED` | 否 | 仅导出 | 否 | 保留 90 天 |
| `PURGED` | 否 | 否 | 否 | 物理删除 + 密钥销毁 |

**放什么**：租户主数据、开通编排、配额、状态流转、隔离级别切换的代码与页面。
**不放什么**：业务域的组织/员工数据（属于 `backend/domains/hcm`）、计费金额计算（属于 `payment/`）。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `tenant/backend/.../lifecycle/TenantLifecycleService.java` | `tenant/backend/.../TenantUtil.java` | 无子模块与职责，最终变成万能工具类 |
| 状态常量 `TenantStatus.SUSPENDED` | 字符串 `"2"` | 数字状态无人能读懂，且改状态要全库搜索 |

**新手常见错误**

1. 在业务域里直接改租户表 → 租户数据只有一个写入方，必须走 `tenant` 服务。
2. 开通租户写成同步阻塞 3 分钟 → 必须异步编排 + 进度查询。
3. 停用租户只改状态不失效令牌 → 用户仍能操作 30 分钟。

**完成后检查什么**：新建租户 → 状态从 `PROVISIONING` 到 `ACTIVE`；停用后旧令牌立即 401；配额超限返回 `FL100429`。

---

### 1.18 `payment/` 支付对接模块

**用途**：把"收钱"这件事做对——下单、支付、回调、对账、退款、开票，一笔都不能错。

```text
payment/
├── README.md                       # 渠道清单、金额单位、幂等规则、对账流程
├── backend/                        # fl-payment 服务 + 渠道适配
│   ├── pom.xml
│   └── src/main/java/com/fenglin/cloud/payment/
│       ├── order/                  # 支付单（本地单号、业务单号、金额、状态机）
│       ├── channel/                # 渠道适配：wechat / alipay / unionpay / bank-transfer
│       ├── callback/               # 异步回调验签 + 幂等
│       ├── reconcile/              # 对账（T+1 下载账单、差异处理）
│       ├── refund/                 # 退款（原路退回、部分退款）
│       └── invoice/                # 发票申请与状态同步
├── frontend/                       # 收银台与支付结果页（H5，可被小程序/App 内嵌）
│   └── src/pages/{CashierView.vue,PayResultView.vue}
└── docs/
    ├── 01-支付状态机.md
    └── 02-对账差异处理.md
```

**关键约定（写进代码前先背下来）**

| 项 | 规定 |
| --- | --- |
| 金额单位 | 对外统一「分」（`long`），数据库存 `DECIMAL(20,4)` 元，换算只在边界发生 |
| 幂等键 | `业务单号 + 渠道` 唯一索引，重复下单返回同一笔支付单 |
| 回调 | 必须验签；必须幂等；处理成功返回渠道要求的报文（不是我们的 Result） |
| 对账 | 每日 T+1 拉渠道账单，差异写入 `payment_reconcile_diff`，人工处理闭环 |
| 退款 | 只能退已支付金额，累计退款 ≤ 支付金额，部分退款可多次 |
| 密钥 | 商户私钥、APIv3 密钥由 Secret 注入，绝不入仓 |

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `payment/backend/.../channel/wechat/WechatPayChannel.java` | `payment/PayHelper.java` | 无渠道分层，加渠道要改主流程 |
| 表 `payment_order`、字段 `amount_fen` | 表 `pay`、字段 `money` | 名字太泛，半年后无人知道存的是分还是元 |

**新手常见错误**

1. 用 `double` 算金额 → 0.1+0.2≠0.3，对账永远差几分钱。
2. 回调不做幂等 → 渠道重试 3 次产生 3 笔入账。
3. 把支付成功回调当成"业务成功" → 必须以主动查单结果为准，回调只做触发。

**完成后检查什么**：沙箱下单 → 支付 → 回调 → 主动查单四步状态一致；重复回调 3 次只入账 1 次；对账差异表为空或已闭环。

---

### 1.19 `admin/` 运营后台系统

**用途**：给公司内部运营、客服、财务用的管理界面。与用户端完全分离部署。

```text
admin/
├── README.md                       # 功能清单、角色、与用户端的隔离说明
├── backend/                        # 管理端接口（同一服务的 admin profile，路由 /api/admin/**）
│   └── src/main/java/com/fenglin/cloud/admin/{controller,service,dao}/
├── frontend/                       # 独立构建的管理端站点（端口 5174 / 生产 admin.{域名}）
│   ├── package.json
│   ├── index.html
│   └── src/{views/,components/,api.js,router.js}
└── docs/
    ├── 01-管理端功能清单.md
    └── 02-权限矩阵.md
```

**管理端必须与用户端隔离的 5 个维度**

| 维度 | 用户端 | 管理端 |
| --- | --- | --- |
| 域名 / 端口 | `app.{域名}` / 5173 | `admin.{域名}` / 5174 |
| 网关实例 | 8080 | 8090（同制品 `admin` profile） |
| 客户端标识 | `fl-work` | `fl-admin`（网关强校验） |
| 接口路径 | `/api/{域}/**` | `/api/admin/**`、`/api/audit/**` |
| 身份要求 | 任意有效账号 | 平台管理员 + MFA |

**放什么**：租户管理、用户与权限、审计查询、配置管理、运营工具、数据订正（需审批）。
**不放什么**：把用户端页面复制一份改颜色（应复用 `packages/ui-kit`）、绕过权限的"后门接口"。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `/api/admin/tenants/{id}/suspend` | `/api/tenants/{id}/suspend`（用户端令牌可调） | 管理动作暴露在用户端网关，越权风险 |
| `admin/frontend/src/views/TenantListView.vue` | `admin/frontend/src/views/tenant.vue` | 命名过于笼统，页面多了无法区分 |

**新手常见错误**

1. 管理端接口不加 `admin:` 权限点前缀 → 权限矩阵无法区分端。
2. 管理端与用户端共用登录页 → 客户端标识校验失效。
3. 管理端做"数据订正"不留审计 → 等保要求所有管理操作可追溯。

**完成后检查什么**：用用户端令牌调 `/api/admin/**` 返回 403；管理端登录强制 MFA；每次管理动作在审计表可查。

---

### 1.20 `support/` 客户支持系统

**用途**：客户报问题、我们答复、SLA 计时、知识沉淀，全流程留痕。

```text
support/
├── README.md                       # 工单模型、SLA 规则、升级路径
├── backend/                        # fl-support 服务
│   └── src/main/java/com/fenglin/cloud/support/
│       ├── ticket/                 # 工单：创建、分派、回复、关闭、重开
│       ├── sla/                    # SLA 计时与超时升级
│       ├── knowledge/              # 知识库文章与检索
│       └── notify/                 # 通知（企微/邮件/站内信）
├── frontend/
│   ├── admin/                      # 客服工作台（挂 admin 站点）
│   └── portal/                     # 客户自助门户（H5）
└── docs/
    ├── 01-工单分级与SLA.md
    └── 02-升级路径.md
```

**与 CRM 服务工单的边界（避免重复建设）**

| 系统 | 管什么 | 不管什么 |
| --- | --- | --- |
| `backend/domains/crm` 服务工单 | 客户业务侧的售后受理（与订单、合同关联） | 平台故障、账号问题、产品缺陷 |
| `support/` | 平台侧支持请求：故障、账号、配置、产品缺陷、需求咨询 | 与订单金额相关的售后（回 CRM） |

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `support/backend/.../sla/SlaPolicy.java` | `support/SlaUtils.java` | 无子模块，SLA 规则散落 |
| 工单号 `SP-20261230-0001` | 工单号 `1` | 无法从单号看出日期与类型 |

**新手常见错误**

1. 工单只存"标题 + 内容"，不存环境、租户、requestId → 无法定位。
2. SLA 只写文档不写代码 → 超时无人知道，只能靠客户催。
3. 知识库与 `TROUBLESHOOTING.md` 两套内容 → 必须单向引用，避免不一致。

**完成后检查什么**：提交一个 P1 工单，5 分钟内触发通知并开始计时；超时后自动升级到上级；关闭时强制填写解决方案。

---

### 1.21 `analytics/` 数据埋点 与 `statistics/` 统计分析

**用途**：`analytics/` 记录"用户做了什么"，`statistics/` 把记录算成"经营指标"。

```text
analytics/
├── tracking-plan.yaml              # 埋点总表：事件名、触发时机、参数、页面、负责人
├── schemas/                        # 事件 JSON Schema（与总表同名同版本）
├── collector/                      # 采集服务（接收、校验、落库/落仓）
│   └── src/main/java/com/fenglin/cloud/collect/{controller,service,dao}/
└── docs/01-埋点规范.md

statistics/
├── metrics.yaml                    # 指标字典：口径、公式、维度、刷新频率、负责人
├── sql/                            # 每个指标一份 SQL + 口径说明
├── jobs/                           # 定时任务（T+1 汇总、实时聚合）
├── dashboards/                     # 看板定义（图表、维度、权限）
└── docs/01-指标口径说明.md
```

**放什么**：埋点总表、事件 Schema、采集服务、指标定义与 SQL、看板定义。
**不放什么**：原始用户行为明细导出（含个人信息）、无口径说明的"临时报表"。

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| 事件 `mp_pay_payroll_view`（端_模块_动作） | `click1` | 无法判断端与业务，也无法复用 |
| 指标 `payroll_amount_month` | `总金额` | 中文指标名无法在 SQL 与看板里引用 |
| `statistics/sql/payroll_amount_month.sql` | `statistics/sql/新建查询.sql` | 无归属，无法维护 |

**新手常见错误**

1. 埋点参数里传手机号、姓名原文 → 个人信息违规，必须传哈希或不传。
2. 同名事件在三端参数不同 → 统计时对不齐，必须由 `tracking-plan.yaml` 统一。
3. 指标没有口径说明 → 两个报表两个数，业务不再信任数据。

**完成后检查什么**：核心流程（登录 → 打开应用 → 完成一次业务操作）埋点 100% 覆盖；同一指标在看板与 SQL 结果一致；上报失败不影响业务（异步 + 丢弃）。

---

### 1.22 版本管理配置与变更日志

**用途**：让"现在是什么版本、这个版本改了什么、怎么退回上一个版本"三个问题随时能答。

| 文件 / 目录 | 作用 | 必须做到 |
| --- | --- | --- |
| `.gitignore` | 忽略编译产物、本地密钥、日志、IDE 文件 | 包含 `target/`、`node_modules/`、`dist/`、`.env`、`*.log`、`.idea/` |
| `.gitattributes` | 统一换行（LF）、标记二进制 | `* text=auto eol=lf`；`*.png binary`；`*.jar binary` |
| `.editorconfig` | 统一缩进与编码 | Java/Vue：4 空格；YAML：2 空格；`charset = utf-8`；`insert_final_newline = true` |
| `VERSION` | 当前版本号唯一来源 | 内容只有一行，如 `1.4.0` |
| `CHANGELOG.md` | 按版本倒序的变更记录 | 每版含「新增/修复/变更/移除/安全」五节，链接对应 PR |
| `changelog/unreleased/` | 未发布变更碎片 | 每个 `feat`/`fix` PR 一个文件，命名 `{PR号}-{类型}.md` |
| `.versionrc.json` | 版本号自增与日志生成规则 | `tagPrefix: "v"`，分节标题与 `CHANGELOG.md` 一致 |

**变更碎片模板**（`changelog/unreleased/1234-feat.md`）：

```markdown
- 类型: feat
- 模块: payment
- 说明: 新增微信支付 Native 下单，支持订单超时自动关单
- 影响: 新增接口 POST /api/payment/orders；不改动既有接口
```

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `changelog/unreleased/1234-feat.md` | `changelog/改动.md` | 无 PR 号，发版后无法清理也无法追溯 |
| `CHANGELOG.md` 中 `## [1.4.0] - 2026-12-30` | `## 更新` | 无版本号与日期，无法对应发布记录 |

**新手常见错误**

1. 手改 `CHANGELOG.md` 覆盖历史 → 只能追加，历史由 Git 保证。
2. `VERSION`、`pom.xml`、Git tag 三处不一致 → 发布脚本必须校验三者一致。
3. 提交 `target/` 或 `dist/` → 仓库迅速膨胀到几个 GB。

**完成后检查什么**

```bash
grep -c "^## \[" CHANGELOG.md        # 期望 ≥ 1
cat VERSION                          # 期望 x.y.z
git describe --tags --abbrev=0       # 期望 v{x.y.z}，与 VERSION 一致
git ls-files | grep -E "target/|node_modules/|dist/" | wc -l   # 期望 0
```

---

### 1.23 `CONTRIBUTING.md`、`TROUBLESHOOTING.md` 与根级文件

| 文件 | 必须写的内容 | 判定 |
| --- | --- | --- |
| `README.md` | 产品定位、技术栈、目录结构、5 分钟快速开始、常见问题入口、联系方式 | 新人照做 30 分钟内跑通 |
| `CONTRIBUTING.md` | 分支模型、提交规范、PR 流程、评审清单、代码风格、本地检查命令 | 与第 3 章一致，不写第二套 |
| `TROUBLESHOOTING.md` | ≥ 10 条高频问题，每条「现象 / 原因 / 排查步骤 / 解决」 | 每条能被复现并验证解决 |
| `SECURITY.md` | 漏洞上报邮箱、支持版本、响应时限、禁止事项 | 高危 72 小时内响应 |
| `Makefile` | `make help` 列出全部命令：`dev`、`test`、`build`、`lint`、`up`、`down`、`smoke`、`release` | 每条命令可直接执行 |

**TROUBLESHOOTING.md 条目模板**

```markdown
### 现象：启动报 `tenant context missing`
- 原因：请求走了过滤器开放路径，但业务代码要求租户上下文。
- 排查步骤：
  1. 看请求路径是否在 `OPEN_PREFIXES` 中（登录、回调、actuator）。
  2. 看网关是否注入了 `X-FL-Tenant` 头：`curl -v` 观察请求头。
  3. 看日志中 `requestId` 对应的完整链路。
- 解决：开放接口不要调用需要租户的 service；或补齐令牌后重试。
```

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `TROUBLESHOOTING.md` 一节一个问题，标题即现象 | `问题记录.md` 里混着待办、闲聊、会议记录 | 无法检索，也无法作为知识库 |
| `make test` 一条命令跑全部单测 | `Makefile` 里 20 个 undocumented target | 新人不知道用哪个 |

---

### 1.24 新增一个业务域的 11 步操作 + 结构验收

**具体做什么**：从零建出能启动、能建表、能调通、能构建前端的业务域骨架（示例：新增质量域 `qms`）。

**一步一步怎么做**：

1. 建分支：

   ```bash
   git checkout main && git pull --rebase
   git checkout -b feature/FL-000-qms-scaffold
   ```

2. 复制结构最完整的域作为模板：

   ```bash
   cp -r backend/domains/pay backend/domains/qms
   rm -rf backend/domains/qms/target
   ```

3. 改 `pom.xml`：`artifactId` 与 `name` 改为 `fl-biz-qms`。

4. 改包名与目录（`com/fenglin/cloud/pay` → `com/fenglin/cloud/qms`）：

   ```bash
   cd backend/domains/qms/src
   find . -name "*.java" -exec sed -i 's/com\.fenglin\.cloud\.pay/com.fenglin.cloud.qms/g' {} +
   ```

5. 改启动类（`QmsApplication`）与 `application.yml`：`spring.application.name: fl-biz-qms`，端口取下一个未占用值（平台已用 8081~8105、8090，新域从 `8110` 起）。

6. 根 `pom.xml` 的 `<modules>` 增加 `<module>backend/domains/qms</module>`。

7. 写 `db/migration/V1__init.sql`：建主表，必须有 `id`、`tenant_id`、`created_at`、`updated_at`、`created_by`、`is_deleted`。

8. 写 `db/postgresql/V100__qms_rls.sql`：照 3.8 的模板，把表名换成你的表。

9. 网关加路由：`platform/gateway` 的 `application.yml` 增加 `id: qms`、`uri: ${FL_QMS_URI:http://localhost:8110}`、`predicates: Path=/api/qms/**`。

10. 建前端应用：复制 `frontend/apps/pay-app` 为 `frontend/apps/qms-app`，改 `name` 为 `@fl/qms-app`、端口 `5190`，在根 `package.json` 的 `workspaces` 与 `build` 脚本登记。

11. 补 4 件文档与契约：`docs/delivery/qms/`（12 件模板）、`docs/api/qms-api.md`、事件 Schema `analytics/schemas/` 外的业务事件放 `docs/api/events/`、`backend/domains/qms/README.md`。

**完成后检查什么**

```bash
mvn -B -pl backend/domains/qms -am verify
mvn -B -pl backend/domains/qms spring-boot:run       # 期望 Started QmsApplication
curl -s http://localhost:8110/actuator/health        # 期望 {"status":"UP"}
npm run build -w @fl/qms-app                         # 期望构建成功
./scripts/check-structure.sh                         # 期望 结构验收 OK
```

**合格判定标准**：上面 5 条全部符合期望；PR 里能看到网关路由、迁移脚本、RLS 脚本三处 diff；`git status` 无 `target/`、`node_modules/`。

**结构验收脚本**（放 `scripts/check-structure.sh`，可直接使用）：

```bash
#!/usr/bin/env bash
# 结构验收：失败项逐条打印，有失败退出码 1
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1
fail=0
need=(README.md CONTRIBUTING.md CHANGELOG.md TROUBLESHOOTING.md SECURITY.md VERSION Makefile
      pom.xml package.json checkstyle.xml .gitignore .gitattributes .editorconfig .env.example
      docs frontend backend infra deploy .github .ci packages sdk integrations config
      monitoring logging security tenant payment admin support analytics statistics changelog tests)
for p in "${need[@]}"; do [ -e "$p" ] || { echo "缺少: $p"; fail=1; }; done

bad=$(find . -maxdepth 2 -type d -not -path "./.git*" -not -path "*/node_modules*" \
      -not -path "*/target*" | grep -E "[A-Z_]| " || true)
[ -z "$bad" ] || { echo "目录名不合规:"; echo "$bad"; fail=1; }

for d in backend/domains/*/; do
  [ -f "${d}README.md" ] || { echo "缺少域说明: ${d}README.md"; fail=1; }
done

[ -n "$(find backend -path '*db/migration/V*.sql' -print -quit)" ] || { echo "没有迁移脚本"; fail=1; }

if git ls-files | grep -qE "target/|node_modules/|dist/"; then
  echo "仓库包含构建产物"; fail=1
fi

[ $fail -eq 0 ] && echo "结构验收 OK"
exit $fail
```

**合格判定标准**：脚本在干净 clone 上输出 `结构验收 OK`；故意删掉一个 `backend/domains/*/README.md` 后应报错并返回非 0。

---
## 第 2 章 开发流程（11 个阶段）

> 本章是一条传送带：需求从左边进去，可上线的版本从右边出来。每个阶段固定 11 个内容块，缺任何一个块视为该阶段未完成。

### 2.0 流程总览

| 序号 | 阶段 | 输出主件 | 门禁 | 主责 | 复核 |
| --- | --- | --- | --- | --- | --- |
| 2.1 | 需求调研 | 需求规格说明书（PRD） | G0 | 产品经理 | 平台架构师 + 交付 |
| 2.2 | 产品原型设计 | 三端原型 + 交互说明 + 走查记录 | G1 | 产品 + 设计 | 前端负责人 |
| 2.3 | 技术选型决策 | 选型对比表 + ADR | G2（前半） | 平台架构师 | 技术委员会 |
| 2.4 | 系统架构设计 | 架构设计 + OpenAPI + 事件 Schema + 数据模型 | G2 | 平台架构师 | 研发负责人 |
| 2.5 | 开发环境搭建 | 本机可运行环境 | — | 开发本人 | 结对同事 |
| 2.6 | 迭代开发执行 | 可运行代码 + PR | G3、G4 | 开发 | 评审人 2 名 |
| 2.7 | 单元测试 | 单测 + 覆盖率报告 | G5（前半） | 开发 | 测试 |
| 2.8 | 集成测试 | 集成用例 + 测试报告 | G5 | 测试 | 开发 |
| 2.9 | UAT 用户验收测试 | UAT 记录 + 客户签字 | G6 | 交付 + 客户 | 产品 |
| 2.10 | 预发布环境验证 | 验证报告 + 回滚演练记录 | G7 | 发布经理 | 运维 + 安全 |
| 2.11 | 正式上线发布 | 发布单 + 上线记录 + 观察报告 | G8 | 发布经理 | 值班负责人 |

**全流程通用禁令（任何阶段都不得违反）**

1. 需求未定稿不开工；接口未定稿不并行开发。
2. 未经 CI 通过不合并；未经预发布验证不上生产。
3. 任何"临时方案"必须写 ADR 并写明退出时间。
4. 任何结论必须落文档或 PR 评论，口头结论无效。

---

### 2.1 阶段一：需求调研

**阶段目标**：把客户口头的业务诉求，变成开发能逐条实现、测试能逐条验收的需求规格说明书。

**输入清单**

| 输入 | 提供方 | 没有会怎样 |
| --- | --- | --- |
| 客户业务背景与现状流程说明 | 客户 / 售前 | 做出来的功能与实际业务不符 |
| 现有系统或表格样例 | 客户 | 字段定义缺失，反复返工 |
| 用户角色清单与人数 | 客户 | 权限与并发设计无依据 |
| 合同/订单中的交付约定 | 商务 | 验收标准与合规要求遗漏 |
| 公司现有产品能力清单 | 产品 | 重复建设已有能力 |

**输出清单 + 模板**

| 输出 | 位置 | 模板要点 |
| --- | --- | --- |
| 需求规格说明书 | `docs/prd/PRD-{需求号}-{中文名}.md` | 背景、目标、角色、流程、功能清单、字段、验收标准、非功能要求 |
| 现状与目标流程图 | 同文件内（mermaid 或图片） | 标出"系统替代的步骤"与"保持不变的步骤" |
| 角色权限表 | 同文件内 | 角色 × 功能 × 可读/可写 |
| 非功能要求表 | 同文件内 | 并发人数、响应时间、数据保留年限、部署形态 |

PRD 模板骨架（可直接复制）：

```markdown
# PRD-{需求号} {需求名称}

## 1 背景与目标
- 现状：
- 目标（可量化）：

## 2 角色与权限
| 角色 | 能做什么 | 不能做什么 |

## 3 业务流程
（现状流程图 / 目标流程图）

## 4 功能清单
| 编号 | 功能名 | 角色 | 前置条件 | 主流程 | 异常流程 | 验收标准 |

## 5 数据字段
| 字段 | 类型 | 必填 | 取值范围 | 说明 |

## 6 非功能要求
| 项 | 指标 |

## 7 不在本期范围
```

**责任人角色**：产品经理（主责）、平台架构师（技术可行性）、交付经理（客户沟通）、测试负责人（可测性）。

**一步一步操作指引**

1. 约两场访谈：业务负责人 60 分钟、一线操作人员 45 分钟；全程录音（征得同意）。
2. 让客户按现有做法完整演示一遍，记录"谁在什么节点做什么、用什么表格、多久一次"。
3. 画现状流程图，再画目标流程图，逐条标注"被系统替代 / 保持人工"。
4. 列角色清单，每个角色写"能看什么、能改什么、不能做什么"。
5. 把每个功能拆成一行，填满功能清单 7 列；异常流程至少 1 条。
6. 写非功能要求，全部用数字：并发人数、单次操作可等待时间、数据保留年限、是否需要私有化。
7. 按模板写入 `docs/prd/PRD-{需求号}-{名}.md`，提交 PR。
8. 组织评审会：产品、架构、前端、后端、测试、交付六方逐条过，有异议当场改。
9. 评审通过后在需求单贴 PR 链接，状态改「待排期」。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 用"体验流畅""性能要好"当验收标准 | 无法判定是否合格，上线后必扯皮 |
| 只写正常流程 | 缺陷 80% 出在异常分支 |
| 需求里出现"等等""类似""优化一下" | 每个人理解不同，实现必然偏差 |
| 直接照搬客户给的界面截图当需求 | 界面是 2.2 的输出，需求先定业务结果 |
| 口头答应客户加需求 | 无记录、无评估，排期崩塌 |

**合格判定标准（勾选，全勾才过 G0）**

- [ ] 每个功能都有编号、角色、主流程、至少 1 条异常流程、可判定的验收标准
- [ ] 每个角色都有明确的"不能做什么"
- [ ] 非功能要求全部是数字
- [ ] 已确认不与现有产品能力重复（重复则写明复用哪个）
- [ ] 六方评审记录在 PR 评论或会议纪要中
- [ ] 文件位于 `docs/prd/`，命名符合规范

**工具链与配置要点**

| 工具 | 用途 | 配置要点 |
| --- | --- | --- |
| Markdown 编辑器（VS Code） | 写 PRD | 装 Markdown All in One，支持目录生成 |
| mermaid | 画流程图 | 直接写在 md 里，Git 可 diff |
| 会议录音转写 | 访谈记录 | 转写文本存 `docs/prd/assets/`，脱敏后提交 |
| 需求管理（Jira/禅道） | 需求单与状态 | 单号即 PRD 文件名中的 `{需求号}` |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 客户说"这不是我要的" | 需求只写了功能名，没写业务结果 | 对照功能清单逐条问"这条达成后业务上有什么变化" | 补验收标准，重过评审 |
| 开发说"需求没法做" | 非功能要求缺失或矛盾 | 检查并发、响应时间、数据量是否有数字 | 补数字后请架构师出方案 |
| 两个角色权限冲突 | 角色表只写了"能做什么" | 检查是否写了"不能做什么" | 补禁止项，用三员分离原则裁决 |

**风险规避要点**

1. 客户关键人未参与访谈 → 结论不被认可，必须确认最终签字人参与。
2. 需求跨多个域但未拆分 → 按域拆成多条需求单，各自走流程。
3. 涉及个人信息 → 提前做数据分类分级，明确哪些字段必须脱敏、加密。

**典型场景参考示例**

> 客户诉求："每个月 HR 要手工算 3000 人的工资，要两天，还老算错。"
>
> 转化为需求：功能「月度算薪」——角色：薪酬专员（发起/计算）、财务主管（审批）、员工（查看本人工资条）；主流程：导入考勤月结 → 系统按薪资档案与社保配置计算 → 生成工资表 → 提交审批 → 审批通过生成工资条与银行代发文件；异常流程：① 考勤未月结不允许计算 ② 工资表已锁定不允许重算 ③ 同一员工重复发薪条拦截；验收标准：3000 人计算 ≤ 60 秒，误差为 0，重复发薪条被拦截并提示单号；非功能：并发 50 人同时查询，列表打开 ≤ 1 秒。

---

### 2.2 阶段二：产品原型设计（三端）

**阶段目标**：在写代码前，让客户在三端原型上把主流程完整点一遍并签字确认。

**输入清单**

| 输入 | 提供方 |
| --- | --- |
| 已评审通过的 PRD | 产品 |
| 角色与使用场景清单（谁用哪一端） | 产品 |
| 公司设计令牌（色板、字号、间距） | 设计 |
| 平台官方设计规范（见 4.16~4.18） | 前端负责人 |

**输出清单 + 模板**

| 输出 | 位置 | 模板要点 |
| --- | --- | --- |
| 三端信息架构图 | `docs/design/` | 一端一张，一级入口 ≤ 5 个 |
| 三端原型（可点击） | 设计工具 + 导出链接 | 每页含编号 |
| 三端页面清单表 | `docs/delivery/{域}/05-UIUX设计.md` | 页面编号/页面名/端/角色/入口/关键操作/对应接口 |
| 交互说明 | 同文件 | 每个可点元素的跳转、加载、失败、空数据表现 |
| 设计走查记录 | 同文件 | 逐页勾选检查项，记录问题与整改结论 |

页面清单表模板：

```markdown
| 页面编号 | 页面名 | 端 | 角色 | 入口 | 关键操作 | 对应接口 | 四种状态是否齐备 |
| --- | --- | --- | --- | --- | --- | --- | --- |
| MP-01 | 打卡首页 | 小程序 | 员工 | 底部 Tab 第 1 项 | 打卡、查看记录 | POST /api/hcm/attendance/clock | 是 |
| APP-03 | 待办审批 | 原生 App | 主管 | 底部 Tab 第 2 项 | 同意、驳回、加签 | POST /api/workbench/todos/{id}/approve | 是 |
| H5-02 | 报价填写 | H5 | 供应商 | 短信链接 | 填价、上传附件、提交 | POST /api/scm/quotes | 是 |
```

**责任人角色**：产品经理（主责）、UI/UX 设计师、前端负责人（可行性）、测试（可测性）。

**一步一步操作指引**

1. 按 PRD 角色表确定每端的使用人群，写清"这个角色主要用哪一端、为什么"。
2. 画每端信息架构树，一级入口不超过 5 个（依据 4.16~4.18 各端导航规范）。
3. 画低保真线框：只画区块、字段、按钮，不纠结颜色。
4. 按 4.16（小程序）、4.17（App）、4.18（H5）的硬指标做高保真。
5. 为每个列表页补四种状态：空、加载中、加载失败、无权限。
6. 为每个表单页补三种状态：校验失败、提交中、提交成功/失败。
7. 写交互说明：点击后去哪、加载显示什么、失败提示什么、返回上一页规则。
8. 输出页面清单表，逐行确认"是否能对应到接口"。
9. 设计走查会：前端、测试、产品逐页过，逐条勾选 4.16~4.18 的验收清单。
10. 客户在原型上点完主流程，签署确认页（截图 + 签字）归档到 `docs/design/`。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 只做 H5 原型，另两端靠"适配" | 小程序有胶囊按钮与 tabBar，App 有系统手势与安全区，布局完全不同 |
| 底部导航放 6 个入口 | 小程序与 iOS 都限制 2~5 个 |
| 只画有数据的页面 | 空列表是新人最容易做崩的页面 |
| 点击区小于 44×44pt / 48×48dp | 违反 HIG 与 Material，走查不通过 |
| 交互说明写"点击后进入详情页"就结束 | 未说明加载、失败、无权限，开发只能猜 |

**合格判定标准（勾选）**

- [ ] 三端都有原型，页面清单 100% 覆盖 PRD 功能
- [ ] 每页有编号，且能对应到接口或明确"纯展示"
- [ ] 每个列表页四种状态齐备，每个表单页三种状态齐备
- [ ] 点击区、字号、导航结构符合 4.16~4.18 的硬指标
- [ ] 设计走查记录完整，问题项有整改结论
- [ ] 客户签字确认件已归档

**工具链与配置要点**

| 工具 | 用途 | 配置要点 |
| --- | --- | --- |
| Figma / 墨刀 / Axure | 原型与高保真 | 建立组件库与设计令牌，与 `packages/design-tokens` 对齐 |
| 微信开发者工具 | 小程序真机预览 | 预览时选"真机调试"，观察胶囊避让与安全区 |
| Xcode Simulator | iOS 走查 | 至少覆盖 iPhone SE（小屏）与 Pro Max（大屏） |
| Android Studio Emulator | Android 走查 | 至少覆盖 360dp 与 411dp 两种宽度 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 小程序页面被胶囊按钮遮挡 | 顶栏高度按 44px 固定写死 | 真机查看胶囊位置 | 用 `wx.getMenuButtonBoundingClientRect()` 动态计算顶栏高度 |
| App 底部按钮被 Home 指示条盖住 | 未处理安全区 | 模拟器切到全面屏机型 | 底部加 `safeAreaInsets.bottom` 或 CSS `env(safe-area-inset-bottom)` |
| H5 在微信内打开顶部被工具栏压缩 | 用了 100vh | 微信内打开对比高度 | 用 `min-height: 100%` + `padding-bottom: env(safe-area-inset-bottom)` |
| 客户不认原型 | 原型不可点击、只有静态图 | 检查是否可完整走通主流程 | 补可点击链路，让客户自己点一遍 |

**风险规避要点**

1. 三端同时做高保真 → 先定小程序（使用频率最高），其余两端复用组件与文案。
2. 设计令牌未定 → 先出 `packages/design-tokens/tokens.json`，再出页面。
3. 客户提出"再加一个 tab" → 走变更单，评估导航规范与开发量。

**典型场景参考示例**

> 报销拍照场景：小程序端底部 Tab「报销」→ 点击「新建」→ 调起相机（`wx.chooseMedia`）→ 图片压缩至 ≤ 500KB → 上传（分片 + 断点续传）→ OCR 自动填金额与发票号 → 用户确认 → 提交。四种状态：空（"还没有报销单，去新建"）、加载（骨架屏）、失败（"上传失败，点击重试"）、无权限（"你所在部门未开通报销，请联系管理员"）。

---

### 2.3 阶段三：技术选型决策

**阶段目标**：对"是否引入一个新框架/中间件/云服务"给出有书面依据的结论，避免个人偏好绑架项目。

**输入清单**

| 输入 | 提供方 |
| --- | --- |
| 需求的技术约束（能力、规模、合规） | 产品 + 架构 |
| 现有技术栈清单与版本 | 架构 |
| 团队技能盘点 | 研发负责人 |
| 候选方案资料与许可协议 | 架构 |

**输出清单 + 模板**

| 输出 | 位置 |
| --- | --- |
| 选型对比表 | ADR 内 |
| 架构决策记录（ADR） | `docs/architecture/adr/ADR-{编号}-{短名}.md` |
| 技术栈表更新 | `docs/architecture/` |
| 依赖版本锁定 | `pom.xml` / `package.json` |

ADR 模板骨架：

```markdown
# ADR-{编号} {决策标题}

## 状态
已采纳 / 已拒绝 / 有条件采纳（条件：…）

## 背景
（要解决什么问题，约束是什么：规模、合规、团队）

## 候选方案
| 方案 | 说明 | 加权得分 |
| A 现有能力扩展 | | |
| B 引入 X | | |

## 评分维度与权重
功能匹配 30% / 运维成本 20% / 团队熟悉度 15% / 社区与维护 15% / 许可与成本 10% / 安全合规 10%

## 结论
选择 …，因为 …

## 后果
正面：… 负面：… 退出条件：当 … 时改用 …

## 评审记录
（参与人、日期、异议与处理）
```

**责任人角色**：平台架构师（主责）、运维负责人（可运维性）、安全负责人（合规一票否决）、研发负责人（团队可行性）。

**一步一步操作指引**

1. 写清约束：必须支持的能力、规模（QPS、数据量、租户数）、合规（等保三级、数据不出境）、团队技能。
2. 列出 ≥ 2 个候选，其中必须包含「不引入，用现有能力实现」。
3. 按 6 个维度打分（1~5 分），算加权总分。
4. 设一票否决项：不满足合规、无长期维护、许可不允许商用 → 直接淘汰。
5. 写 ADR，重点写"为什么不选另一个"和"什么情况下换掉它"。
6. 技术委员会评审，结论只能是采纳 / 拒绝 / 有条件采纳。
7. 采纳后更新技术栈表，并在 `pom.xml` 或 `package.json` 锁定精确版本（禁止 `LATEST`、`^`）。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 以"社区很火"为唯一理由 | 与项目约束无关，热度不等于可维护 |
| 同类能力引入两套（两套缓存、两套 MQ） | 运维复杂度翻倍，故障排查困难 |
| 选只有一个人会用的技术 | 该人离职即成为遗留系统 |
| 不写退出条件 | 三年后无人敢替换 |

**合格判定标准（勾选）**

- [ ] ADR 已合并，包含候选对比、评分、结论、后果、退出条件
- [ ] 合规项明确通过（安全负责人签字）
- [ ] 版本已锁定精确号
- [ ] 技术栈表已更新
- [ ] 没有与现有栈重复的能力

**工具链与配置要点**

| 工具 | 用途 |
| --- | --- |
| `mvn dependency:tree` | 检查是否引入重复能力（如两个 JSON 库） |
| `npm ls` | 检查前端重复依赖 |
| OWASP Dependency-Check | 检查候选组件的已知漏洞 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 引入后打包体积暴涨 | 传递依赖过多 | `mvn dependency:tree -Dincludes=` | 用 `exclusion` 排除，或换轻量方案 |
| 与现有版本冲突 | 版本未锁定 | `mvn dependency:tree` 看冲突 | 在父 `dependencyManagement` 统一版本 |
| 上线后运维不会用 | 选型未评估运维成本 | 查 ADR 是否写了运维方案 | 补运维手册，或更换方案 |

**风险规避要点**

1. 新组件必须有"降级方案"（如缓存不可用时直连数据库）。
2. 引入前在预发布环境做一次压测，验证宣称的性能。
3. 商业组件必须确认许可范围与到期续费责任人。

**典型场景参考示例**

> 需求：报表查询要支持 10 万行聚合，P95 ≤ 1.5s。候选：A 现有 PostgreSQL 加索引；B 引入 ClickHouse。结论：A 对 10 万行以内可达标（实测 P95 800ms），B 运维成本高且团队无人熟悉 → 采纳 A，退出条件为"单报表数据量超过 500 万行或并发报表用户超过 200 人"。

---

### 2.4 阶段四：系统架构设计

**阶段目标**：在写第一行业务代码前，把边界、数据、接口、事件四件事定死并合并进主干。

**输入清单**

| 输入 | 提供方 |
| --- | --- |
| 已评审 PRD | 产品 |
| 现有架构文档与域边界 | 架构 |
| 性能指标基线（`docs/architecture/04-性能指标与SLO.md`） | 架构 |
| 部署形态要求（SaaS / 私有化 / 混合） | 商务 + 架构 |

**输出清单 + 模板**

| 输出 | 位置 | 要点 |
| --- | --- | --- |
| 调用关系图 | `docs/architecture/` 或域交付文档 | 标出跨域调用点与同步/异步 |
| ER 图与表结构 | `docs/delivery/{域}/03-数据库设计.md` | 每表含 `tenant_id` 与审计字段 |
| 迁移清单 | 同文件 | `V{n}__*.sql` 与 RLS 脚本列表 |
| OpenAPI 契约 | `docs/api/{域}.yaml`（或 `sdk/` 引用） | 路径、参数、响应、错误码、分页、幂等 |
| 事件 Schema | `docs/api/events/fl.{域}.{实体}.{动作}.v1.schema.json` | 含 `eventId/version/tenantId/occurredAt/traceId/payload` |
| 权限点清单 | `docs/delivery/{域}/02-功能与工作流设计.md` | `{域}:{资源}:{动作}` |
| 性能目标 | 同文件 | 每个新增接口的 P95 数值 |

**责任人角色**：平台架构师（主责）、研发负责人、测试负责人、安全负责人。

**一步一步操作指引**

1. 定边界：这个需求属于哪个域？是否需要中台新增能力？画调用关系图。
2. 定数据模型：画 ER 图，逐表列字段、类型、索引、唯一约束。
3. 自检铁律 1：每张业务表是否都有 `tenant_id`、`created_at`、`updated_at`、`created_by`、`is_deleted`。
4. 定迁移：新表写 `V{n}__*.sql`；需要隔离的写 `V1xx__{域}_rls.sql`；版本号 = 当前最大 + 1。
5. 定接口契约：先写 OpenAPI，包含示例请求与示例响应、错误码表。
6. 定事件契约：需要通知别人的动作，写 JSON Schema 与消费方清单。
7. 定权限点：列出权限点表，标注每个权限点对应哪个角色。
8. 定性能目标：每个新接口写 P95，超时时间，限流阈值。
9. 提交"只含文档与契约"的 PR，评审通过先合并（契约先行）。
10. 合并后再开代码分支。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 先写代码后补契约 | 前后端必然对不上，返工成本最高 |
| 表里留 `ext1`、`remark2` | 半年后无人知道存什么，成为垃圾字段 |
| 用同步调用串起 5 个服务 | 一次慢全链慢，故障放大 |
| 跨域直连数据库 | 破坏域边界，无法独立部署 |
| 只画正常时序，不画失败与重试 | 幂等与补偿设计缺失 |

**合格判定标准（勾选，全勾才过 G2）**

- [ ] 契约 PR 已合并，`redocly lint` 0 error
- [ ] 业务表 100% 含租户字段与审计字段
- [ ] 0 处跨库直连、0 处跨域 import
- [ ] 每个新增接口有 P95 目标与超时时间
- [ ] 每个跨域调用标注同步或异步，异步写明事件名与消费方
- [ ] 权限点清单与角色矩阵已评审
- [ ] 架构师 + 研发负责人 + 测试负责人签署

**工具链与配置要点**

| 工具 | 用途 |
| --- | --- |
| draw.io / mermaid | ER 图与调用关系图（优先 mermaid，可 diff） |
| Redocly CLI | OpenAPI 校验与文档生成 |
| JSON Schema Validator（ajv） | 事件 Schema 校验 |
| Flyway | 迁移脚本管理 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 契约与代码不一致 | 契约合并后又被改 | 跑契约测试 | 以契约为准改代码，或走变更流程改契约 |
| 上线后 SQL 慢查询 | ER 设计时未考虑查询路径 | `EXPLAIN ANALYZE` 看执行计划 | 按"租户 + 过滤 + 排序"补复合索引 |
| 事件消费重复 | 未设计幂等 | 查消费者是否按 `eventId` 去重 | 加唯一索引 + 幂等表 |
| 跨域数据不一致 | 用了同步调用且无补偿 | 查调用链是否有失败重试 | 改为事件驱动 + 最终一致 |

**风险规避要点**

1. 大表（> 100 万行）加索引必须用 `CREATE INDEX CONCURRENTLY`，否则锁表。
2. 事件必须可重放，消费方必须幂等。
3. 涉及金额、库存、名额的写操作必须加行锁或乐观锁。

**典型场景参考示例**

> 需求：报销单审批通过后，财务要自动生成凭证。设计：报销域在审批通过时同事务写 Outbox 事件 `fl.expense.claim.approved.v1`；财务域订阅该事件，按 `eventId` 幂等生成凭证；事件失败重试 3 次后进死信表并告警。跨域不直连数据库，不共享表。

---

### 2.5 阶段五：开发环境搭建

**阶段目标**：把个人电脑变成能编译、能启动、能跑测试、能连数据库的开发机，并跑通一次完整闭环。

**输入清单**

| 输入 | 来源 |
| --- | --- |
| 仓库访问权限（SSH Key 已登记） | 研发负责人 |
| `.env.example` | 仓库 |
| JDK / Maven / Node 版本要求 | `pom.xml`、`package.json` |
| 本地端口分配表 | `.env.example` 注释 |

**输出清单**

| 输出 | 判定 |
| --- | --- |
| 本机环境（JDK 21、Maven 3.9+、Node 22、Docker、psql、IDE） | 每条版本命令输出符合要求 |
| 本地可运行的完整服务 | `/actuator/health` 返回 `UP` |
| 一次成功的前端热更新 | 改一个字，浏览器自动刷新 |
| 一次成功的提交与撤销 | `git diff` 只出现预期改动 |

**责任人角色**：开发本人（主责）、结对同事（复核）、运维（提供镜像与代理配置）。

**一步一步操作指引**

**第 1 步：确认机器条件**：内存 ≥ 16GB（推荐 32GB），磁盘可用 ≥ 50GB；Windows 必须装 WSL2，所有命令在 WSL 的 Ubuntu 中执行。

**第 2 步：安装 JDK 21**

```bash
# macOS
brew install --cask temurin@21
# Ubuntu / WSL2
sudo apt update && sudo apt install -y wget apt-transport-https gpg
sudo mkdir -p /etc/apt/keyrings
wget -qO- https://packages.adoptium.net/artifactory/api/gpg/key/public | sudo gpg --dearmor -o /etc/apt/keyrings/adoptium.gpg
echo "deb [signed-by=/etc/apt/keyrings/adoptium.gpg] https://packages.adoptium.net/artifactory/deb $(awk -F= '/^VERSION_CODENAME/{print$2}' /etc/os-release) main" | sudo tee /etc/apt/sources.list.d/adoptium.list
sudo apt update && sudo apt install -y temurin-21-jdk
java -version      # 期望 openjdk version "21.x.x"
```

**第 3 步：安装 Maven 3.9+ 并配置镜像**

```bash
brew install maven        # macOS；Ubuntu：sudo apt install -y maven
mvn -v                    # 期望 Apache Maven 3.9.x，Java version: 21
```

`~/.m2/settings.xml` 的 `<mirrors>` 中加入：

```xml
<mirror>
  <id>aliyun</id>
  <mirrorOf>central</mirrorOf>
  <url>https://maven.aliyun.com/repository/public</url>
</mirror>
```

**第 4 步：安装 Node 22 与 npm**

```bash
curl -o- https://raw.githubusercontent.com/nvm-sh/nvm/v0.40.1/install.sh | bash
source ~/.bashrc
nvm install 22 && nvm alias default 22
node -v    # 期望 v22.x.x
npm config set registry https://registry.npmmirror.com
```

**第 5 步：安装 Git 并配置**

```bash
git config --global user.name "你的中文姓名"
git config --global user.email "你的公司邮箱"
git config --global core.autocrlf input
git config --global pull.rebase true
ssh-keygen -t ed25519 -C "你的公司邮箱"
cat ~/.ssh/id_ed25519.pub       # 复制到代码平台 SSH Keys
ssh -T git@github.com           # 期望 successfully authenticated
```

**第 6 步：安装 Docker 与 PostgreSQL 客户端**

```bash
docker --version && docker compose version
sudo apt install -y postgresql-client-16      # macOS：brew install postgresql@16
docker run -d --name fl-pg -p 5432:5432 \
  -e POSTGRES_PASSWORD=fl_local_dev -e POSTGRES_DB=fl_pay \
  -v fl-pg-data:/var/lib/postgresql/data postgres:16
psql "postgresql://postgres:fl_local_dev@localhost:5432/fl_pay" -c "select 1;"   # 期望返回 1
```

**第 7 步：安装 IDE 与插件**

| 工具 | 必装插件 | 关键设置 |
| --- | --- | --- |
| IntelliJ IDEA 2024.2+ | Checkstyle-IDEA、SonarLint | 缩进 4、行宽 120、Checkstyle 导入根 `checkstyle.xml` |
| VS Code | Vue - Official、ESLint、EditorConfig | 保存自动格式化，缩进 2（Vue）/4（Java） |
| 微信开发者工具 | — | 用于小程序真机预览 |
| Android Studio / Xcode | — | 用于 App 构建与模拟器 |

**第 8 步：克隆与配置**

```bash
git clone git@github.com:fenglin-cloud-tech/fenglin-cloud-hub.git
cd fenglin-cloud-hub
cp .env.example .env
python3 -c 'import secrets;print(secrets.token_hex(32))'   # 填 FL_JWT_SECRET
python3 -c 'import secrets;print(secrets.token_hex(16))'   # 填 FL_CRYPTO_SALT
```

**第 9 步：编译、启动、冒烟**

```bash
mvn -B verify                 # 期望 BUILD SUCCESS
npm ci && npm run build       # 期望构建成功
./scripts/start-local.sh      # 启动后端 + 网关 + 前端
python3 scripts/smoke-test.py # 期望全部 PASS
./scripts/stop-local.sh
```

**第 10 步：验证"能改"**：改一处文案 → 浏览器自动刷新 → `git diff` 只有一处改动 → `git checkout -- .` 撤销。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 用 JDK 17 或 8 | 编译报 `invalid target release: 21` |
| Windows 在 PowerShell 跑 `.sh` | 缺少 bash 与工具链，报语法错 |
| 把 `.env` 提交 | 密钥泄漏，且各人配置互相覆盖 |
| 端口冲突硬撑 | 表现为"服务起来了但接口 404"，浪费半天 |
| 用 `npm install` 代替 `npm ci` | lock 文件被改写，CI 与本地依赖不一致 |

**合格判定标准（勾选）**

- [ ] `java -version` 为 21.x
- [ ] `mvn -v` 为 3.9.x 且 Java 21
- [ ] `node -v` 为 v22.x
- [ ] `docker run --rm hello-world` 成功
- [ ] `psql ... -c "select 1"` 返回 1
- [ ] `mvn -B verify` 为 `BUILD SUCCESS`
- [ ] `npm run build` 无 error
- [ ] `curl -s localhost:8080/actuator/health` 返回 `UP`
- [ ] 冒烟脚本全部 `PASS`
- [ ] 本地服务起停各成功一次，`git status` 干净

**工具链与配置要点**

| 场景 | 配置 |
| --- | --- |
| 公司网络需代理 | Maven `settings.xml` 配 `<proxy>`；npm `npm config set proxy`；Docker 配 `~/.docker/config.json` |
| WSL2 内存不足 | `C:\Users\{用户}\.wslconfig` 设置 `memory=12GB` |
| 端口被占用 | `lsof -i:8080` 找到进程后 `kill -9 {pid}`，或按 `.env` 注释改端口 |
| 首次构建慢 | 开启 Maven 与 npm 缓存，避免每次重下依赖 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| `invalid target release: 21` | JDK 版本低 | `java -version`、`echo $JAVA_HOME` | 切到 JDK 21 并重开终端 |
| 依赖下载卡住 | 未配镜像或代理 | `mvn -X` 看下载地址 | 配阿里云镜像；公司网络配代理 |
| `Port 8080 already in use` | 端口被占用 | `lsof -i:8080` | 杀掉进程或改端口 |
| `npm ci` 报 lock 不一致 | lock 文件未同步 | `git status package-lock.json` | 用 `npm install` 生成后提交 |
| 服务启动即退出 | 缺必填环境变量 | 看 `.run/logs/{服务}.log` 第一条 ERROR | 按提示在 `.env` 补齐 |
| 健康检查一直 `DOWN` | 数据库未起或迁移失败 | 看日志是否有 Flyway 报错 | 起 PG、修正迁移脚本版本号 |

**风险规避要点**

1. 本地不要连测试库或生产库，避免误删数据。
2. `.env` 里生成的密钥只用于本地，禁止复制到其他环境。
3. 定期 `docker system prune` 清理，避免磁盘打满导致构建失败。

**典型场景参考示例**

> 新人第一天完整路径：装 WSL2 → 装 JDK/Maven/Node/Docker → 克隆仓库 → 填 `.env` → `mvn -B verify` → `npm ci && npm run build` → `./scripts/start-local.sh` → 打开 `http://localhost:5173` → 用 `.run/local-credentials.env` 里的账号登录 → 打开薪酬应用 → `python3 scripts/smoke-test.py` 全 PASS → 改一个文案看到热更新 → 结束。

---
### 2.6 阶段六：迭代开发执行

**阶段目标**：在一个迭代内，把已定契约的需求做成可合并、可运行、可回滚的代码。

**输入清单**

| 输入 | 来源 |
| --- | --- |
| 已合并的契约与架构文档 | 2.4 |
| 已拆分到 ≤ 3 天的任务切片 | 研发负责人 |
| 已确认的原型与交互说明 | 2.2 |
| 本地可运行环境 | 2.5 |

**输出清单 + 模板**

| 输出 | 位置 | 要点 |
| --- | --- | --- |
| 功能分支 | 远程 `feature/{需求号}-{短描述}` | 存活 ≤ 5 个工作日 |
| 迁移脚本 | `backend/domains/{域}/src/main/resources/db/migration/V{n}__*.sql` | 版本号 = 当前最大 + 1 |
| 代码 + 单测 | 域模块内 | 新增行覆盖率 ≥ 80% |
| PR | 代码平台 | 模板 6 项齐全 |
| 变更碎片 | `changelog/unreleased/{PR号}-{类型}.md` | feat/fix 必填 |

PR 模板（贴到 `.github/PULL_REQUEST_TEMPLATE.md`）：

```markdown
## 改了什么
## 为什么要改（关联需求号）
## 影响面（接口/表/配置/前端页面）
## 怎么验证（命令 + 结果 + 截图）
## 怎么回滚
## 自测清单
- [ ] mvn -B verify 通过
- [ ] npm run build 通过
- [ ] 密钥扫描 0 命中
- [ ] 新增/修改接口已更新契约
- [ ] 跨租户用例已补
```

**责任人角色**：开发（主责）、评审人 2 名（1 名模块 owner）、测试（提前介入写用例）。

**一步一步操作指引**

1. 从最新 main 建分支：

   ```bash
   git checkout main && git pull --rebase
   git checkout -b feature/FL-231-payroll-import
   ```

2. 先写契约改动（如有接口变化），单独提 PR 并合并。
3. 写迁移脚本：`V{n}__{说明}.sql`，n = 当前最大版本 + 1。
4. 按固定顺序写代码：`entity` → `dao` → `service` → `controller`，每写完一个类立刻补单测。
5. 每完成一个可运行的小步就提交一次（单次改动 ≤ 400 行）：

   ```bash
   git add backend/domains/pay/src/main/java/... 
   git commit -m "feat(pay): 新增算薪批次批量导入接口"
   ```

6. 每天开工前同步主干：

   ```bash
   git fetch origin && git rebase origin/main
   ```

7. 提交 PR 前跑三连自检：

   ```bash
   mvn -B -pl backend/domains/pay -am verify
   npm run build -w @fl/pay-app
   ./scripts/compliance/check-hardcoded-secrets.sh --strict
   ```

8. 提 PR：填满模板 6 项，关联需求号，附截图。
9. 处理评审意见：每条要么改代码，要么回复理由并 @ 评审人。
10. CI 全绿 + 2 人通过后，Squash and merge，删除远程分支。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 一个 PR 混入格式化改动 | 真实改动被淹没，评审失效 |
| 攒一天一次性提交 | 出问题无法定位，也无法回滚单个改动 |
| 直接 push 到 main | 分支保护会拒绝，绕过属违规 |
| 提交 `System.out`、`console.log`、调试断点 | 生产日志被污染，用户数据落进日志平台 |
| 在业务代码里写死租户 ID 或地址 | 换环境即故障 |

**合格判定标准（勾选，全勾才过 G4）**

- [ ] 单次提交 ≤ 400 行，提交信息 100% 符合 `type(scope): 描述`
- [ ] 分支从创建到合并 ≤ 5 个工作日
- [ ] PR 模板 6 项齐全，验证一栏有命令与截图
- [ ] CI 四项检查全绿
- [ ] 2 名评审通过，所有评论有结论
- [ ] 新增代码行覆盖率 ≥ 80%
- [ ] 有对应 `changelog/unreleased/` 碎片

**工具链与配置要点**

| 工具 | 用途 |
| --- | --- |
| commitlint + husky | 提交信息格式校验 |
| Checkstyle（Maven 插件） | 代码规范门禁 |
| jacoco | 覆盖率统计与门槛校验 |
| GitLens / blame | 定位改动来源 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| rebase 冲突太多 | 分支存活太久 | `git log --oneline main..HEAD` 看落后多少 | 拆小任务，每天同步主干 |
| CI 通过但本地失败 | 环境差异（JDK、Node 版本） | 对比 `mvn -v`、`node -v` | 按 2.5 统一版本 |
| 评审要求大改 | 需求理解偏差 | 回看 PRD 验收标准 | 拉产品对齐，改契约再改代码 |
| 合并后 main 变红 | 只在本地验证过 | 看 main 流水线失败 job | 立即修复或 revert，禁止继续叠加 |

**风险规避要点**

1. 涉及数据库改表，必须先确认"旧版本代码仍能跑"（向后兼容）。
2. 涉及对外接口，必须兼容一个版本周期。
3. 长任务（> 1 天）拆成多个可合并的小 PR，用功能开关控制是否生效。

**典型场景参考示例**

> 算薪批量导入：第 1 天写迁移脚本 + 契约 + DAO + 单测（PR-1）；第 2 天写 service 解析与校验 + 单测（PR-2）；第 3 天写 controller + 前端弹窗 + 联调（PR-3）；每天同步主干，每个 PR ≤ 300 行。

---

### 2.7 阶段七：单元测试

**阶段目标**：用一个测试类证明方法在各种输入下都正确，并让后续改动能立刻发现回归。

**输入清单**

| 输入 | 来源 |
| --- | --- |
| 已完成的业务代码 | 2.6 |
| 分支与异常清单 | PRD 功能清单 |
| 测试数据构造工具（fixture） | `tests/fixtures/` |

**输出清单 + 模板**

| 输出 | 位置 | 要点 |
| --- | --- | --- |
| 测试类 | 与被测类同包：`src/test/java/.../PayrollServiceTest.java` | 一个 public 方法 ≥ 3 个用例（正常/边界/异常） |
| 越权用例 | 同文件 | 跨租户访问必须被拒 |
| 覆盖率报告 | `target/site/jacoco/index.html` | 新增行 ≥ 80% |

测试模板（可直接复制）：

```java
class PayrollServiceTest {

    private final PayrollService service = new PayrollService(new InMemoryRepository());

    @Test
    void 计算_月收入低于起征点_税额为零() {
        // Given
        BigDecimal income = new BigDecimal("4000.00");
        // When
        BigDecimal tax = service.monthlyTax(income, BigDecimal.ZERO);
        // Then
        assertEquals(0, tax.compareTo(BigDecimal.ZERO));
    }

    @Test
    void 计算_人数超过上限_抛出参数异常() {
        ApiException ex = assertThrows(ApiException.class,
                () -> service.create(5001));
        assertEquals("FL100400", ex.getCode());
    }

    @Test
    void 查询_其他租户工资条_返回404() {
        String other = fixtures.createPayslip("TENANT_B");
        ApiException ex = assertThrows(ApiException.class,
                () -> service.detail(other, "TENANT_A"));
        assertEquals("FL100404", ex.getCode());
    }
}
```

**责任人角色**：开发（主责）、测试（抽查用例有效性）。

**一步一步操作指引**

1. 在 `src/test/java` 建同包同名测试类。
2. 每个方法写三类用例：正常值、边界值（0/最大/空）、异常值（非法参数/越权/重复提交）。
3. 用 Given-When-Then 三段式，方法名用中文说清场景。
4. 涉及数据库的用 H2 内存库；必须用 PG 特性的（RLS、并发锁）用 Testcontainers。
5. 涉及租户的必须写一条跨租户断言。
6. 跑测试与覆盖率：

   ```bash
   mvn -B -pl backend/domains/pay -am test
   mvn -B -pl backend/domains/pay -am verify
   ```

7. 打开覆盖率报告，逐类看红色未覆盖分支，补用例。
8. 提交 PR 时附覆盖率截图。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 断言只写 `assertNotNull` | 等于没测，改坏也不会红 |
| 测试之间共享数据 | 单独跑某个测试就失败，维护成本极高 |
| 用 `Thread.sleep` 等异步 | 机器慢就偶发失败（flaky） |
| 连真实库或外部服务 | 网络抖动导致流水线不稳 |
| 为了让测试过而改断言 | 掩盖真实缺陷 |

**合格判定标准（勾选）**

- [ ] `mvn test` 全部通过，通过率 100%
- [ ] 新增代码行覆盖率 ≥ 80%，分支覆盖率 ≥ 70%
- [ ] 每个 public 方法至少 1 个用例，关键方法 ≥ 3 个
- [ ] 每个查询接口有跨租户用例
- [ ] 单模块单测总耗时 ≤ 3 分钟
- [ ] 无 `Thread.sleep`、无外部网络依赖

**工具链与配置要点**

| 工具 | 用途 | 配置 |
| --- | --- | --- |
| JUnit 5 | 测试框架 | 由 `spring-boot-starter-test` 引入 |
| Mockito | 打桩 | 只 mock 外部依赖，不 mock 被测类 |
| AssertJ | 断言 | 用 `assertThat(...).isEqualTo(...)` 可读性更好 |
| Testcontainers | 真实 PG/Kafka | 需本机 Docker 可用 |
| jacoco | 覆盖率 | 在 `pom.xml` 设 `minimum` 门槛，未达标构建失败 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 本地过、CI 失败 | 时区/编码/端口差异 | 看 CI 日志具体断言 | 固定 UTC、UTF-8、随机端口 |
| 覆盖率不达标 | 大量 try-catch 未测 | 打开 jacoco 报告看红块 | 补异常分支用例 |
| 测试跑很慢 | 起完整 Spring 容器 | 看是否用了 `@SpringBootTest` | 纯逻辑用普通单测，只有集成测试才起容器 |
| 偶发失败 | 共享状态或异步 | 看失败用例是否依赖顺序 | 每个用例独立造数 |

**风险规避要点**

1. 单测只测"自己这一段"，跨服务用集成测试。
2. 时间、随机数、UUID 必须可注入，便于断言。
3. 金额断言用 `compareTo`，不用 `equals`。

**典型场景参考示例**

> 个税计算：用例覆盖 0 收入、起征点以下、税率跳档边界（正好 3000/12000/25000）、专项附加扣除全额抵扣、负数收入报错。断言金额用 `compareTo == 0`，并固定 `scale = 4`。

---

### 2.8 阶段八：集成测试

**阶段目标**：证明"服务 + 数据库 + 网关 + 事件"这条真实链路在一起也对，尤其是隔离与幂等。

**输入清单**

| 输入 | 来源 |
| --- | --- |
| 已合并的全部代码 | main 分支 |
| 完整环境（Docker Compose 或测试环境） | 运维 |
| 集成用例与测试数据 | 测试 |
| 契约文件 | 2.4 |

**输出清单 + 模板**

| 输出 | 位置 | 要点 |
| --- | --- | --- |
| 集成测试报告 | `docs/delivery/{域}/06-测试用例.md` | 用例数、通过率、缺陷清单 |
| 缺陷单 | 缺陷系统 | 复现步骤 + requestId + 截图 |
| 契约一致性结果 | CI `contract` job | 0 不一致 |
| 隔离验证结果 | 报告内 | 跨租户全部被拒 |

测试用例模板：

```markdown
| 用例号 | 场景 | 前置条件 | 步骤 | 期望结果 | 实际结果 | 结论 |
| IT-PAY-001 | 重复提交导入 | 已登录薪酬专员 | 同一文件连续提交 2 次 | 第 2 次返回 FL100409 | | |
| IT-PAY-002 | 跨租户查工资条 | A 租户令牌 | 请求 B 租户工资条 ID | 返回 FL100404 | | |
```

**责任人角色**：测试工程师（主责）、开发（联调与修缺陷）、运维（环境保障）。

**一步一步操作指引**

1. 起完整环境：

   ```bash
   docker compose -f deploy/docker-compose.yml up -d --build
   ```

2. 跑主链路冒烟：

   ```bash
   python3 scripts/smoke-test.py
   ```

3. 跑契约测试，验证代码与 OpenAPI 一致：

   ```bash
   npx --yes @redocly/cli lint docs/api/*.yaml
   ```

4. 跑越权用例（A 租户令牌访问 B 租户数据）：

   ```bash
   curl -s -H "Authorization: Bearer $TOKEN_A" "$GW/api/pay/payslips/{B_ID}"
   # 期望 code=FL100404，data 为 null
   ```

5. 跑事件链路：触发业务动作，查 Outbox 与消费结果：

   ```bash
   psql "$FL_DB_URL" -c "select event_type,status,retry_count from outbox_event order by created_at desc limit 5;"
   ```

6. 记录结果到测试报告；缺陷录入缺陷系统（含 requestId）。
7. 修复后重跑全部用例（不是只跑失败那条）。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 只测正常流程 | 幂等、越权、超时才是真实事故来源 |
| 全程用管理员账号 | 越权与权限缺陷全部被掩盖 |
| 缺陷只写"不行" | 开发无法复现，来回扯皮 |
| 只跑失败用例回归 | 修复引入的新问题被漏掉 |

**合格判定标准（勾选，全勾才过 G5）**

- [ ] 冒烟 100% PASS
- [ ] 契约 lint 0 error，契约一致性 0 不一致
- [ ] 越权用例 100% 被拒
- [ ] 重复提交、超时、并发冲突三类场景均有用例且通过
- [ ] Outbox 无超过 10 分钟的 `PENDING` 记录
- [ ] P0/P1 缺陷为 0，P2 有处理计划

**工具链与配置要点**

| 工具 | 用途 |
| --- | --- |
| Docker Compose | 一键起全套依赖 |
| k6 | 接口级并发与性能 |
| Playwright | 页面级 E2E |
| psql | 直接核对数据与 Outbox 状态 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 环境起不来 | 端口冲突或镜像拉取失败 | `docker compose ps`、`logs {服务}` | 改端口；配置镜像加速 |
| 接口 401 | 令牌过期或租户未切换 | 看令牌 `exp`；检查是否调了切换租户接口 | 重新登录；补切换 |
| 事件不消费 | 消费组未启动或积压 | 查 Kafka Lag 与消费者日志 | 启消费者；扩容消费实例 |
| 数据对不上 | 测试数据被其他用例污染 | 查用例是否共用固定 ID | 每个用例独立造数并清理 |

**风险规避要点**

1. 集成环境数据可清空，禁止放真实客户数据。
2. 事件重试必须有上限，超过进死信并告警，避免无限重试打爆下游。
3. 并发用例要显式构造（两个线程同时提交），不能靠"碰运气"。

**典型场景参考示例**

> 导入幂等：同一 Excel 连续提交两次，第一次 200 成功，第二次 409；数据库只有一条导入记录；Outbox 只有一条 `import.completed` 事件。

---

### 2.9 阶段九：UAT 用户验收测试

**阶段目标**：让真实业务用户在他们熟悉的场景里跑一遍并签字确认"这就是我们要的"。

**输入清单**

| 输入 | 来源 |
| --- | --- |
| UAT 环境（与生产同构、数据脱敏） | 运维 |
| 各角色测试账号 | 交付 |
| UAT 用例（由 PRD 验收标准逐条翻译） | 测试 + 产品 |
| 客户参与人名单与时间安排 | 交付 |

**输出清单 + 模板**

| 输出 | 位置 | 要点 |
| --- | --- | --- |
| UAT 用例执行记录 | `docs/delivery/{域}/12-交付与验收清单.md` | 每条含通过/不通过/阻塞 |
| 缺陷与变更单 | 缺陷系统 / 需求系统 | 分类：缺陷 / 变更 / 建议 |
| UAT 验收单（签字） | 归档 | 含统计与遗留项结论 |

UAT 验收单模板：

```markdown
# UAT 验收单 — {产品/域} {版本}

| 项 | 内容 |
| 环境地址 | |
| 测试时间 | |
| 参与人 | 客户方：  我方： |
| 用例总数 / 执行 / 通过 | 120 / 120 / 118 |
| 通过率 | 98.3% |
| 遗留问题 | 2 项：BUG-231（下版修复）、CR-12（已评估排期） |
| 结论 | 通过 / 有条件通过（条件：…） |

客户签字：            日期：
```

**责任人角色**：交付经理（组织）、产品经理（解释需求）、测试（记录）、开发（远程待命修阻塞问题）。

**一步一步操作指引**

1. 提前 3 天准备环境、账号、脱敏数据、用例清单，并发给客户。
2. 用例直接从 PRD 验收标准逐条翻译成"操作步骤 + 期望结果"。
3. 现场：客户自己操作，我方只记录，不代操作。
4. 每条用例标记：通过 / 不通过 / 阻塞；不通过必须写实际结果与截图。
5. 缺陷分类：影响主流程当天修；体验问题排下个迭代；需求偏差走变更单。
6. 当天修复的问题次日复测，复测通过后更新状态。
7. 全部执行完后统计通过率，双方签字。
8. 归档到 `docs/delivery/{域}/12-交付与验收清单.md`，同步更新需求单状态。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 用开发造的假数据做 UAT | 客户一眼看出不真实，结论不被认可 |
| 客户说"差不多"就跳过签字 | 上线后对"是否达标"必扯皮 |
| 我方代客户操作 | 掩盖易用性问题 |
| UAT 环境用 H2 或单机手动部署 | 与生产差异大，验不出真实问题 |
| 把所有不通过都记成"缺陷" | 需求偏差与缺陷处理路径不同，混在一起无法排期 |

**合格判定标准（勾选，全勾才过 G6）**

- [ ] 用例执行率 100%
- [ ] 通过率 ≥ 98%
- [ ] 0 个"阻塞"遗留
- [ ] 每个不通过项都有处理结论（修复 / 排期 / 变更）
- [ ] 客户签字件已归档
- [ ] UAT 环境与生产同构（同镜像、同数据库版本）

**工具链与配置要点**

| 工具 | 用途 |
| --- | --- |
| 录屏工具 | 记录客户操作路径，便于复盘 |
| 缺陷系统 | 缺陷流转与统计 |
| 数据脱敏脚本 | 生产数据脱敏后导入 UAT |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 客户操作卡住 | 找不到入口或术语不理解 | 观察客户点击路径 | 改文案与导航；补操作引导 |
| 客户提出大量新需求 | 前期调研不充分 | 对照 PRD 是否已覆盖 | 走变更单，不在 UAT 现场承诺 |
| 数据不对 | 脱敏脚本丢失关联关系 | 抽查 10 条主子表关联 | 修正脱敏脚本，保持外键一致 |

**风险规避要点**

1. 客户关键决策人必须到场，否则结论无效。
2. UAT 期间冻结代码（只允许修阻塞缺陷），避免"越测越乱"。
3. 提前约定"通过率 < 98% 怎么办"，避免现场僵持。

**典型场景参考示例**

> 薪酬域 UAT：客户 HR 用 3000 人脱敏数据完整走"导入考勤 → 算薪 → 提交审批 → 财务审批 → 生成工资条 → 下载银行代发文件"；发现 2 个问题：工资条金额小数位显示 2 位（应 4 位）、审批驳回后无法重新提交。前者当天修复复测通过，后者记为缺陷下版修复并写入验收单遗留项。

---

### 2.10 阶段十：预发布环境验证

**阶段目标**：在与生产同构的环境里，用生产级数据量与发布动作完整演练一遍，确认能安全上线。

**输入清单**

| 输入 | 来源 |
| --- | --- |
| 待发布版本镜像（tag） | CI |
| 生产同构的预发布环境 | 运维 |
| 脱敏后的生产数据（≥ 生产 30% 量级） | 数据 |
| 上线发布单与回滚方案 | 发布经理 |

**输出清单 + 模板**

| 输出 | 位置 | 要点 |
| --- | --- | --- |
| 预发布验证报告 | `docs/ops/01-预发布验证报告-{版本}.md` | 回归结果、性能对比、监控截图 |
| 回滚演练记录 | 同文件 | 耗时、结果、发现问题 |
| 变更单 | 变更系统 | 影响面、回滚方案、审批人 |

报告模板：

```markdown
# 预发布验证报告 {版本}

## 环境
镜像 tag：      数据库版本：PostgreSQL 16.x      网关：
## 回归结果
核心链路 12 条，通过 12 条。
## 性能对比（与上一版本）
| 接口 | 上版 P95 | 本版 P95 | 变化 | 是否达标 |
## 回滚演练
执行时间：  耗时：  结果：  数据一致性：
## 遗留风险与结论
```

**责任人角色**：发布经理（主责）、运维（部署与回滚）、测试（回归）、安全（扫描）、DBA（迁移审核）。

**一步一步操作指引**

1. 确认预发布与生产同构：同镜像、同配置结构、同 PG 版本、同网关、同 TLS。
2. 导入脱敏数据，数据量 ≥ 生产 30%。
3. 用与生产完全相同的命令部署：

   ```bash
   helm upgrade --install fl-hub deploy/helm/fenglin-cloud-hub \
     -f deploy/helm/fenglin-cloud-hub/values.yaml \
     -f deploy/helm/fenglin-cloud-hub/values-staging.yaml \
     --namespace fl-staging --atomic --timeout 10m
   ```

4. 跑回归：登录 → 工作台 → 各域主流程逐条点，记录结果。
5. 跑性能基线，对比上一版本：

   ```bash
   k6 run tests/perf/k6/login.js
   k6 run tests/perf/k6/payroll-list.js
   ```

6. 演练回滚：记录当前版本 → 部署新版本 → 触发回滚 → 确认 5 分钟内恢复且数据一致。
7. 检查监控：仪表盘有数据、告警规则生效、日志能按 requestId 检索、链路追踪可见。
8. 出报告并提交变更单。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 预发布用 H2 或手工 `java -jar` 起 | 与生产差异过大，验不出迁移与网关问题 |
| 不演练回滚 | 真出事时第一次操作回滚，必翻车 |
| 用未脱敏生产数据 | 违反个人信息保护要求 |
| 只看功能不看性能 | 慢查询上线后拖垮全站 |

**合格判定标准（勾选，全勾才过 G7）**

- [ ] 回归用例 100% 通过
- [ ] 关键接口 P95 劣化 ≤ 10%
- [ ] 回滚演练成功且 ≤ 5 分钟
- [ ] 监控四项（指标、日志、链路、告警）均验证通过
- [ ] 安全扫描无高危
- [ ] 变更单审批完成

**工具链与配置要点**

| 工具 | 用途 |
| --- | --- |
| Helm `--atomic` | 失败自动回滚 |
| k6 | 性能基线与对比 |
| Grafana | 观察新版本指标 |
| 脱敏脚本 | 生成合规测试数据 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| Pod 起不来 | 配置项缺失或 Secret 未挂 | `kubectl describe pod` 看 Events | 补 ConfigMap/Secret |
| 迁移失败 | 版本号低号段插入或 checksum 变化 | 看 Flyway 报错版本号 | 重编号到 max+1；禁止改已发布脚本 |
| 性能劣化 | 缺索引或 N+1 查询 | 看慢查询日志与执行计划 | 补索引；合并查询 |
| 回滚后数据不对 | 新版本做了不可逆迁移 | 检查迁移是否只增不删 | 改为向后兼容迁移 |

**风险规避要点**

1. 预发布与生产必须使用同一镜像 tag，不允许"预发布是这个、生产是另一个"。
2. 数据库迁移必须向后兼容一个版本，否则回滚即数据损坏。
3. 灰度前先确认回滚命令能一条执行。

**典型场景参考示例**

> 薪酬 1.4.0 预发布：部署后跑 12 条核心链路全过；工资表列表 P95 从 180ms 升到 210ms（+16%），定位为新增一列关联查询导致 N+1，改为批量查询后回到 190ms（+5.6%）达标；随后演练回滚，耗时 3 分 20 秒，数据一致，出具报告通过门禁。

---

### 2.11 阶段十一：正式上线发布

**阶段目标**：把新版本安全放到生产，指标异常能在 5 分钟内退回上一版本。

**输入清单**

| 输入 | 来源 |
| --- | --- |
| 已通过的预发布验证报告 | 2.10 |
| 审批完成的上线发布单 | 发布经理 |
| 生产备份完成回执 | DBA |
| 值班表与联系人 | 运维 |

**输出清单 + 模板**

| 输出 | 位置 | 要点 |
| --- | --- | --- |
| 上线发布单 | 变更系统 | 版本、变更清单、影响面、回滚方案、参与人、时间窗 |
| 上线记录 | `docs/ops/02-上线记录-{版本}.md` | 各步骤时间点与执行人 |
| 观察报告 | 同文件 | 2 小时内 5 项指标曲线 |
| 发布通告 | 企业微信群 | 版本、变更、影响、联系人 |

发布单模板：

```markdown
# 上线发布单 {版本}

- 版本号 / 镜像 tag：
- 变更清单（链接 CHANGELOG 段落）：
- 影响面：接口 / 表 / 配置 / 前端页面
- 数据库变更：迁移脚本列表 + 是否可回滚
- 回滚方案：helm rollback / 私有化 rollback.sh + 预计耗时
- 灰度策略：5% → 50% → 100%，每档观察 10 分钟
- 参与人 / 值班人 / 客户通知人：
- 时间窗：20:00 - 22:00
```

**责任人角色**：发布经理（主责）、运维（执行）、开发（待命）、测试（验证）、DBA（备份与迁移）、客服（客户通知）。

**一步一步操作指引**

1. 提前 1 天完成发布单审批；确认时间窗避开业务高峰与月初结账。
2. 上线前 30 分钟检查现状：

   ```bash
   curl -s https://{生产域名}/actuator/health
   psql "$PROD_DB_URL" -c "select max(version) from flyway_schema_history;"
   ```

3. 备份数据库并记录回执：

   ```bash
   ./scripts/backup/pg-backup.sh prod
   ```

4. 灰度 5%：

   ```bash
   helm upgrade fl-hub deploy/helm/fenglin-cloud-hub -f values-prod.yaml \
     --set image.tag={版本} --set canary.weight=5 --namespace fl-prod
   ```

5. 观察 10 分钟 5 项指标：5xx ≤ 0.1%、核心接口 P95 达标、登录成功率 ≥ 99.5%、事件积压 < 1000、数据库连接 < 70%。
6. 依次放量到 50%、100%，每档观察 10 分钟。
7. 全量后观察 2 小时（G8），值班盯盘，业务方确认主流程可用。
8. 打 tag、生成 CHANGELOG、发通告：

   ```bash
   git tag -a v{版本} -m "release {版本}" && git push origin v{版本}
   ./scripts/release/gen-changelog.sh
   ```

**发生异常时的回滚动作（立即执行，不边查边等）**：

```bash
helm rollback fl-hub --namespace fl-prod
# 私有化
deploy/private/rollback.sh --version {上一版本}
```

回滚后 15 分钟内完成：故障记录、影响面评估、客户通知、复盘会预约。

**必须规避的注意事项**

| 禁止 | 原因 |
| --- | --- |
| 周五下午或节前最后一天上线 | 出问题无人支援，故障时长翻倍 |
| 不备份就发布 | 迁移不可逆时无法回退 |
| 一次上多个不相关变更 | 出问题无法定位 |
| 上线后无人盯盘 | 等客户报障才发现，损失扩大 |
| 跳过灰度直接 100% | 问题瞬间影响全部客户 |

**合格判定标准（勾选，全勾才过 G8）**

- [ ] 灰度三档均观察满 10 分钟
- [ ] 5 项指标全程达标
- [ ] 0 个 P0/P1 故障
- [ ] tag 已推送，CHANGELOG 已更新
- [ ] 发布单、上线记录、观察报告已归档
- [ ] 客户通告已发送

**工具链与配置要点**

| 工具 | 用途 |
| --- | --- |
| Helm + `--atomic` | 灰度与自动回滚 |
| 网关权重 | 灰度分流（header / 比例） |
| Grafana | 实时观察面板 |
| 企微/短信 | 上线通告与故障通知 |

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 5xx 突然升高 | 新版本缺陷或依赖不可用 | 看错误日志 Top 异常与依赖健康 | 立刻回滚，再定位 |
| 登录成功率下降 | 令牌密钥不一致或时钟偏差 | 比对各实例 `FL_JWT_SECRET` | 统一 Secret；校准 NTP |
| 迁移卡住 | 大表 DDL 锁表 | 看 `pg_stat_activity` 阻塞 | 改用 `CONCURRENTLY`，择期重跑 |
| 灰度流量没切过去 | 网关权重未生效 | 查网关配置与实例标签 | 修正权重与选择器 |

**风险规避要点**

1. 发布窗口内禁止其他人合并代码到 main。
2. 数据库迁移与代码发布分开两次，先迁移（兼容）再发代码。
3. 提前准备好"客户沟通话术"，减少客服压力。

**典型场景参考示例**

> 1.4.0 上线：20:00 备份完成 → 20:10 灰度 5%，错误率 0.02%，P95 190ms → 20:25 放量 50% → 20:40 全量 → 21:00 业务方确认算薪主流程可用 → 21:30 观察结束，生成 tag 与通告；次日复盘记录"迁移与代码分两次发布"的经验。

---
## 第 3 章 规范标准

> 本章每条规范固定五段：**规则说明 → ✅正确示例 → ❌错误反例 → 错因 → 检查方法**。规范不是建议，未通过检查的代码不允许合并。
> 代码细则见 3.1（3.1.1~3.1.10 为规则主干，3.1.11~3.1.19 为并入的 Java 手册细则）：包名 `com.fenglin.cloud.业务模块.子模块.层级`、分层 `controller → service → dao`、4 空格缩进、行宽 120、SLF4J 占位符、禁止 `SELECT *`、统一 `ApiResponse`、Checkstyle + CI 门禁。

### 3.1 代码编写规范（Java）

> **本节构成**：3.1.1~3.1.10 给出每条规则的「规则 + 正例 + 反例 + 错因 + 检查方法」；3.1.11~3.1.19 是并入的《丰麟云创 Java 开发手册 V1.1》正文，补足包命名细则、目录结构、分层职责、命名与格式细则、注释模板、异常与日志写法、SQL 与接口约束、新手 10 条错误、提交前自检。两段冲突时以 3.1.11~3.1.17 的细则为准，并在下表的「裁决结论」中写明。

**并入时的冲突裁决（已按 Java 手册细则落地）**

| 冲突点 | 本手册原写法 | 裁决结论（以 Java 手册细则为准） | 落地位置 |
| --- | --- | --- | --- |
| 层级白名单 | 7 个值，含 `event` | 12 个基础层沿用 Java 手册：`controller`、`service`、`service.impl`、`dao`、`entity`、`dto`、`vo`、`config`、`util`、`constant`、`enums`、`exception`；`event` 作为**公司扩展层**保留（本次分层重构已把 pay、expense、bi 等模块的事件类移入 `event`） | 3.1.11、1.6 目录树 |
| 响应对象 | 示例用 `dto` 作响应体 | `dao` 只返回 `entity`，`service` 只返回 `dto`，`controller` 只返回 `vo` | 3.1.12、3.1.1 示例 |
| 缓存 Key | `pay:batch:{tenantId}:{id}` | 固定 `tenant:{tenantId}:{业务}:{业务键}` | 3.8.6、3.8.3 示例 |
| 权限点 | `{域}:{资源}:{动作}` | 保留三段写法，作为 Java 手册「资源 + 动作」的更细实现（资源标识按「域:资源」两段登记） | 3.9.6 |
| 索引命名 | `idx_业务_含义` | `idx_{表名}_{字段名}`，表名省略域前缀 | 3.1.17、3.6.2 |
| 分支命名 | `{类型}/{需求号}-{短描述}` | 保留本手册 3.3 的写法（Java 手册 7.1 的日期式命名无法关联需求单号，不再使用） | 3.3、3.1.19 |

#### 3.1.1 包结构与分层

**规则说明**：包名必须为 `com.fenglin.cloud.{业务模块}.{子模块}.{层级}`；层级只取 12 个基础层 `controller`、`service`、`service.impl`、`dao`、`entity`、`dto`、`vo`、`config`、`util`、`constant`、`enums`、`exception`，或公司扩展层 `event`（细则见 3.1.11）；调用方向只允许 `controller → service → dao`；controller 不写业务，service 不写 SQL，dao 不写业务判断。

**✅ 正确示例**

```java
package com.fenglin.cloud.pay.payroll.controller;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.pay.payroll.service.PayrollService;
import com.fenglin.cloud.pay.payroll.vo.PayrollBatchVo;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pay/payroll-batches")
public class PayrollBatchController {

    private final PayrollService payrollService;

    public PayrollBatchController(PayrollService payrollService) {
        this.payrollService = payrollService;
    }

    @GetMapping
    @RequirePermission({"pay:payroll:read"})
    public ApiResponse<PayrollBatchVo> list(@RequestParam(defaultValue = "1") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(payrollService.listBatches(page, size));
    }
}
```

**❌ 错误反例**

```java
package com.fenglin.cloud.pay;                       // 缺子模块与层级

@RestController
public class PayrollBatchController {
    @Autowired private JdbcTemplate jdbcTemplate;    // controller 直接依赖数据访问

    @GetMapping("/api/pay/batches")
    public Map<String, Object> list() {
        List<Map<String, Object>> rows =
                jdbcTemplate.queryForList("select * from pay_payroll_batch");
        if (rows.isEmpty()) {
            return Map.of("msg", "没有数据");           // 自造响应体
        }
        return Map.of("data", rows);
    }
}
```

**错因**：单层包无法体现子模块与分层，超过 50 个类后无法维护；controller 直连数据库绕过事务与权限校验；自造响应体导致前端无法统一处理错误。

**检查方法**

```bash
grep -rn "JdbcTemplate" backend/domains/*/src/main/java/**/controller/ | wc -l   # 期望 0
mvn -B checkstyle:check                                                          # CustomImportOrder + 自定义规则
```

---

#### 3.1.2 命名规范

**规则说明**：类用大驼峰且带角色后缀；方法用小驼峰动词开头；常量全大写下划线；布尔方法以 `is/has/can` 开头；测试方法用「场景_条件_期望」。

**✅ 正确示例**

```java
public class PayrollBatchService {
    private static final int MAX_BATCH_SIZE = 5000;

    public boolean isLocked(String batchId) { ... }
    public BigDecimal calculateMonthlyTax(BigDecimal income, BigDecimal deduction) { ... }
}
```

**❌ 错误反例**

```java
public class PaySvc {                        // 缩写、无角色后缀
    private static final int maxSize = 5000; // 常量命名错误
    public boolean locked() { ... }          // 布尔方法缺 is 前缀
    public BigDecimal calc(BigDecimal a, BigDecimal b) { ... }  // 单字母参数
}
```

**错因**：缩写与无后缀让评审与检索困难；常量小写会被 Checkstyle 拦；单字母参数在调用处完全看不出含义。

**检查方法**：Checkstyle `ConstantName`、`MemberName`、`MethodName` 规则；评审清单第 1 项。

---

#### 3.1.3 缩进与行宽

**规则说明**：4 个空格缩进，禁止 Tab；单行 ≤ 120 字符；续行缩进 8 个空格；import 禁止 `*`；文件末尾一个换行。

**✅ 正确示例**

```java
public BigDecimal calculate(BigDecimal base, BigDecimal rate, int months) {
    if (base == null || base.signum() <= 0 || months <= 0) {
        throw new ApiException("FL100400", "计算参数非法");
    }
    return base.multiply(rate)
            .multiply(BigDecimal.valueOf(months))
            .setScale(4, RoundingMode.HALF_UP);
}
```

**❌ 错误反例**

```java
public BigDecimal calculate(BigDecimal base,BigDecimal rate,int months){
	if(base==null) return null;
    return base.multiply(rate).multiply(BigDecimal.valueOf(months)).setScale(4,RoundingMode.HALF_UP).stripTrailingZeros();
}
```

**错因**：Tab 与 4 空格混用导致 diff 全文件变动；单行超 120 字符在评审界面需横向滚动；`return null` 把判空责任推给调用方。

**检查方法**

```bash
mvn -B checkstyle:check                     # 期望 BUILD SUCCESS
grep -rnP "\t" backend --include=*.java | wc -l    # 期望 0
awk 'length > 120 {print FILENAME":"FNR}' $(git ls-files '*.java') | head   # 期望无输出
```

---

#### 3.1.4 日志（SLF4J 占位符）

**规则说明**：用 `LoggerFactory` 声明；必须用 `{}` 占位符；异常对象放最后一个参数；禁止 `System.out`、`printStackTrace`、字符串拼接、打印敏感信息。

**✅ 正确示例**

```java
log.info("算薪完成 batchNo={} periodNo={} employeeCount={} costMs={}",
        batch.getBatchNo(), batch.getPeriodNo(), batch.getEmployeeCount(), costMs);
log.warn("审计写入失败，降级为 Outbox 重试 eventType={} eventId={}",
        event.getEventType(), event.getEventId(), ex);
```

**❌ 错误反例**

```java
System.out.println("batch=" + batch);
log.info("用户手机号 " + user.getMobile() + " 登录成功");
ex.printStackTrace();
log.error("失败 " + ex.getMessage());
```

**错因**：`System.out` 不进日志文件、无级别、无 requestId；拼接在日志级别关闭时仍执行字符串运算；手机号明文违反铁律 5；`printStackTrace` 丢失日志管道；只打 message 丢失堆栈。

**检查方法**

```bash
grep -rn "System.out\|printStackTrace" --include=*.java backend | grep -v target | wc -l   # 期望 0
grep -rnP 'log\.(info|warn|error)\("[^"]*"\s*\+' --include=*.java backend | wc -l           # 期望 0
```

---

#### 3.1.5 统一 Result 与异常

**规则说明**：所有接口返回 `ApiResponse<T>`（团队口径称 `Result`），结构固定 `{code, message, requestId, data}`；业务错误抛 `ApiException`，由全局处理器转换；禁止 controller 里 try-catch 吞异常。

**✅ 正确示例**

```java
// service
if (BatchStatus.LOCKED == batch.getStatus()) {
    throw new ApiException("FL100409", "工资表已锁定，不能重复计算");
}

// controller
@PostMapping("/{id}/calculate")
@RequirePermission({"pay:payroll:run"})
public ApiResponse<PayrollBatch> calculate(@PathVariable String id) {
    return ApiResponse.ok(payrollService.calculate(id));
}
```

```json
{ "code": "FL100409", "message": "工资表已锁定，不能重复计算",
  "requestId": "01J8Z3Q7YV4N2M6K9T1B8X5C0D", "data": null }
```

**❌ 错误反例**

```java
@PostMapping("/calculate")
public Map<String, Object> calculate(@PathVariable String id) {
    try {
        return Map.of("success", true, "data", payrollService.calculate(id));
    } catch (Exception e) {
        return Map.of("success", false, "msg", e.getMessage());
    }
}
```

**错因**：自造结构导致前端要写两套解析；吞异常使监控看不到错误；把内部异常信息（含 SQL 与表名）直接返回给用户，属信息泄漏。

**检查方法**：契约测试校验响应结构；`grep -rn "Map<String, Object>" --include=*Controller.java backend` 期望 0；评审清单第 4 项。

---

#### 3.1.6 事务边界

**规则说明**：`@Transactional` 只加在 service 的 public 方法；统一 `rollbackFor = Exception.class`；事务内禁止外部 HTTP 调用与直接发消息（改走 Outbox）；查询加 `readOnly = true`。

**✅ 正确示例**

```java
@Transactional(rollbackFor = Exception.class)
public PayrollBatch calculate(String batchId) {
    PayrollBatch batch = repository.lockById(batchId);
    List<PayrollItem> items = calculator.compute(batch);
    repository.saveItems(items);
    outbox.append(PayTopics.PAYROLL_APPROVED, batch);
    return repository.updateStatus(batch, BatchStatus.CALCULATED);
}
```

**❌ 错误反例**

```java
@Transactional
public void calculate(String batchId) {
    PayrollBatch batch = repository.findById(batchId);
    restTemplate.postForObject("http://fl-fin/internal/voucher", batch, String.class);
    kafkaTemplate.send("payroll-approved", batch);
    repository.updateStatus(batch, BatchStatus.CALCULATED);
}
```

**错因**：事务持有数据库连接期间做网络调用，连接被长时间占用导致连接池耗尽；消息已发出但事务回滚，下游产生脏数据。

**检查方法**：`grep -rn "restTemplate\|WebClient\|kafkaTemplate" --include=*.java backend | xargs grep -l "@Transactional"` 期望无交集；评审清单第 7 项。

---

#### 3.1.7 SQL 规范（禁止 SELECT *）

**规则说明**：查询必须显式列字段；参数必须命名参数化；必须带 `tenant_id`；必须 `order by` + `limit`（上限 100）；禁止字符串拼接 SQL；禁止业务库做全表聚合。

**✅ 正确示例**

```java
private static final String SQL_PAGE =
        "select id, batch_no, period_no, status, employee_count, net_total "
      + "from pay_payroll_batch "
      + "where tenant_id = :tenantId and status = :status "
      + "order by period_no desc, created_at desc "
      + "limit :limit offset :offset";
```

**❌ 错误反例**

```java
String sql = "select * from pay_payroll_batch where status = '" + status + "'";
jdbcTemplate.queryForList(sql);
```

**错因**：`SELECT *` 在加列后引发映射错误与多余 IO；字符串拼接可被注入（`status=' or '1'='1`）；无租户条件导致跨租户数据泄漏。

**检查方法**

```bash
grep -rniE "select\s+\*" --include=*.java --include=*.xml backend | grep -v target | wc -l   # 期望 0
grep -rn 'queryForList(sql\|"select.*" *+' --include=*.java backend | wc -l                  # 期望 0
```

---

#### 3.1.8 金额、时间、ID、空值

**规则说明**：金额用 `BigDecimal` 且 `DECIMAL(20,4)`；对外支付金额用「分」的 `long`；时间存 UTC、接口用 ISO-8601；主键用 ULID；集合返回空集合不返回 `null`。

**✅ 正确示例**

```java
BigDecimal gross = items.stream()
        .map(PayrollItem::getGrossAmount)
        .reduce(BigDecimal.ZERO, BigDecimal::add)
        .setScale(4, RoundingMode.HALF_UP);
boolean same = a.compareTo(b) == 0;
return items.isEmpty() ? List.of() : items;
```

**❌ 错误反例**

```java
double gross = 0;
for (PayrollItem item : items) { gross += item.getGrossAmount().doubleValue(); }
boolean same = a.equals(b);
return null;
```

**错因**：`double` 二进制浮点无法精确表示 0.1，金额累加必然出现分差；`equals` 比较 scale 不同即判定不等（`1.0` vs `1.00`）；返回 `null` 迫使每个调用方判空，漏一处就 NPE。

**检查方法**：`grep -rn "double\|float" --include=*.java backend | grep -i "amount\|money\|price"` 期望 0；评审清单第 1 项。

---

#### 3.1.9 参数校验与 DTO

**规则说明**：请求体用 `record` + `jakarta.validation` 注解；controller 入参加 `@Valid`；禁止用 entity 直接接请求体。

**✅ 正确示例**

```java
public record PayrollBatchRequest(
        @NotBlank @Pattern(regexp = "^\\d{4}-\\d{2}$", message = "期间格式应为 yyyy-MM") String periodNo,
        @NotNull @Min(1) @Max(5000) Integer employeeCount,
        String remark) {
}

@PostMapping
public ApiResponse<PayrollBatch> create(@Valid @RequestBody PayrollBatchRequest request) { ... }
```

**❌ 错误反例**

```java
@PostMapping("/batches")
public ApiResponse<Object> create(@RequestBody PayrollBatchEntity entity) {
    return ApiResponse.ok(service.save(entity));
}
```

**错因**：entity 直接接参允许客户端写入 `tenant_id`、`created_at`、`is_deleted` 等内部字段（批量赋值漏洞）；无校验导致脏数据入库。

**检查方法**：`grep -rn "@RequestBody .*Entity" --include=*.java backend` 期望 0；评审清单第 9 项。

---

#### 3.1.10 注释

**规则说明**：每个 public 类写一句"负责什么"；涉及租户绕过、加解密、金额计算必须写"为什么"；禁止注释掉的旧代码与无负责人日期的 TODO。

**✅ 正确示例**

```java
/**
 * 薪酬算薪：把薪资档案 + 考勤月结 + 社保配置算成一张工资表。
 * 注意：金额 scale 固定 4 位，四舍五入 HALF_UP，口径见 docs/delivery/pay/03-数据库设计.md。
 */
@Service
public class PayrollService {
```

**❌ 错误反例**

```java
// public BigDecimal calc() { ... }
// TODO 以后改成异步
public BigDecimal calc() { ... }
```

**错因**：注释掉的代码让读者不敢删也不敢用；无负责人 TODO 永远没人做，最终变成技术债。

**检查方法**：`grep -rn "TODO" --include=*.java backend | grep -v "TODO(.*20[0-9][0-9]-"` 期望 0（TODO 必须带负责人与日期）。

---

#### 3.1.11 包命名与目录结构（并入 Java 手册第 1 章、2.1 节）

**规则说明**：包名固定四段 `com.fenglin.cloud.{业务模块}.{子模块}.{层级}`，缺一段即不合规；业务模块、子模块用完整小写英文单词（正则 `^[a-z][a-z0-9]*$`），禁止拼音、单字母、无意义缩写；层级只允许使用下表 12 个基础层或 1 个公司扩展层 `event`，禁止自造 `ctrl`、`svc`、`mapper`、`impl` 之类的名字。

| 包段 | 含义 | 约束 | 示例 |
| --- | --- | --- | --- |
| `com.fenglin.cloud` | 公司固定前缀 | 不可修改、不可追加 | `com.fenglin.cloud` |
| `{业务模块}` | 核心业务域 | 完整小写英文单词，与 1.2 的业务域目录同名 | `pay`、`hcm`、`fin` |
| `{子模块}` | 域内细分功能 | 完整小写英文单词，禁止 `a`、`common2` | `payroll`、`payslip` |
| `{层级}` | 技术分层 | 取 12 个基础层或扩展层 `event` 之一 | `controller`、`service.impl`、`event` |

| 层级 | 全限定名后缀 | 职责一句话 |
| --- | --- | --- |
| `controller` | `.controller` | 接请求、做参数校验、调 service、返回响应 |
| `service` | `.service` | 业务能力接口与事务入口 |
| `service.impl` | `.service.impl` | service 接口的实现 |
| `dao` | `.dao` | 数据访问，只做增删改查 |
| `entity` | `.entity` | 与数据库表一一对应的持久化对象 |
| `dto` | `.dto` | 接口入参与内部传输对象 |
| `vo` | `.vo` | 返回给前端的展示对象 |
| `config` | `.config` | Bean 注册与框架配置 |
| `util` | `.util` | 无状态通用工具方法 |
| `constant` | `.constant` | 固定不变的常量 |
| `enums` | `.enums` | 固定枚举值 |
| `exception` | `.exception` | 自定义异常类 |
| `event`（公司扩展层） | `.event` | 领域事件发布/订阅、事件载荷与转换 |

**扩展层规则**：`event` 是丰麟云创在 Java 手册 12 个基础层之外登记的**唯一**扩展层，用于承接领域事件（如 `fl.expense.claim.approved.v1`）。`event` 包内只允许放事件类、事件载荷（payload）与实体到载荷的转换方法；禁止写业务判断、事务编排、数据库访问与外部调用。新增第二个扩展层必须先改本节并过架构评审。

**目录树（一个业务域一个 Maven 模块，与 1.6 的 `backend/domains/` 对应）**

```text
backend/domains/pay/                      # 业务模块：薪酬域（对应包 com.fenglin.cloud.pay）
├── pom.xml
└── src/main/java/com/fenglin/cloud/pay/
    ├── payroll/                          # 子模块：算薪
    │   ├── controller/PayrollBatchController.java
    │   ├── service/PayrollService.java
    │   ├── service/impl/PayrollServiceImpl.java
    │   ├── dao/PayrollBatchDao.java
    │   ├── entity/PayrollBatchEntity.java
    │   ├── dto/PayrollBatchCreateDto.java
    │   ├── vo/PayrollBatchVo.java
    │   ├── config/PayrollRuleConfig.java
    │   ├── util/PayrollAmountUtil.java
    │   ├── constant/PayrollConstants.java
    │   ├── enums/PayrollStatusEnum.java
    │   ├── exception/PayrollException.java
    │   └── event/PayrollBatchApprovedEvent.java   # 领域事件与载荷转换
    └── payslip/                          # 子模块：工资条
        └── ...（同样 13 个层级目录：12 个基础层 + `event`，用不到的层级不建空目录）
```

**命名正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `com.fenglin.cloud.pay.payroll.controller` | `com.fenglin.cloud.pay.controller` | 跳过子模块，域内功能一多就无法定位 |
| `com.fenglin.cloud.pay.payroll.service.impl` | `com.fenglin.cloud.pay.payroll.impl` | 层级不在白名单，且看不出是实现层 |
| `com.fenglin.cloud.pay.payroll.vo` | `com.fenglin.cloud.pa.vo` | 业务模块缩写，半年后无人能还原 |
| `com.fenglin.cloud.order.address.service` | `com.fenglin.cloud.dingdan.dizhi.service` | 拼音命名，与英文代码混用后检索失效 |
| `com.fenglin.cloud.pay.payroll.dao` | `com.fenglin.cloud.pay.payroll.mapper` | `mapper` 不在层级白名单，与 13 个层级（12 基础层 + event）规则冲突 |

**新手常见错误**

1. 包段顺序颠倒，把层级写在业务模块前面 → 编译能过、评审必拒。
2. 用拼音或 `temp`、`test2`、`a` 做包名 → 检索与交接成本高，无法判断归属。
3. 只为放一个类新建第五层包（如 `controller.v2`） → 版本用 URL 或请求头表达，不用包名。
4. 把工具类塞进 `service` → 事务与依赖被污染，单元测试无法隔离。

**检查方法**

```bash
grep -rn "^package com.fenglin.cloud" backend --include=*.java | grep -vE "\.(controller|service|service\.impl|dao|entity|dto|vo|config|util|constant|enums|exception|event)\." | wc -l   # 期望 0
mvn -B checkstyle:check     # PackageName 规则拦截前缀与段格式
```

---

#### 3.1.12 分层职责与跨层调用（并入 Java 手册 2.2、2.3 节）

**规则说明**：只允许单向链路 `controller → service → service.impl → dao`；每一层的「能放什么 / 不能放什么」按下表执行；返回对象按层固定，禁止混用。

| 层级 | 允许存放 | 禁止存放 |
| --- | --- | --- |
| `controller` | 路由、参数接收、`@Valid` 校验、调用 service、组装响应 | 业务计算、直接调 dao、拼 SQL |
| `service` | 业务接口、事务注解声明、跨子模块编排 | SQL、事务实现细节、前端响应格式 |
| `service.impl` | 业务实现、事务边界、调用 dao 与外部服务 | 接口定义、静态工具方法、HTTP 对象 |
| `dao` | 单表/多表查询、增删改、结果映射 | 业务判断、DTO/VO 转换、跨库 JOIN |
| `entity` | 与表字段一一对应的属性 | 展示字段、计算字段、脱敏逻辑 |
| `dto` | 接口入参、内部传输对象 | 数据库映射注解、直接返回前端的展示字段 |
| `vo` | 返回前端的展示数据（含脱敏后字段） | 数据库字段全量映射、内部流转字段 |
| `config` | `@Bean` 注册、框架参数绑定 | 业务逻辑、工具方法 |
| `util` | 无状态静态方法（字符串、日期、金额） | 依赖业务对象的方法、数据库访问 |
| `constant` | `public static final` 常量 | 可变变量、业务判断 |
| `enums` | 固定枚举值与简单判定方法 | 动态生成值、复杂业务流程 |
| `exception` | 自定义异常类与错误码绑定 | 异常处理逻辑、业务代码 |
| `event`（扩展层） | 领域事件的发布与订阅、事件载荷定义、entity/dto 到载荷的转换 | 业务计算、事务编排、数据库访问、跨域直连调用 |

**返回对象固定规则**：`dao` 只返回 `entity`；`service` 只返回 `dto`；`controller` 只返回 `vo`（统一包在 `ApiResponse<T>` 内）。三类对象之间用显式转换方法转换，禁止把 `entity` 直接返回给前端。

**✅ 正确示例**

```java
// controller：只做路由与封装
@GetMapping
@RequirePermission({"pay:payroll:read"})
public ApiResponse<PayrollBatchVo> detail(@RequestParam String batchId) {
    return ApiResponse.ok(payrollService.getBatchVo(batchId));
}
```

```java
// service.impl：事务边界在此层，调用 dao 拿 entity，转成 dto
@Transactional(readOnly = true)
public PayrollBatchDto getBatch(String batchId) {
    PayrollBatchEntity entity = payrollBatchDao.selectById(batchId, TenantContext.requireTenantId());
    return PayrollConverter.toDto(entity);
}
```

**❌ 错误反例**

```java
@RestController
public class PayrollBatchController {
    @Autowired private PayrollBatchDao payrollBatchDao;        // controller 直连 dao

    @GetMapping("/detail")
    public PayrollBatchEntity detail(String id) {               // 直接返回 entity
        return payrollBatchDao.selectById(id, null);           // 也没有租户条件
    }
}
```

**错因**：controller 直连 dao 绕过事务与权限校验，越权与脏数据同时出现；返回 entity 会把 `tenant_id`、内部备注等字段全部暴露给前端；`selectById(id, null)` 缺少租户条件，属串租户缺陷（见 3.8.6）。

**检查方法**

```bash
grep -rn "Dao\|Repository" backend/domains/*/src/main/java/**/controller/ | wc -l    # 期望 0
grep -rn "return .*Entity" backend/domains/*/src/main/java/**/controller/ | wc -l    # 期望 0
mvn -B test -Dtest=ArchitectureTest          # ArchUnit 固化「禁止跨层调用」
```

---

#### 3.1.13 命名细则：类、接口、方法、变量、常量、枚举（并入 Java 手册第 3 章）

**规则说明**：所有命名必须是有明确含义的完整英文单词，禁止拼音、禁止无意义缩写、禁止单字母（循环下标 `i`、`j` 除外）；按下表执行驼峰规则。

| 命名类型 | 规则 | ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- | --- | --- |
| 类名 | 大驼峰 + 角色后缀（`Controller`/`Service`/`ServiceImpl`/`Dao`/`Entity`/`Dto`/`Vo`/`Config`/`Util`/`Exception`） | `PayrollBatchController`、`PayrollStatusEnum` | `PayrollCtl`、`DemoClass` | 无角色后缀，看不出分层 |
| 接口名 | 大驼峰，体现能力，不加 `I` 前缀 | `PayrollService`、`SmsGateway` | `IPayrollService`、`PayrollInterface` | 前缀无意义，与实现类混排时难读 |
| 方法名 | 小驼峰，动词开头 | `getBatchById`、`calculateMonthlyTax` | `batch()`、`doSomething()` | 无动作语义 |
| 布尔方法 | `is/has/can` 开头 | `isLocked`、`hasPermission` | `locked()` | 调用处读不出返回值含义 |
| 变量名 | 小驼峰，名词 | `orderAmount`、`isValid` | `je`、`temp`、`a` | 拼音缩写与无意义命名 |
| 常量名 | 全大写下划线 | `MAX_PAGE_SIZE`、`ORDER_STATUS_PAID` | `maxSize`、`constant1` | Checkstyle `ConstantName` 直接拦截 |
| 枚举类 | 大驼峰 + `Enum` 后缀 | `PayrollStatusEnum` | `PayrollStatus` | 与实体/表名混淆 |
| 枚举项 | 全大写下划线 | `ORDER_STATUS_UNPAID` | `unpaid`、`role1` | 与常量规范不一致 |
| 测试方法 | `场景_条件_期望` | `approve_whenAmountExceedsLimit_throwsException` | `test1()` | 失败时无法从名字判断意图 |

**正反例（同一功能的两段代码）**

```java
// ✅ 正确
public class PayrollBatchServiceImpl implements PayrollService {
    private static final int MAX_BATCH_SIZE = 5000;
    public boolean isLocked(String batchId) { ... }
}
```

```java
// ❌ 错误
public class PaySvc {                          // 缩写、无后缀
    private static final int maxSize = 5000;   // 常量小写
    public boolean locked() { ... }            // 布尔缺 is 前缀
}
```

**检查方法**：`mvn -B checkstyle:check` 覆盖 `TypeName`、`MethodName`、`LocalVariableName`、`MemberName`、`ParameterName`、`ConstantName` 六项，期望 `BUILD SUCCESS`；拼音与缩写由评审按本表核对。

---

#### 3.1.14 格式细则：4 空格、120 列、空行、括号、import 顺序（并入 Java 手册第 4 章）

**规则说明**：格式只认 IDEA 团队方案 + Checkstyle 两道关，人工不再争论。

| 项 | 固定值 | 反面后果 |
| --- | --- | --- |
| 缩进 | 4 个空格，禁止 Tab，`Continuation indent` 8 | Tab 与空格混用导致整文件 diff |
| 行宽 | ≤ 120 字符，超出必须换行 | 评审界面横向滚动，容易漏看条件 |
| 空行 | 方法之间 1 个空行；方法内逻辑分段 1 个空行；类成员与构造器之间 1 个空行 | 长方法糊成一片，缺陷定位慢 |
| 括号 | 左括号同行，右括号单独占行并与对应左括号对齐 | 括号错位造成阅读歧义 |
| Import | 按 `java.*` → `javax.*` → 第三方 → `com.fenglin.*`（公司内部）→ 本项目 分组，组内字母序，禁止 `*`，禁止未使用 | 通配符导入导致类冲突与编译期歧义 |
| 文件尾 | 文件末尾保留 1 个空行，编码 UTF-8，换行符 LF | Windows CRLF 混入后整文件变动 |

**import 顺序示例**

```java
package com.fenglin.cloud.pay.payroll.controller;

import java.math.BigDecimal;                                   // 1. java.*
import java.util.List;

import jakarta.validation.Valid;                                // 2. javax.* / jakarta.*

import org.springframework.web.bind.annotation.GetMapping;      // 3. 第三方
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;                // 4. 公司内部
import com.fenglin.cloud.common.security.RequirePermission;

import com.fenglin.cloud.pay.payroll.dto.PayrollBatchCreateDto;  // 5. 本项目
import com.fenglin.cloud.pay.payroll.vo.PayrollBatchVo;
```

**❌ 错误反例**

```java
import java.util.*;                       // 通配符导入
import com.fenglin.cloud.common.api.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;   // 第三方排在公司内部之后，顺序错
import java.math.BigDecimal;              // java.* 未放在最前
```

**错因**：通配符导入在类名冲突时编译报错且难以定位；import 顺序错乱使每次合并都产生无意义冲突；未使用导入会让评审误以为有依赖。

**检查方法**

```bash
mvn -B checkstyle:check                                                          # Indentation/LineLength/CustomImportOrder
grep -rnP "\t" backend --include=*.java | wc -l                                  # 期望 0
awk 'length > 120 {print FILENAME":"FNR}' $(git ls-files '*.java') | head         # 期望无输出
```

---

#### 3.1.15 注释：Javadoc 与复杂逻辑（并入 Java 手册第 5 章）

**规则说明**：注释解释「为什么」和「约束」，不复述代码。公共类、公共方法必须有 Javadoc；复杂判断、魔法值、临时标记必须有单行注释并写清原因。

**类注释模板**

```java
/**
 * 薪酬批次控制器
 * 负责薪酬批次的列表、详情、审批接口请求处理，不做业务计算
 *
 * @author 张伟
 * @since 2026-01-05
 */
@RestController
@RequestMapping("/api/pay/payroll-batches")
public class PayrollBatchController {
}
```

**公共方法注释模板**

```java
/**
 * 按用户查询工资条列表
 *
 * @param userId 用户唯一标识，不能为 null
 * @param period 账期，格式 yyyy-MM，不能为空
 * @return 工资条列表，无数据返回空集合，不返回 null
 */
public List<PayslipVo> listPayslip(Long userId, String period) {
}
```

**必须加注释的 5 个位置**

| 序号 | 位置 | 要求 |
| --- | --- | --- |
| 1 | 所有公共类、公共接口 | 类 Javadoc，说明「负责什么」 |
| 2 | 所有 `public` 方法 | 方法 Javadoc，含 `@param`、`@return` |
| 3 | 超过 3 层的嵌套判断 | 在判断上方用 1 行注释说明业务原因 |
| 4 | 魔法值 | 先定义为 `constant` 常量并注释含义；确需内联时在行尾注释来源 |
| 5 | `TODO` / `FIXME` | 格式 `// TODO(姓名, 2026-03-31): 原因`，缺任一项评审拒绝 |

**正反例**

| ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- |
| `// 金额为 0 时按免缴处理，避免生成 0 元工资条（见 pay 域需求 FL-231）` | `// 如果金额是 0` | 复述代码，未说明为什么这样处理 |
| `// TODO(张伟, 2026-03-31): 等财务确认后再改为按天折算` | `// TODO 改一下` | 无负责人、无期限，永远无人处理 |
| `/** @param batchId 批次 ID，不能为 null */` | `// 这个方法是查地址的` | 无参数与返回值说明，信息量为零 |

**检查方法**：`mvn -B checkstyle:check` 的 `MissingJavadocType`、`MissingJavadocMethod`、`TodoComment` 三项；评审按上表 5 个位置逐项核对。

---

#### 3.1.16 异常与日志的强制写法（并入 Java 手册 6.1、6.2 节）

**异常规则**

1. 捕获粒度必须精确到具体异常类型，禁止 `catch (Exception e)`、`catch (Throwable t)`。
2. 业务失败必须抛自定义业务异常（`BusinessException` / 域内 `exception` 包中的异常），并携带错误码。
3. 禁止吞异常：`catch` 块内至少做一件事——记录 error 日志并抛出、或转换成业务异常抛出。
4. `finally` 只用于资源释放，禁止写业务逻辑与 `return`。
5. 异常信息禁止拼接敏感数据，禁止把原始 SQL 与堆栈直接返回前端。

**✅ 正确示例**

```java
try {
    payrollBatchDao.updateStatus(batchId, status, TenantContext.requireTenantId());
} catch (DataAccessException e) {
    log.error("更新薪酬批次状态失败, batchId:{}", batchId, e);
    throw new BusinessException(PayrollErrorCode.UPDATE_FAIL);
}
```

**❌ 错误反例**

```java
try {
    payrollBatchDao.updateStatus(batchId, status, tenantId);
} catch (Exception e) {
    // 什么都不做
}
```

**错因**：捕获通用异常后吞掉，失败在监控上表现为「成功」，数据错乱只能等客户投诉才发现；`Checkstyle IllegalCatch` 与 `EmptyCatchBlock` 会直接拦截。

**日志规则**

1. 统一 SLF4J：`private static final Logger log = LoggerFactory.getLogger(Xxx.class);`。
2. 必须用 `{}` 占位符，异常对象放最后一个参数；禁止字符串拼接、禁止 `System.out`、`printStackTrace`。
3. 级别固定：`debug` 调试细节、`info` 关键流程节点、`warn` 可恢复异常、`error` 需要人工介入的失败。
4. 禁止打印密码、令牌、完整手机号、身份证号、银行卡号；必须打印时先脱敏（见 3.7.6）。
5. 关键链路日志必须带 `requestId` 与 `tenantId`（由 MDC 注入），禁止手写拼接。

**✅ 正确示例**

```java
log.info("创建薪酬批次成功, batchId:{}, tenantId:{}", batchId, TenantContext.requireTenantId());
```

**❌ 错误反例**

```java
log.info("创建薪酬批次成功, batchId:" + batchId + ", 密码:" + password);
```

**错因**：字符串拼接在日志级别未开启时也执行，浪费 CPU；把密码写进日志违反等保三级审计要求（见 3.7.6）。

**检查方法**

```bash
grep -rn "System.out\|printStackTrace" --include=*.java backend | grep -v target | wc -l    # 期望 0
grep -rnE "log\.(info|warn|error)\([^)]*\+" --include=*.java backend | wc -l               # 期望 0
mvn -B checkstyle:check    # IllegalCatch / EmptyCatchBlock / 日志拼接正则
```

---

#### 3.1.17 SQL 与接口约束（并入 Java 手册 6.3、6.4 节）

**SQL 规则**

1. 禁止 `SELECT *`，必须显式列出字段。
2. 所有参数必须预编译绑定（`?` 或 `#{}`），禁止字符串拼接 SQL 与 `${}` 拼接用户输入。
3. 事务边界固定在 `service` 的 `public` 方法，禁止在 `controller`、`dao` 上开事务，禁止事务内包裹远程调用。
4. 索引命名 `idx_{表名}_{字段名}`，表名省略域前缀（`pay_payroll_batch` 写作 `pay_batch`），与 3.6.2 示例一致；索引见 3.6.2 的组合顺序要求。
5. 批量写操作必须评估幂等，重复提交不得产生重复数据（唯一索引或业务去重键）。

**✅ 正确示例**

```sql
SELECT id, tenant_id, user_id, amount, status
FROM pay_payslip
WHERE tenant_id = ? AND user_id = ?
```

**❌ 错误反例**

```sql
SELECT * FROM pay_payslip WHERE user_id = " + userId
```

**错因**：`SELECT *` 在加字段后把敏感列带到前端，且无法走覆盖索引；字符串拼接导致 SQL 注入，等保测评直接判不符合。

**接口规则**

1. URL 用小写单词 + 横杠：`/api/pay/payroll-batches/{id}`，禁止 `/getUserAddress` 这类驼峰动词路径。
2. 版本通过 URL 前缀（`/api/v1/...`）或请求头 `X-FL-Api-Version` 表达，禁止用包名或类名表达版本。
3. 所有接口返回统一结构 `ApiResponse<T>`（Java 手册称 `Result`，本手册统一用 `ApiResponse`），成功 `code=OK`，失败带错误码与 `requestId`。
4. 所有入参必须校验：`@Valid` + `jakarta.validation` 注解，校验失败返回 400 与字段级错误。
5. 写接口必须声明 `@RequirePermission` 权限点，详见 3.9。

**✅ 正确示例**

```java
@PostMapping("/api/v1/pay/payroll-batches")
@RequirePermission({"pay:payroll:create"})
public ApiResponse<PayrollBatchVo> create(@Valid @RequestBody PayrollBatchCreateDto dto) {
    return ApiResponse.ok(payrollService.createBatch(dto));
}
```

**❌ 错误反例**

```java
@RequestMapping("/getPayrollBatch")
public Map<String, Object> get(String id) { ... }     // 驼峰动词路径、无版本、自造响应体
```

**错因**：路径不规范导致网关鉴权规则与文档生成全部失配；`Map` 响应体没有错误码与类型约束，前端无法统一处理。

**检查方法**

```bash
grep -rn "select \*\|SELECT \*" backend --include=*.java --include=*.xml | wc -l    # 期望 0
grep -rn "@PostMapping\|@PutMapping\|@DeleteMapping" backend/domains | wc -l   # 写接口数量
grep -rn "@RequirePermission" backend/domains | wc -l                          # 权限点数量，必须 ≥ 写接口数量
```

---

#### 3.1.18 新手最容易犯的 10 条错误（并入 Java 手册 7.2 节）

| # | 错误做法 | 直接后果 | 正确做法 | 对应条款 |
| --- | --- | --- | --- | --- |
| 1 | 包名用拼音（`yonghu`） | 半年后无人能还原含义，检索不到 | 用完整英文单词 `user` | 3.1.11 |
| 2 | controller 直接调 dao | 绕过事务与权限，越权与脏数据 | 经 service 中转 | 3.1.12 |
| 3 | 用无意义缩写命名（`Ord`、`je`、`temp`） | 评审无法判断意图，改动风险高 | 写完整英文单词 | 3.1.13 |
| 4 | 吞异常（`catch` 内什么都不做） | 失败被当成功，问题延迟暴露 | 记录 error 并抛业务异常 | 3.1.16 |
| 5 | 日志用字符串拼接 | 性能损耗，且易把敏感值写进日志 | `{}` 占位符 + 脱敏 | 3.1.16 |
| 6 | 写 `SELECT *` | 多余字段泄露、索引失效 | 显式列字段 | 3.1.17 |
| 7 | 缩进用 Tab | 整文件 diff，评审无法看真实改动 | 4 空格 | 3.1.14 |
| 8 | 魔法值直接写死（`if (status == 3)`） | 业务含义丢失，改一处漏三处 | 定义常量或枚举 | 3.1.13 |
| 9 | 提交时 Checkstyle 有报错 | CI 直接拒绝合并，返工 | 提交前 `mvn -B checkstyle:check` | 3.1.14 |
| 10 | 跨层返回对象混用（controller 返回 entity） | 泄露 `tenant_id` 与内部字段 | controller 返回 `vo` | 3.1.12 |

---

#### 3.1.19 提交前自检（并入 Java 手册 7.3 节与附录 C）

编码完成后，本地先跑两条命令，全部通过再勾选自检项：

```bash
mvn -B checkstyle:check        # 期望 BUILD SUCCESS，warning 也算失败
mvn -B test                    # 期望 Tests run 全绿，无 @Disabled 遗留
```

**基础自检 10 项（每次提交必须全勾）**

- [ ] 包名符合 `com.fenglin.cloud.{业务模块}.{子模块}.{层级}`，层级取自 12 个基础层或扩展层 `event`
- [ ] 类、方法、变量命名均为完整英文，无拼音、无缩写、无单字母（循环下标除外）
- [ ] 无 controller 直连 dao，返回对象按层固定（dao→entity、service→dto、controller→vo）
- [ ] 代码已由 IDEA 自动格式化：4 空格、≤ 120 列、import 分组且无通配符
- [ ] 公共类与公共方法都有 Javadoc，`TODO/FIXME` 带负责人与截止日期
- [ ] 无吞异常，`catch` 粒度精确且抛出业务异常
- [ ] 日志用占位符、带 `requestId`，无明文敏感信息
- [ ] 无 `SELECT *`，SQL 全参数绑定，事务在 service 方法上
- [ ] 本地启动自测通过，新增/修改链路有单测覆盖
- [ ] `mvn -B checkstyle:check` 无任何报错

**完整 38 项自检清单**（含 SaaS 专项、质量与安全、提交与协作、一票否决 8 项）见 **附录 D.2**；提交 PR 时把 B、C、D 三部分的勾选结果粘贴到 PR 描述，评审人按一票否决清单先做否决判断。

### 3.2 Git 提交信息规范（Conventional Commits）

#### 3.2.1 提交格式

**规则说明**：格式为 `{类型}({范围}): {描述}`；类型取白名单 11 个；描述 ≤ 50 字符、祈使句、不加句号；正文写"为什么"；破坏性变更用 `!` + `BREAKING CHANGE` 脚注。

**✅ 正确示例**

```text
feat(pay): 新增算薪批次批量导入接口

支持 5000 人以内 Excel 导入，逐行校验工号与薪资项目，失败行返回行号与原因。
关联需求：FL-231
```

```text
fix(gateway)!: 租户限流改为按 tenantId 隔离

BREAKING CHANGE: 原全局令牌桶移除；所有租户配额需在租户中心配置，未配置时取默认 120 QPS。
```

**❌ 错误反例**

```text
update
fix bug
修改代码
Feat(Pay): 新增导入。
feat: 新增导入，修复问题，重构代码，顺便改配置
```

**错因**：无类型无法自动生成 CHANGELOG；大写类型与句号违反规范导致 commitlint 失败；一个提交干多件事无法单独回滚；无范围时无法按模块统计。

**检查方法**

```bash
npx commitlint --from origin/main --to HEAD --verbose    # 期望 0 problems
git log --oneline -20                                     # 人工核对格式
```

#### 3.2.2 类型白名单

**规则说明**：只允许 `feat`、`fix`、`docs`、`style`、`refactor`、`perf`、`test`、`build`、`ci`、`chore`、`revert`。

**✅ 正确示例**：`perf(pay): 工资表查询补 (tenant_id, period_no) 索引`

**❌ 错误反例**：`feature(pay): 新增导入`、`hotfix(pay): 修复`、`update: 改了点东西`

**错因**：非白名单类型不会被 CHANGELOG 归入"新增/修复"章节，发布说明缺失内容。

**检查方法**：commitlint `type-enum` 规则；CI 中失败即阻断合并。

#### 3.2.3 提交粒度

**规则说明**：单次提交 ≤ 400 行改动；一个提交只做一件事；格式化改动必须单独提交。

**✅ 正确示例**：`refactor(pay): 把算薪逻辑从 controller 下沉到 service`（只移动代码，不改行为）

**❌ 错误反例**：一个提交里同时"改业务逻辑 + 全文件缩进 + 升级依赖"

**错因**：评审无法分辨真实改动；出问题无法单独 revert 其中一项。

**检查方法**：`git show --stat HEAD` 看改动行数；PR 页面 Files changed 数。

---

### 3.3 分支管理规范

#### 3.3.1 选用 Trunk-Based 并说明理由

**规则说明**：采用 **Trunk-Based Development（主干开发）**，不采用 GitFlow。

**选择理由（三条硬依据）**

1. **发布节奏**：本产品按周迭代 + 随时热修，GitFlow 的 `develop` 长期分叉会导致合并冲突与回归成本随分支寿命线性上升。
2. **工程现状**：CI 在 `main` 上跑 `mvn verify` + 前端构建 + 安全扫描，主干必须始终可发布；Trunk-Based 天然满足"main 随时可出包"。
3. **可回滚**：小 PR 快速合并 + 功能开关，比长分支更易定位与回滚。

**分支清单**

| 分支 | 用途 | 生命周期 |
| --- | --- | --- |
| `main` | 唯一可发布分支 | 永久，受保护 |
| `feature/{需求号}-{短描述}` | 新功能 | ≤ 5 个工作日，合并即删 |
| `fix/{缺陷号}-{短描述}` | 缺陷修复 | ≤ 2 个工作日 |
| `hotfix/{版本号}-{短描述}` | 生产紧急修复（从 tag 切） | 合并即删，需同时回合 `main` |
| `release/{版本号}` | 封板稳定化，只收 fix | 上线后 1 个月删除 |

**✅ 正确示例**

```bash
git checkout main && git pull --rebase
git checkout -b feature/FL-231-payroll-import
```

**❌ 错误反例**

```bash
git checkout -b develop              # 引入长期分叉
git checkout -b zhangsan             # 个人名
git checkout -b Feature/Payroll_Import
git checkout -b feature/payroll-import-2026-12-30-v2-final
```

**错因**：`develop` 长期存在导致"合并地狱"；个人分支无法关联需求也无法判断能否删除；大写与下划线不符合命名规则；无意义后缀说明没有明确完成标准。

**检查方法**

```bash
git branch -r | grep -v "main\|release/" | wc -l        # 期望与在研需求数一致
git for-each-ref --sort=-committerdate refs/remotes/origin \
  --format='%(refname:short) %(committerdate:short)' | head -20    # 人工核对寿命
```

#### 3.3.2 主干保护

**规则说明**：`main` 必须开启分支保护：禁止直接 push、禁止 force push、必须 PR、必须 CI 绿、必须 2 人评审、必须解决全部评论。

**✅ 正确示例**：PR 页面显示 "Required statuses: backend, frontend, security, contract" 全绿后 Merge 按钮才可用。

**❌ 错误反例**：直接 `git push origin main` 成功；或用管理员权限绕过保护。

**错因**：绕过保护意味着未评审、未测试的代码可直达生产，任何一次误操作都会直接变成线上事故。

**检查方法**：仓库 `Settings → Branches` 截图归档；尝试 `git push origin main` 应被拒。

#### 3.3.3 每日同步

**规则说明**：每天开工前 `git fetch && git rebase origin/main`；禁止长期不合并；冲突就地解决，禁止 `--skip`。

**✅ 正确示例**

```bash
git fetch origin
git rebase origin/main
# 解决冲突后
git add . && git rebase --continue
```

**❌ 错误反例**

```bash
git merge main                 # 在功能分支上反复 merge 主干，历史出现大量气泡
git rebase --skip              # 跳过冲突提交，代码丢失
```

**错因**：反复 merge 让历史不可读且 revert 困难；`--skip` 会静默丢弃代码。

**检查方法**：`git log --graph --oneline main..HEAD` 期望为线性。

---

### 3.4 PR 合并审核规范

#### 3.4.1 PR 提交要求

**规则说明**：单 PR ≤ 400 行；标题符合提交规范；正文填满 6 项（改了什么/为什么/影响面/怎么验证/怎么回滚/截图）；关联需求号。

**✅ 正确示例**

```markdown
## 改了什么
新增 POST /api/pay/payroll-batches/import，支持 5000 人以内 Excel 导入。
## 为什么要改
客户 FL-231：每月手工录入 3000 人薪资耗时 2 天。
## 影响面
新增表 pay_payroll_import_log（V12）；前端 pay-app 新增导入弹窗；不改既有接口。
## 怎么验证
1) mvn -B -pl backend/domains/pay -am verify → BUILD SUCCESS
2) 导入 5000 行 → 成功 5000，耗时 8.2s
3) 3 行错误数据 → 返回行号 12/45/90
4) B 租户令牌访问 A 租户记录 → 404
## 怎么回滚
helm rollback fl-hub；V12 仅新增表，旧版本不受影响。
## 截图
（导入成功页 + 失败明细页）
```

**❌ 错误反例**

```markdown
## 改了什么
改了一下
## 怎么验证
本地跑过了
```

**错因**：评审无法判断影响面，也无法验证；出问题后无人知道怎么回滚。

**检查方法**：`.github/PULL_REQUEST_TEMPLATE.md` 必填项校验；评审清单第 12 项（回滚方案）。

#### 3.4.2 评审规则

**规则说明**：2 名评审（至少 1 名模块 owner）；4 小时内首次响应；第 1 人看正确性，第 2 人看规范与影响面；每条评论必须有结论；禁止自审自合。

**✅ 正确示例**：评审评论 "这里 `tenant_id` 条件漏了，A 租户能查到 B 租户数据，请补上并加越权用例" → 作者补代码 + 用例 → 评审人 Resolve。

**❌ 错误反例**：作者自己点 Approve 并 Merge；评论无回复直接 Resolve；只回复 "好的" 但不改。

**错因**：自审等于无评审；无回复 Resolve 会隐藏未修复的问题，上线后暴露。

**检查方法**：平台侧设置 "Do not allow bypassing"；评审记录抽查 5 个 PR。

#### 3.4.3 评审清单（12 项）

**规则说明**：每条 PR 必须逐项核对，缺项视为未评审。

| # | 检查项 | 不合格的样子 |
| --- | --- | --- |
| 1 | 逻辑与需求一致，异常分支有处理 | 只处理成功路径 |
| 2 | 查询均带 `tenant_id`，越权已测 | 漏租户条件 |
| 3 | 分层正确 | controller 里查库 |
| 4 | 统一 `Result` 返回 | 返回 `Map` |
| 5 | 日志占位符、无敏感信息 | 打印手机号 |
| 6 | 无 `SELECT *`、有索引、分页有上限 | 全表扫描 |
| 7 | 事务边界正确 | 事务内调外部接口 |
| 8 | 契约同步更新 | 代码改了契约没改 |
| 9 | 单测覆盖新增逻辑 | 只测正常值 |
| 10 | 无硬编码密钥/地址/租户 | 写死 `T001` |
| 11 | 无性能隐患（N+1、循环查库） | 列表循环查 100 次 |
| 12 | 有回滚方案，迁移向后兼容 | 直接 `DROP COLUMN` |

**检查方法**：PR 模板附该清单，评审人逐条勾选；CI 已自动覆盖第 5、6、10 项。

---
### 3.5 接口文档编写规范（OpenAPI 3.1）

#### 3.5.1 路径与方法

**规则说明**：路径 `/api/{域}/{资源}`，资源用复数短横线；动作用 HTTP 方法表达；查询不得用 POST；管理端统一 `/api/admin/**`；开放 API 统一 `/api/open/v1/**`；内部接口 `/api/internal/**` 不进对外契约。

**✅ 正确示例**

```yaml
paths:
  /api/pay/payroll-batches:
    get:
      operationId: listPayrollBatches
      summary: 分页查询算薪批次
    post:
      operationId: createPayrollBatch
      summary: 创建算薪批次
  /api/pay/payroll-batches/{id}/approve:
    post:
      operationId: approvePayrollBatch
```

**❌ 错误反例**

```yaml
paths:
  /getPayrollBatchList:
    post:
      summary: 获取列表
```

**错因**：REST 语义丢失导致缓存、幂等、权限策略无法按方法统一处理；动词 URL 无法表达资源层级。

**检查方法**：`npx @redocly/cli lint docs/api/*.yaml`（规则 `path-params-defined`、`operation-operationId`、`no-ambiguous-paths`）。

#### 3.5.2 响应与错误码

**规则说明**：响应固定 `{code, message, requestId, data}`；错误码 `FL` + 服务号 3 位 + HTTP 状态 3 位；每个接口在契约里列出至少 200、400、403、404、500 五种响应。

**✅ 正确示例**

```yaml
responses:
  '200': { description: 成功, content: { application/json: { schema: { $ref: '#/components/schemas/OkPayrollBatch' } } } }
  '400': { description: 参数错误, content: { application/json: { schema: { $ref: '#/components/schemas/Error' } } } }
  '403': { description: 无权限或跨租户, content: { application/json: { schema: { $ref: '#/components/schemas/Error' } } } }
```

**❌ 错误反例**

```yaml
responses:
  '200': { description: ok }
```

**错因**：没有错误响应定义，前端无法预知失败码，也无法写错误文案映射。

**检查方法**：Redocly 规则 `operation-4xx-response` 开启为 error；契约评审检查五种响应是否齐全。

#### 3.5.3 分页、排序、幂等、时间金额

**规则说明**：分页参数 `page`（从 1 开始）与 `size`（默认 20，最大 100）；响应含 `items/total/page/size`；排序 `sort=field,desc`；写接口支持 `Idempotency-Key`；时间为 ISO-8601 UTC；金额为字符串保留 4 位。

**✅ 正确示例**

```json
{ "code": "OK", "message": "success", "requestId": "01J8...", 
  "data": { "items": [], "total": 0, "page": 1, "size": 20,
            "createdAt": "2026-12-30T10:15:30Z", "netTotal": "1999.0000" } }
```

**❌ 错误反例**

```json
{ "list": [], "count": 0, "pageNo": 0, "time": 1767108930000, "amount": 1999.0 }
```

**错因**：字段名各接口不一致，前端要写 N 套解析；毫秒时间戳与浮点金额在跨时区、跨语言时必然出错。

**检查方法**：契约里定义 `PageResult` 与 `Error` 两个公共 schema 并强制 `$ref`；契约测试校验字段名。

---

### 3.6 数据库设计规范

#### 3.6.1 表与字段命名

**规则说明**：表名 `{域前缀}_{业务}` 单数小写下划线；主键统一 `id VARCHAR(40)`（ULID）；租户字段统一 `tenant_id VARCHAR(32) NOT NULL`；时间字段 `created_at/updated_at`；金额 `DECIMAL(20,4)`。

**✅ 正确示例**

```sql
CREATE TABLE pay_payroll_batch (
    id            VARCHAR(40)    PRIMARY KEY,
    tenant_id     VARCHAR(32)    NOT NULL,
    period_no     VARCHAR(7)     NOT NULL,
    net_total     DECIMAL(20,4)  NOT NULL,
    status        VARCHAR(16)    NOT NULL,
    created_at    TIMESTAMP      NOT NULL,
    updated_at    TIMESTAMP      NOT NULL,
    created_by    VARCHAR(32)    NOT NULL,
    is_deleted    BOOLEAN        NOT NULL DEFAULT FALSE
);
```

**❌ 错误反例**

```sql
CREATE TABLE PayrollBatch (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    companyId INT,
    money FLOAT,
    createTime INT
);
```

**错因**：大写表名在 Linux 下大小写敏感、需双引号，迁移到 PG 必失败；自增 ID 暴露业务量且分库困难；`companyId` 不是统一租户字段；`FLOAT` 金额丢精度；`INT` 时间无法读也无法跨时区。

**检查方法**

```bash
grep -rniE "create table [A-Z]" backend/*/*/src/main/resources/db/migration | wc -l   # 期望 0
grep -rniE "(float|double).*(amount|money|price|total)" backend | wc -l               # 期望 0
```

#### 3.6.2 索引

**规则说明**：唯一约束必须带 `tenant_id`；复合索引顺序为「租户 + 过滤 + 排序」；单表索引 ≤ 6；禁止低基数字段单独建索引；索引命名固定 `idx_{表名}_{字段名}`，表名省略域前缀（细则见 3.1.17）。

**✅ 正确示例**

```sql
CREATE UNIQUE INDEX uk_pay_salary_item_code ON pay_salary_item (tenant_id, code);
CREATE INDEX idx_pay_batch_period ON pay_payroll_batch (tenant_id, status, period_no);
```

**❌ 错误反例**

```sql
CREATE UNIQUE INDEX uk_code ON pay_salary_item (code);
CREATE INDEX idx_status ON pay_payroll_batch (status);
```

**错因**：全局唯一导致 A 租户占用了 B 租户的编码，第二个租户无法创建同编码数据；低基数索引几乎不减少扫描量，反而拖慢写入。

**检查方法**：`EXPLAIN (ANALYZE, BUFFERS)` 检查是否走索引；迁移 PR 必须贴执行计划。

#### 3.6.3 外键与删除

**规则说明**：不建物理外键，用逻辑外键 + 应用校验；业务数据一律逻辑删除；禁止跨库外键与跨库 JOIN。

**✅ 正确示例**

```java
// 逻辑外键：存对方 ID，删除时校验引用
if (repository.countByProjectId(projectId) > 0) {
    throw new ApiException("FL100409", "项目下仍有任务，不能删除");
}
```

**❌ 错误反例**

```sql
ALTER TABLE pm_task ADD CONSTRAINT fk_project
  FOREIGN KEY (project_id) REFERENCES pm_project(id) ON DELETE CASCADE;
DELETE FROM pm_project WHERE id = ?;
```

**错因**：物理外键在批量导入、归档、分库时锁表并阻塞；`ON DELETE CASCADE` 会静默删除下游数据，且审计无法追溯。

**检查方法**：`grep -rn "FOREIGN KEY" backend/*/*/src/main/resources/db | wc -l` 期望 0；`grep -rn "DELETE FROM" backend` 期望仅出现在归档脚本。

#### 3.6.4 迁移脚本

**规则说明**：目录 `db/migration`（通用）与 `db/postgresql`（RLS/触发器）；版本号两目录合并后严格递增；`V1~99` 业务、`V100~199` 平台、`V200+` 修复、`V900+` 仅测试；已发布脚本只读；改表只增不删。

**✅ 正确示例**

```sql
-- V12__add_payroll_import_log.sql
CREATE TABLE pay_payroll_import_log ( ... );
CREATE INDEX idx_pay_import_batch ON pay_payroll_import_log (tenant_id, batch_id);
```

**❌ 错误反例**

```sql
-- 库已执行到 V103，却新增 V12__add_memo.sql
ALTER TABLE pay_payroll_batch DROP COLUMN remark;
```

**错因**：低号段插入会被 Flyway 以 `Detected resolved migration not applied` 拒绝启动；删列会让仍在运行的旧版本代码读不到字段，发布即 500。

**检查方法**

```bash
ls backend/domains/pay/src/main/resources/db/migration | sort -V | tail -3   # 确认新脚本号最大
mvn -B -pl backend/domains/pay spring-boot:run -Dspring-boot.run.profiles=postgres   # 期望迁移成功
```

#### 3.6.5 审计字段与只追加表

**规则说明**：所有业务表有 `created_by`；审计表禁止 UPDATE/DELETE（用触发器强制）；审计保留 ≥ 180 天。

**✅ 正确示例**

```sql
CREATE TRIGGER trg_audit_no_update BEFORE UPDATE ON audit_event
  FOR EACH ROW EXECUTE FUNCTION deny_modify();
```

**❌ 错误反例**

```sql
UPDATE audit_event SET result = 'SUCCESS' WHERE id = ?;
DELETE FROM audit_event WHERE created_at < now() - interval '30 days';
```

**错因**：审计可改可删，等保"安全审计"控制项直接不通过，也无法作为司法证据。

**检查方法**：`psql -c "update audit_event set result='X' where id=(select id from audit_event limit 1)"` 期望报错；`scripts/compliance/audit-verify.sh` 校验哈希链。

---

### 3.7 安全开发规范

#### 3.7.1 密钥管理

**规则说明**：密钥只从环境变量/Secret/KMS 注入；缺失时服务启动失败；禁止默认值与硬编码；90 天轮换。

**✅ 正确示例**

```yaml
fl:
  jwt:
    secret: ${FL_JWT_SECRET}
```

**❌ 错误反例**

```yaml
fl:
  jwt:
    secret: fenglin-secret-2026
```

**错因**：密钥入仓后所有有仓库读权限的人都能签发任意用户令牌；泄漏后无法追溯，只能全量轮换。

**检查方法**：`./scripts/compliance/check-hardcoded-secrets.sh --strict` 0 命中；`git log -p | grep -i "secret\s*="` 抽查。

#### 3.7.2 注入与 XSS

**规则说明**：SQL 全参数化；`ORDER BY` 字段白名单；前端禁止 `v-html` 渲染用户内容；服务端发起请求前校验域名白名单。

**✅ 正确示例**

```java
private static final Set<String> SORTABLE = Set.of("period_no", "created_at", "net_total");
if (!SORTABLE.contains(sortField)) {
    throw new ApiException("FL100400", "不支持的排序字段");
}
```

**❌ 错误反例**

```java
String sql = "select id from pay_payroll_batch order by " + request.getSort();
```

```vue
<div v-html="comment.content"></div>
```

**错因**：排序字段同样可注入（`order by (select ... )`）；`v-html` 会把用户输入当 HTML 执行，形成存储型 XSS。

**检查方法**：SonarQube `java:S2077`（SQL 注入）与 `javascript:S6299`；`grep -rn "v-html" frontend | wc -l` 期望 0 或已 DOMPurify 处理。

#### 3.7.3 越权防护

**规则说明**：按 ID 查询必须带租户条件；写接口必须有 `@RequirePermission`；数据范围必须由服务端计算。

**✅ 正确示例**

```java
@GetMapping("/{id}")
@RequirePermission({"pay:payslip:read"})
public ApiResponse<Payslip> detail(@PathVariable String id) {
    return ApiResponse.ok(payslipService.detail(id, TenantContext.requireTenantId()));
}
```

**❌ 错误反例**

```java
@GetMapping("/{id}")
public ApiResponse<Payslip> detail(@PathVariable String id) {
    return ApiResponse.ok(repository.findById(id));
}
```

**错因**：猜 ID 即可查看他人工资条（水平越权）；无权限注解导致任何登录用户可调用（垂直越权）。

**检查方法**：越权用例必须存在并全绿；`grep -rn "@GetMapping" -A3 backend | grep -c "@RequirePermission"` 与查询接口数量比对。

#### 3.7.4 文件上传下载

**规则说明**：类型白名单 + 文件头校验；单文件 ≤ 20MB；私有桶 + 服务端加密；下载只发 5 分钟预签名 URL；落盘用 UUID，原名只存库。

**✅ 正确示例**

```java
String objectKey = tenantId + "/" + YearMonth.now() + "/" + UUID.randomUUID() + ".xlsx";
```

**❌ 错误反例**

```java
File target = new File(uploadDir, file.getOriginalFilename());   // 路径穿越
```

**错因**：`../../etc/passwd` 这类文件名可写出到任意目录，直接获得服务器控制权。

**检查方法**：上传用例包含 `../`、`.jsp`、超大文件三种攻击样本；`grep -rn "getOriginalFilename" backend` 检查是否仅用于记录。

#### 3.7.5 口令与会话

**规则说明**：BCrypt（cost ≥ 10）或 SM3 加盐；口令 ≥ 10 位且 3 类字符；连续 5 次失败锁 15 分钟；令牌 30 分钟；改密/停用/角色变更后旧令牌立即失效。

**✅ 正确示例**

```java
String hash = passwordEncoder.encode(rawPassword);      // BCrypt cost 12
```

**❌ 错误反例**

```java
String hash = DigestUtils.md5Hex(rawPassword);
```

**错因**：MD5 无盐且可彩虹表反查，等于明文存储。

**检查方法**：`grep -rn "md5\|sha1" backend | grep -vi test` 期望 0；登录失败 5 次后第 6 次返回 `FL100429`。

#### 3.7.6 日志脱敏

**规则说明**：手机号、身份证、银行卡、邮箱、令牌在日志与导出中必须脱敏；请求体默认不记录。

**✅ 正确示例**

```java
log.info("短信发送成功 mobile={}", mask(mobile));   // 138****8000
```

**❌ 错误反例**

```java
log.info("请求体: {}", objectMapper.writeValueAsString(request));
```

**错因**：请求体含身份证、银行卡时直接落日志，属个人信息违规，且日志平台多人可见。

**检查方法**：`logging/mask/mask-rules.yaml` 统一规则；抽样 100 条日志做正则扫描，敏感字段 0 命中。

---

#### 3.7.7 多环境配置与密钥的差异条款（并入 Java 手册第 9 章）

> 3.7.1~3.7.6 已覆盖密钥注入、注入与 XSS、越权、上传下载、口令会话、日志脱敏；本节只保留 Java 手册第 9 章中**尚未覆盖**的条款。

**环境代号口径**：1.13 的 `dev`、`test`、`staging`、`prod` 是**部署环境**，固定四个；`local` 只是个人机器上的本地代号，配置文件名为 `application-local.yml`，不进入 `config/env/`，因此不构成第五套部署环境。

| 规则 | 固定要求 |
| --- | --- |
| 配置文件命名 | `application-{env}.yml`、`bootstrap-{env}.yml`，`env` 只取 `local`、`dev`、`test`、`staging`、`prod` 五个值 |
| 入仓范围 | 只允许提交 `local`、`dev` 的非敏感模板；`test`、`staging`、`prod` 的连接信息放配置中心或环境变量 |
| 激活方式 | 必须显式声明 `spring.profiles.active`，禁止依赖默认值推断环境 |
| 启动日志 | 启动时必须打印当前激活环境（不含敏感信息），便于排查「配错环境」 |
| 配置优先级 | 从高到低固定为：启动参数 → 环境变量 → 配置中心 → 本地配置文件，禁止在代码里写第二套覆盖逻辑 |
| 配置缺省 | 业务配置必须有默认值与注释；密钥类配置缺失必须**启动即失败**，不允许带默认值启动 |

**禁止硬编码清单（代码、测试、脚本、注释中出现均违规）**

| # | 内容 | 检查手段 |
| --- | --- | --- |
| 1 | 数据库地址、账号、口令 | `check-hardcoded-secrets.sh` |
| 2 | Redis、MQ、对象存储地址与凭证 | 同上 |
| 3 | 第三方 AppKey、AppSecret、签名密钥、证书私钥 | 同上 + gitleaks |
| 4 | 短信、邮件、支付的密钥与商户号 | 同上 |
| 5 | 各环境域名、IP、端口 | `grep -rnE "([0-9]{1,3}\.){3}[0-9]{1,3}" backend` |
| 6 | 租户 ID、客户名称等与客户绑定的常量 | 评审 |
| 7 | 内部后台地址、白名单 IP | 评审 |

**生产环境禁用项（默认关闭，开启需变更单）**

1. Swagger / OpenAPI 在线文档端点。
2. 全量 SQL 打印（`show-sql`、`p6spy`、MyBatis `StdOutImpl`）。
3. Feign / Dubbo 调试日志、`logging.level.root=DEBUG`。
4. Actuator 全端点暴露（只允许 `health`、`prometheus`）。

**密钥差异条款**

1. 代码里只允许出现占位符引用，如 `${FL_DB_PASSWORD}`、`${sms.access-key}`。
2. 密钥禁止出现在日志、异常堆栈、接口返回值、前端页面、监控埋点中。
3. 密钥轮换不得要求重新发版，轮换必须留痕（变更单号 + 时间 + 操作人）。
4. 密钥一旦进入 Git 历史，必须立即吊销并重签，禁止只删文件继续使用。

**✅ 正确示例**

```yaml
spring:
  profiles:
    active: ${FL_PROFILE}
  datasource:
    url: ${FL_DB_URL}
    username: ${FL_DB_USERNAME}
    password: ${FL_DB_PASSWORD}
```

**❌ 错误反例**

```yaml
spring:
  datasource:
    url: jdbc:mysql://10.20.30.40:3306/fenglin_prod
    username: root
    password: FenglinProd#2026
```

**错因**：环境地址与口令入仓后，任何有仓库读权限的人都能直连生产库；换环境必须改代码并重新发版；密钥一旦泄漏只能全量轮换，且无法判断是否已被使用。

**检查方法**

```bash
./scripts/compliance/check-hardcoded-secrets.sh --strict    # 期望 0 命中
git log -p --all | grep -inE "(password|secret|accesskey)\s*[:=]\s*\"[^\"]{4,}\"" | head   # 期望无输出
grep -rn "spring.profiles.active" config/spring/ | wc -l    # 期望每个环境配置各 1 处
```


### 3.8 多租户数据隔离规范

#### 3.8.1 三种隔离方案与选型

**规则说明**：按客户要求选择库级、表级（Schema 级）、行级三种隔离，同一租户只能选一种，且代码写法统一。

| 方案 | 物理形态 | 隔离强度 | 适用客户 | 成本 |
| --- | --- | --- | --- | --- |
| 库级（L2） | 每租户独立数据库实例 | 最强，物理隔离 | 金融、医疗、涉密、超大租户 | 最高 |
| 表级（L1） | 共享实例、独立 Schema `t_{租户短码}` | 较强，可独立备份 | 中大型、数据敏感 | 中 |
| 行级（L0） | 共享库共享表 + `tenant_id` + RLS | 逻辑隔离，应用 + 数据库双保险 | 绝大多数客户（默认） | 最低 |

**✅ 正确示例（行级，默认方案）**

```sql
ALTER TABLE pay_payroll_batch ENABLE ROW LEVEL SECURITY;
ALTER TABLE pay_payroll_batch FORCE ROW LEVEL SECURITY;
CREATE POLICY p_batch_tenant ON pay_payroll_batch
    USING (tenant_id = current_setting('app.tenant_id', true)
           OR current_setting('app.platform_admin', true) = 'on')
    WITH CHECK (tenant_id = current_setting('app.tenant_id', true));
```

**❌ 错误反例**

```sql
-- 只靠应用层 where，数据库不做任何限制
select id from pay_payroll_batch where created_at > now() - interval '1 day';
```

**错因**：任何一处漏写 `tenant_id` 就是全租户数据泄漏；没有 RLS 兜底，代码评审无法覆盖全部 SQL。

**检查方法**：`postgres` profile 下用 A 租户会话查询 B 租户数据，期望 0 行；`app.tenant_id` 未设置时期望报错（fail-closed）。

#### 3.8.2 租户识别方式

**规则说明**：租户 ID 只从令牌解析，经网关注入受信头 `X-FL-Tenant`，服务侧写入线程上下文；禁止从请求参数、请求体、Header 自定义值获取。

**✅ 正确示例**

```java
String tenantId = TenantContext.requireTenantId();   // 由过滤器从受信头写入
```

**❌ 错误反例**

```java
@GetMapping("/payslips")
public ApiResponse<List<Payslip>> list(@RequestParam String tenantId) { ... }
```

**错因**：前端可随意传任意租户 ID，一行代码即可越权拉取全部租户数据。

**检查方法**：`grep -rn "@RequestParam.*tenantId\|@PathVariable.*tenantId" backend | wc -l` 期望 0；网关必须覆盖客户端伪造的 `X-FL-*` 头。

#### 3.8.3 异步与缓存透传

**规则说明**：线程池、`@Async`、MQ 消费、定时任务必须显式透传租户上下文；缓存 Key 必须含 `tenantId`；对象存储路径必须含租户前缀。

**✅ 正确示例**

```java
CacheKey key = CacheKey.of("tenant:" + tenantId + ":pay:batch:" + batchId);
executor.execute(() -> {
    try (TenantContext.Scope ignored = TenantContext.restore(holder)) {
        service.recalculate(batchId);
    }
});
```

**❌ 错误反例**

```java
@Async
public void recalculate(String batchId) { repository.updateAll(batchId); }
redis.opsForValue().set("pay:batch:" + batchId, data);
```

**错因**：新线程 ThreadLocal 为空，要么抛异常要么查到全表；缓存 Key 不含租户会导致 A 租户看到 B 租户的工资数据。

**检查方法**：`grep -rn "@Async" backend | wc -l` 逐个核对是否透传；`grep -rn "redis.*set(\"" backend` 检查 Key 是否含 `tenantId`。

#### 3.8.4 越权防护与跨租户白名单

**规则说明**：跨租户访问只允许平台运维角色，必须走审批 + 双人复核 + 全量审计；业务代码不得出现"跳过租户"的分支。

**✅ 正确示例**

```java
if (!TenantContext.isPlatformOperator()) {
    throw new ApiException("FL100403", "无跨租户权限");
}
auditClient.write(AuditEvent.crossTenant(TenantContext.userId(), targetTenantId, reason));
```

**❌ 错误反例**

```java
if ("admin".equals(user.getRole())) { /* 直接查全表，无审计 */ }
```

**错因**：无审计的跨租户操作在等保测评中视为"访问控制失效"，且一旦被滥用无法追溯。

**检查方法**：审计表可按 `action=CROSS_TENANT` 查询到每次跨租户访问；`security/` 中有白名单角色清单。

#### 3.8.5 隔离测试验证

**规则说明**：每个对外查询接口必须有跨租户用例；每次发版在预发布环境执行一次全量隔离回归。

**✅ 正确示例**

```java
@Test
void 查询工资条_其他租户ID_返回404() {
    String other = fixtures.createPayslip("TENANT_B");
    ApiException ex = assertThrows(ApiException.class, () -> service.detail(other, "TENANT_A"));
    assertEquals("FL100404", ex.getCode());
}
```

**❌ 错误反例**

```java
@Test
void 查询工资条_正常() { assertNotNull(service.detail(id, "TENANT_A")); }
```

**错因**：只测同租户正常路径，隔离缺陷永远发现不了。

**检查方法**：`tests/security/` 下越权用例数量 ≥ 对外查询接口数量；CI 中该目录用例失败即阻断发布。

---

#### 3.8.6 多租户隔离的差异条款（并入 Java 手册第 8 章）

> 3.8.1~3.8.5 已覆盖隔离方案选型、租户识别、异步与缓存透传、越权白名单、隔离测试；本节只保留**尚未覆盖**的强制条款。

**表设计补充（3.8 未写明的部分）**

1. 联合索引必须把 `tenant_id` 放最左列，例如 `idx_pay_slip_tenant_user (tenant_id, user_id)`。
2. 公共基础数据（字典、枚举、系统参数）可不带 `tenant_id`，但表注释必须写「全局数据」，且不得写入任何租户私有内容。
3. 新增表必须在建表脚本与 `entity` 类中同时体现 `tenant_id`，缺一即不合规。
4. 禁止出现「全局唯一但跨租户共享」的业务主键；唯一约束必须带 `tenant_id`（与 3.6.2 一致）。

**租户上下文补充**

1. 写入点唯一：只允许 `TenantContextFilter` 写入上下文，业务代码禁止调用 `TenantContext.set()`。
2. 清理必须写在 `finally`：漏掉清理会把 A 租户上下文带给复用线程上的 B 请求，属最高级别事故。
3. 定时任务、MQ 消费者、异步线程没有 HTTP 请求，必须在入口显式设置上下文、结束清理。
4. 业务代码只允许 `TenantContext.requireTenantId()` 读取，禁止把 `tenantId` 作为接口入参暴露（与 3.8.2 一致）。

**数据访问强制条款**

1. 所有 `SELECT`、`UPDATE`、`DELETE` 的 `WHERE` 必须包含 `tenant_id = ?`，参数取自上下文。
2. MyBatis 拦截器只做「统一追加租户条件」，不得替代代码里的资源归属校验。
3. 禁止用 `@Select` 注解拼接租户条件，禁止 `last("limit 1")` 之类动态拼接绕过检查。
4. 跨租户统计与运营后台查询必须走独立数据源与独立权限体系，禁止在业务接口里传参切换租户。

**缓存、消息、任务、导出的补充要求**

| 场景 | 强制要求 | 违规后果 |
| --- | --- | --- |
| Redis | Key 固定 `tenant:{tenantId}:{业务}:{业务键}` | 不同租户互相命中缓存，工资数据串号 |
| 本地缓存 | Key 必须含租户 ID，或整体按租户分区 | 串号且更难排查 |
| 线程池 / `@Async` | 必须配置 `TaskDecorator` 透传上下文 | 异步任务查不到数据或写错租户 |
| MQ | 消息体必须携带 `tenantId`，消费端先设上下文再处理 | 消息串租户、对账错误 |
| 定时任务 | 按租户遍历，每租户独立事务 | 单租户失败拖垮全部租户 |
| 导出 / 报表 | 任务必须绑定租户与操作人，文件路径含租户前缀 | 导出文件越权可见 |

**❌ 错误反例**

```java
@Async
public void syncPayslip(Long payslipId) {
    PayslipEntity entity = payslipDao.selectById(payslipId, TenantContext.requireTenantId());  // 异步线程无上下文
}
```

**错因**：`@Async` 线程的 ThreadLocal 为空，必然抛 `TENANT_MISSING`；若容器复用了上一个请求的线程，会读到或写进别的租户，线上表现为「偶发数据错乱」，排查成本极高。

**禁止行为清单与后果**

| # | 禁止行为 | 后果 |
| --- | --- | --- |
| 1 | 业务表不带 `tenant_id` 或缺相关索引 | 隔离失效，等保不符合 |
| 2 | 从入参、自定义请求头取 `tenantId` 作查询条件 | 改一个参数即可读别家数据 |
| 3 | 在过滤器之外调用 `TenantContext.set()` | 上下文被业务代码覆盖，越权不可控 |
| 4 | 忘记在 `finally` 调 `clear()` | 线程复用导致随机串租户 |
| 5 | 缓存 Key 不带租户前缀 | 错误数据扩散到多个租户 |
| 6 | 异步、MQ、定时任务未设置上下文 | 任务失败或写错租户 |
| 7 | 为「方便排查」留绕过租户过滤的开关 | 调试开关变成后门 |

串租户读取属数据泄露事故：按等保三级要求须在 **2 小时内**上报并留痕，责任人承担相应管理责任。

**检查方法**

```bash
grep -rn "TenantContext.set(" backend --include=*.java | grep -v "TenantContextFilter" | wc -l   # 期望 0
grep -rn "tenant_id" backend/domains/*/src/main/resources/db/migration/*.sql | wc -l            # 与新增业务表数量对齐
grep -rn "redis.*set(\"" backend --include=*.java | grep -v "tenant:" | wc -l                    # 期望 0
```


### 3.9 权限控制规范（RBAC）

#### 3.9.1 角色模型

**规则说明**：用户—角色—权限点多对多；权限点格式 `{域}:{资源}:{动作}`；平台侧三员分离（系统管理员/安全管理员/安全审计员）不得由同一人担任。

**✅ 正确示例**

```text
用户 zhangsan → 角色 PAY_ADMIN → 权限点 [pay:payroll:run, pay:payslip:read, pay:salary-item:update]
```

**❌ 错误反例**

```text
用户 zhangsan → 角色 ADMIN → 权限 ["all"]
```

**错因**：超级角色使最小权限原则失效，任何账号泄漏都等于全系统失守；无法做职责分离，等保"访问控制"不通过。

**检查方法**：权限矩阵表（`docs/delivery/{域}/02-功能与工作流设计.md`）逐项核对；`grep -rn "hasRole(\"ADMIN\")" backend` 期望 0。

#### 3.9.2 接口鉴权（两层）

**规则说明**：网关做粗粒度（令牌有效性、租户状态、客户端标识、限流）；业务域做细粒度（`@RequirePermission` + 数据范围）。

**✅ 正确示例**

```java
@PostMapping("/{id}/approve")
@RequirePermission({"pay:payroll:approve"})
public ApiResponse<PayrollBatch> approve(@PathVariable String id) { ... }
```

**❌ 错误反例**

```java
@PostMapping("/{id}/approve")
public ApiResponse<PayrollBatch> approve(@PathVariable String id) { ... }   // 无注解
```

**错因**：任何登录用户都能审批工资，属垂直越权；网关只校验"是否登录"，管不了"能不能做"。

**检查方法**：`grep -c "@PostMapping\|@PutMapping\|@DeleteMapping" ` 与 `grep -c "@RequirePermission"` 比对，写接口必须 100% 覆盖。

#### 3.9.3 前端按钮级权限

**规则说明**：前端按权限点控制按钮显示/禁用，但只做体验，不做安全边界；后端必须再校验一次。

**✅ 正确示例**

```vue
<button v-if="perms.includes('pay:payroll:approve')" @click="approve">审批</button>
```

**❌ 错误反例**

```javascript
if (user.role === 'ADMIN') { await api.approve(id) }   // 只在前端判断
```

**错因**：前端判断可被绕过（改请求、直接调接口），安全边界必须在服务端。

**检查方法**：用无权限账号直接调接口，期望 403；前端 E2E 用例覆盖"按钮不显示"与"接口被拒"两条。

#### 3.9.4 数据权限

**规则说明**：列表查询必须按数据范围过滤，范围四选一：本人 `SELF`、本部门 `DEPT`、本部门及下级 `DEPT_AND_CHILD`、全租户 `TENANT`；范围由服务端根据角色计算。

**✅ 正确示例**

```java
String scopeSql = switch (scope) {
    case SELF -> " and created_by = :userId ";
    case DEPT -> " and department_id = :deptId ";
    case DEPT_AND_CHILD -> " and department_id in (:deptIds) ";
    case TENANT -> "";
};
```

**❌ 错误反例**

```javascript
// 前端传 scope 给后端
await api.list({ scope: 'TENANT' })
```

**错因**：数据范围由前端决定等于没有数据权限。

**检查方法**：用普通员工账号调用列表接口，期望只返回本人/本部门数据；越权用例覆盖四种范围。

#### 3.9.5 审计日志

**规则说明**：所有写操作、登录、权限变更、跨租户访问、导出必须写审计；审计内容含操作人、租户、IP、requestId、对象、结果；审计只追加不可改。

**✅ 正确示例**

```java
auditClient.write(AuditEvent.builder()
        .action("PAYROLL_APPROVE").targetId(batchId).result("SUCCESS")
        .requestId(TenantContext.requestId()).build());
```

**❌ 错误反例**

```java
// 只写业务日志，不写审计
log.info("审批完成 {}", batchId);
```

**错因**：业务日志可被清理、可被普通运维查看，不具备证据效力；等保要求审计独立、不可篡改、保留 ≥ 180 天。

**检查方法**：随机抽取 10 个写接口，逐个在 `audit_event` 表确认有记录；`scripts/compliance/audit-verify.sh` 校验哈希链连续。

---

#### 3.9.6 权限与审计的差异条款（并入 Java 手册第 10 章）

> 3.9.1~3.9.5 已覆盖角色模型、两层鉴权、按钮级权限、数据权限、审计日志；本节只保留**尚未覆盖**的强制条款。

**认证补充**

1. 登录、校验、刷新令牌统一由认证中心负责，业务服务不自行实现登录逻辑。
2. 令牌必须设置有效期与刷新机制，禁止永久令牌。
3. 登录失败必须限制重试次数（同一账号 5 次失败锁定 10 分钟）。
4. 密码错误提示不得区分「账号不存在」与「密码错误」，统一返回 `FL100401`。

**权限点口径统一**

Java 手册 10.2 要求「资源 + 动作」的权限点；本手册的资源标识按「域:资源」两段登记，因此权限点固定为 `{域}:{资源}:{动作}`（如 `pay:payroll:approve`），比两段写法更细，语义完全覆盖「资源 + 动作」的要求，不另设第二套格式。

1. 动作取值固定：`read`（查看）、`create`（新增）、`update`（修改）、`delete`（删除）、`approve`（审批）、`export`（导出）、`import`（导入）、`run`（执行）。
2. 权限点必须先在权限清单（`docs/delivery/{域}/02-功能与工作流设计.md`）登记，代码中禁止使用未登记权限点。
3. 超级管理员必须显式声明权限点集合，禁止用「角色名为空即放行」「没有权限点就放行」的隐式逻辑。

**数据权限补充**

1. 先租户过滤，再数据范围过滤，两层必须同时生效。
2. 列表、详情、导出、统计必须使用同一套数据权限逻辑，禁止只给列表加权限而详情接口不做校验。
3. 数据权限变更必须即时生效，禁止依赖客户端缓存。

**越权防护补充**

1. 所有按主键操作的接口（详情、修改、删除、审批、下载）必须先校验「租户一致 + 数据范围允许」，再返回数据。
2. 批量操作必须逐条校验归属，禁止只校验第一条或抽查。
3. 文件下载与附件预览必须校验文件归属，禁止暴露可猜测的存储地址。

**审计日志补充**

| 项 | 固定要求 |
| --- | --- |
| 必记行为 | 登录/登出、授权与角色变更、数据导出、批量删除、关键配置变更、密钥操作、敏感数据查看 |
| 必含字段 | 操作人、租户、操作时间、操作类型、目标对象、来源 IP、结果、失败原因 |
| 存储 | 独立存储、只增不改、保留 ≥ 180 天，禁止与业务日志混存 |
| 失败处理 | 审计写入失败不得中断主流程，但必须在 1 分钟内告警 |
| 内容限制 | 审计本身禁止记录密码、密钥、完整身份证号 |

**敏感数据保护（存储 / 展示 / 日志三档）**

| 数据类型 | 存储 | 展示 | 日志 |
| --- | --- | --- | --- |
| 登录密码 | 加盐哈希（BCrypt / Argon2），禁止可逆加密 | 永不展示 | 永不打印 |
| 手机号 | 加密存储或字段级加密 | 中间四位掩码 `138****5678` | 掩码或哈希 |
| 身份证号 | 加密存储 | 只显示前 6 后 4 | 掩码 |
| 银行卡号 | 加密存储 | 只显示后 4 位 | 掩码 |
| 密钥与令牌 | 密钥管理系统托管 | 永不展示 | 永不打印 |

**禁止行为清单与后果**

| # | 禁止行为 | 后果 |
| --- | --- | --- |
| 1 | 只在前端隐藏按钮，后端不校验 | 直接调接口即可越权 |
| 2 | 用角色名判断代替权限点 | 角色一变全线破防，无法做职责分离 |
| 3 | 数据范围由前端传参 | 等同没有数据权限 |
| 4 | 按主键操作不校验归属 | 横向越权，改 ID 即可操作他人数据 |
| 5 | 导出、下载不做权限与归属校验 | 批量数据泄露 |
| 6 | 密码明文或可逆加密存储 | 拖库即全量账号泄露 |
| 7 | 审计日志可被业务代码修改或删除 | 等保三级硬性不符合 |
| 8 | 超管写成「没有权限点就放行」 | 任意新接口默认对超管开放 |

横向越权与纵向越权是 SaaS 产品最常见的安全投诉来源，直接触发客户流失与合规审计问题；缺少审计日志在等保三级测评中属硬性不符合项。

**检查方法**

```bash
grep -rn "@PostMapping\|@PutMapping\|@DeleteMapping" backend/domains | wc -l   # 写接口数量
grep -rn "@RequirePermission" backend/domains | wc -l                          # 权限点数量，必须 ≥ 写接口数量
grep -rn "hasRole(\"ADMIN\")" backend | wc -l                                   # 期望 0
grep -rn "getTenantId()\|dataScope" backend --include=*.java | grep -i request | wc -l   # 期望 0
```

### 3.10 前端规范（三端通用）

#### 3.10.1 请求必须统一封装

**规则说明**：所有请求走 `frontend/shared/request`；自动带令牌、租户头、requestId；统一错误码文案；禁止组件内直接 `fetch`/`axios`。

**✅ 正确示例**

```javascript
// frontend/shared/request/index.js
export async function request(path, { method = 'GET', body, headers = {} } = {}) {
  const res = await fetch(`${import.meta.env.VITE_API_BASE}${path}`, {
    method,
    headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${getToken()}`,
               'X-FL-Tenant': getTenantId(), ...headers },
    body: body ? JSON.stringify(body) : undefined,
  })
  const json = await res.json().catch(() => null)
  if (!res.ok || json?.code !== 'OK') {
    throw new ApiError(json?.code || 'FL100500', ERROR_TEXT[json?.code] || '网络异常，请稍后重试', json?.requestId)
  }
  return json.data
}
```

**❌ 错误反例**

```javascript
const res = await fetch('http://localhost:8080/api/pay/payslips')
this.list = await res.json()
```

**错因**：硬编码地址导致换环境必挂；不判 `code` 会把错误当数据渲染；缺租户头导致 403 或串租户。

**检查方法**：`grep -rn "fetch(\|axios\." frontend/*/src --include=*.vue | grep -v "shared/request"` 期望 0。

#### 3.10.2 样式必须用设计令牌

**规则说明**：颜色、字号、间距、圆角、阴影、动效只能引用设计令牌变量（源码 `frontend/shared/design/tokens/tokens.json`，产物 `packages/design-tokens/build/{css,js,wxss}`）；禁止写死色值与像素值。三端具体档位见 4.25.1。

**✅ 正确示例**

```css
.pay-batch-title { font-size: var(--fl-font-title); color: var(--fl-color-text-primary); padding: var(--fl-space-3); }
```

**❌ 错误反例**

```css
.pay-batch-title { font-size: 17px; color: #1677ff; padding: 12px; }
```

**错因**：主题切换、三端适配、暗色模式全部失效；改一次品牌色要全仓库搜索替换。

**检查方法**：`grep -rnE "#[0-9a-fA-F]{6}|[0-9]+px" frontend/*/src --include=*.vue | grep -v tokens` 抽查为 0。

#### 3.10.3 四态齐备

**规则说明**：每个列表页必须有空、加载中、加载失败、无权限四态；每个表单页必须有校验失败、提交中、提交成功/失败三态。

**✅ 正确示例**

```vue
<StateBlock v-if="loading" type="loading" />
<StateBlock v-else-if="error" type="error" :message="error" @retry="load" />
<StateBlock v-else-if="!items.length" type="empty" text="还没有数据，去新建" />
<StateBlock v-else-if="!canRead" type="forbidden" />
```

**❌ 错误反例**

```vue
<div v-for="item in items">{{ item.name }}</div>   <!-- 无空态、无失败提示 -->
```

**错因**：接口失败时页面空白，用户以为系统坏了；空列表没有引导，用户不知道下一步。

**检查方法**：设计走查逐页勾选四态；E2E 用例模拟接口 500 与空数组。

#### 3.10.4 性能预算

**规则说明**：单应用首屏 JS（gzip）≤ 200KB；LCP ≤ 2.5s（4G 模拟）；列表首屏渲染 ≤ 500ms；图片必须压缩并懒加载。

**✅ 正确示例**：路由懒加载 `() => import('./views/PayrollBatchView.vue')`，图片 `loading="lazy"`。

**❌ 错误反例**：在 `main.js` 里一次性 `import` 全部 40 个页面与全部组件库。

**错因**：首屏加载全部代码，弱网下白屏 5 秒以上，直接影响业务使用。

**检查方法**：`npm run build` 输出的 chunk 体积；Lighthouse 跑首屏；超过预算即阻断合并。

#### 3.10.5 三端差异必须分别实现

**规则说明**：同一功能在三端的页面布局、导航、交互、单位各自按平台规范实现，禁止"一套页面三处套壳"。

**✅ 正确示例**：小程序用 `rpx` + `tabBar`；App 用 `pt/dp` + 系统导航 + 安全区；H5 用 `rem/vw` + 自绘顶栏。

**❌ 错误反例**：把 H5 页面用 `web-view` 直接塞进小程序，或用 WebView 套壳冒充原生 App。

**错因**：小程序审核会拒绝纯 WebView 套壳；App 用 WebView 会丢失手势、推送、离线能力，且体验明显劣于原生。

**检查方法**：设计走查按 4.16~4.18 清单逐项核对；小程序提审前用真机验证胶囊避让与安全区。

---
## 第 4 章 落地指引（按模块）

> 本章对第 1 章的每个模块给出"第一次做的人也能照做"的步骤。每个模块固定五段：**新手分步操作 → 工具安装配置 → 完成后检查与合格标准 → 常见问题排查 → 官方参考链接**。
> 命令中的 `{}` 为占位符，替换成真实值后再执行。

### 4.0 本章使用方法

1. 先确认第 1 章对应目录已存在，缺目录先按 1.24 建骨架。
2. 按编号执行，不跳步；每步执行完对照"期望输出"。
3. 出问题先查本模块排查表，再查 `TROUBLESHOOTING.md`，仍未解决找模块 owner。

---

### 4.1 后端模块落地（`backend/`）

**新手分步操作**

1. 确认父工程已登记模块：打开根 `pom.xml`，`<modules>` 里必须有 `backend/domains/{域}`。
2. 新建域骨架：按 1.24 的 11 步执行（复制 `backend/domains/pay` 为模板）。
3. 写第一个接口的四层代码，顺序固定：

   ```text
   entity/PayrollBatch.java      →   与表字段一一对应
   dto/PayrollBatchRequest.java  →   record + 校验注解
   dao/PayrollBatchDao.java      →   SQL + NamedParameterJdbcTemplate
   service/PayrollService.java   →   业务与事务
   controller/PayrollBatchController.java → 路由 + 权限注解 + 返回 ApiResponse
   ```

4. 写迁移脚本 `V{n}__init_batch.sql`（n = 当前最大 + 1），起服务验证建表：

   ```bash
   mvn -B -pl backend/domains/{域} spring-boot:run
   # 期望日志：Successfully applied 1 migration
   ```

5. 写 RLS 脚本 `db/postgresql/V1xx__{域}_rls.sql`，用 `postgres` profile 验证越权返回 0 行。
6. 补单测：正常、边界、异常、跨租户四类。
7. 跑门禁三连：

   ```bash
   mvn -B -pl backend/domains/{域} -am verify
   ./scripts/compliance/check-hardcoded-secrets.sh --strict
   ./scripts/check-structure.sh
   ```

**工具安装配置**

| 工具 | 安装 | 验证 |
| --- | --- | --- |
| JDK 21 | `brew install --cask temurin@21` / `apt install temurin-21-jdk` | `java -version` 输出 21.x |
| Maven 3.9+ | `brew install maven` / `apt install maven` | `mvn -v` 输出 3.9.x |
| IDE | IntelliJ IDEA 2024.2+，装 Checkstyle-IDEA | 导入根 `checkstyle.xml` 后能标红 |
| PostgreSQL 客户端 | `apt install postgresql-client-16` | `psql --version` 输出 16.x |

**完成后检查与合格标准**

- [ ] `mvn -B -pl backend/domains/{域} -am verify` 为 `BUILD SUCCESS`
- [ ] `/actuator/health` 返回 `UP`
- [ ] 空库启动自动建表，`flyway_schema_history` 有记录
- [ ] `postgres` profile 下跨租户查询返回 0 行
- [ ] Checkstyle 0 违规，无 `SELECT *`，无 `System.out`
- [ ] 新增行覆盖率 ≥ 80%

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 启动报 `Detected resolved migration not applied` | 新脚本版本号低于库中最大版本 | 查 `flyway_schema_history` 最大版本 | 重编号为 max+1 |
| 启动报 `tenant context missing` | 走了开放路径但业务需租户 | 看请求路径是否在 `OPEN_PREFIXES` | 开放接口不调租户逻辑 |
| 接口 403 但权限点正确 | 令牌未重新签发 | 解 JWT 看是否含新权限点 | 重新登录或切换租户刷新令牌 |
| 查询返回全表 | 漏 `tenant_id` 且未开 RLS | 看 SQL 与 profile | 补条件；`postgres` profile 开 RLS |

**官方参考链接**：Spring Boot 3.3 参考文档 `https://docs.spring.io/spring-boot/docs/3.3.x/reference/html/`；Flyway `https://documentation.red-gate.com/flyway`；PostgreSQL 16 `https://www.postgresql.org/docs/16/`。

---

### 4.2 前端工程落地（`frontend/` 工作台与微应用）

**新手分步操作**

1. 安装依赖（用 `npm ci`，不要用 `npm install`）：

   ```bash
   npm ci
   ```

2. 起工作台与目标微应用：

   ```bash
   npm run dev:workbench      # 期望 http://localhost:5173
   npm run dev:pay            # 期望 http://localhost:5180
   ```

3. 新建页面：在 `frontend/apps/{应用}/src/views/` 建 `XxxView.vue`，在 `router.js` 注册路由（路径 kebab-case）。
4. 接口调用只写在 `src/api.js`：

   ```javascript
   import { request } from '@fl/shared/request'
   export const listBatches = (params) => request(`/api/pay/payroll-batches?${new URLSearchParams(params)}`)
   ```

5. 列表页补齐四态（空/加载/失败/无权限），表单页补齐三态（校验失败/提交中/成功失败）。
6. 埋点：页面曝光与关键点击调用 `track('{端}_{模块}_{动作}', { ... })`。
7. 跑构建与测试：

   ```bash
   npm run build -w @fl/{应用}
   npm run test -w @fl/{应用}
   ```

**工具安装配置**

| 工具 | 安装 | 配置 |
| --- | --- | --- |
| Node 22 | `nvm install 22` | `npm config set registry https://registry.npmmirror.com` |
| VS Code | 官网下载 | 装 Vue - Official、ESLint、EditorConfig；保存自动格式化 |
| Chrome DevTools | 浏览器自带 | Network 面板勾选 "Disable cache" 调试；Lighthouse 跑性能 |

**完成后检查与合格标准**

- [ ] `npm run build -w @fl/{应用}` 无 error 无 warning（warning 视为待修）
- [ ] 首屏 JS（gzip）≤ 200KB，LCP ≤ 2.5s
- [ ] 四态齐备，接口 500 时页面有重试入口
- [ ] 无 `fetch`/`axios` 裸调（全部走 `shared/request`）
- [ ] 无硬编码色值与地址
- [ ] 组件单测通过

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 页面 404 但接口正常 | 路由未注册或路径大小写不符 | 看 `router.js` 与请求地址 | 统一 kebab-case |
| 接口 403 | 缺 `X-FL-Tenant` 头 | Network 看请求头 | 用 `shared/request` 统一注入 |
| 白屏且控制台报 `Failed to resolve component` | 组件未注册或路径错 | 看报错组件名 | 补 import 或改路径 |
| 构建内存溢出 | Node 堆不足 | 看报错 `JavaScript heap out of memory` | `NODE_OPTIONS=--max-old-space-size=4096` |

**官方参考链接**：Vue 3 `https://cn.vuejs.org/guide/`；Vite `https://cn.vitejs.dev/guide/`；Vitest `https://cn.vitest.dev/`。

---

### 4.3 文档模块落地（`docs/`）

**新手分步操作**

1. 建目录骨架（10 个子目录，见 1.4）。
2. 每篇文档套用固定模板：背景 → 目标 → 方案 → 步骤 → 验证 → 风险。
3. 需求文档落 `docs/prd/PRD-{需求号}-{名}.md`；交付 12 件落 `docs/delivery/{域}/`。
4. 接口文档不手写，由契约生成：

   ```bash
   npx @redocly/cli build-docs docs/api/{域}.yaml -o docs/api/{域}-api.html
   ```

5. 每次改代码的 PR 必须同时改对应文档（同一 PR，不允许"下个迭代补"）。
6. 提交前跑命名与残留检查：

   ```bash
   find docs -name "*.md" | grep -E "(未命名|新建|草稿|副本)" | wc -l    # 期望 0
   ```

**工具安装配置**：VS Code 装 Markdown All in One（自动目录）、Markdown Preview Mermaid Support（预览流程图）、Code Spell Checker（拼写）。

**完成后检查与合格标准**

- [ ] `docs/README.md` 有全量索引，每篇一句话说明
- [ ] 每个域的 12 件交付物齐全
- [ ] 所有命令在文档中可直接执行（自己跑过一遍）
- [ ] 无"适当/尽量/合理/视情况"等模糊表述
- [ ] 图用 mermaid 或 png，均可 diff 或可追溯

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 文档链接 404 | 改了文件名未改引用 | 全仓库搜索旧文件名 | 统一改引用；PR 加链接检查 |
| 新人看不懂步骤 | 缺前置条件与期望输出 | 让没参与的人照做一次 | 补前置条件、命令、期望输出 |
| 文档与代码不一致 | 只改代码 | 对比接口路径与字段 | 同 PR 改文档 |

**官方参考链接**：CommonMark 规范 `https://spec.commonmark.org/`；Mermaid `https://mermaid.js.org/intro/`。

---

### 4.4 基础设施配置（`infra/`）

**新手分步操作**

1. 装工具并验证：

   ```bash
   kubectl version --client        # 期望 v1.29+
   helm version                    # 期望 v3.14+
   terraform -version              # 期望 v1.7+
   ```

2. 配置 kubeconfig 并切换上下文：

   ```bash
   kubectl config get-contexts
   kubectl config use-context {集群名}
   kubectl get nodes               # 期望全部 Ready
   ```

3. 创建命名空间与配额：

   ```bash
   kubectl apply -f infra/k8s/00-namespace.yaml
   kubectl -n fl-prod create quota fl-quota --hard=cpu=64,memory=128Gi,pods=200
   ```

4. 创建 Secret（不落盘到 Git）：

   ```bash
   kubectl -n fl-prod create secret generic fl-common-secret \
     --from-literal=FL_JWT_SECRET="$(openssl rand -hex 32)" \
     --from-literal=FL_DB_PASSWORD="$(openssl rand -base64 24)"
   ```

5. 应用网络策略与 Ingress：

   ```bash
   kubectl apply -f infra/k8s/02-networkpolicy.yaml -f infra/k8s/03-ingress-tls.yaml
   ```

6. 验证连通与 TLS：

   ```bash
   curl -sI https://{域名} | head -3      # 期望 HTTP/2 200
   curl -sI http://{域名}  | head -3      # 期望 301 → https
   ```

**工具安装配置**

```bash
# kubectl
curl -LO "https://dl.k8s.io/release/$(curl -Ls https://dl.k8s.io/release/stable.txt)/bin/linux/amd64/kubectl"
sudo install -m 0755 kubectl /usr/local/bin/kubectl
# helm
curl https://raw.githubusercontent.com/helm/helm/main/scripts/get-helm-3 | bash
# terraform
sudo apt install -y terraform
```

**完成后检查与合格标准**

- [ ] 资源清单可重复 apply（幂等），无报错
- [ ] Secret 不出现在 Git（`git log -p -- infra | grep -i password` 无输出）
- [ ] 网络策略默认拒绝，仅放行必要端口
- [ ] HTTP 强制跳转 HTTPS，HSTS 头存在
- [ ] `kubectl -n fl-prod get pods` 无 `Pending`/`CrashLoopBackOff`

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| Pod `Pending` | 资源/配额不足 | `kubectl describe pod` 看 Events | 扩节点或降 request |
| `ImagePullBackOff` | 镜像凭据缺失 | `kubectl describe pod` | 建 imagePullSecret 并引用 |
| Ingress 502 | Service 端口不匹配 | `kubectl get svc -o wide` | 修正 targetPort |
| 证书告警 | 自签证书 | `openssl s_client -connect` 看颁发者 | 换受信 CA |

**官方参考链接**：Kubernetes 中文文档 `https://kubernetes.io/zh-cn/docs/`；Helm `https://helm.sh/zh/docs/`；Terraform `https://developer.hashicorp.com/terraform/docs`。

---

### 4.5 自动化部署脚本（`deploy/`）

**新手分步操作**

1. 记住脚本五条硬规矩：`set -euo pipefail`、路径用 `$ROOT` 推导、统一 `log()`、危险操作要 `--yes`、支持 `--dry-run`。
2. 写一个标准脚本骨架（以备份为例）：

   ```bash
   #!/usr/bin/env bash
   set -euo pipefail
   ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/../.." && pwd)"
   log() { echo "[$(date '+%F %T')] $*"; }
   die() { echo "[ERROR] $*" >&2; exit 1; }
   [ -n "${FL_DB_URL:-}" ] || die "缺少 FL_DB_URL"
   FILE="${ROOT}/.run/backup/$(date +%Y%m%d%H%M%S).dump"
   mkdir -p "$(dirname "$FILE")"
   pg_dump --format=custom --no-owner --file="$FILE" "$FL_DB_URL" || die "pg_dump 失败"
   sha256sum "$FILE" > "${FILE}.sha256"
   log "备份完成 $FILE"
   ```

3. 写启停脚本：按依赖顺序启动，每个服务轮询健康检查：

   ```bash
   wait_health() {
     local name="$1" url="$2"
     for i in $(seq 1 60); do
       curl -fsS "$url" 2>/dev/null | grep -q '"status":"UP"' && { log "$name 就绪"; return 0; }
       sleep 1
     done
     die "$name 启动超时，见 .run/logs/$name.log"
   }
   ```

4. 写私有化六件套：`install.sh`、`upgrade.sh`、`rollback.sh`、`verify.sh`、`healthcheck.sh`、`license.sh`。
5. 语法与静态检查：

   ```bash
   for f in deploy/**/*.sh scripts/**/*.sh; do bash -n "$f" || echo "语法错误: $f"; done
   shellcheck deploy/private/*.sh
   ```

6. 演练：备份 → 删一个测试库 → 恢复 → 校验数据行数一致。

**工具安装配置**：`apt install shellcheck dos2unix`；`chmod +x` 每个脚本；Git 配 `core.autocrlf input` 避免 CRLF。

**完成后检查与合格标准**

- [ ] `bash -n` 全部通过，`shellcheck` 无 error
- [ ] `--dry-run` 不产生副作用
- [ ] 失败时退出码非 0 且有中文原因
- [ ] 危险操作必须带 `--yes`
- [ ] 备份恢复演练成功，行数一致

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| `$'\r': command not found` | CRLF 换行 | `file {脚本}` 看 CRLF | `dos2unix` 转换 |
| `Permission denied` | 无执行权限 | `ls -l` | `chmod +x` |
| 备份 0 字节 | 连接串错误 | 先 `psql "$FL_DB_URL" -c "select 1"` | 修正连接串 |
| 恢复后数据少 | 备份时未加 `--no-owner` 或权限不足 | 看 pg_dump 警告 | 用超级用户备份 |

**官方参考链接**：Bash 手册 `https://www.gnu.org/software/bash/manual/`；ShellCheck `https://www.shellcheck.net/`；pg_dump `https://www.postgresql.org/docs/16/app-pgdump.html`。

---

### 4.6 CI/CD 流水线（`.github/`、`.ci/`）

**新手分步操作**

1. 建 `.github/workflows/ci.yml`，包含四个 job：`backend`、`frontend`、`security`、`contract`（完整模板如下，可直接使用）：

   ```yaml
   name: ci
   on:
     push: { branches: [ main ] }
     pull_request:

   concurrency:
     group: ci-${{ github.ref }}
     cancel-in-progress: true

   jobs:
     backend:
       name: 后端编译与测试
       runs-on: ubuntu-latest
       steps:
         - uses: actions/checkout@v4
         - uses: actions/setup-java@v4
           with: { distribution: temurin, java-version: '21', cache: maven }
         - name: 结构验收
           run: ./scripts/check-structure.sh
         - name: 编译 + 单测 + Checkstyle + 覆盖率
           run: mvn -B verify

     frontend:
       name: 前端构建与测试
       runs-on: ubuntu-latest
       steps:
         - uses: actions/checkout@v4
         - uses: actions/setup-node@v4
           with: { node-version: '22', cache: npm }
         - run: npm ci --no-audit --no-fund
         - run: npm run build
         - run: npm test --if-present

     security:
       name: 安全基线
       runs-on: ubuntu-latest
       steps:
         - uses: actions/checkout@v4
           with: { fetch-depth: 0 }
         - name: 硬编码密钥扫描
           run: ./scripts/compliance/check-hardcoded-secrets.sh --strict
         - name: 脚本语法
           run: for f in $(git ls-files '*.sh'); do bash -n "$f"; done

     contract:
       name: 契约校验
       runs-on: ubuntu-latest
       steps:
         - uses: actions/checkout@v4
         - uses: actions/setup-node@v4
           with: { node-version: '22' }
         - run: npx --yes @redocly/cli lint docs/api/*.yaml
   ```

2. 建 `.github/workflows/release.yml`（打 tag 触发，构建并推送镜像、生成 CHANGELOG）：

   ```yaml
   name: release
   on:
     push: { tags: [ 'v*.*.*' ] }
   jobs:
     release:
       runs-on: ubuntu-latest
       permissions: { contents: write, packages: write }
       steps:
         - uses: actions/checkout@v4
         - uses: actions/setup-java@v4
           with: { distribution: temurin, java-version: '21', cache: maven }
         - run: mvn -B -DskipTests package
         - name: 构建并推送镜像
           run: |
             echo "${{ secrets.REGISTRY_PASSWORD }}" | docker login ${{ secrets.REGISTRY_HOST }} -u ${{ secrets.REGISTRY_USER }} --password-stdin
             TAG="${GITHUB_REF_NAME#v}"
             docker build -f deploy/Dockerfile.service -t ${{ secrets.REGISTRY_HOST }}/fl/hub:$TAG .
             docker push ${{ secrets.REGISTRY_HOST }}/fl/hub:$TAG
         - name: 生成变更日志
           run: ./scripts/release/gen-changelog.sh
   ```

3. 建 `.ci/scripts/` 放公共片段，workflow 里调用，避免复制。
4. 在仓库 `Settings → Secrets` 配 `REGISTRY_HOST/USER/PASSWORD`、`KUBE_CONFIG`。
5. 在 `Settings → Branches` 给 `main` 开保护：必须 PR、必须 2 人、必须四个检查、禁止 force push。
6. 提一个测试 PR，确认四个检查都出现。
7. 故意提交一个含 `password: "abc123"` 的文件，确认 `security` job 失败。
8. 合并后确认 `deploy-staging` 自动执行且冒烟通过。

**工具安装配置**：本机无需装 CI 工具；本地可用 `act` 跑 workflow：

```bash
brew install act          # 或 https://github.com/nektos/act
act -j backend            # 本地执行 backend job
```

**完成后检查与合格标准**

- [ ] PR 页面 ≥ 4 个检查项，全绿才可合并
- [ ] 流水线总时长 ≤ 15 分钟
- [ ] 失败日志能定位到文件与行号
- [ ] 生产发布 job 需人工审批（environment reviewers）
- [ ] 密钥扫描在 CI 中生效

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| `npm ci` 报 lock 不一致 | lock 未提交或被改 | `git status package-lock.json` | 提交 lock；CI 用 `npm ci` |
| Maven 下载超时 | 无缓存/无镜像 | 看日志下载地址 | 加 `cache: maven` + 镜像 |
| 部署 job 连不上集群 | `KUBE_CONFIG` 未 base64 | 看报错 `invalid configuration` | `cat kubeconfig \| base64 -w0` |
| 检查项不出现 | workflow 文件名或触发条件错 | 看 Actions 页面是否有该 workflow | 修正 `on:` 与路径 |

**官方参考链接**：GitHub Actions `https://docs.github.com/zh/actions`；act `https://github.com/nektos/act`。

---

### 4.7 公共组件库（`packages/`）

**新手分步操作**

1. 建 `packages/ui-kit`：`package.json` 的 `name` 为 `@fl/ui-kit`，`main` 指向 `src/index.js`。
2. 写第一个组件（状态标签）：

   ```vue
   <script setup>
   defineProps({ type: { type: String, default: 'info' }, text: { type: String, required: true } })
   </script>
   <template><span :class="['fl-pill', `fl-pill--${type}`]">{{ text }}</span></template>
   ```

3. 在业务应用里引用（workspace 直接引用，不需要发布）：

   ```javascript
   import { StatusPill } from '@fl/ui-kit'
   ```

4. 设计令牌唯一数据源是 `frontend/shared/design/tokens/tokens.json`；`packages/design-tokens` 只放构建脚本与产物，生成三端产物：

   ```bash
   npm run build -w @fl/design-tokens   # 生成 css / js / wxss
   ```

5. 加单测：组件渲染 + 交互 + 边界文案。
6. 版本升级：改 `package.json` 版本号，写 `changelog/unreleased/{PR号}-feat.md`。

**工具安装配置**：`npm i -D vitest @vue/test-utils`；`npm i -D stylelint`（校验样式令牌使用）。

**完成后检查与合格标准**

- [ ] `npm run build -w @fl/ui-kit` 成功，产物可被业务引用
- [ ] 组件 ≤ 300 行，props 有类型与默认值
- [ ] 有单测，覆盖率 ≥ 80%
- [ ] 设计令牌三端产物一致（同一 `tokens.json` 生成）
- [ ] 公共包不依赖任何业务应用

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 引用报模块找不到 | workspaces 未登记 | 看根 `package.json` | 加入 `workspaces` 并 `npm i` |
| 样式不生效 | 令牌未引入 | 看页面是否 import 了 css 产物 | 在入口引入 `design-tokens/build/css` |
| 版本冲突 | 业务固定了旧版本 | `npm ls @fl/ui-kit` | 统一升级到最新 |

**官方参考链接**：npm workspaces `https://docs.npmjs.com/cli/v10/using-npm/workspaces`；Vue 组件设计 `https://cn.vuejs.org/guide/essentials/component-basics.html`。

---

### 4.8 对外 SDK（`sdk/`）

**新手分步操作**

1. 确认契约已定稿：`docs/api/{域}.yaml` 通过 lint。
2. 生成骨架：

   ```bash
   npx --yes @openapitools/openapi-generator-cli generate \
     -i docs/api/{域}.yaml -g java -o sdk/java \
     --additional-properties=groupId=com.fenglin.cloud,artifactId=fl-open-sdk-java,library=okhttp-gson
   npx --yes @openapitools/openapi-generator-cli generate \
     -i docs/api/{域}.yaml -g typescript-fetch -o sdk/js
   ```

3. 写客户端包装：自动换 token、续期、超时 5s、幂等请求重试 2 次、错误码转异常。
4. 写 3 个可执行示例（查询、写入、订阅事件）。
5. 把示例变成测试：`cd sdk/java && mvn -B test`。
6. 发布到私服：Java → Nexus `maven-releases`；JS → npm 私服 `@fl/open-sdk`。

**工具安装配置**：`node 22` + `openapi-generator-cli`（用 npx 免安装）；Java SDK 需要 Maven 与私服 `settings.xml` 凭据。

**完成后检查与合格标准**

- [ ] 新机器按 README 三步调通第一个请求（≤ 30 分钟）
- [ ] SDK 不依赖任何业务模块 jar
- [ ] 示例即测试，CI 中可跑
- [ ] 版本号与平台版本对应表已更新
- [ ] 破坏性变更提前 2 个大版本公告

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 401 | secret 轮换或时钟偏差 | 看响应 body 与服务器时间 | 重换 token；校准 NTP |
| 429 | 超配额 | 看 `Retry-After` | 退避重试或提配额 |
| 生成的模型缺字段 | 契约缺 schema | 看 yaml components | 补 schema 后重生成 |

**官方参考链接**：OpenAPI Generator `https://openapi-generator.tech/`；Redocly `https://redocly.com/docs/`。

---

### 4.9 第三方服务集成（`integrations/`）

**新手分步操作**

1. 定统一接口（业务只依赖接口）：

   ```java
   public interface SmsGateway { String send(String mobile, String templateCode, Map<String, String> params); }
   ```

2. 一个厂商一个实现包：`integrations/sms/aliyun/AliyunSmsGateway.java`。
3. 加开关与本地桩：`@ConditionalOnProperty(name = "fl.integration.sms.enabled", havingValue = "true")`；关闭时用 `local/LoggingSmsGateway`。
4. 写统一调用日志（请求摘要脱敏、响应码、耗时、成功与否）。
5. 回调必须验签 + 幂等（厂商流水号唯一索引）。
6. 超时与重试：连接 2s、读 3s、幂等请求重试 2 次、失败降级。
7. 验证：关闭开关跑一遍主流程；打开开关在沙箱发一条；重复回调 3 次只产生 1 条业务数据。

**工具安装配置**：`ngrok`（本地接收回调）`https://ngrok.com/download`；`openssl`（验签调试）。

**完成后检查与合格标准**

- [ ] 开关关闭时业务无报错
- [ ] 沙箱发送/下单成功
- [ ] 调用日志有记录，敏感字段已脱敏
- [ ] 重复回调只产生 1 条业务数据
- [ ] 厂商超时不阻塞主流程（有降级）

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| `SignatureDoesNotMatch` | 密钥错或时间偏差 | 看服务器时间与密钥归属 | 校准 NTP；核对密钥 |
| 短信收不到 | 模板未审核 | 厂商控制台看模板状态 | 换已通过模板 |
| 回调重复处理 | 未做幂等 | 查是否有唯一索引 | 补幂等键 |
| 大文件上传超时 | 走服务器中转 | 看请求是否经过应用 | 改预签名直传 |

**官方参考链接**：阿里云短信 `https://help.aliyun.com/product/44282.html`；MinIO `https://min.io/docs/minio/linux/index.html`；e签宝 `https://open.esign.cn/`。

---

### 4.10 多环境配置（`config/`）

**新手分步操作**

1. 固定四个环境名：`dev`、`test`、`staging`、`prod`。
2. 建 `config/env/{环境}.env`，变量名与 `.env.example` 一一对应，值按环境不同。
3. 建 `config/spring/application-{环境}.yml`，只写与环境相关的差异（数据源、地址、开关）。
4. 代码里只引用变量名：

   ```yaml
   spring:
     datasource:
       url: ${FL_DB_URL}
       password: ${FL_DB_PASSWORD}
   ```

5. 生产密钥由 Secret 注入，`prod.env` 中值为空。
6. 校验变量集合一致：

   ```bash
   diff <(cut -d= -f1 config/env/dev.env | sort) <(cut -d= -f1 config/env/prod.env | sort)
   ```

**工具安装配置**：`direnv`（进入目录自动加载环境变量）`https://direnv.net/`；`dotenv-linter` 校验 `.env` 格式。

**完成后检查与合格标准**

- [ ] 四套环境变量集合一致，仅值不同
- [ ] `prod.env` 无真实密钥
- [ ] 同一镜像切换环境无需改代码
- [ ] 每个变量在 `.env.example` 有注释说明
- [ ] 配置变更走 PR 与审批

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 启动报 `Could not resolve placeholder` | 变量未注入 | 看启动日志变量名 | 补 `.env` 或 Secret |
| 连到了错误环境 | 环境变量被 shell 覆盖 | `printenv \| grep FL_` | 清理全局变量，用 direnv |
| 布尔值解析失败 | 值写成中文或大小写混乱 | 看配置值 | 统一 `true`/`false` |

**官方参考链接**：12-Factor App `https://12factor.net/zh_cn/config`；Spring Boot 配置 `https://docs.spring.io/spring-boot/docs/3.3.x/reference/html/features.html#features.external-config`。

---
### 4.11 监控告警体系（`monitoring/`）

**新手分步操作**

1. 每个服务暴露指标端点（Spring Boot Actuator + Micrometer）：

   ```yaml
   management:
     endpoints.web.exposure.include: health,info,prometheus
     metrics.tags.application: ${spring.application.name}
   ```

2. 配 Prometheus 抓取（`monitoring/prometheus/prometheus.yml`）：`scrape_interval: 15s`，按服务名加标签 `tenant`、`endpoint`。
3. 配三条基础告警规则（完整阈值见 5.2）：服务不可用、5xx 比例、P95 超阈值。
4. 配 Alertmanager 分级路由：P1 → 电话 + 企微群；P2 → 企微群；P3 → 邮件。
5. 每条告警在 `ops/runbook/` 建同名 Runbook（现象/判断/处置/验证）。
6. 导入 Grafana 仪表盘：平台总览、网关、各域一份。
7. 配链路追踪：OpenTelemetry Collector，采样率生产 10%、预发布 100%。
8. 校验：

   ```bash
   promtool check rules monitoring/prometheus/rules/*.yml
   curl -s localhost:8081/actuator/prometheus | head -5
   ```

**工具安装配置**：`promtool`（随 Prometheus 包）；Grafana `https://grafana.com/docs/grafana/latest/setup-grafana/`；本地全栈可用 `docker compose -f monitoring/docker-compose.yml up -d`。

**完成后检查与合格标准**

- [ ] 每个服务在 Prometheus `Targets` 页面为 `UP`
- [ ] 告警规则 `promtool` 校验通过
- [ ] 手工制造一次 5xx，60 秒内收到告警
- [ ] 每条告警都有 Runbook 与负责人
- [ ] 仪表盘能按租户维度筛选

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| Target `DOWN` | 端点未暴露或网络策略拦截 | `curl {服务}/actuator/prometheus` | 补暴露配置；放行网络 |
| 告警不发 | Alertmanager 路由或静默 | 看 Alertmanager UI 的 Silences | 取消静默；修路由 |
| 指标缺失租户维度 | 未打标签 | 看指标 label | 在 Micrometer 加 common tags |
| 图表无数据 | 时间范围或数据源错 | Grafana 面板 Inspect | 修正数据源与时间 |

**官方参考链接**：Prometheus `https://prometheus.io/docs/`；Grafana `https://grafana.com/docs/`；OpenTelemetry `https://opentelemetry.io/docs/`。

---

### 4.12 日志管理（`logging/`）

**新手分步操作**

1. 用统一 `logback-spring.xml`：控制台 + JSON 文件双输出，字段含 `timestamp/level/logger/traceId/requestId/tenantId/userId/message`。
2. 每条请求入口生成 `requestId` 写入 MDC，并在响应头返回 `X-FL-Request-Id`。
3. 配置脱敏规则 `logging/mask/mask-rules.yaml`，在日志输出层统一替换。
4. 采集：Fluent Bit 采集容器 stdout → Loki/ES；索引按天切分。
5. 保留期：应用日志 30 天，审计日志 180 天，错误日志 90 天。
6. 建常用查询手册 `logging/dashboards/log-search.md`：按 requestId、按租户、按错误码。
7. 验证：发一次请求，用返回的 requestId 在日志平台检索，应能串起网关 → 服务 → 数据库访问。

**工具安装配置**：本地用 `docker compose` 起 Loki + Grafana；`jq` 格式化 JSON 日志。

**完成后检查与合格标准**

- [ ] 任意请求可按 requestId 检索到完整链路
- [ ] 日志中无明文手机号/身份证/银行卡/令牌
- [ ] 日志级别正确（生产 INFO，禁止 DEBUG）
- [ ] 采集无丢日志（对比应用写入行数与平台行数）
- [ ] 保留期策略已生效

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 检索不到日志 | 采集未覆盖该 Pod 或格式不匹配 | 看采集器日志 | 补采集规则；统一 JSON |
| requestId 为空 | MDC 未设置或异步丢失 | 看日志字段 | 入口过滤器设置；异步透传 |
| 日志量暴涨 | DEBUG 开启或循环打日志 | 看 Top logger | 关 DEBUG；删循环日志 |
| 中文乱码 | 编码非 UTF-8 | 看文件头 | 统一 UTF-8 |

**官方参考链接**：Logback `https://logback.qos.ch/manual/`；Fluent Bit `https://docs.fluentbit.io/manual`；Loki `https://grafana.com/docs/loki/latest/`。

---

### 4.13 安全合规（`security/`）

**新手分步操作**

1. 建基线清单：镜像（非 root、只读根文件系统、固定基础镜像版本）、K8s（禁特权、限制能力）、数据库（禁超级用户连业务）、Nginx（TLS1.2+、HSTS、安全头）。
2. 每项基线写"检查命令 + 期望输出"，例如：

   ```bash
   kubectl -n fl-prod get pods -o jsonpath='{range .items[*]}{.metadata.name}{"\t"}{.spec.securityContext.runAsNonRoot}{"\n"}{end}'
   # 期望全部为 true
   ```

3. 接扫描：SAST（SonarQube）、依赖（OWASP Dependency-Check / `npm audit`）、镜像（Trivy）、密钥（内置脚本）、IaC（`kube-linter`）。
4. 把密钥扫描接进 CI：`./scripts/compliance/check-hardcoded-secrets.sh --strict`。
5. 建密钥清单 `security/keys/key-inventory.md`：密钥名、注入方式、轮换周期、负责人（不写值）。
6. 按等保三级对照表自查（`docs/compliance/02-控制项对照表.md`），缺口进整改清单。
7. 每季度做一次漏洞演练：故意注入一个依赖漏洞，验证扫描能发现并阻断。

**工具安装配置**

```bash
# Trivy
curl -sfL https://raw.githubusercontent.com/aquasecurity/trivy/main/contrib/install.sh | sh -s -- -b /usr/local/bin
trivy image {镜像}:{tag}
# kube-linter
brew install kube-linter && kube-linter lint infra/k8s
```

**完成后检查与合格标准**

- [ ] 密钥扫描 0 命中
- [ ] 依赖扫描无 `CRITICAL`，高危 72 小时内修复
- [ ] 镜像非 root 运行、无特权
- [ ] TLS 仅 1.2/1.3，HSTS 存在
- [ ] 等保控制项覆盖率 100%，缺口有整改计划

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 扫描误报阻断流水线 | 规则过严或测试固定值 | 看命中文件与行 | 加入 allowlist 并注明原因与到期时间 |
| 镜像扫描大量漏洞 | 基础镜像过旧 | `trivy image` 看层级 | 升级基础镜像并重建 |
| 审计日志可改 | 缺触发器 | `update audit_event` 测试 | 加 `deny_modify` 触发器 |

**官方参考链接**：GB/T 22239-2019（等保 2.0 基本要求）；OWASP Top 10 `https://owasp.org/www-project-top-ten/`；Trivy `https://trivy.dev/`。

---

### 4.14 多租户管理核心模块（`tenant/`）

**新手分步操作**

1. 建租户主表（字段见 1.17），含 `isolation_level`、`status`、配额字段。
2. 实现状态机：只允许表中列出的流转，每次流转写审计（操作人、原因、工单号）。
3. 实现开通编排（异步）：

   ```text
   创建租户记录(PROVISIONING) → 初始化库/Schema → 执行迁移 → 建管理员账号 → 初始化字典与权限 → 发送开通通知 → ACTIVE
   ```

4. 每步失败要可重试，超过 10 分钟未完成触发告警。
5. 实现配额校验：席位、存储、API QPS；超限返回 `FL100429` 并给出租户中心链接。
6. 实现隔离级别切换（L0→L1→L2）：迁移数据 + 校验行数一致 + 切换路由 + 保留回退窗口 7 天。
7. 实现"停用即失效"：状态变更后令牌版本 +1，旧令牌立即 401。
8. 验证：新建租户 → 走到 ACTIVE；停用 → 旧令牌 401；恢复 → 可登录。

**工具安装配置**：`psql`（校验数据一致性）；`jq`（查看接口 JSON）。

**完成后检查与合格标准**

- [ ] 开通成功率 100%，失败可重试且有原因
- [ ] 状态流转无非法路径（如 ACTIVE 直接到 PURGED）
- [ ] 停用后旧令牌立即失效（≤ 1 秒）
- [ ] 配额超限返回 429 且有明确提示
- [ ] 每次状态变更在审计表可查

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 开通卡在 PROVISIONING | 某步异常未回滚 | 看开通日志与步骤表 | 支持断点续跑；补补偿任务 |
| 停用后仍能操作 | 令牌未失效 | 用旧令牌调用 | 接令牌版本校验 |
| 新租户看不到菜单 | 套件未安装 | 查租户套件表 | 开通流程补套件安装 |

**官方参考链接**：PostgreSQL RLS `https://www.postgresql.org/docs/16/ddl-rowsecurity.html`；SaaS 多租户模式 `https://learn.microsoft.com/zh-cn/azure/architecture/guide/saas-multitenant-solution-architecture/`。

---

### 4.15 支付对接模块（`payment/`）

**新手分步操作**

1. 建支付单表：`id`、`tenant_id`、`biz_no`（业务单号）、`channel`、`amount_fen`、`status`、`channel_trade_no`、时间字段；唯一索引 `(tenant_id, biz_no, channel)`。
2. 实现下单：校验金额与业务单状态 → 生成支付单（幂等）→ 调渠道统一下单 → 返回支付参数（小程序 `prepay_id` / H5 跳转链接 / App 调起参数）。
3. 实现回调：验签 → 幂等（按渠道流水号去重）→ 更新支付单 → 发事件 → 返回渠道要求的应答。
4. 实现主动查单：定时对 `PENDING` 单查询渠道，超过 30 分钟未支付则关单。
5. 实现对账：T+1 下载渠道账单 → 逐笔比对 → 差异写 `payment_reconcile_diff` → 人工处理闭环。
6. 实现退款：校验可退金额 → 调渠道退款 → 幂等 → 更新状态 → 通知业务方。
7. 验证：沙箱完成"下单 → 支付 → 回调 → 查单 → 退款"全链路。

**工具安装配置**：渠道沙箱账号与证书（放 Secret）；`ngrok` 暴露本地回调地址；`openssl` 验签调试。

**完成后检查与合格标准**

- [ ] 同一业务单重复下单返回同一支付单
- [ ] 回调重复 3 次只入账 1 次
- [ ] 金额单位为分，数据库为 `DECIMAL(20,4)`，换算仅在边界
- [ ] 对账差异表为空或已闭环
- [ ] 退款累计不超过支付金额

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 回调验签失败 | 平台证书未更新/序列号错 | 比对证书序列号 | 更新平台证书 |
| 用户已付但订单未变 | 回调丢失 | 主动查单 | 以查单结果为准补单 |
| 对账差几分钱 | 用了 float | 查金额字段类型 | 改 `long` 分 + `BigDecimal` |
| 重复入账 | 无幂等键 | 查唯一索引 | 补 `(channel, channel_trade_no)` 唯一索引 |

**官方参考链接**：微信支付 APIv3 `https://pay.weixin.qq.com/docs/merchant/development/interface-rules/introduction.html`；支付宝开放平台 `https://opendocs.alipay.com/open`；银联开放平台 `https://open.unionpay.com/`。

---
### 4.16 小程序端落地（微信小程序）

> 本节的工程步骤只管「怎么建、怎么跑」。尺寸单位、胶囊避让、tabBar 项数与图标规格、页面栈、滚动容器、适配与禁忌的强制数值见 **4.25.5**。

**新手分步操作**

1. 安装微信开发者工具（稳定版），登录后 `新建项目 → 小程序 → 目录选 frontend/miniprogram → AppID 填企业 AppID`。
2. 建目录结构（固定）：

   ```text
   frontend/miniprogram/
   ├── project.config.json        # 项目配置（appid、编译设置）
   ├── app.json                   # 全局配置：pages、tabBar、window、permission
   ├── app.js                     # 全局逻辑：登录、租户、主题
   ├── app.wxss                   # 全局样式（引入 design-tokens 生成的 wxss）
   ├── components/                # 自定义组件（fl-button、fl-empty、fl-loading）
   ├── utils/{request.js,auth.js,track.js,format.js}
   ├── pages/
   │   ├── login/                 # 登录
   │   ├── workbench/             # 工作台（首页）
   │   ├── todo/                  # 待办审批
   │   ├── app-webview/           # 内嵌业务微应用（仅复杂报表场景）
   │   └── mine/                  # 我的
   └── packageA/                  # 分包：低频业务（报销、考勤详情）
   ```

3. 配 `app.json` 的 `tabBar`：2~5 个，本项目固定 4 个（工作台、待办、消息、我的），图标 81×81px、文字 10px。
4. 登录：`wx.login` 拿 `code` → 调 `/api/auth/login` 换令牌 → `wx.setStorageSync('fl_token', token)`。
5. 请求统一封装 `utils/request.js`：自动带 `Authorization`、`X-FL-Tenant`、`X-FL-Request-Id`，`401` 时静默重登录一次。
6. 写页面：`index.wxml`（结构）+ `index.wxss`（样式，用 rpx）+ `index.js`（逻辑）+ `index.json`（页面配置）。
7. 埋点：`onShow` 打曝光，按钮点击打行为，事件名与 `analytics/tracking-plan.yaml` 一致。
8. 真机调试：开发者工具点「真机调试」，重点看胶囊避让、安全区、键盘顶起。
9. 提审前跑检查清单（见下），上传体验版给测试，最后提交审核。

**页面清单（本项目基线，页面编号即清单编号）**

| 编号 | 页面 | 路径 | 关键交互 | 四态要求 |
| --- | --- | --- | --- | --- |
| MP-01 | 登录 | `pages/login/index` | 手机号授权 / 账号密码 | 加载、失败、无权限 |
| MP-02 | 工作台 | `pages/workbench/index` | 应用宫格、待办角标、全局搜索 | 空、加载、失败 |
| MP-03 | 待办列表 | `pages/todo/index` | 下拉刷新、上拉加载、左滑快捷操作 | 空、加载、失败、无权限 |
| MP-04 | 待办详情 | `pages/todo/detail` | 同意 / 驳回 / 加签 | 加载、失败、已处理 |
| MP-05 | 报销新建 | `packageA/pages/expense/create` | 拍照、OCR、金额校验 | 校验失败、提交中、失败 |
| MP-06 | 考勤打卡 | `packageA/pages/attendance/clock` | 定位、打卡、补卡申请 | 定位失败、打卡中、成功 |
| MP-07 | 消息 | `pages/message/index` | 已读/未读、跳转业务 | 空、加载、失败 |
| MP-08 | 我的 | `pages/mine/index` | 切换租户、退出、设置 | 加载、失败 |

**导航模式（微信小程序设计指南）**

| 项 | 规定 |
| --- | --- |
| 导航栏 | 使用原生导航栏；需要自定义时必须按胶囊位置计算高度：`胶囊.top`、`胶囊.height`、`胶囊.right`，顶栏高度 = `胶囊.bottom + 8px` |
| 胶囊避让 | 自定义顶栏右侧必须留出胶囊宽度（约 87px）+ 右边距 10px 的空白，禁止在此区域放可点元素 |
| 底部 tabBar | 2~5 个，本项目 4 个；高度 50px，全面屏加 `env(safe-area-inset-bottom)` |
| 页面层级 | 最多 5 层；超过用「返回首页」而非继续 push |
| 返回 | 左上角返回 + 系统右滑返回都可用；表单页离开前必须二次确认"内容未保存" |

**交互规范（硬指标）**

| 项 | 指标 |
| --- | --- |
| 设计稿 | 750×1334，单位 rpx（1rpx = 0.5px @375） |
| 正文字号 | 28rpx（14px）；辅助 24rpx（12px）；标题 32~36rpx；最小不低于 24rpx |
| 点击区 | ≥ 88rpx × 88rpx（44×44px） |
| 页面边距 | 左右 32rpx（16px） |
| 列表项高度 | 单行 ≥ 96rpx；带副标题 ≥ 128rpx |
| 加载反馈 | 首屏 ≤ 1s 不显示 loading；> 1s 显示骨架屏；> 5s 显示"加载较慢，可重试" |
| 错误提示 | 用 `wx.showToast` 轻提示（≤ 7 个汉字）或页面内错误块；禁止只 `console.log` |
| 确认弹窗 | 破坏性操作（删除、驳回、退出登录）必须 `wx.showModal` 二次确认 |
| 分包 | 主包 ≤ 2MB，总包 ≤ 20MB；低频页面放分包 |

**适配要点**

1. 安全区：底部固定按钮加 `padding-bottom: env(safe-area-inset-bottom)`；顶部自定义栏按胶囊计算。
2. 键盘：`input` 的 `adjust-position` 保持默认 `true`；吸底输入框用 `cursor-spacing` 预留 20px。
3. 图片：`mode="aspectFill"` + `lazy-load`；上传前压缩到 ≤ 500KB。
4. 长列表：`scroll-view` + `recycle-view`（超 200 条），禁止一次性渲染 1000 条。
5. 网络：`wx.request` 超时 10s；失败给重试按钮，禁止静默失败。

**正反例对比**

| 场景 | ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- | --- |
| 自定义顶栏 | `top = menuButton.top + menuButton.height + 8` | 固定写 `padding-top: 44px` | 不同机型胶囊位置不同，会遮挡标题或留白过大 |
| 底部按钮 | 加 `env(safe-area-inset-bottom)` | 固定 `bottom: 0` | 全面屏被 Home 指示条压住，点不到 |
| 列表项 | 单行 96rpx，主文案 28rpx + 辅助 24rpx | 全部 24rpx 挤在一行 | 信息层级不分，阅读困难，且低于最小字号 |
| 提交失败 | Toast + 保留表单内容 + 重试按钮 | 清空表单并跳回列表 | 用户需重新填写，直接流失 |
| 用 H5 冒充 | 原生页面 + 分包 | `web-view` 套整个 H5 | 审核拒绝；返回手势与分享能力全部失效 |

**完成后检查与合格标准**

- [ ] 真机（至少 iPhone SE 与一台 Android）走查 8 个页面，无遮挡、无错位
- [ ] 胶囊避让正确，顶栏不遮挡
- [ ] 点击区全部 ≥ 88rpx
- [ ] 四态齐备；弱网（开发者工具 3G 模拟）下页面可用
- [ ] 主包 ≤ 2MB（开发者工具「代码依赖分析」查看）
- [ ] 无 `web-view` 套壳主要业务
- [ ] 隐私协议、用户信息授权弹窗合规
- [ ] 埋点事件与 `tracking-plan.yaml` 完全一致

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 顶部标题被胶囊挡住 | 未计算胶囊位置 | 真机打印 `wx.getMenuButtonBoundingClientRect()` | 动态计算顶栏高度 |
| 底部按钮被遮挡 | 未处理安全区 | 切全面屏机型复现 | 加 `env(safe-area-inset-bottom)` |
| 审核被拒"仅网页" | 主体功能是 web-view | 看审核反馈与页面结构 | 改原生实现 |
| 图片上传失败 | 超过大小限制或未压缩 | 看接口返回与文件大小 | 压缩到 500KB 内；分片上传 |
| 登录态失效后白屏 | 401 未处理 | 看 Network 与 storage | 统一拦截 401 重新登录 |

**官方参考链接**：微信小程序设计指南 `https://developers.weixin.qq.com/miniprogram/design/`；开发文档 `https://developers.weixin.qq.com/miniprogram/dev/framework/`；审核规范 `https://developers.weixin.qq.com/miniprogram/product/reject.html`。

---

### 4.17 原生 App 端落地（iOS + Android）

> 本节的工程步骤只管「怎么建、怎么打包」。系统栏与安全区、导航层级、列表与表单尺寸、触控热区、字体阶梯、适配范围与禁忌的强制数值见 **4.25.4**。

**新手分步操作**

1. 定技术路线（二选一，写入 ADR）：① 双端原生（Swift + Kotlin）；② 跨端框架（Flutter）。本项目默认 Flutter，原因是三端复用业务逻辑且团队已具备技能；若客户要求极致性能或深度系统集成，选①。
2. 建目录：

   ```text
   frontend/mobile/
   ├── ios/                       # Xcode 工程（Info.plist、证书配置）
   ├── android/                   # Gradle 工程（build.gradle、签名配置）
   ├── lib/                       # Flutter 代码（若用 Flutter）
   │   ├── main.dart
   │   ├── pages/{login,workbench,todo,detail,mine}/
   │   ├── widgets/               # 通用组件
   │   ├── services/{api.dart,auth.dart,push.dart,track.dart}
   │   └── theme/                 # 设计令牌映射
   └── shared/                    # 两端共用的接口契约与文案
   ```

3. 配导航：底部 TabBar 4 个（工作台、待办、消息、我的）；二级页面走系统导航（iOS 用 `NavigationController`，Android 用 `NavHost`）。
4. 接推送：iOS 用 APNs，Android 用厂商通道（华为/小米/OPPO/vivo）+ FCM；通知点击后跳转对应业务页。
5. 接生物识别：`Face ID / 指纹` 作为二次验证，登录后可选开启。
6. 适配深色模式：颜色全部取设计令牌，提供 light/dark 两套值。
7. 打包与签名：iOS 用企业证书 + TestFlight 内测；Android 用 keystore（放 CI Secret，禁止入仓）。
8. 上架：App Store 与各安卓应用市场，准备截图、隐私清单、权限说明。

**页面清单（基线）**

| 编号 | 页面 | iOS 呈现 | Android 呈现 | 关键交互 |
| --- | --- | --- | --- | --- |
| APP-01 | 登录 | 全屏表单 + 生物识别入口 | 全屏表单 + 生物识别入口 | 账密/验证码、记住账号 |
| APP-02 | 工作台 | 大标题 + 卡片宫格 | TopAppBar + 宫格 | 下拉刷新、角标 |
| APP-03 | 待办列表 | 分组列表 + 左滑操作 | 列表 + 长按菜单 | 左滑同意/驳回（iOS）、长按（Android） |
| APP-04 | 待办详情 | 分段控件 + 底部操作条 | 底部按钮 + FAB | 同意/驳回/加签、附件预览 |
| APP-05 | 消息 | 列表 + 未读圆点 | 列表 + 徽标 | 已读、批量已读 |
| APP-06 | 我的 | 分组表单 | 分组表单 | 切换租户、深色模式、退出 |
| APP-07 | 扫码 | 全屏相机 | 全屏相机 | 扫码登录/扫码审批 |

**导航模式（Apple HIG + Material Design 3）**

| 项 | iOS（HIG） | Android（Material 3） |
| --- | --- | --- |
| 底部导航 | Tab Bar 2~5 个，高度 49pt + 34pt 安全区 | Navigation Bar 3~5 个，高度 80dp |
| 顶部导航 | Navigation Bar 44pt；大标题可选 | TopAppBar 64dp；滚动收起 |
| 返回 | 左上角返回 + 屏幕左缘右滑手势 | 系统返回键/手势 + 预测性返回（Android 14+） |
| 主要动作 | 导航栏右侧文字按钮 | FAB 或 TopAppBar 图标 |
| 弹窗 | Action Sheet（底部）/ Alert（居中） | BottomSheet / Dialog |
| 手势 | 左滑删除、下拉刷新 | 长按多选、下拉刷新 |

**交互规范（硬指标）**

| 项 | iOS | Android |
| --- | --- | --- |
| 点击区 | ≥ 44×44pt | ≥ 48×48dp |
| 正文字号 | 17pt（Dynamic Type 支持） | 14~16sp |
| 最小字号 | 11pt | 12sp |
| 页面边距 | 16pt | 16dp（8dp 基线网格） |
| 列表行高 | ≥ 44pt | ≥ 56dp |
| 加载 | 系统活动指示器 + 骨架屏 | CircularProgressIndicator + 骨架屏 |
| 破坏性操作 | Alert 二次确认，红色按钮 | Dialog 二次确认，错误色按钮 |
| 深色模式 | 必须适配（语义色） | 必须适配（Material You 动态色可选） |

**适配要点**

1. 安全区：iOS 用 `safeAreaInsets`；Android 用 `WindowInsets`，全面屏底部导航条高度 ≥ 24dp。
2. 字号缩放：iOS 支持 Dynamic Type，Android 支持系统字体缩放（最大 1.3 倍不破版）。
3. 网络：断网时显示"离线，数据为上次同步"，恢复后自动重试。
4. 权限：相机、相册、定位、通知必须在使用时申请，且提供"去设置"引导。
5. 包体：iOS ≤ 200MB，Android ≤ 100MB；图片用 WebP/HEIC。

**正反例对比**

| 场景 | ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- | --- |
| 列表操作 | iOS 左滑出现"同意/驳回"，Android 长按多选 | 两端都只做长按 | 违反各平台用户肌肉记忆，iOS 用户找不到操作 |
| 返回 | iOS 支持右滑返回 | 禁用返回手势只留按钮 | 违反 HIG，用户强烈不适 |
| 弹窗 | iOS 底部 Action Sheet，Android BottomSheet | 两端都用居中 Alert | 平台习惯不同，操作效率低 |
| 底部栏 | 加安全区，全面屏不遮挡 | 固定高度 49pt | iPhone 全面屏被指示条压住 |
| WebView 套壳 | 原生页面 + 原生导航 | 整个 App 是 WebView | 审核按“仅网页内容”拒审；手势、推送、离线全失效 |

**完成后检查与合格标准**

- [ ] iOS 与 Android 各在至少 2 种屏幕尺寸上走查 7 个页面
- [ ] 点击区、字号、行高达标
- [ ] 深色模式与字体放大 1.3 倍不破版
- [ ] 权限申请有说明与"去设置"引导
- [ ] 推送可达，点击跳转正确
- [ ] 断网可用（有缓存与重试）
- [ ] 包体达标，无未使用资源

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| iOS 审核被拒（隐私） | 缺隐私清单或权限说明 | 看审核邮件 | 补 `PrivacyInfo.xcprivacy` 与用途描述 |
| 安卓返回直接退出 | 未做返回栈判断 | 连点返回测试 | 双击退出 + 栈判断 |
| 推送收不到 | 厂商通道未配 | 看推送平台回执 | 配各厂商通道 |
| 深色模式文字看不见 | 硬编码黑色 | 切深色模式复现 | 改语义色 |

**官方参考链接**：Apple HIG `https://developer.apple.com/design/human-interface-guidelines/`；Material Design 3 `https://m3.material.io/`；Flutter `https://docs.flutter.dev/`；Android 开发者 `https://developer.android.com/guide`。

---

### 4.18 H5 端落地（移动 Web）

> 本节的工程步骤只管「怎么建、怎么适配浏览器」。设计令牌与字号、间距档位见 **4.25.1**，跨端令牌映射与换算见 **4.25.7**，验收判定见 **4.25.8**；H5 特有的基准宽 375px、`rem`/`vw` 适配按本节步骤执行，不改动。

**新手分步操作**

1. 建工程 `frontend/h5`（Vite），设计基准宽 375px，用 `rem` 或 `vw` 适配。
2. 目录：

   ```text
   frontend/h5/
   ├── index.html                 # 含 viewport、theme-color、禁止缩放
   ├── vite.config.js             # 端口 5181、代理 /api
   └── src/
       ├── main.js
       ├── router.js              # 路由 + 返回栈处理
       ├── api.js
       ├── pages/{login,quote-fill,pay-result,survey}/
       ├── components/{NavBar,Empty,Loading,ErrorBlock}/
       └── styles/{reset.css,variables.css}
   ```

3. `index.html` 必须写：

   ```html
   <meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover" />
   <meta name="theme-color" content="#0068B3" />
   ```

4. 顶部自绘 NavBar：高度 44px + 状态栏；微信内置浏览器用 `WeixinJSBridge` 或 UA 判断隐藏自带返回。
5. 底部固定按钮加 `padding-bottom: env(safe-area-inset-bottom)`。
6. 输入框 `font-size` ≥ 16px，避免 iOS 聚焦自动放大页面。
7. 返回栈：监听 `popstate`，表单页拦截并二次确认。
8. 分享：微信内引导"右上角 → 发送给朋友"；外部浏览器复制链接。
9. 性能：路由懒加载、图片 WebP + 懒加载、接口并发 ≤ 6、首屏 JS ≤ 150KB（gzip）。

**页面清单（基线，外部用户为主）**

| 编号 | 页面 | 路径 | 关键交互 | 备注 |
| --- | --- | --- | --- | --- |
| H5-01 | 登录/免登 | `/login` | 短信验证码、链接免登 | 链接带一次性 token |
| H5-02 | 报价填写 | `/quote/:token` | 填价、上传附件、提交 | 供应商场景，免登录 |
| H5-03 | 收货确认 | `/delivery/:token` | 确认数量、签名、拍照 | 一次性链接 |
| H5-04 | 支付收银台 | `/cashier/:orderNo` | 选渠道、调起支付 | 微信内走 JSAPI |
| H5-05 | 支付结果 | `/pay-result` | 查询状态、返回订单 | 轮询 3 次 |
| H5-06 | 问卷/活动 | `/survey/:id` | 单选、多选、提交 | 分享传播 |

**导航模式（移动 Web 通用习惯）**

| 项 | 规定 |
| --- | --- |
| 顶部 | 自绘 NavBar：左返回、中标题（≤ 8 字）、右操作（最多 1 个） |
| 底部 | 一般不用底部 Tab；多入口用顶部 Tab 或宫格 |
| 返回 | 左上角返回 + 浏览器返回键都要可用；H5 页面内部路由不得让用户"退不出去" |
| 弹出 | 底部弹层（BottomSheet）承载选择与筛选；居中弹窗只用于必须确认的提示 |
| 滚动 | 页面整体滚动；固定头/底用 `position: sticky/fixed` 并留出占位高度 |

**交互规范（硬指标）**

| 项 | 指标 |
| --- | --- |
| 基准宽 | 375px；适配 320~428px |
| 单位 | `rem`（1rem = 16px 基准，用 `postcss-pxtorem`）或 `vw` |
| 正文字号 | 14~16px；辅助 12px；输入框 ≥ 16px |
| 点击区 | ≥ 44×44px |
| 页面边距 | 16px |
| 首屏 | 4G 下 LCP ≤ 2.5s；首屏 JS ≤ 150KB（gzip） |
| 加载 | 骨架屏；接口 > 3s 显示"网络较慢"；失败给重试 |
| 键盘 | 聚焦时页面滚动到输入框可见；底部按钮随键盘上移 |

**适配要点**

1. 微信内置浏览器：禁用 `100vh`（工具栏会压缩），改用 `min-height: 100%` + `padding-bottom`。
2. 安全区：`viewport-fit=cover` + `env(safe-area-inset-bottom)`。
3. iOS 输入缩放：输入框字号 ≥ 16px。
4. 返回栈：SPA 内路由用 `history.pushState`，`popstate` 处理返回；表单未保存时 `confirm` 拦截。
5. 分享卡片：配置 `og:title`、`og:image`、`og:description`，微信内引导右上角分享。
6. 弱网：接口超时 8s、自动重试 2 次、图片占位色块。

**正反例对比**

| 场景 | ✅ 正确 | ❌ 错误 | 错因 |
| --- | --- | --- | --- |
| 首屏高度 | `min-height: 100%` + 安全区 | `height: 100vh` | 微信内工具栏压缩导致底部按钮被挡 |
| 输入框 | `font-size: 16px` | `font-size: 13px` | iOS 聚焦自动放大整页，用户需手动缩放 |
| 底部按钮 | `padding-bottom: env(safe-area-inset-bottom)` | 固定 `bottom: 0` | 全面屏被指示条遮挡 |
| 返回 | 拦截 `popstate` 并确认 | 直接退出页面 | 用户填了半小时的表单直接丢失 |
| 弹层 | BottomSheet + 遮罩点击关闭 | 全屏新页面承载筛选 | 返回栈混乱，用户迷路 |

**完成后检查与合格标准**

- [ ] 320px / 375px / 428px 三种宽度无横向滚动
- [ ] 微信内置浏览器、Safari、Chrome 三端走查通过
- [ ] 首屏 LCP ≤ 2.5s，JS ≤ 150KB（gzip）
- [ ] 输入框聚焦不放大页面
- [ ] 底部按钮不被安全区遮挡
- [ ] 返回栈正常，表单有离开确认
- [ ] 分享卡片信息完整

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 微信内底部被挡 | 用了 `100vh` | 微信内打开对比 | 改 `min-height: 100%` + 安全区 |
| 点击有 300ms 延迟 | 旧版移动端双击缩放 | 看是否有 `touch-action` 设置 | 加 `<meta name="viewport">` + `touch-action: manipulation` |
| 表单返回丢失 | 未拦截 `popstate` | 点返回复现 | 加确认弹窗 |
| 安卓键盘遮挡输入框 | 未监听 `resize` | 安卓机复现 | 键盘弹起时滚动到可视区 |

**官方参考链接**：MDN Viewport `https://developer.mozilla.org/zh-CN/docs/Web/HTML/Viewport_meta_tag`；微信内置浏览器适配（服务号开发指南）`https://developers.weixin.qq.com/doc/service/guide/`；Core Web Vitals `https://web.dev/vitals/`。

---

### 4.19 三端联调与统一验收

> 本节管联调顺序与三端功能一致性；三端布局、字号、间距、断点、安全区、触控热区的逐项判定，按 **4.25.8 量化验收清单** 执行。

**新手分步操作**

1. 三端共用一份接口契约与设计令牌，先确认 `packages/design-tokens/build` 三种产物齐全（css/js/wxss）。
2. 三端同时对接同一后端环境（`dev`），统一账号体系与租户切换逻辑。
3. 逐功能做"三端一致性核对表"：

   ```markdown
   | 功能 | 小程序 | App | H5 | 差异说明（必须写） |
   | 待办审批 | ✅ | ✅ | ➖ 不做 | H5 面向外部供应商，无审批权限 |
   | 报销拍照 | ✅ | ➖ 不做 | ➖ 不做 | 仅移动端一线员工使用 |
   ```

4. 联调顺序：接口通 → 主流程通 → 四态 → 权限 → 埋点 → 性能。
5. 用真实设备各 1 台（iPhone、Android、微信内 H5）跑一遍主流程并录屏。
6. 输出《三端走查报告》到 `docs/delivery/{域}/05-UIUX设计.md`。

**完成后检查与合格标准**

- [ ] 三端主流程 100% 可走通，且差异点全部写明理由
- [ ] 同一功能在三端的文案、金额格式、时间格式一致
- [ ] 三端权限表现一致（无权限时都不显示入口，后端都返回 403）
- [ ] 三端埋点事件名与参数一致
- [ ] 三端设计走查按 4.16~4.18 清单与 4.25.8 量化验收清单全部通过

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 三端金额显示不同 | 各自格式化 | 对比同一接口返回 | 统一用 `shared/utils` 格式化 |
| H5 能做的操作 App 做不了 | 功能未对齐 | 对照页面清单 | 补实现或明确不做并写理由 |
| 埋点数据对不上 | 事件名不同 | 看 tracking-plan | 统一事件名与参数 |

**官方参考链接**：Core Web Vitals `https://web.dev/vitals/`；微信小程序设计指南 `https://developers.weixin.qq.com/miniprogram/design/`；Apple HIG `https://developer.apple.com/design/human-interface-guidelines/`；Material 3 `https://m3.material.io/`。

---
### 4.20 运营后台（`admin/`）

**新手分步操作**

1. 起管理端：

   ```bash
   npm run dev:admin            # 期望 http://localhost:5174
   # 后端管理端网关（同制品 admin profile）
   java -jar backend/platform/gateway/target/fl-gateway.jar --spring.profiles.active=admin
   ```

2. 登录要求：平台管理员账号 + MFA（TOTP）；首次登录强制绑定。
3. 建菜单与路由：菜单在 `admin/frontend/src/router.js`，每项挂 `meta.permission`（如 `admin:tenant:read`）。
4. 页面按"列表 + 详情 + 操作"三件套实现，列表必须支持筛选、分页（≤ 100/页）、导出（需审批）。
5. 所有写操作接审计：`auditClient.write(...)`，记录操作人、对象、原因。
6. 数据订正类功能必须"申请 → 复核 → 执行"三步，且记录订正前后值。
7. 验证隔离：用用户端令牌调 `/api/admin/**`，期望 403。

**页面清单（基线）**

| 编号 | 页面 | 功能 | 权限点 |
| --- | --- | --- | --- |
| ADM-01 | 租户列表/详情 | 开通、停用、配额调整、隔离级别 | `admin:tenant:*` |
| ADM-02 | 用户与角色 | 建号、分配角色、重置口令 | `admin:user:*` |
| ADM-03 | 审计查询 | 按租户/操作人/时间检索，导出 | `admin:audit:read` |
| ADM-04 | 配置中心 | 功能开关、参数、模板 | `admin:config:*` |
| ADM-05 | 计费与账单 | 套餐、账单、发票 | `admin:billing:*` |
| ADM-06 | 运营工具 | 数据订正（需复核）、批量导入 | `admin:ops:*` |

**完成后检查与合格标准**

- [ ] 用户端令牌调管理接口返回 403
- [ ] 管理端登录强制 MFA，绑定流程可完成
- [ ] 每个写操作可在审计表查到
- [ ] 列表分页 ≤ 100，导出有审批记录
- [ ] 数据订正有前后值与复核人

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 登录 403 | 客户端标识不是 `fl-admin` | 看请求头 `X-FL-Client` | 用管理端登录入口 |
| 菜单看不到 | 权限点未绑定角色 | 查角色权限矩阵 | 补权限点 |
| 导出超时 | 同步导出大文件 | 看数据量 | 改异步导出 + 下载中心 |

**官方参考链接**：OWASP ASVS `https://owasp.org/www-project-application-security-verification-standard/`；RBAC 模型 `https://csrc.nist.gov/projects/role-based-access-control`。

---

### 4.21 客户支持系统（`support/`）

**新手分步操作**

1. 建工单表：`id`、`tenant_id`、`ticket_no`（`SP-yyyyMMdd-0001`）、`type`、`priority`、`status`、`assignee`、`sla_due_at`、`request_id`、`environment`。
2. 定优先级与 SLA（与 5.6 一致）：P1 15 分钟响应 / 4 小时解决；P2 1 小时 / 1 个工作日；P3 4 小时 / 3 个工作日；P4 1 个工作日 / 下个版本。
3. 建状态机：`新建 → 已分派 → 处理中 → 待客户确认 → 已关闭`；可重开。
4. 超时升级：到 SLA 70% 提醒处理人，100% 升级到主管，150% 升级到技术负责人。
5. 知识库：工单关闭时必须选择"是否沉淀为知识"，是则生成草稿待审核。
6. 通知：新工单、超时、客户回复分别通知对应角色。
7. 门户：客户自助提单（H5），需登录并自动带出租户与最近 `requestId`。

**完成后检查与合格标准**

- [ ] 新建 P1 工单 1 分钟内通知到值班
- [ ] SLA 计时准确（暂停规则：等客户回复时暂停）
- [ ] 关闭必须填解决方案，否则不允许关闭
- [ ] 知识库与 `TROUBLESHOOTING.md` 单向引用，不重复维护
- [ ] 工单可关联 `requestId` 与租户

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| SLA 不准 | 未处理节假日/暂停 | 查 SLA 日历配置 | 配置工作日历与暂停规则 |
| 通知不到 | 通道密钥失效 | 看通知日志 | 更新密钥；加邮件兜底 |
| 工单无法定位 | 未带 requestId | 看工单字段 | 门户提交时自动带 |

**官方参考链接**：ITIL 4 事件管理 `https://www.axelos.com/best-practice-solutions/itil`；SLA 设计参考 `https://www.atlassian.com/software/jira/service-management`。

---

### 4.22 数据埋点（`analytics/`）

**新手分步操作**

1. 写 `analytics/tracking-plan.yaml`，一个事件一行：

   ```yaml
   - event: mp_pay_payroll_view
     name: 小程序薪酬页曝光
     trigger: 页面 onShow
     params: { tenantId: string, entry: string }
     owner: 前端A
     version: 1
   ```

2. 为每个事件写 JSON Schema 到 `analytics/schemas/`，参数类型与必填明确。
3. 前端统一调用 `track(event, params)`：异步、失败丢弃、不阻塞业务。
4. 采集服务 `analytics/collector`：校验 Schema → 脱敏 → 落库（ClickHouse/ES）。
5. 禁止上传个人信息原文；需要用户维度时传哈希后的 `userKey`。
6. 校验：开发环境打开 Network 看上报报文；在日志平台按事件名检索。

**完成后检查与合格标准**

- [ ] 核心流程埋点覆盖 100%（登录 → 打开应用 → 完成业务操作）
- [ ] 事件名与参数与 `tracking-plan.yaml` 完全一致
- [ ] 无个人信息原文
- [ ] 上报失败不影响业务（有 try/catch 丢弃）
- [ ] Schema 校验失败率 < 0.1%

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 无数据 | 采集地址错或未开启 | 看 Network 上报请求 | 修地址；开开关 |
| 参数缺失 | 页面未传 | 对比跟踪表 | 补参数 |
| 数据暴涨 | 重复曝光（onShow 多次） | 看同一用户事件量 | 加去重（页面 + 时间窗） |

**官方参考链接**：Google Analytics 4 事件模型 `https://support.google.com/analytics/answer/9322688`；Snowplow 埋点规范 `https://docs.snowplow.io/`。

---

### 4.23 统计分析（`statistics/`）

**新手分步操作**

1. 写指标字典 `statistics/metrics.yaml`：

   ```yaml
   - metric: payroll_amount_month
     name: 月度发放工资总额
     formula: sum(pay_payroll_item.net_amount) where period_no = :month
     dimensions: [tenant, department, legal_entity]
     refresh: T+1 07:00
     owner: 数据组
   ```

2. 一个指标一份 SQL，放 `statistics/sql/{metric}.sql`，SQL 顶部注释写口径。
3. 建汇总表（按天/按月），定时任务跑 T+1；实时指标走流式聚合。
4. 看板定义 `statistics/dashboards/{域}.json`，图表必须标注口径与更新时间。
5. 权限：看板继承租户与数据权限，跨租户汇总仅平台角色可见。
6. 校验：同一指标在 SQL 与看板结果一致（误差 0）。

**完成后检查与合格标准**

- [ ] 每个指标有公式、维度、刷新频率、负责人
- [ ] 看板与 SQL 结果一致
- [ ] T+1 数据在 07:00 前就绪
- [ ] 大查询不落在业务库（走分析库）
- [ ] 看板有数据权限控制

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 两个报表数不同 | 口径不同 | 对比 SQL 与过滤条件 | 统一到指标字典 |
| 看板很慢 | 实时查明细 | 看查询计划 | 预聚合到汇总表 |
| 数据延迟 | 调度失败 | 看调度平台任务状态 | 补跑；加告警 |

**官方参考链接**：ClickHouse 文档 `https://clickhouse.com/docs/zh`；维度建模 `https://www.kimballgroup.com/data-warehouse-business-intelligence-resources/`。

---

### 4.24 版本管理、变更日志与三份根文档

**新手分步操作**

1. 版本号规则：语义化 `MAJOR.MINOR.PATCH`；不兼容改 `MAJOR`，新增功能改 `MINOR`，修复改 `PATCH`。
2. 唯一来源：`VERSION` 文件一行；`pom.xml` 与 `package.json` 由脚本同步：

   ```bash
   ./scripts/release/bump-version.sh 1.4.0     # 同步三处并生成 changelog 片段汇总
   ```

3. 每合并一个 feat/fix PR，写 `changelog/unreleased/{PR号}-{类型}.md`。
4. 发版时汇总：

   ```bash
   ./scripts/release/gen-changelog.sh           # 生成 CHANGELOG.md 新段落并清空 unreleased
   git tag -a v1.4.0 -m "release 1.4.0" && git push origin v1.4.0
   ```

5. `CONTRIBUTING.md` 写四节：分支模型、提交规范、PR 流程、评审清单（与第 3 章一致）。
6. `TROUBLESHOOTING.md` 每条按「现象 / 原因 / 排查步骤 / 解决」四段写，至少 10 条。
7. 校验三处版本一致：

   ```bash
   cat VERSION; grep -m1 "<version>" pom.xml; git describe --tags --abbrev=0
   ```

**完成后检查与合格标准**

- [ ] `VERSION`、`pom.xml`、Git tag 三者一致
- [ ] 每个 feat/fix PR 有 changelog 碎片
- [ ] `CHANGELOG.md` 有版本号与日期，按类型分节
- [ ] `CONTRIBUTING.md` 与第 3 章无矛盾
- [ ] `TROUBLESHOOTING.md` ≥ 10 条且每条可复现验证

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 版本号不一致 | 手工改了其中一处 | 三处对比 | 用脚本统一同步 |
| CHANGELOG 缺内容 | PR 未写碎片 | 查 unreleased 目录 | 补碎片后重跑生成 |
| 回滚找不到版本 | 未打 tag | `git tag -l` | 每次发布必须打 tag |

**官方参考链接**：语义化版本 `https://semver.org/lang/zh-CN/`；Keep a Changelog `https://keepachangelog.com/zh-CN/1.1.0/`；Conventional Commits `https://www.conventionalcommits.org/zh-hans/`。

### 4.25 Web / App / 小程序三端页面布局与样式规范

> 本节是**页面怎么排、元素多大、间距多少、什么不能做**的唯一数值标准。适用对象：工作台（`http://localhost:5173`）、管理端（`http://localhost:5174`）、全部 Vue 3 + Vite 微应用、`frontend/miniprogram`、`frontend/mobile`、`frontend/h5`。本节给出的数值，其他章节、口头约定、设计稿标注一律不得覆盖；确需偏离时按「权威性与冲突裁决」提 ADR，改本节后再改代码。

**本节与既有章节的分工**

| 章节 | 管什么 | 不管什么 |
| --- | --- | --- |
| 1.5 `frontend/` 目录 | 三端工程放哪里、目录怎么建 | 页面排布数值 |
| 3.10 前端规范 | 请求封装、四态、性能预算 | 栅格、断点、安全区数值 |
| 4.16 / 4.17 / 4.18 | 小程序 / App / H5 的工程落地步骤 | 跨端统一的尺寸口径 |
| 4.19 三端联调 | 三端功能一致性与验收流程 | 视觉与布局数值 |
| **4.25 本节** | 三端布局、栅格、断点、字号、间距、圆角、阴影、图标、动效、禁忌 | 工程脚手架与构建流程 |

### 4.25.1 设计语言基础（Design Tokens）

#### 4.25.1.1 令牌唯一数据源与三端产物

| 项 | 固定路径 | 规则 |
| --- | --- | --- |
| 令牌源码（唯一数据源） | `frontend/shared/design/tokens/tokens.json` | 只允许此一处存放令牌定义；新增、修改令牌只改这个文件 |
| 跨端基础组件 | `frontend/shared/design/components/` | 只放无业务语义的基础组件（按钮、状态块、空态、加载） |
| 断点与栅格定义 | `frontend/shared/design/responsive/` | 放 `web.css`（断点变量）、`app.json`（设备档位）、`mp.wxss`（rpx 变量） |
| 构建产物 | `packages/design-tokens/build/{css,js,wxss}` | 由 `npm run build -w @fl/design-tokens` 生成，禁止手改 |
| App 端产物 | `frontend/mobile/lib/theme/fl_tokens.dart` | 由构建脚本从 `tokens.json` 生成，禁止手改 |

**一步一步怎么做（新增一个令牌）**

1. 在 `frontend/shared/design/tokens/tokens.json` 增加键，命名用「类别-序号」：`color.brand.500`、`space.4`、`radius.lg`、`shadow.2`、`motion.base`。
2. 三类值必须同时给：Web（`px`）、App（`pt`/`dp`）、小程序（`rpx`），缺失任何一类即构建失败。
3. 执行 `npm run build -w @fl/design-tokens`，检查 `packages/design-tokens/build/css`、`build/js`、`build/wxss` 三个目录下都出现同名变量。
4. 在页面里只用 `var(--fl-*)`（Web）、`FlTokens.*`（App）、`var(--fl-*)`（小程序 wxss）；禁止在业务样式里写十六进制色值与裸像素。
5. 提 PR 时附三端截图各 1 张，评审人对照本节数值逐项核对。

**正例**

```css
/* frontend/apps/pay-app/src/views/PayrollBatchView.vue 的样式段 */
.pay-batch-title {
  font-size: var(--fl-font-16);
  line-height: var(--fl-line-24);
  color: var(--fl-color-text-primary);
  padding: var(--fl-space-4);
  border-radius: var(--fl-radius-lg);
}
```

**反例**

```css
.pay-batch-title { font-size: 16px; color: #0068B3; padding: 15px; border-radius: 6px; }
```

**错因**：`15px` 不在间距刻度上，三端无法映射成整数 rpx；`#0068B3` 写死后暗色主题与私有化客户换肤全部失效；`6px` 绕过令牌，改品牌圆角时要全仓库搜索替换。**检查方法**：`grep -rnE "#[0-9a-fA-F]{6}|[0-9]+px" frontend/*/src --include=*.vue | grep -v tokens` 期望 0 行。

#### 4.25.1.2 色彩

**品牌色阶（主色 `#0068B3`，固定 10 档，禁止自行加档）**

| 令牌 | 色值 | 用途 |
| --- | --- | --- |
| `color.brand.50` | `#E6F1F9` | 选中行背景、浅色标签底 |
| `color.brand.100` | `#C2DCEF` | 悬浮态浅底、图表辅助 |
| `color.brand.200` | `#8FBEDF` | 禁用态主按钮底 |
| `color.brand.300` | `#5C9FCF` | 次级图表、进度条轨道高亮 |
| `color.brand.400` | `#2A81BF` | 主按钮悬浮态 |
| `color.brand.500` | `#0068B3` | **主色**：主按钮、链接、选中态、进度条 |
| `color.brand.600` | `#005A9A` | 主按钮按下态 |
| `color.brand.700` | `#004A80` | 深色背景下主按钮 |
| `color.brand.800` | `#003A66` | 深色背景悬浮态 |
| `color.brand.900` | `#002A4D` | 深色背景单元格、Logo 底 |

**中性色阶（文字、背景、边框全部从这里取）**

| 令牌 | 色值 | 语义映射 |
| --- | --- | --- |
| `color.neutral.0` | `#FFFFFF` | 卡片、弹窗、表格背景 |
| `color.neutral.50` | `#F7F8FA` | 页面底色、表头底色 |
| `color.neutral.100` | `#F2F3F5` | 悬浮行底色、只读输入框底色 |
| `color.neutral.200` | `#E5E6EB` | 普通边框、分隔线 |
| `color.neutral.300` | `#C9CDD4` | 输入框边框、禁用边框 |
| `color.neutral.400` | `#A9AEB8` | 占位文字、禁用图标 |
| `color.neutral.500` | `#86909C` | 次要文字、辅助说明 |
| `color.neutral.600` | `#6B7785` | 三级文字、表头文字 |
| `color.neutral.700` | `#4E5969` | 正文文字（默认 `text-primary`） |
| `color.neutral.800` | `#272E3B` | 标题文字、强调文字 |
| `color.neutral.900` | `#1D2129` | 大标题、数据看板主数字 |

**状态色（独立色板，不参与品牌色阶，禁止用品牌色表示成功/失败）**

| 状态 | 文字色 | 背景色 | 边框色 | 使用场景 |
| --- | --- | --- | --- | --- |
| 成功 success | `#007A52` | `#E8F8F2` | `#7FD8BE` | 审批通过、支付成功、校验通过 |
| 警告 warning | `#A85400` | `#FFF3E8` | `#FFCF8B` | 待处理、额度不足提示、即将到期 |
| 危险 danger | `#CB2634` | `#FFECE8` | `#FBACA3` | 删除、审批驳回、接口失败 |
| 信息 info | `#4E5969` | `#F2F3F5` | `#C9CDD4` | 普通提示、草稿状态 |

**图表色（按顺序取用，第 7 个系列回到第 1 个并加 20% 透明底）**：`#0068B3`、`#00A870`、`#FF7D00`、`#722ED1`、`#14C9C9`、`#F53F3F`。

**色彩硬规则**

1. 同一屏内品牌色覆盖面积 ≤ 15%（官网 Hero 区除外，Hero 允许 100% 品牌色背景）。
2. 正文文字与背景对比度 ≥ 4.5:1；字号 ≥ 24px 或 ≥ 19px 且字重 ≥ 700 的大字 ≥ 3:1；低于 3:1 的文字视为缺陷。
3. 状态色只能出现在状态标识、图标、进度、提示条；禁止作为页面主色块或主按钮底色（删除按钮用 `danger` 描边，不用实心红底）。
4. 深色模式必须单独给值，禁止用 `filter: invert()` 或透明度反转生成深色模式。

#### 4.25.1.3 字体阶梯

**字族（三端统一，禁止引入第二套中文字体）**

```css
font-family: -apple-system, BlinkMacSystemFont, "PingFang SC", "Microsoft YaHei",
             "Segoe UI", Roboto, "Helvetica Neue", Arial, sans-serif;
```

数字与金额列必须加 `font-variant-numeric: tabular-nums`，保证纵向小数点对齐。

**Web 后台管理系统字号阶梯**

| 令牌 | 字号 | 行高 | 字重 | 用途 |
| --- | --- | --- | --- | --- |
| `font.12` | 12px | 20px | 400 | 辅助说明、表格次要信息、面包屑 |
| `font.13` | 13px | 22px | 400 | 紧凑密度表格正文 |
| `font.14` | 14px | 22px | 400 | **正文默认**、表格默认、表单控件 |
| `font.16` | 16px | 24px | 500 | 卡片标题、弹窗标题 |
| `font.18` | 18px | 26px | 600 | 区块标题 |
| `font.20` | 20px | 28px | 600 | 页面标题 |
| `font.24` | 24px | 32px | 600 | 看板单指标数字 |
| `font.30` | 30px | 38px | 600 | 概览大数字 |
| `font.38` | 38px | 46px | 700 | 登录页、空态页主标题 |

**Web 官网 / 营销页字号阶梯**

| 层级 | ≥1200px | 768–1199px | <768px | 字重 |
| --- | --- | --- | --- | --- |
| H1 | 48px / 56px | 36px / 44px | 28px / 36px | 700 |
| H2 | 36px / 44px | 28px / 36px | 24px / 32px | 700 |
| H3 | 24px / 32px | 22px / 30px | 20px / 28px | 600 |
| 正文 | 16px / 28px | 15px / 26px | 15px / 26px | 400 |
| 按钮 | 16px / 24px | 16px / 24px | 15px / 22px | 500 |
| 脚注 | 13px / 20px | 13px / 20px | 12px / 18px | 400 |

**App 字号阶梯（左 iOS `pt`，右 Android `sp`）**

| 层级 | iOS | Android | 用途 |
| --- | --- | --- | --- |
| 大标题 | 34 / 41 / 700 | 36 / 44 / 400 | 首页大标题（iOS 大标题样式） |
| 一级标题 | 28 / 34 / 700 | 24 / 32 / 500 | 模块标题 |
| 二级标题 | 22 / 28 / 600 | 22 / 28 / 500 | 卡片标题 |
| 三级标题 | 20 / 25 / 600 | 16 / 24 / 500 | 列表分组标题 |
| 正文强调 | 17 / 22 / 600 | 16 / 24 / 500 | 列表主文字、按钮文字 |
| 正文 | 17 / 22 / 400 | 16 / 24 / 400 | 段落、表单值 |
| 次要 | 15 / 20 / 400 | 14 / 20 / 400 | 辅助说明、时间 |
| 注解 | 13 / 18 / 400 | 12 / 16 / 400 | 表单错误、字段说明 |
| 角标 | 11 / 13 / 400 | 11 / 16 / 400 | 红点数字、标签 |

**小程序字号阶梯（750rpx 设计稿，括号内为 375pt 设备实际值）**

| 令牌 | rpx | 实际 | 行高 | 用途 |
| --- | --- | --- | --- | --- |
| `font.20` | 20rpx | 10px | 28rpx | 角标、极小辅助 |
| `font.24` | 24rpx | 12px | 36rpx | 说明文字 |
| `font.26` | 26rpx | 13px | 38rpx | 次要信息 |
| `font.28` | 28rpx | 14px | 40rpx | **正文默认** |
| `font.32` | 32rpx | 16px | 46rpx | 小标题、按钮文字 |
| `font.36` | 36rpx | 18px | 50rpx | 卡片标题 |
| `font.40` | 40rpx | 20px | 56rpx | 页面标题 |
| `font.48` | 48rpx | 24px | 64rpx | 金额、大数字 |

**字体硬规则**

1. 正文字号下限：Web 12px（只用于辅助信息）、iOS 13pt、Android 12sp、小程序 24rpx；低于下限即判定不合格。
2. 行高倍数固定在 1.4–1.6；单行文本超长用 `text-overflow: ellipsis`，最多 2 行后省略。
3. 正文禁止使用 700 字重；700 只用于 24px 以上的标题与关键数字。
4. 禁止使用 `px` 与 `rpx` 混排的同一页面（小程序例外见 4.25.5.1）。

#### 4.25.1.4 间距刻度（4px 基准，三端同刻度）

| 令牌 | Web | App（pt/dp） | 小程序（rpx） | 用途 |
| --- | --- | --- | --- | --- |
| `space.1` | 4px | 4 | 8rpx | 图标与文字、标签内边距 |
| `space.2` | 8px | 8 | 16rpx | 同组元素间距、按钮组 |
| `space.3` | 12px | 12 | 24rpx | 列表内上下间距、表格单元格纵向 |
| `space.4` | 16px | 16 | 32rpx | **页面左右边距、卡片内边距** |
| `space.5` | 20px | 20 | 40rpx | 表单字段纵向间距 |
| `space.6` | 24px | 24 | 48rpx | 卡片间距、区块内边距 |
| `space.8` | 32px | 32 | 64rpx | 区块之间 |
| `space.10` | 40px | 40 | 80rpx | 大区块之间 |
| `space.12` | 48px | 48 | 96rpx | 官网区块上下内边距（<768px） |
| `space.16` | 64px | 64 | 128rpx | 官网区块上下内边距（768–1199px） |
| `space.24` | 96px | 96 | 192rpx | 官网区块上下内边距（≥1200px） |

**间距硬规则**

1. 只允许上表 11 个值；出现 5、7、9、13、15、18px 等非刻度值即判定不合格（`grep -rnE "padding[^;]*: *[0-9]+px"` 抽查）。
2. 布局禁止用负 `margin`；唯一例外是 `-1px` 用于边框重叠（表格、按钮组）。
3. 页面左右边距：Web 后台 24px、Web 官网 24px（<768px 为 16px）、App 16pt/16dp、小程序 32rpx。

#### 4.25.1.5 圆角

| 令牌 | Web / 小程序 | App | 适用组件 |
| --- | --- | --- | --- |
| `radius.none` | 0 | 0 | 表格、分割区域、紧贴容器的图片 |
| `radius.sm` | 2px / 4rpx | 2pt/2dp | 标签、角标 |
| `radius.md` | 4px / 8rpx | 4pt/4dp | 输入框、小按钮 |
| `radius.lg` | 6px / 12rpx | 6pt/6dp | 按钮、下拉菜单 |
| `radius.xl` | 8px / 16rpx | 8pt/8dp | 卡片、弹窗内区块 |
| `radius.2xl` | 12px / 24rpx | 12pt/12dp | 大卡片、小程序底部弹层 |
| `radius.3xl` | 16px / 32rpx | 16pt/16dp | 模态框、App 卡片（M3 Card 12dp 与其冲突时以 App 平台为准） |
| `radius.full` | 999px / 999rpx | 999 | 胶囊按钮、头像、圆形图标底 |

**圆角硬规则**：同一页面圆角档位 ≤ 3 种；卡片圆角与内部图片圆角差值固定为 4px（卡片 8px → 图片 4px），禁止图片直角嵌在圆角卡片里。

#### 4.25.1.6 阴影

| 令牌 | 值 | 用途 |
| --- | --- | --- |
| `shadow.1` | `0 1px 2px rgba(29,33,41,0.06)` | 卡片默认、表格容器 |
| `shadow.2` | `0 4px 10px rgba(29,33,41,0.08)` | 悬浮卡片、下拉面板、吸顶栏 |
| `shadow.3` | `0 8px 24px rgba(29,33,41,0.10)` | 弹窗、抽屉、日期选择器 |
| `shadow.4` | `0 16px 40px rgba(29,33,41,0.14)` | 全局浮层、Toast、引导蒙层 |

App 映射：iOS `shadowRadius` 取 3pt / 10pt / 24pt，`shadowOffset` 取 `(0,1)` / `(0,4)` / `(0,8)`，`shadowOpacity` 取 0.08 / 0.10 / 0.14；Android 取 `elevation` 1dp / 3dp / 8dp。小程序沿用 Web 四个值，`box-shadow` 用 `px` 书写，禁止转 rpx（阴影不随屏宽缩放）。

**阴影硬规则**：同一屏阴影层级 ≤ 3 层；卡片禁止同时用边框与 `shadow.3` 以上阴影；禁止用 `text-shadow`。

#### 4.25.1.7 图标

| 项 | 数值 | 规则 |
| --- | --- | --- |
| 尺寸档位 | 12 / 16 / 20 / 24 / 32px | 只允许 5 档；App 对应 12 / 16 / 20 / 24 / 32pt 与 dp；小程序对应 24 / 32 / 40 / 48 / 64rpx |
| 设计网格 | 24×24，描边 1.5px，端点圆角 1px | 线性图标统一网格；填充图标填充区域不得超网格 20px |
| 图标与文字间距 | 4px（12/16 图标）、8px（20/24/32 图标） | 用 `space.1` / `space.2` 令牌 |
| 图标按钮热区 | Web ≥ 32×32px；iOS ≥ 44×44pt；Android ≥ 48×48dp；小程序 ≥ 88×88rpx | 视觉图标可小于热区，热区用 `padding` 扩展 |
| 垂直对齐 | 图标与文字基线居中，偏差 ≤ 1px | 用 flex `align-items: center` |

**图标硬规则**：同一页面禁止混用线性与填充两套图标（选中态切换除外）；禁止对图标做非等比缩放（`transform: scaleX`）；禁止用 emoji 代替功能图标。

#### 4.25.1.8 动效令牌

| 令牌 | 时长 | 曲线 | 用途 |
| --- | --- | --- | --- |
| `motion.fast` | 100ms | `cubic-bezier(0.2, 0, 0, 1)` | 悬浮、按下、颜色变化 |
| `motion.base` | 150ms | `cubic-bezier(0.2, 0, 0, 1)` | 展开收起、页签切换 |
| `motion.moderate` | 200ms | `cubic-bezier(0, 0, 0.2, 1)` | 弹窗出现、下拉面板 |
| `motion.slow` | 300ms | `cubic-bezier(0.05, 0.7, 0.1, 1)` | 抽屉、页面转场 |
| `motion.page` | 350ms | `cubic-bezier(0.05, 0.7, 0.1, 1)` | 路由切换、大范围位移 |

```css
:root {
  --fl-motion-fast: 100ms;
  --fl-motion-base: 150ms;
  --fl-motion-moderate: 200ms;
  --fl-motion-slow: 300ms;
  --fl-ease-standard: cubic-bezier(0.2, 0, 0, 1);
  --fl-ease-enter: cubic-bezier(0, 0, 0.2, 1);
  --fl-ease-exit: cubic-bezier(0.4, 0, 1, 1);
  --fl-ease-emphasized: cubic-bezier(0.05, 0.7, 0.1, 1);
}
```

**动效硬规则**

1. 单次动画时长上限 500ms；超过 500ms 即判定不合格（加载骨架的循环动画除外）。
2. 只允许对 `transform` 与 `opacity` 做动画；对 `width`、`height`、`top`、`left`、`margin` 做动画视为性能缺陷，列表超过 50 行时直接卡顿。
3. 列表进入动画逐项延迟 30ms，一次性动画项 ≤ 10 个；超过 10 个只对首屏 10 项做动画。
4. 必须响应 `@media (prefers-reduced-motion: reduce)`，命中时把时长置 0ms。
5. 小程序用 `wx.createAnimation` 或 `css transition`，时长取同表；禁止用 `setInterval` 逐帧改 `top`。

### 4.25.2 Web 端 · 后台管理系统（工作台 5173 / 管理端 5174 / 微应用）

#### 4.25.2.1 栅格与断点

- 栅格：24 列，列间距（gutter）16px 或 24px，列宽 = (内容区宽度 − 23 × gutter) ÷ 24。
- 设计基准：1440 × 900；最小支持视口 1280 × 720。
- 不使用流式百分比拉伸文字，只让容器与列宽变化。

| 断点 | 视口宽度 | 侧栏 | gutter | 内容区行为 |
| --- | --- | --- | --- | --- |
| XL | ≥ 1920px | 240px | 24px | 内容最大宽 1600px 居中，两侧留白均分 |
| L（基准） | 1440–1919px | 240px | 24px | 内容自适应，宽度 = 视口 − 240 − 48 |
| M | 1280–1439px | 208px | 16px | 表格允许横向滚动，最小列宽 96px |
| S | 1024–1279px | 64px（仅图标） | 16px | 侧栏悬浮展开覆盖内容，不挤压内容区 |
| XS | < 1024px | — | — | 不支持：整页显示「请将浏览器宽度调整到 1024px 以上」提示层，禁止继续操作 |

#### 4.25.2.2 页面骨架与尺寸

| 区域 | 尺寸 | 规则 |
| --- | --- | --- |
| 顶栏 | 高 56px | 固定 `position: sticky; top: 0`，`z-index: 100`，白底 + 底部 1px `neutral.200` |
| 侧栏 | 宽 240 / 208 / 64px | 固定，白底，右侧 1px 边框；高度 = 视口高 − 56px |
| 页头（标题 + 面包屑） | 高 56px | 标题 20px/28px 600；面包屑 12px/20px，两者间距 4px |
| 内容区 | `padding: 24px` | 内容区宽度 < 1200px 时 padding 降为 16px |
| 卡片 | 圆角 8px，内边距 24px，间距 16px | 卡片之间不允许再套卡片（最多两层） |
| 表格工具栏 | 高 32px，距表格 16px | 左筛选、右操作，按钮间距 8px |
| 底部操作栏 | 高 64px | `position: sticky; bottom: 0`，上边框 1px，内边距 0 24px |

**1440 × 900 视口必须一屏可见 ≥ 12 行表格数据**（表头 44 + 12 × 48 = 620px，加工具栏与分页 = 748px ≤ 可滚动区 844px）。

**页面骨架反例**：整页一个滚动容器把顶栏一起滚走 → 用户滚到第 200 行找不到筛选入口。正确做法是只有内容区滚动。

#### 4.25.2.3 导航

| 层级 | 形态 | 数值 | 规则 |
| --- | --- | --- | --- |
| 一级 | 左侧菜单 | 项高 40px，图标 16px，左内边距 16px，项间距 4px | 最多 9 项；第 10 项起必须收进二级菜单 |
| 二级 | 页面顶部页签 | 高 40px，字号 14px/22px，下划线 2px 品牌色，页签间距 24px | 二级最多 7 个页签 |
| 三级 | 页面内分段控件 / 筛选器 | 高 32px | 禁止再出现第三层侧栏嵌套 |
| 面包屑 | 顶部 | 12px/20px，分隔符 `/`，最多 3 级 | 最后一级不可点击；超过 3 级说明信息架构有问题，必须重新归并 |

**导航禁忌**：侧栏出现「一级 → 二级 → 三级」全部展开的树（超过 3 层）→ 用户点击路径变长、误点率上升，必须改为「一级侧栏 + 二级页签」。

#### 4.25.2.4 表格

| 项 | 数值 | 规则 |
| --- | --- | --- |
| 表头高度 | 44px | 底色 `neutral.50`，文字 14px/22px 500，`neutral.600` |
| 数据行高度 | 48px（默认）/ 40px（紧凑） | 紧凑密度只在视口 ≥ 1440px 时可切换 |
| 单元格内边距 | 上下 12px，左右 16px | 首列左对齐；金额列右对齐 + `tabular-nums` |
| 状态列宽 | 96px 固定 | 状态用「圆点 + 文字」，圆点 6px |
| 操作列 | 宽 120px（≤ 3 个操作）/ 160px（4–5 个） | 超过 5 个操作收进「更多」下拉，下拉项高 36px |
| 分页 | 每页 20 / 50 / 100 条，默认 20 条 | 总数据量 > 500 条必须服务端分页；分页器高 32px，右对齐，距表格 16px |
| 列数 | ≤ 12 列 | 超过 12 列必须提供「列设置」；单列最小宽 96px，文本列最大 320px |
| 空态 | 高 240px | 含 1 句原因 + 1 个主操作按钮（高 32px） |
| 加载态 | 骨架 5 行 × 48px | 禁止只放一个居中 loading 图标遮住表格 |
| 错误态 | 表格区域居中 | 文案 + 「重试」按钮（高 32px），错误码一并显示 |

**表格反例**：给表格设 `white-space: nowrap` 又不给横向滚动容器 → 1280px 屏下列被裁掉且无法看到，用户以为数据缺失。正确做法：外层 `.table-wrap { overflow-x: auto }`，操作列 `position: sticky; right: 0`。

#### 4.25.2.5 表单

| 项 | 数值 | 规则 |
| --- | --- | --- |
| 标签对齐 | 右对齐 | 标签宽 96px（≤ 4 字）/ 120px（5–8 字）；标签与控件间距 16px |
| 控件宽度 | 320px，上限 480px | 内容区 < 1200px 时控件宽 100% |
| 双列布局 | 列间距 24px | 只在视口 ≥ 1440px 且字段为短文本时使用 |
| 字段纵向间距 | 24px | 同一分组内固定 24px |
| 分组标题 | 16px/24px 600，下方 16px | 分组之间间距 32px |
| 必填标记 | `*` 红色 `danger`，位于标签前，间距 4px | 同时给 `aria-required="true"` |
| 控件高度 | 32px（默认）/ 40px（大） | 输入框内边距 0 12px，字号 14px |
| 校验文案 | 12px/20px，`danger` | 距控件 4px；同一字段只显示 1 条 |
| 操作按钮区 | 右对齐，主按钮在左，按钮间距 8px | 默认按钮高 32px；页底固定栏按钮高 40px |
| 单屏字段数 | ≤ 12 个 | 超过 12 个必须分组或分步 |

**表单反例**：校验失败只把边框标红、不写文案 → 色弱用户无法判断哪一项错了。正确做法：红边 + 图标 + 12px 文案三件套齐全。

#### 4.25.2.6 间距与密度速查

| 位置 | 数值 |
| --- | --- |
| 页面内边距 | 24px |
| 卡片内边距 / 卡片间距 | 24px / 16px |
| 表格与工具栏 | 16px |
| 按钮组内间距 | 8px |
| 页头与首个卡片 | 16px |
| 段落间距 | 12px |
| 标题与正文 | 8px |
| 表单项之间 | 24px |

#### 4.25.2.7 适配规则

1. 字号固定 `px`，禁止用 `vw`、`rem` 随窗口缩放；禁止对 `body` 使用 `zoom` 或 `transform: scale()` 整体缩放。
2. 图片 `max-width: 100%; height: auto`；图表容器固定高 320px，用 `ResizeObserver` 重绘，禁止用 `window.resize` 节流不当导致抖动。
3. 浏览器支持范围：Chrome / Edge ≥ 100、Safari ≥ 15、Firefox ≥ 100；不支持 IE。
4. 打印：管理端页面必须写 `@media print` 隐藏侧栏、顶栏、分页器，正文黑白可读。
5. 高倍屏：边框统一 `1px`，禁止写 `0.5px`（Safari 与 Chrome 渲染不一致）。

#### 4.25.2.8 Web 后台禁忌表

| 禁忌 | 错误后果 | 正确做法 |
| --- | --- | --- |
| 用视口单位设置字号（`font-size: 1.2vw`） | 1920 屏标题过大、1280 屏正文过小，两端都不达标 | 字号取 4.25.1.3 固定档位 |
| 表格加 `height: 100%` 撑满 | 数据少时表格拉长出现大片空白，数据多时压扁行高 | 行高固定 48px，容器 `min-height` 由内容决定 |
| 弹窗宽度用百分比 | 大屏弹窗宽 1400px，输入框跨度 1200px 无法阅读 | 弹窗宽度固定 480 / 640 / 800px 三档，最大不超高 80vh |
| 用 `!important` 覆盖组件库样式 | 主题切换与升级全部失效，后续无法定位 | 通过令牌与 CSS 变量覆盖，必要时提组件库 PR |
| 表格内放超过 2 行的长文本 | 行高被撑到 120px，一屏可见行数不足 6 行 | 文本截断 2 行 + `title` 悬浮显示全文 |
| 侧栏折叠后文字换行 | 64px 侧栏里出现两行文字，布局错位 | 折叠态只显示 16px 图标，文字隐藏并用 `title` 提示 |
| 表单标签左对齐且宽度不固定 | 控件左边缘参差，视觉噪声大 | 标签右对齐、宽度按字数取 96 / 120px |
| 主色大面积铺底（列表选中行整行深蓝） | 数据可读性下降，对比度不足 3:1 | 选中行用 `brand.50` 底色 + 左侧 3px 品牌色竖条 |

### 4.25.3 Web 端 · 官网 / 营销页

#### 4.25.3.1 栅格与断点

- 12 列栅格，gutter 24px，页面左右边距 24px（< 768px 为 16px）。
- 容器最大宽按下表取值并居中，禁止内容贴视口边缘。

| 断点 | 视口宽度 | 容器宽 | 区块上下内边距 | 标题档位 |
| --- | --- | --- | --- | --- |
| XL | ≥ 1440px | 1200px | 96px | H1 48px / H2 36px |
| L | 1200–1439px | 1140px | 96px | H1 48px / H2 36px |
| M | 992–1199px | 960px | 64px | H1 36px / H2 28px |
| S | 768–991px | 720px | 64px | H1 36px / H2 28px |
| XS | 320–767px | 100% − 32px | 48px | H1 28px / H2 24px |

#### 4.25.3.2 页面骨架

| 区域 | 数值 | 规则 |
| --- | --- | --- |
| Header | 高 72px（滚动 > 120px 后 64px） | `position: sticky; top: 0`，`z-index: 50`，白底 + 1px 下边框 |
| Logo | 高 32px | 距左侧容器边距 0，与导航间距 32px |
| Hero | 最小高 560px（≥1200px）/ 480px（768–1199px）/ 自适应且上下内边距 48px（<768px） | 首屏内必须出现 1 个主 CTA |
| 内容区块 | 见 4.25.3.1 的上下内边距 | 区块之间用背景色区分，不用分割线 |
| 正文行宽 | 最大 720px | 中文 40 字/行；禁止整行铺满 1200px |
| Footer | 4 列（≥1200px）/ 2 列（768–1199px）/ 1 列（<768px） | 内边距 64 / 48 / 32px |

#### 4.25.3.3 导航与 CTA

- 顶级导航 ≤ 7 项，每项 ≤ 5 个汉字，项间距 32px，项高 40px。
- 当前项：品牌色 2px 下划线 + 字重 600；禁止只改颜色。
- < 992px 收为汉堡菜单：抽屉宽 320px，项高 48px，右上角关闭按钮热区 44×44px。
- 锚点跳转必须设 `scroll-margin-top: 80px`，否则标题被吸顶 Header 遮住。
- 主 CTA：高 48px，左右内边距 28px，圆角 6px，字号 16px/24px 500；次 CTA：高 48px，1px 品牌色描边，文字品牌色。
- 同一屏 CTA ≤ 2 个；Hero 主 CTA 距页面顶部 ≤ 560px（保证 1280×720 首屏可见）。

#### 4.25.3.4 表单与对比表格

**留资表单（官网唯一的表单类型）**

| 项 | 数值 | 规则 |
| --- | --- | --- |
| 字段数量 | 3–6 个 | 首屏表单 3 个字段；超过 6 个改为分步 |
| 输入框高度 | 44px | 内边距 0 14px，字号 16px/24px |
| 标签位置 | 顶部对齐 | 标签 14px/22px，距输入框 8px |
| 字段间距 | 16px | 同一表单固定 16px |
| 提交按钮 | 高 48px | < 768px 时整宽，≥ 768px 时宽 160px |
| 校验文案 | 12px/20px，`danger` 色 | 位于字段下方 4px；提交后 300ms 内必须出现结果提示 |
| 提交结果 | 成功 / 失败两种 | 成功显示「已收到，1 个工作日内联系您」；失败给出重试按钮 |

**对比表格（价格、参数、套餐对比）**

| 项 | 数值 | 规则 |
| --- | --- | --- |
| 表头高度 | 48px | 字号 15px/24px 600 |
| 行高 | 56px | 字号 15px/24px |
| 列数 | ≤ 4 列 | 超过 4 列在 < 768px 时改为卡片列表 |
| 最小列宽 | 120px | 首列左对齐且 600 字重，其余列居中对齐 |
| 窄屏处理 | 表格外层 `overflow-x: auto` | 禁止压缩列宽到 120px 以下；< 768px 优先转卡片：每张卡片 3 行（名称、价格、3 条特性） |

#### 4.25.3.5 媒体与性能

| 项 | 数值 | 规则 |
| --- | --- | --- |
| Hero 主图 | 1920 × 720px，WebP，≤ 200KB | `fetchpriority="high"`，禁止加 `loading="lazy"` |
| 内容配图 | 最大宽 1600px，WebP，≤ 150KB | `loading="lazy"`，必须写 `width` 与 `height` 防布局抖动 |
| 图标 | SVG，单个 ≤ 10KB | 内联关键图标，其余合并为 sprite |
| 字体 | 只加载 1 个中文字重（400）与 1 个英文可变字重 | 用 `font-display: swap`；禁止加载 3 个以上字重 |
| 性能指标 | LCP ≤ 2.5s、CLS ≤ 0.1、INP ≤ 200ms | 用 Lighthouse 移动端模式测，低于 90 分不得上线 |

#### 4.25.3.6 可访问性与 SEO

1. 正文对比度 ≥ 4.5:1，大字 ≥ 3:1；禁用纯浅灰文字（`neutral.400` 及更浅）放在白底上做正文。
2. 键盘可达：焦点环 2px 品牌色 + 2px 偏移；禁止 `outline: none` 而不给替代焦点样式。
3. 每个页面只有 1 个 `h1`；标题层级不跳级（h1 → h2 → h3）。
4. 所有图片写 `alt`，装饰图写 `alt=""`；表单控件必须有关联 `label`。
5. `title` ≤ 30 个汉字，`meta description` ≤ 80 个汉字。

#### 4.25.3.7 官网禁忌表

| 禁忌 | 错误后果 | 正确做法 |
| --- | --- | --- |
| 首屏放自动轮播且 3s 一切 | 用户读不完文案，LCP 图频繁切换，CLS 超 0.1 | 轮播间隔 ≥ 5s，默认暂停，提供切换按钮 |
| 整站用一张大图做背景 | 移动端下载 3MB 图片，首屏 LCP 超 6s | 按断点提供 3 套尺寸，移动端 ≤ 120KB |
| 文字压在花哨图片上 | 对比度低于 3:1，正文不可读 | 加 40% 黑色蒙层后再放白字 |
| 用 `position: absolute` 拼整页版式 | 任一断点错位，出现横向滚动条 | 用 flex / grid 栅格 |
| 表单留资 8 个以上字段 | 转化率下降，移动端要滚动 2 屏 | 首屏表单 ≤ 3 个字段，其余分步 |
| 全站禁止缩放（`user-scalable=no`） | 违反无障碍要求，老年用户看不清 | 允许缩放至 200% |

### 4.25.4 App 端（iOS / Android）

#### 4.25.4.1 iOS 系统栏与安全区

| 项 | 数值 | 规则 |
| --- | --- | --- |
| 状态栏 | 44pt（刘海机型）/ 54pt（灵动岛机型）/ 20pt（非刘海机型） | 页面顶部按 `safeAreaInsets.top` 让位，对应 44 / 59 / 20pt，禁止写死 |
| 导航栏 | 高 44pt | 标题 17pt/22pt 600 居中；返回按钮热区 44×44pt |
| 大标题导航 | 展开 96pt，收起 44pt | 滚动 44pt 后收起，动画 200ms |
| 底部指示条 | 34pt | 所有吸底元素必须让出 34pt |
| TabBar | 高 49pt + 底部 34pt | 图标 25×25pt，文字 10pt |

真机安全区实测值（必须按下表核对，不得按机型名猜）：

| 机型 | 逻辑分辨率 | 顶部安全区 | 底部安全区 |
| --- | --- | --- | --- |
| iPhone SE（第 3 代） | 375 × 667pt | 20pt | 0pt |
| iPhone 15 | 393 × 852pt | 59pt | 34pt |
| iPhone 15 Pro Max | 430 × 932pt | 59pt | 34pt |
| iPad（第 10 代） | 820 × 1180pt | 24pt | 20pt |

#### 4.25.4.2 Android 系统栏与安全区

| 项 | 数值 | 规则 |
| --- | --- | --- |
| 状态栏 | 24dp | edge-to-edge 后内容顶部 padding 用 `WindowInsets.statusBars` |
| 顶部 App Bar | 64dp（大标题）/ 56dp（小标题） | 标题 22sp/28sp 500，左内边距 16dp |
| 手势导航条 | 24dp | 用 `WindowInsets.navigationBars` 让位 |
| 三键导航栏 | 48dp | 同上，禁止固定留 48dp（手势导航机型会多出 24dp 空白） |
| 底部导航栏 | 80dp | 图标 24dp，标签 12sp；选中项用 `secondaryContainer` 底色胶囊 |

实测安全区：Android 14 手势导航机型底部返回 24dp；三键导航机型底部返回 48dp；两者都必须在真机确认。

#### 4.25.4.3 导航与层级

1. 底部 Tab 3–5 个（本项目固定 4 个：工作台、待办、消息、我的）。
2. 二级页面用系统 push（iOS `UINavigationController`，Android `NavHost`），标题 ≤ 8 个汉字。
3. 页面层级 ≤ 4 级；每级都必须能从深链直达。
4. iOS 必须支持右滑返回；Android 必须支持系统返回键逐级返回。
5. 首页连按返回才允许退出，间隔判定 2000ms，且必须提示「再按一次退出」。

#### 4.25.4.4 列表与表单

| 项 | iOS | Android | 规则 |
| --- | --- | --- | --- |
| 单行列表 | 44pt | 72dp | 左内边距 16pt/16dp，右内边距 16pt/16dp |
| 双行列表 | 60pt | 72dp | 主文字 17pt/16sp，次文字 15pt/14sp |
| 三行 + 头像 | 88pt | 88dp | 头像 40pt/40dp，圆角 50% |
| 分割线 | 0.5pt | 1dp | 左侧缩进 16pt/16dp，与文字左边缘对齐 |
| 输入框 | 高 48pt | 高 56dp | 标签顶部对齐，字号 17pt/16sp |
| 字段间距 | 16pt | 16dp | 错误文案距字段 4 |
| 吸底按钮 | 高 48pt | 高 56dp | 底部 padding = 16 + 安全区 |
| 键盘 | 指定 `keyboardType` | 指定 `inputType` | 数字字段禁止弹全键盘；键盘弹起时按钮跟随上移 |

**移动端表单反例**：沿用 Web 的「标签右对齐 + 96px 固定宽」→ 375pt 屏上标签占掉 1/4 宽度，输入框只剩 180pt，金额 8 位数显示不全。正确做法：标签顶部对齐，输入框整宽。

#### 4.25.4.5 触控与手势

1. 最小可点热区：iOS 44×44pt、Android 48×48dp；相邻可点区之间间距 ≥ 8pt/8dp。
2. 列表操作：iOS 左滑出现「同意 / 驳回」，Android 长按进入多选；两端都必须同时提供「进入详情再操作」的第三条路径。
3. 删除类操作必须二次确认（Action Sheet / Dialog），确认按钮文案写动作名（「删除」），禁止只写「确定」。
4. 触觉反馈：iOS 用 `UIImpactFeedbackGenerator(.light)`，Android 用 `HapticFeedbackConstants.KEYBOARD_TAP`；一次操作最多 1 次反馈。
5. 手势冲突：距屏幕左边缘 20pt/20dp 内禁止放置可横向拖拽的控件（与系统返回手势冲突）。

#### 4.25.4.6 字体、适配与深色模式

1. 字体：iOS 用 SF Pro，Android 用 Roboto；中文回退 `PingFang SC` / `Noto Sans SC`；禁止打包第三方中文字体进 App（包体增加 ≥ 8MB）。
2. 动态字体：支持系统字号放大到 1.3 倍；超过 1.3 倍时行高自适应，按钮文字最多 1 行并省略，禁止文字被裁切。
3. 屏幕适配：宽度 320–430pt/dp 单列；≥ 600dp（平板 / 折叠屏展开）双栏，内容最大宽 720dp 居中。
4. 深色模式：提供 light / dark 两套令牌，正文对比度 ≥ 4.5:1；禁止用纯黑 `#000000` 做背景（用 `neutral.900` 对应的深色值）。
5. 安全区：所有页面根容器四边应用安全区，滚动列表内容可延伸到安全区下方，但可点元素不得进入。

#### 4.25.4.7 App 禁忌表

| 禁忌 | 错误后果 | 正确做法 |
| --- | --- | --- |
| 用固定 `padding-top: 44` 适配状态栏 | iPhone 15 顶部少 15pt，标题被灵动岛压住 | 取 `safeAreaInsets.top` |
| 底部按钮不加安全区 | 全面屏机型按钮被指示条遮挡，点不到 | `padding-bottom = 16 + 底部安全区` |
| iOS 禁用右滑返回 | 违反平台习惯，用户强烈不适，差评率上升 | 保留系统手势，冲突页面用 `interactivePopGestureRecognizer` 兼容 |
| Android 拦截返回键直接退出 | 用户在三级页面误退，丢失已填内容 | 逐级返回，首页才允许双击退出 |
| 点击热区只有图标大小（24×24） | 误触率显著上升，老年用户点不中 | 热区扩到 44×44pt / 48×48dp |
| 全站 WebView 套壳 | 应用商店按「仅网页内容」拒审，手势与推送失效 | 主流程原生实现，仅协议页用 WebView |
| 用 `px` 代替 `pt/dp` | 不同像素密度设备上尺寸不一致 | 用 `pt`（iOS）/ `dp`（Android） |
| 深色模式用反色滤镜 | 图片与品牌色失真，对比度不达标 | 提供两套令牌值 |

### 4.25.5 小程序端（微信标准）

#### 4.25.5.1 单位与设计基准

- 设计稿尺寸 750 × 1334rpx；`750rpx` 恒等于屏幕宽度。
- 换算：`1rpx = 屏幕宽度 ÷ 750`（px）；375pt 设备上 `1rpx = 0.5px`。
- 字号、间距、宽高、圆角一律用 `rpx`；1 物理像素边框用 `1rpx`。
- 禁止同一页面混用 `px` 与 `rpx`；唯一例外是 `100vh` 参与的高度计算，必须用 `calc()` 并写清换算。

| px（设计稿常见值） | rpx |
| --- | --- |
| 10 | 20 |
| 12 | 24 |
| 13 | 26 |
| 14 | 28 |
| 16 | 32 |
| 18 | 36 |
| 20 | 40 |
| 24 | 48 |
| 32 | 64 |
| 44 | 88 |

#### 4.25.5.2 状态栏、导航栏与胶囊避让

| 项 | 数值 / 取值方式 | 规则 |
| --- | --- | --- |
| 状态栏高度 | `wx.getWindowInfo().statusBarHeight`（iPhone 刘海机型返回 44px，Android 12 及以上返回 24px 或 28px，以运行时值为准） | 必须运行时取，禁止写死 |
| 导航内容区 | 44px | 标题 17px / 600 居中 |
| 自定义导航总高 | `statusBarHeight + 44` px | 页面内容 `padding-top` 取该值 |
| 胶囊尺寸 | `wx.getMenuButtonBoundingClientRect()` 返回 `{ top, right, width, height }`，参考值 `width = 87px`、`height = 32px`、右边距 `7px`，一律以接口返回为准 | 每台机型不同，必须运行时取 |
| 胶囊上下留白 | `(44 − 32) ÷ 2 = 6px` | 胶囊垂直居中于 44px 导航区 |
| 标题可用宽度 | `屏宽 − 胶囊宽 − 右边距 − 2 × 8px` | 375pt 设备下为 `375 − 87 − 7 − 16 = 265px`；标题必须写在此宽度内 |
| 返回按钮 | 图标 24px，热区 88rpx × 88rpx | 距左边缘 16px |

**正例（自定义导航栏高度计算）**

```javascript
// app.js
const info = wx.getWindowInfo()
const capsule = wx.getMenuButtonBoundingClientRect()
const navHeight = info.statusBarHeight + 44
const capsuleSpace = info.windowWidth - capsule.left + 8   // 右侧必须让出的宽度

// 页面 onLoad 里写入 CSS 变量
this.setData({ navHeight, capsuleSpace })
```

```css
/* 页面 wxss */
.fl-nav { height: calc(var(--nav-height) * 1px); padding-top: env(safe-area-inset-top); }
.fl-nav__title { max-width: calc(100% - var(--capsule-space) * 2px); margin: 0 auto; }
```

**反例**

```css
.fl-nav { height: 64px; }          /* 写死高度，iPhone 15 顶部被压 15px */
.fl-nav__title { width: 100%; }    /* 标题居中后与胶囊重叠，字被盖住 */
```

**错因**：状态栏高度随机型从 20px 到 59px 变化，写死必错；标题占满整宽时右侧 87px 被胶囊覆盖，用户看不到完整标题。**检查方法**：在 iPhone SE、iPhone 15、Android 360×800 三台真机各截 1 张图，标题右侧与胶囊间距必须 ≥ 8px。

#### 4.25.5.3 导航栏与 tabBar

1. 默认使用原生导航栏（`navigationStyle: "default"`）；仅「沉浸式头图」「自定义搜索框」两类页面用 `custom`，且必须自行处理状态栏与胶囊。
2. 导航标题 ≤ 10 个汉字；`navigationBarBackgroundColor: "#FFFFFF"`，`navigationBarTextStyle: "black"`。
3. tabBar 项数 2–5 个，本项目固定 4 个（工作台、待办、消息、我的）；高度 48px + 底部安全区。
4. tabBar 图标 81×81px PNG，单个 ≤ 40KB；文字 10px；选中色 `#0068B3`，未选中 `#86909C`。
5. 跳转规则：tab 页之间必须用 `wx.switchTab`；进入普通页用 `wx.navigateTo`；替换当前页用 `wx.redirectTo`；登录后回首页用 `wx.reLaunch`。
6. 页面栈上限 10 层；当前栈深 > 5 层时必须改用 `redirectTo`，禁止无限 `navigateTo` 累积。

**反例**：用 `navigateTo` 打开 tab 页 → 报错 `can not navigateTo a tabbar page`，页面不跳转；用 `switchTab` 打开普通页 → 报错且无法传参。

#### 4.25.5.4 页面骨架与滚动

| 项 | 数值 | 规则 |
| --- | --- | --- |
| 页面左右边距 | 32rpx | 与 Web 16px 对齐 |
| 卡片内边距 | 32rpx | 卡片圆角 16rpx，卡片间距 24rpx |
| 分组标题 | 28rpx / 40rpx 600 | 上间距 32rpx，下间距 16rpx |
| 列表项高度 | ≥ 112rpx | 主文字 32rpx，次文字 24rpx，右箭头 24rpx |
| 头像 | 80rpx，圆角 50% | 列表缩略图 160rpx，`mode="aspectFill"` |
| 触底加载 | `onReachBottomDistance: 50` | 距底部 50px 触发加载下一页 |
| 下拉刷新 | `enablePullDownRefresh: true`，`backgroundTextStyle: "dark"` | 必须在 `app.json` 或页面 json 中显式开启 |
| 长列表 | `scroll-view` 必须写死高度 `calc(100vh - {navHeight}px - 96rpx)` | 不写高度则不滚动 |
| 吸底按钮 | `padding-bottom: calc(16rpx + env(safe-area-inset-bottom))` | 按钮高 88rpx，左右 32rpx |
| 底部弹层 | 最大高 80vh，顶部圆角 24rpx | 底部内边距含安全区 |

**滚动反例**：用 `scroll-view` 包裹整个页面又不给高度 → 页面不滚动，用户看到半截内容且无法下滑。正确做法：页面级滚动用默认 `page` 滚动，只有「固定表头 + 局部滚动」才用 `scroll-view` 并写死高度。

#### 4.25.5.5 适配与兼容

1. 支持 iOS 12 及以上、Android 5 及以上、微信 8.0 及以上。
2. 主包 ≤ 2MB，总包 ≤ 20MB，分包 ≤ 10 个；低频业务必须放 `packageA`。
3. 刘海屏与全面屏：底部一律用 `env(safe-area-inset-bottom)`，顶部用运行时状态栏高度。
4. 图片：列表图 `mode="aspectFill"` + `lazy-load`；单图 ≤ 500KB，超出必须压缩后再上传。
5. 禁止用 `web-view` 承载主流程；确需内嵌（复杂报表）时，页面必须有原生导航与返回。
6. 键盘弹起：表单页用 `adjust-position` 或监听 `bindkeyboardheightchange`，保证输入框与提交按钮不被遮挡。

#### 4.25.5.6 小程序禁忌表

| 禁忌 | 错误后果 | 正确做法 |
| --- | --- | --- |
| 顶部写死 `padding-top: 64px` | 不同机型标题被压或留白过大 | 用 `statusBarHeight + 44px` |
| 标题占满整宽 | 与右上角胶囊重叠，标题被裁 | 标题宽度扣除胶囊宽与右边距 |
| `tabBar` 放 1 项或 6 项 | 微信直接编译报错，无法预览 | 保持 2–5 项 |
| 页面栈超过 10 层 | 跳转失败且无提示，用户卡在中间页 | 控制栈深 ≤ 5，超出用 `redirectTo` |
| 用 `px` 写页面尺寸 | 小屏机型内容溢出、大屏机型留白过多 | 统一 `rpx` |
| 无 `scroll-view` 高度 | 长列表不滚动，内容看不全 | 写死高度 `calc(100vh - ...)` |
| 底部按钮不加安全区 | iPhone 全面屏按钮被小白条遮挡 | 加 `env(safe-area-inset-bottom)` |
| 用 `web-view` 套 H5 做主流程 | 审核拒绝（仅网页内容），且无法用原生能力 | 主流程原生实现 |
| 用 `position: fixed` 覆盖胶囊区域 | 胶囊点不到，用户无法分享与关闭 | 顶部固定区高度扣除胶囊区 |
| 主包塞满图片 | 超过 2MB 无法上传，提审失败 | 图片走 CDN，主包只留图标 |

### 4.25.6 三端差异对照表

| 维度 | Web 后台 | Web 官网 | iOS | Android | 小程序 |
| --- | --- | --- | --- | --- | --- |
| 设计基准 | 1440 × 900 | 1200 容器 | 393 × 852pt | 360 × 800dp | 750 × 1334rpx |
| 单位 | px | px | pt | dp / sp | rpx |
| 最小支持宽 | 1280px | 320px | 320pt | 320dp | 320pt（≈640rpx） |
| 栅格 | 24 列 | 12 列 | 8pt 网格 | 8dp 网格 | 8rpx 网格（16rpx 常用） |
| 页面左右边距 | 24px | 24px / 16px | 16pt | 16dp | 32rpx |
| 顶部区域 | 顶栏 56px | Header 72/64px | 状态栏 44/20pt + 导航 44pt | 状态栏 24dp + AppBar 64dp | 状态栏 + 44px（含胶囊区） |
| 底部区域 | 操作栏 64px | Footer 64/48/32px | TabBar 49pt + 34pt | 导航栏 80dp + 24/48dp | tabBar 48px + 安全区 |
| 返回方式 | 面包屑 + 浏览器 | 浏览器 | 导航按钮 + 右滑 | 系统返回键 / 手势 | 系统返回按钮 + 右滑（微信提供） |
| 最小点击热区 | 32 × 32px | 44 × 44px | 44 × 44pt | 48 × 48dp | 88 × 88rpx |
| 正文默认字号 | 14px / 22px | 16px / 28px | 17pt / 22pt | 16sp / 24sp | 28rpx / 40rpx |
| 标题最大字号 | 38px | 48px | 34pt | 36sp | 48rpx |
| 圆角常用值 | 8px | 6px | 10pt | 12dp | 16rpx |
| 阴影 | `shadow.1–4` | `shadow.1–2` | radius 3/10/24pt | elevation 1/3/8dp | `shadow.1–2` |
| 滚动容器 | 内容区 | 整页 | 系统滚动 | 系统滚动 | 页面 / `scroll-view` |
| 弹窗形态 | 居中弹窗 480/640/800px | 无 | Action Sheet / Alert | Dialog / BottomSheet | 底部弹层 80vh |
| 列表操作 | 行内按钮 | 无 | 左滑 | 长按多选 | 左滑 + 行内按钮 |
| 表单标签 | 右对齐 96/120px | 顶部 | 顶部 | 顶部 | 顶部 |
| 加载态 | 骨架 5 行 | 骨架 / 占位图 | 系统菊花 | 系统进度 | 骨架 / 系统 loading |
| 空态 | 高 240px | 文案 + CTA | 图标 + 文案 | 图标 + 文案 | 图标 + 文案 + 按钮 |
| 图标体系 | 线性 24px | 线性 24px | SF Symbols | Material Symbols | 线性 48rpx |
| 深色模式 | 支持 | 支持 | 跟随系统 | 跟随系统 | `darkmode` 可选 |
| 动效上限 | 300ms | 350ms | 350ms | 300ms | 300ms |

**H5（移动 Web）口径**（与 4.18 一致，不另立一套）：设计基准宽 375px，用 `rem` 或 `vw` 适配；页面左右边距 16px；正文 15px/26px（不小于 14px）；自绘顶栏高 44px + 状态栏；底部固定按钮加 `env(safe-area-inset-bottom)`；输入框 `font-size` ≥ 16px；触控热区 ≥ 44×44px；弹层最大高 80vh。

### 4.25.7 跨端复用原则与令牌映射

#### 4.25.7.1 必须复用 / 禁止复用

| 类别 | 是否复用 | 说明 |
| --- | --- | --- |
| 接口调用与错误码文案 | 必须复用 | 走 `frontend/shared/request`，三端同一套错误码文案 |
| 业务校验（金额、税率、日期区间） | 必须复用 | 抽到 `frontend/shared/utils`，三端引用同一实现 |
| 设计令牌数值 | 必须复用 | 同一 `tokens.json` 生成三端产物 |
| 埋点事件名与参数 | 必须复用 | 以 `analytics/tracking-plan.yaml` 为准 |
| 文案（按钮名、状态名） | 必须复用 | 统一从文案表取，禁止各端手写 |
| 页面布局结构 | 禁止复用 | 各端按本文栅格与骨架分别实现 |
| 导航组件 | 禁止复用 | 系统导航、tabBar、面包屑形态不同 |
| 列表交互 | 禁止复用 | iOS 左滑、Android 长按、小程序左滑 + 按钮 |
| 弹窗形态 | 禁止复用 | Action Sheet、Dialog、BottomSheet 各自实现 |
| 单位换算 | 禁止复用 | px / pt / dp / rpx 不通用，按 4.25.7.2 映射 |

#### 4.25.7.2 换算规则

| 从 | 到 | 换算 | 示例 |
| --- | --- | --- | --- |
| Web px | App pt/dp | 1:1（375pt 与 375px 同基准） | 16px → 16pt / 16dp |
| Web px | 小程序 rpx | ×2 | 16px → 32rpx |
| pt / dp | 小程序 rpx | ×2 | 44pt → 88rpx |
| 字号 | 按下表取档，禁止直接相乘 | 14px → 14pt/14sp → 28rpx |

**禁止自动换算的 4 类值**

1. 1px 边框：App 用 0.5pt / 1dp，小程序用 1rpx；不得写 2rpx。
2. 触控热区：App 固定 44×44pt / 48×48dp，不随屏宽缩放。
3. 安全区：只取系统值，不按比例换算。
4. 图标尺寸：按各平台网格取档（24px / 24pt / 48rpx），不做乘 2 后取非整数值。

#### 4.25.7.3 令牌映射表（节选，完整表由构建脚本生成）

| 语义 | Web（CSS 变量） | App（Dart 常量） | 小程序（wxss 变量） |
| --- | --- | --- | --- |
| 主色 | `--fl-color-brand` = `#0068B3` | `FlTokens.colorBrand` = `#0068B3` | `--fl-color-brand: #0068B3` |
| 正文色 | `--fl-color-text-primary` = `#4E5969` | `FlTokens.colorTextPrimary` | `--fl-color-text-primary` |
| 页面底色 | `--fl-color-bg-page` = `#F7F8FA` | `FlTokens.colorBgPage` | `--fl-color-bg-page` |
| 正文字号 | `--fl-font-14` = `14px` | `FlTokens.fontBody` = `16sp/17pt` | `--fl-font-28` = `28rpx` |
| 页面边距 | `--fl-space-6` = `24px` | `FlTokens.spacePage` = `16` | `--fl-space-4` = `32rpx` |
| 卡片圆角 | `--fl-radius-xl` = `8px` | `FlTokens.radiusCard` = `10pt/12dp` | `--fl-radius-xl` = `16rpx` |
| 卡片阴影 | `--fl-shadow-1` | `FlTokens.shadowCard` | `--fl-shadow-1` |
| 基础动效 | `--fl-motion-base` = `150ms` | `FlTokens.motionBase` = `150` | `150ms`（wxss 直接写 ms） |

**正例（三端同时改一个间距）**：改 `tokens.json` 里的 `space.4` → 构建 → Web 得到 `--fl-space-4: 16px`、App 得到 `16`、小程序得到 `32rpx`，三端一次生效。

**反例（跨端套壳）**：把 H5 页面用 `<web-view>` 塞进小程序、或用 WebView 套壳冒充 App。

**错因**：小程序审核按「仅网页内容」拒审；App 丢失手势返回、推送、离线缓存与安全区适配，全面屏机型底部按钮被遮挡。

#### 4.25.7.4 跨端复用的三条判定规则

1. 只含数据与逻辑、不含布局的代码 → 必须复用（例：`formatAmount`、`validateTaxNo`）。
2. 含布局或平台 API 的代码 → 禁止复用，按端重写（例：`<fl-table>`、左滑组件、导航栏）。
3. 判不准时 → 先在 `frontend/shared/design/components/` 做无样式基础组件，各端只包一层平台样式，禁止直接把 Vue 组件编译到小程序。

### 4.25.8 量化验收清单

**A. 令牌与色彩（8 项）**

- [ ] `frontend/shared/design/tokens/tokens.json` 是唯一令牌源，仓库内无第二份 `*tokens*.json`
- [ ] `npm run build -w @fl/design-tokens` 一次生成 css / js / wxss 三份产物，且变量名一一对应
- [ ] 页面样式 0 处硬编码十六进制色值（`grep -rnE "#[0-9a-fA-F]{6}" frontend/*/src --include=*.vue | grep -v tokens` 为 0）
- [ ] 品牌色只用 `#0068B3` 及其 10 档色阶，无自造品牌色
- [ ] 成功 / 警告 / 危险 / 信息四类状态色取自状态色表，未借用品牌色
- [ ] 正文对比度 ≥ 4.5:1（用 Chrome DevTools 取色器逐页抽查 5 处）
- [ ] 同一屏品牌色面积 ≤ 15%（官网 Hero 除外）
- [ ] 深色模式下无纯黑背景、无对比度低于 4.5:1 的正文

**B. Web 后台（8 项）**

- [ ] 1280 / 1440 / 1920 三个宽度下无横向滚动条、无内容被裁
- [ ] 侧栏宽 240 / 208 / 64px 三档切换正常，折叠后不出现换行文字
- [ ] 1440 × 900 一屏可见表格数据 ≥ 12 行
- [ ] 表格操作列固定右侧，宽 120 / 160px，超过 5 个操作收进「更多」
- [ ] 分页默认 20 条，总数据 > 500 条时为服务端分页
- [ ] 表单标签右对齐，标签宽 96 / 120px，字段间距 24px
- [ ] 四态齐备：空态高 240px、加载骨架 5 行、错误态含重试按钮
- [ ] 打印样式隐藏顶栏、侧栏、分页器，正文黑白可读

**C. Web 官网（6 项）**

- [ ] 5 个断点（1440 / 1280 / 1024 / 800 / 375）下容器宽分别为 1200 / 1140 / 960 / 720 / 100%−32px
- [ ] Header 72px，滚动 120px 后变 64px，无跳动
- [ ] Hero 图 ≤ 200KB、WebP、未加 `loading="lazy"`
- [ ] Lighthouse 移动端 Performance ≥ 90，LCP ≤ 2.5s，CLS ≤ 0.1
- [ ] 每页 1 个 `h1`，标题层级不跳级，图片全部有 `alt`
- [ ] 键盘 Tab 可走完全部可交互元素，焦点环 2px 可见

**D. iOS / Android（8 项）**

- [ ] iPhone SE / iPhone 15 / Android 360×800 三台真机截图各 1 套，标题与按钮未被状态栏、灵动岛、指示条遮挡
- [ ] iOS 顶部安全区取 `safeAreaInsets.top`（iPhone 15 为 59pt），底部 34pt 已让出
- [ ] Android edge-to-edge 后内容未被状态栏与导航条覆盖
- [ ] 所有可点元素 ≥ 44×44pt / 48×48dp，相邻热区间距 ≥ 8
- [ ] iOS 右滑返回可用；Android 返回键逐级返回，首页双击 2000ms 内退出
- [ ] 系统字号放大 1.3 倍后无文字裁切、无按钮文字换行
- [ ] 平板 / 折叠屏 ≥ 600dp 时双栏布局，内容最大宽 720dp 居中
- [ ] 深色模式下正文对比度 ≥ 4.5:1，图片与品牌色无失真

**E. 小程序（8 项）**

- [ ] 页面尺寸全部用 `rpx`，仅 `100vh` 计算处用 `calc()`
- [ ] 自定义导航栏高度 = `statusBarHeight + 44px`，标题右侧与胶囊间距 ≥ 8px（3 台真机各截图 1 张）
- [ ] 原生导航栏优先，`custom` 仅用于沉浸式头图与自定义搜索两类页面
- [ ] tabBar 4 项，图标 81×81px、单个 ≤ 40KB、文字 10px，选中色 `#0068B3`
- [ ] 页面栈深 ≤ 5，tab 页跳转全部用 `switchTab`
- [ ] 长列表 `scroll-view` 有显式高度，触底加载距离 50px，下拉刷新可用
- [ ] 底部按钮含 `env(safe-area-inset-bottom)`，弹层最大高 80vh
- [ ] 主包 ≤ 2MB、总包 ≤ 20MB、分包 ≤ 10 个，无 `web-view` 承载主流程

**F. 跨端一致性（6 项）**

- [ ] 同一功能三端文案、金额格式、时间格式一致
- [ ] 同一语义的令牌在三端取到同一数值（按 4.25.7.3 抽样 8 项）
- [ ] 三端埋点事件名与参数完全一致
- [ ] 三端权限表现一致：无权限时入口不显示，后端返回 403
- [ ] 三端四态（空 / 加载 / 失败 / 无权限）齐备且样式符合本节
- [ ] 三端各 1 台真机走查主流程并录屏，记录写入 `docs/delivery/{域}/05-UIUX设计.md`

**验收执行方式**：由前端负责人组织，设计、测试、产品各 1 人参加；每项当场勾选并留下截图或命令输出；F 组任一项不通过，整个模块不得进入 UAT。

### 4.25.9 常见违规与排查

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 换品牌色后页面还是旧蓝 | 业务样式写死了十六进制色值 | `grep -rnE "#[0-9a-fA-F]{6}" frontend/*/src` | 改为 `var(--fl-color-*)` |
| 三端间距不一致 | 各端手写数值，未走令牌 | 对比 `tokens.json` 与三端产物 | 重新构建令牌，删除手写值 |
| 小程序标题被胶囊挡住 | 标题占满整宽 | 真机截图看右侧重叠 | 标题宽度扣除胶囊宽与右边距 |
| App 底部按钮被遮挡 | 未加底部安全区 | 全面屏机型复现 | `padding-bottom = 16 + 安全区` |
| 管理端表格看不到最后一列 | 未加横向滚动容器 | 1280px 宽度下复现 | 外层 `overflow-x: auto`，操作列 sticky |
| 官网首屏加载 5 秒以上 | Hero 图未压缩、未用 WebP | Network 面板看图片体积 | 压缩到 ≤ 200KB，按断点出 3 套图 |
| 列表滚动卡顿 | 对 `height` / `top` 做动画 | Performance 面板看 layout 次数 | 只动 `transform` / `opacity` |
| 深色模式文字看不清 | 硬编码颜色 | 切深色模式逐页看 | 改用语义色令牌并补深色值 |

### 4.25.10 参考来源

以下资料用于制定本节数值，**只参考方法与档位，不照搬任何一套体系的全部规则**；与本节冲突时以本节为准。

| 体系 | 参考内容 | 链接 |
| --- | --- | --- |
| Ant Design | 栅格（24 列、gutter）、布局（Header/Sider/Content） | `https://ant.design/components/grid-cn`、`https://ant.design/components/layout-cn` |
| Ant Design 设计规范 | 间距与排版节奏 | `https://ant.design/docs/spec/layout-cn` |
| TDesign | Layout 组件与页面骨架划分 | `https://tdesign.tencent.com/vue-next/components/layout` |
| TDesign 设计指南 | 色彩、字体、间距档位 | `https://tdesign.tencent.com/design/` |
| 飞书开放平台 | 中后台响应式布局与信息密度 | `https://open.feishu.cn/document/home/index` |
| Apple HIG | 布局、安全区、TabBar、触控热区 | `https://developer.apple.com/design/human-interface-guidelines/layout`、`https://developer.apple.com/design/human-interface-guidelines/tab-bars` |
| Material Design 3 | 自适应布局、间距与高度层级 | `https://m3.material.io/foundations/adaptive-design/overview` |
| Android 开发者 | edge-to-edge 与系统栏 insets | `https://developer.android.com/develop/ui/views/layout/edge-to-edge` |
| Android 设计指南 | 系统栏、导航、列表与详情页结构 | `https://developer.android.com/design` |
| 微信小程序设计指南 | 导航、tabBar、适配、可用性 | `https://developers.weixin.qq.com/miniprogram/design/` |
| 微信小程序 WXSS | rpx 换算规则 | `https://developers.weixin.qq.com/miniprogram/dev/framework/view/wxss.html` |
| 微信小程序路由 | 页面栈与跳转方式 | `https://developers.weixin.qq.com/miniprogram/dev/framework/app-service/route.html` |
| 微信小程序 app.json | tabBar、window、分包配置 | `https://developers.weixin.qq.com/miniprogram/dev/reference/configuration/app.html` |
| 微信胶囊接口 | `wx.getMenuButtonBoundingClientRect` | `https://developers.weixin.qq.com/miniprogram/dev/api/ui/menu/wx.getMenuButtonBoundingClientRect.html` |
| uni-app | `pages.json` 与多端配置差异 | `https://uniapp.dcloud.net.cn/collocation/pages.html` |

---

## 第 5 章 质量与运维

> 上线不是结束，是开始。本章给出上线后必须常驻运行的六套机制，每套都写明"具体做什么 → 一步一步怎么做 → 完成后检查什么 → 合格判定标准"。

### 5.1 全链路监控体系（指标 / 链路 / 日志三支柱）

**具体做什么**：让任何一个用户报障，都能在 5 分钟内回答三个问题——哪个服务出的、什么时候开始的、影响了多少租户。

**一步一步怎么做**：

1. 指标（Metrics）：每个服务暴露 `/actuator/prometheus`，统一打标签 `application`、`instance`、`tenant`、`endpoint`、`status`。

   ```yaml
   management:
     endpoints.web.exposure.include: health,info,prometheus
     metrics:
       tags: { application: ${spring.application.name} }
   ```

2. 必须采集的四类指标：

   | 类别 | 关键指标 | 用途 |
   | --- | --- | --- |
   | 流量 | QPS、活跃租户数、在线用户数 | 判断影响面 |
   | 延迟 | P50/P95/P99（按接口） | 判断卡不卡 |
   | 错误 | 5xx 比例、业务错误码分布 | 判断坏没坏 |
   | 资源 | CPU、内存、GC、连接池使用率、磁盘 | 判断容量 |

3. 链路（Tracing）：接入 OpenTelemetry，网关生成 `traceId` 并透传到所有下游；生产采样 10%，预发布 100%。
4. 日志（Logs）：统一 JSON 结构，字段固定 `timestamp/level/logger/traceId/requestId/tenantId/userId/message`（见 4.12）。
5. 三支柱关联：Grafana 面板上从错误率曲线点进去 → 看到对应 `traceId` → 跳到日志详情。
6. 建三张必备仪表盘：平台总览（全租户）、单域详情、单租户详情。
7. 建业务监控：登录成功率、核心单据创建量、支付成功率、审批平均时长——业务指标异常比技术指标更早暴露问题。

**完成后检查什么**

```bash
curl -s localhost:8081/actuator/prometheus | grep -c "http_server_requests"    # 期望 > 0
# 在 Grafana 用任意 traceId 检索，期望能看到完整调用链（网关 → 服务 → DB）
```

**合格判定标准**

- [ ] 所有服务在 Prometheus `Targets` 页面为 `UP`
- [ ] 每个对外接口都有 P95 延迟曲线
- [ ] 任一 `requestId` 能在日志平台串起完整链路
- [ ] 任一 `traceId` 能看到跨服务的调用耗时分解
- [ ] 三张仪表盘可用，且能按租户筛选

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 链路断开 | 下游未透传 `traceparent` | 看跨服务请求头 | 统一用 OTel 自动埋点 + 手动透传 |
| 指标无租户标签 | 未加 common tags | 看指标 label | 在 Micrometer 注册 common tags |
| 日志查不到 traceId | MDC 未设置 | 看日志字段 | 网关生成并写入 MDC |

---

### 5.2 告警触发规则（阈值 / 分级 / 通知 / 升级）

**具体做什么**：让"该叫人"的时候一定叫到人，且不半夜为无关紧要的事叫人。

**一步一步怎么做**：

1. 先定分级（与客户支持 SLA 对齐）：

   | 级别 | 定义 | 响应时限 | 通知渠道 |
   | --- | --- | --- | --- |
   | P1 | 全平台不可用、登录不了、支付失败、数据泄漏 | 5 分钟 | 电话 + 企微 + 短信 |
   | P2 | 单域不可用或核心功能异常、错误率 > 5% | 15 分钟 | 企微 + 短信 |
   | P3 | 非核心功能异常、性能劣化、单租户问题 | 1 小时 | 企微 |
   | P4 | 容量预警、证书将到期、慢查询增多 | 1 个工作日 | 邮件 |

2. 按下表配告警规则（`monitoring/prometheus/rules/*.yml`），阈值可按季度调整，调整需走 PR：

   | 告警名 | 表达式（PromQL 摘要） | 持续 | 级别 |
   | --- | --- | --- | --- |
   | `FL_GATEWAY_5XX_HIGH_P1` | `sum(rate(http_requests_total{status=~"5.."}[5m])) / sum(rate(http_requests_total[5m])) > 0.05` | 2m | P1 |
   | `FL_SERVICE_DOWN_P1` | `up{job=~"fl-.*"} == 0` | 1m | P1 |
   | `FL_API_P95_HIGH_P2` | `histogram_quantile(0.95, rate(http_server_requests_seconds_bucket[5m])) > {接口阈值}` | 5m | P2 |
   | `FL_DB_CONN_POOL_P2` | `hikaricp_connections_active / hikaricp_connections_max > 0.85` | 5m | P2 |
   | `FL_EVENT_LAG_P2` | `kafka_consumergroup_lag > 10000` | 10m | P2 |
   | `FL_LOGIN_FAIL_RATE_P2` | `sum(rate(auth_login_fail_total[5m])) / sum(rate(auth_login_total[5m])) > 0.3` | 5m | P2 |
   | `FL_DISK_USAGE_P3` | `node_filesystem_avail_bytes / node_filesystem_size_bytes < 0.15` | 15m | P3 |
   | `FL_CERT_EXPIRE_P4` | `probe_ssl_earliest_cert_expiry - time() < 30*86400` | 1h | P4 |

3. Alertmanager 路由：P1 用 `repeat_interval: 15m` 持续催；P2 30 分钟；P3/P4 每天一次。
4. 每条告警必须在 `ops/runbook/` 有同名文件，内容为「现象 / 影响 / 判断 / 处置步骤 / 验证 / 升级路径」。
5. 配置静默：计划内变更提前 30 分钟设静默，必须写明原因与结束时间。
6. 每月做一次"告警演练"：人为触发 P2 告警，验证 15 分钟内有人响应。

**完成后检查什么**

```bash
promtool check rules monitoring/prometheus/rules/*.yml       # 期望 SUCCESS
ls ops/runbook | wc -l                                       # 期望 ≥ 告警条数
```

**合格判定标准**

- [ ] 每条告警有级别、阈值、持续时间、Runbook、负责人
- [ ] P1 告警从触发到值班手机响 ≤ 60 秒
- [ ] 误报率 ≤ 10%（每周统计）
- [ ] 静默必须带原因与到期时间
- [ ] 告警演练每月一次且有记录

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 告警风暴 | 阈值太低或重复规则 | 看 Alertmanager 分组 | 合并规则、加分组的 `group_wait` |
| 收不到 P1 | 路由或电话号码错 | 看 Alertmanager 日志 | 修路由；每月核对联系人 |
| 告警恢复又触发 | 阈值在边界抖动 | 看指标曲线 | 加 `for` 持续时间与滞后阈值 |

---

### 5.3 服务扩容方案（垂直 / 水平 / 自动扩缩容）

**具体做什么**：在容量到顶之前把资源加上去，且加得对（加应用还是加数据库）。

**一步一步怎么做**：

1. 先算清单实例能力（压测得出，不是估算）：

   | 组件 | 规格 | 实测能力 | 扩展方式 |
   | --- | --- | --- | --- |
   | 业务服务（读多） | 4C8G | 800 QPS，P95 ≤ 100ms | 水平扩副本 |
   | 业务服务（写多） | 4C8G | 300 QPS，P95 ≤ 300ms | 水平扩副本 + 分库 |
   | 网关 | 4C8G | 5,000 QPS | 水平扩副本 |
   | PostgreSQL | 16C64G | 读 8,000 TPS / 写 2,000 TPS | 垂直升配 → 只读副本 → 分库 |
   | Redis | 8C16G | 80,000 ops/s | 集群分片 |

2. 定触发条件：CPU 持续 5 分钟 > 70% 或 P95 超过目标 1.2 倍或队列积压持续增长 → 扩容。
3. 配 HPA（水平自动扩缩容）：

   ```yaml
   apiVersion: autoscaling/v2
   kind: HorizontalPodAutoscaler
   metadata: { name: fl-pay, namespace: fl-prod }
   spec:
     scaleTargetRef: { apiVersion: apps/v1, kind: Deployment, name: fl-pay }
     minReplicas: 3
     maxReplicas: 20
     metrics:
       - type: Resource
         resource: { name: cpu, target: { type: Utilization, averageUtilization: 70 } }
   ```

4. 配 PDB（保证滚动发布时可用副本数）：

   ```yaml
   apiVersion: policy/v1
   kind: PodDisruptionBudget
   metadata: { name: fl-pay, namespace: fl-prod }
   spec: { minAvailable: 2, selector: { matchLabels: { app: fl-pay } } }
   ```

5. 垂直扩容（改规格）操作步骤：先扩副本 → 再滚动重启新规格 → 观察 10 分钟 → 缩回副本。
6. 数据库扩容顺序：加索引与优化 SQL → 加只读副本分流查询 → 升配 → 分库分表（最后手段）。
7. 扩容后必须验证：P95 回落、错误率回落、连接池未打满、无新告警。

**完成后检查什么**

```bash
kubectl -n fl-prod get hpa                     # 期望 TARGETS 在阈值内，REPLICAS 处于 min~max 之间且 10 分钟内无反复扩缩
kubectl -n fl-prod top pods                    # 期望无持续 > 80%
```

**合格判定标准**

- [ ] 扩容后 10 分钟内 P95 回落到目标值
- [ ] 扩容不引发雪崩（数据库连接数不超 70%）
- [ ] HPA 触发有记录，能解释"为什么扩"
- [ ] 缩容不会导致请求失败（PDB 生效）
- [ ] 每次扩容/缩容在变更记录中可查

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 加了副本仍慢 | 瓶颈在数据库 | 看 DB 连接与慢查询 | 优化 SQL / 加只读副本 |
| HPA 频繁抖动 | 阈值太敏感 | 看 HPA 事件 | 加稳定窗口与更大 `for` |
| 扩容后 502 | 就绪探针过早通过 | 看 Pod 事件 | 调整 `readinessProbe` 初始延迟 |
| 连接数打满 | 每副本连接池过大 | 算 `副本数 × pool size` | 降低单副本池大小或上连接池中间件 |

---

### 5.4 数据定期备份策略（频率 / 保留 / 恢复演练）

**具体做什么**：保证任何一次数据事故（误删、损坏、勒索）都能在承诺时间内恢复到指定时间点。

**一步一步怎么做**：

1. 定目标：核心业务库 `RPO ≤ 15 分钟`、`RTO ≤ 2 小时`；分析库 `RPO ≤ 24 小时`。
2. 定策略：

   | 对象 | 方式 | 频率 | 保留 | 存放 |
   | --- | --- | --- | --- | --- |
   | 业务库 | 全量 `pg_dump -Fc` | 每日 02:00 | 30 天 | 对象存储（跨可用区） |
   | 业务库 | WAL 归档 | 持续 | 7 天 | 对象存储 |
   | 对象存储附件 | 跨区域复制 | 实时 | 跟随源 | 另一区域 |
   | 审计日志 | 归档 + 哈希锚定 | 每日 | 180 天 | WORM 存储 |
   | 配置与密钥 | Secret 备份（加密） | 每次变更 | 永久 | 密钥管理服务 |

3. 备份脚本必须输出校验和，并校验可恢复性：

   ```bash
   ./scripts/backup/pg-backup.sh prod
   sha256sum -c .run/backup/prod-*.dump.sha256     # 期望 OK
   ```

4. 每月一次恢复演练（在独立环境，不碰生产）：

   ```bash
   ./scripts/backup/pg-restore.sh .run/backup/prod-{时间}.dump --target fl_restore_test
   psql "$TEST_DB_URL" -c "select count(*) from pay_payroll_batch;"   # 与生产同时间点比对
   ```

5. 演练记录写 `docs/compliance/12-备份恢复演练记录.md`：时间、备份文件、恢复耗时、数据一致性结论、参与人。
6. 备份失败必须告警（P2），并当天补跑。

**完成后检查什么**

- [ ] 每日备份成功并有校验和
- [ ] 备份文件在异地/跨可用区可读
- [ ] 恢复演练每月一次且记录在案
- [ ] 恢复耗时满足 RTO
- [ ] 备份文件加密，访问需审批

**合格判定标准**

- [ ] 连续 30 天备份成功率 100%
- [ ] 恢复演练数据一致性 100%（关键表行数与校验值一致）
- [ ] RTO 实测 ≤ 2 小时，RPO 实测 ≤ 15 分钟
- [ ] 备份访问有审计记录
- [ ] 恢复流程新人可按文档独立完成

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 备份失败 | 磁盘满或权限不足 | 看备份日志 | 清理空间；用只读账号 |
| 恢复后缺数据 | 只恢复了全量未回放 WAL | 看恢复步骤 | 补 WAL 回放到目标时间点 |
| 恢复很慢 | 单线程恢复 | 看恢复日志 | 用 `pg_restore -j 8` 并行 |
| 备份文件损坏 | 传输中断 | `pg_restore -l` 校验 | 重备份；开启校验和 |

---

### 5.5 版本迭代发布流程（灰度 / 蓝绿 / 回滚）

**具体做什么**：每周能稳定发一次版，且任何一次发布都能在 5 分钟内退回。

**一步一步怎么做**：

1. 固定发布列车：每周四合并冻结 → 周四晚预发布 → 周五上午生产（避开月末结账与节假日）。
2. 版本号与变更清单在发布前 1 天冻结，写入上线发布单（模板见 2.11）。
3. 选择发布策略：

   | 策略 | 适用 | 操作 | 回滚 |
   | --- | --- | --- | --- |
   | 灰度（默认） | 绝大多数场景 | 5% → 50% → 100%，每档 10 分钟 | `helm rollback` |
   | 蓝绿 | 数据库改动大、需秒级切换 | 部署新环境（绿）→ 全量验证 → 切流量 → 保留旧环境 24h | 切回旧环境 |
   | 滚动 | 无状态服务小版本 | `kubectl rollout` 逐 Pod 替换 | `kubectl rollout undo` |

4. 灰度操作：

   ```bash
   helm upgrade fl-hub deploy/helm/fenglin-cloud-hub -f values-prod.yaml \
     --set image.tag={版本} --set canary.weight=5 --namespace fl-prod
   kubectl -n fl-prod rollout status deploy/fl-gateway --timeout=300s
   ```

5. 每档观察 5 项指标（5xx ≤ 0.1%、P95 达标、登录成功率 ≥ 99.5%、事件积压 < 1000、DB 连接 < 70%）。
6. 回滚（3 条命令以内完成）：

   ```bash
   helm rollback fl-hub --namespace fl-prod
   # 或指定版本
   helm rollback fl-hub {修订号} --namespace fl-prod
   ```

7. 回滚后动作：15 分钟内出故障记录，2 小时内出初步结论，48 小时内出复盘。
8. 数据库迁移与代码发布分开：先发兼容迁移（可空/带默认值），再发代码，最后清理旧字段（下个版本）。

**完成后检查什么**

- [ ] 发布单、变更清单、回滚方案齐全且审批完成
- [ ] 灰度三档均有观察记录
- [ ] 回滚演练每季度至少一次
- [ ] 发布后 24 小时内无新增 P1/P2

**合格判定标准**

- [ ] 发布成功率 ≥ 95%（回滚次数 / 发布次数 ≤ 5%）
- [ ] 回滚耗时 ≤ 5 分钟
- [ ] 每次发布都有 CHANGELOG 与 tag
- [ ] 数据库迁移向后兼容（旧版本代码可运行）
- [ ] 发布窗口外无未审批发布

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 灰度流量切不过去 | 网关权重或选择器错 | 看网关配置与 Pod 标签 | 修正权重 |
| 回滚后仍异常 | 数据库已做不可逆变更 | 看迁移内容 | 恢复备份；迁移改为兼容式 |
| 发布后偶发 500 | 新旧版本共存期字段不兼容 | 看错误堆栈字段 | 迁移先兼容再发代码 |

---

### 5.6 客户问题响应处理机制（分级 / SLA / 升级）

**具体做什么**：客户报的问题有人接、有时限、有结论、有复盘。

**一步一步怎么做**：

1. 统一入口：客户支持系统（`support/`）提单，或客服代提；电话/群消息必须补录工单。
2. 分级标准：

   | 级别 | 判定 | 首次响应 | 解决时限 | 升级对象 |
   | --- | --- | --- | --- | --- |
   | P1 | 全平台不可用、无法登录、支付失败、数据泄漏 | 15 分钟 | 4 小时 | 技术负责人 + CTO |
   | P2 | 单域不可用、核心功能异常、性能严重劣化 | 1 小时 | 1 个工作日 | 域负责人 |
   | P3 | 非核心功能异常、单租户配置问题 | 4 小时 | 3 个工作日 | 模块 owner |
   | P4 | 使用咨询、优化建议、文档问题 | 1 个工作日 | 下个版本 | 产品 |

3. 处理流程：接单 → 10 分钟内确认级别并回复客户 → 收集 `requestId`/截图/复现步骤 → 定位 → 修复或给临时方案 → 客户确认 → 关闭并沉淀知识。
4. 超时升级：到 SLA 70% 提醒处理人；100% 升级主管；150% 升级技术负责人；P1 每 30 分钟同步一次进展。
5. 关闭要求：必须填写根因与解决方案，P1/P2 必须关联复盘记录。
6. 每周统计：工单量、分级分布、SLA 达成率、Top 3 问题类型，输出到周报。

**完成后检查什么**

- [ ] 每个工单有级别、责任人、SLA 计时
- [ ] P1 工单 15 分钟内有人响应（可查记录）
- [ ] 关闭时根因与方案必填
- [ ] 每周 SLA 统计已产出

**合格判定标准**

- [ ] P1 首次响应 ≤ 15 分钟，解决 ≤ 4 小时
- [ ] P2 首次响应 ≤ 1 小时，解决 ≤ 1 个工作日
- [ ] SLA 达成率 ≥ 95%
- [ ] 工单关闭率（7 天内）≥ 90%
- [ ] P1/P2 复盘 100% 完成

**常见问题排查**

| 现象 | 原因 | 排查步骤 | 解决 |
| --- | --- | --- | --- |
| 客户重复催单 | 无进展同步 | 看工单沟通记录 | P1 每 30 分钟同步 |
| 定位慢 | 缺 requestId 与环境信息 | 看工单字段 | 提单模板强制填写 |
| 同类问题反复出现 | 未沉淀知识 | 看知识库 | 关闭时强制沉淀 |

---

### 5.7 运维例行检查表（日 / 周 / 月 / 季）

| 周期 | 检查项 | 判定 |
| --- | --- | --- |
| 每日 | 备份成功、告警清零、错误率与 P95、事件积压、证书剩余天数 | 全部在阈值内 |
| 每周 | 容量趋势、慢查询 Top10、依赖漏洞、工单 SLA 统计 | 无新增高危；慢查询有优化计划 |
| 每月 | 恢复演练、告警演练、权限复核（离职/转岗）、成本核对 | 演练成功；权限无冗余 |
| 每季 | 压测基线、架构评审、密钥轮换、等保自查 | 性能不劣化 > 10%；密钥按期轮换 |

**合格判定标准**：每项检查有记录、有责任人、有结论；发现的问题进入缺陷或变更系统并跟踪闭环。

---
## 附录

### 附录 A 工具安装配置教程（汇总版）

#### A.1 基础环境（所有角色）

| 工具 | 版本要求 | 安装命令 | 验证命令与期望 |
| --- | --- | --- | --- |
| JDK | 21 | `brew install --cask temurin@21` / `apt install temurin-21-jdk` | `java -version` → 21.x |
| Maven | 3.9+ | `brew install maven` / `apt install maven` | `mvn -v` → 3.9.x + Java 21 |
| Node.js | 22 LTS | `nvm install 22 && nvm alias default 22` | `node -v` → v22.x |
| npm | 10+ | 随 Node 安装 | `npm -v` → 10.x |
| Git | 2.40+ | `brew install git` / `apt install git` | `git --version` → 2.40+ |
| Docker | 24+ | 官方桌面版 / `apt install docker.io` | `docker run --rm hello-world` 成功 |
| Docker Compose | v2 | 随 Docker 安装 | `docker compose version` → v2.x |
| psql | 16 | `brew install postgresql@16` / `apt install postgresql-client-16` | `psql --version` → 16.x |

#### A.2 Git 必配项

```bash
git config --global user.name "中文姓名"
git config --global user.email "公司邮箱"
git config --global core.autocrlf input
git config --global pull.rebase true
git config --global init.defaultBranch main
git config --global core.quotepath false       # 中文文件名正常显示
ssh-keygen -t ed25519 -C "公司邮箱"
cat ~/.ssh/id_ed25519.pub                      # 复制到代码平台
ssh -T git@github.com                          # 期望 successfully authenticated
```

#### A.3 Maven 镜像（国内加速）

`~/.m2/settings.xml` 中加入：

```xml
<settings>
  <mirrors>
    <mirror>
      <id>aliyun</id>
      <mirrorOf>central</mirrorOf>
      <url>https://maven.aliyun.com/repository/public</url>
    </mirror>
  </mirrors>
</settings>
```

#### A.4 npm 镜像

```bash
npm config set registry https://registry.npmmirror.com
npm config get registry          # 期望输出上述地址
```

#### A.5 IDE 插件清单

| IDE | 必装插件 | 用途 |
| --- | --- | --- |
| IntelliJ IDEA | Checkstyle-IDEA | 与 CI 同一套规范，本地即时提示 |
| IntelliJ IDEA | SonarLint | 静态缺陷即时提示 |
| VS Code | Vue - Official | Vue 3 语法与类型 |
| VS Code | ESLint + EditorConfig | 前端规范与缩进统一 |
| VS Code | Markdown All in One | 文档目录与预览 |
| 微信开发者工具 | — | 小程序真机调试与提审 |

#### A.6 常用诊断工具

| 工具 | 安装 | 用途 |
| --- | --- | --- |
| `jq` | `apt install jq` | 格式化 JSON，看接口返回 |
| `httpie` / `curl` | `apt install httpie curl` | 调接口 |
| `ngrok` | `https://ngrok.com/download` | 本地暴露回调地址 |
| `shellcheck` | `apt install shellcheck` | 脚本静态检查 |
| `k9s` | `brew install k9s` | K8s 集群命令行管理 |
| `k6` | `brew install k6` | 压测 |
| `trivy` | `https://trivy.dev/` | 镜像与依赖漏洞扫描 |
| `mkcert` | `brew install mkcert` | 本地受信证书 |

#### A.7 Windows 用户专项

1. 安装 WSL2：PowerShell 执行 `wsl --install`，重启后设置 Ubuntu 用户名与密码。
2. 所有开发命令在 WSL 终端执行；代码放在 WSL 文件系统（`\\wsl$\Ubuntu\home\...`），不要放 `/mnt/c`（IO 慢 5~10 倍）。
3. 限制 WSL 内存：`C:\Users\{用户}\.wslconfig` 写入：

   ```ini
   [wsl2]
   memory=12GB
   processors=6
   ```

4. Docker Desktop 开启 "Use WSL 2 based engine"。

---

#### A.8 Checkstyle 规则映射与配置（并入 Java 手册附录 A）

**规则映射（只列可自动检查的条款）**

| 条款 | 规则要点 | Checkstyle 检查项 | 级别 |
| --- | --- | --- | --- |
| 3.1.11 | 包名前缀 `com.fenglin.cloud`，段为小写英文 | `PackageName`（正则） | error |
| 3.1.11 | 层级取 12 个基础层 + 扩展层 `event` | 自定义规则 + 评审 | — |
| 3.1.13 | 类名、接口名大驼峰 | `TypeName` | error |
| 3.1.13 | 方法名小驼峰 | `MethodName` | error |
| 3.1.13 | 变量名、参数名小驼峰 | `LocalVariableName`、`MemberName`、`ParameterName` | error |
| 3.1.13 | 常量、枚举项全大写下划线 | `ConstantName` | error |
| 3.1.14 | 4 空格缩进、禁止 Tab | `Indentation`、`FileTabCharacter` | error |
| 3.1.14 | 单行 ≤ 120 字符 | `LineLength` | error |
| 3.1.14 | 方法之间、逻辑块之间空行 | `EmptyLineSeparator` | warning |
| 3.1.14 | 括号位置 | `LeftCurly`、`RightCurly`、`WhitespaceAround` | warning |
| 3.1.14 | import 分组顺序、禁止通配符、禁止未使用 | `CustomImportOrder`、`AvoidStarImport`、`UnusedImports` | error |
| 3.1.15 | 公共类、公共方法必须有 Javadoc | `MissingJavadocType`、`MissingJavadocMethod` | warning |
| 3.1.15 | `TODO/FIXME` 带负责人与日期 | `TodoComment`（正则） | warning |
| 3.1.16 | 禁止捕获通用异常、禁止吞异常 | `IllegalCatch`、`EmptyCatchBlock` | error |
| 3.1.16 | 日志禁止字符串拼接 | `RegexpSinglelineJava` | error |
| 3.1.17 | 禁止 `SELECT *` | `RegexpSingleline` | error |
| 3.7.7 | 禁止硬编码口令与密钥 | `RegexpSingleline` | error |
| 3.8.6 | 禁止静默豁免检查（`CHECKSTYLE:OFF`） | `RegexpSingleline` | warning |

**起始配置文件**（仓库根 `checkstyle.xml`，`config/checkstyle/checkstyle.xml` 引用同一份）

```xml
<?xml version="1.0"?>
<!DOCTYPE module PUBLIC
    "-//Checkstyle//DTD Checkstyle Configuration 1.3//EN"
    "https://checkstyle.org/dtds/configuration_1_3.dtd">
<module name="Checker">
  <property name="charset" value="UTF-8"/>
  <property name="severity" value="warning"/>

  <module name="FileTabCharacter"/>
  <module name="LineLength">
    <property name="max" value="120"/>
  </module>
  <module name="RegexpSingleline">
    <property name="format" value="(?i)select\s+\*"/>
    <property name="message" value="禁止 SELECT *，须显式列出字段（见 3.1.17）"/>
  </module>
  <module name="RegexpSingleline">
    <property name="format" value="CHECKSTYLE:OFF"/>
    <property name="message" value="禁止静默豁免检查，须走豁免流程并注明豁免单号"/>
  </module>

  <module name="TreeWalker">
    <module name="PackageName">
      <property name="format" value="^com\.fenglin\.cloud\.[a-z][a-z0-9]*(\.[a-z][a-z0-9]*)+$"/>
    </module>
    <module name="TypeName"/>
    <module name="MethodName"/>
    <module name="LocalVariableName"/>
    <module name="MemberName"/>
    <module name="ParameterName"/>
    <module name="ConstantName"/>
    <module name="AvoidStarImport"/>
    <module name="UnusedImports"/>
    <module name="CustomImportOrder">
      <property name="customImportOrderRules"
                value="STATIC###STANDARD_JAVA_PACKAGE###THIRD_PARTY_PACKAGE###SPECIAL_IMPORTS"/>
      <property name="standardPackageRegExp" value="^(java|javax)\."/>
      <property name="specialImportsRegExp" value="^com\.fenglin\."/>
      <property name="sortImportsInGroupAlphabetically" value="true"/>
    </module>
    <module name="Indentation">
      <property name="basicOffset" value="4"/>
      <property name="tabWidth" value="4"/>
    </module>
    <module name="EmptyLineSeparator"/>
    <module name="LeftCurly"/>
    <module name="RightCurly"/>
    <module name="MissingJavadocType"/>
    <module name="MissingJavadocMethod">
      <property name="scope" value="public"/>
    </module>
    <module name="TodoComment">
      <property name="format" value="TODO|FIXME"/>
      <property name="message" value="TODO/FIXME 须标注负责人与截止日期（见 3.1.15）"/>
    </module>
    <module name="IllegalCatch">
      <property name="illegalClassNames"
                value="java.lang.Exception, java.lang.Throwable, java.lang.RuntimeException"/>
    </module>
    <module name="EmptyCatchBlock"/>
    <module name="RegexpSinglelineJava">
      <property name="format" value="log\.(trace|debug|info|warn|error)\([^)]*\+"/>
      <property name="message" value="日志必须使用占位符，禁止字符串拼接（见 3.1.16）"/>
    </module>
  </module>
</module>
```

**在 Maven 中执行**（父工程 `pom.xml`）

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-checkstyle-plugin</artifactId>
  <version>3.3.1</version>
  <configuration>
    <configLocation>config/checkstyle/checkstyle.xml</configLocation>
    <encoding>UTF-8</encoding>
    <consoleOutput>true</consoleOutput>
    <failOnViolation>true</failOnViolation>
    <violationSeverity>warning</violationSeverity>
  </configuration>
  <executions>
    <execution>
      <phase>validate</phase>
      <goals><goal>check</goal></goals>
    </execution>
  </executions>
</plugin>
```

```bash
mvn checkstyle:check        # warning 级问题同样导致构建失败
```

**使用建议**

1. 规则文件随代码库版本管理，修改必须走评审，禁止本地私自放宽。
2. 存量模块可先用 `warning` 观察一轮，清理完立即切换为拦截，不得长期带病运行。
3. 无法自动检查的条款（分层、跨层调用、SQL 拼接、事务边界）由 Code Review 按 3.1.12、3.1.17 逐条核对。

#### A.9 IntelliJ IDEA 配置六步（并入 Java 手册附录 B）

| 步 | 动作 | 关键数值/路径 |
| --- | --- | --- |
| 1 | 统一编码与换行符 | `Settings → Editor → File Encodings` 三处设 `UTF-8`；`Code Style → Line separator` 设 `Unix (LF)` |
| 2 | 导入团队代码风格 | `Code Style → Scheme` 齿轮 → `Import Scheme → IntelliJ IDEA code style XML`，选 `IntelliJ-CodeStyle.xml`，确认 Scheme 已切换 |
| 3 | 核对缩进 | `Tabs and Indents`：`Tab size` 4、`Indent` 4、`Continuation indent` 8，取消 `Use tab character` |
| 4 | 核对行宽与括号 | `Wrapping and Braces`：`Hard wrap at` 120，勾选 `Ensure right margin is not exceeded` |
| 5 | 核对 import | `Imports`：`Class count to use import with '*'` 设为 999，`Import layout` 按 `java/javax → 第三方 → com.fenglin.*` 排列 |
| 6 | 装插件并验证 | 安装 `Checkstyle-IDEA` 与 `Save Actions`，加载 `config/checkstyle/checkstyle.xml`；改一行乱格式代码保存，应自动格式化且 Checkstyle 面板 0 error |

**常见问题排查**

| 现象 | 原因 | 解决 |
| --- | --- | --- |
| 保存后仍出现 Tab | 未取消 `Use tab character` 或未装 Save Actions | 重做第 3、6 步 |
| Checkstyle 面板报「规则版本不支持」 | 插件内置 Checkstyle 版本低于规则文件 | 在插件设置里把 Checkstyle 版本切到 10.x |
| 团队 Scheme 每次被重置 | 停留在 `Project` 方案 | 在 `Code Style` 顶部把 Scheme 切为团队方案并设为默认 |
| import 被自动合并成 `*` | `Class count to use import with '*'` 为 5 | 改为 999 |

### 附录 B 官方参考资源链接

#### B.1 平台与语言

| 资源 | 地址 |
| --- | --- |
| Java 21 API | `https://docs.oracle.com/en/java/javase/21/docs/api/` |
| Spring Boot 3.3 参考 | `https://docs.spring.io/spring-boot/docs/3.3.x/reference/html/` |
| Spring Cloud Gateway | `https://docs.spring.io/spring-cloud-gateway/reference/` |
| Flyway | `https://documentation.red-gate.com/flyway` |
| PostgreSQL 16 | `https://www.postgresql.org/docs/16/` |
| Vue 3 | `https://cn.vuejs.org/guide/` |
| Vite | `https://cn.vitejs.dev/guide/` |
| 阿里巴巴 Java 开发手册 | `https://github.com/alibaba/p3c` |

#### B.2 架构与标准

| 资源 | 地址 |
| --- | --- |
| 12-Factor App（中文） | `https://12factor.net/zh_cn/` |
| Google SRE Workbook | `https://sre.google/workbook/table-of-contents/` |
| OpenAPI 3.1 规范 | `https://spec.openapis.org/oas/v3.1.0` |
| Conventional Commits | `https://www.conventionalcommits.org/zh-hans/` |
| 语义化版本 | `https://semver.org/lang/zh-CN/` |
| Keep a Changelog | `https://keepachangelog.com/zh-CN/1.1.0/` |
| OWASP Top 10 | `https://owasp.org/www-project-top-ten/` |
| 等保 2.0（GB/T 22239-2019） | `https://www.tc260.org.cn/` |

#### B.3 三端设计规范

| 资源 | 地址 |
| --- | --- |
| 微信小程序设计指南 | `https://developers.weixin.qq.com/miniprogram/design/` |
| 微信小程序开发文档 | `https://developers.weixin.qq.com/miniprogram/dev/framework/` |
| 小程序审核规范 | `https://developers.weixin.qq.com/miniprogram/product/reject.html` |
| Apple HIG | `https://developer.apple.com/design/human-interface-guidelines/` |
| Material Design 3 | `https://m3.material.io/` |
| Android 开发者指南 | `https://developer.android.com/guide` |
| Flutter | `https://docs.flutter.dev/` |
| MDN Viewport | `https://developer.mozilla.org/zh-CN/docs/Web/HTML/Viewport_meta_tag` |
| Core Web Vitals | `https://web.dev/vitals/` |

#### B.4 运维与可观测

| 资源 | 地址 |
| --- | --- |
| Kubernetes 中文文档 | `https://kubernetes.io/zh-cn/docs/` |
| Helm | `https://helm.sh/zh/docs/` |
| Prometheus | `https://prometheus.io/docs/` |
| Grafana | `https://grafana.com/docs/` |
| OpenTelemetry | `https://opentelemetry.io/docs/` |
| Fluent Bit | `https://docs.fluentbit.io/manual` |
| GitHub Actions | `https://docs.github.com/zh/actions` |

#### B.5 支付与集成

| 资源 | 地址 |
| --- | --- |
| 微信支付 APIv3 | `https://pay.weixin.qq.com/docs/merchant/development/interface-rules/introduction.html` |
| 支付宝开放平台 | `https://opendocs.alipay.com/open` |
| 银联开放平台 | `https://open.unionpay.com/` |
| 阿里云短信 | `https://help.aliyun.com/product/44282.html` |
| MinIO | `https://min.io/docs/minio/linux/index.html` |
| e签宝 | `https://open.esign.cn/` |

---

### 附录 C 术语表（零基础速查）

| 术语 | 一句话解释 |
| --- | --- |
| SaaS | 软件即服务。客户不装软件，打开浏览器或小程序就能用，按周期付费 |
| PaaS / IaaS | 平台即服务 / 基础设施即服务。云上提供的运行环境 / 服务器与网络 |
| 租户（Tenant） | 一个独立签约的客户企业；A 公司的数据 B 公司一条都看不到 |
| 多租户 | 一套程序同时服务很多客户，但数据互相隔离 |
| 微服务 | 把大系统拆成多个小程序，每个只干一件事，可独立上线 |
| 中台 | 把每个业务都要用的能力（登录、权限、租户、审计）做一次，大家共用 |
| 业务域 | 一块业务（人力、财务、供应链等），有独立的库、服务与页面 |
| 契约（Contract） | 前后端、服务之间约定的"接口长什么样"，写成文件 |
| OpenAPI | 描述 HTTP 接口的标准格式（YAML），可生成文档与代码 |
| 事件（Event） | 一件事发生了就发一条消息通知别人，如"报销单已审批" |
| Outbox | 把要发的消息先写进数据库同一张表，再由后台投递，保证不丢 |
| 幂等 | 同一个操作重复执行多次，结果与执行一次相同 |
| RLS | 数据库行级安全，数据库自己按租户过滤，代码漏写也漏不出去 |
| Flyway | 数据库版本管理工具，按版本号顺序自动执行迁移脚本 |
| 迁移脚本 | 改表结构的 SQL 文件，命名 `V{版本}__{说明}.sql` |
| CI / CD | 持续集成 / 持续交付：提交后机器自动编译测试部署 |
| PR | Pull Request，把分支代码合并进主干的申请，必须人工评审 |
| 门禁（Gate） | 必须通过的检查点，不通过不许进入下一步 |
| 灰度 | 先让部分用户用新版本，没问题再放量到全部 |
| 蓝绿 | 同时跑新旧两套环境，验证后一次性切换流量 |
| 回滚 | 发现新版本坏了，退回上一个可用版本 |
| SLO / SLI | 服务等级目标 / 指标。如"99.9% 成功、P95 ≤ 200ms" |
| P95 / P99 | 100 个请求里最慢的 5 个 / 1 个的耗时 |
| QPS | 每秒请求数 |
| RPO / RTO | 可容忍的数据丢失时长 / 故障恢复所需时长 |
| 埋点 | 在页面或接口里记录用户行为，用于分析 |
| 脱敏 | 把敏感信息打码，如手机号显示 `138****8000` |
| RBAC | 基于角色的访问控制：用户→角色→权限点 |
| 三员分离 | 系统管理员、安全管理员、审计员由不同人担任，互相制约 |
| ULID | 一种可按时间排序的全局唯一 ID（26 位） |
| Runbook | 故障处置手册，写明"看到什么现象按什么步骤处理" |
| ADR | 架构决策记录，把"为什么这么选"写成短文存档 |
| 骨架屏 | 页面加载时先显示灰块占位，减少等待焦虑 |
| 安全区 | 全面屏手机底部/顶部不能被系统 UI 遮挡的区域 |
| 胶囊按钮 | 微信小程序右上角的"…"和"○"按钮 |
| 分包 | 小程序把低频页面拆成独立包，减小主包体积 |
| 冷启动 | 应用或页面第一次打开（无缓存）的启动过程 |

---

### 附录 D 手册使用检查总表（打印后贴在工位）

#### D.1 全流程检查总表（15 项）

| # | 检查项 | 何时 | 通过标准 | 已完成 |
| --- | --- | --- | --- | --- |
| 1 | 需求有验收标准与异常流程 | 开工前 | 每条可判定 | ☐ |
| 2 | 三端原型齐备并签字 | 开工前 | 走查记录在案 | ☐ |
| 3 | 契约已合并 | 写码前 | lint 0 error | ☐ |
| 4 | 迁移脚本版本号 = max+1 | 每次改表 | Flyway 启动成功 | ☐ |
| 5 | 本地三连自检 | 每次提 PR | 全绿 | ☐ |
| 6 | PR ≤ 400 行、模板 6 项齐全 | 每次提 PR | 评审可直接验证 | ☐ |
| 7 | 覆盖率 ≥ 80% | 每次 PR | jacoco 达标 | ☐ |
| 8 | 越权用例通过 | 每次 PR | 跨租户返回 404 | ☐ |
| 9 | 集成测试全绿 | 提测 | P0/P1 缺陷为 0 | ☐ |
| 10 | UAT 通过率 ≥ 98% 并签字 | 上线前 | 签字件归档 | ☐ |
| 11 | 预发布回归 + 回滚演练 | 上线前 | 报告归档 | ☐ |
| 12 | 备份完成、发布单审批 | 上线前 | 回执在手 | ☐ |
| 13 | 灰度三档观察满 10 分钟 | 上线 | 5 项指标达标 | ☐ |
| 14 | 上线后 2 小时观察 | 上线后 | 0 个 P0/P1 | ☐ |
| 15 | CHANGELOG 与 tag 已更新 | 上线后 | 三处版本一致 | ☐ |

#### D.2 Java 提交前自检 38 项（并入 Java 手册 V1.1 附录 C）

**使用方式**

1. 编码完成后先执行 `mvn -B checkstyle:check` 与 `mvn -B test`，两项通过再开始勾选。
2. 提交 PR 时把 B、C、D 三部分的勾选结果粘贴到 PR 描述；A 部分由作者自查，评审人抽查。
3. 评审人先按「一票否决清单」做否决判断，再逐条核对其余项。

开发者：＿＿＿＿＿＿＿＿　分支：＿＿＿＿＿＿＿＿＿＿　需求号：＿＿＿＿＿＿＿＿　提交日期：＿＿＿＿＿＿＿＿

**A 部分：基础规范（10 项）**

| # | 自检项 | 对应条款 | 通过 |
| --- | --- | --- | --- |
| 1 | 包名严格符合 `com.fenglin.cloud.{业务模块}.{子模块}.{层级}`，层级取 12 个基础层或扩展层 `event` | 3.1.11 | ☐ |
| 2 | 类、方法、变量命名均为完整英文，无拼音无缩写 | 3.1.13 | ☐ |
| 3 | 无 controller 直连 dao，返回对象按层固定 | 3.1.12 | ☐ |
| 4 | 代码已由 IDEA 自动格式化（4 空格、≤ 120 列、import 分组） | 3.1.14 | ☐ |
| 5 | 公共类与公共方法都有 Javadoc | 3.1.15 | ☐ |
| 6 | 无吞异常，`catch` 粒度精确 | 3.1.16 | ☐ |
| 7 | 日志用占位符，无明文敏感信息 | 3.1.16 | ☐ |
| 8 | 无 `SELECT *`，SQL 全参数绑定 | 3.1.17 | ☐ |
| 9 | 本地自测通过，功能正常 | 3.1.19 | ☐ |
| 10 | `mvn -B checkstyle:check` 无任何报错 | 附录 A.8 | ☐ |

**B 部分：SaaS 专项（13 项）**

| # | 自检项 | 对应条款 | 通过 |
| --- | --- | --- | --- |
| 11 | 本次涉及的每张业务表都有 `tenant_id`，联合索引以 `tenant_id` 打头 | 3.8.6 | ☐ |
| 12 | 新增/修改的查询、更新、删除语句都带 `tenant_id`，且取自上下文 | 3.8.6 | ☐ |
| 13 | 租户上下文只在过滤器写入，`finally` 已调用 `clear()` | 3.8.6 | ☐ |
| 14 | 异步任务、线程池、MQ 消费、定时任务已透传或显式设置上下文 | 3.8.6 | ☐ |
| 15 | 新增缓存 Key 带 `tenant:{tenantId}:` 前缀 | 3.8.6 | ☐ |
| 16 | 新增配置全部外置，代码中没有环境地址、账号、密钥 | 3.7.7 | ☐ |
| 17 | 未提交 `application-test/staging/prod.yml`、`.env`、证书与私钥 | 3.7.7 | ☐ |
| 18 | 写操作接口已声明 `@RequirePermission`，权限点已在权限清单登记 | 3.9.6 | ☐ |
| 19 | 数据范围由服务端计算，未使用前端传入的 `dataScope`、`tenantId` | 3.9.6 | ☐ |
| 20 | 按主键的详情/修改/删除/下载接口已校验租户与资源归属 | 3.9.6 | ☐ |
| 21 | 导出、导入、批量操作已做权限与归属校验并记录审计日志 | 3.9.6 | ☐ |
| 22 | 新增敏感字段已加密存储、VO 已脱敏、日志已掩码 | 3.9.6 | ☐ |
| 23 | 生产禁用能力（Swagger、全量 SQL 日志、全端点 Actuator）未被默认开启 | 3.7.7 | ☐ |

**C 部分：质量与安全（7 项）**

| # | 自检项 | 对应条款 | 通过 |
| --- | --- | --- | --- |
| 24 | 新增逻辑有单测，整体行覆盖 ≥ 70%，核心域 ≥ 80% | 2.7 | ☐ |
| 25 | 无 `@Disabled` 跳过且未注明原因的用例 | 2.7 | ☐ |
| 26 | 无新增 CVSS ≥ 7 的依赖漏洞，无法升级的已登记例外 | 3.7 | ☐ |
| 27 | 事务边界在 service 方法内，未包裹远程调用，写操作已评估幂等 | 3.1.17 | ☐ |
| 28 | 关键链路日志带 `requestId`，无手机号、身份证、口令明文 | 3.1.16 | ☐ |
| 29 | 新增接口已补接口文档、错误码，并说明是否涉及租户与权限 | 3.5 | ☐ |
| 30 | 涉及数据变更的 DDL/DML 已提交评审，生产执行前已备份 | 3.6.4 | ☐ |

**D 部分：提交与协作（8 项）**

| # | 自检项 | 对应条款 | 通过 |
| --- | --- | --- | --- |
| 31 | 分支命名符合 `feature`/`bugfix`/`hotfix`/`release` 前缀 + 需求号 + 短描述 | 3.3 | ☐ |
| 32 | 提交信息符合 `type(scope): 说明 #需求号`，且关联需求 | 3.2 | ☐ |
| 33 | 未使用 `git commit --no-verify` 跳过本地钩子 | 3.2 | ☐ |
| 34 | PR 描述含变更说明、影响范围（租户/权限/审计/配置）、自测记录 | 3.4.1 | ☐ |
| 35 | 单次 PR 有效代码 ≤ 400 行，超出已拆分 | 3.4.1 | ☐ |
| 36 | 涉及租户、权限、审计、密钥的变更已指定 2 名评审人 | 3.4.2 | ☐ |
| 37 | `mvn -B checkstyle:check` 与全部单测本地通过 | 附录 A.8 | ☐ |
| 38 | 无未登记的 `@SuppressWarnings`、`CHECKSTYLE:OFF`、`@SuppressFBWarnings` | 3.4.2 | ☐ |

**一票否决清单（任一成立直接不通过，不接受「后续补」）**

| # | 否决项 | 对应条款 |
| --- | --- | --- |
| 1 | 业务查询、更新、删除缺少租户条件 | 3.8.6 |
| 2 | 写接口无权限校验，或按主键操作未校验资源归属 | 3.9.6 |
| 3 | 密码、密钥、敏感数据以明文出现在代码、配置、日志或返回体 | 3.7.7 / 3.9.6 |
| 4 | 吞异常，或捕获通用 `Exception` 后不做处理 | 3.1.16 |
| 5 | 未经评审的 DDL/DML 直接在生产执行 | 3.6.4 |
| 6 | 绕过门禁（`--no-verify`、临时关闭保护分支、删除检查项） | 3.3 / 3.4 |
| 7 | 核心业务逻辑无单测，或测试未执行、被批量跳过 | 2.7 |
| 8 | 环境配置、证书、私钥文件被提交进仓库 | 3.7.7 |

**签署**

自检人签字：＿＿＿＿＿＿　Reviewer 1：＿＿＿＿＿＿　Reviewer 2：＿＿＿＿＿＿　豁免单号（如有）：＿＿＿＿＿＿　日期：＿＿＿＿＿＿

---

**手册维护**：本手册由平台架构组维护，任何修改必须提 PR 并经技术委员会评审；每季度复核一次，与实际工程结构、技术栈版本对齐。

