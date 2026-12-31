package com.demo.cicd.common.constant;

import java.util.Arrays;

/**
 * 角色：单角色模型。
 */
public enum RoleCode {
    ADMIN, DEVELOPER, APPROVER, VIEWER;

    public static RoleCode of(String name) {
        return Arrays.stream(values())
                .filter(s -> s.name().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }
}
