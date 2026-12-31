-- =====================================================================================
-- 轻量级 CI/CD 流水线平台 —— 开发基线 DDL
-- 版本：V1.1-BASELINE
-- 数据库：MySQL 8.0（InnoDB / utf8mb4 / UTF8MB4_0900_ai_ci）
-- 依据：轻量级CI-CD流水线平台开发设计文档V1.1.docx
-- 约束：九张核心表，不新增表；状态枚举与文档一致，不扩展
-- =====================================================================================
--
-- 【九表边界说明】
-- 文档第 6 章只出现了 pipeline_execution / pipeline_stage_log / pipeline_release 三张表名，
-- 其余六张按文档正文可推导的职责收敛为：
--   1  pipeline_definition   流水线定义（基础信息 + 六阶段 JSON + 流水线级变量 + 通知 + 触发配置）
--   2  pipeline_env          环境字典（四档环境 + is_production 判定，供审批闸门使用）
--   3  pipeline_execution    执行记录（含触发信息、执行级变量、回滚来源、人工处理标记）
--   4  pipeline_stage_log    阶段记录（幂等基础表）
--   5  pipeline_release      版本快照（只增不改）
--   6  pipeline_approval     审批记录
--   7  pipeline_credential   凭证（密文存储，Worker 侧按 ref 取用）
--   8  sys_user              用户与角色
--   9  sys_config            平台级配置（平台级变量、并发上限、开关、归档保留期）
--
-- 【按文档“JSON 存储、不建关联表”的落实】
--   阶段配置 / 流水线级变量 / 执行级变量 / 通知配置 全部为 JSON 列，不建子表；
--   只有平台级变量放 sys_config（值本身是 JSON 数组），同样不建关联表。
--
-- 【状态枚举（不扩展）】
--   执行 status：PENDING(待执行) / QUEUED(排队中) / RUNNING(运行中) /
--                WAITING_APPROVAL(待审批) / SUCCESS(成功) / FAILED(失败) / CANCELED(取消)
--   阶段 status：NOT_STARTED(未开始) / RUNNING(运行中) / SUCCESS(成功) /
--                SKIPPED(跳过) / FAILED(失败，含超时失败，exit_code=-1)
--   死信“需人工处理”以 need_manual 标记表达，不新增状态值。
--
-- 【通用约定】
--   时间统一 DATETIME(3)，写库用数据库时区 UTC+8；对外序列化 ISO-8601 带偏移。
--   ID 统一 BIGINT UNSIGNED 自增；不使用逻辑删除以外的物理删除。
--   所有表均带 create_time / update_time，由 MyBatis-Plus 自动填充。
-- =====================================================================================

SET NAMES utf8mb4;

