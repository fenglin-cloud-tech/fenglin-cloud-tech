package com.fenglin.cloud.integration.mapping;

/** 映射执行错误：记录级失败，按设计 02 §5.3 进死信，不做静默丢弃。 */
public class MappingException extends RuntimeException {

    public MappingException(String message) {
        super(message);
    }
}
