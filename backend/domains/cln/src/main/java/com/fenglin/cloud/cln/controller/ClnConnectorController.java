package com.fenglin.cloud.cln.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.cln.dto.ClnDtos.HisPatientRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultAck;
import com.fenglin.cloud.cln.dto.ClnDtos.LisResultRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.LisSpecimenRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PacsReportRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PacsStudyRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.PatientView;
import com.fenglin.cloud.cln.service.ClnIdempotency;
import com.fenglin.cloud.cln.service.ClnSupport;
import com.fenglin.cloud.cln.service.OrderService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * LIS/PACS/HIS 连接器回调（/api/cln）。
 *
 * <p>平台只登记申请与结果索引，检查检验主数据与影像归第三方系统；同一标本结果号/检查 UID 幂等，
 * 重复推送返回首次结果（duplicated=true），不重复写库、不重复投递事件。</p>
 */
@Tag(name = "连锁医疗 · ClnConnector")
@RestController
@RequestMapping({"/api/v1/cln", "/api/cln"})
public class ClnConnectorController {

    private final OrderService orderService;
    private final ClnIdempotency idempotency;

    public ClnConnectorController(OrderService orderService, ClnIdempotency idempotency) {
        this.orderService = orderService;
        this.idempotency = idempotency;
    }

    @PostMapping("/lis/results")
    @RequirePermission("cln:connector:write")
    public ApiResponse<LisResultAck> lisResult(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody LisResultRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("connector.lis.result", key, request,
                LisResultAck.class, () -> orderService.receiveLisResult(request)));
    }

    @PostMapping("/lis/specimens")
    @RequirePermission("cln:connector:write")
    public ApiResponse<LisResultAck> lisSpecimen(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody LisSpecimenRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("connector.lis.specimen", key, request,
                LisResultAck.class, () -> orderService.receiveLisSpecimen(request)));
    }

    @PostMapping("/pacs/studies")
    @RequirePermission("cln:connector:write")
    public ApiResponse<LisResultAck> pacsStudy(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PacsStudyRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("connector.pacs.study", key, request,
                LisResultAck.class, () -> orderService.receivePacsStudy(request)));
    }

    @PostMapping("/pacs/reports")
    @RequirePermission("cln:connector:write")
    public ApiResponse<LisResultAck> pacsReport(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PacsReportRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("connector.pacs.report", key, request,
                LisResultAck.class, () -> orderService.receivePacsReport(request)));
    }

    @PostMapping("/his/patients")
    @RequirePermission("cln:connector:write")
    public ApiResponse<PatientView> hisPatient(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody HisPatientRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("connector.his.patient", key, request,
                PatientView.class, () -> orderService.syncHisPatient(request)));
    }
}
