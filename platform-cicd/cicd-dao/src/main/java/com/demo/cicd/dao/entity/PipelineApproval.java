package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 审批记录。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pipeline_approval")
public class PipelineApproval extends BaseEntity {

    private Long executionId;
    private String stageCode;
    private Integer round;
    private Long applicantId;
    private Long approverId;
    private String decision;
    private String comment;
    private LocalDateTime applyTime;
    private LocalDateTime decideTime;
    private LocalDateTime expireTime;
}
