package com.fenglin.cloud.cln.controller;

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

import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationCancelRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationCancelResult;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationCreateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationPage;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationReassignRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationView;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotBatchResult;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotCloseRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotCreateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotPage;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotPublishRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotView;
import com.fenglin.cloud.cln.service.ClnIdempotency;
import com.fenglin.cloud.cln.service.ClnSupport;
import com.fenglin.cloud.cln.service.RegistrationService;
import com.fenglin.cloud.cln.service.ScheduleService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 号源与挂号接口（/api/cln/schedule-slots、/api/cln/registrations）。
 */
@Tag(name = "连锁医疗 · ClnRegistration")
@RestController
@RequestMapping({"/api/v1/cln", "/api/cln"})
public class ClnRegistrationController {

    private final ScheduleService scheduleService;
    private final RegistrationService registrationService;
    private final ClnIdempotency idempotency;

    public ClnRegistrationController(ScheduleService scheduleService,
                                     RegistrationService registrationService,
                                     ClnIdempotency idempotency) {
        this.scheduleService = scheduleService;
        this.registrationService = registrationService;
        this.idempotency = idempotency;
    }

    // ---------------------------------------------------------------- 号源

    @GetMapping("/schedule-slots")
    @RequirePermission("cln:schedule:read")
    public ApiResponse<SlotPage> slots(@RequestParam(required = false) String campusId,
                                       @RequestParam(required = false) String departmentId,
                                       @RequestParam(required = false) String doctorId,
                                       @RequestParam(required = false) String slotDate,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String page,
                                       @RequestParam(required = false) String size) {
        return ApiResponse.ok(scheduleService.list(campusId, departmentId, doctorId, slotDate,
                status, page, size));
    }

    @PostMapping("/schedule-slots")
    @RequirePermission("cln:schedule:write")
    public ApiResponse<SlotView> createSlot(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SlotCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("schedule.create", key, request, SlotView.class,
                () -> scheduleService.create(request)));
    }

    @PostMapping("/schedule-slots/publish")
    @RequirePermission("cln:schedule:publish")
    public ApiResponse<SlotBatchResult> publish(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody SlotPublishRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("schedule.publish", key, request,
                SlotBatchResult.class, () -> scheduleService.publish(request.slotIds())));
    }

    @PostMapping("/schedule-slots/{slotId}/close")
    @RequirePermission("cln:schedule:publish")
    public ApiResponse<SlotView> closeSlot(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String slotId, @Valid @RequestBody(required = false) SlotCloseRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("schedule.close", key, request, SlotView.class,
                () -> scheduleService.close(slotId, request == null ? null : request.reason())));
    }

    // ---------------------------------------------------------------- 挂号

    @PostMapping("/registrations")
    @RequirePermission({"cln:registration:create", "cln:registration:self"})
    public ApiResponse<RegistrationView> register(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody RegistrationCreateRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("registration.create", key, request,
                RegistrationView.class, () -> registrationService.create(request)));
    }

    @GetMapping("/registrations")
    @RequirePermission({"cln:registration:read", "cln:registration:self"})
    public ApiResponse<RegistrationPage> registrations(
            @RequestParam(required = false) String patientId,
            @RequestParam(required = false) String visitDate,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String channel,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(registrationService.list(patientId, visitDate, status, channel, page,
                size));
    }

    /**
     * 处理相关数据，入参依次为registrationId 入参。
     *
     * @param registrationId registrationId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/registrations/{registrationId}")
    @RequirePermission({"cln:registration:read", "cln:registration:self"})
    public ApiResponse<RegistrationView> registration(@PathVariable String registrationId) {
        return ApiResponse.ok(registrationService.detail(registrationId));
    }

    @PostMapping("/registrations/{registrationId}/cancel")
    @RequirePermission({"cln:registration:cancel", "cln:registration:self"})
    public ApiResponse<RegistrationCancelResult> cancel(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String registrationId,
            @Valid @RequestBody(required = false) RegistrationCancelRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("registration.cancel", key, request,
                RegistrationCancelResult.class,
                () -> registrationService.cancel(registrationId, request)));
    }

    @PostMapping("/registrations/{registrationId}/reassign")
    @RequirePermission({"cln:registration:create", "cln:registration:self"})
    public ApiResponse<RegistrationView> reassign(
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @PathVariable String registrationId,
            @Valid @RequestBody RegistrationReassignRequest request) {
        String key = ClnSupport.idempotencyKey(idempotencyKey);
        return ApiResponse.ok(idempotency.execute("registration.reassign", key, request,
                RegistrationView.class,
                () -> registrationService.reassign(registrationId, request)));
    }
}
