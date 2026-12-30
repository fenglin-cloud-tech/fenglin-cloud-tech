package com.fenglin.cloud.integration.adapter;

import com.fenglin.cloud.integration.adapter.AdapterModels.FetchPage;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeResult;
import com.fenglin.cloud.integration.adapter.AdapterModels.SendRequest;

/**
 * 协议适配器：REST / JDBC / FILE / HL7 四类复用实现，不为单个客户新增分支（设计 02 §3.3）。
 */
public interface ConnectorAdapter {

    /** 适配器支持的目录协议。 */
    boolean supports(String protocol);

    FetchPage fetch(FetchRequest request);

    ProbeResult probe(ProbeRequest request);

    void send(SendRequest request);
}
