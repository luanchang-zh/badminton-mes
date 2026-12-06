import { download, get, post } from '@/utils/request'

export interface KpiSummary {
  planQuantity: number
  finishQuantity: number
  goodQuantity: number
  defectQuantity: number
  yieldRate: number
  equipmentTotalCount: number
  onlineEquipmentCount: number
  openAndonCount: number
  criticalAndonCount: number
}

export interface ProcessOutputItem {
  processCode: string
  processName: string
  inputQuantity: number
  goodQuantity: number
  defectQuantity: number
}

export interface HourlyTrendItem {
  hourLabel: string
  outputQuantity: number
  goodQuantity: number
  defectQuantity: number
  yieldRate: number
}

export interface DefectReasonItem {
  defectCode: string
  defectName: string
  quantity: number
  ratio: number
}

export interface EquipmentOeeMetric {
  utilizationRate: number
  totalCount: number
  runningCount: number
  unavailableCount: number
  idleCount: number
}

export interface RegionalFlowItem {
  regionName: string
  workshopName: string
  longitude: number
  latitude: number
  orderCount: number
  planQuantity: number
  finishQuantity: number
  yieldRate: number
}

export interface DashboardOverview {
  snapshotTime: string
  version: number
  dataStatus: string
  kpiSummary: KpiSummary
  processOutputs: ProcessOutputItem[]
  hourlyTrends: HourlyTrendItem[]
  defectReasons: DefectReasonItem[]
  equipmentOee: EquipmentOeeMetric
  regionalFlows: RegionalFlowItem[]
}

export interface DashboardPushResult {
  version: number
  pushType: string
  activeSessions: number
  changedSections: string[]
  serverTime: string
}

export interface DashboardWsMessage {
  type: 'FULL' | 'DELTA' | string
  triggerSource?: string
  version: number
  serverTime: string
  changedSections?: string[]
  data?: Partial<DashboardOverview>
}

export interface IntegrationWriteResult {
  logId: number | null
  status: string
  businessId: number | null
  businessNo: string | null
  errorCode: string | null
  message: string
}

export interface DeviceBatchItemError {
  index: number
  externalKey: string | null
  message: string
}

export interface DeviceBatchParseResp {
  totalCount: number
  successCount: number
  failedCount: number
  results: IntegrationWriteResult[]
  errors: DeviceBatchItemError[]
}

/** 获取实时大屏完整快照 */
export function getDashboardOverview(): Promise<DashboardOverview> {
  return get('/report/dashboard/overview')
}

/** 手动触发大屏快照重算与 WebSocket 广播 */
export function triggerDashboardRefresh(): Promise<DashboardPushResult> {
  return post('/report/dashboard/refresh')
}

/** Apache POI 导出：生产进度与计件工资汇总 (.xlsx) */
export function exportDashboardExcel(): Promise<void> {
  return download('/report/dashboard/export/excel', undefined, 'mes-production-wage-report.xlsx')
}

/** Apache POI 导出：单批次质量检验报告 (.docx) */
export function exportDashboardWord(batchNo?: string): Promise<void> {
  const cleanBatch = batchNo?.trim()
  const fileName = cleanBatch
    ? `mes-quality-report-${cleanBatch}.docx`
    : 'mes-quality-report.docx'
  return download(
    '/report/dashboard/export/word',
    cleanBatch ? { batchNo: cleanBatch } : undefined,
    fileName,
  )
}

/** Apache POI 导出：实时生产运行简报 (.pptx) */
export function exportDashboardPpt(): Promise<void> {
  return download('/report/dashboard/export/ppt', undefined, 'mes-production-brief.pptx')
}

/** Fastjson2 原始报文批量解析（原样发送 JSON 文本，不被 Axios 二次序列化） */
export function ingestDeviceCountBatchRaw(rawPayload: string): Promise<DeviceBatchParseResp> {
  return post('/integration/device_counts/batch_raw', rawPayload, {
    headers: { 'Content-Type': 'application/json' },
    transformRequest: [(data: unknown) => data],
  })
}

