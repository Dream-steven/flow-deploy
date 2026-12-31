package com.demo.cicd.common.constant;

import java.util.Arrays;

/**
 * 审批结论：PENDING/APPROVED/REJECTED
 */
public enum Decision {
    PENDING, APPROVED, REJECTED;

    public static Decision of(String name) {
        return Arrays.stream(values())
                .filter(s -> s.name().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }
}
