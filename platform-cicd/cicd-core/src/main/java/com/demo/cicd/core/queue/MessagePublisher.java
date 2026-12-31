package com.demo.cicd.core.queue;

import com.demo.cicd.core.queue.payload.ExecutionMessage;
import com.demo.cicd.core.queue.payload.LogCmdMessage;
import com.demo.cicd.core.queue.payload.LogDataMessage;
import com.demo.cicd.core.queue.payload.LogPushMessage;
import com.demo.cicd.core.queue.payload.OpsCmdMessage;
import com.demo.cicd.core.queue.payload.ResumeMessage;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * MQ 抽象：execution / resume / retry 三类投递。
 *
 * <p>投递必须在事务提交之后发出：执行记录是同一事务里写的，若在提交前发消息，
 * 消费方可能读不到这条记录而直接丢弃消息，执行就一直停在 QUEUED。</p>
 */
@Component
public class MessagePublisher {

    private final RabbitTemplate rabbitTemplate;

    public MessagePublisher(RabbitTemplate rabbitTemplate) {
        this.rabbitTemplate = rabbitTemplate;
    }

    public void publishExecution(ExecutionMessage msg) {
        send(QueueConstants.ROUTING_EXECUTION, msg);
    }

    public void publishResume(ResumeMessage msg) {
        send(QueueConstants.ROUTING_RESUME, msg);
    }

    public void publishRetry(ExecutionMessage msg) {
        send(QueueConstants.ROUTING_RETRY, msg);
    }

    /** 服务运维操作指令：随操作记录事务提交后投递，投递失败回滚不留孤立记录。 */
    public void publishOpsCmd(OpsCmdMessage msg) {
        send(QueueConstants.ROUTING_OPS_CMD, msg);
    }

    /** 服务日志指令（下行）。 */
    public void publishLogCmd(LogCmdMessage msg) {
        send(QueueConstants.ROUTING_LOG_CMD, msg);
    }

    /** 服务日志数据（上行，Worker 回传，流式直接发）。 */
    public void publishLogData(LogDataMessage msg) {
        rabbitTemplate.convertAndSend(QueueConstants.EXCHANGE, QueueConstants.ROUTING_LOG_DATA, msg);
    }

    /**
     * 实时日志推送：直接发送，不等事务提交（日志在阶段执行中持续产生，与数据库事务无关）。
     */
    public void publishLog(LogPushMessage msg) {
        rabbitTemplate.convertAndSend(QueueConstants.EXCHANGE, QueueConstants.ROUTING_LOG, msg);
    }

    private void send(String routingKey, Object payload) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    rabbitTemplate.convertAndSend(QueueConstants.EXCHANGE, routingKey, payload);
                }
            });
        } else {
            rabbitTemplate.convertAndSend(QueueConstants.EXCHANGE, routingKey, payload);
        }
    }
}
