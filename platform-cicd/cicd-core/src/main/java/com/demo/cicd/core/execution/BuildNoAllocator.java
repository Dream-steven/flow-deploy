package com.demo.cicd.core.execution;

import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import org.springframework.stereotype.Component;

/**
 * 构建号分配：读取下一个构建号，唯一键冲突由执行服务重试 1 次。
 */
@Component
public class BuildNoAllocator {

    private final PipelineExecutionMapper executionMapper;

    public BuildNoAllocator(PipelineExecutionMapper executionMapper) {
        this.executionMapper = executionMapper;
    }

    public int next(Long pipelineId) {
        Integer next = executionMapper.nextBuildNo(pipelineId);
        return next == null ? 1 : next;
    }
}
