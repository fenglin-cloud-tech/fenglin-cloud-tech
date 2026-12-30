package com.fenglin.cloud.common.config;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Import;

/**
 * 启用平台公共 Web 能力（租户上下文 / 权限校验 / 统一异常）。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Import(FlCommonConfiguration.class)
public @interface EnableFlCommon {
}
