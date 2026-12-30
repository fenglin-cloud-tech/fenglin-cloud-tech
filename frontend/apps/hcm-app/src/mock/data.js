// 组织人事演示数据：结构对齐 backend OpenAPI（hcm.yaml）的字段命名
// 仅在 mock 模式下使用；真实模式一律请求 /api/hcm/**

export function createSeed() {
  return {
    departments: [
      { id: 'd_root', name: '丰麟云创示范集团', code: 'HQ', parentId: null, leader: '周远', establishment: 35, location: '上海' },
      { id: 'd_rd', name: '研发中心', code: 'RD', parentId: 'd_root', leader: '陈立', establishment: 12, location: '上海' },
      { id: 'd_rd_platform', name: '平台研发部', code: 'RD-PF', parentId: 'd_rd', leader: '王敏', establishment: 6, location: '上海' },
      { id: 'd_rd_product', name: '产品设计部', code: 'RD-PD', parentId: 'd_rd', leader: '赵敏', establishment: 3, location: '上海' },
      { id: 'd_rd_qa', name: '质量保障部', code: 'RD-QA', parentId: 'd_rd', leader: '刘洋', establishment: 2, location: '上海' },
      { id: 'd_hr', name: '人力资源部', code: 'HR', parentId: 'd_root', leader: '周琳', establishment: 3, location: '上海' },
      { id: 'd_fin', name: '财务部', code: 'FIN', parentId: 'd_root', leader: '孙浩', establishment: 3, location: '上海' },
      { id: 'd_ga', name: '综合管理部', code: 'GA', parentId: 'd_root', leader: '钱伟', establishment: 3, location: '上海' },
      { id: 'd_sales', name: '华东大区', code: 'SL-EAST', parentId: 'd_root', leader: '李思', establishment: 7, location: '杭州' },
      { id: 'd_sales_ka', name: '客户成功部', code: 'SL-KA', parentId: 'd_sales', leader: '吴倩', establishment: 3, location: '杭州' },
      { id: 'd_sales_new', name: '销售一部', code: 'SL-NEW', parentId: 'd_sales', leader: '郑凯', establishment: 3, location: '杭州' },
      { id: 'd_mfg', name: '制造中心', code: 'MFG', parentId: 'd_root', leader: '冯建国', establishment: 7, location: '苏州' },
      { id: 'd_mfg_prod', name: '生产部', code: 'MFG-PR', parentId: 'd_mfg', leader: '许强', establishment: 3, location: '苏州' },
      { id: 'd_mfg_qc', name: '质量检验部', code: 'MFG-QC', parentId: 'd_mfg', leader: '何静', establishment: 3, location: '苏州' }
    ],
    positions: [
      { id: 'p_pf_fe', departmentId: 'd_rd_platform', name: '前端工程师', code: 'RD-PF-FE', level: 'P5-P7', establishment: 2 },
      { id: 'p_pf_be', departmentId: 'd_rd_platform', name: '后端工程师', code: 'RD-PF-BE', level: 'P5-P7', establishment: 2 },
      { id: 'p_pf_arch', departmentId: 'd_rd_platform', name: '架构师', code: 'RD-PF-AR', level: 'P8', establishment: 1 },
      { id: 'p_pf_test', departmentId: 'd_rd_platform', name: '测试开发工程师', code: 'RD-PF-QA', level: 'P5', establishment: 1 },
      { id: 'p_pd_pm', departmentId: 'd_rd_product', name: '产品经理', code: 'RD-PD-PM', level: 'P5-P7', establishment: 2 },
      { id: 'p_pd_ux', departmentId: 'd_rd_product', name: '交互设计师', code: 'RD-PD-UX', level: 'P5', establishment: 1 },
      { id: 'p_qa_test', departmentId: 'd_rd_qa', name: '测试工程师', code: 'RD-QA-TE', level: 'P4-P6', establishment: 2 },
      { id: 'p_rd_dir', departmentId: 'd_rd', name: '研发总监', code: 'RD-DIR', level: 'P8', establishment: 1 },
      { id: 'p_hr_hrbp', departmentId: 'd_hr', name: 'HRBP', code: 'HR-BP', level: 'P6', establishment: 1 },
      { id: 'p_hr_rec', departmentId: 'd_hr', name: '招聘专员', code: 'HR-REC', level: 'P4', establishment: 1 },
      { id: 'p_hr_cb', departmentId: 'd_hr', name: '薪酬绩效专员', code: 'HR-CB', level: 'P5', establishment: 1 },
      { id: 'p_fin_lead', departmentId: 'd_fin', name: '财务主管', code: 'FIN-LEAD', level: 'P7', establishment: 1 },
      { id: 'p_fin_acc', departmentId: 'd_fin', name: '会计', code: 'FIN-ACC', level: 'P5', establishment: 1 },
      { id: 'p_fin_cash', departmentId: 'd_fin', name: '出纳', code: 'FIN-CASH', level: 'P4', establishment: 1 },
      { id: 'p_ga_admin', departmentId: 'd_ga', name: '行政经理', code: 'GA-ADM', level: 'P6', establishment: 1 },
      { id: 'p_ga_it', departmentId: 'd_ga', name: 'IT 运维', code: 'GA-IT', level: 'P5', establishment: 1 },
      { id: 'p_ga_legal', departmentId: 'd_ga', name: '法务专员', code: 'GA-LEG', level: 'P5', establishment: 1 },
      { id: 'p_sl_dir', departmentId: 'd_sales', name: '大区总监', code: 'SL-DIR', level: 'P8', establishment: 1 },
      { id: 'p_ka_mgr', departmentId: 'd_sales_ka', name: '客户成功经理', code: 'SL-KA-M', level: 'P6', establishment: 1 },
      { id: 'p_ka_spec', departmentId: 'd_sales_ka', name: '客户成功专员', code: 'SL-KA-S', level: 'P4', establishment: 2 },
      { id: 'p_sn_mgr', departmentId: 'd_sales_new', name: '销售经理', code: 'SL-N-M', level: 'P6', establishment: 1 },
      { id: 'p_sn_rep', departmentId: 'd_sales_new', name: '销售代表', code: 'SL-N-R', level: 'P4', establishment: 2 },
      { id: 'p_mfg_dir', departmentId: 'd_mfg', name: '制造总监', code: 'MFG-DIR', level: 'P8', establishment: 1 },
      { id: 'p_pr_sup', departmentId: 'd_mfg_prod', name: '生产主管', code: 'MFG-PR-S', level: 'P7', establishment: 1 },
      { id: 'p_pr_leader', departmentId: 'd_mfg_prod', name: '生产班组长', code: 'MFG-PR-L', level: 'P4', establishment: 1 },
      { id: 'p_pr_eng', departmentId: 'd_mfg_prod', name: '设备工程师', code: 'MFG-PR-E', level: 'P5', establishment: 1 },
      { id: 'p_qc_sup', departmentId: 'd_mfg_qc', name: '质量主管', code: 'MFG-QC-S', level: 'P6', establishment: 1 },
      { id: 'p_qc_insp', departmentId: 'd_mfg_qc', name: '检验员', code: 'MFG-QC-I', level: 'P4', establishment: 2 }
    ],
    employees: [
      {
        id: 'emp_1001', employeeNo: 'FL2021001', name: '张三', gender: '男',
        phone: '13800138001', email: 'zhangsan@fenglin.demo',
        departmentId: 'd_rd_platform', positionId: 'p_pf_fe', positionName: '高级前端工程师',
        level: 'P6', status: 'ACTIVE', hireDate: '2021-03-15', regularDate: '2021-06-15',
        managerName: '王敏', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2021-0137', contractType: '固定期限', contractStart: '2024-03-15', contractEnd: '2027-03-14', contractSignCount: 2
      },
      {
        id: 'emp_1002', employeeNo: 'FL2021002', name: '王敏', gender: '女',
        phone: '13800138002', email: 'wangmin@fenglin.demo',
        departmentId: 'd_rd_platform', positionId: 'p_pf_be', positionName: '平台研发部负责人',
        level: 'P7', status: 'ACTIVE', hireDate: '2020-07-01', regularDate: '2020-10-01',
        managerName: '陈立', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2020-0088', contractType: '无固定期限', contractStart: '2023-07-01', contractEnd: '', contractSignCount: 2
      },
      {
        id: 'emp_1003', employeeNo: 'FL2019003', name: '陈立', gender: '男',
        phone: '13800138003', email: 'chenli@fenglin.demo',
        departmentId: 'd_rd', positionId: 'p_rd_dir', positionName: '研发总监',
        level: 'P8', status: 'ACTIVE', hireDate: '2019-02-18', regularDate: '2019-05-18',
        managerName: '周远', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2019-0012', contractType: '无固定期限', contractStart: '2022-02-18', contractEnd: '', contractSignCount: 2
      },
      {
        id: 'emp_1004', employeeNo: 'FL2026014', name: '刘洋', gender: '男',
        phone: '13800138004', email: 'liuyang@fenglin.demo',
        departmentId: 'd_rd_qa', positionId: 'p_qa_test', positionName: '测试工程师',
        level: 'P5', status: 'PROBATION', hireDate: '2026-10-08', regularDate: '',
        managerName: '陈立', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2026-0142', contractType: '固定期限', contractStart: '2026-10-08', contractEnd: '2029-10-07', contractSignCount: 1
      },
      {
        id: 'emp_1005', employeeNo: 'FL2022005', name: '赵敏', gender: '女',
        phone: '13800138005', email: 'zhaomin@fenglin.demo',
        departmentId: 'd_rd_product', positionId: 'p_pd_pm', positionName: '产品设计部负责人',
        level: 'P6', status: 'ACTIVE', hireDate: '2022-04-11', regularDate: '2022-07-11',
        managerName: '陈立', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2022-0065', contractType: '固定期限', contractStart: '2025-04-11', contractEnd: '2028-04-10', contractSignCount: 2
      },
      {
        id: 'emp_1006', employeeNo: 'FL2020006', name: '周琳', gender: '女',
        phone: '13800138006', email: 'zhoulin@fenglin.demo',
        departmentId: 'd_hr', positionId: 'p_hr_hrbp', positionName: '人力资源部负责人',
        level: 'P6', status: 'ACTIVE', hireDate: '2020-05-06', regularDate: '2020-08-06',
        managerName: '周远', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2020-0041', contractType: '无固定期限', contractStart: '2023-05-06', contractEnd: '', contractSignCount: 2
      },
      {
        id: 'emp_1007', employeeNo: 'FL2020007', name: '孙浩', gender: '男',
        phone: '13800138007', email: 'sunhao@fenglin.demo',
        departmentId: 'd_fin', positionId: 'p_fin_lead', positionName: '财务主管',
        level: 'P7', status: 'ACTIVE', hireDate: '2020-09-14', regularDate: '2020-12-14',
        managerName: '周远', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2020-0097', contractType: '无固定期限', contractStart: '2023-09-14', contractEnd: '', contractSignCount: 2
      },
      {
        id: 'emp_1008', employeeNo: 'FL2023008', name: '钱伟', gender: '男',
        phone: '13800138008', email: 'qianwei@fenglin.demo',
        departmentId: 'd_ga', positionId: 'p_ga_admin', positionName: '行政经理',
        level: 'P6', status: 'ACTIVE', hireDate: '2023-01-09', regularDate: '2023-04-09',
        managerName: '周远', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2023-0015', contractType: '固定期限', contractStart: '2023-01-09', contractEnd: '2026-01-08', contractSignCount: 1
      },
      {
        id: 'emp_1009', employeeNo: 'FL2019009', name: '李思', gender: '女',
        phone: '13800138009', email: 'lisi@fenglin.demo',
        departmentId: 'd_sales', positionId: 'p_sl_dir', positionName: '华东大区总监',
        level: 'P8', status: 'ACTIVE', hireDate: '2019-06-03', regularDate: '2019-09-03',
        managerName: '周远', workLocation: '杭州', employmentType: '全职',
        contractNo: 'HT-2019-0055', contractType: '无固定期限', contractStart: '2022-06-03', contractEnd: '', contractSignCount: 2,
        transfers: [
          { effectiveDate: '2023-04-01', fromDepartment: '销售一部', toDepartment: '华东大区', fromPosition: '销售经理', toPosition: '华东大区总监', operator: '周远', reason: '大区管理岗位竞聘晋升' }
        ]
      },
      {
        id: 'emp_1010', employeeNo: 'FL2023010', name: '吴倩', gender: '女',
        phone: '13800138010', email: 'wuqian@fenglin.demo',
        departmentId: 'd_sales_ka', positionId: 'p_ka_mgr', positionName: '客户成功部负责人',
        level: 'P6', status: 'ACTIVE', hireDate: '2023-03-20', regularDate: '2023-06-20',
        managerName: '李思', workLocation: '杭州', employmentType: '全职',
        contractNo: 'HT-2023-0033', contractType: '固定期限', contractStart: '2023-03-20', contractEnd: '2026-03-19', contractSignCount: 1
      },
      {
        id: 'emp_1011', employeeNo: 'FL2022011', name: '郑凯', gender: '男',
        phone: '13800138011', email: 'zhengkai@fenglin.demo',
        departmentId: 'd_sales_new', positionId: 'p_sn_mgr', positionName: '销售一部负责人',
        level: 'P6', status: 'ACTIVE', hireDate: '2022-08-15', regularDate: '2022-11-15',
        managerName: '李思', workLocation: '杭州', employmentType: '全职',
        contractNo: 'HT-2022-0112', contractType: '固定期限', contractStart: '2022-08-15', contractEnd: '2025-08-14', contractSignCount: 1
      },
      {
        id: 'emp_1012', employeeNo: 'FL2018012', name: '冯建国', gender: '男',
        phone: '13800138012', email: 'fengjianguo@fenglin.demo',
        departmentId: 'd_mfg', positionId: 'p_mfg_dir', positionName: '制造中心总监',
        level: 'P8', status: 'ACTIVE', hireDate: '2018-11-05', regularDate: '2019-02-05',
        managerName: '周远', workLocation: '苏州', employmentType: '全职',
        contractNo: 'HT-2018-0021', contractType: '无固定期限', contractStart: '2021-11-05', contractEnd: '', contractSignCount: 2
      },
      {
        id: 'emp_1013', employeeNo: 'FL2021013', name: '许强', gender: '男',
        phone: '13800138013', email: 'xuqiang@fenglin.demo',
        departmentId: 'd_mfg_prod', positionId: 'p_pr_sup', positionName: '生产主管',
        level: 'P7', status: 'ACTIVE', hireDate: '2021-07-19', regularDate: '2021-10-19',
        managerName: '冯建国', workLocation: '苏州', employmentType: '全职',
        contractNo: 'HT-2021-0089', contractType: '固定期限', contractStart: '2024-07-19', contractEnd: '2027-07-18', contractSignCount: 2
      },
      {
        id: 'emp_1014', employeeNo: 'FL2022014', name: '何静', gender: '女',
        phone: '13800138014', email: 'hejing@fenglin.demo',
        departmentId: 'd_mfg_qc', positionId: 'p_qc_sup', positionName: '质量检验部负责人',
        level: 'P6', status: 'ACTIVE', hireDate: '2022-02-14', regularDate: '2022-05-14',
        managerName: '冯建国', workLocation: '苏州', employmentType: '全职',
        contractNo: 'HT-2022-0027', contractType: '固定期限', contractStart: '2025-02-14', contractEnd: '2028-02-13', contractSignCount: 2
      },
      {
        id: 'emp_1015', employeeNo: 'FL2024015', name: '陈晨', gender: '女',
        phone: '13800138015', email: 'chenchen@fenglin.demo',
        departmentId: 'd_rd_platform', positionId: 'p_pf_fe', positionName: '前端工程师',
        level: 'P5', status: 'ACTIVE', hireDate: '2024-04-08', regularDate: '2024-07-08',
        managerName: '王敏', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2024-0056', contractType: '固定期限', contractStart: '2024-04-08', contractEnd: '2027-04-07', contractSignCount: 1,
        transfers: [
          { effectiveDate: '2025-09-01', fromDepartment: '产品设计部', toDepartment: '平台研发部', fromPosition: '交互设计师', toPosition: '前端工程师', operator: '周琳', reason: '个人发展申请，内部转岗' }
        ]
      },
      {
        id: 'emp_1016', employeeNo: 'FL2026016', name: '林悦', gender: '女',
        phone: '13800138016', email: 'linyue@fenglin.demo',
        departmentId: 'd_rd_platform', positionId: 'p_pf_be', positionName: '后端工程师',
        level: 'P5', status: 'PROBATION', hireDate: '2026-11-03', regularDate: '',
        managerName: '王敏', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2026-0151', contractType: '固定期限', contractStart: '2026-11-03', contractEnd: '2029-11-02', contractSignCount: 1
      },
      {
        id: 'emp_1017', employeeNo: 'FL2024017', name: '黄磊', gender: '男',
        phone: '13800138017', email: 'huanglei@fenglin.demo',
        departmentId: 'd_rd_product', positionId: 'p_pd_ux', positionName: '交互设计师',
        level: 'P5', status: 'ACTIVE', hireDate: '2024-01-15', regularDate: '2024-04-15',
        managerName: '赵敏', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2024-0009', contractType: '固定期限', contractStart: '2024-01-15', contractEnd: '2027-01-14', contractSignCount: 1
      },
      {
        id: 'emp_1018', employeeNo: 'FL2024018', name: '徐婷', gender: '女',
        phone: '13800138018', email: 'xuting@fenglin.demo',
        departmentId: 'd_hr', positionId: 'p_hr_rec', positionName: '招聘专员',
        level: 'P4', status: 'ACTIVE', hireDate: '2024-06-24', regularDate: '2024-09-24',
        managerName: '周琳', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2024-0078', contractType: '固定期限', contractStart: '2024-06-24', contractEnd: '2027-06-23', contractSignCount: 1
      },
      {
        id: 'emp_1019', employeeNo: 'FL2023019', name: '朱峰', gender: '男',
        phone: '13800138019', email: 'zhufeng@fenglin.demo',
        departmentId: 'd_fin', positionId: 'p_fin_acc', positionName: '会计',
        level: 'P5', status: 'ACTIVE', hireDate: '2023-08-07', regularDate: '2023-11-07',
        managerName: '孙浩', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2023-0101', contractType: '固定期限', contractStart: '2023-08-07', contractEnd: '2026-08-06', contractSignCount: 1
      },
      {
        id: 'emp_1020', employeeNo: 'FL2024020', name: '高翔', gender: '男',
        phone: '13800138020', email: 'gaoxiang@fenglin.demo',
        departmentId: 'd_ga', positionId: 'p_ga_it', positionName: 'IT 运维',
        level: 'P5', status: 'ACTIVE', hireDate: '2024-09-02', regularDate: '2024-12-02',
        managerName: '钱伟', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2024-0093', contractType: '固定期限', contractStart: '2024-09-02', contractEnd: '2027-09-01', contractSignCount: 1
      },
      {
        id: 'emp_1021', employeeNo: 'FL2025021', name: '罗静', gender: '女',
        phone: '13800138021', email: 'luojing@fenglin.demo',
        departmentId: 'd_sales_ka', positionId: 'p_ka_spec', positionName: '客户成功专员',
        level: 'P4', status: 'ACTIVE', hireDate: '2025-02-10', regularDate: '2025-05-10',
        managerName: '吴倩', workLocation: '杭州', employmentType: '全职',
        contractNo: 'HT-2025-0018', contractType: '固定期限', contractStart: '2025-02-10', contractEnd: '2028-02-09', contractSignCount: 1,
        transfers: [
          { effectiveDate: '2026-06-01', fromDepartment: '销售一部', toDepartment: '客户成功部', fromPosition: '销售代表', toPosition: '客户成功专员', operator: '李思', reason: '组织调整，客户成功团队扩编' }
        ]
      },
      {
        id: 'emp_1022', employeeNo: 'FL2026022', name: '谢宇', gender: '男',
        phone: '13800138022', email: 'xieyu@fenglin.demo',
        departmentId: 'd_sales_new', positionId: 'p_sn_rep', positionName: '销售代表',
        level: 'P4', status: 'PENDING_ONBOARD', hireDate: '2026-12-22', regularDate: '',
        managerName: '郑凯', workLocation: '杭州', employmentType: '全职',
        contractNo: 'HT-2026-0163', contractType: '固定期限', contractStart: '2026-12-22', contractEnd: '2029-12-21', contractSignCount: 0
      },
      {
        id: 'emp_1023', employeeNo: 'FL2023023', name: '韩雪', gender: '女',
        phone: '13800138023', email: 'hanxue@fenglin.demo',
        departmentId: 'd_mfg_qc', positionId: 'p_qc_insp', positionName: '检验员',
        level: 'P4', status: 'ACTIVE', hireDate: '2023-05-22', regularDate: '2023-08-22',
        managerName: '何静', workLocation: '苏州', employmentType: '全职',
        contractNo: 'HT-2023-0064', contractType: '固定期限', contractStart: '2023-05-22', contractEnd: '2026-05-21', contractSignCount: 1
      },
      {
        id: 'emp_1024', employeeNo: 'FL2022024', name: '唐磊', gender: '男',
        phone: '13800138024', email: 'tanglei@fenglin.demo',
        departmentId: 'd_mfg_prod', positionId: 'p_pr_leader', positionName: '生产班组长',
        level: 'P4', status: 'ACTIVE', hireDate: '2022-10-17', regularDate: '2023-01-17',
        managerName: '许强', workLocation: '苏州', employmentType: '全职',
        contractNo: 'HT-2022-0145', contractType: '固定期限', contractStart: '2025-10-17', contractEnd: '2028-10-16', contractSignCount: 2
      },
      {
        id: 'emp_1025', employeeNo: 'FL2026025', name: '邓超', gender: '男',
        phone: '13800138025', email: 'dengchao@fenglin.demo',
        departmentId: 'd_rd_platform', positionId: 'p_pf_test', positionName: '测试开发工程师',
        level: 'P5', status: 'PROBATION', hireDate: '2026-11-17', regularDate: '',
        managerName: '王敏', workLocation: '上海', employmentType: '全职',
        contractNo: 'HT-2026-0155', contractType: '固定期限', contractStart: '2026-11-17', contractEnd: '2029-11-16', contractSignCount: 1
      },
      {
        id: 'emp_1026', employeeNo: 'FL2019026', name: '曹阳', gender: '男',
        phone: '13800138026', email: 'caoyang@fenglin.demo',
        departmentId: 'd_mfg_prod', positionId: 'p_pr_eng', positionName: '设备工程师',
        level: 'P5', status: 'OFFBOARDED', hireDate: '2019-09-01', regularDate: '2019-12-01',
        managerName: '许强', workLocation: '苏州', employmentType: '全职', leaveDate: '2026-11-30',
        contractNo: 'HT-2019-0107', contractType: '固定期限', contractStart: '2022-09-01', contractEnd: '2025-08-31', contractSignCount: 2
      }
    ]
  }
}

