package com.demo.cicd.api.dto.response;

import com.demo.cicd.common.util.TimeUtils;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.slf4j.MDC;

/**
 * 统一响应体。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ApiResponse<T> {

    public static final String SUCCESS_CODE = "COMMON_0000";

    private String code;
    private String legacyCode;
    private String message;
    private T data;
    private String traceId;
    private String timestamp;

    public static <T> ApiResponse<T> ok(T data) {
        return new ApiResponse<>(SUCCESS_CODE, null, "ok", data, MDC.get("traceId"), TimeUtils.iso(TimeUtils.now()));
    }

    public static ApiResponse<Void> ok() {
        return ok(null);
    }

    public static <T> ApiResponse<T> error(String code, String legacyCode, String message, T data) {
        return new ApiResponse<>(code, legacyCode, message, data, MDC.get("traceId"), TimeUtils.iso(TimeUtils.now()));
    }
}
