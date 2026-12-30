package com.fenglin.cloud.cln.service;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.cln.dao.ClnRows.VisitRow;
import com.fenglin.cloud.cln.dto.ClnDtos.Diagnosis;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrAmendRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrCreateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrDocumentView;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrSignRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrTemplateView;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrUpdateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrVersionView;
import com.fenglin.cloud.cln.event.ClnTopics;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 门诊电子病历（CLN-V03）：按模板书写、草稿版本化、签名不可篡改、签名后仅可修订。
 *
 * <p>每次保存写版本快照；签名写入内容摘要（内容 + 医生 + 时间）；
 * 修订生成新版本并保留原版本，原版本置 AMENDED；签名同时使本次就诊处方生效（PENDING_SIGN → ISSUED）。</p>
 */
@Service
public class EmrService {

    private final JdbcTemplate jdbc;
    private final VisitService visitService;
    private final DomainEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    EmrService(JdbcTemplate jdbc, VisitService visitService, DomainEventPublisher eventPublisher,
               ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.visitService = visitService;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- 创建与保存

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EmrDocumentView create(EmrCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String visitId = ClnSupport.requireText(request == null ? null : request.visitId(), "就诊");
        VisitRow visit = visitService.requireVisit(tenantId, visitId);
        ClnSupport.assertCampus(visit.campusId(), "FL210431");
        if (!"IN_PROGRESS".equals(visit.status())) {
            throw ClnErrors.visitNotInProgress();
        }
        String documentId = ClnSupport.id("emr");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO cln_emr_document (id, tenant_id, visit_id, patient_id, doctor_id,
                    template_id, chief_complaint, present_illness, past_history, physical_exam,
                    diagnosis, treatment_plan, status, signed_at, signed_by, signature_hash,
                    amended_from, amend_reason, revision, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', NULL, NULL, NULL, NULL, NULL,
                    1, ?, ?)
                """, documentId, tenantId, visitId, visit.patientId(),
                ClnSupport.operatorId(), ClnSupport.trimToNull(request.templateId()),
                ClnSupport.trimToNull(request.chiefComplaint()),
                ClnSupport.trimToNull(request.presentIllness()),
                ClnSupport.trimToNull(request.pastHistory()),
                ClnSupport.trimToNull(request.physicalExam()),
                toJson(request.diagnosis() == null ? List.of() : request.diagnosis()),
                ClnSupport.trimToNull(request.treatmentPlan()), now, now);
        snapshot(tenantId, documentId, 1, "DRAFT", "创建草稿");
        return toView(require(tenantId, documentId));
    }

    /**
     * 更新相关数据，入参依次为文档、请求体。
     *
     * @param documentId 文档
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EmrDocumentView update(String documentId, EmrUpdateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        DocRow doc = require(tenantId, documentId);
        if (!"DRAFT".equals(doc.status())) {
            throw ClnErrors.emrTransition("已签名病历不可直接修改，请走修订（amend）");
        }
        int version = request.version() == null ? doc.revision() : request.version();
        if (version != doc.revision()) {
            throw ClnErrors.orderVersionConflict();
        }
        String chiefComplaint = request.chiefComplaint() == null ? doc.chiefComplaint()
                : ClnSupport.trimToNull(request.chiefComplaint());
        String presentIllness = request.presentIllness() == null ? doc.presentIllness()
                : ClnSupport.trimToNull(request.presentIllness());
        String pastHistory = request.pastHistory() == null ? doc.pastHistory()
                : ClnSupport.trimToNull(request.pastHistory());
        String physicalExam = request.physicalExam() == null ? doc.physicalExam()
                : ClnSupport.trimToNull(request.physicalExam());
        String treatmentPlan = request.treatmentPlan() == null ? doc.treatmentPlan()
                : ClnSupport.trimToNull(request.treatmentPlan());
        String diagnosis = request.diagnosis() == null ? doc.diagnosisJson()
                : toJson(request.diagnosis());
        int revision = doc.revision() + 1;
        jdbc.update("""
                UPDATE cln_emr_document SET chief_complaint = ?, present_illness = ?, past_history = ?,
                    physical_exam = ?, diagnosis = ?, treatment_plan = ?, revision = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND revision = ?
                """, chiefComplaint, presentIllness, pastHistory, physicalExam, diagnosis,
                treatmentPlan, revision, ClnSupport.now(), tenantId, documentId, version);
        snapshot(tenantId, documentId, revision, "DRAFT", "保存草稿");
        return toView(require(tenantId, documentId));
    }

    /**
     * 处理明细，入参依次为文档。
     *
     * @param documentId 文档
     *
     * @return 明细
     */
    public EmrDocumentView detail(String documentId) {
        String tenantId = ClnSupport.requireTenant();
        DocRow doc = require(tenantId, documentId);
        VisitRow visit = visitService.requireVisit(tenantId, doc.visitId());
        ClnSupport.assertCampus(visit.campusId(), "FL210431");
        return toView(doc);
    }

    // ---------------------------------------------------------------- 签名与修订

    /**
     * 处理相关数据，入参依次为文档、请求体。
     *
     * @param documentId 文档
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EmrDocumentView sign(String documentId, EmrSignRequest request) {
        String tenantId = ClnSupport.requireTenant();
        DocRow doc = require(tenantId, documentId);
        if ("SIGNED".equals(doc.status()) || "AMENDED".equals(doc.status())) {
            return toView(doc);
        }
        if (!"DRAFT".equals(doc.status())) {
            throw ClnErrors.emrTransition("病历状态 " + doc.status() + " 不允许签名");
        }
        if (!doc.doctorId().equals(ClnSupport.operatorId())
                && !TenantContext.roles().contains("TENANT_ADMIN")) {
            throw ClnErrors.notAttendingDoctor();
        }
        if (ClnSupport.trimToNull(doc.chiefComplaint()) == null
                || parseDiagnosis(doc.diagnosisJson()).isEmpty()) {
            throw ClnErrors.emrContentMissing("签名前必须填写主诉与诊断");
        }
        Timestamp now = ClnSupport.now();
        String signatureHash = signatureHash(doc, now);
        jdbc.update("""
                UPDATE cln_emr_document SET status = 'SIGNED', signed_at = ?, signed_by = ?,
                    signature_hash = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, doc.doctorId(), signatureHash, now, tenantId, documentId);
        snapshot(tenantId, documentId, doc.revision(), "SIGNED", "签名");
        VisitRow visit = visitService.requireVisit(tenantId, doc.visitId());
        int issued = jdbc.update("""
                UPDATE cln_prescription SET status = 'ISSUED', revision = revision + 1, updated_at = ?
                WHERE tenant_id = ? AND visit_id = ? AND status = 'PENDING_SIGN'
                """, now, tenantId, doc.visitId());
        List<Map<String, Object>> prescriptions = jdbc.query("""
                SELECT id, rx_no, (SELECT COUNT(*) FROM cln_prescription_item i
                    WHERE i.tenant_id = p.tenant_id AND i.prescription_id = p.id) AS item_count
                FROM cln_prescription p WHERE p.tenant_id = ? AND p.visit_id = ? AND p.status = 'ISSUED'
                """, (rs, i) -> Map.<String, Object>of("prescriptionId", rs.getString("id"),
                "rxNo", rs.getString("rx_no"), "itemCount", rs.getInt("item_count")),
                tenantId, doc.visitId());
        for (Map<String, Object> prescription : prescriptions) {
            eventPublisher.publish(ClnTopics.PRESCRIPTION_ISSUED, ClnTopics.PRESCRIPTION_ISSUED,
                    Map.of("prescriptionId", prescription.get("prescriptionId"),
                            "rxNo", prescription.get("rxNo"), "visitId", doc.visitId(),
                            "itemCount", prescription.get("itemCount"), "revision", 1));
        }
        eventPublisher.publish(ClnTopics.EMR_SIGNED, ClnTopics.EMR_SIGNED, Map.of(
                "documentId", documentId, "visitId", doc.visitId(), "patientId", doc.patientId(),
                "doctorId", doc.doctorId(), "diagnosis", parseDiagnosis(doc.diagnosisJson()),
                "signedAt", now.toInstant().toString(), "revision", doc.revision()));
        return toView(require(tenantId, documentId));
    }

