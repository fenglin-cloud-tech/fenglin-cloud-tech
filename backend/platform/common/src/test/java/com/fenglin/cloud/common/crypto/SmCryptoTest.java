package com.fenglin.cloud.common.crypto;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SM3 摘要与 SM2 签名验签：标准向量与端到端签名。
 */
class SmCryptoTest {

    @Test
    void sm3MatchesStandardVector() {
        // GM/T 0004-2012 标准向量：SM3("abc")
        assertEquals("66c7f0f462eeedd9d1f2d46bdc10e4e24167c4875cf2f7a2297da02b8f4ba8e0",
                SmCrypto.sm3Hex(SmCrypto.utf8("abc")));
    }

    @Test
    void sm2SignAndVerify() {
        SmCrypto.Sm2KeyPair pair = SmCrypto.generateKeyPair();
        byte[] payload = SmCrypto.utf8("audit-anchor:tenant=tnt_demo:seq=1..10");
        String signature = SmCrypto.sm2Sign(payload, pair.privateKeyBase64());

        assertTrue(SmCrypto.sm2Verify(payload, signature, pair.publicKeyBase64()));
        assertFalse(SmCrypto.sm2Verify(SmCrypto.utf8("tampered"), signature,
                pair.publicKeyBase64()));
    }
}