/** 仅在演示模式 (isMockSession) 下提供的本地示例大屏数据 */
export function createDemoDashboardOverview(): DashboardOverview {
  const now = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  const snapshotTime = `${now.getFullYear()}-${p(now.getMonth() + 1)}-${p(now.getDate())} ${p(now.getHours())}:${p(now.getMinutes())}:${p(now.getSeconds())}`

  return {
    snapshotTime,
    version: 1,
    dataStatus: 'DEMO_MODE',
    kpiSummary: {
      planQuantity: 18600,
      finishQuantity: 15240,
      goodQuantity: 14958,
      defectQuantity: 282,
      yieldRate: 98.15,
      equipmentTotalCount: 48,
      onlineEquipmentCount: 44,
      openAndonCount: 2,
      criticalAndonCount: 1,
    },
    processOutputs: [
      { processCode: 'PROC-01', processName: '选毛分级', inputQuantity: 3400, goodQuantity: 3180, defectQuantity: 38 },
      { processCode: 'PROC-02', processName: '插毛植毛', inputQuantity: 3200, goodQuantity: 2940, defectQuantity: 64 },
      { processCode: 'PROC-03', processName: '勾线捆绑', inputQuantity: 3100, goodQuantity: 2790, defectQuantity: 52 },
      { processCode: 'PROC-04', processName: '注胶烘干', inputQuantity: 3000, goodQuantity: 2620, defectQuantity: 74 },
      { processCode: 'PROC-05', processName: '飞行测速', inputQuantity: 2950, goodQuantity: 2480, defectQuantity: 36 },
      { processCode: 'PROC-06', processName: '成品包装', inputQuantity: 2950, goodQuantity: 2348, defectQuantity: 18 },
    ],
    hourlyTrends: [
      { hourLabel: '00:00', outputQuantity: 320, goodQuantity: 312, defectQuantity: 8, yieldRate: 97.5 },
      { hourLabel: '02:00', outputQuantity: 295, goodQuantity: 288, defectQuantity: 7, yieldRate: 97.63 },
      { hourLabel: '04:00', outputQuantity: 290, goodQuantity: 284, defectQuantity: 6, yieldRate: 97.93 },
      { hourLabel: '06:00', outputQuantity: 420, goodQuantity: 412, defectQuantity: 8, yieldRate: 98.1 },
      { hourLabel: '08:00', outputQuantity: 840, goodQuantity: 826, defectQuantity: 14, yieldRate: 98.33 },
      { hourLabel: '10:00', outputQuantity: 965, goodQuantity: 950, defectQuantity: 15, yieldRate: 98.45 },
      { hourLabel: '12:00', outputQuantity: 710, goodQuantity: 696, defectQuantity: 14, yieldRate: 98.03 },
      { hourLabel: '14:00', outputQuantity: 985, goodQuantity: 970, defectQuantity: 15, yieldRate: 98.48 },
      { hourLabel: '16:00', outputQuantity: 910, goodQuantity: 893, defectQuantity: 17, yieldRate: 98.13 },
      { hourLabel: '18:00', outputQuantity: 690, goodQuantity: 676, defectQuantity: 14, yieldRate: 97.97 },
      { hourLabel: '20:00', outputQuantity: 610, goodQuantity: 598, defectQuantity: 12, yieldRate: 98.03 },
      { hourLabel: '22:00', outputQuantity: 480, goodQuantity: 471, defectQuantity: 9, yieldRate: 98.13 },
    ],
    defectReasons: [
      { defectCode: 'DEF-GLUE', defectName: '胶水溢胶', quantity: 96, ratio: 34.04 },
      { defectCode: 'DEF-FEATHER', defectName: '毛片弯折', quantity: 78, ratio: 27.66 },
      { defectCode: 'DEF-CORK', defectName: '球头偏心', quantity: 48, ratio: 17.02 },
      { defectCode: 'DEF-FLIGHT', defectName: '飞行摆动', quantity: 36, ratio: 12.77 },
      { defectCode: 'DEF-WEIGHT', defectName: '重量超差', quantity: 24, ratio: 8.51 },
    ],
    equipmentOee: {
      utilizationRate: 91.7,
      totalCount: 48,
      runningCount: 44,
      idleCount: 3,
      unavailableCount: 1,
    },
    regionalFlows: [
      {
        regionName: '华东主产区·宁波基地',
        workshopName: '一号制羽与植毛总装车间',
        longitude: 121.55,
        latitude: 29.87,
        orderCount: 18,
        planQuantity: 7200,
        finishQuantity: 6180,
        yieldRate: 98.42,
      },
      {
        regionName: '华南枢纽·广州分拨',
        workshopName: '华南竞赛用球分拨中心',
        longitude: 113.26,
        latitude: 23.13,
        orderCount: 12,
        planQuantity: 4200,
        finishQuantity: 3420,
        yieldRate: 98.05,
      },
      {
        regionName: '华中枢纽·武汉分拨',
        workshopName: '华中俱乐部直供仓',
        longitude: 114.3,
        latitude: 30.6,
        orderCount: 9,
        planQuantity: 2900,
        finishQuantity: 2310,
        yieldRate: 97.92,
      },
      {
        regionName: '华北枢纽·北京分拨',
        workshopName: '华北赛事集采枢纽',
        longitude: 116.4,
        latitude: 39.9,
        orderCount: 8,
        planQuantity: 2400,
        finishQuantity: 1890,
        yieldRate: 97.88,
      },
      {
        regionName: '西南枢纽·成都分拨',
        workshopName: '西南区域联营仓',
        longitude: 104.06,
        latitude: 30.67,
        orderCount: 6,
        planQuantity: 1900,
        finishQuantity: 1440,
        yieldRate: 98.12,
      },
    ],
  }
}
