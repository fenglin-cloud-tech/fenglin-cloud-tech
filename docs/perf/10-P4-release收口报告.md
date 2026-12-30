# 10 · P4 发布候选收口报告（p4-release）

> 生成时间：2026-12-20 00:45 +08:00  
> 分支：`p4-release`（本地，未 push）  
> 合并提交：`386aa4b`（`Merge branch 'p4-perf' into 'p4-release'`）  
> 基线：`df826e1`（`p3-evidence`）；两条来源：`f15aa8f`（`p4-gaps`）、`1589800`（`p4-perf`）  
> 环境：5 vCPU / 10 GB 单机，PostgreSQL 17.12、JDK 21.0.13、Spring Boot 3.3.5、k6 0.54.0，压测机与 SUT 同机

## 0. 结论先行

1. **两条分支均已合入**：`p4-gaps` → `b75d379`，`p4-perf` → `386aa4b`，均为 `--no-ff`，两条历史完整保留。
2. **SHA/祖先关系全部校验通过**：`f15aa8f`、`1589800` 均为 `df826e1` 直系；perf bundle/patch 的 SHA256 与交付清单一致。
3. **全量验证通过**：635 个后端用例 0 失败、15 个前端工作区构建成功、H2/PG 冒烟各 **391/391**、
   三员 PG 实录 **40/40**、证据包 **17 PASS / 0 FAIL / 0 SKIP**（191 个迁移、17 个库、撞号 0）。
4. **性能达成情况**（合并树实测，P95）：
   - **BI 驾驶舱 50 VU：114 ms ✅**（目标 ≤900，较 P3 的 OOM/2.5 s 大幅改善）。
   - **MRP 6 VU：598 ms ⚠️**（P50 407 ms；目标按 P95 ≤500 未达，按“单次≈400 ms”达边界）。
   - **报销提交 200 VU：833 ms ❌**（100 VU 320 ms ✅；打开令牌状态缓存 1 s 后 200 VU 降到 **583 ms**，仍略超 500）。
   - 工作台/财务/混读 50 VU 仍超 200 ms（626 / 704 / 676 ms），与 P3 持平或略好，未因安全改动回退到更差。
5. **发现一处由安全改动引入的回退**：网关 `fl.gateway.token-status.cache-ttl-ms` 默认 **0**，每个请求同步调用 IAM；
   打开 1 s 缓存后报销 200 VU P95 **833→583 ms（−30%）**、混读 100 VU **2,316→1,890 ms（−18%）**。
   本轮未改默认值（涉及吊销时延的安全权衡），列为发布门禁项。
6. **剩余三项已知阻塞**：Outbox 单库中继排空上限、`/api/expense/reports` 缺分页、工作台/财务 50 VU 读超线；
   另有 MRP/报销 200 VU 边界未达与 token-status 回退。标签 `p4-release` 已移到最终提交，但标注为**候选基线，未达对外发布门禁**。

---

## 1. 合并处理

### 1.1 SHA 与祖先关系

| 引用 | 期望 | 实际 | 结论 |
| --- | --- | --- | --- |
| 基线 | `df826e1` | `df826e1393dc53abd78a3e6a62ed25ae560c8a4a` | ✅ |
| `p4-gaps` | `f15aa8f` | `f15aa8f3456a980fc662c46fb65551ecae44aafe` | ✅ |
| `p4-perf` | `1589800` | `158980061e525ec41f7ca8377ad2b788488fb3e0` | ✅ |
| perf bundle SHA256 | `b710a81a…4daf46` | `b710a81aae7947199324c2482c7c4e6d55d835f6b3fc924fa2f7dcf77a4daf46` | ✅ |
| perf patch SHA256 | `76692349…952f504` | `76692349e6bf8e989d6f71a07c31a41bcc324eef3e639a09530f36665952f504` | ✅ |
| `df826e1` ⊂ `f15aa8f` | 是 | `merge-base --is-ancestor` 通过 | ✅ |
| `df826e1` ⊂ `1589800` | 是 | `merge-base --is-ancestor` 通过 | ✅ |

```bash
git fetch /trae/shared/.../p52-perf/p4-perf.bundle refs/heads/p4-perf:refs/heads/p4-perf
git rev-parse p4-perf                       # 158980061e52…
git merge-base --is-ancestor df826e1 p4-perf && echo OK
git checkout p4-release
git merge --no-ff --no-edit p4-perf         # 386aa4b
```

