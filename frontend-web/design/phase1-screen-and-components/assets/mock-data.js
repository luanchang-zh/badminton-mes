/* 羽毛球 MES 第一阶段设计稿共享离线地图与真实 DTO 模拟数据 */
(function (global) {
  'use strict';

  // 七大地理分区多边形 GeoJSON（经纬度覆盖 73.5..135.0, 18.0..53.5，用于 ECharts registerMap('mes-china') 离线渲染）
  const MES_CHINA_GEO = {
    type: 'FeatureCollection',
    features: [
      {
        type: 'Feature',
        properties: { name: '东北区' },
        geometry: {
          type: 'Polygon',
          coordinates: [[
            [118.2, 49.8], [121.0, 53.3], [125.6, 53.0], [130.8, 49.4],
            [134.8, 48.3], [133.5, 45.2], [130.6, 42.6], [127.8, 41.4],
            [124.2, 40.0], [122.0, 38.9], [120.5, 40.2], [119.5, 41.2],
            [118.4, 44.2], [117.2, 47.0], [118.2, 49.8]
          ]]
        }
      },
      {
        type: 'Feature',
        properties: { name: '华北区' },
        geometry: {
          type: 'Polygon',
          coordinates: [[
            [97.2, 42.4], [104.5, 42.2], [111.5, 44.8], [116.8, 45.6],
            [118.4, 44.2], [119.5, 41.2], [119.0, 39.2], [117.8, 38.6],
            [117.2, 36.6], [114.6, 36.2], [112.4, 34.8], [110.2, 35.4],
            [108.5, 37.6], [105.6, 39.4], [101.2, 41.2], [97.2, 42.4]
          ]]
        }
      },
      {
        type: 'Feature',
        properties: { name: '西北区' },
        geometry: {
          type: 'Polygon',
          coordinates: [[
            [73.6, 39.4], [79.5, 44.6], [85.6, 48.9], [90.8, 47.6],
            [96.2, 43.8], [97.2, 42.4], [101.2, 41.2], [105.6, 39.4],
            [108.5, 37.6], [110.2, 35.4], [109.6, 32.6], [106.4, 32.8],
            [102.6, 33.8], [98.2, 33.6], [92.0, 35.4], [84.0, 35.8],
            [78.2, 35.4], [74.8, 37.0], [73.6, 39.4]
          ]]
        }
      },
      {
        type: 'Feature',
        properties: { name: '华东区' },
        geometry: {
          type: 'Polygon',
          coordinates: [[
            [114.6, 36.2], [117.2, 36.6], [119.8, 37.8], [122.6, 37.4],
            [121.2, 35.4], [120.2, 34.0], [121.9, 31.8], [122.1, 29.8],
            [121.4, 28.0], [120.2, 26.2], [118.4, 24.4], [117.2, 23.8],
            [115.6, 25.4], [114.0, 27.6], [114.6, 30.2], [115.4, 32.4],
            [114.8, 34.6], [114.6, 36.2]
          ]]
        }
      },
      {
        type: 'Feature',
        properties: { name: '华中区' },
        geometry: {
          type: 'Polygon',
          coordinates: [[
            [110.2, 35.4], [112.4, 34.8], [114.6, 36.2], [114.8, 34.6],
            [115.4, 32.4], [114.6, 30.2], [114.0, 27.6], [113.4, 25.2],
            [111.2, 25.4], [109.4, 27.4], [109.0, 30.2], [109.6, 32.6],
            [110.2, 35.4]
          ]]
        }
      },
      {
        type: 'Feature',
        properties: { name: '华南区' },
        geometry: {
          type: 'Polygon',
          coordinates: [[
            [106.2, 24.4], [109.4, 25.2], [111.2, 25.4], [113.4, 25.2],
            [115.6, 25.4], [117.2, 23.8], [114.4, 22.4], [111.6, 21.4],
            [109.2, 21.2], [107.8, 21.8], [106.2, 24.4]
          ]]
        }
      },
      {
        type: 'Feature',
        properties: { name: '海南岛' },
        geometry: {
          type: 'Polygon',
          coordinates: [[
            [108.8, 19.6], [110.2, 20.1], [111.0, 19.6], [110.4, 18.4],
            [109.2, 18.2], [108.6, 18.9], [108.8, 19.6]
          ]]
        }
      },
      {
        type: 'Feature',
        properties: { name: '西南区' },
        geometry: {
          type: 'Polygon',
          coordinates: [[
            [78.2, 35.4], [84.0, 35.8], [92.0, 35.4], [98.2, 33.6],
            [102.6, 33.8], [106.4, 32.8], [109.6, 32.6], [109.0, 30.2],
            [109.4, 27.4], [109.4, 25.2], [106.2, 24.4], [104.2, 22.8],
            [101.2, 21.5], [98.4, 24.2], [96.6, 28.0], [89.0, 27.8],
            [82.5, 29.8], [78.2, 32.8], [78.2, 35.4]
          ]]
        }
      }
    ]
  };

  function createInitialDashboardData() {
    const hourlyTrends = [
      { hourLabel: '00:00', outputQuantity: 320, goodQuantity: 312, defectQuantity: 8, yieldRate: 97.50 },
      { hourLabel: '01:00', outputQuantity: 310, goodQuantity: 303, defectQuantity: 7, yieldRate: 97.74 },
      { hourLabel: '02:00', outputQuantity: 295, goodQuantity: 288, defectQuantity: 7, yieldRate: 97.63 },
      { hourLabel: '03:00', outputQuantity: 280, goodQuantity: 274, defectQuantity: 6, yieldRate: 97.86 },
      { hourLabel: '04:00', outputQuantity: 290, goodQuantity: 284, defectQuantity: 6, yieldRate: 97.93 },
      { hourLabel: '05:00', outputQuantity: 315, goodQuantity: 308, defectQuantity: 7, yieldRate: 97.78 },
      { hourLabel: '06:00', outputQuantity: 420, goodQuantity: 412, defectQuantity: 8, yieldRate: 98.10 },
      { hourLabel: '07:00', outputQuantity: 580, goodQuantity: 569, defectQuantity: 11, yieldRate: 98.10 },
      { hourLabel: '08:00', outputQuantity: 840, goodQuantity: 826, defectQuantity: 14, yieldRate: 98.33 },
      { hourLabel: '09:00', outputQuantity: 920, goodQuantity: 905, defectQuantity: 15, yieldRate: 98.37 },
      { hourLabel: '10:00', outputQuantity: 965, goodQuantity: 950, defectQuantity: 15, yieldRate: 98.45 },
      { hourLabel: '11:00', outputQuantity: 940, goodQuantity: 924, defectQuantity: 16, yieldRate: 98.30 },
      { hourLabel: '12:00', outputQuantity: 710, goodQuantity: 696, defectQuantity: 14, yieldRate: 98.03 },
      { hourLabel: '13:00', outputQuantity: 890, goodQuantity: 876, defectQuantity: 14, yieldRate: 98.43 },
      { hourLabel: '14:00', outputQuantity: 985, goodQuantity: 970, defectQuantity: 15, yieldRate: 98.48 },
      { hourLabel: '15:00', outputQuantity: 950, goodQuantity: 932, defectQuantity: 18, yieldRate: 98.11 },
      { hourLabel: '16:00', outputQuantity: 910, goodQuantity: 893, defectQuantity: 17, yieldRate: 98.13 },
      { hourLabel: '17:00', outputQuantity: 860, goodQuantity: 842, defectQuantity: 18, yieldRate: 97.91 },
      { hourLabel: '18:00', outputQuantity: 690, goodQuantity: 676, defectQuantity: 14, yieldRate: 97.97 },
      { hourLabel: '19:00', outputQuantity: 640, goodQuantity: 628, defectQuantity: 12, yieldRate: 98.13 },
      { hourLabel: '20:00', outputQuantity: 610, goodQuantity: 598, defectQuantity: 12, yieldRate: 98.03 },
      { hourLabel: '21:00', outputQuantity: 540, goodQuantity: 530, defectQuantity: 10, yieldRate: 98.15 },
      { hourLabel: '22:00', outputQuantity: 480, goodQuantity: 471, defectQuantity: 9, yieldRate: 98.13 },
      { hourLabel: '23:00', outputQuantity: 410, goodQuantity: 402, defectQuantity: 8, yieldRate: 98.05 }
    ];

    return {
      snapshotTime: '2026-12-06 14:25:18',
      version: 142,
      dataStatus: 'FRESH',
      kpiSummary: {
        planQuantity: 18600,
        finishQuantity: 15240,
        goodQuantity: 14958,
        defectQuantity: 282,
        yieldRate: 98.15,
        equipmentTotalCount: 48,
        onlineEquipmentCount: 44,
        openAndonCount: 2,
        criticalAndonCount: 1
      },
      processOutputs: [
        { processCode: 'PROC-01', processName: '选毛分级', inputQuantity: 3400, goodQuantity: 3180, defectQuantity: 38 },
        { processCode: 'PROC-02', processName: '插毛植毛', inputQuantity: 3200, goodQuantity: 2940, defectQuantity: 64 },
        { processCode: 'PROC-03', processName: '勾线捆绑', inputQuantity: 3100, goodQuantity: 2790, defectQuantity: 52 },
        { processCode: 'PROC-04', processName: '注胶烘干', inputQuantity: 3000, goodQuantity: 2620, defectQuantity: 74 },
        { processCode: 'PROC-05', processName: '飞行测速', inputQuantity: 2950, goodQuantity: 2480, defectQuantity: 36 },
        { processCode: 'PROC-06', processName: '成品包装', inputQuantity: 2950, goodQuantity: 2348, defectQuantity: 18 }
      ],
      hourlyTrends,
      defectReasons: [
        { defectCode: 'DEF-GLUE', defectName: '胶水溢胶', quantity: 96, ratio: 34.04 },
        { defectCode: 'DEF-FEATHER', defectName: '毛片弯折', quantity: 78, ratio: 27.66 },
        { defectCode: 'DEF-CORK', defectName: '球头偏心', quantity: 48, ratio: 17.02 },
        { defectCode: 'DEF-FLIGHT', defectName: '飞行摆动', quantity: 36, ratio: 12.77 },
        { defectCode: 'DEF-WEIGHT', defectName: '重量超差', quantity: 24, ratio: 8.51 }
      ],
      equipmentOee: {
        utilizationRate: 91.7,
        totalCount: 48,
        runningCount: 44,
        idleCount: 3,
        unavailableCount: 1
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
          yieldRate: 98.42
        },
        {
          regionName: '华南枢纽·广州分拨',
          workshopName: '华南竞赛用球分拨中心',
          longitude: 113.26,
          latitude: 23.13,
          orderCount: 12,
          planQuantity: 4200,
          finishQuantity: 3420,
          yieldRate: 98.05
        },
        {
          regionName: '华中枢纽·武汉分拨',
          workshopName: '华中俱乐部直供仓',
          longitude: 114.30,
          latitude: 30.60,
          orderCount: 9,
          planQuantity: 2900,
          finishQuantity: 2310,
          yieldRate: 97.92
        },
        {
          regionName: '华北枢纽·北京分拨',
          workshopName: '华北赛事集采枢纽',
          longitude: 116.40,
          latitude: 39.90,
          orderCount: 8,
          planQuantity: 2400,
          finishQuantity: 1890,
          yieldRate: 97.88
        },
        {
          regionName: '西南枢纽·成都分拨',
          workshopName: '西南区域联营仓',
          longitude: 104.06,
          latitude: 30.67,
          orderCount: 6,
          planQuantity: 1900,
          finishQuantity: 1440,
          yieldRate: 98.12
        }
      ]
    };
  }

  const FASTJSON_SAMPLES = {
    array: {
      label: '标准 JSON 数组（直接数组模式）',
      payload: JSON.stringify([
        {
          externalKey: 'DEV-PL01-20261206-0891',
          deviceCode: 'PL-CHAO-01',
          workOrderNo: 'WO-20261206-001',
          processCode: 'PROC-02',
          goodCount: 180,
          defectCount: 3,
          collectedAt: '2026-12-06 14:21:10'
        },
        {
          externalKey: 'DEV-PL02-20261206-0892',
          deviceCode: 'GLUE-OVEN-02',
          workOrderNo: 'WO-20261206-001',
          processCode: 'PROC-04',
          goodCount: 175,
          defectCount: 4,
          collectedAt: '2026-12-06 14:21:14'
        },
        {
          externalKey: 'DEV-PL03-20261206-0893',
          deviceCode: 'SPEED-TEST-04',
          workOrderNo: 'WO-20261206-002',
          processCode: 'PROC-05',
          goodCount: 240,
          defectCount: 2,
          collectedAt: '2026-12-06 14:21:19'
        }
      ], null, 2)
    },
    wrapped: {
      label: 'JSONPath $.records 包装对象',
      payload: JSON.stringify({
        gatewayId: 'GW-NINGBO-LINE-A',
        batchSeq: 'BATCH-20261206-1422',
        records: [
          {
            externalKey: 'DEV-GW-20261206-0901',
            deviceCode: 'FEATHER-SORT-03',
            workOrderNo: 'WO-20261206-003',
            processCode: 'PROC-01',
            goodCount: 320,
            defectCount: 5,
            collectedAt: '2026-12-06 14:22:02'
          },
          {
            externalKey: 'DEV-GW-20261206-0902',
            deviceCode: 'PACK-AUTO-01',
            workOrderNo: 'WO-20261206-003',
            processCode: 'PROC-06',
            goodCount: 312,
            defectCount: 1,
            collectedAt: '2026-12-06 14:22:08'
          }
        ]
      }, null, 2)
    },
    mixed: {
      label: '含非法项混合报文（校验部分失败）',
      payload: JSON.stringify({
        gatewayId: 'GW-NINGBO-LINE-B',
        records: [
          {
            externalKey: 'DEV-MIX-20261206-0911',
            deviceCode: 'PLANT-02',
            workOrderNo: 'WO-20261206-004',
            processCode: 'PROC-02',
            goodCount: 150,
            defectCount: 2,
            collectedAt: '2026-12-06 14:23:10'
          },
          {
            externalKey: '',
            deviceCode: 'GLUE-05',
            workOrderNo: 'WO-20261206-004',
            processCode: 'PROC-04',
            goodCount: -12,
            defectCount: 1,
            collectedAt: '2026-12-06 14:23:15'
          },
          {
            externalKey: 'DEV-MIX-20261206-0913',
            deviceCode: '',
            workOrderNo: 'WO-20261206-005',
            processCode: 'PROC-05',
            goodCount: 'not-a-number',
            defectCount: 0,
            collectedAt: '2026-12-06 14:23:19'
          }
        ]
      }, null, 2)
    }
  };

  function parseDeviceBatchRaw(rawText) {
    if (!rawText || !rawText.trim()) {
      return {
        ok: false,
        errorMessage: '批量设备报文不能为空',
        totalCount: 0,
        successCount: 0,
        failedCount: 0,
        results: [],
        errors: []
      };
    }

    let parsed;
    try {
      parsed = JSON.parse(rawText);
    } catch (err) {
      return {
        ok: false,
        errorMessage: '设备报文 JSON 格式非法：' + err.message,
        totalCount: 0,
        successCount: 0,
        failedCount: 0,
        results: [],
        errors: []
      };
    }

    let records = null;
    if (Array.isArray(parsed)) {
      records = parsed;
    } else if (parsed && typeof parsed === 'object' && Array.isArray(parsed.records)) {
      records = parsed.records;
    }

    if (!records || records.length === 0) {
      return {
        ok: false,
        errorMessage: '未在报文中解析到设备计数记录（需为 JSON 数组或包含 $.records 数组）',
        totalCount: 0,
        successCount: 0,
        failedCount: 0,
        results: [],
        errors: []
      };
    }

    if (records.length > 500) {
      return {
        ok: false,
        errorMessage: '单批设备报文数量不能超过 500 条',
        totalCount: records.length,
        successCount: 0,
        failedCount: records.length,
        results: [],
        errors: []
      };
    }

    const results = [];
    const errors = [];

    records.forEach((item, index) => {
      if (!item || typeof item !== 'object' || Array.isArray(item)) {
        errors.push({ index, externalKey: null, message: '报文项必须是 JSON 对象' });
        return;
      }
      const externalKey = typeof item.externalKey === 'string' && item.externalKey.trim()
        ? item.externalKey.trim()
        : null;
      const problems = [];
      if (!externalKey) problems.push('externalKey 不能为空');
      if (typeof item.deviceCode !== 'string' || !item.deviceCode.trim()) problems.push('deviceCode 不能为空');
      if (typeof item.goodCount !== 'number' || Number.isNaN(item.goodCount) || item.goodCount < 0) {
        problems.push('goodCount 必须为非负整数');
      }
      if (typeof item.defectCount !== 'number' || Number.isNaN(item.defectCount) || item.defectCount < 0) {
        problems.push('defectCount 必须为非负整数');
      }

      if (problems.length > 0) {
        errors.push({ index, externalKey, message: problems.join('; ') });
        return;
      }

      results.push({
        externalKey,
        deviceCode: item.deviceCode.trim(),
        workOrderNo: item.workOrderNo || 'WO-AUTO-DEFAULT',
        processCode: item.processCode || 'PROC-01',
        goodCount: item.goodCount,
        defectCount: item.defectCount,
        status: 'SUCCESS',
        message: '幂等入库成功'
      });
    });

    return {
      ok: true,
      totalCount: records.length,
      successCount: results.length,
      failedCount: records.length - results.length,
      results,
      errors
    };
  }

  const LOG4J2_ENTRIES = [
    {
      id: 1,
      file: 'perf.log',
      level: 'INFO',
      time: '2026-12-06 14:24:58.412',
      traceId: '9f8a4c12e7b34011a6510c2e8a4f1b09',
      userId: '1001',
      method: 'GET',
      uri: '/api/report/dashboard/overview',
      status: 200,
      durationMs: 38,
      logger: 'com.badminton.mes.perf',
      rawLine: '2026-12-06 14:24:58.412|9f8a4c12e7b34011a6510c2e8a4f1b09|1001|HTTP|GET|/api/report/dashboard/overview|200|38'
    },
    {
      id: 2,
      file: 'perf.log',
      level: 'INFO',
      time: '2026-12-06 14:24:46.105',
      traceId: '4d22e8a1b90f4a7c8b2219e4f5c10288',
      userId: '1008',
      method: 'POST',
      uri: '/api/scene/work_reports/submit',
      status: 200,
      durationMs: 64,
      logger: 'com.badminton.mes.perf',
      rawLine: '2026-12-06 14:24:46.105|4d22e8a1b90f4a7c8b2219e4f5c10288|1008|HTTP|POST|/api/scene/work_reports/submit|200|64'
    },
    {
      id: 3,
      file: 'app.log',
      level: 'INFO',
      time: '2026-12-06 14:24:46.192',
      traceId: '4d22e8a1b90f4a7c8b2219e4f5c10288',
      userId: '1008',
      method: 'MQ',
      uri: 'dashboard.refresh',
      status: 200,
      durationMs: 24,
      logger: 'c.b.m.m.r.d.DashboardRefreshMqListener',
      rawLine: '2026-12-06 14:24:46.192|INFO |nt-container-1|4d22e8a1b90f4a7c8b2219e4f5c10288|1008|DashboardRefreshMqListener|[大屏 MQ 事件触发刷新] sourceReportId=40812, eventId=evt-40812'
    },
    {
      id: 4,
      file: 'perf.log',
      level: 'WARN',
      time: '2026-12-06 14:24:12.884',
      traceId: 'c3718e55aa1043d291fe2480b77c3e41',
      userId: '1001',
      method: 'GET',
      uri: '/api/report/dashboard/export/excel',
      status: 200,
      durationMs: 284,
      logger: 'com.badminton.mes.perf',
      rawLine: '2026-12-06 14:24:12.884|c3718e55aa1043d291fe2480b77c3e41|1001|HTTP|GET|/api/report/dashboard/export/excel|200|284'
    },
    {
      id: 5,
      file: 'app.log',
      level: 'INFO',
      time: '2026-12-06 14:23:54.301',
      traceId: '77ab9012f4314e99a20b56d8912203af',
      userId: '1003',
      method: 'RMI',
      uri: 'WageCalculationRemoteService#calculatePieceRate',
      status: 200,
      durationMs: 19,
      logger: 'c.b.m.m.w.s.RmiInvocationMonitor',
      rawLine: '2026-12-06 14:23:54.301|INFO |http-nio-8080-exec-6|77ab9012f4314e99a20b56d8912203af|1003|RmiInvocationMonitor|[RMI 调用] WageCalculationRemoteService#calculatePieceRate 参数数=1 耗时=19 ms 状态=OK'
    },
    {
      id: 6,
      file: 'perf.log',
      level: 'INFO',
      time: '2026-12-06 14:23:54.335',
      traceId: '77ab9012f4314e99a20b56d8912203af',
      userId: '1003',
      method: 'POST',
      uri: '/api/wage/settlements/calculate',
      status: 200,
      durationMs: 52,
      logger: 'com.badminton.mes.perf',
      rawLine: '2026-12-06 14:23:54.335|77ab9012f4314e99a20b56d8912203af|1003|HTTP|POST|/api/wage/settlements/calculate|200|52'
    },
    {
      id: 7,
      file: 'perf.log',
      level: 'INFO',
      time: '2026-12-06 14:22:41.772',
      traceId: '18ce4901d83a4a2b81f490cd23a01872',
      userId: '1005',
      method: 'POST',
      uri: '/api/integration/device_counts/batch_raw',
      status: 200,
      durationMs: 28,
      logger: 'com.badminton.mes.perf',
      rawLine: '2026-12-06 14:22:41.772|18ce4901d83a4a2b81f490cd23a01872|1005|HTTP|POST|/api/integration/device_counts/batch_raw|200|28'
    },
    {
      id: 8,
      file: 'perf.log',
      level: 'WARN',
      time: '2026-12-06 14:21:19.220',
      traceId: 'e014b76293d1431fa8e723d09912bc54',
      userId: '1001',
      method: 'GET',
      uri: '/api/report/dashboard/export/word',
      status: 200,
      durationMs: 236,
      logger: 'com.badminton.mes.perf',
      rawLine: '2026-12-06 14:21:19.220|e014b76293d1431fa8e723d09912bc54|1001|HTTP|GET|/api/report/dashboard/export/word|200|236'
    },
    {
      id: 9,
      file: 'error.log',
      level: 'ERROR',
      time: '2026-12-06 14:19:03.642',
      traceId: 'b82904ac12e443b88f103d8a712c9901',
      userId: '1009',
      method: 'MQ',
      uri: 'mes.completion.erp.queue -> DLQ',
      status: 502,
      durationMs: 312,
      logger: 'c.b.m.m.s.CompletionErpSyncMqListener',
      rawLine: '2026-12-06 14:19:03.642|ERROR|nt-container-2|b82904ac12e443b88f103d8a712c9901|1009|CompletionErpSyncMqListener|ERP 完工同步重试 3 次失败，消息转入 mes.completion.erp.dlq: completionNo=CMP-20261206-019'
    },
    {
      id: 10,
      file: 'perf.log',
      level: 'INFO',
      time: '2026-12-06 14:18:15.091',
      traceId: '54fe109a3c2142b19a8c11ef4920a1c7',
      userId: '1001',
      method: 'GET',
      uri: '/api/report/dashboard/export/ppt',
      status: 200,
      durationMs: 194,
      logger: 'com.badminton.mes.perf',
      rawLine: '2026-12-06 14:18:15.091|54fe109a3c2142b19a8c11ef4920a1c7|1001|HTTP|GET|/api/report/dashboard/export/ppt|200|194'
    },
    {
      id: 11,
      file: 'app.log',
      level: 'INFO',
      time: '2026-12-06 14:17:00.018',
      traceId: 'a092817263544911bcde1234567890ab',
      userId: 'SYSTEM',
      method: 'LOCK',
      uri: 'AndonTimeoutScheduler',
      status: 200,
      durationMs: 12,
      logger: 'c.b.m.m.a.s.AndonTimeoutScheduler',
      rawLine: '2026-12-06 14:17:00.018|INFO |scheduling-1|a092817263544911bcde1234567890ab|SYSTEM|AndonTimeoutScheduler|获取分布式锁 mes:lock:andon:timeout 成功，扫描待升级安灯 2 条'
    },
    {
      id: 12,
      file: 'error.log',
      level: 'ERROR',
      time: '2026-12-06 14:14:27.510',
      traceId: 'f3120987acde4b099871625341890cde',
      userId: '1005',
      method: 'POST',
      uri: '/api/integration/device_counts/batch_raw',
      status: 400,
      durationMs: 9,
      logger: 'c.b.m.c.w.GlobalExceptionHandler',
      rawLine: '2026-12-06 14:14:27.510|ERROR|http-nio-8080-exec-3|f3120987acde4b099871625341890cde|1005|GlobalExceptionHandler|Fastjson2 解析异常：设备报文 JSON 格式非法'
    }
  ];

  const POI_EXPORTS = [
    {
      key: 'excel',
      ext: '.xlsx',
      title: '生产进度与计件工资汇总',
      endpoint: 'GET /api/report/dashboard/export/excel',
      filename: 'mes-production-wage-report.xlsx',
      poiEngine: 'XSSFWorkbook（Apache POI 5.3.0）',
      sheetsOrSections: [
        'Sheet 1「生产订单进度」：合并表头、样式对齐、计划量/完工量/达成率与 SUM 公式汇总',
        'Sheet 2「计件工资汇总」：员工工号、工序单价、合格报工数与结算总额汇总行'
      ]
    },
    {
      key: 'word',
      ext: '.docx',
      title: '单批次质量检验报告',
      endpoint: 'GET /api/report/dashboard/export/word?batchNo=B20261206-01',
      filename: 'mes-quality-report-B20261206-01.docx',
      poiEngine: 'XWPFDocument（Apache POI 5.3.0）',
      sheetsOrSections: [
        '报告头与批次摘要（批号、检验时间、产品型号、抽检样本量）',
        '分项检验明细表（毛片弯折、溢胶、偏心、飞行速度、单球克重）',
        '质量判定结论段落与复检签审栏'
      ]
    },
    {
      key: 'ppt',
      ext: '.pptx',
      title: '实时生产运行简报',
      endpoint: 'GET /api/report/dashboard/export/ppt',
      filename: 'mes-production-brief.pptx',
      poiEngine: 'XMLSlideShow（Apache POI 5.3.0）',
      sheetsOrSections: [
        'Slide 1 封面：羽毛球 MES 实时生产运行简报与快照时间',
        'Slide 2 核心 KPI 概览：计划量、完工量、良率、在线设备、待处理安灯',
        'Slide 3 工序产量汇总表：6 大工序投入/良品/不良/良率明细',
        'Slide 4 运营建议摘要：自动生成 Top 不良原因与巡检建议'
      ]
    }
  ];

  function triggerReportMqEvent(state) {
    const now = new Date();
    const pad = (n) => String(n).padStart(2, '0');
    const timeStr = `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())} ${pad(now.getHours())}:${pad(now.getMinutes())}:${pad(now.getSeconds())}`;
    const deltaGood = Math.floor(18 + Math.random() * 24);
    const deltaDefect = Math.random() > 0.72 ? 1 : 0;
    const totalDelta = deltaGood + deltaDefect;

    state.version += 1;
    state.snapshotTime = timeStr;
    state.kpiSummary.finishQuantity += totalDelta;
    state.kpiSummary.goodQuantity += deltaGood;
    state.kpiSummary.defectQuantity += deltaDefect;
    state.kpiSummary.yieldRate = Number(((state.kpiSummary.goodQuantity / state.kpiSummary.finishQuantity) * 100).toFixed(2));

    const procIdx = Math.floor(Math.random() * state.processOutputs.length);
    state.processOutputs[procIdx].goodQuantity += deltaGood;
    state.processOutputs[procIdx].defectQuantity += deltaDefect;

    const lastHour = state.hourlyTrends[state.hourlyTrends.length - 1];
    lastHour.outputQuantity += totalDelta;
    lastHour.goodQuantity += deltaGood;
    lastHour.defectQuantity += deltaDefect;
    lastHour.yieldRate = Number(((lastHour.goodQuantity / lastHour.outputQuantity) * 100).toFixed(2));

    const flowIdx = Math.random() > 0.45 ? 0 : 1;
    state.regionalFlows[flowIdx].finishQuantity += totalDelta;

    const traceId = Array.from({ length: 32 }, () => Math.floor(Math.random() * 16).toString(16)).join('');
    return {
      version: state.version,
      timeStr,
      deltaGood,
      deltaDefect,
      processName: state.processOutputs[procIdx].processName,
      regionName: state.regionalFlows[flowIdx].regionName,
      traceId
    };
  }

  global.MES_CHINA_GEO = MES_CHINA_GEO;
  global.MES_DASHBOARD_DATA = createInitialDashboardData;
  global.MES_SIMULATOR = {
    FASTJSON_SAMPLES,
    parseDeviceBatchRaw,
    LOG4J2_ENTRIES,
    POI_EXPORTS,
    triggerReportMqEvent
  };
})(window);
