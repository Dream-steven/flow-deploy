package com.demo.cicd.api.controller;

import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.api.security.SecurityUtils;
import com.demo.cicd.common.page.PageQuery;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.core.credential.CredentialService;
import com.demo.cicd.dao.entity.PipelineCredential;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 凭证。
 */
@RestController
@RequestMapping("/api/v1/credentials")
@PreAuthorize("hasAnyRole('ADMIN','DEVELOPER')")
public class CredentialController {

    private final CredentialService credentialService;

    public CredentialController(CredentialService credentialService) {
        this.credentialService = credentialService;
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> list(@RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "20") int size,
                                                             @RequestParam(required = false) String credType,
                                                             @RequestParam(required = false) String keyword) {
        PageQuery q = new PageQuery();
        q.setPage(page);
        q.setSize(size);
        PageResult<PipelineCredential> result = credentialService.list(q, credType, keyword);
        List<Map<String, Object>> list = result.getList().stream().map(this::item).toList();
        return ApiResponse.ok(new PageResult<>(list, result.getTotal(), page, size, result.isHasNext()));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> create(@RequestBody Map<String, String> body) {
        var user = SecurityUtils.current();
        PipelineCredential cred = credentialService.create(body.get("credentialRef"), body.get("credType"),
                body.get("username"), body.get("secret"), user.id());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", cred.getId());
        data.put("credentialRef", cred.getCredentialRef());
        data.put("fingerprint", cred.getFingerprint());
        return ApiResponse.ok(data);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody Map<String, String> body) {
        Integer enabled = body.get("enabled") == null ? null : Integer.valueOf(body.get("enabled"));
        PipelineCredential cred = credentialService.update(id, body.get("username"), body.get("secret"), enabled, body.get("remark"));
        return ApiResponse.ok(item(cred));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> changeStatus(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        credentialService.changeStatus(id, body.get("enabled"));
        return ApiResponse.ok();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        credentialService.delete(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/test")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<Map<String, Object>> test(@PathVariable Long id) {
        return ApiResponse.ok(credentialService.test(id));
    }

    private Map<String, Object> item(PipelineCredential c) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", c.getId());
        m.put("credentialRef", c.getCredentialRef());
        m.put("credType", c.getCredType());
        m.put("username", c.getUsername());
        m.put("fingerprint", c.getFingerprint());
        m.put("ownerId", c.getOwnerId());
        m.put("enabled", c.getEnabled());
        m.put("updateTime", TimeUtils.iso(c.getUpdateTime()));
        return m;
    }
}
