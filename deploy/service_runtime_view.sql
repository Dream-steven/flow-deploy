-- =============================================================
-- FlowDeploy 服务运行视图模块 DDL
-- 对应开发方案 V1.3 附录 A，建在 cicd 库，utf8mb4 / InnoDB
-- =============================================================

CREATE TABLE IF NOT EXISTS service_instance (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  service_code VARCHAR(64) NOT NULL COMMENT '服务业务标识，小写',
  service_name VARCHAR(128) NOT NULL COMMENT '展示名称',
  env_code VARCHAR(32) NOT NULL COMMENT '环境',
  project_name VARCHAR(128) DEFAULT NULL COMMENT '所属项目',
  deploy_type TINYINT NOT NULL DEFAULT 2 COMMENT '1SSH 2Docker主机 3K8s',
  target_host VARCHAR(64) NOT NULL COMMENT '目标主机或集群标识',
  target_ref VARCHAR(160) NOT NULL COMMENT '容器名或namespace/deployment',
  container_name VARCHAR(128) DEFAULT NULL COMMENT 'K8s容器名',
  health_url VARCHAR(256) DEFAULT NULL COMMENT '健康检查地址',
  current_image VARCHAR(256) DEFAULT NULL COMMENT '当前镜像与tag',
  worker_tag VARCHAR(64) NOT NULL COMMENT '采集节点标签',
  pipeline_id BIGINT DEFAULT NULL COMMENT '来源流水线',
  owner VARCHAR(64) DEFAULT NULL COMMENT '负责人',
  notify_config JSON DEFAULT NULL COMMENT '服务级通知配置',
  current_status TINYINT NOT NULL DEFAULT 0 COMMENT '当前状态',
  last_report_time DATETIME DEFAULT NULL COMMENT '最近上报时间',
  last_change_time DATETIME DEFAULT NULL COMMENT '状态变更时间',
  enabled TINYINT NOT NULL DEFAULT 1 COMMENT '1启用 0停用',
  remark VARCHAR(255) DEFAULT NULL COMMENT '备注',
  create_by BIGINT NOT NULL DEFAULT 0 COMMENT '创建人，0为系统',
  update_by BIGINT DEFAULT NULL COMMENT '修改人',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_env_service (env_code, service_code),
  KEY idx_env_status (env_code, current_status),
  KEY idx_worker_tag (worker_tag)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='服务台账';

CREATE TABLE IF NOT EXISTS service_status_snapshot (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  service_id BIGINT NOT NULL COMMENT '服务ID',
  env_code VARCHAR(32) NOT NULL COMMENT '环境',
  collected_at DATETIME NOT NULL COMMENT '采集时间',
  status TINYINT NOT NULL COMMENT '归一化状态码',
  image VARCHAR(256) DEFAULT NULL COMMENT '实际运行镜像',
  restart_count INT NOT NULL DEFAULT 0 COMMENT '累计重启次数',
  started_at DATETIME DEFAULT NULL COMMENT '本次启动时间',
  health_code SMALLINT DEFAULT NULL COMMENT '健康检查状态码',
  health_latency_ms INT DEFAULT NULL COMMENT '健康检查耗时ms',
  cpu_percent DECIMAL(5,2) DEFAULT NULL COMMENT 'CPU占比',
  mem_used_mb INT DEFAULT NULL COMMENT '内存占用MB',
  detail TEXT DEFAULT NULL COMMENT '原始摘要',
  collector VARCHAR(64) DEFAULT NULL COMMENT '采集节点',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  PRIMARY KEY (id),
  KEY idx_service_time (service_id, collected_at),
  KEY idx_env_time (env_code, collected_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='服务状态快照';

CREATE TABLE IF NOT EXISTS service_operation_log (
  id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键',
  service_id BIGINT NOT NULL COMMENT '服务ID',
  env_code VARCHAR(32) NOT NULL COMMENT '环境',
  target_ref VARCHAR(160) DEFAULT NULL COMMENT '操作时目标快照',
  operation VARCHAR(32) NOT NULL COMMENT 'restart/stop/start/log_session/log_download',
  operator BIGINT NOT NULL COMMENT '操作人',
  reason VARCHAR(255) DEFAULT NULL COMMENT '理由',
  result TINYINT NOT NULL DEFAULT 0 COMMENT '0进行中 1成功 2失败',
  message VARCHAR(512) DEFAULT NULL COMMENT '结果摘要或文件路径',
  request_id VARCHAR(64) NOT NULL COMMENT '请求追踪UUID',
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  finish_time DATETIME DEFAULT NULL COMMENT '结束时间',
  PRIMARY KEY (id),
  UNIQUE KEY uk_request (request_id),
  KEY idx_service_op (service_id, create_time),
  KEY idx_operator (operator, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='服务操作审计';
