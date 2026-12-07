package com.fenglin.talent;

import com.fenglin.common.core.ErrorCode;

/**
 * 云才领域错误码，采用 03_丰麟云才_05 接口文档 1.3 节约定编码。
 */
public enum TalentErrorCode implements ErrorCode {

    PARAM_INVALID("3000001", "云才参数校验失败", 400),
    NO_PERMISSION("3000002", "人才域无权限（功能或数据）", 403),
    RESOURCE_NOT_FOUND("3000003", "人才资源不存在", 404),
    STATE_CONFLICT("3000004", "人才状态冲突（并发/重复）", 409),

    PII_DUPLICATED("3001001", "手机号或身份证号已存在", 409),
    EMPLOYEE_NOT_BOUND("3001007", "当前账号未绑定员工，无法访问员工自助数据", 403),
    ORG_STRUCTURE_INVALID("3001005", "组织编码非法或移动形成环", 400),
    ORG_NOT_EMPTY("3001006", "组织下存在在职员工/下级组织/在招需求", 409),
    HEADCOUNT_EXCEEDED("3001020", "招聘需求人数超出编制余额", 409),
    TRANSFER_EFFECTIVE_INVALID("3001090", "异动生效日非法（不得早于今天）", 400),
    SALARY_OUT_OF_BAND("3001095", "薪资超出职级薪酬带宽", 400),

    SESSION_FULL("3002005", "班次已满，已进入候补", 409),
    ENROLL_DEADLINE_PASSED("3002006", "报名已截止", 400),

    PROBATION_FLOW_FORBIDDEN("3003005", "试用期员工不可申请活水", 403),
    FLOW_IN_PROGRESS("3003006", "存在进行中的活水申请", 409),

    SURVEY_SAMPLE_INSUFFICIENT("3004005", "部门样本不足，结果不可见", 403),

    OKR_ALIGNMENT_CYCLE("3005005", "OKR 对齐形成环", 400),
    OKR_ALIGNMENT_CROSS_PERIOD("3005006", "跨周期对齐禁止", 400),
    PROPOSAL_SELF_VOTE_FORBIDDEN("3005015", "提案人不可自我投票", 403),

    ATTENDANCE_CLOCK_CONFLICT("3006005", "重复打卡或缺少上班卡", 409),
    ATTENDANCE_HANDLE_INVALID("3006006", "考勤异常处理状态非法", 400),
    ATTENDANCE_SHIFT_INVALID("3006007", "班次配置非法或编码重复", 400),
    ATTENDANCE_RULE_INVALID("3006008", "考勤规则非法或编码重复", 400),
    ATTENDANCE_SCHEDULE_INVALID("3006009", "排班计划非法或当日已存在", 409),
    ATTENDANCE_MAKEUP_LIMIT("3006010", "本月补卡次数已达上限", 409),
    LEAVE_BALANCE_INSUFFICIENT("3007005", "假期额度不足", 409),
    LEAVE_STATE_INVALID("3007006", "请假单状态不允许该操作", 409),

    PAYROLL_PERIOD_STATE_INVALID("3008005", "薪资周期状态不允许该操作", 409),
    PAYROLL_CALCULATION_EMPTY("3008006", "周期内没有可核算员工", 409),
    PAYROLL_SLIP_STATE_INVALID("3008007", "发放单状态不允许该操作", 409),
    PAYROLL_ITEM_DUPLICATED("3008008", "薪资项编码重复", 409),
    PAYROLL_BANK_ACCOUNT_MISSING("3008009", "存在未维护代发银行账户的员工", 409),
    PAYROLL_BATCH_STATE_INVALID("3008010", "发放批次状态不允许该操作", 409),
    PAYROLL_RECEIPT_INVALID("3008011", "回单数据非法（员工不在批次或回单重复）", 400),
    PAYROLL_VOUCHER_FAILED("3008012", "薪资凭证草稿生成失败", 502),

    PERFORMANCE_CYCLE_STATE_INVALID("3009005", "绩效周期状态不允许该操作", 409),
    PERFORMANCE_GOAL_STATE_INVALID("3009006", "绩效目标状态不允许该操作", 409),
    PERFORMANCE_EVALUATION_STATE_INVALID("3009007", "绩效评估状态不允许该操作", 409),
    PERFORMANCE_RESULT_NOT_READY("3009008", "绩效结果尚未就绪或未全部发布", 409);

    private final String code;
    private final String message;
    private final int httpStatus;

    TalentErrorCode(String code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
