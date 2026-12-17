<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import type { RegionalFlowItem } from '@/api/dashboard'
import chinaGeoJson from '../assets/china-provinces.geo.json'
import { getAmapConfig, loadAmapWithLoca } from '../composables/useAmapLoader'

const props = defineProps<{
  flows: RegionalFlowItem[]
}>()

const BASE_HEIGHT = 18000
const HOVER_LIFT = 95000

const BASE_TOP_COLOR = '#0f2444'
const HOVER_TOP_COLOR = '#1d63b8'
const BASE_SIDE_TOP_COLOR = '#1c4273'
const HOVER_SIDE_TOP_COLOR = '#38bdf8'
const BASE_SIDE_BOTTOM_COLOR = '#081426'
const HOVER_SIDE_BOTTOM_COLOR = '#10325c'
const BASE_STROKE_COLOR = '#38bdf8'
const HOVER_STROKE_COLOR = '#bae6fd'

const PROVINCE_HUB_KEYWORDS: Record<string, string[]> = {
  浙江省: ['浙江', '宁波', '杭州', '华东'],
  广东省: ['广东', '广州', '深圳', '佛山', '华南'],
  湖北省: ['湖北', '武汉', '华中'],
  北京市: ['北京', '华北'],
  四川省: ['四川', '成都', '西南'],
  江苏省: ['江苏', '苏州', '南京'],
  上海市: ['上海'],
}

interface GeoFeatureRecord {
  properties?: { name?: string }
  geometry?: { type?: string; coordinates?: unknown[] }
}

interface ProvinceAnimState {
  height: number
  targetHeight: number
  mix: number
  targetMix: number
}

interface MercRing {
  points: Array<[number, number]>
}

interface MercPolygon {
  rings: MercRing[]
}

interface MercProvince {
  name: string
  polygons: MercPolygon[]
  minX: number
  maxX: number
  minY: number
  maxY: number
}

interface MercProjection {
  sx: number
  sy: number
  ox: number
  oy: number
}

function latToMercY(lat: number): number {
  const clamped = Math.max(-85, Math.min(85, lat))
  return Math.log(Math.tan(Math.PI / 4 + (clamped * Math.PI) / 360))
}

const REF1_LNG = 73
const REF1_LAT = 18
const REF1_MY = latToMercY(REF1_LAT)
const REF2_LNG = 135
const REF2_LAT = 54
const REF2_MY = latToMercY(REF2_LAT)

function buildMercatorProvinces(): MercProvince[] {
  const features = (chinaGeoJson as { features?: GeoFeatureRecord[] }).features ?? []
  const result: MercProvince[] = []

  for (const feat of features) {
    const name = feat.properties?.name
    const geom = feat.geometry
    if (!name || !geom?.coordinates) continue

    const rawPolys =
      geom.type === 'MultiPolygon'
        ? (geom.coordinates as number[][][][])
        : geom.type === 'Polygon'
          ? [geom.coordinates as number[][][]]
          : []

    const polygons: MercPolygon[] = []
    let minX = Infinity
    let maxX = -Infinity
    let minY = Infinity
    let maxY = -Infinity

    for (const rawPoly of rawPolys) {
      const rings: MercRing[] = []
      for (const rawRing of rawPoly) {
        if (!Array.isArray(rawRing) || rawRing.length < 3) continue
        const points: Array<[number, number]> = []
        for (const pt of rawRing) {
          const x = pt[0]
          const y = latToMercY(pt[1])
          points.push([x, y])
          if (x < minX) minX = x
          if (x > maxX) maxX = x
          if (y < minY) minY = y
          if (y > maxY) maxY = y
        }
        rings.push({ points })
      }
      if (rings.length > 0) polygons.push({ rings })
    }

    if (polygons.length > 0) {
      result.push({ name, polygons, minX, maxX, minY, maxY })
    }
  }

  return result
}

const MERC_PROVINCES = buildMercatorProvinces()

function pointInMercRing(x: number, y: number, pts: Array<[number, number]>): boolean {
  let inside = false
  for (let i = 0, j = pts.length - 1; i < pts.length; j = i++) {
    const xi = pts[i][0]
    const yi = pts[i][1]
    const xj = pts[j][0]
    const yj = pts[j][1]
    const intersect = yi > y !== yj > y && x < ((xj - xi) * (y - yi)) / (yj - yi) + xi
    if (intersect) inside = !inside
  }
  return inside
}

