package com.fenglin.mdm.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.mdm.MdmErrorCode;
import com.fenglin.mdm.mapper.PartnerMapper;
import com.fenglin.mdm.support.MdmContext;
import com.fenglin.mdm.support.Rows;
import com.fenglin.mdm.web.dto.MdmDtos.AliasView;
import com.fenglin.mdm.web.dto.MdmDtos.MergeRequest;
import com.fenglin.mdm.web.dto.MdmDtos.MergeView;
import com.fenglin.mdm.web.dto.MdmDtos.PartnerCandidate;
import com.fenglin.mdm.web.dto.MdmDtos.PartnerCreateRequest;
import com.fenglin.mdm.web.dto.MdmDtos.PartnerCreateResult;
import com.fenglin.mdm.web.dto.MdmDtos.PartnerImportItem;
import com.fenglin.mdm.web.dto.MdmDtos.PartnerImportPlanItem;
import com.fenglin.mdm.web.dto.MdmDtos.PartnerImportRequest;
import com.fenglin.mdm.web.dto.MdmDtos.PartnerImportSummaryView;
import com.fenglin.mdm.web.dto.MdmDtos.PartnerView;
import com.fenglin.mdm.web.dto.MdmDtos.ResolveView;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 往来单位主数据服务：创建判重、别名、合并与撤销。
 *
 * 引用完整性：三表之间及与业务域之间不建外键，由本服务保证；业务域只存 partner_id，
 * 合并/撤销只置标记、不改业务外键；读取一律走 resolvePartner。
 */
@Service
@Transactional(readOnly = true)
public class PartnerService {

    private static final int MAX_MERGE_DEPTH = 8;

    private final PartnerMapper partnerMapper;

    public PartnerService(PartnerMapper partnerMapper) {
        this.partnerMapper = partnerMapper;
    }

    @Transactional
    public PartnerCreateResult create(PartnerCreateRequest request) {
        long tenantId = MdmContext.tenantId();
        long userId = MdmContext.userId();
        if (request == null || isBlank(request.name()) || isBlank(request.sourceDomain())
                || isBlank(request.sourceRef())) {
            throw new BizException(MdmErrorCode.PARAM_INVALID);
        }
        String normalized = PartnerNameNormalizer.normalize(request.name());
        if (normalized.isEmpty()) {
            throw new BizException(MdmErrorCode.PARAM_INVALID);
        }
        String dedupKey = PartnerNameNormalizer.dedupKey(tenantId, normalized);
        Map<String, Object> existing = partnerMapper.findByDedup(tenantId, dedupKey);
        if (existing != null) {
            return duplicateResult(tenantId, existing);
        }
        if (!isBlank(request.unifiedCreditCode())) {
            Map<String, Object> credit = partnerMapper.findByCreditCode(tenantId,
                    request.unifiedCreditCode().trim());
            if (credit != null) {
                return duplicateResult(tenantId, credit);
            }
        }
        List<PartnerCandidate> candidates = candidates(tenantId, 0L, normalized);
        long id = IdWorker.getId();
        String partnerType = isBlank(request.partnerType()) ? "BOTH" : request.partnerType();
        for (int attempt = 0; attempt < 3; attempt++) {
            String partnerCode = nextCode(tenantId, attempt);
            try {
                partnerMapper.insertPartner(id, tenantId, partnerCode, request.name().trim(),
                        request.shortName(), trimToNull(request.unifiedCreditCode()), request.legalRep(),
                        request.contactName(), request.contactPhone(), request.contactEmail(),
                        partnerType, request.sourceDomain().trim(), request.sourceRef().trim(),
                        normalized, dedupKey, request.remark(), userId);
                return new PartnerCreateResult(view(partnerMapper.findPartner(tenantId, id)), false,
                        candidates);
            } catch (DuplicateKeyException e) {
                Map<String, Object> raced = partnerMapper.findByDedup(tenantId, dedupKey);
                if (raced != null) {
                    return duplicateResult(tenantId, raced);
                }
                if (attempt == 2) {
                    throw new BizException(MdmErrorCode.STATE_CONFLICT);
                }
            }
        }
        throw new BizException(MdmErrorCode.STATE_CONFLICT);
    }

