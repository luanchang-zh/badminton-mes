<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import type { KpiSummary } from '@/api/dashboard'

const props = defineProps<{
  kpi: KpiSummary
  version: number
}>()

const flashing = ref(false)
let flashTimer: number | null = null

watch(
  () => props.version,
  (next, prev) => {
    if (prev && next !== prev) {
      flashing.value = true
      if (flashTimer !== null) window.clearTimeout(flashTimer)
      flashTimer = window.setTimeout(() => {
        flashing.value = false
      }, 650)
    }
  },
)

const completionRate = computed(() => {
  if (!props.kpi.planQuantity) return '0.0'
  return ((props.kpi.finishQuantity / props.kpi.planQuantity) * 100).toFixed(1)
})

const yieldText = computed(() => Number(props.kpi.yieldRate ?? 0).toFixed(2))
</script>

<template>
  <div class="kpi-strip">
    <div class="kpi-cell">
      <div class="kpi-label">
        <span>当日计划量（只）</span>
        <span>全车间排产</span>
      </div>
      <div class="kpi-value tabular">{{ props.kpi.planQuantity.toLocaleString() }}</div>
      <div class="kpi-sub">覆盖制羽、植毛、测速全链路</div>
    </div>

    <div class="kpi-cell" :class="{ 'is-flash': flashing }">
      <div class="kpi-label">
        <span>实时完工量（只）</span>
        <span class="tabular">达成 {{ completionRate }}%</span>
      </div>
      <div class="kpi-value kpi-value--blue tabular">
        {{ props.kpi.finishQuantity.toLocaleString() }}
      </div>
      <div class="kpi-sub tabular">
        良品 {{ props.kpi.goodQuantity.toLocaleString() }} · 不良 {{ props.kpi.defectQuantity.toLocaleString() }}
      </div>
    </div>

    <div class="kpi-cell" :class="{ 'is-flash': flashing }">
      <div class="kpi-label">
        <span>整体良率</span>
        <span>目标 ≥ 97.5%</span>
      </div>
      <div class="kpi-value kpi-value--green tabular">{{ yieldText }}%</div>
      <div class="kpi-sub">实时报工联动统计</div>
    </div>

    <div class="kpi-cell">
      <div class="kpi-label">
        <span>在线运行设备（台）</span>
        <span class="tabular">总数 {{ props.kpi.equipmentTotalCount }}</span>
      </div>
      <div class="kpi-value tabular">{{ props.kpi.onlineEquipmentCount }}</div>
      <div class="kpi-sub tabular">
        离线或维护 {{ Math.max(0, props.kpi.equipmentTotalCount - props.kpi.onlineEquipmentCount) }} 台
      </div>
    </div>

    <div class="kpi-cell">
      <div class="kpi-label">
        <span>待处理安灯异常</span>
        <span>分布式锁巡检</span>
      </div>
      <div class="kpi-value kpi-value--amber tabular">{{ props.kpi.openAndonCount }}</div>
      <div class="kpi-sub tabular">其中紧急升级 {{ props.kpi.criticalAndonCount }} 条</div>
    </div>
  </div>
</template>

<style scoped>
.kpi-strip {
  flex-shrink: 0;
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  background: #0c1729;
  border: 1px solid rgb(148 163 184 / 16%);
  border-radius: 6px;
}

.kpi-cell {
  padding: 10px 16px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  transition: background-color 0.3s ease;
}

.kpi-cell + .kpi-cell {
  border-left: 1px solid rgb(148 163 184 / 16%);
}

.kpi-cell.is-flash {
  background: rgb(56 189 248 / 14%);
}

.kpi-label {
  font-size: 12px;
  color: #94a3b8;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.kpi-value {
  font-size: 26px;
  font-weight: 700;
  line-height: 1.15;
  color: #f8fafc;
}

.kpi-value--blue { color: #38bdf8; }
.kpi-value--green { color: #10b981; }
.kpi-value--amber { color: #f59e0b; }

.kpi-sub {
  font-size: 12px;
  color: #94a3b8;
}

.tabular {
  font-variant-numeric: tabular-nums;
}

@media (max-width: 1200px) {
  .kpi-strip {
    grid-template-columns: repeat(2, 1fr);
  }
  .kpi-cell {
    border-left: 0 !important;
    border-top: 1px solid rgb(148 163 184 / 16%);
  }
  .kpi-cell:first-child {
    border-top: 0;
  }
}
</style>