    /**
     * 处理相关数据，入参依次为文档、请求体。
     *
     * @param documentId 文档
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EmrDocumentView amend(String documentId, EmrAmendRequest request) {
        String tenantId = ClnSupport.requireTenant();
        DocRow original = require(tenantId, documentId);
        if (!"SIGNED".equals(original.status())) {
            throw ClnErrors.emrTransition("仅已签名病历可修订");
        }
        String reason = ClnSupport.requireText(request == null ? null : request.reason(), "修订理由");
        Map<String, Object> changes = request.changes() == null ? Map.of() : request.changes();
        String newDocumentId = ClnSupport.id("emr");
        Timestamp now = ClnSupport.now();
        String chiefComplaint = textChange(changes, "chiefComplaint", original.chiefComplaint());
        String presentIllness = textChange(changes, "presentIllness", original.presentIllness());
        String pastHistory = textChange(changes, "pastHistory", original.pastHistory());
        String physicalExam = textChange(changes, "physicalExam", original.physicalExam());
        String treatmentPlan = textChange(changes, "treatmentPlan", original.treatmentPlan());
        String diagnosis = changes.containsKey("diagnosis")
                ? toJson(objectMapper.convertValue(changes.get("diagnosis"),
                new TypeReference<List<Diagnosis>>() {
                }))
                : original.diagnosisJson();
        int revision = original.revision() + 1;
        DocRow draft = new DocRow(newDocumentId, original.visitId(), original.patientId(),
                original.doctorId(), original.templateId(), chiefComplaint, presentIllness,
                pastHistory, physicalExam, diagnosis, treatmentPlan, "SIGNED", now,
                original.doctorId(), null, original.id(), reason, revision);
        String signatureHash = signatureHash(draft, now);
        jdbc.update("""
                UPDATE cln_emr_document SET status = 'AMENDED', updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, tenantId, documentId);
        jdbc.update("""
                INSERT INTO cln_emr_document (id, tenant_id, visit_id, patient_id, doctor_id,
                    template_id, chief_complaint, present_illness, past_history, physical_exam,
                    diagnosis, treatment_plan, status, signed_at, signed_by, signature_hash,
                    amended_from, amend_reason, revision, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SIGNED', ?, ?, ?, ?, ?, ?, ?, ?)
                """, newDocumentId, tenantId, original.visitId(), original.patientId(),
                original.doctorId(), original.templateId(), chiefComplaint, presentIllness,
                pastHistory, physicalExam, diagnosis, treatmentPlan, now, original.doctorId(),
                signatureHash, original.id(), reason, revision, now, now);
        snapshot(tenantId, newDocumentId, revision, "SIGNED", "修订：" + reason);
        return toView(require(tenantId, newDocumentId));
    }

    /**
     * 处理相关数据，入参依次为departmentId 入参。
     *
     * @param departmentId departmentId 入参
     *
     * @return 相关数据
     */
    public List<EmrTemplateView> templates(String departmentId) {
        String tenantId = ClnSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND status = 'ACTIVE'");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND (department_id IS NULL OR department_id = ?)");
            args.add(departmentId.trim());
        }
        return jdbc.query("SELECT id, tenant_id, department_id, name, doc_type, schema_json, is_default, status, "
                + "version, created_at, updated_at FROM cln_emr_template" + where + " ORDER BY is_default DESC, name",
                (rs, i) -> new EmrTemplateView(rs.getString("id"), rs.getString("name"),
                        rs.getString("department_id"), rs.getString("doc_type"),
                        rs.getBoolean("is_default"), rs.getString("status"),
                        rs.getInt("version")), args.toArray());
    }

    // ---------------------------------------------------------------- 公共

    DocRow require(String tenantId, String documentId) {
        return jdbc.query("SELECT id, tenant_id, visit_id, patient_id, doctor_id, template_id, chief_complaint, "
                + "present_illness, past_history, physical_exam, diagnosis, treatment_plan, status, signed_at, "
                + "signed_by, signature_hash, amended_from, amend_reason, revision, created_at, "
                + "updated_at FROM cln_emr_document WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> new DocRow(rs.getString("id"), rs.getString("visit_id"),
                                rs.getString("patient_id"), rs.getString("doctor_id"),
                                rs.getString("template_id"), rs.getString("chief_complaint"),
                                rs.getString("present_illness"), rs.getString("past_history"),
                                rs.getString("physical_exam"), rs.getString("diagnosis"),
                                rs.getString("treatment_plan"), rs.getString("status"),
                                rs.getTimestamp("signed_at"), rs.getString("signed_by"),
                                rs.getString("signature_hash"), rs.getString("amended_from"),
                                rs.getString("amend_reason"), rs.getInt("revision")),
                        tenantId, documentId).stream().findFirst()
                .orElseThrow(ClnErrors::orderNotFound);
    }

    EmrDocumentView toView(DocRow doc) {
        String tenantId = ClnSupport.requireTenant();
        List<EmrVersionView> history = jdbc.query("""
                SELECT revision, status, created_at, created_by, change_reason
                FROM cln_emr_document_version WHERE tenant_id = ? AND document_id = ?
                ORDER BY revision DESC
                """, (rs, i) -> new EmrVersionView(rs.getInt("revision"), rs.getString("status"),
                ClnSupport.iso(rs.getTimestamp("created_at")), rs.getString("created_by"),
                rs.getString("change_reason")), tenantId, doc.id());
        return new EmrDocumentView(doc.id(), doc.visitId(), doc.patientId(), doc.doctorId(),
                doc.templateId(), doc.chiefComplaint(), doc.presentIllness(), doc.pastHistory(),
                doc.physicalExam(), doc.treatmentPlan(), parseDiagnosis(doc.diagnosisJson()),
                doc.status(), ClnSupport.iso(doc.signedAt()), doc.signedBy(), doc.signatureHash(),
                doc.amendedFrom(), doc.amendReason(), doc.revision(), history);
    }

    // ---------------------------------------------------------------- 私有

    private void snapshot(String tenantId, String documentId, int revision, String status,
                          String changeReason) {
        List<DocRow> docs = jdbc.query("SELECT id, tenant_id, visit_id, patient_id, doctor_id, template_id, "
                + "chief_complaint, present_illness, past_history, physical_exam, diagnosis, treatment_plan, status, "
                + "signed_at, signed_by, signature_hash, amended_from, amend_reason, revision, created_at, "
                + "updated_at FROM cln_emr_document WHERE tenant_id = ? AND id = ?",
                (rs, i) -> new DocRow(rs.getString("id"), rs.getString("visit_id"),
                        rs.getString("patient_id"), rs.getString("doctor_id"),
                        rs.getString("template_id"), rs.getString("chief_complaint"),
                        rs.getString("present_illness"), rs.getString("past_history"),
                        rs.getString("physical_exam"), rs.getString("diagnosis"),
                        rs.getString("treatment_plan"), rs.getString("status"),
                        rs.getTimestamp("signed_at"), rs.getString("signed_by"),
                        rs.getString("signature_hash"), rs.getString("amended_from"),
                        rs.getString("amend_reason"), rs.getInt("revision")), tenantId, documentId);
        if (docs.isEmpty()) {
            return;
        }
        DocRow doc = docs.get(0);
        jdbc.update("""
                DELETE FROM cln_emr_document_version
                WHERE tenant_id = ? AND document_id = ? AND revision = ?
                """, tenantId, documentId, revision);
        Map<String, Object> content = new LinkedHashMap<>();
        content.put("chiefComplaint", doc.chiefComplaint());
        content.put("presentIllness", doc.presentIllness());
        content.put("pastHistory", doc.pastHistory());
        content.put("physicalExam", doc.physicalExam());
        content.put("diagnosis", parseDiagnosis(doc.diagnosisJson()));
        content.put("treatmentPlan", doc.treatmentPlan());
        jdbc.update("""
                INSERT INTO cln_emr_document_version (id, tenant_id, document_id, revision, status,
                    content_json, change_reason, created_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ClnSupport.id("emv"), tenantId, documentId, revision, status, toJson(content),
                changeReason, ClnSupport.operatorId(), ClnSupport.now());
    }

    private String signatureHash(DocRow doc, Timestamp signedAt) {
        return ClnCrypto.sha256Hex(ClnSupport.defaultIfBlank(doc.chiefComplaint(), "")
                + "|" + ClnSupport.defaultIfBlank(doc.presentIllness(), "")
                + "|" + ClnSupport.defaultIfBlank(doc.diagnosisJson(), "")
                + "|" + doc.doctorId() + "|" + signedAt.toInstant());
    }

    private String textChange(Map<String, Object> changes, String key, String fallback) {
        if (!changes.containsKey(key) || changes.get(key) == null) {
            return fallback;
        }
        return String.valueOf(changes.get(key)).trim();
    }

    private List<Diagnosis> parseDiagnosis(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<Diagnosis>>() {
            });
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    record DocRow(String id, String visitId, String patientId, String doctorId, String templateId,
                  String chiefComplaint, String presentIllness, String pastHistory,
                  String physicalExam, String diagnosisJson, String treatmentPlan, String status,
                  Timestamp signedAt, String signedBy, String signatureHash, String amendedFrom,
                  String amendReason, int revision) {
    }
}
