package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 测试用 IAM 账号服务桩：验证 HCM 入职开通、调岗同步与离职停用的请求内容。
 */
final class HcmIamStub {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> CALLS = Collections.synchronizedList(new ArrayList<>());
    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static HttpServer server;

    private HcmIamStub() {
    }

    static synchronized void start() {
        if (server != null) {
            return;
        }
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/api/internal/iam/accounts", HcmIamStub::handle);
            server.start();
        } catch (IOException ex) {
            throw new IllegalStateException("无法启动 IAM 账号服务桩", ex);
        }
    }

    static String baseUrl() {
        start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    static void reset() {
        CALLS.clear();
        SEQUENCE.set(0);
    }

    static List<String> calls() {
        synchronized (CALLS) {
            return new ArrayList<>(CALLS);
        }
    }

    private static void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        if (path.endsWith("/disable")) {
            CALLS.add("DISABLE|" + path.split("/")[5]);
            respond(exchange, "{\"userId\":\"" + path.split("/")[5]
                    + "\",\"username\":null,\"status\":\"DISABLED\",\"employeeId\":null}");
            return;
        }
        if (path.endsWith("/org")) {
            JsonNode node = MAPPER.readTree(body);
            CALLS.add("ORG|" + path.split("/")[5] + "|" + node.path("departmentId").asText("")
                    + "|" + node.path("positionId").asText(""));
            respond(exchange, "{\"userId\":\"" + path.split("/")[5]
                    + "\",\"username\":null,\"status\":\"ACTIVE\",\"employeeId\":null}");
            return;
        }
        JsonNode node = MAPPER.readTree(body);
        String employeeId = node.path("employeeId").asText("");
        String username = node.path("username").asText("");
        String userId = "u_stub_" + SEQUENCE.incrementAndGet();
        CALLS.add("PROVISION|" + employeeId + "|" + username + "|"
                + node.path("departmentId").asText("") + "|"
                + node.path("positionId").asText(""));
        respond(exchange, "{\"userId\":\"" + userId + "\",\"username\":\"" + username
                + "\",\"status\":\"PENDING\",\"employeeId\":\"" + employeeId + "\"}");
    }

    private static void respond(HttpExchange exchange, String data) throws IOException {
        byte[] payload = ("{\"code\":\"OK\",\"message\":\"success\",\"requestId\":\"\",\"data\":"
                + data + "}").getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json;charset=UTF-8");
        exchange.sendResponseHeaders(200, payload.length);
        exchange.getResponseBody().write(payload);
        exchange.close();
    }
}