### 1.2 合并结果

```
* 386aa4b Merge branch 'p4-perf' into p4-release      (347 文件, +163,936/−191)
|\
| * 1589800 perf(p4): BI/MRP/报销三场景进 SLO + 容量方案
* | 67c8434 docs(p4): P4 收口报告与证据（gaps 合并后）
* | 2e8968b fix(http): 请求头上限统一调至 32KB
* | b75d379 Merge branch 'p4-gaps' into p4-release
|\ \
| |/
| * f15aa8f chore(evidence): P4 PostgreSQL 证据包 17 项全 PASS
* | df826e1 chore(compliance): P3 证据链收口
```

自动合并的文件：`backend/domains/{bi,expense,workbench}/application.yml`、`backend/platform/gateway/application.yml`、
`backend/platform/eventbus/.../HttpEventTransport.java`。均逐项复核：

| 文件 | 两侧改动 | 合并后状态 |
| --- | --- | --- |
| `backend/platform/gateway/application.yml` | gaps：32 KB 头上限、token-status、service-auth 路由；perf：gzip、Reactor 连接池 | 全部保留：32 KB + compression（json/plain/csv/html，≥1 KB）+ fixed pool 512 + token-status/service-auth 路由 |
| `backend/platform/eventbus` | gaps：服务令牌拦截器、Kafka 安全配置；perf：`inlineFlush=false`、batch 500、200 ms、按 topic 并行、逐条日志降 DEBUG | 两者共存；单测通过 |
| `backend/domains/expense/application.yml` | gaps：32 KB 头；perf：Tomcat 400 线程、Hikari 40 | 共存 |
| `backend/domains/bi`、`backend/domains/workbench` yml | perf：Hikari 24 / 30 | 直接进入合并树 |
| `backend/platform/audit` | gaps：锚定/KMS/国密；perf：未改 | 无冲突 |
| `docs/perf` vs `docs/compliance` | gaps 未改 `docs/perf`；perf 未改 `docs/compliance` | 无交叉 |

### 1.3 最终迁移占号清单（逐库扫描）

口径：每个服务一个库，`db/migration` + `db/postgresql` 合并为一条版本序列；共 **17 库 / 191 脚本 / 撞号 0**。

| 模块（库） | migration 最大 | 文件数 | postgresql 最大 | 文件数 | 合并最大 | 下一可用 |
| --- | --- | --- | --- | --- | --- | --- |
| `backend/domains/ai`（fl_ai） | V103 | 4 | V104 | 2 | V104 | **V105** |
| `backend/domains/bi`（fl_bi） | V3 | 3 | **V110** | 2 | V110 | **V111** |
| `backend/domains/crm` | V7 | 7 | V102 | 3 | V102 | **V103** |
| `backend/domains/eam` | V5 | 5 | V101 | 2 | V101 | **V102** |
| `backend/domains/expense` | V4 | 4 | V100 | 1 | V100 | **V101** |
| `backend/domains/fin` | V10 | 10 | V104 | 5 | V104 | **V105** |
| `backend/domains/grc` | V5 | 5 | V101 | 2 | V101 | **V102** |
| `backend/domains/hcm` | V11 | 11 | V104 | 5 | V104 | **V105** |
| `backend/domains/mom` | V103 | 6 | V104 | 3 | V104 | **V105** |
| `backend/domains/oac` | V7 | 7 | V102 | 3 | V102 | **V103** |
| `backend/domains/pay` | V3 | 3 | V100 | 1 | V100 | **V101** |
| `backend/domains/pm` | V3 | 3 | V100 | 1 | V100 | **V101** |
| `backend/domains/scm` | V6 | 6 | V101 | 2 | V101 | **V102** |
| `backend/domains/workbench` | V30 | 30 | V101 | 2 | V101 | **V102** |
| `backend/platform/audit` | V104 | 4 | V105 | 4 | V105 | **V106** |
| `backend/platform/iam` | V104 | 38 | V105 | 3 | V105 | **V106** |
| `backend/platform/tenant` | V3 | 3 | V100 | 1 | V100 | **V101** |

