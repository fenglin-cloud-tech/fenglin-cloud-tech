// 制造域演示数据：BOM / 工艺路线 / ECN / MPS / MRP / 产能 / APS / 工单
// 数据形态与 /api/mom/** 的 REST 约定保持一致，真实模式仅需后端按同名字段返回
import { createCostSeed } from './costData'

function line(seq, materialCode, materialName, spec, unit, qty, scrapRate, extra = {}) {
  return {
    id: `bl_${seq.replace(/\./g, '_')}_${materialCode}`,
    seq,
    materialCode,
    materialName,
    spec,
    unit,
    qty,
    scrapRate,
    substitutes: extra.substitutes || [],
    children: extra.children || []
  }
}

function bom(entry) {
  return {
    expiryDate: '',
    description: '',
    lines: [],
    versions: [],
    ...entry
  }
}

function ecn(entry) {
  return {
    type: 'BOM',
    status: 'DRAFT',
    approver: '',
    decidedAt: '',
    comment: '',
    impactLines: 0,
    ...entry
  }
}

function operation(seq, name, workCenter, workCenterName, setupMinutes, runMinutes, queueMinutes, parameters, description = '') {
  return {
    id: `op_${seq}`,
    seq,
    name,
    workCenter,
    workCenterName,
    setupMinutes,
    runMinutes,
    queueMinutes,
    parameters,
    description
  }
}

export const MOM_BOMS = [
  bom({
    id: 'bom_1001',
    bomNo: 'BOM-2026-0001',
    name: '智能计量终端 FLM-200 总成',
    materialCode: 'FG-FLM-200',
    materialName: '智能计量终端 FLM-200',
    spec: '4G / 三相 / 导轨式',
    unit: '台',
    version: 'V3.2',
    status: 'RELEASED',
    effectDate: '2026-11-01',
    plant: '苏州工厂',
    owner: '沈砚',
    scrapRate: 1.5,
    yieldRate: 98.5,
    description: '面向工商业场景的三相智能计量终端，含主控板、计量传感器、外壳与铭牌总成。',
    routeId: 'rt_1001',
    lines: [
      line('10', 'FL-PCBA-200', '主控板 PCBA', '4 层 / 无铅工艺', 'PCS', 1, 0.8, {
        children: [
          line('10.1', 'IC-MCU-32F', '主控 MCU', 'STM32F407 / LQFP100', 'PCS', 2, 0.5, {
            substitutes: [
              { materialCode: 'IC-MCU-32G', materialName: '主控 MCU（国产替代）', priority: 1, ratio: 100, remark: '双源认证中，ECN-2026-0032 待审批' }
            ]
          }),
          line('10.2', 'CAP-100U', '钽电容', '100μF / 16V', 'PCS', 12, 1.2),
          line('10.3', 'PCB-4L-200', '四层板', 'FR-4 / 1.6mm', 'PCS', 1, 0.3),
          line('10.4', 'CRY-8M', '无源晶振', '8MHz / ±20ppm', 'PCS', 2, 0.5)
        ]
      }),
      line('20', 'FL-SENSOR-05', '计量传感器组件', '0.5S 级', 'SET', 3, 1.0, {
        children: [
          line('20.1', 'SEN-CORE-05', '传感芯体', '0.5S / 罗氏线圈', 'PCS', 3, 1.5, {
            substitutes: [
              { materialCode: 'SEN-CORE-05A', materialName: '传感芯体（二供）', priority: 1, ratio: 100, remark: '已通过双源认证' }
            ]
          }),
          line('20.2', 'SEAL-RING', '密封圈', '硅胶 / 耐温 125℃', 'PCS', 3, 2.0)
        ]
      }),
      line('30', 'HSG-ABS-200', '外壳组件', 'ABS 阻燃 V0', 'SET', 1, 0.5, {
        children: [
          line('30.1', 'HSG-TOP', '上盖', 'ABS V0 / 喷砂', 'PCS', 1, 0.5),
          line('30.2', 'HSG-BOT', '下盖', 'ABS V0 / 喷砂', 'PCS', 1, 0.5),
          line('30.3', 'SCR-M3', '螺钉', 'M3×8 / 不锈钢', 'PCS', 8, 3.0)
        ]
      }),
      line('40', 'CBL-PWR', '电源线', '3×1.5mm² / 1.5m', 'PCS', 1, 0.2),
      line('50', 'LBL-NAME', '铭牌', 'PET / 激光打标', 'PCS', 1, 1.0, {
        substitutes: [
          { materialCode: 'LBL-NAME-B', materialName: '铭牌（备用供应商）', priority: 2, ratio: 100, remark: '价格上浮 3%，仅缺料时启用' }
        ]
      })
    ],
    versions: [
      { version: 'V3.2', status: 'RELEASED', effectDate: '2026-11-01', releasedBy: '赵工', changeNo: 'ECN-2026-0031', note: '主控芯片双源与密封圈加厚' },
      { version: 'V3.1', status: 'RELEASED', effectDate: '2026-08-15', releasedBy: '赵工', changeNo: 'ECN-2026-0024', note: '传感器组件结构优化' },
      { version: 'V3.0', status: 'INACTIVE', effectDate: '2026-05-06', releasedBy: '赵工', changeNo: 'ECN-2026-0011', note: '新增 4G 模组' },
      { version: 'V2.4', status: 'INACTIVE', effectDate: '2025-12-20', releasedBy: '周岚', changeNo: 'ECN-2025-0097', note: '历史量产版本' }
    ]
  }),
  bom({
    id: 'bom_1002',
    bomNo: 'BOM-2026-0002',
    name: '智能水表基表 FLM-100',
    materialCode: 'FG-FLM-100',
    materialName: '智能水表基表 FLM-100',
    spec: 'DN15 / 无线远传',
    unit: '台',
    version: 'V2.0',
    status: 'RELEASED',
    effectDate: '2026-09-12',
    plant: '苏州工厂',
    owner: '周岚',
    scrapRate: 1.2,
    yieldRate: 98.8,
    description: '户用智能水表基表，含计量腔体、无磁采样板与无线远传模块。',
    routeId: 'rt_1002',
    lines: [
      line('10', 'FL-WBODY-15', '水表基表腔体', 'DN15 / 黄铜', 'PCS', 1, 0.8),
      line('20', 'FL-WPCB-01', '无磁采样板', '干簧管方案', 'PCS', 1, 0.6),
      line('30', 'FL-WMOD-4G', '无线远传模块', 'NB-IoT', 'PCS', 1, 0.4),
      line('40', 'FL-WSEAL-15', '密封件套件', 'EPDM', 'SET', 1, 2.0)
    ],
    versions: [
      { version: 'V2.0', status: 'RELEASED', effectDate: '2026-09-12', releasedBy: '赵工', changeNo: 'ECN-2026-0026', note: '远传模块升级 NB-IoT' },
      { version: 'V1.8', status: 'INACTIVE', effectDate: '2025-11-03', releasedBy: '赵工', changeNo: 'ECN-2025-0081', note: '历史版本' }
    ]
  }),
  bom({
    id: 'bom_1003',
    bomNo: 'BOM-2026-0003',
    name: '边缘网关 FLM-GW500 总成',
    materialCode: 'FG-GW-500',
    materialName: '边缘网关 FLM-GW500',
    spec: '8 路 RS485 / 4G 上行',
    unit: '台',
    version: 'V1.4',
    status: 'DRAFT',
    effectDate: '2026-12-25',
    plant: '苏州工厂',
    owner: '沈砚',
    scrapRate: 1.8,
    yieldRate: 98.2,
    description: '产线边缘网关，新增 4G 备用模块处于 ECN 草稿阶段，尚未生效。',
    routeId: 'rt_1003',
    lines: [
      line('10', 'GW-MAIN-500', '网关主板', '6 层 / 工业级', 'PCS', 1, 0.6, {
        children: [
          line('10.1', 'IC-CPU-A53', '四核处理器', 'A53 / 1.2GHz', 'PCS', 1, 0.4),
          line('10.2', 'MEM-DDR3-1G', '内存颗粒', 'DDR3 1GB', 'PCS', 2, 0.5)
        ]
      }),
      line('20', 'GW-4G-MOD', '4G 通信模块', 'Cat.4 / 全网通', 'PCS', 1, 0.8),
      line('30', 'GW-PWR-24', '工业电源', '24V / 30W', 'PCS', 1, 0.5),
      line('40', 'GW-CASE-DIN', '导轨外壳', 'DIN35 / 铝合金', 'SET', 1, 0.6)
    ],
    versions: [
      { version: 'V1.4', status: 'DRAFT', effectDate: '2026-12-25', releasedBy: '', changeNo: 'ECN-2026-0033', note: '新增 4G 备用模块，待发布' },
      { version: 'V1.3', status: 'RELEASED', effectDate: '2026-07-18', releasedBy: '赵工', changeNo: 'ECN-2026-0019', note: '电源防雷等级提升' }
    ]
  }),
  bom({
    id: 'bom_1004',
    bomNo: 'BOM-2025-0118',
    name: '无线数传终端 FLM-DTU30',
    materialCode: 'FG-DTU-30',
    materialName: '无线数传终端 FLM-DTU30',
    spec: 'RS485 / 4G Cat.1',
    unit: '台',
    version: 'V1.1',
    status: 'INACTIVE',
    effectDate: '2025-10-08',
    expiryDate: '2026-06-30',
    plant: '苏州工厂',
    owner: '周岚',
    scrapRate: 2.2,
    yieldRate: 97.8,
    description: '上一代数传终端，已由 FLM-GW500 替代，禁止新工单引用。',
    routeId: 'rt_1004',
    lines: [
      line('10', 'DTU-MAIN-30', '数传主板', '4 层', 'PCS', 1, 0.8),
      line('20', 'DTU-4G-CAT1', 'Cat.1 模组', 'EC20', 'PCS', 1, 0.6),
      line('30', 'DTU-CASE', '塑胶外壳', 'ABS', 'SET', 1, 1.0)
    ],
    versions: [
      { version: 'V1.1', status: 'INACTIVE', effectDate: '2025-10-08', releasedBy: '赵工', changeNo: 'ECN-2025-0076', note: '停产切换至 GW500' }
    ]
  }),
  bom({
    id: 'bom_1005',
    bomNo: 'BOM-2026-0005',
    name: '4G 天线组件 SA-ANT4G',
    materialCode: 'SA-ANT-4G',
    materialName: '4G 天线组件',
    spec: 'SMA / 3dBi',
    unit: 'PCS',
    version: 'V1.0',
    status: 'RELEASED',
    effectDate: '2026-03-16',
    plant: '东莞外协',
    owner: '陈嘉禾',
    scrapRate: 0.9,
    yieldRate: 99.1,
    description: '标准 4G 吸盘天线组件，外协组装后直送总装线。',
    routeId: 'rt_1005',
    lines: [
      line('10', 'ANT-ROD-4G', '天线振子', '3dBi', 'PCS', 1, 0.5),
      line('20', 'ANT-BASE-SMA', 'SMA 底座', '镀金', 'PCS', 1, 0.3),
      line('30', 'ANT-CABLE-1M', '馈线', '1m / RG174', 'PCS', 1, 0.4)
    ],
    versions: [
      { version: 'V1.0', status: 'RELEASED', effectDate: '2026-03-16', releasedBy: '赵工', changeNo: 'ECN-2026-0004', note: '初始量产版本' }
    ]
  }),
  bom({
    id: 'bom_1006',
    bomNo: 'BOM-2026-0006',
    name: '国网定制版终端 FLM-200-CN',
    materialCode: 'FG-FLM200-CN',
    materialName: '国网定制版终端',
    spec: '国网 2026 规范 / 加密模组',
    unit: '台',
    version: 'V3.2-P1',
    status: 'DRAFT',
    effectDate: '2027-01-05',
    plant: '苏州工厂',
    owner: '沈砚',
    scrapRate: 1.6,
    yieldRate: 98.4,
    description: '在 FLM-200 平台上升级国网加密与安全芯片，处于打样验证阶段。',
    routeId: 'rt_1006',
    lines: [
      line('10', 'FL-PCBA-200', '主控板 PCBA', '4 层 / 无铅工艺', 'PCS', 1, 0.8, {
        children: [
          line('10.1', 'IC-SEC-CN', '国网安全芯片', 'ESAM / 国密', 'PCS', 1, 0.4),
          line('10.2', 'IC-MCU-32F', '主控 MCU', 'STM32F407', 'PCS', 2, 0.5)
        ]
      }),
      line('20', 'FL-SENSOR-05', '计量传感器组件', '0.5S 级', 'SET', 3, 1.0),
      line('30', 'HSG-ABS-200', '外壳组件', 'ABS 阻燃 V0', 'SET', 1, 0.5),
      line('40', 'CBL-PWR', '电源线', '3×1.5mm²', 'PCS', 1, 0.2)
    ],
    versions: [
      { version: 'V3.2-P1', status: 'DRAFT', effectDate: '2027-01-05', releasedBy: '', changeNo: 'ECN-2026-0035', note: '国网加密模组打样' }
    ]
  }),
  bom({
    id: 'bom_1007',
    bomNo: 'BOM-2026-0007',
    name: '12V 电源模块 SA-PWR12',
    materialCode: 'SA-PWR-12V',
    materialName: '12V 电源模块',
    spec: '12V / 2A / 隔离',
    unit: 'PCS',
    version: 'V2.3',
    status: 'RELEASED',
    effectDate: '2026-10-09',
    plant: '东莞外协',
    owner: '陈嘉禾',
    scrapRate: 1.1,
    yieldRate: 98.9,
    description: '隔离型 12V 电源模块，供网关与集中器共用。',
    routeId: 'rt_1007',
    lines: [
      line('10', 'PWR-TRANS-12', '变压器', 'EE25 / 12V', 'PCS', 1, 0.4),
      line('20', 'PWR-IC-PWM', 'PWM 控制芯片', 'UC3842', 'PCS', 1, 0.5),
      line('30', 'PWR-CAP-470', '电解电容', '470μF / 25V', 'PCS', 3, 1.0),
      line('40', 'PWR-PCB-12', '电源板', '2 层 / 2oz', 'PCS', 1, 0.4)
    ],
    versions: [
      { version: 'V2.3', status: 'RELEASED', effectDate: '2026-10-09', releasedBy: '赵工', changeNo: 'ECN-2026-0029', note: '老化时间调整为 12h' },
      { version: 'V2.2', status: 'INACTIVE', effectDate: '2026-02-11', releasedBy: '赵工', changeNo: 'ECN-2026-0006', note: '历史版本' }
    ]
  }),
  bom({
    id: 'bom_1008',
    bomNo: 'BOM-2026-0008',
    name: '采集集中器 FLM-HUB8',
    materialCode: 'FG-HUB-8',
    materialName: '采集集中器 FLM-HUB8',
    spec: '8 路 / 以太网 / 4G',
    unit: '台',
    version: 'V1.2',
    status: 'RELEASED',
    effectDate: '2026-06-20',
    plant: '苏州工厂',
    owner: '周岚',
    scrapRate: 1.4,
    yieldRate: 98.6,
    description: '台区采集集中器，支持以太网与 4G 双上行。',
    routeId: 'rt_1008',
    lines: [
      line('10', 'HUB-MAIN-8', '集中器主板', '6 层', 'PCS', 1, 0.6),
      line('20', 'HUB-4G-MOD', '4G 模块', 'Cat.4', 'PCS', 1, 0.5),
      line('30', 'HUB-CASE', '金属外壳', '钣金 / 喷粉', 'SET', 1, 0.7),
      line('40', 'HUB-PWR', '电源板', '12V / 3A', 'PCS', 1, 0.4)
    ],
    versions: [
      { version: 'V1.2', status: 'RELEASED', effectDate: '2026-06-20', releasedBy: '赵工', changeNo: 'ECN-2026-0015', note: '双上行切换逻辑优化' },
      { version: 'V1.0', status: 'INACTIVE', effectDate: '2025-08-01', releasedBy: '赵工', changeNo: 'ECN-2025-0061', note: '初始版本' }
    ]
  })
]

