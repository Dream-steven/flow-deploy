<script setup lang="ts">
import { ref, watch } from 'vue'
import type { StageFailureItem } from '@/api/types'
import { useChart } from './chart'

const props = defineProps<{
  items: StageFailureItem[]
}>()

const el = ref<HTMLElement | null>(null)

const { render } = useChart(el, () => ({
  tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
  grid: { left: 90, right: 40, top: 20, bottom: 30 },
  xAxis: { type: 'value', minInterval: 1 },
  yAxis: {
    type: 'category',
    data: props.items.map((i) => i.stageName || i.stageCode)
  },
  series: [
    {
      type: 'bar',
      barMaxWidth: 24,
      itemStyle: { color: '#f56c6c' },
      data: props.items.map((i) => i.failedCount)
    }
  ]
}))

watch(
  () => props.items,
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
  height: 280px;
}
</style>