function hitTestProvince(lng: number, mercY: number): string | null {
  for (let i = MERC_PROVINCES.length - 1; i >= 0; i--) {
    const prov = MERC_PROVINCES[i]
    if (lng < prov.minX || lng > prov.maxX || mercY < prov.minY || mercY > prov.maxY) {
      continue
    }
    for (const poly of prov.polygons) {
      if (!poly.rings[0] || !pointInMercRing(lng, mercY, poly.rings[0].points)) continue
      const inHole = poly.rings.slice(1).some((hole) => pointInMercRing(lng, mercY, hole.points))
      if (!inHole) return prov.name
    }
  }
  return null
}

const { provider: initialPref, hasAmapKey } = getAmapConfig()
const activeMode = ref<'amap' | 'geojson'>(
  initialPref === 'geojson' ? 'geojson' : hasAmapKey ? 'amap' : 'geojson',
)
const fallbackReason = ref('')
const hasLoca3d = ref(false)

const mapWrapRef = ref<HTMLDivElement | null>(null)
const geoContainerRef = ref<HTMLDivElement | null>(null)
const amapContainerRef = ref<HTMLDivElement | null>(null)

const hoveredProvince = ref<string | null>(null)
const hoverPos = ref<{ x: number; y: number }>({ x: 16, y: 16 })

let geoRegistered = false
let echartsMap: echarts.ECharts | null = null
let resizeObserver: ResizeObserver | null = null
let amapInstance: AMapMapInstance | null = null
let locaInstance: LocaContainerInstance | null = null
let polygonLayer: LocaPolygonLayerInstance | null = null
let customLayer: AMapCustomLayerInstance | null = null
let customCanvas: HTMLCanvasElement | null = null
let cachedProjection: MercProjection | null = null
let isMapInteracting = false
let mapMouseMoveHandler: ((e: AMapMapPointerEvent) => void) | null = null
let interactStartHandler: (() => void) | null = null
let interactEndHandler: (() => void) | null = null
let wrapMouseLeaveHandler: (() => void) | null = null
let animRafId: number | null = null
let lastFrameTime = 0

const animMap = new Map<string, ProvinceAnimState>()

function resetAnimStates() {
  animMap.clear()
  for (const prov of MERC_PROVINCES) {
    animMap.set(prov.name, {
      height: BASE_HEIGHT,
      targetHeight: BASE_HEIGHT,
      mix: 0,
      targetMix: 0,
    })
  }
}

const modeHint = computed(() => {
  if (activeMode.value === 'amap') {
    return hasLoca3d.value
      ? '高德 3D 省级联动底图 (JS API 2.0)'
      : '高德暗色实景底图 · 34 省画布联动 (JS API 2.0)'
  }
  if (fallbackReason.value) return `离线矢量地图（${fallbackReason.value}）`
  if (!hasAmapKey) return '离线矢量地图（未配置高德 Key，自动本地渲染）'
  return '离线矢量地图（ECharts 34 省飞线）'
})

const hoveredHub = computed<RegionalFlowItem | null>(() => {
  const name = hoveredProvince.value
  if (!name || props.flows.length === 0) return null
  const shortPrefix = name.replace(
    /(?:特别行政区|壮族自治区|回族自治区|维吾尔自治区|自治区|省|市)$/u,
    '',
  )
  const aliases = PROVINCE_HUB_KEYWORDS[name] ?? [shortPrefix]
  return (
    props.flows.find((item) => {
      const hay = `${item.regionName} ${item.workshopName}`
      return aliases.some((kw) => kw.length > 0 && hay.includes(kw))
    }) ?? null
  )
})

const tooltipStyle = computed(() => {
  const wrap = mapWrapRef.value
  const wrapW = wrap?.clientWidth ?? 640
  const wrapH = wrap?.clientHeight ?? 420
  const cardW = hoveredHub.value ? 228 : 148
  const cardH = hoveredHub.value ? 96 : 44
  const left = Math.max(10, Math.min(hoverPos.value.x + 16, wrapW - cardW - 10))
  const top = Math.max(10, Math.min(hoverPos.value.y + 16, wrapH - cardH - 10))
  return {
    transform: `translate3d(${left}px, ${top}px, 0)`,
  }
})

function shortRegionName(regionName: string): string {
  const parts = regionName.split('·')
  return parts[1] ?? regionName
}

function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
}

function hexToRgb(hex: string): [number, number, number] {
  const clean = hex.replace('#', '')
  const n = Number.parseInt(clean, 16)
  return [(n >> 16) & 255, (n >> 8) & 255, n & 255]
}