export const MOM_ROUTES = [
  {
    id: 'rt_1001',
    bomId: 'bom_1001',
    code: 'RT-FLM200-01',
    name: 'FLM-200 总装工艺路线',
    version: 'V2.1',
    status: 'RELEASED',
    effectDate: '2026-11-01',
    owner: '沈砚',
    description: 'SMT → 波峰焊 → 总装 → 老化 → 包装，关键工序为老化测试与计量校准。',
    operations: [
      operation(10, 'SMT 贴片', 'WC-SMT-01', 'SMT 贴片一线', 45, 3.2, 15, [
        { name: '回流温度', value: '245 ℃' },
        { name: '链速', value: '0.8 m/min' },
        { name: '锡膏', value: 'SAC305' }
      ], '双面贴片，首件需 AOI 全检'),
      operation(20, '波峰焊', 'WC-WAVE-01', '波峰焊线', 30, 2.4, 10, [
        { name: '预热温度', value: '120 ℃' },
        { name: '锡炉温度', value: '260 ℃' },
        { name: '传送角度', value: '6 °' }
      ], '插件面焊接，每班次首件确认'),
      operation(30, '总装', 'WC-ASM-02', '总装二线', 20, 8.5, 5, [
        { name: '扭矩', value: '0.6 N·m' },
        { name: '工位节拍', value: '45 s' }
      ], '传感器组件与外壳装配，螺钉扭矩需点检'),
      operation(40, '老化测试', 'WC-TEST-01', '老化测试间', 60, 1440, 30, [
        { name: '老化温度', value: '55 ℃' },
        { name: '老化时长', value: '24 h' },
        { name: '电压', value: '220 V' }
      ], '满载老化 24 小时，记录误差曲线'),
      operation(50, '包装', 'WC-PACK-01', '包装线', 15, 1.8, 5, [
        { name: '装箱数量', value: '12 台/箱' },
        { name: '封箱方式', value: '自动封箱' }
      ], '附合格证与计量检定证书')
    ]
  },
  {
    id: 'rt_1002',
    bomId: 'bom_1002',
    code: 'RT-FLM100-01',
    name: 'FLM-100 水表基表工艺路线',
    version: 'V1.6',
    status: 'DRAFT',
    effectDate: '2026-12-22',
    owner: '周岚',
    description: '波峰焊预热参数优化中，ECN-2026-0034 待审批。',
    operations: [
      operation(10, '腔体清洗', 'WC-ASM-02', '总装二线', 10, 1.2, 5, [{ name: '清洗液', value: '中性清洗剂' }]),
      operation(20, '采样板装配', 'WC-ASM-02', '总装二线', 15, 3.4, 5, [{ name: '扭矩', value: '0.4 N·m' }]),
      operation(30, '波峰焊', 'WC-WAVE-01', '波峰焊线', 25, 2.0, 10, [
        { name: '预热温度', value: '105 ℃' },
        { name: '链速', value: '1.0 m/min' }
      ]),
      operation(40, '密封与试压', 'WC-TEST-01', '老化测试间', 20, 4.0, 15, [{ name: '试压', value: '1.6 MPa / 3 min' }]),
      operation(50, '包装', 'WC-PACK-01', '包装线', 10, 1.2, 5, [{ name: '装箱数量', value: '20 台/箱' }])
    ]
  },
  {
    id: 'rt_1003',
    bomId: 'bom_1003',
    code: 'RT-GW500-01',
    name: 'FLM-GW500 网关工艺路线',
    version: 'V1.4',
    status: 'DRAFT',
    effectDate: '2026-12-25',
    owner: '沈砚',
    description: '新增 4G 备用模块后的试产工艺，待随 BOM 一同发布。',
    operations: [
      operation(10, '主板贴片', 'WC-SMT-01', 'SMT 贴片一线', 50, 4.1, 15, [
        { name: '回流温度', value: '250 ℃' },
        { name: '链速', value: '0.7 m/min' }
      ]),
      operation(20, '整机装配', 'WC-ASM-02', '总装二线', 25, 12.0, 10, [{ name: '扭矩', value: '0.8 N·m' }]),
      operation(30, '功能测试', 'WC-TEST-01', '老化测试间', 30, 45, 15, [{ name: '测试项', value: '4G / RS485 / 电源' }]),
      operation(40, '包装', 'WC-PACK-01', '包装线', 10, 2.0, 5, [{ name: '装箱数量', value: '6 台/箱' }])
    ]
  },
  {
    id: 'rt_1004',
    bomId: 'bom_1004',
    code: 'RT-DTU30-01',
    name: 'FLM-DTU30 数传终端工艺路线',
    version: 'V1.1',
    status: 'INACTIVE',
    effectDate: '2025-10-08',
    owner: '周岚',
    description: '停产工艺，仅保留历史工单追溯。',
    operations: [
      operation(10, '贴片', 'WC-SMT-01', 'SMT 贴片一线', 45, 3.0, 10, [{ name: '回流温度', value: '245 ℃' }]),
      operation(20, '装配测试', 'WC-ASM-02', '总装二线', 20, 9.0, 10, [{ name: '测试项', value: '4G 驻网 / 串口' }]),
      operation(30, '包装', 'WC-PACK-01', '包装线', 10, 1.5, 5, [{ name: '装箱数量', value: '20 台/箱' }])
    ]
  },
  {
    id: 'rt_1005',
    bomId: 'bom_1005',
    code: 'RT-ANT4G-01',
    name: '4G 天线组件工艺路线',
    version: 'V1.0',
    status: 'RELEASED',
    effectDate: '2026-03-16',
    owner: '陈嘉禾',
    description: '外协组装工艺，驻波比全检。',
    operations: [
      operation(10, '振子焊接', 'WC-ASM-02', '总装二线', 10, 1.8, 5, [{ name: '焊接温度', value: '320 ℃' }]),
      operation(20, '驻波测试', 'WC-TEST-01', '老化测试间', 15, 0.8, 10, [
        { name: '驻波比', value: '≤ 2.0' },
        { name: '频段', value: '800-2700 MHz' }
      ]),
      operation(30, '包装', 'WC-PACK-01', '包装线', 5, 0.4, 5, [{ name: '装箱数量', value: '200 PCS/箱' }])
    ]
  },
  {
    id: 'rt_1006',
    bomId: 'bom_1006',
    code: 'RT-FLM200CN-01',
    name: '国网定制版试产工艺',
    version: 'V0.9',
    status: 'DRAFT',
    effectDate: '2027-01-05',
    owner: '沈砚',
    description: '国网加密模组试产工艺，等待安全芯片到料验证。',
    operations: [
      operation(10, 'SMT 贴片', 'WC-SMT-01', 'SMT 贴片一线', 55, 3.6, 15, [{ name: '回流温度', value: '245 ℃' }]),
      operation(20, '安全芯片烧录', 'WC-TEST-01', '老化测试间', 30, 1.5, 20, [{ name: '烧录工装', value: 'CN-SEC-01' }]),
      operation(30, '总装', 'WC-ASM-02', '总装二线', 20, 8.5, 5, [{ name: '扭矩', value: '0.6 N·m' }]),
      operation(40, '包装', 'WC-PACK-01', '包装线', 15, 1.8, 5, [{ name: '装箱数量', value: '12 台/箱' }])
    ]
  },
  {
    id: 'rt_1007',
    bomId: 'bom_1007',
    code: 'RT-PWR12-01',
    name: '12V 电源模块工艺路线',
    version: 'V2.3',
    status: 'RELEASED',
    effectDate: '2026-10-09',
    owner: '陈嘉禾',
    description: '外协波峰焊与老化，老化时长按 ECN-2026-0029 调整为 12 小时。',
    operations: [
      operation(10, '插件与波峰焊', 'WC-WAVE-01', '波峰焊线', 30, 2.6, 10, [
        { name: '锡炉温度', value: '260 ℃' },
        { name: '链速', value: '0.9 m/min' }
      ]),
      operation(20, '老化', 'WC-TEST-01', '老化测试间', 20, 720, 20, [
        { name: '老化时长', value: '12 h' },
        { name: '负载', value: '满载' }
      ]),
      operation(30, '包装', 'WC-PACK-01', '包装线', 10, 0.9, 5, [{ name: '装箱数量', value: '100 PCS/箱' }])
    ]
  },
  {
    id: 'rt_1008',
    bomId: 'bom_1008',
    code: 'RT-HUB8-01',
    name: 'FLM-HUB8 集中器工艺路线',
    version: 'V1.2',
    status: 'RELEASED',
    effectDate: '2026-06-20',
    owner: '周岚',
    description: '主板贴片、整机装配、双上行测试与包装。',
    operations: [
      operation(10, '主板贴片', 'WC-SMT-01', 'SMT 贴片一线', 50, 4.0, 15, [{ name: '回流温度', value: '245 ℃' }]),
      operation(20, '整机装配', 'WC-ASM-02', '总装二线', 25, 11.0, 10, [{ name: '扭矩', value: '0.8 N·m' }]),
      operation(30, '双上行测试', 'WC-TEST-01', '老化测试间', 30, 60, 15, [{ name: '测试项', value: '以太网 / 4G 切换' }]),
      operation(40, '包装', 'WC-PACK-01', '包装线', 10, 2.0, 5, [{ name: '装箱数量', value: '6 台/箱' }])
    ]
  }
]