    /**
     * FIN-16 存量导入 dry-run：只读比对，不写库。
     *
     * 判定顺序：来源域+来源引用已存在 → UPDATE；业务域已绑定主数据 ID（existingPartnerId）→ 绑定 UPDATE；
     * 统一社会信用代码命中 → SKIP；归一化名称命中 → SKIP；其余 → CREATE。
     * 请求内同一来源引用重复 → CONFLICT；绑定与来源/信用代码指向不同单位 → CONFLICT。
     * 旧字段保留：只记录本次可回填的空字段，既有无值不覆盖。
     */
    public PartnerImportSummaryView planImport(PartnerImportRequest request) {
        long tenantId = MdmContext.tenantId();
        List<PartnerImportItem> items = request == null || request.items() == null
                ? List.of() : request.items();
        Set<String> seenSources = new HashSet<>();
        List<PartnerImportPlanItem> plans = new ArrayList<>();
        int create = 0;
        int update = 0;
        int skip = 0;
        int conflict = 0;
        for (PartnerImportItem item : items) {
            PartnerImportPlanItem plan = planImportItem(tenantId, item, seenSources);
            plans.add(plan);
            switch (plan.action()) {
                case "CREATE" -> create++;
                case "UPDATE" -> update++;
                case "SKIP" -> skip++;
                default -> conflict++;
            }
        }
        return new PartnerImportSummaryView(items.size(), create, update, skip, conflict, plans);
    }

    /**
     * FIN-16 存量导入执行：幂等 upsert，按来源域+来源引用判重，信用代码优先，
     * 业务域已绑定的单位只做绑定校验与空字段回填，不新建主数据。
     */
    @Transactional
    public PartnerImportSummaryView importPartners(PartnerImportRequest request) {
        long tenantId = MdmContext.tenantId();
        long userId = MdmContext.userId();
        List<PartnerImportItem> items = request == null || request.items() == null
                ? List.of() : request.items();
        Set<String> seenSources = new HashSet<>();
        List<PartnerImportPlanItem> results = new ArrayList<>();
        int create = 0;
        int update = 0;
        int skip = 0;
        int conflict = 0;
        for (PartnerImportItem item : items) {
            PartnerImportPlanItem plan = planImportItem(tenantId, item, seenSources);
            switch (plan.action()) {
                case "CREATE" -> {
                    PartnerCreateResult created = create(importCreateRequest(item));
                    if (created.duplicated()) {
                        results.add(plan(item, "SKIP", "RACE_DUPLICATE",
                                partnerMapper.findPartner(tenantId, created.partner().id()), null));
                        skip++;
                    } else {
                        results.add(plan(item, "CREATE", "NEW",
                                partnerMapper.findPartner(tenantId, created.partner().id()), null));
                        create++;
                    }
                }
                case "UPDATE" -> {
                    Map<String, Object> existing = partnerMapper.findPartner(tenantId,
                            plan.matchedPartnerId());
                    if (existing == null) {
                        results.add(plan(item, "CONFLICT", "BOUND_PARTNER_NOT_FOUND", null, null));
                        conflict++;
                        continue;
                    }
                    int rows = partnerMapper.fillImportFields(tenantId, plan.matchedPartnerId(),
                            trimToNull(item.shortName()), trimToNull(item.unifiedCreditCode()),
                            trimToNull(item.remark()),
                            mergePartnerType(Rows.str(existing, "partnerType"), item.partnerType()), userId);
                    if (rows == 0) {
                        results.add(plan(item, "CONFLICT", "STATE_CONFLICT", null, null));
                        conflict++;
                    } else {
                        results.add(plan);
                        update++;
                    }
                }
                case "SKIP" -> {
                    results.add(plan);
                    skip++;
                }
                default -> {
                    results.add(plan);
                    conflict++;
                }
            }
        }
        return new PartnerImportSummaryView(items.size(), create, update, skip, conflict, results);
    }

    private PartnerCreateRequest importCreateRequest(PartnerImportItem item) {
        return new PartnerCreateRequest(item.name().trim(), trimToNull(item.shortName()),
                trimToNull(item.unifiedCreditCode()), null, null, null, null,
                item.partnerType(), item.sourceDomain().trim().toUpperCase(), item.sourceRef().trim(),
                trimToNull(item.remark()));
    }

