package com.fenglin.file.web.dto;

/**
 * B5 人工维护病毒扫描状态；外部扫描服务未接入，仅记录人工判定结果。
 */
public record FileScanStatusRequest(String status, String remark) {
}
