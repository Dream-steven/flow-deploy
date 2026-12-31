# FlowDeploy · 轻量级 CI/CD 流水线平台

FlowDeploy 是一个用 Spring Boot 3 + Vue 3 写的轻量级 CI/CD 平台：它自己就是一个「流水线即服务」的实现——代码从拉取、静态评审、打包、构建镜像、推送镜像到 SSH 部署，六个阶段全部由平台真实执行，执行日志毫秒级实时推送到浏览器；同时提供审批、版本快照回滚、服务运行视图等配套能力。整个平台可以用它自己的流水线构建并部署自己（自举）。

> 说明：仓库中不包含任何真实口令、内网地址与设计文档，所有外部依赖的地址与凭据均通过环境变量注入。

---

## 功能特性

- **多角色权限模型**：ADMIN（系统管理员）/ DEVELOPER（开发者）/ APPROVER（审批人）/ VIEWER（只读），接口级角色 + 数据范围校验。系统管理员拥有最高审批权，避免终审无人可批导致流水线发不出去。
- **流水线定义**：Web 表单化配置六阶段参数，支持分支/Commit/Tag 触发、Webhook（HMAC 校验）、定时触发、并发闸门与同流水线互斥。
- **六阶段真实执行**：FETCH → REVIEW → PACKAGE → IMAGE_BUILD → IMAGE_PUSH → DEPLOY，每阶段支持超时、失败重试（从失败阶段续跑）。
- **毫秒级执行日志**：Worker 把阶段日志按行写入共享目录，经 WebSocket(STOMP) 实时推送；支持按阶段切换、级别过滤、跟随/暂停、清屏与复制。
- **审批中心**：生产环境或指定阶段可要求人工审批，审批通过后从暂停点继续执行；支持驳回、加签与审批留痕。
- **版本历史与回滚**：每次部署完成自动生成版本快照（镜像 + 配置 + 执行信息），支持按版本回滚并记录操作日志。
- **服务运行视图**：服务台账 + 状态采集（Worker 每 30s 拉取清单、Docker inspect + HTTP 健康探测并上报）、状态曲线、健康检查、重启/停止等运维操作。
- **凭证管理**：Git / SSH / 镜像仓库凭证集中托管，AES 加密落库，列表与日志侧做掩码展示，Worker 侧按 `credentialRef` 即时解密使用。
- **平台内自带使用说明**，新接手的人不用问人也能跑通。

---

## 系统架构

```mermaid
flowchart LR
    subgraph Browser["浏览器 (Vue 3 SPA)"]
        UI["页面 / 组件"]
        WS["STOMP 客户端"]
    end

    subgraph API["cicd-api :8080"]
        CTRL["REST Controller"]
        SEC["JWT + 角色权限"]
        CORE1["Execution / Approval / Credential"]
        PUSH["WebSocket 推送"]
    end

    subgraph MQ["RabbitMQ"]
        Q["cicd.exec.queue"]
        DLQ["cicd.dead.queue（死信）"]
    end

    subgraph WORKER["cicd-worker :8090"]
        CONSUMER["ExecutionConsumer"]
        EXEC["阶段执行器<br/>JGit / PMD / Maven / Docker / SSH"]
        COLLECT["状态采集 Scheduler"]
    end

    subgraph INFRA["基础设施"]
        DB[("MySQL 8")]
        REDIS[("Redis")]
        REG["Registry :5000"]
        HOST["目标主机 / Docker"]
    end

    UI --> CTRL
    WS <--> PUSH
    CTRL --> CORE1 --> DB
    CORE1 --> REDIS
    CORE1 --> Q --> CONSUMER
    CONSUMER --> EXEC
    EXEC --> HOST
    EXEC --> REG
    EXEC --> DB
    CONSUMER --> DLQ
    COLLECT --> HOST
    COLLECT --> DB
    PUSH --> REDIS
```

