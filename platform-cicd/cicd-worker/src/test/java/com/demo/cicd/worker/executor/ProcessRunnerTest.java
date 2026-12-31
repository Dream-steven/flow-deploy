package com.demo.cicd.worker.executor;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * ProcessRunner 验收：超时 exit_code=-1、退出码透传、stdout/stderr 分流。
 */
class ProcessRunnerTest {

    private static final boolean WIN = System.getProperty("os.name", "").toLowerCase().contains("win");

    @Test
    void timeoutReturnsMinusOne() {
        org.junit.jupiter.api.Assumptions.assumeTrue(WIN, "仅 Windows 环境跑此用例");
        // ping 8 次约 7s，超时 1s 必被强杀
        int code = ProcessRunner.run(
                new String[]{"cmd.exe", "/c", "ping", "-n", "8", "127.0.0.1"}, null, 1);
        assertThat(code).isEqualTo(-1);
    }

    @Test
    void nonZeroExitCodeReported() {
        org.junit.jupiter.api.Assumptions.assumeTrue(WIN, "仅 Windows 环境跑此用例");
        int code = ProcessRunner.run(new String[]{"cmd.exe", "/c", "exit", "7"}, null, 30);
        assertThat(code).isEqualTo(7);
    }

    @Test
    void streamsStdoutAndStderrSeparately() {
        org.junit.jupiter.api.Assumptions.assumeTrue(WIN, "仅 Windows 环境跑此用例");
        List<String> out = new ArrayList<>();
        List<String> err = new ArrayList<>();
        int code = ProcessRunner.run(
                new String[]{"cmd.exe", "/c", "echo OUT_MARK & echo ERR_MARK 1>&2"},
                null, 30, out::add, err::add);
        assertThat(code).isZero();
        assertThat(out).anyMatch(l -> l.contains("OUT_MARK"));
        assertThat(err).anyMatch(l -> l.contains("ERR_MARK"));
        // stdout 不应混入 stderr 内容
        assertThat(out).noneMatch(l -> l.contains("ERR_MARK"));
    }
}
