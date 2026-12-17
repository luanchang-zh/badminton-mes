<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  exportDashboardExcel,
  exportDashboardPpt,
  exportDashboardWord,
  ingestDeviceCountBatchRaw,
  type DeviceBatchParseResp,
} from '@/api/dashboard'
import {
  clearImportedTraceLogs,
  clearSessionTraceLogs,
  importedTraceLogs,
  importLogFileText,
  sessionTraceLogs,
  type LogFileKind,
  type TraceLogEntry,
  type TraceSourceKind,
} from '@/stores/traceLog'
import { isMockSession } from '@/utils/request'

defineOptions({ name: 'ComponentsWorkbenchView' })

const router = useRouter()

type TabKey = 'poi' | 'fastjson' | 'log4j2'
const activeTab = ref<TabKey>('poi')

// ---------- Tab 1: Apache POI ----------
const batchNoInput = ref('B20261206-01')
const exportingType = ref<'excel' | 'word' | 'ppt' | null>(null)

async function handlePoiExport(kind: 'excel' | 'word' | 'ppt') {
  if (exportingType.value) return
  exportingType.value = kind
  try {
    if (kind === 'excel') await exportDashboardExcel()
    else if (kind === 'word') await exportDashboardWord(batchNoInput.value)
    else await exportDashboardPpt()
    ElMessage.success(
      isMockSession()
        ? '演示模式已模拟触发导出下载（连接后端可下载真实 Office 文件）'
        : '报表导出成功，已开始下载',
    )
  } finally {
    exportingType.value = null
  }
}

// ---------- Tab 2: Fastjson2 / Jackson ----------
const SAMPLES: Record<'array' | 'wrapped' | 'mixed', string> = {
  array: JSON.stringify(
    [
      {
        externalKey: 'DEV-PL01-20261206-0891',
        deviceId: 1,
        reportTime: '2026-12-06 14:21:10',
        currentCount: 180,
      },
      {
        externalKey: 'DEV-PL02-20261206-0892',
        deviceId: 2,
        reportTime: '2026-12-06 14:21:14',
        currentCount: 175,
      },
    ],
    null,
    2,
  ),
  wrapped: JSON.stringify(
    {
      gatewayId: 'GW-NINGBO-LINE-A',
      records: [
        {
          externalKey: 'DEV-GW-20261206-0901',
          deviceId: 1,
          reportTime: '2026-12-06 14:22:02',
          currentCount: 320,
        },
        {
          externalKey: 'DEV-GW-20261206-0902',
          deviceId: 3,
          reportTime: '2026-12-06 14:22:08',
          currentCount: 410,
        },
      ],
    },
    null,
    2,
  ),
  mixed: JSON.stringify(
    {
      gatewayId: 'GW-NINGBO-LINE-B',
      records: [
        {
          externalKey: 'DEV-MIX-20261206-0911',
          deviceId: 1,
          reportTime: '2026-12-06 14:23:10',
          currentCount: 150,
        },
        {
          externalKey: '',
          deviceId: 2,
          reportTime: '2026-12-06 14:23:15',
          currentCount: -12,
        },
      ],
    },
    null,
    2,
  ),
}

const rawJsonText = ref(SAMPLES.wrapped)
const parsing = ref(false)
const parseError = ref('')
const parseResult = ref<DeviceBatchParseResp | null>(null)

function loadSample(key: 'array' | 'wrapped' | 'mixed') {
  rawJsonText.value = SAMPLES[key]
  parseError.value = ''
}

function formatJsonInput() {
  try {
    const parsed = JSON.parse(rawJsonText.value)
    rawJsonText.value = JSON.stringify(parsed, null, 2)
    parseError.value = ''
  } catch (err) {
    parseError.value = err instanceof Error ? `JSON 格式无效：${err.message}` : 'JSON 格式无效'
  }
}