- **api**：面向浏览器的 REST 服务，负责定义、执行、审批、凭证、服务台账等写操作，把执行消息投递到 MQ。
- **worker**：消费执行消息，真正跑六个阶段；日志写入共享目录（api 挂同一卷）并通过 STOMP 广播；同时负责服务状态采集与上报。
- **web**：Nginx 托管的静态前端，`/api`、`/ws` 反向代理到 api。

---

## 技术栈

| 分层 | 技术选型 |
| --- | --- |
| 后端框架 | Java 17、Spring Boot 3.2.5、Spring MVC、Spring AMQP、Spring WebSocket(STOMP) |
| 持久化 | MyBatis-Plus 3.5.7、MySQL 8 |
| 缓存/分布式锁 | Redis、Redisson 3.27.2 |
| 消息 | RabbitMQ（业务队列 + 死信队列 + 延迟插件） |
| 认证授权 | JWT（jjwt 0.12.5）、BCrypt、接口级角色校验 |
| 执行引擎 | JGit（拉代码）、PMD（REVIEW）、Maven（PACKAGE）、docker-java / docker CLI（镜像）、JSch（SSH 部署）、fabric8（K8s 预留） |
| 前端 | Vue 3.4、TypeScript 5、Vite 5、Element Plus、Pinia、Vue Router、ECharts 5、xterm 5、@stomp/stompjs |
| 部署 | Docker、Nginx、私有 Registry |

---

## 模块说明

| 模块 | 职责 |
| --- | --- |
| `platform-cicd/cicd-common` | 通用常量、错误码、工具类、加解密与掩码、消息体定义 |
| `platform-cicd/cicd-dao` | Entity / Mapper，MyBatis-Plus 持久层 |
| `platform-cicd/cicd-core` | 领域核心：流水线定义、执行状态机、审批、凭证、版本快照、服务台账、队列投递 |
| `platform-cicd/cicd-api` | REST 接口、安全过滤器、WebSocket 推送、全局异常与统一响应 |
| `platform-cicd/cicd-worker` | 执行消费者、六阶段执行器、死信处理、日志会话、服务状态采集 |
| `frontend` | Vue 3 单页应用：总览、流水线、执行记录、审批中心、版本历史、服务运行、凭证、系统设置 |

目录结构（节选）：

```
flow-deploy/
├── platform-cicd/
│   ├── cicd-common/      # 常量、错误码、工具、加解密
│   ├── cicd-dao/         # 实体与 Mapper
│   ├── cicd-core/        # 领域服务（执行/审批/凭证/服务台账…）
│   ├── cicd-api/         # REST + WebSocket + 安全
│   │   └── Dockerfile
│   └── cicd-worker/      # 六阶段执行引擎 + 状态采集
│       └── Dockerfile
├── frontend/             # Vue 3 前端（Dockerfile 为多阶段构建 + Nginx）
├── deploy/               # 服务运行视图 DDL、反向代理参考配置
├── schema.sql            # 平台库初始化（表结构 + 基础数据）
└── pom.xml               # 根聚合工程
```

---

## 快速开始

### 1. 环境要求

| 组件 | 版本 |
| --- | --- |
| JDK | 17+ |
| Maven | 3.9+ |
| Node.js | 20+ |
| MySQL | 8.0（库名默认 `cicd`） |
| Redis | 6+ |
| RabbitMQ | 3.12+（建议启用 `rabbitmq_delayed_message_exchange`） |
| Docker | 20+（构建/推送镜像、部署容器阶段需要） |

### 2. 初始化数据库

```bash
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS cicd DEFAULT CHARACTER SET utf8mb4;"
mysql -uroot -p cicd < schema.sql              # 平台表 + 基础数据
mysql -uroot -p cicd < deploy/service_runtime_view.sql   # 服务运行视图三张表
```

### 3. 配置运行参数（不要改仓库里的 yml）

仓库中的 `application.yml` 只包含 `${ENV:默认值}` 占位，真实值用环境变量或本地覆盖文件传入：

- 方式 A（推荐）：设置环境变量后启动；
- 方式 B：在 `src/main/resources/` 下新建 `application-local.yml`（已被 `.gitignore` 忽略），用 `--spring.profiles.active=local` 启动。

