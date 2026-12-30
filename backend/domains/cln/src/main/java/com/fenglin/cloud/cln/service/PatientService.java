package com.fenglin.cloud.cln.service;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.cln.dao.ClnRows;
import com.fenglin.cloud.cln.dao.ClnRows.PatientRow;
import com.fenglin.cloud.cln.dto.ClnDtos.Address;
import com.fenglin.cloud.cln.dto.ClnDtos.Affected;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientCreateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientIdentifierRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientIdentifierView;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMatchCandidate;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMatchRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMatchResponse;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMergeRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMergeResult;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientPage;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientSplitRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientUpdateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientView;
import com.fenglin.cloud.cln.dto.ClnDtos.TimelineEntry;
import com.fenglin.cloud.cln.event.ClnTopics;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.eventbus.event.SearchIndexEvents;

/**
 * 患者主索引（EMPI）：建档查重、强弱匹配、合并/拆分与标识管理。
 *
 * <p>身份信息只落密文与盲索引；一证一人由唯一索引兜底，重复建档返回 409 与原患者 ID；
 * 合并只在本域与医疗扩展表内改指 patient_id，跨域通过事件通知，不跨库改表。</p>
 */
@Service
public class PatientService {

    private static final String SELECT = "SELECT id, tenant_id, patient_no, name, name_pinyin, gender, birth_date, "
            + "id_type, id_no_encrypted, id_no_hash, phone_encrypted, phone_hash, insurance_type, "
            + "insurance_no_encrypted, insurance_no_hash, address_province, address_city, address_district, "
            + "address_detail, guardian_name, guardian_phone_encrypted, primary_campus_id, status, merged_into, "
            + "allergy_summary, privacy_consent_at, photo_file_id, ext, version, created_by, created_at, "
            + "updated_at FROM cln_patient ";
    private static final int MERGE_REVOKE_DAYS = 30;

    private final JdbcTemplate jdbc;
    private final ClnCrypto crypto;
    private final ClnSequence sequence;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final ObjectMapper objectMapper;

