package com.demo.cicd.api.controller;

import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.core.cache.CacheService;
import com.demo.cicd.core.dashboard.DashboardService;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 统计看板。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {
    };

    private final DashboardService dashboardService;
    private final CacheService cacheService;

    public DashboardController(DashboardService dashboardService, CacheService cacheService) {
        this.dashboardService = dashboardService;
        this.cacheService = cacheService;
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary(@RequestParam(required = false) Long pipelineId,
                                                    @RequestParam(required = false) String envCode,
                                                    @RequestParam String from,
                                                    @RequestParam String to) {
        String key = "dash:summary:" + n(pipelineId) + ":" + n(envCode) + ":" + from + ":" + to;
        return ApiResponse.ok(cacheService.getOrCompute(key, MAP_TYPE, Duration.ofSeconds(15),
                () -> dashboardService.summary(parse(from), parse(to), pipelineId, envCode)));
    }

    @GetMapping("/success-trend")
    public ApiResponse<Map<String, Object>> successTrend(@RequestParam(required = false) Long pipelineId,
                                                         @RequestParam(required = false) String envCode,
                                                         @RequestParam String from,
                                                         @RequestParam String to,
                                                         @RequestParam(defaultValue = "DAY") String granularity) {
        String key = "dash:trend:" + n(pipelineId) + ":" + n(envCode) + ":" + from + ":" + to + ":" + granularity;
        Map<String, Object> data = cacheService.getOrCompute(key, MAP_TYPE, Duration.ofSeconds(15), () -> {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("points", dashboardService.successTrend(parse(from), parse(to), pipelineId, envCode, granularity));
            return d;
        });
        return ApiResponse.ok(data);
    }

    @GetMapping("/duration-distribution")
    public ApiResponse<Map<String, Object>> durationDistribution(@RequestParam(required = false) Long pipelineId,
                                                                 @RequestParam(required = false) String envCode,
                                                                 @RequestParam String from,
                                                                 @RequestParam String to,
                                                                 @RequestParam String dimension) {
        String key = "dash:duration:" + n(pipelineId) + ":" + n(envCode) + ":" + from + ":" + to + ":" + dimension;
        Map<String, Object> data = cacheService.getOrCompute(key, MAP_TYPE, Duration.ofSeconds(15), () -> {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("series", dashboardService.durationDistribution(parse(from), parse(to), pipelineId, envCode, dimension));
            return d;
        });
        return ApiResponse.ok(data);
    }

    @GetMapping("/stage-failure")
    public ApiResponse<Map<String, Object>> stageFailure(@RequestParam(required = false) Long pipelineId,
                                                         @RequestParam(required = false) String envCode,
                                                         @RequestParam String from,
                                                         @RequestParam String to) {
        String key = "dash:failure:" + n(pipelineId) + ":" + n(envCode) + ":" + from + ":" + to;
        Map<String, Object> data = cacheService.getOrCompute(key, MAP_TYPE, Duration.ofSeconds(15), () -> {
            Map<String, Object> d = new LinkedHashMap<>();
            d.put("items", dashboardService.stageFailure(parse(from), parse(to), pipelineId, envCode));
            return d;
        });
        return ApiResponse.ok(data);
    }

    private static String n(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private LocalDate parse(String s) {
        try {
            return LocalDate.parse(s);
        } catch (Exception e) {
            throw new BizException(ErrorCode.DASH_8001);
        }
    }
}
