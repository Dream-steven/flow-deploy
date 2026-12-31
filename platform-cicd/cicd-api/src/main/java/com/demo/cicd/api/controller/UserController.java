package com.demo.cicd.api.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.common.constant.RoleCode;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.page.PageResult;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.dao.entity.SysUser;
import com.demo.cicd.dao.mapper.SysUserMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 用户管理（ADMIN）。
 */
@RestController
@RequestMapping("/api/v1/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserController(SysUserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping
    public ApiResponse<PageResult<Map<String, Object>>> list(@RequestParam(defaultValue = "1") int page,
                                                             @RequestParam(defaultValue = "20") int size,
                                                             @RequestParam(required = false) String keyword,
                                                             @RequestParam(required = false) String roleCode,
                                                             @RequestParam(required = false) Integer status) {
        var wrapper = Wrappers.<SysUser>lambdaQuery()
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(SysUser::getUsername, keyword).or().like(SysUser::getDisplayName, keyword))
                .eq(roleCode != null && !roleCode.isBlank(), SysUser::getRoleCode, roleCode)
                .eq(status != null, SysUser::getStatus, status);
        Page<SysUser> p = userMapper.selectPage(new Page<>(page, size), wrapper.orderByAsc(SysUser::getCreateTime));
        List<Map<String, Object>> list = p.getRecords().stream().map(this::item).toList();
        return ApiResponse.ok(PageResult.of(list, p.getTotal(), page, size));
    }

    @PostMapping
    public ApiResponse<Map<String, Object>> create(@RequestBody Map<String, String> body) {
        if (RoleCode.of(body.get("roleCode")) == null) {
            throw new BizException(ErrorCode.COMMON_1001);
        }
        SysUser user = new SysUser();
        user.setUsername(body.get("username"));
        user.setPasswordHash(passwordEncoder.encode(body.get("password")));
        user.setDisplayName(body.get("displayName"));
        user.setEmail(body.get("email"));
        user.setPhone(body.get("phone"));
        user.setRoleCode(body.get("roleCode"));
        user.setStatus(1);
        try {
            userMapper.insert(user);
        } catch (Exception e) {
            throw new BizException(ErrorCode.COMMON_1001);
        }
        return ApiResponse.ok(item(user));
    }

    @GetMapping("/{id}")
    public ApiResponse<Map<String, Object>> get(@PathVariable Long id) {
        return ApiResponse.ok(item(require(id)));
    }

    @PatchMapping("/{id}")
    public ApiResponse<Map<String, Object>> update(@PathVariable Long id, @RequestBody Map<String, String> body) {
        SysUser user = require(id);
        if (body.get("displayName") != null) {
            user.setDisplayName(body.get("displayName"));
        }
        if (body.get("email") != null) {
            user.setEmail(body.get("email"));
        }
        if (body.get("phone") != null) {
            user.setPhone(body.get("phone"));
        }
        if (body.get("roleCode") != null) {
            if (RoleCode.of(body.get("roleCode")) == null) {
                throw new BizException(ErrorCode.COMMON_1001);
            }
            user.setRoleCode(body.get("roleCode"));
        }
        userMapper.updateById(user);
        return ApiResponse.ok(item(user));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<Void> changeStatus(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        SysUser user = require(id);
        user.setStatus(body.get("status"));
        userMapper.updateById(user);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/reset-password")
    public ApiResponse<Map<String, Object>> resetPassword(@PathVariable Long id) {
        SysUser user = require(id);
        String temp = randomPassword();
        user.setPasswordHash(passwordEncoder.encode(temp));
        userMapper.updateById(user);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tempPassword", temp);
        data.put("mustChangePassword", true);
        return ApiResponse.ok(data);
    }

    private SysUser require(Long id) {
        SysUser user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException(ErrorCode.COMMON_1006);
        }
        return user;
    }

    private Map<String, Object> item(SysUser u) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", u.getId());
        m.put("username", u.getUsername());
        m.put("displayName", u.getDisplayName());
        m.put("email", u.getEmail());
        m.put("phone", u.getPhone());
        m.put("roleCode", u.getRoleCode());
        m.put("status", u.getStatus());
        m.put("lastLoginTime", TimeUtils.iso(u.getLastLoginTime()));
        m.put("createTime", TimeUtils.iso(u.getCreateTime()));
        return m;
    }

    private String randomPassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghjkmnpqrstuvwxyz23456789";
        StringBuilder sb = new StringBuilder();
        SecureRandom r = new SecureRandom();
        sb.append("A").append("a1");
        for (int i = 0; i < 7; i++) {
            sb.append(chars.charAt(r.nextInt(chars.length())));
        }
        return sb.toString();
    }
}
