package com.demo.cicd.api.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.api.log.LogShardReader;
import com.demo.cicd.api.security.SecurityUtils;
import com.demo.cicd.common.constant.ExecType;
import com.demo.cicd.common.constant.TriggerType;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.cache.CacheService;
import com.demo.cicd.core.execution.CreateExecutionCommand;
import com.demo.cicd.core.execution.ExecutionService;
import com.demo.cicd.core.definition.model.ExecVariable;
import com.demo.cicd.core.release.ReleaseService;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.PipelineRelease;
import com.demo.cicd.dao.entity.PipelineStageLog;
import com.demo.cicd.dao.entity.SysUser;
import com.demo.cicd.dao.mapper.PipelineStageLogMapper;
import com.demo.cicd.dao.mapper.SysUserMapper;
import com.fasterxml.jackson.core.type.TypeReference;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 执行记录。
 */
@RestController
@RequestMapping("/api/v1")
public class ExecutionController {

    private final ExecutionService executionService;
    private final ReleaseService releaseService;
    private final SysUserMapper userMapper;
    private final PipelineStageLogMapper stageLogMapper;
    private final LogShardReader logShardReader;
    private final CacheService cacheService;

    public ExecutionController(ExecutionService executionService, ReleaseService releaseService,
                               SysUserMapper userMapper, PipelineStageLogMapper stageLogMapper,
                               LogShardReader logShardReader, CacheService cacheService) {
        this.executionService = executionService;
        this.releaseService = releaseService;
        this.userMapper = userMapper;
        this.stageLogMapper = stageLogMapper;
        this.logShardReader = logShardReader;
        this.cacheService = cacheService;
    }

    @PostMapping("/pipelines/{id}/executions")
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Map<String, Object>> create(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        var user = SecurityUtils.current();
        CreateExecutionCommand cmd = new CreateExecutionCommand();
        cmd.setEnvCode((String) body.get("envCode"));
        cmd.setRefType((String) body.get("refType"));
        cmd.setRefValue((String) body.get("refValue"));
        cmd.setVersion((String) body.get("version"));
        cmd.setExistingImage((String) body.get("existingImage"));
        cmd.setRemark((String) body.get("remark"));
        cmd.setExecVars(parseExecVars(body.get("execVars")));

        PipelineExecution exe = executionService.create(id, cmd, TriggerType.MANUAL, user.id(), user.roleCode(), user.id());
        cacheService.evictByPrefix("exec:");

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("executionId", exe.getId());
        data.put("buildNo", exe.getBuildNo());
        data.put("status", exe.getStatus());
        data.put("stageList", executionService.stages(exe.getId(), user.roleCode(), user.id())
                .stream().map(s -> Map.of("stageCode", s.getStageCode(), "seq", s.getSeq(), "status", s.getStatus()))
                .toList());
        return ApiResponse.ok(data);
    }

