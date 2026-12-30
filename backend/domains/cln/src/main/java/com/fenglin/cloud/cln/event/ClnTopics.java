package com.fenglin.cloud.cln.event;

/**
 * 临床域领域事件 topic：与 PRD（docs/vertical-prd/01-healthcare）事件表一一对应。
 * 全部经事务性 Outbox 投递，消费端按 eventId 幂等、按 revision 丢弃旧事件。
 */
public final class ClnTopics {

    public static final String PATIENT_CREATED = "fl.cln.patient.created.v1";
    public static final String PATIENT_UPDATED = "fl.cln.patient.updated.v1";
    public static final String PATIENT_MERGED = "fl.cln.patient.merged.v1";
    public static final String PATIENT_SPLIT = "fl.cln.patient.split.v1";

    public static final String SCHEDULE_PUBLISHED = "fl.cln.schedule.published.v1";
    public static final String REGISTRATION_CREATED = "fl.cln.registration.created.v1";
    public static final String REGISTRATION_CANCELLED = "fl.cln.registration.cancelled.v1";
    public static final String REGISTRATION_NO_SHOW = "fl.cln.registration.no_show.v1";

    public static final String VISIT_CHECKED_IN = "fl.cln.visit.checked_in.v1";
    public static final String VISIT_TRIAGED = "fl.cln.visit.triaged.v1";
    public static final String QUEUE_CALLED = "fl.cln.queue.called.v1";
    public static final String VISIT_STARTED = "fl.cln.visit.started.v1";
    public static final String VISIT_FINISHED = "fl.cln.visit.finished.v1";
    public static final String VISIT_TRANSFERRED = "fl.cln.visit.transferred.v1";

    public static final String ORDER_CREATED = "fl.cln.order.created.v1";
    public static final String ORDER_EXECUTED = "fl.cln.order.executed.v1";
    public static final String ORDER_STOPPED = "fl.cln.order.stopped.v1";

    public static final String EMR_SIGNED = "fl.cln.emr.signed.v1";
    public static final String PRESCRIPTION_ISSUED = "fl.cln.prescription.issued.v1";
    public static final String PRESCRIPTION_DISPENSED = "fl.cln.prescription.dispensed.v1";

    public static final String LIS_RESULT_READY = "fl.cln.lis.result.ready.v1";
    public static final String LIS_CRITICAL_RAISED = "fl.cln.lis.critical.raised.v1";
    public static final String PACS_STUDY_INDEXED = "fl.cln.pacs.study.indexed.v1";
    public static final String PACS_REPORT_RELEASED = "fl.cln.pacs.report.released.v1";

    public static final String MED_ITEM_PRICE_CHANGED = "fl.fin.medical.item.price_changed.v1";
    public static final String MED_CHARGE_PAID = "fl.fin.medical.charge.paid.v1";
    public static final String MED_CHARGE_REFUNDED = "fl.fin.medical.charge.refunded.v1";
    public static final String MED_CHARGE_VOIDED = "fl.fin.medical.charge.voided.v1";
    public static final String MED_DAYCLOSE_COMPLETED = "fl.fin.medical.dayclose.completed.v1";
    public static final String MED_SETTLEMENT_CONFIRMED = "fl.fin.medical.settlement.confirmed.v1";
    public static final String MED_SETTLEMENT_VOIDED = "fl.fin.medical.settlement.voided.v1";
    public static final String MED_CLAIM_SUBMITTED = "fl.fin.medical.claim.submitted.v1";
    public static final String MED_CLAIM_RECONCILED = "fl.fin.medical.claim.reconciled.v1";

    private ClnTopics() {
    }
}
