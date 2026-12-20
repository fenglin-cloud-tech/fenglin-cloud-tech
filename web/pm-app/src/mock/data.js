// 项目域演示数据：项目、WBS 任务、里程碑、基线、资源计划、预算、工时、问题风险、变更、成本、收入与开票计划
// 数据仅用于 mock 模式；真实模式由 /api/pm/** 提供，字段经 backend.js 适配
import { createConstructionSeed } from './constructionData'

function pad(value) {
  return String(value).padStart(2, '0')
}

function dateText(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function dateOffset(days) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  return dateText(date)
}

function offset(days, hour = 9) {
  const date = new Date()
  date.setDate(date.getDate() + days)
  date.setHours(hour, 20, 0, 0)
  return `${dateText(date)}T${pad(hour)}:20:00`
}

function weekStartOf(value = dateText(new Date())) {
  const date = new Date(`${value}T00:00:00`)
  const weekday = date.getDay() || 7
  date.setDate(date.getDate() - (weekday - 1))
  return dateText(date)
}

function weekDay(weekStart, index) {
  const date = new Date(`${weekStart}T00:00:00`)
  date.setDate(date.getDate() + index)
  return dateText(date)
}

const CURRENT_WEEK = weekStartOf()
const LAST_WEEK = weekDay(CURRENT_WEEK, -7)

export const PROJECT_MANAGERS = ['林清', '周牧', '陈嘉禾', '赵一诺', '孙域', '许诺']
export const TASK_OWNERS = ['林清', '周牧', '陈嘉禾', '赵一诺', '孙域', '许诺', '沈珂', '罗敏']

