package com.fenglin.intelligence.service;

import com.fenglin.common.tenant.TenantContext;
import com.fenglin.intelligence.client.WorkflowClient;
import com.fenglin.intelligence.mapper.CommonsMapper;
import com.fenglin.intelligence.mapper.KnowledgeMapper;
import com.fenglin.intelligence.support.IntelligenceAudit;
import com.fenglin.intelligence.support.IntelligenceCrypto;
import com.fenglin.intelligence.support.IntelligenceIdempotency;
import com.fenglin.intelligence.support.JdbcProbeGuard;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class KnowledgeServiceDataSourceProbeTest {

    private static final long TENANT = 9001L;

    private final KnowledgeMapper mapper = mock(KnowledgeMapper.class);
    private final KnowledgeService service = new KnowledgeService(
            mapper, mock(CommonsMapper.class), mock(IntelligenceCrypto.class),
            mock(IntelligenceAudit.class), mock(IntelligenceIdempotency.class),
            mock(WorkflowClient.class), new JdbcProbeGuard("postgresql", "localhost,127.0.0.1"));

    @BeforeEach
    void setUp() {
        TenantContext.set(TENANT, 1L, "TEST", "req", false);
    }

    @AfterEach
    void tearDown() {
        TenantContext.clear();
    }

    @Test
    void rejectsJdbcSchemeOutsideWhitelist() {
        Map<String, Object> result = probe("jdbc:mysql://localhost:3306/bi");

        assertThat(result).containsEntry("reachable", false)
                .containsEntry("error_code", "JDBC_SCHEME_NOT_ALLOWED");
    }

    @Test
    void rejectsJdbcHostOutsideWhitelist() {
        Map<String, Object> result = probe("jdbc:postgresql://evil.example.com:5432/bi");

        assertThat(result).containsEntry("reachable", false)
                .containsEntry("error_code", "JDBC_HOST_NOT_ALLOWED");
    }

    @Test
    void rejectsCredentialsEmbeddedInJdbcUrl() {
        Map<String, Object> result = probe("jdbc:postgresql://user:pass@localhost:5432/bi");

        assertThat(result).containsEntry("reachable", false)
                .containsEntry("error_code", "JDBC_CREDENTIALS_FORBIDDEN");
    }

    @Test
    void allowsWhitelistedHostAndOnlyFailsAtConnectionStage() {
        Map<String, Object> result = probe("jdbc:postgresql://localhost:1/bi");

        assertThat(result).doesNotContainKey("error_code");
        assertThat(String.valueOf(result.get("detail"))).doesNotContain("允许列表");
    }

    private Map<String, Object> probe(String endpoint) {
        when(mapper.findDataSourceDetail(TENANT, 1L)).thenReturn(Map.of(
                "connector_type", "JDBC",
                "endpoint", endpoint));
        return service.testDataSource(1L);
    }
}
