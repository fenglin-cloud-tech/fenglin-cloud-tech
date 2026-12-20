package com.fenglin.cloud.eam;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static com.fenglin.cloud.eam.EamTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 设施与空间权限点：eam:facility:read / eam:facility:write / eam:facility:book /
 * eam:visitor:read / eam:visitor:write 读写与预约分离。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:eam_facility_permission;MODE=PostgreSQL;"
                + "DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class EamFacilityPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void facilityReadRequiresPermission() throws Exception {
        mockMvc.perform(as(get("/api/eam/facility/buildings"), "tnt_demo", "u_none", "EMPLOYEE"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/eam/facility/buildings"), "tnt_demo", "u_reader",
                        "EMPLOYEE", "eam:facility:read"))
                .andExpect(status().isOk());
    }

    @Test
    void facilityWriteRequiresPermission() throws Exception {
        mockMvc.perform(as(post("/api/eam/facility/workstations"), "tnt_demo", "u_reader",
                        "EMPLOYEE", "eam:facility:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"floorId\":\"flr_demo_sz8\",\"code\":\"WS-SZ-901\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/eam/facility/workstations"), "tnt_demo", "u_writer",
                        "OA_ADMIN", "eam:facility:read", "eam:facility:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"floorId\":\"flr_demo_sz8\",\"code\":\"WS-SZ-902\","
                                + "\"seatType\":\"FLEX\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("VACANT"));
    }

    @Test
    void bookingRequiresDedicatedPermission() throws Exception {
        String body = """
                {"meetingRoomId":"mr_demo_801","title":"权限校验会议","organizerName":"测试用户",
                 "bookingDate":"%s","startTime":"14:00","endTime":"15:00","attendeeCount":4}
                """.formatted(LocalDate.now().plusDays(2));
        mockMvc.perform(as(post("/api/eam/facility/bookings"), "tnt_demo", "u_reader",
                        "EMPLOYEE", "eam:facility:read", "eam:facility:write")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/eam/facility/bookings"), "tnt_demo", "u_booker",
                        "EMPLOYEE", "eam:facility:read", "eam:facility:book")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("BOOKED"));
    }

    @Test
    void visitorEndpointsUseVisitorPermissions() throws Exception {
        LocalDateTime start = LocalDateTime.now().plusDays(2).withSecond(0).withNano(0);
        String body = """
                {"visitorName":"权限访客","visitorCompany":"测试公司","hostName":"测试用户",
                 "scheduledStart":"%s","scheduledEnd":"%s"}
                """.formatted(start, start.plusHours(1));

        mockMvc.perform(as(post("/api/eam/facility/visitors"), "tnt_demo", "u_reader",
                        "EMPLOYEE", "eam:facility:read", "eam:facility:write")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/eam/facility/visitors"), "tnt_demo", "u_visitor",
                        "EMPLOYEE", "eam:visitor:read", "eam:visitor:write")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        mockMvc.perform(as(get("/api/eam/facility/visitors"), "tnt_demo", "u_facility",
                        "EMPLOYEE", "eam:facility:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/eam/facility/visitors"), "tnt_demo", "u_visitor",
                        "EMPLOYEE", "eam:visitor:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(5));
    }
}
