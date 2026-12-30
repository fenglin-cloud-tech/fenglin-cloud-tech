package com.fenglin.cloud.edu.service;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 教育域错误码：类别位 1 参数、2 状态、3 并发、4 权限、5 不存在、6 前置、7 依赖、8 容量。
 * 码值与 docs/vertical-prd/02-education 各模块 §错误码 表一致，禁止自行扩展语义。
 */
public final class EduErrors {

    private EduErrors() {
    }

    private static ApiException of(String code, String message, HttpStatus status) {
        return new ApiException(code, message, status);
    }

    // ---------------------------------------------------------------- 招生与录取（EDU-V03，FL22 01-09）

    public static ApiException admissionParam(String message) {
        return of("FL220101", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException applicationInvalid(String message) {
        return of("FL220102", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException planNotOpen() {
        return of("FL220201", "招生计划未发布、已关闭或不在报名窗口内", HttpStatus.CONFLICT);
    }

    static ApiException duplicateApplication(String applicationNo) {
        return of("FL220202", "该考生在本计划已有有效报名：" + applicationNo, HttpStatus.CONFLICT);
    }

    static ApiException admissionTransition(String message) {
        return of("FL220203", message, HttpStatus.CONFLICT);
    }

    static ApiException planFull() {
        return of("FL220204", "计划名额已满，可转候补", HttpStatus.CONFLICT);
    }

    static ApiException offerExpired() {
        return of("FL220205", "录取通知已过期、已撤回或已放弃，请重新申请", HttpStatus.CONFLICT);
    }

    static ApiException offerDuplicate() {
        return of("FL220203", "该报名已存在有效录取通知", HttpStatus.CONFLICT);
    }

    static ApiException admissionConcurrency() {
        return of("FL220301", "并发占位冲突，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException admissionForbidden() {
        return of("FL220401", "无权访问该校区招生数据", HttpStatus.FORBIDDEN);
    }

    static ApiException admissionNotFound() {
        return of("FL220501", "计划、报名、录取或报到单不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException admissionPrecondition(String message) {
        return of("FL220601", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException admissionDependency(String message) {
        return of("FL220701", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    static ApiException admissionCapacity(String message) {
        return of("FL220801", message, HttpStatus.TOO_MANY_REQUESTS);
    }

    // ---------------------------------------------------------------- 学籍与异动（EDU-V02，FL22 11-19）

    public static ApiException studentParam(String message) {
        return of("FL220111", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException studentStatusNotAllowed(String message) {
        return of("FL220211", message, HttpStatus.CONFLICT);
    }

    static ApiException studentDuplicate(String studentNoMasked) {
        return of("FL220212", "同证件同层次已有在籍学籍：" + studentNoMasked, HttpStatus.CONFLICT);
    }

    static ApiException statusChangeConflict() {
        return of("FL220213", "同一学生同一生效日期已存在在办或已生效异动", HttpStatus.CONFLICT);
    }

    static ApiException termClosed() {
        return of("FL220214", "学期未开放或已关闭，禁止补注册", HttpStatus.CONFLICT);
    }

    static ApiException studentVersion() {
        return of("FL220311", "学生或异动单已被他人修改，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException studentConcurrency() {
        return of("FL220311", "并发建档/异动冲突，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException studentForbidden() {
        return of("FL220411", "无权访问该院系/校区学籍数据", HttpStatus.FORBIDDEN);
    }

    public static ApiException studentNotFound() {
        return of("FL220511", "学生、异动单或毕业单不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException studentPrecondition(String message) {
        return of("FL220611", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException studentDependency(String message) {
        return of("FL220711", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    static ApiException studentCapacity(String message) {
        return of("FL220811", message, HttpStatus.TOO_MANY_REQUESTS);
    }

    // ---------------------------------------------------------------- 教务排课与考务（EDU-V01，FL22 21-29）

    public static ApiException academicParam(String message) {
        return of("FL220121", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException scheduleConflict(String message) {
        return of("FL220221", message, HttpStatus.CONFLICT);
    }

    static ApiException roomUnavailable(String message) {
        return of("FL220222", message, HttpStatus.CONFLICT);
    }

    static ApiException academicState(String message) {
        return of("FL220223", message, HttpStatus.CONFLICT);
    }

    static ApiException adjustConflict(String message) {
        return of("FL220224", message, HttpStatus.CONFLICT);
    }

    static ApiException examConflict(String message) {
        return of("FL220225", message, HttpStatus.CONFLICT);
    }

    static ApiException academicVersion() {
        return of("FL220321", "并发编辑或抢占用时段冲突，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException academicForbidden() {
        return of("FL220421", "无权操作该校区教务数据", HttpStatus.FORBIDDEN);
    }

    static ApiException academicNotFound() {
        return of("FL220521", "课程、计划、班级、排课或考试不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException academicPrecondition(String message) {
        return of("FL220621", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException academicDependency(String message) {
        return of("FL220721", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    static ApiException academicCapacity(String message) {
        return of("FL220821", message, HttpStatus.TOO_MANY_REQUESTS);
    }

    // ---------------------------------------------------------------- 教育收费与退费（FIN-V02，FL24 21-29）

    public static ApiException finParam(String message) {
        return of("FL240121", message, HttpStatus.BAD_REQUEST);
    }

    static ApiException billDuplicate() {
        return of("FL240221", "同学生同学期已有有效学期账单或批次已提交", HttpStatus.CONFLICT);
    }

    static ApiException billState(String message) {
        return of("FL240222", message, HttpStatus.CONFLICT);
    }

    static ApiException paymentMismatch(String message) {
        return of("FL240223", message, HttpStatus.CONFLICT);
    }

    static ApiException refundExceeds(String message) {
        return of("FL240224", message, HttpStatus.CONFLICT);
    }

    static ApiException refundState(String message) {
        return of("FL240225", message, HttpStatus.CONFLICT);
    }

    static ApiException reductionBelowPaid(String message) {
        return of("FL240226", message, HttpStatus.CONFLICT);
    }

    static ApiException batchDuplicate(String message) {
        return of("FL240227", message, HttpStatus.CONFLICT);
    }

    static ApiException invoiceState(String message) {
        return of("FL240228", message, HttpStatus.CONFLICT);
    }

    static ApiException periodClosed() {
        return of("FL240229", "学期/账期已关闭，请在下期处理", HttpStatus.CONFLICT);
    }

    static ApiException finConcurrency() {
        return of("FL240321", "并发收款/退费冲突，请刷新后重试", HttpStatus.CONFLICT);
    }

    static ApiException finForbidden() {
        return of("FL240421", "无收费/退费权限或越权访问", HttpStatus.FORBIDDEN);
    }

    static ApiException finNotFound() {
        return of("FL240521", "收费项目、账单、缴费或退费单不存在", HttpStatus.NOT_FOUND);
    }

    static ApiException finPrecondition(String message) {
        return of("FL240621", message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException finDependency(String message) {
        return of("FL240721", message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    static ApiException finCapacity(String message) {
        return of("FL240821", message, HttpStatus.TOO_MANY_REQUESTS);
    }
}
