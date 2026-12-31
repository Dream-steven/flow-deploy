package com.demo.cicd.common.constant;

import java.util.Arrays;

/**
 * 服务运行状态归一化码。
 * 严重性用于状态曲线聚合：聚合区间内取严重性最高（数值最大），不取最小状态码。
 * 排序（从高到低）：9 未知 &gt; 6 反复重启 &gt; 5 已停止 &gt; 4 重启中 &gt; 3 异常 &gt; 2 运行中 &gt; 0 待采集。
 */
public enum ServiceStatus {

    RUNNING(2, "运行中", 0),
    PENDING(0, "待采集", 1),
    ABNORMAL(3, "异常", 3),
    RESTARTING(4, "重启中", 4),
    STOPPED(5, "已停止", 5),
    CRASH_LOOP(6, "反复重启", 6),
    UNKNOWN(9, "未知", 7);

    private final int code;
    private final String name;
    private final int severity;

    ServiceStatus(int code, String name, int severity) {
        this.code = code;
        this.name = name;
        this.severity = severity;
    }

    public int getCode() {
        return code;
    }

    public String getStatusName() {
        return name;
    }

    public int getSeverity() {
        return severity;
    }

    public static ServiceStatus of(int code) {
        return Arrays.stream(values()).filter(s -> s.code == code).findFirst().orElse(UNKNOWN);
    }
}