function lerpHexColor(fromHex: string, toHex: string, t: number): string {
  const clamped = Math.max(0, Math.min(1, t))
  const [r1, g1, b1] = hexToRgb(fromHex)
  const [r2, g2, b2] = hexToRgb(toHex)
  const r = Math.round(r1 + (r2 - r1) * clamped)
  const g = Math.round(g1 + (g2 - g1) * clamped)
  const b = Math.round(b1 + (b2 - b1) * clamped)
  return `#${((1 << 24) | (r << 16) | (g << 8) | b).toString(16).slice(1)}`
}

function computeProjection(map: AMapMapInstance): MercProjection {
  const p1 = map.lngLatToContainer([REF1_LNG, REF1_LAT])
  const p2 = map.lngLatToContainer([REF2_LNG, REF2_LAT])
  const sx = (p2.x - p1.x) / (REF2_LNG - REF1_LNG)
  const sy = (p2.y - p1.y) / (REF2_MY - REF1_MY)
  const ox = p1.x - REF1_LNG * sx
  const oy = p1.y - REF1_MY * sy
  return { sx, sy, ox, oy }
}

function traceProvincePath(
  ctx: CanvasRenderingContext2D,
  prov: MercProvince,
  proj: MercProjection,
  offsetX = 0,
  offsetY = 0,
) {
  ctx.beginPath()
  for (const poly of prov.polygons) {
    for (const ring of poly.rings) {
      const pts = ring.points
      if (pts.length === 0) continue
      ctx.moveTo(proj.ox + pts[0][0] * proj.sx + offsetX, proj.oy + pts[0][1] * proj.sy + offsetY)
      for (let k = 1; k < pts.length; k++) {
        ctx.lineTo(proj.ox + pts[k][0] * proj.sx + offsetX, proj.oy + pts[k][1] * proj.sy + offsetY)
      }
      ctx.closePath()
    }
  }
}

function drawCustomCanvas() {
  const map = amapInstance
  const canvas = customCanvas
  if (!map || !canvas) return

  const size = map.getSize()
  if (!size || size.width <= 0 || size.height <= 0) return

  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  const targetW = Math.round(size.width * dpr)
  const targetH = Math.round(size.height * dpr)
  if (canvas.width !== targetW || canvas.height !== targetH) {
    canvas.width = targetW
    canvas.height = targetH
    canvas.style.width = `${size.width}px`
    canvas.style.height = `${size.height}px`
  }

  const ctx = canvas.getContext('2d')
  if (!ctx) return

  const proj = computeProjection(map)
  cachedProjection = proj

  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  ctx.clearRect(0, 0, size.width, size.height)

  const lifted: Array<{ prov: MercProvince; mix: number }> = []

  // Pass 1: 静止底面省份批量绘制
  ctx.fillStyle = 'rgba(15, 36, 68, 0.80)'
  ctx.strokeStyle = 'rgba(56, 189, 248, 0.44)'
  ctx.lineWidth = 1
  ctx.lineJoin = 'round'

  for (const prov of MERC_PROVINCES) {
    const mix = animMap.get(prov.name)?.mix ?? 0
    if (mix > 0.004) {
      lifted.push({ prov, mix })
      continue
    }
    traceProvincePath(ctx, prov, proj)
    ctx.fill('evenodd')
    ctx.stroke()
  }

  // Pass 2: 正在凸起或回落的省份（按凸起程度升序绘制，避免相互遮挡）
  lifted.sort((a, b) => a.mix - b.mix)
  for (const { prov, mix } of lifted) {
    const liftPx = mix * 9

    // 2a. 锚定在地表的投影落影（随经纬度投影锁定，拖拽不抖动）
    ctx.save()
    ctx.globalAlpha = 0.48 * mix
    ctx.fillStyle = '#020617'
    traceProvincePath(ctx, prov, proj, 0, 0)
    ctx.fill('evenodd')
    ctx.restore()

    // 2b. 分层挤出侧壁，体现立体凸起边缘
    const steps = 4
    for (let s = 1; s <= steps; s++) {
      const ratio = s / steps
      const stepY = -liftPx * ratio
      ctx.save()
      ctx.globalAlpha = 0.72 * mix
      ctx.fillStyle = lerpHexColor('#154375', '#38bdf8', mix * ratio)
      traceProvincePath(ctx, prov, proj, 0, stepY)
      ctx.fill('evenodd')
      ctx.restore()
    }

    // 2c. 顶面高亮与轮廓描边
    ctx.save()
    ctx.globalAlpha = 0.92
    ctx.fillStyle = lerpHexColor(BASE_TOP_COLOR, HOVER_TOP_COLOR, mix)
    ctx.strokeStyle = lerpHexColor(BASE_STROKE_COLOR, HOVER_STROKE_COLOR, mix)
    ctx.lineWidth = 1 + mix * 0.9
    ctx.lineJoin = 'round'
    traceProvincePath(ctx, prov, proj, 0, -liftPx)
    ctx.fill('evenodd')
    ctx.stroke()
    ctx.restore()
  }

  // Pass 3: 基地发运弧线同画布绘制（零 SVG 叠加）
  const origin = props.flows[0]
  if (origin && props.flows.length > 1) {
    const ox = proj.ox + origin.longitude * proj.sx
    const oy = proj.oy + latToMercY(origin.latitude) * proj.sy
    ctx.save()
    ctx.strokeStyle = 'rgba(56, 189, 248, 0.75)'
    ctx.lineWidth = 1.8
    ctx.setLineDash([6, 4])
    for (const target of props.flows.slice(1)) {
      const tx = proj.ox + target.longitude * proj.sx
      const ty = proj.oy + latToMercY(target.latitude) * proj.sy
      const cx = (ox + tx) / 2
      const cy = (oy + ty) / 2 - Math.max(24, Math.abs(tx - ox) * 0.16)
      ctx.beginPath()
      ctx.moveTo(ox, oy)
      ctx.quadraticCurveTo(cx, cy, tx, ty)
      ctx.stroke()
    }
    ctx.restore()
  }
}

