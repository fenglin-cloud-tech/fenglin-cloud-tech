# ADR-P1-001：Flyway 统一管理数据库迁移，新增 postgres profile

- 状态：已采纳（P1）
- 日期：2026-12-17
- 相关：平台架构师、后端

## 背景

P0 通过 `schema.sql` / `data.sql` 在 H2 启动时初始化，PostgreSQL 由 `infra/database/postgres/init.sql` 手工建表。两种路径各写一份 DDL，版本升级不可控，也无法审计变更（README 缺口 #9）。P1 要求底座可承载多业务域并支持私有化升级。

## 决策

1. 每个服务使用 Flyway 管理自身库：`db/migration/V*__*.sql`。
2. H2（本地/测试）与 PostgreSQL 共用同一份可移植迁移；PostgreSQL 专属对象（RLS 策略）放 `db/postgresql/V100__rls.sql`，仅在 `postgres` profile 追加为 Flyway location。
3. 删除 `schema.sql` / `data.sql`，`spring.sql.init.mode=never`；种子数据作为版本化迁移 `V2__seed.sql`。
4. `infra/database/postgres/init.sql` 只创建数据库，不再建表；Docker Compose 服务改用 `SPRING_PROFILES_ACTIVE=postgres`。
5. 本地开发与 `mvn test` 继续使用 H2（PostgreSQL 兼容模式），保证零外部依赖。

## 影响

- 优点：单一 DDL 来源、迁移可审计可回滚（按版本补齐）、私有化升级可预期。
- 约束：迁移脚本必须保持 H2/PostgreSQL 双兼容；PostgreSQL 专属语法必须放 `db/postgresql`。
- 注意：复用旧 `pgdata` 卷时需 `docker compose down -v`，否则会与旧手工建表冲突。

## 备选方案

- Liquibase：XML/YAML 描述能力更强，但团队已有 SQL 资产，Flyway 更直接。
- 仅 PostgreSQL 使用 Flyway、H2 保留 `schema.sql`：仍需维护两份 DDL，放弃。

## 退出条件

当出现跨库逻辑迁移（数据回填、在线变更）需求时，引入 Flyway callback 或独立迁移作业，并补充回滚演练。
