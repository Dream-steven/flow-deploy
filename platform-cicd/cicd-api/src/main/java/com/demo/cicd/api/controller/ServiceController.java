package com.demo.cicd.api.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.api.security.SecurityUtils;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.core.cache.CacheService;
import com.demo.cicd.core.service.ServiceInstanceService;
import com.demo.cicd.core.service.ServiceLogService;
import com.demo.cicd.core.service.ServiceOperationService;
import com.demo.cicd.core.service.ServiceStatusHistoryService;
import com.demo.cicd.dao.entity.ServiceInstance;
import com.demo.cicd.dao.entity.ServiceOperationLog;
import com.demo.cicd.dao.entity.ServiceStatusSnapshot;
import com.demo.cicd.dao.mapper.ServiceOperationLogMapper;
import com.demo.cicd.dao.mapper.ServiceStatusSnapshotMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 服务台账对外接口（前缀 /api/v1/service）。
 */
@RestController
@RequestMapping("/api/v1/service")
public class ServiceController {

    private final ServiceInstanceService instanceService;
    private final ServiceStatusHistoryService historyService;
    private final ServiceOperationService operationService;
    private final ServiceLogService logService;
    private final ServiceStatusSnapshotMapper snapshotMapper;
    private final ServiceOperationLogMapper opLogMapper;
    private final CacheService cacheService;

    public ServiceController(ServiceInstanceService instanceService,
                             ServiceStatusHistoryService historyService,
                             ServiceOperationService operationService,
                             ServiceLogService logService,
                             ServiceStatusSnapshotMapper snapshotMapper,
                             ServiceOperationLogMapper opLogMapper,
                             CacheService cacheService) {
        this.instanceService = instanceService;
        this.historyService = historyService;
        this.operationService = operationService;
        this.logService = logService;
        this.snapshotMapper = snapshotMapper;
        this.opLogMapper = opLogMapper;
        this.cacheService = cacheService;
    }

    @GetMapping("/instances")
    public ApiResponse<PageResult<Map<String, Object>>> list(@RequestParam(required = false) String env,
                                                             @RequestParam(required = false) String status,
                                                             @RequestParam(required = false) String keyword,
                                                             @RequestParam(defaultValue = "1") Integer page,
                                                             @RequestParam(defaultValue = "20") Integer size) {
        String cacheKey = "svc:list:" + s(env) + ":" + s(status) + ":" + s(keyword) + ":" + page + ":" + size;
        PageResult<Map<String, Object>> cached = cacheService.get(cacheKey,
                new TypeReference<PageResult<Map<String, Object>>>() {
                });
        if (cached != null) {
            return ApiResponse.ok(cached);
        }
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setSize(size);
        PageResult<ServiceInstance> result = instanceService.list(q, env, parseStatuses(status), keyword, 1);
        // 列表页重启次数来自最新快照：只取每服务最新一条，避免整表扫描
        List<ServiceInstance> records = result.getList();
        Map<Long, Integer> restartMap = new HashMap<>();
        if (!records.isEmpty()) {
            List<Long> ids = records.stream().map(ServiceInstance::getId).toList();
            for (ServiceStatusSnapshot snap : snapshotMapper.selectLatestByServiceIds(ids)) {
                restartMap.put(snap.getServiceId(), snap.getRestartCount() == null ? 0 : snap.getRestartCount());
            }
        }
        final Map<Long, Integer> restart = restartMap;
        PageResult<Map<String, Object>> mapped = result.map(s -> {
            Map<String, Object> m = item(s);
            m.put("restartCount", restart.getOrDefault(s.getId(), 0));
            return m;
        });
        cacheService.set(cacheKey, mapped, Duration.ofSeconds(5));
        return ApiResponse.ok(mapped);
    }

    @GetMapping("/instances/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        String cacheKey = "svc:detail:" + id;
        Map<String, Object> cached = cacheService.get(cacheKey, new TypeReference<Map<String, Object>>() {
        });
        if (cached != null) {
            return ApiResponse.ok(cached);
        }
        ServiceInstance s = instanceService.get(id);
        Map<String, Object> m = item(s);
        ServiceStatusSnapshot latest = snapshotMapper.selectOne(
                Wrappers.<ServiceStatusSnapshot>lambdaQuery()
                        .eq(ServiceStatusSnapshot::getServiceId, id)
                        .orderByDesc(ServiceStatusSnapshot::getId)
                        .last("LIMIT 1"));
        if (latest != null) {
            m.put("lastSnapshot", Map.of(
                    "status", latest.getStatus(),
                    "image", latest.getImage() == null ? "" : latest.getImage(),
                    "startedAt", latest.getStartedAt() == null ? "" : latest.getStartedAt(),
                    "restartCount", latest.getRestartCount() == null ? 0 : latest.getRestartCount(),
                    "healthCode", latest.getHealthCode() == null ? "" : latest.getHealthCode(),
                    "collectedAt", latest.getCollectedAt() == null ? "" : latest.getCollectedAt()));
        }
        m.put("availableOperations", operationService.availableOperations(id));
        cacheService.set(cacheKey, m, Duration.ofSeconds(5));
        return ApiResponse.ok(m);
    }

    @GetMapping("/instances/{id}/status")
    public ApiResponse<List<Map<String, Object>>> statusHistory(
            @PathVariable Long id,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to,
            @RequestParam(defaultValue = "auto") String interval) {
        instanceService.get(id);
        return ApiResponse.ok(historyService.history(id, from, to, interval));
    }