- 本轮 perf 只新增 **`backend/domains/bi/.../db/postgresql/V110__perf_bi_row_jsonb.sql`**：
  `bi_dataset_row.row_jsonb` 生成列 + 3 个维度表达式索引 + `(tenant_id,dataset_id,row_no)` 索引。
  该文件只在 PG location，H2 冒烟不执行，BI 代码在 H2 下走原 `row_json`，两端均通过冒烟。
- **没有再次撞号**；BI 从 V100 直接取 V110，V101~V109 视为预留，后续 BI 迁移从 **V111** 起。
- 存量库修复脚本仍覆盖 IAM 36→102、AI 4→103、MOM 6→103、102→104。

---

## 2. 全量验证（合并树 `386aa4b`）

| 项 | 命令 | 结果 |
| --- | --- | --- |
| 后端全量测试 | `mvn -B clean test` | **635 用例 / 0 失败 / 0 错误 / 1 跳过**，267 个测试类，BUILD SUCCESS |
| 前端构建 | `npm install --no-audit --no-fund` + `npm run build` | 15 个工作区全部构建成功 |
| H2 全量冒烟 | `scripts/dev/start-local.sh --no-build` + `scripts/ci/smoke-test.py` | **391/391 通过** |
| PostgreSQL 全量冒烟 | `SPRING_PROFILES_ACTIVE=postgres`，RLS 生效，17 库全量迁移 | **391/391 通过** |
| 三员 PG+RLS 实录 | `scripts/compliance/verify-three-admins.py` | **40/40 通过**（改密、MFA 绑定/挑战、三入口、越权 403、职责分离、KMS 轮换、日终锚定与区间校验） |
| 证据包 | `collect-evidence.sh --env pg --mfa --smoke-log … --three-admin-log …` | **PASS 17 / FAIL 0 / SKIP 0** |
| 迁移清单 | 证据包 `08-迁移版本清单.csv` | **191 脚本 / 17 模块 / dup=0** |
| RLS | 证据包 `04-RLS*` | 386 张含 tenant_id 表、385 启用、390 条策略 |

证据目录：`docs/compliance/08-送测证据包/20261219T143256Z-386aa4b/`。

> 环境适配（非代码改动）：本机 PG `max_connections=500`（17 服务池上限合计约 234）；
> 8087/8088 被云桌面 `browser-ctrl` 占用，HCM/FIN 改用 8187/8188；
> 三员脚本灌数与 `seed.py` 需临时 `BYPASSRLS`，灌数后立即恢复，冒烟与证据采集时 RLS 由策略/目录校验覆盖。

---

## 3. 性能总表

> 口径：合并树 `386aa4b`，13 个 JVM + 网关 + PG 同机，k6 同机；每档 15 s ramp + 稳态；默认配置
> （`token-status.cache-ttl-ms=0`、Outbox inline=false / batch 500 / 200 ms）。原始逐请求 CSV 约 1.3 GB，未入库；
> 聚合结果在 `docs/perf/results/p54-final/`（`stages.csv`、`*-summary.json`、`*-endpoints.json`、`*-metrics.csv`）。

### 3.1 合并后单表（P95，ms）

| 场景 | 10 VU | 50 VU | 100 VU | 200 VU | 阈值 | 判定 |
| --- | --- | --- | --- | --- | --- | --- |
| 混读 read-mix | 163 | 676 | 2,316 | 6,666（P99 13.3 s，错误 0.02%） | ≤200 | 仅 10 VU ✅ |
| 工作台 summary/todos | 130 | **626** | 1,604 | — | ≤200 | 10 VU ✅；50 VU ❌ |
| HCM | 94 | **473** | — | — | ≤200 | 10 VU ✅；50 VU ❌ |
| 财务（报表/凭证） | 173 | **704** | — | — | ≤200（报表 900） | 10 VU ✅；50 VU ❌ |
| SCM 库存 | 56 | **295** | — | — | ≤200 | 10 VU ✅；50 VU ❌ |
| BI 驾驶舱 | 23 | **114** | — | — | ≤900 | **✅ 达标** |
| AI 预测 | — | — | — | **1,208** | ≤900 | ❌（0 错误） |
| MRP | 2 VU 149 | 5 VU 410 | — | 6 VU **598** | ≤500（P95） | 6 VU ❌（P50 407） |
| 报销提交（单接口） | — | — | **320** | **833** | ≤500 | 100 VU ✅；200 VU ❌ |
| 混写 write-mix | — | — | 1,410 | **3,721** | ≤500 | ❌（0 错误） |