async function handleSubmitBatchRaw() {
  if (!rawJsonText.value.trim()) {
    parseError.value = '请输入设备原始 JSON 报文'
    return
  }
  parsing.value = true
  parseError.value = ''
  try {
    if (isMockSession()) {
      ElMessage.warning('当前为离线演示会话，暂无法写入后端；请使用真实后端账号体验完整 Fastjson2 解析入库')
      return
    }
    parseResult.value = await ingestDeviceCountBatchRaw(rawJsonText.value)
    ElMessage.success('Fastjson2 批量报文解析完成')
  } catch (err) {
    parseError.value = err instanceof Error ? err.message : '批量报文提交失败'
  } finally {
    parsing.value = false
  }
}

// ---------- Tab 3: Log4j2 链路与本地日志观测 ----------
const traceSource = ref<TraceSourceKind>('SESSION')
const fileFilter = ref<'ALL' | LogFileKind>('ALL')
const slowOnly = ref(false)
const traceSearch = ref('')
const selectedTraceId = ref('')
const logFileInputRef = ref<HTMLInputElement | null>(null)

const activeLogList = computed<TraceLogEntry[]>(() => {
  const base = traceSource.value === 'SESSION' ? sessionTraceLogs.value : importedTraceLogs.value
  const q = traceSearch.value.trim().toLowerCase()
  return base.filter((item) => {
    if (fileFilter.value !== 'ALL' && item.file !== fileFilter.value) return false
    if (slowOnly.value && item.durationMs <= 200) return false
    if (q) {
      const hitTrace = item.traceId.toLowerCase().includes(q)
      const hitUri = item.uri.toLowerCase().includes(q)
      if (!hitTrace && !hitUri) return false
    }
    return true
  })
})

function toggleHighlightTrace(traceId: string) {
  if (!traceId || traceId === '-') return
  selectedTraceId.value = selectedTraceId.value === traceId ? '' : traceId
}

function copyGrepCommand(traceId: string) {
  if (!traceId || traceId === '-') return
  const cmd = `grep "${traceId}" backend-java/logs/perf.log backend-java/logs/app.log`
  void navigator.clipboard?.writeText(cmd)
  ElMessage.success(`已复制日志定位命令：${traceId.slice(0, 12)}...`)
}

function triggerLogFilePick() {
  logFileInputRef.value?.click()
}

async function handleLogFileSelected(event: Event) {
  const input = event.target as HTMLInputElement
  const files = input.files
  if (!files || files.length === 0) return

  let count = 0
  for (const file of Array.from(files)) {
    const content = await file.text()
    count += importLogFileText(file.name, content)
  }
  traceSource.value = 'LOCAL_FILE'
  input.value = ''
  ElMessage.success(`已解析导入 ${count} 条 Log4j2 日志记录`)
}

function handleClearLogs() {
  selectedTraceId.value = ''
  if (traceSource.value === 'SESSION') clearSessionTraceLogs()
  else clearImportedTraceLogs()
}
</script>

