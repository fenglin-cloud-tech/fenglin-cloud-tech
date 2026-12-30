// 售后服务与工单演示数据：服务请求、工程师、备件、服务合同与保养计划
// 时间字段相对当前时间生成，保证 SLA 倒计时、升级提示与回访统计在演示中始终有真实状态

function pad(value) {
  return String(value).padStart(2, '0')
}

function textOf(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`
}

function minutesAgo(minutes) {
  const date = new Date()
  date.setMinutes(date.getMinutes() - minutes)
  return textOf(date)
}

function daysAgo(days, hour = 9) {
  const date = new Date()
  date.setDate(date.getDate() - days)
  date.setHours(hour, 20, 0, 0)
  return textOf(date)
}

function daysLater(days, hour = 9) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  date.setHours(hour, 20, 0, 0)
  return textOf(date)
}

function dateLater(days) {
  return daysLater(days).slice(0, 10)
}

function dateAgo(days) {
  return daysAgo(days).slice(0, 10)
}

function round2(value) {
  return Math.round((Number(value) || 0) * 100) / 100
}

function record(id, type, title, content, actor, at) {
  return { id, type, title, content, actor, at }
}

function part(id, partId, name, quantity, at, operator, unitPrice = 1800) {
  return {
    id,
    partId,
    partNo: partId === 'part_801' ? 'SP-0001' : partId === 'part_802' ? 'SP-0002' : partId === 'part_803' ? 'SP-0003' : 'SP-0004',
    name,
    quantity,
    unit: '件',
    warehouse: '上海备件仓',
    unitPrice,
    amount: round2(quantity * unitPrice),
    operator,
    at
  }
}

export function createServiceSeed() {
  const engineers = [
    { id: 'eng_701', name: '许知遥', phone: '138-0170-2201', level: 'L3', region: '华东', skills: ['数据库', '私有化部署'], status: 'BUSY', workload: 2, rating: 4.9, closedCount: 186 },
    { id: 'eng_702', name: '郑砚', phone: '139-0170-3302', level: 'L2', region: '华东', skills: ['协同办公', '集成接口'], status: 'AVAILABLE', workload: 1, rating: 4.7, closedCount: 132 },
    { id: 'eng_703', name: '白露', phone: '137-0170-4403', level: 'L3', region: '华北', skills: ['财务域', '性能调优'], status: 'AVAILABLE', workload: 0, rating: 4.8, closedCount: 204 },
    { id: 'eng_704', name: '顾南舟', phone: '136-0170-5504', level: 'L2', region: '华南', skills: ['人力域', '移动端'], status: 'BUSY', workload: 3, rating: 4.5, closedCount: 98 },
    { id: 'eng_705', name: '陆时安', phone: '135-0170-6605', level: 'L1', region: '西南', skills: ['基础运维', '网络'], status: 'OFF_DUTY', workload: 0, rating: 4.4, closedCount: 61 },
    { id: 'eng_706', name: '苏禾', phone: '134-0170-7706', level: 'L3', region: '华东', skills: ['制造域', '设备集成'], status: 'AVAILABLE', workload: 1, rating: 4.9, closedCount: 175 }
  ]

  const parts = [
    { id: 'part_801', no: 'SP-0001', name: '智能网关模块', model: 'GW-200', unit: '块', stock: 12, safetyStock: 5, warehouse: '上海备件仓', unitPrice: 1800 },
    { id: 'part_802', no: 'SP-0002', name: '工业交换机', model: 'IES-8G', unit: '台', stock: 3, safetyStock: 4, warehouse: '上海备件仓', unitPrice: 2600 },
    { id: 'part_803', no: 'SP-0003', name: '条码扫描枪', model: 'SC-3R', unit: '把', stock: 18, safetyStock: 6, warehouse: '苏州备件仓', unitPrice: 680 },
    { id: 'part_804', no: 'SP-0004', name: '边缘计算终端', model: 'EC-500', unit: '台', stock: 2, safetyStock: 3, warehouse: '深圳备件仓', unitPrice: 5400 },
    { id: 'part_805', no: 'SP-0005', name: '不间断电源', model: 'UPS-3K', unit: '台', stock: 6, safetyStock: 2, warehouse: '上海备件仓', unitPrice: 3200 },
    { id: 'part_806', no: 'SP-0006', name: '机柜散热风扇', model: 'FAN-12', unit: '组', stock: 26, safetyStock: 10, warehouse: '苏州备件仓', unitPrice: 210 },
    { id: 'part_807', no: 'SP-0007', name: '加密狗', model: 'DK-USB', unit: '个', stock: 9, safetyStock: 4, warehouse: '上海备件仓', unitPrice: 460 },
    { id: 'part_808', no: 'SP-0008', name: '打印模组', model: 'PR-80', unit: '套', stock: 1, safetyStock: 2, warehouse: '深圳备件仓', unitPrice: 1250 }
  ]

  const requests = [
    {
      id: 'srv_6001',
      no: 'SR-2026-1201',
      accountId: 'acc_1001',
      accountName: '华东智造集团有限公司',
      contactName: '徐立群',
      contactPhone: '138-0013-8001',
      product: '丰麟云枢 · 企业综合管理操作系统（私有化）',
      serialNo: 'FL-HUB-2025-0912',
      contractId: 'sc_901',
      contractNo: 'SC-2026-0001',
      issueType: 'INCIDENT',
      priority: 'P1',
      description: '统一工作台出现 502，财务与人力域无法登录，影响早班交接。',
      source: 'PHONE',
      status: 'IN_PROGRESS',
      owner: '林清',
      engineerId: 'eng_701',
      engineerName: '许知遥',
      reportedAt: minutesAgo(300),
      respondedAt: minutesAgo(280),
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6001_r1', 'ACCEPT', '受理服务请求', '客户电话报障，登记为 P1 级故障。', '林清', minutesAgo(300)),
        record('sr_6001_r2', 'DISPATCH', '派单至许知遥', 'L3 工程师远程接入，优先恢复网关。', '林清', minutesAgo(288)),
        record('sr_6001_r3', 'START', '工程师开始处理', '已定位为网关连接池耗尽，正在重启并扩容。', '许知遥', minutesAgo(265))
      ],
      parts: [part('sr_6001_p1', 'part_801', '智能网关模块', 1, minutesAgo(120), '许知遥')],
      resolution: { type: '', solution: '', at: '' },
      followUp: null
    },
    {
      id: 'srv_6002',
      no: 'SR-2026-1202',
      accountId: 'acc_1002',
      accountName: '云启信息技术股份有限公司',
      contactName: '贺知远',
      contactPhone: '136-1188-2044',
      product: '丰麟云枢 · 协同办公（公有云）',
      serialNo: 'FL-OA-2026-0210',
      contractId: 'sc_902',
      contractNo: 'SC-2026-0002',
      issueType: 'CONSULT',
      priority: 'P2',
      description: '审批流节点配置咨询，需确认跨租户委派规则。',
      source: 'PORTAL',
      status: 'ASSIGNED',
      owner: '周牧',
      engineerId: 'eng_702',
      engineerName: '郑砚',
      reportedAt: minutesAgo(40),
      respondedAt: minutesAgo(20),
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6002_r1', 'ACCEPT', '门户自助受理', '渠道门户提交咨询单，自动匹配服务合同。', '系统', minutesAgo(40)),
        record('sr_6002_r2', 'DISPATCH', '派单至郑砚', '按技能标签「协同办公」匹配。', '周牧', minutesAgo(24))
      ],
      parts: [],
      resolution: { type: '', solution: '', at: '' },
      followUp: null
    },
    {
      id: 'srv_6003',
      no: 'SR-2026-1203',
      accountId: 'acc_1003',
      accountName: '恒泰医疗科技（上海）有限公司',
      contactName: '姜文渊',
      contactPhone: '139-2211-6600',
      product: '丰麟云枢 · 质量管理（私有化）',
      serialNo: 'FL-QMS-2025-1108',
      contractId: 'sc_903',
      contractNo: 'SC-2026-0003',
      issueType: 'INSTALL',
      priority: 'P3',
      description: '新增质检站点需安装边缘终端并完成网络策略放通。',
      source: 'EMAIL',
      status: 'PENDING',
      owner: '陈嘉禾',
      engineerId: '',
      engineerName: '',
      reportedAt: minutesAgo(65),
      respondedAt: '',
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6003_r1', 'ACCEPT', '邮件受理', '客户提交安装申请与站点清单。', '陈嘉禾', minutesAgo(65))
      ],
      parts: [],
      resolution: { type: '', solution: '', at: '' },
      followUp: null
    },
    {
      id: 'srv_6004',
      no: 'SR-2026-1204',
      accountId: 'acc_1004',
      accountName: '北方能源控股集团',
      contactName: '韩立',
      contactPhone: '137-1100-8820',
      product: '丰麟云枢 · 集团合并报表',
      serialNo: 'FL-CON-2025-0723',
      contractId: 'sc_904',
      contractNo: 'SC-2026-0004',
      issueType: 'INCIDENT',
      priority: 'P2',
      description: '合并批次执行超时，抵消分录未生成，影响月度关账。',
      source: 'PHONE',
      status: 'IN_PROGRESS',
      owner: '林清',
      engineerId: 'eng_703',
      engineerName: '白露',
      reportedAt: minutesAgo(410),
      respondedAt: minutesAgo(395),
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6004_r1', 'ACCEPT', '受理服务请求', '关账窗口报障，登记为 P2。', '林清', minutesAgo(410)),
        record('sr_6004_r2', 'DISPATCH', '派单至白露', '财务域性能问题，安排远程排查。', '林清', minutesAgo(400)),
        record('sr_6004_r3', 'START', '工程师开始处理', '抓取慢查询日志与合并批次执行计划。', '白露', minutesAgo(380))
      ],
      parts: [],
      resolution: { type: '', solution: '', at: '' },
      followUp: null
    },
    {
      id: 'srv_6005',
      no: 'SR-2026-1205',
      accountId: 'acc_1005',
      accountName: '鲜丰零售连锁有限公司',
      contactName: '曹颖',
      contactPhone: '135-2200-7712',
      product: '丰麟云枢 · 会员与营销',
      serialNo: 'FL-MEM-2026-0301',
      contractId: 'sc_902',
      contractNo: 'SC-2026-0002',
      issueType: 'INCIDENT',
      priority: 'P2',
      description: '优惠券核销偶发失败，门店收银提示券状态异常。',
      source: 'PORTAL',
      status: 'RESOLVED',
      owner: '孙域',
      engineerId: 'eng_702',
      engineerName: '郑砚',
      reportedAt: minutesAgo(2880),
      respondedAt: minutesAgo(2860),
      resolvedAt: minutesAgo(2640),
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6005_r1', 'ACCEPT', '门户自助受理', '门店反馈优惠券核销失败。', '系统', minutesAgo(2880)),
        record('sr_6005_r2', 'DISPATCH', '派单至郑砚', '会员营销模块远程排查。', '孙域', minutesAgo(2866)),
        record('sr_6005_r3', 'START', '工程师开始处理', '复现核销链路，定位缓存未刷新。', '郑砚', minutesAgo(2800)),
        record('sr_6005_r4', 'SOLUTION', '登记解决方案', '刷新券状态缓存并补充补偿任务，核销恢复正常。', '郑砚', minutesAgo(2640))
      ],
      parts: [],
      resolution: { type: 'REMOTE', solution: '刷新券状态缓存并补充补偿任务，连续观察 2 小时无异常。', at: minutesAgo(2640) },
      followUp: { at: minutesAgo(2400), result: 'RESOLVED', satisfaction: 5, comment: '响应及时，门店已恢复正常核销。', actor: '孙域' }
    },
    {
      id: 'srv_6006',
      no: 'SR-2026-1206',
      accountId: 'acc_1001',
      accountName: '华东智造集团有限公司',
      contactName: '沈珂',
      contactPhone: '139-0013-9022',
      product: '丰麟云枢 · 制造执行（车间终端）',
      serialNo: 'FL-MOM-2025-0625',
      contractId: 'sc_901',
      contractNo: 'SC-2026-0001',
      issueType: 'MAINTENANCE',
      priority: 'P3',
      description: '季度巡检：车间终端除尘、网络时延与采集网关健康检查。',
      source: 'ENGINEER',
      status: 'CLOSED',
      owner: '林清',
      engineerId: 'eng_706',
      engineerName: '苏禾',
      reportedAt: minutesAgo(7200),
      respondedAt: minutesAgo(7180),
      resolvedAt: minutesAgo(6900),
      closedAt: minutesAgo(6800),
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6006_r1', 'ACCEPT', '保养计划生成', '按季度保养计划自动生成巡检工单。', '系统', minutesAgo(7200)),
        record('sr_6006_r2', 'DISPATCH', '派单至苏禾', '华东区域 L3 工程师。', '林清', minutesAgo(7190)),
        record('sr_6006_r3', 'SOLUTION', '完成巡检', '更换机柜散热风扇 1 组，采集时延恢复正常。', '苏禾', minutesAgo(6900)),
        record('sr_6006_r4', 'CLOSE', '工单关闭', '客户确认巡检结果并归档。', '林清', minutesAgo(6800))
      ],
      parts: [part('sr_6006_p1', 'part_806', '机柜散热风扇', 1, minutesAgo(7000), '苏禾', 210)],
      resolution: { type: 'ONSITE', solution: '更换散热风扇并清理风道，采集时延由 380ms 降至 45ms。', at: minutesAgo(6900) },
      followUp: { at: minutesAgo(6600), result: 'RESOLVED', satisfaction: 4, comment: '巡检细致，希望下次提前一天预约。', actor: '林清' }
    },
    {
      id: 'srv_6007',
      no: 'SR-2026-1207',
      accountId: 'acc_1006',
      accountName: '云岭教育科技集团',
      contactName: '罗敏',
      contactPhone: '137-3300-5521',
      product: '丰麟云枢 · 项目管理',
      serialNo: 'FL-PM-2025-0820',
      contractId: 'sc_905',
      contractNo: 'SC-2026-0005',
      issueType: 'CONSULT',
      priority: 'P4',
      description: '项目成本归集口径咨询，需确认人工费率配置方式。',
      source: 'EMAIL',
      status: 'RESOLVED',
      owner: '赵一诺',
      engineerId: 'eng_704',
      engineerName: '顾南舟',
      reportedAt: minutesAgo(4320),
      respondedAt: minutesAgo(4200),
      resolvedAt: minutesAgo(3900),
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6007_r1', 'ACCEPT', '邮件受理', '客户咨询人工费率与成本归集。', '赵一诺', minutesAgo(4320)),
        record('sr_6007_r2', 'SOLUTION', '提供配置指引', '按角色费率与项目类型组合配置，附操作截图。', '顾南舟', minutesAgo(3900))
      ],
      parts: [],
      resolution: { type: 'REMOTE', solution: '提供角色费率配置指引与校验清单，客户自行完成配置。', at: minutesAgo(3900) },
      followUp: null
    },
    {
      id: 'srv_6008',
      no: 'SR-2026-1208',
      accountId: 'acc_1007',
      accountName: '恒美医疗连锁',
      contactName: '施雨',
      contactPhone: '138-2211-5500',
      product: '丰麟云枢 · 客户域（渠道门户）',
      serialNo: 'FL-CRM-2026-0115',
      contractId: '',
      contractNo: '',
      issueType: 'COMPLAINT',
      priority: 'P2',
      description: '渠道门户登录后数据为空，客户对响应时效提出投诉。',
      source: 'PORTAL',
      status: 'PENDING',
      owner: '陈嘉禾',
      engineerId: '',
      engineerName: '',
      reportedAt: minutesAgo(520),
      respondedAt: '',
      escalated: true,
      escalatedAt: minutesAgo(430),
      escalationReason: '客户投诉且首次响应超时，升级至服务经理',
      records: [
        record('sr_6008_r1', 'ACCEPT', '门户受理', '客户提交投诉工单，标记客户投诉。', '系统', minutesAgo(520)),
        record('sr_6008_r2', 'ESCALATE', '超时升级', '首次响应超时 1 小时，升级至服务经理。', '系统', minutesAgo(430))
      ],
      parts: [],
      resolution: { type: '', solution: '', at: '' },
      followUp: null
    },
    {
      id: 'srv_6009',
      no: 'SR-2026-1209',
      accountId: 'acc_1008',
      accountName: '南方物流集团有限公司',
      contactName: '邓凯',
      contactPhone: '136-4400-8890',
      product: '丰麟云枢 · 供应链协同',
      serialNo: 'FL-SCM-2025-0518',
      contractId: 'sc_905',
      contractNo: 'SC-2026-0005',
      issueType: 'INCIDENT',
      priority: 'P3',
      description: '库存预警推送到期未触发，需核查消息队列。',
      source: 'PHONE',
      status: 'CLOSED',
      owner: '孙域',
      engineerId: 'eng_704',
      engineerName: '顾南舟',
      reportedAt: minutesAgo(10080),
      respondedAt: minutesAgo(10020),
      resolvedAt: minutesAgo(9200),
      closedAt: minutesAgo(9000),
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6009_r1', 'ACCEPT', '受理服务请求', '客户反馈库存预警未推送。', '孙域', minutesAgo(10080)),
        record('sr_6009_r2', 'SOLUTION', '登记解决方案', '重建消息订阅并补发近 24 小时预警。', '顾南舟', minutesAgo(9200)),
        record('sr_6009_r3', 'CLOSE', '工单关闭', '客户确认预警已恢复。', '孙域', minutesAgo(9000))
      ],
      parts: [],
      resolution: { type: 'REMOTE', solution: '重建消息订阅并补发预警，新增队列积压监控。', at: minutesAgo(9200) },
      followUp: { at: minutesAgo(8700), result: 'PARTIAL', satisfaction: 2, comment: '问题解决了，但过程沟通不顺畅，希望指定固定工程师。', actor: '孙域' }
    },
    {
      id: 'srv_6010',
      no: 'SR-2026-1210',
      accountId: 'acc_1002',
      accountName: '云启信息技术股份有限公司',
      contactName: '林双',
      contactPhone: '135-1188-3901',
      product: '丰麟云枢 · 财务共享（私有化）',
      serialNo: 'FL-FIN-2025-0928',
      contractId: 'sc_902',
      contractNo: 'SC-2026-0002',
      issueType: 'INCIDENT',
      priority: 'P1',
      description: '银企直联付款指令批量失败，日终对账无法执行。',
      source: 'PHONE',
      status: 'IN_PROGRESS',
      owner: '周牧',
      engineerId: 'eng_703',
      engineerName: '白露',
      reportedAt: minutesAgo(210),
      respondedAt: minutesAgo(190),
      escalated: true,
      escalatedAt: minutesAgo(45),
      escalationReason: 'P1 工单剩余时间不足，自动升级至二线专家',
      records: [
        record('sr_6010_r1', 'ACCEPT', '受理服务请求', '客户报障付款指令批量失败。', '周牧', minutesAgo(210)),
        record('sr_6010_r2', 'DISPATCH', '派单至白露', '财务域 L3 工程师接入。', '周牧', minutesAgo(195)),
        record('sr_6010_r3', 'START', '工程师开始处理', '排查银行前置机证书与签名服务。', '白露', minutesAgo(180)),
        record('sr_6010_r4', 'ESCALATE', 'SLA 预警升级', '剩余时限不足 20%，升级至二线专家并同步客户。', '系统', minutesAgo(45))
      ],
      parts: [],
      resolution: { type: '', solution: '', at: '' },
      followUp: null
    },
    {
      id: 'srv_6011',
      no: 'SR-2026-1211',
      accountId: 'acc_1009',
      accountName: '新岭能源集团股份有限公司',
      contactName: '段毅',
      contactPhone: '135-9900-8800',
      product: '丰麟云枢 · 预算与费控',
      serialNo: 'FL-BUD-2026-0108',
      contractId: '',
      contractNo: '',
      issueType: 'CONSULT',
      priority: 'P4',
      description: '预算版本冻结后仍可编辑，需确认权限配置是否缺失。',
      source: 'PORTAL',
      status: 'CANCELLED',
      owner: '赵一诺',
      engineerId: '',
      engineerName: '',
      reportedAt: minutesAgo(1500),
      respondedAt: '',
      escalated: false,
      escalationReason: '',
      records: [
        record('sr_6011_r1', 'ACCEPT', '门户受理', '客户提交预算权限咨询。', '系统', minutesAgo(1500)),
        record('sr_6011_r2', 'CANCEL', '客户取消', '客户内部确认是角色配置问题，撤销工单。', '赵一诺', minutesAgo(1400))
      ],
      parts: [],
      resolution: { type: '', solution: '', at: '' },
      followUp: null
    }
  ]

  const contracts = [
    {
      id: 'sc_901',
      no: 'SC-2026-0001',
      name: '华东智造 · 年度运维与现场服务',
      accountId: 'acc_1001',
      accountName: '华东智造集团有限公司',
      level: 'GOLD',
      startDate: dateAgo(348),
      endDate: dateLater(17),
      amount: 480000,
      responseHours: 2,
      resolveHours: 8,
      visitsIncluded: 12,
      visitsUsed: 9,
      owner: '林清',
      status: 'EXPIRING'
    },
    {
      id: 'sc_902',
      no: 'SC-2026-0002',
      name: '云启信息 · 云服务保障包',
      accountId: 'acc_1002',
      accountName: '云启信息技术股份有限公司',
      level: 'STRATEGIC',
      startDate: dateAgo(120),
      endDate: dateLater(245),
      amount: 620000,
      responseHours: 1,
      resolveHours: 4,
      visitsIncluded: 6,
      visitsUsed: 2,
      owner: '周牧',
      status: 'ACTIVE'
    },
    {
      id: 'sc_903',
      no: 'SC-2026-0003',
      name: '恒泰医疗 · GxP 合规运维',
      accountId: 'acc_1003',
      accountName: '恒泰医疗科技（上海）有限公司',
      level: 'SILVER',
      startDate: dateAgo(210),
      endDate: dateLater(155),
      amount: 260000,
      responseHours: 4,
      resolveHours: 12,
      visitsIncluded: 4,
      visitsUsed: 1,
      owner: '陈嘉禾',
      status: 'ACTIVE'
    },
    {
      id: 'sc_904',
      no: 'SC-2026-0004',
      name: '北方能源 · 合并报表专项支持',
      accountId: 'acc_1004',
      accountName: '北方能源控股集团',
      level: 'GOLD',
      startDate: dateAgo(300),
      endDate: dateLater(65),
      amount: 380000,
      responseHours: 2,
      resolveHours: 6,
      visitsIncluded: 8,
      visitsUsed: 5,
      owner: '林清',
      status: 'ACTIVE'
    },
    {
      id: 'sc_905',
      no: 'SC-2026-0005',
      name: '云岭教育 / 南方物流 · 标准服务包',
      accountId: 'acc_1006',
      accountName: '云岭教育科技集团',
      level: 'STANDARD',
      startDate: dateAgo(400),
      endDate: dateAgo(3),
      amount: 120000,
      responseHours: 8,
      resolveHours: 24,
      visitsIncluded: 2,
      visitsUsed: 2,
      owner: '赵一诺',
      status: 'EXPIRED'
    }
  ]

  const plans = [
    { id: 'mp_951', no: 'MP-2026-0101', contractId: 'sc_901', contractNo: 'SC-2026-0001', accountId: 'acc_1001', accountName: '华东智造集团有限公司', name: '季度现场巡检', frequency: 'QUARTERLY', lastDate: dateAgo(92), nextDate: dateLater(3), engineerName: '苏禾', status: 'PENDING', items: ['网关健康检查', '采集链路时延', '终端除尘', '备份校验'] },
    { id: 'mp_952', no: 'MP-2026-0102', contractId: 'sc_902', contractNo: 'SC-2026-0002', accountId: 'acc_1002', accountName: '云启信息技术股份有限公司', name: '月度远程健康检查', frequency: 'MONTHLY', lastDate: dateAgo(28), nextDate: dateLater(2), engineerName: '郑砚', status: 'PENDING', items: ['接口连通性', '任务队列积压', '容量水位'] },
    { id: 'mp_953', no: 'MP-2026-0103', contractId: 'sc_903', contractNo: 'SC-2026-0003', accountId: 'acc_1003', accountName: '恒泰医疗科技（上海）有限公司', name: 'GxP 半年审计支持', frequency: 'HALF_YEARLY', lastDate: dateAgo(180), nextDate: dateLater(4), engineerName: '白露', status: 'PENDING', items: ['审计追踪导出', '账号权限复核', '日志留存核查'] },
    { id: 'mp_954', no: 'MP-2026-0104', contractId: 'sc_904', contractNo: 'SC-2026-0004', accountId: 'acc_1004', accountName: '北方能源控股集团', name: '关账前性能巡检', frequency: 'MONTHLY', lastDate: dateAgo(35), nextDate: dateAgo(1), engineerName: '白露', status: 'OVERDUE', items: ['合并批次耗时', '数据库慢查询', '报表缓存命中率'] },
    { id: 'mp_955', no: 'MP-2026-0105', contractId: 'sc_901', contractNo: 'SC-2026-0001', accountId: 'acc_1001', accountName: '华东智造集团有限公司', name: '年度容灾演练', frequency: 'YEARLY', lastDate: dateAgo(320), nextDate: dateLater(45), engineerName: '许知遥', status: 'PENDING', items: ['主备切换', '数据一致性校验', '演练报告'] },
    { id: 'mp_956', no: 'MP-2026-0106', contractId: 'sc_902', contractNo: 'SC-2026-0002', accountId: 'acc_1002', accountName: '云启信息技术股份有限公司', name: '季度安全加固', frequency: 'QUARTERLY', lastDate: dateAgo(88), nextDate: dateAgo(4), engineerName: '郑砚', status: 'DONE', items: ['补丁核查', '弱口令扫描', '证书有效期'] }
  ]

  return { serviceRequests: requests, engineers, parts, serviceContracts: contracts, servicePlans: plans }
}
