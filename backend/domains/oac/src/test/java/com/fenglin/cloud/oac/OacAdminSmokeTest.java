package com.fenglin.cloud.oac;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.oac.OacTestSupport.read;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/**
 * 行政服务端到端冒烟：用车申请→派车→归还、用品领用→出库、行政工单受理→完成。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_admin_smoke;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class OacAdminSmokeTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void metaOptionsExposeAdminDictionaries() throws Exception {
        JsonNode meta = read(mockMvc, get("/api/oac/admin/meta/options"), null);
        assertEquals(6, meta.path("vehicleRequestStatuses").size());
        assertEquals(6, meta.path("visitorStatuses").size());
        assertEquals(5, meta.path("supplyRequestStatuses").size());
        assertEquals(3, meta.path("mealTypes").size());
        assertEquals(6, meta.path("ticketStatuses").size());
        assertEquals(5, meta.path("expenseCategories").size());
    }

    @Test
    void vehicleFlowFromRequestToDispatchAndReturn() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/admin/vehicle-requests"), """
                {"purpose":"冒烟用车","origin":"公司总部","destination":"客户现场",
                 "passengerCount":3,"startTime":"2026-12-25T09:00:00",
                 "endTime":"2026-12-25T12:00:00","departmentId":"dept_demo_rd"}
                """);
        String requestId = created.path("id").asText();
        assertEquals("PENDING", created.path("status").asText());
        assertTrue(created.path("requestNo").asText().startsWith("VR-"));

        JsonNode approved = read(mockMvc,
                post("/api/oac/admin/vehicle-requests/" + requestId + "/approve"), null);
        assertEquals("APPROVED", approved.path("status").asText());
        assertEquals("已批准", approved.path("statusLabel").asText());

        JsonNode dispatched = read(mockMvc,
                post("/api/oac/admin/vehicle-requests/" + requestId + "/dispatch"), """
                        {"vehicleId":"veh_demo_001","driverId":"drv_demo_001","startMileage":20000}
                        """);
        assertEquals("DISPATCHED", dispatched.path("status").asText());
        assertEquals("沪A·FL001", dispatched.path("vehiclePlate").asText());
        assertEquals("王建国", dispatched.path("driverName").asText());

        JsonNode returned = read(mockMvc,
                post("/api/oac/admin/vehicle-requests/" + requestId + "/return"),
                "{\"endMileage\":20120.5}");
        assertEquals("RETURNED", returned.path("status").asText());
        assertEquals(120.5, returned.path("distance").asDouble(), 0.001);

        JsonNode vehicles = read(mockMvc, get("/api/oac/admin/vehicles?status=AVAILABLE"), null);
        assertTrue(vehicles.size() >= 1);
    }

    @Test
    void supplyFlowFromRequestToApprovalAndIssue() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/admin/supply-requests"), """
                {"departmentId":"dept_demo_rd","purpose":"冒烟领用",
                 "warehouseId":"wh_demo_01",
                 "lines":[{"itemId":"sup_demo_001","quantity":2,"scmStockRef":"scm_stock_demo_a4_09"},
                          {"itemId":"sup_demo_002","quantity":3}]}
                """);
        String requestId = created.path("id").asText();
        assertEquals("PENDING", created.path("status").asText());
        assertEquals(2, created.path("lines").size());
        assertEquals(60.50, created.path("totalAmount").asDouble(), 0.001);

        read(mockMvc, post("/api/oac/admin/supply-requests/" + requestId + "/approve"), null);
        JsonNode issued = read(mockMvc,
                post("/api/oac/admin/supply-requests/" + requestId + "/issue"),
                "{\"remark\":\"冒烟出库\"}");
        assertEquals("ISSUED", issued.path("status").asText());
        assertEquals("已出库", issued.path("statusLabel").asText());
        assertEquals(2, issued.path("lines").path(0).path("issuedQuantity").asInt());
        assertTrue(issued.path("issue").path("issueNo").asText().startsWith("SI-"));

        JsonNode issues = read(mockMvc,
                get("/api/oac/admin/supply-issues?requestId=" + requestId), null);
        assertEquals(1, issues.size());
        assertEquals("ISSUED", issues.path(0).path("status").asText());
    }

    @Test
    void ticketFlowFromAcceptToComplete() throws Exception {
        JsonNode created = read(mockMvc, post("/api/oac/admin/tickets"), """
                {"catalogId":"cat_srv_001","title":"冒烟工单：工位照明故障",
                 "description":"工位上方灯管闪烁","priority":"HIGH","location":"B 座 5 层"}
                """);
        String ticketId = created.path("id").asText();
        assertEquals("SUBMITTED", created.path("status").asText());

        JsonNode accepted = read(mockMvc,
                post("/api/oac/admin/tickets/" + ticketId + "/accept"),
                "{\"assigneeId\":\"u_tadmin\",\"assigneeName\":\"租户管理员\"}");
        assertEquals("ACCEPTED", accepted.path("status").asText());
        assertEquals("已受理", accepted.path("statusLabel").asText());

        read(mockMvc, post("/api/oac/admin/tickets/" + ticketId + "/process"),
                "{\"remark\":\"已联系物业更换灯管\"}");
        JsonNode completed = read(mockMvc,
                post("/api/oac/admin/tickets/" + ticketId + "/complete"),
                "{\"solution\":\"已更换灯管并复测正常\",\"rating\":5}");
        assertEquals("COMPLETED", completed.path("status").asText());
        assertEquals("已完成", completed.path("statusLabel").asText());
        assertEquals(5, completed.path("rating").asInt());

        JsonNode detail = read(mockMvc, get("/api/oac/admin/tickets/" + ticketId), null);
        assertEquals(4, detail.path("logs").size());
    }
}