export const MOM_ECNS = [
  ecn({
    id: 'ecn_3001',
    ecnNo: 'ECN-2026-0034',
    bomId: 'bom_1002',
    bomNo: 'BOM-2026-0002',
    bomName: '智能水表基表 FLM-100',
    type: 'ROUTING',
    title: '波峰焊预热温度与链速参数优化',
    reason: '近三批焊接虚焊率 0.8%，工艺验证将预热温度由 105℃ 提升至 120℃、链速下调至 0.9m/min。',
    applicant: '周岚',
    createdAt: '2026-12-17T09:20:00',
    effectDate: '2026-12-22',
    status: 'PENDING',
    approver: '赵工',
    impactLines: 1
  }),
  ecn({
    id: 'ecn_3002',
    ecnNo: 'ECN-2026-0033',
    bomId: 'bom_1003',
    bomNo: 'BOM-2026-0003',
    bomName: '边缘网关 FLM-GW500 总成',
    title: '边缘网关新增 4G 备用模块',
    reason: '客户要求双 4G 冗余，新增备用模块并调整结构件开孔。',
    applicant: '沈砚',
    createdAt: '2026-12-16T14:05:00',
    effectDate: '2026-12-25',
    status: 'DRAFT',
    impactLines: 3
  }),
  ecn({
    id: 'ecn_3003',
    ecnNo: 'ECN-2026-0032',
    bomId: 'bom_1001',
    bomNo: 'BOM-2026-0001',
    bomName: '智能计量终端 FLM-200 总成',
    title: '主控芯片替代料导入与用量调整',
    reason: '主控 MCU 交期由 16 周延长至 28 周，导入国产替代料 IC-MCU-32G，单机用量由 2 调整为 2（含损耗 0.5%）。',
    applicant: '沈砚',
    createdAt: '2026-12-15T10:42:00',
    effectDate: '2026-12-20',
    status: 'PENDING',
    approver: '赵工',
    impactLines: 3
  }),
  ecn({
    id: 'ecn_3004',
    ecnNo: 'ECN-2026-0031',
    bomId: 'bom_1001',
    bomNo: 'BOM-2026-0001',
    bomName: '智能计量终端 FLM-200 总成',
    title: '传感芯体双源认证与密封圈加厚',
    reason: '二供 SEN-CORE-05A 通过可靠性验证，密封圈由 1.5mm 加厚至 2.0mm 提升防护等级。',
    applicant: '沈砚',
    createdAt: '2026-10-24T09:12:00',
    effectDate: '2026-11-01',
    status: 'APPROVED',
    approver: '赵工',
    decidedAt: '2026-10-28T16:30:00',
    comment: '已完成小批验证，同意发布 V3.2。',
    impactLines: 4
  }),
  ecn({
    id: 'ecn_3005',
    ecnNo: 'ECN-2026-0030',
    bomId: 'bom_1004',
    bomNo: 'BOM-2025-0118',
    bomName: '无线数传终端 FLM-DTU30',
    title: '外壳由 ABS 改为 PC 阻燃',
    reason: '客户提出户外场景阻燃要求，评估材料切换。',
    applicant: '周岚',
    createdAt: '2026-10-11T11:26:00',
    effectDate: '2026-11-15',
    status: 'REJECTED',
    approver: '赵工',
    decidedAt: '2026-10-14T15:10:00',
    comment: '该型号已停产，单套成本上升 8%，不导入。',
    impactLines: 1
  }),
  ecn({
    id: 'ecn_3006',
    ecnNo: 'ECN-2026-0029',
    bomId: 'bom_1007',
    bomNo: 'BOM-2026-0007',
    bomName: '12V 电源模块 SA-PWR12',
    type: 'ROUTING',
    title: '电源模块老化时间由 24h 调整为 12h',
    reason: '连续 6 批老化数据稳定，缩短老化时长以释放测试产能。',
    applicant: '陈嘉禾',
    createdAt: '2026-09-28T10:00:00',
    effectDate: '2026-10-09',
    status: 'APPROVED',
    approver: '赵工',
    decidedAt: '2026-10-02T09:40:00',
    comment: '同意试运行三个月，质量跟踪。',
    impactLines: 1
  }),
  ecn({
    id: 'ecn_3007',
    ecnNo: 'ECN-2026-0028',
    bomId: 'bom_1005',
    bomNo: 'BOM-2026-0005',
    bomName: '4G 天线组件 SA-ANT4G',
    title: '天线馈线由 1.5m 调整为 1m',
    reason: '总装线束过长导致理线困难，缩短馈线长度并同步更新包装。',
    applicant: '陈嘉禾',
    createdAt: '2026-03-02T14:20:00',
    effectDate: '2026-03-16',
    status: 'APPROVED',
    approver: '赵工',
    decidedAt: '2026-03-06T11:05:00',
    comment: '同意，通知外协同步切换。',
    impactLines: 1
  })
]

