<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { DefectReasonItem } from '@/api/dashboard'

const props = defineProps<{
  items: DefectReasonItem[]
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
    tooltip: { trigger: 'item', formatter: '{b}: {c} 件 ({d}%)' },
    legend: {
      type: 'scroll',
      orient: 'vertical',
      left: '58%',
      right: 4,
      top: 'middle',
      itemWidth: 10,
      itemHeight: 8,
      itemGap: 8,
      pageIconColor: '#38bdf8',
      pageIconInactiveColor: '#475569',
      pageTextStyle: { color: '#94a3b8', fontSize: 11 },
      textStyle: {
        color: '#cbd5e1',
        fontSize: 12,
        width: 110,
        overflow: 'truncate',
      },
    },
    color: ['#38bdf8', '#10b981', '#f59e0b', '#818cf8', '#f43f5e', '#22d3ee', '#a3e635', '#fb923c'],
    series: [
      {
        type: 'pie',
        radius: ['34%', '52%'],
        center: ['27%', '50%'],
        avoidLabelOverlap: true,
        label: { show: false },
        emphasis: { scale: true, scaleSize: 4 },
        data: props.items.map((d) => ({ name: d.defectName, value: d.quantity })),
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
      <h2>不良品原因占比</h2>
      <span>Top 工艺缺陷</span>
    </div>
    <div v-if="props.items.length === 0" class="empty-slot">当前周期暂未检出集中不良项</div>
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
