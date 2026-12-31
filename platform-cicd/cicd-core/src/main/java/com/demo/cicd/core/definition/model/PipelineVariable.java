package com.demo.cicd.core.definition.model;

import lombok.Data;

/**
 * 流水线级/平台级变量。
 */
@Data
public class PipelineVariable {

    private String key;
    private String value;
    private boolean encrypted;
    private String description;
}