function applyLocaPolygonStyle() {
  if (!polygonLayer) return
  polygonLayer.setStyle({
    altitude: 0,
    height: (_index, feat) => {
      const name = feat?.properties?.name ?? ''
      return animMap.get(name)?.height ?? BASE_HEIGHT
    },
    topColor: (_index, feat) => {
      const name = feat?.properties?.name ?? ''
      const mix = animMap.get(name)?.mix ?? 0
      return lerpHexColor(BASE_TOP_COLOR, HOVER_TOP_COLOR, mix)
    },
    sideTopColor: (_index, feat) => {
      const name = feat?.properties?.name ?? ''
      const mix = animMap.get(name)?.mix ?? 0
      return lerpHexColor(BASE_SIDE_TOP_COLOR, HOVER_SIDE_TOP_COLOR, mix)
    },
    sideBottomColor: (_index, feat) => {
      const name = feat?.properties?.name ?? ''
      const mix = animMap.get(name)?.mix ?? 0
      return lerpHexColor(BASE_SIDE_BOTTOM_COLOR, HOVER_SIDE_BOTTOM_COLOR, mix)
    },
  })
  locaInstance?.requestRender?.()
}

function applyProvinceVisuals() {
  if (hasLoca3d.value) {
    applyLocaPolygonStyle()
  } else {
    drawCustomCanvas()
  }
}

function stopAnimationLoop() {
  if (animRafId !== null) {
    window.cancelAnimationFrame(animRafId)
    animRafId = null
  }
  lastFrameTime = 0
}

function tickAnimation(now: number) {
  const dt = lastFrameTime > 0 ? Math.min((now - lastFrameTime) / 1000, 0.05) : 0.016
  lastFrameTime = now
  const alpha = 1 - Math.exp(-10.5 * dt)

  let moving = false
  for (const state of animMap.values()) {
    const dh = state.targetHeight - state.height
    const dm = state.targetMix - state.mix
    if (Math.abs(dh) > 180 || Math.abs(dm) > 0.004) {
      state.height += dh * alpha
      state.mix += dm * alpha
      moving = true
    } else if (dh !== 0 || dm !== 0) {
      state.height = state.targetHeight
      state.mix = state.targetMix
    }
  }

  applyProvinceVisuals()

  if (moving) {
    animRafId = window.requestAnimationFrame(tickAnimation)
  } else {
    stopAnimationLoop()
  }
}

function setHoveredProvince(nextName: string | null) {
  if (nextName === hoveredProvince.value) return
  hoveredProvince.value = nextName
  amapInstance?.setDefaultCursor?.(nextName ? 'pointer' : 'default')

  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches

  for (const [name, state] of animMap.entries()) {
    const isHot = name === nextName
    state.targetHeight = isHot ? BASE_HEIGHT + HOVER_LIFT : BASE_HEIGHT
    state.targetMix = isHot ? 1 : 0
    if (reducedMotion) {
      state.height = state.targetHeight
      state.mix = state.targetMix
    }
  }

  if (reducedMotion) {
    stopAnimationLoop()
    applyProvinceVisuals()
    return
  }

  if (animRafId === null) {
    lastFrameTime = 0
    animRafId = window.requestAnimationFrame(tickAnimation)
  }
}

