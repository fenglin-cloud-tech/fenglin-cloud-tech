package com.fenglin.cloud.cln;

import java.time.LocalDate;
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

import static com.fenglin.cloud.cln.ClnTestSupport.asAll;
import static com.fenglin.cloud.cln.ClnTestSupport.idem;
import static com.fenglin.cloud.cln.ClnTestSupport.postJson;
import static com.fenglin.cloud.cln.ClnTestSupport.readPath;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 挂号一致性：重复挂号幂等返回原单、不重复占号/收费；并发抢同一号源不超卖。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:cln_registration;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;"
                + "DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=20000",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ClnRegistrationConcurrencyTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void repeatedRegistrationReturnsOriginalWithoutDoubleCharging() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "重复挂号患者",
                "11010519920315002X");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "PM", 5,
                "10");

        String firstId = ClnTestSupport.register(mockMvc, patientId, slotId);
        String secondId = ClnTestSupport.register(mockMvc, patientId, slotId);

        assertEquals(firstId, secondId, "重复挂号必须返回原挂号单");
        Integer registrations = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_registration WHERE tenant_id = ? AND slot_id = ?
                """, Integer.class, ClnTestSupport.TENANT, slotId);
        assertEquals(1, registrations, "同一患者同一号源只允许一条挂号");
        Integer charges = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_med_charge WHERE tenant_id = ? AND registration_id = ?
                """, Integer.class, ClnTestSupport.TENANT, firstId);
        assertEquals(1, charges, "重复挂号不得重复生成收费单");
        Integer booked = jdbc.queryForObject("""
                SELECT booked_count FROM cln_schedule_slot WHERE tenant_id = ? AND id = ?
                """, Integer.class, ClnTestSupport.TENANT, slotId);
        assertEquals(1, booked, "重复挂号不得重复占号");
    }

    @Test
    void concurrentBookingDoesNotOversellSlot() throws Exception {
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "NIGHT", 1,
                "20");
        List<String> patientIds = new ArrayList<>();
        String[] concurrentIds = {"110105199001010109", "110105199001010117", "110105199001010125",
                "110105199001010133", "110105199001010141", "11010519900101015X"};
        for (int i = 0; i < concurrentIds.length; i++) {
            patientIds.add(ClnTestSupport.createPatient(mockMvc, "并发抢号患者" + i,
                    concurrentIds[i]));
        }

        ExecutorService pool = Executors.newFixedThreadPool(patientIds.size());
        AtomicInteger success = new AtomicInteger();
        List<String> conflictCodes = new ArrayList<>();
        List<Callable<Void>> tasks = new ArrayList<>();
        for (String patientId : patientIds) {
            tasks.add(() -> {
                var result = mockMvc.perform(asAll(post("/api/cln/registrations")
                                .contentType("application/json")
                                .content(ClnTestSupport.registrationBody(patientId, slotId))
                                .header("Idempotency-Key", idem()),
                        "u_reg_clerk", "CLN_REG_CLERK"))
                        .andReturn();
                if (result.getResponse().getStatus() == 200) {
                    success.incrementAndGet();
                } else {
                    synchronized (conflictCodes) {
                        conflictCodes.add(ClnTestSupport.errorCode(result));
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

        assertEquals(1, success.get(), "容量 1 的号源在并发下只能成功 1 次");
        assertTrue(conflictCodes.stream().allMatch(code -> "FL210211".equals(code)),
                "其余请求应返回号源已满 FL210211，实际：" + conflictCodes);

        mockMvc.perform(asAll(get("/api/cln/schedule-slots").param("departmentId",
                        ClnTestSupport.DEPT).param("slotDate", LocalDate.now().toString()),
                        "u_reg_clerk", "CLN_REG_CLERK"))
                .andExpect(status().isOk());
        Map<String, Object> slot = jdbc.queryForMap("""
                SELECT booked_count, capacity, held_count, status FROM cln_schedule_slot
                WHERE tenant_id = ? AND id = ?
                """, ClnTestSupport.TENANT, slotId);
        assertEquals(1, ((Number) slot.get("booked_count")).intValue());
        assertEquals(1, ((Number) slot.get("capacity")).intValue());
        assertEquals("FULL", slot.get("status"));
        Integer rows = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_registration WHERE tenant_id = ? AND slot_id = ?
                """, Integer.class, ClnTestSupport.TENANT, slotId);
        assertEquals(1, rows);
    }

    @Test
    void appointmentChannelKeepsSeatUntilPaid() throws Exception {
        String patientId = ClnTestSupport.createPatient(mockMvc, "线上待支付患者",
                "110105199512010047");
        String slotId = ClnTestSupport.createSlot(mockMvc, LocalDate.now().toString(), "AM", 2,
                "10");
        var result = postJson(mockMvc, "/api/cln/registrations",
                ClnTestSupport.json(Map.of("patientId", patientId, "slotId", slotId,
                        "channel", "APP")));
        assertEquals("PENDING_PAYMENT", readPath(result, "status"));
        assertEquals("UNPAID", readPath(result, "paymentStatus"));
        String chargeId = readPath(result, "chargeId");
        mockMvc.perform(asAll(get("/api/fin/medical/charges/" + chargeId),
                        ClnTestSupport.CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING_PAYMENT"));
    }
}
