import { get, post } from './http'
import type {
  PageResult,
  ReleaseDetail,
  ReleaseListItem,
  RollbackRequest,
  RollbackResult
} from './types'

export interface ReleaseQuery {
  page?: number
  size?: number
  pipelineId?: number
  envCode?: string
  version?: string
}

export function listReleases(params: ReleaseQuery): Promise<PageResult<ReleaseListItem>> {
  return get<PageResult<ReleaseListItem>>('/releases', { params })
}

export function getRelease(id: number): Promise<ReleaseDetail> {
  return get<ReleaseDetail>(`/releases/${id}`)
}

export function rollback(id: number, data: RollbackRequest): Promise<RollbackResult> {
  return post<RollbackResult>(`/releases/${id}/rollback`, data, { idempotent: true })
}
