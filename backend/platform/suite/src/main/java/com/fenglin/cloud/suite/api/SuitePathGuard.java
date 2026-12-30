package com.fenglin.cloud.suite.api;

import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.SuiteFactoryErrors;

/**
 * 路径参数格式守卫：suiteCode / version 的契约 pattern（OpenAPI components.parameters）。
 */
@Component
public class SuitePathGuard {

    private static final Pattern SUITE_CODE = Pattern.compile("^[a-z][a-z0-9-]{2,31}$");
    private static final Pattern VERSION = Pattern.compile("^\\d+\\.\\d+\\.\\d+(-[0-9A-Za-z.]+)?$");

    /**
     * 处理套件编码，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 套件编码
     */
    public String suiteCode(String value) {
        if (value == null || !SUITE_CODE.matcher(value).matches()) {
            throw SuiteFactoryErrors.manifestInvalid("suiteCode 格式非法：" + value);
        }
        return value;
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public String version(String value) {
        if (value == null || !VERSION.matcher(value).matches()) {
            throw SuiteFactoryErrors.manifestInvalid("version 格式非法：" + value);
        }
        return value;
    }

    /**
     * 处理幂等密钥，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 幂等密钥
     */
    public String idempotencyKey(String value) {
        if (value == null || value.length() < 8 || value.length() > 80) {
            throw SuiteFactoryErrors.manifestInvalid("Idempotency-Key 长度必须为 8~80");
        }
        return value;
    }
}
