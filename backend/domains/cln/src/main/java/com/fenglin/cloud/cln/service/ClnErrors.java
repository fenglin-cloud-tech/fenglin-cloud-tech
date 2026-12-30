package com.fenglin.cloud.cln.service;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 临床域与医疗收费/医保错误码：类别位 1 参数、2 状态、3 并发、4 权限、5 不存在、6 前置、7 依赖。
 * 码值与 PRD 各模块 §错误码 表一致，禁止自行扩展语义。
 */
final class ClnErrors {

    private ClnErrors() {
    }

    private static ApiException of(String code, String message, HttpStatus status) {
        return new ApiException(code, message, status);
    }

    // ---------------------------------------------------------------- EMPI (CLN-V01)

    static ApiException idInvalid(String message) {
        return of("FL210101", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException matchInvalid(String message) {
        return of("FL210102", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException patientDuplicate(String patientId) {
        return of("FL210201", "重复建档：已存在患者 " + patientId + "，请复用或走合并流程",
                HttpStatus.CONFLICT);
    }

    static ApiException mergeTargetInvalid(String message) {
        return of("FL210202", message, HttpStatus.CONFLICT);
    }

    static ApiException mergeVisitInProgress() {
        return of("FL210203", "存在进行中就诊，禁止合并，请先结束就诊", HttpStatus.CONFLICT);
    }

    static ApiException patientTransition(String message) {
        return of("FL210204", message, HttpStatus.CONFLICT);
    }

    static ApiException primaryIdentifierConflict() {
        return of("FL210205", "主标识冲突：同一患者同一证件类型只允许一个主标识", HttpStatus.CONFLICT);
    }

    static ApiException patientVersionConflict() {
        return of("FL210301", "患者信息已被他人修改，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException campusForbidden() {
        return of("FL210401", "无权访问该院区数据", HttpStatus.FORBIDDEN);
    }

    static ApiException exportForbidden() {
        return of("FL210402", "明文导出未授权，请走导出审批", HttpStatus.FORBIDDEN);
    }

    static ApiException patientNotFound() {
        return of("FL210404", "患者不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException privacyRequired(String message) {
        return of("FL210422", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException connectorUnavailable(String message) {
        return of("FL210701", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    // ---------------------------------------------------------------- 号源与挂号 (CLN-V02a)

    static ApiException slotParamInvalid(String message) {
        return of("FL210111", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException slotFull() {
        return of("FL210211", "号源已满，可选择其他时段或候补", HttpStatus.CONFLICT);
    }

    static ApiException slotNotOpen() {
        return of("FL210212", "号源未发布或已停诊，请改约", HttpStatus.CONFLICT);
    }

    static ApiException registrationConflict(String message) {
        return of("FL210213", message, HttpStatus.CONFLICT);
    }

    static ApiException cancelNotAllowed(String message) {
        return of("FL210214", message, HttpStatus.CONFLICT);
    }

    static ApiException registrationTransition(String message) {
        return of("FL210215", message, HttpStatus.CONFLICT);
    }

    static ApiException registrationVersionConflict() {
        return of("FL210311", "挂号单已被他人修改，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException registrationForbidden() {
        return of("FL210411", "非本院区或非本人挂号", HttpStatus.FORBIDDEN);
    }

    static ApiException registrationNotFound() {
        return of("FL210511", "挂号单或号源不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException patientNotVerified() {
        return of("FL210611", "患者未实名或缺少监护人授权", HttpStatus.UNPROCESSABLE_ENTITY);
    }

    // ---------------------------------------------------------------- 就诊与队列 (CLN-V02b)

    static ApiException visitParamInvalid(String message) {
        return of("FL210121", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException noEffectiveRegistration() {
        return of("FL210221", "无有效挂号，不可签到", HttpStatus.CONFLICT);
    }

    static ApiException notVisitDay() {
        return of("FL210222", "非就诊日签到，请改期或退号", HttpStatus.CONFLICT);
    }

    static ApiException alreadyInVisit(String doctorId) {
        return of("FL210223", "患者已被接诊" + (doctorId == null ? "" : "（医生 " + doctorId + "）"),
                HttpStatus.CONFLICT);
    }

    static ApiException visitTransition(String message) {
        return of("FL210224", message, HttpStatus.CONFLICT);
    }

    static ApiException queueTransition(String message) {
        return of("FL210225", message, HttpStatus.CONFLICT);
    }

    static ApiException visitVersionConflict() {
        return of("FL210321", "并发操作冲突，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException visitForbidden() {
        return of("FL210421", "非本科室或非本人接诊患者", HttpStatus.FORBIDDEN);
    }

    static ApiException visitNotFound() {
        return of("FL210521", "挂号单、就诊或队列票不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException emrNotSigned() {
        return of("FL210621", "病历未签名，不可结束就诊", HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException draftOrderExists() {
        return of("FL210622", "存在草稿医嘱，请提交或作废后再结束就诊",
                HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException triageOverrideRequired() {
        return of("FL210623", "分诊降级必须填写理由", HttpStatus.UNPROCESSABLE_ENTITY);
    }

    // ---------------------------------------------------------------- 医嘱与病历 (CLN-V03)

    static ApiException orderParamInvalid(String message) {
        return of("FL210131", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException visitNotInProgress() {
        return of("FL210231", "就诊状态不允许开医嘱或写入病历", HttpStatus.CONFLICT);
    }

    static ApiException chargeItemInactive(String itemName) {
        return of("FL210232", "收费项目已停用：" + itemName, HttpStatus.CONFLICT);
    }

    static ApiException prescriptionNotIssued() {
        return of("FL210233", "处方未签名或未审核，不可发药", HttpStatus.CONFLICT);
    }

    static ApiException orderNotCancellable(String message) {
        return of("FL210234", message, HttpStatus.CONFLICT);
    }

    static ApiException prescriptionTransition(String message) {
        return of("FL210235", message, HttpStatus.CONFLICT);
    }

    static ApiException emrTransition(String message) {
        return of("FL210236", message, HttpStatus.CONFLICT);
    }

    static ApiException orderVersionConflict() {
        return of("FL210331", "版本不一致，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException notAttendingDoctor() {
        return of("FL210431", "非接诊医生或非本科室，禁止操作", HttpStatus.FORBIDDEN);
    }

    static ApiException orderNotFound() {
        return of("FL210531", "医嘱、病历或处方不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException lisResultNotFound() {
        return of("FL210532", "检验结果不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException pacsReportNotFound() {
        return of("FL210533", "影像检查或报告不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException stockShortage(String message) {
        return of("FL210631", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException emrContentMissing(String message) {
        return of("FL210632", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException downstreamUnavailable(String message) {
        return of("FL210731", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    // ---------------------------------------------------------------- 连接器回调 (CON)

    static ApiException connectorBadRequest(String message) {
        return of("FL210141", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException connectorConflict(String message) {
        return of("FL210241", message, HttpStatus.CONFLICT);
    }

    static ApiException connectorNotBound() {
        return of("FL210441", "连接器未绑定或凭据无效", HttpStatus.FORBIDDEN);
    }

    static ApiException connectorReferenceNotFound() {
        return of("FL210541", "关联患者、就诊或医嘱不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException connectorMismatch(String message) {
        return of("FL210641", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    // ---------------------------------------------------------------- 医疗收费 (FIN-V01a)

    static ApiException chargeParamInvalid(String message) {
        return of("FL240101", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException chargeStatusInvalid(String message) {
        return of("FL240201", message, HttpStatus.CONFLICT);
    }

    static ApiException dayClosed() {
        return of("FL240202", "所属日结已确认，需先反结账", HttpStatus.CONFLICT);
    }

    static ApiException refundExceeds(String message) {
        return of("FL240203", message, HttpStatus.CONFLICT);
    }

    static ApiException itemInactive() {
        return of("FL240204", "收费项目已停用或价格未生效", HttpStatus.CONFLICT);
    }

    static ApiException chargeTransition(String message) {
        return of("FL240205", message, HttpStatus.CONFLICT);
    }

    static ApiException refundTransition(String message) {
        return of("FL240206", message, HttpStatus.CONFLICT);
    }

    static ApiException chargeVersionConflict() {
        return of("FL240301", "并发收款/退费冲突，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException chargeForbidden() {
        return of("FL240401", "非本院区或无收费权限", HttpStatus.FORBIDDEN);
    }

    static ApiException chargeNotFound() {
        return of("FL240501", "收费单、项目或退费单不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException amountMismatch(String message) {
        return of("FL240601", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException paymentChannelUnavailable(String message) {
        return of("FL240701", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    // ---------------------------------------------------------------- 医保结算 (FIN-V01b)

    static ApiException settlementParamInvalid(String message) {
        return of("FL240111", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException settlementDuplicate() {
        return of("FL240211", "该收费单已有有效结算单，请勿重复结算", HttpStatus.CONFLICT);
    }

    static ApiException settlementAlreadyClaimed() {
        return of("FL240212", "结算单已在申报批次中，禁止重复申报", HttpStatus.CONFLICT);
    }

    static ApiException claimedCannotVoid() {
        return of("FL240213", "已申报结算不可撤销，请先撤回批次", HttpStatus.CONFLICT);
    }

    static ApiException settlementTransition(String message) {
        return of("FL240214", message, HttpStatus.CONFLICT);
    }

    static ApiException claimTransition(String message) {
        return of("FL240215", message, HttpStatus.CONFLICT);
    }

    static ApiException settlementVersionConflict() {
        return of("FL240311", "并发确认/申报冲突，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException settlementForbidden() {
        return of("FL240411", "无结算/申报权限或跨参保地", HttpStatus.FORBIDDEN);
    }

    static ApiException settlementNotFound() {
        return of("FL240511", "结算单、批次或差异单不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException catalogNotMatched(String message) {
        return of("FL240611", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException policyMissing() {
        return of("FL240612", "参保地无生效政策版本，仅允许本地试算", HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException claimAmountMismatch(String message) {
        return of("FL240613", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException insuranceRegionMismatch() {
        return of("FL240614", "参保地与政策不匹配", HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException insurancePlatformUnavailable(String message) {
        return of("FL240711", message, HttpStatus.SERVICE_UNAVAILABLE);
    }
}
