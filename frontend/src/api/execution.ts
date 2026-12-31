import { get, post } from './http'
import type {
  CancelResult,
  ExecutionCreateRequest,
  ExecutionCreateResult,
  ExecutionDetail,
  ExecutionListItem,
  ExecutionStage,
  LogResult,
  PageResult,
  RetryResult,
  SnapshotInfo,
  StageCode
} from './types'

export interface ExecutionQuery {
  page?: number
  size?: number
  pipelineId?: number
  pipelineKey?: string
  envCode?: string
  status?: string
  execType?: string
  triggerType?: string
  triggeredBy?: string
  from?: string
  to?: string
  sort?: string
}

export interface LogQuery {
  offset: number
  limit?: number
  grep?: string
}

export function createExecution(
  pipelineId: number,
  data: ExecutionCreateRequest
): Promise<ExecutionCreateResult> {
  return post<ExecutionCreateResult>(`/pipelines/${pipelineId}/executions`, data, {
    idempotent: true
  })
}

export function listExecutions(params: ExecutionQuery): Promise<PageResult<ExecutionListItem>> {
  return get<PageResult<ExecutionListItem>>('/executions', { params })
}

export function getExecution(id: number): Promise<ExecutionDetail> {
  return get<ExecutionDetail>(`/executions/${id}`, { cacheTtl: 0 })
}

export function getStages(id: number): Promise<ExecutionStage[]> {
  return get<ExecutionStage[]>(`/executions/${id}/stages`, { cacheTtl: 0 })
}

export function getStageLogs(
  id: number,
  stageCode: StageCode,
  params: LogQuery
): Promise<LogResult> {
  return get<LogResult>(`/executions/${id}/stages/${stageCode}/logs`, { params, cacheTtl: 0 })
}

export function getSnapshot(id: number): Promise<SnapshotInfo | null> {
  return get<SnapshotInfo | null>(`/executions/${id}/snapshot`, { cacheTtl: 0 })
}

export function cancelExecution(id: number, reason?: string): Promise<CancelResult> {
  return post<CancelResult>(`/executions/${id}/cancel`, { reason }, { idempotent: true })
}

export function retryExecution(id: number, fromStageCode?: StageCode): Promise<RetryResult> {
  return post<RetryResult>(`/executions/${id}/retry`, { fromStageCode }, { idempotent: true })
}
