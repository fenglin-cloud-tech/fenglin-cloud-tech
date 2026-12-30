package com.fenglin.cloud.billing.service;

import java.time.Clock;
import java.time.Instant;
import java.util.function.Supplier;

import org.springframework.stereotype.Service;

import com.fenglin.cloud.billing.repository.IdempotencyRepository;

/**
 * 管理端与内部写接口幂等：同键同请求回放原响应，同键不同请求返回 FL120801。
 */
@Service
public class IdempotencyService {

    private final IdempotencyRepository repository;
    private final BillingJson json;
    private final Clock clock;

    public IdempotencyService(IdempotencyRepository repository, BillingJson json, Clock clock) {
        this.repository = repository;
        this.json = json;
        this.clock = clock;
    }

    public <T> T execute(String scope, String key, Object request, Class<T> responseType,
                         Supplier<T> action) {
        if (key == null || key.isBlank()) {
            throw BillingErrors.idempotency("缺少 Idempotency-Key 幂等键");
        }
        String hash = json.sha256(json.write(request));
        IdempotencyRepository.Record existing = repository.find(scope, key).orElse(null);
        if (existing != null) {
            if (!existing.requestHash().equals(hash)) {
                throw BillingErrors.idempotency("幂等键冲突：同键不同请求 " + key);
            }
            if (existing.responseJson() != null) {
                return json.read(existing.responseJson(), responseType);
            }
        }
        T result = action.get();
        repository.insert(scope, key, hash, json.write(result), Instant.now(clock));
        return result;
    }
}