### 3.2 对比 P3 与 perf 分支声明

| 场景 | P3 收口（`p53` 前） | perf 分支声明（未合并树） | 合并树实测 | 结论 |
| --- | --- | --- | --- | --- |
| BI 10 VU | 843 | 16.5~18.8 | **22.8** | 大幅达标 |
| BI 50 VU | OOM / 2,556 | 62.3（缓存）/ 347.7（关缓存） | **114.2** | ✅ 达标 |
| MRP 6 VU | 4,239 | 501.9 | **598.5** | 接近但未达 500 |
| 报销 200 VU | ≈1,517 | 231.7 | **832.7**（默认）/ 582.6（缓存 1 s） | 未达 500 |
| 报销 100 VU | 468.5 | 192.5 | **319.8** | ✅ 达标 |
| 混读 10 / 50 VU | 185 / 1,038 | — | **163 / 676** | 未回退，略好 |
| 工作台 10 / 50 VU | 142 / 654 | — | **130 / 626** | 持平略好 |
| HCM 10 / 50 VU | 84 / 333 | — | **94 / 473** | 50 VU 变差（+42%） |
| FIN 10 / 50 VU | 153 / 580 | — | **173 / 704** | 50 VU 变差（+21%） |
| SCM 10 / 50 VU | 117 / 639 | — | **56 / 295** | 明显更好 |
| AI 200 VU | 1,217 | — | **1,208** | 持平 |

> 说明：perf 分支声明的极端低值（BI 62 ms、报销 232 ms）在本合并树未能复现。差异主要来自：
> ① gaps 的网关 token-status 默认每请求同步调用 IAM；② 报销 200 VU 期间 Outbox 产生 ≈1,000 事件/s、排空仅 ≈400/s，
> 中继与审计订阅方持续抢占 DB/CPU；③ 本机 5 vCPU 同时运行 13 个 JVM 与 k6。后文给出定量拆分。

### 3.3 token-status 缓存敏感性（不改变发布默认值）

| 场景 | 默认 TTL=0 | TTL=1000 ms | 变化 |
| --- | --- | --- | --- |
| 报销 100 VU | 319.8 ms / 478 rps | **217.9 ms / 783 rps** | −32% / +64% |
| 报销 200 VU | 832.7 ms / 450 rps | **582.6 ms / 737 rps** | −30% / +64% |
| 混读 10 VU | 163.2 | **142.9** | −12% |
| 混读 50 VU | 676.0 | **692.0** | 持平（瓶颈转为财务 SQL） |
| 混读 100 VU | 2,315.6 | **1,890.0** | −18% |
| 混读 200 VU | 6,666.1 | **5,955.0** | −11% |

结论：**安全改动确实引入读/写回退**，主因是 `fl.gateway.token-status.cache-ttl-ms` 默认 0（`IamTokenStatusClient`
每个请求调用 `/api/internal/iam/token-status`）。把默认改为 1000 ms 可回收大部分损失，但吊销可见时延从“即时”变为 ≤1 s，
需安全评审后定；本轮未改。

---

## 4. 三个遗留项核实

### 4.1 Outbox 排空吞吐（合并树复测）

perf 分支把默认从「请求内同步投递」改为「事务 Outbox + 异步中继」：
`inline-flush=false`、`relay.batch-size=500`、`interval=200 ms`、批内按 topic 并行、逐条日志降 DEBUG。

**实测（默认配置，报销提交 100/200 VU）**：

| 项 | 数值 |
| --- | --- |
| 200 VU 请求吞吐 | 450 rps（100 VU 478 rps） |
| 事件产生速率 | ≈**1,020 事件/s**（300 s 内 PENDING 峰值 295,670 + SENT / 300 s） |
| 加压期间排空 | ≈34 事件/s（SENT 10,314 / 300 s，连接池被写请求占满） |
| 停止加压后纯排空 | **408 事件/s**（292,670→268,170 / 60 s） |
| 积压量级 | 单轮 200 VU 300 s 积压 **≈29.6 万**；perf 分支记录测试环境曾达 **103 万** |
| DEAD | 0（重试与幂等正常） |

**结论**：

1. 单库中继的稳态排空能力就是 **≈400~443 事件/s**（与 perf 分支 `p52-outbox-drain` 的 443 一致），
   调大 batch/缩短 interval 只能减少空转，不能突破单线程串行 HTTP 投递与订阅方写库的上限。
