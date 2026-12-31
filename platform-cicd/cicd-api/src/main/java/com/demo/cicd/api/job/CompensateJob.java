package com.demo.cicd.api.job;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.ExecutionMessage;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 补偿任务：PENDING 超阈值仍未被消费则重新投递。
 */
@Component
public class CompensateJob {

    private final PipelineExecutionMapper executionMapper;
    private final MessagePublisher messagePublisher;
    private final ConfigService configService;

    public CompensateJob(PipelineExecutionMapper executionMapper,
                         MessagePublisher messagePublisher,
                         ConfigService configService) {
        this.executionMapper = executionMapper;
        this.messagePublisher = messagePublisher;
        this.configService = configService;
    }

    @Scheduled(fixedDelay = 60_000)
    public void compensate() {
        int threshold = configService.getInt("execution.compensateThresholdSeconds", 120);
        LocalDateTime before = LocalDateTime.now().minusSeconds(threshold);
        List<PipelineExecution> pendings = executionMapper.selectList(
                Wrappers.<PipelineExecution>lambdaQuery()
                        .eq(PipelineExecution::getStatus, ExecStatus.PENDING.name())
                        .lt(PipelineExecution::getCreateTime, before)
                        .last("LIMIT 100"));
        for (PipelineExecution exe : pendings) {
            try {
                messagePublisher.publishExecution(new ExecutionMessage(
                        ExecutionMessage.SCHEMA_VERSION, exe.getId(), exe.getPipelineId(),
                        exe.getPipelineKey(), exe.getBuildNo(), exe.getEnvCode(), 0));
            } catch (Exception ignored) {
                // 下次继续补偿
            }
        }
    }
}
