package com.demo.cicd.worker.collect;

import com.demo.cicd.common.constant.ServiceStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 状态归一化与按服务状态维护（健康检查连续失败、反复重启、采集退避）。
 * 归一化规则与方案表 3 对齐，严重性 9 &gt; 6 &gt; 5 &gt; 4 &gt; 3 &gt; 2 &gt; 0。
 */
@Component
public class ServiceStatusNormalizer {

    private static final long RESTARTING_WINDOW_SECONDS = 60;
    private static final long CRASH_LOOP_WINDOW_MINUTES = 10;
    private static final int CRASH_LOOP_THRESHOLD = 3;

    private final Map<Long, State> states = new ConcurrentHashMap<>();

    /** 归一化；返回状态码、健康检查连续失败次数与原始摘要。 */
    public Result normalize(Long serviceId, DockerServiceCollector.CollectResult c,
                            DockerServiceCollector.HealthResult hc) {
        State s = states.computeIfAbsent(serviceId, k -> new State());
        LocalDateTime now = LocalDateTime.now();
        int code;
        String detail = null;

        if (c.missing || c.status == null) {
            code = ServiceStatus.UNKNOWN.getCode();
            detail = c.error == null ? "容器不存在或采集失败" : c.error;
            s.failStreak++;
        } else {
            s.failStreak = 0;
            switch (c.status) {
                case "running" -> {
                    if (c.startedAt != null && Duration.between(c.startedAt, now).getSeconds() < RESTARTING_WINDOW_SECONDS) {
                        code = ServiceStatus.RESTARTING.getCode();
                    } else if (isCrashLoop(s, c, now)) {
                        code = ServiceStatus.CRASH_LOOP.getCode();
                        detail = "10 分钟内重启 " + s.restartTimes.size() + " 次";
                    } else {
                        updateHealthFail(s, hc);
                        if (hc.configured && !hc.passed && s.healthFailStreak >= 2) {
                            code = ServiceStatus.ABNORMAL.getCode();
                            detail = "健康检查连续失败 " + s.healthFailStreak + " 次";
                        } else {
                            code = ServiceStatus.RUNNING.getCode();
                        }
                    }
                }
                case "exited", "dead", "paused" -> {
                    code = ServiceStatus.STOPPED.getCode();
                    detail = "容器状态 " + c.status + (c.exitCode != null ? " exitCode=" + c.exitCode : "");
                }
                case "restarting", "created" -> code = ServiceStatus.RESTARTING.getCode();
                default -> {
                    code = ServiceStatus.UNKNOWN.getCode();
                    detail = "未知容器状态 " + c.status;
                }
            }
        }
        return new Result(code, s.healthFailStreak, detail);
    }

    /** 判断采集是否应退避（连续失败超过阈值后跳过采集）。 */
    public boolean shouldSkip(Long serviceId, long nowEpochSecond, int backoffThreshold, int backoffMaxSeconds) {
        State s = states.get(serviceId);
        if (s == null || s.failStreak < backoffThreshold) {
            return false;
        }
        return nowEpochSecond < s.nextCollectAt;
    }

    /** 记录一次采集完成（成功或失败），推进退避。 */
    public void recordAttempt(Long serviceId, boolean success, int backoffThreshold, int backoffMaxSeconds) {
        State s = states.computeIfAbsent(serviceId, k -> new State());
        if (success) {
            s.failStreak = 0;
            s.nextCollectAt = 0;
            return;
        }
        if (s.failStreak >= backoffThreshold) {
            // 退避：3 次后 60s，5 次后 120s，上限 300s
            int step = Math.min(s.failStreak, 5);
            int delay = Math.min(backoffMaxSeconds, (step - backoffThreshold + 1) * 60);
            s.nextCollectAt = System.currentTimeMillis() / 1000 + delay;
        }
    }

    private boolean isCrashLoop(State s, DockerServiceCollector.CollectResult c, LocalDateTime now) {
        if (c.restartCount > s.lastRestartCount) {
            s.restartTimes.add(now);
            s.lastRestartCount = c.restartCount;
        }
        s.restartTimes.removeIf(t -> t.plusMinutes(CRASH_LOOP_WINDOW_MINUTES).isBefore(now));
        return s.restartTimes.size() >= CRASH_LOOP_THRESHOLD;
    }

    private void updateHealthFail(State s, DockerServiceCollector.HealthResult hc) {
        if (!hc.configured) {
            s.healthFailStreak = 0;
            return;
        }
        s.healthFailStreak = hc.passed ? 0 : s.healthFailStreak + 1;
    }

    public static class Result {
        public final int status;
        public final int healthFailStreak;
        public final String detail;

        Result(int status, int healthFailStreak, String detail) {
            this.status = status;
            this.healthFailStreak = healthFailStreak;
            this.detail = detail;
        }
    }

    private static class State {
        int failStreak;
        long nextCollectAt;
        int healthFailStreak;
        int lastRestartCount;
        final Deque<LocalDateTime> restartTimes = new ArrayDeque<>();
    }
}
