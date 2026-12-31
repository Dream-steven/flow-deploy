package com.demo.cicd.core.queue.payload;

/**
 * 服务运维操作结果回传（Worker → api HTTP /internal/service/ops/result）。
 */
public class OpsResultMessage {

    private String requestId;
    private Integer result;
    private String message;
    private String finishTime;

    public String getRequestId() {
        return requestId;
    }

    public void setRequestId(String requestId) {
        this.requestId = requestId;
    }

    public Integer getResult() {
        return result;
    }

    public void setResult(Integer result) {
        this.result = result;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getFinishTime() {
        return finishTime;
    }

    public void setFinishTime(String finishTime) {
        this.finishTime = finishTime;
    }
}
