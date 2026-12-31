import { get, post } from './http'
import type { LoginResult, MeResult } from './types'

export function login(username: string, password: string): Promise<LoginResult> {
  return post<LoginResult>('/auth/login', { username, password })
}

export function refresh(refreshToken: string): Promise<LoginResult> {
  return post<LoginResult>('/auth/refresh', { refreshToken }, { silent: true })
}

export function logout(): Promise<void> {
  return post<void>('/auth/logout')
}

export function getMe(): Promise<MeResult> {
  return get<MeResult>('/auth/me')
}

export function changePassword(oldPassword: string, newPassword: string): Promise<void> {
  return post<void>('/auth/password', { oldPassword, newPassword })
}
