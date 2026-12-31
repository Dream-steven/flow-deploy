package com.demo.cicd.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.demo.cicd.dao.entity.PipelineExecution;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Mapper
public interface PipelineExecutionMapper extends BaseMapper<PipelineExecution> {

    /**
     * 下一个构建号（唯一键冲突时由 BuildNoAllocator 重试）。
     */
    @Select("SELECT COALESCE(MAX(build_no),0)+1 FROM pipeline_execution WHERE pipeline_id = #{pipelineId}")
    Integer nextBuildNo(@Param("pipelineId") Long pipelineId);

    /**
     * 看板汇总：取消与待审批不计入成功率。
     */
    @Select("<script>"
            + "SELECT COUNT(*) total, "
            + "COALESCE(SUM(status='SUCCESS'),0) success, "
            + "COALESCE(SUM(status='FAILED'),0) failed, "
            + "COALESCE(SUM(status='CANCELED'),0) canceled, "
            + "COALESCE(SUM(status='WAITING_APPROVAL'),0) waitingApproval, "
            + "COALESCE(SUM(need_manual=1),0) needManual, "
            + "COALESCE(AVG(duration_ms),0) avgDurationMs "
            + "FROM pipeline_execution "
            + "WHERE create_time &gt;= #{from} AND create_time &lt; #{to} "
            + "<if test='pipelineId != null'> AND pipeline_id = #{pipelineId}</if>"
            + "<if test='envCode != null'> AND env_code = #{envCode}</if>"
            + "</script>")
    Map<String, Object> summary(@Param("from") LocalDateTime from,
                                @Param("to") LocalDateTime to,
                                @Param("pipelineId") Long pipelineId,
                                @Param("envCode") String envCode);

    /**
     * 成功率趋势：按天/周分桶。
     */
    @Select("<script>"
            + "SELECT "
            + "<choose>"
            + "<when test='granularity == \"WEEK\"'>"
            + "DATE_FORMAT(DATE_SUB(create_time, INTERVAL WEEKDAY(create_time) DAY), '%Y-%m-%d') bucket, "
            + "</when>"
            + "<otherwise>"
            + "DATE_FORMAT(create_time, '%Y-%m-%d') bucket, "
            + "</otherwise>"
            + "</choose>"
            + "COUNT(*) total, "
            + "COALESCE(SUM(status='SUCCESS'),0) success, "
            + "COALESCE(SUM(status='FAILED'),0) failed "
            + "FROM pipeline_execution "
            + "WHERE create_time &gt;= #{from} AND create_time &lt; #{to} "
            + "<if test='pipelineId != null'> AND pipeline_id = #{pipelineId}</if>"
            + "<if test='envCode != null'> AND env_code = #{envCode}</if>"
            + " GROUP BY bucket ORDER BY bucket"
            + "</script>")
    List<Map<String, Object>> successTrend(@Param("from") LocalDateTime from,
                                           @Param("to") LocalDateTime to,
                                           @Param("pipelineId") Long pipelineId,
                                           @Param("envCode") String envCode,
                                           @Param("granularity") String granularity);

    /**
     * 区间内耗时列表（用于 p95 与耗时分布，在服务层分桶）。
     */
    @Select("<script>"
            + "SELECT duration_ms FROM pipeline_execution "
            + "WHERE create_time &gt;= #{from} AND create_time &lt; #{to} "
            + "AND duration_ms IS NOT NULL "
            + "<if test='pipelineId != null'> AND pipeline_id = #{pipelineId}</if>"
            + "<if test='envCode != null'> AND env_code = #{envCode}</if>"
            + "</script>")
    List<Long> listDurations(@Param("from") LocalDateTime from,
                             @Param("to") LocalDateTime to,
                             @Param("pipelineId") Long pipelineId,
                             @Param("envCode") String envCode);
}
