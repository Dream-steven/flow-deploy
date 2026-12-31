package com.demo.cicd.core.execution;

import com.demo.cicd.common.constant.StageStatus;
import com.demo.cicd.dao.entity.PipelineStageLog;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

/**
 * 重试规划：定位失败阶段、计算复制阶段。
 */
@Component
public class RetryPlanner {

    public String findFirstFailedStage(List<PipelineStageLog> stages) {
        return stages.stream()
                .filter(s -> StageStatus.FAILED.name().equals(s.getStatus()))
                .min(Comparator.comparing(PipelineStageLog::getSeq))
                .map(PipelineStageLog::getStageCode)
                .orElse(null);
    }

    /**
     * 失败阶段之前的阶段列表（复制为 SUCCESS）。
     */
    public List<String> copiedStages(List<PipelineStageLog> stages, String fromStageCode) {
        int fromSeq = stages.stream()
                .filter(s -> s.getStageCode().equals(fromStageCode))
                .map(PipelineStageLog::getSeq)
                .findFirst()
                .orElse(Integer.MAX_VALUE);
        return stages.stream()
                .filter(s -> s.getSeq() < fromSeq)
                .sorted(Comparator.comparing(PipelineStageLog::getSeq))
                .map(PipelineStageLog::getStageCode)
                .toList();
    }
}
