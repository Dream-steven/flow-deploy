package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 阶段记录（一次执行固定六行，幂等基础表）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pipeline_stage_log")
public class PipelineStageLog extends BaseEntity {

    private Long executionId;
    private String stageCode;
    private String stageName;
    private Integer seq;
    private String status;
    private Integer required;
    private Integer exitCode;
    private String errorCode;
    private String errorMsg;
    private String logDir;
    private Long logSize;
    private Integer logLines;
    private Long seqNoStart;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long durationMs;
}
