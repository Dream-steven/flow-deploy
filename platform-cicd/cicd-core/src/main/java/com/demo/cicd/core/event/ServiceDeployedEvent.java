package com.demo.cicd.core.event;

import com.demo.cicd.dao.entity.PipelineExecution;

import java.util.Map;

/**
 * 部署成功（SERVICE_DEPLOYED）事件：携带执行记录与 DEPLOY 阶段参数，
 * 供服务运行视图模块在事务提交后自动登记服务台账。
 */
public class ServiceDeployedEvent {

    private final PipelineExecution execution;
    private final Map<String, Object> deployParams;

    public ServiceDeployedEvent(PipelineExecution execution, Map<String, Object> deployParams) {
        this.execution = execution;
        this.deployParams = deployParams;
    }

    public PipelineExecution getExecution() {
        return execution;
    }

    public Map<String, Object> getDeployParams() {
        return deployParams;
    }
}
