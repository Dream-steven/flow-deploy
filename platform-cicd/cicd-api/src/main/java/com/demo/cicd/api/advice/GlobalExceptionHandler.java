package com.demo.cicd.api.advice;

import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

/**
 * 全局异常处理：BizException → 统一响应；兜底 COMMON_1009。
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(BizException.class)
    public ResponseEntity<ApiResponse<?>> handleBiz(BizException e) {
        ErrorCode ec = e.getErrorCode();
        Object data = e.getContext().isEmpty() ? null : e.getContext();
        return ResponseEntity.status(ec.getHttpStatus())
                .body(ApiResponse.error(ec.name(), ec.getLegacyCode(), e.getMessage(), data));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<?>> handleValidation(MethodArgumentNotValidException e) {
        return error(ErrorCode.COMMON_1001);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<?>> handleUnreadable(HttpMessageNotReadableException e) {
        return error(ErrorCode.COMMON_1010);
    }

    /**
     * 路径/查询参数类型不匹配（如 /executions/NaN、/instances/abc）：返回 400，
     * 不打堆栈，避免前端轮询到非法 id 时刷爆日志。
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<?>> handleTypeMismatch(MethodArgumentTypeMismatchException e) {
        return error(ErrorCode.COMMON_1001);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<?>> handleDenied(AccessDeniedException e) {
        return error(ErrorCode.COMMON_1004);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<?>> handleOther(Exception e) {
        // 兜底分支必须打日志，否则线上只看到一个 COMMON_1009，无法定位
        log.error("未处理异常: {}", e.getMessage(), e);
        return error(ErrorCode.COMMON_1009);
    }

    private ResponseEntity<ApiResponse<?>> error(ErrorCode ec) {
        return ResponseEntity.status(HttpStatus.valueOf(ec.getHttpStatus()))
                .body(ApiResponse.error(ec.name(), ec.getLegacyCode(), ec.getMessage(), null));
    }
}
