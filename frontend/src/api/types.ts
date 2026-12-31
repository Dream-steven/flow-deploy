// ===== 通用 =====
export type RoleCode = 'ADMIN' | 'DEVELOPER' | 'APPROVER' | 'VIEWER'
export type ExecStatus =
  | 'PENDING'
  | 'QUEUED'
  | 'RUNNING'
  | 'WAITING_APPROVAL'
  | 'SUCCESS'
  | 'FAILED'
  | 'CANCELED'
export type StageStatus = 'NOT_STARTED' | 'RUNNING' | 'SUCCESS' | 'SKIPPED' | 'FAILED'
export type ExecType = 'NORMAL' | 'ROLLBACK'
export type TriggerType = 'MANUAL' | 'CRON' | 'WEBHOOK' | 'RETRY'
export type CredType =
  | 'GIT_SSH'
  | 'GIT_HTTPS'
  | 'REGISTRY'
  | 'KUBECONFIG'
  | 'SSH_HOST'
  | 'SONAR_TOKEN'
export type Decision = 'PENDING' | 'APPROVED' | 'REJECTED'
export type StageCode =
  | 'FETCH'
  | 'REVIEW'
  | 'PACKAGE'
  | 'IMAGE_BUILD'
  | 'IMAGE_PUSH'
  | 'DEPLOY'
export type RepoType = 'GITLAB' | 'GITHUB' | 'GITEE' | 'OTHER'
export type DeployMode = 'K8S' | 'SSH'
export type RefType = 'BRANCH' | 'TAG' | 'COMMIT'

export interface ApiResponse<T = unknown> {
  code: string
  legacyCode: string | null
  message: string
  data: T
  traceId: string
  timestamp: string
}

export interface PageQuery {
  page?: number
  size?: number
  sort?: string
}

export interface PageResult<T> {
  list: T[]
  total: number
  page: number
  size: number
  hasNext: boolean
}

// ===== 认证 =====
export interface UserInfo {
  id: number
  username: string
  displayName: string
  email?: string
  phone?: string
  roleCode: RoleCode
  mustChangePassword: boolean
}

export interface LoginResult {
  accessToken: string
  refreshToken: string
  expiresIn: number
  user: UserInfo
}

export interface MeResult extends UserInfo {
  permissions: string[]
}

export interface UserListItem {
  id: number
  username: string
  displayName: string
  email?: string
  phone?: string
  roleCode: RoleCode
  status: number
  lastLoginTime?: string
  createTime: string
}

export interface UserCreateRequest {
  username: string
  displayName: string
  password: string
  email?: string
  phone?: string
  roleCode: RoleCode
}

export interface UserPatchRequest {
  displayName?: string
  email?: string
  phone?: string
  roleCode?: RoleCode
}

export interface ResetPasswordResult {
  tempPassword: string
  mustChangePassword: boolean
}

// ===== 环境 =====
/** 环境：isProduction / enabled 后端以 0/1 返回与校验，故统一用数值 */
export interface Env {
  envCode: string
  envName: string
  isProduction: number
  deployMode: DeployMode
  sortNo: number
  enabled: number
  remark?: string
}

export interface EnvPatchRequest {
  envName?: string
  isProduction?: number
  deployMode?: DeployMode
  sortNo?: number
  enabled?: number
  remark?: string
}

// ===== 平台配置 =====
export interface SysConfig {
  configKey: string
  configValue: string
  valueType: string
  description: string
  /** 后端以 0/1 返回，1 表示可编辑 */
  editable: number
  updateTime: string
}

// ===== 流水线 =====
export interface StageSummary {
  stageCode: StageCode
  enabled: boolean
}

export interface LastExecutionBrief {
  id: number
  status: ExecStatus
  createTime: string
}

export interface PipelineListItem {
  id: number
  pipelineKey: string
  name: string
  repoType: RepoType
  repoUrl: string
  defaultBranch?: string
  ownerId: number
  ownerName: string
  status: number
  stageSummary: StageSummary[]
  lastExecution?: LastExecutionBrief
  createTime: string
}

export interface PipelineVariable {
  key: string
  value: string
  encrypted: boolean
  description?: string
}

export interface NotifyConfig {
  [key: string]: unknown
}

export interface TriggerConfig {
  cron?: string
  cronEnabled?: boolean
  webhookEnabled?: boolean
  webhookSecret?: string
  allowedBranches: string[]
}

export interface StageConfig {
  [stage: string]: Record<string, unknown>
}

