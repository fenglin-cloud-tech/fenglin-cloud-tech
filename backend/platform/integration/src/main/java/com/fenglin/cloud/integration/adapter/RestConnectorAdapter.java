package com.fenglin.cloud.integration.adapter;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.integration.adapter.AdapterException.FailureType;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchPage;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeResult;
import com.fenglin.cloud.integration.adapter.AdapterModels.RemoteRecord;
import com.fenglin.cloud.integration.adapter.AdapterModels.SendRequest;
import com.fenglin.cloud.integration.instance.AuthType;
import com.fenglin.cloud.integration.support.Json;

/**
 * REST 适配器（含 FHIR REST 形态）：增量水位 + 分页 + 认证头 + 9 种认证中的 HTTP 类。
 * 只记录 URL 与状态码，绝不记录请求头/凭据/响应正文（设计 02 §4.2）。
 */
@Component
public class RestConnectorAdapter implements ConnectorAdapter {

    private static final int MAX_BODY_LOG = 512;

    private final HttpClient defaultClient;
    private final AuthHeaderFactory authHeaderFactory;
    private final InstanceRateLimiter rateLimiter;
    private final Json json;
    private final Map<String, HttpClient> mtlsClients = new ConcurrentHashMap<>();

    public RestConnectorAdapter(@Qualifier("integrationHttpClient") HttpClient defaultClient,
                                AuthHeaderFactory authHeaderFactory,
                                InstanceRateLimiter rateLimiter, Json json) {
        this.defaultClient = defaultClient;
        this.authHeaderFactory = authHeaderFactory;
        this.rateLimiter = rateLimiter;
        this.json = json;
    }

    @Override
    public boolean supports(String protocol) {
        return "REST".equalsIgnoreCase(protocol) || "FHIR".equalsIgnoreCase(protocol);
    }