    private PartnerImportPlanItem planImportItem(long tenantId, PartnerImportItem item,
                                                 Set<String> seenSources) {
        if (item == null || isBlank(item.sourceDomain()) || isBlank(item.sourceRef())
                || isBlank(item.name())) {
            return plan(item, "CONFLICT", "INVALID", null, null);
        }
        String domain = item.sourceDomain().trim().toUpperCase();
        String ref = item.sourceRef().trim();
        String name = item.name().trim();
        if (!seenSources.add(domain + '\u0000' + ref)) {
            return plan(item, "CONFLICT", "DUPLICATE_SOURCE_REF", null, null);
        }
        String normalized = PartnerNameNormalizer.normalize(name);
        if (normalized.isEmpty()) {
            return plan(item, "CONFLICT", "INVALID", null, null);
        }
        Map<String, Object> bySource = partnerMapper.findBySource(tenantId, domain, ref);
        Map<String, Object> byBound = null;
        if (item.existingPartnerId() != null) {
            byBound = partnerMapper.findPartner(tenantId, item.existingPartnerId());
            if (byBound == null) {
                return plan(item, "CONFLICT", "BOUND_PARTNER_NOT_FOUND", null, null);
            }
            if ("MERGED".equals(Rows.str(byBound, "status"))) {
                return plan(item, "CONFLICT", "BOUND_PARTNER_MERGED", null, null);
            }
        }
        Map<String, Object> byCredit = isBlank(item.unifiedCreditCode()) ? null
                : partnerMapper.findByCreditCode(tenantId, item.unifiedCreditCode().trim());
        if (bySource != null) {
            if (byCredit != null && !samePartner(byCredit, bySource)) {
                return plan(item, "CONFLICT", "SOURCE_CREDIT_CONFLICT", bySource, null);
            }
            if (byBound != null && !samePartner(byBound, bySource)) {
                return plan(item, "CONFLICT", "SOURCE_BINDING_CONFLICT", bySource, null);
            }
            return plan(item, "UPDATE", "EXISTING_SOURCE", bySource, fillChanges(item, bySource));
        }
        if (byBound != null) {
            if (byCredit != null && !samePartner(byCredit, byBound)) {
                return plan(item, "CONFLICT", "BINDING_CREDIT_CONFLICT", byBound, null);
            }
            return plan(item, "UPDATE", "EXISTING_BINDING", byBound, fillChanges(item, byBound));
        }
        if (byCredit != null) {
            return plan(item, "SKIP", "CREDIT_CODE_MATCH", byCredit, null);
        }
        Map<String, Object> byName = partnerMapper.findByDedup(tenantId,
                PartnerNameNormalizer.dedupKey(tenantId, normalized));
        if (byName != null) {
            return plan(item, "SKIP", "NAME_MATCH", byName, null);
        }
        return plan(item, "CREATE", "NEW", null, null);
    }

    private static PartnerImportPlanItem plan(PartnerImportItem item, String action, String reason,
                                              Map<String, Object> matched, List<String> changedFields) {
        String domain = item == null ? null : trimToNull(item.sourceDomain());
        String ref = item == null ? null : trimToNull(item.sourceRef());
        String name = item == null ? null : trimToNull(item.name());
        Long matchedId = matched == null ? null : Rows.lng(matched, "id");
        String matchedCode = matched == null ? null : Rows.str(matched, "partnerCode");
        String matchedName = matched == null ? null : Rows.str(matched, "name");
        String matchedDomain = matched == null ? null : Rows.str(matched, "sourceDomain");
        String matchedRef = matched == null ? null : Rows.str(matched, "sourceRef");
        return new PartnerImportPlanItem(domain, ref, name, action, reason, matchedId, matchedCode,
                matchedName, matchedDomain, matchedRef, changedFields);
    }

    private static boolean samePartner(Map<String, Object> left, Map<String, Object> right) {
        return Objects.equals(Rows.lng(left, "id"), Rows.lng(right, "id"));
    }

    /** 旧字段保留：只回填既有为空的字段，未变更字段不列出。 */
    private static List<String> fillChanges(PartnerImportItem item, Map<String, Object> existing) {
        List<String> changed = new ArrayList<>();
        if (isBlank(Rows.str(existing, "shortName")) && !isBlank(item.shortName())) {
            changed.add("shortName");
        }
        if (isBlank(Rows.str(existing, "unifiedCreditCode")) && !isBlank(item.unifiedCreditCode())) {
            changed.add("unifiedCreditCode");
        }
        if (isBlank(Rows.str(existing, "remark")) && !isBlank(item.remark())) {
            changed.add("remark");
        }
        if (!Objects.equals(mergePartnerType(Rows.str(existing, "partnerType"), item.partnerType()),
                Rows.str(existing, "partnerType"))) {
            changed.add("partnerType");
        }
        return changed;
    }

    /** 导入不得收窄既有类型：BOTH 保持 BOTH，CUSTOMER 与 SUPPLIER 合并为 BOTH。 */
    private static String mergePartnerType(String existing, String incoming) {
        if (isBlank(incoming)) {
            return existing;
        }
        String value = incoming.trim().toUpperCase();
        if ("BOTH".equals(existing) || "BOTH".equals(value)) {
            return "BOTH";
        }
        if (isBlank(existing) || existing.equals(value)) {
            return value;
        }
        return "BOTH";
    }

