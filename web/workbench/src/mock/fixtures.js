// 工作台演示数据：与 ecosystem/contracts/openapi/workbench.yaml 的响应结构保持一致
// 仅在 mock 模式（VITE_USE_MOCK=1 或 ?mock=1）下装载，真实环境仍走网关接口

import { SUITES, UNITS } from '../../../shared/suite-catalog'
import { createBillingSeed } from './billing-fixtures'

const manufacturing = SUITES.find(suite => suite.suiteCode === 'manufacturing')

export function createSeed() {
  return {
    user: { id: 'usr_zhangsan', username: 'zhangsan', displayName: '张三' },
    // unitCodes 用于 mock 的 GET /api/tenants/current/entitlements：
    // 示范集团按全量单元演示，制造示范租户按离散制造套件必选单元演示「未安装单元不展示」
    tenants: [
      {
        tenantId: 'tnt_demo',
        tenantName: '丰麟云创示范集团',
        roles: ['EMPLOYEE'],
        planCode: 'ULTIMATE',
        unitCodes: UNITS.map(unit => unit.unitCode)
      },
      {
        tenantId: 'tnt_second',
        tenantName: '丰麟云创制造示范',
        roles: ['EMPLOYEE'],
        planCode: 'PRO',
        // 制造示范租户：离散制造套件全量单元（必选 + 可选），用于演示套件识别与 KPI
        unitCodes: [...manufacturing.requiredUnits, ...manufacturing.optionalUnits]
      }
    ],
    todos: [
      {
        id: 'td_20261217001',
        title: '报销单 EXP202612010001 待审批',
        type: 'EXPENSE_APPROVAL',
        status: 'PENDING',
        priority: 'HIGH',
        unread: true,
        sourceApp: { appId: 'fl-exp', name: '丰麟云财务·费用报销' },
        applicant: '李思',
        amount: 4860.5,
        currency: 'CNY',
        submittedAt: '2026-12-17T01:20:00Z',
        dueAt: '2026-12-18T02:00:00Z',
        summary: '华东区域客户拜访差旅费用，含往返高铁与两晚住宿',
        detail: {
          fields: [
            { label: '报销单号', value: 'EXP202612010001' },
            { label: '费用类型', value: '差旅费' },
            { label: '所属部门', value: '华东大区 / 客户成功部' },
            { label: '费用归属期间', value: '2026-12' },
            { label: '预算科目', value: '销售费用 / 差旅费' }
          ],
          timeline: [
            { at: '2026-12-17T01:20:00Z', text: '李思 提交报销单' },
            { at: '2026-12-17T01:21:00Z', text: '系统校验发票与预算占用通过' }
          ],
          attachments: [
            { name: '高铁行程单.pdf', size: '182 KB' },
            { name: '酒店发票.pdf', size: '96 KB' }
          ]
        }
      },
      {
        id: 'td_20261217002',
        title: '报销单 EXP202612010002 待审批',
        type: 'EXPENSE_APPROVAL',
        status: 'PENDING',
        priority: 'MEDIUM',
        unread: true,
        sourceApp: { appId: 'fl-exp', name: '丰麟云财务·费用报销' },
        applicant: '王敏',
        amount: 1280,
        currency: 'CNY',
        submittedAt: '2026-12-16T09:40:00Z',
        dueAt: '2026-12-19T09:00:00Z',
        summary: '季度团队建设餐费，参与人数 12 人',
        detail: {
          fields: [
            { label: '报销单号', value: 'EXP202612010002' },
            { label: '费用类型', value: '业务招待费' },
            { label: '所属部门', value: '研发中心 / 平台研发部' },
            { label: '费用归属期间', value: '2026-12' },
            { label: '预算科目', value: '管理费用 / 团队建设' }
          ],
          timeline: [{ at: '2026-12-16T09:40:00Z', text: '王敏 提交报销单' }],
          attachments: [{ name: '餐饮发票.pdf', size: '74 KB' }]
        }
      },
      {
        id: 'td_20261216011',
        title: '合同 CR-2026-018 待会签',
        type: 'SYSTEM_TASK',
        status: 'PENDING',
        priority: 'HIGH',
        unread: true,
        sourceApp: { appId: 'fl-ctr', name: '丰麟云合同' },
        applicant: '陈涛',
        amount: null,
        currency: null,
        submittedAt: '2026-12-16T03:10:00Z',
        dueAt: '2026-12-18T10:00:00Z',
        summary: '智能制造整体解决方案合同，法务与财务并行会签',
        detail: {
          fields: [
            { label: '合同编号', value: 'CR-2026-018' },
            { label: '客户名称', value: '华东智造股份有限公司' },
            { label: '合同金额', value: '¥ 3,860,000.00' },
            { label: '会签节点', value: '法务 → 财务 → 商务' }
          ],
          timeline: [
            { at: '2026-12-16T03:10:00Z', text: '陈涛 发起合同会签' },
            { at: '2026-12-16T05:22:00Z', text: '法务 已通过，等待财务会签' }
          ],
          attachments: [{ name: '合同正文.pdf', size: '1.2 MB' }]
        }
      },
      {
        id: 'td_20261216012',
        title: '新员工入职办理（3 人）',
        type: 'SYSTEM_TASK',
        status: 'PENDING',
        priority: 'MEDIUM',
        unread: false,
        sourceApp: { appId: 'fl-hcm', name: '丰麟云人力·组织人事' },
        applicant: '人力资源部',
        amount: null,
        currency: null,
        submittedAt: '2026-12-16T02:00:00Z',
        dueAt: '2026-12-20T02:00:00Z',
        summary: '入职日期 2026-12-21，需完成账号开通、工位与设备准备',
        detail: {
          fields: [
            { label: '批次', value: '2026-12 社招第三批' },
            { label: '入职人数', value: '3 人' },
            { label: '所属部门', value: '平台研发部 2 人 / 客户成功部 1 人' },
            { label: '入职日期', value: '2026-12-21' }
          ],
          timeline: [{ at: '2026-12-16T02:00:00Z', text: '人力资源部 发起入职协同任务' }],
          attachments: []
        }
      },
      {
        id: 'td_20261216013',
        title: '供应商准入资料复核',
        type: 'SYSTEM_TASK',
        status: 'PENDING',
        priority: 'LOW',
        unread: false,
        sourceApp: { appId: 'fl-scm', name: '丰麟云供应链' },
        applicant: '采购中心',
        amount: null,
        currency: null,
        submittedAt: '2026-12-15T08:30:00Z',
        dueAt: '2026-12-22T08:30:00Z',
        summary: '供应商「宁波精工」资质年审材料待复核',
        detail: {
          fields: [
            { label: '供应商', value: '宁波精工机械有限公司' },
            { label: '准入类型', value: '年度资质复核' },
            { label: '资料份数', value: '5 份' }
          ],
          timeline: [{ at: '2026-12-15T08:30:00Z', text: '采购中心 提交复核任务' }],
          attachments: [{ name: '资质材料.zip', size: '3.4 MB' }]
        }
      },
      {
        id: 'td_20261215021',
        title: '报销单 EXP202612010003 待审批',
        type: 'EXPENSE_APPROVAL',
        status: 'PENDING',
        priority: 'LOW',
        unread: false,
        sourceApp: { appId: 'fl-exp', name: '丰麟云财务·费用报销' },
        applicant: '赵敏',
        amount: 268,
        currency: 'CNY',
        submittedAt: '2026-12-15T07:12:00Z',
        dueAt: '2026-12-21T07:12:00Z',
        summary: '办公用品采购，含键盘与显示器支架',
        detail: {
          fields: [
            { label: '报销单号', value: 'EXP202612010003' },
            { label: '费用类型', value: '办公费' },
            { label: '所属部门', value: '综合管理部' },
            { label: '预算科目', value: '管理费用 / 办公费' }
          ],
          timeline: [{ at: '2026-12-15T07:12:00Z', text: '赵敏 提交报销单' }],
          attachments: [{ name: '采购发票.pdf', size: '58 KB' }]
        }
      },
      {
        id: 'td_20261214031',
        title: '报销单 EXP202612010004 已通过',
        type: 'EXPENSE_APPROVAL',
        status: 'APPROVED',
        priority: 'MEDIUM',
        unread: false,
        sourceApp: { appId: 'fl-exp', name: '丰麟云财务·费用报销' },
        applicant: '刘洋',
        amount: 960,
        currency: 'CNY',
        submittedAt: '2026-12-14T02:26:00Z',
        dueAt: null,
        summary: '客户现场支持差旅费',
        detail: {
          fields: [
            { label: '报销单号', value: 'EXP202612010004' },
            { label: '费用类型', value: '差旅费' },
            { label: '审批结果', value: '通过' }
          ],
          timeline: [
            { at: '2026-12-14T02:26:00Z', text: '刘洋 提交报销单' },
            { at: '2026-12-14T06:02:00Z', text: '张三 审批通过' }
          ],
          attachments: []
        }
      },
      {
        id: 'td_20261213041',
        title: '数据看板导出权限申请',
        type: 'SYSTEM_TASK',
        status: 'APPROVED',
        priority: 'LOW',
        unread: false,
        sourceApp: { appId: 'fl-oa', name: '丰麟云协同' },
        applicant: '周琳',
        amount: null,
        currency: null,
        submittedAt: '2026-12-13T01:15:00Z',
        dueAt: null,
        summary: '申请「经营分析看板」导出权限，有效期 90 天',
        detail: {
          fields: [
            { label: '申请人', value: '周琳' },
            { label: '申请权限', value: 'bi.dashboard.export' },
            { label: '有效期', value: '90 天' }
          ],
          timeline: [
            { at: '2026-12-13T01:15:00Z', text: '周琳 提交权限申请' },
            { at: '2026-12-13T02:40:00Z', text: '张三 审批通过' }
          ],
          attachments: []
        }
      },
      {
        id: 'td_20261212051',
        title: '报销单 EXP202612010005 已驳回',
        type: 'EXPENSE_APPROVAL',
        status: 'REJECTED',
        priority: 'HIGH',
        unread: false,
        sourceApp: { appId: 'fl-exp', name: '丰麟云财务·费用报销' },
        applicant: '孙浩',
        amount: 12800,
        currency: 'CNY',
        submittedAt: '2026-12-12T03:05:00Z',
        dueAt: null,
        summary: '设备采购费用，缺少三家比价材料',
        detail: {
          fields: [
            { label: '报销单号', value: 'EXP202612010005' },
            { label: '费用类型', value: '设备采购' },
            { label: '驳回原因', value: '缺少三家供应商比价材料，请补充后重新提交' }
          ],
          timeline: [
            { at: '2026-12-12T03:05:00Z', text: '孙浩 提交报销单' },
            { at: '2026-12-12T08:31:00Z', text: '张三 驳回' }
          ],
          attachments: []
        }
      }
    ],
    messages: [
      {
        id: 'msg_001',
        category: 'APPROVAL',
        title: '你有 2 笔费用报销待审批',
        body: '费用报销 EXP202612010001、EXP202612010002 已进入你的审批队列，请在 24 小时内处理。',
        level: 'HIGH',
        read: false,
        createdAt: '2026-12-17T01:25:00Z',
        link: '/workbench/todos'
      },
      {
        id: 'msg_002',
        category: 'APPROVAL',
        title: '合同 CR-2026-018 法务会签已通过',
        body: '法务节点已通过，当前流转至财务会签，请在待办中心查看详情。',
        level: 'NORMAL',
        read: false,
        createdAt: '2026-12-16T05:24:00Z',
        link: '/workbench/todos'
      },
      {
        id: 'msg_003',
        category: 'SYSTEM',
        title: '丰麟云数据 已纳入你的应用工作台',
        body: '租户管理员已为「丰麟云创示范集团」订阅丰麟云数据，入口已出现在应用中心。',
        level: 'NORMAL',
        read: false,
        createdAt: '2026-12-16T02:10:00Z',
        link: '/workbench/apps'
      },
      {
        id: 'msg_004',
        category: 'SECURITY',
        title: '检测到新设备登录',
        body: '你的账号于 2026-12-16 09:12 在新设备（Chrome / 上海）登录，若非本人操作请立即修改密码。',
        level: 'HIGH',
        read: false,
        createdAt: '2026-12-16T01:12:00Z',
        link: '/workbench/messages'
      },
      {
        id: 'msg_005',
        category: 'ANNOUNCEMENT',
        title: '2026 年度费用报销截止提醒',
        body: '2026 年度费用单据请在 12 月 28 日前完成提交与审批，逾期将计入下一财年预算。',
        level: 'NORMAL',
        read: false,
        createdAt: '2026-12-15T06:00:00Z',
        link: '/apps/expense'
      },
      {
        id: 'msg_006',
        category: 'ANNOUNCEMENT',
        title: '丰麟云枢 v0.2 工作台灰度说明',
        body: '统一待办、消息中心与应用中心已开放灰度，欢迎反馈使用体验。',
        level: 'LOW',
        read: true,
        createdAt: '2026-12-14T09:30:00Z',
        link: '/workbench'
      },
      {
        id: 'msg_007',
        category: 'SYSTEM',
        title: '费用应用已升级至 0.1.2',
        body: '本次升级优化了报销单列表加载性能与移动端适配。',
        level: 'LOW',
        read: true,
        createdAt: '2026-12-13T08:00:00Z',
        link: '/apps/expense'
      },
      {
        id: 'msg_008',
        category: 'SECURITY',
        title: '密码将在 14 天后到期',
        body: '企业安全策略要求每 90 天更换一次密码，请提前完成修改。',
        level: 'NORMAL',
        read: true,
        createdAt: '2026-12-12T03:20:00Z',
        link: '/workbench/messages'
      }
    ],
    apps: [
      {
        appId: 'fl-exp',
        name: '丰麟云财务·费用报销',
        brand: '丰麟云财务',
        domain: 'EXP',
        description: '报销申请、借款、预算占用与审批',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/expense',
        lastUsedAt: '2026-12-17T00:40:00Z'
      },
      {
        appId: 'fl-hcm',
        name: '丰麟云人力·组织人事',
        brand: '丰麟云人力',
        domain: 'HCM',
        description: '组织架构、编制、员工花名册、入转调离与通讯录',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/hcm',
        lastUsedAt: '2026-12-16T02:00:00Z'
      },
      {
        appId: 'fl-fin',
        name: '丰麟云财务·财务会计',
        brand: '丰麟云财务',
        domain: 'FIN',
        description: '会计科目、凭证处理、期间关账与资产负债表/利润表/现金流量表',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/fin',
        lastUsedAt: '2026-12-16T08:30:00Z'
      },
      {
        appId: 'fl-scm',
        name: '丰麟云供应链',
        brand: '丰麟云供应链',
        domain: 'SCM',
        description: '供应商准入与绩效、请购/询比价/采购订单/收货退货、库存调拨盘点与安全库存预警',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/scm?tab=supplier',
        lastUsedAt: '2026-12-16T06:20:00Z'
      },
      {
        appId: 'fl-crm',
        name: '丰麟云客户',
        brand: '丰麟云客户',
        domain: 'CRM',
        description: '客户 360、线索与商机、报价与销售合同',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/crm?tab=account',
        lastUsedAt: null
      },
      {
        appId: 'fl-prj',
        name: '丰麟云项目',
        brand: '丰麟云项目',
        domain: 'PRJ',
        description: '项目立项、计划、工时与交付管理',
        subscription: 'SUBSCRIBED',
        availability: 'PLANNED',
        entryPath: null,
        lastUsedAt: null
      },
      {
        appId: 'fl-oa',
        name: '丰麟云协同·协同办公',
        brand: '丰麟云协同',
        domain: 'OA',
        description: '协同首页、公告与已读回执、文档库与版本、会议室预约与纪要、日程与任务协作',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/oac',
        lastUsedAt: null
      },
      {
        appId: 'fl-ctr',
        name: '丰麟云合同·合同全生命周期',
        brand: '丰麟云合同',
        domain: 'CTR',
        description: '合同起草、审批、签署、变更续签、履约里程碑与到期归档',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/grc',
        lastUsedAt: null
      },
      {
        appId: 'fl-pay',
        name: '丰麟云人力·薪酬与个税',
        brand: '丰麟云人力',
        domain: 'PAY',
        description: '薪资档案、薪资项目与社保、算薪向导、工资表、工资条、个税与银行代发',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/pay',
        lastUsedAt: null
      },
      {
        appId: 'fl-bi',
        name: '丰麟云数据',
        brand: '丰麟云数据',
        domain: 'BIA',
        description: '自助分析、指标看板与订阅',
        subscription: 'SUBSCRIBED',
        availability: 'PLANNED',
        entryPath: null,
        lastUsedAt: null
      },
      {
        appId: 'fl-ai',
        name: '丰麟云智能',
        brand: '丰麟云智能',
        domain: 'AIA',
        description: '经营预测、风险预警、智能审单与智能问答',
        subscription: 'SUBSCRIBED',
        availability: 'PLANNED',
        entryPath: null,
        lastUsedAt: null
      },
      {
        appId: 'fl-cln',
        name: '丰麟云医疗·门诊诊疗',
        brand: '丰麟云医疗',
        domain: 'CLN',
        description: '患者主索引与查重合并、号源与挂号、签到分诊叫号、医嘱与门诊病历、检验影像、医疗收费与医保结算',
        subscription: 'SUBSCRIBED',
        availability: 'READY',
        entryPath: '/apps/cln?tab=overview',
        lastUsedAt: null
      },
      {
        appId: 'fl-asset',
        name: '丰麟云资产',
        brand: '丰麟云资产',
        domain: 'AST',
        description: '固定资产台账、折旧与盘点',
        subscription: 'NOT_SUBSCRIBED',
        availability: 'PLANNED',
        entryPath: null,
        lastUsedAt: null
      },
      {
        appId: 'fl-mkt',
        name: '丰麟云营销',
        brand: '丰麟云营销',
        domain: 'MKT',
        description: '市场活动、线索培育与投放分析',
        subscription: 'NOT_SUBSCRIBED',
        availability: 'PLANNED',
        entryPath: null,
        lastUsedAt: null
      },
      {
        appId: 'fl-qms',
        name: '丰麟云质量',
        brand: '丰麟云质量',
        domain: 'QMS',
        description: '质量检验、不合格品与质量追溯',
        subscription: 'NOT_SUBSCRIBED',
        availability: 'PLANNED',
        entryPath: null,
        lastUsedAt: null
      }
    ],
    activities: [
      {
        id: 'act_001',
        appId: 'fl-exp',
        appName: '丰麟云财务·费用报销',
        actor: '李思',
        action: '提交报销单 EXP202612010001',
        objectId: 'EXP202612010001',
        occurredAt: '2026-12-17T01:20:00Z'
      },
      {
        id: 'act_002',
        appId: 'fl-ctr',
        appName: '丰麟云合同',
        actor: '法务 王敏',
        action: '通过合同 CR-2026-018 法务会签',
        objectId: 'CR-2026-018',
        occurredAt: '2026-12-16T05:22:00Z'
      },
      {
        id: 'act_003',
        appId: 'fl-hcm',
        appName: '丰麟云人力·组织人事',
        actor: '人力资源部',
        action: '发起新员工入职办理任务',
        objectId: 'ONB-2026-12',
        occurredAt: '2026-12-16T02:00:00Z'
      },
      {
        id: 'act_004',
        appId: 'fl-scm',
        appName: '丰麟云供应链',
        actor: '采购中心',
        action: '提交供应商年度资质复核',
        objectId: 'SUP-2026-088',
        occurredAt: '2026-12-15T08:30:00Z'
      },
      {
        id: 'act_005',
        appId: 'fl-exp',
        appName: '丰麟云财务·费用报销',
        actor: '张三',
        action: '通过报销单 EXP202612010004',
        objectId: 'EXP202612010004',
        occurredAt: '2026-12-14T06:02:00Z'
      }
    ],
    expenseReports: [
      { id: 'er_001', reportNo: 'EXP202612010001', applicant: '李思', amount: 4860.5, currency: 'CNY', category: 'TRAVEL', status: 'PENDING', submittedAt: '2026-12-17T01:20:00Z' },
      { id: 'er_002', reportNo: 'EXP202612010002', applicant: '王敏', amount: 1280, currency: 'CNY', category: 'MEAL', status: 'PENDING', submittedAt: '2026-12-16T09:40:00Z' },
      { id: 'er_003', reportNo: 'EXP202612010004', applicant: '刘洋', amount: 960, currency: 'CNY', category: 'TRAVEL', status: 'APPROVED', submittedAt: '2026-12-14T02:26:00Z' }
    ],
    // 订阅/账单/发票演示数据（P6 计费自助）：按 tenantId 索引
    billing: createBillingSeed()
  }
}
