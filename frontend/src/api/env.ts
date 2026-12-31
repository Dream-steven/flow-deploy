import { get, patch } from './http'
import type { Env, EnvPatchRequest } from './types'

export function listEnvs(params?: { enabled?: boolean }): Promise<Env[]> {
  return get<Env[]>('/envs', { params })
}

export function updateEnv(envCode: string, data: EnvPatchRequest): Promise<Env> {
  return patch<Env>(`/envs/${envCode}`, data)
}
