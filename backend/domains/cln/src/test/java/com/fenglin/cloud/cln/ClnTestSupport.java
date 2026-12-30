package com.fenglin.cloud.cln;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 临床域测试支撑：统一身份头、幂等键与门诊闭环常用请求构造。
 */
final class ClnTestSupport {

    static final String TENANT = "tnt_demo";
    static final String CAMPUS = "cmp_xh";
    static final String DEPT = "dep_internal";
    static final String DOCTOR = "u_doctor_01";
    static final String CASHIER = "u_cashier_01";
    static final String REGION = "110100";
    static final String POLICY = "2026Q4";

    static final String ALL_PERMISSIONS = String.join(",",
            "cln:patient:read", "cln:patient:create", "cln:patient:write", "cln:patient:merge",
            "cln:schedule:read", "cln:schedule:write", "cln:schedule:publish",
            "cln:registration:read", "cln:registration:create", "cln:registration:cancel",
            "cln:registration:self",
            "cln:visit:checkin", "cln:visit:start", "cln:visit:read", "cln:visit:finish",
            "cln:visit:transfer", "cln:triage:write", "cln:queue:read", "cln:queue:call",
            "cln:order:read", "cln:order:write", "cln:order:submit", "cln:order:execute",
            "cln:prescription:read", "cln:prescription:verify", "cln:prescription:dispense",
            "cln:emr:read", "cln:emr:write", "cln:emr:sign",
            "cln:lis:read", "cln:pacs:read",
            "cln:connector:write",
            "fin:medical:catalog:read", "fin:medical:catalog:write",
            "fin:medical:charge:read", "fin:medical:charge:write", "fin:medical:charge:pay",
            "fin:medical:read", "fin:medical:refund:write", "fin:medical:refund:approve",
            "fin:medical:invoice:write", "fin:medical:dayclose:read", "fin:medical:dayclose:write",
            "fin:medical:settlement:read", "fin:medical:settlement:write",
            "fin:medical:settlement:confirm", "fin:medical:claim:read", "fin:medical:claim:write",
            "fin:medical:recon:read", "fin:medical:recon:write");

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private ClnTestSupport() {
    }

    static MockHttpServletRequestBuilder as(MockHttpServletRequestBuilder builder, String user,
                                            String role, String campus, String... permissions) {
        return asTenant(builder, TENANT, user, role, campus, permissions);
    }

    static MockHttpServletRequestBuilder asTenant(MockHttpServletRequestBuilder builder,
                                                 String tenantId, String user, String role,
                                                 String campus, String... permissions) {
        MockHttpServletRequestBuilder result = builder
                .header("X-FL-User", user)
                .header("X-FL-User-Name", "临床域测试用户")
                .header("X-FL-Tenant", tenantId)
                .header("X-FL-Roles", role)
                .header("X-FL-Perms", String.join(",", permissions));
        if (campus != null) {
            result = result.header("X-FL-Campus", campus);
        }
        return result;
    }

    static MockHttpServletRequestBuilder asAll(MockHttpServletRequestBuilder builder, String user,
                                               String role) {
        return as(builder, user, role, CAMPUS, ALL_PERMISSIONS.split(","));
    }

    /** 跨租户/跨院区组合：显式指定租户与院区，权限仍为全集，便于验证隔离。 */
    static MockHttpServletRequestBuilder asScoped(MockHttpServletRequestBuilder builder,
                                                  String tenantId, String user, String role,
                                                  String campus) {
        return asTenant(builder, tenantId, user, role, campus, ALL_PERMISSIONS.split(","));
    }

    static String idem() {
        return UUID.randomUUID().toString();
    }

    // ---------------------------------------------------------------- 请求体

    static String patientBody(String name, String idNo) {
        return patientBody(name, idNo, "MALE", "1990-01-01", CAMPUS);
    }

