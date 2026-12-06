# 羽毛球 MES 第一阶段前端设计方案（实时大屏 + 必做组件）

> 工作流路由依据：`/ui-workflow-router` → 现有多页面产品已具备 `.impeccable` 与视觉规范资产，主走 **`impeccable` + `ui-craft-taste`（草稿先行）+ `karpathy-guidelines`**。
> 产出路径：`frontend-web/design/phase1-screen-and-components/`（仅交互设计稿，尚未改动 `frontend-web/src/**` 生产源码）。

---

## 1. 现有系统视觉基因提取

从现有代码提取并严格继承的视觉约束：
- **导航与系统主壳**：侧边栏 `#001529`、顶栏高 `56px`、标签栏 `40px`、页面画布 `#f0f2f5`（来自 `BasicLayout.vue`、`styles/index.css`）。
- **主色与字号**：品牌主色 `#286bb4`、聚焦蓝 `#409eff`、正文 `#303133`、常规边框 `#e4e7ed`（来自 `frontend-web/design/rag-chat/DESIGN.md`）；数字统一 `font-variant-numeric: tabular-nums`（来自 `KanbanBoardView.vue`）。
- **品牌徽标**：直接复用 `frontend-web/src/assets/images/sidebar-mes-logo-refined.webp`。

---

## 2. 三套交互设计稿对比

| 方案文件 | 风格名称 | 大屏主色与对比度定位 | 大屏布局骨架 | 必做组件工作台结构 |
| :--- | :--- | :--- | :--- | :--- |
| [v1-industrial-midnight.html](./v1-industrial-midnight.html) | 深蓝精密工业中控风 | `#060d1a` / `#0c1729` / `#38bdf8`（与 `#001529` 同源） | 顶部 5 KPI 横条 + `370px \| 1fr \| 370px` 三栏对称 | Hairline Underline Tabs（POI 三列 / Fastjson2 双栏 / Log4j2 链路高亮） |
| [v2-daylight-precision.html](./v2-daylight-precision.html) | 明亮陶瓷精密工厂风 | `#f4f6f9` / `#ffffff` / `#1d4ed8`（教室投影高可读） | 66% 主画布 + 34% 右侧监测轨（含实时 MQ 事件流） | 顶部 POI 三格式直出横幅 + 下方 Fastjson2 & Log4j2 一屏双栏并排 |
| [v3-obsidian-telemetry.html](./v3-obsidian-telemetry.html) | 曜石极简数据遥测风 | `#0b0f14` / `#111822` / `#0ea5e9`（高密度工程风） | 双视觉带非对称 Bento + 超大达成率焦点 + 58% 地图 | 左侧 220px 二级子导航 + POI 结构预览 + Jackson/Fastjson2 边界对比 + P50/P95 |

总览对比入口：[index.html](./index.html)。

---

## 3. 后端真实接口与数据结构映射

设计稿中的字段、接口路径与日志格式均 1:1 映射当前 `phase-A` 后端代码：

1. **实时数据大屏（`/screen`）**
   - 首屏聚合：`GET /api/report/dashboard/overview`（`DashboardOverviewRespVO`：`kpiSummary`、`processOutputs`、`hourlyTrends`、`defectReasons`、`equipmentOee`、`regionalFlows`）
   - 手动刷新：`POST /api/report/dashboard/refresh`
   - 实时推送：`ws(s)://<host>/ws/dashboard?token=<accessToken>`（`DashboardWebSocketConfig` + `DashboardRefreshMqListener`）
   - 地图坐标：宁波 `[121.55, 29.87]`、广州 `[113.26, 23.13]`、武汉 `[114.30, 30.60]`、北京 `[116.40, 39.90]`、成都 `[104.06, 30.67]`
2. **Apache POI 多格式导出**
   - Excel：`GET /api/report/dashboard/export/excel`（`mes-production-wage-report.xlsx`）
   - Word：`GET /api/report/dashboard/export/word?batchNo=<批次号>`（`mes-quality-report-<batchNo>.docx`）
   - PPT：`GET /api/report/dashboard/export/ppt`（`mes-production-brief.pptx`）
3. **Fastjson2 / Jackson 双轨解析**
   - 批量报文：`POST /api/integration/device_counts/batch_raw`（`DeviceBatchParseRespVO`，支持直接数组与 `$.records` JSONPath 提取，上限 500 条）
4. **Log4j2 三档日志与耗时追踪**
   - 过滤器：`PerfLoggingFilter` 注入 `X-Trace-Id`（MDC `traceId`）并写 `perf.log`（`TIMESTAMP|TRACE_ID|USER_ID|HTTP|METHOD|URI|STATUS|DURATION_MS`），配套 `app.log` 与 `error.log`。
