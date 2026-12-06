import { ref } from 'vue'

export type LogFileKind = 'perf.log' | 'app.log' | 'error.log'
export type LogLevelKind = 'INFO' | 'WARN' | 'ERROR'
export type TraceSourceKind = 'SESSION' | 'LOCAL_FILE'

export interface TraceLogEntry {
  id: number
  time: string
  source: TraceSourceKind
  file: LogFileKind
  level: LogLevelKind
  traceId: string
  userId: string
  method: string
  uri: string
  status: number
  durationMs: number
  logger: string
  rawLine: string
}

const MAX_SESSION_ENTRIES = 200
const MAX_IMPORTED_ENTRIES = 500
let nextSeq = 1

export const sessionTraceLogs = ref<TraceLogEntry[]>([])
export const importedTraceLogs = ref<TraceLogEntry[]>([])

function formatNowTime(): string {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  const ms = String(d.getMilliseconds()).padStart(3, '0')
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}.${ms}`
}

/** 记录真实浏览器会话发起的 API 请求 TraceId 与耗时（不伪造服务端缺失的 TraceId） */
export function recordHttpTrace(params: {
  method: string
  uri: string
  status: number
  durationMs: number
  traceId?: string | null
  ok: boolean
}): void {
  const cleanTrace = params.traceId && params.traceId.trim() ? params.traceId.trim() : '-'
  const method = params.method.toUpperCase()
  const duration = Math.max(0, Math.round(params.durationMs))
  const level: LogLevelKind = !params.ok ? 'ERROR' : duration > 200 ? 'WARN' : 'INFO'
  const file: LogFileKind = !params.ok ? 'error.log' : 'perf.log'
  const time = formatNowTime()

  const entry: TraceLogEntry = {
    id: nextSeq++,
    time,
    source: 'SESSION',
    file,
    level,
    traceId: cleanTrace,
    userId: '-',
    method,
    uri: params.uri,
    status: params.status,
    durationMs: duration,
    logger: 'browser.http',
    rawLine: `${time}|${cleanTrace}|-|HTTP|${method}|${params.uri}|${params.status}|${duration}`,
  }

  const list = [entry, ...sessionTraceLogs.value]
  if (list.length > MAX_SESSION_ENTRIES) {
    list.length = MAX_SESSION_ENTRIES
  }
  sessionTraceLogs.value = list
}

export function clearSessionTraceLogs(): void {
  sessionTraceLogs.value = []
}

export function clearImportedTraceLogs(): void {
  importedTraceLogs.value = []
}

function inferFileKind(fileName: string, level: string, line: string): LogFileKind {
  const lower = fileName.toLowerCase()
  if (lower.includes('perf') || line.includes('|HTTP|')) return 'perf.log'
  if (lower.includes('error') || level === 'ERROR') return 'error.log'
  return 'app.log'
}

/**
 * 解析本地 Log4j2 真实日志文件（兼容 log4j2-spring.xml 的 APP_PATTERN 与 PERF_PATTERN 管道格式）。
 * - PERF_PATTERN: %d{...}|%X{traceId:-}|%X{userId:-}|HTTP|METHOD|URI|STATUS|DURATION
 * - APP_PATTERN:  %d{...}|%-5level|%t|%X{traceId:-}|%X{userId:-}|%logger{36}|%msg
 */
export function importLogFileText(fileName: string, content: string): number {
  const lines = content.split(/\r?\n/)
  const parsed: TraceLogEntry[] = []

  for (const raw of lines) {
    const line = raw.trim()
    if (!line) continue
    const parts = line.split('|')

    // 匹配 perf.log: timestamp|traceId|userId|HTTP|METHOD|URI|STATUS|DURATION
    if (parts.length >= 8 && parts[3] === 'HTTP') {
      const durationMs = Number.parseInt(parts[7] ?? '0', 10) || 0
      const status = Number.parseInt(parts[6] ?? '200', 10) || 200
      const level: LogLevelKind = status >= 500 ? 'ERROR' : durationMs > 200 ? 'WARN' : 'INFO'
      parsed.push({
        id: nextSeq++,
        time: parts[0] || '-',
        source: 'LOCAL_FILE',
        file: 'perf.log',
        level,
        traceId: parts[1] || '-',
        userId: parts[2] || '-',
        method: parts[4] || 'HTTP',
        uri: parts[5] || '-',
        status,
        durationMs,
        logger: 'com.badminton.mes.perf',
        rawLine: line,
      })
      continue
    }

    // 匹配 app.log / error.log: timestamp|LEVEL|thread|traceId|userId|logger|msg...
    if (parts.length >= 7) {
      const rawLevel = (parts[1] || 'INFO').trim().toUpperCase()
      const level: LogLevelKind =
        rawLevel === 'ERROR' ? 'ERROR' : rawLevel === 'WARN' ? 'WARN' : 'INFO'
      const msg = parts.slice(6).join('|')
      const durMatch = /耗时[=:]\s*(\d+)\s*ms/i.exec(msg)
      const durationMs = durMatch ? Number.parseInt(durMatch[1] ?? '0', 10) : 0
      parsed.push({
        id: nextSeq++,
        time: parts[0] || '-',
        source: 'LOCAL_FILE',
        file: inferFileKind(fileName, level, line),
        level,
        traceId: parts[3] || '-',
        userId: parts[4] || '-',
        method: msg.includes('[RMI') ? 'RMI' : msg.includes('MQ') ? 'MQ' : 'APP',
        uri: msg,
        status: level === 'ERROR' ? 500 : 200,
        durationMs,
        logger: parts[5] || '-',
        rawLine: line,
      })
      continue
    }

    // 非管道格式（如堆栈续行）忽略或归入最近一条，避免列表污染
  }

  const merged = [...parsed.reverse(), ...importedTraceLogs.value]
  if (merged.length > MAX_IMPORTED_ENTRIES) {
    merged.length = MAX_IMPORTED_ENTRIES
  }
  importedTraceLogs.value = merged
  return parsed.length
}
