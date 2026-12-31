package com.demo.cicd.core.definition.model;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 触发配置。
 */
@Data
public class TriggerConfig {

    private String cron;
    private boolean cronEnabled;
    private boolean webhookEnabled;
    private String webhookSecret;
    private List<String> allowedBranches = new ArrayList<>();
}
