package com.demo.cicd.core.state;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.common.constant.StageStatus;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.dao.entity.PipelineStageLog;
import com.demo.cicd.dao.mapper.PipelineStageLogMapper;
import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * 阶段状态唯一写入入口。
 */
@Service
public class StageStateService {

    private static final Set<StageStatus> CAN_START = Set.of(StageStatus.NOT_STARTED);
    private static final Set<StageStatus> CAN_FINISH = Set.of(StageStatus.RUNNING);

    private final PipelineStageLogMapper stageLogMapper;

    public StageStateService(PipelineStageLogMapper stageLogMapper) {
        this.stageLogMapper = stageLogMapper;
    }

    public void markRunning(Long executionId, String stageCode) {
        updateStatus(executionId, stageCode, CAN_START, StageStatus.RUNNING);
    }

    public void markSuccess(Long executionId, String stageCode) {
        updateStatus(executionId, stageCode, CAN_FINISH, StageStatus.SUCCESS);
    }

    public void markFailed(Long executionId, String stageCode, String errorCode, String errorMsg) {
        var update = Wrappers.<PipelineStageLog>lambdaUpdate()
                .eq(PipelineStageLog::getExecutionId, executionId)
                .eq(PipelineStageLog::getStageCode, stageCode)
                .in(PipelineStageLog::getStatus, CAN_FINISH.stream().map(Enum::name).toList())
                .set(PipelineStageLog::getStatus, StageStatus.FAILED.name())
                .set(PipelineStageLog::getErrorCode, errorCode)
                .set(PipelineStageLog::getErrorMsg, errorMsg);
        int rows = stageLogMapper.update(null, update);
        if (rows == 0) {
            throw new BizException(ErrorCode.STAGE_3104);
        }
    }

    public void markSkipped(Long executionId, String stageCode) {
        var update = Wrappers.<PipelineStageLog>lambdaUpdate()
                .eq(PipelineStageLog::getExecutionId, executionId)
                .eq(PipelineStageLog::getStageCode, stageCode)
                .set(PipelineStageLog::getStatus, StageStatus.SKIPPED.name());
        stageLogMapper.update(null, update);
    }

    private void updateStatus(Long executionId, String stageCode, Set<StageStatus> from, StageStatus to) {
        var update = Wrappers.<PipelineStageLog>lambdaUpdate()
                .eq(PipelineStageLog::getExecutionId, executionId)
                .eq(PipelineStageLog::getStageCode, stageCode)
                .in(PipelineStageLog::getStatus, from.stream().map(Enum::name).toList())
                .set(PipelineStageLog::getStatus, to.name());
        int rows = stageLogMapper.update(null, update);
        if (rows == 0) {
            throw new BizException(ErrorCode.STAGE_3104);
        }
    }
}
