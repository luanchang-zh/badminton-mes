// Node 22+，仅用于本地联调。通过默认交换机直投大屏，避免测试事件进入工资队列。
import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { randomUUID } from 'node:crypto'
import { setTimeout as delay } from 'node:timers/promises'

const [base, broker] = process.argv.slice(2)
const token = process.env.MES_SCREEN_TOKEN
assert.ok(base && broker && token, '请提供本机前端 URL、RabbitMQ 容器名和 MES_SCREEN_TOKEN')
const origin = new URL(base)
assert.ok(['localhost', '127.0.0.1', '[::1]'].includes(origin.hostname), '只允许连接本机')
const headers = { 'Accept-Encoding': 'gzip' }
const paths = ['/screen', '/api/report/dashboard/overview']
for (const path of paths) {
  const result = await fetch(new URL(path, origin), {
    redirect: 'error',
    headers: path.startsWith('/api/') ? { ...headers, Authorization: 'Bearer ' + token } : headers,
  })
  assert.equal(result.status, 200)
  assert.equal(result.headers.get('content-encoding'), 'gzip', path + ' 未启用 gzip')
  if (path === '/screen') {
    const html = await result.text()
    const js = html.match(/src="(\/assets\/[^"]+\.js)"/)?.[1]
    const css = html.match(/href="(\/assets\/[^"]+\.css)"/)?.[1]
    assert.ok(js && css, '未找到大屏入口 JS/CSS')
    paths.push(js, css)
  } else if (path.startsWith('/api/')) {
    assert.ok((await result.json()).data?.kpiSummary, '无法读取快照')
  } else {
    await result.arrayBuffer()
  }
  console.log(path, 'gzip OK')
}

const eventId = randomUUID().replaceAll('-', '')
const body = JSON.stringify({
  properties: {
    content_type: 'application/json',
    headers: { __TypeId__: 'com.badminton.mes.common.mq.ReportApprovedEvent' },
    message_id: eventId,
  },
  routing_key: 'dashboard.refresh',
  payload: JSON.stringify({ eventId, eventType: 'REPORT_APPROVED' }),
  payload_encoding: 'string',
})
function publish() {
  const command = `auth=$(printf "%s:%s" "$RABBITMQ_DEFAULT_USER" "$RABBITMQ_DEFAULT_PASS" | base64 | tr -d '\\n')
    wget -T 5 -qO- --header "Authorization: Basic $auth" --header "Content-Type: application/json" \\
      --post-data "$(cat)" http://127.0.0.1:15672/api/exchanges/%2F/amq.default/publish`
  const result = execFileSync('docker', ['exec', '-i', broker, 'sh', '-c', command], {
    input: body, encoding: 'utf8', timeout: 10000,
  })
  assert.ok(JSON.parse(result).routed, '大屏队列未绑定')
}

const url = new URL('/ws/dashboard', origin)
url.protocol = origin.protocol === 'https:' ? 'wss:' : 'ws:'
url.searchParams.set('token', token)
const socket = new WebSocket(url)
socket.onerror = () => console.error('WebSocket 连接失败，请检查登录状态与报表路由')
const messages = []
socket.onmessage = ({ data }) => {
  if (data !== 'PONG') messages.push(JSON.parse(data))
}
async function waitForFrame(source) {
  for (let attempt = 0; attempt < 200; attempt++) {
    const match = messages.find(m => m.triggerSource === source)
    if (match) return match
    if (socket.readyState === WebSocket.CLOSED) break
    await delay(50)
  }
  throw new Error('未收到 ' + source + '，请检查登录状态、报表服务和 MQ 开关')
}

try {
  const initial = await waitForFrame('CONNECT')
  assert.equal(initial.type, 'FULL')
  publish()
  const update = await waitForFrame('MQ_REPORT_APPROVED')
  assert.ok(update.version > initial.version)
  publish()
  await delay(2000)
  assert.equal(messages.filter(m => m.triggerSource === 'MQ_REPORT_APPROVED').length, 1)
  console.log('MQ_REPORT_APPROVED', update.type, 'v' + initial.version, '→ v' + update.version, '重复投递已去重')
} finally {
  socket.close()
}
