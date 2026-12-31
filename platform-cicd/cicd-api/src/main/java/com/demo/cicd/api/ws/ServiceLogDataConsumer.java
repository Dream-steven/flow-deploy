package com.demo.cicd.api.ws;

import com.demo.cicd.core.queue.payload.LogDataMessage;
import com.demo.cicd.core.service.ServiceLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/**
 * 服务日志数据消费者：Worker 回传 log.data → STOMP 推送 + 会话续期。
 */
@Component
public class ServiceLogDataConsumer {

    private static final Logger log = LoggerFactory.getLogger(ServiceLogDataConsumer.class);

    private final LogPushService logPushService;
    private final ServiceLogService serviceLogService;

    public ServiceLogDataConsumer(LogPushService logPushService, ServiceLogService serviceLogService) {
        this.logPushService = logPushService;
        this.serviceLogService = serviceLogService;
    }

    @RabbitListener(queues = "service.log.data.queue")
    public void onLogData(LogDataMessage msg) {
        String sessionId = msg.getSessionId();
        if (sessionId == null || !serviceLogService.isActive(sessionId)) {
            return; // 会话已关闭/过期，丢弃
        }
        logPushService.pushServiceLog(sessionId, msg);
        if ("end".equals(msg.getType()) || "error".equals(msg.getType())) {
            serviceLogService.closeSession(sessionId);
            return;
        }
        serviceLogService.touch(sessionId);
    }
}
