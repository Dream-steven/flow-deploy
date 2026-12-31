package com.demo.cicd.api.controller;

import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.api.security.SecurityUtils;
import com.demo.cicd.core.cache.CacheService;
import com.demo.cicd.core.config.ConfigService;
import com.demo.cicd.dao.entity.SysConfig;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 平台配置。
 */
@RestController
@RequestMapping("/api/v1/configs")
@PreAuthorize("hasRole('ADMIN')")
public class ConfigController {

    private final ConfigService configService;
    private final CacheService cacheService;

    public ConfigController(ConfigService configService, CacheService cacheService) {
        this.configService = configService;
        this.cacheService = cacheService;
    }

    @GetMapping
    public ApiResponse<List<Map<String, Object>>> list(@RequestParam(required = false) String keyword) {
        String cacheKey = "cfg:list:" + (keyword == null ? "" : keyword);
        List<Map<String, Object>> cached = cacheService.get(cacheKey, new TypeReference<List<Map<String, Object>>>() {
        });
        if (cached != null) {
            return ApiResponse.ok(cached);
        }
        List<Map<String, Object>> list = configService.list(keyword).stream().map(this::item).toList();
        cacheService.set(cacheKey, list, Duration.ofSeconds(60));
        return ApiResponse.ok(list);
    }

    @PutMapping("/{configKey}")
    public ApiResponse<Map<String, Object>> update(@PathVariable String configKey,
                                                   @RequestBody Map<String, String> body) {
        SysConfig cfg = configService.update(configKey, body.get("configValue"), SecurityUtils.current().id());
        cacheService.evictByPrefix("cfg:");
        return ApiResponse.ok(item(cfg));
    }

    private Map<String, Object> item(SysConfig c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("configKey", c.getConfigKey());
        m.put("configValue", c.getConfigValue());
        m.put("valueType", c.getValueType());
        m.put("description", c.getDescription());
        m.put("editable", c.getEditable());
        m.put("updateTime", c.getUpdateTime());
        return m;
    }
}
