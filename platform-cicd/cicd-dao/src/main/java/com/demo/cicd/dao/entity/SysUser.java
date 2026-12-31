package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户与角色（单角色模型）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("sys_user")
public class SysUser extends BaseEntity {

    private String username;
    private String passwordHash;
    private String displayName;
    private String email;
    private String phone;
    private String roleCode;
    private Integer status;
    private LocalDateTime lastLoginTime;
}
