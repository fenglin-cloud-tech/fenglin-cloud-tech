package com.fenglin.cloud.grc;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;

/** 合同内部接口：供 CRM（合同 SoR = GRC）与跨域生效流程调用。 */
@Tag(name = "治理合规 · GrcInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/grc", "/api/internal/grc"})
public class GrcInternalController {

    private final GrcInternalService internalService;

    public GrcInternalController(GrcInternalService internalService) {
        this.internalService = internalService;
    }

    @PostMapping("/contracts")
    public ApiResponse<Map<String, Object>> create(@Valid @RequestBody Map<String, Object> request) {
        return ApiResponse.ok(internalService.createFromCrm(request));
    }

    @GetMapping("/contracts/{contractId}")
    public ApiResponse<Map<String, Object>> get(@PathVariable String contractId) {
        return ApiResponse.ok(internalService.submit(contractId));
    }

    @PostMapping("/contracts/{contractId}/submit")
    public ApiResponse<Map<String, Object>> submit(@PathVariable String contractId) {
        return ApiResponse.ok(internalService.submit(contractId));
    }

    @PostMapping("/contracts/{contractId}/sign")
    public ApiResponse<Map<String, Object>> sign(@PathVariable String contractId,
                                                 @Valid @RequestBody(required = false)
                                                 Map<String, Object> request) {
        return ApiResponse.ok(internalService.sign(contractId, request));
    }

    @PostMapping("/contracts/{contractId}/effective")
    public ApiResponse<Map<String, Object>> effective(@PathVariable String contractId) {
        return ApiResponse.ok(internalService.effective(contractId));
    }

    @PostMapping("/contracts/{contractId}/terminate")
    public ApiResponse<Map<String, Object>> terminate(@PathVariable String contractId,
                                                      @Valid @RequestBody(required = false)
                                                      Map<String, Object> request) {
        return ApiResponse.ok(internalService.terminate(contractId, request));
    }
}