    @PostMapping("/instances")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        ServiceInstance req = new ServiceInstance();
        req.setServiceCode((String) body.get("serviceCode"));
        req.setServiceName((String) body.get("serviceName"));
        req.setEnvCode((String) body.get("envCode"));
        req.setDeployType(body.get("deployType") == null ? 2 : ((Number) body.get("deployType")).intValue());
        req.setTargetHost((String) body.get("targetHost"));
        req.setTargetRef((String) body.get("targetRef"));
        req.setContainerName((String) body.get("containerName"));
        req.setHealthUrl((String) body.get("healthUrl"));
        req.setWorkerTag((String) body.get("workerTag"));
        req.setOwner((String) body.get("owner"));
        req.setProjectName((String) body.get("projectName"));
        req.setNotifyConfig((String) body.get("notifyConfig"));
        req.setRemark((String) body.get("remark"));
        ServiceInstance created = instanceService.create(req, null);
        cacheService.evictByPrefix("svc:");
        return ApiResponse.ok(item(created));
    }

    @PutMapping("/instances/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        ServiceInstance req = new ServiceInstance();
        req.setServiceName((String) body.get("serviceName"));
        req.setTargetHost((String) body.get("targetHost"));
        req.setTargetRef((String) body.get("targetRef"));
        req.setContainerName((String) body.get("containerName"));
        req.setHealthUrl((String) body.get("healthUrl"));
        req.setWorkerTag((String) body.get("workerTag"));
        req.setDeployType(body.get("deployType") == null ? null : ((Number) body.get("deployType")).intValue());
        req.setOwner((String) body.get("owner"));
        req.setNotifyConfig((String) body.get("notifyConfig"));
        req.setProjectName((String) body.get("projectName"));
        req.setRemark((String) body.get("remark"));
        Map<String, Object> updated = item(instanceService.update(id, req, null));
        cacheService.evictByPrefix("svc:");
        return ApiResponse.ok(updated);
    }

    @DeleteMapping("/instances/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> disable(@PathVariable Long id) {
        instanceService.disable(id, null);
        cacheService.evictByPrefix("svc:");
        return ApiResponse.ok(null);
    }

    @PostMapping("/instances/{id}/ops")
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Map<String, Object>> ops(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        String operation = (String) body.get("operation");
        String reason = (String) body.get("reason");
        String requestId = (String) body.get("requestId");
        Long operatorId = SecurityUtils.current() == null ? null : SecurityUtils.current().id();
        ServiceOperationLog record = operationService.submit(id, operation, reason, operatorId, requestId);
        return ApiResponse.ok(Map.of(
                "id", record.getId(),
                "requestId", record.getRequestId(),
                "operation", record.getOperation(),
                "result", record.getResult(),
                "createTime", record.getCreateTime() == null ? "" : record.getCreateTime()));
    }

    @GetMapping("/instances/{id}/operations")
    public ApiResponse<List<Map<String, Object>>> operations(@PathVariable Long id) {
        instanceService.get(id);
        List<ServiceOperationLog> list = opLogMapper.selectList(
                Wrappers.<ServiceOperationLog>lambdaQuery()
                        .eq(ServiceOperationLog::getServiceId, id)
                        .orderByDesc(ServiceOperationLog::getCreateTime));
        return ApiResponse.ok(list.stream().map(o -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("operation", o.getOperation());
            m.put("reason", o.getReason());
            m.put("result", o.getResult());
            m.put("message", o.getMessage());
            m.put("requestId", o.getRequestId());
            m.put("createTime", o.getCreateTime());
            m.put("finishTime", o.getFinishTime());
            return m;
        }).toList());
    }

    @PostMapping("/instances/{id}/logs/session")
    public ApiResponse<Map<String, Object>> createLogSession(@PathVariable Long id, @RequestBody(required = false) Map<String, Object> body) {
        instanceService.get(id);
        Integer lines = body == null || body.get("lines") == null ? null : ((Number) body.get("lines")).intValue();
        Long owner = SecurityUtils.current() == null ? null : SecurityUtils.current().id();
        return ApiResponse.ok(logService.createSession(id, lines, owner));
    }

    @DeleteMapping("/logs/session/{sessionId}")
    public ApiResponse<Void> closeLogSession(@PathVariable String sessionId) {
        logService.closeSession(sessionId);
        return ApiResponse.ok(null);
    }

    /** 状态筛选支持逗号分隔多值（如 2,3,6），空返回 null 表示不过滤。 */
    private List<Integer> parseStatuses(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        return Arrays.stream(status.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .map(Integer::parseInt)
                .toList();
    }

    /** 缓存 key 片段：null 归一为空串，避免 key 里出现 "null"。 */
    private String s(String v) {
        return v == null ? "" : v;
    }

    private Map<String, Object> item(ServiceInstance s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", s.getId());
        m.put("serviceCode", s.getServiceCode());
        m.put("serviceName", s.getServiceName());
        m.put("envCode", s.getEnvCode());
        m.put("projectName", s.getProjectName());
        m.put("deployType", s.getDeployType());
        m.put("targetHost", s.getTargetHost());
        m.put("targetRef", s.getTargetRef());
        m.put("containerName", s.getContainerName());
        m.put("healthUrl", s.getHealthUrl());
        m.put("currentImage", s.getCurrentImage());
        m.put("workerTag", s.getWorkerTag());
        m.put("pipelineId", s.getPipelineId());
        m.put("owner", s.getOwner());
        m.put("createBy", s.getCreateBy());
        m.put("currentStatus", s.getCurrentStatus());
        m.put("lastReportTime", s.getLastReportTime());
        m.put("lastChangeTime", s.getLastChangeTime());
        m.put("enabled", s.getEnabled());
        m.put("remark", s.getRemark());
        return m;
    }
}