    public List<PartnerView> list(String keyword, String status, int limit, int offset) {
        long tenantId = MdmContext.tenantId();
        String normalizedKeyword = isBlank(keyword) ? null : PartnerNameNormalizer.normalize(keyword);
        List<PartnerView> views = new ArrayList<>();
        for (Map<String, Object> row : partnerMapper.listPartners(tenantId, trimToNull(keyword),
                normalizedKeyword, trimToNull(status), limit, offset)) {
            views.add(view(row));
        }
        return views;
    }

    public PartnerView get(long id) {
        long tenantId = MdmContext.tenantId();
        return view(requirePartner(tenantId, id));
    }

    @Transactional
    public PartnerView disable(long id) {
        return changeStatus(id, "DISABLED");
    }

    @Transactional
    public PartnerView enable(long id) {
        return changeStatus(id, "ENABLED");
    }

    @Transactional
    public MergeView merge(MergeRequest request) {
        long tenantId = MdmContext.tenantId();
        long userId = MdmContext.userId();
        if (request == null || request.sourceId() == null || request.targetId() == null) {
            throw new BizException(MdmErrorCode.PARAM_INVALID);
        }
        long sourceId = request.sourceId();
        long targetId = request.targetId();
        if (sourceId == targetId) {
            throw new BizException(MdmErrorCode.MERGE_SELF);
        }
        Map<String, Object> source = requirePartner(tenantId, sourceId);
        Map<String, Object> target = requirePartner(tenantId, targetId);
        assertNoCycle(tenantId, sourceId, targetId);
        if ("MERGED".equals(Rows.str(source, "status")) || "MERGED".equals(Rows.str(target, "status"))) {
            throw new BizException(MdmErrorCode.STATE_CONFLICT);
        }
        long mergeId = IdWorker.getId();
        partnerMapper.insertMerge(mergeId, tenantId, sourceId, targetId, request.reason(), userId);
        if (partnerMapper.markMerged(tenantId, sourceId, targetId, userId) == 0) {
            throw new BizException(MdmErrorCode.STATE_CONFLICT);
        }
        insertAlias(tenantId, targetId, "NAME", Rows.str(source, "name"),
                Rows.str(source, "normalizedName"), mergeId, userId);
        insertAlias(tenantId, targetId, "CODE", Rows.str(source, "partnerCode"), null, mergeId, userId);
        if (!isBlank(Rows.str(source, "unifiedCreditCode"))) {
            insertAlias(tenantId, targetId, "CREDIT_CODE", Rows.str(source, "unifiedCreditCode"), null,
                    mergeId, userId);
        }
        return mergeView(partnerMapper.findMerge(tenantId, mergeId));
    }

    @Transactional
    public MergeView revoke(long mergeId) {
        long tenantId = MdmContext.tenantId();
        long userId = MdmContext.userId();
        Map<String, Object> merge = partnerMapper.findMerge(tenantId, mergeId);
        if (merge == null || !"ACTIVE".equals(Rows.str(merge, "status"))) {
            throw new BizException(MdmErrorCode.RESOURCE_NOT_FOUND);
        }
        if (partnerMapper.revokeMerge(tenantId, mergeId, userId) == 0) {
            throw new BizException(MdmErrorCode.STATE_CONFLICT);
        }
        long sourceId = Rows.lngVal(merge, "sourcePartnerId");
        if (partnerMapper.restoreMerged(tenantId, sourceId, userId) == 0) {
            throw new BizException(MdmErrorCode.STATE_CONFLICT);
        }
        partnerMapper.deactivateAliases(tenantId, mergeId, userId);
        return mergeView(partnerMapper.findMerge(tenantId, mergeId));
    }

    public ResolveView resolve(long id) {
        long tenantId = MdmContext.tenantId();
        long cursor = id;
        boolean merged = false;
        for (int depth = 0; depth < MAX_MERGE_DEPTH; depth++) {
            Map<String, Object> row = requirePartner(tenantId, cursor);
            if (!"MERGED".equals(Rows.str(row, "status"))) {
                return new ResolveView(id, cursor, Rows.str(row, "partnerCode"), Rows.str(row, "name"),
                        merged);
            }
            Long next = Rows.lng(row, "mergedInto");
            if (next == null) {
                throw new BizException(MdmErrorCode.STATE_CONFLICT);
            }
            cursor = next;
            merged = true;
        }
        throw new BizException(MdmErrorCode.MERGE_CYCLE);
    }

