package com.demo.cicd.core.service;

import com.demo.cicd.core.event.ServiceDeployedEvent;
import com.demo.cicd.core.release.ReleaseService;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.PipelineRelease;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * 部署完成收尾：写版本快照并发布 SERVICE_DEPLOYED 事件。
 * 必须在同一事务内发布，AFTER_COMMIT 监听器才能拿到已提交的执行数据。
 */
@Service
public class DeployCompletionService {

    private final ReleaseService releaseService;
    private final ApplicationEventPublisher publisher;

    public DeployCompletionService(ReleaseService releaseService, ApplicationEventPublisher publisher) {
        this.releaseService = releaseService;
        this.publisher = publisher;
    }

    @Transactional
    public PipelineRelease complete(PipelineExecution exe, Map<String, Object> deployParams) {
        PipelineRelease release = releaseService.createSnapshot(exe, exe.getTriggeredBy());
        publisher.publishEvent(new ServiceDeployedEvent(exe, deployParams));
        return release;
    }
}
