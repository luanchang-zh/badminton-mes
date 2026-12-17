<script setup lang="ts">
import { onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { EquipmentOeeMetric } from '@/api/dashboard'

const props = defineProps<{
  oee: EquipmentOeeMetric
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
    series: [
      {
        type: 'gauge',
        startAngle: 205,
        endAngle: -25,
        min: 0,
        max: 100,
        radius: '92%',
        center: ['50%', '58%'],
        progress: { show: true, width: 12, itemStyle: { color: '#38bdf8' } },
        axisLine: { lineStyle: { width: 12, color: [[1, 'rgba(148,163,184,0.16)']] } },
        axisTick: { show: false },
        splitLine: { length: 8, lineStyle: { color: 'rgba(148,163,184,0.35)' } },
        axisLabel: { show: false },
        pointer: { show: false },
        detail: {
          valueAnimation: true,
          offsetCenter: [0, '4%'],
          fontSize: 28,
          fontWeight: 700,
          color: '#f8fafc',
          formatter: '{value}%',
        },
        data: [{ value: Number(props.oee.utilizationRate ?? 0) }],
      },
    ],
  })
}

watch(() => props.oee, renderChart, { deep: true })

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
      <h2>设备综合稼动率</h2>
      <span>OEE 实时监控</span>
    </div>
    <div ref="chartRef" class="chart-slot" />
    <div class="oee-footer tabular">
      <div>
        <strong class="oee-green">{{ props.oee.runningCount }}</strong>
        <span>运行中</span>
      </div>
      <div>
        <strong class="oee-amber">{{ props.oee.idleCount }}</strong>
        <span>空闲待料</span>
      </div>
      <div>
        <strong class="oee-red">{{ props.oee.unavailableCount }}</strong>
        <span>停机维护</span>
      </div>
    </div>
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
  margin-bottom: 4px;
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
  min-height: 150px;
  width: 100%;
}

.oee-footer {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  border-top: 1px solid rgb(148 163 184 / 16%);
  padding-top: 8px;
  margin-top: 4px;
  text-align: center;
  flex-shrink: 0;
}

.oee-footer strong {
  display: block;
  font-size: 16px;
}

.oee-footer span {
  font-size: 12px;
  color: #94a3b8;
}

.oee-green { color: #10b981; }
.oee-amber { color: #f59e0b; }
.oee-red { color: #ef4444; }

.tabular {
  font-variant-numeric: tabular-nums;
}
</style>
