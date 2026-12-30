-- 丰麟云枢：本地 Docker Compose 数据库初始化
-- 仅创建独立数据库；表结构、索引、RLS 策略与种子数据由各服务 Flyway 迁移管理
-- （backend/platform/*/src/main/resources/db/migration）。
-- 注意：若复用了旧的 pgdata 卷，请先 `docker compose down -v` 再启动。

CREATE DATABASE fl_iam;
CREATE DATABASE fl_tenant;
CREATE DATABASE fl_billing;
CREATE DATABASE fl_audit;
CREATE DATABASE fl_expense;
CREATE DATABASE fl_workbench;
CREATE DATABASE fl_hcm;
CREATE DATABASE fl_fin;
CREATE DATABASE fl_eam;
CREATE DATABASE fl_grc;
CREATE DATABASE fl_pay;
CREATE DATABASE fl_oac;
CREATE DATABASE fl_scm;
CREATE DATABASE fl_crm;
CREATE DATABASE fl_pm;
CREATE DATABASE fl_bi;
CREATE DATABASE fl_mom;
CREATE DATABASE fl_ai;
CREATE DATABASE fl_suite;
CREATE DATABASE fl_mid_integration;
CREATE DATABASE fl_mid_search;
CREATE DATABASE fl_cln;
CREATE DATABASE fl_edu;
