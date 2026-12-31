package com.demo.cicd.api.security;

/**
 * 当前登录用户（安全上下文主体）。
 */
public record CurrentUser(Long id, String username, String displayName, String roleCode) {
}
