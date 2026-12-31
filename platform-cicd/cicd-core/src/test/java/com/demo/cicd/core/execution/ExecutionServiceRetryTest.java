package com.demo.cicd.core.execution;

import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.common.constant.ExecType;
import com.demo.cicd.common.constant.RoleCode;
import com.demo.cicd.common.constant.StageStatus;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.core.gate.ConcurrencyGate;
import com.demo.cicd.core.gate.PipelineMutex;
import com.demo.cicd.core.queue.MessagePublisher;
import com.demo.cicd.core.queue.payload.ExecutionMessage;
import com.demo.cicd.core.state.ExecutionStateService;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.PipelineStageLog;
import com.demo.cicd.dao.mapper.PipelineDefinitionMapper;
import com.demo.cicd.dao.mapper.PipelineEnvMapper;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import com.demo.cicd.dao.mapper.PipelineStageLogMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 重试验收：retry 复用已成功的阶段、重跑失败阶段，并必须 PENDING→QUEUED 后投递，
 * 否则 worker 只认 QUEUED→RUNNING，执行会永久卡在 PENDING（回归 EXEC_3008 附近）。
 */
@ExtendWith(MockitoExtension.class)
class ExecutionServiceRetryTest {

    @Mock PipelineDefinitionMapper pipelineMapper;
    @Mock PipelineExecutionMapper executionMapper;
    @Mock PipelineStageLogMapper stageLogMapper;
    @Mock PipelineEnvMapper envMapper;
    @Mock ExecutionStateService stateService;
    @Mock BuildNoAllocator buildNoAllocator;
    @Mock ConcurrencyGate concurrencyGate;
    @Mock PipelineMutex pipelineMutex;
    @Mock MessagePublisher messagePublisher;
    @Mock ConfigService configService;

    ExecutionService service;

    @BeforeEach
    void setUp() {
        service = new ExecutionService(pipelineMapper, executionMapper, stageLogMapper, envMapper,
                stateService, buildNoAllocator, new RetryPlanner(), concurrencyGate, pipelineMutex,
                messagePublisher, configService);
    }

    @Test
    void retryTransitionsPendingToQueuedAfterPublish() {
        PipelineExecution original = new PipelineExecution();
        original.setId(17L);
        original.setPipelineId(2L);
        original.setPipelineKey("jw-supervision");
        original.setEnvCode("DEV");
        original.setStatus(ExecStatus.FAILED.name());
        original.setTriggeredBy(1L);
        original.setVersion("1.0.1");
        original.setImage("registry.example.com/flowdeploy/jw-supervision:1.0.1");
        original.setNeedManual(0);
        original.setExecType(ExecType.NORMAL.name());

        when(executionMapper.selectById(17L)).thenReturn(original);
        when(stageLogMapper.selectList(any())).thenReturn(List.of(
                stage("FETCH", 1, StageStatus.SUCCESS),
                stage("REVIEW", 2, StageStatus.SUCCESS),
                stage("PACKAGE", 3, StageStatus.SUCCESS),
                stage("IMAGE_BUILD", 4, StageStatus.SUCCESS),
                stage("IMAGE_PUSH", 5, StageStatus.SUCCESS),
                stage("DEPLOY", 6, StageStatus.FAILED)));
        when(buildNoAllocator.next(2L)).thenReturn(5);
        when(executionMapper.insert(any(PipelineExecution.class))).thenAnswer(inv -> {
            ((PipelineExecution) inv.getArgument(0)).setId(100L);
            return 1;
        });

        service.retry(17L, "DEPLOY", RoleCode.ADMIN.name(), 1L);

        verify(messagePublisher).publishExecution(any(ExecutionMessage.class));
        verify(stateService).transition(eq(100L), eq(ExecStatus.PENDING), eq(ExecStatus.QUEUED));
        verify(stageLogMapper, times(6)).insert(any(PipelineStageLog.class));
    }

    private PipelineStageLog stage(String code, int seq, StageStatus status) {
        PipelineStageLog s = new PipelineStageLog();
        s.setStageCode(code);
        s.setSeq(seq);
        s.setStatus(status.name());
        s.setRequired(1);
        return s;
    }
}
