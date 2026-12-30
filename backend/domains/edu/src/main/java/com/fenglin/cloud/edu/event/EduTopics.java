package com.fenglin.cloud.edu.event;

/**
 * 教育域领域事件 topic（PRD 各模块 §领域事件）。
 * 全部经事务性 Outbox 投递；消费端按 eventId 幂等、按 revision 丢弃旧事件。
 */
public final class EduTopics {

    // 招生与录取（EDU-V03）
    public static final String ADMISSION_APPLIED = "fl.edu.admission.applied.v1";
    public static final String ADMISSION_REVIEWED = "fl.edu.admission.reviewed.v1";
    public static final String ADMISSION_OFFERED = "fl.edu.admission.offered.v1";
    public static final String ADMISSION_CONFIRMED = "fl.edu.admission.confirmed.v1";
    public static final String ADMISSION_ENROLLED = "fl.edu.admission.enrolled.v1";

    // 学籍与异动（EDU-V02）
    public static final String STUDENT_REGISTERED = "fl.edu.student.registered.v1";
    public static final String STUDENT_TERM_REGISTERED = "fl.edu.student.term_registered.v1";
    public static final String STUDENT_STATUS_CHANGE_REQUESTED = "fl.edu.student.status_change_requested.v1";
    public static final String STUDENT_STATUS_CHANGED = "fl.edu.student.status_changed.v1";
    public static final String STUDENT_GRADUATED = "fl.edu.student.graduated.v1";

    // 教务排课与考务（EDU-V01）
    public static final String CLASS_PUBLISHED = "fl.edu.class.published.v1";
    public static final String SCHEDULE_PUBLISHED = "fl.edu.schedule.published.v1";
    public static final String SCHEDULE_ADJUSTED = "fl.edu.schedule.adjusted.v1";
    public static final String EXAM_ARRANGED = "fl.edu.exam.arranged.v1";

    // 教育收费与退费（FIN-V02）
    public static final String FIN_BILL_ISSUED = "fl.fin.education.bill.issued.v1";
    public static final String FIN_PAYMENT_RECEIVED = "fl.fin.education.payment.received.v1";
    public static final String FIN_REFUND_APPROVED = "fl.fin.education.refund.approved.v1";
    public static final String FIN_REFUND_PAID = "fl.fin.education.refund.paid.v1";
    public static final String FIN_BILL_OVERDUE = "fl.fin.education.bill.overdue.v1";

    private EduTopics() {
    }
}
