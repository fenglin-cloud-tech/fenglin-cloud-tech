package com.fenglin.cloud.cln.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.cln.dto.ClnDtos.EmrAmendRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrCreateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrDocumentView;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrSignRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrTemplateView;
import com.fenglin.cloud.cln.dto.ClnDtos.EmrUpdateRequest;
import com.fenglin.cloud.cln.service.ClnIdempotency;
import com.fenglin.cloud.cln.service.ClnSupport;
import com.fenglin.cloud.cln.service.EmrService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 门诊电子病历接口（/api/cln/emr）。
 */
@Tag(name = "连锁医疗 · ClnEmr")
@RestController
@RequestMapping({"/api/v1/cln/emr", "/api/cln/emr"})
public class ClnEmrController {

    private final EmrService emrService;
    private final ClnIdempotency idempotency;

    public ClnEmrController(EmrService emrService, ClnIdempotency idempotency) {
        this.emrService = emrService;
        this.idempotency = idempotency;
    }

    @PostMapping("/documents")
    @RequirePermission("cln:emr:write")
    public ApiResponse<EmrDocumentView> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody EmrCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("emr.create", key, request,
                EmrDocumentView.class, () -> emrService.create(request)));
    }

    /**
     * 处理明细，入参依次为文档。
     *
     * @param documentId 文档
     *
     * @return 明细
     */
    @GetMapping("/documents/{documentId}")
    @RequirePermission("cln:emr:read")
    public ApiResponse<EmrDocumentView> detail(@PathVariable String documentId) {
        return ApiResponse.ok(emrService.detail(documentId));
    }

    @PutMapping("/documents/{documentId}")
    @RequirePermission("cln:emr:write")
    public ApiResponse<EmrDocumentView> update(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String documentId, @Valid @RequestBody EmrUpdateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("emr.update", key, request,
                EmrDocumentView.class, () -> emrService.update(documentId, request)));
    }

    @PostMapping("/documents/{documentId}/sign")
    @RequirePermission("cln:emr:sign")
    public ApiResponse<EmrDocumentView> sign(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String documentId, @Valid @RequestBody(required = false) EmrSignRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("emr.sign", key, request, EmrDocumentView.class,
                () -> emrService.sign(documentId, request)));
    }

    @PostMapping("/documents/{documentId}/amend")
    @RequirePermission("cln:emr:sign")
    public ApiResponse<EmrDocumentView> amend(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String documentId, @Valid @RequestBody EmrAmendRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("emr.amend", key, request,
                EmrDocumentView.class, () -> emrService.amend(documentId, request)));
    }

    @GetMapping("/templates")
    @RequirePermission("cln:emr:read")
    public ApiResponse<List<EmrTemplateView>> templates(
            @RequestParam(required = false) String departmentId) {
        return ApiResponse.ok(emrService.templates(departmentId));
    }
}
