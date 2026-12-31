import { get, patch, post } from './http'
import type {
  PageResult,
  ResetPasswordResult,
  UserCreateRequest,
  UserListItem,
  UserPatchRequest
} from './types'

export interface UserQuery {
  page?: number
  size?: number
  keyword?: string
  roleCode?: string
  status?: number
}

export function listUsers(params: UserQuery): Promise<PageResult<UserListItem>> {
  return get<PageResult<UserListItem>>('/users', { params })
}

export function createUser(data: UserCreateRequest): Promise<UserListItem> {
  return post<UserListItem>('/users', data)
}

export function getUser(id: number): Promise<UserListItem> {
  return get<UserListItem>(`/users/${id}`)
}

export function updateUser(id: number, data: UserPatchRequest): Promise<UserListItem> {
  return patch<UserListItem>(`/users/${id}`, data)
}

export function updateUserStatus(id: number, status: number): Promise<void> {
  return patch<void>(`/users/${id}/status`, { status })
}

export function resetPassword(id: number): Promise<ResetPasswordResult> {
  return post<ResetPasswordResult>(`/users/${id}/reset-password`)
}
