package com.demo.cicd.api.job;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.dao.entity.ServiceOperationLog;
import com.demo.cicd.dao.mapper.ServiceOperationLogMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 操作超时兜底：Worker 崩溃或消息丢失时，进行中的记录超过阈值置失败，
 * 避免服务因「有进行中操作」被永久锁死。
 */
@Component
public class ServiceOpTimeoutJob {

    private final ServiceOperationLogMapper opLogMapper;
    private final ConfigService configService;

    public ServiceOpTimeoutJob(ServiceOperationLogMapper opLogMapper, ConfigService configService) {
        this.opLogMapper = opLogMapper;
        this.configService = configService;
    }

    @Scheduled(fixedDelay = 30_000)
    public void timeoutOps() {
        int timeoutSec = configService.getInt("service.ops.timeout-seconds", 120);
        LocalDateTime now = TimeUtils.now();
        LocalDateTime before = now.minusSeconds(timeoutSec);
        List<ServiceOperationLog> stuck = opLogMapper.selectList(
                Wrappers.<ServiceOperationLog>lambdaQuery()
                        .eq(ServiceOperationLog::getResult, 0)
                        .lt(ServiceOperationLog::getCreateTime, before));
        for (ServiceOperationLog record : stuck) {
            record.setResult(2);
            record.setMessage("执行超时，未收到节点回传");
            record.setFinishTime(now);
            opLogMapper.updateById(record);
        }
    }
}
