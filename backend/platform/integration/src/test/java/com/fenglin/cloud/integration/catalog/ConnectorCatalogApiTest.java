package com.fenglin.cloud.integration.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;

import com.fenglin.cloud.integration.IntegrationApiTestSupport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 目录验收：15 个首发连接器可查、按域过滤、对象/字段/认证元数据完整（AC-02-01）。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "fl.integration.sync.mode=SYNC",
        "fl.integration.sync.scheduler-enabled=false",
        "fl.integration.webhook.worker-enabled=false",
        "fl.integration.health.scheduler-enabled=false",
        "fl.integration.security.allow-insecure-localhost=true",
        "fl.security.crypto-salt=test-salt-0123456789"
})
class ConnectorCatalogApiTest extends IntegrationApiTestSupport {

    @Test
    void listsFifteenFirstBatchConnectors() {
        String tenant = tenant();
        ResponseEntity<String> response = call(HttpMethod.GET,
                "/api/admin/connectors/catalog?page=1&size=50", null, tenant);
        JsonNode data = data(response, 200);
        assertEquals(15, data.path("page").path("total").asInt());
        assertEquals(15, data.path("items").size());
        JsonNode pos = null;
        for (JsonNode item : data.path("items")) {
            if ("pos-rest".equals(item.path("connectorCode").asText())) {
                pos = item;
            }
        }
        assertEquals("RETAIL", pos.path("domain").asText());
        assertEquals("REST", pos.path("protocol").asText());
        assertTrue(pos.path("certified").asBoolean());
        assertEquals(5, pos.path("objectCount").asInt());
    }

    @Test
    void filtersByDomainAndProtocol() {
        String tenant = tenant();
        JsonNode healthcare = data(call(HttpMethod.GET,
                "/api/admin/connectors/catalog?domain=HEALTHCARE", null, tenant), 200);
        assertEquals(3, healthcare.path("page").path("total").asInt());

        JsonNode jdbc = data(call(HttpMethod.GET,
                "/api/admin/connectors/catalog?protocol=JDBC", null, tenant), 200);
        assertEquals(1, jdbc.path("page").path("total").asInt());
        assertEquals("erp-jdbc", jdbc.path("items").get(0).path("connectorCode").asText());
    }

    @Test
    void exposesObjectSchemaForMappingValidation() {
        String tenant = tenant();
        JsonNode detail = data(call(HttpMethod.GET,
                "/api/admin/connectors/catalog/his-fhir", null, tenant), 200);
        assertEquals("FHIR", detail.path("protocol").asText());
        assertEquals(5, detail.path("objects").size());
        JsonNode patient = detail.path("objects").get(0);
        assertEquals("patient", patient.path("objectCode").asText());
        assertTrue(patient.path("fields").size() >= 5);
        assertTrue(detail.path("authTypes").toString().contains("MTLS"));

        ResponseEntity<String> missing = call(HttpMethod.GET,
                "/api/admin/connectors/catalog/not-exists", null, tenant);
        assertEquals(404, missing.getStatusCode().value());
    }
}
