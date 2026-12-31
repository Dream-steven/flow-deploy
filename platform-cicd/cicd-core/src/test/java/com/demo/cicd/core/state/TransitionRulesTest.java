package com.demo.cicd.core.state;

import com.demo.cicd.common.constant.ExecStatus;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 执行状态迁移矩阵（附录B）验收：非法迁移必须被拒绝。
 */
class TransitionRulesTest {

    @Test
    void pendingOnlyMovesToQueuedOrCanceled() {
        assertThat(TransitionRules.allowed(ExecStatus.PENDING, ExecStatus.QUEUED)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.PENDING, ExecStatus.CANCELED)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.PENDING, ExecStatus.RUNNING)).isFalse();
        assertThat(TransitionRules.allowed(ExecStatus.PENDING, ExecStatus.SUCCESS)).isFalse();
    }

    @Test
    void queuedOnlyMovesToRunningOrCanceled() {
        assertThat(TransitionRules.allowed(ExecStatus.QUEUED, ExecStatus.RUNNING)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.QUEUED, ExecStatus.CANCELED)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.QUEUED, ExecStatus.PENDING)).isFalse();
        assertThat(TransitionRules.allowed(ExecStatus.QUEUED, ExecStatus.WAITING_APPROVAL)).isFalse();
    }

    @Test
    void runningReachesApprovalSuccessFailureOrCanceled() {
        assertThat(TransitionRules.allowed(ExecStatus.RUNNING, ExecStatus.WAITING_APPROVAL)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.RUNNING, ExecStatus.SUCCESS)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.RUNNING, ExecStatus.FAILED)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.RUNNING, ExecStatus.CANCELED)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.RUNNING, ExecStatus.PENDING)).isFalse();
        assertThat(TransitionRules.allowed(ExecStatus.RUNNING, ExecStatus.QUEUED)).isFalse();
    }

    @Test
    void waitingApprovalResumesToQueuedOrFailsOrCancels() {
        assertThat(TransitionRules.allowed(ExecStatus.WAITING_APPROVAL, ExecStatus.QUEUED)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.WAITING_APPROVAL, ExecStatus.FAILED)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.WAITING_APPROVAL, ExecStatus.CANCELED)).isTrue();
        assertThat(TransitionRules.allowed(ExecStatus.WAITING_APPROVAL, ExecStatus.SUCCESS)).isFalse();
        assertThat(TransitionRules.allowed(ExecStatus.WAITING_APPROVAL, ExecStatus.RUNNING)).isFalse();
    }

    @Test
    void terminalStatesHaveNoTargets() {
        for (ExecStatus t : new ExecStatus[]{ExecStatus.SUCCESS, ExecStatus.FAILED, ExecStatus.CANCELED}) {
            assertThat(TransitionRules.targets(t)).isEmpty();
        }
    }

    @Test
    void nullIsNeverAllowed() {
        assertThat(TransitionRules.allowed(null, ExecStatus.SUCCESS)).isFalse();
        assertThat(TransitionRules.allowed(ExecStatus.PENDING, null)).isFalse();
        assertThat(TransitionRules.allowed(null, null)).isFalse();
    }
}
