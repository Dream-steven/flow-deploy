package com.demo.cicd.core.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.OpsCmdMessage;
import com.demo.cicd.dao.entity.PipelineEnv;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.entity.ServiceOperationLog;
import com.demo.cicd.dao.mapper.PipelineEnvMapper;
import com.demo.cicd.dao.mapper.ServiceInstanceMapper;
import com.demo.cicd.dao.mapper.ServiceOperationLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 服务运维操作：状态矩阵校验、幂等、并发判断、写审计、投递 ops.cmd。
 */
@Service
public class ServiceOperationService {

    private static final Logger log = LoggerFactory.getLogger(ServiceOperationService.class);

    private static final Set<String> RESTART_STOP = Set.of("restart", "stop");

    private final ServiceInstanceMapper instanceMapper;
    private final ServiceOperationLogMapper opLogMapper;
    private final PipelineEnvMapper envMapper;
    private final MessagePublisher messagePublisher;
    private final ConfigService configService;

    public ServiceOperationService(ServiceInstanceMapper instanceMapper,
                                   ServiceOperationLogMapper opLogMapper,
                                   PipelineEnvMapper envMapper,
                                   MessagePublisher messagePublisher,
                                   ConfigService configService) {
        this.instanceMapper = instanceMapper;
        this.opLogMapper = opLogMapper;
        this.envMapper = envMapper;
        this.messagePublisher = messagePublisher;
        this.configService = configService;
    }

    @Transactional
    public ServiceOperationLog submit(Long serviceId, String operation, String reason,
                                      Long operatorId, String requestId) {
        ServiceInstance svc = instanceMapper.selectById(serviceId);
        if (svc == null || svc.getEnabled() == null || svc.getEnabled() != 1) {
            throw new BizException(ErrorCode.SVC_9001);
        }
        // 幂等：同 requestId 已存在直接返回，不报 409
        if (requestId != null && !requestId.isBlank()) {
            ServiceOperationLog existing = findByRequestId(requestId);
            if (existing != null) {
                return existing;
            }
        }
        // 并发：不同 requestId 且已有进行中
        Long inProgress = opLogMapper.selectCount(Wrappers.<ServiceOperationLog>lambdaQuery()
                .eq(ServiceOperationLog::getServiceId, serviceId)
                .eq(ServiceOperationLog::getResult, 0));
        if (inProgress != null && inProgress > 0) {
            throw new BizException(ErrorCode.SVC_9010);
        }
        validateStateMatrix(svc, operation);
        validateReason(reason);
        if ("stop".equals(operation) && isProduction(svc.getEnvCode())
                && !configService.getBool("service.ops.prod-stop-enabled", false)) {
            throw new BizException(ErrorCode.SVC_9011);
        }

        String reqId = requestId != null && !requestId.isBlank() ? requestId : UUID.randomUUID().toString();
        ServiceOperationLog record = new ServiceOperationLog();
        record.setServiceId(serviceId);
        record.setEnvCode(svc.getEnvCode());
        record.setTargetRef(svc.getTargetRef());
        record.setOperation(operation);
        record.setOperator(operatorId);
        record.setReason(reason);
        record.setResult(0);
        record.setRequestId(reqId);
        try {
            opLogMapper.insert(record);
        } catch (Exception e) {
            // uk_request 冲突即重复提交，读已有记录返回
            ServiceOperationLog existing = findByRequestId(reqId);
            if (existing != null) {
                return existing;
            }
            log.error("写操作记录失败 serviceId={} operation={}", serviceId, operation, e);
            throw new BizException(ErrorCode.COMMON_1007);
        }

        OpsCmdMessage cmd = new OpsCmdMessage();
        cmd.setRequestId(reqId);
        cmd.setServiceId(serviceId);
        cmd.setOperation(operation);
        cmd.setDeployType(svc.getDeployType());
        cmd.setTargetHost(svc.getTargetHost());
        cmd.setTargetRef(svc.getTargetRef());
        cmd.setContainerName(svc.getContainerName());
        cmd.setOperator(operatorId);
        cmd.setReason(reason);
        cmd.setIssuedAt(TimeUtils.iso(TimeUtils.now()));
        messagePublisher.publishOpsCmd(cmd);
        return record;
    }

    /** 结果回传：找不到或已终态不回改，避免晚到成功覆盖失败。 */
    public void updateResult(String requestId, Integer result, String message, String finishTime) {
        ServiceOperationLog record = findByRequestId(requestId);
        if (record == null || record.getResult() != null && record.getResult() != 0) {
            return;
        }
        record.setResult(result);
        record.setMessage(message);
        record.setFinishTime(TimeUtils.now());
        opLogMapper.updateById(record);
    }

    private void validateStateMatrix(ServiceInstance svc, String operation) {
        if (operation == null) {
            throw new BizException(ErrorCode.SVC_9011);
        }
        int status = svc.getCurrentStatus() == null ? 0 : svc.getCurrentStatus();
        boolean allowed = switch (status) {
            case 2, 3, 6 -> RESTART_STOP.contains(operation);
            case 5 -> "start".equals(operation);
            default -> false; // 0 待采集、4 重启中、9 未知：仅查看日志
        };
        if (!allowed) {
            throw new BizException(ErrorCode.SVC_9011);
        }
    }

    /**
     * 按状态矩阵与生产停止开关计算当前可用操作（供详情页渲染按钮，前端不做判断）。
     * 返回顺序稳定：restart 在前、stop 次之、start 最后。
     */
    public List<String> availableOperations(Long serviceId) {
        ServiceInstance svc = instanceMapper.selectById(serviceId);
        if (svc == null || svc.getEnabled() == null || svc.getEnabled() != 1) {
            return List.of();
        }
        int status = svc.getCurrentStatus() == null ? 0 : svc.getCurrentStatus();
        List<String> ops = new ArrayList<>();
        switch (status) {
            case 2, 3, 6 -> {
                ops.add("restart");
                boolean prodStopDisabled = isProduction(svc.getEnvCode())
                        && !configService.getBool("service.ops.prod-stop-enabled", false);
                if (!prodStopDisabled) {
                    ops.add("stop");
                }
            }
            case 5 -> ops.add("start");
            default -> {
                // 0 待采集、4 重启中、9 未知：仅查看日志
            }
        }
        return ops;
    }

    private void validateReason(String reason) {
        int minLen = configService.getInt("service.ops.reason-min-length", 10);
        if (reason == null || reason.trim().length() < minLen) {
            throw new BizException(ErrorCode.COMMON_1001);
        }
    }

    private boolean isProduction(String envCode) {
        PipelineEnv env = envMapper.selectOne(Wrappers.<PipelineEnv>lambdaQuery()
                .eq(PipelineEnv::getEnvCode, envCode));
        return env != null && env.getIsProduction() == 1;
    }

    private ServiceOperationLog findByRequestId(String requestId) {
        return opLogMapper.selectOne(Wrappers.<ServiceOperationLog>lambdaQuery()
                .eq(ServiceOperationLog::getRequestId, requestId));
    }
}
