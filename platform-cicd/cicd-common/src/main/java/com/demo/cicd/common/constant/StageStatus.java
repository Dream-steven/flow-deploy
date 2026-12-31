package com.demo.cicd.common.constant;

import java.util.Arrays;

/**
 * 阶段状态：NOT_STARTED/RUNNING/SUCCESS/SKIPPED/FAILED
 */
public enum StageStatus {
    NOT_STARTED, RUNNING, SUCCESS, SKIPPED, FAILED;

    public static StageStatus of(String name) {
        return Arrays.stream(values())
                .filter(s -> s.name().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }
}
