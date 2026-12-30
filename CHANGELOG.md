# 变更记录（CHANGELOG）

本文件记录丰麟云枢（Fenglin Cloud Hub）仓库的结构性变更与对外可见变更。
格式参考 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号跟随根 `pom.xml` 的 `version`。

## [Unreleased]

### 变更（结构迁移，refactor/handbook-structure）

- 工程目录按《丰麟云创 SaaS 全生命周期标准化开发执行手册》第 1 章归位：
  - `backend/platform/*` → `backend/platform/*`（12 个中台模块）
  - `backend/domains/*` → `backend/domains/*`（16 个业务域模块）
  - `frontend/*` → `frontend/admin`、`frontend/workbench`、`frontend/apps/*`（19 个前端产物 + 共享目录）
  - `deploy/` 保留部署编排；新增 `infra/`（数据库初始化、基础镜像、K8s/Helm 资源清单）
  - `scripts/` 按 dev / ci / db / ops / security / perf / compliance 职责拆分；新增 `config/` 承载非密配置基线
- 根目录补齐 `.gitattributes`、`.editorconfig`、`CHANGELOG.md`、`CONTRIBUTING.md`、`TROUBLESHOOTING.md`，增强 `.gitignore`
- 11 份 `P*-REPORT.md` 归入 `docs/reports/`
- 新增 `sdk/`、`integrations/`、`packages/`、`monitoring/`、`logging/`、`security/`、`tenant/`、`payment/`、`support/`、`analytics/`、`statistics/` 顶层目录（本版本仅含边界说明，不含实现）
- 迁移映射见 `docs/refactor/migration-map.md`，迁移结果见 `docs/refactor/migration-report.md`

### 变更（Java 包名统一）

- 按 `com.fenglin.cloud.业务模块.子模块.层级` 规则盘点全仓 1189 个 Java 文件：无历史前缀遗留，包声明与目录 100% 一致
- `backend/platform/eventbus` 包名 `com.fenglin.cloud.event` 对齐为 `com.fenglin.cloud.eventbus`，同步自动装配 `AutoConfiguration.imports` 与日志级别文档
- 未改动 HTTP 接口路径、数据库 schema 与业务逻辑

### 不兼容变更

- 构建入口路径变化：Maven 模块由 `backend/platform/*`、`backend/domains/*` 变为 `backend/platform/*`、`backend/domains/*`；npm workspaces 由 `frontend/*` 变为 `frontend/**`
- 引用 `com.fenglin.cloud.event.*` 的外部代码需改为 `com.fenglin.cloud.eventbus.*`（仓库内已全部同步）
- 历史阶段报告（`docs/reports/**`）与历史补丁（`p*-integration/**`）保留原始路径，不作为当前路径依据

## [0.1.0] - 基线

- 基线为 `main` 分支 P1 平台底座至 P36 制造域两单元的交付状态，详见 `README.md` 与 `docs/delivery/`。
