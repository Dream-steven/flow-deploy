package com.demo.cicd.api.controller;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.demo.cicd.api.dto.response.ApiResponse;
import com.demo.cicd.api.security.CurrentUser;
import com.demo.cicd.api.security.JwtService;
import com.demo.cicd.api.security.SecurityUtils;
import com.demo.cicd.common.error.BizException;
import com.demo.cicd.common.error.ErrorCode;
import com.demo.cicd.common.util.TimeUtils;
import com.demo.cicd.dao.entity.SysUser;
import com.demo.cicd.dao.mapper.SysUserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 认证接口。
 */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthController(SysUserMapper userMapper, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public ApiResponse<Map<String, Object>> login(@RequestBody Map<String, String> body) {
        String username = body.get("username");
        String password = body.get("password");
        SysUser user = userMapper.selectOne(Wrappers.<SysUser>lambdaQuery()
                .eq(SysUser::getUsername, username));
        if (user == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new BizException(ErrorCode.AUTH_1101);
        }
        if (user.getStatus() == 0) {
            throw new BizException(ErrorCode.AUTH_1102);
        }
        user.setLastLoginTime(TimeUtils.now());
        userMapper.updateById(user);

        CurrentUser cu = new CurrentUser(user.getId(), user.getUsername(), user.getDisplayName(), user.getRoleCode());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("accessToken", jwtService.generate(cu));
        data.put("refreshToken", jwtService.generateRefresh(cu));
        data.put("expiresIn", jwtService.expireMinutes() * 60);
        data.put("user", Map.of(
                "id", user.getId(),
                "username", user.getUsername(),
                "displayName", user.getDisplayName(),
                "roleCode", user.getRoleCode(),
                "mustChangePassword", false));
        return ApiResponse.ok(data);
    }

    @PostMapping("/refresh")
    public ApiResponse<Map<String, Object>> refresh(@RequestBody Map<String, String> body) {
        String refreshToken = body.get("refreshToken");
        CurrentUser cu;
        try {
            cu = jwtService.parse(refreshToken);
        } catch (Exception e) {
            throw new BizException(ErrorCode.AUTH_1103);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("accessToken", jwtService.generate(cu));
        data.put("refreshToken", jwtService.generateRefresh(cu));
        data.put("expiresIn", jwtService.expireMinutes() * 60);
        return ApiResponse.ok(data);
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        return ApiResponse.ok();
    }

    @GetMapping("/me")
    public ApiResponse<Map<String, Object>> me() {
        CurrentUser cu = SecurityUtils.current();
        SysUser user = userMapper.selectById(cu.id());
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", user.getId());
        data.put("username", user.getUsername());
        data.put("displayName", user.getDisplayName());
        data.put("email", user.getEmail());
        data.put("phone", user.getPhone());
        data.put("roleCode", user.getRoleCode());
        data.put("permissions", List.of());
        data.put("mustChangePassword", false);
        return ApiResponse.ok(data);
    }

    @PostMapping("/password")
    public ApiResponse<Void> changePassword(@RequestBody Map<String, String> body) {
        CurrentUser cu = SecurityUtils.current();
        SysUser user = userMapper.selectById(cu.id());
        if (!passwordEncoder.matches(body.get("oldPassword"), user.getPasswordHash())) {
            throw new BizException(ErrorCode.AUTH_1101);
        }
        String newPassword = body.get("newPassword");
        if (newPassword == null || newPassword.length() < 8
                || !newPassword.matches(".*[a-z].*") || !newPassword.matches(".*[A-Z].*")
                || !newPassword.matches(".*\\d.*")) {
            throw new BizException(ErrorCode.AUTH_1104);
        }
        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userMapper.updateById(user);
        return ApiResponse.ok();
    }
}
