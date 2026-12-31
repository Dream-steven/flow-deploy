package com.demo.cicd.common.constant;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 执行状态：终态/活动态判定与大小写不敏感解析。
 */
class ExecStatusTest {

    @Test
    void terminalStatesAreTerminal() {
        assertThat(ExecStatus.SUCCESS.isTerminal()).isTrue();
        assertThat(ExecStatus.FAILED.isTerminal()).isTrue();
        assertThat(ExecStatus.CANCELED.isTerminal()).isTrue();
    }

    @Test
    void activeStatesAreActiveAndNotTerminal() {
        for (ExecStatus s : new ExecStatus[]{ExecStatus.PENDING, ExecStatus.QUEUED,
                ExecStatus.RUNNING, ExecStatus.WAITING_APPROVAL}) {
            assertThat(s.isActive()).isTrue();
            assertThat(s.isTerminal()).isFalse();
        }
    }

    @Test
    void terminalStatesAreNotActive() {
        for (ExecStatus s : new ExecStatus[]{ExecStatus.SUCCESS, ExecStatus.FAILED, ExecStatus.CANCELED}) {
            assertThat(s.isActive()).isFalse();
        }
    }

    @Test
    void ofIsCaseInsensitiveAndSafe() {
        assertThat(ExecStatus.of("running")).isEqualTo(ExecStatus.RUNNING);
        assertThat(ExecStatus.of("Running")).isEqualTo(ExecStatus.RUNNING);
        assertThat(ExecStatus.of("NOT_A_STATUS")).isNull();
    }
}
