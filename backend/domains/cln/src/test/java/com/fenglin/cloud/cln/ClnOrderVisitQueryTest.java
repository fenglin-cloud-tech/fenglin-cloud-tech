package com.fenglin.cloud.cln;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.cln.ClnTestSupport.CASHIER;
import static com.fenglin.cloud.cln.ClnTestSupport.DOCTOR;
import static com.fenglin.cloud.cln.ClnTestSupport.TENANT;
import static com.fenglin.cloud.cln.ClnTestSupport.as;
import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.asScoped;
import static com.fenglin.cloud.cln.ClnTestSupport.data;
import static com.fenglin.cloud.cln.ClnTestSupport.errorCode;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.inProgressVisit;
import static com.fenglin.cloud.cln.ClnTestSupport.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 医嘱与就诊读取补齐：批量开医嘱/提交后列表一致、幂等不重复落库、越权与跨租户隔离、
 * 就诊列表的科室/医生/状态/时间筛选。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_read_order_visit;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=15000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ClnOrderVisitQueryTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void batchSubmitThenOrderQueriesStayConsistent() throws Exception {
        String visitId = inProgressVisit(mockMvc, "医嘱查询患者", "110105199001010029", "AM",
                "NORMAL");
        String key = idem();
        String body = json(Map.of("visitId", visitId, "orders", List.of(
                orderLine("LAB", "mci_demo_cbc"),
                orderLine("PRESCRIPTION", "mci_demo_aml"))));
        MvcResult created = mockMvc.perform(asAll(post("/api/cln/orders")
                        .contentType("application/json").content(body)
                        .header("Idempotency-Key", key), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
        JsonNode createdData = data(created);
        assertEquals(2, createdData.path("created").size());
        String firstOrderId = createdData.path("created").get(0).path("orderId").asText();
        for (JsonNode order : createdData.path("created")) {
            mockMvc.perform(asAll(post("/api/cln/orders/" + order.path("orderId").asText()
                            + "/submit").header("Idempotency-Key", idem()), DOCTOR, "CLN_DOCTOR"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("SUBMITTED"));
        }

        // 幂等：同键同请求重放返回同一批医嘱，库中不新增
        MvcResult replay = mockMvc.perform(asAll(post("/api/cln/orders")
                        .contentType("application/json").content(body)
                        .header("Idempotency-Key", key), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
        assertEquals(firstOrderId, data(replay).path("created").get(0).path("orderId").asText());
        Integer rows = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_order WHERE tenant_id = ? AND visit_id = ?
                """, Integer.class, TENANT, visitId);
        assertEquals(2, rows);

        mockMvc.perform(asAll(get("/api/cln/orders").queryParam("visitId", visitId),
                        DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].status").value("SUBMITTED"))
                .andExpect(jsonPath("$.data.items[1].status").value("SUBMITTED"));
        mockMvc.perform(asAll(get("/api/cln/orders").queryParam("visitId", visitId)
                        .queryParam("status", "submitted"), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
        mockMvc.perform(asAll(get("/api/cln/orders").queryParam("visitId", visitId)
                        .queryParam("status", "EXECUTED"), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        // 就诊维度读取：与批量提交结果一一对应，且按开立顺序返回
        mockMvc.perform(asAll(get("/api/cln/visits/" + visitId + "/orders"), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].orderType").value("LAB"))
                .andExpect(jsonPath("$.data[1].orderType").value("PRESCRIPTION"));
    }

    @Test
    void invalidOrderStatusFailsFastInsteadOfEmptyPage() throws Exception {
        String visitId = inProgressVisit(mockMvc, "医嘱状态患者", "110105199002020034", "PM",
                "NORMAL");
        MvcResult result = mockMvc.perform(asAll(get("/api/cln/orders")
                        .queryParam("visitId", visitId).queryParam("status", "ALL"),
                        DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isBadRequest()).andReturn();
        assertEquals("FL210131", errorCode(result));
    }

    @Test
    void orderAndVisitReadsAreTenantIsolated() throws Exception {
        String visitId = inProgressVisit(mockMvc, "跨租户患者", "11010519900303004X", "NIGHT",
                "NORMAL");
        mockMvc.perform(asAll(post("/api/cln/orders").contentType("application/json")
                        .content(json(Map.of("visitId", visitId,
                                "orders", List.of(orderLine("LAB", "mci_demo_cbc")))))
                        .header("Idempotency-Key", idem()), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk());
        mockMvc.perform(asScoped(get("/api/cln/orders").queryParam("visitId", visitId),
                        "tnt_other", DOCTOR, "TENANT_ADMIN", ClnTestSupport.CAMPUS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(asScoped(get("/api/cln/visits").queryParam("keyword", visitId),
                        "tnt_other", DOCTOR, "TENANT_ADMIN", ClnTestSupport.CAMPUS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(asScoped(get("/api/cln/visits/" + visitId),
                        "tnt_other", DOCTOR, "TENANT_ADMIN", ClnTestSupport.CAMPUS))
                .andExpect(status().isNotFound());
    }

    @Test
    void campusScopeIsEnforcedOnReads() throws Exception {
        String visitId = inProgressVisit(mockMvc, "院区越权患者", "110105199004040055", "AM",
                "EXPERT");
        // 其他院区：数据范围收敛为 0 条
        mockMvc.perform(as(get("/api/cln/orders").queryParam("visitId", visitId), DOCTOR,
                        "CLN_DOCTOR", "cmp_other", ClnTestSupport.ALL_PERMISSIONS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(as(get("/api/cln/visits")
                        .queryParam("departmentId", ClnTestSupport.DEPT), DOCTOR, "CLN_DOCTOR",
                        "cmp_other", ClnTestSupport.ALL_PERMISSIONS.split(",")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        // 受限角色未携带院区头 → 403（不给隐式全院区权限）
        MvcResult orders = mockMvc.perform(as(get("/api/cln/orders")
                        .queryParam("visitId", visitId), DOCTOR, "CLN_DOCTOR", null,
                        ClnTestSupport.ALL_PERMISSIONS.split(",")))
                .andExpect(status().isForbidden()).andReturn();
        assertEquals("FL210431", errorCode(orders));
        MvcResult visits = mockMvc.perform(as(get("/api/cln/visits")
                        .queryParam("departmentId", ClnTestSupport.DEPT), DOCTOR, "CLN_DOCTOR",
                        null, ClnTestSupport.ALL_PERMISSIONS.split(",")))
                .andExpect(status().isForbidden()).andReturn();
        assertEquals("FL210421", errorCode(visits));
    }

    @Test
    void visitListSupportsDepartmentDoctorStatusAndTimeFilters() throws Exception {
        String visitId = inProgressVisit(mockMvc, "就诊筛选患者", "110105199005050060", "PM",
                "EXPERT");
        mockMvc.perform(asAll(get("/api/cln/visits")
                        .queryParam("departmentId", ClnTestSupport.DEPT)
                        .queryParam("doctorId", DOCTOR)
                        .queryParam("status", "IN_PROGRESS")
                        .queryParam("visitDate", LocalDate.now().toString())
                        .queryParam("keyword", visitId)
                        .queryParam("page", "1").queryParam("size", "10"), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].visitId").value(visitId))
                .andExpect(jsonPath("$.data.items[0].status").value("IN_PROGRESS"));
        mockMvc.perform(asAll(get("/api/cln/visits")
                        .queryParam("departmentId", "dep_never_exists"), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        mockMvc.perform(asAll(get("/api/cln/visits")
                        .queryParam("keyword", visitId), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1));
        // 时间区间：未来区间无数据，非法区间 400
        String future = Instant.now().plusSeconds(86400).toString();
        mockMvc.perform(asAll(get("/api/cln/visits").queryParam("from", future),
                        DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
        MvcResult invalid = mockMvc.perform(asAll(get("/api/cln/visits")
                        .queryParam("from", future)
                        .queryParam("to", "2020-01-01T00:00:00Z"), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isBadRequest()).andReturn();
        assertEquals("FL210121", errorCode(invalid));
        mockMvc.perform(asAll(get("/api/cln/visits/" + visitId), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.visitId").value(visitId));
    }

    @Test
    void orderReadRequiresPermission() throws Exception {
        String visitId = inProgressVisit(mockMvc, "医嘱越权患者", "110105199006060076", "NIGHT",
                "EXPERT");
        mockMvc.perform(as(get("/api/cln/orders").queryParam("visitId", visitId),
                        CASHIER, "CLN_CASHIER", ClnTestSupport.CAMPUS))
                .andExpect(status().isForbidden());
    }

    private Map<String, Object> orderLine(String type, String itemId) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("orderType", type);
        line.put("chargeItemId", itemId);
        line.put("quantity", 1);
        line.put("priority", "ROUTINE");
        if ("PRESCRIPTION".equals(type)) {
            line.put("dosage", 1);
            line.put("frequency", "TID");
            line.put("route", "ORAL");
            line.put("days", 3);
        }
        return line;
    }

    @Test
    void orderListTotalMatchesPersistedRows() throws Exception {
        String visitId = inProgressVisit(mockMvc, "计数一致性患者", "110105199007070081", "AM",
                "EMERGENCY");
        mockMvc.perform(asAll(post("/api/cln/orders").contentType("application/json")
                        .content(json(Map.of("visitId", visitId, "orders", List.of(
                                orderLine("LAB", "mci_demo_cbc"),
                                orderLine("EXAM", "mci_demo_ct"),
                                orderLine("TREATMENT", "mci_demo_nurse")))))
                        .header("Idempotency-Key", idem()), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk());
        MvcResult page = mockMvc.perform(asAll(get("/api/cln/orders")
                        .queryParam("visitId", visitId), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
        int total = data(page).path("total").asInt();
        Integer persisted = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_order WHERE tenant_id = ? AND visit_id = ?
                """, Integer.class, TENANT, visitId);
        assertEquals(persisted, total);
        assertEquals(3, total);
        assertTrue(data(page).path("items").size() >= 1);
    }
}