function disposeGeoChart() {
  echartsMap?.dispose()
  echartsMap = null
}

function disposeAmap() {
  stopAnimationLoop()
  hoveredProvince.value = null
  isMapInteracting = false
  cachedProjection = null

  if (amapInstance) {
    if (mapMouseMoveHandler) amapInstance.off('mousemove', mapMouseMoveHandler)
    if (interactStartHandler) {
      amapInstance.off('dragstart', interactStartHandler)
      amapInstance.off('zoomstart', interactStartHandler)
    }
    if (interactEndHandler) {
      amapInstance.off('dragend', interactEndHandler)
      amapInstance.off('zoomend', interactEndHandler)
    }
  }
  mapMouseMoveHandler = null
  interactStartHandler = null
  interactEndHandler = null

  if (mapWrapRef.value && wrapMouseLeaveHandler) {
    mapWrapRef.value.removeEventListener('mouseleave', wrapMouseLeaveHandler)
  }
  wrapMouseLeaveHandler = null

  customLayer?.destroy?.()
  customLayer = null
  customCanvas = null

  polygonLayer?.destroy?.()
  polygonLayer = null
  locaInstance?.destroy()
  locaInstance = null
  hasLoca3d.value = false

  amapInstance?.destroy()
  amapInstance = null
}

function renderGeoJsonMap() {
  disposeAmap()
  const el = geoContainerRef.value
  if (!el || el.clientWidth === 0 || el.clientHeight === 0) return

  if (!geoRegistered) {
    echarts.registerMap('mes-china', chinaGeoJson as unknown as Parameters<typeof echarts.registerMap>[1])
    geoRegistered = true
  }

  if (!echartsMap) {
    echartsMap = echarts.init(el)
  }

  const origin = props.flows[0]
  const lines = origin
    ? props.flows.slice(1).map((target) => ({
        fromName: origin.regionName,
        toName: target.regionName,
        coords: [
          [origin.longitude, origin.latitude],
          [target.longitude, target.latitude],
        ],
        value: target.finishQuantity,
      }))
    : []

  echartsMap.setOption({
    animationDurationUpdate: 260,
    animationEasingUpdate: 'cubicOut',
    tooltip: {
      trigger: 'item',
      formatter: (p: { seriesType?: string; name?: string; data?: { meta?: RegionalFlowItem } }) => {
        if (p.seriesType === 'effectScatter' && p.data?.meta) {
          const m = p.data.meta
          return `${escapeHtml(m.regionName)}<br/>${escapeHtml(m.workshopName)}<br/>完工：${m.finishQuantity.toLocaleString()} / 计划 ${m.planQuantity.toLocaleString()}<br/>良率：${Number(m.yieldRate).toFixed(2)}%`
        }
        return escapeHtml(p.name ?? '')
      },
    },
    geo: {
      map: 'mes-china',
      roam: false,
      zoom: 1.2,
      center: [105.5, 35.6],
      itemStyle: { areaColor: '#10213d', borderColor: '#38bdf8', borderWidth: 1 },
      emphasis: {
        itemStyle: {
          areaColor: '#1d4ed8',
          borderColor: '#7dd3fc',
          borderWidth: 1.5,
          shadowColor: 'rgba(56, 189, 248, 0.42)',
          shadowBlur: 14,
          shadowOffsetY: -4,
        },
        label: {
          show: true,
          color: '#f8fafc',
          fontSize: 11,
        },
      },
    },
    series: [
      {
        type: 'lines',
        zlevel: 1,
        effect: { show: true, period: 4, trailLength: 0.25, color: '#38bdf8', symbolSize: 4 },
        lineStyle: { color: '#38bdf8', width: 1.4, opacity: 0.55, curveness: 0.22 },
        data: lines,
      },
      {
        type: 'effectScatter',
        coordinateSystem: 'geo',
        zlevel: 2,
        rippleEffect: { brushType: 'stroke', scale: 3.2 },
        symbolSize: (val: number[]) => Math.max(10, Math.min(20, (val[2] ?? 1000) / 360)),
        itemStyle: { color: '#10b981' },
        label: {
          show: true,
          position: 'right',
          formatter: '{b}',
          color: '#e2e8f0',
          fontSize: 12,
        },
        data: props.flows.map((r) => ({
          name: shortRegionName(r.regionName),
          value: [r.longitude, r.latitude, r.finishQuantity],
          meta: r,
        })),
      },
    ],
  })
}

