# CLN 医疗门诊接口缺口补齐 · 后端与契约交付报告

- 仓库：`fenglin-cloud-tech`，基线 `main@82a0603`（工作分支 `trae/agent-787468e7e8f7dff6`）
- 范围：`domains/cln`（CLN-V01/V02a/V02b/V03 + FIN-V01a/V01b 医疗扩展）+ `docs/vertical-prd/contracts/healthcare.openapi.yaml`
- 状态：**未 commit、未 push**，全部变更留在工作区；patch 已导出（见文末）
- 数据库：H2（`MODE=PostgreSQL`）内存库 + 真实 HTTP（网关 8080 → cln 8104）

## 1. 结论

5 项缺口全部补齐并通过验证：CLN 模块 31 个测试全绿（新增 15 个），网关真实 HTTP 冒烟 37 项检查全部 PASS。

| 缺口 | 交付 | 验证 |
| --- | --- | --- |
| 1. 批量提交后 `GET /api/cln/orders?visitId=` 为 0 条 | 补齐「就诊维度医嘱读取」`GET /api/cln/visits/{visitId}/orders`；`GET /api/cln/orders` 纳入契约并加固查询口径 | 批量开 3 条 → 提交 → 两个读接口均返回 3 条；幂等重放不新增 |
| 2. 就诊列表/详情 | 新增 `GET /api/cln/visits`，支持分页、科室、医生、状态、就诊日、时间区间、关键字 | 组合筛选命中 1 条；未来区间 0 条；非法区间 400 |
| 3. 退费单列表/详情 | 新增 `GET /api/fin/medical/refunds`、`GET /api/fin/medical/refunds/{refundId}`，支持状态/收费单/就诊/患者/时间 | 状态+收费单命中 1 条；未来时间 0 条；详情带 `visitId/patientId/createdAt` |
| 4. LIS/PACS 结果读取 | 新增检验结果列表/详情、影像报告索引/详情，含异常值标记 | `abnormalCount=1`、`abnormalOnly=true` 过滤生效、报告索引带 `studyInstanceUid/modality` |
| 5. 医保预结算测算 | 新增 `POST /api/fin/medical/settlements/estimate`，按现有政策参数输出分段金额、报销比例、自付与自费 | 基金 19.25 + 自付 15.75 + 自费 0 = 总额 35；分段合计等于总额；不落结算单 |

## 2. 缺口 1 的根因与修复

真实浏览器测试中「批量提交后医嘱仍为 0 条」有两层原因：

1. **读路径缺失**：`web/cln` 就诊详情页调用的是 `/api/cln/visits/{visitId}/orders`（`supplement.visitOrders`），后端无此接口且契约未定义，真实模式只能回退成空数组，页面恒显示 0 条；`GET /api/cln/orders` 虽已存在但未进契约，前端无法使用。
2. **查询口径不严谨**：`GET /api/cln/orders` 的 `status` 直接 `toUpperCase()` 后下 SQL，传 `ALL`、中文状态等非枚举值会静默返回空页；且未做院区数据范围收敛、排序无稳定次序（同毫秒创建时翻页可能重复/漏行）。

修复：

- `OrderService.list`：`status` 改为 `resolveOrderStatus()`，非法值直接 `400 FL210131`；`JOIN cln_visit` 施加院区数据范围（`ClnSupport.campusScope`），排序改为 `created_at DESC, id DESC`，新增 `from/to` 创建时间区间。
- 新增 `OrderService.listByVisit` + `ClnOrderController#visitOrders`：就诊维度按 `created_at, id` 升序返回，先 `requireVisit` 再 `assertCampus`，与写路径同一套鉴权口径。
- 契约补齐两个读接口，并注明「批量提交后可直接查询到已落库医嘱」。

## 3. 变更文件（17 个；新增 4 个）

| 文件 | 变更 |
| --- | --- |
| `docs/vertical-prd/contracts/healthcare.openapi.yaml` | +378：10 个新 path/operation、7 个新 schema、权限码说明 |
| `domains/cln/.../OrderService.java` | +280：医嘱查询加固、就诊维度医嘱、LIS/PACS 读取、异常值统计落库 |
| `domains/cln/.../VisitService.java` | +72：就诊列表（科室/医生/状态/就诊日/时间/关键字） |
| `domains/cln/.../InsuranceService.java` | +120：测算接口、`policyAmount` 分段口径、分段累加器 |
| `domains/cln/.../ChargeService.java` | +112：退费单列表/详情、`RefundView` 补齐上下文 |
| `domains/cln/.../ClnDtos.java` | +23：`VisitPage`/`LisResultView`/`LisResultPage`/`PacsReportView`/`PacsReportPage` |
| `domains/cln/.../FinDtos.java` | +31：`RefundPage`、`SettlementEstimateRequest/View/SegmentView`，`RefundView` 扩字段 |
| `domains/cln/.../ClnOrderController.java` | +55：`GET /orders` 参数、`GET /visits/{id}/orders`、LIS/PACS 读接口 |
| `domains/cln/.../ClnVisitController.java` | +16：`GET /visits` |
| `domains/cln/.../FinMedicalController.java` | +32：退费单读接口、测算接口（含结算契约路径别名） |
| `domains/cln/.../ClnSupport.java` | +22：`allCampus()`、`campusScope()`、`REFUND_STATUSES` |
| `domains/cln/.../ClnErrors.java` | +8：`FL210532` 检验结果不存在、`FL210533` 影像报告不存在 |
| `domains/cln/src/main/resources/db/migration/V9__cln_read_indexes.sql` | **新增**：`abnormal_count` 列 + 10 个读路径索引 |
| `domains/cln/src/test/.../ClnOrderVisitQueryTest.java` | **新增**：7 个用例 |
| `domains/cln/src/test/.../ClnFinancialReadQueryTest.java` | **新增**：4 个用例 |
| `domains/cln/src/test/.../ClnResultReadQueryTest.java` | **新增**：4 个用例 |
| `domains/cln/src/test/.../ClnTestSupport.java` | +56：`inProgressVisit`/`paidCharge`/`asScoped` 等夹具与新增权限码 |

