package com.fenglin.file.web.dto;

public record DownloadResult(String downloadUrl, boolean watermark, String fileName, long size) {
}
