import { get, put } from './http'
import type { SysConfig } from './types'

export function listConfigs(params?: { keyword?: string }): Promise<SysConfig[]> {
  return get<SysConfig[]>('/configs', { params })
}

export function updateConfig(configKey: string, configValue: string): Promise<SysConfig> {
  return put<SysConfig>(`/configs/${configKey}`, { configValue })
}
