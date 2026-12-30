package com.fenglin.cloud.edu;

import java.sql.Date;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.edu.service.StudentService;

import static com.fenglin.cloud.edu.EduTestSupport.as;
import static com.fenglin.cloud.edu.EduTestSupport.asAll;
import static com.fenglin.cloud.edu.EduTestSupport.errorCode;
import static com.fenglin.cloud.edu.EduTestSupport.idem;
import static com.fenglin.cloud.edu.EduTestSupport.json;
import static com.fenglin.cloud.edu.EduTestSupport.postOk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 学籍状态流转：欠费注册门禁、未来异动只生效一次、非法流转、同生效日互斥、毕业条件、开放查询脱敏。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:edu_student;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=20000",
        "fl.audit.base-url=",
        "fl.edu.scheduler.enabled=false"
})
@AutoConfigureMockMvc
class EduStudentStatusTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StudentService studentService;

    @Test
    void termRegistrationIsBlockedByArrearsUnlessOverridden() throws Exception {
        Map<String, Object> student = enroll("欠费注册学生", "110105200806060022", "510401");
        String studentId = String.valueOf(student.get("studentId"));
        jdbc.update("UPDATE edu_student SET fee_status = 'ARREARS' WHERE tenant_id = ? AND id = ?",
                EduTestSupport.TENANT, studentId);
        String nextTerm = nextTerm();

        var blocked = mockMvc.perform(asAll(post("/api/edu/students/" + studentId
                        + "/registrations").contentType("application/json")
                        .header("Idempotency-Key", idem())
                        .content(json(Map.of("term", nextTerm))))
                ).andExpect(status().isUnprocessableEntity()).andReturn();
        assertEquals("FL220611", errorCode(blocked), "欠费学生注册应被 FL220611 拦截");

        mockMvc.perform(asAll(post("/api/edu/students/" + studentId + "/registrations")
                        .param("ignoreFeeGate", "true")
                        .contentType("application/json")
                        .header("Idempotency-Key", idem())
                        .content(json(Map.of("term", nextTerm))))
                ).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.registrationStatus").value("REGISTERED"))
                .andExpect(jsonPath("$.data.term").value(nextTerm));
        Integer snapshots = jdbc.queryForObject("""
                SELECT COUNT(*) FROM edu_student_status WHERE tenant_id = ? AND student_id = ?
                  AND term = ? AND registration_status = 'REGISTERED'
                """, Integer.class, EduTestSupport.TENANT, studentId, nextTerm);
        assertEquals(1, snapshots, "特批注册应落一条学期快照");
    }

    @Test
    void futureStatusChangeAppliesExactlyOnce() throws Exception {
        Map<String, Object> student = enroll("未来休学学生", "110105200807070020", "510402");
        String studentId = String.valueOf(student.get("studentId"));
        String changeId = readData(postOk(mockMvc, "/api/edu/students/" + studentId
                + "/status-changes", statusChangeBody("SUSPEND",
                LocalDate.now().plusDays(5).toString(), Map.of("suspendReason", "MEDICAL"))),
                "changeId");
        postOk(mockMvc, "/api/edu/students/" + studentId + "/status-changes/" + changeId
                + "/approve", json(Map.of("decision", "APPROVE", "comment", "同意休学")));
        assertEquals("APPROVED", jdbc.queryForObject("""
                SELECT approval_status FROM edu_status_change WHERE tenant_id = ? AND id = ?
                """, String.class, EduTestSupport.TENANT, changeId),
                "未到生效日的异动应停留在 APPROVED");

        jdbc.update("""
                UPDATE edu_status_change SET effective_date = ? WHERE tenant_id = ? AND id = ?
                """, Date.valueOf(LocalDate.now()), EduTestSupport.TENANT, changeId);
        assertEquals(1, studentService.applyDueStatusChanges(EduTestSupport.TENANT),
                "到点异动应生效一次");
        assertEquals(0, studentService.applyDueStatusChanges(EduTestSupport.TENANT),
                "重复调度不得再次生效");
        assertEquals("SUSPENDED", studentColumn(studentId, "status"));
        Integer events = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE tenant_id = ?
                  AND topic = 'fl.edu.student.status_changed.v1'
                """, Integer.class, EduTestSupport.TENANT);
        assertEquals(1, events, "状态变更事件只能投递一次");
    }

    @Test
    void illegalTransitionsAreRejected() throws Exception {
        Map<String, Object> student = enroll("非法流转学生", "110105200808080029", "510403");
        String studentId = String.valueOf(student.get("studentId"));

        var resume = mockMvc.perform(asAll(post("/api/edu/students/" + studentId + "/status-changes")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(statusChangeBody("RESUME", LocalDate.now().toString(),
                                Map.of("reason", "未休学不得复学")))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("FL220211", errorCode(resume), "非休学状态复学应返回 FL220211");

        String withdrawId = readData(postOk(mockMvc, "/api/edu/students/" + studentId
                + "/status-changes", statusChangeBody("WITHDRAW", LocalDate.now().toString(),
                Map.of("withdrawReason", "PERSONAL"))), "changeId");
        postOk(mockMvc, "/api/edu/students/" + studentId + "/status-changes/" + withdrawId
                + "/approve", json(Map.of("decision", "APPROVE", "comment", "同意退学")));
        assertEquals("WITHDRAWN", studentColumn(studentId, "status"));

        var afterTerminal = mockMvc.perform(asAll(post("/api/edu/students/" + studentId
                        + "/status-changes").contentType("application/json")
                        .header("Idempotency-Key", idem())
                        .content(statusChangeBody("MAJOR_TRANSFER",
                                LocalDate.now().plusDays(1).toString(),
                                Map.of("toMajor", "510499")))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("FL220211", errorCode(afterTerminal), "终态学籍不得再发起异动");
    }

    @Test
    void sameEffectiveDateStatusChangeIsRejected() throws Exception {
        Map<String, Object> student = enroll("重复异动学生", "110105200809090027", "510404");
        String studentId = String.valueOf(student.get("studentId"));
        String effective = LocalDate.now().plusDays(10).toString();
        postOk(mockMvc, "/api/edu/students/" + studentId + "/status-changes",
                statusChangeBody("MAJOR_TRANSFER", effective, Map.of("toMajor", "510405")));
        var conflict = mockMvc.perform(asAll(post("/api/edu/students/" + studentId
                        + "/status-changes").contentType("application/json")
                        .header("Idempotency-Key", idem())
                        .content(statusChangeBody("MAJOR_TRANSFER", effective,
                                Map.of("toMajor", "510406")))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("FL220213", errorCode(conflict), "同学生同生效日只允许一条在办异动");
    }

    @Test
    void duplicateStudentProfileIsRejected() throws Exception {
        Map<String, Object> student = enroll("重复学籍学生", "110105200810100025", "510407");
        String studentId = String.valueOf(student.get("studentId"));
        String idCard = jdbc.queryForObject("""
                SELECT id_card_encrypted FROM edu_student WHERE tenant_id = ? AND id = ?
                """, String.class, EduTestSupport.TENANT, studentId);

        var duplicated = mockMvc.perform(asAll(post("/api/edu/students")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(EduTestSupport.studentBody("重复学籍学生",
                                "110105200810100025", "510407"))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("FL220212", errorCode(duplicated), "同证件同层次重复建档应返回 FL220212");
        assertFalse(idCard == null || idCard.isBlank(), "证件号必须密文存储");
    }

    @Test
    void graduationIsBlockedByFeeAndCredits() throws Exception {
        Map<String, Object> student = enroll("毕业审核学生", "110105200811110023", "510408");
        String studentId = String.valueOf(student.get("studentId"));
        jdbc.update("UPDATE edu_student SET fee_status = 'ARREARS' WHERE tenant_id = ? AND id = ?",
                EduTestSupport.TENANT, studentId);
        var created = mockMvc.perform(asAll(post("/api/edu/students/" + studentId + "/graduation")
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("term", EduTestSupport.currentTerm(),
                                "graduationType", "NORMAL", "creditsOk", false,
                                "manualMaterialsOk", true)))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.auditStatus").value("PENDING"))
                .andExpect(jsonPath("$.data.checks.feeOk").value(false))
                .andExpect(jsonPath("$.data.checks.creditsOk").value(false))
                .andReturn();
        assertEquals(2, EduTestSupport.data(created).path("blockingReasons").size(),
                "欠费+学分不足应返回 2 条阻断原因");

        var approve = mockMvc.perform(asAll(post("/api/edu/students/" + studentId
                        + "/graduation/approve").contentType("application/json")
                        .header("Idempotency-Key", idem())
                        .content(json(Map.of("decision", "APPROVE", "comment", "同意毕业")))))
                .andExpect(status().isUnprocessableEntity()).andReturn();
        assertEquals("FL220611", errorCode(approve), "条件不满足禁止审批通过");
    }

    @Test
    void openStatusMasksPersonalData() throws Exception {
        Map<String, Object> student = enroll("开放查询学生", "110105200812120021", "510409");
        var result = mockMvc.perform(asAll(get("/open/v1/edu/students/"
                        + student.get("studentId") + "/status")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentNo").value(String.valueOf(student.get("studentNo"))))
                .andReturn();
        String masked = EduTestSupport.data(result).path("nameMasked").asText();
        assertTrue(masked.endsWith("*"), "开放接口姓名必须脱敏");
        assertFalse(EduTestSupport.body(result).contains("idCard"), "开放接口不得返回证件号字段");
    }

    @Test
    void studentUpdateRequiresVersionAndSensitivePermission() throws Exception {
        Map<String, Object> student = enroll("修改资料学生", "110105200813130020", "510410");
        String studentId = String.valueOf(student.get("studentId"));
        var forbidden = mockMvc.perform(as(patch("/api/edu/students/" + studentId)
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .content(json(Map.of("name", "改名"))), "u_edu_clerk", "EDU_CLERK",
                        EduTestSupport.CAMPUS, "edu:student:write"))
                .andExpect(status().isForbidden()).andReturn();
        assertEquals("FL220411", errorCode(forbidden), "改姓名需 edu:student:status 权限");

        var stale = mockMvc.perform(asAll(patch("/api/edu/students/" + studentId)
                        .contentType("application/json").header("Idempotency-Key", idem())
                        .header("If-Match", "999")
                        .content(json(Map.of("classId", "cls_new", "version", 999)))))
                .andExpect(status().isConflict()).andReturn();
        assertEquals("FL220311", errorCode(stale), "版本不一致应返回 FL220311");
    }

    // ---------------------------------------------------------------- 辅助

    private Map<String, Object> enroll(String name, String idCard, String majorCode)
            throws Exception {
        String planId = EduTestSupport.createPublishedPlan(mockMvc, 10, majorCode);
        return EduTestSupport.enrollStudent(mockMvc, name, idCard, planId, majorCode);
    }

    private String nextTerm() {
        String[] parts = EduTestSupport.currentTerm().split("-");
        int start = Integer.parseInt(parts[0]);
        if ("1".equals(parts[2])) {
            return start + "-" + (start + 1) + "-2";
        }
        return (start + 1) + "-" + (start + 2) + "-1";
    }

    private String statusChangeBody(String type, String effectiveDate, Map<String, String> extra) {
        Map<String, Object> body = new HashMap<>();
        body.put("changeType", type);
        body.put("effectiveDate", effectiveDate);
        body.put("reason", "测试异动");
        body.putAll(extra);
        return json(body);
    }

    private String readData(MvcResult result, String field)
            throws Exception {
        return EduTestSupport.data(result).path(field).asText();
    }

    private String studentColumn(String studentId, String column) {
        return jdbc.queryForObject("SELECT " + column + " FROM edu_student WHERE tenant_id = ?"
                + " AND id = ?", String.class, EduTestSupport.TENANT, studentId);
    }
}