-- -------------------------------------------------------------------------------------
-- 1. pipeline_definition  流水线定义
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pipeline_definition` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pipeline_key`    VARCHAR(64)     NOT NULL                COMMENT '流水线唯一标识，用于 Webhook 路径与幂等，创建后不可改',
  `name`            VARCHAR(128)    NOT NULL                COMMENT '流水线名称',
  `description`     VARCHAR(512)    NOT NULL DEFAULT ''     COMMENT '描述',
  `repo_type`       VARCHAR(16)     NOT NULL DEFAULT 'GITLAB' COMMENT '仓库类型：GITLAB/GITHUB/GITEE/OTHER',
  `repo_url`        VARCHAR(512)    NOT NULL                COMMENT '仓库地址（SSH 或 HTTPS）',
  `default_branch`  VARCHAR(128)    NOT NULL DEFAULT 'main' COMMENT '默认分支，触发时未指定则取此值',
  `credential_ref`  VARCHAR(128)             DEFAULT NULL   COMMENT '拉取代码所用凭证 ref，对应 pipeline_credential.credential_ref',
  `stage_config`    JSON            NOT NULL                COMMENT '六阶段配置，结构见文件末尾附录A；键固定为 FETCH/REVIEW/PACKAGE/IMAGE_BUILD/IMAGE_PUSH/DEPLOY',
  `pipeline_vars`   JSON                     DEFAULT NULL   COMMENT '流水线级变量：[{"key","value","encrypted","description"}]；encrypted=true 时 value 为密文',
  `notify_config`   JSON                     DEFAULT NULL   COMMENT '通知配置：{"channels":["FEISHU","WEBHOOK"],"events":["FAILED","WAITING_APPROVAL"],"target":"..."}',
  `trigger_config`  JSON            NOT NULL                COMMENT '触发配置：{"cron":"0 0 2 * * ?","cronEnabled":false,"webhookEnabled":true,"webhookSecretCipher":"...","allowedBranches":["main","release/*"]}',
  `owner_id`        BIGINT UNSIGNED NOT NULL                COMMENT '负责人（数据权限归属），关联 sys_user.id（逻辑关联，不建外键）',
  `status`          TINYINT         NOT NULL DEFAULT 1      COMMENT '启用状态：1启用 0停用',
  `deleted`         TINYINT         NOT NULL DEFAULT 0      COMMENT '逻辑删除：1已删除',
  `created_by`      BIGINT UNSIGNED NOT NULL                COMMENT '创建人，关联 sys_user.id',
  `create_time`     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time`     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pipeline_key` (`pipeline_key`) COMMENT '流水线标识唯一；逻辑删除后标识不可复用',
  KEY `idx_owner` (`owner_id`) COMMENT '我的流水线列表',
  KEY `idx_status_deleted` (`status`, `deleted`) COMMENT '启用列表过滤',
  KEY `idx_create_time` (`create_time`) COMMENT '创建时间排序/归档统计'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='流水线定义';

