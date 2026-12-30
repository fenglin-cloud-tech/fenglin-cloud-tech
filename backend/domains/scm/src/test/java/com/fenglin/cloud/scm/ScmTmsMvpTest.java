package com.fenglin.cloud.scm;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.scm.dto.ScmTmsDtos;
import com.fenglin.cloud.scm.service.ScmTmsDispatchService;
import com.fenglin.cloud.scm.service.ScmTmsOrderService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 物流 MVP 端到端测试：SCM-V01a 订单 → SCM-V01b 派车 → SCM-V02 轨迹/围栏/温控 → SCM-V03 计费/对账。
 *
 * <p>覆盖任务要求的五类风险：重复派车、运力冲突（含并发抢车）、轨迹越界、计费对账差异、越权访问。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_tms_mvp;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmTmsMvpTest {

    private static final String TENANT = "tnt_tms";
    private static final String USER = "u_tms_fleet";
    private static final String[] TMS = {"scm:tms:order:read", "scm:tms:order:write",
            "scm:tms:dispatch:read", "scm:tms:dispatch:write", "scm:tms:vehicle:read",
            "scm:tms:vehicle:write", "scm:tms:shift:read", "scm:tms:shift:write",
            "scm:tms:telemetry:write", "scm:tms:track:read", "scm:tms:geofence:read",
            "scm:tms:geofence:write", "scm:tms:alert:read", "scm:tms:alert:write",
            "scm:freight:rule:read", "scm:freight:rule:write", "scm:freight:rule:publish",
            "scm:freight:calc:read", "scm:freight:calc:write", "scm:freight:calc:confirm",
            "scm:freight:recon:read", "scm:freight:recon:write", "scm:freight:recon:confirm",
            "scm:logistics:read", "scm:logistics:write"};
    private static final Instant BASE = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private ScmTmsDispatchService dispatchService;

    @Autowired
    private ScmTmsOrderService orderService;

    // ---------------------------------------------------------------- 主链路

    @Test
    void orderConfirmDispatchAssignKeepsSingleShipmentSoR() throws Exception {
        String suffix = nextSuffix();
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture order = createOrder(suffix, false, 100);
        String planId = submitAndConfirm(order, carrierId, laneId);

        String orderStatus = jdbc.queryForObject("SELECT status FROM scm_tms_order"
                + " WHERE tenant_id = ? AND id = ?", String.class, TENANT, order.id());
        assertEquals("CONFIRMED", orderStatus);
        assertEquals("PLANNED", jdbc.queryForObject("SELECT status FROM scm_transport_plan"
                + " WHERE tenant_id = ? AND id = ?", String.class, TENANT, planId));

        String vehicleId = createVehicle(suffix, 20000, false, "dev-" + suffix);
        String driverId = "drv_" + suffix;
        createShift(driverId, "A2");
        String dispatchId = createDispatch(order);
        assign(dispatchId, vehicleId, driverId, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dispatch.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.data.lines[0].shipmentId").isNotEmpty());

        String shipmentId = jdbc.queryForObject("SELECT shipment_id FROM scm_tms_dispatch_line"
                + " WHERE tenant_id = ? AND dispatch_id = ?", String.class, TENANT, dispatchId);
        String shipmentNo = jdbc.queryForObject("SELECT shipment_no FROM scm_shipment"
                + " WHERE tenant_id = ? AND id = ?", String.class, TENANT, shipmentId);
        assertNotNull(shipmentNo);
        Map<String, Object> shipment = jdbc.queryForMap("SELECT driver, vehicle_no, status"
                + " FROM scm_shipment WHERE tenant_id = ? AND id = ?", TENANT, shipmentId);
        assertEquals("司机-" + driverId, shipment.get("driver"));
        assertNotNull(shipment.get("vehicle_no"));
        assertEquals("DISPATCHED", jdbc.queryForObject("SELECT status FROM scm_tms_order"
                + " WHERE tenant_id = ? AND id = ?", String.class, TENANT, order.id()));
        assertEquals(1, count("SELECT COUNT(*) FROM scm_shipment WHERE tenant_id = ?"
                + " AND plan_id = ?", TENANT, planId));
    }

    // ---------------------------------------------------------------- 统一搜索回填

    @Test
    void searchBackfillRepublishesExistingWaybills() throws Exception {
        String suffix = nextSuffix();
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture order = createOrder(suffix + "s", false, 100);
        submitAndConfirm(order, carrierId, laneId);

        String topic = "fl.search.document.changed.v1";
        Integer before = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                Integer.class, topic, "%" + order.id() + "%");
        int republished = orderService.reindexAll();
        Integer after = jdbc.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?",
                Integer.class, topic, "%" + order.id() + "%");
        assertTrue(republished >= 1, "回填应至少重投一条运单索引");
        assertTrue(after != null && before != null && after > before,
                "回填后 fl.search.document.changed.v1 运单事件应增加：" + before + " -> " + after);
    }

    // ---------------------------------------------------------------- 重复派车 / 运力冲突

    @Test
    void duplicateDispatchAndVehicleConflictAndCapacityAreRejected() throws Exception {
        String suffix = nextSuffix();
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture orderA = createOrder(suffix + "a", false, 100);
        OrderFixture orderB = createOrder(suffix + "b", false, 100);
        OrderFixture orderC = createOrder(suffix + "c", false, 100);
        submitAndConfirm(orderA, carrierId, laneId);
        submitAndConfirm(orderB, carrierId, laneId);
        submitAndConfirm(orderC, carrierId, laneId);
        String vehicleId = createVehicle(suffix, 20000, false, "dev-" + suffix);
        String driverA = "drv_a_" + suffix;
        String driverB = "drv_b_" + suffix;
        createShift(driverA, "A2");
        createShift(driverB, "A2");
        String dispatchA = createDispatch(orderA);
        assign(dispatchA, vehicleId, driverA, 0).andExpect(status().isOk());

        createDispatchExpectConflict(orderA, "FL230212");

        String dispatchB = createDispatch(orderB);
        assign(dispatchB, vehicleId, driverB, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL230211"));

        String smallVehicle = createVehicle(suffix + "s", 500, false, "dev-s-" + suffix);
        String driverC = "drv_c_" + suffix;
        createShift(driverC, "A2");
        String dispatchC = createDispatch(orderC);
        assign(dispatchC, smallVehicle, driverC, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL230214"));
    }

    @Test
    void concurrentAssignOnSameVehicleOnlyOneWins() throws Exception {
        String suffix = nextSuffix();
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        String vehicleId = createVehicle(suffix, 50000, false, "dev-conc-" + suffix);
        String driverId = "drv_conc_" + suffix;
        createShift(driverId, "A2");
        List<String> dispatchIds = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            OrderFixture order = createOrder(suffix + "-" + i, false, 50);
            submitAndConfirm(order, carrierId, laneId);
            dispatchIds.add(createDispatch(order));
        }
        ExecutorService pool = Executors.newFixedThreadPool(dispatchIds.size());
        CountDownLatch ready = new CountDownLatch(dispatchIds.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<String>> tasks = new ArrayList<>();
        for (String dispatchId : dispatchIds) {
            tasks.add(() -> {
                TenantContext.set("req-conc", TENANT, USER, "并发调度", Set.of("FLEET_MANAGER"),
                        Set.of("scm:tms:dispatch:write"), null);
                ready.countDown();
                start.await();
                try {
                    dispatchService.assign(dispatchId, new ScmTmsDtos.TmsAssignRequest(vehicleId,
                            driverId, null, null, null, false, 0));
                    return "OK";
                } catch (ApiException ex) {
                    return ex.getCode();
                } finally {
                    TenantContext.clear();
                }
            });
        }
        List<Future<String>> futures = new ArrayList<>();
        for (Callable<String> task : tasks) {
            futures.add(pool.submit(task));
        }
        ready.await();
        start.countDown();
        int success = 0;
        int conflicts = 0;
        for (Future<String> future : futures) {
            String result = future.get();
            if ("OK".equals(result)) {
                success++;
            } else if ("FL230211".equals(result)) {
                conflicts++;
            }
        }
        pool.shutdownNow();
        assertEquals(1, success, "并发派车只能有一个成功");
        assertEquals(dispatchIds.size() - 1, conflicts);
        Integer occupied = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_occupancy"
                + " WHERE tenant_id = ? AND resource_type = 'VEHICLE' AND resource_id = ?",
                Integer.class, TENANT, vehicleId);
        assertTrue(occupied != null && occupied > 0);
        assertEquals(1, count("SELECT COUNT(*) FROM scm_tms_dispatch WHERE tenant_id = ?"
                + " AND vehicle_id = ? AND status = 'ASSIGNED'", TENANT, vehicleId));
    }

    // ---------------------------------------------------------------- 轨迹越界与温控

    @Test
    void telemetryInsideRestrictedGeofenceCreatesAlertAndTrack() throws Exception {
        String suffix = nextSuffix();
        OrderFixture order = prepareTrip(suffix, false);
        String shipmentId = shipmentOfOrder(order.id());
        createGeofence(suffix, order, "RESTRICTED", 500);

        Instant eventTime = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        ingestTelemetry(shipmentId, eventTime, new BigDecimal("31.300000"),
                new BigDecimal("120.600000"), new BigDecimal("4.00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accepted").value(1));

        mockMvc.perform(as(get("/api/scm/tms/alerts")
                        .param("alertType", "GEOFENCE_RESTRICTED").param("shipmentId", shipmentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].severity").value("HIGH"));

        mockMvc.perform(as(get("/api/scm/tms/shipments/" + shipmentId + "/track")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.points.length()").value(1))
                .andExpect(jsonPath("$.data.nodes").isArray());
    }

    @Test
    void sustainedTemperatureExcursionCreatesAlertAndCurve() throws Exception {
        String suffix = nextSuffix();
        OrderFixture order = prepareTrip(suffix, true);
        String shipmentId = shipmentOfOrder(order.id());
        Instant base = Instant.now().truncatedTo(ChronoUnit.SECONDS).minusSeconds(180);
        for (int i = 0; i < 3; i++) {
            ingestTelemetry(shipmentId, base.plusSeconds(i * 60L),
                    new BigDecimal("31.230000"), new BigDecimal("121.470000"),
                    new BigDecimal("15.00")).andExpect(status().isOk());
        }
        mockMvc.perform(as(get("/api/scm/tms/alerts")
                        .param("alertType", "TEMP_EXCURSION").param("shipmentId", shipmentId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        mockMvc.perform(as(get("/api/scm/tms/shipments/" + shipmentId + "/temperatures")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.excursionCount").value(3))
                .andExpect(jsonPath("$.data.minC").value(15.0));
    }

    // ---------------------------------------------------------------- 计费与对账差异

    @Test
    void freightCalcAndReconciliationVarianceBlocksThenResolves() throws Exception {
        String suffix = nextSuffix();
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture order = createOrder(suffix, false, 100);
        submitAndConfirm(order, carrierId, laneId);
        String vehicleId = createVehicle(suffix, 20000, false, "dev-" + suffix);
        String driverId = "drv_" + suffix;
        createShift(driverId, "A2");
        String dispatchId = createDispatch(order);
        assign(dispatchId, vehicleId, driverId, 0).andExpect(status().isOk());
        String shipmentId = shipmentOfOrder(order.id());
        String shipmentNo = jdbc.queryForObject("SELECT shipment_no FROM scm_shipment"
                + " WHERE tenant_id = ? AND id = ?", String.class, TENANT, shipmentId);

        String ruleId = createAndPublishFreightRule(suffix, order.customerId());
        MvcResult calcResult = mockMvc.perform(as(post("/api/scm/freight/calculate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"shipmentId":"%s","direction":"CUSTOMER","dryRun":false,
                                 "billDate":"%s"}
                                """.formatted(shipmentId, LocalDate.now()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.calc.totalAmount").value(2267.20))
                .andExpect(jsonPath("$.data.balanced").value(true))
                .andReturn();
        String calcId = ScmTestSupport.readPath(calcResult, "calc", "id");
        mockMvc.perform(as(post("/api/scm/freight/calcs/" + calcId + "/confirm")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.calc.status").value("CONFIRMED"));

        MvcResult reconResult = mockMvc.perform(as(post("/api/scm/freight/reconciliations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"direction":"CUSTOMER","partyId":"%s","partyName":"测试客户",
                                 "legalEntityId":"le_tms","periodStart":"%s","periodEnd":"%s",
                                 "lines":[{"shipmentNo":"%s","externalWaybillNo":"EXT-%s",
                                 "partyAmount":2000.00}]}
                                """.formatted(order.customerId(), LocalDate.now(), LocalDate.now(),
                                shipmentNo, suffix))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recon.status").value("MATCHING"))
                .andExpect(jsonPath("$.data.recon.diffCount").value(1))
                .andExpect(jsonPath("$.data.recon.varianceAmount").value(267.20))
                .andReturn();
        String reconId = ScmTestSupport.readPath(reconResult, "recon", "id");
        String reconVersion = ScmTestSupport.readPath(reconResult, "recon", "version");
        String lineId = ScmTestSupport.readPath(reconResult, "lines", 0, "id");

        mockMvc.perform(as(post("/api/scm/freight/reconciliations/" + reconId + "/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":" + reconVersion + "}")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL230234"));

        mockMvc.perform(as(post("/api/scm/freight/reconciliations/" + reconId + "/lines/"
                        + lineId + "/resolve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"resolution":"ACCEPTED_PARTY","note":"接受承运商/客户差异",
                                 "attachmentRefs":["att_demo"]}
                                """)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recon.status").value("CONFIRMING"))
                .andExpect(jsonPath("$.data.recon.varianceAmount").value(0.00));

        Integer updatedVersion = jdbc.queryForObject("SELECT version FROM scm_freight_recon"
                + " WHERE tenant_id = ? AND id = ?", Integer.class, TENANT, reconId);
        mockMvc.perform(ScmTestSupport.as(post("/api/scm/freight/reconciliations/" + reconId
                                + "/confirm")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"version\":" + updatedVersion + "}"),
                        TENANT, "u_tms_finance", "FINANCE_MANAGER",
                        "scm:freight:recon:confirm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recon.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.recon.postStatus").value("POSTED"))
                .andExpect(jsonPath("$.data.recon.arRef").isNotEmpty());
        assertEquals(ruleId, jdbc.queryForObject("SELECT rule_id FROM scm_freight_calc"
                + " WHERE tenant_id = ? AND id = ?", String.class, TENANT, calcId));
    }

    // ---------------------------------------------------------------- 拆单与取消

    @Test
    void orderSplitCreatesChildAndCancelReleasesPlan() throws Exception {
        String suffix = nextSuffix();
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture order = createOrder(suffix, false, 100);
        MvcResult detail = mockMvc.perform(as(get("/api/scm/tms/orders/" + order.id())))
                .andExpect(status().isOk())
                .andReturn();
        String lineId = ScmTestSupport.readPath(detail, "lines", 0, "id");
        MvcResult child = mockMvc.perform(as(post("/api/scm/tms/orders/" + order.id() + "/split")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"lineIds":["%s"],"splitReason":"分车运输","version":0}
                                """.formatted(lineId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.order.parentOrderId").value(order.id()))
                .andExpect(jsonPath("$.data.order.totalWeight").value(1000.0))
                .andReturn();
        String childId = ScmTestSupport.readPath(child, "order", "id");
        assertNotNull(childId);
        assertEquals(1, count("SELECT COUNT(*) FROM scm_tms_order_line"
                + " WHERE tenant_id = ? AND order_id = ? AND is_split_out = TRUE", TENANT, order.id()));

        OrderFixture cancelOrder = createOrder(suffix + "-c", false, 100);
        submitAndConfirm(cancelOrder, carrierId, laneId);
        mockMvc.perform(as(post("/api/scm/tms/orders/" + cancelOrder.id() + "/cancel")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"客户取消\",\"cancelPlan\":true,\"version\":2}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.order.status").value("CANCELLED"));
        assertEquals("CANCELLED", jdbc.queryForObject("SELECT status FROM scm_transport_plan"
                + " WHERE tenant_id = ? AND id = (SELECT plan_id FROM scm_tms_order"
                + " WHERE tenant_id = ? AND id = ?)", String.class, TENANT, TENANT,
                cancelOrder.id()));
    }

    // ---------------------------------------------------------------- 越权访问

    @Test
    void crossSiteDriverAndLegalScopeAreForbidden() throws Exception {
        String suffix = nextSuffix();
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture order = createOrder(suffix, false, 100);
        submitAndConfirm(order, carrierId, laneId);
        String vehicleId = createVehicle(suffix, 20000, false, "dev-" + suffix);
        String driverId = "drv_" + suffix;
        createShift(driverId, "A2");
        String dispatchId = createDispatch(order);
        assign(dispatchId, vehicleId, driverId, 0).andExpect(status().isOk());

        mockMvc.perform(as(get("/api/scm/tms/orders/" + order.id()))
                        .header("X-FL-Site-Scope", "site_other"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL230401"));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/dispatches/" + dispatchId),
                        TENANT, "drv_other", "DRIVER", "scm:tms:dispatch:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL230411"));

        String ruleId = createRuleDraft(suffix, order.customerId(), "le_tms");
        mockMvc.perform(as(get("/api/scm/freight/rules/" + ruleId))
                        .header("X-FL-Legal-Scope", "le_other"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL230431"));
    }

    // ---------------------------------------------------------------- 夹具

    private record OrderFixture(String id, String customerId, Instant pickup, Instant delivery,
                                double weightKg) {
    }

    private String nextSuffix() {
        return "tms" + SEQ.incrementAndGet() + "-" + System.nanoTime() % 100000;
    }

    private MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder) {
        return ScmTestSupport.as(builder, TENANT, USER, "FLEET_MANAGER", TMS);
    }

    private String createCarrier(String suffix) throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/scm/carriers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ScmTestSupport.carrierBody("CAR-" + suffix, "TMS 承运商 " + suffix))))
                .andExpect(status().isOk())
                .andReturn();
        return ScmTestSupport.readId(result);
    }

    private String createLane(String carrierId, String suffix) throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/scm/carriers/" + carrierId + "/lanes")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ScmTestSupport.laneBody("LANE-" + suffix, "上海", "苏州", 110,
                                200, 0.8, 1.2, 260))))
                .andExpect(status().isOk())
                .andReturn();
        return ScmTestSupport.readId(result);
    }

    @Test
    void orderAcceptsOffsetAndZoneLessTimestamps() throws Exception {
        // 前端历史上提交 datetime-local 无时区值；后端需兼容无时区（按租户时区）与带偏移量
        String zoneLess = """
                {"sourceType":"MANUAL","siteId":"site_tms","legalEntityId":"le_tms",
                 "customerId":"cus_zone","customerName":"时区客户","contractId":"ct_tms",
                 "origin":{"siteId":"site_tms","address":"上海市浦东新区测试路 1 号","city":"上海",
                 "lat":31.230000,"lng":121.470000,"contact":"发货人","phone":"021-60000001"},
                 "destination":{"siteId":"site_sz","address":"苏州市工业园区测试路 8 号","city":"苏州",
                 "lat":31.300000,"lng":120.600000,"contact":"收货人","phone":"0512-60000002"},
                 "requiredPickupAt":"2026-12-22T09:00:00","requiredDeliveryAt":"2026-12-22T19:00:00+08:00",
                 "freightMode":"BY_WEIGHT","podRequired":true,
                 "lines":[{"materialCode":"SKU-ZONE","materialName":"时区货物","unit":"件",
                 "quantity":1,"unitWeight":10}]}
                """;
        mockMvc.perform(as(post("/api/scm/tms/orders")
                        .contentType(MediaType.APPLICATION_JSON).content(zoneLess)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.order.status").value("DRAFT"));

        String broken = zoneLess.replace("2026-12-22T09:00:00", "22/12/2026 09:00");
        MvcResult result = mockMvc.perform(as(post("/api/scm/tms/orders")
                        .contentType(MediaType.APPLICATION_JSON).content(broken)))
                .andExpect(status().isBadRequest()).andReturn();
        String body = new String(result.getResponse().getContentAsByteArray(),
                StandardCharsets.UTF_8);
        Assertions.assertTrue(body.contains("ISO-8601"), body);
    }

    @Test
    void shiftInheritsLicenseFromMasterAndAssignWritesShipmentNo() throws Exception {
        String suffix = "lic";
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture order = createOrder(suffix, false, 100);
        submitAndConfirm(order, carrierId, laneId);
        String vehicleId = createVehicle(suffix, 20000, false, "dev-" + suffix);
        // 司机主数据登记准驾车型与有效期（DEF-05）
        jdbc.update("""
                INSERT INTO scm_tms_driver (id, tenant_id, driver_no, name, phone,
                    driver_license_no, driver_license_type, license_class, license_valid_to,
                    qualification_valid_to, site_id, carrier_id, status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', NULL, CURRENT_TIMESTAMP,
                        CURRENT_TIMESTAMP)
                """, "drv_lic_" + suffix, TENANT, "DRV-LIC-" + suffix, "资质司机", "13800009999",
                "310101198501011234", "A2", "A2", Date.valueOf("2029-12-31"),
                Date.valueOf("2027-12-31"), null, null);
        // 班次表单不填准驾资质：缺省从司机主数据带出
        mockMvc.perform(as(post("/api/scm/tms/driver-shifts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"driverId":"%s","shiftDate":"%s",
                                 "startAt":"%s","endAt":"%s","shiftType":"DAY"}
                                """.formatted("drv_lic_" + suffix, LocalDate.now(),
                                BASE.minus(1, ChronoUnit.HOURS), BASE.plus(3, ChronoUnit.DAYS)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.driverLicenseType").value("A2"))
                .andExpect(jsonPath("$.data.qualificationValidTo").value("2029-12-31"));

        String dispatchId = createDispatch(order);
        assign(dispatchId, vehicleId, "drv_lic_" + suffix, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dispatch.status").value("ASSIGNED"))
                .andExpect(jsonPath("$.data.lines[0].shipmentNo").isNotEmpty());

        // DEF-10：派车后派车单明细标记「已同步」，订单详情返回 SCM-04 运单的车辆/司机/运单号快照
        mockMvc.perform(as(get("/api/scm/tms/dispatches/" + dispatchId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lines[0].assignmentSynced").value(true));
        mockMvc.perform(as(get("/api/scm/tms/orders/" + order.id())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.order.shipmentNo").isNotEmpty())
                .andExpect(jsonPath("$.data.shipment.shipmentNo").isNotEmpty())
                .andExpect(jsonPath("$.data.shipment.vehicleNo").isNotEmpty())
                .andExpect(jsonPath("$.data.shipment.driver").value("资质司机"));
    }

    @Test
    void assignAllowsShiftWithoutLicenseWhenDriverUnregistered() throws Exception {
        String suffix = "licfree";
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture order = createOrder(suffix, false, 100);
        submitAndConfirm(order, carrierId, laneId);
        String vehicleId = createVehicle(suffix, 20000, false, "dev-" + suffix);
        String driverId = "drv_free_" + suffix;
        // 司机未登记准驾车型：默认宽松放行（仅记告警），不再无条件拦截派车
        mockMvc.perform(as(post("/api/scm/tms/driver-shifts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"driverId":"%s","shiftDate":"%s",
                                 "startAt":"%s","endAt":"%s","shiftType":"DAY"}
                                """.formatted(driverId, LocalDate.now(),
                                BASE.minus(1, ChronoUnit.HOURS), BASE.plus(3, ChronoUnit.DAYS)))))
                .andExpect(status().isOk());
        String dispatchId = createDispatch(order);
        assign(dispatchId, vehicleId, driverId, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dispatch.status").value("ASSIGNED"));
    }

    private OrderFixture createOrder(String suffix, boolean temp, double unitWeight)
            throws Exception {
        Instant pickup = BASE.plus(1, ChronoUnit.DAYS);
        Instant delivery = pickup.plus(10, ChronoUnit.HOURS);
        String customerId = "cus_" + suffix;
        String body = """
                {"sourceType":"MANUAL","siteId":"site_tms","legalEntityId":"le_tms",
                 "customerId":"%s","customerName":"测试客户 %s","contractId":"ct_tms",
                 "origin":{"siteId":"site_tms","address":"上海市浦东新区测试路 1 号","city":"上海",
                 "lat":31.230000,"lng":121.470000,"contact":"发货人","phone":"021-60000001"},
                 "destination":{"siteId":"site_sz","address":"苏州市工业园区测试路 8 号","city":"苏州",
                 "lat":31.300000,"lng":120.600000,"contact":"收货人","phone":"0512-60000002"},
                 "requiredPickupAt":"%s","requiredDeliveryAt":"%s","isTimeoutAccepted":true,
                 "isTempControlled":%s,"tempMinC":%s,"tempMaxC":%s,"freightMode":"BY_WEIGHT",
                 "podRequired":true,"remark":"物流 MVP 集成测试",
                 "lines":[{"materialCode":"SKU-TMS-%s","materialName":"冷链货物","unit":"件",
                 "quantity":10,"unitWeight":%s,"packageCount":10}]}
                """.formatted(customerId, suffix, pickup, delivery, temp,
                temp ? "2.0" : "null", temp ? "8.0" : "null", suffix, unitWeight);
        MvcResult result = mockMvc.perform(as(post("/api/scm/tms/orders")
                        .contentType(MediaType.APPLICATION_JSON).content(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.order.status").value("DRAFT"))
                .andReturn();
        return new OrderFixture(ScmTestSupport.readPath(result, "order", "id"), customerId, pickup,
                delivery, unitWeight * 10);
    }

    private String submitAndConfirm(OrderFixture order, String carrierId, String laneId)
            throws Exception {
        mockMvc.perform(as(post("/api/scm/tms/orders/" + order.id() + "/submit")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.order.status").value("SUBMITTED"));
        MvcResult result = mockMvc.perform(as(post("/api/scm/tms/orders/" + order.id()
                                + "/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"carrierId":"%s","laneId":"%s","planDate":"%s",
                                 "expectedArrival":"%s","vehicleCapacity":20000,"version":1}
                                """.formatted(carrierId, laneId, LocalDate.now(),
                                LocalDate.now().plusDays(1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.order.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.order.planId").isNotEmpty())
                .andReturn();
        return ScmTestSupport.readPath(result, "order", "planId");
    }

    private String createVehicle(String suffix, double ratedKg, boolean refrigerated,
                                 String deviceId) throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/scm/tms/vehicles")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"vehicleNo":"沪A%s","vehicleType":"%s","isRefrigerated":%s,
                                 "tempMinC":%s,"tempMaxC":%s,"ratedWeightKg":%s,
                                 "ratedVolumeM3":80,"maxLoadRate":95,"ownerType":"SELF",
                                 "deviceId":"%s","siteId":"site_tms","status":"AVAILABLE"}
                                """.formatted(suffix.replace("-", "").toUpperCase(),
                                refrigerated ? "REFRIGERATED" : "BOX_TRUCK", refrigerated,
                                refrigerated ? "0.0" : "null", refrigerated ? "10.0" : "null",
                                ratedKg, deviceId))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("AVAILABLE"))
                .andReturn();
        return ScmTestSupport.readId(result);
    }

    private void createShift(String driverId, String licenseType) throws Exception {
        mockMvc.perform(as(post("/api/scm/tms/driver-shifts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"driverId":"%s","driverName":"司机-%s","shiftDate":"%s",
                                 "startAt":"%s","endAt":"%s","shiftType":"DAY",
                                 "driverLicenseType":"%s","qualificationValidTo":"%s",
                                 "maxDrivingMinutes":600,"maxContinuousMinutes":240}
                                """.formatted(driverId, driverId, LocalDate.now(),
                                BASE.minus(1, ChronoUnit.HOURS), BASE.plus(3, ChronoUnit.DAYS),
                                licenseType, LocalDate.now().plusYears(1)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PLANNED"));
    }

    private String createDispatch(OrderFixture order) throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/scm/tms/dispatches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s"],"dispatchDate":"%s","routeMode":"SINGLE",
                                 "windowStart":"%s","windowEnd":"%s","remark":"测试调度"}
                                """.formatted(order.id(), LocalDate.now(), order.pickup(),
                                order.delivery()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dispatch.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.stops.length()").value(2))
                .andReturn();
        return ScmTestSupport.readPath(result, "dispatch", "id");
    }

    private void createDispatchExpectConflict(OrderFixture order, String code) throws Exception {
        mockMvc.perform(as(post("/api/scm/tms/dispatches")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"orderIds":["%s"],"dispatchDate":"%s","routeMode":"SINGLE",
                                 "windowStart":"%s","windowEnd":"%s"}
                                """.formatted(order.id(), LocalDate.now(), order.pickup(),
                                order.delivery()))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(code));
    }

    private ResultActions assign(String dispatchId,
                                                                       String vehicleId,
                                                                       String driverId,
                                                                       int version)
            throws Exception {
        return mockMvc.perform(as(post("/api/scm/tms/dispatches/" + dispatchId + "/assign")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"vehicleId":"%s","driverId":"%s","version":%d}
                        """.formatted(vehicleId, driverId, version))));
    }

    private OrderFixture prepareTrip(String suffix, boolean temp) throws Exception {
        String carrierId = createCarrier(suffix);
        String laneId = createLane(carrierId, suffix);
        OrderFixture order = createOrder(suffix, temp, 100);
        submitAndConfirm(order, carrierId, laneId);
        String vehicleId = createVehicle(suffix, 20000, temp, "dev-" + suffix);
        String driverId = "drv_" + suffix;
        createShift(driverId, "A2");
        String dispatchId = createDispatch(order);
        assign(dispatchId, vehicleId, driverId, 0).andExpect(status().isOk());
        mockMvc.perform(as(post("/api/scm/tms/dispatches/" + dispatchId + "/start")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1}")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.dispatch.status").value("IN_PROGRESS"));
        return order;
    }

    private String shipmentOfOrder(String orderId) {
        return jdbc.queryForObject("SELECT shipment_id FROM scm_tms_order"
                + " WHERE tenant_id = ? AND id = ?", String.class, TENANT, orderId);
    }

    private void createGeofence(String suffix, OrderFixture order, String purpose, int radius)
            throws Exception {
        mockMvc.perform(as(post("/api/scm/tms/geofences")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"GF-%s","name":"测试禁行区","siteId":"site_tms",
                                 "fenceType":"CIRCLE","purpose":"%s","centerLat":31.300000,
                                 "centerLng":120.600000,"radiusM":%d,"priority":100,
                                 "debounceMinutes":1}
                                """.formatted(suffix, purpose, radius))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));
    }

    private ResultActions ingestTelemetry(
            String shipmentId, Instant eventTime, BigDecimal lat, BigDecimal lng,
            BigDecimal temperature) throws Exception {
        return mockMvc.perform(as(post("/api/scm/tms/telemetry")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"source":"MANUAL","batchId":"batch-%s","points":[
                          {"shipmentId":"%s","eventTime":"%s","lat":%s,"lng":%s,
                           "speedKph":30,"temperatureC":%s}]}
                        """.formatted(eventTime.toEpochMilli(), shipmentId, eventTime, lat, lng,
                        temperature))));
    }

    private String createRuleDraft(String suffix, String partyId, String legalEntityId)
            throws Exception {
        MvcResult result = mockMvc.perform(as(post("/api/scm/freight/rules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"ruleCode":"FR-%s","ruleName":"测试计费规则","direction":"CUSTOMER",
                                 "partyId":"%s","partyName":"测试客户","contractId":"ct_tms",
                                 "legalEntityId":"%s","transportMode":"TRUCK","freightMode":"BY_WEIGHT",
                                 "volumeWeightRatio":167,"minCharge":100,"currency":"CNY",
                                 "taxCode":"JYFW_9","taxRate":0.09,"effectiveFrom":"%s",
                                 "priority":100}
                                """.formatted(suffix, partyId, legalEntityId, LocalDate.now()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rule.status").value("DRAFT"))
                .andReturn();
        return ScmTestSupport.readPath(result, "rule", "id");
    }

    private String createAndPublishFreightRule(String suffix, String partyId) throws Exception {
        String ruleId = createRuleDraft(suffix, partyId, "le_tms");
        mockMvc.perform(as(put("/api/scm/freight/rules/" + ruleId + "/rates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"seq":1,"lowerBound":0,"upperBound":null,"unitPrice":2.0,
                                  "baseCharge":0,"rateUnit":"KG"}]
                                """)))
                .andExpect(status().isOk());
        mockMvc.perform(as(put("/api/scm/freight/rules/" + ruleId + "/surcharges")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                [{"seq":1,"surchargeType":"FUEL","calcMethod":"PERCENT_OF_BASE",
                                  "rate":0.04,"isTaxable":true}]
                                """)))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/scm/freight/rules/" + ruleId + "/publish")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rule.status").value("PUBLISHED"));
        return ruleId;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }
}
