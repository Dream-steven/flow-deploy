package com.demo.cicd.core.queue.payload;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 实时日志推送消息：worker 写一行日志就发一条，api 消费后转发到 WS。
 * type 固定为 LOG，前端按 type 区分消息类型。
 */
@Data
@NoArgsConstructor
public class LogPushMessage implements Serializable {

    private String type = "LOG";
    private Long executionId;
    private String stageCode;
    private long seq;
    private String source;
    private long ts;
    private String text;

    public LogPushMessage(Long executionId, String stageCode, long seq, String source, long ts, String text) {
        this.executionId = executionId;
        this.stageCode = stageCode;
        this.seq = seq;
        this.source = source;
        this.ts = ts;
        this.text = text;
    }
}
