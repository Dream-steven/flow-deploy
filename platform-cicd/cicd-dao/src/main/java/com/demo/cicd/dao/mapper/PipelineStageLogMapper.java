package com.demo.cicd.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.demo.cicd.dao.entity.PipelineStageLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface PipelineStageLogMapper extends BaseMapper<PipelineStageLog> {

    /**
     * 阶段失败统计（关联执行表按环境/流水线过滤）。
     */
    @Select("<script>"
            + "SELECT s.stage_code, MAX(s.stage_name) stage_name, "
            + "COALESCE(SUM(s.status='FAILED'),0) failedCount, "
            + "COUNT(*) totalCount "
            + "FROM pipeline_stage_log s "
            + "JOIN pipeline_execution e ON e.id = s.execution_id "
            + "WHERE e.create_time &gt;= #{from} AND e.create_time &lt; #{to} "
            + "<if test='pipelineId != null'> AND e.pipeline_id = #{pipelineId}</if>"
            + "<if test='envCode != null'> AND e.env_code = #{envCode}</if>"
            + " GROUP BY s.stage_code ORDER BY failedCount DESC"
            + "</script>")
    List<Map<String, Object>> stageFailureStats(@Param("from") LocalDateTime from,
                                                @Param("to") LocalDateTime to,
                                                @Param("pipelineId") Long pipelineId,
                                                @Param("envCode") String envCode);
}
