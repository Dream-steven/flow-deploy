package com.demo.cicd.core.queue;

/**
 * 队列/交换机/路由键常量（与 worker 侧 RabbitConfig 保持一致）。
 */
public final class QueueConstants {

    public static final String EXCHANGE = "cicd.direct";
    public static final String ROUTING_EXECUTION = "cicd.execution";
    public static final String ROUTING_RESUME = "cicd.resume";
    public static final String ROUTING_RETRY = "cicd.retry";
    public static final String ROUTING_LOG = "cicd.log";
    /** 服务运维操作指令（下行）。 */
    public static final String ROUTING_OPS_CMD = "service.ops.cmd";
    /** 服务日志指令（下行）。 */
    public static final String ROUTING_LOG_CMD = "service.log.cmd";
    /** 服务日志数据（上行，Worker 回传）。 */
    public static final String ROUTING_LOG_DATA = "service.log.data";

    private QueueConstants() {
    }
}
