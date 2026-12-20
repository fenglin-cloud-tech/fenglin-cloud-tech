// 设施与空间演示数据：楼宇/楼层/房间/工位、会议室预约、门禁、访客、能耗与物业工单
// 工位由房间配置生成，占用率按实际工位状态汇总，保证层级、占用与分配口径一致。

const BUILDING_CONFIG = [
  {
    id: 'bld_sh_zj',
    code: 'BLD-SH-ZJ',
    name: '上海张江总部大厦',
    city: '上海',
    address: '上海市浦东新区张江路 88 号',
    area: 18600,
    floors: [
      {
        id: 'fl_zj_11',
        name: '11F',
        level: 11,
        area: 2100,
        rooms: [
          { id: 'rm_zj_1101', code: '11F-01', name: '平台研发开放区', type: 'OFFICE', area: 620, seatTotal: 16 },
          { id: 'rm_zj_1102', code: '11F-02', name: '产品设计工位区', type: 'OFFICE', area: 480, seatTotal: 12 },
          { id: 'rm_zj_1103', code: '11F-03', name: '共享会议区', type: 'MEETING', area: 260, seatTotal: 10 }
        ]
      },
      {
        id: 'fl_zj_12',
        name: '12F',
        level: 12,
        area: 2100,
        rooms: [
          { id: 'rm_zj_1201', code: '12F-01', name: '研发核心工位区', type: 'OFFICE', area: 660, seatTotal: 18 },
          { id: 'rm_zj_1202', code: '12F-02', name: '客户成功工位区', type: 'OFFICE', area: 420, seatTotal: 12 },
          { id: 'rm_zj_1203', code: '12F-03', name: '硬件实验室', type: 'LAB', area: 300, seatTotal: 8 }
        ]
      },
      {
        id: 'fl_zj_13',
        name: '13F',
        level: 13,
        area: 1900,
        rooms: [
          { id: 'rm_zj_1301', code: '13F-01', name: '行政与财务工位区', type: 'OFFICE', area: 540, seatTotal: 14 },
          { id: 'rm_zj_1302', code: '13F-02', name: '多功能培训室', type: 'MEETING', area: 260, seatTotal: 8 },
          { id: 'rm_zj_1303', code: '13F-03', name: '员工休闲区', type: 'PUBLIC', area: 200, seatTotal: 0 }
        ]
      }
    ]
  },
  {
    id: 'bld_sh_hq',
    code: 'BLD-SH-HQ',
    name: '上海虹桥办公区',
    city: '上海',
    address: '上海市闵行区申长路 618 号',
    area: 9600,
    floors: [
      {
        id: 'fl_hq_08',
        name: '8F',
        level: 8,
        area: 1600,
        rooms: [
          { id: 'rm_hq_0801', code: '8F-01', name: '销售开放工位区', type: 'OFFICE', area: 560, seatTotal: 16 },
          { id: 'rm_hq_0802', code: '8F-02', name: '销售管理工位区', type: 'OFFICE', area: 380, seatTotal: 10 },
          { id: 'rm_hq_0803', code: '8F-03', name: '客户洽谈室', type: 'MEETING', area: 180, seatTotal: 6 }
        ]
      },
      {
        id: 'fl_hq_09',
        name: '9F',
        level: 9,
        area: 1500,
        rooms: [
          { id: 'rm_hq_0901', code: '9F-01', name: '职能共享工位区', type: 'OFFICE', area: 520, seatTotal: 14 },
          { id: 'rm_hq_0902', code: '9F-02', name: '财务共享工位区', type: 'OFFICE', area: 360, seatTotal: 10 },
          { id: 'rm_hq_0903', code: '9F-03', name: '档案与打印区', type: 'PUBLIC', area: 150, seatTotal: 0 }
        ]
      }
    ]
  },
  {
    id: 'bld_bj_zgc',
    code: 'BLD-BJ-ZGC',
    name: '北京中关村研发中心',
    city: '北京',
    address: '北京市海淀区中关村大街 32 号',
    area: 7200,
    floors: [
      {
        id: 'fl_bj_12',
        name: '12F',
        level: 12,
        area: 1800,
        rooms: [
          { id: 'rm_bj_1201', code: '12F-01', name: '北方研发工位区', type: 'OFFICE', area: 600, seatTotal: 16 },
          { id: 'rm_bj_1202', code: '12F-02', name: '测试与交付工位区', type: 'OFFICE', area: 460, seatTotal: 12 },
          { id: 'rm_bj_1203', code: '12F-03', name: '项目作战室', type: 'MEETING', area: 220, seatTotal: 8 }
        ]
      },
      {
        id: 'fl_bj_13',
        name: '13F',
        level: 13,
        area: 1700,
        rooms: [
          { id: 'rm_bj_1301', code: '13F-01', name: '交付运营工位区', type: 'OFFICE', area: 520, seatTotal: 14 },
          { id: 'rm_bj_1302', code: '13F-02', name: '培训与路演区', type: 'MEETING', area: 260, seatTotal: 6 },
          { id: 'rm_bj_1303', code: '13F-03', name: '机房与配电间', type: 'LAB', area: 180, seatTotal: 0 }
        ]
      }
    ]
  }
]

