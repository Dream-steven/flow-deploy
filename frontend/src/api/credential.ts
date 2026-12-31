import { del, get, patch, post, put } from './http'
import type {
  CredentialCreateRequest,
  CredentialListItem,
  CredentialTestResult,
  CredentialUpdateRequest,
  PageResult
} from './types'

export interface CredentialQuery {
  page?: number
  size?: number
  credType?: string
  keyword?: string
}

export interface CredentialCreateResult {
  id: number
  credentialRef: string
  fingerprint?: string
}

export function listCredentials(params: CredentialQuery): Promise<PageResult<CredentialListItem>> {
  return get<PageResult<CredentialListItem>>('/credentials', { params })
}

export function createCredential(data: CredentialCreateRequest): Promise<CredentialCreateResult> {
  return post<CredentialCreateResult>('/credentials', data)
}

export function updateCredential(
  id: number,
  data: CredentialUpdateRequest
): Promise<CredentialListItem> {
  return put<CredentialListItem>(`/credentials/${id}`, data)
}

export function updateCredentialStatus(id: number, enabled: number): Promise<void> {
  return patch<void>(`/credentials/${id}/status`, { enabled })
}

export function deleteCredential(id: number): Promise<void> {
  return del<void>(`/credentials/${id}`)
}

export function testCredential(id: number): Promise<CredentialTestResult> {
  return post<CredentialTestResult>(`/credentials/${id}/test`)
}
