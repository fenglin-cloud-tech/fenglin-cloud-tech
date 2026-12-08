package com.fenglin.common.crypto;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantDekResolverTest {

    private static final byte[] KEK = "0123456789abcdef0123456789abcdef"
            .getBytes(StandardCharsets.UTF_8);
    private static final byte[] PREVIOUS_KEK = "fedcba9876543210fedcba9876543210"
            .getBytes(StandardCharsets.UTF_8);
    private static final byte[] DEK = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
            .getBytes(StandardCharsets.UTF_8);

    private final AesGcmCipher kekCipher = new AesGcmCipher(KEK);
    private final TenantDekResolver resolver = new TenantDekResolver(kekCipher);

    @Test
    void tenantDekCiphertextCannotBeDecryptedByPlatformKey() {
        String wrapped = wrap(DEK, 9001L);
        AesGcmCipher tenantCipher = resolver.resolve(9001L, wrapped, "dek-9001-v1", "9001:dek");

        String encrypted = tenantCipher.encrypt("13800000000", "9001:hub_user:mobile_enc");

        assertThat(tenantCipher.decrypt(encrypted, "9001:hub_user:mobile_enc")).isEqualTo("13800000000");
        assertThatThrownBy(() -> kekCipher.decrypt(encrypted, "9001:hub_user:mobile_enc"))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void crossTenantDekCannotDecryptAnotherTenant() {
        AesGcmCipher tenantA = resolver.resolve(9001L, wrap(DEK, 9001L), "dek-9001-v1", "9001:dek");
        byte[] otherDek = "bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb".getBytes(StandardCharsets.UTF_8);
        AesGcmCipher tenantB = resolver.resolve(9002L, wrap(otherDek, 9002L), "dek-9002-v1", "9002:dek");

        String encrypted = tenantA.encrypt("secret", "9001:hub_user:mobile_enc");
        assertThatThrownBy(() -> tenantB.decrypt(encrypted, "9001:hub_user:mobile_enc"))
                .isInstanceOf(CryptoException.class);
    }

    @Test
    void rejectsMissingWrappedDekInsteadOfFallingBack() {
        assertThatThrownBy(() -> resolver.resolve(9001L, null, "dek-9001-v1", "9001:dek"))
                .isInstanceOf(CryptoException.class)
                .hasMessageContaining("拒绝回退");
        assertThatThrownBy(() -> resolver.resolve(9001L, " ", "dek-9001-v1", "9001:dek"))
                .isInstanceOf(CryptoException.class)
                .hasMessageContaining("拒绝回退");
    }

    @Test
    void rejectsNonPositiveTenant() {
        assertThatThrownBy(() -> resolver.resolve(0L, wrap(DEK, 0L), "dek", "0:dek"))
                .isInstanceOf(CryptoException.class)
                .hasMessageContaining("正数租户");
    }

    @Test
    void unwrapsDekWrappedByPreviousKek() {
        AesGcmCipher previous = new AesGcmCipher(PREVIOUS_KEK);
        String wrapped = previous.encrypt(Base64.getEncoder().encodeToString(DEK), "9001:dek");
        AesGcmCipher rotating = new AesGcmCipher(KEK, "v2", PREVIOUS_KEK, "v1");
        TenantDekResolver resolverAfterRotation = new TenantDekResolver(rotating);

        AesGcmCipher tenantCipher = resolverAfterRotation.resolve(9001L, wrapped, "dek-9001-v1", "9001:dek");
        String encrypted = tenantCipher.encrypt("plain", "9001:table:field");

        assertThat(tenantCipher.decrypt(encrypted, "9001:table:field")).isEqualTo("plain");
    }

    @Test
    void cacheCanBeInvalidated() {
        String wrapped = wrap(DEK, 9001L);
        AesGcmCipher first = resolver.resolve(9001L, wrapped, "dek-9001-v1", "9001:dek");
        AesGcmCipher second = resolver.resolve(9001L, wrapped, "dek-9001-v1", "9001:dek");
        assertThat(second).isSameAs(first);
        assertThat(resolver.cachedTenants()).isEqualTo(1);

        resolver.invalidate(9001L);
        assertThat(resolver.cachedTenants()).isZero();
    }

    private String wrap(byte[] dek, long tenantId) {
        return kekCipher.encrypt(Base64.getEncoder().encodeToString(dek),
                tenantId + ":dek");
    }
}
