let cachedPromise: Promise<AMapNamespace> | null = null
let cachedLocaPromise: Promise<LocaNamespace> | null = null

export type MapProviderPreference = 'auto' | 'amap' | 'geojson'

export function getAmapConfig() {
  const key = (import.meta.env.VITE_AMAP_KEY ?? '').trim()
  const securityJsCode = (import.meta.env.VITE_AMAP_SECURITY_JS_CODE ?? '').trim()
  const rawProvider = (import.meta.env.VITE_SCREEN_MAP_PROVIDER ?? 'auto').trim().toLowerCase()
  const provider: MapProviderPreference =
    rawProvider === 'amap' || rawProvider === 'geojson' ? rawProvider : 'auto'

  return {
    key,
    securityJsCode,
    provider,
    hasAmapKey: key.length > 0,
  }
}

/**
 * 动态按需注入高德地图 JS API 2.0 脚本：
 * - 未配置 Key 时直接拒绝，交由组件无缝回退至离线 GeoJSON
 * - 若网络受限或超时，自动失败并触发离线兜底，防止大屏白屏
 */
export function loadAmapScript(timeoutMs = 4000): Promise<AMapNamespace> {
  if (window.AMap) {
    return Promise.resolve(window.AMap)
  }
  const { key, securityJsCode } = getAmapConfig()
  if (!key) {
    return Promise.reject(new Error('未配置 VITE_AMAP_KEY'))
  }
  if (cachedPromise) {
    return cachedPromise
  }

  cachedPromise = new Promise<AMapNamespace>((resolve, reject) => {
    if (securityJsCode) {
      window._AMapSecurityConfig = { securityJsCode }
    }

    const script = document.createElement('script')
    script.async = true
    script.src = `https://webapi.amap.com/maps?v=2.0&key=${encodeURIComponent(key)}`

    const timer = window.setTimeout(() => {
      cachedPromise = null
      script.remove()
      reject(new Error('高德地图脚本加载超时，已自动回退离线矢量地图'))
    }, timeoutMs)

    script.onload = () => {
      window.clearTimeout(timer)
      if (window.AMap) {
        resolve(window.AMap)
      } else {
        cachedPromise = null
        reject(new Error('高德地图命名空间未就绪'))
      }
    }

    script.onerror = () => {
      window.clearTimeout(timer)
      cachedPromise = null
      script.remove()
      reject(new Error('高德地图脚本加载失败'))
    }

    document.head.appendChild(script)
  })

  return cachedPromise
}

/**
 * 加载高德 Loca 2.0 数据可视化库，用于省级 3D 立体柱面与悬停平滑凸起交互。
 */
export function loadLocaScript(timeoutMs = 4500): Promise<LocaNamespace> {
  if (window.Loca) {
    return Promise.resolve(window.Loca)
  }
  const { key } = getAmapConfig()
  if (!key) {
    return Promise.reject(new Error('未配置 VITE_AMAP_KEY'))
  }
  if (cachedLocaPromise) {
    return cachedLocaPromise
  }

  cachedLocaPromise = new Promise<LocaNamespace>((resolve, reject) => {
    const script = document.createElement('script')
    script.async = true
    script.src = `https://webapi.amap.com/loca?v=2.0.0&key=${encodeURIComponent(key)}`

    const timer = window.setTimeout(() => {
      cachedLocaPromise = null
      script.remove()
      reject(new Error('高德 Loca 脚本加载超时'))
    }, timeoutMs)

    script.onload = () => {
      window.clearTimeout(timer)
      if (window.Loca) {
        resolve(window.Loca)
      } else {
        cachedLocaPromise = null
        reject(new Error('高德 Loca 命名空间未就绪'))
      }
    }

    script.onerror = () => {
      window.clearTimeout(timer)
      cachedLocaPromise = null
      script.remove()
      reject(new Error('高德 Loca 脚本加载失败'))
    }

    document.head.appendChild(script)
  })

  return cachedLocaPromise
}

export async function loadAmapWithLoca(
  timeoutMs = 4500,
): Promise<{ AMap: AMapNamespace; Loca: LocaNamespace | null }> {
  const AMap = await loadAmapScript(timeoutMs)
  let Loca: LocaNamespace | null = null
  try {
    Loca = await loadLocaScript(timeoutMs)
  } catch {
    Loca = null
  }
  return { AMap, Loca }
}
