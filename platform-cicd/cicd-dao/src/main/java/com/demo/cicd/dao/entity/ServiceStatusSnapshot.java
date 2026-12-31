package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 服务状态快照：只增不改，任何状态变化都留一行。
 * 表无 update_time，故不继承 BaseEntity。
 * detail 以 JSON 字符串落库，存原始摘要（Pod 阶段、terminated reason、采集错误等）。
 */
@Data
@TableName("service_status_snapshot")
public class ServiceStatusSnapshot {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    private Long serviceId;
    private String envCode;
    private LocalDateTime collectedAt;
    /** 归一化状态码 */
    private Integer status;
    private String image;
    private Integer restartCount;
    private LocalDateTime startedAt;
    private Integer healthCode;
    private Integer healthLatencyMs;
    private BigDecimal cpuPercent;
    private Integer memUsedMb;
    private String detail;
    private String collector;
}
