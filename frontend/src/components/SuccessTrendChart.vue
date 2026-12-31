<script setup lang="ts">
import { ref, watch } from 'vue'
import type { TrendPoint } from '@/api/types'
import { useChart } from './chart'

const props = defineProps<{
  points: TrendPoint[]
}>()

const el = ref<HTMLElement | null>(null)

const { render } = useChart(el, () => ({
  tooltip: { trigger: 'axis' },
  legend: { data: ['成功', '失败'] },
  grid: { left: 40, right: 20, top: 40, bottom: 40 },
  xAxis: {
    type: 'category',
    data: props.points.map((p) => p.bucket),
    boundaryGap: false
  },
  yAxis: { type: 'value', minInterval: 1 },
  series: [
    {
      name: '成功',
      type: 'line',
      smooth: true,
      data: props.points.map((p) => p.success),
      itemStyle: { color: '#67c23a' },
      areaStyle: { opacity: 0.08 }
    },
    {
      name: '失败',
      type: 'line',
      smooth: true,
      data: props.points.map((p) => p.failed),
      itemStyle: { color: '#f56c6c' }
    }
  ]
}))

watch(
  () => props.points,
  () => render(),
  { deep: true }
)
</script>

<template>
  <div ref="el" class="chart" />
</template>

<style scoped>
.chart {
  width: 100%;
  height: 300px;
}
</style>
