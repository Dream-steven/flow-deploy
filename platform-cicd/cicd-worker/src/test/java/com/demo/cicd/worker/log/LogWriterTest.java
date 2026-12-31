package com.demo.cicd.worker.log;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 分片日志验收：超过 4MB 自动切分到下一个分片文件。
 */
class LogWriterTest {

    @TempDir
    Path tempDir;

    @Test
    void shardsAt4MB() throws Exception {
        String base = tempDir.toString();
        try (LogWriter writer = new LogWriter(base, 123L, "PACKAGE")) {
            // 每行约 1KB，写 5MB 触发跨分片
            String chunk = "x".repeat(1000);
            for (int i = 0; i < 5200; i++) {
                writer.out(chunk + i);
            }
        }
        Path dir = tempDir.resolve("123/PACKAGE");
        long shards = Files.list(dir).filter(p -> p.getFileName().toString().matches("log-\\d+\\.log")).count();
        assertThat(shards).isGreaterThanOrEqualTo(2);
        // 第一个分片不超过 4MB
        long first = Files.size(dir.resolve("log-1.log"));
        assertThat(first).isLessThanOrEqualTo(4L * 1024 * 1024);
    }
}