    static String patientBody(String name, String idNo, String gender, String birthDate,
                              String campus) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("name", name);
        body.put("gender", gender);
        body.put("birthDate", birthDate);
        body.put("idType", "ID_CARD");
        body.put("idNo", idNo);
        body.put("phone", "13800009001");
        body.put("insuranceType", "URBAN_EMPLOYEE");
        body.put("insuranceNo", "YB" + idNo.substring(idNo.length() - 6));
        body.put("primaryCampusId", campus);
        body.put("privacyConsent", true);
        body.put("address", Map.of("province", "北京市", "city", "北京市", "district", "朝阳区",
                "detail", "测试路 1 号"));
        return json(body);
    }

    static String slotBody(String date, String period, int capacity, String fee) {
        return slotBody(date, period, capacity, fee, "NORMAL");
    }

    static String slotBody(String date, String period, int capacity, String fee, String regType) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("campusId", CAMPUS);
        body.put("departmentId", DEPT);
        body.put("doctorId", DOCTOR);
        body.put("doctorName", "测试医生");
        body.put("slotDate", date == null ? LocalDate.now().toString() : date);
        body.put("period", period);
        body.put("regType", regType);
        body.put("feeAmount", new BigDecimal(fee));
        body.put("capacity", capacity);
        return json(body);
    }

    static String registrationBody(String patientId, String slotId) {
        return json(Map.of("patientId", patientId, "slotId", slotId, "channel", "WINDOW",
                "insuranceType", "URBAN_EMPLOYEE"));
    }

    static String emrBody(String visitId) {
        return json(Map.of("visitId", visitId, "chiefComplaint", "咳嗽三天",
                "presentIllness", "三天前受凉后出现咳嗽，无发热",
                "pastHistory", "否认高血压、糖尿病", "physicalExam", "咽部充血，双肺呼吸音清",
                "diagnosis", List.of(Map.of("icdCode", "J06.9", "icdName", "急性上呼吸道感染",
                        "type", "PRIMARY", "certainty", "CONFIRMED")),
                "treatmentPlan", "对症治疗，多饮水，复诊随诊"));
    }

    // ---------------------------------------------------------------- 调用

    static MvcResult postJson(MockMvc mockMvc, String url, String body) throws Exception {
        return expectOk(mockMvc.perform(asAll(post(url).contentType("application/json")
                .content(body).header("Idempotency-Key", idem()), DOCTOR, "CLN_DOCTOR"))
                .andReturn(), url);
    }

    private static MvcResult expectOk(MvcResult result, String url) throws Exception {
        if (result.getResponse().getStatus() != 200) {
            throw new AssertionError(url + " 期望 200，实际 " + result.getResponse().getStatus()
                    + "，响应：" + result.getResponse().getContentAsString());
        }
        return result;
    }

    static MvcResult putJson(MockMvc mockMvc, String url, String body) throws Exception {
        return mockMvc.perform(asAll(
                        MockMvcRequestBuilders.put(url)
                                .contentType("application/json").content(body)
                                .header("Idempotency-Key", idem()),
                        DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
    }

    static MvcResult postWithKey(MockMvc mockMvc, String url, String body, String key)
            throws Exception {
        return mockMvc.perform(asAll(post(url).contentType("application/json").content(body)
                        .header("Idempotency-Key", key),
                        DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk()).andReturn();
    }

    static String createPatient(MockMvc mockMvc, String name, String idNo) throws Exception {
        return readField(postJson(mockMvc, "/api/cln/patients", patientBody(name, idNo)),
                "patientId");
    }

    static String createSlot(MockMvc mockMvc, String date, String period, int capacity,
                             String fee) throws Exception {
        return createSlot(mockMvc, date, period, capacity, fee, "NORMAL");
    }

    static String createSlot(MockMvc mockMvc, String date, String period, int capacity,
                             String fee, String regType) throws Exception {
        String slotId = readField(postJson(mockMvc, "/api/cln/schedule-slots",
                slotBody(date, period, capacity, fee, regType)), "slotId");
        postJson(mockMvc, "/api/cln/schedule-slots/publish",
                json(Map.of("slotIds", List.of(slotId))));
        return slotId;
    }

    /** 建档 → 挂号 → 签到 → 接诊：返回进行中就诊 ID，用于读取类接口测试。 */
    static String inProgressVisit(MockMvc mockMvc, String name, String idNo, String period,
                                  String regType) throws Exception {
        String patientId = createPatient(mockMvc, name, idNo);
        String slotId = createSlot(mockMvc, LocalDate.now().toString(), period, 3, "10", regType);
        String registrationId = register(mockMvc, patientId, slotId);
        checkIn(mockMvc, registrationId);
        return startVisit(mockMvc, registrationId);
    }

    /** 生成已收款收费单：开医嘱 → 提交 → 病历签名 → 结束就诊 → 现金收款。 */
    static String paidCharge(MockMvc mockMvc, String visitId) throws Exception {
        String labOrderId = createOrder(mockMvc, visitId, "mci_demo_cbc", "LAB", "1");
        postJson(mockMvc, "/api/cln/orders/" + labOrderId + "/submit", "{}");
        signEmr(mockMvc, visitId);
        MvcResult finish = postJson(mockMvc, "/api/cln/visits/" + visitId + "/finish",
                json(Map.of("diagnosisSummary", "读取接口测试")));
        String chargeId = readPath(finish, "charge", "chargeId");
        MvcResult charge = mockMvc.perform(asAll(get("/api/fin/medical/charges/" + chargeId),
                CASHIER, "CLN_CASHIER")).andExpect(status().isOk()).andReturn();
        BigDecimal total = new BigDecimal(readPath(charge, "totalAmount"));
        mockMvc.perform(asAll(post("/api/fin/medical/charges/" + chargeId + "/pay")
                                .contentType("application/json")
                                .content(json(Map.of("payments", List.of(Map.of("method", "CASH",
                                                "amount", total, "transactionNo",
                                                "TXN-" + chargeId)),
                                        "invoiceRequested", true)))
                                .header("Idempotency-Key", idem()), CASHIER, "CLN_CASHIER"))
                .andExpect(status().isOk());
        return chargeId;
    }

    static String register(MockMvc mockMvc, String patientId, String slotId) throws Exception {
        return readField(postJson(mockMvc, "/api/cln/registrations",
                registrationBody(patientId, slotId)), "registrationId");
    }

    static String checkIn(MockMvc mockMvc, String registrationId) throws Exception {
        return readField(mockMvc.perform(asAll(post("/api/cln/registrations/" + registrationId
                        + "/check-in").header("Idempotency-Key", idem()), DOCTOR, "CLN_NURSE"))
                .andExpect(status().isOk()).andReturn(), "visitId");
    }

    static String startVisit(MockMvc mockMvc, String registrationId) throws Exception {
        return readField(postJson(mockMvc, "/api/cln/visits",
                json(Map.of("registrationId", registrationId, "doctorId", DOCTOR))), "visitId");
    }

    static String signEmr(MockMvc mockMvc, String visitId) throws Exception {
        String documentId = readField(postJson(mockMvc, "/api/cln/emr/documents",
                emrBody(visitId)), "documentId");
        mockMvc.perform(asAll(post("/api/cln/emr/documents/" + documentId + "/sign")
                        .contentType("application/json").content("{\"confirm\":true}")
                        .header("Idempotency-Key", idem()), DOCTOR, "CLN_DOCTOR"))
                .andExpect(status().isOk());
        return documentId;
    }

    static String finishVisit(MockMvc mockMvc, String visitId) throws Exception {
        return readField(postJson(mockMvc, "/api/cln/visits/" + visitId + "/finish",
                "{\"diagnosisSummary\":\"急性上呼吸道感染\"}"), "visitId");
    }

    static String createOrder(MockMvc mockMvc, String visitId, String itemId, String type,
                              String quantity) throws Exception {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("orderType", type);
        line.put("chargeItemId", itemId);
        line.put("quantity", new BigDecimal(quantity));
        line.put("priority", "ROUTINE");
        if ("PRESCRIPTION".equals(type)) {
            line.put("dosage", new BigDecimal("1"));
            line.put("frequency", "TID");
            line.put("route", "ORAL");
            line.put("days", 3);
        }
        MvcResult result = postJson(mockMvc, "/api/cln/orders",
                json(Map.of("visitId", visitId, "orders", List.of(line))));
        return readPath(result, "created", 0, "orderId");
    }

    // ---------------------------------------------------------------- 断言辅助

    static String readId(MvcResult result) throws Exception {
        return readField(result, "id");
    }

    static String readField(MvcResult result, String field) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsString())
                .path("data").path(field).asText();
    }

    static String readPath(MvcResult result, Object... path) throws Exception {
        JsonNode node = MAPPER.readTree(result.getResponse().getContentAsString()).path("data");
        for (Object segment : path) {
            node = segment instanceof Integer index ? node.path(index)
                    : node.path(String.valueOf(segment));
        }
        return node.asText();
    }

    static JsonNode data(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsString()).path("data");
    }

    static String errorCode(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsString()).path("code").asText();
    }

    static String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
