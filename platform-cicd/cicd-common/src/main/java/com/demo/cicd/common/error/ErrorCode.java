package com.demo.cicd.common.error;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 错误码枚举：与 error_codes.md 一一对应（93 项）。
 * legacyCode 用于兼容文档既有语义化标识（响应体回传）。
 */
@Getter
@AllArgsConstructor
public enum ErrorCode {

    // ---------- COMMON 通用 ----------
    COMMON_1001(400, null, "请求参数校验失败"),
    COMMON_1002(400, null, "分页参数非法"),
    COMMON_1003(401, null, "未认证或令牌已过期"),
    COMMON_1004(403, null, "无接口访问权限"),
    COMMON_1005(403, null, "无数据访问权限"),
    COMMON_1006(404, null, "资源不存在"),
    COMMON_1007(409, null, "并发冲突，请重试"),
    COMMON_1008(429, null, "请求过于频繁"),
    COMMON_1009(500, null, "服务内部错误"),
    COMMON_1010(422, null, "请求体 JSON 解析失败"),

    // ---------- AUTH 认证 ----------
    AUTH_1101(401, null, "用户名或密码错误"),
    AUTH_1102(403, null, "账号已停用"),
    AUTH_1103(401, null, "令牌已失效"),
    AUTH_1104(403, null, "首次登录须修改密码"),

    // ---------- PIPE 流水线定义 ----------
    PIPE_2001(400, null, "阶段配置缺失或顺序非法"),
    PIPE_2002(400, null, "阶段参数不符合结构定义"),
    PIPE_2003(400, "PIPELINE_INVALID_IMAGE_FALLBACK", "关闭镜像构建/推送时必须指定 existingImage"),
    PIPE_2004(400, "PIPELINE_MISSING_FIXED_VERSION", "关闭代码拉取时必须指定 fixedVersion"),
    PIPE_2005(400, null, "超时时长非法"),
    PIPE_2006(409, null, "流水线标识已存在"),
    PIPE_2007(400, null, "变量名非法或使用了保留名"),
    PIPE_2008(400, null, "目标环境不存在或已停用"),
    PIPE_2009(409, null, "流水线存在未终态执行，禁止停用或删除"),
    PIPE_2010(400, null, "阶段关闭组合不合法"),
    PIPE_2011(400, null, "仓库地址格式非法"),

    // ---------- EXEC 触发与执行 ----------
    EXEC_3001(400, null, "触发参数非法"),
    EXEC_3002(409, null, "同一提交重复触发"),
    EXEC_3003(409, null, "同流水线已有执行占用互斥锁"),
    EXEC_3004(429, null, "全局并发已达上限"),
    EXEC_3005(400, null, "引用凭证不存在或已停用"),
    EXEC_3006(409, null, "当前状态不允许取消"),
    EXEC_3007(409, null, "非法状态迁移"),
    EXEC_3008(400, null, "当前状态不允许重试"),
    EXEC_3009(400, null, "前置产物缺失，需从更早阶段重试"),
    EXEC_3010(409, null, "执行已置为需人工处理"),
    EXEC_3011(409, null, "执行已处于待审批，不可重复操作"),
    EXEC_3012(400, null, "existingImage 格式非法"),
    EXEC_3013(500, null, "任务投递失败，等待补偿重投"),
    EXEC_3014(409, null, "构建号分配冲突"),
    EXEC_3015(400, null, "回滚执行缺少来源快照"),

    // ---------- STAGE 阶段执行与日志 ----------
    STAGE_3101(404, null, "阶段记录不存在"),
    STAGE_3102(400, null, "日志偏移量越界"),
    STAGE_3103(404, null, "日志分片已归档或删除"),
    STAGE_3104(409, null, "阶段状态不允许该操作"),
    STAGE_3105(504, null, "阶段执行超时"),
    STAGE_3106(500, null, "命令模板变量未定义"),
    STAGE_3107(422, null, "命令模板语法非法"),
    STAGE_3108(500, null, "阶段进程启动失败"),
    STAGE_3109(500, null, "日志写入失败"),
    STAGE_3110(400, null, "日志脱敏失败已降级"),

    // ---------- REL 快照与回滚 ----------
    REL_4001(404, null, "版本快照不存在"),
    REL_4002(409, "ROLLBACK_IMAGE_NOT_FOUND", "回滚镜像已不存在"),
    REL_4003(400, null, "快照与目标环境不匹配"),
    REL_4004(502, null, "部署健康检查失败"),
    REL_4005(409, null, "同环境同版本快照已存在"),
    REL_4006(400, null, "快照版本号缺失"),
    REL_4007(502, null, "镜像仓库不可达"),

