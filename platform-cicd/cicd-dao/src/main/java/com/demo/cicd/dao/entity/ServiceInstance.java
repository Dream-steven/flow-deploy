package com.demo.cicd.dao.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 服务台账：一份运行实例（环境 + 服务编码唯一）。
 * notify_config 以 JSON 字符串落库，序列化由 core 层负责。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("service_instance")
public class ServiceInstance extends BaseEntity {

    private String serviceCode;
    private String serviceName;
    private String envCode;
    private String projectName;
    /** 1=SSH 2=Docker主机 3=K8s */
    private Integer deployType;
    private String targetHost;
    private String targetRef;
    private String containerName;
    private String healthUrl;
    private String currentImage;
    private String workerTag;
    private Long pipelineId;
    private String owner;
    private String notifyConfig;
    /** 0待采集 2运行中 3异常 4重启中 5已停止 6反复重启 9未知 */
    private Integer currentStatus;
    private LocalDateTime lastReportTime;
    private LocalDateTime lastChangeTime;
    private Integer enabled;
    private String remark;
    /** 创建人，0 表示系统自动登记 */
    private Long createBy;
    private Long updateBy;
}
