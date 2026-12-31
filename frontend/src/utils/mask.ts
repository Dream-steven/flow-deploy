// 敏感信息脱敏工具

/** 生成 UUID，用于 Idempotency-Key / X-Request-Id */
export function uuid(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0
    const v = c === 'x' ? r : (r & 0x3) | 0x8
    return v.toString(16)
  })
}

/** 占位脱敏：只保留前 2 位与后 2 位 */
export function maskValue(value?: string | null): string {
  if (!value) return ''
  if (value.length <= 4) return '****'
  return `${value.slice(0, 2)}****${value.slice(-2)}`
}

/** 后端返回的脱敏值统一标记 */
export const MASKED_PLACEHOLDER = '****'