export const MOM_MPS = [
  { id: 'mps_4001', mpsNo: 'MPS-2026-1201', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', unit: '台', period: '2026-12', demandDate: '2026-12-22', quantity: 1200, status: 'CONFIRMED', priority: 'HIGH', planner: '林清', remark: '国网江苏一批次' },
  { id: 'mps_4002', mpsNo: 'MPS-2026-1202', materialCode: 'FG-FLM-100', materialName: '智能水表基表 FLM-100', unit: '台', period: '2026-12', demandDate: '2026-12-23', quantity: 2400, status: 'CONFIRMED', priority: 'HIGH', planner: '林清', remark: '水务集团框架订单' },
  { id: 'mps_4003', mpsNo: 'MPS-2026-1203', materialCode: 'FG-GW-500', materialName: '边缘网关 FLM-GW500', unit: '台', period: '2026-12', demandDate: '2026-12-26', quantity: 320, status: 'DRAFT', priority: 'MEDIUM', planner: '周岚', remark: '试产订单，待 BOM 发布' },
  { id: 'mps_4004', mpsNo: 'MPS-2026-1204', materialCode: 'SA-ANT-4G', materialName: '4G 天线组件', unit: 'PCS', period: '2026-12', demandDate: '2026-12-24', quantity: 5000, status: 'CONFIRMED', priority: 'MEDIUM', planner: '周岚', remark: '外协直送总装' },
  { id: 'mps_4005', mpsNo: 'MPS-2026-1205', materialCode: 'SA-PWR-12V', materialName: '12V 电源模块', unit: 'PCS', period: '2026-12', demandDate: '2026-12-28', quantity: 3600, status: 'DRAFT', priority: 'LOW', planner: '陈嘉禾', remark: '安全库存补充' },
  { id: 'mps_4006', mpsNo: 'MPS-2027-0101', materialCode: 'FG-FLM200-CN', materialName: '国网定制版终端', unit: '台', period: '2027-01', demandDate: '2027-01-06', quantity: 800, status: 'DRAFT', priority: 'HIGH', planner: '林清', remark: '国网 2026 规范首批' },
  { id: 'mps_4007', mpsNo: 'MPS-2027-0102', materialCode: 'FG-HUB-8', materialName: '采集集中器 FLM-HUB8', unit: '台', period: '2027-01', demandDate: '2027-01-09', quantity: 260, status: 'CONFIRMED', priority: 'MEDIUM', planner: '陈嘉禾', remark: '台区改造项目' },
  { id: 'mps_4008', mpsNo: 'MPS-2026-1206', materialCode: 'FG-DTU-30', materialName: '无线数传终端 FLM-DTU30', unit: '台', period: '2026-12', demandDate: '2026-12-20', quantity: 600, status: 'CLOSED', priority: 'LOW', planner: '周岚', remark: '停产前尾单已完工' },
  { id: 'mps_4009', mpsNo: 'MPS-2027-0103', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', unit: '台', period: '2027-01', demandDate: '2027-01-12', quantity: 1500, status: 'DRAFT', priority: 'HIGH', planner: '林清', remark: '南网一批次预测' }
]

// MRP 物料基础数据：毛需求按计划订单折算，运算参数只影响库存与批量策略
export const MOM_MRP_MATERIALS = [
  { materialCode: 'IC-MCU-32F', materialName: '主控 MCU', unit: 'PCS', grossRequirement: 2600, onHand: 800, scheduledReceipts: 400, safetyStock: 600, leadTimeDays: 28, orderType: 'BUY', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'SEN-CORE-05', materialName: '传感芯体', unit: 'PCS', grossRequirement: 3900, onHand: 1200, scheduledReceipts: 0, safetyStock: 800, leadTimeDays: 21, orderType: 'BUY', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'PCB-4L-200', materialName: '四层板', unit: 'PCS', grossRequirement: 1300, onHand: 600, scheduledReceipts: 300, safetyStock: 200, leadTimeDays: 14, orderType: 'BUY', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'CAP-100U', materialName: '钽电容', unit: 'PCS', grossRequirement: 15600, onHand: 8200, scheduledReceipts: 3000, safetyStock: 1200, leadTimeDays: 10, orderType: 'BUY', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'HSG-ABS-200', materialName: '外壳组件', unit: 'SET', grossRequirement: 1300, onHand: 500, scheduledReceipts: 200, safetyStock: 150, leadTimeDays: 5, orderType: 'MAKE', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', unit: 'PCS', grossRequirement: 1300, onHand: 320, scheduledReceipts: 500, safetyStock: 100, leadTimeDays: 3, orderType: 'MAKE', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'CBL-PWR', materialName: '电源线', unit: 'PCS', grossRequirement: 1300, onHand: 900, scheduledReceipts: 0, safetyStock: 200, leadTimeDays: 7, orderType: 'BUY', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'LBL-NAME', materialName: '铭牌', unit: 'PCS', grossRequirement: 1300, onHand: 1500, scheduledReceipts: 0, safetyStock: 100, leadTimeDays: 5, orderType: 'BUY', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'SEAL-RING', materialName: '密封圈', unit: 'PCS', grossRequirement: 3900, onHand: 2100, scheduledReceipts: 0, safetyStock: 500, leadTimeDays: 12, orderType: 'BUY', source: 'MPS-2026-1201 / BOM-2026-0001' },
  { materialCode: 'SCR-M3', materialName: '螺钉', unit: 'PCS', grossRequirement: 10400, onHand: 12000, scheduledReceipts: 0, safetyStock: 1000, leadTimeDays: 6, orderType: 'BUY', source: 'MPS-2026-1201 / BOM-2026-0001' }
]

export const MOM_MRP_DEFAULT_PARAMS = {
  demandDate: '2026-12-22',
  horizonDays: 30,
  lotPolicy: 'LOT_FOR_LOT',
  includeInventory: true,
  safetyStockMode: 'MATERIAL',
  planScope: 'CONFIRMED_MPS'
}

export const MOM_CAPACITY = {
  weeks: [
    { key: '2026-W51', label: 'W51', range: '12/14-12/20' },
    { key: '2026-W52', label: 'W52', range: '12/21-12/27' },
    { key: '2026-W01', label: 'W01', range: '12/28-01/03' },
    { key: '2026-W02', label: 'W02', range: '01/04-01/10' },
    { key: '2026-W03', label: 'W03', range: '01/11-01/17' },
    { key: '2026-W04', label: 'W04', range: '01/18-01/24' }
  ],
  rows: [
    { workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', capacityHours: 160, loads: [148, 166, 158, 132, 120, 138] },
    { workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线', capacityHours: 120, loads: [96, 112, 104, 88, 92, 76] },
    { workCenterCode: 'WC-ASM-02', workCenterName: '总装二线', capacityHours: 160, loads: [172, 186, 168, 154, 142, 150] },
    { workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间', capacityHours: 240, loads: [210, 228, 196, 180, 168, 150] },
    { workCenterCode: 'WC-PACK-01', workCenterName: '包装线', capacityHours: 160, loads: [120, 136, 128, 112, 104, 96] },
    { workCenterCode: 'WC-CNC-01', workCenterName: '精密加工中心', capacityHours: 96, loads: [88, 96, 110, 102, 94, 84] }
  ]
}

export const MOM_APS = {
  from: '2026-12-14',
  to: '2026-12-27',
  version: 'APS-2026.12.18-A',
  updatedAt: '2026-12-18T07:30:00',
  rows: [
    {
      workCenterCode: 'WC-SMT-01',
      workCenterName: 'SMT 贴片一线',
      tasks: [
        { id: 'aps_01', orderNo: 'WO-2026-1181', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', qty: 600, unit: 'PCS', start: '2026-12-14', end: '2026-12-15', status: 'RELEASED', priority: 'HIGH' },
        { id: 'aps_02', orderNo: 'WO-2026-1182', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', qty: 700, unit: 'PCS', start: '2026-12-16', end: '2026-12-17', status: 'IN_PROGRESS', priority: 'HIGH' },
        { id: 'aps_03', orderNo: 'WO-2026-1185', materialCode: 'GW-MAIN-500', materialName: '网关主板', qty: 320, unit: 'PCS', start: '2026-12-18', end: '2026-12-19', status: 'PLANNED', priority: 'MEDIUM' },
        { id: 'aps_04', orderNo: 'WO-2026-1190', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', qty: 800, unit: 'PCS', start: '2026-12-21', end: '2026-12-22', status: 'PLANNED', priority: 'HIGH' },
        { id: 'aps_05', orderNo: 'WO-2026-1194', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', qty: 900, unit: 'PCS', start: '2026-12-26', end: '2026-12-27', status: 'PLANNED', priority: 'MEDIUM' }
      ]
    },
    {
      workCenterCode: 'WC-WAVE-01',
      workCenterName: '波峰焊线',
      tasks: [
        { id: 'aps_06', orderNo: 'WO-2026-1179', materialCode: 'SA-PWR-12V', materialName: '12V 电源模块', qty: 2400, unit: 'PCS', start: '2026-12-14', end: '2026-12-16', status: 'IN_PROGRESS', priority: 'MEDIUM' },
        { id: 'aps_07', orderNo: 'WO-2026-1183', materialCode: 'FL-WPCB-01', materialName: '无磁采样板', qty: 2400, unit: 'PCS', start: '2026-12-18', end: '2026-12-19', status: 'PLANNED', priority: 'HIGH' },
        { id: 'aps_08', orderNo: 'WO-2026-1187', materialCode: 'SA-PWR-12V', materialName: '12V 电源模块', qty: 3600, unit: 'PCS', start: '2026-12-20', end: '2026-12-22', status: 'PLANNED', priority: 'LOW' }
      ]
    },
    {
      workCenterCode: 'WC-ASM-02',
      workCenterName: '总装二线',
      tasks: [
        { id: 'aps_09', orderNo: 'WO-2026-1180', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', qty: 400, unit: '台', start: '2026-12-15', end: '2026-12-17', status: 'IN_PROGRESS', priority: 'HIGH' },
        { id: 'aps_10', orderNo: 'WO-2026-1186', materialCode: 'SA-ANT-4G', materialName: '4G 天线组件', qty: 5000, unit: 'PCS', start: '2026-12-19', end: '2026-12-21', status: 'PLANNED', priority: 'MEDIUM' },
        { id: 'aps_11', orderNo: 'WO-2026-1191', materialCode: 'FG-FLM-100', materialName: '智能水表基表 FLM-100', qty: 1200, unit: '台', start: '2026-12-23', end: '2026-12-25', status: 'PLANNED', priority: 'HIGH' }
      ]
    },
    {
      workCenterCode: 'WC-TEST-01',
      workCenterName: '老化测试间',
      tasks: [
        { id: 'aps_12', orderNo: 'WO-2026-1184', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', qty: 400, unit: '台', start: '2026-12-14', end: '2026-12-20', status: 'RELEASED', priority: 'HIGH' },
        { id: 'aps_13', orderNo: 'WO-2026-1188', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', qty: 700, unit: 'PCS', start: '2026-12-21', end: '2026-12-26', status: 'PLANNED', priority: 'MEDIUM' }
      ]
    },
    {
      workCenterCode: 'WC-PACK-01',
      workCenterName: '包装线',
      tasks: [
        { id: 'aps_14', orderNo: 'WO-2026-1189', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', qty: 400, unit: '台', start: '2026-12-17', end: '2026-12-18', status: 'PLANNED', priority: 'HIGH' },
        { id: 'aps_15', orderNo: 'WO-2026-1192', materialCode: 'FG-FLM-100', materialName: '智能水表基表 FLM-100', qty: 1200, unit: '台', start: '2026-12-22', end: '2026-12-23', status: 'PLANNED', priority: 'HIGH' },
        { id: 'aps_16', orderNo: 'WO-2026-1193', materialCode: 'FG-HUB-8', materialName: '采集集中器 FLM-HUB8', qty: 260, unit: '台', start: '2026-12-25', end: '2026-12-26', status: 'PLANNED', priority: 'MEDIUM' }
      ]
    }
  ]
}

export const MOM_WORK_ORDERS = [
  { id: 'wo_6001', orderNo: 'WO-2026-1181', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', qty: 600, unit: 'PCS', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', planStart: '2026-12-14', planEnd: '2026-12-15', status: 'RELEASED', sourceMpsNo: 'MPS-2026-1201', releasedAt: '2026-12-12T10:20:00', releasedBy: '林清' },
  { id: 'wo_6002', orderNo: 'WO-2026-1182', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', qty: 700, unit: 'PCS', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', planStart: '2026-12-16', planEnd: '2026-12-17', status: 'IN_PROGRESS', sourceMpsNo: 'MPS-2026-1201', releasedAt: '2026-12-12T10:22:00', releasedBy: '林清' },
  { id: 'wo_6003', orderNo: 'WO-2026-1183', materialCode: 'FL-WPCB-01', materialName: '无磁采样板', qty: 2400, unit: 'PCS', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线', planStart: '2026-12-18', planEnd: '2026-12-19', status: 'PLANNED', sourceMpsNo: 'MPS-2026-1202', releasedAt: '', releasedBy: '' },
  { id: 'wo_6004', orderNo: 'WO-2026-1184', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', qty: 400, unit: '台', workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间', planStart: '2026-12-14', planEnd: '2026-12-20', status: 'RELEASED', sourceMpsNo: 'MPS-2026-1201', releasedAt: '2026-12-11T16:40:00', releasedBy: '林清' },
  { id: 'wo_6005', orderNo: 'WO-2026-1185', materialCode: 'GW-MAIN-500', materialName: '网关主板', qty: 320, unit: 'PCS', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', planStart: '2026-12-18', planEnd: '2026-12-19', status: 'PLANNED', sourceMpsNo: 'MPS-2026-1203', releasedAt: '', releasedBy: '' },
  { id: 'wo_6006', orderNo: 'WO-2026-1186', materialCode: 'SA-ANT-4G', materialName: '4G 天线组件', qty: 5000, unit: 'PCS', workCenterCode: 'WC-ASM-02', workCenterName: '总装二线', planStart: '2026-12-19', planEnd: '2026-12-21', status: 'PLANNED', sourceMpsNo: 'MPS-2026-1204', releasedAt: '', releasedBy: '' },
  { id: 'wo_6007', orderNo: 'WO-2026-1187', materialCode: 'SA-PWR-12V', materialName: '12V 电源模块', qty: 3600, unit: 'PCS', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线', planStart: '2026-12-20', planEnd: '2026-12-22', status: 'PLANNED', sourceMpsNo: 'MPS-2026-1205', releasedAt: '', releasedBy: '' },
  { id: 'wo_6008', orderNo: 'WO-2026-1188', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', qty: 700, unit: 'PCS', workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间', planStart: '2026-12-21', planEnd: '2026-12-26', status: 'PLANNED', sourceMpsNo: 'MPS-2026-1201', releasedAt: '', releasedBy: '' },
  { id: 'wo_6009', orderNo: 'WO-2026-1189', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', qty: 400, unit: '台', workCenterCode: 'WC-PACK-01', workCenterName: '包装线', planStart: '2026-12-17', planEnd: '2026-12-18', status: 'PLANNED', sourceMpsNo: 'MPS-2026-1201', releasedAt: '', releasedBy: '' },
  { id: 'wo_6010', orderNo: 'WO-2026-1178', materialCode: 'FG-DTU-30', materialName: '无线数传终端 FLM-DTU30', qty: 600, unit: '台', workCenterCode: 'WC-PACK-01', workCenterName: '包装线', planStart: '2026-12-08', planEnd: '2026-12-10', status: 'DONE', sourceMpsNo: 'MPS-2026-1206', releasedAt: '2026-12-05T09:10:00', releasedBy: '周岚' }
]

// ---------------------------------------------------------------- 车间执行
export const MOM_EXECUTION_DISPATCHES = [
  {
    id: 'disp_7001', orderNo: 'WO-2026-1182', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA',
    operationSeq: '10', operationName: 'SMT 贴片', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线',
    planQty: 700, reportedGood: 520, reportedDefect: 8, planStart: '2026-12-16', planEnd: '2026-12-17',
    team: 'A-01', teamName: 'SMT 早班一组', operator: '王海', shift: 'A', priority: 'HIGH',
    status: 'IN_PROGRESS', barcodePrefix: 'FL26PCBA', lastReportAt: '2026-12-18T09:42:00'
  },
  {
    id: 'disp_7002', orderNo: 'WO-2026-1183', materialCode: 'FL-WPCB-01', materialName: '无磁采样板',
    operationSeq: '20', operationName: '波峰焊', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线',
    planQty: 2400, reportedGood: 0, reportedDefect: 0, planStart: '2026-12-18', planEnd: '2026-12-19',
    team: '', teamName: '', operator: '', shift: 'B', priority: 'HIGH',
    status: 'PENDING', barcodePrefix: 'FL26WPCB', lastReportAt: ''
  },
  {
    id: 'disp_7003', orderNo: 'WO-2026-1185', materialCode: 'GW-MAIN-500', materialName: '网关主板',
    operationSeq: '10', operationName: '主板贴片', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线',
    planQty: 320, reportedGood: 0, reportedDefect: 0, planStart: '2026-12-18', planEnd: '2026-12-19',
    team: '', teamName: '', operator: '', shift: 'A', priority: 'MEDIUM',
    status: 'PENDING', barcodePrefix: 'FL26GW', lastReportAt: ''
  },
  {
    id: 'disp_7004', orderNo: 'WO-2026-1184', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200',
    operationSeq: '40', operationName: '老化测试', workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间',
    planQty: 400, reportedGood: 260, reportedDefect: 2, planStart: '2026-12-14', planEnd: '2026-12-20',
    team: 'C-01', teamName: '测试夜班一组', operator: '赵鹏', shift: 'C', priority: 'HIGH',
    status: 'IN_PROGRESS', barcodePrefix: 'FL26FLM2', lastReportAt: '2026-12-18T08:20:00'
  },
  {
    id: 'disp_7005', orderNo: 'WO-2026-1186', materialCode: 'SA-ANT-4G', materialName: '4G 天线组件',
    operationSeq: '10', operationName: '振子焊接', workCenterCode: 'WC-ASM-02', workCenterName: '总装二线',
    planQty: 5000, reportedGood: 1800, reportedDefect: 25, planStart: '2026-12-19', planEnd: '2026-12-21',
    team: 'B-02', teamName: '总装中班二组', operator: '周敏', shift: 'B', priority: 'MEDIUM',
    status: 'IN_PROGRESS', barcodePrefix: 'FL26ANT', lastReportAt: '2026-12-18T09:10:00'
  },
  {
    id: 'disp_7006', orderNo: 'WO-2026-1189', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200',
    operationSeq: '50', operationName: '包装', workCenterCode: 'WC-PACK-01', workCenterName: '包装线',
    planQty: 400, reportedGood: 0, reportedDefect: 0, planStart: '2026-12-17', planEnd: '2026-12-18',
    team: 'C-02', teamName: '包装夜班二组', operator: '郑霞', shift: 'C', priority: 'HIGH',
    status: 'DISPATCHED', barcodePrefix: 'FL26PACK', lastReportAt: ''
  },
  {
    id: 'disp_7007', orderNo: 'WO-2026-1181', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA',
    operationSeq: '10', operationName: 'SMT 贴片', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线',
    planQty: 600, reportedGood: 600, reportedDefect: 3, planStart: '2026-12-14', planEnd: '2026-12-15',
    team: 'A-01', teamName: 'SMT 早班一组', operator: '王海', shift: 'A', priority: 'HIGH',
    status: 'DONE', barcodePrefix: 'FL26PCBA', lastReportAt: '2026-12-15T17:10:00'
  },
  {
    id: 'disp_7008', orderNo: 'WO-2026-1187', materialCode: 'SA-PWR-12V', materialName: '12V 电源模块',
    operationSeq: '10', operationName: '插件与波峰焊', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线',
    planQty: 3600, reportedGood: 1200, reportedDefect: 18, planStart: '2026-12-20', planEnd: '2026-12-22',
    team: 'B-01', teamName: '焊接中班一组', operator: '李芸', shift: 'B', priority: 'LOW',
    status: 'IN_PROGRESS', barcodePrefix: 'FL26PWR', lastReportAt: '2026-12-18T09:35:00'
  }
]

export const MOM_EXECUTION_REPORTS = [
  { id: 'rep_7101', reportNo: 'RPT-20261218-01', dispatchId: 'disp_7001', orderNo: 'WO-2026-1182', materialName: '主控板 PCBA', operationName: 'SMT 贴片', workCenterName: 'SMT 贴片一线', operator: '王海', shift: 'A', goodQty: 520, defectQty: 8, workHours: 62.5, defectReason: 'SOLDER', reportedAt: '2026-12-18T09:42:00' },
  { id: 'rep_7102', reportNo: 'RPT-20261218-02', dispatchId: 'disp_7004', orderNo: 'WO-2026-1184', materialName: '智能计量终端 FLM-200', operationName: '老化测试', workCenterName: '老化测试间', operator: '赵鹏', shift: 'C', goodQty: 260, defectQty: 2, workHours: 40, defectReason: 'FUNCTION', reportedAt: '2026-12-18T08:20:00' },
  { id: 'rep_7103', reportNo: 'RPT-20261218-03', dispatchId: 'disp_7005', orderNo: 'WO-2026-1186', materialName: '4G 天线组件', operationName: '振子焊接', workCenterName: '总装二线', operator: '周敏', shift: 'B', goodQty: 1800, defectQty: 25, workHours: 58, defectReason: 'SOLDER', reportedAt: '2026-12-18T09:10:00' },
  { id: 'rep_7104', reportNo: 'RPT-20261218-04', dispatchId: 'disp_7008', orderNo: 'WO-2026-1187', materialName: '12V 电源模块', operationName: '插件与波峰焊', workCenterName: '波峰焊线', operator: '李芸', shift: 'B', goodQty: 1200, defectQty: 18, workHours: 66, defectReason: 'DIMENSION', reportedAt: '2026-12-18T09:35:00' },
  { id: 'rep_7105', reportNo: 'RPT-20261215-06', dispatchId: 'disp_7007', orderNo: 'WO-2026-1181', materialName: '主控板 PCBA', operationName: 'SMT 贴片', workCenterName: 'SMT 贴片一线', operator: '王海', shift: 'A', goodQty: 600, defectQty: 3, workHours: 48, defectReason: 'SOLDER', reportedAt: '2026-12-15T17:10:00' },
  { id: 'rep_7106', reportNo: 'RPT-20261217-09', dispatchId: 'disp_7001', orderNo: 'WO-2026-1182', materialName: '主控板 PCBA', operationName: 'SMT 贴片', workCenterName: 'SMT 贴片一线', operator: '王海', shift: 'A', goodQty: 180, defectQty: 2, workHours: 21, defectReason: 'SOLDER', reportedAt: '2026-12-17T16:05:00' }
]

export const MOM_BARCODES = [
  { id: 'bc_7201', barcode: 'FL26PCBA-1182-0001', orderNo: 'WO-2026-1182', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', batchNo: 'FL26PCBA-1182', qty: 50, unit: 'PCS', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', status: 'IN_PROCESS', printedAt: '2026-12-18T07:50:00', operator: '王海' },
  { id: 'bc_7202', barcode: 'FL26PCBA-1182-0002', orderNo: 'WO-2026-1182', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', batchNo: 'FL26PCBA-1182', qty: 50, unit: 'PCS', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', status: 'IN_PROCESS', printedAt: '2026-12-18T07:51:00', operator: '王海' },
  { id: 'bc_7203', barcode: 'FL26FLM2-1184-0001', orderNo: 'WO-2026-1184', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', batchNo: 'FG-20261215-02', qty: 20, unit: '台', workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间', status: 'FINISHED', printedAt: '2026-12-15T10:05:00', operator: '赵鹏' },
  { id: 'bc_7204', barcode: 'FL26ANT-1186-0001', orderNo: 'WO-2026-1186', materialCode: 'SA-ANT-4G', materialName: '4G 天线组件', batchNo: 'FL26ANT-1186', qty: 200, unit: 'PCS', workCenterCode: 'WC-ASM-02', workCenterName: '总装二线', status: 'IN_PROCESS', printedAt: '2026-12-18T08:12:00', operator: '周敏' },
  { id: 'bc_7205', barcode: 'FL26PWR-1187-0001', orderNo: 'WO-2026-1187', materialCode: 'SA-PWR-12V', materialName: '12V 电源模块', batchNo: 'FL26PWR-1187', qty: 100, unit: 'PCS', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线', status: 'IN_PROCESS', printedAt: '2026-12-18T07:20:00', operator: '李芸' },
  { id: 'bc_7206', barcode: 'FL26PACK-1189-0001', orderNo: 'WO-2026-1189', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', batchNo: 'FG-20261215-02', qty: 12, unit: '台', workCenterCode: 'WC-PACK-01', workCenterName: '包装线', status: 'CREATED', printedAt: '2026-12-18T09:00:00', operator: '郑霞' },
  { id: 'bc_7207', barcode: 'FL26ANT-1186-0002', orderNo: 'WO-2026-1186', materialCode: 'SA-ANT-4G', materialName: '4G 天线组件', batchNo: 'FL26ANT-1186', qty: 200, unit: 'PCS', workCenterCode: 'WC-ASM-02', workCenterName: '总装二线', status: 'HOLD', printedAt: '2026-12-18T08:40:00', operator: '周敏' },
  { id: 'bc_7208', barcode: 'FL26PCBA-1181-0003', orderNo: 'WO-2026-1181', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', batchNo: 'FL26PCBA-1181', qty: 60, unit: 'PCS', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', status: 'FINISHED', printedAt: '2026-12-14T08:30:00', operator: '王海' }
]

export const MOM_WIP = [
  { id: 'wip_7301', orderNo: 'WO-2026-1182', materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', operationName: 'SMT 贴片', inputQty: 700, goodQty: 520, defectQty: 8, progress: 0.74, status: 'IN_PROGRESS', wipAgeHours: 18, planEnd: '2026-12-17' },
  { id: 'wip_7302', orderNo: 'WO-2026-1184', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间', operationName: '老化测试', inputQty: 400, goodQty: 260, defectQty: 2, progress: 0.65, status: 'IN_PROGRESS', wipAgeHours: 42, planEnd: '2026-12-20' },
  { id: 'wip_7303', orderNo: 'WO-2026-1186', materialCode: 'SA-ANT-4G', materialName: '4G 天线组件', workCenterCode: 'WC-ASM-02', workCenterName: '总装二线', operationName: '振子焊接', inputQty: 5000, goodQty: 1800, defectQty: 25, progress: 0.36, status: 'IN_PROGRESS', wipAgeHours: 26, planEnd: '2026-12-21' },
  { id: 'wip_7304', orderNo: 'WO-2026-1187', materialCode: 'SA-PWR-12V', materialName: '12V 电源模块', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线', operationName: '插件与波峰焊', inputQty: 3600, goodQty: 1200, defectQty: 18, progress: 0.33, status: 'IN_PROGRESS', wipAgeHours: 12, planEnd: '2026-12-22' },
  { id: 'wip_7305', orderNo: 'WO-2026-1189', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', workCenterCode: 'WC-PACK-01', workCenterName: '包装线', operationName: '包装', inputQty: 400, goodQty: 0, defectQty: 0, progress: 0, status: 'DISPATCHED', wipAgeHours: 4, planEnd: '2026-12-18' },
  { id: 'wip_7306', orderNo: 'WO-2026-1183', materialCode: 'FL-WPCB-01', materialName: '无磁采样板', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线', operationName: '波峰焊', inputQty: 2400, goodQty: 0, defectQty: 0, progress: 0, status: 'PENDING', wipAgeHours: 2, planEnd: '2026-12-19' },
  { id: 'wip_7307', orderNo: 'WO-2026-1185', materialCode: 'GW-MAIN-500', materialName: '网关主板', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', operationName: '主板贴片', inputQty: 320, goodQty: 0, defectQty: 0, progress: 0, status: 'PENDING', wipAgeHours: 1, planEnd: '2026-12-19' }
]

export const MOM_ANDONS = [
  {
    id: 'andon_8001', andonNo: 'ANDON-20261218-01', type: 'EQUIPMENT', level: 'HIGH',
    workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', equipmentCode: 'EQ-SMT-01',
    equipmentName: '高速贴片机', orderNo: 'WO-2026-1182',
    description: '贴片机 3 号吸嘴连续抛料，抛料率 3.2%，已暂停该贴片头',
    status: 'OPEN', raisedBy: '王海', raisedAt: '2026-12-18T08:12:00',
    ackBy: '', ackAt: '', resolvedBy: '', resolvedAt: '', resolution: '', responseMinutes: null
  },
  {
    id: 'andon_8002', andonNo: 'ANDON-20261218-02', type: 'MATERIAL', level: 'HIGH',
    workCenterCode: 'WC-ASM-02', workCenterName: '总装二线', equipmentCode: 'EQ-ASM-02',
    equipmentName: '自动锁螺丝机', orderNo: 'WO-2026-1186',
    description: '4G 天线振子来料短缺 800 PCS，预计 11:00 到料，请求调拨',
    status: 'ACK', raisedBy: '周敏', raisedAt: '2026-12-18T08:40:00',
    ackBy: '李芸', ackAt: '2026-12-18T08:46:00', resolvedBy: '', resolvedAt: '', resolution: '', responseMinutes: 6
  },
  {
    id: 'andon_8003', andonNo: 'ANDON-20261218-03', type: 'QUALITY', level: 'MEDIUM',
    workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线', equipmentCode: 'EQ-WAVE-01',
    equipmentName: '波峰焊炉', orderNo: 'WO-2026-1187',
    description: '连续 5 块出现虚焊，疑似预热温度偏低，申请工艺确认',
    status: 'ACK', raisedBy: '李芸', raisedAt: '2026-12-18T09:02:00',
    ackBy: '沈砚', ackAt: '2026-12-18T09:08:00', resolvedBy: '', resolvedAt: '', resolution: '', responseMinutes: 6
  },
  {
    id: 'andon_8004', andonNo: 'ANDON-20261217-06', type: 'PROCESS', level: 'LOW',
    workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间', equipmentCode: 'EQ-TEST-01',
    equipmentName: '老化测试柜', orderNo: 'WO-2026-1184',
    description: '老化架 2 号位温度偏差 ±3℃，影响计量误差判定',
    status: 'CLOSED', raisedBy: '赵鹏', raisedAt: '2026-12-17T14:10:00',
    ackBy: '张工', ackAt: '2026-12-17T14:18:00', resolvedBy: '张工', resolvedAt: '2026-12-17T15:05:00',
    resolution: '更换 Pt100 温度传感器并重新校准，复测偏差 0.4℃', responseMinutes: 8
  },
  {
    id: 'andon_8005', andonNo: 'ANDON-20261218-04', type: 'SAFETY', level: 'MEDIUM',
    workCenterCode: 'WC-PACK-01', workCenterName: '包装线', equipmentCode: 'EQ-PACK-01',
    equipmentName: '自动封箱机', orderNo: 'WO-2026-1189',
    description: '封箱机防护门感应失灵，安全联锁未生效，已停止作业',
    status: 'OPEN', raisedBy: '郑霞', raisedAt: '2026-12-18T09:18:00',
    ackBy: '', ackAt: '', resolvedBy: '', resolvedAt: '', resolution: '', responseMinutes: null
  }
]

// ---------------------------------------------------------------- 质量管理
export const MOM_INSPECTIONS = [
  {
    id: 'insp_9001', inspectionNo: 'IQC-20261218-01', type: 'IQC',
    materialCode: 'IC-MCU-32F', materialName: '主控 MCU', batchNo: 'IN-20261216-01',
    supplier: '深圳芯源微电子', orderNo: '', workCenterCode: '', workCenterName: '来料检验区',
    lotSize: 5000, sampleSize: 80, aql: 0.65, acceptQty: 80, rejectQty: 0,
    status: 'PENDING', inspector: '陈嘉禾', createdAt: '2026-12-18T08:05:00',
    decidedAt: '', comment: '',
    items: [
      { id: 'itm_1', name: '外观与丝印', standard: '无氧化、丝印清晰', method: '目视', unit: '', measured: '80/80 合格', result: 'PASS' },
      { id: 'itm_2', name: '引脚共面性', standard: '≤ 0.10 mm', method: '投影仪', unit: 'mm', measured: '0.06', result: 'PASS' },
      { id: 'itm_3', name: '电性能', standard: '待机电流 ≤ 12 mA', method: '治具测试', unit: 'mA', measured: '10.8', result: 'PASS' }
    ]
  },
  {
    id: 'insp_9002', inspectionNo: 'IPQC-20261218-02', type: 'IPQC',
    materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', batchNo: 'FL26PCBA-1182',
    supplier: '', orderNo: 'WO-2026-1182', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线',
    lotSize: 700, sampleSize: 20, aql: 1.0, acceptQty: 20, rejectQty: 0,
    status: 'PASS', inspector: '陈嘉禾', createdAt: '2026-12-18T07:40:00',
    decidedAt: '2026-12-18T08:30:00', comment: '首件与巡检均满足要求，允许批量生产',
    items: [
      { id: 'itm_4', name: '焊点质量', standard: '无虚焊、连锡、少锡', method: 'AOI + 目视', unit: '', measured: '20/20 合格', result: 'PASS' },
      { id: 'itm_5', name: '元件贴装偏移', standard: '≤ 0.15 mm', method: 'AOI', unit: 'mm', measured: '0.08', result: 'PASS' },
      { id: 'itm_6', name: '首件功能', standard: '烧录与通讯正常', method: '治具测试', unit: '', measured: '通过', result: 'PASS' }
    ]
  },
  {
    id: 'insp_9003', inspectionNo: 'OQC-20261218-03', type: 'OQC',
    materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', batchNo: 'FG-20261215-02',
    supplier: '', orderNo: 'WO-2026-1184', workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间',
    lotSize: 400, sampleSize: 125, aql: 1.0, acceptQty: 123, rejectQty: 2,
    status: 'PENDING', inspector: '孙倩', createdAt: '2026-12-18T08:50:00',
    decidedAt: '', comment: '',
    items: [
      { id: 'itm_7', name: '计量精度', standard: '±0.5% 以内', method: '标准表比对', unit: '%', measured: '0.21', result: 'PASS' },
      { id: 'itm_8', name: '绝缘耐压', standard: '2 kV / 1 min 无击穿', method: '耐压仪', unit: 'kV', measured: '2.0', result: 'PASS' },
      { id: 'itm_9', name: '外观与标识', standard: '无划伤、铭牌信息完整', method: '目视', unit: '', measured: '2 台划伤', result: 'FAIL' }
    ]
  },
  {
    id: 'insp_9004', inspectionNo: 'IQC-20261215-04', type: 'IQC',
    materialCode: 'HSG-ABS-200', materialName: '外壳组件', batchNo: 'IN-20261215-03',
    supplier: '苏州精密注塑', orderNo: '', workCenterCode: '', workCenterName: '来料检验区',
    lotSize: 1200, sampleSize: 125, aql: 1.0, acceptQty: 120, rejectQty: 5,
    status: 'FAIL', inspector: '陈嘉禾', createdAt: '2026-12-15T10:20:00',
    decidedAt: '2026-12-15T14:10:00', comment: '尺寸与色差超差，判定不合格并转 NCR',
    items: [
      { id: 'itm_10', name: '外形尺寸', standard: '196.0 ± 0.2 mm', method: '卡尺', unit: 'mm', measured: '196.4', result: 'FAIL' },
      { id: 'itm_11', name: '阻燃等级', standard: 'UL94 V-0', method: '燃烧试验', unit: '', measured: 'V-0', result: 'PASS' },
      { id: 'itm_12', name: '色差', standard: 'ΔE ≤ 1.0', method: '色差仪', unit: 'ΔE', measured: '1.6', result: 'FAIL' }
    ]
  },
  {
    id: 'insp_9005', inspectionNo: 'IPQC-20261217-05', type: 'IPQC',
    materialCode: 'FG-FLM-100', materialName: '智能水表基表 FLM-100', batchNo: 'FL26WPCB-1183',
    supplier: '', orderNo: 'WO-2026-1183', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线',
    lotSize: 2400, sampleSize: 80, aql: 1.0, acceptQty: 80, rejectQty: 0,
    status: 'PASS', inspector: '孙倩', createdAt: '2026-12-17T15:30:00',
    decidedAt: '2026-12-17T16:20:00', comment: '密封与试压全部通过',
    items: [
      { id: 'itm_13', name: '密封试压', standard: '1.6 MPa / 3 min 无泄漏', method: '试压台', unit: 'MPa', measured: '1.6', result: 'PASS' },
      { id: 'itm_14', name: '采样精度', standard: '±2% 以内', method: '标准流量台', unit: '%', measured: '0.9', result: 'PASS' }
    ]
  },
  {
    id: 'insp_9006', inspectionNo: 'OQC-20261216-06', type: 'OQC',
    materialCode: 'SA-ANT-4G', materialName: '4G 天线组件', batchNo: 'FL26ANT-1186',
    supplier: '', orderNo: 'WO-2026-1186', workCenterCode: 'WC-ASM-02', workCenterName: '总装二线',
    lotSize: 5000, sampleSize: 200, aql: 1.5, acceptQty: 197, rejectQty: 3,
    status: 'CONCESSION', inspector: '孙倩', createdAt: '2026-12-16T13:10:00',
    decidedAt: '2026-12-16T15:40:00', comment: '外观轻微划伤，客户同意让步接收，返工抛光后出货',
    items: [
      { id: 'itm_15', name: '驻波比', standard: '≤ 2.0', method: '网络分析仪', unit: '', measured: '1.72', result: 'PASS' },
      { id: 'itm_16', name: '外观', standard: '无明显划伤', method: '目视', unit: '', measured: '3 PCS 轻微划伤', result: 'FAIL' }
    ]
  }
]

export const MOM_SAMPLING_PLANS = [
  { id: 'spl_1', level: 'II', lotRange: '501–1200', lotFrom: 501, lotTo: 1200, sampleSize: 80, aql: 1.0, accept: 2, reject: 3, appliesTo: 'IPQC 批量巡检' },
  { id: 'spl_2', level: 'II', lotRange: '1201–3200', lotFrom: 1201, lotTo: 3200, sampleSize: 125, aql: 1.0, accept: 3, reject: 4, appliesTo: 'IPQC / OQC' },
  { id: 'spl_3', level: 'II', lotRange: '3201–10000', lotFrom: 3201, lotTo: 10000, sampleSize: 200, aql: 1.0, accept: 5, reject: 6, appliesTo: 'OQC 批量出货' },
  { id: 'spl_4', level: 'I', lotRange: '281–500', lotFrom: 281, lotTo: 500, sampleSize: 13, aql: 2.5, accept: 1, reject: 2, appliesTo: '辅料来料' },
  { id: 'spl_5', level: 'III', lotRange: '91–150', lotFrom: 91, lotTo: 150, sampleSize: 32, aql: 0.65, accept: 0, reject: 1, appliesTo: '关键电子料 IQC' },
  { id: 'spl_6', level: 'S-1', lotRange: '801–3200', lotFrom: 801, lotTo: 3200, sampleSize: 8, aql: 4.0, accept: 1, reject: 2, appliesTo: '破坏性抽检' }
]

const EIGHT_D_TEMPLATE = [
  { stage: 'D1', title: '成立小组', content: '', owner: '', date: '', done: false },
  { stage: 'D2', title: '描述问题', content: '', owner: '', date: '', done: false },
  { stage: 'D3', title: '临时围堵', content: '', owner: '', date: '', done: false },
  { stage: 'D4', title: '根本原因', content: '', owner: '', date: '', done: false },
  { stage: 'D5', title: '纠正措施', content: '', owner: '', date: '', done: false },
  { stage: 'D6', title: '实施验证', content: '', owner: '', date: '', done: false },
  { stage: 'D7', title: '预防再发', content: '', owner: '', date: '', done: false },
  { stage: 'D8', title: '总结表彰', content: '', owner: '', date: '', done: false }
]

function eightD(entries = {}) {
  return EIGHT_D_TEMPLATE.map(item => ({ ...item, ...(entries[item.stage] || {}) }))
}

export const MOM_NCRS = [
  {
    id: 'ncr_9101', ncrNo: 'NCR-2026-0042', source: 'IQC', inspectionNo: 'IQC-20261215-04',
    materialCode: 'HSG-ABS-200', materialName: '外壳组件', batchNo: 'IN-20261215-03',
    defectQty: 5, lotQty: 125, severity: 'MAJOR', status: 'ACTION',
    title: '外壳尺寸超差与色差超标', owner: '陈嘉禾', createdAt: '2026-12-15T14:20:00',
    dueDate: '2026-12-22', closedAt: '',
    containment: '库存 1200 PCS 全部冻结，已交付 200 PCS 追溯隔离；切换二供临时供货。',
    rootCause: '注塑模具排气不良导致局部收缩，色母批次混用造成色差。',
    corrective: '模具排气槽清理并增加 2 处排气；色母按批次单独领用并留样。',
    preventive: '将色差 ΔE 纳入来料 SPC 监控，供应商月度审核增加模具保养稽核。',
    eightD: eightD({
      D1: { content: '陈嘉禾（组长）、周敏、供应商质量工程师李工', owner: '陈嘉禾', date: '2026-12-15', done: true },
      D2: { content: '来料 125 PCS 抽检中 5 PCS 外形 196.4 mm、ΔE 1.6，超出图纸与色差标准', owner: '陈嘉禾', date: '2026-12-15', done: true },
      D3: { content: '冻结库存并隔离在途 200 PCS，启用二供应急供货 300 PCS', owner: '周敏', date: '2026-12-16', done: true },
      D4: { content: '模具排气不良 + 色母批次混用，属供应商过程控制失效', owner: '李工', date: '2026-12-17', done: true },
      D5: { content: '清理排气槽并增加排气、色母分批领用、首件色差确认', owner: '李工', date: '2026-12-18', done: true },
      D6: { content: '连续 3 批来料验证中，ΔE 稳定在 0.6 以内', owner: '陈嘉禾', date: '2026-12-20', done: false },
      D7: { content: '待验证完成后更新来料检验规范与供应商审核表', owner: '陈嘉禾', date: '', done: false },
      D8: { content: '', owner: '', date: '', done: false }
    })
  },
  {
    id: 'ncr_9102', ncrNo: 'NCR-2026-0041', source: 'OQC', inspectionNo: 'OQC-20261216-06',
    materialCode: 'SA-ANT-4G', materialName: '4G 天线组件', batchNo: 'FL26ANT-1186',
    defectQty: 3, lotQty: 200, severity: 'MINOR', status: 'CLOSED',
    title: '天线外壳轻微划伤', owner: '陈嘉禾', createdAt: '2026-12-16T15:50:00',
    dueDate: '2026-12-18', closedAt: '2026-12-17T17:20:00',
    containment: '隔离 3 PCS 不良，其余 197 PCS 正常入库。',
    rootCause: '周转箱内衬磨损，搬运过程碰撞导致表面划伤。',
    corrective: '更换周转箱内衬并增加隔板，搬运改为单层摆放。',
    preventive: '更新搬运作业指导书，外协月度稽核增加包装防护检查。',
    eightD: eightD({
      D1: { content: '陈嘉禾、周敏、外协质量代表', owner: '陈嘉禾', date: '2026-12-16', done: true },
      D2: { content: 'OQC 抽检 200 PCS 中 3 PCS 外壳划伤，客户同意让步接收', owner: '孙倩', date: '2026-12-16', done: true },
      D3: { content: '不良品返工抛光，其余产品加装保护膜后入库', owner: '周敏', date: '2026-12-16', done: true },
      D4: { content: '周转箱内衬磨损，搬运碰撞', owner: '外协质量代表', date: '2026-12-17', done: true },
      D5: { content: '更换内衬与隔板，单层摆放', owner: '外协质量代表', date: '2026-12-17', done: true },
      D6: { content: '连续两批抽检无划伤', owner: '孙倩', date: '2026-12-17', done: true },
      D7: { content: '更新搬运作业指导书并培训', owner: '陈嘉禾', date: '2026-12-17', done: true },
      D8: { content: '案例纳入质量月会分享', owner: '陈嘉禾', date: '2026-12-17', done: true }
    })
  },
  {
    id: 'ncr_9103', ncrNo: 'NCR-2026-0043', source: 'OQC', inspectionNo: 'OQC-20261218-03',
    materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200', batchNo: 'FG-20261215-02',
    defectQty: 2, lotQty: 125, severity: 'CRITICAL', status: 'OPEN',
    title: '终端外观划伤并伴随铭牌偏移', owner: '沈砚', createdAt: '2026-12-18T09:05:00',
    dueDate: '2026-12-20', closedAt: '',
    containment: '批次 FG-20261215-02 暂停出货，全检外观与铭牌位置。',
    rootCause: '', corrective: '', preventive: '',
    eightD: eightD({
      D1: { content: '沈砚（组长）、孙倩、总装二线班长', owner: '沈砚', date: '2026-12-18', done: true },
      D2: { content: 'OQC 125 PCS 中 2 PCS 外壳划伤且铭牌偏移 1.2 mm', owner: '孙倩', date: '2026-12-18', done: true }
    })
  },
  {
    id: 'ncr_9104', ncrNo: 'NCR-2026-0040', source: 'IPQC', inspectionNo: 'IPQC-20261217-05',
    materialCode: 'SA-PWR-12V', materialName: '12V 电源模块', batchNo: 'FL26PWR-1187',
    defectQty: 6, lotQty: 80, severity: 'MINOR', status: 'ANALYSIS',
    title: '波峰焊后电源板局部连锡', owner: '陈嘉禾', createdAt: '2026-12-17T11:10:00',
    dueDate: '2026-12-21', closedAt: '',
    containment: '连锡板全部返修，返修后 100% 通电测试。',
    rootCause: '待确认：锡炉温度波动与助焊剂喷涂量偏低。',
    corrective: '', preventive: '',
    eightD: eightD({
      D1: { content: '陈嘉禾、李芸、工艺工程师沈砚', owner: '陈嘉禾', date: '2026-12-17', done: true },
      D2: { content: '巡检 80 PCS 中 6 PCS 出现引脚连锡', owner: '孙倩', date: '2026-12-17', done: true },
      D3: { content: '连锡板返修，调整助焊剂喷涂量并复测', owner: '李芸', date: '2026-12-17', done: true },
      D4: { content: '锡炉温控波动 ±8℃，助焊剂喷嘴部分堵塞', owner: '沈砚', date: '2026-12-18', done: false }
    })
  }
]

export const MOM_TRACE_BATCHES = [
  {
    batchNo: 'FG-20261215-02', materialCode: 'FG-FLM-200', materialName: '智能计量终端 FLM-200',
    qty: 400, unit: '台', orderNo: 'WO-2026-1184', workCenter: 'WC-TEST-01', status: '待出货',
    supplier: '', receivedAt: '2026-12-15T08:00:00',
    operations: [
      { seq: '10', name: 'SMT 贴片', workCenter: 'SMT 贴片一线', operator: '王海', start: '2026-12-15T08:10:00', end: '2026-12-15T12:40:00', goodQty: 400, defectQty: 3, equipment: 'EQ-SMT-01' },
      { seq: '20', name: '波峰焊', workCenter: '波峰焊线', operator: '李芸', start: '2026-12-15T13:10:00', end: '2026-12-15T16:20:00', goodQty: 398, defectQty: 2, equipment: 'EQ-WAVE-01' },
      { seq: '30', name: '总装', workCenter: '总装二线', operator: '周敏', start: '2026-12-16T08:00:00', end: '2026-12-16T17:30:00', goodQty: 396, defectQty: 2, equipment: 'EQ-ASM-02' },
      { seq: '40', name: '老化测试', workCenter: '老化测试间', operator: '赵鹏', start: '2026-12-16T18:00:00', end: '2026-12-17T18:00:00', goodQty: 394, defectQty: 2, equipment: 'EQ-TEST-01' },
      { seq: '50', name: '包装', workCenter: '包装线', operator: '郑霞', start: '2026-12-18T08:30:00', end: '2026-12-18T09:00:00', goodQty: 394, defectQty: 0, equipment: 'EQ-PACK-01' }
    ],
    materials: [
      { materialCode: 'IC-MCU-32F', materialName: '主控 MCU', batchNo: 'IN-20261216-01', supplier: '深圳芯源微电子', qty: 800 },
      { materialCode: 'FL-PCBA-200', materialName: '主控板 PCBA', batchNo: 'FL26PCBA-1182', supplier: '自制', qty: 400 },
      { materialCode: 'SEN-CORE-05', materialName: '传感芯体', batchNo: 'IN-20261210-05', supplier: '上海微感', qty: 1200 },
      { materialCode: 'HSG-ABS-200', materialName: '外壳组件', batchNo: 'IN-20261215-03', supplier: '苏州精密注塑', qty: 400 }
    ],
    inspections: [
      { inspectionNo: 'IPQC-20261218-02', type: 'IPQC', result: 'PASS', at: '2026-12-18T08:30:00', inspector: '陈嘉禾' },
      { inspectionNo: 'OQC-20261218-03', type: 'OQC', result: 'PENDING', at: '2026-12-18T08:50:00', inspector: '孙倩' }
    ],
    shipments: [
      { shipmentNo: 'SO-2026-1208', customer: '国网江苏电力', qty: 200, date: '2026-12-20', status: '待发货' }
    ]
  },
  {
    batchNo: 'IN-20261216-01', materialCode: 'IC-MCU-32F', materialName: '主控 MCU',
    qty: 5000, unit: 'PCS', orderNo: '', workCenter: 'IQC', status: '检验中',
    supplier: '深圳芯源微电子', receivedAt: '2026-12-16T09:20:00',
    operations: [],
    materials: [],
    inspections: [
      { inspectionNo: 'IQC-20261218-01', type: 'IQC', result: 'PENDING', at: '2026-12-18T08:05:00', inspector: '陈嘉禾' }
    ],
    shipments: [
      { shipmentNo: 'ASN-2026-1216', customer: 'SMT 贴片一线', qty: 1600, date: '2026-12-18', status: '待放行' }
    ]
  },
  {
    batchNo: 'FL26ANT-1186', materialCode: 'SA-ANT-4G', materialName: '4G 天线组件',
    qty: 5000, unit: 'PCS', orderNo: 'WO-2026-1186', workCenter: 'WC-ASM-02', status: '生产中',
    supplier: '东莞外协', receivedAt: '2026-12-16T10:00:00',
    operations: [
      { seq: '10', name: '振子焊接', workCenter: '总装二线', operator: '周敏', start: '2026-12-18T08:00:00', end: '', goodQty: 1800, defectQty: 25, equipment: 'EQ-ASM-02' },
      { seq: '20', name: '驻波测试', workCenter: '老化测试间', operator: '赵鹏', start: '', end: '', goodQty: 0, defectQty: 0, equipment: 'EQ-TEST-01' }
    ],
    materials: [
      { materialCode: 'ANT-ROD-4G', materialName: '天线振子', batchNo: 'IN-20261212-02', supplier: '东莞外协', qty: 5000 },
      { materialCode: 'ANT-BASE-SMA', materialName: 'SMA 底座', batchNo: 'IN-20261208-07', supplier: '东莞外协', qty: 5000 }
    ],
    inspections: [
      { inspectionNo: 'OQC-20261216-06', type: 'OQC', result: 'CONCESSION', at: '2026-12-16T15:40:00', inspector: '孙倩' }
    ],
    shipments: []
  }
]

function spcPoints(values) {
  return values.map((value, index) => ({ index: index + 1, value }))
}

export const MOM_SPC_CHARTS = [
  {
    key: 'torque', name: '总装螺钉扭矩', unit: 'N·m', chartType: 'X̄-R',
    workCenter: '总装二线', equipment: 'EQ-ASM-02', sampleSize: 5,
    usl: 0.75, lsl: 0.45, cl: 0.6, ucl: 0.68, lcl: 0.52, sigma: 0.027,
    cp: 1.33, cpk: 1.18, outOfControl: 1,
    points: spcPoints([0.58, 0.61, 0.59, 0.6, 0.62, 0.63, 0.6, 0.58, 0.71, 0.6, 0.59, 0.61, 0.62, 0.6, 0.58, 0.6, 0.61, 0.59, 0.6, 0.62]).map(item => ({ ...item, outOfControl: item.value > 0.68 || item.value < 0.52 }))
  },
  {
    key: 'meter-error', name: '计量误差', unit: '%', chartType: 'X̄-R',
    workCenter: '老化测试间', equipment: 'EQ-TEST-01', sampleSize: 5,
    usl: 0.5, lsl: -0.5, cl: 0.02, ucl: 0.32, lcl: -0.28, sigma: 0.1,
    cp: 1.67, cpk: 1.4, outOfControl: 0,
    points: spcPoints([0.06, 0.02, -0.04, 0.01, 0.08, 0.12, 0.05, -0.02, 0.0, 0.09, 0.15, 0.04, -0.06, 0.02, 0.07, 0.11, 0.03, -0.01, 0.05, 0.08]).map(item => ({ ...item, outOfControl: false }))
  },
  {
    key: 'reflow-temp', name: '回流焊峰值温度', unit: '℃', chartType: 'X̄-R',
    workCenter: 'SMT 贴片一线', equipment: 'EQ-SMT-01', sampleSize: 5,
    usl: 255, lsl: 235, cl: 245, ucl: 251, lcl: 239, sigma: 2.0,
    cp: 1.67, cpk: 1.21, outOfControl: 1,
    points: spcPoints([244, 246, 245, 243, 247, 249, 245, 244, 252, 246, 243, 245, 247, 246, 244, 245, 248, 245, 243, 246]).map(item => ({ ...item, outOfControl: item.value > 251 || item.value < 239 }))
  }
]

// ---------------------------------------------------------------- 设备与 TPM
export const MOM_EQUIPMENT_ASSETS = [
  { id: 'eq_9401', code: 'EQ-SMT-01', name: '高速贴片机', model: 'ASM SIPLACE TX', category: '贴片设备', workCenterCode: 'WC-SMT-01', workCenterName: 'SMT 贴片一线', location: '一号厂房 A 区', status: 'RUNNING', vendor: 'ASM 苏州', commissionedAt: '2023-06-18', criticality: 'A', mtbfHours: 620, mttrMinutes: 45, oee: 0.861, owner: '王海' },
  { id: 'eq_9402', code: 'EQ-WAVE-01', name: '波峰焊炉', model: 'ERSA Powerflow', category: '焊接设备', workCenterCode: 'WC-WAVE-01', workCenterName: '波峰焊线', location: '一号厂房 B 区', status: 'RUNNING', vendor: 'ERSA 中国', commissionedAt: '2022-09-05', criticality: 'B', mtbfHours: 480, mttrMinutes: 60, oee: 0.792, owner: '李芸' },
  { id: 'eq_9403', code: 'EQ-ASM-02', name: '自动锁螺丝机', model: 'SC-200', category: '装配设备', workCenterCode: 'WC-ASM-02', workCenterName: '总装二线', location: '二号厂房 C 区', status: 'IDLE', vendor: '深圳速控', commissionedAt: '2024-03-12', criticality: 'B', mtbfHours: 700, mttrMinutes: 30, oee: 0.836, owner: '周敏' },
  { id: 'eq_9404', code: 'EQ-TEST-01', name: '老化测试柜', model: 'ATE-24', category: '测试设备', workCenterCode: 'WC-TEST-01', workCenterName: '老化测试间', location: '二号厂房 D 区', status: 'RUNNING', vendor: '杭州中测', commissionedAt: '2021-11-20', criticality: 'B', mtbfHours: 900, mttrMinutes: 90, oee: 0.741, owner: '赵鹏' },
  { id: 'eq_9405', code: 'EQ-PACK-01', name: '自动封箱机', model: 'PK-500', category: '包装设备', workCenterCode: 'WC-PACK-01', workCenterName: '包装线', location: '二号厂房 E 区', status: 'FAULT', vendor: '苏州包装机械', commissionedAt: '2023-02-08', criticality: 'C', mtbfHours: 540, mttrMinutes: 40, oee: 0.682, owner: '郑霞' },
  { id: 'eq_9406', code: 'EQ-CNC-01', name: '精密加工中心', model: 'DMU-50', category: '机加工设备', workCenterCode: 'WC-CNC-01', workCenterName: '精密加工中心', location: '三号厂房 F 区', status: 'MAINTENANCE', vendor: 'DMG MORI', commissionedAt: '2020-05-15', criticality: 'A', mtbfHours: 760, mttrMinutes: 120, oee: 0.723, owner: '吴磊' }
]

export const MOM_MAINTENANCE_PLANS = [
  {
    id: 'mt_9501', planNo: 'PM-20261218-01', equipmentCode: 'EQ-SMT-01', equipmentName: '高速贴片机',
    workCenterName: 'SMT 贴片一线', type: 'DAILY', cycleDays: 1, nextDue: '2026-12-18',
    status: 'OVERDUE', owner: '王海', lastDoneAt: '2026-12-16T07:35:00',
    items: [
      { name: '吸嘴清洁与真空检测', standard: '真空 ≥ -80 kPa' },
      { name: '供料器站位校准', standard: '偏差 ≤ 0.05 mm' },
      { name: '导轨润滑', standard: '无干涩、无异响' }
    ]
  },
  {
    id: 'mt_9502', planNo: 'PM-20261218-02', equipmentCode: 'EQ-WAVE-01', equipmentName: '波峰焊炉',
    workCenterName: '波峰焊线', type: 'DAILY', cycleDays: 1, nextDue: '2026-12-18',
    status: 'PENDING', owner: '李芸', lastDoneAt: '2026-12-17T07:20:00',
    items: [
      { name: '锡炉温度与波峰高度', standard: '260 ± 3℃ / 波峰平稳' },
      { name: '助焊剂液位与喷嘴', standard: '液位 40%~80%，无堵塞' },
      { name: '传送链速', standard: '0.9 ± 0.05 m/min' }
    ]
  },
  {
    id: 'mt_9503', planNo: 'PM-20261221-03', equipmentCode: 'EQ-TEST-01', equipmentName: '老化测试柜',
    workCenterName: '老化测试间', type: 'WEEKLY', cycleDays: 7, nextDue: '2026-12-21',
    status: 'PENDING', owner: '赵鹏', lastDoneAt: '2026-12-14T16:00:00',
    items: [
      { name: '温控精度校验', standard: '55 ± 2℃' },
      { name: '老化架接线检查', standard: '无松动、无过热' },
      { name: '急停与门禁联锁', standard: '动作可靠' }
    ]
  },
  {
    id: 'mt_9504', planNo: 'PM-20261215-04', equipmentCode: 'EQ-CNC-01', equipmentName: '精密加工中心',
    workCenterName: '精密加工中心', type: 'MONTHLY', cycleDays: 30, nextDue: '2026-12-15',
    status: 'OVERDUE', owner: '吴磊', lastDoneAt: '2026-11-15T13:30:00',
    items: [
      { name: '主轴精度检测', standard: '跳动 ≤ 0.005 mm' },
      { name: '导轨与丝杠润滑', standard: '油位正常、无渗漏' },
      { name: '冷却液更换', standard: '浓度 8%~10%' }
    ]
  },
  {
    id: 'mt_9505', planNo: 'PM-20261218-05', equipmentCode: 'EQ-ASM-02', equipmentName: '自动锁螺丝机',
    workCenterName: '总装二线', type: 'DAILY', cycleDays: 1, nextDue: '2026-12-18',
    status: 'DONE', owner: '周敏', lastDoneAt: '2026-12-18T07:45:00',
    items: [
      { name: '扭力校验', standard: '0.6 ± 0.05 N·m' },
      { name: '供料器清洁', standard: '无卡料' }
    ]
  },
  {
    id: 'mt_9506', planNo: 'PM-20261222-06', equipmentCode: 'EQ-PACK-01', equipmentName: '自动封箱机',
    workCenterName: '包装线', type: 'WEEKLY', cycleDays: 7, nextDue: '2026-12-22',
    status: 'PENDING', owner: '郑霞', lastDoneAt: '2026-12-15T09:10:00',
    items: [
      { name: '安全门联锁', standard: '开门立即停机' },
      { name: '胶带切刀', standard: '切口平整、无毛刺' },
      { name: '输送带张紧', standard: '无跑偏' }
    ]
  }
]

export const MOM_REPAIR_ORDERS = [
  { id: 'rp_9601', repairNo: 'RO-20261218-01', equipmentCode: 'EQ-PACK-01', equipmentName: '自动封箱机', workCenterName: '包装线', faultType: '安全联锁', level: 'URGENT', description: '防护门感应失灵，安全联锁未生效，设备已停机', reportedBy: '郑霞', reportedAt: '2026-12-18T08:25:00', status: 'OPEN', assignee: '设备维修组', downMinutes: 75, solution: '', closedAt: '', partsUsed: [] },
  { id: 'rp_9602', repairNo: 'RO-20261218-02', equipmentCode: 'EQ-SMT-01', equipmentName: '高速贴片机', workCenterName: 'SMT 贴片一线', faultType: '抛料异常', level: 'NORMAL', description: '3 号吸嘴抛料率 3.2%，怀疑吸嘴磨损', reportedBy: '王海', reportedAt: '2026-12-18T08:15:00', status: 'PROCESSING', assignee: '张工', downMinutes: 0, solution: '', closedAt: '', partsUsed: [{ partNo: 'SP-NOZZLE-503', name: '吸嘴 503', qty: 2 }] },
  { id: 'rp_9603', repairNo: 'RO-20261217-03', equipmentCode: 'EQ-WAVE-01', equipmentName: '波峰焊炉', workCenterName: '波峰焊线', faultType: '温控异常', level: 'URGENT', description: '锡炉温度波动 ±8℃，影响焊接质量', reportedBy: '李芸', reportedAt: '2026-12-17T09:00:00', status: 'WAITING_PARTS', assignee: '张工', downMinutes: 95, solution: '', closedAt: '', partsUsed: [{ partNo: 'SP-PT100', name: 'Pt100 温度传感器', qty: 1 }] },
  { id: 'rp_9604', repairNo: 'RO-20261216-04', equipmentCode: 'EQ-TEST-01', equipmentName: '老化测试柜', workCenterName: '老化测试间', faultType: '温度偏差', level: 'NORMAL', description: '2 号老化架温度偏差 ±3℃', reportedBy: '赵鹏', reportedAt: '2026-12-16T14:00:00', status: 'DONE', assignee: '张工', downMinutes: 45, solution: '更换 Pt100 传感器并重新校准，复测偏差 0.4℃', closedAt: '2026-12-16T14:45:00', partsUsed: [{ partNo: 'SP-PT100', name: 'Pt100 温度传感器', qty: 1 }] },
  { id: 'rp_9605', repairNo: 'RO-20261215-05', equipmentCode: 'EQ-ASM-02', equipmentName: '自动锁螺丝机', workCenterName: '总装二线', faultType: '供料卡料', level: 'PLAN', description: '螺丝供料器卡料，影响装配节拍', reportedBy: '周敏', reportedAt: '2026-12-15T10:20:00', status: 'DONE', assignee: '吴磊', downMinutes: 20, solution: '清理导轨并更换 O 型圈，试机 200 次无卡料', closedAt: '2026-12-15T10:40:00', partsUsed: [{ partNo: 'SP-ORING-30', name: 'O 型圈 30mm', qty: 2 }] }
]

export const MOM_SPARE_PARTS = [
  { id: 'sp_9701', partNo: 'SP-NOZZLE-503', name: '吸嘴 503', spec: '6.5 mm / 陶瓷', unit: 'PCS', stock: 12, safetyStock: 20, location: 'A-03-02', unitPrice: 420, lastIssuedAt: '2026-12-18T08:40:00', leadTimeDays: 7 },
  { id: 'sp_9702', partNo: 'SP-BELT-1200', name: '传送皮带', spec: '1200 mm / 防静电', unit: 'PCS', stock: 6, safetyStock: 4, location: 'A-04-01', unitPrice: 260, lastIssuedAt: '2026-12-10T14:00:00', leadTimeDays: 10 },
  { id: 'sp_9703', partNo: 'SP-PT100', name: 'Pt100 温度传感器', spec: '三线制 / -50~200℃', unit: 'PCS', stock: 8, safetyStock: 6, location: 'B-01-03', unitPrice: 180, lastIssuedAt: '2026-12-17T10:30:00', leadTimeDays: 5 },
  { id: 'sp_9704', partNo: 'SP-FUSE-10A', name: '保险丝', spec: '10A / 250V', unit: 'PCS', stock: 40, safetyStock: 30, location: 'B-02-05', unitPrice: 12, lastIssuedAt: '2026-12-18T09:05:00', leadTimeDays: 3 },
  { id: 'sp_9705', partNo: 'SP-ORING-30', name: 'O 型圈', spec: '30 mm / 氟橡胶', unit: 'PCS', stock: 3, safetyStock: 10, location: 'C-01-02', unitPrice: 6, lastIssuedAt: '2026-12-15T10:35:00', leadTimeDays: 4 }
]

export const MOM_SPARE_ISSUES = [
  { id: 'si_9801', issueNo: 'SI-20261218-01', partNo: 'SP-NOZZLE-503', partName: '吸嘴 503', qty: 2, equipmentCode: 'EQ-SMT-01', repairNo: 'RO-20261218-02', applicant: '张工', issuedAt: '2026-12-18T08:40:00', status: 'ISSUED' },
  { id: 'si_9802', issueNo: 'SI-20261218-02', partNo: 'SP-FUSE-10A', partName: '保险丝', qty: 4, equipmentCode: 'EQ-PACK-01', repairNo: 'RO-20261218-01', applicant: '王海', issuedAt: '2026-12-18T09:05:00', status: 'ISSUED' },
  { id: 'si_9803', issueNo: 'SI-20261217-03', partNo: 'SP-PT100', partName: 'Pt100 温度传感器', qty: 1, equipmentCode: 'EQ-WAVE-01', repairNo: 'RO-20261217-03', applicant: '张工', issuedAt: '2026-12-17T10:30:00', status: 'ISSUED' },
  { id: 'si_9804', issueNo: 'SI-20261215-04', partNo: 'SP-ORING-30', partName: 'O 型圈', qty: 2, equipmentCode: 'EQ-ASM-02', repairNo: 'RO-20261215-05', applicant: '吴磊', issuedAt: '2026-12-15T10:35:00', status: 'ISSUED' }
]

export const MOM_DOWNTIME_RECORDS = [
  { id: 'dt_9901', recordNo: 'DT-20261218-01', equipmentCode: 'EQ-PACK-01', equipmentName: '自动封箱机', workCenterName: '包装线', reasonType: 'FAULT', reason: '防护门感应器故障，安全联锁停机', start: '2026-12-18T08:25:00', end: '2026-12-18T09:40:00', minutes: 75, orderNo: 'WO-2026-1189', remark: '维修工单 RO-20261218-01' },
  { id: 'dt_9902', recordNo: 'DT-20261218-02', equipmentCode: 'EQ-SMT-01', equipmentName: '高速贴片机', workCenterName: 'SMT 贴片一线', reasonType: 'SETUP', reason: '产品换型，钢网与供料器切换', start: '2026-12-18T07:30:00', end: '2026-12-18T08:00:00', minutes: 30, orderNo: 'WO-2026-1182', remark: '换型标准工时 25 分钟' },
  { id: 'dt_9903', recordNo: 'DT-20261218-03', equipmentCode: 'EQ-CNC-01', equipmentName: '精密加工中心', workCenterName: '精密加工中心', reasonType: 'MAINTENANCE', reason: '月度保养：主轴精度检测与冷却液更换', start: '2026-12-18T08:00:00', end: '2026-12-18T12:00:00', minutes: 240, orderNo: '', remark: '计划保养 PM-20261215-04' },
  { id: 'dt_9904', recordNo: 'DT-20261217-04', equipmentCode: 'EQ-WAVE-01', equipmentName: '波峰焊炉', workCenterName: '波峰焊线', reasonType: 'FAULT', reason: '锡炉温控波动，停机检修', start: '2026-12-17T09:00:00', end: '2026-12-17T10:35:00', minutes: 95, orderNo: 'WO-2026-1187', remark: '维修工单 RO-20261217-03' },
  { id: 'dt_9905', recordNo: 'DT-20261217-05', equipmentCode: 'EQ-ASM-02', equipmentName: '自动锁螺丝机', workCenterName: '总装二线', reasonType: 'MATERIAL', reason: '天线振子来料短缺，等待调拨', start: '2026-12-17T15:10:00', end: '2026-12-17T16:00:00', minutes: 50, orderNo: 'WO-2026-1186', remark: '安灯 ANDON-20261218-02 关联' },
  { id: 'dt_9906', recordNo: 'DT-20261216-06', equipmentCode: 'EQ-TEST-01', equipmentName: '老化测试柜', workCenterName: '老化测试间', reasonType: 'FAULT', reason: '2 号老化架温度传感器失效', start: '2026-12-16T14:00:00', end: '2026-12-16T14:45:00', minutes: 45, orderNo: 'WO-2026-1184', remark: '维修工单 RO-20261216-04' }
]

export const MOM_OEE_ROWS = [
  { equipmentCode: 'EQ-SMT-01', equipmentName: '高速贴片机', workCenterName: 'SMT 贴片一线', plannedMinutes: 1440, runMinutes: 1295, availability: 0.921, performance: 0.951, quality: 0.985, oee: 0.863, downtimeMinutes: 115, setupMinutes: 30, speedLossMinutes: 68, defectQty: 24, planQty: 1600 },
  { equipmentCode: 'EQ-WAVE-01', equipmentName: '波峰焊炉', workCenterName: '波峰焊线', plannedMinutes: 1440, runMinutes: 1230, availability: 0.882, performance: 0.932, quality: 0.962, oee: 0.791, downtimeMinutes: 170, setupMinutes: 40, speedLossMinutes: 84, defectQty: 38, planQty: 2400 },
  { equipmentCode: 'EQ-ASM-02', equipmentName: '自动锁螺丝机', workCenterName: '总装二线', plannedMinutes: 1440, runMinutes: 1330, availability: 0.938, performance: 0.945, quality: 0.944, oee: 0.837, downtimeMinutes: 90, setupMinutes: 20, speedLossMinutes: 76, defectQty: 32, planQty: 5000 },
  { equipmentCode: 'EQ-TEST-01', equipmentName: '老化测试柜', workCenterName: '老化测试间', plannedMinutes: 1440, runMinutes: 1180, availability: 0.865, performance: 0.907, quality: 0.945, oee: 0.741, downtimeMinutes: 195, setupMinutes: 65, speedLossMinutes: 112, defectQty: 22, planQty: 400 },
  { equipmentCode: 'EQ-PACK-01', equipmentName: '自动封箱机', workCenterName: '包装线', plannedMinutes: 1440, runMinutes: 1050, availability: 0.792, performance: 0.912, quality: 0.968, oee: 0.699, downtimeMinutes: 300, setupMinutes: 90, speedLossMinutes: 96, defectQty: 9, planQty: 400 },
  { equipmentCode: 'EQ-CNC-01', equipmentName: '精密加工中心', workCenterName: '精密加工中心', plannedMinutes: 1440, runMinutes: 1080, availability: 0.833, performance: 0.925, quality: 0.951, oee: 0.733, downtimeMinutes: 240, setupMinutes: 120, speedLossMinutes: 70, defectQty: 14, planQty: 320 }
]

export function createSeed() {
  const costSeed = createCostSeed({
    boms: MOM_BOMS,
    routes: MOM_ROUTES,
    workOrders: MOM_WORK_ORDERS
  })
  return {
    boms: JSON.parse(JSON.stringify(MOM_BOMS)),
    routes: JSON.parse(JSON.stringify(MOM_ROUTES)),
    ecns: JSON.parse(JSON.stringify(MOM_ECNS)),
    mps: JSON.parse(JSON.stringify(MOM_MPS)),
    mrpMaterials: JSON.parse(JSON.stringify(MOM_MRP_MATERIALS)),
    mrpParams: { ...MOM_MRP_DEFAULT_PARAMS },
    mrpRuns: [],
    capacity: JSON.parse(JSON.stringify(MOM_CAPACITY)),
    aps: JSON.parse(JSON.stringify(MOM_APS)),
    workOrders: JSON.parse(JSON.stringify(MOM_WORK_ORDERS)),
    dispatches: JSON.parse(JSON.stringify(MOM_EXECUTION_DISPATCHES)),
    reports: JSON.parse(JSON.stringify(MOM_EXECUTION_REPORTS)),
    barcodes: JSON.parse(JSON.stringify(MOM_BARCODES)),
    wip: JSON.parse(JSON.stringify(MOM_WIP)),
    andons: JSON.parse(JSON.stringify(MOM_ANDONS)),
    inspections: JSON.parse(JSON.stringify(MOM_INSPECTIONS)),
    samplingPlans: JSON.parse(JSON.stringify(MOM_SAMPLING_PLANS)),
    ncrs: JSON.parse(JSON.stringify(MOM_NCRS)),
    traceBatches: JSON.parse(JSON.stringify(MOM_TRACE_BATCHES)),
    spcCharts: JSON.parse(JSON.stringify(MOM_SPC_CHARTS)),
    equipmentAssets: JSON.parse(JSON.stringify(MOM_EQUIPMENT_ASSETS)),
    maintenancePlans: JSON.parse(JSON.stringify(MOM_MAINTENANCE_PLANS)),
    repairOrders: JSON.parse(JSON.stringify(MOM_REPAIR_ORDERS)),
    spareParts: JSON.parse(JSON.stringify(MOM_SPARE_PARTS)),
    spareIssues: JSON.parse(JSON.stringify(MOM_SPARE_ISSUES)),
    downtimeRecords: JSON.parse(JSON.stringify(MOM_DOWNTIME_RECORDS)),
    oeeRows: JSON.parse(JSON.stringify(MOM_OEE_ROWS)),
    costPlants: JSON.parse(JSON.stringify(costSeed.plants)),
    costMaterials: JSON.parse(JSON.stringify(costSeed.materials)),
    costLeafPrices: { ...costSeed.leafPrices },
    costStandards: JSON.parse(JSON.stringify(costSeed.standards)),
    costCollections: JSON.parse(JSON.stringify(costSeed.collections)),
    costRuns: JSON.parse(JSON.stringify(costSeed.runs)),
    costWipBalances: JSON.parse(JSON.stringify(costSeed.wipBalances))
  }
}