<template>
  <div class="workbench-wrap">
    <div class="workbench-card">
      <div class="workspace-top">
        <div>
          <h1>必做 Java 组件业务工作台</h1>
          <p>
            分别对应后端 Apache POI 三格式报表导出、Fastjson2 设备原始报文批量解析（Jackson 保留标准 REST DTO 契约）及 Log4j2 三档链路追踪。
          </p>
        </div>
        <button type="button" class="btn-outline" @click="router.push('/screen')">
          打开实时数据大屏
        </button>
      </div>

      <div class="hairline-tabs" role="tablist" aria-label="必做组件切换">
        <button
          type="button"
          class="hairline-tab"
          role="tab"
          :aria-selected="activeTab === 'poi'"
          @click="activeTab = 'poi'"
        >
          Apache POI 多格式导出
        </button>
        <button
          type="button"
          class="hairline-tab"
          role="tab"
          :aria-selected="activeTab === 'fastjson'"
          @click="activeTab = 'fastjson'"
        >
          Fastjson2 / Jackson 报文解析
        </button>
        <button
          type="button"
          class="hairline-tab"
          role="tab"
          :aria-selected="activeTab === 'log4j2'"
          @click="activeTab = 'log4j2'"
        >
          Log4j2 日志与耗时追踪
        </button>
      </div>

      <!-- Tab 1: POI -->
      <div v-show="activeTab === 'poi'" class="tab-pane">
        <div class="poi-grid">
          <div class="poi-col">
            <div class="poi-col__head">
              <h2>生产进度与计件工资汇总</h2>
              <span class="ext-badge">.xlsx</span>
            </div>
            <div class="poi-endpoint">GET /api/report/dashboard/export/excel</div>
            <ul class="poi-meta-list">
              <li>Sheet 1：生产订单进度（合并表头、状态列、计划/完工 SUM 公式汇总）</li>
              <li>Sheet 2：计件工资汇总（工号、单价、报工数、实发金额合计）</li>
              <li>由 Apache POI XSSFWorkbook 实时生成并返回二进制下载流</li>
            </ul>
            <button
              type="button"
              class="btn-primary"
              :disabled="exportingType !== null"
              @click="handlePoiExport('excel')"
            >
              {{ exportingType === 'excel' ? '正在生成...' : '导出 Excel 汇总表' }}
            </button>
          </div>

          <div class="poi-col">
            <div class="poi-col__head">
              <h2>单批次质量检验报告</h2>
              <span class="ext-badge">.docx</span>
            </div>
            <div class="poi-endpoint">GET /api/report/dashboard/export/word?batchNo=</div>
            <ul class="poi-meta-list">
              <li>由 XWPFDocument 渲染批次基础信息头、分项质检表及结论段落</li>
              <li>覆盖毛片弯折、胶水溢胶、球头偏心、飞行摆动等检验项</li>
            </ul>
            <label class="field-label">
              指定质检批次号（可选）
              <input v-model="batchNoInput" type="text" class="mes-input" placeholder="例如 B20261206-01" />
            </label>
            <button
              type="button"
              class="btn-primary"
              :disabled="exportingType !== null"
              @click="handlePoiExport('word')"
            >
              {{ exportingType === 'word' ? '正在生成...' : '导出 Word 质检报告' }}
            </button>
          </div>

          <div class="poi-col">
            <div class="poi-col__head">
              <h2>实时生产运行简报</h2>
              <span class="ext-badge">.pptx</span>
            </div>
            <div class="poi-endpoint">GET /api/report/dashboard/export/ppt</div>
            <ul class="poi-meta-list">
              <li>由 XMLSlideShow 生成 4 页演示幻灯片（封面、核心 KPI、工序表、巡检建议）</li>
              <li>直接取数自当前大屏聚合快照，适合车间晨会与汇报直接放映</li>
            </ul>
            <button
              type="button"
              class="btn-primary"
              :disabled="exportingType !== null"
              @click="handlePoiExport('ppt')"
            >
              {{ exportingType === 'ppt' ? '正在生成...' : '导出 PPT 运行简报' }}
            </button>
          </div>
        </div>
      </div>

      <!-- Tab 2: Fastjson2 / Jackson -->
      <div v-show="activeTab === 'fastjson'" class="tab-pane">
        <div class="notice-bar">
          双轨分工：标准业务 REST DTO 保持 <strong>Jackson</strong> 契约稳定；设备原始异构报文解析与大屏高频 WebSocket 推送使用
          <strong>Fastjson2</strong>（支持直接数组 <code>[...]</code> 与 <code>$.records</code> JSONPath 提取，单批上限 500 条）。
        </div>

        <div class="split-grid">
          <div>
            <div class="toolbar-row">
              <button type="button" class="btn-outline" @click="loadSample('array')">样本 1：直接数组</button>
              <button type="button" class="btn-outline" @click="loadSample('wrapped')">样本 2：$.records 包装</button>
              <button type="button" class="btn-outline" @click="loadSample('mixed')">样本 3：混合错误</button>
              <button type="button" class="btn-outline" @click="formatJsonInput">格式化</button>
              <button
                type="button"
                class="btn-primary"
                style="margin-left: auto"
                :disabled="parsing"
                @click="handleSubmitBatchRaw"
              >
                {{ parsing ? '解析提交中...' : '执行 Fastjson2 批量解析' }}
              </button>
            </div>
            <textarea
              v-model="rawJsonText"
              class="json-editor"
              aria-label="原始设备 JSON 报文"
              placeholder="在此输入或粘贴设备原始 JSON 报文..."
            />
          </div>

          <div>
            <div class="summary-bar tabular">
              <div>
                <strong>{{ parseResult?.totalCount ?? 0 }}</strong>
                <span>总记录数</span>
              </div>
              <div>
                <strong class="text-ok">{{ parseResult?.successCount ?? 0 }}</strong>
                <span>幂等成功</span>
              </div>
              <div>
                <strong class="text-err">{{ parseResult?.failedCount ?? 0 }}</strong>
                <span>校验/写入失败</span>
              </div>
            </div>

            <div v-if="parseError" class="error-banner">{{ parseError }}</div>

            <div v-else-if="!parseResult" class="empty-box">
              选择左侧报文样本或粘贴原始设备 JSON 后，点击「执行 Fastjson2 批量解析」查看逐条写入结果与字段错误定位。
            </div>

            <table v-else class="mes-table tabular">
              <thead>
                <tr>
                  <th>标识 / 序号</th>
                  <th>状态</th>
                  <th>业务编号 / 详情</th>
                </tr>
              </thead>
              <tbody>
                <tr v-for="(item, idx) in parseResult.results" :key="`ok-${idx}`">
                  <td>{{ item.businessNo || item.logId || `#${idx}` }}</td>
                  <td>
                    <span
                      class="status-chip"
                      :class="item.status === 'FAILED' ? 'status-chip--err' : 'status-chip--ok'"
                    >
                      {{ item.status }}
                    </span>
                  </td>
                  <td>{{ item.message }}</td>
                </tr>
                <tr v-for="err in parseResult.errors" :key="`err-${err.index}`">
                  <td>#{{ err.index }} {{ err.externalKey || '(空)' }}</td>
                  <td><span class="status-chip status-chip--err">FAILED</span></td>
                  <td class="text-err">{{ err.message }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </div>
      </div>

      <!-- Tab 3: Log4j2 -->
      <div v-show="activeTab === 'log4j2'" class="tab-pane">
        <div class="notice-bar">
          支持两种真实观测方式：<strong>当前会话请求</strong>（自动采集每次 `/api/**` 响应头里的真实 <code>X-Trace-Id</code> 与前端实测耗时）及
          <strong>导入本地日志文件</strong>（直接选择 <code>backend-java/logs/</code> 下的 <code>app.log</code>、<code>error.log</code>、<code>perf.log</code> 解析过滤）。
        </div>

        <div class="toolbar-row">
          <div class="seg-group" role="group" aria-label="日志数据源">
            <button
              type="button"
              class="btn-outline"
              :class="{ 'is-selected': traceSource === 'SESSION' }"
              @click="traceSource = 'SESSION'"
            >
              当前会话请求 ({{ sessionTraceLogs.length }})
            </button>
            <button
              type="button"
              class="btn-outline"
              :class="{ 'is-selected': traceSource === 'LOCAL_FILE' }"
              @click="traceSource = 'LOCAL_FILE'"
            >
              本地导入日志 ({{ importedTraceLogs.length }})
            </button>
          </div>

          <input
            ref="logFileInputRef"
            type="file"
            accept=".log,.txt"
            multiple
            style="display: none"
            @change="handleLogFileSelected"
          />
          <button type="button" class="btn-primary" @click="triggerLogFilePick">
            导入本地 Log4j2 文件
          </button>

          <button type="button" class="btn-outline" @click="fileFilter = 'ALL'">全部</button>
          <button type="button" class="btn-outline" @click="fileFilter = 'perf.log'">perf.log</button>
          <button type="button" class="btn-outline" @click="fileFilter = 'app.log'">app.log</button>
          <button type="button" class="btn-outline" @click="fileFilter = 'error.log'">error.log</button>

          <label class="checkbox-inline">
            <input v-model="slowOnly" type="checkbox" /> 仅看慢接口 (&gt; 200ms)
          </label>

          <input
            v-model="traceSearch"
            type="text"
            class="mes-input"
            placeholder="按 X-Trace-Id 或接口路径筛选"
            style="width: 220px; margin-left: auto"
          />
          <button type="button" class="btn-outline" @click="handleClearLogs">清空</button>
        </div>

        <div v-if="activeLogList.length === 0" class="empty-box">
          {{
            traceSource === 'SESSION'
              ? '当前会话暂无接口调用记录；切换页面、点击导出或刷新数据后将在此自动捕获真实 X-Trace-Id。'
              : '暂未导入本地日志；点击「导入本地 Log4j2 文件」选择 backend-java/logs/ 下的 app.log / error.log / perf.log。'
          }}
        </div>

        <table v-else class="mes-table tabular">
          <thead>
            <tr>
              <th>时间</th>
              <th>归档文件</th>
              <th>级别</th>
              <th>X-Trace-Id（点击高亮 / 右侧复制命令）</th>
              <th>方法 / 接口或事件</th>
              <th>状态</th>
              <th>耗时</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="row in activeLogList"
              :key="row.id"
              :class="{ 'is-highlighted': selectedTraceId !== '' && row.traceId === selectedTraceId }"
            >
              <td>{{ row.time.slice(11, 23) || row.time }}</td>
              <td>{{ row.file }}</td>
              <td>
                <span
                  class="status-chip"
                  :class="
                    row.level === 'ERROR'
                      ? 'status-chip--err'
                      : row.level === 'WARN'
                        ? 'status-chip--warn'
                        : 'status-chip--ok'
                  "
                >
                  {{ row.level }}
                </span>
              </td>
              <td>
                <div class="trace-cell">
                  <button
                    type="button"
                    class="trace-btn"
                    :disabled="row.traceId === '-'"
                    @click="toggleHighlightTrace(row.traceId)"
                  >
                    {{ row.traceId === '-' ? '-' : `${row.traceId.slice(0, 12)}...` }}
                  </button>
                  <button
                    v-if="row.traceId !== '-'"
                    type="button"
                    class="copy-btn"
                    @click="copyGrepCommand(row.traceId)"
                  >
                    复制 grep
                  </button>
                </div>
              </td>
              <td class="uri-cell" :title="row.uri">{{ row.method }} {{ row.uri }}</td>
              <td>{{ row.status }}</td>
              <td :class="{ 'slow-text': row.durationMs > 200 }">{{ row.durationMs }} ms</td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div>
</template>

<style scoped>
.workbench-wrap {
  padding: 0;
}

.workbench-card {
  background: #ffffff;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 20px 24px;
}

.workspace-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 12px;
}

