/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_AMAP_KEY?: string
  readonly VITE_AMAP_SECURITY_JS_CODE?: string
  readonly VITE_SCREEN_MAP_PROVIDER?: 'auto' | 'amap' | 'geojson' | string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

interface AMapSecurityConfig {
  securityJsCode?: string
  serviceHost?: string
}

interface AMapMapPointerEvent {
  pixel?: {
    x: number
    y: number
    toArray?: () => [number, number]
  }
  lnglat?: unknown
}

interface AMapMapInstance {
  destroy: () => void
  setFitView: (overlays?: unknown[], immediately?: boolean, avoid?: number[]) => void
  add: (overlays: unknown | unknown[]) => void
  resize: () => void
  lngLatToContainer: (lnglat: [number, number]) => { x: number; y: number }
  getSize: () => { width: number; height: number }
  on: (event: string, handler: (e: AMapMapPointerEvent) => void) => void
  off: (event: string, handler: (e: AMapMapPointerEvent) => void) => void
  setDefaultCursor?: (cursor: string) => void
  getContainer?: () => HTMLElement | null
}

interface AMapInfoWindowInstance {
  open: (map: AMapMapInstance, position: [number, number]) => void
  close: () => void
  setContent: (content: string | HTMLElement) => void
}

interface AMapMarkerInstance {
  on: (event: string, handler: () => void) => void
}

interface AMapBezierCurveInstance {
  on?: (event: string, handler: () => void) => void
}

interface AMapCustomLayerInstance {
  render?: () => void
  setMap?: (map: AMapMapInstance | null) => void
  destroy?: () => void
}

interface AMapNamespace {
  Browser?: {
    isWebGL?: boolean
  }
  Map: new (
    container: HTMLElement | string,
    options: {
      viewMode?: string
      zoom?: number
      center?: [number, number]
      pitch?: number
      rotation?: number
      mapStyle?: string
      showLabel?: boolean
      skyColor?: string
      pitchEnable?: boolean
      rotateEnable?: boolean
      zoomEnable?: boolean
      dragEnable?: boolean
    },
  ) => AMapMapInstance
  Marker: new (options: {
    position: [number, number]
    content?: string | HTMLElement
    offset?: unknown
    anchor?: string
    title?: string
    zIndex?: number
  }) => AMapMarkerInstance
  CustomLayer: new (
    canvas: HTMLCanvasElement,
    options?: {
      zIndex?: number
      zooms?: [number, number]
      alwaysRender?: boolean
      opacity?: number
    },
  ) => AMapCustomLayerInstance
  BezierCurve: new (options: {
    path: unknown[]
    strokeColor?: string
    strokeWeight?: number
    strokeOpacity?: number
    strokeStyle?: string
    showDir?: boolean
    dirColor?: string
    isOutline?: boolean
    zIndex?: number
  }) => AMapBezierCurveInstance
  InfoWindow: new (options: {
    content?: string
    offset?: unknown
    closeWhenClickMap?: boolean
  }) => AMapInfoWindowInstance
  Pixel: new (x: number, y: number) => unknown
}

interface LocaPolygonFeature {
  properties?: {
    name?: string
    adcode?: number | string
    center?: [number, number]
  }
}

interface LocaPolygonStyleOptions {
  topColor?: string | ((index: number, feature: LocaPolygonFeature) => string)
  sideTopColor?: string | ((index: number, feature: LocaPolygonFeature) => string)
  sideBottomColor?: string | ((index: number, feature: LocaPolygonFeature) => string)
  height?: number | ((index: number, feature: LocaPolygonFeature) => number)
  altitude?: number | ((index: number, feature: LocaPolygonFeature) => number)
}

interface LocaPolygonLayerInstance {
  setSource: (source: unknown, options?: unknown) => void
  setStyle: (style: LocaPolygonStyleOptions) => void
  queryFeature: (pixel: [number, number]) => LocaPolygonFeature | null | undefined
  destroy?: () => void
}

interface LocaContainerInstance {
  add: (layer: unknown) => void
  remove?: (layer: unknown) => void
  destroy: () => void
  ambLight?: { intensity: number; color: string }
  dirLight?: {
    intensity: number
    color: string
    target: [number, number, number]
    position: [number, number, number]
  }
  requestRender?: () => void
}

interface LocaNamespace {
  Container: new (options: { map: AMapMapInstance }) => LocaContainerInstance
  GeoJSONSource: new (options: { data?: unknown; url?: string }) => unknown
  PolygonLayer: new (options: {
    zIndex?: number
    opacity?: number
    shininess?: number
    hasSide?: boolean
    cullface?: 'none' | 'front' | 'back'
    depth?: boolean
    acceptsInteraction?: boolean
  }) => LocaPolygonLayerInstance
}

interface Window {
  _AMapSecurityConfig?: AMapSecurityConfig
  AMap?: AMapNamespace
  Loca?: LocaNamespace
}