    // ---------- APPR 审批 ----------
    APPR_5001(404, null, "审批单不存在"),
    APPR_5002(403, "APPROVER_CANNOT_BE_TRIGGER", "审批人不能是触发人"),
    APPR_5003(403, null, "无权处理该审批单"),
    APPR_5004(409, null, "审批单已处理"),
    APPR_5005(400, null, "驳回必须填写审批意见"),
    APPR_5006(409, null, "执行状态已不是待审批"),
    APPR_5007(400, null, "审批意见超长"),
    APPR_5008(400, null, "审批模式未开启"),
    APPR_5009(500, null, "审批通过后恢复执行失败"),

    // ---------- HOOK Webhook ----------
    HOOK_5101(401, null, "签名校验失败"),
    HOOK_5102(404, null, "流水线不存在或未开启 Webhook"),
    HOOK_5103(400, null, "事件类型或分支不匹配"),
    HOOK_5104(200, null, "重复投递已忽略"),
    HOOK_5105(400, null, "请求体缺少必要字段"),
    HOOK_5106(403, null, "来源 IP 不在白名单"),
    HOOK_5107(413, null, "请求体过大"),

    // ---------- CRED 凭证 ----------
    CRED_6001(409, null, "凭证引用名已存在"),
    CRED_6002(400, null, "凭证类型不支持"),
    CRED_6003(409, null, "凭证被流水线引用，禁止删除"),
    CRED_6004(500, null, "凭证解密失败"),
    CRED_6005(502, null, "凭证连通性校验失败"),
    CRED_6006(400, null, "凭证内容为空或格式非法"),

    // ---------- ENV 环境 ----------
    ENV_6101(404, null, "环境不存在"),
    ENV_6102(400, null, "生产环境标记冲突"),
    ENV_6103(409, null, "环境被引用，禁止停用"),
    ENV_6104(400, null, "环境编码不可修改"),

    // ---------- QUEUE 队列与 Worker ----------
    QUEUE_7001(500, null, "消息队列不可用"),
    QUEUE_7002(503, null, "Worker 注册失败"),
    QUEUE_7003(500, null, "超过最大重试次数，转入人工处理"),
    QUEUE_7004(500, null, "死信消息无法反序列化"),
    QUEUE_7005(500, null, "幂等校验失败，拒绝执行"),

    // ---------- CFG 平台配置 ----------
    CFG_7101(404, null, "配置项不存在"),
    CFG_7102(400, null, "配置值类型或范围非法"),
    CFG_7103(403, null, "配置项不允许在线修改"),

    // ---------- DASH 统计 ----------
    DASH_8001(400, null, "统计时间区间非法"),
    DASH_8002(400, null, "维度参数非法"),

    // ---------- SVC 服务运行视图 ----------
    SVC_9001(404, "SERVICE_NOT_FOUND", "服务不存在或已停用"),
    SVC_9002(400, "SERVICE_CODE_INVALID", "服务编码为空或非法"),
    SVC_9003(409, "SERVICE_TARGET_CONFLICT", "同环境同编码指向不同目标"),
    SVC_9004(400, "SERVICE_CONTAINER_AMBIGUOUS", "多容器未指定容器名"),
    SVC_9005(400, "SERVICE_POD_NOT_BELONG", "Pod 不属于该服务"),
    SVC_9006(400, "SERVICE_HEALTH_URL_FORBIDDEN", "健康检查地址非法"),
    SVC_9007(400, "SERVICE_NOTIFY_CONFIG_INVALID", "通知配置非法"),
    SVC_9008(503, "SERVICE_WORKER_OFFLINE", "目标 Worker 离线"),
    SVC_9009(502, "SERVICE_TARGET_UNREACHABLE", "目标主机不可达"),
    SVC_9010(409, "SERVICE_OP_IN_PROGRESS", "已有进行中的操作"),
    SVC_9011(403, "SERVICE_OP_DISABLED", "当前状态不允许该操作或生产停止未开启"),
    SVC_9012(504, "SERVICE_OP_TIMEOUT", "操作超时未回传"),
    SVC_9013(410, "LOG_SESSION_EXPIRED", "日志会话已过期"),
    SVC_9014(403, "LOG_SESSION_FORBIDDEN", "日志会话归属他人"),
    SVC_9015(429, "LOG_SESSION_BUSY", "日志会话数超限"),
    SVC_9016(413, "LOG_TOO_LARGE", "日志范围过大"),
    SVC_9017(422, "LOG_DRIVER_UNSUPPORTED", "日志驱动不支持"),
    SVC_9018(403, "SERVICE_LOG_FORBIDDEN", "无该环境日志权限"),
    SVC_9019(429, "INTERNAL_RATE_LIMITED", "内部接口限流");

    private final int httpStatus;
    private final String legacyCode;
    private final String message;
}