.workspace-top h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
  color: #303133;
}

.workspace-top p {
  margin: 4px 0 0;
  font-size: 13px;
  color: #606266;
  max-width: 74ch;
}

/* Hairline Underline Tabs */
.hairline-tabs {
  display: flex;
  gap: 28px;
  border-bottom: 1px solid #e4e7ed;
  margin-bottom: 20px;
}

.hairline-tab {
  border: 0;
  background: transparent;
  padding: 10px 2px;
  font-size: 14px;
  font-weight: 500;
  color: #606266;
  cursor: pointer;
  position: relative;
}

.hairline-tab[aria-selected='true'] {
  color: #286bb4;
  font-weight: 600;
}

.hairline-tab[aria-selected='true']::after {
  content: '';
  position: absolute;
  left: 0;
  right: 0;
  bottom: -1px;
  height: 2px;
  background: #286bb4;
}

/* POI 三列无嵌套分割区 */
.poi-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  border: 1px solid #e4e7ed;
  border-radius: 6px;
}

.poi-col {
  padding: 20px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.poi-col + .poi-col {
  border-left: 1px solid #e4e7ed;
}

.poi-col__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.poi-col__head h2 {
  margin: 0;
  font-size: 16px;
  color: #303133;
}

.ext-badge {
  font-size: 12px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 4px;
  background: #eef5fc;
  color: #286bb4;
}

.poi-endpoint {
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  color: #475569;
  background: #f8fafc;
  padding: 6px 10px;
  border-radius: 4px;
  border: 1px solid #e4e7ed;
  word-break: break-all;
}

.poi-meta-list {
  margin: 0;
  padding-left: 18px;
  font-size: 13px;
  line-height: 1.65;
  color: #606266;
  flex: 1;
}

.field-label {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: #606266;
}

.mes-input {
  height: 34px;
  padding: 0 10px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  color: #303133;
  background: #fff;
}

.btn-primary {
  height: 36px;
  padding: 0 16px;
  border: 0;
  border-radius: 4px;
  background: #286bb4;
  color: #fff;
  font-weight: 500;
  font-size: 13px;
  cursor: pointer;
}

.btn-primary:hover:not(:disabled) {
  background: #1f5a9a;
}

.btn-primary:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.btn-outline {
  height: 34px;
  padding: 0 12px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  background: #fff;
  color: #303133;
  font-size: 13px;
  cursor: pointer;
}

.btn-outline:hover {
  border-color: #286bb4;
  color: #286bb4;
}

.btn-outline.is-selected {
  background: #eef5fc;
  border-color: #286bb4;
  color: #286bb4;
  font-weight: 600;
}

.notice-bar {
  padding: 10px 14px;
  background: #f8fafc;
  border: 1px solid #e4e7ed;
  border-radius: 4px;
  margin-bottom: 14px;
  font-size: 13px;
  color: #475569;
  line-height: 1.6;
}

.split-grid {
  display: grid;
  grid-template-columns: 1.05fr 0.95fr;
  gap: 20px;
}

.toolbar-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 12px;
  align-items: center;
}