const EMPLOYEES = [
  { name: '陈涛', no: 'FL20210018', dept: '平台研发部' },
  { name: '林清', no: 'FL20220036', dept: '产品设计部' },
  { name: '周敏', no: 'FL20190007', dept: '行政管理部' },
  { name: '李思', no: 'FL20200041', dept: '华东销售部' },
  { name: '赵芊', no: 'FL20230112', dept: '客户成功部' },
  { name: '刘建国', no: 'FL20180023', dept: '制造中心' },
  { name: '吴倩', no: 'FL20210055', dept: '人力资源部' },
  { name: '王会计', no: 'FL20170009', dept: '财务部' },
  { name: '何静', no: 'FL20220088', dept: '华东销售部' },
  { name: '孙楠', no: 'FL20200106', dept: '行政管理部' },
  { name: '郑凯', no: 'FL20230145', dept: '平台研发部' },
  { name: '冯雪', no: 'FL20220073', dept: '产品设计部' },
  { name: '蒋鹏', no: 'FL20210191', dept: '平台研发部' },
  { name: '沈悦', no: 'FL20230208', dept: '客户成功部' },
  { name: '韩磊', no: 'FL20200132', dept: '制造中心' },
  { name: '许文', no: 'FL20190064', dept: '财务部' },
  { name: '罗佳', no: 'FL20220158', dept: '人力资源部' },
  { name: '高翔', no: 'FL20210077', dept: '平台研发部' },
  { name: '唐宁', no: 'FL20230176', dept: '华东销售部' },
  { name: '曹阳', no: 'FL20200120', dept: '产品设计部' },
  { name: '邓婕', no: 'FL20220011', dept: '客户成功部' },
  { name: '曾毅', no: 'FL20210098', dept: '平台研发部' },
  { name: '彭蕾', no: 'FL20230133', dept: '行政管理部' },
  { name: '马超', no: 'FL20190087', dept: '制造中心' }
]

const MEETING_ROOM_CONFIG = [
  {
    id: 'mr_zj_1201',
    code: 'MR-ZJ-1201',
    name: '张江 1201 董事会议室',
    buildingId: 'bld_sh_zj',
    floorName: '12F',
    capacity: 16,
    equipment: ['4K 视频会议', '无线投屏', '电子白板'],
    status: 'AVAILABLE'
  },
  {
    id: 'mr_zj_1103',
    code: 'MR-ZJ-1103',
    name: '张江 1103 敏捷评审室',
    buildingId: 'bld_sh_zj',
    floorName: '11F',
    capacity: 10,
    equipment: ['无线投屏', '白板墙'],
    status: 'AVAILABLE'
  },
  {
    id: 'mr_zj_1302',
    code: 'MR-ZJ-1302',
    name: '张江 1302 培训室',
    buildingId: 'bld_sh_zj',
    floorName: '13F',
    capacity: 40,
    equipment: ['投影', '扩声', '录播'],
    status: 'AVAILABLE'
  },
  {
    id: 'mr_hq_0803',
    code: 'MR-HQ-0803',
    name: '虹桥 803 客户洽谈室',
    buildingId: 'bld_sh_hq',
    floorName: '8F',
    capacity: 8,
    equipment: ['视频会议', '茶歇服务'],
    status: 'AVAILABLE'
  },
  {
    id: 'mr_hq_0901',
    code: 'MR-HQ-0901',
    name: '虹桥 901 共享会议室',
    buildingId: 'bld_sh_hq',
    floorName: '9F',
    capacity: 12,
    equipment: ['无线投屏', '视频会议'],
    status: 'AVAILABLE'
  },
  {
    id: 'mr_bj_1203',
    code: 'MR-BJ-1203',
    name: '北京 1203 项目作战室',
    buildingId: 'bld_bj_zgc',
    floorName: '12F',
    capacity: 10,
    equipment: ['双屏投屏', '白板墙', '视频会议'],
    status: 'AVAILABLE'
  }
]

