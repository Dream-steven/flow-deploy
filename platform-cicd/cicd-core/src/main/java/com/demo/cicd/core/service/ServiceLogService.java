package com.demo.cicd.core.service;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.LogCmdMessage;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.mapper.ServiceInstanceMapper;
import org.redisson.api.RBucket;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 服务日志会话：创建（Redis 会话 + 投递 log.cmd）、关闭（cancel）、续期。
 */
@Service
public class ServiceLogService {

    private static final String KEY_PREFIX = "svc:log:";

    private final ServiceInstanceMapper instanceMapper;
    private final RedissonClient redisson;
    private final MessagePublisher messagePublisher;
    private final ConfigService configService;

    public ServiceLogService(ServiceInstanceMapper instanceMapper,
                             RedissonClient redisson,
                             MessagePublisher messagePublisher,
                             ConfigService configService) {
        this.instanceMapper = instanceMapper;
        this.redisson = redisson;
        this.messagePublisher = messagePublisher;
        this.configService = configService;
    }

    public Map<String, Object> createSession(Long serviceId, Integer lines, Long ownerUserId) {
        ServiceInstance svc = instanceMapper.selectById(serviceId);
        if (svc == null || svc.getEnabled() == null || svc.getEnabled() != 1) {
            throw new BizException(ErrorCode.SVC_9001);
        }
        String sessionId = UUID.randomUUID().toString().replace("-", "");
        Map<String, Object> session = new LinkedHashMap<>();
        session.put("serviceId", serviceId);
        session.put("workerTag", svc.getWorkerTag());
        session.put("ownerUserId", ownerUserId);
        session.put("lastTs", System.currentTimeMillis());
        session.put("status", "active");
        RBucket<String> bucket = redisson.getBucket(KEY_PREFIX + sessionId);
        bucket.set(JsonUtils.toJson(session), Duration.ofSeconds(configService.getInt("service.log.session-ttl", 1800)));

        LogCmdMessage cmd = new LogCmdMessage();
        cmd.setSessionId(sessionId);
        cmd.setServiceId(serviceId);
        cmd.setWorkerTag(svc.getWorkerTag());
        cmd.setMode("follow");
        cmd.setLines(lines == null ? configService.getInt("service.log.tail-default", 500) : lines);
        messagePublisher.publishLogCmd(cmd);

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("sessionId", sessionId);
        resp.put("topic", "/topic/service/log/" + sessionId);
        return resp;
    }

    public void closeSession(String sessionId) {
        redisson.getBucket(KEY_PREFIX + sessionId).delete();
        LogCmdMessage cmd = new LogCmdMessage();
        cmd.setSessionId(sessionId);
        cmd.setCancel(true);
        messagePublisher.publishLogCmd(cmd);
    }

    public boolean isActive(String sessionId) {
        return redisson.getBucket(KEY_PREFIX + sessionId).isExists();
    }

    public void touch(String sessionId) {
        RBucket<String> bucket = redisson.getBucket(KEY_PREFIX + sessionId);
        if (bucket.isExists()) {
            bucket.expire(Duration.ofSeconds(configService.getInt("service.log.session-ttl", 1800)));
        }
    }
}
