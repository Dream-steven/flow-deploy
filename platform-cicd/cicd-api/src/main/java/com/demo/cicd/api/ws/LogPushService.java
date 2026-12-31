package com.demo.cicd.api.ws;

import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

/**
 * 实时推送封装（只推不存）。
 */
@Service
public class LogPushService {

    private final SimpMessagingTemplate messagingTemplate;

    public LogPushService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void pushExecution(Long executionId, Object payload) {
        messagingTemplate.convertAndSend("/topic/execution/" + executionId, payload);
    }

    public void pushServiceLog(String sessionId, Object payload) {
        messagingTemplate.convertAndSend("/topic/service/log/" + sessionId, payload);
    }

    public void pushApproval(Object payload) {
        messagingTemplate.convertAndSendToUser("approval", "/queue/approval", payload);
    }
}
