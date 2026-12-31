package com.demo.cicd.core.execution;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.demo.cicd.common.constant.*;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.core.definition.PipelineService;
import com.demo.cicd.core.definition.model.TriggerConfig;
import com.demo.cicd.core.execution.CreateExecutionCommand;
import com.demo.cicd.core.gate.ConcurrencyGate;
import com.demo.cicd.core.gate.PipelineMutex;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.ExecutionMessage;
import com.demo.cicd.core.state.ExecutionStateService;
import com.demo.cicd.dao.entity.*;
import com.demo.cicd.dao.mapper.*;
import org.redisson.api.RLock;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 执行生命周期：创建、列表、详情、取消、重试。
 */
@Service
public class ExecutionService {

    private static final Pattern IMAGE_TAG = Pattern.compile("^[^/\\s]+(/[^/\\s]+)*:[A-Za-z0-9._-]+$");
    private static final Set<String> CANCELABLE =
            Set.of("PENDING", "QUEUED", "RUNNING", "WAITING_APPROVAL");

    private final PipelineDefinitionMapper pipelineMapper;
    private final PipelineExecutionMapper executionMapper;
    private final PipelineStageLogMapper stageLogMapper;
    private final PipelineEnvMapper envMapper;
    private final ExecutionStateService stateService;
    private final BuildNoAllocator buildNoAllocator;
    private final RetryPlanner retryPlanner;
    private final ConcurrencyGate concurrencyGate;
    private final PipelineMutex pipelineMutex;
    private final MessagePublisher messagePublisher;
    private final ConfigService configService;

    public ExecutionService(PipelineDefinitionMapper pipelineMapper,
                            PipelineExecutionMapper executionMapper,
                            PipelineStageLogMapper stageLogMapper,
                            PipelineEnvMapper envMapper,
                            ExecutionStateService stateService,
                            BuildNoAllocator buildNoAllocator,
                            RetryPlanner retryPlanner,
                            ConcurrencyGate concurrencyGate,
                            PipelineMutex pipelineMutex,
                            MessagePublisher messagePublisher,
                            ConfigService configService) {
        this.pipelineMapper = pipelineMapper;
        this.executionMapper = executionMapper;
        this.stageLogMapper = stageLogMapper;
        this.envMapper = envMapper;
        this.stateService = stateService;
        this.buildNoAllocator = buildNoAllocator;
        this.retryPlanner = retryPlanner;
        this.concurrencyGate = concurrencyGate;
        this.pipelineMutex = pipelineMutex;
        this.messagePublisher = messagePublisher;
        this.configService = configService;
    }

    /**
     * 创建执行：落库 PENDING → 投递 MQ → PENDING→QUEUED。
     */
    @Transactional
    public PipelineExecution create(Long pipelineId, CreateExecutionCommand cmd,
                                    TriggerType triggerType, Long triggeredBy,
                                    String roleCode, Long currentUserId) {
        PipelineDefinition def = pipelineMapper.selectById(pipelineId);
        if (def == null || def.getDeleted() != null && def.getDeleted() == 1) {
            throw new BizException(ErrorCode.COMMON_1006);
        }
        if (roleCode.equals(RoleCode.DEVELOPER.name()) && !def.getOwnerId().equals(currentUserId)) {
            throw new BizException(ErrorCode.COMMON_1005);
        }
        if (def.getStatus() != null && def.getStatus() == 0) {
            throw new BizException(ErrorCode.PIPE_2008);
        }
        // 环境校验
        PipelineEnv env = envMapper.selectOne(Wrappers.<PipelineEnv>lambdaQuery()
                .eq(PipelineEnv::getEnvCode, cmd.getEnvCode()));
        if (env == null || env.getEnabled() == 0) {
            throw new BizException(ErrorCode.PIPE_2008);
        }
        // 触发参数校验
        validateTrigger(def, cmd, triggerType);
        // 凭证预检
        validateCredential(def);
        // existingImage 格式
        if (cmd.getExistingImage() != null && !cmd.getExistingImage().isBlank()
                && !IMAGE_TAG.matcher(cmd.getExistingImage()).matches()) {
            throw new BizException(ErrorCode.EXEC_3012);
        }

        // 全局并发闸门
        int maxConcurrent = configService.maxConcurrent();
        if (!concurrencyGate.tryAcquire(maxConcurrent)) {
            throw new BizException(ErrorCode.EXEC_3004).context("retryAfterSeconds", 30);
        }
        RLock mutex = pipelineMutex.lock(pipelineId);
        boolean locked = false;
        try {
            if (!pipelineMutex.tryLock(mutex)) {
                Long blocking = findActiveExecution(pipelineId);
                throw new BizException(ErrorCode.EXEC_3003)
                        .context("blockingExecutionId", blocking);
            }
            locked = true;
            return doCreate(def, env, cmd, triggerType, triggeredBy);
        } finally {
            if (locked) {
                pipelineMutex.unlock(mutex);
            }
            concurrencyGate.release();
        }
    }

