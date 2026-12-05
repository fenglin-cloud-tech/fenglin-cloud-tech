package com.fenglin.search;

import com.fenglin.common.core.ErrorCode;

public enum SearchErrorCode implements ErrorCode {

    EMBEDDING_QUOTA_EXCEEDED("0013001", "embedding 用量超出配额", 429);

    private final String code;
    private final String message;
    private final int httpStatus;

    SearchErrorCode(String code, String message, int httpStatus) {
        this.code = code;
        this.message = message;
        this.httpStatus = httpStatus;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }
}
