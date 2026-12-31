package com.demo.cicd.common.constant;

import java.util.Arrays;

/**
 * 触发方式：MANUAL/CRON/WEBHOOK/RETRY
 */
public enum TriggerType {
    MANUAL, CRON, WEBHOOK, RETRY;

    public static TriggerType of(String name) {
        return Arrays.stream(values())
                .filter(s -> s.name().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }
}
