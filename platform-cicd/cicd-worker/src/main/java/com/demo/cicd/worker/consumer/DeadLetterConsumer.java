package com.demo.cicd.worker.consumer;

import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.core.queue.payload.ExecutionMessage;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 死信消费：落库 need_manual=1 + 告警，不自动重投。
 */
@Component
public class DeadLetterConsumer {

    private static final Logger log = LoggerFactory.getLogger(DeadLetterConsumer.class);

    private final PipelineExecutionMapper executionMapper;

    public DeadLetterConsumer(PipelineExecutionMapper executionMapper) {
        this.executionMapper = executionMapper;
    }

    @RabbitListener(queues = "cicd.dead.queue")
    public void onMessage(ExecutionMessage msg) {
        PipelineExecution exe = executionMapper.selectById(msg.getExecutionId());
        if (exe == null || exe.getStatus().equals(ExecStatus.SUCCESS.name())
                || exe.getStatus().equals(ExecStatus.CANCELED.name())) {
            return;
        }
        exe.setNeedManual(1);
        executionMapper.updateById(exe);
        log.warn("执行 {} 进入死信，需人工处理", exe.getId());
    }
}
