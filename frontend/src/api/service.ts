import { get, post, put, del } from './http'
import type {
  PageResult,
  ServiceDetail,
  ServiceListItem,
  ServiceLogSession,
  ServiceOperationRecord,
  ServiceOpsSubmitResult,
  ServiceStatusPoint
} from './types'

export interface ServiceListParams {
  env?: string
  status?: number
  keyword?: string
  page?: number
  size?: number
}

export interface ServiceUpsertRequest {
  serviceCode?: string
  serviceName?: string
  envCode?: string
  projectName?: string
  deployType?: number
  targetHost?: string
  targetRef?: string
  containerName?: string
  healthUrl?: string
  workerTag?: string
  owner?: string
  notifyConfig?: string
  remark?: string
}

export function listServices(params?: ServiceListParams): Promise<PageResult<ServiceListItem>> {
  return get<PageResult<ServiceListItem>>('/service/instances', { params })
}

export function getServiceDetail(id: number): Promise<ServiceDetail> {
  return get<ServiceDetail>(`/service/instances/${id}`, { cacheTtl: 0 })
}

export function getServiceStatusHistory(
  id: number,
  params?: { from?: string; to?: string; interval?: string }
): Promise<ServiceStatusPoint[]> {
  return get<ServiceStatusPoint[]>(`/service/instances/${id}/status`, { params, cacheTtl: 0 })
}

export function createService(data: ServiceUpsertRequest): Promise<ServiceListItem> {
  return post<ServiceListItem>('/service/instances', data)
}

export function updateService(id: number, data: ServiceUpsertRequest): Promise<ServiceListItem> {
  return put<ServiceListItem>(`/service/instances/${id}`, data)
}

export function disableService(id: number): Promise<void> {
  return del<void>(`/service/instances/${id}`)
}

export function submitServiceOp(
  id: number,
  operation: string,
  reason: string,
  requestId: string
): Promise<ServiceOpsSubmitResult> {
  return post<ServiceOpsSubmitResult>(`/service/instances/${id}/ops`, {
    operation,
    reason,
    requestId
  })
}

export function listServiceOperations(id: number): Promise<ServiceOperationRecord[]> {
  return get<ServiceOperationRecord[]>(`/service/instances/${id}/operations`)
}

export function createServiceLogSession(id: number, lines?: number): Promise<ServiceLogSession> {
  return post<ServiceLogSession>(`/service/instances/${id}/logs/session`, lines ? { lines } : {})
}

export function closeServiceLogSession(sessionId: string): Promise<void> {
  return del<void>(`/service/logs/session/${sessionId}`)
}