    PatientService(JdbcTemplate jdbc, ClnCrypto crypto, ClnSequence sequence,
                   DomainEventPublisher eventPublisher, AuditClient auditClient,
                   ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.crypto = crypto;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- 建档

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PatientView create(PatientCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String name = ClnSupport.requireText(request.name(), "姓名");
        String gender = ClnSupport.enumValue(request.gender(), ClnSupport.GENDERS, "性别", null);
        LocalDate birthDate = ClnSupport.date(request.birthDate(), "出生日期", null);
        if (birthDate == null) {
            throw ClnErrors.idInvalid("出生日期不能为空");
        }
        String insuranceType = ClnSupport.enumValue(request.insuranceType(),
                ClnSupport.INSURANCE_TYPES, "医保类型", null);
        if (request.privacyConsent() == null || !request.privacyConsent()) {
            throw ClnErrors.privacyRequired("缺少患者隐私授权（privacyConsent 必须为 true）");
        }
        String idType = ClnSupport.optionalEnumValue(request.idType(), ClnSupport.ID_TYPES, "证件类型");
        String idNo = ClnSupport.trimToNull(request.idNo());
        if ((idType == null) != (idNo == null)) {
            throw ClnErrors.idInvalid("证件类型与证件号必须同时提供");
        }
        if (idNo != null) {
            validateIdNo(idType, idNo);
        }
        String phone = ClnSupport.trimToNull(request.phone());
        if (phone != null && !phone.matches("^\\+?[0-9]{6,20}$")) {
            throw ClnErrors.idInvalid("手机号格式非法");
        }
        int age = Period.between(birthDate, ClnSupport.today()).getYears();
        if (age < 18 && ClnSupport.trimToNull(request.guardianName()) == null) {
            throw ClnErrors.privacyRequired("未成年患者必须填写监护人姓名");
        }
        String campusId = ClnSupport.trimToNull(request.primaryCampusId());
        ClnSupport.assertCampus(campusId, "FL210401");

        String idNoHash = idNo == null ? null : crypto.blindIndex(idType + ":" + idNo);
        if (idNoHash != null) {
            List<String> duplicates = jdbc.queryForList("""
                    SELECT p.id FROM cln_patient p
                    WHERE p.tenant_id = ? AND p.id_no_hash = ? AND p.name = ?
                      AND p.gender = ? AND p.birth_date = ? AND p.status <> 'MERGED'
                    """, String.class, tenantId, idNoHash, name, gender, Date.valueOf(birthDate));
            if (!duplicates.isEmpty()) {
                throw ClnErrors.patientDuplicate(duplicates.get(0));
            }
        }

        String patientId = ClnSupport.id("pat");
        String patientNo = sequence.next("patient", "P");
        Timestamp now = ClnSupport.now();
        Address address = request.address();
        try {
            jdbc.update("""
                    INSERT INTO cln_patient (id, tenant_id, patient_no, name, name_pinyin, gender,
                        birth_date, id_type, id_no_encrypted, id_no_hash, phone_encrypted, phone_hash,
                        insurance_type, insurance_no_encrypted, insurance_no_hash, address_province,
                        address_city, address_district, address_detail, guardian_name,
                        guardian_phone_encrypted, primary_campus_id, status, merged_into,
                        allergy_summary, privacy_consent_at, photo_file_id, ext, version,
                        created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        'ACTIVE', NULL, ?, ?, NULL, NULL, 0, ?, ?, ?)
                    """, patientId, tenantId, patientNo, name, gender,
                    Date.valueOf(birthDate), idType,
                    crypto.encrypt(idNo), idNoHash,
                    crypto.encrypt(phone), crypto.blindIndex(phone),
                    insuranceType, crypto.encrypt(ClnSupport.trimToNull(request.insuranceNo())),
                    crypto.blindIndex(ClnSupport.trimToNull(request.insuranceNo())),
                    address == null ? null : ClnSupport.trimToNull(address.province()),
                    address == null ? null : ClnSupport.trimToNull(address.city()),
                    address == null ? null : ClnSupport.trimToNull(address.district()),
                    address == null ? null : ClnSupport.trimToNull(address.detail()),
                    ClnSupport.trimToNull(request.guardianName()),
                    crypto.encrypt(ClnSupport.trimToNull(request.guardianPhone())),
                    campusId, ClnSupport.trimToNull(request.allergySummary()), now,
                    ClnSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw duplicateFromKey(tenantId, idNoHash);
        }
        if (idNoHash != null) {
            insertIdentifier(tenantId, patientId, idType, idNo, idNoHash, null, true,
                    "MANUAL", null);
        }

        PatientRow row = require(tenantId, patientId);
        indexPatient(row);
        String idNoMasked = ClnSupport.maskIdNo(idNo);
        publish(ClnTopics.PATIENT_CREATED, Map.of(
                "patientId", patientId, "patientNo", patientNo, "name", name, "gender", gender,
                "birthDate", birthDate.toString(), "insuranceType", insuranceType,
                "campusId", campusId == null ? "" : campusId, "revision", 0,
                "effectiveAt", Instant.now().toString(), "idNoMasked",
                idNoMasked == null ? "" : idNoMasked));
        audit("cln.patient.create", "cln_patient", patientId, "SUCCESS", "建档：" + patientNo);
        return toView(row);
    }

    // ---------------------------------------------------------------- 查询与匹配

    public PatientPage list(String keyword, String idNoHash, String phoneHash, String status,
                            String page, String size, String idType) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE p.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(p.name) LIKE ? OR LOWER(p.patient_no) LIKE ?"
                    + " OR LOWER(COALESCE(p.name_pinyin,'')) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (idNoHash != null && !idNoHash.isBlank()) {
            where.append(" AND p.id_no_hash = ?");
            args.add(idNoHash.trim());
        }
        if (phoneHash != null && !phoneHash.isBlank()) {
            where.append(" AND p.phone_hash = ?");
            args.add(phoneHash.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND p.status = ?");
            args.add(status.trim().toUpperCase());
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM cln_patient p" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<PatientView> items = jdbc.query("SELECT p.* FROM cln_patient p"
                        + where + " ORDER BY p.created_at DESC LIMIT ? OFFSET ?",
                ClnRows::patient, pageArgs.toArray()).stream().map(this::toView).toList();
        int totalValue = total == null ? 0 : total;
        return new PatientPage(items, totalValue, currentPage, pageSize,
                pages(totalValue, pageSize));
    }

    /**
     * 处理明细，入参依次为patientId 入参。
     *
     * @param patientId patientId 入参
     *
     * @return 明细
     */
    public PatientView detail(String patientId) {
        String tenantId = ClnSupport.requireTenant();
        PatientRow row = require(tenantId, patientId);
        ClnSupport.assertCampus(row.campusId(), "FL210401");
        return toView(row);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public PatientMatchResponse match(PatientMatchRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String idType = ClnSupport.optionalEnumValue(request.idType(), ClnSupport.ID_TYPES, "证件类型");
        String idNo = ClnSupport.trimToNull(request.idNo());
        if (idNo != null && idType != null) {
            validateIdNo(idType, idNo);
            String hash = crypto.blindIndex(idType + ":" + idNo);
            List<PatientRow> exact = jdbc.query(SELECT + """
                    WHERE tenant_id = ? AND id_no_hash = ? AND status <> 'MERGED'
                    ORDER BY created_at LIMIT 1
                    """, ClnRows::patient, tenantId, hash);
            if (!exact.isEmpty()) {
                return new PatientMatchResponse("EXACT", toView(exact.get(0)), List.of());
            }
        }
        String name = ClnSupport.trimToNull(request.name());
        String phone = ClnSupport.trimToNull(request.phone());
        String gender = ClnSupport.optionalEnumValue(request.gender(), ClnSupport.GENDERS, "性别");
        LocalDate birthDate = ClnSupport.date(request.birthDate(), "出生日期", null);
        if (name == null && phone == null) {
            throw ClnErrors.matchInvalid("匹配条件不足：需提供证件号或姓名/手机号");
        }
        StringBuilder where = new StringBuilder("""
                 WHERE tenant_id = ? AND status <> 'MERGED' AND (
                    (phone_hash IS NOT NULL AND phone_hash = ?)
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(phone == null ? null : crypto.blindIndex(phone));
        boolean nameCriteria = name != null && birthDate != null;
        if (nameCriteria) {
            where.append(" OR (name = ? AND birth_date = ?)");
            args.add(name);
            args.add(Date.valueOf(birthDate));
        }
        where.append(")");
        appendCampusScope(where, args);
        List<PatientRow> rows = jdbc.query(SELECT + where + " ORDER BY created_at DESC LIMIT 21",
                ClnRows::patient, args.toArray());
        List<PatientMatchCandidate> candidates = new ArrayList<>();
        for (PatientRow row : rows) {
            if (candidates.size() >= 20) {
                break;
            }
            double score = 0;
            List<String> matched = new ArrayList<>();
            if (name != null && name.equals(row.name())) {
                score += 0.3;
                matched.add("NAME");
            }
            if (gender != null && gender.equals(row.gender())) {
                score += 0.1;
                matched.add("GENDER");
            }
            if (birthDate != null && birthDate.equals(row.birthDate())) {
                score += 0.3;
                matched.add("BIRTH_DATE");
            }
            if (phone != null && row.phoneHash() != null
                    && row.phoneHash().equals(crypto.blindIndex(phone))) {
                score += 0.3;
                matched.add("PHONE");
            }
            candidates.add(new PatientMatchCandidate(row.id(), row.patientNo(), row.name(),
                    row.gender(), ClnSupport.isoDate(row.birthDate()), maskIdNo(row),
                    Math.min(1.0, Math.round(score * 100) / 100.0), matched));
        }
        if (candidates.isEmpty()) {
            return new PatientMatchResponse("NONE", null, List.of());
        }
        return new PatientMatchResponse("CANDIDATE", null, candidates);
    }

    // ---------------------------------------------------------------- 更新

    /**
     * 更新相关数据，入参依次为patientId 入参、请求体。
     *
     * @param patientId patientId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PatientView update(String patientId, PatientUpdateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        PatientRow row = require(tenantId, patientId);
        ClnSupport.assertCampus(row.campusId(), "FL210401");
        if ("MERGED".equals(row.status())) {
            throw ClnErrors.patientTransition("已合并患者不可修改，请对主记录操作");
        }
        int version = request.version() == null ? row.version() : request.version();
        if (version != row.version()) {
            throw ClnErrors.patientVersionConflict();
        }
        String name = request.name() == null ? row.name()
                : ClnSupport.requireText(request.name(), "姓名");
        String gender = request.gender() == null ? row.gender()
                : ClnSupport.enumValue(request.gender(), ClnSupport.GENDERS, "性别", null);
        LocalDate birthDate = request.birthDate() == null ? row.birthDate()
                : ClnSupport.date(request.birthDate(), "出生日期", row.birthDate());
        String insuranceType = request.insuranceType() == null ? row.insuranceType()
                : ClnSupport.enumValue(request.insuranceType(), ClnSupport.INSURANCE_TYPES,
                "医保类型", null);
        String phone = ClnSupport.trimToNull(request.phone());
        Address address = request.address();
        Timestamp now = ClnSupport.now();
        int updated = jdbc.update("""
                UPDATE cln_patient SET name = ?, gender = ?, birth_date = ?, insurance_type = ?,
                    phone_encrypted = COALESCE(?, phone_encrypted),
                    phone_hash = COALESCE(?, phone_hash),
                    address_province = COALESCE(?, address_province),
                    address_city = COALESCE(?, address_city),
                    address_district = COALESCE(?, address_district),
                    address_detail = COALESCE(?, address_detail),
                    guardian_name = COALESCE(?, guardian_name),
                    primary_campus_id = COALESCE(?, primary_campus_id),
                    allergy_summary = COALESCE(?, allergy_summary),
                    version = version + 1
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, name, gender, Date.valueOf(birthDate), insuranceType,
                crypto.encrypt(phone), phone == null ? null : crypto.blindIndex(phone),
                address == null ? null : ClnSupport.trimToNull(address.province()),
                address == null ? null : ClnSupport.trimToNull(address.city()),
                address == null ? null : ClnSupport.trimToNull(address.district()),
                address == null ? null : ClnSupport.trimToNull(address.detail()),
                ClnSupport.trimToNull(request.guardianName()),
                ClnSupport.trimToNull(request.primaryCampusId()),
                ClnSupport.trimToNull(request.allergySummary()),
                tenantId, patientId, version);
        if (updated == 0) {
            throw ClnErrors.patientVersionConflict();
        }
        PatientRow updatedRow = require(tenantId, patientId);
        indexPatient(updatedRow);
        publish(ClnTopics.PATIENT_UPDATED, Map.of(
                "patientId", patientId, "changedFields", List.of("BASIC_INFO"),
                "revision", updatedRow.version(), "effectiveAt", Instant.now().toString()));
        return toView(updatedRow);
    }

    // ---------------------------------------------------------------- 合并 / 拆分

    /**
     * 合并相关数据，入参依次为来源、请求体。
     *
     * @param sourcePatientId 来源
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PatientMergeResult merge(String sourcePatientId, PatientMergeRequest request) {
        String tenantId = ClnSupport.requireTenant();
        if (request == null || request.targetPatientId() == null) {
            throw ClnErrors.mergeTargetInvalid("必须指定合并目标患者 targetPatientId");
        }
        if (!Boolean.TRUE.equals(request.confirmed())) {
            throw ClnErrors.mergeTargetInvalid("合并必须显式确认（confirmed=true）");
        }
        PatientRow source = require(tenantId, sourcePatientId);
        String targetPatientId = request.targetPatientId().trim();
        PatientRow target = require(tenantId, targetPatientId);
        ClnSupport.assertCampus(source.campusId(), "FL210401");
        ClnSupport.assertCampus(target.campusId(), "FL210401");
        if (source.id().equals(target.id())) {
            throw ClnErrors.mergeTargetInvalid("源患者与目标患者不能相同");
        }
        if ("MERGED".equals(target.status())) {
            throw ClnErrors.mergeTargetInvalid("合并目标已被合并至 " + target.mergedInto());
        }
        if ("MERGED".equals(source.status())) {
            throw ClnErrors.mergeTargetInvalid("源患者已合并至 " + source.mergedInto());
        }
        if ("DECEASED".equals(source.status()) || "DECEASED".equals(target.status())) {
            throw ClnErrors.mergeTargetInvalid("死亡患者不允许合并");
        }
        Integer activeVisits = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_visit WHERE tenant_id = ? AND patient_id = ?
                  AND status IN ('WAITING','IN_PROGRESS')
                """, Integer.class, tenantId, sourcePatientId);
        if (activeVisits != null && activeVisits > 0) {
            throw ClnErrors.mergeVisitInProgress();
        }
        int visits = count("cln_visit", tenantId, sourcePatientId);
        int orders = count("cln_order", tenantId, sourcePatientId);
        int charges = count("fin_med_charge", tenantId, sourcePatientId);
        List<String> identifierIds = jdbc.queryForList("""
                SELECT id FROM cln_patient_identifier WHERE tenant_id = ? AND patient_id = ?
                """, String.class, tenantId, sourcePatientId);
        Timestamp now = ClnSupport.now();
        String mergeLogId = ClnSupport.id("pml");
        // 目标主标识优先：源患者的标识降为非主标识后再改指，避免主标识唯一约束冲突
        jdbc.update("""
                UPDATE cln_patient_identifier SET is_primary = FALSE, primary_token = NULL
                WHERE tenant_id = ? AND patient_id = ?
                """, tenantId, sourcePatientId);
        for (String table : List.of("cln_patient_identifier", "cln_visit", "cln_order",
                "cln_emr_document", "cln_prescription", "fin_med_charge", "fin_med_settlement")) {
            jdbc.update("UPDATE " + table + " SET patient_id = ? WHERE tenant_id = ? AND patient_id = ?",
                    targetPatientId, tenantId, sourcePatientId);
        }
        jdbc.update("""
                UPDATE cln_patient SET status = 'MERGED', merged_into = ?, version = version + 1
                WHERE tenant_id = ? AND id = ?
                """, targetPatientId, tenantId, sourcePatientId);
        Map<String, Object> fieldDiff = new LinkedHashMap<>();
        fieldDiff.put("identifierIds", identifierIds);
        fieldDiff.put("sourceName", source.name());
        fieldDiff.put("targetName", target.name());
        fieldDiff.put("reason", ClnSupport.trimToNull(request.reason()));
        Map<String, Object> affected = new LinkedHashMap<>();
        affected.put("visits", visits);
        affected.put("orders", orders);
        affected.put("charges", charges);
        jdbc.update("""
                INSERT INTO cln_patient_merge_log (id, tenant_id, source_patient_id,
                    target_patient_id, merge_reason, field_diff, affected_counts, operated_by,
                    operated_at, split_at, split_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL)
                """, mergeLogId, tenantId, sourcePatientId, targetPatientId,
                ClnSupport.trimToNull(request.reason()), toJson(fieldDiff), toJson(affected),
                ClnSupport.operatorId(), now);
        PatientRow updatedSource = require(tenantId, sourcePatientId);
        publish(ClnTopics.PATIENT_MERGED, Map.of(
                "sourcePatientId", sourcePatientId, "targetPatientId", targetPatientId,
                "mergeLogId", mergeLogId, "affected", affected,
                "revision", updatedSource.version(), "effectiveAt", Instant.now().toString()));
        audit("cln.patient.merge", "cln_patient", sourcePatientId, "SUCCESS",
                "合并至 " + targetPatientId);
        return new PatientMergeResult(mergeLogId, sourcePatientId, targetPatientId,
                new Affected(visits, orders, charges), Instant.now().toString());
    }

    /**
     * 拆分相关数据，入参依次为patientId 入参、请求体。
     *
     * @param patientId patientId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PatientMergeResult split(String patientId, PatientSplitRequest request) {
        String tenantId = ClnSupport.requireTenant();
        PatientRow source = require(tenantId, patientId);
        if (!"MERGED".equals(source.status())) {
            throw ClnErrors.patientTransition("仅允许对已合并患者执行拆分回滚");
        }
        ClnSupport.assertCampus(source.campusId(), "FL210401");
        List<Map<String, Object>> logs = jdbc.queryForList("""
                SELECT id, target_patient_id, field_diff, operated_at, split_at
                FROM cln_patient_merge_log
                WHERE tenant_id = ? AND source_patient_id = ? AND split_at IS NULL
                ORDER BY operated_at DESC
                """, tenantId, patientId);
        if (logs.isEmpty()) {
            throw ClnErrors.patientTransition("未找到可回滚的合并记录");
        }
        Map<String, Object> log = logs.get(0);
        Timestamp operatedAt = (Timestamp) log.get("operated_at");
        if (operatedAt.toInstant().isBefore(Instant.now().minus(Period.ofDays(MERGE_REVOKE_DAYS)))) {
            throw ClnErrors.patientTransition("合并已超过 " + MERGE_REVOKE_DAYS + " 天，禁止拆分");
        }
        boolean restoreIdentifiers = request == null || request.restoreIdentifiers() == null
                || request.restoreIdentifiers();
        List<String> restored = new ArrayList<>();
        if (restoreIdentifiers) {
            Object ids = parseFieldDiff(String.valueOf(log.get("field_diff"))).get("identifierIds");
            List<?> identifierIds = ids instanceof List<?> list ? list : List.of();
            for (Object identifierId : identifierIds) {
                int updated = jdbc.update("""
                        UPDATE cln_patient_identifier SET patient_id = ?
                        WHERE tenant_id = ? AND id = ? AND patient_id = ?
                        """, patientId, tenantId, identifierId, log.get("target_patient_id"));
                if (updated > 0) {
                    restored.add(String.valueOf(identifierId));
                }
            }
        }
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                UPDATE cln_patient SET status = 'ACTIVE', merged_into = NULL, version = version + 1
                WHERE tenant_id = ? AND id = ?
                """, tenantId, patientId);
        jdbc.update("""
                UPDATE cln_patient_merge_log SET split_at = ?, split_by = ? WHERE tenant_id = ? AND id = ?
                """, now, ClnSupport.operatorId(), tenantId, log.get("id"));
        String splitLogId = ClnSupport.id("psl");
        Map<String, Object> restoredCounts = Map.of("identifiers", restored.size());
        jdbc.update("""
                INSERT INTO cln_patient_split_log (id, tenant_id, merge_log_id, patient_id,
                    restored_counts, split_reason, operated_by, operated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, splitLogId, tenantId, log.get("id"), patientId, toJson(restoredCounts),
                request == null ? null : ClnSupport.trimToNull(request.reason()),
                ClnSupport.operatorId(), now);
        PatientRow updated = require(tenantId, patientId);
        publish(ClnTopics.PATIENT_SPLIT, Map.of(
                "patientId", patientId, "restoredFromPatientId", log.get("target_patient_id"),
                "splitLogId", splitLogId, "revision", updated.version(),
                "effectiveAt", Instant.now().toString()));
        audit("cln.patient.split", "cln_patient", patientId, "SUCCESS", "拆分回滚");
        return new PatientMergeResult(String.valueOf(log.get("id")), patientId,
                String.valueOf(log.get("target_patient_id")),
                new Affected(count("cln_visit", tenantId, patientId),
                        count("cln_order", tenantId, patientId),
                        count("fin_med_charge", tenantId, patientId)),
                now.toInstant().toString());
    }

    // ---------------------------------------------------------------- 标识与时间线

    /**
     * 新增相关数据，入参依次为patientId 入参、请求体。
     *
     * @param patientId patientId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PatientIdentifierView addIdentifier(String patientId, PatientIdentifierRequest request) {
        String tenantId = ClnSupport.requireTenant();
        PatientRow patient = require(tenantId, patientId);
        ClnSupport.assertCampus(patient.campusId(), "FL210401");
        String idType = ClnSupport.enumValue(request.idType(), ClnSupport.ID_TYPES, "证件类型", null);
        String idNo = ClnSupport.requireText(request.idNo(), "证件号");
        validateIdNo(idType, idNo);
        String hash = crypto.blindIndex(idType + ":" + idNo);
        boolean primary = Boolean.TRUE.equals(request.isPrimary());
        if (primary) {
            jdbc.update("""
                    UPDATE cln_patient_identifier SET is_primary = FALSE, primary_token = NULL
                    WHERE tenant_id = ? AND patient_id = ? AND id_type = ? AND is_primary = TRUE
                    """, tenantId, patientId, idType);
        }
        String identifierId = ClnSupport.id("pid");
        try {
            insertIdentifier(tenantId, patientId, idType, idNo, hash,
                    ClnSupport.trimToNull(request.issuer()), primary, "MANUAL", identifierId);
        } catch (DuplicateKeyException ex) {
            List<String> existing = jdbc.queryForList("""
                    SELECT patient_id FROM cln_patient_identifier
                    WHERE tenant_id = ? AND id_type = ? AND id_no_hash = ?
                    """, String.class, tenantId, idType, hash);
            if (!existing.isEmpty() && !existing.get(0).equals(patientId)) {
                throw ClnErrors.patientDuplicate(existing.get(0));
            }
            throw ClnErrors.primaryIdentifierConflict();
        }
        return new PatientIdentifierView(identifierId, patientId, idType,
                ClnSupport.maskIdNo(idNo), primary, "VERIFIED",
                "MANUAL");
    }

    /**
     * 处理相关数据，入参依次为patientId 入参、页码、每页条数。
     *
     * @param patientId patientId 入参
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public List<TimelineEntry> timeline(String patientId, String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        PatientRow patient = require(tenantId, patientId);
        ClnSupport.assertCampus(patient.campusId(), "FL210401");
        int pageSize = Math.min(ClnSupport.size(size), 50);
        int offset = (ClnSupport.page(page) - 1) * pageSize;
        return jdbc.query("""
                SELECT id, visit_no, department_id, status, started_at, created_at
                FROM cln_visit WHERE tenant_id = ? AND patient_id = ?
                ORDER BY created_at DESC LIMIT ? OFFSET ?
                """, (rs, i) -> new TimelineEntry("VISIT", rs.getString("id"),
                ClnSupport.iso(rs.getTimestamp("started_at") == null
                        ? rs.getTimestamp("created_at") : rs.getTimestamp("started_at")),
                rs.getString("status"), "就诊 " + rs.getString("visit_no")),
                tenantId, patientId, pageSize, offset);
    }

    // ---------------------------------------------------------------- 公共查询

    PatientRow require(String tenantId, String patientId) {
        return jdbc.query(SELECT + "WHERE tenant_id = ? AND id = ?", ClnRows::patient,
                tenantId, patientId).stream().findFirst()
                .orElseThrow(ClnErrors::patientNotFound);
    }

    PatientRow requireActive(String tenantId, String patientId) {
        PatientRow row = require(tenantId, patientId);
        if (!"ACTIVE".equals(row.status())) {
            throw ClnErrors.patientTransition("患者状态为 " + row.status() + "，不可用于本次业务");
        }
        return row;
    }

    PatientView view(String tenantId, String patientId) {
        return toView(require(tenantId, patientId));
    }

    PatientView toView(PatientRow row) {
        return new PatientView(row.id(), row.patientNo(), row.name(), row.gender(),
                ClnSupport.isoDate(row.birthDate()), maskIdNo(row), maskPhone(row),
                row.insuranceType(), row.campusId(), row.status(), row.mergedInto(), row.version(),
                List.of());
    }

    String maskIdNo(PatientRow row) {
        if (row.idNoEncrypted() == null) {
            return null;
        }
        try {
            return ClnSupport.maskIdNo(crypto.decrypt(row.idNoEncrypted()));
        } catch (RuntimeException ex) {
            return "****";
        }
    }

    String maskPhone(PatientRow row) {
        if (row.phoneEncrypted() == null) {
            return null;
        }
        try {
            return ClnSupport.maskPhone(crypto.decrypt(row.phoneEncrypted()));
        } catch (RuntimeException ex) {
            return "****";
        }
    }

    boolean hasIdentity(PatientRow row) {
        return row.idNoHash() != null;
    }

    // ---------------------------------------------------------------- 私有

    private void insertIdentifier(String tenantId, String patientId, String idType, String idNo,
                                  String hash, String issuer, boolean primary, String source,
                                  String presetId) {
        String identifierId = presetId == null ? ClnSupport.id("pid") : presetId;
        jdbc.update("""
                INSERT INTO cln_patient_identifier (id, tenant_id, patient_id, id_type,
                    id_no_encrypted, id_no_hash, issuer, is_primary, primary_token, status,
                    verified_at, verified_by, source_system, external_ref, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'VERIFIED', ?, ?, ?, NULL, ?)
                """, identifierId, tenantId, patientId, idType, crypto.encrypt(idNo), hash,
                issuer, primary, primary ? "Y" : null, ClnSupport.now(),
                ClnSupport.operatorId(), source, ClnSupport.now());
    }

    private RuntimeException duplicateFromKey(String tenantId, String idNoHash) {
        if (idNoHash != null) {
            List<String> existing = jdbc.queryForList("""
                    SELECT id FROM cln_patient WHERE tenant_id = ? AND id_no_hash = ?
                    """, String.class, tenantId, idNoHash);
            if (!existing.isEmpty()) {
                return ClnErrors.patientDuplicate(existing.get(0));
            }
        }
        return ClnErrors.patientDuplicate("unknown");
    }

    private void validateIdNo(String idType, String idNo) {
        if ("ID_CARD".equals(idType)) {
            if (!ClnCrypto.validIdCard(idNo)) {
                throw ClnErrors.idInvalid("身份证号格式非法或校验位错误");
            }
            return;
        }
        if (idNo.length() < 4 || idNo.length() > 64) {
            throw ClnErrors.idInvalid("证件号长度非法");
        }
    }

    private int count(String table, String tenantId, String patientId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND patient_id = ?", Integer.class, tenantId, patientId);
        return count == null ? 0 : count;
    }

    private void appendCampusScope(StringBuilder where, List<Object> args) {
        if (TenantContextRoles.allCampus()) {
            return;
        }
        var campuses = ClnSupport.allowedCampuses();
        if (campuses.isEmpty()) {
            where.append(" AND 1 = 0");
            return;
        }
        where.append(" AND (p.primary_campus_id IS NULL OR p.primary_campus_id IN (");
        where.append(String.join(",", Collections.nCopies(campuses.size(), "?")));
        where.append("))");
        args.addAll(campuses);
    }

    private Map<String, Object> parseFieldDiff(String json) {
        try {
            return objectMapper.readValue(json, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            return Map.of();
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    private void publish(String topic, Map<String, Object> payload) {
        eventPublisher.publish(topic, topic, payload);
    }

    /**
     * 统一搜索索引投影：患者姓名/病历号可检索，权限点 cln:patient:read，单元 CLN-V01。
     * 不落身份证/手机号等敏感字段，摘要只用病历号与医保类型。
     */
    private void indexPatient(PatientRow row) {
        Map<String, Object> doc = SearchIndexEvents.document("cln.patient", row.id(), row.name(),
                row.patientNo(), "CLN-V01", "cln:patient:read");
        SearchIndexEvents.with(doc, "body", row.insuranceType());
        SearchIndexEvents.with(doc, "ownerId", ClnSupport.operatorId());
        SearchIndexEvents.with(doc, "orgId", row.campusId());
        SearchIndexEvents.with(doc, "orgPath", row.campusId() == null ? null : "/" + row.campusId());
        SearchIndexEvents.with(doc, "status", row.status());
        SearchIndexEvents.with(doc, "keywords", SearchIndexEvents.keywords(row.patientNo()));
        SearchIndexEvents.with(doc, "url", "/apps/cln?tab=patient&id=" + row.id());
        doc.put("version", row.version() + 1);
        doc.put("updatedAt", Instant.now().toString());
        eventPublisher.publish(SearchIndexEvents.TOPIC, SearchIndexEvents.UPDATED, doc);
    }

    /**
     * 启动回填/管理端重建：按租户重放全部患者索引投影，补齐历史上未投递到搜索中台的文档。
     * 逐租户设置上下文后发布，事件仍走 Outbox → 搜索服务 /internal/events，索引侧按 docId+version 幂等。
     */
    public int reindexAll() {
        List<String> tenants = jdbc.queryForList("SELECT DISTINCT tenant_id FROM cln_patient",
                String.class);
        int count = 0;
        for (String tenant : tenants) {
            TenantContext.set("search-backfill", tenant,
                    "search-backfill", "搜索索引回填", Set.of("PLATFORM_ADMIN"),
                    Set.of(), "fl-biz-cln");
            try {
                for (PatientRow row : jdbc.query(SELECT + "WHERE tenant_id = ?", ClnRows::patient,
                        tenant)) {
                    indexPatient(row);
                    count++;
                }
            } finally {
                TenantContext.clear();
            }
        }
        return count;
    }

    private void audit(String action, String type, String id, String result, String detail) {
        auditClient.record(AuditEvent.of(action, type, id, result, detail));
    }

    private static int pages(int total, int size) {
        return size <= 0 ? 0 : (total + size - 1) / size;
    }

    /** 数据范围角色判定（与 ClnSupport 保持一致，单独暴露给列表查询）。 */
    static final class TenantContextRoles {
        private TenantContextRoles() {
        }

        static boolean allCampus() {
            var roles = TenantContext.roles();
            return roles.contains("TENANT_ADMIN") || roles.contains("PLATFORM_ADMIN")
                    || roles.contains("CLN_DATA_STEWARD") || roles.contains("FINANCE_MANAGER")
                    || roles.contains("FINANCE_AUDITOR") || roles.contains("CLN_INSURANCE_OFFICER")
                    || roles.contains("CLN_MEDICAL_DIRECTOR");
        }
    }
}
