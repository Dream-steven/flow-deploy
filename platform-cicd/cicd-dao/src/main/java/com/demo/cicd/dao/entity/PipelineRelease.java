package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 版本快照（只增不改）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pipeline_release")
public class PipelineRelease extends BaseEntity {

    /** 快照表只增不改，库里没有 update_time 列，屏蔽基类同名字段 */
    @TableField(exist = false)
    private LocalDateTime updateTime;

    private Long pipelineId;
    private String pipelineKey;
    private String envCode;
    private Long executionId;
    private Long sourceReleaseId;
    private String version;
    private Integer buildNo;
    private String image;
    private String imageTag;
    private String imageDigest;
    private String jarPath;
    private Long buildDurationMs;
    private Long releasedBy;
    private LocalDateTime releaseTime;
    private String remark;
}