合计 `1822 insertions(+), 64 deletions(-)`。

## 4. 契约与权限码

新增/补全的读接口（均已在 `healthcare.openapi.yaml` 定义参数、响应与分页结构）：

| 接口 | 权限码 |
| --- | --- |
| `GET /api/cln/orders`（visitId/patientId/status/from/to/分页） | `cln:order:read` |
| `GET /api/cln/visits/{visitId}/orders` | `cln:order:read` |
| `GET /api/cln/visits`（分页/科室/医生/状态/就诊日/时间/关键字） | `cln:visit:read` |
| `GET /api/cln/lis/results`、`GET /api/cln/lis/results/{resultId}` | `cln:lis:read` |
| `GET /api/cln/pacs/reports`、`GET /api/cln/pacs/reports/{reportId}` | `cln:pacs:read` |
| `GET /api/fin/medical/refunds`、`GET /api/fin/medical/refunds/{refundId}` | `fin:medical:read` |
| `POST /api/fin/medical/settlements/estimate`（别名 `/insurance/settlements/estimate`） | `fin:medical:settlement:read` |

权限码复用平台既有目录（`platform/suite/src/main/resources/suite/permission-catalog.txt`、`platform/iam` V125、`industry-suites/healthcare/roles.yaml` 中均已存在 `cln:lis:read`、`cln:pacs:read`、`fin:medical:read`、`cln:order:read`、`cln:visit:read`），**无需新增 IAM 迁移**；契约 `info.description` 已同步声明。另外把 `POST /settlements/preview` 增加到契约路径 `/api/fin/medical/settlements/preview`（原来只有内部 `/insurance/...` 前缀，导致按契约调用 404）。

新增错误码：`FL210532`（检验结果不存在）、`FL210533`（影像报告不存在）；非法医嘱状态沿用 `FL210131`。

## 5. 迁移与种子

- `V9__cln_read_indexes.sql`：`cln_lis_result.abnormal_count`（LIS 回写时按 `abnormalFlag<>'N'` 统计落库，使「仅看异常」在 SQL 层完成分页与计数），并为检验/影像/医嘱/就诊/退费读路径加索引（租户+业务键+时间）。
- 未新增数据表，因此 PostgreSQL RLS 策略（V100 系列）无需变更；`ClnRlsPolicyMigrationTest` 仍通过。
- 未新增种子数据：LIS/PACS/退费均在冒烟与测试中通过正式写接口产生，避免污染演示数据。

## 6. 测试

命令（JDK 21 + Maven 3.9.9）：

```bash
export JAVA_HOME=~/tools/jdk-21.0.13.1+2
export PATH=$JAVA_HOME/bin:~/tools/apache-maven-3.9.9/bin:$PATH
mvn -o -pl domains/cln test
```

结果：`Tests run: 31, Failures: 0, Errors: 0, Skipped: 0`，`BUILD SUCCESS`。

新增用例覆盖：

- `ClnOrderVisitQueryTest`（7）：批量开医嘱→提交→两接口一致；同幂等键重放返回同一批且不新增；非法状态 400；跨租户列表 0 条、详情 404；跨院区 0 条、无院区头 403；就诊列表科室/医生/状态/就诊日/关键字/时间区间；列表 total 与库内 `COUNT(*)` 一致。
- `ClnFinancialReadQueryTest`（4）：退费单状态/收费单/时间筛选、详情上下文、非法状态 400、跨租户 0/404、院区越权与缺权 403；测算分段合计=总额、比例=0.55、自付/自费拆分、`/insurance` 别名、不落结算单、缺权 403、缺收费单 404。
- `ClnResultReadQueryTest`（4）：LIS 异常标记与 `abnormalOnly`、详情、跨租户 0/404、院区与权限 403、缺 `patientId&visitId` 400；PACS 检查登记→报告回写→按患者/就诊查索引与详情、跨租户隔离、缺 `cln:pacs:read` 403。

## 7. 真实 HTTP 冒烟（H2 + 网关）

启动（两个进程，H2 内存库）：

