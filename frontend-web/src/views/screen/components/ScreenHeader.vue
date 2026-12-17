<script setup lang="ts">
import { onMounted, onUnmounted, ref } from 'vue'
import brandLogo from '@/assets/images/sidebar-mes-logo-refined.webp'
import type { SocketStatus } from '../composables/useDashboardSocket'

const props = defineProps<{
  version: number
  snapshotTime: string
  wsStatus: SocketStatus
  lastMqTime: string
  refreshing: boolean
  exporting: boolean
  isFullscreen: boolean
}>()

const emit = defineEmits<{
  refresh: []
  export: [kind: 'excel' | 'word' | 'ppt']
  toggleFullscreen: []
  backDashboard: []
}>()

const clock = ref('')
const fullDateTime = ref('')
const menuOpen = ref(false)
let clockTimer: number | null = null

function updateClock() {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  const hms = `${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
  clock.value = hms
  fullDateTime.value = `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${hms}`
}

function handleDocumentClick() {
  menuOpen.value = false
}

function handleExport(kind: 'excel' | 'word' | 'ppt') {
  menuOpen.value = false
  emit('export', kind)
}

onMounted(() => {
  updateClock()
  clockTimer = window.setInterval(updateClock, 1000)
  document.addEventListener('click', handleDocumentClick)
})

onUnmounted(() => {
  if (clockTimer !== null) window.clearInterval(clockTimer)
  document.removeEventListener('click', handleDocumentClick)
})
</script>

<template>
  <header class="screen-header">
    <div class="screen-brand">
      <img :src="brandLogo" alt="羽毛球 MES 徽标" />
      <h1>羽毛球 MES 实时生产指挥大屏</h1>
    </div>

    <div class="screen-meta">
      <span v-if="props.wsStatus === 'CONNECTED'" class="push-status" :title="'快照版本 v' + props.version">
        {{ props.lastMqTime ? '最近报工推送 ' + props.lastMqTime : '实时连接正常' }}
      </span>
      <span v-else-if="props.wsStatus !== 'DEMO'" class="push-status is-waiting">正在连接大屏</span>
      <span class="screen-meta__time tabular">{{ fullDateTime }}</span>
    </div>

    <div class="screen-actions">
      <span class="screen-clock tabular">{{ clock }}</span>
      <button
        type="button"
        class="btn-dark btn-dark--primary"
        :disabled="props.refreshing"
        @click="emit('refresh')"
      >
        {{ props.refreshing ? '刷新中...' : '触发刷新' }}
      </button>

      <div class="poi-dropdown" @click.stop>
        <button
          type="button"
          class="btn-dark"
          :disabled="props.exporting"
          aria-haspopup="menu"
          :aria-expanded="menuOpen"
          @click="menuOpen = !menuOpen"
        >
          {{ props.exporting ? '导出中...' : '导出报表' }}
          <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" aria-hidden="true">
            <path d="M6 9l6 6 6-6" />
          </svg>
        </button>

        <div v-show="menuOpen" class="poi-menu" role="menu">
          <button type="button" role="menuitem" @click="handleExport('excel')">
            <span>生产进度与工资汇总</span>
            <small>.xlsx</small>
          </button>
          <button type="button" role="menuitem" @click="handleExport('word')">
            <span>质量检验报告</span>
            <small>.docx</small>
          </button>
          <button type="button" role="menuitem" @click="handleExport('ppt')">
            <span>实时生产运行简报</span>
            <small>.pptx</small>
          </button>
        </div>
      </div>

      <button type="button" class="btn-dark" @click="emit('backDashboard')">返回工作台</button>

      <button
        type="button"
        class="btn-dark"
        :title="props.isFullscreen ? '退出全屏' : '全屏显示'"
        aria-label="切换全屏"
        @click="emit('toggleFullscreen')"
      >
        <svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.75" aria-hidden="true">
          <path d="M8 3H5a2 2 0 0 0-2 2v3m18 0V5a2 2 0 0 0-2-2h-3m0 18h3a2 2 0 0 0 2-2v-3M3 16v3a2 2 0 0 0 2 2h3" />
        </svg>
      </button>
    </div>
  </header>
</template>

<style scoped>
.screen-header {
  min-height: 52px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  padding: 6px 16px;
  background: #0c1729;
  border: 1px solid rgb(148 163 184 / 16%);
  border-radius: 6px;
}

.screen-brand {
  display: flex;
  align-items: center;
  gap: 12px;
}

.screen-brand img {
  width: 34px;
  height: 34px;
  object-fit: contain;
  border-radius: 4px;
}

.screen-brand h1 {
  margin: 0;
  font-size: 18px;
  font-weight: 700;
  letter-spacing: 0.02em;
  color: #f8fafc;
  white-space: nowrap;
}

.screen-meta {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
}

.push-status {
  font-size: 13px;
  font-variant-numeric: tabular-nums;
  color: #5eead4;
}

.push-status.is-waiting {
  color: #fbbf24;
}

.screen-meta__time {
  font-size: 13px;
  color: #cbd5e1;
  letter-spacing: 0.02em;
}

.screen-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.screen-clock {
  font-size: 15px;
  font-weight: 600;
  color: #e2e8f0;
  margin-right: 4px;
}

.poi-dropdown {
  position: relative;
}

.btn-dark {
  height: 32px;
  padding: 0 12px;
  border-radius: 4px;
  border: 1px solid rgb(148 163 184 / 25%);
  background: #102038;
  color: #e2e8f0;
  cursor: pointer;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  white-space: nowrap;
  transition: border-color 0.15s ease, background-color 0.15s ease;
}

.btn-dark:hover:not(:disabled) {
  border-color: #38bdf8;
  background: #152a48;
}

.btn-dark:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.btn-dark--primary {
  background: #286bb4;
  border-color: #286bb4;
  color: #fff;
}

.btn-dark--primary:hover:not(:disabled) {
  background: #1f5a9a;
  border-color: #1f5a9a;
}

.poi-menu {
  position: absolute;
  top: 38px;
  right: 0;
  width: 232px;
  background: #0f1d33;
  border: 1px solid rgb(148 163 184 / 28%);
  border-radius: 6px;
  padding: 6px;
  box-shadow: 0 12px 28px rgb(0 0 0 / 45%);
  z-index: 30;
}

.poi-menu button {
  width: 100%;
  text-align: left;
  border: 0;
  background: transparent;
  color: #e2e8f0;
  padding: 8px 10px;
  border-radius: 4px;
  cursor: pointer;
  font-size: 12px;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.poi-menu button:hover {
  background: rgb(56 189 248 / 14%);
}

.poi-menu small {
  color: #94a3b8;
}

.tabular {
  font-variant-numeric: tabular-nums;
}

@media (max-width: 900px) {
  .screen-meta,
  .screen-clock {
    display: none;
  }
  .screen-actions {
    flex-wrap: wrap;
  }
}
</style>
