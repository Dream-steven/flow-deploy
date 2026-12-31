package com.demo.cicd.worker.consumer;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.constant.Decision;
import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.constant.StageStatus;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.approval.ApprovalService;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.ExecutionMessage;
import com.demo.cicd.core.queue.payload.LogPushMessage;
import com.demo.cicd.core.service.DeployCompletionService;
import com.demo.cicd.core.state.ExecutionStateService;
import com.demo.cicd.core.state.StageStateService;
import com.demo.cicd.dao.entity.*;
import com.demo.cicd.dao.mapper.*;
import com.demo.cicd.worker.executor.StageContext;
import com.demo.cicd.worker.executor.StageRunner;
import com.demo.cicd.worker.log.LogWriter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 执行消费者：查状态 → 查阶段 → 执行 → 写库（auto-ack）。
 */
@Component
public class ExecutionConsumer {

    private final PipelineExecutionMapper executionMapper;
    private final PipelineStageLogMapper stageLogMapper;
    private final PipelineEnvMapper envMapper;
    private final PipelineApprovalMapper approvalMapper;
    private final PipelineDefinitionMapper definitionMapper;
    private final ExecutionStateService stateService;
    private final StageStateService stageStateService;
    private final ApprovalService approvalService;
    private final DeployCompletionService deployCompletionService;
    private final StageRunner stageRunner;
    private final MessagePublisher messagePublisher;

    private static final Logger log = LoggerFactory.getLogger(ExecutionConsumer.class);

    @Value("${cicd.worker.work-dir:./workdir}")
    private String workDir;

    @Value("${cicd.worker.stage-timeout-minutes:15}")
    private int stageTimeoutMinutes;

    public ExecutionConsumer(PipelineExecutionMapper executionMapper,
                             PipelineStageLogMapper stageLogMapper,
                             PipelineEnvMapper envMapper,
                             PipelineApprovalMapper approvalMapper,
                             PipelineDefinitionMapper definitionMapper,
                             ExecutionStateService stateService,
                             StageStateService stageStateService,
                             ApprovalService approvalService,
                             DeployCompletionService deployCompletionService,
                             StageRunner stageRunner,
                             MessagePublisher messagePublisher) {
        this.executionMapper = executionMapper;
        this.stageLogMapper = stageLogMapper;
        this.envMapper = envMapper;
        this.approvalMapper = approvalMapper;
        this.definitionMapper = definitionMapper;
        this.stateService = stateService;
        this.stageStateService = stageStateService;
        this.approvalService = approvalService;
        this.deployCompletionService = deployCompletionService;
        this.stageRunner = stageRunner;
        this.messagePublisher = messagePublisher;
    }

