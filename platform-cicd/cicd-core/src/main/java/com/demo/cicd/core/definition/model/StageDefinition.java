package com.demo.cicd.core.definition.model;

import lombok.Data;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 单阶段配置：enabled / timeoutMinutes / autoRetryCount / params。
 */
@Data
public class StageDefinition {

    private boolean enabled = true;
    private int timeoutMinutes = 15;
    private int autoRetryCount = 0;
    private Map<String, Object> params = new LinkedHashMap<>();
}
