package com.demo.cicd.common.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Worker 批量上报的单条状态采集项（与 service_status_snapshot 对应）。
 */
public class ServiceCollectItem {

    private Long serviceId;
    private String serviceCode;
    private String envCode;
    private Integer status;
    private String image;
    private Integer restartCount;
    private LocalDateTime startedAt;
    private Integer healthCode;
    private Integer healthLatencyMs;
    private BigDecimal cpuPercent;
    private Integer memUsedMb;
    private String detail;
    private LocalDateTime collectedAt;
    /** 健康检查连续失败次数，管控不自己数。 */
    private Integer healthFailStreak;

    public Long getServiceId() {
        return serviceId;
    }

    public void setServiceId(Long serviceId) {
        this.serviceId = serviceId;
    }

    public String getServiceCode() {
        return serviceCode;
    }

    public void setServiceCode(String serviceCode) {
        this.serviceCode = serviceCode;
    }

    public String getEnvCode() {
        return envCode;
    }

    public void setEnvCode(String envCode) {
        this.envCode = envCode;
    }

    public Integer getStatus() {
        return status;
    }

    public void setStatus(Integer status) {
        this.status = status;
    }

    public String getImage() {
        return image;
    }

    public void setImage(String image) {
        this.image = image;
    }

    public Integer getRestartCount() {
        return restartCount;
    }

    public void setRestartCount(Integer restartCount) {
        this.restartCount = restartCount;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public Integer getHealthCode() {
        return healthCode;
    }

    public void setHealthCode(Integer healthCode) {
        this.healthCode = healthCode;
    }

    public Integer getHealthLatencyMs() {
        return healthLatencyMs;
    }

    public void setHealthLatencyMs(Integer healthLatencyMs) {
        this.healthLatencyMs = healthLatencyMs;
    }

    public BigDecimal getCpuPercent() {
        return cpuPercent;
    }

    public void setCpuPercent(BigDecimal cpuPercent) {
        this.cpuPercent = cpuPercent;
    }

    public Integer getMemUsedMb() {
        return memUsedMb;
    }

    public void setMemUsedMb(Integer memUsedMb) {
        this.memUsedMb = memUsedMb;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(String detail) {
        this.detail = detail;
    }

    public LocalDateTime getCollectedAt() {
        return collectedAt;
    }

    public void setCollectedAt(LocalDateTime collectedAt) {
        this.collectedAt = collectedAt;
    }

    public Integer getHealthFailStreak() {
        return healthFailStreak;
    }

    public void setHealthFailStreak(Integer healthFailStreak) {
        this.healthFailStreak = healthFailStreak;
    }
}