const ACCESS_PERMISSIONS = [
  {
    id: 'ap_001',
    subject: '周敏',
    subjectType: 'EMPLOYEE',
    department: '行政管理部',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    scope: '全部楼层 · 大堂闸机',
    doorGroups: '1F 大堂闸机 / 电梯厅 / 13F 办公区',
    validFrom: '2026-01-01',
    validTo: '2026-12-31',
    credential: '人脸 + 工卡',
    status: 'ACTIVE',
    updatedAt: '2026-12-01 09:20'
  },
  {
    id: 'ap_002',
    subject: '陈涛',
    subjectType: 'EMPLOYEE',
    department: '平台研发部',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    scope: '11F-13F 研发区',
    doorGroups: '电梯厅 / 11F 办公区 / 12F 实验室',
    validFrom: '2026-03-01',
    validTo: '2026-12-31',
    credential: '人脸',
    status: 'ACTIVE',
    updatedAt: '2026-12-01 09:20'
  },
  {
    id: 'ap_003',
    subject: '李思',
    subjectType: 'EMPLOYEE',
    department: '华东销售部',
    buildingId: 'bld_sh_hq',
    buildingName: '上海虹桥办公区',
    scope: '8F-9F 销售区',
    doorGroups: '8F 办公区 / 客户洽谈室',
    validFrom: '2026-01-15',
    validTo: '2026-12-31',
    credential: '工卡',
    status: 'ACTIVE',
    updatedAt: '2026-11-20 14:05'
  },
  {
    id: 'ap_004',
    subject: '孙楠',
    subjectType: 'EMPLOYEE',
    department: '行政管理部',
    buildingId: 'bld_bj_zgc',
    buildingName: '北京中关村研发中心',
    scope: '12F-13F 全部区域',
    doorGroups: '大堂闸机 / 12F 办公区 / 13F 培训区',
    validFrom: '2026-01-01',
    validTo: '2026-11-30',
    credential: '人脸 + 工卡',
    status: 'EXPIRED',
    updatedAt: '2026-12-01 10:12'
  },
  {
    id: 'ap_005',
    subject: '上海联讯网络服务有限公司',
    subjectType: 'CONTRACTOR',
    department: '外部服务商',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    scope: '12F 机房与配电间',
    doorGroups: '12F 机房 / 设备间',
    validFrom: '2026-12-10',
    validTo: '2026-12-31',
    credential: '临时卡',
    status: 'EXPIRING',
    updatedAt: '2026-12-15 16:40'
  },
  {
    id: 'ap_006',
    subject: '王会计',
    subjectType: 'EMPLOYEE',
    department: '财务部',
    buildingId: 'bld_sh_hq',
    buildingName: '上海虹桥办公区',
    scope: '9F 财务区 · 档案室',
    doorGroups: '9F 办公区 / 档案室',
    validFrom: '2026-01-01',
    validTo: '2026-12-31',
    credential: '人脸',
    status: 'ACTIVE',
    updatedAt: '2026-11-08 11:30'
  },
  {
    id: 'ap_007',
    subject: '赵芊',
    subjectType: 'EMPLOYEE',
    department: '客户成功部',
    buildingId: 'bld_bj_zgc',
    buildingName: '北京中关村研发中心',
    scope: '12F 客户接待区',
    doorGroups: '大堂闸机 / 12F 洽谈区',
    validFrom: '2026-06-01',
    validTo: '2026-12-31',
    credential: '工卡',
    status: 'SUSPENDED',
    updatedAt: '2026-12-12 09:05'
  },
  {
    id: 'ap_008',
    subject: '临时保洁班组',
    subjectType: 'CONTRACTOR',
    department: '物业外包',
    buildingId: 'bld_sh_hq',
    buildingName: '上海虹桥办公区',
    scope: '8F-9F 公共区域',
    doorGroups: '保洁间 / 公共走廊',
    validFrom: '2026-12-01',
    validTo: '2026-12-31',
    credential: '临时卡',
    status: 'ACTIVE',
    updatedAt: '2026-12-01 08:00'
  }
]