    public List<AliasView> aliases(long id) {
        long tenantId = MdmContext.tenantId();
        requirePartner(tenantId, id);
        List<AliasView> views = new ArrayList<>();
        for (Map<String, Object> row : partnerMapper.listAliases(tenantId, id)) {
            views.add(new AliasView(Rows.lngVal(row, "id"), Rows.str(row, "aliasType"),
                    Rows.str(row, "aliasValue"), Rows.intVal(row, "active") == 1));
        }
        return views;
    }

    private PartnerView changeStatus(long id, String status) {
        long tenantId = MdmContext.tenantId();
        requirePartner(tenantId, id);
        if (partnerMapper.updateStatus(tenantId, id, status, MdmContext.userId()) == 0) {
            throw new BizException(MdmErrorCode.STATE_CONFLICT);
        }
        return view(partnerMapper.findPartner(tenantId, id));
    }

    private void assertNoCycle(long tenantId, long sourceId, long targetId) {
        long cursor = targetId;
        for (int depth = 0; depth < MAX_MERGE_DEPTH; depth++) {
            if (cursor == sourceId) {
                throw new BizException(MdmErrorCode.MERGE_CYCLE);
            }
            Map<String, Object> row = partnerMapper.findPartner(tenantId, cursor);
            if (row == null || !"MERGED".equals(Rows.str(row, "status"))) {
                return;
            }
            Long next = Rows.lng(row, "mergedInto");
            if (next == null) {
                throw new BizException(MdmErrorCode.STATE_CONFLICT);
            }
            cursor = next;
        }
        throw new BizException(MdmErrorCode.MERGE_CYCLE);
    }

    private void insertAlias(long tenantId, long partnerId, String type, String value,
                             String normalizedValue, long mergeId, long userId) {
        if (isBlank(value)) {
            return;
        }
        partnerMapper.insertAlias(IdWorker.getId(), tenantId, partnerId, type, value, normalizedValue,
                mergeId, 1, userId);
    }

    private PartnerCreateResult duplicateResult(long tenantId, Map<String, Object> existing) {
        List<PartnerCandidate> candidates = new ArrayList<>();
        candidates.add(candidate(existing));
        long existingId = Rows.lngVal(existing, "id");
        candidates.addAll(candidates(tenantId, existingId, Rows.str(existing, "normalizedName")));
        return new PartnerCreateResult(view(existing), true, candidates);
    }

    private List<PartnerCandidate> candidates(long tenantId, long excludeId, String normalized) {
        if (normalized == null || normalized.length() < 2) {
            return List.of();
        }
        String prefix = normalized.substring(0, Math.min(4, normalized.length()));
        List<PartnerCandidate> candidates = new ArrayList<>();
        for (Map<String, Object> row : partnerMapper.findCandidates(tenantId, excludeId, normalized,
                prefix, 5)) {
            candidates.add(candidate(row));
        }
        return candidates;
    }

    private String nextCode(long tenantId, int attempt) {
        long sequence = partnerMapper.countPartners(tenantId) + 1 + attempt;
        return "BP" + String.format("%06d", sequence);
    }

    private Map<String, Object> requirePartner(long tenantId, long id) {
        Map<String, Object> row = partnerMapper.findPartner(tenantId, id);
        if (row == null) {
            throw new BizException(MdmErrorCode.RESOURCE_NOT_FOUND);
        }
        return row;
    }

    private static PartnerView view(Map<String, Object> row) {
        return new PartnerView(Rows.lngVal(row, "id"), Rows.str(row, "partnerCode"), Rows.str(row, "name"),
                Rows.str(row, "shortName"), Rows.str(row, "unifiedCreditCode"), Rows.str(row, "partnerType"),
                Rows.str(row, "status"), Rows.str(row, "sourceDomain"), Rows.str(row, "sourceRef"),
                Rows.str(row, "normalizedName"), Rows.lng(row, "mergedInto"), Rows.instant(row, "createdAt"));
    }

    private static PartnerCandidate candidate(Map<String, Object> row) {
        return new PartnerCandidate(Rows.lngVal(row, "id"), Rows.str(row, "partnerCode"),
                Rows.str(row, "name"), Rows.str(row, "normalizedName"), Rows.str(row, "status"));
    }

    private static MergeView mergeView(Map<String, Object> row) {
        return new MergeView(Rows.lngVal(row, "id"), Rows.lngVal(row, "sourcePartnerId"),
                Rows.lngVal(row, "targetPartnerId"), Rows.str(row, "status"), Rows.str(row, "reason"),
                Rows.instant(row, "mergedAt"));
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        return isBlank(value) ? null : value.trim();
    }
}
