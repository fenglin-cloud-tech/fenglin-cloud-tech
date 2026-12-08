package com.fenglin.common.crypto;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;

@AutoConfiguration
@EnableConfigurationProperties(FenglinCryptoProperties.class)
public class CryptoAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public CryptoKeyMaterial cryptoKeyMaterial(FenglinCryptoProperties properties, Environment environment) {
        return CryptoKeyMaterial.resolve(properties,
                environment.acceptsProfiles(Profiles.of("prod")));
    }

    @Bean
    @ConditionalOnMissingBean
    public KmsKeyProvider staticKmsKeyProvider(CryptoKeyMaterial keyMaterial) {
        return keyMaterial::getKey;
    }

    @Bean
    @ConditionalOnMissingBean
    public AesGcmCipher aesGcmCipher(CryptoKeyMaterial keyMaterial) {
        return new AesGcmCipher(keyMaterial.getKey(), keyMaterial.getKeyId(),
                keyMaterial.getPreviousKey(), keyMaterial.getPreviousKeyId());
    }

    @Bean
    @ConditionalOnMissingBean
    public PiiHasher piiHasher() {
        return new PiiHasher();
    }
}
