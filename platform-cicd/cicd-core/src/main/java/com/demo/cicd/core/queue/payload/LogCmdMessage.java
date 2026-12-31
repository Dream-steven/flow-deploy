package com.demo.cicd.core.queue.payload;

/**
 * 服务日志指令（service.log.cmd）。
 */
public class LogCmdMessage {

    private String sessionId;
    private Long serviceId;
    private String workerTag;
    private String mode;
    private Integer lines;
    private String from;
    private String to;
    private String pod;
    private String lastTs;
    private boolean cancel;

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public Long getServiceId() {
        return serviceId;
    }

    public void setServiceId(Long serviceId) {
        this.serviceId = serviceId;
    }

    public String getWorkerTag() {
        return workerTag;
    }

    public void setWorkerTag(String workerTag) {
        this.workerTag = workerTag;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public Integer getLines() {
        return lines;
    }

    public void setLines(Integer lines) {
        this.lines = lines;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public String getTo() {
        return to;
    }

    public void setTo(String to) {
        this.to = to;
    }

    public String getPod() {
        return pod;
    }

    public void setPod(String pod) {
        this.pod = pod;
    }

    public String getLastTs() {
        return lastTs;
    }

    public void setLastTs(String lastTs) {
        this.lastTs = lastTs;
    }

    public boolean isCancel() {
        return cancel;
    }

    public void setCancel(boolean cancel) {
        this.cancel = cancel;
    }
}
