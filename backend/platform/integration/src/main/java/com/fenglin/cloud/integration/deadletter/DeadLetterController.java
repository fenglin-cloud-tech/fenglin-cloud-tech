package com.fenglin.cloud.integration.deadletter;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.integration.deadletter.DeadLetterDtos.DeadLetterView;
import com.fenglin.cloud.integration.deadletter.DeadLetterDtos.DiscardRequest;
import com.fenglin.cloud.integration.support.IdempotencyService;
import com.fenglin.cloud.integration.support.Pages;
import com.fenglin.cloud.integration.support.Pages.PageInfo;
import com.fenglin.cloud.integration.support.Pages.Paged;

/**
 * 统一死信 API（契约 Dlq 3 个 operation）。
 */
@Tag(name = "集成中台 · DeadLetter")
@RestController
@RequestMapping({"/api/v1/admin/connectors/dead-letters", "/api/admin/connectors/dead-letters"})
@RequirePermission({"admin.connector.write"})
public class DeadLetterController {

    private final DeadLetterService service;
    private final DeadLetterRepository repository;
    private final IdempotencyService idempotency;

    public DeadLetterController(DeadLetterService service, DeadLetterRepository repository,
                                IdempotencyService idempotency) {
        this.service = service;
        this.repository = repository;
        this.idempotency = idempotency;
    }

    @GetMapping
    @RequirePermission({"admin.connector.read"})
    public ApiResponse<Paged<DeadLetterView>> list(
            @RequestParam(required = false) String source,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        String tenantId = TenantContext.requireTenantId();
        int currentPage = Pages.page(page, 1);
        int pageSize = Pages.size(size, 20);
        List<DeadLetterView> items = repository
                .list(tenantId, source, status, (currentPage - 1) * pageSize, pageSize)
                .stream().map(DeadLetterDtos::view).toList();
        return ApiResponse.ok(new Paged<>(items, new PageInfo(currentPage, pageSize,
                repository.count(tenantId, source, status))));
    }

    @PostMapping("/{deadLetterId}/replay")
    public ResponseEntity<ApiResponse<DeadLetterView>> replay(
            @PathVariable String deadLetterId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        idempotency.requireKey(key);
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(DeadLetterDtos.view(service.replay(deadLetterId))));
    }

    @PostMapping("/{deadLetterId}/discard")
    public ApiResponse<DeadLetterView> discard(
            @PathVariable String deadLetterId,
            @RequestHeader(value = "Idempotency-Key", required = false) String key,
            @Valid @RequestBody DiscardRequest request) {
        idempotency.requireKey(key);
        return ApiResponse.ok(DeadLetterDtos.view(
                service.discard(deadLetterId, request == null ? null : request.reason())));
    }
}
