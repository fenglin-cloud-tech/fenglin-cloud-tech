package com.fenglin.cloud.integration.mapping;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fenglin.cloud.integration.IntegrationApplication;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingDocument;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingResult;
import com.fenglin.cloud.integration.mapping.MappingModels.MappingRule;
import com.fenglin.cloud.integration.mapping.MappingModels.Transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 映射引擎 15 个函数（AC-02-03）：确定性输出、类型转换、枚举、掩码与字段加密。
 */
@SpringBootTest(classes = IntegrationApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "fl.integration.sync.scheduler-enabled=false",
        "fl.integration.webhook.worker-enabled=false",
        "fl.integration.health.scheduler-enabled=false",
        "fl.security.crypto-salt=test-salt-0123456789"
})
class MappingEngineTest {

    @Autowired
    private MappingEngine engine;
    @Autowired
    private JdbcTemplate jdbc;

    private static Transform fn(String name, Map<String, Object> args) {
        return new Transform(name, args);
    }

    private static MappingRule rule(String source, String target, Transform... transforms) {
        return new MappingRule(source, target, List.of(transforms), false, false, "FAIL");
    }

    @Test
    void appliesAllFifteenWhitelistedFunctions() {
        String tenant = "engine-tenant";
        jdbc.update("DELETE FROM connector_lookup_dataset WHERE tenant_id = ?", tenant);
        jdbc.update("""
                        INSERT INTO connector_lookup_dataset (tenant_id, dataset_code, key_value,
                            value_json, updated_at) VALUES (?, 'dict', 'K1', ?, ?)
                        """, tenant, "{\"label\":\"标签值\"}", Timestamp.from(Instant.now()));

        Map<String, Object> source = new LinkedHashMap<>();
        source.put("trimmed", "  Alice  ");
        source.put("upper", "abc");
        source.put("lower", "ABC");
        source.put("date", "2026-12-20 08:30:00");
        source.put("amount", "123.456");
        source.put("csv", "x,y,z");
        source.put("text", "abcdef");
        source.put("status", "PAID");
        source.put("phone", "13800001111");
        source.put("first", "A");
        source.put("last", "B");

        MappingDocument document = new MappingDocument("custom_object", "INBOUND", 1, "UPSERT",
                null, List.of(
                rule("$.trimmed", "trim", fn("trim", Map.of())),
                rule("$.upper", "upper", fn("upper", Map.of())),
                rule("$.lower", "lower", fn("lower", Map.of())),
                rule("$.date", "date", fn("dateFormat",
                        Map.of("in", "yyyy-MM-dd HH:mm:ss", "out", "yyyy-MM-dd"))),
                rule("$.amount", "decimal", fn("decimal", Map.of("scale", 2))),
                rule("$.amount", "divide", fn("divide", Map.of("factor", 3))),
                rule("$.amount", "multiply", fn("multiply", Map.of("factor", 2))),
                rule("$.trimmed", "concat", fn("concat",
                        Map.of("separator", "-", "fields", List.of("$.first", "$.last")))),
                rule("$.csv", "split", fn("split", Map.of("separator", ",", "index", 1))),
                rule("$.text", "substring",
                        fn("substring", Map.of("start", 1, "length", 3))),
                rule("$.status", "mapped", fn("codeMap",
                        Map.of("map", Map.of("PAID", "CONFIRMED"), "default", "UNKNOWN"))),
                rule("const:K1", "lookedUp", fn("lookup",
                        Map.of("dataset", "dict", "key", "const:K1", "value", "label"))),
                rule("$.missing", "fallback", fn("defaultIfNull", Map.of("value", "fallback"))),
                rule("$.phone", "masked", fn("mask", Map.of("keepPrefix", 3))),
                rule("$.text", "encrypted", fn("encrypt", Map.of()))
        ), Map.of(), List.of());

        MappingResult result = engine.apply(document, source, tenant);
        assertTrue(result.errors().isEmpty(), result.errors().toString());
        Map<String, Object> target = result.target();
        assertEquals("Alice", target.get("trim"));
        assertEquals("ABC", target.get("upper"));
        assertEquals("abc", target.get("lower"));
        assertEquals("2026-12-20", target.get("date"));
        assertEquals(0, new BigDecimal("123.46").compareTo((BigDecimal) target.get("decimal")));
        assertEquals(0, new BigDecimal("41.152").compareTo((BigDecimal) target.get("divide")));
        assertEquals(0, new BigDecimal("246.912").compareTo((BigDecimal) target.get("multiply")));
        assertEquals("A-B", target.get("concat"));
        assertEquals("y", target.get("split"));
        assertEquals("bcd", target.get("substring"));
        assertEquals("CONFIRMED", target.get("mapped"));
        assertEquals("标签值", target.get("lookedUp"));
        assertEquals("fallback", target.get("fallback"));
        assertEquals("138********", target.get("masked"));
        assertTrue(String.valueOf(target.get("encrypted")).startsWith("kms:v1:"));
    }

    @Test
    void reportsMappingErrorsInsteadOfSilentDrop() {
        Map<String, Object> source = Map.of("amount", "not-a-number");
        MappingDocument document = new MappingDocument("custom_object", "INBOUND", 1, "UPSERT",
                null, List.of(rule("$.amount", "amount",
                        fn("decimal", Map.of("scale", 2)))), Map.of(), List.of());
        MappingResult result = engine.apply(document, source, "engine-tenant");
        assertFalse(result.errors().isEmpty());
        assertTrue(result.errors().get(0).reason().contains("不是合法数值"));
    }

    @Test
    void evaluatesPostConditionSum() {
        Map<String, Object> target = new LinkedHashMap<>();
        target.put("totalAmount", 30);
        target.put("lines", List.of(Map.of("amount", 10), Map.of("amount", 20)));
        assertTrue(PostConditionEvaluator.evaluate("sum(lines.amount) == totalAmount", target));
        assertFalse(PostConditionEvaluator.evaluate("sum(lines.amount) == 31", target));
    }
}
