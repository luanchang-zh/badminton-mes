<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  createDemoDashboardOverview,
  exportDashboardExcel,
  exportDashboardPpt,
  exportDashboardWord,
  getDashboardOverview,
  triggerDashboardRefresh,
  type DashboardOverview,
  type DashboardWsMessage,
} from '@/api/dashboard'
import { isMockSession } from '@/utils/request'
import { useDashboardSocket } from './composables/useDashboardSocket'
import ScreenHeader from './components/ScreenHeader.vue'
import KpiSummaryStrip from './components/KpiSummaryStrip.vue'
import ProcessOutputChart from './components/ProcessOutputChart.vue'
import HourlyTrendChart from './components/HourlyTrendChart.vue'
import ChinaFlowMap from './components/ChinaFlowMap.vue'
import EquipmentOeeGauge from './components/EquipmentOeeGauge.vue'
import DefectReasonRing from './components/DefectReasonRing.vue'

defineOptions({ name: 'DashboardScreenView' })

const router = useRouter()
const overview = ref<DashboardOverview>(createEmptyOverview())
const loading = ref(true)
const loadError = ref('')
const lastMqTime = ref('')
const refreshing = ref(false)
const exporting = ref(false)
const isFullscreen = ref(false)

let fallbackPollTimer: number | null = null

function createEmptyOverview(): DashboardOverview {
  return {
    snapshotTime: '--',
    version: 0,
    dataStatus: 'LOADING',
    kpiSummary: {
      planQuantity: 0,
      finishQuantity: 0,
      goodQuantity: 0,
      defectQuantity: 0,
      yieldRate: 0,
      equipmentTotalCount: 0,
      onlineEquipmentCount: 0,
      openAndonCount: 0,
      criticalAndonCount: 0,
    },
    processOutputs: [],
    hourlyTrends: [],
    defectReasons: [],
    equipmentOee: {
      utilizationRate: 0,
      totalCount: 0,
      runningCount: 0,
      unavailableCount: 0,
      idleCount: 0,
    },
    regionalFlows: [],
  }
}

function applyWsMessage(msg: DashboardWsMessage) {
  if (!msg.data) return
  // 重连时允许服务重启后的新基线。旧增量不能覆盖较新的快照。
  if (msg.type === 'DELTA' && msg.version < overview.value.version) return
  if (msg.triggerSource === 'MQ_REPORT_APPROVED') {
    lastMqTime.value = msg.serverTime?.match(/\d{2}:\d{2}:\d{2}/)?.[0] ?? ''
  }
  overview.value = {
    ...overview.value,
    version: msg.version ?? overview.value.version,
    snapshotTime: msg.serverTime ?? overview.value.snapshotTime,
    dataStatus: 'LIVE',
    kpiSummary: msg.data.kpiSummary ?? overview.value.kpiSummary,
    processOutputs: msg.data.processOutputs ?? overview.value.processOutputs,
    hourlyTrends: msg.data.hourlyTrends ?? overview.value.hourlyTrends,
    defectReasons: msg.data.defectReasons ?? overview.value.defectReasons,
    equipmentOee: msg.data.equipmentOee ?? overview.value.equipmentOee,
    regionalFlows: msg.data.regionalFlows ?? overview.value.regionalFlows,
  }
  loadError.value = ''
  loading.value = false
}

const { status: wsStatus } = useDashboardSocket({
  onMessage: applyWsMessage,
})

async function fetchOverview() {
  if (isMockSession()) {
    overview.value = createDemoDashboardOverview()
    loadError.value = ''
    loading.value = false
    return
  }
  const before = overview.value
  try {
    const snapshot = await getDashboardOverview()
    // 首屏和手动刷新时，HTTP 返回可能晚于同一时段的 MQ 推送。
    if (overview.value !== before) return
    overview.value = snapshot
    loadError.value = ''
  } catch (err) {
    if (overview.value !== before) return
    loadError.value = err instanceof Error ? err.message : '加载实时大屏快照失败'
  } finally {
    loading.value = false
  }
}

