package com.fenglin.cloud.eam;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 设施与空间跨租户隔离：楼宇、工位、访客、能耗与物业工单均按 tenant_id 过滤，
 * 跨租户访问返回 404 或不可见。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_facility_tenant;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamFacilityTenantIsolationTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void facilityDataIsTenantScoped() throws Exception {
        assertEquals(3, read(get("/api/eam/facility/buildings"), "tnt_demo").size());
        assertEquals(1, read(get("/api/eam/facility/buildings"), "tnt_second").size(),
                "第二租户只看到自己的楼宇");

        mockMvc.perform(as(get("/api/eam/facility/buildings/bld_demo_hq"), "tnt_second",
                        "u_second", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        assertEquals(13, read(get("/api/eam/facility/workstations"), "tnt_demo").size());
        assertEquals(2, read(get("/api/eam/facility/workstations"), "tnt_second").size());

        JsonNode secondOccupancy = read(get("/api/eam/facility/occupancy"), "tnt_second");
        assertEquals(2, secondOccupancy.path("totalSeats").asInt());
        assertEquals(1, secondOccupancy.path("occupiedSeats").asInt());

        assertEquals(4, read(get("/api/eam/facility/meeting-rooms"), "tnt_demo").size());
        assertEquals(1, read(get("/api/eam/facility/meeting-rooms"), "tnt_second").size());

        assertEquals(4, read(get("/api/eam/facility/visitors"), "tnt_demo")
                .path("total").asInt());
        assertEquals(1, read(get("/api/eam/facility/visitors"), "tnt_second")
                .path("total").asInt());

        assertEquals(4, read(get("/api/eam/facility/energy-meters"), "tnt_demo").size());
        assertEquals(1, read(get("/api/eam/facility/energy-meters"), "tnt_second").size());

        assertEquals(5, read(get("/api/eam/facility/work-orders"), "tnt_demo")
                .path("total").asInt());
        assertEquals(1, read(get("/api/eam/facility/work-orders"), "tnt_second")
                .path("total").asInt());

        mockMvc.perform(as(get("/api/eam/facility/work-orders/wo_demo_001"), "tnt_second",
                        "u_second", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound());

        mockMvc.perform(as(get("/api/eam/facility/visitors/vis_demo_001"), "tnt_second",
                        "u_second", "TENANT_ADMIN", EamTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound());
    }

    private JsonNode read(MockHttpServletRequestBuilder builder, String tenantId) throws Exception {
        var request = as(builder, tenantId, "u_" + tenantId, "TENANT_ADMIN",
                EamTestSupport.ALL_PERMISSIONS);
        String response = mockMvc.perform(request).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response).path("data");
    }
}
