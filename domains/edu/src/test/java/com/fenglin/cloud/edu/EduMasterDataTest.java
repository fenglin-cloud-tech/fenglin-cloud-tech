package com.fenglin.cloud.edu;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static com.fenglin.cloud.edu.EduTestSupport.as;
import static com.fenglin.cloud.edu.EduTestSupport.errorCode;
import static com.fenglin.cloud.edu.EduTestSupport.postOk;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static com.fenglin.cloud.edu.EduTestSupport.readField;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 教育主数据接口：校区/学期/年级/课程/班级列表与详情。
 *
 * <p>覆盖：字段契约、分页、空结果、校区数据范围越权（403）、跨租户不可见（0 条/404）、
 * 非法枚举参数（400）。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:edu_master;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.edu.scheduler.enabled=false"
})
@AutoConfigureMockMvc
class EduMasterDataTest {

    private static final String USER = "u_edu_master";
    private static final String[] READ = {"edu:academic:read"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void metaOptionsAggregateCampusDepartmentMajorGradeAndTerm() throws Exception {
        mockMvc.perform(as(get("/api/edu/meta/options"), USER, "EDU_ACADEMIC_MANAGER", null,
                        READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.campuses.length()").value(2))
                .andExpect(jsonPath("$.data.campuses[0].id").value("cmp_main"))
                .andExpect(jsonPath("$.data.campuses[0].campusId").value("cmp_main"))
                .andExpect(jsonPath("$.data.departments.length()").value(2))
                .andExpect(jsonPath("$.data.departments[0].departmentId").value("dep_info"))
                .andExpect(jsonPath("$.data.departments[0].name").value("信息工程学院"))
                .andExpect(jsonPath("$.data.majors.length()").value(1))
                .andExpect(jsonPath("$.data.majors[0].majorCode").value("510201"))
                .andExpect(jsonPath("$.data.grades.length()").value(2))
                .andExpect(jsonPath("$.data.terms.length()").value(1))
                .andExpect(jsonPath("$.data.currentTerm").value("2026-2027-1"));
    }

    @Test
    void campusesSupportKeywordPagingAndDetail() throws Exception {
        mockMvc.perform(as(get("/api/edu/master/campuses"), USER, "EDU_ACADEMIC_MANAGER", null,
                        READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value("cmp_main"))
                .andExpect(jsonPath("$.data.items[0].campusNo").value("CMP-EDU-01"))
                .andExpect(jsonPath("$.data.items[0].name").value("教育测试主校区"))
                .andExpect(jsonPath("$.data.items[0].status").value("ACTIVE"));

        // 分页：size=1 第二页取到 cmp_other（按 campus_no 升序）
        mockMvc.perform(as(get("/api/edu/master/campuses")
                                .param("page", "2").param("size", "1"), USER,
                        "EDU_ACADEMIC_MANAGER", null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.pages").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value("cmp_other"));

        mockMvc.perform(as(get("/api/edu/master/campuses").param("keyword", "主校区"), USER,
                        "EDU_ACADEMIC_MANAGER", null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("cmp_main"));

        mockMvc.perform(as(get("/api/edu/master/campuses/cmp_main"), USER, "EDU_ACADEMIC_MANAGER",
                        null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("教育测试主校区"))
                .andExpect(jsonPath("$.data.contactPhone").value("0571-60002001"));

        // 空结果
        mockMvc.perform(as(get("/api/edu/master/campuses").param("keyword", "不存在"), USER,
                        "EDU_ACADEMIC_MANAGER", null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void campusScopeHidesOtherCampusAndDetailIsForbidden() throws Exception {
        // 非全校角色且只声明 cmp_main：列表只返回主校区
        mockMvc.perform(as(get("/api/edu/master/campuses"), USER, "EDU_TEACHER", "cmp_main", READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("cmp_main"));

        // 详情越权：403
        mockMvc.perform(as(get("/api/edu/master/campuses/cmp_other"), USER, "EDU_TEACHER",
                        "cmp_main", READ))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL220421"));

        // 无任何主数据读取权限：403（不泄露资源是否存在）
        mockMvc.perform(as(get("/api/edu/master/campuses"), USER, "EDU_TEACHER", null,
                        "fin:education:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));
    }

    @Test
    void crossTenantCampusIsInvisible() throws Exception {
        mockMvc.perform(get("/api/edu/master/campuses")
                        .header("X-FL-User", "u_other")
                        .header("X-FL-User-Name", "其它租户用户")
                        .header("X-FL-Tenant", "tnt_other")
                        .header("X-FL-Roles", "EDU_ACADEMIC_MANAGER")
                        .header("X-FL-Perms", "edu:academic:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        // 跨租户详情按不存在处理（404），避免资源探测
        mockMvc.perform(get("/api/edu/master/campuses/cmp_main")
                        .header("X-FL-User", "u_other")
                        .header("X-FL-User-Name", "其它租户用户")
                        .header("X-FL-Tenant", "tnt_other")
                        .header("X-FL-Roles", "EDU_ACADEMIC_MANAGER")
                        .header("X-FL-Perms", "edu:academic:read"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FL220521"));
    }

    @Test
    void semestersAndGradesExposeCurrentAndFilters() throws Exception {
        mockMvc.perform(as(get("/api/edu/master/semesters"), USER, "EDU_REGISTRAR", null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value("sem_edu_001"))
                .andExpect(jsonPath("$.data.items[0].term").value("2026-2027-1"))
                .andExpect(jsonPath("$.data.items[0].current").value(true))
                .andExpect(jsonPath("$.data.items[0].startDate").value("2026-08-25"));

        mockMvc.perform(as(get("/api/edu/master/semesters").param("status", "CLOSED"), USER,
                        "EDU_REGISTRAR", null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("sem_edu_002"));

        mockMvc.perform(as(get("/api/edu/master/semesters/sem_edu_001"), USER, "EDU_REGISTRAR",
                        null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.schoolYear").value("2026-2027"));

        mockMvc.perform(as(get("/api/edu/master/grades").param("level", "HIGHER_VOCATIONAL"),
                        USER, "EDU_REGISTRAR", null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].id").value("grd_edu_2026"))
                .andExpect(jsonPath("$.data.items[0].entryYear").value(2026));

        mockMvc.perform(as(get("/api/edu/master/grades/grd_edu_2025"), USER, "EDU_REGISTRAR", null,
                        READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("2025 级"));

        // 非法枚举 → 400
        mockMvc.perform(as(get("/api/edu/master/grades").param("level", "UNKNOWN"), USER,
                        "EDU_REGISTRAR", null, READ))
                .andExpect(status().isBadRequest());
    }

    @Test
    void coursesAndClassesAreListedAndDetailled() throws Exception {
        String courseId = readField(postOk(mockMvc, "/api/edu/academic/courses", """
                {"courseCode":"CRS-MASTER-001","name":"主数据测试课程","credits":3.0,
                 "totalHours":48,"theoryHours":32,"practiceHours":16,
                 "courseType":"REQUIRED","assessmentType":"EXAM",
                 "departmentId":"dep_info","isActive":true,"remark":"主数据测试"}
                """), "courseId");
        assertFalse(courseId.isBlank());

        String classId = readField(postOk(mockMvc, "/api/edu/academic/classes", """
                {"classType":"ADMIN","classNo":"CLS-MASTER-001",
                 "className":"主数据测试班级","term":"%s","campusId":"cmp_main",
                 "departmentId":"dep_info","majorCode":"510201","grade":"2026","capacity":40}
                """.formatted(EduTestSupport.currentTerm())), "classId");
        assertFalse(classId.isBlank());

        // 课程列表：关键词命中 + 详情
        mockMvc.perform(as(get("/api/edu/master/courses").param("keyword", "主数据测试"), USER,
                        "EDU_ACADEMIC_MANAGER", null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(courseId))
                .andExpect(jsonPath("$.data.items[0].courseCode").value("CRS-MASTER-001"))
                .andExpect(jsonPath("$.data.items[0].credits").value(3.0));

        mockMvc.perform(as(get("/api/edu/master/courses/" + courseId), USER, "EDU_ACADEMIC_MANAGER",
                        null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("主数据测试课程"))
                .andExpect(jsonPath("$.data.active").value(true));

        // 班级列表与详情
        mockMvc.perform(as(get("/api/edu/master/classes")
                                .param("term", EduTestSupport.currentTerm())
                                .param("campusId", "cmp_main"), USER, "EDU_ACADEMIC_MANAGER",
                        null, READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(classId))
                .andExpect(jsonPath("$.data.items[0].className").value("主数据测试班级"))
                .andExpect(jsonPath("$.data.items[0].capacity").value(40));

        mockMvc.perform(as(get("/api/edu/master/classes/" + classId), USER, "EDU_ACADEMIC_MANAGER",
                        "cmp_main", READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.classNo").value("CLS-MASTER-001"))
                .andExpect(jsonPath("$.data.campusId").value("cmp_main"));

        // 不存在的班级：404 且错误码稳定
        MvcResult missing = mockMvc.perform(as(get("/api/edu/master/classes/cls_not_exists"), USER,
                        "EDU_ACADEMIC_MANAGER", "cmp_main", READ))
                .andExpect(status().isNotFound())
                .andReturn();
        assertEquals("FL220521", errorCode(missing));
    }
}