async function handleManualRefresh() {
  if (refreshing.value) return
  refreshing.value = true
  try {
    if (isMockSession()) {
      const next = { ...overview.value }
      next.version += 1
      next.kpiSummary = {
        ...next.kpiSummary,
        finishQuantity: next.kpiSummary.finishQuantity + 24,
        goodQuantity: next.kpiSummary.goodQuantity + 24,
      }
      overview.value = next
      ElMessage.success(`演示模式已模拟推送快照 v${next.version}`)
      return
    }
    const receipt = await triggerDashboardRefresh()
    await fetchOverview()
    ElMessage.success(`已广播最新快照 v${receipt.version}`)
  } finally {
    refreshing.value = false
  }
}

async function handleExport(kind: 'excel' | 'word' | 'ppt') {
  if (exporting.value) return
  exporting.value = true
  try {
    if (kind === 'excel') await exportDashboardExcel()
    else if (kind === 'word') await exportDashboardWord()
    else await exportDashboardPpt()
    ElMessage.success('报表导出任务已触发')
  } finally {
    exporting.value = false
  }
}

function handleToggleFullscreen() {
  if (!document.fullscreenElement) {
    void document.documentElement.requestFullscreen?.()
  } else {
    void document.exitFullscreen?.()
  }
}

function syncFullscreenState() {
  isFullscreen.value = Boolean(document.fullscreenElement)
}

onMounted(() => {
  void fetchOverview()
  document.addEventListener('fullscreenchange', syncFullscreenState)
  // 当 WebSocket 尚未连上时，每 30 秒通过 REST 兜底刷新一次
  fallbackPollTimer = window.setInterval(() => {
    if (!isMockSession() && !document.hidden && wsStatus.value !== 'CONNECTED') {
      void fetchOverview()
    }
  }, 30000)
})

onUnmounted(() => {
  document.removeEventListener('fullscreenchange', syncFullscreenState)
  if (fallbackPollTimer !== null) {
    window.clearInterval(fallbackPollTimer)
  }
})
</script>

<template>
  <div class="screen-shell">
    <ScreenHeader
      :version="overview.version"
      :snapshot-time="overview.snapshotTime"
      :ws-status="wsStatus"
      :last-mq-time="lastMqTime"
      :refreshing="refreshing"
      :exporting="exporting"
      :is-fullscreen="isFullscreen"
      @refresh="handleManualRefresh"
      @export="handleExport"
      @toggle-fullscreen="handleToggleFullscreen"
      @back-dashboard="router.push('/dashboard')"
    />

    <div v-if="loadError" class="screen-error">
      <span>{{ loadError }}</span>
      <button type="button" class="retry-btn" @click="fetchOverview">重新加载</button>
    </div>

    <KpiSummaryStrip :kpi="overview.kpiSummary" :version="overview.version" />

    <div v-if="loading" class="screen-loading">正在加载实时生产大屏快照...</div>

    <div v-else class="screen-grid">
      <div class="col-stack">
        <ProcessOutputChart :items="overview.processOutputs" />
        <HourlyTrendChart :items="overview.hourlyTrends" />
      </div>

      <ChinaFlowMap :flows="overview.regionalFlows" />

      <div class="col-stack">
        <EquipmentOeeGauge :oee="overview.equipmentOee" />
        <DefectReasonRing :items="overview.defectReasons" />
      </div>
    </div>
  </div>
</template>

<style scoped>
.screen-shell {
  height: 100vh;
  width: 100%;
  background: #060d1a;
  color: #f1f5f9;
  padding: 12px 16px 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  overflow: hidden;
}

.screen-error {
  flex-shrink: 0;
  padding: 8px 14px;
  border: 1px solid rgb(239 68 68 / 45%);
  background: rgb(239 68 68 / 12%);
  color: #fecaca;
  border-radius: 6px;
  font-size: 13px;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.retry-btn {
  border: 1px solid rgb(248 113 113 / 50%);
  background: transparent;
  color: #fff;
  padding: 4px 10px;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
}

.screen-loading {
  flex: 1;
  display: grid;
  place-items: center;
  font-size: 14px;
  color: #94a3b8;
}

.screen-grid {
  flex: 1;
  min-height: 0;
  display: grid;
  grid-template-columns: 370px 1fr 370px;
  gap: 12px;
}

.col-stack {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 0;
}

@media (max-width: 1280px) {
  .screen-shell {
    height: auto;
    min-height: 100vh;
    overflow: auto;
  }

  .screen-grid {
    grid-template-columns: 1fr;
  }
}
</style>