    @RabbitListener(queues = "cicd.execution.queue")
    public void onMessage(ExecutionMessage msg) {
        Long id = msg.getExecutionId();
        PipelineExecution exe = executionMapper.selectById(id);
        if (exe == null || ExecStatus.of(exe.getStatus()).isTerminal()) {
            return;
        }
        if (ExecStatus.QUEUED.name().equals(exe.getStatus())) {
            try {
                stateService.transition(id, ExecStatus.QUEUED, ExecStatus.RUNNING, target -> {
                    if (target.getStartTime() == null) {
                        target.setStartTime(TimeUtils.now());
                    }
                });
            } catch (BizException e) {
                return; // 已被其它副本处理
            }
            exe = executionMapper.selectById(id);
        }
        if (!ExecStatus.RUNNING.name().equals(exe.getStatus())) {
            return;
        }

        // 镜像地址在 IMAGE_BUILD 之前就要确定，否则下游 IMAGE 变量和版本快照都是空值
        ensureImage(exe);
        Map<String, String> vars = buildVariables(exe);
        PipelineDefinition def = definitionMapper.selectById(exe.getPipelineId());
        List<PipelineStageLog> stages = stageLogMapper.selectList(
                Wrappers.<PipelineStageLog>lambdaQuery()
                        .eq(PipelineStageLog::getExecutionId, id)
                        .orderByAsc(PipelineStageLog::getSeq));

        for (PipelineStageLog stage : stages) {
            if (StageStatus.SUCCESS.name().equals(stage.getStatus())
                    || StageStatus.SKIPPED.name().equals(stage.getStatus())) {
                continue; // 幂等：已成功/跳过
            }
            if (stage.getRequired() != null && stage.getRequired() == 0) {
                stageStateService.markSkipped(id, stage.getStageCode());
                continue;
            }
            // 生产环境 DEPLOY 闸门
            if (StageCode.DEPLOY.name().equals(stage.getStageCode()) && isProduction(exe.getEnvCode())) {
                if (gateDeploy(exe, stage)) {
                    return; // 已进入待审批，等待 resume
                }
            }
            // 执行阶段
            if (!runStage(exe, stage, vars, def)) {
                PipelineStageLog failed = reloadStage(exe.getId(), stage.getStageCode());
                stateService.transition(id, ExecStatus.RUNNING, ExecStatus.FAILED, target -> {
                    target.setErrorCode(failed == null ? stage.getErrorCode() : failed.getErrorCode());
                    target.setErrorMsg(failed == null ? stage.getErrorMsg() : failed.getErrorMsg());
                    target.setEndTime(TimeUtils.now());
                });
                return;
            }
        }

        // 全部阶段成功
        // lambda 只能捕获终态变量：exe 在上文可能被重新赋值，这里先固定一份
        PipelineExecution finished = exe;
        stateService.transition(id, ExecStatus.RUNNING, ExecStatus.SUCCESS, target -> {
            target.setEndTime(TimeUtils.now());
            target.setDurationMs(duration(finished));
            // 执行最终成功，死信期间留下的「需人工处理」标记应自动清掉
            target.setNeedManual(0);
        });
        PipelineExecution done = executionMapper.selectById(id);
        try {
            deployCompletionService.complete(done, stageParams(def, StageCode.DEPLOY.name()));
        } catch (BizException e) {
            // 快照失败不影响执行成功，但必须留下痕迹，否则版本历史会莫名空白
            log.warn("创建版本快照失败 executionId={} errorCode={} msg={}", id, e.getErrorCode(), e.getMessage());
        }
    }

    /**
     * 执行到 IMAGE_BUILD 之前确定镜像地址：优先用提交时指定的，否则按阶段配置的 imageRepo + tag 生成，
     * 并回写执行记录（版本快照的 image/image_tag 是 NOT NULL）。
     */
    private void ensureImage(PipelineExecution exe) {
        if (exe.getImage() != null && !exe.getImage().isBlank()) {
            return;
        }
        String repo = imageRepoOf(exe.getPipelineId());
        if (repo == null) {
            repo = "registry.local/" + exe.getPipelineKey();
        }
        String tag = exe.getVersion() != null && !exe.getVersion().isBlank()
                ? exe.getVersion()
                : String.valueOf(exe.getBuildNo());
        String image = repo + ":" + tag;
        executionMapper.update(null, Wrappers.<PipelineExecution>lambdaUpdate()
                .eq(PipelineExecution::getId, exe.getId())
                .set(PipelineExecution::getImage, image));
        exe.setImage(image);
    }

    /** 从流水线定义的 IMAGE_BUILD.params.imageRepo 读镜像仓库。 */
    private String imageRepoOf(Long pipelineId) {
        PipelineDefinition def = definitionMapper.selectById(pipelineId);
        if (def == null || def.getStageConfig() == null) {
            return null;
        }
        try {
            Map<String, Map<String, Object>> cfg = JsonUtils.fromJson(def.getStageConfig(),
                    new com.fasterxml.jackson.core.type.TypeReference<Map<String, Map<String, Object>>>() {
                    });
            Object params = cfg.get(StageCode.IMAGE_BUILD.name()) == null ? null
                    : cfg.get(StageCode.IMAGE_BUILD.name()).get("params");
            if (params instanceof Map<?, ?> p) {
                Object repo = p.get("imageRepo");
                return repo == null ? null : repo.toString();
            }
        } catch (Exception e) {
            log.warn("解析 IMAGE_BUILD.params.imageRepo 失败 pipelineId={}", pipelineId, e);
        }
        return null;
    }

