package com.demo.cicd.worker.consumer;

import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.ExecutionMessage;
import com.demo.cicd.core.queue.payload.ResumeMessage;
import com.demo.cicd.core.state.ExecutionStateService;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 审批通过后的继续执行：投递一条 execution 消息让执行消费者续跑 DEPLOY。
 */
@Component
public class ResumeConsumer {

    private final PipelineExecutionMapper executionMapper;
    private final MessagePublisher messagePublisher;

    public ResumeConsumer(PipelineExecutionMapper executionMapper, MessagePublisher messagePublisher) {
        this.executionMapper = executionMapper;
        this.messagePublisher = messagePublisher;
    }

    @RabbitListener(queues = "cicd.resume.queue")
    public void onMessage(ResumeMessage msg) {
        PipelineExecution exe = executionMapper.selectById(msg.getExecutionId());
        if (exe == null) {
            return;
        }
        if (ExecStatus.QUEUED.name().equals(exe.getStatus())) {
            messagePublisher.publishExecution(new ExecutionMessage(
                    ExecutionMessage.SCHEMA_VERSION, exe.getId(), exe.getPipelineId(),
                    exe.getPipelineKey(), exe.getBuildNo(), exe.getEnvCode(), 0));
        }
    }
}
