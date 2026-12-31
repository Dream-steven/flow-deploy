package com.demo.cicd.api.controller;

import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.core.cache.CacheService;
import com.demo.cicd.core.env.EnvService;
import com.demo.cicd.dao.entity.PipelineEnv;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 环境字典。
 */
@RestController
@RequestMapping("/api/v1/envs")
public class EnvController {

    private final EnvService envService;
    private final CacheService cacheService;

    public EnvController(EnvService envService, CacheService cacheService) {
        this.envService = envService;
        this.cacheService = cacheService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(@RequestParam(required = false) Boolean enabled) {
        String cacheKey = "env:list:" + (enabled == null ? "all" : enabled);
        List<Map<String, Object>> cached = cacheService.get(cacheKey, new TypeReference<List<Map<String, Object>>>() {
        });
        if (cached != null) {
            return ApiResponse.ok(cached);
        }
        List<Map<String, Object>> list = envService.list(enabled).stream().map(this::item).toList();
        cacheService.set(cacheKey, list, Duration.ofSeconds(60));
        return ApiResponse.ok(list);
    }

    @PatchMapping("/{envCode}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> update(@PathVariable String envCode, @RequestBody Map<String, Object> body) {
        PipelineEnv req = new PipelineEnv();
        if (body.get("envName") != null) {
            req.setEnvName((String) body.get("envName"));
        }
        if (body.get("isProduction") != null) {
            req.setIsProduction(((Number) body.get("isProduction")).intValue());
        }
        if (body.get("deployMode") != null) {
            req.setDeployMode((String) body.get("deployMode"));
        }
        if (body.get("sortNo") != null) {
            req.setSortNo(((Number) body.get("sortNo")).intValue());
        }
        if (body.get("enabled") != null) {
            req.setEnabled(((Number) body.get("enabled")).intValue());
        }
        if (body.get("remark") != null) {
            req.setRemark((String) body.get("remark"));
        }
        Map<String, Object> updated = item(envService.update(envCode, req));
        cacheService.evictByPrefix("env:");
        return ApiResponse.ok(updated);
    }

    private Map<String, Object> item(PipelineEnv e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("envCode", e.getEnvCode());
        m.put("envName", e.getEnvName());
        m.put("isProduction", e.getIsProduction());
        m.put("deployMode", e.getDeployMode());
        m.put("sortNo", e.getSortNo());
        m.put("enabled", e.getEnabled());
        m.put("remark", e.getRemark());
        return m;
    }
}
