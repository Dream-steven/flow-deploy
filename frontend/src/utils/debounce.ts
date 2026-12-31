/** 防抖：用于输入框自动查询 */
export function debounce<T extends (...args: never[]) => void>(fn: T, wait = 400): T {
  let timer: number | null = null
  return ((...args: never[]) => {
    if (timer !== null) window.clearTimeout(timer)
    timer = window.setTimeout(() => fn(...args), wait)
  }) as T
}