export function createSeed() {
  const projects = [
    {
      id: 'prj_1001',
      no: 'PRJ-2026-0101',
      code: 'HD-IMS-HUB',
      name: '华东智造 · 丰麟云枢数字化中枢实施',
      type: 'IMPLEMENTATION',
      customer: '华东智造集团有限公司',
      manager: '林清',
      department: '交付中心',
      status: 'ACTIVE',
      priority: 'HIGH',
      health: 'YELLOW',
      startDate: dateOffset(-90),
      endDate: dateOffset(86),
      progress: 62,
      contractAmount: 2860000,
      budgetAmount: 1980000,
      description: '以丰麟云枢统一工作台替换客户既有六套分散系统，完成组织、财务、供应链与客户域的集成上线。',
      objective: '2027 年一季度前完成集团总部与两家工厂的统一工作台切换，关键业务单据线上化率 ≥ 92%。',
      scope: '统一身份与权限、费用与财务共享、供应链采购与库存、客户与合同管理、经营分析看板。',
      deliverables: [
        '业务蓝图与需求规格说明书',
        '统一工作台与六个业务域上线',
        '主数据标准与迁移报告',
        'UAT 测试报告与验收证书'
      ],
      acceptance: '以里程碑验收为口径：需求蓝图确认、核心模块上线、项目终验三次签署，缺陷遗留不超过 2 个中危。',
      members: [
        { name: '林清', role: '项目经理', allocation: 1 },
        { name: '陈嘉禾', role: '实施顾问', allocation: 0.8 },
        { name: '沈珂', role: '开发工程师', allocation: 1 },
        { name: '罗敏', role: '测试工程师', allocation: 0.6 }
      ],
      approver: '赵一诺',
      approval: { at: offset(-92, 10), comment: '立项材料完整，资源与预算匹配年度交付计划，同意立项。' },
      tags: ['战略客户', '集团级', '多域集成'],
      createdAt: offset(-96, 9),
      updatedAt: offset(-1, 17)
    },
    {
      id: 'prj_1002',
      no: 'PRJ-2026-0102',
      code: 'YQ-FSSC-2',
      name: '云启信息 · 财务共享平台二期升级',
      type: 'IMPLEMENTATION',
      customer: '云启信息技术股份有限公司',
      manager: '周牧',
      department: '行业解决方案部',
      status: 'PENDING_APPROVAL',
      priority: 'HIGH',
      health: 'GREEN',
      startDate: dateOffset(6),
      endDate: dateOffset(156),
      progress: 0,
      contractAmount: 1680000,
      budgetAmount: 1260000,
      description: '在一期财务共享基础上扩展税务、预算与资金模块，打通客户合同到开票回款全链路。',
      objective: '实现费用、应付、税务、预算四域一体化，月结周期由 9 天压缩至 4 天。',
      scope: '税务管理、全面预算、资金计划、合同开票联动与经营分析。',
      deliverables: ['二期蓝图方案', '税务与预算模块上线', '月结提速验证报告', '运维交接手册'],
      acceptance: '月结周期与开票准确率两项指标达标，并通过客户信息中心安全测评。',
      members: [
        { name: '周牧', role: '项目经理', allocation: 1 },
        { name: '许诺', role: '实施顾问', allocation: 0.9 },
        { name: '孙域', role: '开发工程师', allocation: 1 }
      ],
      approver: '赵一诺',
      approval: { at: '', comment: '' },
      tags: ['老客户扩展', '财务共享'],
      createdAt: offset(-8, 11),
      updatedAt: offset(-2, 16)
    },
    {
      id: 'prj_1003',
      no: 'PRJ-2026-0103',
      code: 'HUB-3.0',
      name: '丰麟云枢 3.0 · 统一工作台研发',
      type: 'RND',
      customer: '内部研发',
      manager: '陈嘉禾',
      department: '产品研发中心',
      status: 'ACTIVE',
      priority: 'MEDIUM',
      health: 'GREEN',
      startDate: dateOffset(-150),
      endDate: dateOffset(120),
      progress: 48,
      contractAmount: 0,
      budgetAmount: 3600000,
      description: '统一工作台 3.0 架构升级，落地微前端装载、统一待办与跨域搜索能力。',
      objective: '完成工作台 3.0 版本发布，微应用平均装载时间低于 800ms，支持 20 个业务域接入。',
      scope: '微前端运行时、应用清单服务、统一待办中心、跨域搜索与工作台设计系统。',
      deliverables: ['工作台 3.0 设计系统', '微前端运行时与 SDK', '统一待办与搜索服务', '接入指南'],
      acceptance: '通过性能基线与安全评审，完成三个业务域试点接入。',
      members: [
        { name: '陈嘉禾', role: '研发负责人', allocation: 1 },
        { name: '沈珂', role: '前端工程师', allocation: 0.7 },
        { name: '孙域', role: '后端工程师', allocation: 0.6 }
      ],
      approver: '赵一诺',
      approval: { at: offset(-152, 10), comment: '列入年度研发计划，同意按里程碑推进。' },
      tags: ['内部研发', '平台能力'],
      createdAt: offset(-158, 9),
      updatedAt: offset(-3, 15)
    },
    {
      id: 'prj_1004',
      no: 'PRJ-2026-0104',
      code: 'BF-MUN-OPS',
      name: '北方市政集团 · 信创迁移与运维服务',
      type: 'OPS',
      customer: '北方市政集团有限公司',
      manager: '赵一诺',
      department: '运维服务部',
      status: 'APPROVED',
      priority: 'MEDIUM',
      health: 'GREEN',
      startDate: dateOffset(16),
      endDate: dateOffset(380),
      progress: 0,
      contractAmount: 960000,
      budgetAmount: 620000,
      description: '完成信创环境适配与年度运维托管，覆盖 12 个业务系统的巡检、备份与应急响应。',
      objective: '年度可用性 ≥ 99.9%，重大故障 30 分钟内响应。',
      scope: '信创适配、监控告警、备份容灾与驻场运维。',
      deliverables: ['信创适配报告', '监控告警体系', '年度运维报告'],
      acceptance: '按季度服务评价，年度可用性与响应时效双达标。',
      members: [
        { name: '赵一诺', role: '服务经理', allocation: 0.6 },
        { name: '许诺', role: '运维工程师', allocation: 0.8 }
      ],
      approver: '林清',
      approval: { at: offset(-5, 14), comment: '服务范围与报价匹配，同意立项并进入合同签署。' },
      tags: ['运维服务', '信创'],
      createdAt: offset(-20, 10),
      updatedAt: offset(-5, 14)
    },
    {
      id: 'prj_1005',
      no: 'PRJ-2026-0105',
      code: 'YY-DATA-1',
      name: '仁和医院集团 · 数据中台一期',
      type: 'IMPLEMENTATION',
      customer: '仁和医院集团',
      manager: '孙域',
      department: '行业解决方案部',
      status: 'ON_HOLD',
      priority: 'HIGH',
      health: 'RED',
      startDate: dateOffset(-120),
      endDate: dateOffset(48),
      progress: 35,
      contractAmount: 1240000,
      budgetAmount: 980000,
      description: '建设医院集团数据中台，整合 HIS、EMR 与运营数据，支撑 DRG 分析与经营决策。',
      objective: '完成三个院区数据接入与 DRG 分析主题上线。',
      scope: '数据标准、主数据治理、数据仓库与 DRG 分析看板。',
      deliverables: ['数据标准与治理方案', '数据中台环境', 'DRG 分析看板'],
      acceptance: '数据准确率 ≥ 99%，三个院区数据按日更新。',
      members: [
        { name: '孙域', role: '项目经理', allocation: 0.8 },
        { name: '陈嘉禾', role: '数据架构师', allocation: 0.5 }
      ],
      approver: '林清',
      approval: { at: offset(-124, 10), comment: '同意立项，需重点关注院方接口配合进度。' },
      tags: ['医疗行业', '数据中台', '风险项目'],
      createdAt: offset(-130, 9),
      updatedAt: offset(-4, 11)
    },
    {
      id: 'prj_1006',
      no: 'PRJ-2025-0092',
      code: 'LS-RETAIL-POC',
      name: '零售连锁 · 门店数字化试点',
      type: 'CONSULTING',
      customer: '悦邻零售连锁',
      manager: '周牧',
      department: '企业服务部',
      status: 'CLOSED',
      priority: 'LOW',
      health: 'GREEN',
      startDate: dateOffset(-260),
      endDate: dateOffset(-40),
      progress: 100,
      contractAmount: 380000,
      budgetAmount: 300000,
      description: '门店数字化试点咨询，输出门店运营与会员体系数字化方案。',
      objective: '完成 8 家试点门店的方案验证与投资回报测算。',
      scope: '门店运营诊断、会员体系设计、数字化选型建议。',
      deliverables: ['门店数字化诊断报告', '会员体系设计', '选型与投资回报测算'],
      acceptance: '客户战略委员会评审通过即视为验收。',
      members: [
        { name: '周牧', role: '项目负责人', allocation: 0.5 },
        { name: '许诺', role: '咨询顾问', allocation: 0.8 }
      ],
      approver: '赵一诺',
      approval: { at: offset(-262, 10), comment: '小规模试点，按咨询项目立项。' },
      tags: ['已结项', '咨询'],
      createdAt: offset(-270, 9),
      updatedAt: offset(-38, 16)
    },
    {
      id: 'prj_1007',
      no: 'PRJ-2026-0107',
      code: 'NY-IOT-POC',
      name: '能源集团 · 设备物联试点',
      type: 'RND',
      customer: '国信能源集团',
      manager: '许诺',
      department: '产品研发中心',
      status: 'DRAFT',
      priority: 'LOW',
      health: 'GREEN',
      startDate: dateOffset(30),
      endDate: dateOffset(150),
      progress: 0,
      contractAmount: 460000,
      budgetAmount: 380000,
      description: '设备物联与预测性维护试点，验证边缘采集与算法预警能力。',
      objective: '完成 30 台关键设备接入，预警准确率达到 85%。',
      scope: '边缘网关、设备模型、预警算法与试点看板。',
      deliverables: ['试点技术方案', '设备接入与预警验证', '试点总结'],
      acceptance: '预警准确率与接入设备数达标。',
      members: [
        { name: '许诺', role: '项目负责人', allocation: 0.5 },
        { name: '孙域', role: '算法工程师', allocation: 0.4 }
      ],
      approver: '',
      approval: { at: '', comment: '' },
      tags: ['试点', '物联网'],
      createdAt: offset(-2, 10),
      updatedAt: offset(0, 9)
    }
  ]

  const tasks = [
    // prj_1001
    { id: 'tsk_1001_1', projectId: 'prj_1001', parentId: '', wbs: '1', name: '项目启动与现状调研', owner: '林清', status: 'DONE', priority: 'HIGH', startDate: dateOffset(-88), endDate: dateOffset(-72), progress: 100, estimateHours: 96, actualHours: 104, milestoneId: 'ms_1001_1', dependsOn: [] },
    { id: 'tsk_1001_2', projectId: 'prj_1001', parentId: 'tsk_1001_1', wbs: '1.1', name: '业务蓝图与流程梳理', owner: '陈嘉禾', status: 'DONE', priority: 'HIGH', startDate: dateOffset(-82), endDate: dateOffset(-60), progress: 100, estimateHours: 160, actualHours: 172, milestoneId: 'ms_1001_1', dependsOn: [] },
    { id: 'tsk_1001_3', projectId: 'prj_1001', parentId: 'tsk_1001_1', wbs: '1.2', name: '需求规格确认与签署', owner: '陈嘉禾', status: 'DONE', priority: 'HIGH', startDate: dateOffset(-62), endDate: dateOffset(-50), progress: 100, estimateHours: 72, actualHours: 68, milestoneId: 'ms_1001_1', dependsOn: ['tsk_1001_2'] },
    { id: 'tsk_1001_4', projectId: 'prj_1001', parentId: '', wbs: '2', name: '平台基础环境搭建', owner: '沈珂', status: 'DONE', priority: 'HIGH', startDate: dateOffset(-56), endDate: dateOffset(-36), progress: 100, estimateHours: 120, actualHours: 128, milestoneId: 'ms_1001_1', dependsOn: ['tsk_1001_3'] },
    { id: 'tsk_1001_5', projectId: 'prj_1001', parentId: 'tsk_1001_4', wbs: '2.1', name: '租户、组织与权限初始化', owner: '沈珂', status: 'DONE', priority: 'MEDIUM', startDate: dateOffset(-54), endDate: dateOffset(-44), progress: 100, estimateHours: 48, actualHours: 52, milestoneId: 'ms_1001_1', dependsOn: [] },
    { id: 'tsk_1001_6', projectId: 'prj_1001', parentId: 'tsk_1001_4', wbs: '2.2', name: '统一网关与单点登录联调', owner: '沈珂', status: 'DOING', priority: 'HIGH', startDate: dateOffset(-45), endDate: dateOffset(-8), progress: 78, estimateHours: 96, actualHours: 82, milestoneId: 'ms_1001_2', dependsOn: ['tsk_1001_5'] },
    { id: 'tsk_1001_7', projectId: 'prj_1001', parentId: '', wbs: '3', name: '核心业务模块实施', owner: '陈嘉禾', status: 'DOING', priority: 'HIGH', startDate: dateOffset(-40), endDate: dateOffset(20), progress: 58, estimateHours: 480, actualHours: 336, milestoneId: 'ms_1001_2', dependsOn: ['tsk_1001_6'] },
    { id: 'tsk_1001_8', projectId: 'prj_1001', parentId: 'tsk_1001_7', wbs: '3.1', name: '费用与财务共享模块', owner: '陈嘉禾', status: 'DOING', priority: 'HIGH', startDate: dateOffset(-38), endDate: dateOffset(2), progress: 72, estimateHours: 160, actualHours: 124, milestoneId: 'ms_1001_2', dependsOn: [] },
    { id: 'tsk_1001_9', projectId: 'prj_1001', parentId: 'tsk_1001_7', wbs: '3.2', name: '供应链采购与库存模块', owner: '沈珂', status: 'DOING', priority: 'MEDIUM', startDate: dateOffset(-30), endDate: dateOffset(12), progress: 46, estimateHours: 180, actualHours: 108, milestoneId: 'ms_1001_2', dependsOn: [] },
    { id: 'tsk_1001_10', projectId: 'prj_1001', parentId: 'tsk_1001_7', wbs: '3.3', name: '客户与合同模块', owner: '罗敏', status: 'REVIEW', priority: 'MEDIUM', startDate: dateOffset(-26), endDate: dateOffset(4), progress: 88, estimateHours: 140, actualHours: 116, milestoneId: 'ms_1001_2', dependsOn: [] },
    { id: 'tsk_1001_11', projectId: 'prj_1001', parentId: '', wbs: '4', name: '数据迁移与切换', owner: '沈珂', status: 'TODO', priority: 'HIGH', startDate: dateOffset(18), endDate: dateOffset(46), progress: 0, estimateHours: 200, actualHours: 0, milestoneId: 'ms_1001_3', dependsOn: ['tsk_1001_10'] },
    { id: 'tsk_1001_12', projectId: 'prj_1001', parentId: 'tsk_1001_11', wbs: '4.1', name: '主数据清洗与迁移演练', owner: '沈珂', status: 'TODO', priority: 'HIGH', startDate: dateOffset(18), endDate: dateOffset(38), progress: 0, estimateHours: 120, actualHours: 0, milestoneId: 'ms_1001_3', dependsOn: [] },
    { id: 'tsk_1001_13', projectId: 'prj_1001', parentId: '', wbs: '5', name: '测试与验收', owner: '罗敏', status: 'TODO', priority: 'HIGH', startDate: dateOffset(44), endDate: dateOffset(72), progress: 0, estimateHours: 180, actualHours: 0, milestoneId: 'ms_1001_3', dependsOn: ['tsk_1001_11'] },
    { id: 'tsk_1001_14', projectId: 'prj_1001', parentId: 'tsk_1001_13', wbs: '5.1', name: 'UAT 与上线演练', owner: '罗敏', status: 'TODO', priority: 'MEDIUM', startDate: dateOffset(48), endDate: dateOffset(66), progress: 0, estimateHours: 96, actualHours: 0, milestoneId: 'ms_1001_3', dependsOn: [] },
    { id: 'tsk_1001_15', projectId: 'prj_1001', parentId: '', wbs: '6', name: '项目验收与移交', owner: '林清', status: 'TODO', priority: 'MEDIUM', startDate: dateOffset(74), endDate: dateOffset(86), progress: 0, estimateHours: 64, actualHours: 0, milestoneId: 'ms_1001_3', dependsOn: ['tsk_1001_13'] },
    // prj_1002
    { id: 'tsk_1002_1', projectId: 'prj_1002', parentId: '', wbs: '1', name: '二期蓝图与范围确认', owner: '周牧', status: 'TODO', priority: 'HIGH', startDate: dateOffset(6), endDate: dateOffset(30), progress: 0, estimateHours: 120, actualHours: 0, milestoneId: 'ms_1002_1', dependsOn: [] },
    { id: 'tsk_1002_2', projectId: 'prj_1002', parentId: '', wbs: '2', name: '税务与预算模块实施', owner: '许诺', status: 'TODO', priority: 'HIGH', startDate: dateOffset(24), endDate: dateOffset(96), progress: 0, estimateHours: 320, actualHours: 0, milestoneId: 'ms_1002_2', dependsOn: ['tsk_1002_1'] },
    { id: 'tsk_1002_3', projectId: 'prj_1002', parentId: '', wbs: '3', name: '月结提速验证', owner: '孙域', status: 'TODO', priority: 'MEDIUM', startDate: dateOffset(96), endDate: dateOffset(140), progress: 0, estimateHours: 160, actualHours: 0, milestoneId: 'ms_1002_2', dependsOn: ['tsk_1002_2'] },
    // prj_1003
    { id: 'tsk_1003_1', projectId: 'prj_1003', parentId: '', wbs: '1', name: '工作台 3.0 架构设计', owner: '陈嘉禾', status: 'DONE', priority: 'HIGH', startDate: dateOffset(-146), endDate: dateOffset(-110), progress: 100, estimateHours: 160, actualHours: 148, milestoneId: 'ms_1003_1', dependsOn: [] },
    { id: 'tsk_1003_2', projectId: 'prj_1003', parentId: '', wbs: '2', name: '微前端运行时与 SDK', owner: '沈珂', status: 'DOING', priority: 'HIGH', startDate: dateOffset(-112), endDate: dateOffset(-6), progress: 82, estimateHours: 320, actualHours: 268, milestoneId: 'ms_1003_1', dependsOn: ['tsk_1003_1'] },
    { id: 'tsk_1003_3', projectId: 'prj_1003', parentId: '', wbs: '3', name: '统一待办与消息中心', owner: '孙域', status: 'DOING', priority: 'MEDIUM', startDate: dateOffset(-88), endDate: dateOffset(20), progress: 54, estimateHours: 280, actualHours: 156, milestoneId: 'ms_1003_2', dependsOn: [] },
    { id: 'tsk_1003_4', projectId: 'prj_1003', parentId: '', wbs: '4', name: '跨域搜索服务', owner: '陈嘉禾', status: 'REVIEW', priority: 'MEDIUM', startDate: dateOffset(-60), endDate: dateOffset(-10), progress: 92, estimateHours: 200, actualHours: 186, milestoneId: 'ms_1003_2', dependsOn: [] },
    { id: 'tsk_1003_5', projectId: 'prj_1003', parentId: '', wbs: '5', name: '三个业务域试点接入', owner: '沈珂', status: 'TODO', priority: 'HIGH', startDate: dateOffset(22), endDate: dateOffset(110), progress: 0, estimateHours: 240, actualHours: 0, milestoneId: 'ms_1003_2', dependsOn: ['tsk_1003_2'] },
    // prj_1005
    { id: 'tsk_1005_1', projectId: 'prj_1005', parentId: '', wbs: '1', name: '数据标准与治理方案', owner: '陈嘉禾', status: 'DONE', priority: 'MEDIUM', startDate: dateOffset(-118), endDate: dateOffset(-90), progress: 100, estimateHours: 120, actualHours: 132, milestoneId: 'ms_1005_1', dependsOn: [] },
    { id: 'tsk_1005_2', projectId: 'prj_1005', parentId: '', wbs: '2', name: '数据中台环境搭建', owner: '孙域', status: 'DOING', priority: 'HIGH', startDate: dateOffset(-88), endDate: dateOffset(-20), progress: 66, estimateHours: 200, actualHours: 148, milestoneId: 'ms_1005_1', dependsOn: ['tsk_1005_1'] },
    { id: 'tsk_1005_3', projectId: 'prj_1005', parentId: '', wbs: '3', name: '三个院区数据接入', owner: '孙域', status: 'TODO', priority: 'HIGH', startDate: dateOffset(-24), endDate: dateOffset(24), progress: 0, estimateHours: 260, actualHours: 0, milestoneId: 'ms_1005_2', dependsOn: ['tsk_1005_2'] },
    { id: 'tsk_1005_4', projectId: 'prj_1005', parentId: '', wbs: '4', name: 'DRG 分析与经营看板', owner: '陈嘉禾', status: 'TODO', priority: 'MEDIUM', startDate: dateOffset(10), endDate: dateOffset(44), progress: 0, estimateHours: 180, actualHours: 0, milestoneId: 'ms_1005_2', dependsOn: ['tsk_1005_3'] }
  ]

  const milestones = [
    { id: 'ms_1001_1', projectId: 'prj_1001', name: '需求与蓝图确认', dueDate: dateOffset(-50), status: 'DONE', weight: 25, amount: 715000, owner: '陈嘉禾' },
    { id: 'ms_1001_2', projectId: 'prj_1001', name: '核心模块上线', dueDate: dateOffset(18), status: 'IN_PROGRESS', weight: 45, amount: 858000, owner: '林清' },
    { id: 'ms_1001_3', projectId: 'prj_1001', name: '项目验收与移交', dueDate: dateOffset(86), status: 'PENDING', weight: 30, amount: 429000, owner: '林清' },
    { id: 'ms_1002_1', projectId: 'prj_1002', name: '二期蓝图确认', dueDate: dateOffset(30), status: 'PENDING', weight: 30, amount: 504000, owner: '周牧' },
    { id: 'ms_1002_2', projectId: 'prj_1002', name: '二期整体上线', dueDate: dateOffset(140), status: 'PENDING', weight: 70, amount: 1176000, owner: '周牧' },
    { id: 'ms_1003_1', projectId: 'prj_1003', name: '运行时与 SDK 发布', dueDate: dateOffset(-6), status: 'DELAYED', weight: 40, amount: 0, owner: '沈珂' },
    { id: 'ms_1003_2', projectId: 'prj_1003', name: '工作台 3.0 版本发布', dueDate: dateOffset(112), status: 'PENDING', weight: 60, amount: 0, owner: '陈嘉禾' },
    { id: 'ms_1005_1', projectId: 'prj_1005', name: '数据中台环境就绪', dueDate: dateOffset(-18), status: 'DELAYED', weight: 40, amount: 310000, owner: '孙域' },
    { id: 'ms_1005_2', projectId: 'prj_1005', name: 'DRG 看板上线', dueDate: dateOffset(44), status: 'PENDING', weight: 60, amount: 930000, owner: '陈嘉禾' }
  ]

  const baselines = [
    { id: 'bl_1001_2', projectId: 'prj_1001', version: 'V1.2', name: '核心模块上线基线', status: 'CURRENT', createdAt: offset(-24, 15), createdBy: '林清', startDate: dateOffset(-90), endDate: dateOffset(86), budget: 1980000, scope: '范围新增客户合同开票联动，预算不调整。', changeCount: 2 },
    { id: 'bl_1001_1', projectId: 'prj_1001', version: 'V1.1', name: '实施启动基线', status: 'HISTORY', createdAt: offset(-88, 10), createdBy: '赵一诺', startDate: dateOffset(-90), endDate: dateOffset(72), budget: 1900000, scope: '初始范围：组织、费用、供应链、客户四域。', changeCount: 0 },
    { id: 'bl_1003_1', projectId: 'prj_1003', version: 'V1.0', name: '3.0 研发启动基线', status: 'CURRENT', createdAt: offset(-144, 10), createdBy: '陈嘉禾', startDate: dateOffset(-150), endDate: dateOffset(120), budget: 3600000, scope: '运行时、待办、搜索与试点接入。', changeCount: 1 }
  ]

  const resources = [
    { id: 'rs_1001_1', projectId: 'prj_1001', role: '项目经理', name: '林清', headcount: 1, allocation: 1, startDate: dateOffset(-90), endDate: dateOffset(86), monthlyRate: 42000, cost: 252000 },
    { id: 'rs_1001_2', projectId: 'prj_1001', role: '实施顾问', name: '陈嘉禾', headcount: 1, allocation: 0.8, startDate: dateOffset(-88), endDate: dateOffset(70), monthlyRate: 36000, cost: 201600 },
    { id: 'rs_1001_3', projectId: 'prj_1001', role: '开发工程师', name: '沈珂', headcount: 1, allocation: 1, startDate: dateOffset(-56), endDate: dateOffset(50), monthlyRate: 38000, cost: 228000 },
    { id: 'rs_1001_4', projectId: 'prj_1001', role: '测试工程师', name: '罗敏', headcount: 1, allocation: 0.6, startDate: dateOffset(20), endDate: dateOffset(86), monthlyRate: 28000, cost: 100800 },
    { id: 'rs_1003_1', projectId: 'prj_1003', role: '研发负责人', name: '陈嘉禾', headcount: 1, allocation: 1, startDate: dateOffset(-150), endDate: dateOffset(120), monthlyRate: 48000, cost: 576000 },
    { id: 'rs_1003_2', projectId: 'prj_1003', role: '前端工程师', name: '沈珂', headcount: 1, allocation: 0.7, startDate: dateOffset(-120), endDate: dateOffset(120), monthlyRate: 38000, cost: 319200 },
    { id: 'rs_1003_3', projectId: 'prj_1003', role: '后端工程师', name: '孙域', headcount: 1, allocation: 0.6, startDate: dateOffset(-120), endDate: dateOffset(120), monthlyRate: 36000, cost: 259200 }
  ]

  const budgets = {
    prj_1001: { labor: 1150000, expense: 250000, procurement: 500000, contingency: 80000 },
    prj_1002: { labor: 760000, expense: 180000, procurement: 260000, contingency: 60000 },
    prj_1003: { labor: 2600000, expense: 480000, procurement: 420000, contingency: 100000 },
    prj_1004: { labor: 420000, expense: 120000, procurement: 60000, contingency: 20000 },
    prj_1005: { labor: 560000, expense: 160000, procurement: 220000, contingency: 40000 },
    prj_1006: { labor: 180000, expense: 80000, procurement: 30000, contingency: 10000 },
    prj_1007: { labor: 220000, expense: 90000, procurement: 50000, contingency: 20000 }
  }

  const timesheets = []
  const tsPush = (id, projectId, taskId, user, date, hoursValue, workType, note, status, approver, approvedAt) => {
    timesheets.push({
      id,
      projectId,
      taskId,
      user,
      date,
      hours: hoursValue,
      workType,
      note,
      status,
      approver: approver || '',
      approvedAt: approvedAt || '',
      submittedAt: status === 'DRAFT' ? '' : `${date}T18:10:00`
    })
  }

  // 上周：已审批，构成周视图历史
  tsPush('ts_1001_01', 'prj_1001', 'tsk_1001_6', '沈珂', weekDay(LAST_WEEK, 0), 8, 'NORMAL', '网关单点登录联调', 'APPROVED', '林清', `${weekDay(LAST_WEEK, 5)}T17:40:00`)
  tsPush('ts_1001_02', 'prj_1001', 'tsk_1001_6', '沈珂', weekDay(LAST_WEEK, 1), 8, 'NORMAL', '网关鉴权适配', 'APPROVED', '林清', `${weekDay(LAST_WEEK, 5)}T17:40:00`)
  tsPush('ts_1001_03', 'prj_1001', 'tsk_1001_8', '陈嘉禾', weekDay(LAST_WEEK, 2), 7.5, 'NORMAL', '费用共享联调', 'APPROVED', '林清', `${weekDay(LAST_WEEK, 5)}T17:40:00`)
  tsPush('ts_1001_04', 'prj_1001', 'tsk_1001_9', '沈珂', weekDay(LAST_WEEK, 3), 8, 'NORMAL', '采购订单接口开发', 'APPROVED', '林清', `${weekDay(LAST_WEEK, 5)}T17:40:00`)
  tsPush('ts_1001_05', 'prj_1001', 'tsk_1001_10', '罗敏', weekDay(LAST_WEEK, 4), 6, 'NORMAL', '合同模块用例评审', 'REJECTED', '林清', `${weekDay(LAST_WEEK, 5)}T17:40:00`)

  // 本周：待审批 / 草稿 / 已审批混合
  tsPush('ts_1001_11', 'prj_1001', 'tsk_1001_6', '沈珂', weekDay(CURRENT_WEEK, 0), 8, 'NORMAL', '网关异常日志排查', 'SUBMITTED', '', '')
  tsPush('ts_1001_12', 'prj_1001', 'tsk_1001_8', '陈嘉禾', weekDay(CURRENT_WEEK, 0), 8, 'NORMAL', '财务凭证联调', 'APPROVED', '林清', `${weekDay(CURRENT_WEEK, 1)}T09:30:00`)
  tsPush('ts_1001_13', 'prj_1001', 'tsk_1001_9', '沈珂', weekDay(CURRENT_WEEK, 1), 8, 'NORMAL', '库存调拨接口联调', 'SUBMITTED', '', '')
  tsPush('ts_1001_14', 'prj_1001', 'tsk_1001_10', '罗敏', weekDay(CURRENT_WEEK, 1), 7, 'NORMAL', '合同签署流程测试', 'SUBMITTED', '', '')
  tsPush('ts_1001_15', 'prj_1001', 'tsk_1001_8', '陈嘉禾', weekDay(CURRENT_WEEK, 2), 8, 'NORMAL', '预算占用规则调整', 'DRAFT', '', '')
  tsPush('ts_1001_16', 'prj_1001', 'tsk_1001_6', '沈珂', weekDay(CURRENT_WEEK, 2), 4, 'OVERTIME', '上线窗口压测', 'DRAFT', '', '')
  tsPush('ts_1001_17', 'prj_1001', 'tsk_1001_9', '沈珂', weekDay(CURRENT_WEEK, 3), 8, 'NORMAL', '库存预警规则开发', 'DRAFT', '', '')
  tsPush('ts_1003_11', 'prj_1003', 'tsk_1003_2', '沈珂', weekDay(CURRENT_WEEK, 3), 6, 'NORMAL', '微前端运行时改造', 'SUBMITTED', '', '')
  tsPush('ts_1003_12', 'prj_1003', 'tsk_1003_3', '孙域', weekDay(CURRENT_WEEK, 4), 8, 'NORMAL', '待办聚合服务开发', 'SUBMITTED', '', '')
  tsPush('ts_1005_11', 'prj_1005', 'tsk_1005_2', '孙域', weekDay(CURRENT_WEEK, 4), 8, 'TRAVEL', '院区现场数据接入', 'SUBMITTED', '', '')

  const issues = [
    { id: 'iss_1001_1', projectId: 'prj_1001', no: 'ISS-2026-011', type: 'ISSUE', title: '客户 ERP 接口联调窗口被压缩', level: 'HIGH', status: 'OPEN', owner: '沈珂', raisedAt: dateOffset(-6), dueDate: dateOffset(4), impact: '影响核心模块上线里程碑（M2）3-5 天。', action: '已申请客户信息中心增加周末联调窗口，待回复。' },
    { id: 'iss_1001_2', projectId: 'prj_1001', no: 'RISK-2026-008', type: 'RISK', title: '客户关键用户参与度不足', level: 'MEDIUM', status: 'TRACKING', owner: '林清', raisedAt: dateOffset(-12), dueDate: dateOffset(10), impact: 'UAT 阶段可能出现需求返工。', action: '每周三固定业务对齐会，关键用户名单已确认。' },
    { id: 'iss_1001_3', projectId: 'prj_1001', no: 'ISS-2026-009', type: 'ISSUE', title: '历史供应商主数据重复率高', level: 'MEDIUM', status: 'RESOLVED', owner: '陈嘉禾', raisedAt: dateOffset(-20), dueDate: dateOffset(-8), impact: '影响采购模块上线数据质量。', action: '已完成去重规则确认，客户数据组按周清洗。' },
    { id: 'iss_1003_1', projectId: 'prj_1003', no: 'RISK-2026-012', type: 'RISK', title: '微前端运行时兼容旧版浏览器', level: 'MEDIUM', status: 'TRACKING', owner: '沈珂', raisedAt: dateOffset(-9), dueDate: dateOffset(14), impact: '部分客户仍在用 Chrome 96，需要降级方案。', action: '增加 legacy 构建与特性探测。' },
    { id: 'iss_1005_1', projectId: 'prj_1005', no: 'ISS-2026-014', type: 'ISSUE', title: '院方 HIS 接口文档缺失', level: 'HIGH', status: 'OPEN', owner: '孙域', raisedAt: dateOffset(-14), dueDate: dateOffset(-2), impact: '数据接入无法按计划启动，项目已挂起。', action: '已升级至客户信息中心主任，等待接口厂商配合。' },
    { id: 'iss_1005_2', projectId: 'prj_1005', no: 'RISK-2026-015', type: 'RISK', title: '项目暂停导致团队资源闲置', level: 'HIGH', status: 'TRACKING', owner: '陈嘉禾', raisedAt: dateOffset(-10), dueDate: dateOffset(7), impact: '资源利用率下降，存在人员调剂压力。', action: '与交付中心协调临时支援其他项目。' }
  ]

  const changes = [
    { id: 'chg_1001_1', projectId: 'prj_1001', no: 'CR-2026-021', title: '新增移动端审批与消息推送', reason: '客户管理层要求审批可在移动端完成。', scopeImpact: '新增移动端审批页面与消息推送配置，工作量约 12 人日。', budgetDelta: 68000, scheduleDeltaDays: 6, status: 'PENDING', requester: '林清', approver: '', createdAt: offset(-5, 14), decidedAt: '', comment: '' },
    { id: 'chg_1001_2', projectId: 'prj_1001', no: 'CR-2026-018', title: '调整核心模块上线窗口', reason: '客户月末结账期间冻结生产变更。', scopeImpact: '上线窗口由月末调整至次月首个周末，范围不变。', budgetDelta: 0, scheduleDeltaDays: 4, status: 'APPROVED', requester: '林清', approver: '赵一诺', createdAt: offset(-16, 10), decidedAt: offset(-14, 16), comment: '同意顺延，需同步更新基线。' },
    { id: 'chg_1001_3', projectId: 'prj_1001', no: 'CR-2026-015', title: '缩减经营分析自定义报表范围', reason: '客户希望减少一期报表数量以保上线。', scopeImpact: '自定义报表由 18 张缩减为 12 张。', budgetDelta: -32000, scheduleDeltaDays: -3, status: 'REJECTED', requester: '陈嘉禾', approver: '赵一诺', createdAt: offset(-26, 11), decidedAt: offset(-24, 15), comment: '报表为合同交付范围，暂不缩减。' },
    { id: 'chg_1003_1', projectId: 'prj_1003', no: 'CR-2026-022', title: '试点接入域由三个扩展为五个', reason: '两个业务域主动申请提前接入。', scopeImpact: '增加两个业务域适配与联调，工作量约 20 人日。', budgetDelta: 120000, scheduleDeltaDays: 10, status: 'PENDING', requester: '陈嘉禾', approver: '', createdAt: offset(-3, 15), decidedAt: '', comment: '' }
  ]

  const costs = [
    { id: 'cost_1001_1', projectId: 'prj_1001', no: 'COST-2026-1001', type: 'LABOR', category: '10 月团队人工分摊', description: '10 月项目成员人工成本分摊（按工时）', amount: 268000, date: dateOffset(-48), source: '工时系统', status: 'CONFIRMED' },
    { id: 'cost_1001_2', projectId: 'prj_1001', no: 'COST-2026-1002', type: 'LABOR', category: '11 月团队人工分摊', description: '11 月项目成员人工成本分摊（按工时）', amount: 312000, date: dateOffset(-18), source: '工时系统', status: 'CONFIRMED' },
    { id: 'cost_1001_3', projectId: 'prj_1001', no: 'COST-2026-1003', type: 'LABOR', category: '12 月团队人工分摊', description: '12 月项目成员人工成本分摊（按工时）', amount: 296000, date: dateOffset(-2), source: '工时系统', status: 'CONFIRMED' },
    { id: 'cost_1001_4', projectId: 'prj_1001', no: 'COST-2026-1004', type: 'EXPENSE', category: '差旅费', description: '苏州现场实施差旅（4 人次）', amount: 46800, date: dateOffset(-22), source: '费用报销', status: 'CONFIRMED' },
    { id: 'cost_1001_5', projectId: 'prj_1001', no: 'COST-2026-1005', type: 'EXPENSE', category: '会议费', description: '蓝图评审会与客户工作坊', amount: 12600, date: dateOffset(-40), source: '费用报销', status: 'CONFIRMED' },
    { id: 'cost_1001_6', projectId: 'prj_1001', no: 'COST-2026-1006', type: 'EXPENSE', category: '培训费', description: '客户管理员平台操作培训', amount: 18000, date: dateOffset(-12), source: '费用报销', status: 'CONFIRMED' },
    { id: 'cost_1001_7', projectId: 'prj_1001', no: 'COST-2026-1007', type: 'PROCUREMENT', category: '服务器硬件', description: '客户机房测试环境服务器（4 台）', amount: 268000, date: dateOffset(-52), source: '采购订单', status: 'CONFIRMED' },
    { id: 'cost_1001_8', projectId: 'prj_1001', no: 'COST-2026-1008', type: 'PROCUREMENT', category: '第三方许可', description: '报表引擎与电子签章许可', amount: 126000, date: dateOffset(-34), source: '采购订单', status: 'CONFIRMED' },
    { id: 'cost_1001_9', projectId: 'prj_1001', no: 'COST-2026-1009', type: 'PROCUREMENT', category: '云资源', description: '客户预生产环境云资源年费', amount: 88000, date: dateOffset(-8), source: '采购订单', status: 'PENDING' },
    { id: 'cost_1003_1', projectId: 'prj_1003', no: 'COST-2026-2001', type: 'LABOR', category: '研发团队人工分摊', description: '11 月研发团队人工分摊', amount: 1860000, date: dateOffset(-16), source: '工时系统', status: 'CONFIRMED' },
    { id: 'cost_1003_2', projectId: 'prj_1003', no: 'COST-2026-2002', type: 'PROCUREMENT', category: '测试设备', description: '多浏览器兼容测试设备', amount: 320000, date: dateOffset(-30), source: '采购订单', status: 'CONFIRMED' },
    { id: 'cost_1005_1', projectId: 'prj_1005', no: 'COST-2026-3001', type: 'LABOR', category: '项目团队人工分摊', description: '数据中台项目人工分摊', amount: 420000, date: dateOffset(-14), source: '工时系统', status: 'CONFIRMED' },
    { id: 'cost_1005_2', projectId: 'prj_1005', no: 'COST-2026-3002', type: 'PROCUREMENT', category: '云资源', description: '数据中台测试云资源', amount: 100000, date: dateOffset(-20), source: '采购订单', status: 'CONFIRMED' }
  ]

  const revenues = [
    { id: 'rev_1001_1', projectId: 'prj_1001', no: 'REV-2026-0101', method: 'MILESTONE', milestoneId: 'ms_1001_1', period: dateOffset(-48).slice(0, 7), amount: 715000, percent: 0.25, recognizedAt: dateOffset(-46), status: 'RECOGNIZED', note: '需求与蓝图确认里程碑验收通过。' },
    { id: 'rev_1001_2', projectId: 'prj_1001', no: 'REV-2026-0102', method: 'PERCENTAGE', milestoneId: '', period: dateOffset(-10).slice(0, 7), amount: 1001000, percent: 0.35, recognizedAt: dateOffset(-8), status: 'RECOGNIZED', note: '按截至月末完工进度 60% 累计确认，本期补提 35%。' },
    { id: 'rev_1005_1', projectId: 'prj_1005', no: 'REV-2026-0121', method: 'MILESTONE', milestoneId: 'ms_1005_1', period: dateOffset(-18).slice(0, 7), amount: 310000, percent: 0.25, recognizedAt: dateOffset(-16), status: 'RECOGNIZED', note: '数据中台环境就绪确认（延期后补确认）。' }
  ]

  const billingPlans = [
    { id: 'bil_1001_1', projectId: 'prj_1001', no: 'BIL-2026-0101', name: '合同预付款 30%', milestoneId: '', amount: 858000, plannedDate: dateOffset(-84), invoicedDate: dateOffset(-80), receivedDate: dateOffset(-62), invoiceNo: 'INV-2026-0451', status: 'RECEIVED' },
    { id: 'bil_1001_2', projectId: 'prj_1001', no: 'BIL-2026-0102', name: '需求蓝图里程碑 25%', milestoneId: 'ms_1001_1', amount: 715000, plannedDate: dateOffset(-44), invoicedDate: dateOffset(-42), receivedDate: '', invoiceNo: 'INV-2026-0588', status: 'INVOICED' },
    { id: 'bil_1001_3', projectId: 'prj_1001', no: 'BIL-2026-0103', name: '核心模块上线 30%', milestoneId: 'ms_1001_2', amount: 858000, plannedDate: dateOffset(22), invoicedDate: '', receivedDate: '', invoiceNo: '', status: 'PLANNED' },
    { id: 'bil_1001_4', projectId: 'prj_1001', no: 'BIL-2026-0104', name: '项目终验 15%', milestoneId: 'ms_1001_3', amount: 429000, plannedDate: dateOffset(90), invoicedDate: '', receivedDate: '', invoiceNo: '', status: 'PLANNED' },
    { id: 'bil_1005_1', projectId: 'prj_1005', no: 'BIL-2026-0201', name: '数据中台环境 25%', milestoneId: 'ms_1005_1', amount: 310000, plannedDate: dateOffset(-20), invoicedDate: dateOffset(-15), receivedDate: '', invoiceNo: 'INV-2026-0612', status: 'OVERDUE' },
    { id: 'bil_1005_2', projectId: 'prj_1005', no: 'BIL-2026-0202', name: 'DRG 看板上线 75%', milestoneId: 'ms_1005_2', amount: 930000, plannedDate: dateOffset(46), invoicedDate: '', receivedDate: '', invoiceNo: '', status: 'PLANNED' }
  ]

  const construction = createConstructionSeed({ tasks })

  return {
    meta: {
      managers: PROJECT_MANAGERS,
      taskOwners: TASK_OWNERS,
      departments: ['交付中心', '产品研发中心', '行业解决方案部', '运维服务部', '企业服务部'],
      expenseCategories: ['差旅费', '会议费', '培训费', '外包服务', '办公费'],
      procurementCategories: ['服务器硬件', '第三方许可', '云资源', '实施外采', '测试设备']
    },
    projects,
    tasks,
    milestones,
    baselines,
    resources,
    budgets,
    timesheets,
    issues,
    changes,
    costs,
    revenues,
    billingPlans,
    construction
  }
}
