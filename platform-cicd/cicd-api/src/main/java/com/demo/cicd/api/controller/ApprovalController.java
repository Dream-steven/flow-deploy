package com.demo.cicd.api.controller;

import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.api.security.SecurityUtils;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.approval.ApprovalService;
import com.demo.cicd.dao.entity.PipelineApproval;
import com.demo.cicd.dao.entity.PipelineDefinition;
import com.demo.cicd.dao.entity.PipelineExecution;
import com.demo.cicd.dao.entity.SysUser;
import com.demo.cicd.dao.mapper.PipelineDefinitionMapper;
import com.demo.cicd.dao.mapper.PipelineExecutionMapper;
import com.demo.cicd.dao.mapper.SysUserMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 审批。
 */
@RestController
@RequestMapping("/api/v1/approvals")
@PreAuthorize("hasAnyRole('APPROVER','ADMIN')")
public class ApprovalController {

    private final ApprovalService approvalService;
    private final PipelineExecutionMapper executionMapper;
    private final PipelineDefinitionMapper pipelineMapper;
    private final SysUserMapper userMapper;

    public ApprovalController(ApprovalService approvalService,
                              PipelineExecutionMapper executionMapper,
                              PipelineDefinitionMapper pipelineMapper,
                              SysUserMapper userMapper) {
        this.approvalService = approvalService;
        this.executionMapper = executionMapper;
        this.pipelineMapper = pipelineMapper;
        this.userMapper = userMapper;
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> list(@RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "20") int size,
                                                             @RequestParam(required = false) String decision,
                                                             @RequestParam(defaultValue = "MINE") String scope,
                                                             @RequestParam(required = false) String from,
                                                             @RequestParam(required = false) String to) {
        var user = SecurityUtils.current();
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setSize(size);
        PageResult<PipelineApproval> result = approvalService.list(q, decision, scope, null, from, to,
                user.roleCode(), user.id());
        List<Map<String, Object>> list = result.getList().stream().map(this::item).toList();
        return ApiResponse.ok(new PageResult<>(list, result.getTotal(), page, size, result.isHasNext()));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> detail(@PathVariable Long id) {
        PipelineApproval approval = approvalService.detail(id);
        Map<String, Object> m = item(approval);
        m.put("comment", approval.getComment());
        PipelineExecution exe = executionMapper.selectById(approval.getExecutionId());
        Map<String, Object> summary = new LinkedHashMap<>();
        if (exe != null) {
            summary.put("status", exe.getStatus());
            summary.put("currentStage", exe.getCurrentStage());
        }
        m.put("executionSummary", summary);
        m.put("canDecide", "PENDING".equals(approval.getDecision()));
        return ApiResponse.ok(m);
    }

    @PostMapping("/{id}/approve")
    public ApiResponse<Map<String, Object>> approve(@PathVariable Long id, @RequestBody(required = false) Map<String, String> body) {
        var user = SecurityUtils.current();
        String comment = body == null ? null : body.get("comment");
        PipelineApproval approval = approvalService.approve(id, user.id(), user.roleCode(), comment);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", approval.getId());
        data.put("decision", approval.getDecision());
        data.put("decideTime", TimeUtils.iso(approval.getDecideTime()));
        data.put("executionStatus", "QUEUED");
        return ApiResponse.ok(data);
    }

    @PostMapping("/{id}/reject")
    public ApiResponse<Map<String, Object>> reject(@PathVariable Long id, @RequestBody Map<String, String> body) {
        var user = SecurityUtils.current();
        PipelineApproval approval = approvalService.reject(id, user.id(), user.roleCode(), body.get("comment"));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", approval.getId());
        data.put("decision", approval.getDecision());
        data.put("decideTime", TimeUtils.iso(approval.getDecideTime()));
        data.put("executionStatus", "FAILED");
        return ApiResponse.ok(data);
    }

    private Map<String, Object> item(PipelineApproval a) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", a.getId());
        m.put("executionId", a.getExecutionId());
        m.put("decision", a.getDecision());
        m.put("applyTime", TimeUtils.iso(a.getApplyTime()));
        m.put("decideTime", TimeUtils.iso(a.getDecideTime()));
        m.put("expireTime", TimeUtils.iso(a.getExpireTime()));
        m.put("thresholdStage", a.getStageCode());
        m.put("applicantId", a.getApplicantId());
        m.put("applicantName", userName(a.getApplicantId()));
        PipelineExecution exe = executionMapper.selectById(a.getExecutionId());
        if (exe != null) {
            m.put("pipelineKey", exe.getPipelineKey());
            m.put("envCode", exe.getEnvCode());
            m.put("buildNo", exe.getBuildNo());
            m.put("version", exe.getVersion());
            PipelineDefinition def = pipelineMapper.selectById(exe.getPipelineId());
            m.put("pipelineName", def == null ? null : def.getName());
        }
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