    @GetMapping("/executions")
    public ApiResponse<PageResult<Map<String, Object>>> list(@RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "20") int size,
                                                             @RequestParam(required = false) Long pipelineId,
                                                             @RequestParam(required = false) String pipelineKey,
                                                             @RequestParam(required = false) String envCode,
                                                             @RequestParam(required = false) String status,
                                                             @RequestParam(required = false) String execType,
                                                             @RequestParam(required = false) String triggerType,
                                                             @RequestParam(required = false) Long triggeredBy,
                                                             @RequestParam(required = false) String from,
                                                             @RequestParam(required = false) String to) {
        var user = SecurityUtils.current();
        String cacheKey = "exec:list:" + user.id() + ":" + page + ":" + size + ":" + s(pipelineId) + ":" + s(pipelineKey)
                + ":" + s(envCode) + ":" + s(status) + ":" + s(execType) + ":" + s(triggerType) + ":" + s(triggeredBy)
                + ":" + s(from) + ":" + s(to);
        PageResult<Map<String, Object>> cached = cacheService.get(cacheKey,
                new TypeReference<PageResult<Map<String, Object>>>() {
                });
        if (cached != null) {
            return ApiResponse.ok(cached);
        }
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setSize(size);
        PageResult<PipelineExecution> result = executionService.list(q, pipelineId, pipelineKey, envCode, status,
                execType, triggerType, triggeredBy, from, to, user.roleCode(), user.id());
        List<Map<String, Object>> list = result.getList().stream().map(this::listItem).toList();
        PageResult<Map<String, Object>> mapped = new PageResult<>(list, result.getTotal(), page, size, result.isHasNext());
        cacheService.set(cacheKey, mapped, Duration.ofSeconds(10));
        return ApiResponse.ok(mapped);
    }

    @GetMapping("/executions/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        var user = SecurityUtils.current();
        PipelineExecution exe = executionService.detail(id, user.roleCode(), user.id());
        return ApiResponse.ok(detailItem(exe, user.roleCode(), user.id()));
    }

    @PostMapping("/executions/{id}/cancel")
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Map<String, Object>> cancel(@PathVariable Long id, @RequestBody Map<String, String> body) {
        var user = SecurityUtils.current();
        PipelineExecution exe = executionService.cancel(id, body.get("reason"), user.roleCode(), user.id());
        cacheService.evictByPrefix("exec:");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", exe.getId());
        data.put("status", exe.getStatus());
        data.put("cancelReason", exe.getCancelReason());
        return ApiResponse.ok(data);
    }

    @PostMapping("/executions/{id}/retry")
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Map<String, Object>> retry(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        var user = SecurityUtils.current();
        String fromStage = body == null ? null : body.get("fromStageCode");
        PipelineExecution neu = executionService.retry(id, fromStage, user.roleCode(), user.id());
        cacheService.evictByPrefix("exec:");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("newExecutionId", neu.getId());
        data.put("status", neu.getStatus());
        return ApiResponse.ok(data);
    }

    @GetMapping("/executions/{id}/stages")
    public ApiResponse<List<Map<String, Object>>> stages(@PathVariable Long id) {
        var user = SecurityUtils.current();
        List<PipelineStageLog> stages = executionService.stages(id, user.roleCode(), user.id());
        return ApiResponse.ok(stages.stream().map(this::stageItem).toList());
    }

    @GetMapping("/executions/{id}/stages/{stageCode}/logs")
    public ApiResponse<Map<String, Object>> logs(@PathVariable Long id, @PathVariable String stageCode,
                                                 @RequestParam long offset,
                                                 @RequestParam(defaultValue = "-1") int limit,
                                                 @RequestParam(required = false) String grep) {
        var user = SecurityUtils.current();
        // 复用详情接口的数据范围校验，避免越权读取他人执行的日志
        executionService.detail(id, user.roleCode(), user.id());
        PipelineStageLog stage = stageLogMapper.selectOne(Wrappers.<PipelineStageLog>lambdaQuery()
                .eq(PipelineStageLog::getExecutionId, id)
                .eq(PipelineStageLog::getStageCode, stageCode)
                .orderByDesc(PipelineStageLog::getId)
                .last("LIMIT 1"));
        Path dir = logShardReader.stageDir(id, stageCode, stage == null ? null : stage.getLogDir());
        return ApiResponse.ok(logShardReader.read(dir, offset, limit, grep));
    }

    @GetMapping("/executions/{id}/snapshot")
    public ApiResponse<Map<String, Object>> snapshot(@PathVariable Long id) {
        var user = SecurityUtils.current();
        executionService.detail(id, user.roleCode(), user.id());
        PipelineRelease release = releaseService.byExecution(id);
        if (release == null) {
            return ApiResponse.ok(null);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("releaseId", release.getId());
        data.put("version", release.getVersion());
        data.put("image", release.getImage());
        data.put("imageDigest", release.getImageDigest());
        data.put("releaseTime", TimeUtils.iso(release.getReleaseTime()));
        return ApiResponse.ok(data);
    }

    // ---------- 组装 ----------

    private static String s(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private List<ExecVariable> parseExecVars(Object raw) {
        if (raw == null) {
            return null;
        }
        List<ExecVariable> list = new ArrayList<>();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) raw;
        for (Map<String, Object> item : items) {
            ExecVariable v = new ExecVariable();
            v.setKey((String) item.get("key"));
            v.setValue((String) item.get("value"));
            v.setEncrypted(Boolean.TRUE.equals(item.get("encrypted")));
            list.add(v);
        }
        return list;
    }

    private Map<String, Object> listItem(PipelineExecution exe) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", exe.getId());
        m.put("pipelineId", exe.getPipelineId());
        m.put("pipelineKey", exe.getPipelineKey());
        m.put("envCode", exe.getEnvCode());
        m.put("buildNo", exe.getBuildNo());
        m.put("status", exe.getStatus());
        m.put("execType", exe.getExecType());
        m.put("triggerType", exe.getTriggerType());
        m.put("triggeredBy", exe.getTriggeredBy());
        m.put("triggeredByName", userName(exe.getTriggeredBy()));
        m.put("currentStage", exe.getCurrentStage());
        m.put("version", exe.getVersion());
        m.put("image", exe.getImage());
        m.put("needManual", exe.getNeedManual());
        m.put("startTime", TimeUtils.iso(exe.getStartTime()));
        m.put("endTime", TimeUtils.iso(exe.getEndTime()));
        m.put("durationMs", exe.getDurationMs());
        m.put("createTime", TimeUtils.iso(exe.getCreateTime()));
        return m;
    }

    private Map<String, Object> detailItem(PipelineExecution exe, String roleCode, Long userId) {
        Map<String, Object> m = listItem(exe);
        m.put("triggerRef", exe.getTriggerRef());
        m.put("parentExecutionId", exe.getParentExecutionId());
        m.put("sourceReleaseId", exe.getSourceReleaseId());
        m.put("execVars", exe.getExecVars() == null ? null : JsonUtils.fromJson(exe.getExecVars(), List.class));
        m.put("cancelReason", exe.getCancelReason());
        m.put("errorCode", exe.getErrorCode());
        m.put("errorMsg", exe.getErrorMsg());
        m.put("stages", executionService.stages(exe.getId(), roleCode, userId).stream().map(this::stageItem).toList());
        return m;
    }

    private Map<String, Object> stageItem(PipelineStageLog s) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("stageCode", s.getStageCode());
        m.put("stageName", s.getStageName());
        m.put("seq", s.getSeq());
        m.put("status", s.getStatus());
        m.put("required", s.getRequired());
        m.put("exitCode", s.getExitCode());
        m.put("errorCode", s.getErrorCode());
        m.put("errorMsg", s.getErrorMsg());
        m.put("logSize", s.getLogSize());
        m.put("logLines", s.getLogLines());
        m.put("shardCount", s.getLogSize() == null || s.getLogSize() == 0 ? 0 : (int) Math.ceil(s.getLogSize() / (4.0 * 1024 * 1024)));
        m.put("startTime", TimeUtils.iso(s.getStartTime()));
        m.put("endTime", TimeUtils.iso(s.getEndTime()));
        m.put("durationMs", s.getDurationMs());
        return m;
    }

    private String userName(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUser u = userMapper.selectById(userId);
        return u == null ? null : u.getDisplayName();
    }
}
