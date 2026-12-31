export interface ServiceStatusMeta {
  text: string
  color: string
  tagType: 'success' | 'danger' | 'warning' | 'info'
}

/** 状态灯 / 文案映射：0 待采集、2 运行中、3 异常、4 重启中、5 已停止、6 反复重启、9 未知 */
export function statusMeta(status: number): ServiceStatusMeta {
  switch (status) {
    case 2:
      return { text: '运行中', color: '#67c23a', tagType: 'success' }
    case 3:
      return { text: '异常', color: '#f56c6c', tagType: 'danger' }
    case 4:
      return { text: '重启中', color: '#e6a23c', tagType: 'warning' }
    case 5:
      return { text: '已停止', color: '#909399', tagType: 'info' }
    case 6:
      return { text: '反复重启', color: '#f56c6c', tagType: 'danger' }
    case 9:
      return { text: '未知', color: '#c0c4cc', tagType: 'info' }
    default:
      return { text: '待采集', color: '#c0c4cc', tagType: 'info' }
  }
}

export function operationLabel(op: string): string {
  switch (op) {
    case 'restart':
      return '重启'
    case 'stop':
      return '停止'
    case 'start':
      return '启动'
    default:
      return op
  }
}

/** 操作结果：0 进行中、1 成功、2 失败 */
export function opResultMeta(result: number): {
  text: string
  type: 'success' | 'danger' | 'info'
} {
  switch (result) {
    case 1:
      return { text: '成功', type: 'success' }
    case 2:
      return { text: '失败', type: 'danger' }
    default:
      return { text: '进行中', type: 'info' }
  }
}

export function deployTypeLabel(t: number): string {
  switch (t) {
    case 1:
      return 'SSH'
    case 2:
      return 'Docker'
    case 3:
      return 'K8s'
    default:
      return String(t)
  }
}
