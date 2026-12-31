package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 执行记录。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pipeline_execution")
public class PipelineExecution extends BaseEntity {

    private Long pipelineId;
    private String pipelineKey;
    private String envCode;
    private Integer buildNo;
    private String status;
    private String execType;
    private String triggerType;
    private String triggerRef;
    private Long triggeredBy;
    private Long parentExecutionId;
    private Long sourceReleaseId;
    private String version;
    private String image;
    private String execVars;
    private String currentStage;
    private Integer needManual;
    private String cancelReason;
    private String errorCode;
    private String errorMsg;
    private LocalDateTime startTime;
    private LocalDateTime endTime;
    private Long durationMs;
}
