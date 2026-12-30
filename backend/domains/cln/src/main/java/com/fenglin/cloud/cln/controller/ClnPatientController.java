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

import com.fenglin.cloud.cln.dto.ClnDtos.PatientCreateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientIdentifierRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientIdentifierView;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMatchRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMatchResponse;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMergeRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientMergeResult;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientPage;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientSplitRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientUpdateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientView;
import com.fenglin.cloud.cln.dto.ClnDtos.TimelineEntry;
import com.fenglin.cloud.cln.service.ClnIdempotency;
import com.fenglin.cloud.cln.service.ClnSupport;
import com.fenglin.cloud.cln.service.PatientService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 患者主索引（EMPI）接口，契约见 contracts/healthcare.openapi.yaml（/api/cln/patients）。
 * 身份信息只返回脱敏值；合并/拆分为高危操作，需专用权限并全量审计。
 */
@Tag(name = "连锁医疗 · ClnPatient")
@RestController
@RequestMapping({"/api/v1/cln/patients", "/api/cln/patients"})
public class ClnPatientController {

    private final PatientService patientService;
    private final ClnIdempotency idempotency;

    public ClnPatientController(PatientService patientService, ClnIdempotency idempotency) {
        this.patientService = patientService;
        this.idempotency = idempotency;
    }

    @PostMapping
    @RequirePermission({"cln:patient:create", "cln:patient:write"})
    public ApiResponse<PatientView> create(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PatientCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("patient.create", key, request,
                PatientView.class, () -> patientService.create(request)));
    }

    @GetMapping
    @RequirePermission("cln:patient:read")
    public ApiResponse<PatientPage> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String idNoHash,
            @RequestParam(required = false) String phoneHash,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String idType,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(patientService.list(keyword, idNoHash, phoneHash, status, page, size,
                idType));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/match")
    @RequirePermission("cln:patient:read")
    public ApiResponse<PatientMatchResponse> match(@Valid @RequestBody PatientMatchRequest request) {
        return ApiResponse.ok(patientService.match(request));
    }

    /**
     * 处理明细，入参依次为patientId 入参。
     *
     * @param patientId patientId 入参
     *
     * @return 明细
     */
    @GetMapping("/{patientId}")
    @RequirePermission("cln:patient:read")
    public ApiResponse<PatientView> detail(@PathVariable String patientId) {
        return ApiResponse.ok(patientService.detail(patientId));
    }

    @PutMapping("/{patientId}")
    @RequirePermission("cln:patient:write")
    public ApiResponse<PatientView> update(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String patientId, @Valid @RequestBody PatientUpdateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("patient.update", key, request, PatientView.class,
                () -> patientService.update(patientId, request)));
    }

    @PostMapping("/{patientId}/merge")
    @RequirePermission({"cln:patient:merge"})
    public ApiResponse<PatientMergeResult> merge(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String patientId, @Valid @RequestBody PatientMergeRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("patient.merge", key, request,
                PatientMergeResult.class, () -> patientService.merge(patientId, request)));
    }

    @PostMapping("/{patientId}/split")
    @RequirePermission({"cln:patient:merge"})
    public ApiResponse<PatientMergeResult> split(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String patientId, @Valid @RequestBody(required = false) PatientSplitRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("patient.split", key, request,
                PatientMergeResult.class, () -> patientService.split(patientId, request)));
    }

    @PostMapping("/{patientId}/identifiers")
    @RequirePermission("cln:patient:write")
    public ApiResponse<PatientIdentifierView> addIdentifier(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String patientId, @Valid @RequestBody PatientIdentifierRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("patient.identifier", key, request,
                PatientIdentifierView.class,
                () -> patientService.addIdentifier(patientId, request)));
    }

    @GetMapping("/{patientId}/timeline")
    @RequirePermission("cln:patient:read")
    public ApiResponse<List<TimelineEntry>> timeline(@PathVariable String patientId,
                                                     @RequestParam(required = false) String page,
                                                     @RequestParam(required = false) String size) {
        return ApiResponse.ok(patientService.timeline(patientId, page, size));
    }
}