const ACCESS_RECORDS = [
  ['08:06:12', '周敏', 'EMPLOYEE', '上海张江总部大厦', '1F 大堂闸机', 'IN', 'PASS', '人脸', ''],
  ['08:21:45', '陈涛', 'EMPLOYEE', '上海张江总部大厦', '12F 办公区门禁', 'IN', 'PASS', '人脸', ''],
  ['08:33:17', '孙楠', 'EMPLOYEE', '北京中关村研发中心', '1F 大堂闸机', 'IN', 'DENIED', '工卡', '权限已于 2026-11-30 到期'],
  ['08:47:02', '李思', 'EMPLOYEE', '上海虹桥办公区', '8F 办公区门禁', 'IN', 'PASS', '工卡', ''],
  ['09:02:38', '上海联讯网络服务有限公司', 'CONTRACTOR', '上海张江总部大厦', '12F 机房', 'IN', 'PASS', '临时卡', ''],
  ['09:15:51', '赵芊', 'EMPLOYEE', '北京中关村研发中心', '12F 洽谈区', 'IN', 'DENIED', '工卡', '门禁权限已暂停'],
  ['09:28:09', '王会计', 'EMPLOYEE', '上海虹桥办公区', '9F 档案室', 'IN', 'PASS', '人脸', ''],
  ['10:03:44', '临时保洁班组', 'CONTRACTOR', '上海虹桥办公区', '8F 保洁间', 'IN', 'PASS', '临时卡', ''],
  ['10:41:27', '周敏', 'EMPLOYEE', '上海张江总部大厦', '13F 办公区门禁', 'IN', 'PASS', '人脸', ''],
  ['11:12:05', '陈涛', 'EMPLOYEE', '上海张江总部大厦', '12F 实验室', 'OUT', 'PASS', '人脸', ''],
  ['12:04:19', '李思', 'EMPLOYEE', '上海虹桥办公区', '8F 办公区门禁', 'OUT', 'PASS', '工卡', ''],
  ['13:26:33', '访客 · 郭晓', 'VISITOR', '上海张江总部大厦', '1F 访客通道', 'IN', 'PASS', '访客码', ''],
  ['14:08:57', '王会计', 'EMPLOYEE', '上海虹桥办公区', '9F 办公区门禁', 'IN', 'PASS', '人脸', ''],
  ['14:36:21', '访客 · 徐宁', 'VISITOR', '上海张江总部大厦', '1F 访客通道', 'IN', 'DENIED', '访客码', '预约未审批放行']
]

const VISITOR_CONFIG = [
  ['郭晓', '杭州云启科技有限公司', '138****2210', '陈涛', '平台研发部', '技术方案交流', '10:00', 'CHECKED_IN', 'V-20261219-01', '张江 1F 访客通道'],
  ['徐宁', '普华永道咨询', '139****8821', '王会计', '财务部', '年度审计沟通', '14:30', 'PENDING', '', '张江 1F 访客通道'],
  ['周慧', '上海证大律师事务所', '136****4478', '周敏', '行政管理部', '合同用印见证', '15:00', 'APPROVED', 'V-20261219-02', '张江 1F 访客通道'],
  ['刘畅', '联想（北京）有限公司', '137****9012', '孙楠', '行政管理部', '设备交付验收', '09:30', 'CHECKED_OUT', 'V-20261219-03', '北京 1F 访客通道'],
  ['陈立', '深圳market数据服务', '135****6634', '赵芊', '客户成功部', '客户回访陪同', '11:00', 'CHECKED_IN', 'V-20261219-04', '北京 1F 访客通道'],
  ['黄薇', '德勤华永会计师事务所', '139****1145', '许文', '财务部', '税务合规访谈', '16:00', 'PENDING', '', '虹桥 1F 访客通道'],
  ['张伟', '阿里云计算有限公司', '138****7789', '蒋鹏', '平台研发部', '云资源方案评审', '13:30', 'APPROVED', 'V-20261219-05', '张江 1F 访客通道'],
  ['李娜', '上海人社局', '137****5520', '吴倩', '人力资源部', '社保政策宣讲', '10:30', 'CHECKED_OUT', 'V-20261219-06', '张江 1F 访客通道'],
  ['徐磊', '毕马威华振会计师事务所', '136****3341', '王会计', '财务部', '内控抽查', '09:00', 'REJECTED', '', '虹桥 1F 访客通道'],
  ['何晴', '北京中科软科技', '135****8890', '郑凯', '平台研发部', '接口联调支持', '14:00', 'APPROVED', 'V-20261219-07', '北京 1F 访客通道']
]

