package com.fenglin.cloud.edu;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.LinkedHashMap;
import java.util.Map;

import static com.fenglin.cloud.edu.EduTestSupport.as;
import static com.fenglin.cloud.edu.EduTestSupport.asAll;
import static com.fenglin.cloud.edu.EduTestSupport.errorCode;
import static com.fenglin.cloud.edu.EduTestSupport.idem;
import static com.fenglin.cloud.edu.EduTestSupport.json;
import static com.fenglin.cloud.edu.EduTestSupport.postOk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 排课与考务：教师/班级/教室三维冲突、单双周不误报、教室容量、调课留痕、发布可见性、跨校区越权。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:edu_academic;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=20000",
        "fl.audit.base-url=",
        "fl.edu.scheduler.enabled=false"
})
@AutoConfigureMockMvc
class EduScheduleConflictTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void teacherConflictIsRejectedAndRecorded() throws Exception {
        String firstClass = newClass("T1", "521001");
        String secondClass = newClass("T2", "521002");
        String scheduleId = createSchedule(firstClass, "t_001", "r_101", 1, 1, 2, "ALL");
        var conflict = mockMvc.perform(asAll(post("/api/edu/academic/schedules")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(EduTestSupport.scheduleBody(secondClass, "t_001", "r_102", 1, 1, 2,
                                "ALL"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL220221"))
                .andReturn();
        assertEquals("TEACHER", EduTestSupport.data(conflict).path("conflicts").path(0)
                .path("conflictType").asText(), "同教师同时段必须报教师冲突");
        Integer schedules = jdbc.queryForObject("""
                SELECT COUNT(*) FROM edu_schedule WHERE tenant_id = ? AND class_id = ?
                """, Integer.class, EduTestSupport.TENANT, secondClass);
        assertEquals(0, schedules, "冲突排课不得落库");
        Integer conflictRows = jdbc.queryForObject("""
                SELECT COUNT(*) FROM edu_schedule_conflict WHERE tenant_id = ?
                  AND conflict_type = 'TEACHER' AND conflicting_schedule_id = ?
                """, Integer.class, EduTestSupport.TENANT, scheduleId);
        assertTrue(conflictRows >= 1, "冲突必须留痕到 edu_schedule_conflict");
        assertNotEquals("", scheduleId);
    }

    @Test
    void classConflictIsRejected() throws Exception {
        String classId = newClass("C1", "521003");
        createSchedule(classId, "t_001", "r_201", 2, 3, 4, "ALL");
        var conflict = mockMvc.perform(asAll(post("/api/edu/academic/schedules")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(EduTestSupport.scheduleBody(classId, "t_002", "r_202", 2, 3, 4,
                                "ALL"))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("CLASS", EduTestSupport.data(conflict).path("conflicts").path(0)
                .path("conflictType").asText(), "同班级同时段必须报班级冲突");
    }

    @Test
    void roomConflictIsRejected() throws Exception {
        String firstClass = newClass("R1", "521004");
        String secondClass = newClass("R2", "521005");
        createSchedule(firstClass, "t_001", "r_301", 3, 5, 6, "ALL");
        var conflict = mockMvc.perform(asAll(post("/api/edu/academic/schedules")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(EduTestSupport.scheduleBody(secondClass, "t_002", "r_301", 3, 5, 6,
                                "ALL"))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("ROOM", EduTestSupport.data(conflict).path("conflicts").path(0)
                .path("conflictType").asText(), "同教室同时段必须报教室冲突");
    }

    @Test
    void oddAndEvenWeeksDoNotConflict() throws Exception {
        String oddClass = newClass("O1", "521006");
        String evenClass = newClass("O2", "521007");
        String allClass = newClass("O3", "521008");
        createSchedule(oddClass, "t_009", "r_401", 4, 1, 2, "ODD");
        createSchedule(evenClass, "t_009", "r_401", 4, 1, 2, "EVEN");

        var conflict = mockMvc.perform(asAll(post("/api/edu/academic/schedules")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(EduTestSupport.scheduleBody(allClass, "t_009", "r_401", 4, 1, 2,
                                "ALL"))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals(4, EduTestSupport.data(conflict).path("conflicts").size(),
                "ALL 周次应与 ODD/EVEN 两条排课分别在教师与教室维度各报一次冲突");
        Integer stored = jdbc.queryForObject("""
                SELECT COUNT(*) FROM edu_schedule WHERE tenant_id = ? AND teacher_id = 't_009'
                  AND status IN ('DRAFT','PUBLISHED')
                """, Integer.class, EduTestSupport.TENANT);
        assertEquals(2, stored, "ODD 与 EVEN 同教师同教室不得误报冲突");
    }

    @Test
    void roomCapacityShortageIsRejected() throws Exception {
        String classId = newClass("CAP", "521009");
        jdbc.update("UPDATE edu_class SET student_count = 62 WHERE tenant_id = ? AND id = ?",
                EduTestSupport.TENANT, classId);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("term", EduTestSupport.currentTerm());
        body.put("classId", classId);
        body.put("teacherId", "t_010");
        body.put("roomId", "r_small");
        body.put("roomText", "小教室");
        body.put("roomCapacity", 40);
        body.put("weekday", 5);
        body.put("periodStart", 1);
        body.put("periodEnd", 2);
        body.put("weekStart", 1);
        body.put("weekEnd", 16);
        body.put("weekPattern", "ALL");
        var result = mockMvc.perform(asAll(post("/api/edu/academic/schedules")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(body))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("FL220222", errorCode(result), "学生数超过教室容量必须拦截");
    }

    @Test
    void publishAndAdjustKeepsTimetableVisibilityAndHistory() throws Exception {
        String classId = newClass("PUB", "521010");
        String scheduleId = createSchedule(classId, "t_011", "r_501", 1, 3, 4, "ALL");

        mockMvc.perform(as(get("/api/edu/academic/timetables")
                        .param("term", EduTestSupport.currentTerm())
                        .param("classId", classId),
                        "u_student", "EDU_STUDENT", EduTestSupport.CAMPUS, "edu:academic:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0));

        postOk(mockMvc, "/api/edu/academic/schedules/publish",
                json(Map.of("term", EduTestSupport.currentTerm(),
                        "classIds", java.util.List.of(classId))));

        mockMvc.perform(as(get("/api/edu/academic/timetables")
                        .param("term", EduTestSupport.currentTerm())
                        .param("classId", classId),
                        "u_student", "EDU_STUDENT", EduTestSupport.CAMPUS, "edu:academic:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1));

        var adjusted = mockMvc.perform(asAll(post("/api/edu/academic/schedules/" + scheduleId
                        + "/adjust")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("weekday", 2, "reason", "教师调课")))))
                .andExpect(status().isOk()).andReturn();
        String newId = EduTestSupport.data(adjusted).path("scheduleId").asText();
        assertNotEquals(scheduleId, newId, "调课必须生成新记录");
        assertEquals(scheduleId, EduTestSupport.data(adjusted).path("supersedesScheduleId").asText());
        Map<String, Object> old = jdbc.queryForMap("""
                SELECT status, superseded_by FROM edu_schedule WHERE tenant_id = ? AND id = ?
                """, EduTestSupport.TENANT, scheduleId);
        assertEquals("ADJUSTED", old.get("status"));
        assertEquals(newId, old.get("superseded_by"));
        Integer logs = jdbc.queryForObject("""
                SELECT COUNT(*) FROM edu_schedule_log WHERE tenant_id = ? AND schedule_id = ?
                """, Integer.class, EduTestSupport.TENANT, scheduleId);
        assertTrue(logs >= 2, "调课需留痕（CREATE + ADJUST）");
    }

    @Test
    void crossCampusScheduleIsForbidden() throws Exception {
        String classId = newClass("X1", "521011");
        var result = mockMvc.perform(as(post("/api/edu/academic/schedules")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(EduTestSupport.scheduleBody(classId, "t_012", "r_601", 1, 1, 2,
                                "ALL")),
                        "u_academic", "EDU_ACADEMIC_OFFICER", EduTestSupport.CAMPUS_OTHER,
                        "edu:academic:schedule"))
                .andExpect(status().isForbidden()).andReturn();
        assertEquals("FL220421", errorCode(result), "跨校区排课必须返回 FL220421");
    }

    // ---------------------------------------------------------------- 辅助

    private String newClass(String tag, String majorCode) throws Exception {
        String courseId = EduTestSupport.createCourse(mockMvc, "C" + tag,
                "课程" + tag);
        String planId = EduTestSupport.createApprovedTeachingPlan(mockMvc, courseId, majorCode,
                "2026");
        return EduTestSupport.createTeachingClass(mockMvc, "教学班" + tag, courseId, planId,
                majorCode, 60);
    }

    private String createSchedule(String classId, String teacherId, String roomId, int weekday,
                                  int periodStart, int periodEnd, String pattern) throws Exception {
        var result = mockMvc.perform(asAll(post("/api/edu/academic/schedules")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(EduTestSupport.scheduleBody(classId, teacherId, roomId, weekday,
                                periodStart, periodEnd, pattern))))
                .andExpect(status().isOk()).andReturn();
        return EduTestSupport.data(result).path("scheduleId").asText();
    }
}
