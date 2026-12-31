package com.demo.cicd.api.ws;

import com.demo.cicd.core.queue.payload.LogPushMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 实时日志消费者：worker 每写一行日志 → MQ(cicd.log.queue) → 本消费者 → WS 推送。
 */
@Component
public class LogConsumer {

    private static final Logger log = LoggerFactory.getLogger(LogConsumer.class);

    private final LogPushService logPushService;

    public LogConsumer(LogPushService logPushService) {
        this.logPushService = logPushService;
    }

    @RabbitListener(queues = "cicd.log.queue")
    public void onLog(LogPushMessage msg) {
        log.debug("实时日志: executionId={}, stage={}, seq={}, text={}",
                msg.getExecutionId(), msg.getStageCode(), msg.getSeq(),
                msg.getText() == null ? "" : msg.getText().substring(0, Math.min(40, msg.getText().length())));
        logPushService.pushExecution(msg.getExecutionId(), msg);
    }
}
