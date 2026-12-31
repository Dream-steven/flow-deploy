package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 环境字典（四档环境，全局固定）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("pipeline_env")
public class PipelineEnv extends BaseEntity {

    private String envCode;
    private String envName;
    private Integer isProduction;
    private String deployMode;
    private Integer sortNo;
    private Integer enabled;
    private String remark;
}