async function renderAmap() {
  disposeGeoChart()
  const el = amapContainerRef.value
  if (!el) return

  try {
    const { AMap, Loca } = await loadAmapWithLoca(4500)
    if (activeMode.value !== 'amap' || !amapContainerRef.value) return
    disposeAmap()

    const supportsWebGL = AMap.Browser?.isWebGL !== false
    const map = new AMap.Map(amapContainerRef.value, {
      viewMode: supportsWebGL ? '3D' : '2D',
      pitch: supportsWebGL ? 36 : 0,
      rotation: 0,
      zoom: supportsWebGL ? 4.35 : 4.4,
      center: [105.2, 35.6],
      mapStyle: 'amap://styles/darkblue',
      showLabel: false,
      pitchEnable: supportsWebGL,
      rotateEnable: false,
    })
    amapInstance = map
    resetAnimStates()

    interactStartHandler = () => {
      isMapInteracting = true
      setHoveredProvince(null)
    }
    interactEndHandler = () => {
      isMapInteracting = false
      if (!hasLoca3d.value) drawCustomCanvas()
    }
    map.on('dragstart', interactStartHandler)
    map.on('zoomstart', interactStartHandler)
    map.on('dragend', interactEndHandler)
    map.on('zoomend', interactEndHandler)

    if (Loca && supportsWebGL) {
      try {
        const loca = new Loca.Container({ map })
        if (loca.ambLight) {
          loca.ambLight.intensity = 0.72
          loca.ambLight.color = '#93c5fd'
        }
        if (loca.dirLight) {
          loca.dirLight.intensity = 0.9
          loca.dirLight.color = '#e0f2fe'
          loca.dirLight.target = [0, 0, 0]
          loca.dirLight.position = [0, -1, 1]
        }
        locaInstance = loca

        const source = new Loca.GeoJSONSource({ data: chinaGeoJson })
        const layer = new Loca.PolygonLayer({
          zIndex: 10,
          opacity: 0.9,
          shininess: 12,
          hasSide: true,
          cullface: 'none',
          depth: true,
          acceptsInteraction: true,
        })
        layer.setSource(source)
        polygonLayer = layer
        hasLoca3d.value = true
        applyLocaPolygonStyle()
        loca.add(layer)

        mapMouseMoveHandler = (event: AMapMapPointerEvent) => {
          if (isMapInteracting) return
          const px = event.pixel
          if (!px || !polygonLayer) return
          hoverPos.value = { x: px.x, y: px.y }
          const pixel = px.toArray ? px.toArray() : ([px.x, px.y] as [number, number])
          try {
            const hit = polygonLayer.queryFeature(pixel)
            setHoveredProvince(hit?.properties?.name ?? null)
          } catch {
            setHoveredProvince(null)
          }
        }
        map.on('mousemove', mapMouseMoveHandler)
      } catch {
        polygonLayer?.destroy?.()
        polygonLayer = null
        locaInstance?.destroy()
        locaInstance = null
        hasLoca3d.value = false
      }
    }

    if (!hasLoca3d.value) {
      const canvas = document.createElement('canvas')
      canvas.style.pointerEvents = 'none'
      customCanvas = canvas
      const layer = new AMap.CustomLayer(canvas, {
        zIndex: 12,
        zooms: [2, 20],
        alwaysRender: true,
      })
      layer.render = drawCustomCanvas
      customLayer = layer
      map.add(layer)

      mapMouseMoveHandler = (event: AMapMapPointerEvent) => {
        if (isMapInteracting || !cachedProjection) return
        const px = event.pixel
        if (!px) return
        hoverPos.value = { x: px.x, y: px.y }
        const lng = (px.x - cachedProjection.ox) / cachedProjection.sx
        const mercY = (px.y - cachedProjection.oy) / cachedProjection.sy
        setHoveredProvince(hitTestProvince(lng, mercY))
      }
      map.on('mousemove', mapMouseMoveHandler)
    }

    wrapMouseLeaveHandler = () => {
      setHoveredProvince(null)
    }
    mapWrapRef.value?.addEventListener('mouseleave', wrapMouseLeaveHandler)

    const infoWindow = new AMap.InfoWindow({
      offset: new AMap.Pixel(0, -18),
      closeWhenClickMap: true,
    })

    // 3D Loca 模式使用 BezierCurve；2D CustomLayer 模式已在同张 Canvas 中绘制飞线
    if (hasLoca3d.value) {
      const origin = props.flows[0]
      if (origin && props.flows.length > 1) {
        const curves = props.flows.slice(1).map((target) => {
          const midLon = (origin.longitude + target.longitude) / 2
          const midLat = (origin.latitude + target.latitude) / 2 + 2.6
          return new AMap.BezierCurve({
            path: [
              [origin.longitude, origin.latitude],
              [midLon, midLat, target.longitude, target.latitude],
            ],
            strokeColor: '#38bdf8',
            strokeWeight: 2,
            strokeOpacity: 0.78,
            strokeStyle: 'dashed',
            showDir: true,
            dirColor: '#bae6fd',
            zIndex: 120,
          })
        })
        map.add(curves)
      }
    }

    const markers = props.flows.map((item, idx) => {
      const dot = document.createElement('div')
      dot.style.cssText =
        'display:flex;align-items:center;gap:6px;white-space:nowrap;cursor:pointer;'
      const circle = document.createElement('span')
      circle.style.cssText = `width:${idx === 0 ? 14 : 10}px;height:${idx === 0 ? 14 : 10}px;border-radius:50%;background:${idx === 0 ? '#38bdf8' : '#10b981'};border:2px solid #f8fafc;display:inline-block;`
      const label = document.createElement('span')
      label.textContent = shortRegionName(item.regionName)
      label.style.cssText =
        'font-size:12px;color:#f8fafc;background:rgba(12,23,41,0.86);padding:2px 6px;border-radius:3px;border:1px solid rgba(56,189,248,0.35);'
      dot.appendChild(circle)
      dot.appendChild(label)

      const marker = new AMap.Marker({
        position: [item.longitude, item.latitude],
        content: dot,
        anchor: 'middle-left',
        zIndex: 130,
      })
      marker.on('click', () => {
        infoWindow.setContent(
          `<div style="font-size:12px;line-height:1.6;color:#0f172a;">
            <strong>${escapeHtml(item.regionName)}</strong><br/>
            ${escapeHtml(item.workshopName)}<br/>
            完工：${item.finishQuantity.toLocaleString()} / 计划 ${item.planQuantity.toLocaleString()}<br/>
            良率：${Number(item.yieldRate).toFixed(2)}%
          </div>`,
        )
        infoWindow.open(map, [item.longitude, item.latitude])
      })
      return marker
    })

    if (markers.length > 0) {
      map.add(markers)
    }
    fallbackReason.value = ''
  } catch (err) {
    fallbackReason.value = err instanceof Error ? err.message : '高德地图不可用，已切换离线矢量'
    activeMode.value = 'geojson'
    await nextTick()
    renderGeoJsonMap()
  }
}