const METER_CONFIG = [
  {
    id: 'mtr_zj_elec',
    meterNo: 'ELEC-ZJ-001',
    type: 'ELECTRICITY',
    name: '张江总部总电表',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    scope: '整栋',
    unit: 'kWh',
    multiplier: 80,
    previousReading: 15280,
    lastReading: 15846,
    lastReadAt: '2026-12-18 18:00',
    periodUsage: 45280,
    price: 0.86,
    status: 'NORMAL'
  },
  {
    id: 'mtr_zj_ac',
    meterNo: 'AC-ZJ-012',
    type: 'AC',
    name: '张江 12F 空调冷量表',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    scope: '12F 研发区',
    unit: 'RT·h',
    multiplier: 1,
    previousReading: 8640,
    lastReading: 9024,
    lastReadAt: '2026-12-18 18:00',
    periodUsage: 384,
    price: 0.62,
    status: 'NORMAL'
  },
  {
    id: 'mtr_zj_water',
    meterNo: 'WATER-ZJ-003',
    type: 'WATER',
    name: '张江总部生活水表',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    scope: '整栋',
    unit: 't',
    multiplier: 1,
    previousReading: 4210,
    lastReading: 4436,
    lastReadAt: '2026-12-18 18:00',
    periodUsage: 226,
    price: 4.2,
    status: 'NORMAL'
  },
  {
    id: 'mtr_hq_elec',
    meterNo: 'ELEC-HQ-002',
    type: 'ELECTRICITY',
    name: '虹桥办公区总电表',
    buildingId: 'bld_sh_hq',
    buildingName: '上海虹桥办公区',
    scope: '整栋',
    unit: 'kWh',
    multiplier: 60,
    previousReading: 9840,
    lastReading: 10132,
    lastReadAt: '2026-12-17 18:00',
    periodUsage: 17520,
    price: 0.86,
    status: 'PENDING'
  },
  {
    id: 'mtr_hq_gas',
    meterNo: 'GAS-HQ-004',
    type: 'GAS',
    name: '虹桥办公区燃气表',
    buildingId: 'bld_sh_hq',
    buildingName: '上海虹桥办公区',
    scope: '员工餐厅',
    unit: 'm³',
    multiplier: 1,
    previousReading: 1286,
    lastReading: 1412,
    lastReadAt: '2026-12-18 18:00',
    periodUsage: 126,
    price: 3.45,
    status: 'NORMAL'
  },
  {
    id: 'mtr_bj_elec',
    meterNo: 'ELEC-BJ-005',
    type: 'ELECTRICITY',
    name: '北京研发中心总电表',
    buildingId: 'bld_bj_zgc',
    buildingName: '北京中关村研发中心',
    scope: '整栋',
    unit: 'kWh',
    multiplier: 50,
    previousReading: 7260,
    lastReading: 7498,
    lastReadAt: '2026-12-18 18:00',
    periodUsage: 11900,
    price: 0.92,
    status: 'NORMAL'
  }
]

const ALLOCATION_CONFIG = [
  { department: '平台研发部', scope: '上海张江总部 · 11F-13F', usage: 46200, ratio: 0.28, amount: 39732 },
  { department: '产品设计部', scope: '上海张江总部 · 11F', usage: 23100, ratio: 0.14, amount: 19866 },
  { department: '华东销售部', scope: '上海虹桥办公区', usage: 29700, ratio: 0.18, amount: 25542 },
  { department: '客户成功部', scope: '上海张江总部 / 北京研发中心', usage: 19800, ratio: 0.12, amount: 17028 },
  { department: '行政管理部', scope: '三地公共区域', usage: 26400, ratio: 0.16, amount: 22704 },
  { department: '制造中心', scope: '武汉驻场 / 北京机房', usage: 19800, ratio: 0.12, amount: 17028 }
]

