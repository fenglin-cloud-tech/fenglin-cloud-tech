package com.fenglin.cloud.bi;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.bi.BiTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * CSV 导出与订阅/定时报表：导出内容、运行记录、按时执行与取消。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_export;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiCsvExportTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_bi_export";
    private static final String[] PERMS = BiTestSupport.ALL_PERMISSIONS.split(",");
    private static final String REPORT = "rpt_region_tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void exportsSeededReportAsCsvAndRecordsRun() throws Exception {
        int before = eventCount("fl.bi.report.generated.v1");
        MvcResult result = mockMvc.perform(as(get("/api/bi/reports/" + REPORT + "/export"),
                        TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        assertTrue(result.getResponse().getContentType().startsWith("text/csv"));
        String disposition = result.getResponse().getHeader("Content-Disposition");
        assertTrue(disposition.contains("attachment"));
        String csv = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(csv.startsWith("\uFEFF"), "CSV 应带 UTF-8 BOM");
        assertTrue(csv.contains("区域,渠道,收入,成本,订单量"), csv);
        assertTrue(csv.contains("华东,直销,2700000,1620000,270"), csv);
        assertEquals(4, csv.lines().count(), csv);
        assertEquals(1, eventCount("fl.bi.report.generated.v1") - before);
    }

    @Test
    void scheduleGeneratesReportAndCanBeCancelled() throws Exception {
        String scheduleId = BiTestSupport.readId(mockMvc.perform(as(
                                post("/api/bi/reports/" + REPORT + "/schedules")
                                        .contentType("application/json")
                                        .content("""
                                                {"name":"日报订阅","frequency":"DAILY","format":"CSV",
                                                 "recipients":["bi@example.com"]}
                                                """),
                                TENANT, USER, "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ACTIVE"))
                .andExpect(jsonPath("$.data.frequency").value("DAILY"))
                .andExpect(jsonPath("$.data.recipients.length()").value(1))
                .andReturn());

        mockMvc.perform(as(post("/api/bi/schedules/" + scheduleId + "/run"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.result.rowCount").value(3));
        mockMvc.perform(as(get("/api/bi/reports/" + REPORT + "/schedules"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].lastRunStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.data[0].lastRunAt").isNotEmpty());

        mockMvc.perform(as(post("/api/bi/schedules/" + scheduleId + "/cancel"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"));
        mockMvc.perform(as(post("/api/bi/schedules/" + scheduleId + "/run"), TENANT, USER,
                        "DATA_ANALYST", PERMS))
                .andExpect(status().isConflict());
    }

    private int eventCount(String topic) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM outbox_event WHERE topic = ?",
                Integer.class, topic);
        return value == null ? 0 : value;
    }
}
