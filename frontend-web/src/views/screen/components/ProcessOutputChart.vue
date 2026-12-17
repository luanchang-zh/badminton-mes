<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { ProcessOutputItem } from '@/api/dashboard'

const props = defineProps<{
  items: ProcessOutputItem[]
}>()

const chartRef = ref<HTMLDivElement | null>(null)
let instance: echarts.ECharts | null = null
let resizeObserver: ResizeObserver | null = null

function renderChart() {
  const el = chartRef.value
  if (!el || el.clientWidth === 0 || el.clientHeight === 0) return
  if (!instance) {
    instance = echarts.init(el)
  }
  instance.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    legend: {
      data: ['计划投入', '良品实绩', '不良数'],
      textStyle: { color: '#94a3b8', fontSize: 12 },
      top: 0,
    },
    grid: { left: 44, right: 14, top: 32, bottom: 26 },
    xAxis: {
      type: 'category',
      data: props.items.map((p) => p.processName),
      axisLabel: { color: '#cbd5e1', fontSize: 12 },
      axisLine: { lineStyle: { color: 'rgba(148,163,184,0.25)' } },
    },
    yAxis: {
      type: 'value',
      axisLabel: { color: '#94a3b8', fontSize: 12 },
      splitLine: { lineStyle: { color: 'rgba(148,163,184,0.12)' } },
    },
    series: [
      {
        name: '计划投入',
        type: 'bar',
        barWidth: 10,
        data: props.items.map((p) => p.inputQuantity),
        itemStyle: { color: '#334155', borderRadius: [2, 2, 0, 0] },
      },
      {
        name: '良品实绩',
        type: 'bar',
        barWidth: 10,
        data: props.items.map((p) => p.goodQuantity),
        itemStyle: { color: '#38bdf8', borderRadius: [2, 2, 0, 0] },
      },
      {
        name: '不良数',
        type: 'bar',
        barWidth: 8,
        data: props.items.map((p) => p.defectQuantity),
        itemStyle: { color: '#f59e0b', borderRadius: [2, 2, 0, 0] },
      },
    ],
  })
}

watch(() => props.items, renderChart, { deep: true })

onMounted(() => {
  renderChart()
  if (chartRef.value) {
    resizeObserver = new ResizeObserver(() => {
      if (!instance) renderChart()
      else instance.resize()
    })
    resizeObserver.observe(chartRef.value)
  }
})

onUnmounted(() => {
  resizeObserver?.disconnect()
  instance?.dispose()
  instance = null
})
</script>

<template>
  <div class="panel-box">
    <div class="panel-head">
      <h2>各工序产量对比</h2>
      <span>计划投入 vs 良品实绩</span>
    </div>
    <div v-if="props.items.length === 0" class="empty-slot">暂无工序产出统计数据</div>
    <div v-else ref="chartRef" class="chart-slot" />
  </div>
</template>

<style scoped>
.panel-box {
  flex: 1;
  min-height: 0;
  background: #0c1729;
  border: 1px solid rgb(148 163 184 / 16%);
  border-radius: 6px;
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
  flex-shrink: 0;
}

.panel-head h2 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: #f1f5f9;
}

.panel-head span {
  font-size: 12px;
  color: #94a3b8;
}

.chart-slot {
  flex: 1;
  min-height: 180px;
  width: 100%;
}

.empty-slot {
  flex: 1;
  display: grid;
  place-items: center;
  font-size: 13px;
  color: #94a3b8;
}
</style>
