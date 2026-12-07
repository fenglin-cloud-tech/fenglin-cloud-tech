package com.fenglin.finance.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * B29 文件中台上传契约：验证云财以 multipart 转发附件、携带内部身份与上传权限，
 * 并正确解析 HUB-API-701 返回的 file_id。
 */
class FileServiceClientTest {

    @Test
    void uploadsMultipartAndParsesFileId() throws Exception {
        AtomicReference<String> capturedBody = new AtomicReference<>();
        AtomicReference<String> capturedTenant = new AtomicReference<>();
        AtomicReference<String> capturedPermissions = new AtomicReference<>();
        AtomicReference<String> capturedContentType = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/hub/v1/files", exchange -> {
            capturedBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            capturedTenant.set(exchange.getRequestHeaders().getFirst("X-Tenant-Id"));
            capturedPermissions.set(exchange.getRequestHeaders().getFirst("X-Permissions"));
            capturedContentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
            byte[] response = "{\"code\":\"0\",\"data\":{\"file_id\":424242}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();
        try {
            int port = server.getAddress().getPort();
            FileServiceClient client = new FileServiceClient("http://127.0.0.1:" + port);
            long fileId = client.upload(8701L, 5001L, "invoice.txt", "hello-file".getBytes(StandardCharsets.UTF_8),
                    "text/plain", "FIN_EXPENSE");

            assertThat(fileId).isEqualTo(424242L);
            assertThat(capturedTenant.get()).isEqualTo("8701");
            assertThat(capturedPermissions.get()).isEqualTo("biz:file:upload");
            assertThat(capturedContentType.get()).startsWith("multipart/form-data");
            assertThat(capturedBody.get()).contains("FIN_EXPENSE").contains("hello-file").contains("invoice.txt");
        } finally {
            server.stop(0);
        }
    }
}
