package com.fenglin.cloud.integration.adapter;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.integration.adapter.AdapterException.FailureType;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchPage;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeResult;
import com.fenglin.cloud.integration.adapter.AdapterModels.SendRequest;

/**
 * FILE（SFTP/S3）适配器占位：文件交换依赖 SFTP/S3 客户端与对象存储组件，
 * 本构建未引入外部依赖，调用时返回明确的不可重试错误，避免静默失败。
 * 大文件（> 50MB）按设计走对象存储，不进入同步主链路。
 */
@Component
public class FileConnectorAdapter implements ConnectorAdapter {

    private static final String MESSAGE =
            "FILE/SFTP 适配器未启用：需部署 SFTP/S3 客户端组件后再开启文件交换";

    @Override
    public boolean supports(String protocol) {
        return "FILE".equalsIgnoreCase(protocol) || "SFTP".equalsIgnoreCase(protocol);
    }

    @Override
    public FetchPage fetch(FetchRequest request) {
        throw new AdapterException(FailureType.PERMANENT, MESSAGE);
    }

    @Override
    public ProbeResult probe(ProbeRequest request) {
        throw new AdapterException(FailureType.PERMANENT, MESSAGE);
    }

    @Override
    public void send(SendRequest request) {
        throw new AdapterException(FailureType.PERMANENT, MESSAGE);
    }
}
