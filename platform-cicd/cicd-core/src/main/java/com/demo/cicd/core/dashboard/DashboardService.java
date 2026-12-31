package com.demo.cicd.core.dashboard;

import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import com.demo.cicd.dao.mapper.PipelineStageLogMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 四个聚合查询与口径常量。成功率 = success/(success+failed)，不含取消。
 */
@Service
public class DashboardService {

    private final PipelineExecutionMapper executionMapper;
    private final PipelineStageLogMapper stageLogMapper;

    public DashboardService(PipelineExecutionMapper executionMapper,
                            PipelineStageLogMapper stageLogMapper) {
        this.executionMapper = executionMapper;
        this.stageLogMapper = stageLogMapper;
    }

    public Map<String, Object> summary(LocalDate from, LocalDate to, Long pipelineId, String envCode) {
        validateRange(from, to);
        LocalDateTime f = from.atStartOfDay();
        LocalDateTime t = to.atTime(LocalTime.MAX);
        Map<String, Object> raw = executionMapper.summary(f, t, pipelineId, envCode);

        long success = toLong(raw.get("success"));
        long failed = toLong(raw.get("failed"));
        long total = toLong(raw.get("total"));
        double rate = (success + failed) == 0 ? 0 : (double) success / (success + failed);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("totalExecutions", total);
        result.put("successCount", success);
        result.put("failedCount", failed);
        result.put("canceledCount", toLong(raw.get("canceled")));
        result.put("successRate", round4(rate));
        result.put("avgDurationMs", toLong(raw.get("avgDurationMs")));
        result.put("p95DurationMs", p95(f, t, pipelineId, envCode));
        result.put("waitingApprovalCount", toLong(raw.get("waitingApproval")));
        result.put("needManualCount", toLong(raw.get("needManual")));
        return result;
    }

    public List<Map<String, Object>> successTrend(LocalDate from, LocalDate to,
                                                  Long pipelineId, String envCode, String granularity) {
        validateRange(from, to);
        List<Map<String, Object>> rows = executionMapper.successTrend(
                from.atStartOfDay(), to.atTime(LocalTime.MAX), pipelineId, envCode, granularity);
        List<Map<String, Object>> points = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            long success = toLong(row.get("success"));
            long failed = toLong(row.get("failed"));
            double rate = (success + failed) == 0 ? 0 : (double) success / (success + failed);
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("bucket", row.get("bucket"));
            p.put("total", toLong(row.get("total")));
            p.put("success", success);
            p.put("failed", failed);
            p.put("successRate", round4(rate));
            points.add(p);
        }
        return points;
    }

    public List<Map<String, Object>> durationDistribution(LocalDate from, LocalDate to,
                                                          Long pipelineId, String envCode, String dimension) {
        validateRange(from, to);
        if (dimension != null && !List.of("PIPELINE", "ENV", "STAGE").contains(dimension)) {
            throw new BizException(ErrorCode.DASH_8002);
        }
        List<Long> durations = executionMapper.listDurations(
                from.atStartOfDay(), to.atTime(LocalTime.MAX), pipelineId, envCode);
        Map<String, Long> buckets = new LinkedHashMap<>();
        buckets.put("0-5min", 0L);
        buckets.put("5-10min", 0L);
        buckets.put("10-30min", 0L);
        buckets.put("30-60min", 0L);
        buckets.put("60min+", 0L);
        for (Long d : durations) {
            long min = d / 60000;
            if (min < 5) {
                buckets.merge("0-5min", 1L, Long::sum);
            } else if (min < 10) {
                buckets.merge("5-10min", 1L, Long::sum);
            } else if (min < 30) {
                buckets.merge("10-30min", 1L, Long::sum);
            } else if (min < 60) {
                buckets.merge("30-60min", 1L, Long::sum);
            } else {
                buckets.merge("60min+", 1L, Long::sum);
            }
        }
        List<Map<String, Object>> bucketsList = new ArrayList<>();
        buckets.forEach((label, count) -> bucketsList.add(Map.of("label", label, "count", count)));
        Map<String, Object> series = new LinkedHashMap<>();
        series.put("name", "耗时分布");
        series.put("buckets", bucketsList);
        return List.of(series);
    }

    public List<Map<String, Object>> stageFailure(LocalDate from, LocalDate to, Long pipelineId, String envCode) {
        validateRange(from, to);
        List<Map<String, Object>> rows = stageLogMapper.stageFailureStats(
                from.atStartOfDay(), to.atTime(LocalTime.MAX), pipelineId, envCode);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            long failed = toLong(row.get("failedCount"));
            long total = toLong(row.get("totalCount"));
            double rate = total == 0 ? 0 : (double) failed / total;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("stageCode", row.get("stage_code"));
            item.put("stageName", row.get("stage_name"));
            item.put("failedCount", failed);
            item.put("failureRate", round4(rate));
            items.add(item);
        }
        return items;
    }

    private long p95(LocalDateTime f, LocalDateTime t, Long pipelineId, String envCode) {
        List<Long> durations = new ArrayList<>(executionMapper.listDurations(f, t, pipelineId, envCode));
        if (durations.isEmpty()) {
            return 0;
        }
        Collections.sort(durations);
        int idx = (int) Math.ceil(0.95 * durations.size()) - 1;
        return durations.get(Math.max(0, idx));
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || from.isAfter(to)) {
            throw new BizException(ErrorCode.DASH_8001);
        }
        if (from.plusDays(90).isBefore(to)) {
            throw new BizException(ErrorCode.DASH_8001);
        }
    }

    private long toLong(Object o) {
        if (o == null) {
            return 0L;
        }
        return ((Number) o).longValue();
    }

    /** 比率统一为 0-1 小数（前端 formatPercent 负责 ×100），保留 4 位小数 */
    private static double round4(double v) {
        return Math.round(v * 10000.0) / 10000.0;
    }
}