function employmentPath(departmentId, departments) {
  const names = []
  let current = departments.find(item => item.id === departmentId)
  let guard = 0
  while (current && guard < 10) {
    names.unshift(current.name)
    current = departments.find(item => item.id === current.parentId)
    guard += 1
  }
  return names.join(' / ')
}

function monthsBetween(from, to = new Date()) {
  if (!from) {
    return 0
  }
  const start = new Date(from)
  const end = to instanceof Date ? to : new Date(to)
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
    return 0
  }
  const months = (end.getFullYear() - start.getFullYear()) * 12 + (end.getMonth() - start.getMonth())
  return Math.max(0, months)
}

function contractStatus(employee) {
  if (employee.status === 'PENDING_ONBOARD') {
    return '待签署'
  }
  if (employee.status === 'OFFBOARDED') {
    return '已终止'
  }
  if (!employee.contractEnd) {
    return '履行中（无固定期限）'
  }
  const end = new Date(employee.contractEnd)
  const soon = new Date()
  soon.setDate(soon.getDate() + 90)
  if (end <= soon) {
    return '即将到期'
  }
  return '履行中'
}

export function buildEmployeeDetail(employee, departments) {
  const department = departments.find(item => item.id === employee.departmentId)
  const timeline = []
  if (employee.status !== 'PENDING_ONBOARD') {
    timeline.push({
      id: `${employee.id}-onboard`,
      at: employee.hireDate,
      type: 'ONBOARD',
      title: '入职报到',
      operator: '人力资源部',
      detail: `入职 ${department?.name || ''} · ${employee.positionName}，用工类型 ${employee.employmentType}`
    })
  } else {
    timeline.push({
      id: `${employee.id}-onboard-plan`,
      at: employee.hireDate,
      type: 'ONBOARD',
      title: '入职待办理',
      operator: '人力资源部',
      detail: `预计 ${employee.hireDate} 入职 ${department?.name || ''}，等待账号与工位准备`
    })
  }
  if (employee.regularDate) {
    timeline.push({
      id: `${employee.id}-regular`,
      at: employee.regularDate,
      type: 'REGULARIZE',
      title: '试用期转正',
      operator: employee.managerName,
      detail: '试用期考核通过，转正生效'
    })
  }
  ;(employee.transfers || []).forEach((item, index) => {
    timeline.push({
      id: `${employee.id}-transfer-${index}`,
      at: item.effectiveDate,
      type: 'TRANSFER',
      title: '岗位调动',
      operator: item.operator,
      detail: `${item.fromDepartment} · ${item.fromPosition} → ${item.toDepartment} · ${item.toPosition}`
    })
  })
  if (employee.leaveDate) {
    timeline.push({
      id: `${employee.id}-offboard`,
      at: employee.leaveDate,
      type: 'OFFBOARD',
      title: '离职办理完成',
      operator: '人力资源部',
      detail: '完成工作交接与账号停用'
    })
  }
  ;(employee.extraTimeline || []).forEach(item => timeline.push(item))
  timeline.sort((a, b) => new Date(b.at) - new Date(a.at))

  const movements = []
  if (employee.status !== 'PENDING_ONBOARD') {
    movements.push({
      id: `${employee.id}-mv-onboard`,
      type: 'ONBOARD',
      effectiveDate: employee.hireDate,
      fromDepartment: '—',
      toDepartment: department?.name || '',
      fromPosition: '—',
      toPosition: employee.positionName,
      operator: '人力资源部',
      remark: '新员工入职'
    })
  }
  if (employee.regularDate) {
    movements.push({
      id: `${employee.id}-mv-regular`,
      type: 'REGULARIZE',
      effectiveDate: employee.regularDate,
      fromDepartment: department?.name || '',
      toDepartment: department?.name || '',
      fromPosition: employee.positionName,
      toPosition: employee.positionName,
      operator: employee.managerName,
      remark: '试用期考核通过'
    })
  }
  ;(employee.transfers || []).forEach((item, index) => {
    movements.push({
      id: `${employee.id}-mv-transfer-${index}`,
      type: 'TRANSFER',
      effectiveDate: item.effectiveDate,
      fromDepartment: item.fromDepartment,
      toDepartment: item.toDepartment,
      fromPosition: item.fromPosition,
      toPosition: item.toPosition,
      operator: item.operator,
      remark: item.reason
    })
  })
  if (employee.leaveDate) {
    movements.push({
      id: `${employee.id}-mv-offboard`,
      type: 'OFFBOARD',
      effectiveDate: employee.leaveDate,
      fromDepartment: department?.name || '',
      toDepartment: '—',
      fromPosition: employee.positionName,
      toPosition: '—',
      operator: '人力资源部',
      remark: '个人原因离职'
    })
  }
  ;(employee.extraMovements || []).forEach(item => movements.push(item))
  movements.sort((a, b) => new Date(b.effectiveDate) - new Date(a.effectiveDate))

  return {
    employee,
    employment: {
      departmentId: employee.departmentId,
      departmentName: department?.name || '',
      departmentPath: employmentPath(employee.departmentId, departments),
      positionName: employee.positionName,
      level: employee.level,
      employmentType: employee.employmentType,
      managerName: employee.managerName,
      workLocation: employee.workLocation,
      hireDate: employee.hireDate,
      regularDate: employee.regularDate || '—',
      tenureMonths: monthsBetween(employee.hireDate),
      probationMonths: 3
    },
    contract: {
      contractNo: employee.contractNo,
      type: employee.contractType,
      startDate: employee.contractStart,
      endDate: employee.contractEnd || '无固定期限',
      signCount: employee.contractSignCount,
      status: contractStatus(employee)
    },
    timeline,
    movements
  }
}
