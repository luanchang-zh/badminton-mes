<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { HourlyTrendItem } from '@/api/dashboard'

const props = defineProps<{
  items: HourlyTrendItem[]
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
    tooltip: { trigger: 'axis' },
    legend: {
      data: ['小时产量', '良率(%)'],
      textStyle: { color: '#94a3b8', fontSize: 12 },
      top: 0,
    },
    grid: { left: 42, right: 44, top: 32, bottom: 26 },
    xAxis: {
      type: 'category',
      data: props.items.map((h) => h.hourLabel),
      axisLabel: { color: '#94a3b8', fontSize: 12, interval: 'auto' },
      axisLine: { lineStyle: { color: 'rgba(148,163,184,0.25)' } },
    },
    yAxis: [
      {
        type: 'value',
        axisLabel: { color: '#94a3b8', fontSize: 12 },
        splitLine: { lineStyle: { color: 'rgba(148,163,184,0.12)' } },
      },
      {
        type: 'value',
        min: 90,
        max: 100,
        axisLabel: { color: '#10b981', fontSize: 12, formatter: '{value}%' },
        splitLine: { show: false },
      },
    ],
    series: [
      {
        name: '小时产量',
        type: 'line',
        smooth: true,
        symbol: 'none',
        data: props.items.map((h) => h.outputQuantity),
        lineStyle: { color: '#38bdf8', width: 2 },
        areaStyle: { color: 'rgba(56,189,248,0.14)' },
      },
      {
        name: '良率(%)',
        type: 'line',
        yAxisIndex: 1,
        smooth: true,
        symbol: 'none',
        data: props.items.map((h) => h.yieldRate),
        lineStyle: { color: '#10b981', width: 2 },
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
      <h2>24 小时产出与良率趋势</h2>
      <span>双轴实时聚合</span>
    </div>
    <div v-if="props.items.length === 0" class="empty-slot">暂无小时产出趋势数据</div>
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
