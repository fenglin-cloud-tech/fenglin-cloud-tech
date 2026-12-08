package com.fenglin.iam.support;

import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.PiiHasher;
import com.fenglin.iam.service.IamTenantKeyService;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class IamCryptoTest {

    private static final byte[] GLOBAL_KEY = "0123456789abcdef0123456789abcdef"
            .getBytes(StandardCharsets.UTF_8);
    private static final byte[] TENANT_KEY = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            .getBytes(StandardCharsets.UTF_8);
    private static final byte[] OTHER_TENANT_KEY = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb"
            .getBytes(StandardCharsets.UTF_8);

    private final AesGcmCipher globalCipher = new AesGcmCipher(GLOBAL_KEY);
    private final AesGcmCipher tenantCipher = new AesGcmCipher(TENANT_KEY);
    private final IamTenantKeyService tenantKeyService = mock(IamTenantKeyService.class);
    private final IamCrypto crypto = new IamCrypto(globalCipher, new PiiHasher(), tenantKeyService);

    @Test
    void encryptMobileUsesTenantDekAndGlobalKeyCannotDecrypt() {
        when(tenantKeyService.cipher(9001L)).thenReturn(tenantCipher);
        String encrypted = crypto.encryptMobile(9001L, "13800000000");

        assertThat(tenantCipher.decrypt(encrypted, "9001:hub_user:mobile_enc")).isEqualTo("13800000000");
        assertThatThrownBy(() -> globalCipher.decrypt(encrypted, "9001:hub_user:mobile_enc"))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void decryptMobileFallsBackToGlobalKeyForLegacyCiphertext() {
        when(tenantKeyService.cipher(9001L)).thenReturn(tenantCipher);
        String legacy = globalCipher.encrypt("13800000000", "9001:hub_user:mobile_enc");

        assertThat(crypto.decryptMobile(9001L, legacy)).isEqualTo("13800000000");
    }

    @Test
    void decryptMobileDoesNotFallbackWhenTenantDekUnavailable() {
        when(tenantKeyService.cipher(9001L))
                .thenThrow(new CryptoException("缺少租户上下文，拒绝读取/创建租户 9001 的 DEK"));
        String legacy = globalCipher.encrypt("13800000000", "9001:hub_user:mobile_enc");

        assertThatThrownBy(() -> crypto.decryptMobile(9001L, legacy))
                .isInstanceOf(CryptoException.class)
                .hasMessageContaining("缺少租户上下文");
    }

    @Test
    void crossTenantCiphertextIsRejectedEvenWithFallback() {
        when(tenantKeyService.cipher(9002L)).thenReturn(new AesGcmCipher(OTHER_TENANT_KEY));
        String encryptedFor9001 = tenantCipher.encrypt("13800000000", "9001:hub_user:mobile_enc");

        assertThatThrownBy(() -> crypto.decryptMobile(9002L, encryptedFor9001))
                .isInstanceOf(CryptoException.class);
    }
}
