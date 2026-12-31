package com.demo.cicd.core.queue.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 审批通过后的 resume 消息，用于把执行从 WAITING_APPROVAL 置回 QUEUED。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ResumeMessage implements Serializable {

    public static final int SCHEMA_VERSION = 1;

    private int schemaVersion = SCHEMA_VERSION;
    private Long executionId;
    private Long approvalId;
}
