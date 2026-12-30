// 医疗门诊演示数据：院区、科室、医生、患者、号源、挂号、就诊、医嘱、病历、收费、医保与检验影像结果。
// 数据只用于独立演示，字段与 healthcare.openapi.yaml 保持一致；名称类字段为演示扩展字段。
function dayText(offset = 0) {
  const date = new Date()
  date.setDate(date.getDate() + offset)
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(
    date.getDate()
  ).padStart(2, '0')}`
}

function at(day, time) {
  return `${day}T${time}:00+08:00`
}

export function createSeed() {
  const today = dayText()
  const tomorrow = dayText(1)

  const campuses = [
    { campusId: 'c_main', name: '中心院区' },
    { campusId: 'c_north', name: '北院区' }
  ]

  const departments = [
    { departmentId: 'd_int', name: '内科', campusId: 'c_main' },
    { departmentId: 'd_surg', name: '外科', campusId: 'c_main' },
    { departmentId: 'd_ped', name: '儿科', campusId: 'c_main' },
    { departmentId: 'd_derm', name: '皮肤科', campusId: 'c_north' }
  ]

  const doctors = [
    { doctorId: 'doc_li', name: '李明', departmentId: 'd_int', title: '主任医师' },
    { doctorId: 'doc_wang', name: '王芳', departmentId: 'd_int', title: '副主任医师' },
    { doctorId: 'doc_zhao', name: '赵磊', departmentId: 'd_surg', title: '主任医师' },
    { doctorId: 'doc_chen', name: '陈雪', departmentId: 'd_ped', title: '主治医师' },
    { doctorId: 'doc_sun', name: '孙倩', departmentId: 'd_derm', title: '主治医师' }
  ]

  const patients = [
    {
      patientId: 'pat_001',
      patientNo: 'P202600001',
      name: '张伟',
      gender: 'MALE',
      birthDate: '1978-04-12',
      idNo: '310101197804120011',
      phone: '13800001001',
      insuranceType: 'URBAN_EMPLOYEE',
      campusId: 'c_main',
      status: 'ACTIVE',
      version: 1
    },
    {
      patientId: 'pat_002',
      patientNo: 'P202600002',
      name: '李娜',
      gender: 'FEMALE',
      birthDate: '1985-11-03',
      idNo: '310101198511030022',
      phone: '13800001002',
      insuranceType: 'URBAN_RESIDENT',
      campusId: 'c_main',
      status: 'ACTIVE',
      version: 1
    },
    {
      patientId: 'pat_003',
      patientNo: 'P202600003',
      name: '王强',
      gender: 'MALE',
      birthDate: '1962-02-18',
      idNo: '310101196202180033',
      phone: '13800001003',
      insuranceType: 'URBAN_EMPLOYEE',
      campusId: 'c_main',
      status: 'ACTIVE',
      version: 1
    },
    {
      patientId: 'pat_004',
      patientNo: 'P202600004',
      name: '陈静',
      gender: 'FEMALE',
      birthDate: '1992-07-25',
      idNo: '310101199207250044',
      phone: '13800001004',
      insuranceType: 'URBAN_RESIDENT',
      campusId: 'c_main',
      status: 'ACTIVE',
      version: 1
    },
    {
      patientId: 'pat_005',
      patientNo: 'P202600005',
      name: '刘洋',
      gender: 'MALE',
      birthDate: '2019-09-08',
      idNo: '310101201909080055',
      phone: '13800001005',
      insuranceType: 'URBAN_RESIDENT',
      campusId: 'c_main',
      status: 'ACTIVE',
      guardianName: '刘敏',
      guardianPhone: '13800001055',
      version: 1
    },
    {
      patientId: 'pat_006',
      patientNo: 'P202600006',
      name: '赵敏',
      gender: 'FEMALE',
      birthDate: '1950-12-01',
      idNo: '310101195012010066',
      phone: '13800001006',
      insuranceType: 'URBAN_EMPLOYEE',
      campusId: 'c_main',
      status: 'ACTIVE',
      version: 1
    },
    {
      patientId: 'pat_007',
      patientNo: 'P202600007',
      name: '孙浩',
      gender: 'MALE',
      birthDate: '1988-03-30',
      idNo: '310101198803300077',
      phone: '13800001007',
      insuranceType: 'COMMERCIAL',
      campusId: 'c_north',
      status: 'ACTIVE',
      version: 1
    },
    {
      patientId: 'pat_008',
      patientNo: 'P202600008',
      name: '周婷',
      gender: 'FEMALE',
      birthDate: '1996-06-14',
      idNo: '310101199606140088',
      phone: '13800001008',
      insuranceType: 'RURAL',
      campusId: 'c_north',
      status: 'ACTIVE',
      version: 1
    },
    // 同名同生日、无证件号的历史记录，用于演示重复建档匹配与合并
    {
      patientId: 'pat_009',
      patientNo: 'P201900009',
      name: '张伟',
      gender: 'MALE',
      birthDate: '1978-04-12',
      idNo: '',
      phone: '13900009009',
      insuranceType: 'SELF_PAY',
      campusId: 'c_main',
      status: 'ACTIVE',
      version: 1
    }
  ]

  const slots = [
    {
      slotId: 'slot_001',
      campusId: 'c_main',
      campusName: '中心院区',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      slotDate: today,
      period: 'AM',
      startTime: '08:30',
      endTime: '12:00',
      regType: 'NORMAL',
      feeAmount: 15,
      capacity: 30,
      bookedCount: 12,
      heldCount: 0,
      available: 18,
      status: 'PUBLISHED',
      version: 1
    },
    {
      slotId: 'slot_002',
      campusId: 'c_main',
      campusName: '中心院区',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_wang',
      doctorName: '王芳',
      slotDate: today,
      period: 'PM',
      startTime: '13:30',
      endTime: '17:00',
      regType: 'NORMAL',
      feeAmount: 15,
      capacity: 20,
      bookedCount: 18,
      heldCount: 0,
      available: 2,
      status: 'PUBLISHED',
      version: 1
    },
    {
      slotId: 'slot_003',
      campusId: 'c_main',
      campusName: '中心院区',
      departmentId: 'd_surg',
      departmentName: '外科',
      doctorId: 'doc_zhao',
      doctorName: '赵磊',
      slotDate: today,
      period: 'AM',
      startTime: '08:30',
      endTime: '11:30',
      regType: 'EXPERT',
      feeAmount: 50,
      capacity: 15,
      bookedCount: 15,
      heldCount: 0,
      available: 0,
      status: 'FULL',
      version: 1
    },
    {
      slotId: 'slot_004',
      campusId: 'c_main',
      campusName: '中心院区',
      departmentId: 'd_ped',
      departmentName: '儿科',
      doctorId: 'doc_chen',
      doctorName: '陈雪',
      slotDate: today,
      period: 'AM',
      startTime: '08:30',
      endTime: '12:00',
      regType: 'NORMAL',
      feeAmount: 15,
      capacity: 25,
      bookedCount: 6,
      heldCount: 0,
      available: 19,
      status: 'PUBLISHED',
      version: 1
    },
    {
      slotId: 'slot_005',
      campusId: 'c_north',
      campusName: '北院区',
      departmentId: 'd_derm',
      departmentName: '皮肤科',
      doctorId: 'doc_sun',
      doctorName: '孙倩',
      slotDate: today,
      period: 'PM',
      startTime: '13:30',
      endTime: '16:30',
      regType: 'NORMAL',
      feeAmount: 15,
      capacity: 20,
      bookedCount: 0,
      heldCount: 0,
      available: 20,
      status: 'DRAFT',
      version: 1
    },
    {
      slotId: 'slot_006',
      campusId: 'c_north',
      campusName: '北院区',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      slotDate: tomorrow,
      period: 'AM',
      startTime: '08:30',
      endTime: '12:00',
      regType: 'NORMAL',
      feeAmount: 15,
      capacity: 30,
      bookedCount: 0,
      heldCount: 0,
      available: 30,
      status: 'PUBLISHED',
      version: 1
    },
    {
      slotId: 'slot_007',
      campusId: 'c_main',
      campusName: '中心院区',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      slotDate: tomorrow,
      period: 'PM',
      startTime: '13:30',
      endTime: '17:00',
      regType: 'EXPERT',
      feeAmount: 50,
      capacity: 10,
      bookedCount: 3,
      heldCount: 0,
      available: 7,
      status: 'CLOSED',
      version: 1
    }
  ]

  const registrations = [
    {
      registrationId: 'reg_001',
      registrationNo: 'REG202612200001',
      patientId: 'pat_001',
      patientName: '张伟',
      patientNo: 'P202600001',
      slotId: 'slot_001',
      campusId: 'c_main',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      visitDate: today,
      period: 'AM',
      queueNo: '001',
      feeAmount: 15,
      chargeId: 'chg_reg_001',
      status: 'CHECKED_IN',
      paymentStatus: 'PAID',
      version: 1
    },
    {
      registrationId: 'reg_002',
      registrationNo: 'REG202612200002',
      patientId: 'pat_002',
      patientName: '李娜',
      patientNo: 'P202600002',
      slotId: 'slot_002',
      campusId: 'c_main',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_wang',
      doctorName: '王芳',
      visitDate: today,
      period: 'PM',
      queueNo: '002',
      feeAmount: 15,
      chargeId: 'chg_reg_002',
      status: 'CHECKED_IN',
      paymentStatus: 'PAID',
      version: 1
    },
    {
      registrationId: 'reg_003',
      registrationNo: 'REG202612200003',
      patientId: 'pat_003',
      patientName: '王强',
      patientNo: 'P202600003',
      slotId: 'slot_003',
      campusId: 'c_main',
      departmentId: 'd_surg',
      departmentName: '外科',
      doctorId: 'doc_zhao',
      doctorName: '赵磊',
      visitDate: today,
      period: 'AM',
      queueNo: '003',
      feeAmount: 50,
      chargeId: 'chg_reg_003',
      status: 'REGISTERED',
      paymentStatus: 'UNPAID',
      version: 1
    },
    {
      registrationId: 'reg_004',
      registrationNo: 'REG202612200004',
      patientId: 'pat_004',
      patientName: '陈静',
      patientNo: 'P202600004',
      slotId: 'slot_001',
      campusId: 'c_main',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      visitDate: today,
      period: 'AM',
      queueNo: '004',
      feeAmount: 15,
      chargeId: 'chg_reg_004',
      status: 'IN_VISIT',
      paymentStatus: 'PAID',
      version: 1
    },
    {
      registrationId: 'reg_005',
      registrationNo: 'REG202612200005',
      patientId: 'pat_005',
      patientName: '刘洋',
      patientNo: 'P202600005',
      slotId: 'slot_004',
      campusId: 'c_main',
      departmentId: 'd_ped',
      departmentName: '儿科',
      doctorId: 'doc_chen',
      doctorName: '陈雪',
      visitDate: today,
      period: 'AM',
      queueNo: '005',
      feeAmount: 15,
      chargeId: 'chg_reg_005',
      status: 'COMPLETED',
      paymentStatus: 'PAID',
      version: 1
    },
    {
      registrationId: 'reg_006',
      registrationNo: 'REG202612200006',
      patientId: 'pat_007',
      patientName: '孙浩',
      patientNo: 'P202600007',
      slotId: 'slot_001',
      campusId: 'c_main',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      visitDate: today,
      period: 'AM',
      queueNo: '006',
      feeAmount: 15,
      chargeId: 'chg_reg_006',
      status: 'CHECKED_IN',
      paymentStatus: 'PAID',
      version: 1
    }
  ]

  const visits = [
    {
      visitId: 'vis_001',
      visitNo: 'VIS202612200001',
      patientId: 'pat_001',
      patientName: '张伟',
      patientNo: 'P202600001',
      registrationId: 'reg_001',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      visitType: 'OUTPATIENT',
      triageLevel: 'LEVEL_4',
      status: 'WAITING',
      startedAt: at(today, '08:35'),
      version: 1
    },
    {
      visitId: 'vis_002',
      visitNo: 'VIS202612200002',
      patientId: 'pat_002',
      patientName: '李娜',
      patientNo: 'P202600002',
      registrationId: 'reg_002',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_wang',
      doctorName: '王芳',
      visitType: 'OUTPATIENT',
      triageLevel: 'LEVEL_3',
      status: 'WAITING',
      startedAt: at(today, '08:42'),
      version: 1
    },
    {
      visitId: 'vis_003',
      visitNo: 'VIS202612200003',
      patientId: 'pat_004',
      patientName: '陈静',
      patientNo: 'P202600004',
      registrationId: 'reg_004',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      visitType: 'OUTPATIENT',
      triageLevel: 'LEVEL_2',
      status: 'IN_PROGRESS',
      startedAt: at(today, '09:05'),
      version: 1
    },
    {
      visitId: 'vis_004',
      visitNo: 'VIS202612200004',
      patientId: 'pat_005',
      patientName: '刘洋',
      patientNo: 'P202600005',
      registrationId: 'reg_005',
      departmentId: 'd_ped',
      departmentName: '儿科',
      doctorId: 'doc_chen',
      doctorName: '陈雪',
      visitType: 'OUTPATIENT',
      triageLevel: 'LEVEL_4',
      status: 'FINISHED',
      startedAt: at(today, '09:10'),
      finishedAt: at(today, '09:38'),
      version: 1
    },
    {
      visitId: 'vis_005',
      visitNo: 'VIS202612200005',
      patientId: 'pat_007',
      patientNo: 'P202600007',
      registrationId: 'reg_006',
      departmentId: 'd_int',
      departmentName: '内科',
      doctorId: 'doc_li',
      doctorName: '李明',
      visitType: 'OUTPATIENT',
      triageLevel: 'LEVEL_4',
      status: 'WAITING',
      startedAt: at(today, '09:20'),
      version: 1
    }
  ]

  const tickets = [
    {
      ticketId: 'tkt_001',
      visitId: 'vis_001',
      queueNo: '001',
      priority: 0,
      status: 'WAITING',
      callCount: 0
    },
    {
      ticketId: 'tkt_002',
      visitId: 'vis_002',
      queueNo: '002',
      priority: 1,
      status: 'WAITING',
      callCount: 0
    },
    {
      ticketId: 'tkt_003',
      visitId: 'vis_003',
      queueNo: '003',
      priority: 2,
      status: 'SERVING',
      callCount: 1,
      calledAt: at(today, '09:05')
    },
    {
      ticketId: 'tkt_004',
      visitId: 'vis_004',
      queueNo: '004',
      priority: 0,
      status: 'DONE',
      callCount: 1,
      calledAt: at(today, '09:12')
    },
    {
      ticketId: 'tkt_005',
      visitId: 'vis_005',
      queueNo: '005',
      priority: 0,
      status: 'WAITING',
      callCount: 0
    }
  ]

  const orders = [
    {
      orderId: 'ord_001',
      orderNo: 'ORD202612200001',
      visitId: 'vis_003',
      orderType: 'LAB',
      chargeItemId: 'mi_cbc',
      itemName: '血常规（五分类）',
      spec: 'EDTA 抗凝管 2ml',
      unit: '次',
      quantity: 1,
      amount: 35,
      priority: 'ROUTINE',
      status: 'SUBMITTED',
      revision: 1
    },
    {
      orderId: 'ord_002',
      orderNo: 'ORD202612200002',
      visitId: 'vis_003',
      orderType: 'PRESCRIPTION',
      chargeItemId: 'mi_amox',
      itemName: '阿莫西林胶囊',
      spec: '0.25g × 24 粒',
      unit: '盒',
      quantity: 2,
      amount: 37,
      priority: 'ROUTINE',
      dosage: 0.5,
      dosageUnit: 'g',
      frequency: '每日三次',
      route: '口服',
      days: 5,
      status: 'DRAFT',
      revision: 1
    },
    {
      orderId: 'ord_003',
      orderNo: 'ORD202612200003',
      visitId: 'vis_004',
      orderType: 'EXAM',
      chargeItemId: 'mi_dr',
      itemName: '胸部正位 DR',
      unit: '次',
      quantity: 1,
      amount: 80,
      priority: 'ROUTINE',
      status: 'EXECUTED',
      revision: 1
    }
  ]

  const emrDocuments = [
    {
      documentId: 'emr_001',
      visitId: 'vis_003',
      patientId: 'pat_004',
      templateId: 'tpl_common',
      chiefComplaint: '发热、咳嗽 3 天',
      presentIllness:
        '患者 3 天前受凉后出现发热，最高体温 38.6℃，伴咳嗽、咽痛，无明显胸闷气促。自服退热药后体温可暂降。',
      diagnosis: [
        { icdCode: 'J06.900', icdName: '急性上呼吸道感染', type: 'PRIMARY', certainty: 'CONFIRMED' }
      ],
      status: 'DRAFT',
      revision: 1,
      updatedAt: at(today, '09:18')
    },
    {
      documentId: 'emr_002',
      visitId: 'vis_004',
      patientId: 'pat_005',
      templateId: 'tpl_ped',
      chiefComplaint: '咳嗽 2 天',
      presentIllness: '患儿 2 天前出现阵发性干咳，无发热，精神可，食欲稍差。',
      diagnosis: [
        { icdCode: 'J20.900', icdName: '急性支气管炎', type: 'PRIMARY', certainty: 'CONFIRMED' }
      ],
      status: 'SIGNED',
      signedAt: at(today, '09:36'),
      signatureHash: 'sha256:demo-emr-002',
      revision: 2,
      updatedAt: at(today, '09:36')
    }
  ]

  const medicalItems = [
    {
      itemId: 'mi_reg_normal',
      itemCode: 'REG001',
      itemName: '普通门诊挂号费',
      category: 'REGISTRATION',
      unit: '次',
      currentPrice: 15,
      insuranceCategory: 'A',
      taxRate: 0,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_reg_expert',
      itemCode: 'REG002',
      itemName: '专家门诊挂号费',
      category: 'REGISTRATION',
      unit: '次',
      currentPrice: 50,
      insuranceCategory: 'B',
      taxRate: 0,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_cbc',
      itemCode: 'LAB001',
      itemName: '血常规（五分类）',
      category: 'LAB',
      unit: '次',
      currentPrice: 35,
      insuranceCategory: 'A',
      taxRate: 0,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_lft',
      itemCode: 'LAB002',
      itemName: '肝功能八项',
      category: 'LAB',
      unit: '次',
      currentPrice: 120,
      insuranceCategory: 'B',
      taxRate: 0,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_dr',
      itemCode: 'EXA001',
      itemName: '胸部正位 DR',
      category: 'EXAM',
      unit: '次',
      currentPrice: 80,
      insuranceCategory: 'B',
      taxRate: 0,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_ecg',
      itemCode: 'EXA002',
      itemName: '十二导联心电图',
      category: 'EXAM',
      unit: '次',
      currentPrice: 45,
      insuranceCategory: 'A',
      taxRate: 0,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_iv',
      itemCode: 'TRT001',
      itemName: '静脉输液（含材料）',
      category: 'TREATMENT',
      unit: '次',
      currentPrice: 30,
      insuranceCategory: 'B',
      taxRate: 0,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_amox',
      itemCode: 'DRG001',
      itemName: '阿莫西林胶囊',
      category: 'DRUG',
      spec: '0.25g × 24 粒',
      unit: '盒',
      currentPrice: 18.5,
      insuranceCategory: 'B',
      taxRate: 0.13,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_glucose',
      itemCode: 'MAT001',
      itemName: '血糖试纸',
      category: 'MATERIAL',
      unit: '片',
      currentPrice: 3.2,
      insuranceCategory: 'C',
      taxRate: 0.13,
      status: 'ACTIVE'
    },
    {
      itemId: 'mi_other',
      itemCode: 'OTH001',
      itemName: '一次性医用耗材',
      category: 'OTHER',
      unit: '件',
      currentPrice: 5,
      insuranceCategory: 'SELF',
      taxRate: 0.13,
      status: 'ACTIVE'
    }
  ]

  const charges = [
    {
      chargeId: 'chg_reg_001',
      chargeNo: 'CHG202612200001',
      visitId: '',
      patientId: 'pat_001',
      patientName: '张伟',
      totalAmount: 15,
      discountAmount: 0,
      insuranceAmount: 13.5,
      selfPayAmount: 1.5,
      paidAmount: 1.5,
      refundedAmount: 0,
      status: 'PAID',
      paymentMethod: 'WECHAT',
      invoiceStatus: 'ISSUED',
      lines: [
        {
          lineId: 'chl_reg_001',
          itemId: 'mi_reg_normal',
          itemName: '普通门诊挂号费',
          quantity: 1,
          unitPrice: 15,
          amount: 15,
          insuranceCategory: 'A',
          selfPayRatio: 0.1,
          status: 'BILLED'
        }
      ],
      version: 2
    },
    {
      chargeId: 'chg_reg_002',
      chargeNo: 'CHG202612200002',
      visitId: '',
      patientId: 'pat_002',
      patientName: '李娜',
      totalAmount: 15,
      discountAmount: 0,
      insuranceAmount: 8.25,
      selfPayAmount: 6.75,
      paidAmount: 6.75,
      refundedAmount: 0,
      status: 'PAID',
      paymentMethod: 'ALIPAY',
      invoiceStatus: 'NONE',
      lines: [
        {
          lineId: 'chl_reg_002',
          itemId: 'mi_reg_normal',
          itemName: '普通门诊挂号费',
          quantity: 1,
          unitPrice: 15,
          amount: 15,
          insuranceCategory: 'B',
          selfPayRatio: 0.45,
          status: 'BILLED'
        }
      ],
      version: 2
    },
    {
      chargeId: 'chg_pending_001',
      chargeNo: 'CHG202612200101',
      visitId: 'vis_003',
      patientId: 'pat_004',
      patientName: '陈静',
      totalAmount: 117,
      discountAmount: 0,
      insuranceAmount: 97.9,
      selfPayAmount: 19.1,
      paidAmount: 0,
      refundedAmount: 0,
      status: 'PENDING_PAYMENT',
      paymentMethod: '',
      invoiceStatus: 'NONE',
      lines: [
        {
          lineId: 'chl_001',
          sourceOrderId: 'ord_001',
          itemId: 'mi_cbc',
          itemName: '血常规（五分类）',
          quantity: 1,
          unitPrice: 35,
          amount: 35,
          insuranceCategory: 'A',
          selfPayRatio: 0.1,
          status: 'PENDING'
        },
        {
          lineId: 'chl_002',
          sourceOrderId: 'ord_002',
          itemId: 'mi_amox',
          itemName: '阿莫西林胶囊',
          quantity: 2,
          unitPrice: 18.5,
          amount: 37,
          insuranceCategory: 'B',
          selfPayRatio: 0.3,
          status: 'PENDING'
        },
        {
          lineId: 'chl_003',
          itemId: 'mi_ecg',
          itemName: '十二导联心电图',
          quantity: 1,
          unitPrice: 45,
          amount: 45,
          insuranceCategory: 'A',
          selfPayRatio: 0.1,
          status: 'PENDING'
        }
      ],
      version: 1
    },
    {
      chargeId: 'chg_paid_001',
      chargeNo: 'CHG202612200201',
      visitId: 'vis_004',
      patientId: 'pat_005',
      patientName: '刘洋',
      totalAmount: 80,
      discountAmount: 0,
      insuranceAmount: 56,
      selfPayAmount: 24,
      paidAmount: 24,
      refundedAmount: 0,
      status: 'PAID',
      paymentMethod: 'CASH',
      invoiceStatus: 'ISSUED',
      lines: [
        {
          lineId: 'chl_101',
          sourceOrderId: 'ord_003',
          itemId: 'mi_dr',
          itemName: '胸部正位 DR',
          quantity: 1,
          unitPrice: 80,
          amount: 80,
          insuranceCategory: 'B',
          selfPayRatio: 0.3,
          status: 'BILLED'
        }
      ],
      version: 2
    }
  ]

  const settlements = [
    {
      settlementId: 'stl_001',
      settlementNo: 'STL202612200001',
      visitId: 'vis_004',
      chargeId: 'chg_paid_001',
      fundAmount: 56,
      accountAmount: 0,
      selfPayAmount: 24,
      selfFundAmount: 0,
      policyVersion: '2026.1',
      platformSerial: 'PLT202612200001',
      status: 'CONFIRMED',
      settledAt: at(today, '09:45'),
      regionCode: '310000',
      revision: 2
    }
  ]

  const claims = [
    {
      claimId: 'clm_001',
      claimNo: 'CLM202612200001',
      settlementCount: 1,
      totalAmount: 80,
      fundAmount: 56,
      status: 'SUBMITTED',
      platformBatchNo: 'BATCH202612200001',
      submittedAt: at(today, '10:05'),
      periodStart: today,
      periodEnd: today,
      regionCode: '310000',
      settlementIds: ['stl_001']
    }
  ]

  const receipts = [
    {
      receiptId: 'rcp_001',
      claimId: 'clm_001',
      amount: 56,
      receivedDate: today,
      bankReference: 'BANK20261220A001',
      status: 'RECONCILED'
    }
  ]

  const reconDiffs = [
    {
      diffId: 'dif_001',
      claimId: 'clm_001',
      settlementId: 'stl_001',
      diffType: 'SHORT_PAY',
      diffAmount: 3.2,
      reason: '医保平台按限价支付，超限部分由医院承担',
      status: 'OPEN'
    },
    {
      diffId: 'dif_002',
      claimId: 'clm_001',
      settlementId: 'stl_001',
      diffType: 'AMOUNT_MISMATCH',
      diffAmount: 0,
      reason: '批次金额复核一致',
      status: 'RESOLVED',
      resolvedBy: '医保专员',
      resolvedAt: at(today, '10:30'),
      voucherRef: 'VCH202612200001'
    }
  ]

  const insuranceCatalogs = [
    {
      catalogId: 'cat_001',
      regionCode: '310000',
      policyVersion: '2026.1',
      catalogType: 'DRUG',
      insuranceCode: 'XY001234',
      itemCode: 'DRG001',
      reimburseGrade: 'B',
      selfPayRatio: 0.3,
      limitAmount: 25,
      effectiveFrom: '2026-01-01',
      effectiveTo: '2026-12-31',
      status: 'ACTIVE'
    },
    {
      catalogId: 'cat_002',
      regionCode: '310000',
      policyVersion: '2026.1',
      catalogType: 'TREATMENT',
      insuranceCode: 'ZL000356',
      itemCode: 'LAB001',
      reimburseGrade: 'A',
      selfPayRatio: 0.1,
      limitAmount: 40,
      effectiveFrom: '2026-01-01',
      effectiveTo: '2026-12-31',
      status: 'ACTIVE'
    },
    {
      catalogId: 'cat_003',
      regionCode: '310000',
      policyVersion: '2026.1',
      catalogType: 'MATERIAL',
      insuranceCode: 'CL000789',
      itemCode: 'MAT001',
      reimburseGrade: 'C',
      selfPayRatio: 0.5,
      limitAmount: 5,
      effectiveFrom: '2026-01-01',
      effectiveTo: '2026-12-31',
      status: 'ACTIVE'
    }
  ]

  const lisResults = [
    {
      resultId: 'lrs_001',
      specimenNo: 'SP202612200001',
      resultNo: 'LR202612200001',
      patientId: 'pat_004',
      patientName: '陈静',
      visitId: 'vis_003',
      orderId: 'ord_001',
      reportedAt: at(today, '09:28'),
      criticalFlag: false,
      items: [
        { code: 'WBC', name: '白细胞计数', value: '11.2', unit: '10^9/L', refRange: '3.5-9.5', abnormalFlag: 'H' },
        { code: 'RBC', name: '红细胞计数', value: '4.48', unit: '10^12/L', refRange: '4.3-5.8', abnormalFlag: 'N' },
        { code: 'HGB', name: '血红蛋白', value: '132', unit: 'g/L', refRange: '130-175', abnormalFlag: 'N' },
        { code: 'PLT', name: '血小板计数', value: '218', unit: '10^9/L', refRange: '125-350', abnormalFlag: 'N' },
        { code: 'NEUT%', name: '中性粒细胞百分比', value: '78.4', unit: '%', refRange: '40-75', abnormalFlag: 'H' }
      ]
    },
    {
      resultId: 'lrs_002',
      specimenNo: 'SP202612200002',
      resultNo: 'LR202612200002',
      patientId: 'pat_005',
      patientName: '刘洋',
      visitId: 'vis_004',
      orderId: 'ord_003',
      reportedAt: at(today, '09:35'),
      criticalFlag: false,
      items: [
        { code: 'WBC', name: '白细胞计数', value: '8.1', unit: '10^9/L', refRange: '4.0-10.0', abnormalFlag: 'N' },
        { code: 'CRP', name: 'C 反应蛋白', value: '6.2', unit: 'mg/L', refRange: '0-10', abnormalFlag: 'N' }
      ]
    }
  ]

  const pacsReports = [
    {
      reportId: 'pacs_001',
      studyInstanceUid: '1.2.840.113619.2.55.3.20261220.001',
      patientId: 'pat_004',
      patientName: '陈静',
      visitId: 'vis_003',
      orderId: 'ord_001',
      modality: 'DR',
      reportVersion: 1,
      conclusion: '双肺纹理增粗，未见明确实质性浸润影；心影大小正常。',
      reportUrl: 'https://pacs.example.com/studies/1.2.840.113619.2.55.3.20261220.001',
      releasedAt: at(today, '09:40')
    }
  ]

  const dayCloses = [
    {
      dayCloseId: 'dc_001',
      closeNo: 'DAY202612200001',
      campusId: 'c_main',
      cashierId: 'u_cashier',
      cashierName: '收费员',
      closeDate: today,
      chargeCount: 3,
      totalAmount: 63.25,
      cashAmount: 24,
      electronicAmount: 39.25,
      refundAmount: 0,
      differenceAmount: 0,
      status: 'OPEN'
    }
  ]

  return {
    campuses,
    departments,
    doctors,
    patients,
    slots,
    registrations,
    visits,
    tickets,
    orders,
    emrDocuments,
    medicalItems,
    charges,
    refunds: [],
    settlements,
    claims,
    receipts,
    reconDiffs,
    insuranceCatalogs,
    lisResults,
    pacsReports,
    dayCloses,
    mergeLogs: [],
    triageRecords: [],
    sequences: {
      patient: 10,
      registration: 7,
      visit: 6,
      ticket: 6,
      order: 4,
      emr: 3,
      charge: 3,
      refund: 1,
      settlement: 2,
      claim: 2,
      receipt: 2,
      catalog: 4,
      slot: 8,
      merge: 1,
      dayClose: 2
    }
  }
}
