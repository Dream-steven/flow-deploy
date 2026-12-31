package com.demo.cicd.common.error;

import lombok.Getter;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 业务异常：携带 ErrorCode 与上下文 Map（用于响应体 data 补充字段）。
 */
@Getter
public class BizException extends RuntimeException {

    private final ErrorCode errorCode;
    private final Map<String, Object> context = new LinkedHashMap<>();

    public BizException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.errorCode = errorCode;
    }

    public BizException(ErrorCode errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public BizException context(String key, Object value) {
        this.context.put(key, value);
        return this;
    }

    public static BizException of(ErrorCode code) {
        return new BizException(code);
    }
}