.seg-group {
  display: inline-flex;
  gap: 6px;
}

.json-editor {
  width: 100%;
  height: 340px;
  padding: 12px;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  line-height: 1.55;
  color: #1e293b;
  background: #f8fafc;
  resize: vertical;
}

.summary-bar {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  border: 1px solid #e4e7ed;
  border-radius: 4px;
  margin-bottom: 12px;
  background: #fafafa;
}

.summary-bar > div {
  padding: 10px 14px;
}

.summary-bar > div + div {
  border-left: 1px solid #e4e7ed;
}

.summary-bar strong {
  display: block;
  font-size: 20px;
  color: #303133;
}

.summary-bar span {
  font-size: 12px;
  color: #606266;
}

.text-ok { color: #047857 !important; }
.text-err { color: #b91c1c !important; }

.error-banner {
  padding: 12px;
  border: 1px solid #fecaca;
  background: #fef2f2;
  color: #b91c1c;
  border-radius: 4px;
  font-size: 13px;
}

.empty-box {
  padding: 28px 16px;
  text-align: center;
  border: 1px dashed #dcdfe6;
  border-radius: 4px;
  color: #606266;
  font-size: 13px;
  line-height: 1.6;
}

.mes-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.mes-table th,
.mes-table td {
  border-bottom: 1px solid #e4e7ed;
  padding: 9px 10px;
  text-align: left;
}

.mes-table th {
  background: #f8fafc;
  color: #606266;
  font-weight: 600;
  font-size: 12px;
}

.mes-table tr.is-highlighted td {
  background: #eff6ff;
}

.status-chip {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 3px;
  font-size: 12px;
  font-weight: 500;
}

.status-chip--ok { background: #ecfdf5; color: #047857; }
.status-chip--warn { background: #fffbeb; color: #b45309; }
.status-chip--err { background: #fef2f2; color: #b91c1c; }

.trace-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.trace-btn {
  border: 0;
  background: #eef5fc;
  color: #286bb4;
  padding: 2px 6px;
  border-radius: 3px;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 12px;
  cursor: pointer;
}

.trace-btn:disabled {
  background: transparent;
  color: #606266;
  cursor: default;
}

.copy-btn {
  border: 1px solid #dcdfe6;
  background: #fff;
  color: #475569;
  padding: 2px 6px;
  border-radius: 3px;
  font-size: 12px;
  cursor: pointer;
}

.copy-btn:hover {
  border-color: #286bb4;
  color: #286bb4;
}

.uri-cell {
  max-width: 340px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.slow-text {
  font-weight: 700;
  color: #b45309;
}

.checkbox-inline {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: #303133;
}

.tabular {
  font-variant-numeric: tabular-nums;
}

@media (max-width: 1024px) {
  .poi-grid,
  .split-grid {
    grid-template-columns: 1fr;
  }
  .poi-col + .poi-col {
    border-left: 0;
    border-top: 1px solid #e4e7ed;
  }
}
</style>
