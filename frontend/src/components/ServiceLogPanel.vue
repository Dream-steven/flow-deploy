<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Terminal } from '@xterm/xterm'
import { FitAddon } from '@xterm/addon-fit'
import '@xterm/xterm/css/xterm.css'
import { closeServiceLogSession, createServiceLogSession } from '@/api/service'
import { wsClient } from '@/ws/stomp'
import type { WsServiceLogMessage } from '@/api/types'

const props = defineProps<{
  serviceId: number
}>()

interface SvcLogLine {
  seq: number
  ts: string
  line: string
}

const containerRef = ref<HTMLElement | null>(null)
const tail = ref(500)
const follow = ref(true)
const level = ref('ALL')
const running = ref(false)
const backToLatest = ref(false)

let term: Terminal | null = null
let fit: FitAddon | null = null
let sessionId: string | null = null
let unsubWs: (() => void) | null = null
let resizeObserver: ResizeObserver | null = null
let fitTimer: number | null = null

const lines = ref<SvcLogLine[]>([])
const MAX_LINES = 5000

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

function fmtTs(ms: string): string {
  const n = Number(ms)
  if (!Number.isFinite(n)) return ''
  const d = new Date(n)
  const p = (x: number) => String(x).padStart(2, '0')
  return `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
}

function colorize(text: string): string {
  return text
    .replace(/(error|failed|fail|exception|错误|失败|异常)/gi, `${C.bold}${C.red}$1${C.reset}`)
    .replace(/(warn|warning|警告|告警)/gi, `${C.yellow}$1${C.reset}`)
    .replace(/(success|successful|succeeded|成功|完成|通过)/gi, `${C.green}$1${C.reset}`)
    .replace(/(info|信息)/gi, `${C.cyan}$1${C.reset}`)
    .replace(/(running|starting|stopping|started|下载|拉取|构建|启动|停止|重启)/gi, `${C.blue}$1${C.reset}`)
}

function matchLevel(line: string): boolean {
  if (level.value === 'ALL') return true
  if (level.value === 'ERROR') return /(error|failed|fail|exception|错误|失败|异常)/i.test(line)
  if (level.value === 'WARN') return /(warn|warning|警告|告警)/i.test(line)
  // INFO：不匹配 ERROR/WARN 的归 INFO
  return !/(error|failed|fail|exception|warn|warning|错误|失败|异常|警告|告警)/i.test(line)
}

function renderLine(l: SvcLogLine): string {
  const ts = l.ts ? `${C.dim}[${fmtTs(l.ts)}]${C.reset} ` : ''
  return `${ts}${colorize(l.line)}`
}

function renderAll() {
  if (!term) return
  term.reset()
  lines.value.filter((l) => matchLevel(l.line)).forEach((l) => term?.writeln(renderLine(l)))
  if (follow.value) term.scrollToBottom()
}

function appendLine(l: SvcLogLine) {
  lines.value.push(l)
  if (lines.value.length > MAX_LINES) {
    lines.value = lines.value.slice(lines.value.length - MAX_LINES)
  }
  if (term && matchLevel(l.line)) {
    term.writeln(renderLine(l))
    if (follow.value) term.scrollToBottom()
  }
}

const doFit = () => {
  try {
    fit?.fit()
  } catch {
    // 忽略
  }
}
const scheduleFit = () => {
  if (fitTimer !== null) return
  fitTimer = window.setTimeout(() => {
    fitTimer = null
    doFit()
  }, 50)
}

async function openSession(linesCount?: number) {
  running.value = true
  try {
    if (sessionId) {
      try {
        await closeServiceLogSession(sessionId)
      } catch {
        // 忽略
      }
    }
    unsubWs?.()
    const session = await createServiceLogSession(props.serviceId, linesCount ?? tail.value)
    sessionId = session.sessionId
    unsubWs = wsClient.subscribe(session.topic, (body) => {
      const msg = body as WsServiceLogMessage
      if (msg.sessionId !== sessionId) return
      if (msg.type === 'log' && msg.line != null) {
        appendLine({ seq: msg.seq ?? 0, ts: msg.ts ?? '', line: msg.line })
      } else if (msg.type === 'end' || msg.type === 'error') {
        running.value = false
        if (msg.type === 'error' && msg.reason) {
          ElMessage.warning(`日志中断：${msg.reason}`)
        }
      }
    })
    running.value = true
  } catch {
    running.value = false
  }
}

function onWheel(e: WheelEvent) {
  if (e.deltaY < 0 && follow.value) {
    follow.value = false
    backToLatest.value = true
  }
}

function goLatest() {
  follow.value = true
  backToLatest.value = false
  term?.scrollToBottom()
}

function clearTerm() {
  lines.value = []
  term?.reset()
}

async function copyAll() {
  const text = lines.value.filter((l) => matchLevel(l.line)).map((l) => `${fmtTs(l.ts)} ${l.line}`).join('\n')
  try {
    await navigator.clipboard.writeText(text)
    ElMessage.success('已复制全部日志')
  } catch {
    ElMessage.warning('复制失败，浏览器可能未授权剪贴板')
  }
}

function changeTail() {
  openSession(tail.value)
}

onMounted(() => {
  if (containerRef.value) {
    term = new Terminal({
      convertEol: false,
      disableStdin: true,
      fontSize: 13,
      lineHeight: 1.25,
      scrollback: 10000,
      theme: { background: '#151b22', foreground: '#d4d4d4' }
    })
    fit = new FitAddon()
    term.loadAddon(fit)
    term.open(containerRef.value)
    doFit()
    containerRef.value.addEventListener('wheel', onWheel)
    if (typeof ResizeObserver !== 'undefined') {
      resizeObserver = new ResizeObserver(scheduleFit)
      resizeObserver.observe(containerRef.value)
    }
  }
  void openSession()
  scheduleFit()
})

onBeforeUnmount(() => {
  unsubWs?.()
  unsubWs = null
  if (sessionId) {
    void closeServiceLogSession(sessionId).catch(() => undefined)
    sessionId = null
  }
  containerRef.value?.removeEventListener('wheel', onWheel)
  resizeObserver?.disconnect()
  resizeObserver = null
  if (fitTimer !== null) {
    window.clearTimeout(fitTimer)
    fitTimer = null
  }
  term?.dispose()
  term = null
})
</script>

<template>
  <div class="svc-log">
    <div class="toolbar">
      <el-select v-model="tail" size="small" style="width: 90px" @change="changeTail">
        <el-option :value="500" label="500 行" />
        <el-option :value="2000" label="2000 行" />
        <el-option :value="5000" label="5000 行" />
      </el-select>
      <el-select v-model="level" size="small" style="width: 100px" @change="renderAll">
        <el-option value="ALL" label="全部级别" />
        <el-option value="ERROR" label="ERROR" />
        <el-option value="WARN" label="WARN" />
        <el-option value="INFO" label="INFO" />
      </el-select>
      <el-switch v-model="follow" size="small" active-text="跟随" @change="goLatest" />
      <div style="flex: 1" />
      <span v-if="running" class="live-dot">实时</span>
      <el-button link size="small" @click="openSession()">重开</el-button>
      <el-button link size="small" @click="clearTerm">清屏</el-button>
      <el-button link size="small" @click="copyAll">复制全部</el-button>
    </div>
    <div class="terminal-wrap">
      <div ref="containerRef" class="terminal" />
      <div v-if="backToLatest" class="back-latest" @click="goLatest">↓ 回到最新</div>
    </div>
  </div>
</template>

<style scoped>
.svc-log {
  background: #151b22;
  border-radius: 6px;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  height: 100%;
}
.toolbar {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 8px 12px;
  background: #1d252f;
  border-bottom: 1px solid #2a3646;
}
.terminal-wrap {
  position: relative;
  flex: 1;
  min-height: 240px;
}
.terminal {
  width: 100%;
  height: 100%;
}
.live-dot {
  color: #67c23a;
  font-size: 12px;
}
.live-dot::before {
  content: '';
  display: inline-block;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #67c23a;
  margin-right: 4px;
  animation: pulse 1.2s infinite;
}
.back-latest {
  position: absolute;
  bottom: 12px;
  right: 16px;
  background: #409eff;
  color: #fff;
  font-size: 12px;
  padding: 5px 12px;
  border-radius: 14px;
  cursor: pointer;
}
@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.3;
  }
}
</style>
