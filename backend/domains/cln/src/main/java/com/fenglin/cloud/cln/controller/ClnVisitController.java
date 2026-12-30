package com.fenglin.cloud.cln.controller;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.cln.dto.ClnDtos.CheckInResult;
import com.fenglin.cloud.cln.dto.ClnDtos.QueueSkipRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.QueueTicketView;
import com.fenglin.cloud.cln.dto.ClnDtos.QueueView;
import com.fenglin.cloud.cln.dto.ClnDtos.TriageRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.TriageView;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitFinishRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitFinishResult;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitPage;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitStartRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitTransferRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitView;
import com.fenglin.cloud.cln.service.ClnIdempotency;
import com.fenglin.cloud.cln.service.ClnSupport;
import com.fenglin.cloud.cln.service.VisitService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 签到、分诊、叫号与接诊接口（/api/cln）。
 */
@Tag(name = "连锁医疗 · ClnVisit")
@RestController
@RequestMapping({"/api/v1/cln", "/api/cln"})
public class ClnVisitController {

    private final VisitService visitService;
    private final ClnIdempotency idempotency;

    public ClnVisitController(VisitService visitService, ClnIdempotency idempotency) {
        this.visitService = visitService;
        this.idempotency = idempotency;
    }

    @PostMapping("/registrations/{registrationId}/check-in")
    @RequirePermission({"cln:visit:checkin", "cln:registration:self"})
    public ApiResponse<CheckInResult> checkIn(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String registrationId) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("visit.checkin", key,
                Map.of("registrationId", registrationId), CheckInResult.class,
                () -> visitService.checkIn(registrationId)));
    }

    @GetMapping("/queues")
    @RequirePermission("cln:queue:read")
    public ApiResponse<QueueView> queues(@RequestParam String departmentId,
                                         @RequestParam(required = false) String queueDate) {
        return ApiResponse.ok(visitService.queues(departmentId, queueDate));
    }

    @PostMapping("/queue-tickets/{ticketId}/call")
    @RequirePermission("cln:queue:call")
    public ApiResponse<QueueTicketView> call(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String ticketId) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("queue.call", key,
                Map.of("ticketId", ticketId), QueueTicketView.class,
                () -> visitService.call(ticketId)));
    }

    @PostMapping("/queue-tickets/{ticketId}/skip")
    @RequirePermission("cln:queue:call")
    public ApiResponse<QueueTicketView> skip(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String ticketId, @Valid @RequestBody(required = false) QueueSkipRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("queue.skip", key, request,
                QueueTicketView.class, () -> visitService.skip(ticketId, request)));
    }

    @PostMapping("/queue-tickets/{ticketId}/complete")
    @RequirePermission("cln:queue:call")
    public ApiResponse<QueueTicketView> complete(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String ticketId) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("queue.complete", key,
                Map.of("ticketId", ticketId), QueueTicketView.class,
                () -> visitService.complete(ticketId)));
    }

    @PostMapping("/visits")
    @RequirePermission("cln:visit:start")
    public ApiResponse<VisitView> start(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody VisitStartRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("visit.start", key, request, VisitView.class,
                () -> visitService.start(request)));
    }

    /**
     * 处理相关数据，入参依次为visitId 入参。
     *
     * @param visitId visitId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/visits/{visitId}")
    @RequirePermission("cln:visit:read")
    public ApiResponse<VisitView> visit(@PathVariable String visitId) {
        return ApiResponse.ok(visitService.detail(visitId));
    }

    @GetMapping("/visits")
    @RequirePermission("cln:visit:read")
    public ApiResponse<VisitPage> visits(@RequestParam(required = false) String departmentId,
                                         @RequestParam(required = false) String doctorId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String visitDate,
                                         @RequestParam(required = false) String from,
                                         @RequestParam(required = false) String to,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(visitService.list(departmentId, doctorId, status, visitDate, from, to,
                keyword, page, size));
    }

    @PostMapping("/visits/{visitId}/triage")
    @RequirePermission("cln:triage:write")
    public ApiResponse<TriageView> triage(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String visitId, @Valid @RequestBody TriageRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("visit.triage", key, request, TriageView.class,
                () -> visitService.triage(visitId, request)));
    }

    @PostMapping("/visits/{visitId}/finish")
    @RequirePermission("cln:visit:finish")
    public ApiResponse<VisitFinishResult> finish(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String visitId, @Valid @RequestBody(required = false) VisitFinishRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("visit.finish", key, request,
                VisitFinishResult.class, () -> visitService.finish(visitId, request)));
    }

    @PostMapping("/visits/{visitId}/transfer")
    @RequirePermission("cln:visit:transfer")
    public ApiResponse<VisitView> transfer(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String visitId, @Valid @RequestBody VisitTransferRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("visit.transfer", key, request, VisitView.class,
                () -> visitService.transfer(visitId, request)));
    }
}
