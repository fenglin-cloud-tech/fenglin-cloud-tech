package com.fenglin.common.crypto;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class CryptoAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(CryptoAutoConfiguration.class);

    @Test
    void prodProfileWithoutKeyFailsStartup() {
        runner.withPropertyValues("spring.profiles.active=prod")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasMessageContaining("FENGLIN_CRYPTO_DATA_KEY");
                });
    }

    @Test
    void devProfileCreatesCipherWithDevKey() {
        runner.withPropertyValues("spring.profiles.active=dev")
                .run(context -> {
                    assertThat(context).hasNotFailed().hasSingleBean(AesGcmCipher.class);
                    assertThat(context.getBean(AesGcmCipher.class).getKeyId()).isEqualTo("dev");
                });
    }
}
