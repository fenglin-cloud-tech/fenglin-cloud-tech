package com.fenglin.audit.web.dto;

import java.util.List;

/**
 * 审计列表分页结果：在保持 records/total/page/size 结构不变的前提下，
 * 额外返回区间内已退役月份，避免调用方把不完整的在线数据当成全量。
 */
public record AuditLogPageResult(
        List<AuditLogView> records,
        long total,
        long page,
        long size,
        List<ArchivedMonthView> archivedMonths) {
}
