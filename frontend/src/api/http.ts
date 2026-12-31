import axios, { AxiosError } from 'axios'
import type { AxiosRequestConfig, InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { uuid } from '@/utils/mask'
import type { ApiResponse } from './types'

export const TOKEN_KEY = 'fd_access_token'
export const REFRESH_TOKEN_KEY = 'fd_refresh_token'

declare module 'axios' {
  export interface AxiosRequestConfig {
    /** 写接口幂等：自动注入 Idempotency-Key */
    idempotent?: boolean
    /** 静默模式：失败时不弹全局错误提示 */
    silent?: boolean
    /** GET 内存缓存 TTL（毫秒），0 表示不缓存；默认见 DEFAULT_GET_CACHE_TTL */
    cacheTtl?: number
  }
}

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY)
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}

export function setRefreshToken(token: string): void {
  localStorage.setItem(REFRESH_TOKEN_KEY, token)
}

export function getRefreshToken(): string | null {
  return localStorage.getItem(REFRESH_TOKEN_KEY)
}

export function clearToken(): void {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(REFRESH_TOKEN_KEY)
}

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 30000,
  headers: {
    'Content-Type': 'application/json;charset=UTF-8'
  }
})

http.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  if (!config.headers['X-Request-Id']) {
    config.headers['X-Request-Id'] = uuid()
  }
  if (config.idempotent && !config.headers['Idempotency-Key']) {
    config.headers['Idempotency-Key'] = uuid()
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    const envelope = response.data as ApiResponse | undefined
    if (envelope && typeof envelope === 'object' && 'code' in envelope) {
      if (envelope.code === 'COMMON_0000') {
        return envelope.data as never
      }
      const msg = envelope.message || '请求失败'
      if (!(response.config as AxiosRequestConfig).silent) {
        ElMessage.error(msg)
      }
      return Promise.reject(new Error(msg))
    }
    return response.data
  },
  (error: AxiosError<ApiResponse>) => {
    const status = error.response?.status
    const cfg = error.config as AxiosRequestConfig | undefined
    if (status === 401) {
      clearToken()
      if (window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
      ElMessage.error('登录已过期，请重新登录')
    } else {
      const msg = error.response?.data?.message || error.message || '网络错误'
      if (!cfg?.silent) {
        ElMessage.error(msg)
      }
    }
    return Promise.reject(error)
  }
)

/**
 * axios 的类型签名把 observe 值当作返回类型，但响应拦截器已经解包
 * envelope.data，因此这里统一断言为业务类型。
 */
export function request<T = unknown>(config: AxiosRequestConfig): Promise<T> {
  return http.request(config) as unknown as Promise<T>
}

// ===== 前端内存缓存（减少重复 GET 请求，写操作后自动失效） =====

/** GET 默认缓存 TTL：5 秒。列表/字典/统计等读多写少接口受益；
 *  实时接口（轮询详情、阶段、日志、状态）需显式传 cacheTtl: 0。 */
const DEFAULT_GET_CACHE_TTL = 5_000

interface CacheEntry {
  data: unknown
  expireAt: number
}

const memCache = new Map<string, CacheEntry>()
const pending = new Map<string, Promise<unknown>>()

function buildCacheKey(url: string, config?: AxiosRequestConfig): string {
  const params = config?.params
  const suffix = params === undefined || params === null ? '' : JSON.stringify(params)
  return url + (suffix ? '?' + suffix : '')
}

/** 清空内存缓存（写操作后调用，保证后续 GET 拿到最新数据） */
export function invalidateCache(): void {
  memCache.clear()
  pending.clear()
}

export function get<T = unknown>(url: string, config?: AxiosRequestConfig): Promise<T> {
  const ttl = config?.cacheTtl ?? DEFAULT_GET_CACHE_TTL
  const key = buildCacheKey(url, config)
  if (ttl > 0) {
    const hit = memCache.get(key)
    if (hit && hit.expireAt > Date.now()) {
      return Promise.resolve(hit.data as T)
    }
    const inflight = pending.get(key)
    if (inflight) {
      return inflight as Promise<T>
    }
    const p = request<T>({ ...config, url, method: 'GET' })
      .then((data) => {
        memCache.set(key, { data, expireAt: Date.now() + ttl })
        return data
      })
      .catch((err) => {
        throw err
      })
      .finally(() => {
        pending.delete(key)
      })
    pending.set(key, p)
    return p
  }
  return request<T>({ ...config, url, method: 'GET' })
}

export function post<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  invalidateCache()
  return request<T>({ ...config, url, method: 'POST', data })
}

export function put<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  invalidateCache()
  return request<T>({ ...config, url, method: 'PUT', data })
}

export function patch<T = unknown>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  invalidateCache()
  return request<T>({ ...config, url, method: 'PATCH', data })
}

export function del<T = unknown>(url: string, config?: AxiosRequestConfig): Promise<T> {
  invalidateCache()
  return request<T>({ ...config, url, method: 'DELETE' })
}

export default http
