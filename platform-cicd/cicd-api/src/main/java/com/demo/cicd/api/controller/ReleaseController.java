package com.demo.cicd.api.controller;

import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.api.security.SecurityUtils;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.JsonUtils;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.definition.model.ExecVariable;
import com.demo.cicd.core.release.ReleaseService;
import com.demo.cicd.core.release.RollbackService;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.PipelineRelease;
import com.demo.cicd.dao.entity.SysUser;
import com.demo.cicd.dao.mapper.SysUserMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 快照与回滚。
 */
@RestController
@RequestMapping("/api/v1/releases")
public class ReleaseController {

    private final ReleaseService releaseService;
    private final RollbackService rollbackService;
    private final SysUserMapper userMapper;

    public ReleaseController(ReleaseService releaseService, RollbackService rollbackService, SysUserMapper userMapper) {
        this.releaseService = releaseService;
        this.rollbackService = rollbackService;
        this.userMapper = userMapper;
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> list(@RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "20") int size,
                                                             @RequestParam(required = false) Long pipelineId,
                                                             @RequestParam(required = false) String envCode,
                                                             @RequestParam(required = false) String version) {
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setSize(size);
        PageResult<PipelineRelease> result = releaseService.list(q, pipelineId, envCode, version);
        List<Map<String, Object>> list = result.getList().stream().map(this::item).toList();
        return ApiResponse.ok(new PageResult<>(list, result.getTotal(), page, size, result.isHasNext()));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        PipelineRelease release = releaseService.detail(id);
        Map<String, Object> m = item(release);
        m.put("chain", releaseService.chain(id));
        return ApiResponse.ok(m);
    }

    @PostMapping("/{id}/rollback")
    @PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
    public ApiResponse<Map<String, Object>> rollback(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        var user = SecurityUtils.current();
        List<ExecVariable> vars = parseExecVars(body.get("execVars"));
        PipelineExecution exe = rollbackService.rollback(id, (String) body.get("envCode"), vars, user.id(), user.roleCode());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("executionId", exe.getId());
        data.put("execType", exe.getExecType());
        data.put("status", exe.getStatus());
        return ApiResponse.ok(data);
    }

    private List<ExecVariable> parseExecVars(Object raw) {
        if (raw == null) {
            return null;
        }
        List<ExecVariable> list = new ArrayList<>();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> items = (List<Map<String, Object>>) raw;
        for (Map<String, Object> item : items) {
            list.add(new ExecVariable((String) item.get("key"), (String) item.get("value"),
                    Boolean.TRUE.equals(item.get("encrypted"))));
        }
        return list;
    }

    private Map<String, Object> item(PipelineRelease r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("pipelineId", r.getPipelineId());
        m.put("pipelineKey", r.getPipelineKey());
        m.put("envCode", r.getEnvCode());
        m.put("executionId", r.getExecutionId());
        m.put("sourceReleaseId", r.getSourceReleaseId());
        m.put("version", r.getVersion());
        m.put("buildNo", r.getBuildNo());
        m.put("image", r.getImage());
        m.put("imageTag", r.getImageTag());
        m.put("imageDigest", r.getImageDigest());
        m.put("releasedBy", r.getReleasedBy());
        m.put("releasedByName", userName(r.getReleasedBy()));
        m.put("releaseTime", TimeUtils.iso(r.getReleaseTime()));
        m.put("remark", r.getRemark());
        return m;
    }

    private String userName(Long id) {
        if (id == null) {
            return null;
        }
        SysUser u = userMapper.selectById(id);
        return u == null ? null : u.getDisplayName();
    }
}
