package com.fenglin.cloud.suite.market;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.suite.bundle.SuiteArtifactRepository;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ReviewRequest;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ReviewTaskView;

/**
 * 三阶段评审状态机（设计 01 §6.2）：
 * VALIDATED → TECH_REVIEW → SECURITY_REVIEW → BUSINESS_REVIEW → （发布）PUBLISHED。
 * 任一阶段 REJECT 回到 REJECTED，RETURN 回到提交人待补。
 */
@Service
public class ReviewService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    public static final List<String> STAGES = List.of("TECH_REVIEW", "SECURITY_REVIEW",
            "BUSINESS_REVIEW");
    private static final Map<String, List<String>> REQUIRED_CHECKLIST = Map.of(
            "TECH_REVIEW", List.of("manifestSchema", "dependenciesClosed", "permissionsRegistered",
                    "menuRoutesRegistered", "upgradePath", "sandboxPassed", "gapsDeclared"),
            "SECURITY_REVIEW", List.of("signatureValid", "noExecutable", "noPrivilegeEscalation",
                    "noPiiInPackage", "egressWhitelist", "sbom"),
            "BUSINESS_REVIEW", List.of("industryPricingAligned", "noDuplicateSelling",
                    "demoReproducible", "slaDefined"));

    private final MarketRepository repository;
    private final SuiteArtifactRepository artifactRepository;
    private final DomainEventPublisher events;

    public ReviewService(MarketRepository repository, SuiteArtifactRepository artifactRepository,
                         DomainEventPublisher events) {
        this.repository = repository;
        this.artifactRepository = artifactRepository;
        this.events = events;
    }

    /**
     * 提交相关数据，入参依次为entryId 入参、请求体。
     *
     * @param entryId entryId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ReviewTaskView submit(String entryId, ReviewRequest request) {
        if (request.stage() == null || !STAGES.contains(request.stage())) {
            throw SuiteFactoryErrors.reviewForbidden("评审阶段非法：" + request.stage());
        }
        if (!List.of("APPROVE", "REJECT", "RETURN").contains(request.decision())) {
            throw SuiteFactoryErrors.reviewForbidden("评审决议非法：" + request.decision());
        }
        MarketRepository.EntryRow entry = repository.findEntry(entryId)
                .orElseThrow(() -> SuiteFactoryErrors.reviewForbidden("市场条目不存在：" + entryId));
        String reReview = reReviewStage(entry);
        if (SetHolder.TERMINAL.contains(entry.status()) && !request.stage().equals(reReview)) {
            throw SuiteFactoryErrors.reviewForbidden(
                    "条目当前状态 " + entry.status() + " 不允许该阶段评审："
                            + request.stage() + (reReview == null ? "" : "，仅允许 " + reReview));
        }
        if (!request.stage().equals(reReview)) {
            checkStageOrder(entry, request.stage());
        }
        Map<String, Boolean> checklist = request.checklist() == null ? Map.of()
                : new LinkedHashMap<>(request.checklist());
        if ("APPROVE".equals(request.decision())) {
            List<String> missing = new ArrayList<>();
            for (String item : REQUIRED_CHECKLIST.get(request.stage())) {
                if (!Boolean.TRUE.equals(checklist.get(item))) {
                    missing.add(item);
                }
            }
            if (!missing.isEmpty()) {
                throw SuiteFactoryErrors.conflict(
                        "评审清单存在未通过项，不能通过：" + String.join(",", missing));
            }
        }
        Instant now = Instant.now();
        String reviewId = "rev_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String status = switch (request.decision()) {
            case "APPROVE" -> "APPROVED";
            case "REJECT" -> "REJECTED";
            default -> "RETURNED";
        };
        repository.insertReview(new MarketRepository.ReviewRow(reviewId, entryId, entry.suiteCode(),
                entry.version(), request.stage(), status, TenantContext.userId(),
                TenantContext.userName(), json(checklist), request.comment(), now, now));

        String entryStatus;
        String versionStatus;
        switch (request.decision()) {
            case "APPROVE" -> {
                entryStatus = "REVIEWING";
                versionStatus = "REVIEWING";
            }
            case "REJECT" -> {
                entryStatus = "REJECTED";
                versionStatus = "REJECTED";
            }
            default -> {
                entryStatus = "VALIDATED";
                versionStatus = "VALIDATED";
            }
        }
        repository.updateEntryStatus(entryId, entryStatus, entry.visibility(), null);
        artifactRepository.updateVersionStatus(entry.suiteCode(), entry.version(), versionStatus,
                null, null, null);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("entryId", entryId);
        payload.put("suiteCode", entry.suiteCode());
        payload.put("version", entry.version());
        payload.put("stage", request.stage());
        payload.put("decision", request.decision());
        payload.put("reviewer", TenantContext.userId());
        payload.put("checklist", checklist);
        payload.put("reviewId", reviewId);
        payload.put("decidedAt", now.toString());
        events.publish("fl.suite.review.decided.v1", "fl.suite.review.decided.v1", payload);

        return new ReviewTaskView(reviewId, entryId, request.stage(), status,
                TenantContext.userId(), request.comment(), now.toString());
    }

    /**
     * 召回后的重新评审：只允许触发安全评审（设计 01 §6.3「召回需重新走安全评审」）。
     */
    private static String reReviewStage(MarketRepository.EntryRow entry) {
        if ("REVOKED".equals(entry.status())) {
            return "SECURITY_REVIEW";
        }
        if ("DEPRECATED".equals(entry.status())) {
            return "SECURITY_REVIEW";
        }
        return null;
    }

    private void checkStageOrder(MarketRepository.EntryRow entry, String stage) {
        if (STAGES.indexOf(stage) < 0) {
            throw SuiteFactoryErrors.reviewForbidden("评审阶段非法：" + stage);
        }
        boolean techApproved = repository.hasApprovedStage(entry.entryId(), "TECH_REVIEW");
        boolean securityApproved = repository.hasApprovedStage(entry.entryId(), "SECURITY_REVIEW");
        boolean businessApproved = repository.hasApprovedStage(entry.entryId(), "BUSINESS_REVIEW");
        switch (stage) {
            case "TECH_REVIEW" -> {
                if (businessApproved || securityApproved) {
                    throw SuiteFactoryErrors.reviewForbidden("技术评审已完成，不能回退到该阶段");
                }
            }
            case "SECURITY_REVIEW" -> {
                if (!techApproved) {
                    throw SuiteFactoryErrors.reviewForbidden("阶段越权：安全评审前必须通过技术评审");
                }
                if (businessApproved) {
                    throw SuiteFactoryErrors.reviewForbidden("商务评审已完成，不能回退到安全评审");
                }
            }
            case "BUSINESS_REVIEW" -> {
                if (!securityApproved) {
                    throw SuiteFactoryErrors.reviewForbidden("阶段越权：商务评审前必须通过安全评审");
                }
            }
            default -> throw SuiteFactoryErrors.reviewForbidden("评审阶段非法：" + stage);
        }
    }

    /**
     * 处理相关数据，入参依次为entryId 入参。
     *
     * @param entryId entryId 入参
     *
     * @return 相关数据
     */
    public boolean fullyApproved(String entryId) {
        return STAGES.stream().allMatch(stage -> repository.hasApprovedStage(entryId, stage));
    }

    private static String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    /** 终态集合（避免 switch 中的重复常量集合）。 */
    private static final class SetHolder {
        private static final Set<String> TERMINAL = Set.of("PUBLISHED",
                "DEPRECATED", "REVOKED");

        private SetHolder() {
        }
    }
}
