package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 流水线定义。JSON 列（stage_config / pipeline_vars / notify_config / trigger_config）
 * 以字符串落库，序列化由 core 层负责。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pipeline_definition")
public class PipelineDefinition extends BaseEntity {

    private String pipelineKey;
    private String name;
    private String description;
    private String repoType;
    private String repoUrl;
    private String defaultBranch;
    private String credentialRef;
    private String stageConfig;
    private String pipelineVars;
    private String notifyConfig;
    private String triggerConfig;
    private Long ownerId;
    private Integer status;
    private Integer deleted;
    private Long createdBy;
}
