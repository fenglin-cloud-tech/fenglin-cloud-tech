package com.fenglin.cloud.oac.event;

/**
 * 协同办公领域事件 topic：与 ecosystem/contracts/events 下的 v1 schema 一一对应。
 */
public final class OacTopics {

    /** 公告首次发布，工作台与消息中心据此生成通知。 */
    public static final String ANNOUNCEMENT_PUBLISHED = "fl.oac.announcement.published.v1";

    /** 会议预约创建，参会人与会议室看板据此生成日程与提醒。 */
    public static final String MEETING_CREATED = "fl.oac.meeting.created.v1";

    /** 任务指派，工作台统一待办据此生成待办项。 */
    public static final String TASK_ASSIGNED = "fl.oac.task.assigned.v1";

    /** 档案归档，档案台账与合规审计据此登记保管期。 */
    public static final String ARCHIVE_ARCHIVED = "fl.oac.archive.archived.v1";

    /** 档案借阅审批通过，借阅台账与到期提醒据此启动计时。 */
    public static final String ARCHIVE_BORROWED = "fl.oac.archive.borrowed.v1";

    /** 知识文章首次发布，统一搜索与消息中心据此建立索引与通知。 */
    public static final String KNOWLEDGE_PUBLISHED = "fl.oac.knowledge.published.v1";

    /** 行政服务申请审批通过（用车/访客/用品/费用），行政台账与费用域据此登记。 */
    public static final String ADMIN_REQUEST_APPROVED = "fl.oac.admin.request.approved.v1";

    /** 办公用品出库，SCM 库存台账与费用归集据此核销引用。 */
    public static final String ADMIN_SUPPLY_ISSUED = "fl.oac.admin.supply.issued.v1";

    private OacTopics() {
    }
}