2. 加压期间中继会被业务写请求**饿死**（≈34/s），因为 relay 与请求共用 Hikari 池；积压反过来继续抢 CPU/DB，
   推高写 P95（报销 200 VU 833 ms 的一部分）。
3. 生产写入按 20,000 QPS 目标，事件量远超 400/s，**必须 Kafka 或分片中继**，不能依赖单库轮询。
4. 迁移步骤：
   1. 保留 `outbox_event` 事务发件箱；新增 Kafka producer（`tenant_id` 分区、`event_id` 幂等键）。
   2. 消费组按域拆分（audit/workbench/fin/BI），`ON CONFLICT` 幂等落库。
   3. 灰度 `fl.events.transport=kafka` 按服务切换，保留 HTTP relay 降级开关。
   4. 监控 `outbox_pending`、`oldest_pending_age`、relay 投递速率、Kafka lag；积压 >1 万或最老 >60 s 告警。
   5. 回滚：切回 `transport=http`，Outbox 数据可重放。
   6. 暂不上 Kafka 时：`FOR UPDATE SKIP LOCKED` 按租户分片 + 多 relay 线程 + 独立 Hikari 池，目标 ≥1,000/s。

### 4.2 请求头 8,194 字节

- 现状：19 个服务统一 `server.max-http-request-header-size: 32KB`；网关 Netty 与 Tomcat 均生效。
- 修复前实测：直连 Tomcat 在 `X-FL-Perms` **8,091 B 即 400**；经网关 **8,136 B 即 431**；8,194 B 两层都失败。
- 修复后实测：8,194 B / 16,000 B 均返回 **401**（进入鉴权，不再被容器拒绝），32,700 B 仍 400（超过 32 KB）。
- 网关限流未改（`fl.rate-limit` 原值），仍按租户/路径限流。
- 中期方案（不改权限模型）：JWT 只保留 `perm_version`，服务端 authz 缓存；权限集合用 Roaring Bitmap 压缩到 2 KB 内；
  网关增加 `X-FL-Perms` 长度 P95/P99 指标，超 4 KB 告警。32 KB 是止损，不是长期方案。

### 4.3 工作台/财务 50 VU 读超线

- 实测：工作台 50 VU P95 **626 ms**、财务 50 VU **704 ms**、混读 50 VU **676 ms**（阈值 200）。
- 财务在 100/200 VU 混读下尾延迟失控：`fin:vouchers` P95 **4.5 s / 13.5 s**，`fin:balance-sheet` **3.7 s / 13.3 s**；
  同期工作台 summary 673/636 ms、HCM 638/595 ms、SCM 230/233 ms，说明瓶颈集中在财务服务。
- 根因排序：
  1. **SQL**：工作台 summary 一次 6~8 条全表聚合；待办 `LOWER(title) LIKE` 计数无索引；
     财务资产负债表每次重算 20,000 凭证/40,000 分录的期初余额，凭证/分录缺覆盖索引。
  2. **连接池**：perf 已把工作台提到 30、报销 40、BI 24，但**财务仍为默认 10**；50 VU 即有数十线程排队，
     100/200 VU 直接排队到秒级。relay 与请求共用池进一步放大。
  3. **序列化/传输**：工作台响应 P95 16.4 KB、财务 23.9 KB、SCM 98.7 KB；perf 已开网关 gzip（≥1 KB），
     但服务端 Jackson 序列化与 CPU 饱和仍贡献尾延迟。
  4. **令牌校验**：默认每请求 IAM token-status，50 VU 以上叠加（§3.3）。
- 下一轮建议：财务加期初/发生额汇总表与覆盖索引、池提到 30~40；工作台 summary 合并 SQL/物化表；
  列表强制分页；报表异步导出；网关 token-status 缓存 1 s；复压门槛 50 VU P95 ≤200 ms。

---

## 5. 当前送测剩余缺口

### 5.1 技术