export interface PipelineDetail {
  id: number
  pipelineKey: string
  name: string
  description?: string
  repoType: RepoType
  repoUrl: string
  defaultBranch?: string
  credentialRef?: string
  stageConfig: StageConfig
  pipelineVars: PipelineVariable[]
  notifyConfig?: NotifyConfig
  triggerConfig: TriggerConfig
  ownerId: number
  ownerName: string
  status: number
  createTime: string
  updateTime: string
}

export interface PipelineCreateRequest {
  pipelineKey: string
  name: string
  description?: string
  repoType: RepoType
  repoUrl: string
  defaultBranch?: string
  credentialRef?: string
  stageConfig: StageConfig
  pipelineVars?: PipelineVariable[]
  notifyConfig?: NotifyConfig
  triggerConfig: TriggerConfig
}

export interface StageSchemaItem {
  stageCode: StageCode
  stageName: string
  seq: number
  required: boolean
  paramsSchema: Record<string, unknown>
  example?: Record<string, unknown>
}

export interface VariablePreviewRequest {
  envCode: string
  execVars?: Array<{ key: string; value: string }>
}

export interface ResolvedVariable {
  key: string
  valueMasked: string
  source: 'PLATFORM' | 'PIPELINE' | 'EXECUTION'
}

export interface VariablePreviewResult {
  resolved: ResolvedVariable[]
  warnings: string[]
}

// ===== 凭证 =====
export interface CredentialListItem {
  id: number
  credentialRef: string
  credType: CredType
  username?: string
  fingerprint?: string
  ownerId: number
  /** 后端以 0/1 返回 */
  enabled: number
  updateTime: string
}

export interface CredentialCreateRequest {
  credentialRef: string
  credType: CredType
  username?: string
  secret: string
}

export interface CredentialUpdateRequest {
  username?: string
  secret?: string
  enabled?: number
  remark?: string
}

export interface CredentialTestResult {
  success: boolean
  latencyMs: number
  detail: string
}

// ===== 执行 =====
export interface ExecutionListItem {
  id: number
  pipelineId: number
  pipelineKey: string
  pipelineName: string
  envCode: string
  buildNo: number
  status: ExecStatus
  execType: ExecType
  triggerType: TriggerType
  triggeredBy: number
  triggeredByName: string
  currentStage?: StageCode
  version?: string
  image?: string
  needManual: boolean
  startTime?: string
  endTime?: string
  durationMs?: number
  createTime: string
}

export interface StageBrief {
  stageCode: StageCode
  stageName?: string
  seq: number
  status: StageStatus
}

export interface ExecutionApprovalBrief {
  id: number
  decision: Decision
  approverName?: string
  comment?: string
}

export interface ExecutionDetail {
  id: number
  pipelineId: number
  pipelineKey: string
  pipelineName: string
  envCode: string
  buildNo: number
  status: ExecStatus
  execType: ExecType
  triggerType: TriggerType
  triggerRef?: string
  triggeredBy: number
  triggeredByName: string
  parentExecutionId?: number
  sourceReleaseId?: number
  version?: string
  image?: string
  execVars: Array<{ key: string; value: string }>
  currentStage?: StageCode
  needManual: boolean
  cancelReason?: string
  errorCode?: string
  errorMsg?: string
  startTime?: string
  endTime?: string
  durationMs?: number
  createTime: string
  stages: StageBrief[]
  approval?: ExecutionApprovalBrief
}

export interface ExecutionStage {
  stageCode: StageCode
  stageName: string
  seq: number
  status: StageStatus
  required: boolean
  exitCode?: number
  errorCode?: string
  errorMsg?: string
  logSize?: number
  logLines?: number
  shardCount?: number
  startTime?: string
  endTime?: string
  durationMs?: number
}

export interface ExecutionCreateRequest {
  envCode: string
  refType?: RefType
  refValue?: string
  version?: string
  execVars?: Array<{ key: string; value: string }>
  existingImage?: string
  remark?: string
}

export interface ExecutionCreateResult {
  executionId: number
  buildNo: number
  status: ExecStatus
  stageList: Array<{ stageCode: StageCode; seq: number; status: StageStatus }>
}

export interface CancelResult {
  id: number
  status: ExecStatus
  cancelReason?: string
}

export interface RetryResult {
  newExecutionId: number
  fromStageCode: StageCode
  copiedStages: StageCode[]
  status: ExecStatus
}

export interface LogLine {
  seq: number
  source: 'OUT' | 'ERR'
  ts: number
  text: string
}

export interface LogResult {
  lines: LogLine[]
  nextOffset: number
  hasMore: boolean
  degraded: boolean
}

export interface SnapshotInfo {
  releaseId: number
  version: string
  image: string
  imageDigest: string
  releaseTime: string
}