    /** 解析某阶段的 params，并为 FETCH 补充流水线级仓库信息。 */
    private Map<String, Object> stageParams(PipelineDefinition def, String stageCode) {
        Map<String, Object> params = new java.util.LinkedHashMap<>();
        if (def != null && def.getStageConfig() != null) {
            try {
                Map<String, Map<String, Object>> cfg = JsonUtils.fromJson(def.getStageConfig(),
                        new com.fasterxml.jackson.core.type.TypeReference<Map<String, Map<String, Object>>>() {
                        });
                Map<String, Object> stage = cfg.get(stageCode);
                if (stage != null && stage.get("params") instanceof Map<?, ?> p) {
                    p.forEach((k, v) -> params.put(String.valueOf(k), v));
                }
            } catch (Exception e) {
                log.warn("解析阶段参数失败 pipelineId={} stage={}", def.getId(), stageCode, e);
            }
        }
        if (StageCode.FETCH.name().equals(stageCode)) {
            if (def != null) {
                params.putIfAbsent("repoUrl", def.getRepoUrl());
                params.putIfAbsent("defaultBranch", def.getDefaultBranch());
                params.putIfAbsent("credentialRef", def.getCredentialRef());
            }
        }
        return params;
    }

    /**
     * @return true 表示已转入待审批（需要停止等待 resume），false 表示继续执行部署。
     */
    private boolean gateDeploy(PipelineExecution exe, PipelineStageLog stage) {
        PipelineApproval approval = approvalMapper.selectOne(
                Wrappers.<PipelineApproval>lambdaQuery()
                        .eq(PipelineApproval::getExecutionId, exe.getId())
                        .eq(PipelineApproval::getStageCode, StageCode.DEPLOY.name())
                        .orderByDesc(PipelineApproval::getId)
                        .last("LIMIT 1"));
        if (approval != null && Decision.APPROVED.name().equals(approval.getDecision())) {
            return false; // 已审批通过，继续部署
        }
        if (approval == null) {
            approvalService.create(exe.getId(), exe.getTriggeredBy());
            return true;
        }
        return true;
    }

    /**
     * 执行单个阶段。方法本身不向上抛异常：MQQ 重复投递时必须幂等，异常不能变成毒消息。
     *
     * @return true 表示阶段成功
     */
    private boolean runStage(PipelineExecution exe, PipelineStageLog stage, Map<String, String> vars,
                             PipelineDefinition def) {
        Long id = exe.getId();
        String code = stage.getStageCode();
        String stageLogDir = workDir + "/" + id + "/" + code;

        // 1. 进入 RUNNING：只允许 NOT_STARTED -> RUNNING，重复投递时按当前状态判断
        try {
            stageStateService.markRunning(id, code);
        } catch (BizException e) {
            PipelineStageLog cur = reloadStage(id, code);
            if (cur != null && StageStatus.SUCCESS.name().equals(cur.getStatus())) {
                return true; // 已成功，跳过
            }
            if (cur == null || !StageStatus.RUNNING.name().equals(cur.getStatus())) {
                // 已处于 FAILED 等终态，本轮不再重跑
                return false;
            }
            // 仍为 RUNNING：上一轮中途中断，继续跑本阶段
        }

        // 记录「当前阶段」，前端步骤条/列表都读这个字段
        executionMapper.update(null, Wrappers.<PipelineExecution>lambdaUpdate()
                .eq(PipelineExecution::getId, id)
                .set(PipelineExecution::getCurrentStage, code));

        // 2. 跑阶段，日志统计单独回写（不能整行覆盖，否则会把 status 写回旧值）
        java.time.LocalDateTime startTime = TimeUtils.now();
        long size;
        long lines;
        try (LogWriter log = new LogWriter(workDir, id, code, (seq, source, ts, text) ->
                messagePublisher.publishLog(new LogPushMessage(id, code, seq, source, ts, text)))) {
            StageContext ctx = new StageContext(id, exe.getPipelineId(), exe.getPipelineKey(),
                    exe.getEnvCode(), exe.getBuildNo(), code, vars, stageParams(def, code), workDir,
                    stageTimeoutMinutes);
            stageRunner.run(ctx, log);
            size = log.byteCount();
            lines = log.lineCount();
        } catch (BizException e) {
            persistStageMetrics(id, code, stageLogDir, 0L, 0L, startTime, TimeUtils.now());
            return markStageFailed(id, code, e.getErrorCode().name(), e.getMessage());
        } catch (Exception e) {
            persistStageMetrics(id, code, stageLogDir, 0L, 0L, startTime, TimeUtils.now());
            return markStageFailed(id, code, "STAGE_3108", e.getMessage());
        }
        persistStageMetrics(id, code, stageLogDir, size, lines, startTime, TimeUtils.now());

        // 3. 置成功
        try {
            stageStateService.markSuccess(id, code);
            return true;
        } catch (BizException e) {
            PipelineStageLog cur = reloadStage(id, code);
            return cur != null && StageStatus.SUCCESS.name().equals(cur.getStatus());
        }
    }

