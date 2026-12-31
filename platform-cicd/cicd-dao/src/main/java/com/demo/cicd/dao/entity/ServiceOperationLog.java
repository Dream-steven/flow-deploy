package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 服务操作审计：同时承载异步日志下载任务（operation=log_download，result 表状态、message 存文件路径）。
 * 表无 update_time，故不继承 BaseEntity。
 */
@Data
@TableName("service_operation_log")
public class ServiceOperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    private Long serviceId;
    private String envCode;
    private String targetRef;
    /** restart / stop / start / log_session / log_download */
    private String operation;
    private Long operator;
    private String reason;
    /** 0进行中 1成功 2失败 */
    private Integer result;
    private String message;
    private String requestId;
    private LocalDateTime finishTime;
}