    private PipelineExecution doCreate(PipelineDefinition def, PipelineEnv env,
                                       CreateExecutionCommand cmd, TriggerType triggerType, Long triggeredBy) {
        int buildNo = buildNoAllocator.next(def.getId());
        String version = cmd.getVersion() != null && !cmd.getVersion().isBlank()
                ? cmd.getVersion() : "build-" + buildNo;

        PipelineExecution exe = new PipelineExecution();
        exe.setPipelineId(def.getId());
        exe.setPipelineKey(def.getPipelineKey());
        exe.setEnvCode(env.getEnvCode());
        exe.setBuildNo(buildNo);
        exe.setStatus(ExecStatus.PENDING.name());
        exe.setExecType(ExecType.NORMAL.name());
        exe.setTriggerType(triggerType.name());
        exe.setTriggeredBy(triggeredBy);
        exe.setVersion(version);
        exe.setImage(cmd.getExistingImage());
        exe.setExecVars(cmd.getExecVars() == null ? null : JsonUtils.toJson(cmd.getExecVars()));
        exe.setCurrentStage(StageCode.FETCH.name());
        exe.setNeedManual(0);
        // 触发去重键
        if (triggerType == TriggerType.WEBHOOK) {
            exe.setTriggerRef(cmd.getRefValue());
        }
        insertExecutionWithBuildNoRetry(exe);
        createStageRows(exe.getId(), def.getStageConfig());

        // 投递 MQ
        try {
            messagePublisher.publishExecution(new ExecutionMessage(
                    ExecutionMessage.SCHEMA_VERSION, exe.getId(), def.getId(),
                    def.getPipelineKey(), buildNo, env.getEnvCode(), 0));
            stateService.transition(exe.getId(), ExecStatus.PENDING, ExecStatus.QUEUED);
        } catch (BizException e) {
            // 状态迁移冲突，保持 PENDING 由补偿任务重投
        } catch (Exception e) {
            // MQ 投递失败：保持 PENDING，等待补偿（EXEC_3013）
        }
        return executionMapper.selectById(exe.getId());
    }

    private void insertExecutionWithBuildNoRetry(PipelineExecution exe) {
        for (int i = 0; i < 2; i++) {
            try {
                executionMapper.insert(exe);
                return;
            } catch (DuplicateKeyException e) {
                exe.setBuildNo(buildNoAllocator.next(exe.getPipelineId()));
            }
        }
        throw new BizException(ErrorCode.EXEC_3014);
    }

    private void createStageRows(Long executionId, String stageConfigJson) {
        var config = PipelineService.parseStageConfig(stageConfigJson);
        for (StageCode code : StageCode.values()) {
            var def = config.get(code.name());
            PipelineStageLog log = new PipelineStageLog();
            log.setExecutionId(executionId);
            log.setStageCode(code.name());
            log.setStageName(code.getDisplayName());
            log.setSeq(code.getSeq());
            log.setStatus(StageStatus.NOT_STARTED.name());
            log.setRequired(def != null && def.isEnabled() ? 1 : 0);
            log.setLogSize(0L);
            log.setLogLines(0);
            stageLogMapper.insert(log);
        }
    }

    private void validateTrigger(PipelineDefinition def, CreateExecutionCommand cmd, TriggerType triggerType) {
        TriggerConfig trigger = PipelineService.parseTriggerConfig(def.getTriggerConfig());
        if (triggerType == TriggerType.WEBHOOK || triggerType == TriggerType.MANUAL) {
            String branch = cmd.getRefValue() != null ? cmd.getRefValue() : def.getDefaultBranch();
            if ("BRANCH".equals(cmd.getRefType()) && branch != null && !trigger.getAllowedBranches().isEmpty()
                    && !isBranchAllowed(branch, trigger.getAllowedBranches())) {
                throw new BizException(ErrorCode.EXEC_3001);
            }
        }
    }

    private boolean isBranchAllowed(String branch, List<String> allowed) {
        for (String a : allowed) {
            if (a.endsWith("/*")) {
                if (branch.startsWith(a.substring(0, a.length() - 1))) {
                    return true;
                }
            } else if (a.equals(branch)) {
                return true;
            }
        }
        return false;
    }

