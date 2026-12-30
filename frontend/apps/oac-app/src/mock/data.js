// 协同办公演示数据：与真实接口 /api/oac/** 使用同一套资源命名与出参形状
import { addDays, isoAt, todayISO } from '../format'

const TODAY = todayISO()
const TODAY_DATE = new Date(`${TODAY}T00:00:00`)
// 演示食堂菜单按本周一至周五铺排，周六日回落到下周一
const WEEK_START = addDays(TODAY, TODAY_DATE.getDay() === 0 ? 1 : 1 - TODAY_DATE.getDay())

function d(offset) {
  return addDays(TODAY, offset)
}

function at(offset, time) {
  return isoAt(d(offset), time)
}

function nowIso() {
  const date = new Date()
  const pad = value => String(value).padStart(2, '0')
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}:00`
}

export const USERS = [
  { id: 'u_chen', name: '陈亦然', department: '数字化中心', title: '数字化总监', email: 'chenyiran@fenglin.cloud' },
  { id: 'u_lin', name: '林清越', department: '产品研发部', title: '高级产品经理', email: 'linqingyue@fenglin.cloud' },
  { id: 'u_zhou', name: '周予安', department: '平台研发部', title: '前端工程师', email: 'zhouyuan@fenglin.cloud' },
  { id: 'u_su', name: '苏见微', department: '人力资源部', title: 'HRBP', email: 'sujianwei@fenglin.cloud' },
  { id: 'u_he', name: '何知远', department: '安全合规部', title: '安全经理', email: 'hezhiyuan@fenglin.cloud' },
  { id: 'u_shen', name: '沈聿', department: '综合管理部', title: '行政主管', email: 'shenyu@fenglin.cloud' },
  { id: 'u_luo', name: '罗嘉禾', department: '财务中心', title: '财务经理', email: 'luojiahe@fenglin.cloud' },
  { id: 'u_xu', name: '许砚', department: '客户成功部', title: '客户成功经理', email: 'xuyan@fenglin.cloud' },
  { id: 'u_jiang', name: '江以宁', department: '平台研发部', title: '后端工程师', email: 'jiangyining@fenglin.cloud' },
  { id: 'u_qi', name: '祁南', department: '品牌市场部', title: '市场专员', email: 'qinan@fenglin.cloud' },
  { id: 'u_gu', name: '顾行舟', department: '数字化中心', title: '数据工程师', email: 'guxingzhou@fenglin.cloud' },
  { id: 'u_wen', name: '温故', department: '法务部', title: '法务顾问', email: 'wengu@fenglin.cloud' }
]

export const CURRENT_USER = USERS[0]

function participants(list) {
  return list.map(([userId, role, rsvp]) => {
    const user = USERS.find(item => item.id === userId)
    return {
      id: user.id,
      name: user.name,
      department: user.department,
      title: user.title,
      role: role || '参会人',
      rsvp: rsvp || 'ACCEPTED'
    }
  })
}

export function createOacState() {
  const announcements = [
    {
      id: 'a_001',
      title: '关于 2027 年度组织架构调整与岗位任职的通知',
      category: 'NOTICE',
      status: 'PUBLISHED',
      priority: 'IMPORTANT',
      department: '人力资源部',
      author: '苏见微',
      authorId: 'u_su',
      publishedAt: at(-1, '09:00'),
      updatedAt: at(-1, '09:00'),
      audience: '全体员工',
      pinned: true,
      isRead: true,
      readCount: 46,
      totalCount: 52,
      summary: '经集团管理委员会审议，自 2027 年 1 月 1 日起调整部分一级部门职责与汇报关系，同步公布关键岗位任职。',
      body: [
        '经集团管理委员会 2026 年 12 月专题会议审议通过，现就 2027 年度组织架构调整与岗位任职事项通知如下，请各部门遵照执行。',
        '一、组织架构调整。数字化中心并入平台研发体系，下设工作台、数据智能与基础架构三个方向；客户成功部升级为一级部门，统一承接交付后的客户经营与续约管理。',
        '二、岗位任职。林清越任协同办公产品负责人，周予安任统一工作台前端负责人，顾行舟任数据智能方向负责人，任期自 2027 年 1 月 1 日起。',
        '三、衔接安排。各部门须在 12 月 26 日前完成职责交接清单与 2027 年 OKR 初稿，交由人力资源部与数字化中心联合评审。',
        '本通知自发布之日起生效，由人力资源部负责解释。'
      ],
      attachments: [
        { name: '2027年度组织架构调整方案.pdf', size: 1468006 },
        { name: '岗位任职清单.xlsx', size: 86016 }
      ],
      receipts: [
        { userId: 'u_lin', name: '林清越', department: '产品研发部', readAt: at(-1, '09:12'), channel: '工作台' },
        { userId: 'u_zhou', name: '周予安', department: '平台研发部', readAt: at(-1, '09:18'), channel: '移动端' },
        { userId: 'u_he', name: '何知远', department: '安全合规部', readAt: at(-1, '09:31'), channel: '工作台' },
        { userId: 'u_luo', name: '罗嘉禾', department: '财务中心', readAt: at(-1, '10:04'), channel: '工作台' },
        { userId: 'u_xu', name: '许砚', department: '客户成功部', readAt: at(-1, '10:22'), channel: '移动端' },
        { userId: 'u_jiang', name: '江以宁', department: '平台研发部', readAt: at(-1, '11:08'), channel: '工作台' },
        { userId: 'u_qi', name: '祁南', department: '品牌市场部', readAt: at(-1, '13:40'), channel: '移动端' },
        { userId: 'u_gu', name: '顾行舟', department: '数字化中心', readAt: at(-1, '14:05'), channel: '工作台' },
        { userId: 'u_wen', name: '温故', department: '法务部', readAt: at(0, '08:30'), channel: '工作台' },
        { userId: 'u_shen', name: '沈聿', department: '综合管理部', readAt: at(0, '08:52'), channel: '工作台' }
      ]
    },
    {
      id: 'a_002',
      title: '丰麟云枢 V3.2 全量上线与停机窗口安排',
      category: 'NOTICE',
      status: 'PUBLISHED',
      priority: 'URGENT',
      department: '数字化中心',
      author: '顾行舟',
      authorId: 'u_gu',
      publishedAt: at(-2, '14:30'),
      updatedAt: at(-2, '16:10'),
      audience: '全体员工',
      pinned: true,
      isRead: true,
      readCount: 50,
      totalCount: 52,
      summary: 'V3.2 将于本周六 22:00 至次日 02:00 全量发布，期间工作台、审批与协同应用只读，请提前保存草稿。',
      body: [
        '丰麟云枢 V3.2 已完成灰度验证，计划于本周六 22:00 至次日 02:00 执行全量发布，覆盖统一工作台、流程中心与协同办公微应用。',
        '停机窗口内，工作台、待办审批、公告发布、文档上传与会议预约进入只读模式；已提交的审批不受影响，恢复后按原顺序继续流转。',
        '请各部门在窗口开始前保存草稿并退出编辑状态；财务月结、薪酬发放等关键任务请避开该时段。',
        '发布完成后将通过工作台消息与短信同步结果，如遇异常请联系值班电话 8001。'
      ],
      attachments: [{ name: 'V3.2发布checklist.xlsx', size: 132096 }],
      receipts: [
        { userId: 'u_lin', name: '林清越', department: '产品研发部', readAt: at(-2, '14:36'), channel: '工作台' },
        { userId: 'u_su', name: '苏见微', department: '人力资源部', readAt: at(-2, '14:41'), channel: '移动端' },
        { userId: 'u_he', name: '何知远', department: '安全合规部', readAt: at(-2, '15:02'), channel: '工作台' },
        { userId: 'u_luo', name: '罗嘉禾', department: '财务中心', readAt: at(-2, '15:20'), channel: '工作台' },
        { userId: 'u_xu', name: '许砚', department: '客户成功部', readAt: at(-2, '16:45'), channel: '移动端' }
      ]
    },
    {
      id: 'a_003',
      title: '2027 年春节放假安排及值班申报',
      category: 'NOTICE',
      status: 'PUBLISHED',
      priority: 'IMPORTANT',
      department: '综合管理部',
      author: '沈聿',
      authorId: 'u_shen',
      publishedAt: at(-3, '10:00'),
      updatedAt: at(-3, '10:00'),
      audience: '全体员工',
      pinned: false,
      isRead: true,
      readCount: 41,
      totalCount: 52,
      summary: '春节假期为 2 月 15 日至 2 月 21 日，共 7 天；各部门须于 1 月 20 日前提交值班表与应急联系人。',
      body: [
        '根据国务院办公厅节假日安排，结合公司实际，2027 年春节放假安排如下：2 月 15 日（周一）至 2 月 21 日（周日）放假调休，共 7 天，2 月 22 日（周一）正常上班。',
        '各部门须安排必要的值班力量，覆盖客户支持、系统运维与安全应急岗位，并于 1 月 20 日前将值班表提交综合管理部。',
        '假期期间办公区门禁按节假日策略执行，如需临时进入请提前一个工作日在协同办公提交用印与门禁申请。'
      ],
      attachments: [{ name: '春节值班申报表.xlsx', size: 51200 }],
      receipts: [
        { userId: 'u_lin', name: '林清越', department: '产品研发部', readAt: at(-3, '10:11'), channel: '工作台' },
        { userId: 'u_zhou', name: '周予安', department: '平台研发部', readAt: at(-3, '10:25'), channel: '工作台' }
      ]
    },
    {
      id: 'a_004',
      title: '关于加强数据出境与等保三级合规自查的通知',
      category: 'POLICY',
      status: 'PUBLISHED',
      priority: 'URGENT',
      department: '安全合规部',
      author: '何知远',
      authorId: 'u_he',
      publishedAt: at(0, '08:45'),
      updatedAt: at(0, '08:45'),
      audience: '各部门负责人 · 系统管理员',
      pinned: true,
      isRead: false,
      readCount: 12,
      totalCount: 52,
      summary: '请各系统负责人在 12 月 25 日前完成数据出境场景梳理与等保三级技术项自查，并在协同办公提交回执。',
      body: [
        '为落实等保三级与数据出境合规要求，现启动年度安全自查。本次范围覆盖统一工作台、人力、财务、协同等全部在运系统。',
        '一、自查内容。数据分类分级、跨境传输场景、账号权限最小化、日志留存 180 天、终端准入与备份恢复演练。',
        '二、提交要求。各系统负责人于 12 月 25 日前在协同办公「任务」中提交自查结论与整改计划，附件须包含证据截图。',
        '三、复核安排。安全合规部将于 12 月 26 日至 30 日组织抽查，未按时提交的系统将暂停新增集成申请。'
      ],
      attachments: [
        { name: '等保三级自查表.xlsx', size: 168960 },
        { name: '数据出境场景清单.docx', size: 92160 }
      ],
      receipts: [
        { userId: 'u_gu', name: '顾行舟', department: '数字化中心', readAt: at(0, '09:02'), channel: '工作台' }
      ]
    },
    {
      id: 'a_005',
      title: '第四季度全员大会暨年度评优启动',
      category: 'ACTIVITY',
      status: 'PUBLISHED',
      priority: 'NORMAL',
      department: '人力资源部',
      author: '苏见微',
      authorId: 'u_su',
      publishedAt: at(-5, '11:20'),
      updatedAt: at(-5, '11:20'),
      audience: '全体员工',
      pinned: false,
      isRead: true,
      readCount: 49,
      totalCount: 52,
      summary: '全员大会定于 12 月 27 日 14:00 在云枢厅举行，同步开启年度评优提名，提名截止 12 月 22 日。',
      body: [
        '第四季度全员大会定于 12 月 27 日 14:00 在云枢厅举行，异地同事可通过线上会议室参会，会议纪要将在会后同步至文档库。',
        '年度评优设「卓越团队」「创新之星」「客户价值」「协同先锋」四类奖项，提名通道已在协同办公首页开放。',
        '请各部门负责人在 12 月 22 日前完成提名与事迹材料提交，逾期视为放弃。'
      ],
      attachments: [],
      receipts: []
    },
    {
      id: 'a_006',
      title: '办公区工位调整与搬迁说明（草稿）',
      category: 'NOTICE',
      status: 'DRAFT',
      priority: 'NORMAL',
      department: '综合管理部',
      author: '沈聿',
      authorId: 'u_shen',
      publishedAt: '',
      updatedAt: at(0, '09:10'),
      audience: '总部办公区员工',
      pinned: false,
      isRead: true,
      readCount: 0,
      totalCount: 52,
      summary: '12 月 28 日起对 11F 东区进行工位调整，涉及数字化中心、客户成功部与品牌市场部，具体座位图待确认。',
      body: [
        '为配合协同办公与客户成功团队扩编，计划于 12 月 28 日起对 11F 东区工位进行调整。',
        '本次调整涉及数字化中心、客户成功部与品牌市场部，搬迁顺序与座位图将在确认后另行发布。',
        '草稿状态，待与各部门负责人确认后提交发布。'
      ],
      attachments: [{ name: '11F东区座位图v3.dwg', size: 2097152 }],
      receipts: []
    },
    {
      id: 'a_007',
      title: '关于差旅报销标准更新的通知（已撤回）',
      category: 'POLICY',
      status: 'WITHDRAWN',
      priority: 'NORMAL',
      department: '财务中心',
      author: '罗嘉禾',
      authorId: 'u_luo',
      publishedAt: at(-8, '15:00'),
      updatedAt: at(-6, '10:20'),
      audience: '全体员工',
      pinned: false,
      isRead: true,
      readCount: 33,
      totalCount: 52,
      summary: '因标准需与 2027 年预算口径重新对齐，本通知已撤回，修订版将另行发布。',
      body: [
        '本通知原计划自 2027 年 1 月 1 日起调整差旅住宿与市内交通标准。',
        '因需与 2027 年预算口径重新对齐，现撤回本通知，修订版将在预算评审后另行发布。已提交的报销单按原标准执行。'
      ],
      attachments: [],
      receipts: []
    },
    {
      id: 'a_008',
      title: '协同办公 V2.1 功能灰度与使用指引',
      category: 'POLICY',
      status: 'PUBLISHED',
      priority: 'NORMAL',
      department: '产品研发部',
      author: '林清越',
      authorId: 'u_lin',
      publishedAt: at(-6, '16:00'),
      updatedAt: at(-6, '16:00'),
      audience: '已开通协同办公的租户成员',
      pinned: false,
      isRead: true,
      readCount: 38,
      totalCount: 52,
      summary: '本次灰度包含公告已读回执、文档版本对比与任务看板，欢迎在应用内提交反馈。',
      body: [
        '协同办公 V2.1 已面向全部租户灰度，新增公告已读回执、文档版本对比、任务看板与会议纪要模板。',
        '已读回执按人去重统计，支持按部门导出；文档版本保留最近 20 个版本，可在详情中查看变更说明。',
        '使用中如遇问题，可在协同首页「意见反馈」提交，或联系产品负责人林清越。'
      ],
      attachments: [{ name: '协同办公V2.1使用指引.pdf', size: 1290240 }],
      receipts: []
    }
  ]

  const folders = [
    { id: 'fld_policy', name: '制度与流程', icon: '制', description: '公司制度、审批流程与合规文件' },
    { id: 'fld_minutes', name: '会议纪要', icon: '纪', description: '经营会、专题会与评审会纪要' },
    { id: 'fld_rd', name: '产品与研发', icon: '研', description: '产品需求、技术方案与接入规范' },
    { id: 'fld_project', name: '项目资料', icon: '项', description: '立项、预算与交付过程材料' },
    { id: 'fld_template', name: '模板中心', icon: '模', description: '常用文档、表格与演示模板' }
  ]

  const documents = [
    {
      id: 'doc_001',
      folderId: 'fld_policy',
      name: '丰麟云枢统一工作台操作手册',
      version: 'v2.4',
      type: 'DOC',
      size: 2516582,
      updatedAt: at(0, '09:40'),
      ownerId: 'u_lin',
      owner: '林清越',
      department: '产品研发部',
      permission: 'PUBLIC',
      tags: ['工作台', '操作手册', 'P16'],
      summary: '覆盖统一工作台登录、租户切换、待办与消息、应用中心以及协同办公入口的完整操作说明。',
      versions: [
        { version: 'v2.4', size: 2516582, author: '林清越', note: '补充协同办公入口与应用中心启动说明', createdAt: at(0, '09:40'), current: true },
        { version: 'v2.3', size: 2408448, author: '周予安', note: '更新工作台导航与移动端适配截图', createdAt: at(-6, '15:20'), current: false },
        { version: 'v2.2', size: 2310144, author: '林清越', note: '新增待办中心与消息中心章节', createdAt: at(-15, '11:05'), current: false }
      ]
    },
    {
      id: 'doc_002',
      folderId: 'fld_policy',
      name: '2026 年信息安全管理制度',
      version: 'v1.3',
      type: 'PDF',
      size: 1887436,
      updatedAt: at(-2, '17:30'),
      ownerId: 'u_he',
      owner: '何知远',
      department: '安全合规部',
      permission: 'DEPARTMENT',
      tags: ['等保三级', '安全制度'],
      summary: '明确账号权限、数据分级、日志审计、终端准入与安全事件响应的管理要求。',
      versions: [
        { version: 'v1.3', size: 1887436, author: '何知远', note: '按等保三级测评意见修订日志留存周期', createdAt: at(-2, '17:30'), current: true },
        { version: 'v1.2', size: 1835008, author: '何知远', note: '补充数据出境场景说明', createdAt: at(-30, '10:10'), current: false }
      ]
    },
    {
      id: 'doc_003',
      folderId: 'fld_policy',
      name: '差旅报销标准（2027 版）',
      version: 'v0.9',
      type: 'SHEET',
      size: 880640,
      updatedAt: at(-1, '14:15'),
      ownerId: 'u_luo',
      owner: '罗嘉禾',
      department: '财务中心',
      permission: 'PUBLIC',
      tags: ['差旅', '报销', '2027'],
      summary: '按城市等级列示住宿、市内交通与误餐补贴上限，2027 年 1 月 1 日起执行。',
      versions: [
        { version: 'v0.9', size: 880640, author: '罗嘉禾', note: '预算评审后调整一线城市住宿上限', createdAt: at(-1, '14:15'), current: true },
        { version: 'v0.8', size: 860160, author: '罗嘉禾', note: '初稿，待财务负责人复核', createdAt: at(-7, '09:30'), current: false }
      ]
    },
    {
      id: 'doc_004',
      folderId: 'fld_policy',
      name: '档案借阅与用印流程',
      version: 'v1.0',
      type: 'DOC',
      size: 430080,
      updatedAt: at(-9, '16:20'),
      ownerId: 'u_shen',
      owner: '沈聿',
      department: '综合管理部',
      permission: 'PRIVATE',
      tags: ['用印', '档案'],
      summary: '档案借阅、用印申请与归还的流程说明及审批要点。',
      versions: [
        { version: 'v1.0', size: 430080, author: '沈聿', note: '初版发布', createdAt: at(-9, '16:20'), current: true }
      ]
    },
    {
      id: 'doc_005',
      folderId: 'fld_minutes',
      name: 'Q4 经营分析会纪要',
      version: 'v1.2',
      type: 'DOC',
      size: 645120,
      updatedAt: at(-4, '18:05'),
      ownerId: 'u_chen',
      owner: '陈亦然',
      department: '数字化中心',
      permission: 'DEPARTMENT',
      tags: ['经营分析', '纪要'],
      summary: '复盘 Q4 收入、回款与交付指标，明确 2027 年数字化投入优先级。',
      versions: [
        { version: 'v1.2', size: 645120, author: '陈亦然', note: '补充行动项与责任人', createdAt: at(-4, '18:05'), current: true },
        { version: 'v1.1', size: 630784, author: '陈亦然', note: '会中初稿', createdAt: at(-4, '15:40'), current: false }
      ]
    },
    {
      id: 'doc_006',
      folderId: 'fld_minutes',
      name: '协同办公 P16 迭代评审纪要',
      version: 'v0.3',
      type: 'DOC',
      size: 512000,
      updatedAt: at(0, '16:20'),
      ownerId: 'u_lin',
      owner: '林清越',
      department: '产品研发部',
      permission: 'DEPARTMENT',
      tags: ['P16', '协同办公', '纪要'],
      summary: '确认公告已读回执、文档版本与任务看板的验收口径与上线节奏。',
      versions: [
        { version: 'v0.3', size: 512000, author: '林清越', note: '评审结论与待办同步', createdAt: at(0, '16:20'), current: true }
      ]
    },
    {
      id: 'doc_007',
      folderId: 'fld_rd',
      name: '协同办公需求说明书',
      version: 'v1.4',
      type: 'DOC',
      size: 1622016,
      updatedAt: at(-1, '20:10'),
      ownerId: 'u_lin',
      owner: '林清越',
      department: '产品研发部',
      permission: 'PUBLIC',
      tags: ['需求', '协同办公'],
      summary: '定义公告、文档库、会议、日程与任务的 P0 范围、状态机与权限点。',
      versions: [
        { version: 'v1.4', size: 1622016, author: '林清越', note: '补充会议纪要与任务评论验收标准', createdAt: at(-1, '20:10'), current: true },
        { version: 'v1.3', size: 1589248, author: '林清越', note: '收敛文档权限标识口径', createdAt: at(-8, '19:30'), current: false },
        { version: 'v1.2', size: 1548288, author: '陈亦然', note: '评审意见回填', createdAt: at(-16, '14:00'), current: false }
      ]
    },
    {
      id: 'doc_008',
      folderId: 'fld_rd',
      name: '统一工作台前端接入规范',
      version: 'v1.1',
      type: 'DOC',
      size: 747520,
      updatedAt: at(-3, '11:40'),
      ownerId: 'u_zhou',
      owner: '周予安',
      department: '平台研发部',
      permission: 'PUBLIC',
      tags: ['微前端', '接入规范'],
      summary: '微应用 ESM 装载、令牌透传、路由约定与调试端口的接入说明。',
      versions: [
        { version: 'v1.1', size: 747520, author: '周予安', note: '新增 5181 端口与 oac-app 接入示例', createdAt: at(-3, '11:40'), current: true },
        { version: 'v1.0', size: 716800, author: '周予安', note: '初版', createdAt: at(-20, '10:00'), current: false }
      ]
    },
    {
      id: 'doc_009',
      folderId: 'fld_project',
      name: '2027 数字化预算测算',
      version: 'v0.6',
      type: 'SHEET',
      size: 1258291,
      updatedAt: at(-2, '13:10'),
      ownerId: 'u_luo',
      owner: '罗嘉禾',
      department: '财务中心',
      permission: 'PRIVATE',
      tags: ['预算', '2027'],
      summary: '按项目与人力口径测算 2027 年数字化投入，含 SaaS 订阅与私有化交付成本。',
      versions: [
        { version: 'v0.6', size: 1258291, author: '罗嘉禾', note: '补充私有化部署成本', createdAt: at(-2, '13:10'), current: true },
        { version: 'v0.5', size: 1228800, author: '罗嘉禾', note: '同步人力编制', createdAt: at(-5, '17:00'), current: false }
      ]
    },
    {
      id: 'doc_010',
      folderId: 'fld_project',
      name: '客户成功年度复盘材料',
      version: 'v2.0',
      type: 'SLIDE',
      size: 4718592,
      updatedAt: at(0, '10:30'),
      ownerId: 'u_xu',
      owner: '许砚',
      department: '客户成功部',
      permission: 'DEPARTMENT',
      tags: ['客户成功', '复盘'],
      summary: '年度续约率、NPS 与重点客户经营动作复盘，含 2027 年客户分层策略。',
      versions: [
        { version: 'v2.0', size: 4718592, author: '许砚', note: '补充重点客户续约计划', createdAt: at(0, '10:30'), current: true },
        { version: 'v1.0', size: 4404019, author: '许砚', note: '初稿', createdAt: at(-3, '21:00'), current: false }
      ]
    },
    {
      id: 'doc_011',
      folderId: 'fld_template',
      name: '项目立项模板',
      version: 'v1.0',
      type: 'DOC',
      size: 204800,
      updatedAt: at(-25, '10:00'),
      ownerId: 'u_shen',
      owner: '沈聿',
      department: '综合管理部',
      permission: 'PUBLIC',
      tags: ['模板', '立项'],
      summary: '项目背景、目标、范围、里程碑、预算与风险的标准立项模板。',
      versions: [
        { version: 'v1.0', size: 204800, author: '沈聿', note: '初版发布', createdAt: at(-25, '10:00'), current: true }
      ]
    },
    {
      id: 'doc_012',
      folderId: 'fld_template',
      name: '会议纪要模板',
      version: 'v1.2',
      type: 'DOC',
      size: 153600,
      updatedAt: at(-12, '09:20'),
      ownerId: 'u_shen',
      owner: '沈聿',
      department: '综合管理部',
      permission: 'PUBLIC',
      tags: ['模板', '会议纪要'],
      summary: '会议信息、参会人、议题结论与行动项的标准纪要结构。',
      versions: [
        { version: 'v1.2', size: 153600, author: '沈聿', note: '增加行动项负责人与截止时间字段', createdAt: at(-12, '09:20'), current: true }
      ]
    }
  ]

  const meetings = [
    {
      id: 'mt_001',
      title: '产品与研发周会',
      roomId: 'room_yunshu',
      room: '云枢厅',
      organizer: '林清越',
      organizerId: 'u_lin',
      startAt: at(0, '09:30'),
      endAt: at(0, '10:30'),
      status: 'BOOKED',
      type: '周会',
      participants: participants([
        ['u_lin', '主持人', 'ACCEPTED'],
        ['u_chen', '参会人', 'ACCEPTED'],
        ['u_zhou', '参会人', 'ACCEPTED'],
        ['u_jiang', '参会人', 'ACCEPTED'],
        ['u_gu', '参会人', 'INVITED'],
        ['u_qi', '记录人', 'ACCEPTED']
      ]),
      agenda: [
        'P16 协同办公前端联调进度与验收口径',
        '统一工作台 V3.2 灰度问题收敛',
        '2027 年 Q1 研发排期与人力缺口'
      ],
      minutes: '',
      minutesUpdatedAt: ''
    },
    {
      id: 'mt_002',
      title: '客户成功季度复盘',
      roomId: 'room_jianshan',
      room: '见山阁',
      organizer: '许砚',
      organizerId: 'u_xu',
      startAt: at(0, '14:00'),
      endAt: at(0, '15:00'),
      status: 'BOOKED',
      type: '复盘会',
      participants: participants([
        ['u_xu', '主持人', 'ACCEPTED'],
        ['u_chen', '参会人', 'ACCEPTED'],
        ['u_lin', '参会人', 'INVITED'],
        ['u_luo', '参会人', 'ACCEPTED'],
        ['u_qi', '参会人', 'DECLINED']
      ]),
      agenda: ['Q4 续约与回款完成情况', '重点客户风险与经营动作', '2027 年客户分层与服务包设计'],
      minutes: '',
      minutesUpdatedAt: ''
    },
    {
      id: 'mt_003',
      title: '协同办公 P16 迭代评审',
      roomId: 'room_online',
      room: '线上会议室',
      organizer: '陈亦然',
      organizerId: 'u_chen',
      startAt: at(0, '16:30'),
      endAt: at(0, '17:15'),
      status: 'BOOKED',
      type: '评审会',
      participants: participants([
        ['u_chen', '主持人', 'ACCEPTED'],
        ['u_lin', '参会人', 'ACCEPTED'],
        ['u_zhou', '参会人', 'ACCEPTED'],
        ['u_su', '参会人', 'INVITED'],
        ['u_he', '参会人', 'ACCEPTED'],
        ['u_gu', '参会人', 'ACCEPTED'],
        ['u_wen', '参会人', 'INVITED']
      ]),
      agenda: ['公告已读回执与催办', '文档目录、版本与权限标识', '会议纪要与任务状态流转演示'],
      minutes: '',
      minutesUpdatedAt: ''
    },
    {
      id: 'mt_004',
      title: '数字化中心例会',
      roomId: 'room_yunshu',
      room: '云枢厅',
      organizer: '陈亦然',
      organizerId: 'u_chen',
      startAt: at(1, '10:00'),
      endAt: at(1, '11:00'),
      status: 'BOOKED',
      type: '例会',
      participants: participants([
        ['u_chen', '主持人', 'ACCEPTED'],
        ['u_gu', '参会人', 'ACCEPTED'],
        ['u_zhou', '参会人', 'ACCEPTED'],
        ['u_he', '参会人', 'INVITED']
      ]),
      agenda: ['周度重点事项对齐', '跨域集成风险同步'],
      minutes: '',
      minutesUpdatedAt: ''
    },
    {
      id: 'mt_005',
      title: '2027 年度预算沟通会',
      roomId: 'room_jianshan',
      room: '见山阁',
      organizer: '罗嘉禾',
      organizerId: 'u_luo',
      startAt: at(2, '14:00'),
      endAt: at(2, '16:00'),
      status: 'BOOKED',
      type: '沟通会',
      participants: participants([
        ['u_luo', '主持人', 'ACCEPTED'],
        ['u_chen', '参会人', 'INVITED'],
        ['u_su', '参会人', 'ACCEPTED'],
        ['u_xu', '参会人', 'INVITED']
      ]),
      agenda: ['数字化投入口径', '人力编制与外包预算', 'SaaS 订阅与私有化成本分摊'],
      minutes: '',
      minutesUpdatedAt: ''
    },
    {
      id: 'mt_006',
      title: '信息安全专题会',
      roomId: 'room_tingyu',
      room: '听雨轩',
      organizer: '何知远',
      organizerId: 'u_he',
      startAt: at(-3, '15:00'),
      endAt: at(-3, '16:00'),
      status: 'FINISHED',
      type: '专题会',
      participants: participants([
        ['u_he', '主持人', 'ACCEPTED'],
        ['u_chen', '参会人', 'ACCEPTED'],
        ['u_gu', '参会人', 'ACCEPTED'],
        ['u_wen', '参会人', 'ACCEPTED']
      ]),
      agenda: ['等保三级技术项整改进度', '数据出境场景梳理', '日志留存与审计抽查'],
      minutes: '1. 等保三级技术项已完成 18/21，剩余日志留存与备份恢复演练于 12 月 25 日前闭环。\n2. 数据出境场景共识别 4 个，均需补充标准合同与影响评估，由法务部牵头。\n3. 12 月 26 日起开展季度审计抽查，各系统负责人提前准备账号权限清单。',
      minutesUpdatedAt: at(-3, '16:40')
    },
    {
      id: 'mt_007',
      title: '工作台体验走查',
      roomId: 'room_yunshu',
      room: '云枢厅',
      organizer: '林清越',
      organizerId: 'u_lin',
      startAt: at(-1, '10:00'),
      endAt: at(-1, '11:30'),
      status: 'FINISHED',
      type: '走查',
      participants: participants([
        ['u_lin', '主持人', 'ACCEPTED'],
        ['u_chen', '参会人', 'ACCEPTED'],
        ['u_zhou', '参会人', 'ACCEPTED'],
        ['u_qi', '参会人', 'ACCEPTED']
      ]),
      agenda: ['应用中心信息密度', '移动端导航与信息层级', '协同办公入口一致性'],
      minutes: '1. 应用中心按业务域分组，协同办公入口文案统一为「丰麟云协同·协同办公」。\n2. 移动端顶部操作收纳至更多菜单，保留刷新与返回。\n3. 协同首页优先呈现未读公告与今日会议，待办与任务次之。',
      minutesUpdatedAt: at(-1, '12:10')
    },
    {
      id: 'mt_008',
      title: '品牌视觉升级评审',
      roomId: 'room_tingyu',
      room: '听雨轩',
      organizer: '祁南',
      organizerId: 'u_qi',
      startAt: at(1, '15:00'),
      endAt: at(1, '16:00'),
      status: 'CANCELLED',
      type: '评审会',
      participants: participants([
        ['u_qi', '主持人', 'ACCEPTED'],
        ['u_chen', '参会人', 'DECLINED']
      ]),
      agenda: ['品牌色与组件规范'],
      minutes: '',
      minutesUpdatedAt: ''
    }
  ]

  const schedules = [
    { id: 'sc_001', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '产品与研发周会', type: 'MEETING', startAt: at(0, '09:30'), endAt: at(0, '10:30'), location: '云枢厅', visibility: 'TEAM' },
    { id: 'sc_002', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '专注：协同办公前端联调', type: 'FOCUS', startAt: at(0, '10:40'), endAt: at(0, '12:00'), location: '工位', visibility: 'PRIVATE' },
    { id: 'sc_003', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '客户成功季度复盘', type: 'MEETING', startAt: at(0, '14:00'), endAt: at(0, '15:00'), location: '见山阁', visibility: 'TEAM' },
    { id: 'sc_004', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '协同办公 P16 迭代评审', type: 'REVIEW', startAt: at(0, '16:30'), endAt: at(0, '17:15'), location: '线上会议室', visibility: 'TEAM' },
    { id: 'sc_005', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '数字化中心例会', type: 'MEETING', startAt: at(1, '10:00'), endAt: at(1, '11:00'), location: '云枢厅', visibility: 'TEAM' },
    { id: 'sc_006', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '人才盘点评审', type: 'REVIEW', startAt: at(1, '15:00'), endAt: at(1, '16:30'), location: '见山阁', visibility: 'PRIVATE' },
    { id: 'sc_007', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '客户拜访：丰麟制造', type: 'TRAVEL', startAt: at(2, '09:00'), endAt: at(2, '12:00'), location: '客户现场', visibility: 'TEAM' },
    { id: 'sc_008', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '2027 年度预算沟通会', type: 'MEETING', startAt: at(2, '14:00'), endAt: at(2, '16:00'), location: '见山阁', visibility: 'TEAM' },
    { id: 'sc_009', ownerId: 'u_chen', owner: '陈亦然', department: '数字化中心', title: '季度复盘材料整理', type: 'FOCUS', startAt: at(-1, '14:00'), endAt: at(-1, '17:00'), location: '工位', visibility: 'PRIVATE' },
    { id: 'sc_010', ownerId: 'u_lin', owner: '林清越', department: '产品研发部', title: '协同办公需求澄清', type: 'MEETING', startAt: at(0, '11:00'), endAt: at(0, '12:00'), location: '听雨轩', visibility: 'TEAM' },
    { id: 'sc_011', ownerId: 'u_lin', owner: '林清越', department: '产品研发部', title: '原型走查', type: 'REVIEW', startAt: at(0, '15:00'), endAt: at(0, '16:00'), location: '工位', visibility: 'TEAM' },
    { id: 'sc_012', ownerId: 'u_zhou', owner: '周予安', department: '平台研发部', title: '前端联调', type: 'FOCUS', startAt: at(0, '09:00'), endAt: at(0, '12:00'), location: '工位', visibility: 'TEAM' },
    { id: 'sc_013', ownerId: 'u_zhou', owner: '周予安', department: '平台研发部', title: '组件评审', type: 'REVIEW', startAt: at(1, '14:00'), endAt: at(1, '15:00'), location: '听雨轩', visibility: 'TEAM' },
    { id: 'sc_014', ownerId: 'u_su', owner: '苏见微', department: '人力资源部', title: '组织架构调整沟通', type: 'MEETING', startAt: at(0, '13:30'), endAt: at(0, '14:30'), location: '见山阁', visibility: 'TEAM' },
    { id: 'sc_015', ownerId: 'u_su', owner: '苏见微', department: '人力资源部', title: '年度评优提名汇总', type: 'FOCUS', startAt: at(1, '09:30'), endAt: at(1, '12:00'), location: '工位', visibility: 'TEAM' },
    { id: 'sc_016', ownerId: 'u_he', owner: '何知远', department: '安全合规部', title: '等保整改复核', type: 'REVIEW', startAt: at(0, '10:00'), endAt: at(0, '11:30'), location: '听雨轩', visibility: 'TEAM' },
    { id: 'sc_017', ownerId: 'u_he', owner: '何知远', department: '安全合规部', title: '数据出境影响评估', type: 'FOCUS', startAt: at(2, '10:00'), endAt: at(2, '12:00'), location: '工位', visibility: 'TEAM' },
    { id: 'sc_018', ownerId: 'u_gu', owner: '顾行舟', department: '数字化中心', title: 'V3.2 发布演练', type: 'REVIEW', startAt: at(3, '15:00'), endAt: at(3, '18:00'), location: '云枢厅', visibility: 'TEAM' }
  ]

  const tasks = [
    {
      id: 'tk_001',
      code: 'OAC-216',
      title: '完成协同办公 P16 前端联调与截图交付',
      status: 'IN_PROGRESS',
      priority: 'HIGH',
      ownerId: 'u_chen',
      owner: '陈亦然',
      department: '数字化中心',
      collaborators: ['周予安', '林清越'],
      dueAt: at(0, '18:00'),
      progress: 72,
      tags: ['P16', '前端'],
      description: '按 oac.yaml 契约完成真实接口映射，补齐权限、响应式与空/错/加载态，并输出 6-8 张验收截图。',
      createdAt: at(-4, '09:00'),
      updatedAt: at(0, '08:50'),
      comments: [
        { id: 'c_001', author: '林清越', at: at(-1, '17:20'), content: '公告已读回执需要支持按部门筛选，截图里保留一版桌面端。' },
        { id: 'c_002', author: '周予安', at: at(0, '08:50'), content: '5181 端口已预留，工作台装载路径按 /apps/oac 对齐。' }
      ]
    },
    {
      id: 'tk_002',
      code: 'OAC-219',
      title: '输出 2027 年数字化预算初稿',
      status: 'TODO',
      priority: 'HIGH',
      ownerId: 'u_chen',
      owner: '陈亦然',
      department: '数字化中心',
      collaborators: ['罗嘉禾'],
      dueAt: at(3, '18:00'),
      progress: 10,
      tags: ['预算', '2027'],
      description: '汇总 SaaS 订阅、私有化交付与人力投入，形成预算初稿并提交财务中心评审。',
      createdAt: at(-2, '10:00'),
      updatedAt: at(-2, '10:00'),
      comments: []
    },
    {
      id: 'tk_003',
      code: 'OAC-203',
      title: '公告已读回执口径与催办规则',
      status: 'REVIEW',
      priority: 'MEDIUM',
      ownerId: 'u_su',
      owner: '苏见微',
      department: '人力资源部',
      collaborators: ['陈亦然'],
      dueAt: at(1, '18:00'),
      progress: 90,
      tags: ['公告', '规则'],
      description: '确认已读口径按人去重统计，明确 24 小时未读的催办节奏与回执导出字段。',
      createdAt: at(-6, '14:00'),
      updatedAt: at(0, '09:20'),
      comments: [
        { id: 'c_003', author: '苏见微', at: at(0, '09:20'), content: '催办规则已经和行政确认，待陈亦然验收后归档。' }
      ]
    },
    {
      id: 'tk_004',
      code: 'OAC-198',
      title: '工作台应用中心协同入口文案更新',
      status: 'DONE',
      priority: 'LOW',
      ownerId: 'u_chen',
      owner: '陈亦然',
      department: '数字化中心',
      collaborators: ['林清越'],
      dueAt: at(-1, '18:00'),
      progress: 100,
      tags: ['工作台', '文案'],
      description: '将应用中心「协同」占位更新为「丰麟云协同·协同办公」，入口指向 /apps/oac。',
      createdAt: at(-5, '11:00'),
      updatedAt: at(-1, '16:40'),
      comments: [
        { id: 'c_004', author: '林清越', at: at(-1, '16:40'), content: '文案已确认，mock 与真实模式均可启动。' }
      ]
    },
    {
      id: 'tk_005',
      code: 'OAC-221',
      title: '等保三级自查结果汇总',
      status: 'IN_PROGRESS',
      priority: 'HIGH',
      ownerId: 'u_he',
      owner: '何知远',
      department: '安全合规部',
      collaborators: ['顾行舟', '温故'],
      dueAt: at(2, '18:00'),
      progress: 55,
      tags: ['等保', '安全'],
      description: '汇总各系统自查表，输出整改台账与责任人，12 月 25 日前提交管理委员会。',
      createdAt: at(-3, '09:30'),
      updatedAt: at(0, '08:30'),
      comments: []
    },
    {
      id: 'tk_006',
      code: 'OAC-207',
      title: '新版通讯录灰度发布',
      status: 'REVIEW',
      priority: 'MEDIUM',
      ownerId: 'u_zhou',
      owner: '周予安',
      department: '平台研发部',
      collaborators: ['陈亦然'],
      dueAt: at(1, '12:00'),
      progress: 85,
      tags: ['通讯录', '灰度'],
      description: '按租户灰度 20%，验证组织树加载性能与移动端适配。',
      createdAt: at(-4, '10:00'),
      updatedAt: at(-1, '19:00'),
      comments: []
    },
    {
      id: 'tk_007',
      code: 'OAC-224',
      title: 'Q4 合同台账归档',
      status: 'TODO',
      priority: 'MEDIUM',
      ownerId: 'u_luo',
      owner: '罗嘉禾',
      department: '财务中心',
      collaborators: [],
      dueAt: at(4, '18:00'),
      progress: 0,
      tags: ['合同', '归档'],
      description: '核对合同金额、履约节点与回款计划，完成 Q4 台账归档。',
      createdAt: at(-1, '15:00'),
      updatedAt: at(-1, '15:00'),
      comments: []
    },
    {
      id: 'tk_008',
      code: 'OAC-191',
      title: '会议室设备巡检',
      status: 'DONE',
      priority: 'LOW',
      ownerId: 'u_shen',
      owner: '沈聿',
      department: '综合管理部',
      collaborators: [],
      dueAt: at(-2, '18:00'),
      progress: 100,
      tags: ['行政', '会议'],
      description: '巡检 11F/12F 会议室投屏、麦克风与视频终端，登记故障并跟进维修。',
      createdAt: at(-7, '09:00'),
      updatedAt: at(-2, '17:30'),
      comments: []
    },
    {
      id: 'tk_009',
      code: 'OAC-228',
      title: '协同办公使用培训材料',
      status: 'TODO',
      priority: 'MEDIUM',
      ownerId: 'u_lin',
      owner: '林清越',
      department: '产品研发部',
      collaborators: ['苏见微'],
      dueAt: at(5, '18:00'),
      progress: 20,
      tags: ['培训', '协同办公'],
      description: '编制公告、文档、会议与任务的操作指引，配合 1 月全员培训。',
      createdAt: at(-2, '11:00'),
      updatedAt: at(0, '10:00'),
      comments: []
    },
    {
      id: 'tk_010',
      code: 'OAC-213',
      title: '文档库权限矩阵梳理',
      status: 'IN_PROGRESS',
      priority: 'MEDIUM',
      ownerId: 'u_he',
      owner: '何知远',
      department: '安全合规部',
      collaborators: ['林清越', '陈亦然'],
      dueAt: at(3, '12:00'),
      progress: 40,
      tags: ['文档', '权限'],
      description: '按全员/部门/私有梳理文档目录权限，补充敏感文件的下载审计要求。',
      createdAt: at(-5, '16:00'),
      updatedAt: at(-1, '11:00'),
      comments: []
    },
    {
      id: 'tk_011',
      code: 'OAC-220',
      title: '客户成功年度复盘材料定稿',
      status: 'REVIEW',
      priority: 'HIGH',
      ownerId: 'u_xu',
      owner: '许砚',
      department: '客户成功部',
      collaborators: ['祁南'],
      dueAt: at(0, '20:00'),
      progress: 95,
      tags: ['客户成功', '复盘'],
      description: '补齐重点客户续约计划与 NPS 分析，提交客户成功季度复盘会评审。',
      createdAt: at(-3, '09:00'),
      updatedAt: at(0, '10:30'),
      comments: []
    },
    {
      id: 'tk_012',
      code: 'OAC-226',
      title: '办公区搬迁座位图确认',
      status: 'TODO',
      priority: 'LOW',
      ownerId: 'u_shen',
      owner: '沈聿',
      department: '综合管理部',
      collaborators: ['陈亦然', '许砚'],
      dueAt: at(6, '18:00'),
      progress: 5,
      tags: ['行政', '搬迁'],
      description: '与数字化中心、客户成功部确认 11F 东区座位安排，输出最终座位图。',
      createdAt: at(-1, '09:40'),
      updatedAt: at(-1, '09:40'),
      comments: []
    }
  ]

  const todos = [
    { id: 'td_001', title: '确认《2027 年度组织架构调整》公告并回执', type: 'ANNOUNCEMENT', priority: 'HIGH', status: 'PENDING', dueAt: at(0, '12:00'), relatedId: 'a_001' },
    { id: 'td_002', title: '提交协同办公 P16 验收材料', type: 'TASK', priority: 'HIGH', status: 'PENDING', dueAt: at(0, '18:00'), relatedId: 'tk_001' },
    { id: 'td_003', title: '参加协同办公 P16 迭代评审', type: 'MEETING', priority: 'MEDIUM', status: 'PENDING', dueAt: at(0, '16:30'), relatedId: 'mt_003' },
    { id: 'td_004', title: '审阅《协同办公需求说明书》v1.4', type: 'DOCUMENT', priority: 'MEDIUM', status: 'PENDING', dueAt: at(0, '17:00'), relatedId: 'doc_007' },
    { id: 'td_005', title: '复核等保三级自查结果汇总', type: 'TASK', priority: 'HIGH', status: 'PENDING', dueAt: at(1, '18:00'), relatedId: 'tk_005' }
  ]

  // ---------------------------------------------------------------- 档案管理
  const archiveCategories = [
    { id: 'ac_hr', code: 'HR', name: '人力资源档案', description: '组织架构、岗位任职、招聘录用与员工关系材料' },
    { id: 'ac_fin', code: 'FIN', name: '财务与会计档案', description: '决算报告、审计底稿、会计凭证与税务资料' },
    { id: 'ac_legal', code: 'LEGAL', name: '法务与合同档案', description: '框架协议、补充协议、授权与用印文件' },
    { id: 'ac_project', code: 'PRJ', name: '项目与交付档案', description: '立项、验收、交付物与项目复盘材料' },
    { id: 'ac_admin', code: 'ADMIN', name: '行政与会议档案', description: '办公会纪要、公文流转与行政事项记录' }
  ]

  const archiveVolumes = [
    {
      id: 'ar_001',
      code: 'HR·2026·YW-0142',
      title: '2026 年度组织架构调整与岗位任职档案',
      categoryId: 'ac_hr',
      categoryName: '人力资源档案',
      year: 2026,
      department: '人力资源部',
      securityLevel: 'INTERNAL',
      retention: 'PERMANENT',
      retentionEndAt: '',
      retentionStatus: 'NORMAL',
      status: 'CLOSED',
      fileCount: 4,
      pageCount: 186,
      size: 8847360,
      custodian: '苏见微',
      custodianId: 'u_su',
      location: 'A 区 12F 综合档案室 · 柜 A-03',
      description: '收录 2027 年度组织架构调整方案、岗位任职批复、部门职责交接清单与员工签收记录，作为永久保管档案。',
      keywords: ['组织架构', '岗位任职', '2027', '永久保管'],
      updatedAt: at(-1, '16:40'),
      createdAt: at(-40, '09:00'),
      files: [
        { id: 'af_001', archiveNo: 'HR·2026·YW-0142-001', title: '关于 2027 年度组织架构调整的通知（正式版）', docDate: d(-30), pageCount: 12, size: 1835008, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['组织架构', '正式发文'] },
        { id: 'af_002', archiveNo: 'HR·2026·YW-0142-002', title: '关键岗位任职批复与任免呈批表', docDate: d(-28), pageCount: 46, size: 2310144, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['任职', '任免'] },
        { id: 'af_003', archiveNo: 'HR·2026·YW-0142-003', title: '各部门职责交接清单（汇总）', docDate: d(-25), pageCount: 88, size: 3358720, format: 'XLSX', securityLevel: 'INTERNAL', status: '复制件', keywords: ['职责交接', '清单'] },
        { id: 'af_004', archiveNo: 'HR·2026·YW-0142-004', title: '员工告知与签收记录扫描件', docDate: d(-22), pageCount: 40, size: 1343488, format: 'PDF', securityLevel: 'INTERNAL', status: '复制件', keywords: ['签收', '告知'] }
      ],
      versions: [
        { version: 'v2.0', note: '补充岗位任职批复与员工签收记录', author: '苏见微', createdAt: at(-1, '16:40'), current: true },
        { version: 'v1.0', note: '按年度立卷归档', author: '沈聿', createdAt: at(-40, '09:00'), current: false }
      ],
      accessLogs: [
        { id: 'al_001', at: at(-1, '09:12'), user: '陈亦然', action: '查阅案卷', detail: '查阅卷内目录与岗位任职批复', ip: '10.20.31.42' },
        { id: 'al_002', at: at(-3, '14:20'), user: '苏见微', action: '登记新版本', detail: 'v1.0 → v2.0，补充签收记录', ip: '10.20.18.7' },
        { id: 'al_003', at: at(-9, '10:05'), user: '何知远', action: '密级复核', detail: '按等保三级要求复核内部级标识', ip: '10.20.9.61' }
      ]
    },
    {
      id: 'ar_002',
      code: 'FIN·2021·CW-0087',
      title: '2021 年度财务决算与审计报告档案',
      categoryId: 'ac_fin',
      categoryName: '财务与会计档案',
      year: 2021,
      department: '财务中心',
      securityLevel: 'INTERNAL',
      retention: '10Y',
      retentionEndAt: d(-12),
      retentionStatus: 'EXPIRED',
      status: 'CLOSED',
      fileCount: 3,
      pageCount: 268,
      size: 12582912,
      custodian: '罗嘉禾',
      custodianId: 'u_luo',
      location: 'B 区 11F 财务档案室 · 柜 F-11',
      description: '含年度决算报表、审计报告正本与审计调整底稿，保管期限 10 年，已到期待鉴定后处置。',
      keywords: ['财务决算', '审计', '到期鉴定'],
      updatedAt: at(-15, '11:20'),
      createdAt: at(-1700, '09:30'),
      files: [
        { id: 'af_011', archiveNo: 'FIN·2021·CW-0087-001', title: '2021 年度财务决算报表（正本）', docDate: d(-1500), pageCount: 96, size: 5242880, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['决算', '报表'] },
        { id: 'af_012', archiveNo: 'FIN·2021·CW-0087-002', title: '年度审计报告及管理建议书', docDate: d(-1480), pageCount: 112, size: 4194304, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['审计', '建议书'] },
        { id: 'af_013', archiveNo: 'FIN·2021·CW-0087-003', title: '审计调整底稿与科目余额表', docDate: d(-1470), pageCount: 60, size: 3145728, format: 'XLSX', securityLevel: 'INTERNAL', status: '复制件', keywords: ['底稿', '科目余额'] }
      ],
      versions: [
        { version: 'v1.0', note: '决算完成后立卷归档', author: '罗嘉禾', createdAt: at(-1700, '09:30'), current: true }
      ],
      accessLogs: [
        { id: 'al_011', at: at(-15, '11:20'), user: '罗嘉禾', action: '查阅案卷', detail: '核对到期鉴定清单', ip: '10.20.12.31' },
        { id: 'al_012', at: at(-40, '15:02'), user: '何知远', action: '到期核查', detail: '列入 2026 年到期档案鉴定批次', ip: '10.20.9.61' }
      ]
    },
    {
      id: 'ar_003',
      code: 'LEGAL·2023·HT-0311',
      title: '云枢平台私有化部署框架协议及补充协议',
      categoryId: 'ac_legal',
      categoryName: '法务与合同档案',
      year: 2023,
      department: '法务部',
      securityLevel: 'SECRET',
      retention: '30Y',
      retentionEndAt: d(18),
      retentionStatus: 'DUE_SOON',
      status: 'ACTIVE',
      fileCount: 3,
      pageCount: 142,
      size: 7025459,
      custodian: '温故',
      custodianId: 'u_wen',
      location: 'A 区 12F 机要档案室 · 柜 S-02（双人双锁）',
      description: '集团重点客户私有化部署框架协议、保密附件与两次补充协议，机密级，借阅须部门负责人与法务双重审批。',
      keywords: ['私有化', '框架协议', '保密', '重点客户'],
      updatedAt: at(-2, '15:30'),
      createdAt: at(-900, '10:10'),
      files: [
        { id: 'af_021', archiveNo: 'LEGAL·2023·HT-0311-001', title: '私有化部署框架协议（签署正本）', docDate: d(-880), pageCount: 68, size: 3145728, format: 'PDF', securityLevel: 'SECRET', status: '原件', keywords: ['框架协议', '正本'] },
        { id: 'af_022', archiveNo: 'LEGAL·2023·HT-0311-002', title: '保密与数据处理补充协议', docDate: d(-540), pageCount: 32, size: 1835008, format: 'PDF', securityLevel: 'SECRET', status: '原件', keywords: ['保密', '数据处理'] },
        { id: 'af_023', archiveNo: 'LEGAL·2023·HT-0311-003', title: '第二次补充协议（交付范围调整）', docDate: d(-90), pageCount: 42, size: 2048000, format: 'PDF', securityLevel: 'SECRET', status: '复制件', keywords: ['补充协议', '交付范围'] }
      ],
      versions: [
        { version: 'v1.2', note: '补录第二次补充协议并更新到期日', author: '温故', createdAt: at(-2, '15:30'), current: true },
        { version: 'v1.1', note: '补录保密与数据处理补充协议', author: '温故', createdAt: at(-500, '14:00'), current: false },
        { version: 'v1.0', note: '框架协议签署后立卷', author: '温故', createdAt: at(-900, '10:10'), current: false }
      ],
      accessLogs: [
        { id: 'al_021', at: at(-2, '15:30'), user: '温故', action: '登记新版本', detail: 'v1.1 → v1.2，补录第二次补充协议', ip: '10.20.21.16' },
        { id: 'al_022', at: at(-6, '10:45'), user: '林清越', action: '借阅审批通过', detail: '复制件借阅，用途：核对交付范围', ip: '10.20.33.28' },
        { id: 'al_023', at: at(-7, '16:12'), user: '何知远', action: '查阅案卷', detail: '等保三级年度抽查', ip: '10.20.9.61' }
      ]
    },
    {
      id: 'ar_004',
      code: 'PRJ·2025·XM-0206',
      title: '丰麟云枢统一工作台 P30 交付档案',
      categoryId: 'ac_project',
      categoryName: '项目与交付档案',
      year: 2025,
      department: '平台研发部',
      securityLevel: 'INTERNAL',
      retention: '10Y',
      retentionEndAt: d(1150),
      retentionStatus: 'NORMAL',
      status: 'ACTIVE',
      fileCount: 4,
      pageCount: 324,
      size: 15728640,
      custodian: '周予安',
      custodianId: 'u_zhou',
      location: 'C 区 10F 项目档案室 · 柜 P-08',
      description: '统一工作台 P30 交付物、验收记录、性能压测报告与上线回滚预案，作为后续版本基线参考。',
      keywords: ['P30', '统一工作台', '交付', '验收'],
      updatedAt: at(-4, '17:05'),
      createdAt: at(-300, '09:00'),
      files: [
        { id: 'af_031', archiveNo: 'PRJ·2025·XM-0206-001', title: 'P30 交付物清单与版本基线说明', docDate: d(-280), pageCount: 54, size: 2097152, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['交付物', '基线'] },
        { id: 'af_032', archiveNo: 'PRJ·2025·XM-0206-002', title: '验收测试报告与缺陷闭环记录', docDate: d(-260), pageCount: 128, size: 5242880, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['验收', '缺陷'] },
        { id: 'af_033', archiveNo: 'PRJ·2025·XM-0206-003', title: '性能压测与容量评估报告', docDate: d(-250), pageCount: 76, size: 4194304, format: 'PDF', securityLevel: 'INTERNAL', status: '复制件', keywords: ['压测', '容量'] },
        { id: 'af_034', archiveNo: 'PRJ·2025·XM-0206-004', title: '上线回滚预案与演练记录', docDate: d(-240), pageCount: 66, size: 4194304, format: 'DOCX', securityLevel: 'INTERNAL', status: '复制件', keywords: ['回滚', '演练'] }
      ],
      versions: [
        { version: 'v1.1', note: '补录上线回滚演练记录', author: '周予安', createdAt: at(-4, '17:05'), current: true },
        { version: 'v1.0', note: '项目验收后立卷', author: '周予安', createdAt: at(-300, '09:00'), current: false }
      ],
      accessLogs: [
        { id: 'al_031', at: at(-4, '17:05'), user: '周予安', action: '登记新版本', detail: 'v1.0 → v1.1，补录演练记录', ip: '10.20.44.19' },
        { id: 'al_032', at: at(-11, '11:30'), user: '江以宁', action: '查阅案卷', detail: '参考性能压测口径', ip: '10.20.44.52' }
      ]
    },
    {
      id: 'ar_005',
      code: 'ADMIN·2022·HY-0451',
      title: '2022 年度总经理办公会会议纪要档案',
      categoryId: 'ac_admin',
      categoryName: '行政与会议档案',
      year: 2022,
      department: '综合管理部',
      securityLevel: 'INTERNAL',
      retention: '5Y',
      retentionEndAt: d(-40),
      retentionStatus: 'EXPIRED',
      status: 'CLOSED',
      fileCount: 2,
      pageCount: 96,
      size: 4194304,
      custodian: '沈聿',
      custodianId: 'u_shen',
      location: 'A 区 12F 综合档案室 · 柜 M-05',
      description: '2022 年度总经理办公会纪要汇编与决议事项跟踪表，保管期限 5 年，已到期待鉴定。',
      keywords: ['办公会', '纪要', '到期鉴定'],
      updatedAt: at(-22, '10:00'),
      createdAt: at(-1400, '09:00'),
      files: [
        { id: 'af_041', archiveNo: 'ADMIN·2022·HY-0451-001', title: '总经理办公会纪要汇编（2022 年度）', docDate: d(-1300), pageCount: 64, size: 2621440, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['纪要', '汇编'] },
        { id: 'af_042', archiveNo: 'ADMIN·2022·HY-0451-002', title: '决议事项跟踪与销项表', docDate: d(-1280), pageCount: 32, size: 1572864, format: 'XLSX', securityLevel: 'INTERNAL', status: '复制件', keywords: ['决议', '跟踪'] }
      ],
      versions: [
        { version: 'v1.0', note: '年度终了后立卷', author: '沈聿', createdAt: at(-1400, '09:00'), current: true }
      ],
      accessLogs: [
        { id: 'al_041', at: at(-22, '10:00'), user: '沈聿', action: '到期核查', detail: '发起到期档案鉴定流程', ip: '10.20.15.8' }
      ]
    },
    {
      id: 'ar_006',
      code: 'HR·2024·ZP-0129',
      title: '2024 届校园招聘与录用档案',
      categoryId: 'ac_hr',
      categoryName: '人力资源档案',
      year: 2024,
      department: '人力资源部',
      securityLevel: 'INTERNAL',
      retention: '5Y',
      retentionEndAt: d(25),
      retentionStatus: 'DUE_SOON',
      status: 'CLOSED',
      fileCount: 3,
      pageCount: 210,
      size: 6291456,
      custodian: '苏见微',
      custodianId: 'u_su',
      location: 'A 区 12F 综合档案室 · 柜 A-07',
      description: '2024 届校园招聘计划、面试评价与录用审批材料，临期提醒中，需确认是否延长保管期限。',
      keywords: ['校园招聘', '录用', '临期提醒'],
      updatedAt: at(-8, '14:15'),
      createdAt: at(-620, '09:30'),
      files: [
        { id: 'af_051', archiveNo: 'HR·2024·ZP-0129-001', title: '2024 届校园招聘计划与宣讲方案', docDate: d(-600), pageCount: 58, size: 2097152, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['招聘计划', '宣讲'] },
        { id: 'af_052', archiveNo: 'HR·2024·ZP-0129-002', title: '面试评价表与录用审批单', docDate: d(-580), pageCount: 112, size: 3145728, format: 'PDF', securityLevel: 'INTERNAL', status: '原件', keywords: ['面试', '录用审批'] },
        { id: 'af_053', archiveNo: 'HR·2024·ZP-0129-003', title: '录用人员报到与背景核验记录', docDate: d(-560), pageCount: 40, size: 1048576, format: 'PDF', securityLevel: 'INTERNAL', status: '复制件', keywords: ['报到', '背调'] }
      ],
      versions: [
        { version: 'v1.0', note: '招聘项目结束后立卷', author: '苏见微', createdAt: at(-620, '09:30'), current: true }
      ],
      accessLogs: [
        { id: 'al_051', at: at(-8, '14:15'), user: '苏见微', action: '查阅案卷', detail: '核对临期档案保管期限', ip: '10.20.18.7' }
      ]
    }
  ]

  const archiveBorrows = [
    {
      id: 'br_001',
      code: 'JY-2026-0031',
      volumeId: 'ar_003',
      volumeCode: 'LEGAL·2023·HT-0311',
      volumeTitle: '云枢平台私有化部署框架协议及补充协议',
      fileId: 'af_023',
      fileTitle: '第二次补充协议（交付范围调整）',
      applicant: '林清越',
      applicantId: 'u_lin',
      department: '产品研发部',
      purpose: '核对私有化部署交付范围与补充协议条款，用于 P34 需求评审',
      borrowType: 'COPY',
      status: 'PENDING',
      submittedAt: at(-1, '10:20'),
      days: 7,
      dueAt: '',
      approvedAt: '',
      approver: '',
      approverId: '',
      comment: ''
    },
    {
      id: 'br_002',
      code: 'JY-2026-0028',
      volumeId: 'ar_004',
      volumeCode: 'PRJ·2025·XM-0206',
      volumeTitle: '丰麟云枢统一工作台 P30 交付档案',
      fileId: 'af_032',
      fileTitle: '验收测试报告与缺陷闭环记录',
      applicant: '陈亦然',
      applicantId: 'u_chen',
      department: '数字化中心',
      purpose: '复核 P30 验收缺陷闭环情况，作为 P34 基线对照',
      borrowType: 'VIEW',
      status: 'APPROVED',
      submittedAt: at(-4, '09:40'),
      days: 5,
      dueAt: d(2),
      approvedAt: at(-3, '10:00'),
      approver: '沈聿',
      approverId: 'u_shen',
      comment: '同意查阅，请在档案室终端查看，不得拍照外传。'
    },
    {
      id: 'br_003',
      code: 'JY-2026-0019',
      volumeId: 'ar_001',
      volumeCode: 'HR·2026·YW-0142',
      volumeTitle: '2026 年度组织架构调整与岗位任职档案',
      fileId: 'af_003',
      fileTitle: '各部门职责交接清单（汇总）',
      applicant: '陈亦然',
      applicantId: 'u_chen',
      department: '数字化中心',
      purpose: '确认数字化中心并入后的职责交接范围',
      borrowType: 'COPY',
      status: 'RETURNED',
      submittedAt: at(-14, '11:00'),
      days: 3,
      dueAt: at(-9, '11:00'),
      approvedAt: at(-13, '09:20'),
      approver: '苏见微',
      approverId: 'u_su',
      comment: '同意复制，用后请删除本地副本。',
      returnedAt: at(-10, '15:30')
    },
    {
      id: 'br_004',
      code: 'JY-2026-0012',
      volumeId: 'ar_002',
      volumeCode: 'FIN·2021·CW-0087',
      volumeTitle: '2021 年度财务决算与审计报告档案',
      fileId: 'af_011',
      fileTitle: '2021 年度财务决算报表（正本）',
      applicant: '祁南',
      applicantId: 'u_qi',
      department: '品牌市场部',
      purpose: '市场材料引用历史营收数据',
      borrowType: 'ORIGINAL',
      status: 'REJECTED',
      submittedAt: at(-20, '14:00'),
      days: 10,
      dueAt: '',
      approvedAt: at(-19, '09:10'),
      approver: '罗嘉禾',
      approverId: 'u_luo',
      comment: '原件不可外借，请改为申请财务中心出具数据证明。'
    }
  ]

  // ---------------------------------------------------------------- 知识库
  const knowledgeSpaces = [
    { id: 'ks_policy', name: '制度与流程', description: '公司制度、流程规范与操作指引', icon: '制' },
    { id: 'ks_product', name: '产品与研发', description: '产品设计、研发规范与技术方案', icon: '研' },
    { id: 'ks_delivery', name: '客户与交付', description: '实施方法、验收模板与客户案例', icon: '交' },
    { id: 'ks_growth', name: '新人成长', description: '入职指引、岗位地图与学习路径', icon: '新' }
  ]

  const knowledgeCategories = [
    { id: 'kc_office', spaceId: 'ks_policy', name: '协同办公制度' },
    { id: 'kc_security', spaceId: 'ks_policy', name: '信息安全' },
    { id: 'kc_workbench', spaceId: 'ks_product', name: '统一工作台' },
    { id: 'kc_data', spaceId: 'ks_product', name: '数据智能' },
    { id: 'kc_impl', spaceId: 'ks_delivery', name: '实施方法' },
    { id: 'kc_onboard', spaceId: 'ks_growth', name: '入职指引' }
  ]

  const knowledgeArticles = [
    {
      id: 'ka_001',
      code: 'KB-2026-0142',
      spaceId: 'ks_policy',
      spaceName: '制度与流程',
      categoryId: 'kc_office',
      categoryName: '协同办公制度',
      title: '协同办公公告与已读回执操作指引',
      summary: '说明公告发布、置顶、撤回与已读回执的完整操作路径，覆盖管理员与普通员工两类角色。',
      status: 'PUBLISHED',
      visibility: 'PUBLIC',
      author: '林清越',
      authorId: 'u_lin',
      department: '产品研发部',
      version: 'v1.3',
      versionNo: 3,
      publishedAt: at(-12, '10:00'),
      updatedAt: at(-6, '16:20'),
      createdAt: at(-40, '09:30'),
      viewCount: 326,
      reviewer: '陈亦然',
      reviewedAt: at(-12, '09:40'),
      reviewComment: '内容与当前版本一致，同意发布。',
      tags: ['公告', '已读回执', '操作指引'],
      content: [
        '本指引适用于丰麟云枢统一工作台内「协同办公」微应用的公告中心，帮助管理员与员工准确完成公告发布、阅读确认与回执跟踪。',
        '一、发布公告。管理员进入公告中心后点击「发起公告」，选择公告类别与优先级，填写标题、摘要与正文，可勾选置顶并上传附件；保存草稿后可再次编辑，确认无误后发布。',
        '二、阅读回执。公告发布后，员工在工作台首页或公告中心打开公告即自动生成阅读回执，回执包含阅读人与阅读时间，可在公告详情的「已读回执」区域查看。',
        '三、撤回与留痕。已发布公告支持撤回，撤回后不再展示在首页，但历史阅读回执仍完整保留，便于审计追溯。',
        '四、注意事项。涉及薪酬、组织调整等敏感公告建议设置为重要或紧急优先级，并在发布前完成法务与人力资源复核。'
      ],
      attachments: [
        { id: 'att_001', name: '公告发布操作手册.pdf', size: 1258291, contentType: 'application/pdf', uploadedAt: at(-40, '09:30') },
        { id: 'att_002', name: '已读回执导出模板.xlsx', size: 94208, contentType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', uploadedAt: at(-20, '14:10') }
      ],
      versions: [
        { version: 'v1.3', versionNo: 3, note: '补充撤回留痕与敏感公告复核要求', author: '林清越', createdAt: at(-6, '16:20'), current: true },
        { version: 'v1.2', versionNo: 2, note: '补充回执查看路径与导出模板', author: '林清越', createdAt: at(-20, '14:10'), current: false },
        { version: 'v1.0', versionNo: 1, note: '首次发布', author: '林清越', createdAt: at(-40, '09:30'), current: false }
      ],
      comments: [
        { id: 'kc_001', author: '苏见微', at: at(-5, '09:20'), content: '建议补充组织调整类公告的复核责任人，避免口径不一致。' },
        { id: 'kc_002', author: '林清越', at: at(-4, '11:05'), content: '已在第四节补充法务与人力资源复核要求，感谢反馈。' },
        { id: 'kc_003', author: '周予安', at: at(-2, '15:40'), content: '回执导出模板已同步到最新字段，可直接使用。' }
      ]
    },
    {
      id: 'ka_002',
      code: 'KB-2026-0139',
      spaceId: 'ks_product',
      spaceName: '产品与研发',
      categoryId: 'kc_workbench',
      categoryName: '统一工作台',
      title: '统一工作台微前端接入规范（P34 修订）',
      summary: '统一微应用的构建方式、挂载协议、令牌与租户透传、权限点命名与联调检查项。',
      status: 'PUBLISHED',
      visibility: 'DEPARTMENT',
      author: '周予安',
      authorId: 'u_zhou',
      department: '平台研发部',
      version: 'v2.1',
      versionNo: 4,
      publishedAt: at(-9, '11:00'),
      updatedAt: at(-3, '17:40'),
      createdAt: at(-90, '10:00'),
      viewCount: 198,
      reviewer: '陈亦然',
      reviewedAt: at(-9, '10:20'),
      reviewComment: '接入协议已与平台侧确认，同意发布。',
      tags: ['微前端', '接入规范', 'ESM', 'P34'],
      content: [
        '统一工作台通过 ESM 方式按应用清单动态装载各业务微应用，微应用独立构建、独立部署，不得直接依赖工作台内部实现。',
        '一、挂载协议。微应用需导出 mount(el, props) 与 unmount()，props 至少包含 token、apiBase、tenantId、tenantName、userName、employeeId、permissions 与 roles。',
        '二、样式隔离。构建时将样式以 inline 方式注入并携带唯一 style id，避免与工作台样式相互污染；组件类名统一业务前缀。',
        '三、权限点。权限点采用「域:资源:动作」三段式命名，例如 oac:archive:read、oac:knowledge:write；前端仅做入口隐藏与按钮禁用，最终鉴权以服务端为准。',
        '四、真实与演示模式。数据默认使用演示数据，显式开关切换真实接口；真实接口统一以 /api/<域>/** 暴露，出参适配收敛在客户端单一适配层。',
        '五、联调检查项。装载失败需给出可读错误、深链切换页签需保持登录态、窄屏下导航需可横向滚动、关键页面需覆盖加载态、空态与错误态。'
      ],
      attachments: [
        { id: 'att_011', name: '微前端接入检查清单.xlsx', size: 61440, contentType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', uploadedAt: at(-90, '10:00') }
      ],
      versions: [
        { version: 'v2.1', versionNo: 4, note: '补充 P34 权限点命名与真实模式适配要求', author: '周予安', createdAt: at(-3, '17:40'), current: true },
        { version: 'v2.0', versionNo: 3, note: '更新挂载协议与样式隔离方案', author: '周予安', createdAt: at(-30, '14:00'), current: false },
        { version: 'v1.2', versionNo: 2, note: '补充深链与移动端检查项', author: '周予安', createdAt: at(-60, '10:30'), current: false },
        { version: 'v1.0', versionNo: 1, note: '首次发布', author: '周予安', createdAt: at(-90, '10:00'), current: false }
      ],
      comments: [
        { id: 'kc_011', author: '江以宁', at: at(-2, '10:15'), content: '建议补充网关超时与重试约定，后端联调时需要。' }
      ]
    },
    {
      id: 'ka_003',
      code: 'KB-2026-0145',
      spaceId: 'ks_delivery',
      spaceName: '客户与交付',
      categoryId: 'kc_impl',
      categoryName: '实施方法',
      title: '私有化部署项目验收检查清单',
      summary: '面向交付经理的私有化项目验收清单，覆盖环境、迁移、等保与培训四类检查项。',
      status: 'PENDING',
      visibility: 'PUBLIC',
      author: '许砚',
      authorId: 'u_xu',
      department: '客户成功部',
      version: 'v1.0',
      versionNo: 1,
      publishedAt: '',
      updatedAt: at(0, '09:30'),
      createdAt: at(-2, '15:00'),
      viewCount: 12,
      reviewer: '',
      reviewedAt: '',
      reviewComment: '',
      tags: ['私有化', '验收', '交付'],
      content: [
        '本清单用于私有化部署项目上线前的验收准备，交付经理需逐项确认并在验收会上留档。',
        '一、环境检查。确认生产环境资源规格、网络策略、域名证书与备份策略符合方案要求，完成健康检查与告警接入。',
        '二、数据迁移。核对组织、人员、权限与历史业务数据的迁移完整性，抽样比对关键报表数据，保留迁移日志。',
        '三、等保与安全。确认等保三级要求的身份鉴别、访问控制、安全审计与数据备份策略已落地，输出自查报告。',
        '四、培训与移交。完成管理员与关键用户培训，移交运维手册与应急联系人清单。'
      ],
      attachments: [
        { id: 'att_021', name: '私有化验收检查表.xlsx', size: 108544, contentType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet', uploadedAt: at(-2, '15:00') }
      ],
      versions: [
        { version: 'v1.0', versionNo: 1, note: '提交审核', author: '许砚', createdAt: at(-2, '15:00'), current: true }
      ],
      comments: []
    },
    {
      id: 'ka_004',
      code: 'KB-2025-0088',
      spaceId: 'ks_growth',
      spaceName: '新人成长',
      categoryId: 'kc_onboard',
      categoryName: '入职指引',
      title: '新员工第一周上手指南',
      summary: '入职第一周需要完成的账号开通、制度学习、导师沟通与工作台使用路径。',
      status: 'PUBLISHED',
      visibility: 'PUBLIC',
      author: '苏见微',
      authorId: 'u_su',
      department: '人力资源部',
      version: 'v1.2',
      versionNo: 2,
      publishedAt: at(-45, '09:00'),
      updatedAt: at(-30, '10:20'),
      createdAt: at(-120, '09:00'),
      viewCount: 512,
      reviewer: '陈亦然',
      reviewedAt: at(-45, '08:40'),
      reviewComment: '路径与当前工作台一致，同意发布。',
      tags: ['新员工', '入职', '工作台'],
      content: [
        '欢迎加入丰麟云创。第一周的目标是完成账号与权限开通、了解公司与部门制度、并与导师建立固定沟通节奏。',
        '第一天：领取工牌与设备，登录丰麟云枢统一工作台完成首次密码修改，确认所属租户与部门信息。',
        '第二天至第三天：阅读《员工手册》《信息安全规范》，在知识库完成制度学习打卡；由导师介绍团队目标与协作方式。',
        '第四天：在协同办公中确认待办与公告，加入部门日程；在应用中心熟悉已订阅应用，按需申请权限。',
        '第五天：与导师完成第一周复盘，明确下一阶段目标，并在任务中登记个人学习计划。'
      ],
      attachments: [
        { id: 'att_031', name: '新员工入职清单.pdf', size: 471859, contentType: 'application/pdf', uploadedAt: at(-120, '09:00') }
      ],
      versions: [
        { version: 'v1.2', versionNo: 2, note: '更新工作台与应用中心路径', author: '苏见微', createdAt: at(-30, '10:20'), current: true },
        { version: 'v1.0', versionNo: 1, note: '首次发布', author: '苏见微', createdAt: at(-120, '09:00'), current: false }
      ],
      comments: [
        { id: 'kc_031', author: '祁南', at: at(-20, '09:50'), content: '第一周复盘模板很有用，建议在附件中一并提供。' }
      ]
    },
    {
      id: 'ka_005',
      code: 'KB-2026-0141',
      spaceId: 'ks_policy',
      spaceName: '制度与流程',
      categoryId: 'kc_security',
      categoryName: '信息安全',
      title: '终端数据外发审批流程（草案）',
      summary: '规范终端敏感数据外发的申请、审批与留痕要求，待信息安全委员会评审。',
      status: 'REJECTED',
      visibility: 'DEPARTMENT',
      author: '何知远',
      authorId: 'u_he',
      department: '安全合规部',
      version: 'v0.9',
      versionNo: 2,
      publishedAt: '',
      updatedAt: at(-5, '16:00'),
      createdAt: at(-10, '10:00'),
      viewCount: 24,
      reviewer: '陈亦然',
      reviewedAt: at(-5, '16:30'),
      reviewComment: '与等保三级审计要求冲突，缺少二次审批层级，请补充后重新提交。',
      tags: ['数据外发', '等保三级', '审批'],
      content: [
        '本草案定义终端敏感数据外发的申请、审批与留痕要求，适用于所有接入统一工作台的终端设备。',
        '一、申请范围。涉及客户数据、财务数据与人事数据的外发均需提交申请，注明数据范围、接收方与用途。',
        '二、审批层级。部门负责人初审，信息安全委员会复审，机密级数据需增加分管领导审批。',
        '三、留痕要求。审批记录与数据外发日志保存不少于三年，支持按人员与时间检索。'
      ],
      attachments: [],
      versions: [
        { version: 'v0.9', versionNo: 2, note: '补充留痕要求后重新提交', author: '何知远', createdAt: at(-5, '16:00'), current: true },
        { version: 'v0.5', versionNo: 1, note: '草案初稿', author: '何知远', createdAt: at(-10, '10:00'), current: false }
      ],
      comments: [
        { id: 'kc_041', author: '陈亦然', at: at(-5, '16:30'), content: '请补充机密级数据的二次审批与审计留痕字段。' }
      ]
    },
    {
      id: 'ka_006',
      code: 'KB-2026-0146',
      spaceId: 'ks_product',
      spaceName: '产品与研发',
      categoryId: 'kc_data',
      categoryName: '数据智能',
      title: '经营分析指标口径速查',
      summary: '收入、毛利、回款与续约率等核心指标的取数口径与责任部门速查。',
      status: 'DRAFT',
      visibility: 'PRIVATE',
      author: '顾行舟',
      authorId: 'u_gu',
      department: '数字化中心',
      version: 'v0.4',
      versionNo: 1,
      publishedAt: '',
      updatedAt: at(0, '11:00'),
      createdAt: at(-1, '11:00'),
      viewCount: 0,
      reviewer: '',
      reviewedAt: '',
      reviewComment: '',
      tags: ['指标口径', '经营分析'],
      content: [
        '本速查用于统一经营分析中的指标口径，草稿阶段仅本人可见。',
        '一、收入。按权责发生制确认，以验收或服务期间为准，不含税。',
        '二、毛利。收入减去直接交付成本，直接成本含人工与采购外协。',
        '三、回款。以银行到账为准，含预收款核销。',
        '四、续约率。按期到期客户续约金额除以到期金额。'
      ],
      attachments: [],
      versions: [
        { version: 'v0.4', versionNo: 1, note: '补充续约率口径', author: '顾行舟', createdAt: at(0, '11:00'), current: true }
      ],
      comments: []
    }
  ]


  // ---------------------------------------------------------------- 行政服务
  const adminVehicles = [
    {
      id: 'veh_a8', name: '丰麟 A8', plateNo: '京A·8F216', type: 'SEDAN', seats: 4,
      driverId: 'd_zhouli', driverName: '周立', status: 'AVAILABLE'
    },
    {
      id: 'veh_gl8', name: '别克 GL8', plateNo: '京A·6K903', type: 'MPV', seats: 7,
      driverId: 'd_liqiang', driverName: '李强', status: 'DISPATCHED'
    },
    {
      id: 'veh_bus', name: '丰田考斯特', plateNo: '京A·2D117', type: 'BUS', seats: 19,
      driverId: 'd_wangjj', driverName: '王建军', status: 'AVAILABLE'
    },
    {
      id: 'veh_van', name: '依维柯货车', plateNo: '京A·5T608', type: 'CARGO', seats: 3,
      driverId: 'd_zhaolei', driverName: '赵磊', status: 'MAINTENANCE'
    }
  ]

  const adminVehicleRequests = [
    {
      id: 'car_001', code: 'CAR-2026-0132', purpose: '客户方案汇报',
      destination: '中关村软件园 6 号楼', passengerCount: 3, vehicleType: 'MPV',
      startAt: at(0, '09:00'), endAt: at(0, '12:00'),
      applicant: '林清越', department: '产品研发部', status: 'DISPATCHED',
      vehicleId: 'veh_gl8', vehicleName: '别克 GL8', plateNo: '京A·6K903',
      driverId: 'd_liqiang', driverName: '李强', dispatchNote: '已安排商务车，司机提前 15 分钟到位',
      dispatchedAt: at(0, '08:20'), returnedAt: '', mileage: null, returnNote: '',
      note: '需携带演示设备与样册', createdAt: at(-1, '16:40')
    },
    {
      id: 'car_002', code: 'CAR-2026-0133', purpose: '机场接机',
      destination: '首都机场 T3 航站楼', passengerCount: 2, vehicleType: 'MPV',
      startAt: at(1, '14:00'), endAt: at(1, '17:30'),
      applicant: '许砚', department: '客户成功部', status: 'PENDING',
      vehicleId: '', vehicleName: '', plateNo: '', driverId: '', driverName: '',
      dispatchNote: '', dispatchedAt: '', returnedAt: '', mileage: null, returnNote: '',
      note: '客户航班 CA1832，预计 15:10 落地', createdAt: at(0, '08:05')
    },
    {
      id: 'car_003', code: 'CAR-2026-0134', purpose: '园区物资搬运',
      destination: '亦庄仓储中心', passengerCount: 1, vehicleType: 'CARGO',
      startAt: at(0, '15:00'), endAt: at(0, '18:00'),
      applicant: '沈聿', department: '综合管理部', status: 'PENDING',
      vehicleId: '', vehicleName: '', plateNo: '', driverId: '', driverName: '',
      dispatchNote: '', dispatchedAt: '', returnedAt: '', mileage: null, returnNote: '',
      note: '搬运 12 箱办公用品，需尾板车', createdAt: at(0, '09:20')
    },
    {
      id: 'car_004', code: 'CAR-2026-0128', purpose: '财务审计外出',
      destination: '东城区审计局', passengerCount: 2, vehicleType: 'SEDAN',
      startAt: at(-1, '09:00'), endAt: at(-1, '17:00'),
      applicant: '罗嘉禾', department: '财务中心', status: 'RETURNED',
      vehicleId: 'veh_a8', vehicleName: '丰麟 A8', plateNo: '京A·8F216',
      driverId: 'd_zhouli', driverName: '周立', dispatchNote: '',
      dispatchedAt: at(-1, '08:40'), returnedAt: at(-1, '17:26'), mileage: 68,
      returnNote: '车辆已清洁并加满油', note: '', createdAt: at(-2, '10:10')
    },
    {
      id: 'car_005', code: 'CAR-2026-0131', purpose: '客户参观接待',
      destination: '丰麟云创展厅与亦庄数据中心', passengerCount: 8, vehicleType: 'BUS',
      startAt: at(2, '10:00'), endAt: at(2, '16:30'),
      applicant: '陈亦然', department: '数字化中心', status: 'PENDING',
      vehicleId: '', vehicleName: '', plateNo: '', driverId: '', driverName: '',
      dispatchNote: '', dispatchedAt: '', returnedAt: '', mileage: null, returnNote: '',
      note: '随行讲解 2 人，需准备车载饮用水', createdAt: at(0, '10:30')
    }
  ]

  const adminSupplyItems = [
    { id: 'sup_001', code: 'ITEM-001', name: 'A4 复印纸 70g', category: 'PRINT', unit: '包', stock: 42, safetyStock: 20, location: 'A-01-03', monthlyIssued: 88 },
    { id: 'sup_002', code: 'ITEM-002', name: '中性签字笔 0.5mm', category: 'STATIONERY', unit: '支', stock: 180, safetyStock: 50, location: 'A-02-01', monthlyIssued: 126 },
    { id: 'sup_003', code: 'ITEM-003', name: '硒鼓 CF280A', category: 'PRINT', unit: '个', stock: 6, safetyStock: 4, location: 'A-03-02', monthlyIssued: 5 },
    { id: 'sup_004', code: 'ITEM-004', name: '抽取式面巾纸', category: 'LIFE', unit: '提', stock: 12, safetyStock: 15, location: 'B-01-02', monthlyIssued: 36 },
    { id: 'sup_005', code: 'ITEM-005', name: '无线鼠标', category: 'IT', unit: '个', stock: 0, safetyStock: 5, location: 'B-02-04', monthlyIssued: 4 },
    { id: 'sup_006', code: 'ITEM-006', name: '牛皮纸笔记本 A5', category: 'STATIONERY', unit: '本', stock: 64, safetyStock: 20, location: 'A-02-03', monthlyIssued: 28 }
  ]

  const adminSupplyRequests = [
    {
      id: 'sup_req_001', code: 'SUP-2026-0311', itemId: 'sup_001', itemName: 'A4 复印纸 70g',
      unit: '包', quantity: 10, reason: '部门月度打印补充', neededBy: d(2),
      applicant: '林清越', department: '产品研发部', status: 'PENDING',
      issuedQuantity: null, issuedAt: '', note: '', createdAt: at(0, '08:30')
    },
    {
      id: 'sup_req_002', code: 'SUP-2026-0312', itemId: 'sup_004', itemName: '抽取式面巾纸',
      unit: '提', quantity: 20, reason: '办公区与洽谈室补充', neededBy: d(1),
      applicant: '苏见微', department: '人力资源部', status: 'PENDING',
      issuedQuantity: null, issuedAt: '', note: '', createdAt: at(0, '09:05')
    },
    {
      id: 'sup_req_003', code: 'SUP-2026-0308', itemId: 'sup_002', itemName: '中性签字笔 0.5mm',
      unit: '支', quantity: 50, reason: '新人入职礼包', neededBy: d(-1),
      applicant: '周予安', department: '平台研发部', status: 'ISSUED',
      issuedQuantity: 50, issuedAt: at(-1, '10:20'), note: '已按整盒发放', createdAt: at(-2, '16:10')
    },
    {
      id: 'sup_req_004', code: 'SUP-2026-0307', itemId: 'sup_005', itemName: '无线鼠标',
      unit: '个', quantity: 2, reason: '外设更换', neededBy: d(-2),
      applicant: '祁南', department: '品牌市场部', status: 'REJECTED',
      issuedQuantity: null, issuedAt: '', note: '库存为零，待补货后重新申请', createdAt: at(-3, '11:40')
    },
    {
      id: 'sup_req_005', code: 'SUP-2026-0313', itemId: 'sup_003', itemName: '硒鼓 CF280A',
      unit: '个', quantity: 2, reason: '12F 打印间耗材更换', neededBy: d(3),
      applicant: '江以宁', department: '平台研发部', status: 'PENDING',
      issuedQuantity: null, issuedAt: '', note: '', createdAt: at(0, '10:05')
    }
  ]

  const mealTemplates = [
    {
      mealType: 'BREAKFAST', title: '元气早餐', price: 8, quota: 80, ordered: 52,
      dishes: ['小米粥 / 豆浆', '鲜肉包', '茶叶蛋', '凉拌时蔬']
    },
    {
      mealType: 'LUNCH', title: '本周精选午餐', price: 22, quota: 160, ordered: 118,
      dishes: ['黑椒牛柳', '清蒸鲈鱼', '蒜蓉西兰花', '紫菜蛋花汤']
    },
    {
      mealType: 'DINNER', title: '轻食晚餐', price: 18, quota: 90, ordered: 36,
      dishes: ['香菇滑鸡', '上汤娃娃菜', '杂粮饭', '时令水果']
    }
  ]

  const adminMealMenus = Array.from({ length: 5 }).flatMap((_, dayIndex) =>
    mealTemplates.map((template, mealIndex) => ({
      id: `menu_${dayIndex + 1}_${mealIndex + 1}`,
      date: addDays(WEEK_START, dayIndex),
      mealType: template.mealType,
      title: `${template.title} · 周${'一二三四五'[dayIndex]}`,
      dishes: template.dishes,
      price: template.price,
      quota: template.quota,
      ordered: Math.max(0, template.ordered - dayIndex * 6 + mealIndex * 3)
    })))

  const adminMealOrders = [
    {
      id: 'meal_001', code: 'MEAL-2026-0781', date: addDays(WEEK_START, 0), mealType: 'LUNCH',
      menuId: 'menu_1_2', menuTitle: '本周精选午餐 · 周一', applicant: '林清越',
      department: '产品研发部', status: 'SERVED', note: '', createdAt: at(-2, '09:10')
    },
    {
      id: 'meal_002', code: 'MEAL-2026-0782', date: addDays(WEEK_START, 0), mealType: 'LUNCH',
      menuId: 'menu_1_2', menuTitle: '本周精选午餐 · 周一', applicant: '周予安',
      department: '平台研发部', status: 'SERVED', note: '少辣', createdAt: at(-2, '09:12')
    },
    {
      id: 'meal_003', code: 'MEAL-2026-0786', date: addDays(WEEK_START, 1), mealType: 'LUNCH',
      menuId: 'menu_2_2', menuTitle: '本周精选午餐 · 周二', applicant: '苏见微',
      department: '人力资源部', status: 'RESERVED', note: '清真餐', createdAt: at(-1, '08:50')
    },
    {
      id: 'meal_004', code: 'MEAL-2026-0788', date: addDays(WEEK_START, 1), mealType: 'DINNER',
      menuId: 'menu_2_3', menuTitle: '轻食晚餐 · 周二', applicant: '江以宁',
      department: '平台研发部', status: 'RESERVED', note: '加班餐', createdAt: at(-1, '10:05')
    },
    {
      id: 'meal_005', code: 'MEAL-2026-0790', date: addDays(WEEK_START, 2), mealType: 'LUNCH',
      menuId: 'menu_3_2', menuTitle: '本周精选午餐 · 周三', applicant: '祁南',
      department: '品牌市场部', status: 'RESERVED', note: '', createdAt: at(0, '08:42')
    },
    {
      id: 'meal_006', code: 'MEAL-2026-0791', date: addDays(WEEK_START, 2), mealType: 'BREAKFAST',
      menuId: 'menu_3_1', menuTitle: '元气早餐 · 周三', applicant: '沈聿',
      department: '综合管理部', status: 'RESERVED', note: '', createdAt: at(0, '08:12')
    },
    {
      id: 'meal_007', code: 'MEAL-2026-0775', date: addDays(WEEK_START, -1), mealType: 'LUNCH',
      menuId: 'menu_0_2', menuTitle: '本周精选午餐', applicant: '许砚',
      department: '客户成功部', status: 'CANCELLED', note: '临时外出', createdAt: at(-3, '09:00')
    }
  ]

  const adminDormRooms = [
    { id: 'dorm_a301', building: 'A 栋', floor: 3, roomNo: '301', capacity: 4, occupied: 3, gender: 'MALE', monthlyFee: 600, status: 'AVAILABLE' },
    { id: 'dorm_a302', building: 'A 栋', floor: 3, roomNo: '302', capacity: 4, occupied: 4, gender: 'MALE', monthlyFee: 600, status: 'FULL' },
    { id: 'dorm_b201', building: 'B 栋', floor: 2, roomNo: '201', capacity: 2, occupied: 1, gender: 'FEMALE', monthlyFee: 750, status: 'AVAILABLE' },
    { id: 'dorm_b202', building: 'B 栋', floor: 2, roomNo: '202', capacity: 2, occupied: 2, gender: 'FEMALE', monthlyFee: 750, status: 'FULL' },
    { id: 'dorm_c101', building: 'C 栋', floor: 1, roomNo: '101', capacity: 6, occupied: 2, gender: 'MALE', monthlyFee: 450, status: 'AVAILABLE' },
    { id: 'dorm_b305', building: 'B 栋', floor: 3, roomNo: '305', capacity: 1, occupied: 0, gender: 'FEMALE', monthlyFee: 900, status: 'MAINTENANCE' }
  ]

  const adminDormAssignments = [
    { id: 'dorm_as_001', employeeId: 'u_zhou', employeeName: '周予安', department: '平台研发部', roomId: 'dorm_a301', building: 'A 栋', roomNo: '301', checkInDate: d(-120), checkOutDate: '', status: 'ACTIVE', note: '', createdAt: at(-120, '10:00') },
    { id: 'dorm_as_002', employeeId: 'u_jiang', employeeName: '江以宁', department: '平台研发部', roomId: 'dorm_a301', building: 'A 栋', roomNo: '301', checkInDate: d(-88), checkOutDate: '', status: 'ACTIVE', note: '', createdAt: at(-88, '14:00') },
    { id: 'dorm_as_003', employeeId: 'u_gu', employeeName: '顾行舟', department: '数字化中心', roomId: 'dorm_a302', building: 'A 栋', roomNo: '302', checkInDate: d(-200), checkOutDate: '', status: 'ACTIVE', note: '', createdAt: at(-200, '09:30') },
    { id: 'dorm_as_004', employeeId: 'u_qi', employeeName: '祁南', department: '品牌市场部', roomId: 'dorm_b201', building: 'B 栋', roomNo: '201', checkInDate: d(-64), checkOutDate: '', status: 'ACTIVE', note: '', createdAt: at(-64, '16:20') },
    { id: 'dorm_as_005', employeeId: 'u_su', employeeName: '苏见微', department: '人力资源部', roomId: 'dorm_b202', building: 'B 栋', roomNo: '202', checkInDate: d(-150), checkOutDate: '', status: 'ACTIVE', note: '', createdAt: at(-150, '11:00') },
    { id: 'dorm_as_006', employeeId: 'u_he', employeeName: '何知远', department: '安全合规部', roomId: 'dorm_c101', building: 'C 栋', roomNo: '101', checkInDate: d(-30), checkOutDate: '', status: 'ACTIVE', note: '', createdAt: at(-30, '13:40') },
    { id: 'dorm_as_007', employeeId: 'u_lin', employeeName: '林清越', department: '产品研发部', roomId: 'dorm_b305', building: 'B 栋', roomNo: '305', checkInDate: d(-240), checkOutDate: d(-20), status: 'CHECKED_OUT', note: '已购房退宿', createdAt: at(-240, '09:00') }
  ]

  const adminExpenses = [
    {
      id: 'exp_001', code: 'EXP-2026-0215', category: 'MEETING', amount: 4860,
      reason: '年度供应商大会场地与设备租赁', occurredAt: d(-2), applicant: '沈聿',
      department: '综合管理部', status: 'PENDING', approver: '', approvedAt: '',
      comment: '', note: '附场地合同与发票', createdAt: at(-1, '15:20')
    },
    {
      id: 'exp_002', code: 'EXP-2026-0216', category: 'OFFICE', amount: 1260,
      reason: '办公区绿植租摆季度费用', occurredAt: d(-6), applicant: '沈聿',
      department: '综合管理部', status: 'APPROVED', approver: '罗嘉禾',
      approvedAt: at(-4, '10:30'), comment: '预算内，同意报销', note: '', createdAt: at(-5, '09:40')
    },
    {
      id: 'exp_003', code: 'EXP-2026-0217', category: 'RECEPTION', amount: 3280,
      reason: '重点客户方案评审接待晚餐', occurredAt: d(-1), applicant: '许砚',
      department: '客户成功部', status: 'PENDING', approver: '', approvedAt: '',
      comment: '', note: '随行 5 人，人均 656 元', createdAt: at(0, '09:00')
    },
    {
      id: 'exp_004', code: 'EXP-2026-0218', category: 'TRAVEL', amount: 1680,
      reason: '上海分部巡检高铁与住宿', occurredAt: d(-9), applicant: '何知远',
      department: '安全合规部', status: 'APPROVED', approver: '罗嘉禾',
      approvedAt: at(-8, '14:10'), comment: '', note: '', createdAt: at(-8, '11:20')
    },
    {
      id: 'exp_005', code: 'EXP-2026-0219', category: 'WELFARE', amount: 5200,
      reason: '季度团建茶歇与场地', occurredAt: d(-12), applicant: '苏见微',
      department: '人力资源部', status: 'REJECTED', approver: '罗嘉禾',
      approvedAt: at(-10, '16:00'), comment: '超出部门季度福利预算，请压缩后重新提交', note: '', createdAt: at(-11, '10:00')
    },
    {
      id: 'exp_006', code: 'EXP-2026-0220', category: 'OFFICE', amount: 890,
      reason: '打印间耗材紧急补充', occurredAt: d(0), applicant: '林清越',
      department: '产品研发部', status: 'PENDING', approver: '', approvedAt: '',
      comment: '', note: '硒鼓 2 个、复印纸 10 包', createdAt: at(0, '10:15')
    }
  ]

  const adminServiceCatalog = [
    { id: 'cat_001', code: 'ADM-01', name: '工位调整', category: '办公空间', description: '工位增减、座位调整与桌面铭牌更新', sla: '2 个工作日', owner: '沈聿', icon: '位' },
    { id: 'cat_002', code: 'ADM-02', name: '门禁权限', category: '安全通行', description: '办公区、机房与访客通道门禁开通与回收', sla: '4 小时', owner: '何知远', icon: '门' },
    { id: 'cat_003', code: 'ADM-03', name: '办公设备报修', category: '设施维修', description: '打印机、投影、饮水机与办公家具报修', sla: '1 个工作日', owner: '沈聿', icon: '修' },
    { id: 'cat_004', code: 'ADM-04', name: '会议室布置', category: '会议支持', description: '客户评审、培训与全员会的场地布置与茶歇', sla: '1 个工作日', owner: '沈聿', icon: '会' },
    { id: 'cat_005', code: 'ADM-05', name: '名片印制', category: '品牌物料', description: '员工名片、桌牌与宣传物料印制', sla: '3 个工作日', owner: '祁南', icon: '卡' },
    { id: 'cat_006', code: 'ADM-06', name: '快递代收', category: '日常服务', description: '到付件代收、寄件登记与批量发运', sla: '当日', owner: '沈聿', icon: '递' },
    { id: 'cat_007', code: 'ADM-07', name: '访客接待', category: '会议支持', description: '访客预约、临时门禁与接待引导', sla: '2 小时', owner: '苏见微', icon: '访' },
    { id: 'cat_008', code: 'ADM-08', name: '饮用水补给', category: '日常服务', description: '楼层饮水机换水、纸杯与耗材补给', sla: '当日', owner: '沈聿', icon: '水' }
  ]

  const adminServiceTickets = [
    {
      id: 'tkt_001', code: 'TKT-2026-0451', catalogId: 'cat_002', catalogName: '门禁权限',
      title: '新增访客通道临时权限', description: '下周二客户参观，需为 6 位访客开通 10:00-16:00 访客通道权限。',
      priority: 'HIGH', status: 'OPEN', requester: '何知远', department: '安全合规部',
      assignee: '', solution: '', createdAt: at(0, '08:40'), resolvedAt: ''
    },
    {
      id: 'tkt_002', code: 'TKT-2026-0452', catalogId: 'cat_003', catalogName: '办公设备报修',
      title: '12F 打印机频繁卡纸', description: '12F 东侧复合机连续卡纸，已影响合同打印。',
      priority: 'HIGH', status: 'ASSIGNED', requester: '林清越', department: '产品研发部',
      assignee: '沈聿', solution: '', createdAt: at(0, '09:15'), resolvedAt: ''
    },
    {
      id: 'tkt_003', code: 'TKT-2026-0448', catalogId: 'cat_001', catalogName: '工位调整',
      title: '新员工工位与显示器准备', description: '下周一 2 位新员工入职，需准备 2 个工位与显示器。',
      priority: 'MEDIUM', status: 'RESOLVED', requester: '苏见微', department: '人力资源部',
      assignee: '沈聿', solution: '工位已调整至 12F B 区，显示器与 docking 已就位。',
      createdAt: at(-3, '14:20'), resolvedAt: at(-2, '11:00')
    },
    {
      id: 'tkt_004', code: 'TKT-2026-0453', catalogId: 'cat_004', catalogName: '会议室布置',
      title: '客户评审会场地布置', description: '周四 14:00 云枢厅客户评审，需白板、投屏与 12 份茶歇。',
      priority: 'MEDIUM', status: 'ASSIGNED', requester: '许砚', department: '客户成功部',
      assignee: '沈聿', solution: '', createdAt: at(-1, '16:30'), resolvedAt: ''
    },
    {
      id: 'tkt_005', code: 'TKT-2026-0445', catalogId: 'cat_006', catalogName: '快递代收',
      title: '到付件代收与登记', description: '有一批到付合同文件，请代收并登记后通知法务部。',
      priority: 'LOW', status: 'CLOSED', requester: '温故', department: '法务部',
      assignee: '沈聿', solution: '已代收并转交法务部前台，签收单留存。',
      createdAt: at(-5, '10:10'), resolvedAt: at(-5, '15:00')
    },
    {
      id: 'tkt_006', code: 'TKT-2026-0454', catalogId: 'cat_008', catalogName: '饮用水补给',
      title: '11F 饮水机换水', description: '11F 西侧饮水机缺水，请安排换水并补充纸杯。',
      priority: 'MEDIUM', status: 'OPEN', requester: '周予安', department: '平台研发部',
      assignee: '', solution: '', createdAt: at(0, '10:45'), resolvedAt: ''
    }
  ]

  return {
    currentUser: { ...CURRENT_USER },
    announcements,
    folders,
    documents,
    meetings,
    schedules,
    tasks,
    todos,
    archiveCategories,
    archiveVolumes,
    archiveBorrows,
    knowledgeSpaces,
    knowledgeCategories,
    knowledgeArticles,
    adminVehicles,
    adminVehicleRequests,
    adminSupplyItems,
    adminSupplyRequests,
    adminMealMenus,
    adminMealOrders,
    adminDormRooms,
    adminDormAssignments,
    adminExpenses,
    adminServiceCatalog,
    adminServiceTickets,
    createdAt: nowIso()
  }
}