const WORK_ORDER_CONFIG = [
  {
    no: 'WO-2026-1201',
    type: 'REPAIR',
    title: '12F 茶水间净水器漏水',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    location: '12F 茶水间',
    priority: 'HIGH',
    status: 'PENDING',
    reporter: '周敏',
    reporterDept: '行政管理部',
    assignee: '',
    createdAt: '2026-12-19 08:10:00',
    slaHours: 4,
    description: '净水器进水管接口渗水，地面已积水，需立即处理。'
  },
  {
    no: 'WO-2026-1202',
    type: 'SECURITY',
    title: '1F 大堂闸机人脸识别异常',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    location: '1F 大堂',
    priority: 'HIGH',
    status: 'PROCESSING',
    reporter: '前台 · 吴倩',
    reporterDept: '行政管理部',
    assignee: '安保班组 · 王强',
    createdAt: '2026-12-19 07:45:00',
    slaHours: 4,
    description: '早高峰闸机识别延迟，部分员工需刷卡通行。'
  },
  {
    no: 'WO-2026-1203',
    type: 'CLEANING',
    title: '13F 培训室会后保洁',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    location: '13F 培训室',
    priority: 'MEDIUM',
    status: 'ACCEPTED',
    reporter: '罗佳',
    reporterDept: '人力资源部',
    assignee: '保洁一组 · 李阿姨',
    createdAt: '2026-12-19 09:05:00',
    slaHours: 24,
    description: '上午培训结束后需清理桌面、地毯吸尘并补充物料。'
  },
  {
    no: 'WO-2026-1204',
    type: 'REPAIR',
    title: '8F 客户洽谈室投影无信号',
    buildingId: 'bld_sh_hq',
    buildingName: '上海虹桥办公区',
    location: '8F 客户洽谈室',
    priority: 'MEDIUM',
    status: 'PENDING',
    reporter: '李思',
    reporterDept: '华东销售部',
    assignee: '',
    createdAt: '2026-12-18 17:40:00',
    slaHours: 24,
    description: '客户来访前发现无线投屏无法连接，需检查线路。'
  },
  {
    no: 'WO-2026-1205',
    type: 'SECURITY',
    title: '9F 档案室门禁权限复核',
    buildingId: 'bld_sh_hq',
    buildingName: '上海虹桥办公区',
    location: '9F 档案室',
    priority: 'LOW',
    status: 'COMPLETED',
    reporter: '王会计',
    reporterDept: '财务部',
    assignee: '安保班组 · 张敏',
    createdAt: '2026-12-17 15:20:00',
    acceptedAt: '2026-12-17 16:00:00',
    completedAt: '2026-12-18 10:30:00',
    slaHours: 72,
    description: '复核档案室门禁授权名单，回收离职人员权限。'
  },
  {
    no: 'WO-2026-1206',
    type: 'CLEANING',
    title: '12F 实验室地面清洁与消杀',
    buildingId: 'bld_bj_zgc',
    buildingName: '北京中关村研发中心',
    location: '12F 实验室',
    priority: 'MEDIUM',
    status: 'PROCESSING',
    reporter: '郑凯',
    reporterDept: '平台研发部',
    assignee: '保洁二组 · 赵师傅',
    createdAt: '2026-12-19 10:15:00',
    slaHours: 24,
    description: '实验室设备搬迁后需深度清洁并完成消杀记录。'
  },
  {
    no: 'WO-2026-1207',
    type: 'REPAIR',
    title: '13F 培训室空调出风异常',
    buildingId: 'bld_bj_zgc',
    buildingName: '北京中关村研发中心',
    location: '13F 培训室',
    priority: 'LOW',
    status: 'ACCEPTED',
    reporter: '吴倩',
    reporterDept: '人力资源部',
    assignee: '机电班组 · 刘工',
    createdAt: '2026-12-18 11:05:00',
    slaHours: 72,
    description: '培训室右侧出风口风量偏小，温度偏高。'
  },
  {
    no: 'WO-2026-1208',
    type: 'SECURITY',
    title: '访客通道闸机临时放行登记',
    buildingId: 'bld_sh_zj',
    buildingName: '上海张江总部大厦',
    location: '1F 访客通道',
    priority: 'MEDIUM',
    status: 'COMPLETED',
    reporter: '前台 · 吴倩',
    reporterDept: '行政管理部',
    assignee: '安保班组 · 王强',
    createdAt: '2026-12-16 09:30:00',
    acceptedAt: '2026-12-16 09:35:00',
    completedAt: '2026-12-16 10:05:00',
    slaHours: 24,
    description: '访客一体机故障期间启用人工登记并补录通行记录。'
  }
]

function pad(value) {
  return String(value).padStart(2, '0')
}

