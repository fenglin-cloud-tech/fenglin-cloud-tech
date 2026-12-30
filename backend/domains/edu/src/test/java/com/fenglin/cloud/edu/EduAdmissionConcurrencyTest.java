package com.fenglin.cloud.edu;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.edu.service.AdmissionService;

import static com.fenglin.cloud.edu.EduTestSupport.as;
import static com.fenglin.cloud.edu.EduTestSupport.asAll;
import static com.fenglin.cloud.edu.EduTestSupport.body;
import static com.fenglin.cloud.edu.EduTestSupport.errorCode;
import static com.fenglin.cloud.edu.EduTestSupport.idem;
import static com.fenglin.cloud.edu.EduTestSupport.json;
import static com.fenglin.cloud.edu.EduTestSupport.postOk;
import static com.fenglin.cloud.edu.EduTestSupport.readField;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 招生录取一致性与权限：名额并发不超录、重复报名幂等、逾期名额回退、跨校区越权、漏斗口径。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:edu_admission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=20000",
        "fl.audit.base-url=",
        "fl.edu.scheduler.enabled=false"
})
@AutoConfigureMockMvc
class EduAdmissionConcurrencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private AdmissionService admissionService;

    @Test
    void concurrentOffersNeverExceedPlanQuota() throws Exception {
        String planId = EduTestSupport.createPublishedPlan(mockMvc, 2, "510301");
        List<String> applicationIds = new ArrayList<>();
        List<String> idCards = EduTestSupport.idCards(6, "11010520080101");
        for (int i = 0; i < 6; i++) {
            String applicationId = EduTestSupport.createApplication(mockMvc, planId,
                    "并发录取考生" + i, "11010520080101" + String.format("%03d", i) + "X", "510301");
            EduTestSupport.approveApplication(mockMvc, applicationId);
            applicationIds.add(applicationId);
        }

        ExecutorService pool = Executors.newFixedThreadPool(applicationIds.size());
        AtomicInteger success = new AtomicInteger();
        List<String> failCodes = new ArrayList<>();
        List<Callable<Void>> tasks = new ArrayList<>();
        for (String applicationId : applicationIds) {
            tasks.add(() -> {
                var result = mockMvc.perform(asAll(post("/api/edu/admissions/offers")
                                .contentType("application/json")
                                .header("Idempotency-Key", idem())
                                .content(json(Map.of("applicationIds", List.of(applicationId),
                                        "acceptDeadline", Instant.now().plus(1, ChronoUnit.DAYS)
                                                .toString(),
                                        "depositAmount", 1000)))))
                        .andReturn();
                var data = EduTestSupport.data(result);
                if (result.getResponse().getStatus() == 200 && data.path("failed").isEmpty()
                        && !data.path("succeeded").isEmpty()) {
                    success.incrementAndGet();
                } else {
                    synchronized (failCodes) {
                        String code = data.path("failed").isEmpty() ? errorCode(result)
                                : data.path("failed").path(0).path("code").asText();
                        failCodes.add(code);
                    }
                }
                return null;
            });
        }
        List<Future<Void>> futures = pool.invokeAll(tasks);
        pool.shutdown();
        for (Future<Void> future : futures) {
            future.get();
        }

        assertEquals(2, success.get(), "名额 2 的计划在并发下只能成功发放 2 份录取");
        assertTrue(failCodes.stream().allMatch("FL220204"::equals),
                "其余请求应返回名额已满 FL220204，实际：" + failCodes);
        Map<String, Object> plan = jdbc.queryForMap("""
                SELECT plan_count, issued_count, accepted_count FROM edu_admission_plan
                WHERE tenant_id = ? AND id = ?
                """, EduTestSupport.TENANT, planId);
        int issued = ((Number) plan.get("issued_count")).intValue();
        int accepted = ((Number) plan.get("accepted_count")).intValue();
        assertTrue(issued + accepted <= 2, "已发录取+已确认不得超过计划数");
        Integer offers = jdbc.queryForObject("""
                SELECT COUNT(*) FROM edu_offer WHERE tenant_id = ? AND plan_id = ?
                """, Integer.class, EduTestSupport.TENANT, planId);
        assertEquals(2, offers, "只能生成 2 份录取通知");
    }

    @Test
    void duplicateApplicationReturnsOriginalWithoutOverwriting() throws Exception {
        String planId = EduTestSupport.createPublishedPlan(mockMvc, 5, "510302");
        String idCard = "110105200802020011";
        String firstNo = readField(postOk(mockMvc, "/api/edu/admissions/applications",
                EduTestSupport.applicationBody(planId, "重复报名考生", idCard, "510302")),
                "applicationNo");
        var second = postOk(mockMvc, "/api/edu/admissions/applications",
                EduTestSupport.applicationBody(planId, "重复报名考生", idCard, "510302"));
        assertEquals(firstNo, readField(second, "applicationNo"), "重复报名必须返回原报名单");
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM edu_application WHERE tenant_id = ? AND plan_id = ?
                """, Integer.class, EduTestSupport.TENANT, planId);
        assertEquals(1, count, "同计划同证件只允许一条有效报名");
    }

    @Test
    void expiredOfferReleasesQuotaForReissue() throws Exception {
        String planId = EduTestSupport.createPublishedPlan(mockMvc, 1, "510303");
        String applicationId = EduTestSupport.createApplication(mockMvc, planId, "逾期考生",
                "110105200803030019", "510303");
        EduTestSupport.approveApplication(mockMvc, applicationId);
        String offerId = EduTestSupport.issueOffer(mockMvc, applicationId);
        jdbc.update("""
                UPDATE edu_offer SET accept_deadline = ? WHERE tenant_id = ? AND id = ?
                """, Timestamp.from(Instant.now().minus(1, ChronoUnit.HOURS)),
                EduTestSupport.TENANT, offerId);

        int expired = admissionService.expireOffers(EduTestSupport.TENANT);
        assertEquals(1, expired, "逾期录取应被失效处理");
        Map<String, Object> offer = jdbc.queryForMap("""
                SELECT status FROM edu_offer WHERE tenant_id = ? AND id = ?
                """, EduTestSupport.TENANT, offerId);
        assertEquals("EXPIRED", offer.get("status"));
        Integer remaining = jdbc.queryForObject("""
                SELECT plan_count - issued_count - accepted_count FROM edu_admission_plan
                WHERE tenant_id = ? AND id = ?
                """, Integer.class, EduTestSupport.TENANT, planId);
        assertEquals(1, remaining, "逾期后名额必须回退");

        String reapply = EduTestSupport.createApplication(mockMvc, planId, "逾期考生",
                "110105200803030019", "510303");
        EduTestSupport.approveApplication(mockMvc, reapply);
        String newOfferId = EduTestSupport.issueOffer(mockMvc, reapply);
        assertTrue(newOfferId != null && !newOfferId.isBlank(), "名额回退后应可重新发放录取");
    }

    @Test
    void crossCampusApplicationIsForbidden() throws Exception {
        String planId = EduTestSupport.createPublishedPlan(mockMvc, 3, "510304");
        String applicationId = EduTestSupport.createApplication(mockMvc, planId, "跨校区考生",
                "110105200804040017", "510304");
        var result = mockMvc.perform(as(get("/api/edu/admissions/applications/" + applicationId),
                        "u_adm_officer", "EDU_ADMISSION_OFFICER", EduTestSupport.CAMPUS_OTHER,
                        "edu:admission:read"))
                .andExpect(status().isForbidden()).andReturn();
        assertEquals("FL220401", errorCode(result), "跨校区访问必须返回 FL220401");
    }

    @Test
    void funnelCountsMatchDetailedRecords() throws Exception {
        String planId = EduTestSupport.createPublishedPlan(mockMvc, 3, "510305");
        String first = EduTestSupport.createApplication(mockMvc, planId, "漏斗考生A",
                "110105200805050016", "510305");
        EduTestSupport.approveApplication(mockMvc, first);
        String offerId = EduTestSupport.issueOffer(mockMvc, first);
        EduTestSupport.confirmOffer(mockMvc, offerId);
        String second = EduTestSupport.createApplication(mockMvc, planId, "漏斗考生B",
                "110105200805050024", "510305");
        EduTestSupport.approveApplication(mockMvc, second);

        var result = mockMvc.perform(asAll(get("/api/edu/admissions/funnel")
                        .param("planId", planId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.applied").value(2))
                .andExpect(jsonPath("$.data.reviewPassed").value(2))
                .andExpect(jsonPath("$.data.offered").value(1))
                .andExpect(jsonPath("$.data.confirmed").value(1))
                .andExpect(jsonPath("$.data.enrolled").value(0))
                .andReturn();
        assertTrue(body(result).contains("\"byChannel\""), "漏斗应包含渠道分布");
    }
}