    private void validateCredential(PipelineDefinition def) {
        // 凭证有效性预检由 CredentialService 承担，此处保留扩展点。
    }

    private Long findActiveExecution(Long pipelineId) {
        var exe = executionMapper.selectOne(Wrappers.<PipelineExecution>lambdaQuery()
                .eq(PipelineExecution::getPipelineId, pipelineId)
                .in(PipelineExecution::getStatus, CANCELABLE)
                .orderByDesc(PipelineExecution::getCreateTime)
                .last("LIMIT 1"));
        return exe == null ? null : exe.getId();
    }

    // ---------- 列表 / 详情 ----------

    public PageResult<PipelineExecution> list(PageQuery q, Long pipelineId, String pipelineKey,
                                              String envCode, String status, String execType,
                                              String triggerType, Long triggeredBy,
                                              String from, String to, String roleCode, Long currentUserId) {
        var wrapper = Wrappers.<PipelineExecution>lambdaQuery()
                .eq(pipelineId != null, PipelineExecution::getPipelineId, pipelineId)
                .eq(pipelineKey != null && !pipelineKey.isBlank(), PipelineExecution::getPipelineKey, pipelineKey)
                .eq(envCode != null && !envCode.isBlank(), PipelineExecution::getEnvCode, envCode)
                .eq(status != null && !status.isBlank(), PipelineExecution::getStatus, status)
                .eq(execType != null && !execType.isBlank(), PipelineExecution::getExecType, execType)
                .eq(triggerType != null && !triggerType.isBlank(), PipelineExecution::getTriggerType, triggerType)
                .eq(triggeredBy != null, PipelineExecution::getTriggeredBy, triggeredBy)
                .ge(from != null && !from.isBlank(), PipelineExecution::getCreateTime, from + " 00:00:00")
                .le(to != null && !to.isBlank(), PipelineExecution::getCreateTime, to + " 23:59:59");
        if (roleCode.equals(RoleCode.DEVELOPER.name())) {
            wrapper.eq(PipelineExecution::getTriggeredBy, currentUserId);
        }
        Page<PipelineExecution> page = executionMapper.selectPage(
                new Page<>(q.getPage(), q.getSize()), wrapper.orderByDesc(PipelineExecution::getCreateTime));
        return PageResult.of(page.getRecords(), page.getTotal(), q.getPage(), q.getSize());
    }

    public PipelineExecution detail(Long id, String roleCode, Long currentUserId) {
        PipelineExecution exe = requireById(id);
        checkDataScope(exe, roleCode, currentUserId);
        return exe;
    }

    public List<PipelineStageLog> stages(Long id, String roleCode, Long currentUserId) {
        detail(id, roleCode, currentUserId);
        return stageLogMapper.selectList(Wrappers.<PipelineStageLog>lambdaQuery()
                .eq(PipelineStageLog::getExecutionId, id)
                .orderByAsc(PipelineStageLog::getSeq));
    }

    // ---------- 取消 / 重试 ----------

    @Transactional
    public PipelineExecution cancel(Long id, String reason, String roleCode, Long currentUserId) {
        PipelineExecution exe = detail(id, roleCode, currentUserId);
        if (!CANCELABLE.contains(exe.getStatus())) {
            throw new BizException(ErrorCode.EXEC_3006);
        }
        ExecStatus from = ExecStatus.of(exe.getStatus());
        stateService.transition(id, from, ExecStatus.CANCELED, target -> {
            target.setCancelReason(reason);
            target.setEndTime(TimeUtils.now());
            // 人工取消即视为已处理：清掉死信留下的「需人工处理」标记，否则总览会一直挂着
            target.setNeedManual(0);
        });
        // 取消时把还停在 RUNNING 的阶段收尾，避免详情页阶段条永远转圈
        List<PipelineStageLog> runningStages = stageLogMapper.selectList(
                Wrappers.<PipelineStageLog>lambdaQuery()
                        .eq(PipelineStageLog::getExecutionId, id)
                        .eq(PipelineStageLog::getStatus, StageStatus.RUNNING.name()));
        for (PipelineStageLog stage : runningStages) {
            stage.setStatus(StageStatus.SKIPPED.name());
            stage.setEndTime(TimeUtils.now());
            stage.setErrorMsg("执行已取消" + (reason == null || reason.isBlank() ? "" : "：" + reason));
            stageLogMapper.updateById(stage);
        }
        return executionMapper.selectById(id);
    }

