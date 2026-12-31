package com.demo.cicd.common.constant;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * 平台配置键，与 sys_config 初始化数据一一对应。代码中禁止出现魔法数字。
 */
@Getter
@AllArgsConstructor
public enum ConfigKey {
    PLATFORM_VARS("platform.vars"),
    EXECUTION_MAX_CONCURRENT("execution.maxConcurrent"),
    EXECUTION_COMPENSATE_THRESHOLD_SECONDS("execution.compensateThresholdSeconds"),
    EXECUTION_MUTEX_RETRY_DELAY_SECONDS("execution.mutexRetryDelaySeconds"),
    WORKER_CONCURRENCY("worker.concurrency"),
    WORKER_PREFETCH("worker.prefetch"),
    APPROVAL_ENFORCE_DIFFERENT_APPROVER("approval.enforceDifferentApprover"),
    RELEASE_AUTO_ROLLBACK("release.autoRollbackOnFailure"),
    HEALTH_CHECK_TIMEOUT_SECONDS("release.healthCheck.timeoutSeconds"),
    HEALTH_CHECK_INTERVAL_SECONDS("release.healthCheck.intervalSeconds"),
    RETENTION_EXECUTION_MONTHS("retention.executionMonths"),
    STAGE_LOG_SHARD_SIZE_MB("stage.log.shardSizeMb"),
    STAGE_TIMEOUT_KILL_WAIT_SECONDS("stage.timeout.killWaitSeconds"),
    QUEUE_RETRY_DELAYS_SECONDS("queue.retryDelaysSeconds"),
    WEBHOOK_ALLOW_IPS("webhook.allowIps"),
    JWT_EXPIRE_MINUTES("security.jwt.expireMinutes"),
    JWT_REFRESH_EXPIRE_DAYS("security.jwt.refreshExpireDays"),

    // ---------- 服务运行视图 ----------
    SERVICE_COLLECT_INTERVAL_SECONDS("service.collect.interval-seconds"),
    SERVICE_COLLECT_BATCH_SIZE("service.collect.batch-size"),
    SERVICE_COLLECT_TIMEOUT_SECONDS("service.collect.timeout-seconds"),
    SERVICE_COLLECT_HEALTH_RETRY("service.collect.health-retry"),
    SERVICE_COLLECT_BACKOFF_THRESHOLD("service.collect.backoff-threshold"),
    SERVICE_COLLECT_BACKOFF_MAX_SECONDS("service.collect.backoff-max-seconds"),
    SERVICE_STATUS_OFFLINE_THRESHOLD("service.status.offline-threshold"),
    SERVICE_STATUS_RECONCILE_CRON("service.status.reconcile-cron"),
    SERVICE_LOG_TAIL_DEFAULT("service.log.tail-default"),
    SERVICE_LOG_MAX_LINES("service.log.max-lines"),
    SERVICE_LOG_MAX_BYTES("service.log.max-bytes"),
    SERVICE_LOG_SESSION_TTL("service.log.session-ttl"),
    SERVICE_LOG_MAX_SESSIONS_PER_WORKER("service.log.max-sessions-per-worker"),
    SERVICE_LOG_PUSH_RATE_LIMIT("service.log.push-rate-limit"),
    SERVICE_DOWNLOAD_MAX_BYTES("service.download.max-bytes"),
    SERVICE_DOWNLOAD_FILE_TTL_HOURS("service.download.file-ttl-hours"),
    SERVICE_OPS_TIMEOUT_SECONDS("service.ops.timeout-seconds"),
    SERVICE_OPS_PROD_STOP_ENABLED("service.ops.prod-stop-enabled"),
    SERVICE_OPS_REASON_MIN_LENGTH("service.ops.reason-min-length"),
    INTERNAL_TOKEN_BUCKET_RATE("internal.token-bucket.rate"),
    INTERNAL_TOKEN_BUCKET_CAPACITY("internal.token-bucket.capacity");

    private final String key;

    public static ConfigKey of(String key) {
        for (ConfigKey k : values()) {
            if (k.key.equals(key)) {
                return k;
            }
        }
        return null;
    }
}
