import * as echarts from 'echarts'
import type { EChartsOption } from 'echarts'
import { onBeforeUnmount, onMounted, watch } from 'vue'
import type { Ref } from 'vue'

/**
 * ECharts 轻封装。
 *
 * 关键点：详情页的图表容器处于 flex/grid 布局中，且整块内容常被 v-if 延迟渲染，
 * 首帧可能出现两种情况导致「坐标轴要等一会才出来」：
 *   1. 容器元素此时还不存在（elRef 为 null）；
 *   2. 容器存在但 clientWidth/clientHeight 为 0，echarts.init 按 0 尺寸创建画布。
 * 这里用「元素出现即监听 + 零尺寸延迟重试 + ResizeObserver 跟随容器尺寸」三重保障，
 * 保证图表第一次渲染就画出 x/y 轴，并在容器尺寸变化时自动 resize。
 */
export function useChart(elRef: Ref<HTMLElement | null>, optionFn: () => EChartsOption) {
  let chart: echarts.ECharts | null = null
  let observer: ResizeObserver | null = null
  let watchedEl: HTMLElement | null = null
  let retryTimer: number | null = null
  let mountRetry = 0

  const clearRetry = () => {
    if (retryTimer !== null) {
      window.clearTimeout(retryTimer)
      retryTimer = null
    }
  }

  const ensure = (): echarts.ECharts | null => {
    const el = elRef.value
    if (!el) return null
    if (chart && chart.getDom() !== el) {
      chart.dispose()
      chart = null
    }
    if (!chart) {
      chart = echarts.init(el)
    }
    return chart
  }

  /** 监听容器尺寸：元素可能是后渲染出来的，出现后要重新绑定 */
  const attachObserver = (el: HTMLElement) => {
    if (watchedEl === el && observer) return
    if (typeof ResizeObserver === 'undefined') return
    observer?.disconnect()
    watchedEl = el
    observer = new ResizeObserver(() => {
      if (el.clientWidth > 0 && el.clientHeight > 0) {
        if (!chart) render()
        else chart.resize()
      }
    })
    observer.observe(el)
  }

  const render = () => {
    const el = elRef.value
    if (!el) {
      // 内容区还没渲染出来，继续等
      clearRetry()
      if (mountRetry < 200) {
        mountRetry += 1
        retryTimer = window.setTimeout(render, 50)
      }
      return
    }
    attachObserver(el)
    // 容器还没有实际尺寸时不要初始化，否则会画出「没有坐标轴」的空图；等布局完成再试
    if (el.clientWidth === 0 || el.clientHeight === 0) {
      clearRetry()
      if (mountRetry < 200) {
        mountRetry += 1
        retryTimer = window.setTimeout(render, 50)
      }
      return
    }
    mountRetry = 0
    clearRetry()
    const c = ensure()
    if (!c) return
    c.setOption(optionFn(), true)
    c.resize()
  }

  const resize = () => {
    chart?.resize()
  }

  onMounted(() => {
    render()
    // v-if 延迟渲染的情况：容器元素出现后立刻初始化
    watch(
      elRef,
      (el) => {
        if (el) {
          mountRetry = 0
          render()
        }
      },
      { flush: 'post' }
    )
    window.addEventListener('resize', resize)
  })

  onBeforeUnmount(() => {
    clearRetry()
    observer?.disconnect()
    observer = null
    watchedEl = null
    window.removeEventListener('resize', resize)
    chart?.dispose()
    chart = null
  })

  return { render }
}