| 环境变量 | 说明 | 默认 |
| --- | --- | --- |
| `DB_HOST` / `DB_PORT` / `DB_NAME` | MySQL 地址与库名 | `localhost` / `3306` / `cicd` |
| `DB_USERNAME` / `DB_PASSWORD` | MySQL 账号口令 | `root` / 空 |
| `REDIS_HOST` / `REDIS_PORT` / `REDIS_PASSWORD` | Redis 连接 | `localhost` / `6379` / 空 |
| `RABBITMQ_HOST` / `RABBITMQ_PORT` | RabbitMQ 连接 | `localhost` / `5672` |
| `RABBITMQ_USER` / `RABBITMQ_PASSWORD` | RabbitMQ 账号口令 | `guest` / `guest` |
| `CICD_JWT_SECRET` | JWT 签名密钥（生产必改） | 开发占位值 |
| `CICD_CRYPTO_MASTER_KEY` | 凭证加密主密钥，32 字节的 Base64（生产必改） | 开发占位值 |
| `CICD_SERVICE_HMAC_SECRET` | api/worker 内部调用 HMAC 密钥（生产必改） | 开发占位值 |
| `CICD_LOG_WORK_DIR` | 阶段日志目录，api 与 worker 必须指向同一存储 | `./workdir` |
| `CICD_API_BASE_URL` | worker 回调 api 的地址 | `http://localhost:8080` |
| `DOCKER_HOST_TCP` | 镜像算子使用的 Docker daemon | `tcp://localhost:2375` |
| `CICD_WORKER_ID` / `CICD_WORKER_TAG` | Worker 标识，用于服务状态采集过滤 | `worker-1` / `docker-worker-1` |
| `CICD_REVIEW_TOOL` | REVIEW 阶段静态分析工具：`pmd`/`checkstyle`/`spotbugs`/`none` | `pmd` |
| `CICD_IMAGE_MODE` | 镜像算子实现：`java`（docker-java）/ `cli`（docker 命令） | `java` |

### 4. 启动

```bash
# 编译（仓库根目录）
mvn -DskipTests package

# 后端 API
java -jar platform-cicd/cicd-api/target/cicd-api-1.0.0-SNAPSHOT.jar

# Worker（日志目录必须与 api 相同）
java -jar platform-cicd/cicd-worker/target/cicd-worker-1.0.0-SNAPSHOT.jar

# 前端开发模式（默认代理 /api、/ws 到本地 8080）
cd frontend && npm ci && npm run dev   # http://localhost:5173
```

生产前端构建：`cd frontend && npm run build`，产物 `dist/` 交给 Nginx。

### 5. 默认账号

初始化脚本内置一个系统管理员账号 `admin`（口令为 BCrypt 密文，定义在 `schema.sql` 的种子数据中）。**首次登录请立刻修改口令**，生产环境务必替换默认值。

---

## 流水线六阶段

| 阶段 | 作用 | 关键参数 |
| --- | --- | --- |
| FETCH | JGit 克隆/检出代码，支持分支、Commit、Tag | 分支/ref、凭证引用、浅克隆深度 |
| REVIEW | 轻量静态分析（PMD/Checkstyle/SpotBugs），产出问题清单 | 工具、规则集、失败阈值 |
| PACKAGE | Maven 打包，产出 jar/war 或前端构建产物 | 构建命令、JDK、跳过测试 |
| IMAGE_BUILD | 按 Dockerfile 构建镜像并打 tag | 构建上下文目录、Dockerfile 路径、镜像名与 tag |
| IMAGE_PUSH | 推送到私有 Registry 并校验 | 仓库地址、凭证引用、tag 策略 |
| DEPLOY | SSH 远程部署：替换容器 / 挂载卷 / 健康检查 | 目标主机、容器名、网络模式、卷挂载、健康检查 URL 与超时 |

执行特性：

