package com.demo.cicd.core.event;

import com.demo.cicd.core.service.ServiceInstanceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 服务运行视图自动登记：部署事务提交后写服务台账。
 * 台账写入失败只留痕，不影响发布结果（整条链路不跨事务）。
 */
@Component
public class ServiceDeployedListener {

    private static final Logger log = LoggerFactory.getLogger(ServiceDeployedListener.class);

    private final ServiceInstanceService serviceInstanceService;

    public ServiceDeployedListener(ServiceInstanceService serviceInstanceService) {
        this.serviceInstanceService = serviceInstanceService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onDeployed(ServiceDeployedEvent event) {
        try {
            serviceInstanceService.upsertFromExecution(event.getExecution(), event.getDeployParams());
        } catch (Exception e) {
            log.error("自动登记服务台账失败 executionId={} pipelineKey={}",
                    event.getExecution().getId(), event.getExecution().getPipelineKey(), e);
        }
    }
}