-- -------------------------------------------------------------------------------------
-- 2. pipeline_env  环境字典（四档环境，全局固定，初始化 4 行）
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pipeline_env` (
  `id`            BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `env_code`      VARCHAR(16)     NOT NULL                COMMENT '环境编码：DEV/TEST/STAGING/PROD，创建后不可改',
  `env_name`      VARCHAR(64)     NOT NULL                COMMENT '环境名称：开发/测试/预发/生产',
  `is_production` TINYINT         NOT NULL DEFAULT 0      COMMENT '是否生产环境：1是。审批闸门唯一判定依据，全表约束为只能有一行为 1（应用层校验）',
  `deploy_mode`   VARCHAR(16)     NOT NULL DEFAULT 'SSH'  COMMENT '默认部署方式：K8S/SSH；阶段 params 可覆盖',
  `sort_no`       TINYINT         NOT NULL DEFAULT 0      COMMENT '展示顺序',
  `enabled`       TINYINT         NOT NULL DEFAULT 1      COMMENT '是否启用：1启用。停用后不可被触发',
  `remark`        VARCHAR(256)    NOT NULL DEFAULT ''     COMMENT '备注',
  `create_time`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time`   DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_env_code` (`env_code`),
  KEY `idx_production` (`is_production`) COMMENT '审批闸门判定'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='环境字典（四档环境）';

INSERT INTO `pipeline_env` (`env_code`,`env_name`,`is_production`,`deploy_mode`,`sort_no`,`enabled`)
VALUES ('DEV','开发',0,'SSH',1,1),
       ('TEST','测试',0,'SSH',2,1),
       ('STAGING','预发',0,'K8S',3,1),
       ('PROD','生产',1,'K8S',4,1)
ON DUPLICATE KEY UPDATE `env_name`=VALUES(`env_name`), `is_production`=VALUES(`is_production`),
                        `deploy_mode`=VALUES(`deploy_mode`), `sort_no`=VALUES(`sort_no`);

-- -------------------------------------------------------------------------------------
-- 3. pipeline_execution  执行记录
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pipeline_execution` (
  `id`                 BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pipeline_id`        BIGINT UNSIGNED NOT NULL                COMMENT '流水线ID，关联 pipeline_definition.id（逻辑关联）',
  `pipeline_key`       VARCHAR(64)     NOT NULL                COMMENT '流水线标识冗余，列表免 join',
  `env_code`           VARCHAR(16)     NOT NULL                COMMENT '目标环境，关联 pipeline_env.env_code',
  `build_no`           INT UNSIGNED    NOT NULL                COMMENT '流水线内构建号，从 1 递增',
  `status`             VARCHAR(24)     NOT NULL DEFAULT 'PENDING' COMMENT '执行状态：PENDING/QUEUED/RUNNING/WAITING_APPROVAL/SUCCESS/FAILED/CANCELED',
  `exec_type`          VARCHAR(16)     NOT NULL DEFAULT 'NORMAL'  COMMENT '执行类型：NORMAL正常/ROLLBACK回滚',
  `trigger_type`       VARCHAR(16)     NOT NULL                COMMENT '触发方式：MANUAL/CRON/WEBHOOK/RETRY',
  `trigger_ref`        VARCHAR(128)             DEFAULT NULL   COMMENT '触发去重键：WEBHOOK=commitSha；CRON=计划触发时刻(yyyyMMddHHmm)；MANUAL/RETRY=NULL（重复提交由 Idempotency-Key 拦截，避免唯一键阻止二次重试）',
  `triggered_by`       BIGINT UNSIGNED          DEFAULT NULL   COMMENT '触发人，关联 sys_user.id；系统触发为 NULL',
  `parent_execution_id` BIGINT UNSIGNED         DEFAULT NULL   COMMENT '父执行ID（重试链），关联 pipeline_execution.id',
  `source_release_id`  BIGINT UNSIGNED          DEFAULT NULL   COMMENT '回滚来源快照ID，关联 pipeline_release.id；exec_type=ROLLBACK 时必填',
  `version`            VARCHAR(64)              DEFAULT NULL   COMMENT '发布版本号；关闭代码拉取时由 fixedVersion 提供',
  `image`              VARCHAR(512)             DEFAULT NULL   COMMENT '部署镜像 image:tag；由构建推送生成或 existingImage 指定',
  `exec_vars`          JSON                     DEFAULT NULL   COMMENT '执行级变量：[{"key","value","encrypted"}]，优先级最高',
  `current_stage`      VARCHAR(32)              DEFAULT NULL   COMMENT '当前阶段编码，便于列表展示进度',
  `need_manual`        TINYINT         NOT NULL DEFAULT 0      COMMENT '需人工处理标记：1=死信或不可自动恢复，仅 FAILED/SUCCESS 之外的终态下可置位，不新增状态枚举',
  `cancel_reason`      VARCHAR(256)             DEFAULT NULL   COMMENT '取消原因',
  `error_code`         VARCHAR(32)              DEFAULT NULL   COMMENT '失败错误码，见 error_codes.md',
  `error_msg`          VARCHAR(1024)            DEFAULT NULL   COMMENT '失败摘要（脱敏后）',
  `start_time`         DATETIME(3)              DEFAULT NULL   COMMENT '实际开始时间（首次进入 RUNNING）',
  `end_time`           DATETIME(3)              DEFAULT NULL   COMMENT '终态时间（SUCCESS/FAILED/CANCELED）',
  `duration_ms`        BIGINT UNSIGNED          DEFAULT NULL   COMMENT '总耗时毫秒，冗余便于统计',
  `create_time`        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间（入队前写库，补偿扫描依据）',
  `update_time`        DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_build_no` (`pipeline_id`, `build_no`) COMMENT '构建号唯一，构建号生成依据',
  UNIQUE KEY `uk_trigger_dedup` (`pipeline_id`, `env_code`, `trigger_type`, `trigger_ref`) COMMENT 'Webhook/Cron 重复投递去重；MANUAL 的 trigger_ref 为 NULL，允许多条',
  KEY `idx_pipeline_env_status` (`pipeline_id`, `env_code`, `status`) COMMENT '列表筛选 + 同流水线互斥判断',
  KEY `idx_status_create` (`status`, `create_time`) COMMENT '补偿扫描：超阈值仍为 PENDING 的记录',
  KEY `idx_create_time` (`create_time`) COMMENT '列表默认排序、归档任务',
  KEY `idx_parent_execution` (`parent_execution_id`) COMMENT '重试链查询',
  KEY `idx_source_release` (`source_release_id`) COMMENT '快照被回滚引用情况',
  KEY `idx_triggered_by` (`triggered_by`, `create_time`) COMMENT '我的执行列表'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='流水线执行记录';

-- -------------------------------------------------------------------------------------
-- 4. pipeline_stage_log  阶段记录（幂等基础表，一次执行固定六行）
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pipeline_stage_log` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `execution_id` BIGINT UNSIGNED NOT NULL                COMMENT '执行ID，关联 pipeline_execution.id',
  `stage_code`   VARCHAR(32)     NOT NULL                COMMENT '阶段编码：FETCH/REVIEW/PACKAGE/IMAGE_BUILD/IMAGE_PUSH/DEPLOY',
  `stage_name`   VARCHAR(64)     NOT NULL                COMMENT '阶段名称（快照，防显示名变更影响历史）',
  `seq`          TINYINT UNSIGNED NOT NULL               COMMENT '执行顺序 1-6，固定不可前移',
  `status`       VARCHAR(16)     NOT NULL DEFAULT 'NOT_STARTED' COMMENT '阶段状态：NOT_STARTED/RUNNING/SUCCESS/SKIPPED/FAILED',
  `required`     TINYINT         NOT NULL DEFAULT 1      COMMENT '是否启用：1启用 0关闭。关闭的阶段直接置 SKIPPED',
  `exit_code`    INT                      DEFAULT NULL   COMMENT '进程退出码；超时失败固定写 -1；SKIPPED 为 NULL',
  `error_code`   VARCHAR(32)              DEFAULT NULL   COMMENT '阶段失败错误码',
  `error_msg`    VARCHAR(1024)            DEFAULT NULL   COMMENT '失败摘要（脱敏后，最长 200 字展示，全文在日志）',
  `log_dir`      VARCHAR(512)             DEFAULT NULL   COMMENT '日志分片目录（存目录不存单文件），相对路径 workDir/{executionId}/{stageCode}/',
  `log_size`     BIGINT UNSIGNED NOT NULL DEFAULT 0      COMMENT '日志总字节数，用于前端计算分片数',
  `log_lines`    INT UNSIGNED    NOT NULL DEFAULT 0      COMMENT '日志总行数',
  `seq_no_start` BIGINT UNSIGNED          DEFAULT NULL   COMMENT '本阶段首行全局行号，跨阶段连续',
  `start_time`   DATETIME(3)              DEFAULT NULL   COMMENT '阶段开始时间',
  `end_time`     DATETIME(3)              DEFAULT NULL   COMMENT '阶段结束时间',
  `duration_ms`  BIGINT UNSIGNED          DEFAULT NULL   COMMENT '阶段耗时毫秒',
  `create_time`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_execution_stage` (`execution_id`, `stage_code`) COMMENT '同一执行不许出现重复阶段记录，幂等的基础',
  KEY `idx_execution_seq` (`execution_id`, `seq`) COMMENT '按序读取阶段（步骤条）',
  KEY `idx_status` (`status`) COMMENT '阶段失败统计'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='执行阶段记录';

-- -------------------------------------------------------------------------------------
-- 5. pipeline_release  版本快照（只增不改，永久保留，不参与归档）
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pipeline_release` (
  `id`                BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `pipeline_id`       BIGINT UNSIGNED NOT NULL                COMMENT '流水线ID，关联 pipeline_definition.id',
  `pipeline_key`      VARCHAR(64)     NOT NULL                COMMENT '流水线标识冗余',
  `env_code`          VARCHAR(16)     NOT NULL                COMMENT '发布环境，关联 pipeline_env.env_code',
  `execution_id`      BIGINT UNSIGNED NOT NULL                COMMENT '产生该快照的执行ID；回滚快照指向回滚执行记录',
  `source_release_id` BIGINT UNSIGNED          DEFAULT NULL   COMMENT '回滚快照的来源快照ID，形成快照链；正常发布为 NULL',
  `version`           VARCHAR(64)     NOT NULL                COMMENT '版本号',
  `build_no`          INT UNSIGNED             DEFAULT NULL   COMMENT '对应构建号',
  `image`             VARCHAR(512)    NOT NULL                COMMENT '镜像地址 image:tag，回滚直接使用',
  `image_tag`         VARCHAR(128)    NOT NULL                COMMENT '镜像 tag 单列，便于清理与比对',
  `image_digest`      VARCHAR(128)             DEFAULT NULL   COMMENT '镜像 digest（sha256:...），回滚校验以 digest 为准，tag 可变而 digest 不可变',
  `jar_path`         VARCHAR(512)             DEFAULT NULL   COMMENT '产物 jar 相对路径引用，平台不承担制品库职责',
  `build_duration_ms` BIGINT UNSIGNED          DEFAULT NULL   COMMENT '构建耗时毫秒',
  `released_by`       BIGINT UNSIGNED          DEFAULT NULL   COMMENT '发布人，关联 sys_user.id',
  `release_time`      DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '发布时间',
  `remark`            VARCHAR(256)    NOT NULL DEFAULT ''     COMMENT '备注',
  `create_time`       DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_pipeline_env_version` (`pipeline_id`, `env_code`, `version`) COMMENT '同环境同版本只允许一条快照',
  KEY `idx_execution` (`execution_id`) COMMENT '快照与执行记录关联',
  KEY `idx_env` (`env_code`) COMMENT '按环境查看版本历史',
  KEY `idx_pipeline_env_time` (`pipeline_id`, `env_code`, `release_time`) COMMENT '版本历史分页',
  KEY `idx_source_release` (`source_release_id`) COMMENT '快照链追溯'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='版本快照（只增不改）';

-- -------------------------------------------------------------------------------------
-- 6. pipeline_approval  审批记录
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pipeline_approval` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `execution_id`   BIGINT UNSIGNED NOT NULL                COMMENT '执行ID，关联 pipeline_execution.id',
  `stage_code`     VARCHAR(32)     NOT NULL DEFAULT 'DEPLOY' COMMENT '审批闸门所处阶段，当前固定 DEPLOY',
  `round`          TINYINT UNSIGNED NOT NULL DEFAULT 1      COMMENT '审批轮次，重试产生新执行则重新计轮',
  `applicant_id`   BIGINT UNSIGNED          DEFAULT NULL   COMMENT '触发人ID（申请方），关联 sys_user.id；用于“审批人不能是触发人”校验',
  `approver_id`    BIGINT UNSIGNED          DEFAULT NULL   COMMENT '审批人ID，关联 sys_user.id；待审批时为指派对象，处理后可空',
  `decision`       VARCHAR(16)     NOT NULL DEFAULT 'PENDING' COMMENT '审批结论：PENDING/APPROVED/REJECTED',
  `comment`        VARCHAR(512)             DEFAULT NULL   COMMENT '审批意见；驳回时必填',
  `apply_time`     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '申请时间',
  `decide_time`    DATETIME(3)              DEFAULT NULL   COMMENT '处理时间',
  `expire_time`    DATETIME(3)              DEFAULT NULL   COMMENT '超时时间；为空表示不超时',
  `create_time`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_execution_stage_round` (`execution_id`, `stage_code`, `round`) COMMENT '同一执行同一阶段同一轮只允许一张审批单',
  KEY `idx_execution` (`execution_id`) COMMENT '按执行查审批',
  KEY `idx_approver_decision` (`approver_id`, `decision`, `apply_time`) COMMENT '我的待办/已办列表',
  KEY `idx_decision_time` (`decision`, `apply_time`) COMMENT '超时扫描'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='审批记录';

-- -------------------------------------------------------------------------------------
-- 7. pipeline_credential  凭证（密文存储，Worker 按 credential_ref 取用）
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `pipeline_credential` (
  `id`             BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `credential_ref` VARCHAR(128)    NOT NULL                COMMENT '凭证引用名，格式 provider:name，如 git:prod-repo、docker:harbor、ssh:test-host；全表唯一',
  `cred_type`      VARCHAR(16)     NOT NULL                COMMENT '类型：GIT_SSH/GIT_HTTPS/REGISTRY/KUBECONFIG/SSH_HOST/SONAR_TOKEN',
  `username`       VARCHAR(128)             DEFAULT NULL   COMMENT '账号；SSH 私钥类可为空',
  `secret_cipher`  VARBINARY(4096) NOT NULL                COMMENT '密文（AES-256-GCM，密文与 IV 分离存储）',
  `secret_iv`      VARBINARY(32)   NOT NULL                COMMENT '加密 IV / nonce',
  `secret_version` SMALLINT UNSIGNED NOT NULL DEFAULT 1    COMMENT '密钥版本，支持主密钥轮换后平滑解密',
  `fingerprint`    VARCHAR(64)              DEFAULT NULL   COMMENT '密文摘要，用于校验完整性、判断是否变更',
  `owner_id`       BIGINT UNSIGNED          DEFAULT NULL   COMMENT '负责人，关联 sys_user.id',
  `enabled`        TINYINT         NOT NULL DEFAULT 1      COMMENT '是否启用：1启用。停用后引用它的流水线触发即失败',
  `remark`         VARCHAR(256)    NOT NULL DEFAULT ''     COMMENT '备注',
  `create_time`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time`    DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_credential_ref` (`credential_ref`) COMMENT '引用名唯一，Worker 侧按名取用',
  KEY `idx_cred_type` (`cred_type`) COMMENT '按类型筛选',
  KEY `idx_owner` (`owner_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='凭证（密文）';

-- -------------------------------------------------------------------------------------
-- 8. sys_user  用户与角色
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_user` (
  `id`              BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `username`        VARCHAR(64)     NOT NULL                COMMENT '登录名，唯一',
  `password_hash`   VARCHAR(100)    NOT NULL                COMMENT 'BCrypt 密文（强度 10）',
  `display_name`    VARCHAR(64)     NOT NULL                COMMENT '显示名',
  `email`           VARCHAR(128)             DEFAULT NULL   COMMENT '邮箱，用于审批通知',
  `phone`           VARCHAR(32)              DEFAULT NULL   COMMENT '手机号，用于审批通知',
  `role_code`       VARCHAR(32)     NOT NULL DEFAULT 'VIEWER' COMMENT '角色：ADMIN系统管理员/DEVELOPER开发者/APPROVER审批人/VIEWER只读。单角色模型',
  `status`          TINYINT         NOT NULL DEFAULT 1      COMMENT '账号状态：1正常 0停用',
  `last_login_time` DATETIME(3)              DEFAULT NULL   COMMENT '最后登录时间',
  `create_time`     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time`     DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_username` (`username`),
  UNIQUE KEY `uk_email` (`email`) COMMENT '邮箱唯一，避免通知错投',
  KEY `idx_role_status` (`role_code`, `status`) COMMENT '按角色筛选审批人'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='用户与角色';

-- 初始账号：四个角色各一条，便于 B1「四种角色可登录」直接验收。
-- 密文为 BCrypt（强度 10），与 application 中 BCryptPasswordEncoder(10) 同实现，已回验通过。
-- 初始口令仅用于首次登录，部署后必须立即在「用户管理」中重置。
INSERT INTO `sys_user` (`username`,`password_hash`,`display_name`,`email`,`phone`,`role_code`,`status`) VALUES
 ('admin','$2a$10$C8YnSExbP60lqMvwAwX4CuGZ3saq0b4.FC6qjCpGk1R4U4XlCpPXS','系统管理员','admin@example.com',NULL,'ADMIN',1),
 ('developer','$2a$10$Tzw3vvpBQjbTKaikYAELEOuskrWG9xA2fJlbM0wR79YrUDkZsF2qa','开发者示例','developer@example.com',NULL,'DEVELOPER',1),
 ('approver','$2a$10$koN21FqlROaZiuAp7xV4xOEdRSI21mt9mXBhP.Ocit49JrbYoyftu','审批人示例','approver@example.com',NULL,'APPROVER',1),
 ('viewer','$2a$10$9jc3sGDygy3VmUMlbEPsZ.Paua70OniEZBZatuRFA8xgNNVChlhPe','只读用户','viewer@example.com',NULL,'VIEWER',1)
ON DUPLICATE KEY UPDATE `password_hash`=VALUES(`password_hash`), `display_name`=VALUES(`display_name`),
                        `role_code`=VALUES(`role_code`), `status`=VALUES(`status`);

-- -------------------------------------------------------------------------------------
-- 9. sys_config  平台级配置（键值对，值可为 JSON）
-- -------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS `sys_config` (
  `id`           BIGINT UNSIGNED NOT NULL AUTO_INCREMENT COMMENT '主键',
  `config_key`   VARCHAR(64)     NOT NULL                COMMENT '配置键，见初始化数据',
  `config_value` TEXT            NOT NULL                COMMENT '配置值；value_type=JSON 时为 JSON 文本',
  `value_type`   VARCHAR(16)     NOT NULL DEFAULT 'STRING' COMMENT '值类型：STRING/INT/BOOL/JSON',
  `description`  VARCHAR(256)    NOT NULL DEFAULT ''     COMMENT '说明',
  `editable`     TINYINT         NOT NULL DEFAULT 1      COMMENT '是否允许后台修改：1是 0否（0 表示仅部署时通过环境变量覆盖）',
  `update_by`    BIGINT UNSIGNED          DEFAULT NULL   COMMENT '最后修改人',
  `create_time`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) COMMENT '创建时间',
  `update_time`  DATETIME(3)     NOT NULL DEFAULT CURRENT_TIMESTAMP(3) ON UPDATE CURRENT_TIMESTAMP(3) COMMENT '更新时间',
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_config_key` (`config_key`),
  KEY `idx_value_type` (`value_type`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='平台级配置';

INSERT INTO `sys_config` (`config_key`,`config_value`,`value_type`,`description`,`editable`) VALUES
 ('platform.vars','[]','JSON','平台级变量：[{"key","value","encrypted","description"}]',1),
 ('execution.maxConcurrent','3','INT','全局同时运行执行数上限（Redis 计数闸门阈值）',1),
 ('execution.compensateThresholdSeconds','120','INT','PENDING 超过该秒数由补偿任务重新投递',1),
 ('execution.mutexRetryDelaySeconds','30','INT','同流水线互斥锁未获取时，执行延迟重试秒数',1),
 ('worker.concurrency','1','INT','单 Worker 本地并发信号量，默认 1',1),
 ('worker.prefetch','1','INT','消费者 prefetch，默认 1（单 Worker 串行）',0),
 ('approval.enforceDifferentApprover','true','BOOL','审批人与触发人必须不同；关闭后允许同一人审批',1),
 ('release.autoRollbackOnFailure','false','BOOL','健康检查失败后是否自动回退到更早版本',1),
 ('release.healthCheck.timeoutSeconds','60','INT','部署健康检查超时秒数',1),
 ('release.healthCheck.intervalSeconds','5','INT','健康检查轮询间隔秒数',1),
 ('retention.executionMonths','6','INT','执行与阶段记录保留月数，超期归档并删除日志分片',1),
 ('stage.log.shardSizeMb','4','INT','单日志分片大小 MB',0),
 ('stage.timeout.killWaitSeconds','10','INT','SIGTERM 后等待强杀秒数',0),
 ('queue.retryDelaysSeconds','[60,300,900]','JSON','基础设施异常重投间隔（秒），数组长度即最大重试次数',0),
 ('webhook.allowIps','[]','JSON','Webhook 来源 IP 白名单，空表示不限制',1),
 ('security.jwt.expireMinutes','120','INT','访问令牌有效期分钟',0),
 ('security.jwt.refreshExpireDays','7','INT','刷新令牌有效期天',0)
ON DUPLICATE KEY UPDATE `description`=VALUES(`description`), `value_type`=VALUES(`value_type`);

-- -------------------------------------------------------------------------------------
-- 附录A：stage_config JSON 结构（六键固定，顺序即执行顺序）
-- -------------------------------------------------------------------------------------
-- {
--   "FETCH":       {"enabled":true,"timeoutMinutes":10,"autoRetryCount":0,
--                   "params":{"refType":"BRANCH","refValue":"main","depth":1,
--                             "credentialRef":"git:prod-repo","submodules":false}},
--   "REVIEW":      {"enabled":true,"timeoutMinutes":20,"autoRetryCount":0,
--                   "params":{"tool":"SONAR","projectKey":"demo-service",
--                             "gateWaitSeconds":120,"credentialRef":"sonar:default"}},
--   "PACKAGE":     {"enabled":true,"timeoutMinutes":30,"autoRetryCount":0,
--                   "params":{"tool":"MAVEN","jdkVersion":"17","goals":["clean","package","-DskipTests"],
--                             "artifactPath":"target/*.jar"}},
--   "IMAGE_BUILD": {"enabled":true,"timeoutMinutes":20,"autoRetryCount":0,
--                   "params":{"dockerfile":"Dockerfile","contextDir":".","imageRepo":"harbor.example.com/demo/service",
--                             "buildArgs":{"PROFILE":"prod"}}},
--   "IMAGE_PUSH":  {"enabled":true,"timeoutMinutes":15,"autoRetryCount":1,
--                   "params":{"credentialRef":"docker:harbor","repository":"harbor.example.com/demo/service"}},
--   "DEPLOY":      {"enabled":true,"timeoutMinutes":15,"autoRetryCount":0,
--                   "params":{"mode":"K8S","credentialRef":"k8s:staging",
--                             "k8s":{"namespace":"demo","deployment":"demo-service","container":"app"},
--                             "ssh":{"host":"10.0.0.1","port":22,"user":"deploy","credentialRef":"ssh:staging",
--                                    "releaseDir":"/opt/app","startCommand":"sh /opt/app/start.sh {{version}}"},
--                             "healthCheck":{"type":"HTTP","path":"/actuator/health","port":8080,
--                                            "expectCode":200,"timeoutSeconds":60,"retries":6},
--                             "existingImage":""}}
-- }
--
-- 规则（服务端校验，非前端提示）：
--   IMAGE_BUILD.enabled=false 或 IMAGE_PUSH.enabled=false 时，DEPLOY.params.existingImage 必填且匹配 ^[^/\s]+(/[^/\s]+)*:[A-Za-z0-9._-]+$
--   FETCH.enabled=false 时，params.refType 必须为 FIXED 且 params.fixedVersion 非空
--   六键必须齐全且 FETCH < REVIEW < PACKAGE < IMAGE_BUILD < IMAGE_PUSH < DEPLOY
-- =====================================================================================
-- （注：内容由AI生成）