// ===== 审批 =====
export interface ApprovalListItem {
  id: number
  executionId: number
  pipelineKey: string
  pipelineName: string
  envCode: string
  buildNo: number
  version?: string
  applicantId: number
  applicantName: string
  thresholdStage: StageCode
  decision: Decision
  applyTime: string
  decideTime?: string
  expireTime?: string
}

export interface ApprovalDetail extends ApprovalListItem {
  comment?: string
  executionSummary: { status: ExecStatus; currentStage?: StageCode }
  canDecide: boolean
  blockReason?: string
}

export interface ApprovalDecisionResult {
  id: number
  decision: Decision
  decideTime: string
  executionStatus: ExecStatus
}

// ===== 快照/回滚 =====
export interface ReleaseListItem {
  id: number
  pipelineId: number
  pipelineKey: string
  envCode: string
  executionId: number
  sourceReleaseId?: number
  version: string
  buildNo: number
  image: string
  imageTag: string
  imageDigest: string
  releasedBy: number
  releasedByName: string
  releaseTime: string
  remark?: string
}

export interface ReleaseChainNode {
  releaseId: number
  version: string
  releaseTime: string
}

export interface ReleaseDetail extends ReleaseListItem {
  chain: ReleaseChainNode[]
}

export interface RollbackRequest {
  envCode: string
  execVars?: Array<{ key: string; value: string }>
}

export interface RollbackResult {
  executionId: number
  execType: ExecType
  status: ExecStatus
}

// ===== Dashboard =====
export interface DashboardSummary {
  totalExecutions: number
  successCount: number
  failedCount: number
  canceledCount: number
  successRate: number
  avgDurationMs: number
  p95DurationMs: number
  waitingApprovalCount: number
  needManualCount: number
}

export interface TrendPoint {
  bucket: string
  total: number
  success: number
  failed: number
  successRate: number
}

export interface SuccessTrendResult {
  points: TrendPoint[]
}

export interface DurationBucket {
  label: string
  count: number
}

export interface DurationSeries {
  name: string
  buckets: DurationBucket[]
}

export interface DurationDistributionResult {
  series: DurationSeries[]
}

export interface StageFailureItem {
  stageCode: StageCode
  stageName: string
  failedCount: number
  failureRate: number
}

export interface StageFailureResult {
  items: StageFailureItem[]
}

// ===== WebSocket 消息 =====
export interface WsLogMessage {
  type: 'LOG'
  executionId: number
  stageCode: StageCode
  seq: number
  source: 'OUT' | 'ERR'
  ts: number
  text: string
}

export interface WsStatusMessage {
  type: 'STATUS'
  executionId: number
  stageCode?: StageCode
  fromStatus: ExecStatus
  toStatus: ExecStatus
  currentStage?: StageCode
  errorCode?: string
  errorMsg?: string
}

export interface WsApprovalMessage {
  type: 'APPROVAL'
  approvalId: number
  executionId: number
  pipelineKey: string
  envCode: string
  applyTime: string
}

// ===== 服务运行视图 =====
export type ServiceOperation = 'restart' | 'stop' | 'start'

export interface ServiceListItem {
  id: number
  serviceCode: string
  serviceName: string
  envCode: string
  projectName?: string
  /** 1=SSH 2=Docker主机 3=K8s */
  deployType: number
  targetHost?: string
  targetRef?: string
  containerName?: string
  healthUrl?: string
  currentImage?: string
  workerTag?: string
  pipelineId?: number
  owner?: string
  createBy?: number
  currentStatus: number
  restartCount?: number
  lastReportTime?: string
  lastChangeTime?: string
  enabled: number
  remark?: string
}

export interface ServiceSnapshot {
  status: number
  image: string
  startedAt: string
  restartCount: number
  healthCode: string
  collectedAt: string
}

export interface ServiceDetail extends ServiceListItem {
  lastSnapshot?: ServiceSnapshot
  availableOperations: ServiceOperation[]
}

export interface ServiceStatusPoint {
  time: string
  status: number
}

export interface ServiceOpsSubmitResult {
  id: number
  requestId: string
  operation: string
  result: number
  createTime: string
}

export interface ServiceOperationRecord {
  id: number
  operation: string
  reason?: string
  result: number
  message?: string
  requestId: string
  createTime?: string
  finishTime?: string
}

export interface ServiceLogSession {
  sessionId: string
  topic: string
}

export interface WsServiceLogMessage {
  sessionId: string
  type: 'log' | 'meta' | 'end' | 'error'
  seq?: number
  ts?: string
  pod?: string
  level?: string
  line?: string
  truncated?: boolean
  dropped?: number
  reason?: string
}