```bash
FL_CRYPTO_SALT=fl-smoke-crypto-salt-0123456789 \
FL_JWT_SECRET=fl-smoke-jwt-secret-0123456789abcdef \
FL_AUDIT_URI=http://127.0.0.1:9 FL_EVENTS_TRANSPORT=logging \
java -jar domains/cln/target/fl-biz-cln-0.1.0-SNAPSHOT.jar

FL_JWT_SECRET=fl-smoke-jwt-secret-0123456789abcdef \
FL_TOKEN_STATUS_ENABLED=false FL_ENTITLEMENT_ENABLED=false \
FL_SERVICE_AUTH_ENABLED=false FL_RATE_LIMIT_ENABLED=false \
java -jar platform/gateway/target/fl-gateway-0.1.0-SNAPSHOT.jar

python3 /trae/shared/agv2_b75.../click-test/gaps/cln/smoke-cln-gap.py
```

结果：**37 项检查全部 PASS**（`合计 37 项检查，失败 0 项`），证据全文见 [cln-gap-smoke.log](computer:///workspace/fenglin-cloud-tech-0wfl279k/cln-gap-smoke.log)。关键证据：

```
[PASS] 批量开医嘱 | POST /api/cln/orders -> HTTP 200 | data.created=3
[PASS] 医嘱列表(visitId) | GET /api/cln/orders?visitId=vis_a894... -> 200 | items 3 / total 3
[PASS] 就诊维度医嘱 | GET /api/cln/visits/vis_a894.../orders -> 200 | data.length=3
[PASS] 同幂等键重放 -> 200 | 返回同一批 orderId，随后 total 仍为 3
[PASS] 非法状态快速失败 | GET /api/cln/orders?...&status=ALL -> 400 | FL210131
[PASS] 就诊列表(科室/医生/状态/日期) -> 200 | total=1
[PASS] 退费单列表(状态/收费单) -> 200 | total=1，items[0].visitId 与就诊一致
[PASS] 医保预结算测算 -> 200 | segments 非空，fund+selfPay+selfFund=total，ratio>0
[PASS] LIS 结果查询 -> 200 | abnormalCount=1，明细 2 条
[PASS] 跨租户：医嘱/就诊/检验 -> 200 | total=0
[PASS] 越权：无 fin:medical:read / settlement:read -> 403
[PASS] 跨租户：退费单详情 -> 404
```

补充说明：网关会**覆盖**客户端传入的 `X-FL-*` 头且不下发院区头，因此受限角色（如 `CLN_DOCTOR`）经网关读取会因「无院区上下文」按既有 `assertCampus` 口径返回 403；冒烟使用 `TENANT_ADMIN` 角色令牌（与浏览器真实模式一致）验证读路径。写路径原本即为此行为，本次读路径与之对齐。

## 8. 剩余风险

1. **院区上下文未贯通网关**：`JwtAuthFilter` 只透传 user/tenant/roles/perms，不带院区；受限角色读接口在网关下会 403（写接口已是如此）。建议后续在 JWT 增加 `campuses` 声明并由网关下发 `X-FL-Campus`，再放开受限角色的读路径。
2. **部分退费会把整单明细置 `REFUNDED`**（`ChargeService.applyRefund` 既有逻辑），因此退费后测算返回 `422 FL240611`「无有效计费明细」；本次未改该逻辑（超出缺口范围），建议按退费金额冲减行金额而非整行作废。
3. **测算政策参数有限**：仅使用既有参数（目录报销等级、自付比例、默认报销比例 0.55），起付线 `deductibleAmount` 恒为 0，未建模封顶线与分段比例表；如需真实分段政策，需 FIN-V01b 政策参数模型扩展。
4. **LIS/PACS 列表为接口级读取**：无就诊归属的第三方结果（只有 `patientId` 无 `visitId`）对受限角色不可见（院区无法归属），仅全院区角色可见。
5. **同院区同日重复接诊的排队号依赖 `cln_sequence`**：多次重启内存库后做重复冒烟会出现 `A001` 冲突（`uk_cln_queue_ticket_no`）；正式库序列持久化不受影响，但建议为 `nextQueueNo` 增加冲突重试。
6. **未验证项**：PostgreSQL 真库上的 V9 迁移与索引执行计划未跑（本环境仅有 H2）；`/api/cln/visits` 列表为逐行组装视图（每行 3 次附加查询），大分页下需评估 N+1 与毫秒级阈值。

## 9. 交付物

- patch：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gaps/cln/patches/cln-gaps.patch`（17 个文件；`git apply --check -R` 通过）
- 冒烟脚本：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gaps/cln/smoke-cln-gap.py`
- 冒烟原始日志：`/trae/shared/agv2_b75d62c1b5191c9a4e72e25e46a7e5e46801141f/click-test/gaps/cln/cln-gap-smoke-raw.log`
- 本报告工作区副本：[CLN-GAP-BACKEND-REPORT.md](computer:///workspace/fenglin-cloud-tech-0wfl279k/CLN-GAP-BACKEND-REPORT.md)
- 冒烟证据（工作区）：[cln-gap-smoke.log](computer:///workspace/fenglin-cloud-tech-0wfl279k/cln-gap-smoke.log)
