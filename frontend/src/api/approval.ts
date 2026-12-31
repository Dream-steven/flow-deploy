import { get, post } from './http'
import type {
  ApprovalDecisionResult,
  ApprovalDetail,
  ApprovalListItem,
  PageResult
} from './types'

export interface ApprovalQuery {
  page?: number
  size?: number
  decision?: string
  scope?: 'MINE' | 'ALL'
  pipelineId?: number
  from?: string
  to?: string
}

export function listApprovals(params: ApprovalQuery): Promise<PageResult<ApprovalListItem>> {
  return get<PageResult<ApprovalListItem>>('/approvals', { params })
}

export function getApproval(id: number): Promise<ApprovalDetail> {
  return get<ApprovalDetail>(`/approvals/${id}`)
}

export function approve(id: number, comment?: string): Promise<ApprovalDecisionResult> {
  return post<ApprovalDecisionResult>(`/approvals/${id}/approve`, { comment }, { idempotent: true })
}

export function reject(id: number, comment: string): Promise<ApprovalDecisionResult> {
  return post<ApprovalDecisionResult>(`/approvals/${id}/reject`, { comment }, { idempotent: true })
}
