package com.demo.cicd.core.release;

import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.common.constant.ExecType;
import com.demo.cicd.common.constant.RoleCode;
import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.constant.StageStatus;
import com.demo.cicd.common.constant.TriggerType;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.core.definition.model.ExecVariable;
import com.demo.cicd.core.execution.BuildNoAllocator;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.ExecutionMessage;
import com.demo.cicd.core.state.ExecutionStateService;
import com.demo.cicd.dao.entity.PipelineDefinition;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.PipelineRelease;
import com.demo.cicd.dao.entity.PipelineStageLog;
import com.demo.cicd.dao.mapper.PipelineDefinitionMapper;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import com.demo.cicd.dao.mapper.PipelineReleaseMapper;
import com.demo.cicd.dao.mapper.PipelineStageLogMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 回滚：六步校验顺序（权限 → 环境 → 快照存在 → 镜像存在 → 部署 → 健康检查）。
 */
@Service
public class RollbackService {

    private final PipelineReleaseMapper releaseMapper;
    private final PipelineDefinitionMapper pipelineMapper;
    private final PipelineExecutionMapper executionMapper;
    private final PipelineStageLogMapper stageLogMapper;
    private final BuildNoAllocator buildNoAllocator;
    private final MessagePublisher messagePublisher;
    private final ExecutionStateService stateService;

    public RollbackService(PipelineReleaseMapper releaseMapper,
                           PipelineDefinitionMapper pipelineMapper,
                           PipelineExecutionMapper executionMapper,
                           PipelineStageLogMapper stageLogMapper,
                           BuildNoAllocator buildNoAllocator,
                           MessagePublisher messagePublisher,
                           ExecutionStateService stateService) {
        this.releaseMapper = releaseMapper;
        this.pipelineMapper = pipelineMapper;
        this.executionMapper = executionMapper;
        this.stageLogMapper = stageLogMapper;
        this.buildNoAllocator = buildNoAllocator;
        this.messagePublisher = messagePublisher;
        this.stateService = stateService;
    }

    @Transactional
    public PipelineExecution rollback(Long releaseId, String envCode, List<ExecVariable> execVars,
                                      Long userId, String roleCode) {
        // 1. 快照存在
        PipelineRelease release = releaseMapper.selectById(releaseId);
        if (release == null) {
            throw new BizException(ErrorCode.REL_4001);
        }
        // 2. 权限
        PipelineDefinition def = pipelineMapper.selectById(release.getPipelineId());
        if (roleCode.equals(RoleCode.DEVELOPER.name()) && !def.getOwnerId().equals(userId)) {
            throw new BizException(ErrorCode.COMMON_1005);
        }
        // 3. 环境匹配
        if (!release.getEnvCode().equals(envCode)) {
            throw new BizException(ErrorCode.REL_4003);
        }
        // 4. 镜像存在（必须在部署动作之前）
        if (release.getImage() == null || release.getImage().isBlank()) {
            throw new BizException(ErrorCode.REL_4002);
        }

        PipelineExecution exe = new PipelineExecution();
        exe.setPipelineId(def.getId());
        exe.setPipelineKey(def.getPipelineKey());
        exe.setEnvCode(envCode);
        exe.setBuildNo(buildNoAllocator.next(def.getId()));
        exe.setStatus(ExecStatus.PENDING.name());
        exe.setExecType(ExecType.ROLLBACK.name());
        exe.setTriggerType(TriggerType.MANUAL.name());
        exe.setTriggeredBy(userId);
        exe.setSourceReleaseId(release.getId());
        exe.setVersion(release.getVersion());
        exe.setImage(release.getImage());
        exe.setExecVars(execVars == null ? null : JsonUtils.toJson(execVars));
        exe.setNeedManual(0);
        exe.setCurrentStage(StageCode.DEPLOY.name());
        executionMapper.insert(exe);
        createRollbackStages(exe.getId(), def.getStageConfig());
        // 必须是 PENDING -> QUEUED 后才投递：worker 只接受 QUEUED -> RUNNING
        stateService.transition(exe.getId(), ExecStatus.PENDING, ExecStatus.QUEUED);
        exe.setStatus(ExecStatus.QUEUED.name());
        messagePublisher.publishExecution(new ExecutionMessage(
                ExecutionMessage.SCHEMA_VERSION, exe.getId(), def.getId(),
                def.getPipelineKey(), exe.getBuildNo(), envCode, 0));
        return exe;
    }

    private void createRollbackStages(Long executionId, String stageConfigJson) {
        for (StageCode code : StageCode.values()) {
            PipelineStageLog log = new PipelineStageLog();
            log.setExecutionId(executionId);
            log.setStageCode(code.name());
            log.setStageName(code.getDisplayName());
            log.setSeq(code.getSeq());
            log.setRequired(code == StageCode.DEPLOY ? 1 : 0);
            log.setStatus(code == StageCode.DEPLOY ? StageStatus.NOT_STARTED.name() : StageStatus.SKIPPED.name());
            log.setLogSize(0L);
            log.setLogLines(0);
            stageLogMapper.insert(log);
        }
    }
}
