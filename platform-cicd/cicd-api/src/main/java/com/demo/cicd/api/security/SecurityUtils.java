package com.demo.cicd.api.security;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 从安全上下文获取当前用户。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static CurrentUser current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CurrentUser user)) {
            throw new BizException(ErrorCode.COMMON_1003);
        }
        return user;
    }
}
