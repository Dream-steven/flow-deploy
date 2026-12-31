package com.demo.cicd.core.state;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.constant.ExecStatus;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 执行状态唯一写入入口。乐观锁命中 0 行返回 COMMON_1007，非法组合抛 EXEC_3007。
 */
@Service
public class ExecutionStateService {

    private final PipelineExecutionMapper executionMapper;

    public ExecutionStateService(PipelineExecutionMapper executionMapper) {
        this.executionMapper = executionMapper;
    }

    @Transactional
    public void transition(Long id, ExecStatus from, ExecStatus to) {
        transition(id, from, to, null);
    }

    @Transactional
    public void transition(Long id, ExecStatus from, ExecStatus to, java.util.function.Consumer<PipelineExecution> setter) {
        if (!TransitionRules.allowed(from, to)) {
            throw new BizException(ErrorCode.EXEC_3007)
                    .context("fromStatus", from.name())
                    .context("toStatus", to.name());
        }
        var update = Wrappers.<PipelineExecution>lambdaUpdate()
                .eq(PipelineExecution::getId, id)
                .eq(PipelineExecution::getStatus, from.name())
                .set(PipelineExecution::getStatus, to.name());
        if (setter != null) {
            var target = new PipelineExecution();
            setter.accept(target);
            // 仅保留非空字段，避免覆盖
            apply(target, update);
        }
        int rows = executionMapper.update(null, update);
        if (rows == 0) {
            throw new BizException(ErrorCode.COMMON_1007)
                    .context("fromStatus", from.name())
                    .context("toStatus", to.name());
        }
    }

    private void apply(PipelineExecution src,
                       com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<PipelineExecution> update) {
        if (src.getCurrentStage() != null) {
            update.set(PipelineExecution::getCurrentStage, src.getCurrentStage());
        }
        if (src.getErrorCode() != null) {
            update.set(PipelineExecution::getErrorCode, src.getErrorCode());
        }
        if (src.getErrorMsg() != null) {
            update.set(PipelineExecution::getErrorMsg, src.getErrorMsg());
        }
        if (src.getCancelReason() != null) {
            update.set(PipelineExecution::getCancelReason, src.getCancelReason());
        }
        if (src.getStartTime() != null) {
            update.set(PipelineExecution::getStartTime, src.getStartTime());
        }
        if (src.getEndTime() != null) {
            update.set(PipelineExecution::getEndTime, src.getEndTime());
        }
        if (src.getDurationMs() != null) {
            update.set(PipelineExecution::getDurationMs, src.getDurationMs());
        }
        if (src.getNeedManual() != null) {
            update.set(PipelineExecution::getNeedManual, src.getNeedManual());
        }
    }
}
