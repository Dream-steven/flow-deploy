package com.demo.cicd.core.state;

import com.demo.cicd.common.constant.ExecStatus;

import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/**
 * 状态迁移矩阵（附录B唯一来源）。
 * 所有迁移统一走 ExecutionStateService，其它组合抛 EXEC_3007。
 */
public final class TransitionRules {

    private static final Map<ExecStatus, Set<ExecStatus>> MATRIX = new EnumMap<>(ExecStatus.class);

    static {
        MATRIX.put(ExecStatus.PENDING, Set.of(ExecStatus.QUEUED, ExecStatus.CANCELED));
        MATRIX.put(ExecStatus.QUEUED, Set.of(ExecStatus.RUNNING, ExecStatus.CANCELED));
        MATRIX.put(ExecStatus.RUNNING, Set.of(
                ExecStatus.WAITING_APPROVAL, ExecStatus.SUCCESS, ExecStatus.FAILED, ExecStatus.CANCELED));
        MATRIX.put(ExecStatus.WAITING_APPROVAL, Set.of(
                ExecStatus.QUEUED, ExecStatus.FAILED, ExecStatus.CANCELED));
        MATRIX.put(ExecStatus.SUCCESS, Set.of());
        MATRIX.put(ExecStatus.FAILED, Set.of());
        MATRIX.put(ExecStatus.CANCELED, Set.of());
    }

    private TransitionRules() {
    }

    public static boolean allowed(ExecStatus from, ExecStatus to) {
        if (from == null || to == null) {
            return false;
        }
        Set<ExecStatus> targets = MATRIX.get(from);
        return targets != null && targets.contains(to);
    }

    public static Set<ExecStatus> targets(ExecStatus from) {
        return MATRIX.getOrDefault(from, Set.of());
    }
}