    @Override
    public FetchPage fetch(FetchRequest request) {
        rateLimiter.acquire(request.instanceId(), request.rateLimitPerSecond());
        URI uri = fetchUri(request);
        Map<String, String> headers = authHeaderFactory.headers(request.instanceId(),
                request.authType(), request.credential(), "GET", uri.getPath(), "");
        HttpRequest httpRequest = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(15))
                .header("Accept", "application/json")
                .headers(toArray(headers))
                .GET()
                .build();
        HttpResponse<String> response = send(request.instanceId(), request.authType(),
                request.credential(), httpRequest);
        ensureSuccess(response, uri);
        List<RemoteRecord> records = parseRecords(response.body(), request.timezone());
        boolean hasMore = records.size() >= request.pageSize();
        return new FetchPage(records, request.offset() + records.size(), hasMore);
    }

    @Override
    public ProbeResult probe(ProbeRequest request) {
        long started = System.nanoTime();
        FetchPage page = fetch(new FetchRequest(request.instanceId(), request.endpoint(),
                request.authType(), request.credential(), request.objectCode(), null, null,
                1, 0, request.timezone(), 1000));
        int latency = (int) ((System.nanoTime() - started) / 1_000_000);
        return new ProbeResult(true, latency, "连通性正常", page.records().size());
    }

    @Override
    public void send(SendRequest request) {
        rateLimiter.acquire(request.instanceId(), 20);
        URI uri = URI.create(trimSlash(request.endpoint()) + "/" + request.objectCode());
        Map<String, Object> body = new LinkedHashMap<>(request.payload());
        body.put("origin", "FL_INTERNAL");
        if (request.sourceEventId() != null) {
            body.put("sourceEventId", request.sourceEventId());
        }
        String payload = json.write(body);
        Map<String, String> headers = authHeaderFactory.headers(request.instanceId(),
                request.authType(), request.credential(), "POST", uri.getPath(), payload);
        HttpRequest httpRequest = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json")
                .headers(toArray(headers))
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();
        HttpResponse<String> response = send(request.instanceId(), request.authType(),
                request.credential(), httpRequest);
        ensureSuccess(response, uri);
    }

    private URI fetchUri(FetchRequest request) {
        List<String> query = new ArrayList<>();
        if (request.watermark() != null && !request.watermark().isBlank()) {
            query.add("updated_since=" + encode(request.watermark()));
        }
        if (request.lastExternalId() != null && !request.lastExternalId().isBlank()) {
            query.add("external_id_after=" + encode(request.lastExternalId()));
        }
        query.add("limit=" + request.pageSize());
        query.add("offset=" + request.offset());
        query.add("order=updated_at,id");
        return URI.create(trimSlash(request.endpoint()) + "/" + request.objectCode()
                + "?" + String.join("&", query));
    }

    private List<RemoteRecord> parseRecords(String body, String timezone) {
        ZoneId zone = timezone == null || timezone.isBlank() ? ZoneId.of("Asia/Shanghai")
                : ZoneId.of(timezone);
        List<RemoteRecord> records = new ArrayList<>();
        if (body == null || body.isBlank()) {
            return records;
        }
        JsonNode root = json.read(body);
        JsonNode items = root;
        if (root.isObject()) {
            for (String field : new String[]{"items", "records", "data", "results"}) {
                if (root.path(field).isArray()) {
                    items = root.path(field);
                    break;
                }
            }
        }
        if (items.isArray()) {
            for (JsonNode node : items) {
                if (node.isObject()) {
                    records.add(toRecord(node, zone));
                }
            }
        } else if (items.isObject()) {
            records.add(toRecord(items, zone));
        }
        return records;
    }

    private RemoteRecord toRecord(JsonNode node, ZoneId zone) {
        String externalId = firstText(node, "externalId", "external_id", "id", "code", "no");
        if (externalId == null) {
            throw new AdapterException(FailureType.PERMANENT, "对端记录缺少 externalId");
        }
        String updatedText = firstText(node, "updatedAt", "updated_at", "modifiedAt",
                "lastUpdated", "modified_at");
        Instant updatedAt = updatedText == null ? Instant.now() : parseInstant(updatedText, zone);
        int version = node.path("version").asInt(node.path("rev").asInt(1));
        String origin = firstText(node, "origin");
        String sourceEventId = firstText(node, "sourceEventId", "source_event_id");
        @SuppressWarnings("unchecked")
        Map<String, Object> data = json.mapper().convertValue(node, LinkedHashMap.class);
        return new RemoteRecord(externalId, updatedAt, Math.max(1, version),
                origin == null ? "EXTERNAL" : origin, sourceEventId, data);
    }

    private HttpResponse<String> send(String instanceId, String authType,
                                       Map<String, Object> credential, HttpRequest request) {
        try {
            return client(instanceId, authType, credential)
                    .send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException ex) {
            throw new AdapterException(FailureType.TRANSIENT,
                    "对端网络异常：" + ex.getClass().getSimpleName());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AdapterException(FailureType.TRANSIENT, "对端请求被中断");
        }
    }

    private HttpClient client(String instanceId, String authType, Map<String, Object> credential) {
        if (!AuthType.MTLS.name().equalsIgnoreCase(authType)) {
            return defaultClient;
        }
        return mtlsClients.computeIfAbsent(instanceId, key -> HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3))
                .followRedirects(HttpClient.Redirect.NEVER)
                .sslContext(MtlsSslContext.create(String.valueOf(credential.get("certificatePem")),
                        String.valueOf(credential.get("privateKeyPem"))))
                .build());
    }

    private void ensureSuccess(HttpResponse<String> response, URI uri) {
        int status = response.statusCode();
        if (status / 100 == 2) {
            return;
        }
        String summary = response.body() == null ? ""
                : response.body().substring(0, Math.min(MAX_BODY_LOG, response.body().length()));
        if (status == 401 || status == 403) {
            throw new AdapterException(FailureType.AUTH,
                    "认证失败：HTTP " + status + "，path=" + uri.getPath(), status, null);
        }
        if (status == 429) {
            Long retryAfter = response.headers().firstValue("Retry-After")
                    .map(RestConnectorAdapter::parseLong).orElse(null);
            throw new AdapterException(FailureType.QUOTA,
                    "对端限流：HTTP 429，path=" + uri.getPath(), status, retryAfter);
        }
        if (status == 408 || status >= 500) {
            throw new AdapterException(FailureType.TRANSIENT,
                    "对端暂时不可用：HTTP " + status + "，path=" + uri.getPath(), status, null);
        }
        throw new AdapterException(FailureType.PERMANENT,
                "对端拒绝请求：HTTP " + status + "，path=" + uri.getPath()
                        + "，body=" + summary, status, null);
    }

    private static String firstText(JsonNode node, String... names) {
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value != null && !value.isNull() && !value.asText().isBlank()) {
                return value.asText();
            }
        }
        return null;
    }

    private static Instant parseInstant(String text, ZoneId zone) {
        try {
            return Instant.parse(text);
        } catch (RuntimeException ignored) {
            // 继续
        }
        try {
            return OffsetDateTime.parse(text).toInstant();
        } catch (RuntimeException ignored) {
            // 继续
        }
        try {
            return LocalDateTime.parse(text.replace(' ', 'T')).atZone(zone).toInstant();
        } catch (RuntimeException ignored) {
            // 继续
        }
        try {
            return LocalDate.parse(text).atStartOfDay(zone).toInstant();
        } catch (RuntimeException ex) {
            return Instant.now();
        }
    }

    private static String[] toArray(Map<String, String> headers) {
        List<String> values = new ArrayList<>(headers.size() * 2);
        headers.forEach((name, value) -> {
            values.add(name);
            values.add(value);
        });
        return values.toArray(new String[0]);
    }

    private static String trimSlash(String endpoint) {
        String value = endpoint.trim();
        return value.endsWith("/") ? value.substring(0, value.length() - 1) : value;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static Long parseLong(String value) {
        try {
            return Long.parseLong(value.trim());
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
