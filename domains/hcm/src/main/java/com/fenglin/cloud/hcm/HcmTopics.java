package com.fenglin.cloud.hcm;

/**
 * 组织人事领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 */
final class HcmTopics {

    static final String EMPLOYEE_ONBOARDED = "fl.hcm.employee.onboarded.v1";
    static final String EMPLOYEE_CHANGED = "fl.hcm.employee.changed.v1";
    static final String EMPLOYEE_OFFBOARDED = "fl.hcm.employee.offboarded.v1";
    static final String ORG_CHANGED = "fl.hcm.org.changed.v1";

    private HcmTopics() {
    }
}
