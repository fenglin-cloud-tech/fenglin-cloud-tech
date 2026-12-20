package com.fenglin.cloud.common.serviceauth;

import org.springframework.http.HttpRequest;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;

import java.io.IOException;

/**
 * 出站客户端拦截器：服务间调用自动附加服务令牌（每次请求重新签发，避免过期）。
 * 未启用服务间认证时不附加任何头，保持本地 H2 开发可用。
 */
public class ServiceAuthInterceptor implements ClientHttpRequestInterceptor {

    private final ServiceTokenService serviceTokenService;

    public ServiceAuthInterceptor(ServiceTokenService serviceTokenService) {
        this.serviceTokenService = serviceTokenService;
    }

    @Override
    public ClientHttpResponse intercept(HttpRequest request, byte[] body,
                                        ClientHttpRequestExecution execution) throws IOException {
        String token = serviceTokenService.tokenOrNull();
        if (token != null) {
            request.getHeaders().set(ServiceTokenService.HEADER, token);
        }
        return execution.execute(request, body);
    }
}