function dateText(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

function shift(date, offset) {
  const target = new Date(date.getTime())
  target.setDate(target.getDate() + offset)
  return target
}

function periodText(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}`
}

function buildSpace(now) {
  const seats = []
  let employeePointer = 0
  const buildings = BUILDING_CONFIG.map(building => ({
    ...building,
    floors: building.floors.map(floor => ({
      ...floor,
      rooms: floor.rooms.map(room => {
        const roomSeats = []
        for (let index = 0; index < room.seatTotal; index += 1) {
          const status =
            index % 11 === 10
              ? 'RESERVED'
              : index % 13 === 12
                ? 'MAINTENANCE'
                : index % 6 === 5
                  ? 'VACANT'
                  : 'OCCUPIED'
          const employee = status === 'OCCUPIED' ? EMPLOYEES[employeePointer % EMPLOYEES.length] : null
          if (status === 'OCCUPIED') {
            employeePointer += 1
          }
          roomSeats.push({
            id: `seat_${room.id}_${String(index + 1).padStart(2, '0')}`,
            code: `${room.code}-${String(index + 1).padStart(2, '0')}`,
            buildingId: building.id,
            buildingName: building.name,
            floorId: floor.id,
            floorName: floor.name,
            roomId: room.id,
            roomName: room.name,
            roomType: room.type,
            zone: index < Math.ceil(room.seatTotal / 2) ? 'A 区' : 'B 区',
            status,
            assignee: employee?.name || '',
            employeeNo: employee?.no || '',
            department: employee?.dept || '',
            assignedAt: employee ? `${now.getFullYear()}-${pad((index % 9) + 1)}-15` : '',
            remark:
              status === 'MAINTENANCE'
                ? '工位线路检修，暂停使用'
                : status === 'RESERVED'
                  ? '预留给新入职员工'
                  : ''
          })
        }
        seats.push(...roomSeats)
        const count = value => roomSeats.filter(seat => seat.status === value).length
        return {
          id: room.id,
          code: room.code,
          name: room.name,
          type: room.type,
          area: room.area,
          buildingId: building.id,
          buildingName: building.name,
          floorId: floor.id,
          floorName: floor.name,
          seatTotal: roomSeats.length,
          seatOccupied: count('OCCUPIED'),
          seatVacant: count('VACANT'),
          seatReserved: count('RESERVED'),
          seatMaintenance: count('MAINTENANCE')
        }
      })
    }))
  }))
  return { buildings, seats }
}

function buildBookings(now, rooms) {
  const today = dateText(now)
  const tomorrow = dateText(shift(now, 1))
  const dayAfter = dateText(shift(now, 2))
  const roomById = rooms.reduce((result, room) => {
    result[room.id] = room
    return result
  }, {})
  const raw = [
    ['b1', 'mr_zj_1201', today, '09:00', '10:30', '产品月度评审', '林清', '产品设计部', 12, 'CONFIRMED', '评审 Q4 路线图'],
    ['b2', 'mr_zj_1201', today, '10:00', '11:00', '研发架构讨论', '陈涛', '平台研发部', 6, 'PENDING', '与产品评审时间部分重叠，待协调'],
    ['b3', 'mr_zj_1103', today, '13:30', '14:30', '客户方案沟通', '赵芊', '客户成功部', 8, 'CONFIRMED', '杭州云启客户线上+线下'],
    ['b4', 'mr_hq_0803', today, '15:00', '16:00', '销售周会', '李思', '华东销售部', 7, 'CONFIRMED', ''],
    ['b5', 'mr_hq_0803', today, '16:30', '17:30', '候选人终面', '吴倩', '人力资源部', 4, 'PENDING', '需准备面试评估表'],
    ['b6', 'mr_zj_1302', today, '14:00', '16:00', '新员工入职培训', '罗佳', '人力资源部', 28, 'CONFIRMED', '含录播'],
    ['b7', 'mr_bj_1203', tomorrow, '09:30', '11:00', '季度经营规划', '孙楠', '行政管理部', 9, 'CONFIRMED', ''],
    ['b8', 'mr_bj_1203', tomorrow, '10:00', '11:30', '项目复盘会', '郑凯', '平台研发部', 8, 'CONFIRMED', '时间与季度规划冲突，需调整'],
    ['b9', 'mr_zj_1201', tomorrow, '14:00', '15:00', '供应商技术交流', '蒋鹏', '平台研发部', 6, 'CONFIRMED', ''],
    ['b10', 'mr_hq_0901', tomorrow, '09:00', '10:00', '财务共享例会', '王会计', '财务部', 8, 'CANCELLED', '改期至下周'],
    ['b11', 'mr_zj_1103', dayAfter, '10:00', '11:30', '设计评审', '冯雪', '产品设计部', 7, 'CONFIRMED', ''],
    ['b12', 'mr_bj_1203', dayAfter, '15:00', '16:00', '交付风险评审', '赵芊', '客户成功部', 6, 'PENDING', '']
  ]
  return raw.map(item => {
    const [id, roomId, date, startTime, endTime, title, organizer, department, attendees, status, remark] = item
    const room = roomById[roomId]
    return {
      id,
      roomId,
      roomName: room?.name || '',
      buildingId: room?.buildingId || '',
      buildingName: room?.buildingName || '',
      floorName: room?.floorName || '',
      date,
      startTime,
      endTime,
      title,
      organizer,
      department,
      attendees,
      status,
      remark,
      createdAt: `${today} 08:00:00`
    }
  })
}

function buildRooms(buildings) {
  return MEETING_ROOM_CONFIG.map(config => {
    const building = buildings.find(item => item.id === config.buildingId)
    return {
      ...config,
      buildingName: building?.name || '',
      city: building?.city || ''
    }
  })
}

function buildVisitors(now) {
  const today = dateText(now)
  return VISITOR_CONFIG.map((item, index) => {
    const [name, company, phone, host, hostDept, purpose, visitTime, status, badgeNo, gate] = item
    return {
      id: `visitor_${String(index + 1).padStart(3, '0')}`,
      name,
      company,
      phone,
      host,
      hostDept,
      purpose,
      visitDate: today,
      visitTime,
      gate,
      badgeNo,
      companions: index % 3 === 0 ? 1 : 0,
      status,
      registeredBy: `前台 · 吴倩`,
      registeredAt: `${today} ${visitTime}`,
      approvedBy: ['PENDING', 'REJECTED'].includes(status) ? '' : '周敏',
      approvedAt: ['PENDING', 'REJECTED'].includes(status) ? '' : `${today} 09:10`,
      checkInAt: ['CHECKED_IN', 'CHECKED_OUT'].includes(status) ? `${today} ${visitTime}` : '',
      checkOutAt: status === 'CHECKED_OUT' ? `${today} 17:10` : '',
      remark: status === 'REJECTED' ? '来访事由需补充说明，已通知对接人' : ''
    }
  })
}

function buildAllocations(now) {
  const current = periodText(now)
  const previousDate = shift(now, -32)
  const previous = periodText(previousDate)
  const currentRows = ALLOCATION_CONFIG.map((item, index) => ({
    id: `alloc_${current.replace('-', '')}_${index + 1}`,
    period: current,
    department: item.department,
    scope: item.scope,
    usage: item.usage,
    ratio: item.ratio,
    amount: item.amount,
    method: '按面积 + 人数',
    status: 'POSTED'
  }))
  const previousRows = ALLOCATION_CONFIG.map((item, index) => ({
    id: `alloc_${previous.replace('-', '')}_${index + 1}`,
    period: previous,
    department: item.department,
    scope: item.scope,
    usage: Math.round(item.usage * 0.93),
    ratio: item.ratio,
    amount: Math.round(item.amount * 0.93),
    method: '按面积 + 人数',
    status: 'POSTED'
  }))
  return [...currentRows, ...previousRows]
}

function buildWorkOrders() {
  return WORK_ORDER_CONFIG.map((item, index) => ({
    id: `wo_${String(index + 1).padStart(3, '0')}`,
    ...item
  }))
}

export function createFacilitySeed(now = new Date()) {
  const { buildings, seats } = buildSpace(now)
  const rooms = buildRooms(buildings)

  return {
    buildings,
    seats,
    rooms,
    bookings: buildBookings(now, rooms),
    accessPermissions: ACCESS_PERMISSIONS.map(item => ({ ...item })),
    accessRecords: ACCESS_RECORDS.map((item, index) => {
      const [time, person, subjectType, buildingName, door, direction, result, credential, reason] = item
      return {
        id: `access_${String(index + 1).padStart(3, '0')}`,
        at: `${dateText(now)} ${time}`,
        person,
        subjectType,
        buildingName,
        door,
        direction,
        result,
        credential,
        reason
      }
    }),
    visitors: buildVisitors(now),
    meters: METER_CONFIG.map(item => ({ ...item })),
    allocations: buildAllocations(now),
    workOrders: buildWorkOrders(),
    energyPeriod: periodText(now)
  }
}