| 优先级 | 缺口 | 证据/影响 | 建议 |
| --- | --- | --- | --- |
| P0 | Outbox 单库中继 ≈400~443/s | 200 VU 积压 29.6 万，生产无界 | Kafka/分片中继（§4.1） |
| P0 | `/api/expense/reports` 无分页 | 5 万行时列表查询打满连接，100 VU 读写超时 | 强制分页/游标，列表只返回必要字段 |
| P0 | 网关 token-status 默认每请求调用 IAM | 报销 200 VU −30%、混读 100 VU −18% 可回收 | 安全评审后默认 1 s 缓存或本地吊销位图 |
| P1 | 工作台/财务/HCM/SCM 50 VU 超 200 ms；财务 100/200 VU 尾延迟 13 s | §4.3 | 财务池/SQL、工作台聚合、分页 |
| P1 | MRP 6 VU P95 598 ms；报销 200 VU 833 ms | §3.1 | MRP 单次成本/锁排队；Outbox 解耦后复测 |
| P1 | 权限位图随权限点增长 | 32 KB 止损 | JWT 去位图 + 服务端权限缓存（§4.2） |
| P1 | 服务间仍 HTTP 明文、Kafka PLAINTEXT、无 mTLS；TDE 未落地 | 等保 CN-03/CE-23 部分实现 | 私有化证书/KMS/磁盘加密专项 |
| P2 | 容器扁平网络、5432 映射、无 WAF/IDS | 边界控制项未闭环 | 部署架构整改 |

### 5.2 证据

1. 原始 k6 `*-requests.csv`（约 1.3 GB/轮）未入库，仓库仅保留 summary/stages/endpoints/metrics；
   测评机构若要逐请求样本，需从压测机归档。
2. 单机同机压测（5 vCPU），绝对值不可外推；多实例、Kafka、跨 AZ、浏览器首屏未覆盖。
3. perf 分支声明的 BI 62 ms、报销 232 ms 未在合并树复现；本报告只采用合并树实测值。
4. token-status 1 s 缓存为敏感性实验，**不是发布默认值**；默认仍 TTL=0。
5. 证据包为本轮 `386aa4b` 真实运行产物；后续任何代码变更需重新生成。

### 5.3 客户侧（平台不可代办）

`PE-01`~`PE-10` 机房物理环境（云商等保三级证明、门禁/消防记录）、`AB-07` 外部网络接入审批与专线、
`MM-01` 机房环境管理流程；三员任命文件、制度签发、定级备案与测评预约。需在私有化 RACI 与
公有云责任共担矩阵中由客户签署确认。

---

## 6. 下一步发布动作

| 顺序 | 动作 | 完成判据 |
| --- | --- | --- |
| 1 | 安全评审 token-status 缓存默认值（建议 1 s），或实现本地吊销校验 | 报销 200 VU ≤500 ms、混读 100 VU 回退收回 |
| 2 | `/api/expense/reports` 分页 + 财务池 30/覆盖索引 + 工作台 summary 合并 | 50 VU P95 ≤200 ms；100/200 VU 无 13 s 尾延迟 |
| 3 | Outbox 接 Kafka（3 broker，按 tenant 分区）或分片 relay | 积压不随写入增长；端到端可见 ≤5 s |
| 4 | 在最终代码上重跑 §2 全量验证与 §3 全场景 | 计数不低于本报告；证据包 17 PASS |
| 5 | 推送：`git push origin p4-release` + `git push origin p4-release --tags`（当前**未 push**） | 远端可见、CI 绿 |
| 6 | 试点环境部署（公有云/私有化各一套）+ 多实例压测 + 约测 | 达容量门禁；RTO/RPO 演练记录 |

**发布门禁**：Outbox、报销列表分页、工作台/财务 50 VU、token-status 回退、MRP/报销 200 VU 边界。
在上述 1~3 完成前，`p4-release` 仅作为**内部候选基线**，不得对外发布。

---

## 7. 产物与校验

| 文件 | 说明 |
| --- | --- |
| `fenglin-cloud-hub-p4-release-full.bundle` | 完整仓库（含两条合并历史、`p4-gaps`/`p4-perf`/标签） |
| `fenglin-cloud-hub-p4-release-from-df826e1.bundle` | 增量 bundle，prerequisite `df826e1` |
| `p4-release-from-df826e1.patch` | 基于 `df826e1` 的二进制安全整包 diff |
| `10-P4-release收口报告.md` | 本报告副本 |
| `SHA256SUMS.txt` | 上述文件校验和 |

```bash
sha256sum -c SHA256SUMS.txt
git clone fenglin-cloud-hub-p4-release-full.bundle hub && cd hub
git log --oneline --graph -8
```
