package com.fenglin.cloud.suite;

import com.fasterxml.jackson.databind.JsonNode;
import com.fenglin.cloud.suite.bundle.Jcs;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * JCS（RFC 8785）规范化：键排序、数字/字符串序列化与 checksum 稳定性。
 */
class JcsTest {

    @Test
    void canonicalizeSortsKeysRecursivelyAndFollowsEsNumberRules() {
        JsonNode node = Jcs.parse("""
                {"b":1.0,"a":[true,"x"],"c":{"z":null,"y":1e-7},"d":0.1,"e":1e21}
                """);
        assertThat(Jcs.canonicalize(node)).isEqualTo(
                "{\"a\":[true,\"x\"],\"b\":1,\"c\":{\"y\":1e-7,\"z\":null},\"d\":0.1,"
                        + "\"e\":1e+21}");
    }

    @Test
    void stringEscapingIsMinimalAndControlCharactersAreEscaped() {
        JsonNode node = Jcs.parse("{\"s\":\"a\\\"b\\\\c\\n\\t\"}");
        assertThat(Jcs.canonicalize(node))
                .isEqualTo("{\"s\":\"a\\\"b\\\\c\\n\\t\"}");
    }

    @Test
    void checksumIgnoresSignatureAndChecksumFields() {
        JsonNode manifest = Jcs.parse("""
                {"suite":{"code":"mfg-demo"},"checksum":{"value":"x"},
                 "signature":{"keyId":"k","value":"v"}}
                """);
        String before = Jcs.checksum(manifest);
        ((com.fasterxml.jackson.databind.node.ObjectNode) manifest).remove("signature");
        assertThat(Jcs.checksum(manifest)).isEqualTo(before);
        ((com.fasterxml.jackson.databind.node.ObjectNode) manifest).remove("checksum");
        assertThat(Jcs.checksum(manifest)).isEqualTo(before);
    }

    @Test
    void canonicalBytesAreStableAcrossKeyOrder() {
        JsonNode first = Jcs.parse("{\"x\":1,\"y\":{\"a\":true,\"b\":\"s\"}}");
        JsonNode second = Jcs.parse("{\"y\":{\"b\":\"s\",\"a\":true},\"x\":1}");
        assertThat(Jcs.canonicalize(first)).isEqualTo(Jcs.canonicalize(second));
        assertThat(Jcs.checksum(first)).isEqualTo(Jcs.checksum(second));
    }
}