    private boolean markStageFailed(Long id, String code, String errorCode, String errorMsg) {
        try {
            stageStateService.markFailed(id, code, errorCode, errorMsg);
        } catch (BizException ignored) {
            // 已处于终态：保持库内状态，不再抛给 MQ
        }
        return false;
    }

    /** 只回写日志相关字段，不触碰 status/error，避免覆盖状态机写入。 */
    private void persistStageMetrics(Long id, String code, String logDir, long size, long lines,
                                     java.time.LocalDateTime startTime, java.time.LocalDateTime endTime) {
        long durationMs = startTime == null || endTime == null ? 0L
                : java.time.Duration.between(startTime, endTime).toMillis();
        stageLogMapper.update(null, Wrappers.<PipelineStageLog>lambdaUpdate()
                .eq(PipelineStageLog::getExecutionId, id)
                .eq(PipelineStageLog::getStageCode, code)
                .set(PipelineStageLog::getLogDir, logDir)
                .set(PipelineStageLog::getLogSize, size)
                .set(PipelineStageLog::getLogLines, (int) lines)
                .set(PipelineStageLog::getDurationMs, durationMs)
                .set(PipelineStageLog::getStartTime, startTime)
                .set(PipelineStageLog::getEndTime, endTime));
    }

    private PipelineStageLog reloadStage(Long id, String code) {
        return stageLogMapper.selectOne(Wrappers.<PipelineStageLog>lambdaQuery()
                .eq(PipelineStageLog::getExecutionId, id)
                .eq(PipelineStageLog::getStageCode, code));
    }

    private Map<String, String> buildVariables(PipelineExecution exe) {
        Map<String, String> vars = new HashMap<>();
        vars.put("EXECUTION_ID", String.valueOf(exe.getId()));
        vars.put("BUILD_NO", String.valueOf(exe.getBuildNo()));
        vars.put("PIPELINE_KEY", exe.getPipelineKey());
        vars.put("ENV_CODE", exe.getEnvCode());
        vars.put("VERSION", exe.getVersion());
        vars.put("IMAGE", exe.getImage());
        vars.put("IMAGE_TAG", exe.getVersion() != null && !exe.getVersion().isBlank()
                ? exe.getVersion() : String.valueOf(exe.getBuildNo()));
        vars.put("WORK_DIR", workDir);
        if (exe.getExecVars() != null) {
            List<Map<String, Object>> list = JsonUtils.fromJson(exe.getExecVars(),
                    new com.fasterxml.jackson.core.type.TypeReference<List<Map<String, Object>>>() {
                    });
            for (Map<String, Object> v : list) {
                vars.put((String) v.get("key"), (String) v.get("value"));
            }
        }
        return vars;
    }

    private boolean isProduction(String envCode) {
        PipelineEnv env = envMapper.selectOne(Wrappers.<PipelineEnv>lambdaQuery()
                .eq(PipelineEnv::getEnvCode, envCode));
        return env != null && env.getIsProduction() == 1;
    }

    private long duration(PipelineExecution exe) {
        if (exe.getStartTime() == null) {
            return 0;
        }
        return java.time.Duration.between(exe.getStartTime(), TimeUtils.now()).toMillis();
    }
}
