package com.fenglin.cloud.bi;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;

import static com.fenglin.cloud.bi.BiTestSupport.as;
import static org.mockito.ArgumentMatchers.argThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * BI 报表导出属于数据外发操作，必须留痕（BI_REPORT_EXPORT）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:bi_audit;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class BiExportAuditTest {

    private static final String REPORT = "rpt_region_tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AuditClient auditClient;

    @Test
    void exportWritesAuditEvent() throws Exception {
        mockMvc.perform(as(get("/api/bi/reports/" + REPORT + "/export"),
                        "tnt_demo", "u_bi_export", "DATA_ANALYST",
                        BiTestSupport.ALL_PERMISSIONS.split(",")))
                .andExpect(status().isOk());

        Mockito.verify(auditClient).record(argThat((AuditEvent event) -> event != null
                && "BI_REPORT_EXPORT".equals(event.action())
                && REPORT.equals(event.objectId())
                && event.detail() != null && event.detail().contains("字节数=")));
    }
}