    @Transactional
    public PipelineExecution retry(Long id, String fromStageCode, String roleCode, Long currentUserId) {
        PipelineExecution original = detail(id, roleCode, currentUserId);
        if (!ExecStatus.FAILED.name().equals(original.getStatus())) {
            throw new BizException(ErrorCode.EXEC_3008);
        }
        if (original.getNeedManual() != null && original.getNeedManual() == 1) {
            throw new BizException(ErrorCode.EXEC_3010);
        }
        List<PipelineStageLog> stages = stageLogMapper.selectList(
                Wrappers.<PipelineStageLog>lambdaQuery()
                        .eq(PipelineStageLog::getExecutionId, id)
                        .orderByAsc(PipelineStageLog::getSeq));
        String from = fromStageCode != null ? fromStageCode : retryPlanner.findFirstFailedStage(stages);
        if (from == null) {
            throw new BizException(ErrorCode.EXEC_3008);
        }
        List<String> copied = retryPlanner.copiedStages(stages, from);

        PipelineExecution neu = new PipelineExecution();
        neu.setPipelineId(original.getPipelineId());
        neu.setPipelineKey(original.getPipelineKey());
        neu.setEnvCode(original.getEnvCode());
        neu.setBuildNo(buildNoAllocator.next(original.getPipelineId()));
        neu.setStatus(ExecStatus.PENDING.name());
        neu.setExecType(original.getExecType());
        neu.setTriggerType(TriggerType.RETRY.name());
        neu.setTriggeredBy(currentUserId);
        neu.setParentExecutionId(original.getId());
        neu.setSourceReleaseId(original.getSourceReleaseId());
        neu.setVersion(original.getVersion());
        neu.setImage(original.getImage());
        neu.setExecVars(original.getExecVars());
        neu.setNeedManual(0);
        insertExecutionWithBuildNoRetry(neu);
        copyStages(neu.getId(), original, stages, copied, from);
        // 投递 MQ 并迁移到 QUEUED：worker 只消费 QUEUED -> RUNNING，缺失会卡在 PENDING。
        try {
            messagePublisher.publishExecution(new ExecutionMessage(
                    ExecutionMessage.SCHEMA_VERSION, neu.getId(), original.getPipelineId(),
                    original.getPipelineKey(), neu.getBuildNo(), original.getEnvCode(), 0));
            stateService.transition(neu.getId(), ExecStatus.PENDING, ExecStatus.QUEUED);
        } catch (BizException e) {
            // 状态迁移冲突，保持 PENDING 由补偿任务重投
        } catch (Exception e) {
            // MQ 投递失败：保持 PENDING，等待补偿
        }
        return neu;
    }

    private void copyStages(Long newId, PipelineExecution original, List<PipelineStageLog> stages,
                            List<String> copied, String fromStage) {
        for (PipelineStageLog s : stages) {
            PipelineStageLog n = new PipelineStageLog();
            n.setExecutionId(newId);
            n.setStageCode(s.getStageCode());
            n.setStageName(s.getStageName());
            n.setSeq(s.getSeq());
            n.setRequired(s.getRequired());
            if (copied.contains(s.getStageCode())) {
                n.setStatus(StageStatus.SUCCESS.name());
                n.setLogDir(s.getLogDir());
                n.setLogSize(s.getLogSize());
                n.setLogLines(s.getLogLines());
            } else if (s.getStageCode().equals(fromStage)) {
                n.setStatus(StageStatus.NOT_STARTED.name());
            } else {
                n.setStatus(StageStatus.NOT_STARTED.name());
            }
            n.setLogSize(n.getLogSize() == null ? 0L : n.getLogSize());
            n.setLogLines(n.getLogLines() == null ? 0 : n.getLogLines());
            stageLogMapper.insert(n);
        }
    }

    // ---------- 数据范围 ----------

    private void checkDataScope(PipelineExecution exe, String roleCode, Long currentUserId) {
        if (!roleCode.equals(RoleCode.DEVELOPER.name())) {
            return;
        }
        if (exe.getTriggeredBy() != null && exe.getTriggeredBy().equals(currentUserId)) {
            return;
        }
        PipelineDefinition def = pipelineMapper.selectById(exe.getPipelineId());
        if (def != null && def.getOwnerId().equals(currentUserId)) {
            return;
        }
        throw new BizException(ErrorCode.COMMON_1005);
    }

    private PipelineExecution requireById(Long id) {
        PipelineExecution exe = executionMapper.selectById(id);
        if (exe == null) {
            throw new BizException(ErrorCode.COMMON_1006);
        }
        return exe;
    }
}