async function renderActiveMap() {
  await nextTick()
  if (activeMode.value === 'amap') {
    await renderAmap()
  } else {
    renderGeoJsonMap()
  }
}

async function toggleMapMode() {
  if (!hasAmapKey) return
  activeMode.value = activeMode.value === 'amap' ? 'geojson' : 'amap'
  fallbackReason.value = ''
  await renderActiveMap()
}

watch(() => props.flows, renderActiveMap, { deep: true })

onMounted(() => {
  void renderActiveMap()
  const target = mapWrapRef.value
  if (target) {
    resizeObserver = new ResizeObserver(() => {
      if (activeMode.value === 'geojson') {
        if (!echartsMap) renderGeoJsonMap()
        else echartsMap.resize()
      } else if (amapInstance) {
        amapInstance.resize()
        if (!hasLoca3d.value) drawCustomCanvas()
      }
    })
    resizeObserver.observe(target)
  }
})

onUnmounted(() => {
  resizeObserver?.disconnect()
  disposeGeoChart()
  disposeAmap()
})
</script>

<template>
  <div class="panel-box map-panel">
    <div class="panel-head">
      <h2>全国产销发运与基地分布</h2>
      <div class="map-head-right">
        <span class="map-mode-hint">{{ modeHint }}</span>
        <button
          v-if="hasAmapKey"
          type="button"
          class="map-switch-btn"
          @click="toggleMapMode"
        >
          {{ activeMode === 'amap' ? '切换离线矢量' : '切换高德底图' }}
        </button>
      </div>
    </div>

    <div ref="mapWrapRef" class="map-canvas-wrap">
      <div v-show="activeMode === 'geojson'" ref="geoContainerRef" class="chart-slot" />
      <div
        v-show="activeMode === 'amap'"
        ref="amapContainerRef"
        class="chart-slot"
        :class="{ 'amap-2d-dark': activeMode === 'amap' && !hasLoca3d }"
      />

      <div
        v-if="activeMode === 'amap' && hoveredProvince"
        class="province-tooltip"
        :style="tooltipStyle"
      >
        <div class="province-tooltip__name">{{ hoveredProvince }}</div>
        <template v-if="hoveredHub">
          <div class="province-tooltip__sub">{{ hoveredHub.regionName }} · {{ hoveredHub.workshopName }}</div>
          <div class="province-tooltip__metrics tabular">
            完工 {{ hoveredHub.finishQuantity.toLocaleString() }} / 良率 {{ Number(hoveredHub.yieldRate).toFixed(2) }}%
          </div>
        </template>
      </div>
    </div>

    <div v-if="props.flows.length > 0" class="hub-strip">
      <div v-for="item in props.flows" :key="item.regionName" class="hub-item">
        <div class="hub-item__name">{{ shortRegionName(item.regionName) }}</div>
        <div class="hub-item__num tabular">{{ item.finishQuantity.toLocaleString() }}</div>
        <div class="hub-item__meta tabular">
          达成 {{ item.planQuantity ? ((item.finishQuantity / item.planQuantity) * 100).toFixed(1) : '0.0' }}% · 良率
          {{ Number(item.yieldRate).toFixed(2) }}%
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.panel-box {
  height: 100%;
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
  gap: 8px;
  margin-bottom: 8px;
  flex-shrink: 0;
}

