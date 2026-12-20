package com.fenglin.cloud.common.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 单元权益校验：声明接口依赖的业务单元编码（P0-1/P2-03…）。
 *
 * <p>网关在认证后把已订阅单元写入 {@code X-FL-Units}，域内按本注解做二次校验；
 * 未订阅时返回 FL110602。未注入该头（本地直连/旧网关）时放行，保持既有接口兼容。</p>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface RequireUnit {

    /** 需要的单元编码。 */
    String[] value();

    /** true=任一单元满足即可；false（默认）=全部满足。 */
    boolean any() default false;
}
