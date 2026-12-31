package com.demo.cicd.core.queue.payload;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 执行消息（schemaVersion 用于兼容校验）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExecutionMessage implements Serializable {

    public static final int SCHEMA_VERSION = 1;

    private int schemaVersion = SCHEMA_VERSION;
    private Long executionId;
    private Long pipelineId;
    private String pipelineKey;
    private Integer buildNo;
    private String envCode;
    private int retryCount;
}