.panel-head h2 {
  margin: 0;
  font-size: 14px;
  font-weight: 600;
  color: #f1f5f9;
}

.map-head-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.map-mode-hint {
  font-size: 12px;
  color: #94a3b8;
}

.map-switch-btn {
  border: 1px solid rgb(56 189 248 / 38%);
  background: rgb(56 189 248 / 12%);
  color: #bae6fd;
  border-radius: 4px;
  padding: 3px 8px;
  font-size: 12px;
  cursor: pointer;
}

.map-switch-btn:hover {
  background: rgb(56 189 248 / 22%);
}

.map-canvas-wrap {
  flex: 1;
  min-height: 240px;
  position: relative;
  overflow: hidden;
  border-radius: 4px;
}

.chart-slot {
  width: 100%;
  height: 100%;
}

.amap-2d-dark :deep(.amap-layer-tile) {
  filter: invert(92%) hue-rotate(192deg) brightness(68%) contrast(112%) saturate(80%);
}

.province-tooltip {
  position: absolute;
  top: 0;
  left: 0;
  z-index: 200;
  pointer-events: none;
  background: rgb(6 13 26 / 92%);
  border: 1px solid rgb(56 189 248 / 48%);
  border-radius: 6px;
  padding: 6px 10px;
  box-shadow: 0 8px 24px rgb(2 6 23 / 55%);
  transition: transform 80ms linear;
}

.province-tooltip__name {
  font-size: 13px;
  font-weight: 600;
  color: #f8fafc;
}

.province-tooltip__sub {
  margin-top: 2px;
  font-size: 12px;
  color: #94a3b8;
}

.province-tooltip__metrics {
  margin-top: 2px;
  font-size: 12px;
  font-weight: 600;
  color: #38bdf8;
}

.hub-strip {
  flex-shrink: 0;
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  border-top: 1px solid rgb(148 163 184 / 16%);
  padding-top: 10px;
  margin-top: 8px;
  gap: 8px;
}

.hub-item {
  padding: 6px 8px;
  background: rgb(16 32 56 / 72%);
  border: 1px solid rgb(148 163 184 / 12%);
  border-radius: 4px;
}

.hub-item__name {
  font-size: 12px;
  color: #cbd5e1;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.hub-item__num {
  margin-top: 2px;
  font-size: 14px;
  font-weight: 700;
  color: #38bdf8;
}

.hub-item__meta {
  font-size: 12px;
  color: #94a3b8;
}

.tabular {
  font-variant-numeric: tabular-nums;
}

@media (prefers-reduced-motion: reduce) {
  .province-tooltip {
    transition: none;
  }
}

@media (max-width: 1200px) {
  .hub-strip {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