- 阶段超时（默认 15 分钟）与失败重试（从失败阶段续跑，已完成阶段产物复用）；
- 生产环境可挂审批闸门，通过后从暂停点继续；
- 失败重试耗尽的消息进入死信队列，标记「需人工处理」并告警，不自动重投；人工取消或后续成功会清除该标记。

---

## 服务运行视图

- **台账**：服务编码、环境、部署方式、目标主机/容器、健康检查地址、当前镜像、负责人等；
- **自动登记**：流水线 DEPLOY 成功后自动写入/更新台账，健康检查端口取 `healthCheck.port`；
- **状态采集**：Worker 每 30 秒拉取本 tag 下的服务清单，做 Docker inspect + HTTP 健康探测后批量上报；
- **状态码**：`2` 运行中、`3` 异常、`4` 部署中、`5` 重启中、`6` 已停止、`9` 未上报；
- **运维操作**：重启 / 停止 / 重新采集，操作留痕到 `service_operation_log`。

---

## 容器化部署

三个镜像均已提供多阶段 Dockerfile：

```bash
# API / Worker：Maven 构建 + JRE 运行
docker build -t registry.local/flowdeploy/cicd-api:latest -f platform-cicd/cicd-api/Dockerfile .
docker build -t registry.local/flowdeploy/cicd-worker:latest -f platform-cicd/cicd-worker/Dockerfile .

# 前端：Node 构建 + Nginx 托管
docker build -t registry.local/flowdeploy/cicd-web:latest -f frontend/Dockerfile frontend
```

运行要点：

- api 与 worker **必须挂载同一个日志目录**（`CICD_LOG_WORK_DIR`），否则执行日志读不到；
- worker 需要访问 Docker daemon（`DOCKER_HOST_TCP`）和目标主机的 SSH；
- 健康检查：api `GET /api/v1/health`（8080）、worker `GET /actuator/health`（8090）、web `GET /`（80）。

---

## 主要接口

| 方法 | 路径 | 说明 |
| --- | --- | --- |
| POST | `/api/v1/auth/login` | 登录，返回 `accessToken` |
| GET | `/api/v1/pipelines` | 流水线列表 |
| POST | `/api/v1/pipelines/{id}/executions` | 触发执行（`envCode` / `refType` / `refValue`） |
| GET | `/api/v1/executions/{id}` · `/stages` | 执行详情与阶段状态 |
| GET | `/api/v1/executions/{id}/stages/{stageCode}/logs` | 阶段日志（分页/增量） |
| POST | `/api/v1/executions/{id}/cancel` · `/retry` | 取消 / 从失败阶段重试 |
| GET | `/api/v1/dashboard/summary` | 总览指标（`from` / `to` 必填） |
| GET | `/api/v1/service/instances` | 服务台账 |

统一响应结构：`{ code, message, data, traceId }`，成功码 `COMMON_0000`。

---

## 安全说明

- 仓库不含任何真实口令、内网 IP 与设计文档；含口令的配置文件（`application-local.yml`、`settings.xml`、令牌文件等）已在 `.gitignore` 中忽略。
- 凭证（Git/SSH/镜像仓库）AES 加密落库，接口返回与日志输出均做掩码；Worker 使用前按 `credentialRef` 解密。
- Webhook 触发走 HMAC-SHA256 校验；api 与 worker 的内部回调同样带 HMAC。
- 前端只持有 JWT，不保存任何第三方凭据。
- **部署到生产前请务必替换** `CICD_JWT_SECRET`、`CICD_CRYPTO_MASTER_KEY`、`CICD_SERVICE_HMAC_SECRET` 与默认管理员口令。

---

## 已知限制

- 仅支持 Docker 部署目标，K8s 适配层（fabric8）预留未启用；
- 单 Worker 并发为 1（可调 `CICD_WORKER_CONCURRENCY`），跨主机的分布式调度未实现；
- REVIEW 阶段只做轻量静态分析，未接入 SonarQube 等重型工具；
- 前端未做国际化，仅中文。

---

## License

MIT
