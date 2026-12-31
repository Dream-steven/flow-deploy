<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Terminal } from '@xterm/xterm'
import { FitAddon } from '@xterm/addon-fit'
import '@xterm/xterm/css/xterm.css'
import { useLogStream } from '@/composables/useLogStream'
import type { StageCode } from '@/api/types'

const props = defineProps<{
  executionId: number
  stageCode: StageCode
  isTerminal: boolean
}>()

const containerRef = ref<HTMLElement | null>(null)
let term: Terminal | null = null
let fit: FitAddon | null = null
let resizeObserver: ResizeObserver | null = null
let fitTimer: number | null = null
const renderedSeq = new Set<number>()

const { lines, loading, start, stop } = useLogStream({
  executionId: props.executionId,
  stageCode: props.stageCode,
  isTerminal: () => props.isTerminal
})

const doFit = () => {
  try {
    fit?.fit()
  } catch {
    // 容器不可见时忽略
  }
}

// 容器尺寸变化（如弹窗打开/展开）后延迟 fit，确保宽度稳定后再计算列数
const scheduleFit = () => {
  if (fitTimer !== null) return
  fitTimer = window.setTimeout(() => {
    fitTimer = null
    doFit()
  }, 50)
}

const onResize = () => scheduleFit()

// ANSI 颜色码（xterm 支持标准 16 色）
const C = {
  reset: '\x1b[0m',
  dim: '\x1b[90m',
  red: '\x1b[31m',
  green: '\x1b[32m',
  yellow: '\x1b[33m',
  blue: '\x1b[34m',
  cyan: '\x1b[36m',
  bold: '\x1b[1m'
}

function fmtTs(ms: number): string {
  const d = new Date(ms)
  const p = (n: number) => String(n).padStart(2, '0')
  return `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

function colorizeText(text: string): string {
  return text
    .replace(/(error|failed|fail|exception|错误|失败|异常)/gi, `${C.bold}${C.red}$1${C.reset}`)
    .replace(/(warn|warning|警告|告警)/gi, `${C.yellow}$1${C.reset}`)
    .replace(/(success|successful|succeeded|成功|完成|通过)/gi, `${C.green}$1${C.reset}`)
    .replace(/(info|信息)/gi, `${C.cyan}$1${C.reset}`)
    .replace(/(running|building|deploying|pushing|pulling|下载|拉取|构建|打包|部署|推送|启动)/gi, `${C.blue}$1${C.reset}`)
}

function colorizeLine(line: { seq: number; source: string; ts?: number; text: string }): string {
  const ts = line.ts ? `${C.dim}[${fmtTs(line.ts)}]${C.reset} ` : ''
  const src = line.source === 'ERR'
    ? `${C.bold}${C.red}[ERR]${C.reset}`
    : `${C.cyan}[${line.source}]${C.reset}`
  return `${ts}${src} ${colorizeText(line.text)}`
}

watch(
  lines,
  (list) => {
    if (!term) return
    for (const line of list) {
      if (!renderedSeq.has(line.seq)) {
        renderedSeq.add(line.seq)
        term.writeln(colorizeLine(line))
      }
    }
  },
  { flush: 'post' }
)

onMounted(async () => {
  if (containerRef.value) {
    term = new Terminal({
      convertEol: false,
      disableStdin: true,
      fontSize: 13,
      lineHeight: 1.25,
      scrollback: 8000,
      theme: { background: '#151b22', foreground: '#d4d4d4' }
    })
    fit = new FitAddon()
    term.loadAddon(fit)
    term.open(containerRef.value)
    doFit()
    window.addEventListener('resize', onResize)
    if (typeof ResizeObserver !== 'undefined') {
      resizeObserver = new ResizeObserver(scheduleFit)
      resizeObserver.observe(containerRef.value)
    }
  }
  await start()
  // 启动后再 fit 一次，确保初次渲染宽度正确
  scheduleFit()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  resizeObserver?.disconnect()
  resizeObserver = null
  if (fitTimer !== null) {
    window.clearTimeout(fitTimer)
    fitTimer = null
  }
  stop()
  term?.dispose()
  term = null
})
</script>

<template>
  <div class="log-viewer">
    <div v-if="loading" class="log-loading">加载日志中…</div>
    <div ref="containerRef" class="log-terminal" />
  </div>
</template>

<style scoped>
.log-viewer {
  position: relative;
  background: #151b22;
  border-radius: 4px;
  overflow: hidden;
  height: 100%;
  display: flex;
  flex-direction: column;
}
.log-terminal {
  width: 100%;
  flex: 1;
  min-height: 220px;
}
.log-loading {
  position: absolute;
  top: 8px;
  right: 12px;
  z-index: 2;
  color: #909399;
  font-size: 12px;
}
</style>
