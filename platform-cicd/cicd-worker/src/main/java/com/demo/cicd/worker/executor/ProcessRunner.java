package com.demo.cicd.worker.executor;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * 进程执行器：ProcessBuilder + 数组传参 + waitFor 超时 + SIGTERM/强杀。
 *
 * <p>流式模式 stdout/stderr 分离，逐行回调给日志写入器；退出码语义：
 * 0=成功，其它=命令自身失败，-1=超时被强杀。</p>
 */
public final class ProcessRunner {

    private ProcessRunner() {
    }

    /** 非流式：合并 stdout/stderr，吞掉输出，仅返回退出码。 */
    public static int run(String[] command, String workDir, long timeoutSeconds) {
        return run(command, workDir, timeoutSeconds, null, null);
    }

    /**
     * 流式执行。stdout/stderr 为空时不消费对应流；stderr 为 null 时合并进 stdout。
     *
     * @return 退出码；超时返回 -1；进程启动失败抛 {@link ErrorCode#STAGE_3108}
     */
    public static int run(String[] command, String workDir, long timeoutSeconds,
                          Consumer<String> stdout, Consumer<String> stderr) {
        ProcessBuilder pb = new ProcessBuilder(command);
        if (workDir != null && !workDir.isBlank()) {
            pb.directory(new File(workDir));
        }
        boolean merge = stderr == null;
        pb.redirectErrorStream(merge);

        Process process;
        try {
            process = pb.start();
        } catch (IOException e) {
            throw new BizException(ErrorCode.STAGE_3108, "进程启动失败: " + e.getMessage());
        }

        Thread outThread = stdout == null ? null : pump(process.getInputStream(), stdout);
        Thread errThread = (merge || stderr == null) ? null : pump(process.getErrorStream(), stderr);

        boolean finished;
        try {
            finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            process.destroyForcibly();
            joinQuietly(outThread, errThread);
            return -1;
        }

        if (!finished) {
            process.destroy();
            try {
                if (!process.waitFor(10, TimeUnit.SECONDS)) {
                    process.destroyForcibly();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                process.destroyForcibly();
            }
            joinQuietly(outThread, errThread);
            return -1;
        }

        joinQuietly(outThread, errThread);
        return process.exitValue();
    }

    private static Thread pump(InputStream in, Consumer<String> sink) {
        Thread t = new Thread(() -> {
            try (BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) {
                    sink.accept(line);
                }
            } catch (IOException ignored) {
                // 进程退出后流被关闭，属正常情况
            }
        }, "proc-pump");
        t.setDaemon(true);
        t.start();
        return t;
    }

    private static void joinQuietly(Thread... threads) {
        for (Thread t : threads) {
            if (t == null) {
                continue;
            }
            try {
                t.join(5000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
