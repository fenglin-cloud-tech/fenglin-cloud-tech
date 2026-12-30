package com.fenglin.cloud.mom;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 产能负荷与简化 APS 排程：有限产能（日占用不超过可用工时）、优先级规则、工序顺序衔接。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mom_aps;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class MomCapacityApsTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_mom_aps";
    private static final String[] PERMS = {"mom:bom:read", "mom:plan:read", "mom:plan:write",
            "mom:plan:run"};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void capacityLoadRespectsFiniteWorkCenterCalendar() throws Exception {
        mockMvc.perform(MomTestSupport.as(post("/api/mom/capacity/loads")
                                .contentType("application/json")
                                .content(MomTestSupport.capacityBody("mrp_demo_001")),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].workCenterCode").isNotEmpty())
                .andExpect(jsonPath("$.data[0].loadRate").isNumber());

        Integer overLoaded = jdbc.queryForObject("SELECT COUNT(*) FROM mom_capacity_load"
                + " WHERE tenant_id = ? AND source_ref = 'mrp_demo_001'"
                + " AND required_minutes > available_minutes", Integer.class, TENANT);
        assertEquals(0, overLoaded);

        BigDecimal totalRequired = jdbc.queryForObject("SELECT SUM(required_minutes)"
                + " FROM mom_capacity_load WHERE tenant_id = ? AND source_ref = 'mrp_demo_001'"
                + " AND work_center_id = 'wc_demo_cut'", BigDecimal.class, TENANT);
        // 成品 100 台下料 190 分钟 + 半成品 215 件贴片 197 分钟
        assertEquals(0, new BigDecimal("387.00").compareTo(totalRequired));
    }

    @Test
    void apsSchedulesOperationsInSequenceWithinCapacity() throws Exception {
        MvcResult result = mockMvc.perform(MomTestSupport.as(post("/api/mom/schedules")
                                .contentType("application/json")
                                .content(MomTestSupport.scheduleBody("mrp_demo_001", "2026-12-21")),
                        TENANT, USER, "PRODUCTION_PLANNER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.orderCount").value(2))
                .andExpect(jsonPath("$.data.operationCount").value(5))
                .andReturn();

        JsonNode items = objectMapper.readTree(result.getResponse().getContentAsString())
                .path("data").path("items");
        assertEquals(5, items.size());

        // 每道工序的计划窗口必须覆盖其定额工时（有限产能下可能跨多个工作日）
        items.forEach(item -> {
            Instant start = Instant.parse(item.path("plannedStart").asText());
            Instant end = Instant.parse(item.path("plannedEnd").asText());
            long windowMinutes = Duration.between(start, end).toMinutes();
            assertTrue(windowMinutes >= item.path("requiredMinutes").decimalValue().longValue(),
                    item.path("operationCode").asText() + " 计划窗口不足定额工时");
        });

        Integer outOfOrder = jdbc.queryForObject("SELECT COUNT(*) FROM mom_schedule a"
                + " JOIN mom_schedule b ON a.order_no = b.order_no AND a.operation_seq < b.operation_seq"
                + " WHERE a.tenant_id = ? AND a.schedule_no = b.schedule_no"
                + " AND a.planned_end > b.planned_start", Integer.class, TENANT);
        assertEquals(0, outOfOrder, "同一工单工序必须按顺序衔接");

        String firstOrder = items.get(0).path("orderNo").asText();
        assertTrue(firstOrder.startsWith("PLO-"), firstOrder);
        assertTrue(items.get(0).path("plannedStart").asText().startsWith("2026-12-21"), "应按时序正排");
    }
}
