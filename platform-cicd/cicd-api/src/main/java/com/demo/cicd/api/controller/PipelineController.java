package com.demo.cicd.api.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.api.security.SecurityUtils;
import com.demo.cicd.common.constant.StageCode;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.cache.CacheService;
import com.demo.cicd.core.definition.PipelineService;
import com.demo.cicd.core.definition.StageSchemaProvider;
import com.demo.cicd.core.definition.model.StageDefinition;
import com.demo.cicd.dao.entity.PipelineDefinition;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.SysUser;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import com.demo.cicd.dao.mapper.SysUserMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 流水线定义。
 */
@RestController
@RequestMapping("/api/v1/pipelines")
public class PipelineController {

    private final PipelineService pipelineService;
    private final StageSchemaProvider stageSchemaProvider;
    private final SysUserMapper userMapper;
    private final PipelineExecutionMapper executionMapper;
    private final CacheService cacheService;

    public PipelineController(PipelineService pipelineService,
                              StageSchemaProvider stageSchemaProvider,
                              SysUserMapper userMapper,
                              PipelineExecutionMapper executionMapper,
                              CacheService cacheService) {
        this.pipelineService = pipelineService;
        this.stageSchemaProvider = stageSchemaProvider;
        this.userMapper = userMapper;
        this.executionMapper = executionMapper;
        this.cacheService = cacheService;
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> list(@RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "20") int size,
                                                             @RequestParam(required = false) String keyword,
                                                             @RequestParam(required = false) Integer status,
                                                             @RequestParam(required = false) Long ownerId) {
        var user = SecurityUtils.current();
        String cacheKey = "pipe:list:" + user.id() + ":" + page + ":" + size + ":" + s(keyword) + ":" + s(status) + ":" + s(ownerId);
        PageResult<Map<String, Object>> cached = cacheService.get(cacheKey,
                new TypeReference<PageResult<Map<String, Object>>>() {
                });
        if (cached != null) {
            return ApiResponse.ok(cached);
        }
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setSize(size);
        PageResult<PipelineDefinition> result = pipelineService.list(q, keyword, status, ownerId, user.roleCode(), user.id());
        List<Map<String, Object>> list = result.getList().stream().map(this::listItem).toList();
        PageResult<Map<String, Object>> mapped = new PageResult<>(list, result.getTotal(), page, size, result.isHasNext());
        cacheService.set(cacheKey, mapped, Duration.ofSeconds(10));
        return ApiResponse.ok(mapped);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        var user = SecurityUtils.current();
        PipelineDefinition def = buildEntity(body);
        def.setOwnerId(user.id());
        PipelineDefinition saved = pipelineService.create(def, user.id());
        cacheService.evictByPrefix("pipe:");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", saved.getId());
        data.put("pipelineKey", saved.getPipelineKey());
        return ApiResponse.ok(data);
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> get(@PathVariable Long id) {
        var user = SecurityUtils.current();
        PipelineDefinition def = pipelineService.get(id, user.roleCode(), user.id());
        return ApiResponse.ok(detail(def));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        var user = SecurityUtils.current();
        PipelineDefinition def = buildEntity(body);
        PipelineDefinition saved = pipelineService.update(id, def, user.id(), user.roleCode());
        cacheService.evictByPrefix("pipe:");
        return ApiResponse.ok(detail(saved));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Void> changeStatus(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        var user = SecurityUtils.current();
        pipelineService.changeStatus(id, body.get("status"), user.id(), user.roleCode());
        cacheService.evictByPrefix("pipe:");
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        var user = SecurityUtils.current();
        pipelineService.delete(id, user.id());
        cacheService.evictByPrefix("pipe:");
        return ApiResponse.ok();
    }

    @GetMapping("/{id}/stage-schema")
    public ApiResponse<List<Map<String, Object>>> stageSchema(@PathVariable Long id,
                                                              @RequestParam(required = false) String stageCode) {
        if (stageCode != null && !stageCode.isBlank()) {
            StageCode code = StageCode.of(stageCode);
            if (code == null) {
                return ApiResponse.ok(List.of());
            }
            return ApiResponse.ok(List.of(stageSchemaProvider.schema(code)));
        }
        return ApiResponse.ok(stageSchemaProvider.all());
    }

    @PostMapping("/{id}/variables/preview")
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Map<String, Object>> preview(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        var user = SecurityUtils.current();
        PipelineDefinition def = pipelineService.get(id, user.roleCode(), user.id());
        Map<String, String> merged = new LinkedHashMap<>();
        List<Map<String, Object>> resolved = new ArrayList<>();
        // 流水线级
        PipelineService.parsePipelineVars(def.getPipelineVars()).forEach(v ->
                merged.put(v.getKey(), v.getValue()));
        // 执行级覆盖
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> execVars = (List<Map<String, Object>>) body.getOrDefault("execVars", List.of());
        for (Map<String, Object> ev : execVars) {
            merged.put((String) ev.get("key"), (String) ev.get("value"));
        }
        merged.forEach((k, v) -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", k);
            item.put("valueMasked", v);
            item.put("source", "PIPELINE");
            resolved.add(item);
        });
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("resolved", resolved);
        data.put("warnings", List.of());
        return ApiResponse.ok(data);
    }

    // ---------- 组装 ----------

    private static String s(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private PipelineDefinition buildEntity(Map<String, Object> body) {
        PipelineDefinition def = new PipelineDefinition();
        def.setPipelineKey((String) body.get("pipelineKey"));
        def.setName((String) body.get("name"));
        def.setDescription((String) body.getOrDefault("description", ""));
        def.setRepoType((String) body.get("repoType"));
        def.setRepoUrl((String) body.get("repoUrl"));
        def.setDefaultBranch((String) body.getOrDefault("defaultBranch", "main"));
        def.setCredentialRef((String) body.get("credentialRef"));
        Object stageConfig = body.get("stageConfig");
        def.setStageConfig(stageConfig == null ? null : JsonUtils.toJson(stageConfig));
        def.setPipelineVars(body.get("pipelineVars") == null ? null : JsonUtils.toJson(body.get("pipelineVars")));
        def.setNotifyConfig(body.get("notifyConfig") == null ? null : JsonUtils.toJson(body.get("notifyConfig")));
        def.setTriggerConfig(body.get("triggerConfig") == null ? "{}" : JsonUtils.toJson(body.get("triggerConfig")));
        return def;
    }

    private Map<String, Object> listItem(PipelineDefinition def) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", def.getId());
        m.put("pipelineKey", def.getPipelineKey());
        m.put("name", def.getName());
        m.put("repoType", def.getRepoType());
        m.put("repoUrl", def.getRepoUrl());
        m.put("defaultBranch", def.getDefaultBranch());
        m.put("ownerId", def.getOwnerId());
        m.put("ownerName", ownerName(def.getOwnerId()));
        m.put("status", def.getStatus());
        m.put("stageSummary", stageSummary(def.getStageConfig()));
        m.put("lastExecution", lastExecution(def.getId()));
        m.put("createTime", TimeUtils.iso(def.getCreateTime()));
        return m;
    }

    private Map<String, Object> detail(PipelineDefinition def) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", def.getId());
        m.put("pipelineKey", def.getPipelineKey());
        m.put("name", def.getName());
        m.put("description", def.getDescription());
        m.put("repoType", def.getRepoType());
        m.put("repoUrl", def.getRepoUrl());
        m.put("defaultBranch", def.getDefaultBranch());
        m.put("credentialRef", def.getCredentialRef());
        m.put("stageConfig", def.getStageConfig() == null ? Map.of() : JsonUtils.fromJson(def.getStageConfig(), Map.class));
        m.put("pipelineVars", def.getPipelineVars() == null ? List.of() : JsonUtils.fromJson(def.getPipelineVars(), List.class));
        m.put("notifyConfig", def.getNotifyConfig() == null ? null : JsonUtils.fromJson(def.getNotifyConfig(), Map.class));
        m.put("triggerConfig", def.getTriggerConfig() == null ? null : JsonUtils.fromJson(def.getTriggerConfig(), Map.class));
        m.put("ownerId", def.getOwnerId());
        m.put("ownerName", ownerName(def.getOwnerId()));
        m.put("status", def.getStatus());
        m.put("createTime", TimeUtils.iso(def.getCreateTime()));
        m.put("updateTime", TimeUtils.iso(def.getUpdateTime()));
        return m;
    }

    private List<Map<String, Object>> stageSummary(String stageConfigJson) {
        if (stageConfigJson == null) {
            return List.of();
        }
        Map<String, StageDefinition> config = PipelineService.parseStageConfig(stageConfigJson);
        List<Map<String, Object>> list = new ArrayList<>();
        for (StageCode code : StageCode.values()) {
            StageDefinition def = config.get(code.name());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("stageCode", code.name());
            item.put("enabled", def == null || def.isEnabled());
            list.add(item);
        }
        return list;
    }

    private String ownerName(Long ownerId) {
        if (ownerId == null) {
            return null;
        }
        SysUser u = userMapper.selectById(ownerId);
        return u == null ? null : u.getDisplayName();
    }

    private Map<String, Object> lastExecution(Long pipelineId) {
        PipelineExecution exe = executionMapper.selectOne(Wrappers.<PipelineExecution>lambdaQuery()
                .eq(PipelineExecution::getPipelineId, pipelineId)
                .orderByDesc(PipelineExecution::getCreateTime)
                .last("LIMIT 1"));
        if (exe == null) {
            return null;
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", exe.getId());
        m.put("status", exe.getStatus());
        m.put("createTime", TimeUtils.iso(exe.getCreateTime()));
        return m;
    }
}
