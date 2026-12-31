package com.demo.cicd.common.constant;

import java.util.Arrays;
import java.util.Set;

/**
 * 执行状态：PENDING/QUEUED/RUNNING/WAITING_APPROVAL/SUCCESS/FAILED/CANCELED
 */
public enum ExecStatus {
    PENDING, QUEUED, RUNNING, WAITING_APPROVAL, SUCCESS, FAILED, CANCELED;

    private static final Set<ExecStatus> ACTIVE =
            Set.of(PENDING, QUEUED, RUNNING, WAITING_APPROVAL);

    private static final Set<ExecStatus> TERMINAL = Set.of(SUCCESS, FAILED, CANCELED);

    public boolean isTerminal() {
        return TERMINAL.contains(this);
    }

    public boolean isActive() {
        return ACTIVE.contains(this);
    }

    public static ExecStatus of(String name) {
        return Arrays.stream(values())
                .filter(s -> s.name().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
    }
}
