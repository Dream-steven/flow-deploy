<script setup lang="ts">
import { ref, watch } from 'vue'
import type { EChartsOption } from 'echarts'
import type { DurationSeries } from '@/api/types'
import { useChart } from './chart'

const props = defineProps<{
  series: DurationSeries[]
}>()

const el = ref<HTMLElement | null>(null)

function buildOption(): EChartsOption {
  const labels: string[] = []
  props.series.forEach((s) => {
    s.buckets.forEach((b) => {
      if (!labels.includes(b.label)) labels.push(b.label)
    })
  })
  const palette = ['#409eff', '#67c23a', '#e6a23c', '#f56c6c', '#909399', '#9c6ade']
  return {
    tooltip: { trigger: 'axis' },
    legend: { data: props.series.map((s) => s.name) },
    grid: { left: 40, right: 20, top: 40, bottom: 40 },
    xAxis: { type: 'category', data: labels, axisLabel: { interval: 0 } },
    yAxis: { type: 'value', minInterval: 1 },
    series: props.series.map((s, i) => ({
      name: s.name,
      type: 'bar',
      barMaxWidth: 32,
      itemStyle: { color: palette[i % palette.length] },
      data: labels.map((l) => s.buckets.find((b) => b.label === l)?.count ?? 0)
    }))
  }
}

const { render } = useChart(el, buildOption)

watch(
  () => props.series,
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
