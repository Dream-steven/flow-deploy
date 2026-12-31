package com.demo.cicd.api.controller;

import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.common.util.TimeUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 平台自身健康检查端点：无认证，供服务运行视图采集、负载均衡探活等使用。
 */
@RestController
@RequestMapping("/api/v1/health")
public class HealthController {

    @GetMapping
    public ApiResponse<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("status", "UP");
        data.put("service", "cicd-api");
        data.put("time", TimeUtils.now().toString());
        return ApiResponse.ok(data);
    }
}
