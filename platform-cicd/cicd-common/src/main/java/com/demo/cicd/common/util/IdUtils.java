package com.demo.cicd.common.util;

import java.util.UUID;

/**
 * ID / 幂等键生成。
 */
public final class IdUtils {

    private IdUtils() {
    }

    public static String uuid() {
        return UUID.randomUUID().toString();
    }

    public static String idempotencyKey() {
        return uuid();
    }
}
